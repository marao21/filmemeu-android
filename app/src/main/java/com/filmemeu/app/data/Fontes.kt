package com.filmemeu.app.data

import com.filmemeu.app.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject

/**
 * Onde o video de cada titulo e encontrado.
 *
 * A origem (`playerflix.ink`) passou a ocultar o `WatchPlay` em diversos titulos,
 * listando apenas players com desafio Cloudflare ou scripts ofuscados, enquanto o
 * proprio `v2.watchplay.shop` continua ativo e entregando `.m3u8` diretamente.
 *
 * Consultamos em paralelo e sem travar em servidores com bloqueio:
 *  - WatchPlay direto (`v2.watchplay.shop`) + qualquer URL de WatchPlay informada
 *    pela origem;
 *  - VIP Player (`embedplayer2.xyz` ou fallback pelo hash `/video/<id>`);
 *  - Blogger (`blogger.com/video.g`), muito usado em animes e series com MP4 direto;
 *  - OK.ru (`ok.ru/videoembed/<id>`), essencial em doramas e series internacionais.
 *
 * Cada candidato passa por conferencia real (`verificar`) com retentativa antes de ir ao player.
 */
object Fontes {

  private const val ORIGEM = "https://playerflix.ink"
  private const val WATCHPLAY_BASE = "https://v2.watchplay.shop"
  private const val VIP_BASE = "https://embedplayer2.xyz"
  const val DURACAO_MINIMA_FILME_SEG = 30 * 60 // 30 minutos (bloqueia trailers em filmes)
  const val DURACAO_MAXIMA_FILME_SEG = 6 * 3600 // 6 horas (bloqueia videos decoy de 10:00:00 / tela preta)

  fun duracaoMinimaPara(tipo: Tipo): Int =
    if (tipo == Tipo.FILME) DURACAO_MINIMA_FILME_SEG else 0

  fun duracaoMaximaPara(tipo: Tipo): Int =
    if (tipo == Tipo.FILME) DURACAO_MAXIMA_FILME_SEG else 0

  /** O endereco da pagina do player, que a origem usa para liberar. */
  private fun refererDaOrigem(tipo: Tipo, id: Int, temporada: Int, episodio: Int): String =
    if (tipo.ehSerie) "$ORIGEM/serie/$id/$temporada/$episodio" else "$ORIGEM/filme/$id"

  private fun urlWatchPlayDireta(tipo: Tipo, id: Int, temporada: Int, episodio: Int): String =
    if (tipo.ehSerie) "$WATCHPLAY_BASE/tvshow/$id/$temporada/$episodio"
    else "$WATCHPLAY_BASE/movie/$id"

  /** Um player que a origem conhece para este titulo. */
  private data class Opcao(
    val nome: String,
    val embed: String,
    val idioma: String,
    val id: String = "",
    val embedId: String = ""
  )

  /** Um endereco de video, o referer e o idioma detectado. */
  private data class Achado(
    val url: String,
    val referer: String?,
    val idioma: String = "pt-br"
  )

  /** Resultado da conferencia real do endereco antes de entregar ao player. */
  sealed class ResultadoVerificacao {
    data class Valida(
      val urlFinal: String,
      val referer: String?,
      val ehHls: Boolean,
      val idiomasHls: List<String> = emptyList(),
      val userAgentFinal: String? = null
    ) : ResultadoVerificacao()

    data class Invalida(val motivo: String) : ResultadoVerificacao()
  }

  private fun pareceBloqueioOuHtml(texto: String): Boolean {
    if (texto.isBlank()) return true
    return texto.contains("Just a moment", ignoreCase = true) ||
      texto.contains("cf-browser-verification", ignoreCase = true) ||
      texto.contains("challenge-platform", ignoreCase = true) ||
      texto.contains("_cf_chl_opt", ignoreCase = true) ||
      texto.contains("<title>Verificação</title>", ignoreCase = true) ||
      texto.contains("<title>Error</title>", ignoreCase = true)
  }

  private suspend fun <T> tentar(vezes: Int = 2, bloco: suspend () -> T): T? {
    var ultimoErro: Throwable? = null
    repeat(vezes.coerceAtLeast(1)) { tentativa ->
      val res = runCatching { bloco() }
      if (res.isSuccess) return res.getOrNull()
      ultimoErro = res.exceptionOrNull()
      if (tentativa < vezes - 1) delay(280L * (tentativa + 1))
    }
    if (ultimoErro != null) return null
    return null
  }

  /**
   * Procura uma fonte que abra de verdade, e devolve a primeira que passar
   * na conferencia de conteudo (inicio rapido).
   */
  suspend fun procurar(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null
  ): Fonte? = buscarFontes(
    tipo = tipo,
    id = id,
    temporada = temporada,
    episodio = episodio,
    ignorarUrl = ignorarUrl,
    pararNaPrimeira = true
  ).firstOrNull()

  /**
   * Procura TODAS as fontes validas (espelhos de backup e idiomas diferentes como
   * Dublado vs Original/Ingles) para failover sem queda e troca de audio no player.
   */
  suspend fun procurarTodas(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    aoEncontrar: suspend (List<Fonte>) -> Unit = {}
  ): List<Fonte> = buscarFontes(
    tipo = tipo,
    id = id,
    temporada = temporada,
    episodio = episodio,
    ignorarUrl = ignorarUrl,
    pararNaPrimeira = false,
    aoEncontrar = aoEncontrar
  )

  suspend fun procurarMegaEmbed(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null,
    preferirLegendado: Boolean = false
  ): Fonte? {
    val ctx = com.filmemeu.app.MovFlixApp.instancia ?: return null
    return MegaEmbedNativo.extrair(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl,
      preferirLegendado = preferirLegendado
    )
  }

  suspend fun procurarMegaEmbedTodas(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null
  ): List<Fonte> {
    val ctx = com.filmemeu.app.MovFlixApp.instancia ?: return emptyList()
    return MegaEmbedNativo.extrairTodas(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl
    )
  }

  suspend fun procurarVidy(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null
  ): Fonte? {
    val ctx = com.filmemeu.app.MovFlixApp.instancia ?: return null
    return VidyNativo.extrair(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl
    )
  }

  suspend fun procurarVidyTodas(
    tipo: Tipo,
    id: Int,
    temporada: Int = 1,
    episodio: Int = 1,
    ignorarUrl: String? = null
  ): List<Fonte> {
    val ctx = com.filmemeu.app.MovFlixApp.instancia ?: return emptyList()
    return VidyNativo.extrairTodas(
      ctx = ctx,
      tipo = tipo,
      id = id,
      temporada = temporada,
      episodio = episodio,
      ignorarUrl = ignorarUrl
    )
  }

  private suspend fun buscarFontes(
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    ignorarUrl: String?,
    pararNaPrimeira: Boolean,
    aoEncontrar: suspend (List<Fonte>) -> Unit = {}
  ): List<Fonte> = coroutineScope {
    val referer = refererDaOrigem(tipo, id, temporada, episodio)
    val urlWpDireta = urlWatchPlayDireta(tipo, id, temporada, episodio)

    val tentativas = if (pararNaPrimeira) 1 else 2

    val opcoesDeferred = async {
      tentar(tentativas) { listar(tipo, id, temporada, episodio, referer) }.orEmpty()
    }
    val watchPlayDiretoDeferred = async {
      tentar(tentativas) { doWatchPlay(urlWpDireta, idiomaPadrao = "pt-br") }.orEmpty()
    }

    val encontradas = ArrayList<Fonte>()
    val testados = HashSet<String>()

    suspend fun validarEColetar(
      nomeServidor: String,
      idiomaFallback: String,
      candidatos: List<Achado>
    ): Boolean {
      val idiomasColetados = HashSet<String>()
      for (saida in candidatos) {
        if (!ignorarUrl.isNullOrBlank() && saida.url == ignorarUrl) continue
        val idiomaPrevio = saida.idioma.ifBlank { idiomaFallback }.ifBlank { "pt-br" }
        val chavePrevia = if (idiomaPrevio.startsWith("pt", ignoreCase = true)) {
          "pt"
        } else {
          "alt_${idiomaPrevio.lowercase()}"
        }
        if (!pararNaPrimeira && chavePrevia in idiomasColetados) continue
        if (!testados.add(saida.url)) continue
        val ver = verificar(
          url = saida.url,
          referer = saida.referer,
          duracaoMinimaSegundos = duracaoMinimaPara(tipo),
          duracaoMaximaSegundos = duracaoMaximaPara(tipo)
        )
        if (ver is ResultadoVerificacao.Valida) {
          val idiomaFinal = idiomaPrevio
          val chaveFinal = if (idiomaFinal.startsWith("pt", ignoreCase = true)) {
            "pt"
          } else {
            "alt_${idiomaFinal.lowercase()}"
          }
          val f = Fonte(
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = episodio,
            url = ver.urlFinal,
            referer = ver.referer,
            nome = nomeServidor,
            ehHls = ver.ehHls,
            idioma = idiomaFinal,
            idiomasEmbutidos = ver.idiomasHls
          )
          if (pararNaPrimeira) {
            encontradas.add(f)
            return true
          }
          if (idiomasColetados.add(chaveFinal)) {
            encontradas.add(f)
          }
        }
      }
      return false
    }

    // No inicio rapido (pararNaPrimeira), testa imediatamente o WatchPlay direto sem bloquear na origem.
    if (pararNaPrimeira) {
      val diretos = watchPlayDiretoDeferred.await()
      if (validarEColetar("WatchPlay", "pt-br", diretos)) {
        opcoesDeferred.cancel()
        return@coroutineScope encontradas
      }
    }

    val opcoes = opcoesDeferred.await()

    // 1) WatchPlay informado pela origem e WatchPlay direto (`v2.watchplay.shop`).
    val watchPlayDaOrigem = opcoes.filter { ehWatchPlay(it) }
    for (opcao in watchPlayDaOrigem) {
      val candidatos = if (mesmoCaminhoWatchPlay(opcao.embed, urlWpDireta)) {
        watchPlayDiretoDeferred.await()
      } else {
        tentar(tentativas) {
          doWatchPlay(opcao.embed, idiomaPadrao = normalizarIdioma(opcao.idioma))
        }.orEmpty()
      }
      val encerrou = validarEColetar(
        nomeServidor = opcao.nome.ifBlank { "WatchPlay" },
        idiomaFallback = normalizarIdioma(opcao.idioma),
        candidatos = candidatos
      )
      if (encerrou) return@coroutineScope encontradas
    }

    if (!pararNaPrimeira) {
      validarEColetar("WatchPlay", "pt-br", watchPlayDiretoDeferred.await())
    }

    // 2) Demais servidores listados pela origem (priorizando audio em portugues,
    //    depois outros idiomas; servidores VIP Player, Blogger e OK.ru).
    val ordenadas = opcoes
      .filterNot { ehWatchPlay(it) }
      .filter { ehVipPlayer(it) || ehBlogger(it) || ehOkRu(it) }
      .sortedWith(
        compareBy<Opcao> { prioridadeIdioma(it.idioma) }
          .thenBy { prioridadeServidor(it) }
      )

    if (pararNaPrimeira) {
      for (opcao in ordenadas) {
        val candidatos = extrairCandidatosServidor(opcao)
        if (validarEColetar(nomeLimpo(opcao), normalizarIdioma(opcao.idioma), candidatos)) {
          return@coroutineScope encontradas
        }
      }
      // 3) Fallback nativo via MegaEmbed (mgeb.space dublado / nhdapi legendado) e Vidy.st.
      val mega = procurarMegaEmbed(tipo, id, temporada, episodio, ignorarUrl)
      if (mega != null) {
        encontradas.add(mega)
      } else {
        procurarVidy(tipo, id, temporada, episodio, ignorarUrl)?.let { vidyFonte ->
          encontradas.add(vidyFonte)
        }
      }
    } else {
      val lotes = ordenadas.map { opcao ->
        async {
          opcao to extrairCandidatosServidor(opcao)
        }
      }.awaitAll()

      for ((opcao, candidatos) in lotes) {
        validarEColetar(nomeLimpo(opcao), normalizarIdioma(opcao.idioma), candidatos)
      }
      if (encontradas.isNotEmpty()) {
        aoEncontrar(ordenarFontesPrioridade(encontradas.toList()))
      }
      val temPortuguesInicial = possuiPortugues(encontradas)
      val temInglesInicial = possuiInglesOuOriginal(encontradas)
      if (encontradas.isEmpty() || !temPortuguesInicial || !temInglesInicial) {
        // Completa idiomas ausentes (PT ou Ingles/Original) passando primeiro pelo MegaEmbed.
        var adicionouMega = false
        procurarMegaEmbedTodas(tipo, id, temporada, episodio, ignorarUrl).forEach { mega ->
          if (encontradas.none { it.url == mega.url }) {
            encontradas.add(mega)
            adicionouMega = true
          }
        }
        if (adicionouMega) {
          aoEncontrar(ordenarFontesPrioridade(encontradas.toList()))
        }
      }
      val temPortuguesAposMega = possuiPortugues(encontradas)
      val temInglesAposMega = possuiInglesOuOriginal(encontradas)
      if (encontradas.isEmpty() || !temPortuguesAposMega || !temInglesAposMega) {
        var adicionouVidy = false
        procurarVidyTodas(tipo, id, temporada, episodio, ignorarUrl).forEach { vidyFonte ->
          if (encontradas.none { it.url == vidyFonte.url }) {
            encontradas.add(vidyFonte)
            adicionouVidy = true
          }
        }
        if (adicionouVidy) {
          aoEncontrar(ordenarFontesPrioridade(encontradas.toList()))
        }
      }
    }

    ordenarFontesPrioridade(encontradas)
  }

  private suspend fun extrairCandidatosServidor(opcao: Opcao): List<Achado> = try {
    val idiomaOp = normalizarIdioma(opcao.idioma)
    when {
      ehVipPlayer(opcao) -> doVipComFallback(opcao, idiomaOp)
      ehBlogger(opcao) -> doBlogger(opcao.embed, idiomaOp)
      ehOkRu(opcao) -> doOkRu(opcao.embed, idiomaOp)
      else -> emptyList()
    }
  } catch (_: Exception) {
    emptyList()
  }

  private fun nomeLimpo(o: Opcao): String = when {
    ehOkRu(o) -> "OK.ru"
    ehBlogger(o) -> "Blogger"
    ehVipPlayer(o) -> "VIP Player"
    else -> o.nome.ifBlank { "Servidor" }
  }

  private fun normalizarIdioma(raw: String?): String {
    val norm = raw?.trim()?.lowercase().orEmpty()
    return when {
      norm.isEmpty() -> "pt-br"
      norm.startsWith("pt") || norm.contains("dub") -> "pt-br"
      norm.startsWith("en") -> "en-us"
      norm.contains("leg") || norm.contains("orig") -> "orig"
      else -> norm
    }
  }

  private fun ehWatchPlay(o: Opcao): Boolean =
    o.id.equals("watchplay", ignoreCase = true) ||
      o.nome.equals("WatchPlay", ignoreCase = true) ||
      o.embed.contains("watchplay.", ignoreCase = true)

  private fun mesmoCaminhoWatchPlay(a: String, b: String): Boolean {
    val normA = a.substringAfter("://").substringAfter("/").trimEnd('/')
    val normB = b.substringAfter("://").substringAfter("/").trimEnd('/')
    return normA.equals(normB, ignoreCase = true)
  }

  private fun ehVipPlayer(o: Opcao): Boolean =
    o.id.equals("embedplayer", ignoreCase = true) ||
      o.nome.equals("VIP Player", ignoreCase = true) ||
      o.embed.contains("embedplayer", ignoreCase = true) ||
      CODIGO_VIP.containsMatchIn(o.embed)

  private fun ehBlogger(o: Opcao): Boolean =
    o.id.equals("blogger", ignoreCase = true) ||
      o.nome.equals("Blogger", ignoreCase = true) ||
      o.embed.contains("blogger.com/video.g", ignoreCase = true)

  private fun ehOkRu(o: Opcao): Boolean =
    o.embed.contains("ok.ru/videoembed", ignoreCase = true) ||
      o.embed.contains("odnoklassniki.ru/videoembed", ignoreCase = true) ||
      o.nome.contains("ok.ru", ignoreCase = true)

  internal fun possuiPortugues(lista: List<Fonte>): Boolean = lista.any {
    it.idioma.trim().lowercase().startsWith("pt") ||
      it.idiomasEmbutidos.any { l -> l.trim().lowercase().startsWith("pt") }
  }

  internal fun possuiInglesOuOriginal(lista: List<Fonte>): Boolean = lista.any {
    val n = it.idioma.trim().lowercase()
    n.startsWith("en") || n.contains("orig") || n.contains("leg") ||
      it.idiomasEmbutidos.any { l ->
        val ln = l.trim().lowercase()
        ln.startsWith("en") || ln.contains("orig") || ln.contains("leg")
      }
  }

  private fun prioridadeIdioma(idioma: String): Int {
    val norm = idioma.trim().lowercase()
    return when {
      norm.startsWith("pt") -> 0
      norm.isEmpty() -> 1
      else -> 2
    }
  }

  internal fun prioridadeNomeServidor(nome: String?): Int = when {
    nome.equals("WatchPlay", ignoreCase = true) -> 0
    nome.equals("OK.ru", ignoreCase = true) -> 1
    nome.equals("VIP Player", ignoreCase = true) -> 1
    nome.equals("Blogger", ignoreCase = true) -> 1
    nome.equals("MegaEmbed", ignoreCase = true) -> 2
    nome.equals("Vidy", ignoreCase = true) -> 4
    else -> 3
  }

  internal fun ordenarFontesPrioridade(fontes: List<Fonte>): List<Fonte> =
    fontes.sortedWith(
      compareBy<Fonte> { prioridadeIdioma(it.idioma) }
        .thenBy { prioridadeNomeServidor(it.nome) }
    )

  private fun prioridadeServidor(o: Opcao): Int = when {
    ehVipPlayer(o) -> 0
    ehOkRu(o) -> 1
    ehBlogger(o) -> 2
    else -> 3
  }

  /** Os players que a origem conhece para este titulo. */
  private suspend fun listar(
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    referer: String
  ): List<Opcao> {
    val serie = tipo.ehSerie
    val endereco = ORIGEM + "/inc/Ajax.php" +
      "?type=" + (if (serie) "tv" else "movie") +
      "&id=" + id +
      "&season=" + (if (serie) temporada.toString() else "null") +
      "&episode=" + (if (serie) episodio.toString() else "null")

    val corpo = Http.texto(
      endereco,
      mapOf(
        "accept" to "*/*",
        "referer" to referer,
        "x-requested-with" to "XMLHttpRequest"
      ),
      usarSonda = true
    )
    if (!corpo.trimStart().startsWith("{")) return emptyList()

    val opcoes = JSONObject(corpo)
      .optJSONObject("data")
      ?.optJSONArray("options")
      ?: return emptyList()

    return (0 until opcoes.length()).mapNotNull { i ->
      val o = opcoes.optJSONObject(i) ?: return@mapNotNull null
      val embed = o.optString("embed")
      val nome = o.optString("label")
      if (embed.isBlank() || nome.isBlank()) null
      else Opcao(
        nome = nome,
        embed = embed,
        idioma = o.optString("lang"),
        id = o.optString("id"),
        embedId = o.optString("embed_id")
      )
    }
  }

  /**
   * WatchPlay: o endereco esta escrito na propria pagina do player.
   */
  private suspend fun doWatchPlay(
    embed: String,
    idiomaPadrao: String = "pt-br"
  ): List<Achado> = withContext(Dispatchers.IO) {
    val pedido = Request.Builder()
      .url(embed)
      .header("user-agent", Http.UA)
      .header("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
      .header("referer", "$ORIGEM/")
      .build()

    Http.clienteSonda.newCall(pedido).execute().use { r ->
      if (!r.isSuccessful) return@use emptyList()
      val pagina = r.body?.string() ?: return@use emptyList()
      if (pareceBloqueioOuHtml(pagina)) return@use emptyList()
      val refFinal = r.request.url.toString()

      val achados = ArrayList<Achado>()
      val vistos = HashSet<String>()

      DUBLADO.findAll(pagina).forEach { m ->
        m.groupValues.getOrNull(1)
          ?.replace("\\/", "/")?.trim()
          ?.takeIf { it.startsWith("http") && vistos.add(it) }
          ?.let { achados.add(Achado(url = it, referer = refFinal, idioma = "pt-br")) }
      }

      LEGENDADO.findAll(pagina).forEach { m ->
        m.groupValues.getOrNull(1)
          ?.replace("\\/", "/")?.trim()
          ?.takeIf { it.startsWith("http") && vistos.add(it) }
          ?.let { achados.add(Achado(url = it, referer = refFinal, idioma = "en-us")) }
      }

      QUALQUER.findAll(pagina).forEach { m ->
        m.groupValues.getOrNull(1)
          ?.replace("\\/", "/")?.trim()
          ?.takeIf { it.startsWith("http") && vistos.add(it) }
          ?.let { achados.add(Achado(url = it, referer = refFinal, idioma = idiomaPadrao)) }
      }

      achados
    }
  }

  private val DUBLADO = Regex(
    "window\\.MyPlayerAudio\\s*=\\s*[\"']Dublado[\"'][\\s\\S]*?(?:url|file)\\s*:\\s*[\"'](https?:\\\\?/\\\\?/[^\"']+)[\"']"
  )
  private val LEGENDADO = Regex(
    "window\\.MyPlayerAudio\\s*=\\s*[\"'](?:Legendado|Original|Ingl[eê]s)[\"'][\\s\\S]*?(?:url|file)\\s*:\\s*[\"'](https?:\\\\?/\\\\?/[^\"']+)[\"']",
    RegexOption.IGNORE_CASE
  )
  private val QUALQUER = Regex(
    "(?:url|file)\\s*:\\s*[\"'](https?:\\\\?/\\\\?/[^\"']+\\.(?:m3u8|mp4)[^\"']*)[\"']"
  )
  private val CODIGO_VIP = Regex("/video/([a-f0-9]+)", RegexOption.IGNORE_CASE)
  private val URL_GOOGLEVIDEO = Regex(
    "https://[^\"'\\\\\\s]+googlevideo\\.com/videoplayback[^\"'\\\\\\s]+"
  )
  private val ITAG_REGEX = Regex("[?&]itag=(\\d+)")
  private val OKRU_DATA_OPTIONS = Regex("data-options=\"([^\"]+)\"")

  private suspend fun doVipComFallback(opcao: Opcao, idioma: String): List<Achado> {
    val principal = tentar(2) { doVip(opcao.embed, idioma) }.orEmpty()
    if (principal.isNotEmpty()) return principal

    val codigo = opcao.embedId.takeIf { it.isNotBlank() }
      ?: CODIGO_VIP.find(opcao.embed)?.groupValues?.getOrNull(1)
      ?: return emptyList()

    val embedAlternativo = "$VIP_BASE/video/$codigo"
    if (embedAlternativo.equals(opcao.embed, ignoreCase = true)) return emptyList()
    return tentar(2) { doVip(embedAlternativo, idioma) }.orEmpty()
  }

  /**
   * VIP Player: pede o JSON de streaming a partir do hash `/video/<codigo>`.
   */
  private suspend fun doVip(embed: String, idioma: String): List<Achado> {
    val codigo = CODIGO_VIP.find(embed)?.groupValues?.get(1) ?: return emptyList()
    val base = try {
      val u = java.net.URL(embed)
      u.protocol + "://" + u.host
    } catch (_: Exception) {
      return emptyList()
    }

    val resposta = Http.enviar(
      url = "$base/player/index.php?data=$codigo&do=getVideo",
      corpo = FormBody.Builder().add("hash", codigo).add("r", "").build(),
      cabecalhos = mapOf(
        "accept" to "*/*",
        "origin" to base,
        "referer" to embed,
        "x-requested-with" to "XMLHttpRequest"
      ),
      usarSonda = true
    )

    if (pareceBloqueioOuHtml(resposta) || !resposta.trimStart().startsWith("{")) {
      return emptyList()
    }
    val json = JSONObject(resposta)
    val urls = LinkedHashSet<String>()
    json.optString("securedLink").trim().takeIf { it.startsWith("http") }?.let(urls::add)
    json.optString("videoSource").trim().takeIf { it.startsWith("http") }?.let(urls::add)
    return urls.map { Achado(url = it, referer = embed, idioma = idioma) }
  }

  /**
   * Blogger (`blogger.com/video.g`): extrai os MP4 diretos (`itag=22` 720p, `itag=18` 360p),
   * descartando URLs `sabr=1` (`application/vnd.yt-ump`) que nao sao reproduzidas diretamente.
   */
  private suspend fun doBlogger(embed: String, idioma: String): List<Achado> = withContext(Dispatchers.IO) {
    val pedido = Request.Builder()
      .url(embed)
      .header("user-agent", Http.UA)
      .header("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
      .build()

    Http.clienteSonda.newCall(pedido).execute().use { r ->
      if (!r.isSuccessful) return@use emptyList()
      val bruto = r.body?.string() ?: return@use emptyList()
      val decodificado = bruto
        .replace("\\u003d", "=")
        .replace("\\u0026", "&")
        .replace("\\/", "/")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")

      val achados = URL_GOOGLEVIDEO.findAll(decodificado)
        .map { it.value.trim() }
        .filter { !it.contains("sabr=1", ignoreCase = true) }
        .distinct()
        .sortedBy { url ->
          val itag = ITAG_REGEX.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
          when (itag) {
            22 -> 0 // 720p MP4
            37 -> 1 // 1080p MP4
            18 -> 2 // 360p MP4
            else -> 3
          }
        }
        .toList()

      achados.map { Achado(url = it, referer = null, idioma = idioma) }
    }
  }

  /**
   * OK.ru (`ok.ru/videoembed/<id>`): extrai `hlsManifestUrl` e MP4s ordenados por qualidade.
   */
  private suspend fun doOkRu(embed: String, idioma: String): List<Achado> = withContext(Dispatchers.IO) {
    val pedido = Request.Builder()
      .url(embed)
      .header("user-agent", Http.UA)
      .header("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
      .header("referer", "$ORIGEM/")
      .build()

    Http.clienteSonda.newCall(pedido).execute().use { r ->
      if (!r.isSuccessful) return@use emptyList()
      val pagina = r.body?.string() ?: return@use emptyList()
      val brutoAttr = OKRU_DATA_OPTIONS.find(pagina)?.groupValues?.getOrNull(1) ?: return@use emptyList()
      val jsonAttr = brutoAttr
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

      val root = JSONObject(jsonAttr)
      val flashvars = root.optJSONObject("flashvars") ?: return@use emptyList()
      val metaObj = when (val m = flashvars.opt("metadata")) {
        is JSONObject -> m
        is String -> if (m.isNotBlank()) JSONObject(m) else return@use emptyList()
        else -> return@use emptyList()
      }

      val urls = LinkedHashSet<String>()
      metaObj.optString("hlsManifestUrl").trim().takeIf { it.startsWith("http") }?.let(urls::add)
      metaObj.optString("hlsMasterPlaylistUrl").trim().takeIf { it.startsWith("http") }?.let(urls::add)

      val videos = metaObj.optJSONArray("videos")
      if (videos != null) {
        val peso = mapOf(
          "full" to 0,
          "hd" to 1,
          "sd" to 2,
          "low" to 3,
          "lowest" to 4,
          "mobile" to 5
        )
        val mp4s = ArrayList<Pair<Int, String>>()
        for (i in 0 until videos.length()) {
          val v = videos.optJSONObject(i) ?: continue
          val u = v.optString("url").trim()
          val nome = v.optString("name").trim().lowercase()
          if (u.startsWith("http")) {
            mp4s.add((peso[nome] ?: 6) to u)
          }
        }
        mp4s.sortedBy { it.first }.forEach { urls.add(it.second) }
      }

      urls.map { Achado(url = it, referer = embed, idioma = idioma) }
    }
  }

  private const val UA_IPTV_FALLBACK = "VLC/3.0.20 LibVLC/3.0.20"

  /**
   * Verifica se o endereco realmente entrega um stream reproduzivel.
   */
  suspend fun verificar(
    url: String,
    referer: String?,
    profundidade: Int = 0,
    userAgent: String? = null,
    cookie: String? = null,
    verificarSegmentoHls: Boolean = false,
    permitirFallbackUa: Boolean = false,
    duracaoMinimaSegundos: Int = 0,
    duracaoMaximaSegundos: Int = 0
  ): ResultadoVerificacao = withContext(Dispatchers.IO) {
    if (profundidade > 2) return@withContext ResultadoVerificacao.Invalida("Redirecionamento excessivo")
    try {
      val b = Request.Builder().url(url)
      Http.cabecalhosVideo(referer, userAgent, cookie).forEach { (k, v) -> b.header(k, v) }

      Http.clienteSonda.newCall(b.build()).execute().use { r ->
        if (!r.isSuccessful) {
          if ((r.code == 401 || r.code == 403) &&
            permitirFallbackUa &&
            userAgent.isNullOrBlank() &&
            profundidade == 0
          ) {
            return@use verificar(
              url = url,
              referer = referer,
              profundidade = 0,
              userAgent = UA_IPTV_FALLBACK,
              cookie = cookie,
              verificarSegmentoHls = verificarSegmentoHls,
              permitirFallbackUa = false,
              duracaoMinimaSegundos = duracaoMinimaSegundos,
              duracaoMaximaSegundos = duracaoMaximaSegundos
            )
          }
          return@use ResultadoVerificacao.Invalida("servidor respondeu HTTP ${r.code}")
        }

        val finalUrl = r.request.url.toString()
        val contentType = r.header("Content-Type")
          ?.lowercase()
          ?.substringBefore(";")
          ?.trim()
          .orEmpty()

        val amostraBytes = r.peekBody(512).bytes()
        if (amostraBytes.isEmpty()) {
          return@use ResultadoVerificacao.Invalida("resposta vazia")
        }

        val inicio = String(amostraBytes, Charsets.UTF_8)
          .trimStart('\uFEFF')
          .trimStart()

        if (inicio.startsWith("#EXTM3U")) {
          val tamanhoLeitura = if (duracaoMinimaSegundos > 0 || duracaoMaximaSegundos > 0) 131_072L else 32_768L
          val textoPlaylist = r.peekBody(tamanhoLeitura).string().trimStart('\uFEFF')
          var idiomasHls: List<String> = emptyList()
          var uaFinal = userAgent
          if (profundidade == 0) {
            idiomasHls = extrairIdiomasAudioHls(textoPlaylist)
            val variante = primeiraVarianteHls(textoPlaylist)
            if (variante != null && (verificarSegmentoHls || duracaoMinimaSegundos > 0 || duracaoMaximaSegundos > 0)) {
              val urlVariante = r.request.url.resolve(variante)?.toString() ?: variante
              val verVariante = verificar(
                url = urlVariante,
                referer = referer,
                profundidade = profundidade + 1,
                userAgent = userAgent,
                cookie = cookie,
                verificarSegmentoHls = verificarSegmentoHls,
                permitirFallbackUa = false,
                duracaoMinimaSegundos = duracaoMinimaSegundos,
                duracaoMaximaSegundos = duracaoMaximaSegundos
              )
              if (verVariante !is ResultadoVerificacao.Valida || !verVariante.ehHls) {
                val motivo = (verVariante as? ResultadoVerificacao.Invalida)?.motivo
                  ?: "variante HLS invalida"
                return@use ResultadoVerificacao.Invalida(motivo)
              }
              uaFinal = verVariante.userAgentFinal ?: userAgent
            } else if (variante == null) {
              val motivoDur = validarDuracaoPlaylistHls(
                textoPlaylist = textoPlaylist,
                duracaoMinimaSegundos = duracaoMinimaSegundos,
                duracaoMaximaSegundos = duracaoMaximaSegundos
              )
              if (motivoDur != null) {
                return@use ResultadoVerificacao.Invalida(motivoDur)
              }
              if (verificarSegmentoHls) {
                val seg = primeiroSegmentoHls(textoPlaylist)
                if (seg != null) {
                  val urlSeg = r.request.url.resolve(seg)?.toString() ?: seg
                  val erroSeg = verificarDisponibilidadeSegmento(urlSeg, referer, userAgent, cookie)
                  if (erroSeg != null) {
                    return@use ResultadoVerificacao.Invalida(erroSeg)
                  }
                }
              }
            }
          } else {
            val motivoDur = validarDuracaoPlaylistHls(
              textoPlaylist = textoPlaylist,
              duracaoMinimaSegundos = duracaoMinimaSegundos,
              duracaoMaximaSegundos = duracaoMaximaSegundos
            )
            if (motivoDur != null) {
              return@use ResultadoVerificacao.Invalida(motivoDur)
            }
            if (verificarSegmentoHls) {
              val seg = primeiroSegmentoHls(textoPlaylist)
              if (seg != null) {
                val urlSeg = r.request.url.resolve(seg)?.toString() ?: seg
                val erroSeg = verificarDisponibilidadeSegmento(urlSeg, referer, userAgent, cookie)
                if (erroSeg != null) {
                  return@use ResultadoVerificacao.Invalida(erroSeg)
                }
              }
            }
          }
          return@use ResultadoVerificacao.Valida(
            urlFinal = finalUrl,
            referer = referer,
            ehHls = true,
            idiomasHls = idiomasHls,
            userAgentFinal = uaFinal
          )
        }

        val pareceTextoOuErro =
          contentType.startsWith("text/") ||
            contentType.contains("json") ||
            contentType.contains("xml") ||
            contentType.contains("javascript") ||
            contentType.contains("yt-ump") ||
            inicio.startsWith("<!", ignoreCase = true) ||
            inicio.startsWith("<html", ignoreCase = true) ||
            inicio.startsWith("<head", ignoreCase = true) ||
            inicio.startsWith("<body", ignoreCase = true) ||
            inicio.startsWith("<?xml", ignoreCase = true) ||
            inicio.startsWith("<mpd", ignoreCase = true) ||
            inicio.startsWith("{") ||
            inicio.startsWith("[")

        if (pareceTextoOuErro) {
          return@use ResultadoVerificacao.Invalida("resposta nao e um video valido")
        }

        val ehVideoBinario =
          contentType.startsWith("video/") ||
            contentType.startsWith("audio/") ||
            pareceBinarioVideo(amostraBytes)

        val pareciaPlaylist = url.substringBefore("?").lowercase().let {
          it.endsWith(".m3u8") || it.endsWith("master.txt") || it.contains("/hls/")
        } || contentType.contains("mpegurl")

        if (pareciaPlaylist && !ehVideoBinario) {
          return@use ResultadoVerificacao.Invalida("playlist HLS sem cabecalho #EXTM3U")
        }

        if ((duracaoMinimaSegundos > 0 || duracaoMaximaSegundos > 0) && ehVideoBinario) {
          val bytesCabecalho = runCatching { r.peekBody(65_536L).bytes() }.getOrNull()
          val durMp4 = bytesCabecalho?.let { extrairDuracaoMp4Segundos(it) }
          if (durMp4 != null && durMp4 > 0.0) {
            if (duracaoMinimaSegundos > 0 && durMp4 < duracaoMinimaSegundos.toDouble()) {
              return@use ResultadoVerificacao.Invalida(
                "trailer ou video curto (${durMp4.toInt()}s < ${duracaoMinimaSegundos}s)"
              )
            }
            if (duracaoMaximaSegundos > 0 && durMp4 >= duracaoMaximaSegundos.toDouble()) {
              return@use ResultadoVerificacao.Invalida(
                "video invalido ou decoy (${durMp4.toInt()}s >= ${duracaoMaximaSegundos}s)"
              )
            }
          }
        }

        ResultadoVerificacao.Valida(
          urlFinal = finalUrl,
          referer = referer,
          ehHls = false,
          userAgentFinal = userAgent
        )
      }
    } catch (e: Exception) {
      ResultadoVerificacao.Invalida(e.message ?: "falha de conexao")
    }
  }

  internal fun validarDuracaoPlaylistHls(
    textoPlaylist: String,
    duracaoMinimaSegundos: Int,
    duracaoMaximaSegundos: Int
  ): String? {
    val durSeg = calcularDuracaoPlaylistHlsSegundos(textoPlaylist)
    if (durSeg <= 0.0) return null
    if (duracaoMaximaSegundos > 0 && durSeg >= duracaoMaximaSegundos.toDouble()) {
      return "playlist invalida ou decoy (${durSeg.toInt()}s >= ${duracaoMaximaSegundos}s)"
    }
    if (duracaoMinimaSegundos > 0 && ehPlaylistVodCompleta(textoPlaylist) && durSeg < duracaoMinimaSegundos.toDouble()) {
      return "trailer ou video curto (${durSeg.toInt()}s < ${duracaoMinimaSegundos}s)"
    }
    return null
  }

  suspend fun verificarComFallbackReferer(
    url: String,
    referersTentativa: List<String?>,
    userAgent: String? = null,
    cookie: String? = null,
    verificarSegmentoHls: Boolean = true,
    duracaoMinimaSegundos: Int = 0,
    duracaoMaximaSegundos: Int = 0
  ): ResultadoVerificacao {
    val distintos = referersTentativa.distinct()
    var ultimoResultado: ResultadoVerificacao = ResultadoVerificacao.Invalida("sem resposta")
    for (ref in distintos) {
      val res = verificar(
        url = url,
        referer = ref,
        userAgent = userAgent,
        cookie = cookie,
        verificarSegmentoHls = verificarSegmentoHls,
        permitirFallbackUa = true,
        duracaoMinimaSegundos = duracaoMinimaSegundos,
        duracaoMaximaSegundos = duracaoMaximaSegundos
      )
      if (res is ResultadoVerificacao.Valida) return res
      ultimoResultado = res
    }
    return ultimoResultado
  }

  private fun verificarDisponibilidadeSegmento(
    urlSegmento: String,
    referer: String?,
    userAgent: String?,
    cookie: String? = null
  ): String? {
    fun testarComRange(usarRange: Boolean): Int {
      val b = Request.Builder().url(urlSegmento)
      Http.cabecalhosVideo(referer, userAgent, cookie).forEach { (k, v) -> b.header(k, v) }
      if (usarRange) b.header("Range", "bytes=0-1023")
      return Http.clienteSonda.newCall(b.build()).execute().use { r ->
        if (!r.isSuccessful) return@use -r.code
        val ct = r.header("Content-Type")?.lowercase().orEmpty()
        if (ct.startsWith("text/") || ct.contains("html") || ct.contains("json") || ct.contains("xml")) {
          return@use -999
        }
        val amostra = runCatching { r.peekBody(64).bytes() }.getOrNull() ?: ByteArray(0)
        if (amostra.isEmpty()) return@use -998
        val prefixo = String(amostra, Charsets.UTF_8).trimStart().lowercase()
        if (prefixo.startsWith("<html") || prefixo.startsWith("<!doctype") || prefixo.startsWith("{\"error\"")) {
          return@use -999
        }
        r.code
      }
    }

    return try {
      var code = testarComRange(usarRange = true)
      if (code == -400 || code == -405 || code == -416) {
        code = testarComRange(usarRange = false)
      }
      when {
        code in 200..299 -> null
        code == -999 -> "segmento HLS respondeu texto/erro"
        code == -998 -> "segmento HLS vazio"
        code < 0 -> "segmento HLS respondeu HTTP ${-code}"
        else -> "segmento HLS respondeu HTTP $code"
      }
    } catch (e: Exception) {
      e.message ?: "falha ao acessar segmento HLS"
    }
  }

  private val HLS_MEDIA_LANG = Regex("""LANGUAGE="([^"]+)"""")
  private val HLS_MEDIA_NAME = Regex("""NAME="([^"]+)"""")

  private fun extrairIdiomasAudioHls(playlist: String): List<String> {
    val saida = LinkedHashSet<String>()
    for (linha in playlist.lines()) {
      val t = linha.trim()
      if (!t.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) continue
      if (!t.contains("TYPE=AUDIO", ignoreCase = true)) continue
      val rawLang = HLS_MEDIA_LANG.find(t)?.groupValues?.getOrNull(1)
        ?: HLS_MEDIA_NAME.find(t)?.groupValues?.getOrNull(1)
        ?: continue
      val norm = when (val l = rawLang.trim().lowercase()) {
        "por", "pob", "pt", "pt-br", "portuguese", "português", "dublado" -> "pt-br"
        "eng", "en", "en-us", "english", "inglês", "ingles", "original" -> "en-us"
        "spa", "es", "spanish", "espanhol" -> "es"
        "kor", "ko", "korean", "coreano" -> "ko"
        "jpn", "ja", "japanese", "japonês", "japones" -> "ja"
        else -> normalizarIdioma(l)
      }
      saida.add(norm)
    }
    return saida.toList()
  }

  private fun primeiraVarianteHls(playlist: String): String? {
    val linhas = playlist.lines()
    var aguardandoUri = false
    for (linha in linhas) {
      val t = linha.trim()
      if (t.isEmpty()) continue
      if (t.startsWith("#EXT-X-STREAM-INF")) {
        aguardandoUri = true
        continue
      }
      if (aguardandoUri && !t.startsWith("#")) {
        return t
      }
    }
    return null
  }

  private val HLS_MAP_URI = Regex("""#EXT-X-MAP:[^\n]*URI="([^"]+)"""", RegexOption.IGNORE_CASE)

  internal fun primeiroSegmentoHls(playlist: String): String? {
    HLS_MAP_URI.find(playlist)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let {
      return it
    }
    var aposExtInf = false
    for (linha in playlist.lines()) {
      val t = linha.trim()
      if (t.isEmpty()) continue
      if (t.startsWith("#EXTINF", ignoreCase = true)) {
        aposExtInf = true
        continue
      }
      if (t.startsWith("#")) continue
      if (aposExtInf) return t
    }
    return null
  }

  private fun pareceBinarioVideo(bytes: ByteArray): Boolean {
    if (bytes.size >= 8 &&
      bytes[4] == 'f'.code.toByte() &&
      bytes[5] == 't'.code.toByte() &&
      bytes[6] == 'y'.code.toByte() &&
      bytes[7] == 'p'.code.toByte()
    ) return true // MP4 / QuickTime / M4V
    if (bytes.size >= 4 &&
      bytes[0] == 0x1A.toByte() &&
      bytes[1] == 0x45.toByte() &&
      bytes[2] == 0xDF.toByte() &&
      bytes[3] == 0xA3.toByte()
    ) return true // MKV / WebM
    if (bytes.size >= 189 && bytes[0] == 0x47.toByte() && bytes[188] == 0x47.toByte()) {
      return true // MPEG-TS
    }
    return false
  }

  private val HLS_EXTINF_DURACAO = Regex("""#EXTINF:\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)

  internal fun ehPlaylistVodCompleta(playlist: String): Boolean =
    playlist.contains("#EXT-X-ENDLIST", ignoreCase = true)

  internal fun calcularDuracaoPlaylistHlsSegundos(playlist: String): Double {
    var total = 0.0
    HLS_EXTINF_DURACAO.findAll(playlist).forEach { m ->
      val d = m.groupValues.getOrNull(1)?.toDoubleOrNull()
      if (d != null && d > 0.0) total += d
    }
    return total
  }

  private fun lerUint32BE(bytes: ByteArray, offset: Int): Long {
    if (offset < 0 || offset + 4 > bytes.size) return 0L
    return ((bytes[offset].toLong() and 0xFFL) shl 24) or
      ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
      ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
      (bytes[offset + 3].toLong() and 0xFFL)
  }

  private fun lerUint64BE(bytes: ByteArray, offset: Int): Long {
    if (offset < 0 || offset + 8 > bytes.size) return 0L
    var v = 0L
    for (k in 0 until 8) {
      v = (v shl 8) or (bytes[offset + k].toLong() and 0xFFL)
    }
    return v
  }

  internal fun extrairDuracaoMp4Segundos(bytes: ByteArray): Double? {
    if (bytes.size < 40) return null
    for (i in 4..(bytes.size - 36)) {
      if (bytes[i] == 'm'.code.toByte() &&
        bytes[i + 1] == 'v'.code.toByte() &&
        bytes[i + 2] == 'h'.code.toByte() &&
        bytes[i + 3] == 'd'.code.toByte()
      ) {
        val boxSize = lerUint32BE(bytes, i - 4)
        val version = bytes[i + 4].toInt() and 0xFF
        if (version == 0 && (boxSize == 108L || boxSize == 104L) && i + 24 <= bytes.size) {
          val timescale = lerUint32BE(bytes, i + 16)
          val duration = lerUint32BE(bytes, i + 20)
          if (timescale > 0L && duration > 0L) return duration.toDouble() / timescale.toDouble()
        } else if (version == 1 && (boxSize == 120L || boxSize == 116L) && i + 36 <= bytes.size) {
          val timescale = lerUint32BE(bytes, i + 24)
          val duration = lerUint64BE(bytes, i + 28)
          if (timescale > 0L && duration > 0L) return duration.toDouble() / timescale.toDouble()
        }
      }
    }
    return null
  }
}
