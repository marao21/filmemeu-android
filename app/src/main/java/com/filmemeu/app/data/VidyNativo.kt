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
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Extrator nativo para `vidy.st` sem exibir pagina web ao usuario:
 * 1) Tenta primeiro a API direta (`api.wecollege.net`) com decifragem `mvm1` e
 *    validacao real de manifesto + segmento HLS via `Fontes.verificar`;
 * 2) Mantem WebView oculta anexada a janela ativa apenas como fallback.
 */
object VidyNativo {

  private const val BASE_VIDY = "https://www.vidy.st"
  private const val API_VIDY = "https://api.wecollege.net"
  private const val DB_VIDY = "https://db.wecollege.net/3"
  private const val CACHE_TTL_MS = 10L * 60L * 1000L

  private val SERVIDORES_TIER_1 = listOf("phoenix", "chicago", "vegas", "portland", "dallas")
  private val SERVIDORES_TIER_2 = listOf("oakland", "reno", "austin", "atlanta", "miami", "boise", "nashville", "seattle")

  private val DUBLAGENS_NAO_INGLES = listOf(
    "hindi", "tamil", "telugu", "malayalam", "kannada", "bengali", "punjabi",
    "french", "german", "spanish", "italian", "turkish", "arabic"
  )

  private data class CacheVidy(val fontes: List<Fonte>, val salvoEmMs: Long)

  private data class MetadadosVidy(
    val title: String,
    val year: String?,
    val imdbId: String?,
    val totalSeasons: Int?
  )

  private data class CandidatoApiVidy(
    val servidor: String,
    val url: String,
    val quality: String,
    val type: String
  )

  private val mutex = Mutex()
  private val cache = ConcurrentHashMap<String, CacheVidy>()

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

  internal fun urlEmbedVidy(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    comPrefixoPt: Boolean = true
  ): String {
    val prefixo = if (comPrefixoPt) "$BASE_VIDY/pt" else BASE_VIDY
    return if (tipo == Tipo.FILME) {
      "$prefixo/movie/$id?autoplay=true"
    } else {
      "$prefixo/tv/$id/${temporada.coerceAtLeast(1)}/${episodio.coerceAtLeast(1)}?autoplay=true"
    }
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
      lower.contains(".m3u8?") ||
      lower.contains(".mp4?") ||
      lower.contains("type=m3u8") ||
      lower.contains("format=m3u8") ||
      lower.contains("/master.m3u8") ||
      lower.contains("/playlist.m3u8") ||
      lower.contains("/index.m3u8") ||
      lower.contains("mime=video") ||
      lower.contains("googlevideo.com/videoplayback") ||
      ((lower.contains("/hls/") || lower.contains("/stream/")) && !semQuery.endsWith(".html") && semQuery.endsWith(".txt")) ||
      (lower.contains("/hls/") && !semQuery.endsWith(".html"))
  }

  internal fun resolverIdiomaVidy(
    idiomasHls: List<String>,
    dicaIdioma: String?
  ): String {
    val ptHls = idiomasHls.firstOrNull { it.startsWith("pt", ignoreCase = true) }
    val enHls = idiomasHls.firstOrNull { it.startsWith("en", ignoreCase = true) }
    val dica = dicaIdioma?.trim()?.lowercase().orEmpty()
    return when {
      dica.startsWith("pt") -> ptHls ?: "pt-br"
      dica.startsWith("en") -> enHls ?: "en-us"
      ptHls != null -> ptHls
      enHls != null -> enHls
      else -> "orig"
    }
  }

  private fun imul(a: Long, b: Long): Long =
    ((a.toInt() * b.toInt()).toLong()) and 0xFFFFFFFFL

  private fun mix32(x: Long): Long {
    var v = x and 0xFFFFFFFFL
    v = v xor (v ushr 16)
    v = imul(v, 2246822507L)
    v = v xor (v ushr 13)
    v = imul(v, 3266489909L)
    return (v xor (v ushr 16)) and 0xFFFFFFFFL
  }

  private fun rotl32(e: Long, t: Int): Long {
    val k = t and 31
    val u = e and 0xFFFFFFFFL
    return if (k == 0) u else ((u shl k) or (u ushr (32 - k))) and 0xFFFFFFFFL
  }

  private fun decodificarBase64Url(texto: String): ByteArray? {
    val limpo = texto.trim()
      .replace('-', '+')
      .replace('_', '/')
      .replace("\r", "")
      .replace("\n", "")
    if (limpo.isEmpty()) return null
    val tabela = IntArray(128) { -1 }
    for (i in 0..25) tabela['A'.code + i] = i
    for (i in 0..25) tabela['a'.code + i] = 26 + i
    for (i in 0..9) tabela['0'.code + i] = 52 + i
    tabela['+'.code] = 62
    tabela['/'.code] = 63

    val semPad = limpo.trimEnd('=')
    val saida = ByteArray((semPad.length * 3) / 4)
    var outIdx = 0
    var acc = 0
    var bits = 0
    for (c in semPad) {
      val code = c.code
      if (code >= 128) return null
      val v = tabela[code]
      if (v < 0) return null
      acc = (acc shl 6) or v
      bits += 6
      if (bits >= 8) {
        bits -= 8
        saida[outIdx++] = ((acc ushr bits) and 0xFF).toByte()
      }
    }
    return if (outIdx == saida.size) saida else saida.copyOf(outIdx)
  }

  /** Decifra payload `text/plain` retornado por `api.wecollege.net/{srv}/sources`. */
  internal fun decifrarPayloadMvm1(
    cifradoBase64Url: String,
    seed: String,
    mediaId: Int
  ): String? {
    if (seed.isEmpty() || cifradoBase64Url.isBlank()) return null
    val bytesCifrados = decodificarBase64Url(cifradoBase64Url) ?: return null
    if (bytesCifrados.size < 4) return null

    var fnv = 2166136261L
    for (ch in seed) {
      fnv = imul(fnv xor ch.code.toLong(), 16777619L)
    }
    var s = mix32(mix32(fnv) xor mix32((mediaId.toLong() and 0xFFFFFFFFL) xor 2654435769L))
    val sparse = arrayOfNulls<Long>(61)
    for (i in 0 until 8) {
      val idx = (s % 61L).toInt()
      s = rotl32((s + 2654435769L) and 0xFFFFFFFFL, 7 + (i and 7))
      sparse[idx] = (s xor mix32(s)) and 0xFFFFFFFFL
      s = mix32((s + idx.toLong()) and 0xFFFFFFFFL)
    }
    var acc = mix32(2779096485L xor s)

    val saida = ByteArray(bytesCifrados.size)
    var pos = 0
    var step = 0L
    while (pos < bytesCifrados.size) {
      val d = (acc % 61L).toInt()
      val iv = sparse[d]
      val r = if (iv != null) 0xFFFFFFFFL else 0L
      val sx = (iv ?: 0L) xor imul(2654435769L, step + 1L)
      var l = ((acc xor sx) or (acc and sx and r)) and 0xFFFFFFFFL
      l = (rotl32((l + acc) and 0xFFFFFFFFL, d and 31) xor rotl32(acc, (imul(d.toLong(), 7L) and 31L).toInt())) and 0xFFFFFFFFL
      acc = mix32((l + 2654435769L) and 0xFFFFFFFFL)
      sparse[d] = acc

      for (k in 0 until 4) {
        if (pos >= bytesCifrados.size) break
        val keyByte = ((acc ushr (k * 8)) and 0xFFL).toInt()
        saida[pos] = (bytesCifrados[pos].toInt() xor keyByte).toByte()
        pos++
      }
      step++
    }

    val texto = String(saida, Charsets.UTF_8)
    return if (texto.startsWith("mvm1")) texto.substring(4) else null
  }

  private fun encodeUriComponent(valor: String): String =
    URLEncoder.encode(valor, "UTF-8").replace("+", "%20")

  private fun cabecalhosApiVidy(accept: String = "*/*"): Map<String, String> = mapOf(
    "User-Agent" to Http.UA,
    "Accept" to accept,
    "Accept-Language" to "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7",
    "Origin" to BASE_VIDY,
    "Referer" to "$BASE_VIDY/",
    "Sec-Fetch-Site" to "same-site",
    "Sec-Fetch-Mode" to "cors",
    "Sec-Fetch-Dest" to "empty"
  )

  private suspend fun buscarMetadadosVidy(tipo: Tipo, id: Int): MetadadosVidy? = withContext(Dispatchers.IO) {
    val rota = if (tipo == Tipo.FILME) "movie" else "tv"
    val jsonDb = runCatching {
      val req = Request.Builder()
        .url("$DB_VIDY/$rota/$id?append_to_response=external_ids&language=en")
        .header("User-Agent", Http.UA)
        .header("Accept", "application/json")
        .header("Origin", BASE_VIDY)
        .header("Referer", "$BASE_VIDY/")
        .build()
      Http.clienteSonda.newCall(req).execute().use { r ->
        if (!r.isSuccessful) return@use null
        val corpo = r.body?.string()?.trim().orEmpty()
        if (corpo.startsWith("{")) JSONObject(corpo) else null
      }
    }.getOrNull()

    if (jsonDb != null) {
      val titulo = if (tipo == Tipo.FILME) {
        jsonDb.optString("title").ifBlank { jsonDb.optString("original_title") }
      } else {
        jsonDb.optString("name").ifBlank { jsonDb.optString("original_name") }
      }.trim()
      val dataStr = if (tipo == Tipo.FILME) {
        jsonDb.optString("release_date")
      } else {
        jsonDb.optString("first_air_date")
      }
      val ano = dataStr.trim().take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
      val imdb = jsonDb.optJSONObject("external_ids")?.optString("imdb_id")
        ?.trim()?.takeIf { it.startsWith("tt") }
      val temps = jsonDb.optInt("number_of_seasons", 0).takeIf { it > 0 }
      if (titulo.isNotEmpty()) {
        return@withContext MetadadosVidy(
          title = titulo,
          year = ano,
          imdbId = imdb,
          totalSeasons = temps
        )
      }
    }

    val det = runCatching { Tmdb.detalhe(tipo, id) }.getOrNull() ?: return@withContext null
    val imdb = runCatching { Tmdb.imdbId(tipo, id) }.getOrNull()?.takeIf { it.startsWith("tt") }
    MetadadosVidy(
      title = det.titulo,
      year = det.ano?.toString(),
      imdbId = imdb,
      totalSeasons = null
    )
  }

  private fun montarUrlFontesServidor(
    servidor: String,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    meta: MetadadosVidy,
    seed: String
  ): String {
    val sb = StringBuilder("$API_VIDY/$servidor/sources?")
    sb.append("title=").append(encodeUriComponent(encodeUriComponent(meta.title)))
    sb.append("&mediaType=").append(if (tipo == Tipo.FILME) "movie" else "tv")
    meta.year?.let { sb.append("&year=").append(encodeUriComponent(it)) }
    sb.append("&tmdbId=").append(id)
    meta.imdbId?.let { sb.append("&imdbId=").append(encodeUriComponent(it)) }
    if (tipo.ehSerie) {
      sb.append("&seasonId=").append(temporada.coerceAtLeast(1))
      sb.append("&episodeId=").append(episodio.coerceAtLeast(1))
      meta.totalSeasons?.let { sb.append("&totalSeasons=").append(it) }
    }
    sb.append("&seed=").append(encodeUriComponent(seed))
    return sb.toString()
  }

  private fun buscarSeedVidy(id: Int): String? = runCatching {
    val b = Request.Builder().url("$API_VIDY/seed?mediaId=$id")
    cabecalhosApiVidy().forEach { (k, v) -> b.header(k, v) }
    Http.clienteSonda.newCall(b.build()).execute().use { r ->
      if (!r.isSuccessful) return@use null
      val corpo = r.body?.string()?.trim().orEmpty()
      if (!corpo.startsWith("{")) return@use null
      JSONObject(corpo).optString("seed").trim().takeIf { it.isNotEmpty() }
    }
  }.getOrNull()

  private fun consultarServidorVidy(
    servidor: String,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    meta: MetadadosVidy,
    seed: String
  ): List<CandidatoApiVidy> {
    val url = montarUrlFontesServidor(servidor, tipo, id, temporada, episodio, meta, seed)
    val textoCifrado = runCatching {
      val b = Request.Builder().url(url)
      cabecalhosApiVidy().forEach { (k, v) -> b.header(k, v) }
      Http.clienteSonda.newCall(b.build()).execute().use { r ->
        if (!r.isSuccessful) return@use null
        r.body?.string()?.trim()
      }
    }.getOrNull().orEmpty()

    if (textoCifrado.isEmpty()) return emptyList()
    val decifrado = decifrarPayloadMvm1(textoCifrado, seed, id) ?: return emptyList()
    val json = runCatching { JSONObject(decifrado) }.getOrNull() ?: return emptyList()
    val arr = json.optJSONArray("sources") ?: return emptyList()
    val saida = ArrayList<CandidatoApiVidy>(arr.length())
    for (i in 0 until arr.length()) {
      val item = arr.optJSONObject(i) ?: continue
      val srcUrl = item.optString("url").trim()
      if (!srcUrl.startsWith("http://") && !srcUrl.startsWith("https://")) continue
      val quality = item.optString("quality").trim()
      val type = item.optString("type").trim().lowercase()
      if (type == "dash" || srcUrl.substringBefore("?").lowercase().endsWith(".mpd")) continue
      val qLower = quality.lowercase()
      if (servidor == "austin" && DUBLAGENS_NAO_INGLES.any { qLower.contains(it) }) continue
      saida.add(CandidatoApiVidy(servidor = servidor, url = srcUrl, quality = quality, type = type))
    }
    return saida
  }

  private suspend fun tentarExtrairViaApiDireta(
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?,
    pararNaPrimeira: Boolean
  ): List<Fonte> = coroutineScope {
    val metaDeferred = async { buscarMetadadosVidy(tipo, id) }
    val seedDeferred = async(Dispatchers.IO) { buscarSeedVidy(id) }
    val meta = metaDeferred.await() ?: return@coroutineScope emptyList()
    val seed = seedDeferred.await() ?: return@coroutineScope emptyList()

    val encontradas = ArrayList<Fonte>()
    val urlsTestadas = HashSet<String>()
    val durMin = Fontes.duracaoMinimaPara(tipo)
    val durMax = Fontes.duracaoMaximaPara(tipo)

    suspend fun verificarLista(candidatos: List<CandidatoApiVidy>): Boolean {
      for (cand in candidatos) {
        if (!ignorarUrl.isNullOrBlank() && cand.url == ignorarUrl) continue
        if (tipo == Tipo.FILME && MegaEmbedNativo.ehUrlTrailer(cand.url)) continue
        if (!urlsTestadas.add(cand.url)) continue
        val ver = Fontes.verificarComFallbackReferer(
          url = cand.url,
          referersTentativa = listOf("$BASE_VIDY/", "$BASE_VIDY/pt", null),
          userAgent = Http.UA,
          verificarSegmentoHls = true,
          duracaoMinimaSegundos = durMin,
          duracaoMaximaSegundos = durMax
        )
        if (ver is Fontes.ResultadoVerificacao.Valida) {
          val idiomaFinal = resolverIdiomaVidy(ver.idiomasHls, "en-us")
          val fonte = Fonte(
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            url = ver.urlFinal,
            referer = ver.referer,
            nome = "Vidy",
            ehHls = ver.ehHls,
            idioma = idiomaFinal,
            idiomasEmbutidos = ver.idiomasHls,
            userAgent = ver.userAgentFinal ?: Http.UA
          )
          if (encontradas.none { it.url == fonte.url }) {
            encontradas.add(fonte)
          }
          if (pararNaPrimeira) return true
          if (encontradas.size >= 3) return true
        }
      }
      return false
    }

    val tier1 = SERVIDORES_TIER_1.map { srv ->
      async(Dispatchers.IO) {
        consultarServidorVidy(srv, tipo, id, temporada, episodio, meta, seed)
      }
    }.awaitAll().flatten()

    if (verificarLista(tier1)) {
      return@coroutineScope encontradas.sortedBy {
        if (it.idioma.startsWith("pt", ignoreCase = true)) 0 else 1
      }
    }

    if (pararNaPrimeira && encontradas.isNotEmpty()) {
      return@coroutineScope encontradas
    }

    val tier2 = SERVIDORES_TIER_2.map { srv ->
      async(Dispatchers.IO) {
        consultarServidorVidy(srv, tipo, id, temporada, episodio, meta, seed)
      }
    }.awaitAll().flatten()

    verificarLista(tier2)
    encontradas.distinctBy { it.url }.sortedBy {
      if (it.idioma.startsWith("pt", ignoreCase = true)) 0 else 1
    }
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

  suspend fun extrair(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    timeoutMs: Long = 14_000L
  ): Fonte? {
    val todas = extrairTodas(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl,
      pararNaPrimeira = true,
      timeoutMs = timeoutMs
    )
    return todas.firstOrNull { it.idioma.startsWith("pt", ignoreCase = true) }
      ?: todas.firstOrNull()
  }

  suspend fun extrairTodas(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    pararNaPrimeira: Boolean = false,
    timeoutMs: Long = 15_000L
  ): List<Fonte> {
    if (id <= 0) return emptyList()
    val chave = Fonte.chaveDe(tipo, id, temporada, episodio)
    val agora = System.currentTimeMillis()
    val emCache = cache[chave]
    if (emCache != null && (agora - emCache.salvoEmMs) <= CACHE_TTL_MS && emCache.fontes.isNotEmpty()) {
      val validas = ArrayList<Fonte>()
      val durMin = Fontes.duracaoMinimaPara(tipo)
      val durMax = Fontes.duracaoMaximaPara(tipo)
      for (f in emCache.fontes) {
        if (!ignorarUrl.isNullOrBlank() && f.url == ignorarUrl) continue
        val ver = Fontes.verificarComFallbackReferer(
          url = f.url,
          referersTentativa = listOf(f.referer, "$BASE_VIDY/", "$BASE_VIDY/pt", null),
          userAgent = f.userAgent,
          cookie = f.cookie,
          verificarSegmentoHls = true,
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
          if (pararNaPrimeira) return validas
        }
      }
      if (validas.isNotEmpty()) return validas
    }

    return mutex.withLock {
      val viaApi = runCatching {
        withTimeoutOrNull(timeoutMs.coerceAtLeast(10_000L)) {
          tentarExtrairViaApiDireta(
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            ignorarUrl = ignorarUrl,
            pararNaPrimeira = pararNaPrimeira
          )
        }
      }.getOrNull().orEmpty()

      if (viaApi.isNotEmpty()) {
        cache[chave] = CacheVidy(viaApi, System.currentTimeMillis())
        return@withLock viaApi
      }

      val appCtx = ctx.applicationContext
      val urlPt = urlEmbedVidy(tipo, id, temporada, episodio, comPrefixoPt = true)
      var encontradas = tentarCapturarViaWebView(
        appCtx = appCtx,
        embedUrl = urlPt,
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        ignorarUrl = ignorarUrl,
        timeoutMs = timeoutMs
      )
      if (encontradas.isEmpty()) {
        val urlRaiz = urlEmbedVidy(tipo, id, temporada, episodio, comPrefixoPt = false)
        encontradas = tentarCapturarViaWebView(
          appCtx = appCtx,
          embedUrl = urlRaiz,
          tipo = tipo,
          id = id,
          temporada = temporada,
          episodio = episodio,
          ignorarUrl = ignorarUrl,
          timeoutMs = 10_000L
        )
      }
      if (encontradas.isNotEmpty()) {
        cache[chave] = CacheVidy(encontradas, System.currentTimeMillis())
      }
      encontradas
    }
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
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?,
    timeoutMs: Long
  ): List<Fonte> {
    val escopoVerificacao = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var webViewRef: WebView? = null

    return try {
      val coletadas = withTimeoutOrNull(timeoutMs) {
        withContext(Dispatchers.Main) {
          suspendCancellableCoroutine<List<Fonte>> { cont ->
            val finalizado = AtomicBoolean(false)
            val testadas = Collections.synchronizedSet(HashSet<String>())
            val fontes = Collections.synchronizedList(ArrayList<Fonte>())
            val dicaIdiomaAtual = AtomicReference("")
            var tarefaEncerrar: Runnable? = null
            var webViewLocal: WebView? = null

            fun concluir() {
              if (finalizado.compareAndSet(false, true) && cont.isActive) {
                val copia = synchronized(fontes) {
                  fontes.distinctBy { it.url }.sortedBy { f ->
                    if (f.idioma.startsWith("pt", ignoreCase = true)) 0 else 1
                  }
                }
                cont.resume(copia)
              }
            }

            fun agendarEncerramento(atrasoMs: Long) {
              val wv = webViewLocal ?: return
              tarefaEncerrar?.let { wv.removeCallbacks(it) }
              val r = Runnable { concluir() }
              tarefaEncerrar = r
              wv.postDelayed(r, atrasoMs)
            }

            fun avaliarCandidata(
              candidataUrl: String,
              refererCandidato: String?,
              uaCandidato: String?,
              dicaIdioma: String?,
              forcarAceiteUrl: Boolean = false
            ) {
              if (finalizado.get()) return
              val urlLimpa = candidataUrl.trim()
              if (!urlLimpa.startsWith("http://") && !urlLimpa.startsWith("https://")) return
              val lowerLimpa = urlLimpa.lowercase()
              if (HOSTS_BLOQUEADOS.any { lowerLimpa.contains(it) }) return
              if (!forcarAceiteUrl && !ehUrlStreamCandidata(urlLimpa)) return
              if (tipo == Tipo.FILME && MegaEmbedNativo.ehUrlTrailer(urlLimpa)) return
              if (!ignorarUrl.isNullOrBlank() && urlLimpa == ignorarUrl) return
              if (!testadas.add(urlLimpa)) return

              val refFinal = refererCandidato?.takeIf { it.startsWith("http") } ?: embedUrl
              val uaFinal = uaCandidato?.takeIf { it.isNotBlank() } ?: Http.UA
              val cookieFinal = lerCookiesParaUrls(urlLimpa, refFinal, embedUrl)
              val dicaSnapshot = dicaIdioma?.takeIf { it.isNotBlank() } ?: dicaIdiomaAtual.get()

              escopoVerificacao.launch {
                val ver = Fontes.verificarComFallbackReferer(
                  url = urlLimpa,
                  referersTentativa = listOf(refFinal, embedUrl, "$BASE_VIDY/", "$BASE_VIDY/pt", null),
                  userAgent = uaFinal,
                  cookie = cookieFinal,
                  verificarSegmentoHls = true,
                  duracaoMinimaSegundos = Fontes.duracaoMinimaPara(tipo),
                  duracaoMaximaSegundos = Fontes.duracaoMaximaPara(tipo)
                )
                if (ver is Fontes.ResultadoVerificacao.Valida) {
                  val idiomaFinal = resolverIdiomaVidy(ver.idiomasHls, dicaSnapshot)
                  val fonte = Fonte(
                    tipo = tipo,
                    id = id,
                    temporada = temporada,
                    episodio = episodio,
                    url = ver.urlFinal,
                    referer = ver.referer,
                    nome = "Vidy",
                    ehHls = ver.ehHls,
                    idioma = idiomaFinal,
                    idiomasEmbutidos = ver.idiomasHls,
                    userAgent = ver.userAgentFinal ?: uaFinal,
                    cookie = cookieFinal
                  )
                  var temPtEOutro = false
                  var temMultiAudio = false
                  synchronized(fontes) {
                    if (fontes.none { it.url == fonte.url }) {
                      fontes.add(fonte)
                    }
                    val temPt = fontes.any {
                      it.idioma.startsWith("pt", ignoreCase = true) ||
                        it.idiomasEmbutidos.any { l -> l.startsWith("pt", ignoreCase = true) }
                    }
                    val temOutro = fontes.any {
                      !it.idioma.startsWith("pt", ignoreCase = true) ||
                        it.idiomasEmbutidos.any { l -> !l.startsWith("pt", ignoreCase = true) }
                    }
                    temPtEOutro = temPt && temOutro
                    temMultiAudio = fonte.idiomasEmbutidos.size > 1
                  }
                  webViewLocal?.post {
                    if (!finalizado.get()) {
                      if (temPtEOutro) {
                        agendarEncerramento(600L)
                      } else if (temMultiAudio) {
                        agendarEncerramento(1_600L)
                      } else {
                        agendarEncerramento(4_500L)
                      }
                    }
                  }
                }
              }
            }

            val atividade = MovFlixApp.atividadeEmPrimeiroPlano()
            val wv = runCatching { WebView(atividade ?: appCtx) }.getOrNull()
            if (wv == null) {
              concluir()
              return@suspendCancellableCoroutine
            }
            webViewRef = wv
            webViewLocal = wv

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
              fun onMediaUrl(url: String?, ref: String?, langHint: String?, forcar: Boolean) {
                if (!url.isNullOrBlank()) {
                  avaliarCandidata(
                    candidataUrl = url,
                    refererCandidato = ref ?: embedUrl,
                    uaCandidato = uaWebView,
                    dicaIdioma = langHint,
                    forcarAceiteUrl = forcar
                  )
                }
              }

              @JavascriptInterface
              fun onLangHint(langHint: String?) {
                if (!langHint.isNullOrBlank()) {
                  dicaIdiomaAtual.set(langHint.trim().lowercase())
                }
              }
            }

            runCatching {
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
            }
            wv.addJavascriptInterface(jsHook, "VidyHook")
            anexarWebViewOculta(wv, atividade)

            val scriptCaptura = """
              (function(){
                try {
                  var inferirIdiomaTexto = function(txt) {
                    var t = (txt || '').toLowerCase();
                    if (!t || t.length > 48) return '';
                    if (t.indexOf('portugu') >= 0 || t.indexOf('dubl') >= 0 || /\bpt(?:-?br)?\b/.test(t) || /\bbrasil\b/.test(t)) return 'pt-br';
                    if (t.indexOf('ingl') >= 0 || t.indexOf('english') >= 0 || t.indexOf('legend') >= 0 || /\bsub(?:s|titled|title)?\b/.test(t) || /\ben(?:-?us)?\b/.test(t)) return 'en-us';
                    return '';
                  };
                  var enviar = window.__vidySend || function(u, lang, forcar){
                    if (typeof u === 'string' && u.indexOf('http') === 0 && window.VidyHook) {
                      window.VidyHook.onMediaUrl(u, window.location.href, lang || window.__vidyLang || '', !!forcar);
                    }
                  };
                  window.__vidySend = enviar;
                  var extrairUrlsTexto = function(txt, reqUrl) {
                    if (!txt || typeof txt !== 'string') return;
                    var t = txt.trim();
                    if (t.indexOf('#EXTM3U') === 0 && reqUrl) {
                      enviar(reqUrl, window.__vidyLang || '', true);
                    }
                    var re = /https?:\\?\/\\?\/[^"'\s<>\\]+\.(?:m3u8|mp4|txt)(?:\?[^"'\s<>\\]*)?/gi;
                    var m;
                    while ((m = re.exec(t)) !== null) {
                      enviar(m[0].replace(/\\\//g, '/'), window.__vidyLang || '', false);
                    }
                  };
                  if (!window.__vidyHooked) {
                    window.__vidyHooked = true;
                    window.__vidyLang = '';
                    var origFetch = window.fetch;
                    if (origFetch) {
                      window.fetch = function(input) {
                        var u = typeof input === 'string' ? input : (input && input.url);
                        try { enviar(u, window.__vidyLang || '', false); } catch(e){}
                        var p = origFetch.apply(this, arguments);
                        try {
                          p.then(function(res){
                            try {
                              var ct = (res.headers && res.headers.get('content-type') || '').toLowerCase();
                              if (ct.indexOf('mpegurl') >= 0 || ct.indexOf('video/') >= 0) {
                                enviar(res.url || u, window.__vidyLang || '', true);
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
                      this.__vidyUrl = u;
                      try { enviar(u, window.__vidyLang || '', false); } catch(e){}
                      return origOpen.apply(this, arguments);
                    };
                    var origSend = XMLHttpRequest.prototype.send;
                    XMLHttpRequest.prototype.send = function() {
                      try {
                        this.addEventListener('load', function(){
                          try {
                            if (typeof this.responseText === 'string') {
                              extrairUrlsTexto(this.responseText, this.responseURL || this.__vidyUrl);
                            }
                          } catch(e){}
                        });
                      } catch(e){}
                      return origSend.apply(this, arguments);
                    };
                  }
                  var tentarPlayEmDoc = function(doc) {
                    if (!doc) return;
                    doc.querySelectorAll('video, source, media-player').forEach(function(el){
                      if (el.src) enviar(el.src, window.__vidyLang || '', false);
                      if (el.currentSrc) enviar(el.currentSrc, window.__vidyLang || '', false);
                    });
                    doc.querySelectorAll(
                      'button[aria-label*="play" i], .play-button, .vds-play-button, .jw-icon-display, .plyr__control--overlaid, [class*="play"]'
                    ).forEach(function(b){ try { b.click(); } catch(e){} });
                    doc.querySelectorAll('iframe').forEach(function(ifr){
                      try { tentarPlayEmDoc(ifr.contentDocument); } catch(e){}
                    });
                  };
                  var clicarIdiomaEmDoc = function(doc, alvoLang) {
                    if (!doc) return false;
                    var candidatos = Array.from(doc.querySelectorAll(
                      'button, a, [role="button"], li, .tab, .server-item, div[class*="lang"], div[class*="audio"], div[class*="btn"], div[class*="option"], span[class*="lang"], span[class*="btn"], [onclick], [data-lang]'
                    ));
                    for (var i = 0; i < candidatos.length; i++) {
                      var el = candidatos[i];
                      var txt = (el.innerText || el.textContent || el.getAttribute('title') || el.getAttribute('aria-label') || el.getAttribute('data-lang') || '').trim();
                      if (inferirIdiomaTexto(txt) === alvoLang) {
                        window.__vidyLang = alvoLang;
                        if (window.VidyHook) window.VidyHook.onLangHint(alvoLang);
                        try { el.click(); } catch(e){}
                        return true;
                      }
                    }
                    var ifrs = doc.querySelectorAll('iframe');
                    for (var j = 0; j < ifrs.length; j++) {
                      try {
                        if (clicarIdiomaEmDoc(ifrs[j].contentDocument, alvoLang)) return true;
                      } catch(e){}
                    }
                    return false;
                  };
                  var clicarIdioma = function(alvoLang) {
                    return clicarIdiomaEmDoc(document, alvoLang);
                  };
                  tentarPlayEmDoc(document);
                  setTimeout(function(){
                    clicarIdioma('pt-br');
                    tentarPlayEmDoc(document);
                  }, 750);
                  setTimeout(function(){
                    if (!window.__vidyLang) clicarIdioma('pt-br');
                    tentarPlayEmDoc(document);
                  }, 1750);
                  setTimeout(function(){
                    if (clicarIdioma('en-us')) {
                      setTimeout(function(){ tentarPlayEmDoc(document); }, 450);
                    }
                  }, 3100);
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
                  avaliarCandidata(reqUrl, ref, ua, dicaIdiomaAtual.get())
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
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 850L)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 2100L)
                view?.postDelayed({ if (!finalizado.get()) simularToqueCentro() }, 3800L)
              }
            }

            wv.loadUrl(embedUrl, mapOf("Referer" to "$BASE_VIDY/pt"))

            cont.invokeOnCancellation {
              escopoVerificacao.launch(Dispatchers.Main.immediate) {
                runCatching {
                  tarefaEncerrar?.let { wv.removeCallbacks(it) }
                  wv.stopLoading()
                  wv.removeJavascriptInterface("VidyHook")
                  wv.loadUrl("about:blank")
                  removerWebViewOculta(wv)
                  wv.destroy()
                }
              }
            }
          }
        }
      }
      coletadas.orEmpty()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    } finally {
      withContext(NonCancellable + Dispatchers.Main.immediate) {
        runCatching {
          webViewRef?.let { wv ->
            wv.stopLoading()
            wv.removeJavascriptInterface("VidyHook")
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
