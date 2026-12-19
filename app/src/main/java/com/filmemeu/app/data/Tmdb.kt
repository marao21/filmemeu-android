package com.filmemeu.app.data

import android.content.Context
import com.filmemeu.app.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * O catalogo, falando direto com o TMDB pela ponte do Supabase.
 *
 * Otimizado com cache em memoria (thread-safe) + cache rapido em disco (TTL 30 min)
 * para que a entrada no catalogo e a troca de abas/categorias abram os cartazes
 * quase instantaneamente.
 */
object Tmdb {

  private const val PONTE = "https://xedlipdgeuzcmmenuxvq.supabase.co/functions/v1/tmdb"
  private const val PUBLICA = "sb_publishable_AkeqeZYZwdkNweRaBeKNmQ_PGPdUlRJ"

  private const val IMG = "https://image.tmdb.org/t/p/w342"
  private const val IMG_STILL = "https://image.tmdb.org/t/p/w500"
  private const val IMG_LOGO = "https://image.tmdb.org/t/p/w300"
  private const val IMG_LARGA = "https://image.tmdb.org/t/p/w780"

  private const val ANIME_GENERO = "16"

  /** IDs virtuais de categorias especiais no catalogo e na busca. */
  const val GENERO_LANCAMENTOS = -100
  const val GENERO_DORAMAS = -101
  const val GENERO_RELIGIOSOS = -102

  /** Palavras-chave reais do TMDB para filmes cristaos, biblicos e de fe. */
  private const val PALAVRAS_RELIGIOSOS = "253695|273060|15302|3036|3033"

  /** Generos excluidos da secao Doramas (animes, jornalismo, reality, talk show, doc, infantil). */
  private const val DORAMAS_FORA = "16,10763,10764,10767,99,10762"

  /**
   * Generos de serie que o TMDB nao traduz para portugues.
   */
  private val EM_PORTUGUES = mapOf(
    "Action & Adventure" to "Ação e Aventura",
    "Sci-Fi & Fantasy" to "Ficção e Fantasia",
    "War & Politics" to "Guerra e Política",
    "Kids" to "Infantil",
    "News" to "Notícias",
    "Soap" to "Novela",
    "Talk" to "Entrevistas"
  )

  /** Mapa de categoria unica exibida na tela de informacoes (sempre apenas 1 categoria). */
  private val CATEGORIA_UNICA_POR_ID = mapOf(
    16 to "Animação",
    28 to "Ação",
    12 to "Aventura",
    35 to "Comédia",
    80 to "Crime",
    99 to "Documentário",
    18 to "Drama",
    10751 to "Família",
    14 to "Fantasia",
    36 to "História",
    27 to "Terror",
    10402 to "Música",
    9648 to "Mistério",
    10749 to "Romance",
    878 to "Ficção científica",
    10770 to "Cinema TV",
    53 to "Suspense",
    10752 to "Guerra",
    37 to "Faroeste",
    10759 to "Ação",
    10762 to "Infantil",
    10763 to "Notícias",
    10764 to "Reality",
    10765 to "Ficção científica",
    10766 to "Novela",
    10767 to "Entrevistas",
    10768 to "Guerra"
  )

  private const val INFANTIL_FILME = "16,10751"
  private const val INFANTIL_SERIE = "10762,16,10751"
  private const val INFANTIL_FORA = "27,53,80,9648,10752,10749,37"

  private const val TTL_DISCO_MS = 30L * 60L * 1000L // 30 minutos

  private val cache = ConcurrentHashMap<String, JSONObject>()
  private val emAndamento = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<JSONObject>>()
  @Volatile
  private var dirCache: File? = null

  /** Inicializa o diretorio de cache em disco para respostas do catalogo. */
  fun iniciarCache(ctx: Context) {
    val dir = File(ctx.cacheDir, "tmdb_cache")
    if (!dir.exists()) dir.mkdirs()
    dirCache = dir
  }

  private fun arquivoCache(chave: String): File? {
    val dir = dirCache ?: return null
    val md = MessageDigest.getInstance("MD5").digest(chave.toByteArray())
    val hex = md.joinToString("") { "%02x".format(it) }
    return File(dir, "$hex.json")
  }

  private suspend fun lerDisco(chave: String): JSONObject? = withContext(Dispatchers.IO) {
    val arq = arquivoCache(chave) ?: return@withContext null
    if (!arq.exists()) return@withContext null
    if (System.currentTimeMillis() - arq.lastModified() > TTL_DISCO_MS) return@withContext null
    try {
      JSONObject(arq.readText())
    } catch (_: Exception) {
      null
    }
  }

  private suspend fun gravarDisco(chave: String, texto: String) = withContext(Dispatchers.IO) {
    try {
      val arq = arquivoCache(chave) ?: return@withContext
      arq.writeText(texto)
    } catch (_: Exception) {
    }
  }

  /** Pre-aquece em paralelo as listas principais enquanto o usuario escolhe o perfil. */
  suspend fun preaquecer(infantil: Boolean = false) {
    try {
      coroutineScope {
        async { runCatching { generos(Tipo.FILME) } }
        async { runCatching { generos(Tipo.SERIE) } }
        async { runCatching { lancamentos(Tipo.FILME, 1, infantil) } }
        async { runCatching { lancamentos(Tipo.SERIE, 1, infantil) } }
        async { runCatching { consagrados(Tipo.FILME, 1, infantil) } }
        async { runCatching { doramas(1, infantil) } }
        async { runCatching { religiosos(1, infantil) } }
      }
    } catch (_: Exception) {
    }
  }

  /** Pede ao TMDB pela ponte, usando cache em memoria e cache em disco. */
  private suspend fun pedir(
    rota: String,
    params: Map<String, String> = emptyMap(),
    semIdioma: Boolean = false,
    usarDisco: Boolean = true
  ): JSONObject {
    val url = StringBuilder(PONTE).append("?path=").append(enc(rota))
    params.toSortedMap().forEach { (k, v) -> url.append("&").append(k).append("=").append(enc(v)) }
    if (!semIdioma) url.append("&language=pt-BR")
    url.append("&include_adult=false")

    val chave = url.toString()
    cache[chave]?.let { return it }

    emAndamento[chave]?.let { existente ->
      return existente.await()
    }

    val promessa = kotlinx.coroutines.CompletableDeferred<JSONObject>()
    val anterior = emAndamento.putIfAbsent(chave, promessa)
    if (anterior != null) {
      return anterior.await()
    }

    try {
      if (usarDisco) {
        lerDisco(chave)?.let { salvo ->
          cache[chave] = salvo
          promessa.complete(salvo)
          return salvo
        }
      }

      val texto = Http.texto(
        chave,
        mapOf("apikey" to PUBLICA, "Authorization" to "Bearer " + PUBLICA)
      )
      val resposta = withContext(Dispatchers.Default) { JSONObject(texto) }
      if (cache.size > 220) cache.clear()
      cache[chave] = resposta
      if (usarDisco) gravarDisco(chave, texto)
      promessa.complete(resposta)
      return resposta
    } catch (e: Throwable) {
      promessa.completeExceptionally(e)
      throw e
    } finally {
      emAndamento.remove(chave, promessa)
    }
  }

  private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

  /** Escolhe apenas uma categoria principal (ex: Animação, Ação, Drama) para o titulo. */
  private fun categoriaPrincipal(cru: JSONObject, tipo: Tipo): String? {
    val generos = cru.optJSONArray("genres")
    if (generos != null && generos.length() > 0) {
      var primeiro: String? = null
      for (i in 0 until generos.length()) {
        val g = generos.optJSONObject(i) ?: continue
        val gid = g.optInt("id", 0)
        if (gid == 16) return "Animação"
        if (primeiro == null) {
          val mapeado = CATEGORIA_UNICA_POR_ID[gid]
          val nomeCru = g.optString("name").trim()
          primeiro = mapeado ?: (EM_PORTUGUES[nomeCru] ?: nomeCru).takeIf { it.isNotBlank() }
        }
      }
      if (primeiro != null) return primeiro
    }

    val ids = cru.optJSONArray("genre_ids")
    if (ids != null && ids.length() > 0) {
      var primeiro: String? = null
      for (i in 0 until ids.length()) {
        val gid = ids.optInt(i, 0)
        if (gid == 16) return "Animação"
        if (primeiro == null) {
          primeiro = CATEGORIA_UNICA_POR_ID[gid]
        }
      }
      if (primeiro != null) return primeiro
    }

    return if (tipo == Tipo.ANIME) "Animação" else null
  }

  /** Deixa filme e serie com o mesmo formato. */
  private fun normalizar(cru: JSONObject, tipo: Tipo): Item? {
    var titulo = cru.optString("title")
    if (titulo.isEmpty()) titulo = cru.optString("name")
    if (titulo.isEmpty()) return null

    var lancamento = cru.optString("release_date")
    if (lancamento.isEmpty()) lancamento = cru.optString("first_air_date")

    val cartaz = cru.optString("poster_path").takeIf { it.isNotEmpty() && it != "null" }
    val fundo = cru.optString("backdrop_path").takeIf { it.isNotEmpty() && it != "null" }
    val nota = cru.optDouble("vote_average", 0.0)

    val runtimeMin = cru.optInt("runtime", 0)
    val numTemps = cru.optInt("number_of_seasons", 0)
    val numEps = cru.optInt("number_of_episodes", 0)
    val duracaoTexto = when {
      tipo == Tipo.FILME && runtimeMin > 0 -> {
        val h = runtimeMin / 60
        val m = runtimeMin % 60
        when {
          h > 0 && m > 0 -> "${h}h${m}min"
          h > 0 -> "${h}h"
          else -> "${m}min"
        }
      }
      tipo.ehSerie && numTemps == 1 -> if (numEps in 2..12) "Minissérie" else "1 temporada"
      tipo.ehSerie && numTemps > 1 -> "$numTemps temporadas"
      else -> null
    }

    return Item(
      id = cru.optInt("id"),
      tipo = tipo,
      titulo = titulo,
      ano = lancamento.take(4).toIntOrNull(),
      nota = if (nota > 0) Math.round(nota * 10) / 10.0 else null,
      cartaz = if (cartaz != null) IMG + cartaz else null,
      fundo = if (fundo != null) IMG_LARGA + fundo else null,
      sinopse = cru.optString("overview"),
      categoria = categoriaPrincipal(cru, tipo),
      logo = extrairLogo(cru),
      duracaoTexto = duracaoTexto
    )
  }

  /**
   * Extrai a melhor logo PNG oficial do TMDB (priorizando portugues, depois ingles,
   * depois sem idioma), ignorando arquivos .svg que nao decodificam no Coil padrao.
   */
  private fun extrairLogo(cru: JSONObject): String? {
    val arr = cru.optJSONObject("images")?.optJSONArray("logos")
      ?: cru.optJSONArray("logos")
      ?: return null
    var melhorPath: String? = null
    var melhorPontuacao = Double.NEGATIVE_INFINITY
    for (i in 0 until arr.length()) {
      val l = arr.optJSONObject(i) ?: continue
      val path = l.optString("file_path").trim()
      if (path.isEmpty() || path == "null") continue
      val lower = path.lowercase()
      if (lower.endsWith(".svg")) continue

      val lang = l.optString("iso_639_1").trim().lowercase()
      val pesoIdioma = when {
        lang == "pt" || lang == "pt-br" -> 300.0
        lang == "en" -> 200.0
        lang.isEmpty() || lang == "null" -> 100.0
        else -> 10.0
      }
      val nota = l.optDouble("vote_average", 0.0)
      val votos = l.optInt("vote_count", 0).coerceAtMost(20) * 0.25
      val ehPng = if (lower.endsWith(".png")) 5.0 else 0.0
      val pontuacao = pesoIdioma + ehPng + nota + votos
      if (pontuacao > melhorPontuacao) {
        melhorPontuacao = pontuacao
        melhorPath = path
      }
    }
    return melhorPath?.let { IMG_LOGO + it }
  }

  internal fun jaFoiLancado(
    dataLancamento: String,
    votos: Int,
    hojeYyyyMmDd: String,
    exigirVotosMinimos: Int = 0
  ): Boolean {
    val limpa = dataLancamento.trim()
    if (limpa.length < 10) return false
    val data = limpa.take(10)
    for (idx in data.indices) {
      val c = data[idx]
      val ehDigito = c in '0'..'9'
      if (idx == 4 || idx == 7) {
        if (c != '-') return false
      } else if (!ehDigito) {
        return false
      }
    }
    if (data > hojeYyyyMmDd) return false
    if (votos < exigirVotosMinimos) return false
    return true
  }

  private fun hojeIso(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)

  private fun extrairDataLancamento(cru: JSONObject): String {
    val release = cru.optString("release_date").trim()
    if (release.isNotEmpty() && release != "null") return release
    val firstAir = cru.optString("first_air_date").trim()
    if (firstAir.isNotEmpty() && firstAir != "null") return firstAir
    return ""
  }

  private fun itens(
    resposta: JSONObject,
    tipo: Tipo,
    infantil: Boolean,
    somenteLancados: Boolean = false,
    exigirVotosMinimos: Int = 0
  ): List<Item> {
    val arr = resposta.optJSONArray("results") ?: return emptyList()
    val fora = INFANTIL_FORA.split(",").map { it.toInt() }
    val permitidos = (if (tipo == Tipo.FILME) INFANTIL_FILME else INFANTIL_SERIE)
      .split(",").map { it.toInt() }
    val hoje = if (somenteLancados) hojeIso() else ""

    val saida = ArrayList<Item>(arr.length())
    for (i in 0 until arr.length()) {
      val cru = arr.optJSONObject(i) ?: continue
      if (somenteLancados) {
        val dataLanc = extrairDataLancamento(cru)
        val votos = cru.optInt("vote_count", 0)
        if (!jaFoiLancado(dataLanc, votos, hoje, exigirVotosMinimos)) continue
      }
      if (infantil) {
        val generos = cru.optJSONArray("genre_ids")
        if (generos == null || generos.length() == 0) continue
        val ids = (0 until generos.length()).map { generos.optInt(it) }
        if (ids.any { fora.contains(it) }) continue
        if (ids.none { permitidos.contains(it) }) continue
      }
      val item = normalizar(cru, tipo)
      if (item != null) saida.add(item)
    }
    return saida
  }

  /* ----- as listas da casa ----- */

  /** O que o mundo mais ve nesta semana, apenas entre titulos ja lancados. */
  suspend fun emAlta(tipo: Tipo, pagina: Int = 1, infantil: Boolean = false): List<Item> {
    if (infantil) return doRecorteInfantil(tipo, pagina, null)
    if (tipo == Tipo.ANIME) return porGenero(tipo, null, pagina)
    return itens(
      resposta = pedir("/trending/" + tipo.tmdb + "/week", mapOf("page" to "$pagina")),
      tipo = tipo,
      infantil = false,
      somenteLancados = true,
      exigirVotosMinimos = 1
    )
  }

  /**
   * Top 10 real com apenas titulos ja lancados e com capa valida.
   * Se alguma pagina do /trending tiver titulos futuros removidos, completa com a proxima
   * pagina ou populares ja lancados para nunca ficar com vagas faltando.
   */
  suspend fun top10(tipo: Tipo, infantil: Boolean = false): List<Item> {
    val selecionados = ArrayList<Item>(10)
    val idsVistos = HashSet<Int>()

    fun adicionar(candidatos: List<Item>) {
      for (item in candidatos) {
        if (item.cartaz == null) continue
        if (idsVistos.add(item.id)) {
          selecionados.add(item)
          if (selecionados.size >= 10) break
        }
      }
    }

    for (pag in 1..3) {
      if (selecionados.size >= 10) break
      val lote = runCatching { emAlta(tipo, pag, infantil) }.getOrDefault(emptyList())
      if (lote.isEmpty()) break
      adicionar(lote)
    }

    if (selecionados.size < 10) {
      val fallback = runCatching { popularesLancados(tipo, 1, infantil) }.getOrDefault(emptyList())
      adicionar(fallback)
    }

    return selecionados.take(10)
  }

  private suspend fun popularesLancados(
    tipo: Tipo,
    pagina: Int = 1,
    infantil: Boolean = false
  ): List<Item> {
    if (infantil) return doRecorteInfantil(tipo, pagina, null)
    val dataFim = hojeIso()
    val params = HashMap<String, String>()
    params["sort_by"] = "popularity.desc"
    params["page"] = "$pagina"
    params["vote_count.gte"] = "15"
    if (tipo == Tipo.FILME) {
      params["primary_release_date.lte"] = dataFim
    } else {
      params["first_air_date.lte"] = dataFim
      params["without_genres"] = "10763,10767,10764"
    }
    if (tipo == Tipo.ANIME) {
      params["with_genres"] = ANIME_GENERO
      params["with_original_language"] = "ja"
    }
    return itens(
      resposta = pedir("/discover/" + tipo.tmdb, params),
      tipo = tipo,
      infantil = false,
      somenteLancados = true,
      exigirVotosMinimos = 1
    )
  }

  /**
   * Lancamentos: SEMPRE os mais novos primeiro (ultimos 12 meses ate hoje),
   * ordenados da data de lancamento mais recente para a mais antiga, sem relancamentos antigos.
   */
  suspend fun lancamentos(tipo: Tipo, pagina: Int = 1, infantil: Boolean = false): List<Item> {
    val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val hoje = Calendar.getInstance()
    val dataFim = formato.format(hoje.time)
    val umAnoAtras = (hoje.clone() as Calendar).apply { add(Calendar.YEAR, -1) }
    val dataInicio = formato.format(umAnoAtras.time)

    val params = HashMap<String, String>()
    params["page"] = "$pagina"

    if (tipo == Tipo.FILME) {
      params["primary_release_date.gte"] = dataInicio
      params["primary_release_date.lte"] = dataFim
      params["sort_by"] = "primary_release_date.desc"
      params["vote_count.gte"] = if (infantil) "5" else "15"
    } else {
      params["first_air_date.gte"] = dataInicio
      params["first_air_date.lte"] = dataFim
      params["sort_by"] = "first_air_date.desc"
      params["vote_count.gte"] = if (infantil) "5" else "10"
      params["without_genres"] = if (infantil) "10763,10767,10764,$INFANTIL_FORA" else "10763,10767,10764"
    }

    if (infantil) {
      val base = if (tipo == Tipo.FILME) INFANTIL_FILME else INFANTIL_SERIE
      params["with_genres"] = base
      if (tipo == Tipo.FILME) params["without_genres"] = INFANTIL_FORA
    }

    return itens(
      resposta = pedir("/discover/" + tipo.tmdb, params, usarDisco = pagina > 1),
      tipo = tipo,
      infantil = false,
      somenteLancados = true
    )
  }

  /** Consagrados: nota alta e muita gente tendo votado. */
  suspend fun consagrados(tipo: Tipo, pagina: Int = 1, infantil: Boolean = false): List<Item> {
    if (infantil) return doRecorteInfantil(tipo, pagina, null)
    val params = HashMap<String, String>()
    params["sort_by"] = "popularity.desc"
    params["page"] = "$pagina"
    params["vote_average.gte"] = "8.3"
    if (tipo == Tipo.FILME) {
      params["primary_release_date.lte"] = hojeIso()
    } else {
      params["first_air_date.lte"] = hojeIso()
    }
    if (tipo == Tipo.ANIME) {
      params["with_genres"] = ANIME_GENERO
      params["with_original_language"] = "ja"
      params["vote_count.gte"] = "150"
    } else {
      params["vote_count.gte"] = "400"
    }
    return itens(pedir("/discover/" + tipo.tmdb, params), tipo, false, somenteLancados = true)
  }

  /**
   * Secao Doramas: K-Dramas populares, recentes, consagrados ou por genero,
   * sem animes, jornais ou realities.
   */
  suspend fun doramas(
    pagina: Int = 1,
    infantil: Boolean = false,
    generoId: Int? = null,
    consagrados: Boolean = false,
    recentes: Boolean = false
  ): List<Item> {
    val params = HashMap<String, String>()
    params["with_original_language"] = "ko"
    params["page"] = "$pagina"
    params["without_genres"] = if (infantil) "$DORAMAS_FORA,$INFANTIL_FORA" else DORAMAS_FORA

    if (generoId != null && generoId > 0) {
      params["with_genres"] = "$generoId"
    }

    val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val hoje = Calendar.getInstance()
    val dataFim = formato.format(hoje.time)
    params["first_air_date.lte"] = dataFim

    when {
      recentes -> {
        val umAnoAtras = (hoje.clone() as Calendar).apply { add(Calendar.YEAR, -1) }
        params["first_air_date.gte"] = formato.format(umAnoAtras.time)
        params["sort_by"] = "first_air_date.desc"
        params["vote_count.gte"] = "5"
      }
      consagrados -> {
        params["sort_by"] = "popularity.desc"
        params["vote_average.gte"] = "8.2"
        params["vote_count.gte"] = "80"
      }
      else -> {
        params["sort_by"] = "popularity.desc"
        params["vote_count.gte"] = if (generoId != null) "15" else "25"
      }
    }

    return itens(pedir("/discover/tv", params), Tipo.SERIE, false, somenteLancados = true)
  }

  /**
   * Secao Filmes Religiosos: filmes cristaos, biblicos e de fe com paginacao completa.
   */
  suspend fun religiosos(pagina: Int = 1, infantil: Boolean = false): List<Item> {
    val params = HashMap<String, String>()
    params["with_keywords"] = PALAVRAS_RELIGIOSOS
    params["without_genres"] = if (infantil) INFANTIL_FORA else "27"
    params["sort_by"] = "popularity.desc"
    params["primary_release_date.lte"] = hojeIso()
    params["vote_count.gte"] = "5"
    params["page"] = "$pagina"
    return itens(pedir("/discover/movie", params), Tipo.FILME, false, somenteLancados = true)
  }

  /**
   * Todos os lancamentos mais novos dentro de um ano (ultimos 12 meses ate hoje),
   * ordenados do mais recente para o mais antiga, com paginacao completa.
   */
  suspend fun lancamentosDoAno(
    tipo: Tipo,
    pagina: Int = 1,
    infantil: Boolean = false
  ): List<Item> {
    val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val hoje = Calendar.getInstance()
    val dataFim = formato.format(hoje.time)
    val umAnoAtras = (hoje.clone() as Calendar).apply { add(Calendar.YEAR, -1) }
    val dataInicio = formato.format(umAnoAtras.time)

    val params = HashMap<String, String>()
    params["page"] = "$pagina"

    if (tipo == Tipo.FILME) {
      params["primary_release_date.gte"] = dataInicio
      params["primary_release_date.lte"] = dataFim
      params["sort_by"] = "primary_release_date.desc"
      params["vote_count.gte"] = if (infantil) "5" else "10"
    } else {
      params["first_air_date.gte"] = dataInicio
      params["first_air_date.lte"] = dataFim
      params["sort_by"] = "first_air_date.desc"
      params["vote_count.gte"] = if (tipo == Tipo.ANIME || infantil) "5" else "10"
    }

    if (infantil) {
      val base = if (tipo == Tipo.FILME) INFANTIL_FILME else INFANTIL_SERIE
      params["with_genres"] = if (tipo == Tipo.ANIME) "$ANIME_GENERO,$base" else base
      params["without_genres"] = INFANTIL_FORA
      if (tipo == Tipo.ANIME) params["with_original_language"] = "ja"
    } else if (tipo == Tipo.ANIME) {
      params["with_genres"] = ANIME_GENERO
      params["with_original_language"] = "ja"
    }

    return itens(pedir("/discover/" + tipo.tmdb, params), tipo, false, somenteLancados = true)
  }

  suspend fun porGenero(
    tipo: Tipo,
    generoId: Int?,
    pagina: Int = 1,
    infantil: Boolean = false
  ): List<Item> {
    if (generoId == GENERO_LANCAMENTOS) return lancamentosDoAno(tipo, pagina, infantil)
    if (generoId == GENERO_DORAMAS) return doramas(pagina, infantil)
    if (generoId == GENERO_RELIGIOSOS) return religiosos(pagina, infantil)
    if (infantil) return doRecorteInfantil(tipo, pagina, generoId)

    val params = HashMap<String, String>()
    params["sort_by"] = "popularity.desc"
    params["page"] = "$pagina"
    if (tipo == Tipo.FILME) {
      params["primary_release_date.lte"] = hojeIso()
    } else {
      params["first_air_date.lte"] = hojeIso()
    }
    params["vote_count.gte"] = "5"

    if (tipo == Tipo.ANIME) {
      params["with_genres"] = if (generoId != null) ANIME_GENERO + "," + generoId else ANIME_GENERO
      params["with_original_language"] = "ja"
    } else {
      if (generoId == null) return emAlta(tipo, pagina)
      params["with_genres"] = "$generoId"
    }
    return itens(
      resposta = pedir("/discover/" + tipo.tmdb, params),
      tipo = tipo,
      infantil = false,
      somenteLancados = true,
      exigirVotosMinimos = 1
    )
  }

  private suspend fun doRecorteInfantil(tipo: Tipo, pagina: Int, generoId: Int?): List<Item> {
    val base = if (tipo == Tipo.FILME) INFANTIL_FILME else INFANTIL_SERIE
    val dataFim = hojeIso()
    val params = HashMap<String, String>()
    params["with_genres"] = if (generoId != null) "$base,$generoId" else base
    params["without_genres"] = INFANTIL_FORA
    params["sort_by"] = "popularity.desc"
    params["vote_count.gte"] = "5"
    params["page"] = "$pagina"
    if (tipo == Tipo.FILME) {
      params["primary_release_date.lte"] = dataFim
    } else {
      params["first_air_date.lte"] = dataFim
    }
    return itens(
      resposta = pedir("/discover/" + tipo.tmdb, params),
      tipo = tipo,
      infantil = false,
      somenteLancados = true,
      exigirVotosMinimos = 1
    )
  }

  suspend fun buscar(
    tipo: Tipo,
    termo: String,
    pagina: Int = 1,
    infantil: Boolean = false
  ): List<Item> {
    if (termo.isBlank()) return emptyList()
    val resposta = pedir(
      "/search/" + tipo.tmdb,
      mapOf("query" to termo, "page" to "$pagina"),
      usarDisco = false
    )
    return itens(resposta, tipo, infantil)
  }

  suspend fun parecidos(tipo: Tipo, id: Int, infantil: Boolean = false): List<Item> {
    val resposta = pedir("/" + tipo.tmdb + "/" + id + "/recommendations", mapOf("page" to "1"))
    return itens(resposta, tipo, infantil)
  }

  suspend fun generos(tipo: Tipo): List<Genero> {
    val resposta = pedir("/genre/" + tipo.tmdb + "/list")
    val arr = resposta.optJSONArray("genres") ?: return emptyList()
    val saida = ArrayList<Genero>(arr.length())
    for (i in 0 until arr.length()) {
      val g = arr.optJSONObject(i) ?: continue
      val nome = g.optString("name")
      saida.add(Genero(g.optInt("id"), EM_PORTUGUES[nome] ?: nome))
    }
    return saida
  }

  /** Temporadas de uma serie. A zero e o cesto de especiais, e fica de fora. */
  suspend fun temporadas(id: Int): List<Temporada> {
    val resposta = pedir("/tv/$id")
    val arr = resposta.optJSONArray("seasons") ?: return emptyList()
    val saida = ArrayList<Temporada>()
    for (i in 0 until arr.length()) {
      val s = arr.optJSONObject(i) ?: continue
      val numero = s.optInt("season_number")
      val quantos = s.optInt("episode_count")
      if (numero <= 0 || quantos <= 0) continue
      var nome = s.optString("name")
      if (nome.isEmpty()) nome = "Temporada $numero"
      saida.add(Temporada(numero, nome, quantos))
    }
    return saida
  }

  /**
   * Requisicao unificada de detalhes + classificacao + logos oficiais PNG em uma unica
   * chamada cacheada (evita chamadas duplicadas entre TelaDetalhe e PlayerActivity).
   */
  private suspend fun pedirCompleto(tipo: Tipo, id: Int): JSONObject {
    val appendRating = if (tipo == Tipo.FILME) "release_dates" else "content_ratings"
    return pedir(
      "/" + tipo.tmdb + "/" + id,
      mapOf(
        "append_to_response" to "$appendRating,images,external_ids",
        "include_image_language" to "pt,en,null"
      )
    )
  }

  /** Busca detalhes completos de um filme ou serie (fundo, sinopse, ano, nota, categoria e logo PNG). */
  suspend fun detalhe(tipo: Tipo, id: Int): Item? {
    if (id <= 0) return null
    val resposta = pedirCompleto(tipo, id)
    return normalizar(resposta, tipo)
  }

  /** Busca detalhes + classificacao indicativa em uma unica chamada para o card em foco. */
  suspend fun enriquecerFoco(tipo: Tipo, id: Int): Pair<Item?, ClassificacaoIndicativa?> {
    if (id <= 0) return null to null
    val resposta = pedirCompleto(tipo, id)
    val item = normalizar(resposta, tipo)
    val cls = runCatching { extrairClassificacao(resposta) }.getOrNull()
    return item to cls
  }

  /** Busca a URL da logo oficial PNG do titulo no TMDB (reaproveita o cache de detalhe/classificacao). */
  suspend fun logo(tipo: Tipo, id: Int): String? {
    if (id <= 0) return null
    return try {
      extrairLogo(pedirCompleto(tipo, id))
    } catch (_: Exception) {
      null
    }
  }

  /** Busca o IMDb ID oficial (ex: tt0137523) para localizar legendas sincronizadas. */
  suspend fun imdbId(tipo: Tipo, id: Int): String? {
    if (id <= 0) return null
    return try {
      val resp = pedirCompleto(tipo, id)
      resp.optJSONObject("external_ids")?.optString("imdb_id")
        ?.takeIf { it.startsWith("tt") }
        ?: resp.optString("imdb_id").takeIf { it.startsWith("tt") }
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Episodios de uma temporada com a capa individual (still_path), titulo, sinopse e duracao.
   *
   * A ponte TMDB no Supabase bloqueia `/tv/{id}/season/{n}` diretamente, mas aceita
   * `/tv/{id}` com `append_to_response=season/{n}`, devolvendo todos os episodios da
   * temporada com suas respectivas miniaturas individuais.
   */
  suspend fun episodios(id: Int, temporada: Int): List<Episodio> {
    val chaveTemp = "season/$temporada"
    val resposta = pedir("/tv/$id", mapOf("append_to_response" to chaveTemp))
    val blocoTemp = resposta.optJSONObject(chaveTemp) ?: return emptyList()
    val capaTemporada = blocoTemp.optString("poster_path")
      .takeIf { it.isNotEmpty() && it != "null" }
      ?.let { IMG_STILL + it }
    val arr = blocoTemp.optJSONArray("episodes") ?: return emptyList()
    val saida = ArrayList<Episodio>(arr.length())
    for (i in 0 until arr.length()) {
      val e = arr.optJSONObject(i) ?: continue
      val numero = e.optInt("episode_number")
      if (numero <= 0) continue
      val nome = e.optString("name").takeIf { it.isNotBlank() } ?: "Episódio $numero"
      val sinopse = e.optString("overview")
      val still = e.optString("still_path").takeIf { it.isNotEmpty() && it != "null" }
      val duracao = e.optInt("runtime", 0).takeIf { it > 0 }
      saida.add(
        Episodio(
          numero = numero,
          temporada = temporada,
          nome = nome,
          sinopse = sinopse,
          miniatura = if (still != null) IMG_STILL + still else capaTemporada,
          duracaoMin = duracao
        )
      )
    }
    return saida
  }

  private fun ehDublado(nome: String): Boolean =
    Regex("dublad|dublagem|dobrad|dobragem|dub", RegexOption.IGNORE_CASE).containsMatchIn(nome)

  private fun ehLegendado(nome: String): Boolean =
    Regex("legendad|legenda|subtitul", RegexOption.IGNORE_CASE).containsMatchIn(nome)

  private fun nota(v: JSONObject): Int {
    val nome = v.optString("name")
    val ehPt = v.optString("iso_639_1").lowercase() == "pt"
    val doBrasil = v.optString("iso_3166_1").uppercase() == "BR"
    val dublado = ehDublado(nome)
    val legendado = ehLegendado(nome)

    val idioma = if (!ehPt) 1 else if (dublado) 4 else if (legendado) 2 else 3
    val tipo = when (v.optString("type")) {
      "Trailer" -> 3
      "Teaser" -> 2
      else -> 1
    }
    return idioma * 1000 + (if (ehPt && doBrasil) 100 else 0) + tipo * 10 +
      (if (v.optBoolean("official")) 1 else 0)
  }

  private suspend fun videosYoutube(tipo: Tipo, id: Int): List<JSONObject> {
    val resposta = pedir(
      "/" + tipo.tmdb + "/" + id + "/videos",
      mapOf("include_video_language" to "pt-BR,pt,en"),
      semIdioma = true
    )
    val arr = resposta.optJSONArray("results") ?: return emptyList()
    val vistos = HashSet<String>()
    val videos = ArrayList<JSONObject>()
    for (i in 0 until arr.length()) {
      val v = arr.optJSONObject(i) ?: continue
      val key = v.optString("key")
      if (v.optString("site") == "YouTube" && key.isNotEmpty() && vistos.add(key)) {
        videos.add(v)
      }
    }
    return videos
  }

  suspend fun trailer(tipo: Tipo, id: Int): String? {
    val videos = videosYoutube(tipo, id)
    return videos.maxByOrNull { nota(it) }?.optString("key")
  }

  /**
   * Lista de 1 a 2 trailers (Trailer ou Teaser) no YouTube, priorizando versoes em portugues.
   * Quando ha trailers em portugues, retorna apenas eles (ate [limite]); caso contrario,
   * retorna os melhores trailers disponiveis ou lista vazia se o titulo nao possuir trailer.
   */
  suspend fun trailers(tipo: Tipo, id: Int, limite: Int = 2): List<TrailerInfo> {
    val videos = videosYoutube(tipo, id)
    val promos = videos.filter {
      val t = it.optString("type")
      t.equals("Trailer", ignoreCase = true) || t.equals("Teaser", ignoreCase = true)
    }
    if (promos.isEmpty()) return emptyList()

    val emPortugues = promos.filter { it.optString("iso_639_1").equals("pt", ignoreCase = true) }
    val escolhidos = (if (emPortugues.isNotEmpty()) emPortugues else promos)
      .sortedByDescending { nota(it) }
      .take(limite)

    return escolhidos.map { v ->
      val nome = v.optString("name").ifBlank { "Trailer oficial" }
      val tipoBruto = v.optString("type")
      TrailerInfo(
        key = v.optString("key"),
        titulo = nome,
        tipo = if (tipoBruto.equals("Teaser", ignoreCase = true)) "Prévia" else "Trailer",
        emPortugues = v.optString("iso_639_1").equals("pt", ignoreCase = true),
        dublado = ehDublado(nome),
        legendado = ehLegendado(nome)
      )
    }
  }

  /**
   * Busca a classificacao indicativa brasileira (AL, A10, A12, A14, A16, A18)
   * e descritores de conteudo em portugues (ex: "violência, linguagem imprópria")
   * para exibir no canto superior esquerdo ao iniciar a reproducao, estilo Netflix.
   */
  suspend fun classificacao(tipo: Tipo, id: Int): ClassificacaoIndicativa? {
    if (id <= 0) return null
    return try {
      extrairClassificacao(pedirCompleto(tipo, id))
    } catch (_: Exception) {
      null
    }
  }

  private fun extrairClassificacao(resposta: JSONObject): ClassificacaoIndicativa {
    val generosIds = HashSet<Int>()
    val arrGen = resposta.optJSONArray("genres")
    if (arrGen != null) {
      for (i in 0 until arrGen.length()) {
        arrGen.optJSONObject(i)?.optInt("id", 0)?.takeIf { it > 0 }?.let { generosIds.add(it) }
      }
    }

    var certBr: String? = null
    var certUs: String? = null
    val descritoresCrus = LinkedHashSet<String>()

    val releaseDates = resposta.optJSONObject("release_dates")?.optJSONArray("results")
    if (releaseDates != null) {
      for (i in 0 until releaseDates.length()) {
        val pais = releaseDates.optJSONObject(i) ?: continue
        val iso = pais.optString("iso_3166_1").uppercase()
        if (iso != "BR" && iso != "US") continue
        val datas = pais.optJSONArray("release_dates") ?: continue
        for (j in 0 until datas.length()) {
          val d = datas.optJSONObject(j) ?: continue
          val c = d.optString("certification").trim()
          if (iso == "BR") {
            if (certBr.isNullOrBlank() && c.isNotEmpty()) certBr = c
            val descs = d.optJSONArray("descriptors")
            if (descs != null) {
              for (k in 0 until descs.length()) {
                val txt = descs.optString(k).trim()
                if (txt.isNotEmpty()) descritoresCrus.add(txt)
              }
            }
          } else if (iso == "US" && certUs.isNullOrBlank() && c.isNotEmpty()) {
            certUs = c
          }
        }
      }
    } else {
      val contentRatings = resposta.optJSONObject("content_ratings")?.optJSONArray("results")
      if (contentRatings != null) {
        for (i in 0 until contentRatings.length()) {
          val item = contentRatings.optJSONObject(i) ?: continue
          val iso = item.optString("iso_3166_1").uppercase()
          val rating = item.optString("rating").trim()
          if (iso == "BR") {
            if (certBr.isNullOrBlank() && rating.isNotEmpty()) certBr = rating
            val descs = item.optJSONArray("descriptors")
            if (descs != null) {
              for (k in 0 until descs.length()) {
                val txt = descs.optString(k).trim()
                if (txt.isNotEmpty()) descritoresCrus.add(txt)
              }
            }
          } else if (iso == "US" && certUs.isNullOrBlank() && rating.isNotEmpty()) {
            certUs = rating
          }
        }
      }
    }

    val idade = idadeDeCertificacaoBr(certBr)
      ?: idadeDeCertificacaoUs(certUs)
      ?: idadePorGeneros(generosIds)

    val selo = when (idade) {
      0 -> "AL"
      10 -> "A10"
      12 -> "A12"
      14 -> "A14"
      16 -> "A16"
      else -> "A18"
    }

    val traduzidos = descritoresCrus
      .mapNotNull { traduzirDescritor(it) }
      .distinct()
      .take(3)

    val textoDescritores = if (traduzidos.isNotEmpty()) {
      traduzidos.joinToString(", ")
    } else {
      descritoresPorGeneros(idade, generosIds)
    }

    return ClassificacaoIndicativa(
      selo = selo,
      idade = idade,
      descritores = textoDescritores
    )
  }

  private fun idadeDeCertificacaoBr(cert: String?): Int? {
    val limpo = cert?.trim()?.uppercase()?.removePrefix("A") ?: return null
    if (limpo.isEmpty()) return null
    return when {
      limpo == "L" || limpo == "LIVRE" || limpo == "ER" -> 0
      limpo.startsWith("10") -> 10
      limpo.startsWith("12") -> 12
      limpo.startsWith("14") -> 14
      limpo.startsWith("16") -> 16
      limpo.startsWith("18") -> 18
      else -> null
    }
  }

  private fun idadeDeCertificacaoUs(cert: String?): Int? {
    val limpo = cert?.trim()?.uppercase() ?: return null
    return when (limpo) {
      "G", "TV-Y", "TV-G" -> 0
      "PG", "TV-Y7", "TV-Y7-FV", "TV-PG" -> 10
      "PG-13" -> 12
      "TV-14" -> 14
      "R", "TV-MA" -> 16
      "NC-17" -> 18
      else -> null
    }
  }

  private fun idadePorGeneros(generos: Set<Int>): Int = when {
    generos.contains(27) -> 16 // Terror
    generos.contains(80) || generos.contains(53) || generos.contains(10752) || generos.contains(10768) -> 14
    generos.contains(28) || generos.contains(10759) || generos.contains(9648) -> 12
    generos.contains(10762) || generos.contains(10751) || generos.contains(16) -> 0
    else -> 12
  }

  private fun traduzirDescritor(cru: String): String? {
    val norm = cru.trim().lowercase()
    if (norm.isEmpty()) return null
    return when {
      norm.contains("sexual violence") || norm.contains("violência sexual") -> "violência sexual"
      norm.contains("extreme violence") || norm.contains("violência extrema") -> "violência extrema"
      norm.contains("violence") || norm.contains("violência") -> "violência"
      norm.contains("inappropriate language") || norm.contains("profanity") || norm.contains("linguagem") -> "linguagem imprópria"
      norm.contains("sexual") || norm.contains("sexo") -> "conteúdo sexual"
      norm.contains("nudity") || norm.contains("nudez") -> "nudez"
      norm.contains("illegal drugs") || norm.contains("drogas ilícitas") -> "drogas ilícitas"
      norm.contains("legal drugs") || norm.contains("drogas lícitas") -> "drogas lícitas"
      norm.contains("drug") || norm.contains("droga") -> "drogas"
      norm.contains("fear") || norm.contains("medo") -> "medo"
      norm.contains("sensitive") || norm.contains("sensíve") -> "temas sensíveis"
      norm.contains("criminal") || norm.contains("criminoso") -> "atos criminosos"
      norm.contains("self-harm") || norm.contains("suic") -> "temas sensíveis"
      else -> cru.lowercase()
    }
  }

  private fun descritoresPorGeneros(idade: Int, generos: Set<Int>): String {
    if (idade == 0) return "livre para todos os públicos"
    val lista = LinkedHashSet<String>()
    if (generos.contains(27)) {
      lista.add("medo")
      lista.add("violência")
    }
    if (generos.contains(28) || generos.contains(10759) || generos.contains(10752) || generos.contains(10768)) {
      lista.add("violência")
    }
    if (generos.contains(80) || generos.contains(53)) {
      lista.add("violência")
      if (idade >= 14) lista.add("linguagem imprópria")
    }
    if (generos.contains(10749) && idade >= 14) {
      lista.add("conteúdo sexual")
    }
    if (generos.contains(18) && idade >= 14) {
      lista.add("temas sensíveis")
    }
    if (generos.contains(35) && idade >= 12) {
      lista.add("linguagem imprópria")
    }
    if (lista.isEmpty()) {
      return when {
        idade >= 18 -> "violência extrema, conteúdo sexual"
        idade >= 16 -> "violência, linguagem imprópria"
        idade >= 14 -> "violência, temas sensíveis"
        idade >= 12 -> "violência, linguagem imprópria"
        else -> "violência fantasiosa"
      }
    }
    return lista.take(2).joinToString(", ")
  }
}
