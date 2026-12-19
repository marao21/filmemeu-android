package com.filmemeu.app.data

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.filmemeu.app.MovFlixApp
import com.filmemeu.app.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Extrator nativo para o servidor MegaEmbed (`mgeb.lat` / `mgeb.space` / `mgeb.casa` / `mgeb.quest`
 * dublado e `nhdapi.com` legendado): nunca exibe paginas web ou anuncios ao usuario.
 *
 * Prioriza `mgeb.lat` via inspecao HTTP direta (sem Cloudflare, extraindo `var sources = [...]`
 * inclusive endpoints `includes/hls.php?...` e `noReferrer: true`), e usa WebView oculta
 * anexada a janela apenas quando houver iframe/fallback JS ou desafio Cloudflare, rejeitando
 * videos decoy (>= 6h) e trailers (< 30 min em filmes).
 */
object MegaEmbedNativo {

  private const val BASE_MGEB = "https://mgeb.space"
  private const val BASE_MGEB_DIRETO = "https://mgeb.lat"
  private val DOMINIOS_MGEB = listOf(
    "https://mgeb.lat",
    "https://mgeb.space",
    "https://mgeb.casa",
    "https://mgeb.quest"
  )
  private const val BASE_LEG = "https://nhdapi.com"
  private const val CACHE_TTL_MS = 10L * 60L * 1000L

  private data class CacheMega(
    val fontes: List<Fonte>,
    val salvoEmMs: Long,
    val completa: Boolean
  )

  internal data class CandidataExtraidaHtml(
    val url: String,
    val noReferrer: Boolean = false
  )

  private sealed class ResultadoHttpEmbed {
    data class Achado(val fonte: Fonte) : ResultadoHttpEmbed()
    object TituloSemFonteNoEmbed : ResultadoHttpEmbed()
    object SemStreamPrecisaWebView : ResultadoHttpEmbed()
    object MortoSemApiKeyOu404 : ResultadoHttpEmbed()
  }

  private val mutex = Mutex()
  private val cache = ConcurrentHashMap<String, CacheMega>()

  private val HOSTS_BLOQUEADOS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "google-analytics.com",
    "googletagmanager.com",
    "histats.com",
    "popads.net",
    "popcash.net",
    "adsterra",
    "acscdn.com",
    "exoclick",
    "juicyads",
    "trafficjunky",
    "onclickalgo",
    "mc.yandex.ru",
    "pushwoosh",
    "propellerads"
  )

  private val EXTENSOES_IGNORADAS = listOf(
    ".js", ".css", ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
    ".woff", ".woff2", ".ttf", ".otf", ".ico", ".vtt", ".srt", ".ts", ".m4s", ".mpd"
  )

  private val REGEX_SOURCES_ARRAY = Regex(
    """var\s+sources\s*=\s*(\[[\s\S]*?\])\s*;""",
    RegexOption.IGNORE_CASE
  )
  private val REGEX_OBJETO_JSON = Regex("""\{([^{}]*)\}""")
  private val REGEX_CAMPO_TYPE = Regex("""["']type["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
  private val REGEX_CAMPO_FILE = Regex("""["'](?:file|url|src)["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
  private val REGEX_CAMPO_NOREF = Regex("""["']noReferrer["']\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
  private val REGEX_FALLBACK_URL = Regex(
    """var\s+fallbackUrl\s*=\s*["']([^"']*)["']""",
    RegexOption.IGNORE_CASE
  )
  private val REGEX_STREAM_DIRETO = Regex(
    """["']?(?:file|src|url|source)["']?\s*[:=]\s*["'](https?:\\?/\\?/[^"']+)["']""",
    RegexOption.IGNORE_CASE
  )
  private val REGEX_URL_MIDIA = Regex(
    """https?:\\?/\\?/[^"'\s<>\\]+\.(?:m3u8|mp4)(?:[?&][^"'\s<>\\]*)?""",
    RegexOption.IGNORE_CASE
  )

  internal fun urlEmbedDublado(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    player: String? = "vidstack",
    baseUrl: String = BASE_MGEB
  ): String {
    val dominio = baseUrl.trimEnd('/')
    val base = if (tipo == Tipo.FILME) {
      "$dominio/embed/$id"
    } else {
      "$dominio/embed/$id/${temporada.coerceAtLeast(1)}/${episodio.coerceAtLeast(1)}"
    }
    return if (!player.isNullOrBlank()) "$base?player=$player" else base
  }

  internal fun urlEmbedImdbDublado(
    tipo: Tipo,
    imdbId: String,
    temporada: Int = 1,
    episodio: Int = 1,
    player: String? = "vidstack",
    baseUrl: String = BASE_MGEB
  ): String {
    val dominio = baseUrl.trimEnd('/')
    val base = if (tipo == Tipo.FILME) {
      "$dominio/embed/$imdbId"
    } else {
      "$dominio/embed/$imdbId/${temporada.coerceAtLeast(1)}/${episodio.coerceAtLeast(1)}"
    }
    return if (!player.isNullOrBlank()) "$base?player=$player" else base
  }

  internal fun urlEmbedLegendado(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1
  ): String = if (tipo == Tipo.FILME) {
    "$BASE_LEG/embed/movie/$id"
  } else {
    "$BASE_LEG/embed/tv/$id/${temporada.coerceAtLeast(1)}/${episodio.coerceAtLeast(1)}"
  }

  internal fun urlCatalogoJson(tipo: Tipo, baseUrl: String = BASE_MGEB): String {
    val dominio = baseUrl.trimEnd('/')
    return if (tipo == Tipo.FILME) "$dominio/api/movie" else "$dominio/api/series"
  }

  internal fun ehUrlStreamCandidata(url: String): Boolean {
    val limpo = url.trim()
    if (!limpo.startsWith("http://") && !limpo.startsWith("https://")) return false
    val lower = limpo.lowercase()
    if (HOSTS_BLOQUEADOS.any { lower.contains(it) }) return false
    val semQuery = lower.substringBefore("?").substringBefore("#")
    if (EXTENSOES_IGNORADAS.any { semQuery.endsWith(it) }) return false

    return semQuery.endsWith(".m3u8") ||
      semQuery.endsWith(".mp4") ||
      semQuery.endsWith(".m4v") ||
      semQuery.endsWith(".webm") ||
      semQuery.endsWith("/master.txt") ||
      semQuery.endsWith("/playlist.txt") ||
      semQuery.endsWith("/index.txt") ||
      semQuery.endsWith("/includes/hls.php") ||
      semQuery.endsWith("/hls.php") ||
      lower.contains(".m3u8?") ||
      lower.contains(".m3u8&") ||
      lower.contains(".mp4?") ||
      lower.contains(".mp4&") ||
      lower.contains("file=master.m3u8") ||
      lower.contains("file=index.m3u8") ||
      lower.contains("type=m3u8") ||
      lower.contains("type=hls") ||
      lower.contains("/master.m3u8") ||
      lower.contains("/playlist.m3u8") ||
      lower.contains("/index.m3u8") ||
      lower.contains("mime=video") ||
      lower.contains("googlevideo.com/videoplayback") ||
      ((lower.contains("/hls/") || lower.contains("/hls2/") || lower.contains("/hls3/") || lower.contains("/stream/")) && !semQuery.endsWith(".html") && semQuery.endsWith(".txt")) ||
      (lower.contains("/hls/") && !semQuery.endsWith(".html"))
  }

  private val REGEX_CAMINHO_TRAILER = Regex("""/(?:trailers?|teasers?|preview)(?:/|\.(?:mp4|m3u8|mkv|webm)|$)""")

  internal fun ehUrlTrailer(url: String): Boolean {
    val caminho = url.trim().lowercase().substringAfter("://").substringAfter("/", "").substringBefore("?")
    return REGEX_CAMINHO_TRAILER.containsMatchIn("/$caminho")
  }

  internal fun extrairCandidatasDeHtmlEmbed(html: String): Pair<List<CandidataExtraidaHtml>, Boolean> {
    val out = ArrayList<CandidataExtraidaHtml>()
    val vistas = HashSet<String>()
    var temIframeOuFallback = false

    fun adicionar(urlRaw: String?, noReferrer: Boolean = false, forcar: Boolean = false) {
      val limpo = urlRaw?.replace("\\/", "/")?.trim() ?: return
      if (!limpo.startsWith("http://") && !limpo.startsWith("https://")) return
      if (!forcar && !ehUrlStreamCandidata(limpo)) return
      if (vistas.add(limpo)) {
        out.add(CandidataExtraidaHtml(url = limpo, noReferrer = noReferrer))
      }
    }

    val matchSources = REGEX_SOURCES_ARRAY.find(html)
    if (matchSources != null) {
      val rawArr = matchSources.groupValues[1]
      for (objMatch in REGEX_OBJETO_JSON.findAll(rawArr)) {
        val bloco = objMatch.groupValues[1]
        val tipoSrc = REGEX_CAMPO_TYPE.find(bloco)?.groupValues?.getOrNull(1)?.trim()?.lowercase().orEmpty()
        val urlSrc = REGEX_CAMPO_FILE.find(bloco)?.groupValues?.getOrNull(1)
          ?.replace("\\/", "/")
          ?.trim()
          .orEmpty()
        if (urlSrc.isEmpty()) continue
        val noRef = REGEX_CAMPO_NOREF.find(bloco)?.groupValues?.getOrNull(1)?.equals("true", ignoreCase = true) == true
        if (tipoSrc == "iframe") {
          temIframeOuFallback = true
        } else if (tipoSrc == "hls" || tipoSrc == "mp4" || tipoSrc == "video") {
          adicionar(urlSrc, noReferrer = noRef, forcar = true)
        } else {
          adicionar(urlSrc, noReferrer = noRef, forcar = false)
        }
      }
    }

    val fb = REGEX_FALLBACK_URL.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")?.trim().orEmpty()
    if (fb.startsWith("http")) {
      temIframeOuFallback = true
      adicionar(fb, noReferrer = false, forcar = false)
    }

    if (out.isEmpty()) {
      val htmlLimpo = html.replace("\\/", "/")
      REGEX_STREAM_DIRETO.findAll(htmlLimpo).forEach { m ->
        adicionar(m.groupValues.getOrNull(1))
      }
      REGEX_URL_MIDIA.findAll(htmlLimpo).forEach { m ->
        adicionar(m.value)
      }
    }

    val ehPaginaEmbedMega = matchSources != null || html.contains("MEGAEMBED_PROXIES", ignoreCase = true)
    return out to (ehPaginaEmbedMega && out.isEmpty() && !temIframeOuFallback)
  }

  private val REGEX_CAMPO_ID = Regex(""""(?:tmdb_id|tmdbId|tmdb|id)"\s*:\s*"?(\d{1,9})"?""")
  private val REGEX_NUMERO_SOLTO = Regex("""(?:^|[,\[\s"])(\d{1,9})(?=[,\]\s"]|$)""")

  internal fun extrairIdsCatalogoJson(corpoJson: String): Set<Int> {
    val trimmed = corpoJson.trim()
    if (trimmed.isEmpty()) return emptySet()
    val ids = HashSet<Int>()

    REGEX_CAMPO_ID.findAll(trimmed).forEach { m ->
      m.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let(ids::add)
    }
    if (ids.isNotEmpty()) return ids

    if (trimmed.startsWith("[") || trimmed.contains("[")) {
      REGEX_NUMERO_SOLTO.findAll(trimmed).forEach { m ->
        m.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let(ids::add)
      }
    }
    return ids
  }

  private fun lerCookiesParaUrls(vararg urls: String): String? {
    val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
    val partes = LinkedHashSet<String>()
    for (u in urls) {
      if (u.isBlank()) continue
      val raw = runCatching { cm.getCookie(u) }.getOrNull().orEmpty()
      raw.split(";").map { it.trim() }.filter { it.contains("=") }.forEach(partes::add)
    }
    return partes.takeIf { it.isNotEmpty() }?.joinToString("; ")
  }

  internal fun ordenarFontesMega(fontes: List<Fonte>, preferirLegendado: Boolean): List<Fonte> {
    if (fontes.size <= 1) return fontes
    return fontes.sortedBy { f ->
      val ehPt = f.idioma.startsWith("pt", ignoreCase = true)
      if (preferirLegendado) {
        if (ehPt) 1 else 0
      } else {
        if (ehPt) 0 else 1
      }
    }
  }

  suspend fun extrair(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    preferirLegendado: Boolean = false,
    timeoutMs: Long = 16_000L
  ): Fonte? {
    val todas = extrairTodas(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl,
      pararNaPrimeira = true,
      preferirLegendado = preferirLegendado,
      timeoutMs = timeoutMs
    )
    return todas.firstOrNull { ignorarUrl.isNullOrBlank() || it.url != ignorarUrl }
  }

  suspend fun extrairTodas(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    pararNaPrimeira: Boolean = false,
    preferirLegendado: Boolean = false,
    timeoutMs: Long = 16_000L
  ): List<Fonte> {
    if (id <= 0) return emptyList()
    val chave = Fonte.chaveDe(tipo, id, temporada, episodio)
    val agora = System.currentTimeMillis()
    val emCache = cache[chave]
    val podeUsarCache = emCache != null &&
      (agora - emCache.salvoEmMs) <= CACHE_TTL_MS &&
      (pararNaPrimeira || emCache.completa)
    if (podeUsarCache) {
      val validas = ArrayList<Fonte>()
      val durMin = Fontes.duracaoMinimaPara(tipo)
      val durMax = Fontes.duracaoMaximaPara(tipo)
      val candidatasCache = ordenarFontesMega(emCache.fontes, preferirLegendado)
      for (f in candidatasCache) {
        if (!ignorarUrl.isNullOrBlank() && f.url == ignorarUrl) continue
        if (tipo == Tipo.FILME && ehUrlTrailer(f.url)) continue
        val ver = Fontes.verificar(
          url = f.url,
          referer = f.referer,
          userAgent = f.userAgent,
          cookie = f.cookie,
          duracaoMinimaSegundos = durMin,
          duracaoMaximaSegundos = durMax
        )
        if (ver is Fontes.ResultadoVerificacao.Valida) {
          validas.add(
            f.copy(
              url = ver.urlFinal,
              referer = ver.referer,
              ehHls = ver.ehHls,
              idiomasEmbutidos = if (ver.idiomasHls.isNotEmpty()) ver.idiomasHls else f.idiomasEmbutidos
            )
          )
          if (pararNaPrimeira && (!preferirLegendado || !f.idioma.startsWith("pt"))) {
            return validas
          }
        }
      }
      if (validas.isNotEmpty()) {
        return ordenarFontesMega(validas, preferirLegendado)
      }
    }

    return mutex.withLock {
      val appCtx = ctx.applicationContext
      val resultado = ArrayList<Fonte>()

      suspend fun tentarEmbedComHttpPrimeiro(embedUrl: String, idiomaPadrao: String): ResultadoHttpEmbed {
        return tentarExtracaoHttpDireta(
          embedUrl = embedUrl,
          idiomaPadrao = idiomaPadrao,
          tipo = tipo,
          id = id,
          temporada = temporada,
          episodio = episodio,
          ignorarUrl = ignorarUrl
        )
      }

      suspend fun tentarDublado(): Fonte? {
        var precisaWebViewPorTmdb = false
        var melhorUrlWebViewTmdb: String? = null
        var tituloSemFontePorTmdb = false

        for (dominio in DOMINIOS_MGEB) {
          val urlHttp = urlEmbedDublado(tipo, id, temporada, episodio, player = null, baseUrl = dominio)
          when (val res = tentarEmbedComHttpPrimeiro(urlHttp, "pt-br")) {
            is ResultadoHttpEmbed.Achado -> return res.fonte
            ResultadoHttpEmbed.TituloSemFonteNoEmbed -> {
              tituloSemFontePorTmdb = true
              break
            }
            ResultadoHttpEmbed.SemStreamPrecisaWebView -> {
              precisaWebViewPorTmdb = true
              if (melhorUrlWebViewTmdb == null) melhorUrlWebViewTmdb = urlHttp
            }
            ResultadoHttpEmbed.MortoSemApiKeyOu404 -> Unit
          }
        }

        if (!tituloSemFontePorTmdb && precisaWebViewPorTmdb && melhorUrlWebViewTmdb != null) {
          tentarCapturarViaWebView(
            appCtx = appCtx,
            embedUrl = melhorUrlWebViewTmdb,
            idiomaPadrao = "pt-br",
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            ignorarUrl = ignorarUrl,
            timeoutMs = timeoutMs.coerceAtLeast(14_000L)
          )?.let { return it }
        }

        val imdb = runCatching { Tmdb.imdbId(tipo, id) }.getOrNull()?.takeIf { it.isNotBlank() }
          ?: return null

        var urlWebViewImdb: String? = null
        for (dominio in DOMINIOS_MGEB) {
          val urlImdb = urlEmbedImdbDublado(tipo, imdb, temporada, episodio, player = null, baseUrl = dominio)
          when (val res = tentarEmbedComHttpPrimeiro(urlImdb, "pt-br")) {
            is ResultadoHttpEmbed.Achado -> return res.fonte
            ResultadoHttpEmbed.TituloSemFonteNoEmbed -> return null
            ResultadoHttpEmbed.SemStreamPrecisaWebView -> {
              if (urlWebViewImdb == null) urlWebViewImdb = urlImdb
            }
            ResultadoHttpEmbed.MortoSemApiKeyOu404 -> Unit
          }
        }

        if (urlWebViewImdb != null) {
          return tentarCapturarViaWebView(
            appCtx = appCtx,
            embedUrl = urlWebViewImdb,
            idiomaPadrao = "pt-br",
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            ignorarUrl = ignorarUrl,
            timeoutMs = 10_000L
          )
        }
        return null
      }

      suspend fun tentarLegendado(): Fonte? = extrairUmEmbed(
        appCtx = appCtx,
        embedUrl = urlEmbedLegendado(tipo, id, temporada, episodio),
        idiomaPadrao = "orig",
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        ignorarUrl = ignorarUrl,
        timeoutMs = 11_000L
      )

      if (pararNaPrimeira) {
        if (preferirLegendado) {
          val leg = tentarLegendado()
          if (leg != null) {
            resultado.add(leg)
            val existentes = cache[chave]?.takeIf { it.completa }?.fontes.orEmpty()
            val mescladas = (existentes + resultado).distinctBy { it.url }
            cache[chave] = CacheMega(mescladas, System.currentTimeMillis(), completa = existentes.isNotEmpty())
            return@withLock resultado
          }
          val dub = tentarDublado()
          if (dub != null) resultado.add(dub)
        } else {
          val dub = tentarDublado()
          if (dub != null) {
            resultado.add(dub)
            val existentes = cache[chave]?.takeIf { it.completa }?.fontes.orEmpty()
            val mescladas = (existentes + resultado).distinctBy { it.url }
            cache[chave] = CacheMega(mescladas, System.currentTimeMillis(), completa = existentes.isNotEmpty())
            return@withLock resultado
          }
          val leg = tentarLegendado()
          if (leg != null) resultado.add(leg)
        }
      } else {
        coroutineScope {
          val dubTask = async { tentarDublado() }
          val legTask = async { tentarLegendado() }
          listOf(dubTask, legTask).awaitAll().filterNotNull().forEach { f ->
            if (resultado.none { it.url == f.url }) resultado.add(f)
          }
        }
      }

      if (resultado.isNotEmpty()) {
        val completa = !pararNaPrimeira
        cache[chave] = CacheMega(resultado, System.currentTimeMillis(), completa = completa)
      }
      resultado
    }
  }

  private suspend fun extrairUmEmbed(
    appCtx: Context,
    embedUrl: String,
    idiomaPadrao: String,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?,
    timeoutMs: Long
  ): Fonte? {
    when (
      val rapido = tentarExtracaoHttpDireta(
        embedUrl = embedUrl,
        idiomaPadrao = idiomaPadrao,
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        ignorarUrl = ignorarUrl
      )
    ) {
      is ResultadoHttpEmbed.Achado -> return rapido.fonte
      ResultadoHttpEmbed.MortoSemApiKeyOu404,
      ResultadoHttpEmbed.TituloSemFonteNoEmbed -> return null
      ResultadoHttpEmbed.SemStreamPrecisaWebView -> Unit
    }

    return tentarCapturarViaWebView(
      appCtx = appCtx,
      embedUrl = embedUrl,
      idiomaPadrao = idiomaPadrao,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl,
      timeoutMs = timeoutMs
    )
  }

  private suspend fun tentarExtracaoHttpDireta(
    embedUrl: String,
    idiomaPadrao: String,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?
  ): ResultadoHttpEmbed = withContext(Dispatchers.IO) {
    val ehLegendadoNhd = embedUrl.startsWith(BASE_LEG, ignoreCase = true)
    val originEmbed = Http.originDe(embedUrl) ?: BASE_MGEB_DIRETO
    val refererBase = if (ehLegendadoNhd) "$BASE_LEG/" else "$originEmbed/"
    var codigoHttp = 0
    var cfMitigated = false
    val html = try {
      val req = Request.Builder()
        .url(embedUrl)
        .header("User-Agent", Http.UA)
        .header("Referer", refererBase)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .build()
      Http.clienteSonda.newCall(req).execute().use { r ->
        codigoHttp = r.code
        cfMitigated = !r.header("cf-mitigated").isNullOrBlank()
        if (!r.isSuccessful) {
          null
        } else {
          r.body?.string()
        }
      }
    } catch (_: Exception) {
      null
    }

    if (ehLegendadoNhd && !cfMitigated && (codigoHttp == 401 || codigoHttp == 404)) {
      return@withContext ResultadoHttpEmbed.MortoSemApiKeyOu404
    }

    if (html == null) {
      return@withContext ResultadoHttpEmbed.SemStreamPrecisaWebView
    }

    if (html.contains("api-key-required", ignoreCase = true) && !cfMitigated) {
      return@withContext ResultadoHttpEmbed.MortoSemApiKeyOu404
    }

    if (html.contains("Just a moment", ignoreCase = true) ||
      html.contains("cf-browser-verification", ignoreCase = true)
    ) {
      return@withContext ResultadoHttpEmbed.SemStreamPrecisaWebView
    }

    val (candidatas, tituloSemFonteConfirmado) = extrairCandidatasDeHtmlEmbed(html)
    if (tituloSemFonteConfirmado) {
      return@withContext ResultadoHttpEmbed.TituloSemFonteNoEmbed
    }

    val durMin = Fontes.duracaoMinimaPara(tipo)
    val durMax = Fontes.duracaoMaximaPara(tipo)
    for (cand in candidatas) {
      val u = cand.url
      if (!ignorarUrl.isNullOrBlank() && u == ignorarUrl) continue
      if (tipo == Tipo.FILME && ehUrlTrailer(u)) continue
      val referersTentativa = if (cand.noReferrer) {
        listOf(null, embedUrl, refererBase, "$BASE_MGEB_DIRETO/", "$BASE_MGEB/")
      } else {
        listOf(embedUrl, refererBase, "$BASE_MGEB_DIRETO/", "$BASE_MGEB/", "$BASE_LEG/", null)
      }
      val ver = Fontes.verificarComFallbackReferer(
        url = u,
        referersTentativa = referersTentativa,
        userAgent = Http.UA,
        verificarSegmentoHls = true,
        duracaoMinimaSegundos = durMin,
        duracaoMaximaSegundos = durMax
      )
      if (ver is Fontes.ResultadoVerificacao.Valida) {
        val idiomaFinal = if (idiomaPadrao == "pt-br") {
          ver.idiomasHls.firstOrNull { it.startsWith("pt") } ?: "pt-br"
        } else {
          ver.idiomasHls.firstOrNull { it.startsWith("en") }
            ?: ver.idiomasHls.firstOrNull { it.startsWith("pt") }
            ?: "orig"
        }
        return@withContext ResultadoHttpEmbed.Achado(
          Fonte(
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            url = ver.urlFinal,
            referer = ver.referer,
            nome = "MegaEmbed",
            ehHls = ver.ehHls,
            idioma = idiomaFinal,
            idiomasEmbutidos = ver.idiomasHls,
            userAgent = ver.userAgentFinal ?: Http.UA
          )
        )
      }
    }
    ResultadoHttpEmbed.SemStreamPrecisaWebView
  }

  private fun anexarWebViewOculta(wv: WebView, activity: Activity?) {
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
      wv.layout(0, 0, 1280, 720)
      return
    }
    val decor = activity.window?.decorView as? ViewGroup
    if (decor == null) {
      wv.layout(0, 0, 1280, 720)
      return
    }
    wv.alpha = 0f
    wv.isFocusable = false
    wv.isFocusableInTouchMode = false
    wv.isClickable = false
    wv.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    val lp = FrameLayout.LayoutParams(1, 1)
    decor.addView(wv, lp)
  }

  private fun removerWebViewOculta(wv: WebView) {
    (wv.parent as? ViewGroup)?.removeView(wv)
  }

  @SuppressLint("SetJavaScriptEnabled")
  private suspend fun tentarCapturarViaWebView(
    appCtx: Context,
    embedUrl: String,
    idiomaPadrao: String,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?,
    timeoutMs: Long
  ): Fonte? {
    val escopoVerificacao = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var webViewRef: WebView? = null

    return try {
      withTimeoutOrNull(timeoutMs) {
        withContext(Dispatchers.Main) {
          suspendCancellableCoroutine { cont ->
            val finalizado = AtomicBoolean(false)
            val testadas = Collections.synchronizedSet(HashSet<String>())

            fun concluir(fonte: Fonte?) {
              if (finalizado.compareAndSet(false, true) && cont.isActive) {
                cont.resume(fonte)
              }
            }

            fun avaliarCandidata(
              candidataUrl: String,
              refererCandidato: String?,
              uaCandidato: String?,
              forcarAceiteUrl: Boolean = false,
              duracaoVideoSecJs: Double = -1.0
            ) {
              if (finalizado.get()) return
              val urlLimpa = candidataUrl.trim()
              if (!urlLimpa.startsWith("http://") && !urlLimpa.startsWith("https://")) return
              val lowerLimpa = urlLimpa.lowercase()
              if (HOSTS_BLOQUEADOS.any { lowerLimpa.contains(it) }) return
              if (!forcarAceiteUrl && !ehUrlStreamCandidata(urlLimpa)) return
              if (tipo == Tipo.FILME && ehUrlTrailer(urlLimpa)) return
              if (!ignorarUrl.isNullOrBlank() && urlLimpa == ignorarUrl) return

              val durMin = Fontes.duracaoMinimaPara(tipo)
              val durMax = Fontes.duracaoMaximaPara(tipo)
              if (duracaoVideoSecJs > 0.0) {
                if (durMax > 0 && duracaoVideoSecJs >= durMax.toDouble()) {
                  testadas.add(urlLimpa)
                  return
                }
                if (durMin > 0 && duracaoVideoSecJs < durMin.toDouble()) {
                  testadas.add(urlLimpa)
                  return
                }
              }

              if (!testadas.add(urlLimpa)) return

              val refFinal = refererCandidato?.takeIf { it.startsWith("http") } ?: embedUrl
              val uaFinal = uaCandidato?.takeIf { it.isNotBlank() } ?: Http.UA
              val cookieFinal = lerCookiesParaUrls(urlLimpa, refFinal, embedUrl)

              val originEmbed = Http.originDe(embedUrl) ?: BASE_MGEB_DIRETO
              val refererBase = if (embedUrl.startsWith(BASE_LEG, ignoreCase = true)) "$BASE_LEG/" else "$originEmbed/"
              escopoVerificacao.launch {
                val ver = Fontes.verificarComFallbackReferer(
                  url = urlLimpa,
                  referersTentativa = listOf(refFinal, embedUrl, refererBase, "$BASE_MGEB_DIRETO/", "$BASE_MGEB/", "$BASE_LEG/", null),
                  userAgent = uaFinal,
                  cookie = cookieFinal,
                  verificarSegmentoHls = true,
                  duracaoMinimaSegundos = durMin,
                  duracaoMaximaSegundos = durMax
                )
                if (ver is Fontes.ResultadoVerificacao.Valida) {
                  val idiomaFinal = if (idiomaPadrao == "pt-br") {
                    ver.idiomasHls.firstOrNull { it.startsWith("pt") } ?: "pt-br"
                  } else {
                    ver.idiomasHls.firstOrNull { it.startsWith("en") }
                      ?: ver.idiomasHls.firstOrNull { it.startsWith("pt") }
                      ?: "orig"
                  }
                  val fonte = Fonte(
                    tipo = tipo,
                    id = id,
                    temporada = temporada,
                    episodio = episodio,
                    url = ver.urlFinal,
                    referer = ver.referer,
                    nome = "MegaEmbed",
                    ehHls = ver.ehHls,
                    idioma = idiomaFinal,
                    idiomasEmbutidos = ver.idiomasHls,
                    userAgent = ver.userAgentFinal ?: uaFinal,
                    cookie = cookieFinal
                  )
                  concluir(fonte)
                }
              }
            }

            val atividade = MovFlixApp.atividadeEmPrimeiroPlano()
            val wv = runCatching { WebView(atividade ?: appCtx) }.getOrNull()
            if (wv == null) {
              concluir(null)
              return@suspendCancellableCoroutine
            }
            webViewRef = wv

            wv.settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              mediaPlaybackRequiresUserGesture = false
              setSupportMultipleWindows(false)
              javaScriptCanOpenWindowsAutomatically = false
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
              }
            }
            val uaWebView = wv.settings.userAgentString?.takeIf { it.isNotBlank() } ?: Http.UA

            val jsHook = object {
              @JavascriptInterface
              fun onMediaUrl(url: String?, ref: String?, forcar: Boolean, durSec: Double) {
                if (!url.isNullOrBlank()) {
                  avaliarCandidata(
                    candidataUrl = url,
                    refererCandidato = ref ?: embedUrl,
                    uaCandidato = uaWebView,
                    forcarAceiteUrl = forcar,
                    duracaoVideoSecJs = durSec
                  )
                }
              }
            }

            runCatching {
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
            }
            wv.addJavascriptInterface(jsHook, "MegaEmbedHook")
            anexarWebViewOculta(wv, atividade)

            val scriptCaptura = """
              (function(){
                try {
                  var send = window.__megaSend || function(u, forcar, durSec){
                    if (typeof u === 'string' && u.indexOf('http') === 0 && window.MegaEmbedHook) {
                      var d = (typeof durSec === 'number' && isFinite(durSec) && durSec > 0) ? durSec : -1;
                      window.MegaEmbedHook.onMediaUrl(u, window.location.href, !!forcar, d);
                    }
                  };
                  window.__megaSend = send;
                  var extrairUrlsTexto = function(txt, reqUrl) {
                    if (!txt || typeof txt !== 'string') return;
                    var t = txt.trim();
                    if (t.indexOf('#EXTM3U') === 0 && reqUrl) {
                      send(reqUrl, true, -1);
                    }
                    var re = /https?:\\?\/\\?\/[^"'\s<>\\]+\.(?:m3u8|mp4|txt)(?:\?[^"'\s<>\\]*)?/gi;
                    var m;
                    while ((m = re.exec(t)) !== null) {
                      send(m[0].replace(/\\\//g, '/'), false, -1);
                    }
                  };
                  if (!window.__megaHooked) {
                    window.__megaHooked = true;
                    var origFetch = window.fetch;
                    if (origFetch) {
                      window.fetch = function(input) {
                        var u = typeof input === 'string' ? input : (input && input.url);
                        try { send(u, false, -1); } catch(e){}
                        var p = origFetch.apply(this, arguments);
                        try {
                          p.then(function(res){
                            try {
                              var ct = (res.headers && res.headers.get('content-type') || '').toLowerCase();
                              if (ct.indexOf('mpegurl') >= 0 || ct.indexOf('video/') >= 0) {
                                send(res.url || u, true, -1);
                              } else if (ct.indexOf('text') >= 0 || ct.indexOf('json') >= 0 || ct === '') {
                                res.clone().text().then(function(txt){ extrairUrlsTexto(txt, res.url || u); }).catch(function(){});
                              }
                            } catch(e){}
                          }).catch(function(){});
                        } catch(e){}
                        return p;
                      };
                    }
                    var origOpen = XMLHttpRequest.prototype.open;
                    XMLHttpRequest.prototype.open = function(m, u) {
                      this.__megaUrl = u;
                      try { send(u, false, -1); } catch(e){}
                      return origOpen.apply(this, arguments);
                    };
                    var origSend = XMLHttpRequest.prototype.send;
                    XMLHttpRequest.prototype.send = function() {
                      try {
                        this.addEventListener('load', function(){
                          try {
                            if (typeof this.responseText === 'string') {
                              extrairUrlsTexto(this.responseText, this.responseURL || this.__megaUrl);
                            }
                          } catch(e){}
                        });
                      } catch(e){}
                      return origSend.apply(this, arguments);
                    };
                  }
                  var tentarEmDoc = function(doc) {
                    if (!doc) return;
                    doc.querySelectorAll('video, source, media-player').forEach(function(el){
                      var dur = (typeof el.duration === 'number' && isFinite(el.duration) && el.duration > 0) ? el.duration : -1;
                      if (el.src) send(el.src, false, dur);
                      if (el.currentSrc) send(el.currentSrc, false, dur);
                    });
                    doc.querySelectorAll(
                      'button[aria-label*="play" i], .play-button, .vds-play-button, [data-media-button], .jw-icon-display, .plyr__control--overlaid, .clappr-player, [class*="play"]'
                    ).forEach(function(b){ try { b.click(); } catch(e){} });
                    doc.querySelectorAll('iframe').forEach(function(ifr){
                      try { tentarEmDoc(ifr.contentDocument); } catch(e){}
                    });
                  };
                  tentarEmDoc(document);
                  setTimeout(function(){ tentarEmDoc(document); }, 700);
                  setTimeout(function(){ tentarEmDoc(document); }, 1800);
                  setTimeout(function(){ tentarEmDoc(document); }, 3500);
                  setTimeout(function(){ tentarEmDoc(document); }, 6000);
                  setTimeout(function(){ tentarEmDoc(document); }, 8500);
                } catch(e) {}
              })();
            """.trimIndent()

            fun simularToqueCentro() {
              runCatching {
                val agora = SystemClock.uptimeMillis()
                val down = MotionEvent.obtain(agora, agora, MotionEvent.ACTION_DOWN, 640f, 360f, 0)
                val up = MotionEvent.obtain(agora, agora + 45L, MotionEvent.ACTION_UP, 640f, 360f, 0)
                wv.dispatchTouchEvent(down)
                wv.dispatchTouchEvent(up)
                down.recycle()
                up.recycle()
              }
            }

            wv.webChromeClient = object : WebChromeClient() {
              override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
              ): Boolean = false
            }

            wv.webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
              ): Boolean {
                val urlStr = request?.url?.toString()?.lowercase().orEmpty()
                if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) return true
                return HOSTS_BLOQUEADOS.any { urlStr.contains(it) }
              }

              override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
              ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                val lower = reqUrl.lowercase()
                if (HOSTS_BLOQUEADOS.any { lower.contains(it) }) {
                  return WebResourceResponse("text/plain", "utf-8", null)
                }
                if (ehUrlStreamCandidata(reqUrl)) {
                  val headers = request?.requestHeaders.orEmpty()
                  val ref = headers["Referer"] ?: headers["referer"] ?: embedUrl
                  val ua = headers["User-Agent"] ?: headers["user-agent"] ?: uaWebView
                  avaliarCandidata(reqUrl, ref, ua)
                }
                return super.shouldInterceptRequest(view, request)
              }

              override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                view?.evaluateJavascript(scriptCaptura, null)
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript(scriptCaptura, null)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 750L)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 1900L)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 3500L)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 6000L)
              }
            }

            val originEmbed = Http.originDe(embedUrl) ?: BASE_MGEB_DIRETO
            val refererInicial = if (embedUrl.startsWith(BASE_LEG, ignoreCase = true)) "$BASE_LEG/" else "$originEmbed/"
            wv.loadUrl(embedUrl, mapOf("Referer" to refererInicial))

            cont.invokeOnCancellation {
              escopoVerificacao.launch(Dispatchers.Main.immediate) {
                runCatching {
                  wv.stopLoading()
                  wv.removeJavascriptInterface("MegaEmbedHook")
                  wv.loadUrl("about:blank")
                  removerWebViewOculta(wv)
                  wv.destroy()
                }
              }
            }
          }
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    } finally {
      withContext(NonCancellable + Dispatchers.Main.immediate) {
        runCatching {
          webViewRef?.let { wv ->
            wv.stopLoading()
            wv.removeJavascriptInterface("MegaEmbedHook")
            wv.loadUrl("about:blank")
            removerWebViewOculta(wv)
            wv.destroy()
          }
        }
        webViewRef = null
      }
    }
  }
}
