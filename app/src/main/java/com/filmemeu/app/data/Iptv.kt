package com.filmemeu.app.data

import android.content.Context
import com.filmemeu.app.net.Http
import com.filmemeu.app.net.HttpErro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

/**
 * Um canal de TV ao vivo vindo das playlists publicas do repositorio `iptv-org/iptv`.
 */
data class CanalTv(
  val id: String,
  val nome: String,
  val logo: String?,
  val categoria: String,
  val url: String,
  val referer: String? = null,
  val userAgent: String? = null
)

/**
 * Uma fonte/playlist oficial do repositorio `https://github.com/iptv-org/iptv`.
 */
data class FontePlaylistTv(
  val chave: String,
  val rotulo: String,
  val url: String,
  val infantilSeguro: Boolean = false
)

/**
 * Leitor e cache das listas M3U oficiais do projeto `iptv-org/iptv`.
 */
object Iptv {

  private const val TTL_CACHE_MS = 30L * 60L * 1000L
  private const val LIMITE_CANAIS_PLAYLIST = 800

  val FONTES_PADRAO = listOf(
    FontePlaylistTv(
      chave = "br",
      rotulo = "Brasil",
      url = "https://iptv-org.github.io/iptv/countries/br.m3u",
      infantilSeguro = false
    ),
    FontePlaylistTv(
      chave = "por",
      rotulo = "Português",
      url = "https://iptv-org.github.io/iptv/languages/por.m3u",
      infantilSeguro = false
    ),
    FontePlaylistTv(
      chave = "sports",
      rotulo = "Esportes",
      url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
      infantilSeguro = true
    ),
    FontePlaylistTv(
      chave = "movies",
      rotulo = "Filmes",
      url = "https://iptv-org.github.io/iptv/categories/movies.m3u",
      infantilSeguro = false
    ),
    FontePlaylistTv(
      chave = "news",
      rotulo = "Notícias",
      url = "https://iptv-org.github.io/iptv/categories/news.m3u",
      infantilSeguro = false
    ),
    FontePlaylistTv(
      chave = "kids",
      rotulo = "Infantil",
      url = "https://iptv-org.github.io/iptv/categories/kids.m3u",
      infantilSeguro = true
    ),
    FontePlaylistTv(
      chave = "animation",
      rotulo = "Animação",
      url = "https://iptv-org.github.io/iptv/categories/animation.m3u",
      infantilSeguro = true
    ),
    FontePlaylistTv(
      chave = "entertainment",
      rotulo = "Entretenimento",
      url = "https://iptv-org.github.io/iptv/categories/entertainment.m3u",
      infantilSeguro = false
    ),
    FontePlaylistTv(
      chave = "music",
      rotulo = "Música",
      url = "https://iptv-org.github.io/iptv/categories/music.m3u",
      infantilSeguro = true
    ),
    FontePlaylistTv(
      chave = "documentary",
      rotulo = "Documentários",
      url = "https://iptv-org.github.io/iptv/categories/documentary.m3u",
      infantilSeguro = true
    )
  )

  fun fontesPara(infantil: Boolean): List<FontePlaylistTv> =
    if (infantil) FONTES_PADRAO.filter { it.infantilSeguro } else FONTES_PADRAO

  private data class CachePlaylist(
    val canais: List<CanalTv>,
    val salvoEmMs: Long
  )

  private val cacheMemoria = ConcurrentHashMap<String, CachePlaylist>()

  private val REGEX_ATTR = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

  suspend fun carregarCanais(
    ctx: Context,
    fonte: FontePlaylistTv,
    forcarAtualizacao: Boolean = false
  ): List<CanalTv> = withContext(Dispatchers.IO) {
    val agora = System.currentTimeMillis()
    if (!forcarAtualizacao) {
      val emMem = cacheMemoria[fonte.chave]
      if (emMem != null && (agora - emMem.salvoEmMs) < TTL_CACHE_MS && emMem.canais.isNotEmpty()) {
        return@withContext emMem.canais
      }
    }

    val dirCache = File(ctx.cacheDir, "iptv_cache").apply { mkdirs() }
    val arqCache = File(dirCache, "${fonte.chave}.m3u")

    if (!forcarAtualizacao && arqCache.exists() && arqCache.length() > 32L &&
      (agora - arqCache.lastModified()) < TTL_CACHE_MS
    ) {
      val lidos = runCatching {
        arqCache.bufferedReader(Charsets.UTF_8).use { parseM3u(it) }
      }.getOrNull().orEmpty()
      if (lidos.isNotEmpty()) {
        cacheMemoria[fonte.chave] = CachePlaylist(lidos, arqCache.lastModified())
        return@withContext lidos
      }
    }

    val textoM3u = baixarPlaylist(fonte.url)
    if (textoM3u.isNotBlank()) {
      runCatching { arqCache.writeText(textoM3u, Charsets.UTF_8) }
      val parsed = parseM3u(textoM3u.reader().buffered())
      if (parsed.isNotEmpty()) {
        cacheMemoria[fonte.chave] = CachePlaylist(parsed, System.currentTimeMillis())
        return@withContext parsed
      }
    }

    // Se a rede falhar, aproveita o cache em disco mesmo expirado.
    if (arqCache.exists() && arqCache.length() > 32L) {
      val fallback = runCatching {
        arqCache.bufferedReader(Charsets.UTF_8).use { parseM3u(it) }
      }.getOrNull().orEmpty()
      if (fallback.isNotEmpty()) {
        cacheMemoria[fonte.chave] = CachePlaylist(fallback, agora - TTL_CACHE_MS + 60_000L)
        return@withContext fallback
      }
    }

    emptyList()
  }

  private fun baixarPlaylist(url: String): String {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", Http.UA)
      .header("Accept", "*/*")
      .build()
    return Http.cliente.newCall(req).execute().use { r ->
      if (!r.isSuccessful) throw HttpErro(r.code, "")
      r.body?.string().orEmpty()
    }
  }

  internal fun parseM3u(reader: BufferedReader): List<CanalTv> {
    val saida = ArrayList<CanalTv>(128)
    val urlsVistas = HashSet<String>()

    var pendenteNome = ""
    var pendenteId = ""
    var pendenteLogo: String? = null
    var pendenteCategoria = "Geral"
    var pendenteReferer: String? = null
    var pendenteUserAgent: String? = null
    var temExtInf = false

    reader.forEachLine { raw ->
      if (saida.size >= LIMITE_CANAIS_PLAYLIST) return@forEachLine
      val linha = raw.trim()
      if (linha.isEmpty()) return@forEachLine

      when {
        linha.startsWith("#EXTM3U", ignoreCase = true) -> Unit
        linha.startsWith("#EXTINF", ignoreCase = true) -> {
          temExtInf = true
          pendenteReferer = null
          pendenteUserAgent = null
          pendenteLogo = null
          pendenteId = ""
          pendenteCategoria = "Geral"

          val idxVirgula = linha.lastIndexOf(',')
          val cabecalho = if (idxVirgula >= 0) linha.substring(0, idxVirgula) else linha
          val tituloBruto = if (idxVirgula >= 0) linha.substring(idxVirgula + 1).trim() else ""

          var tvgName = ""
          REGEX_ATTR.findAll(cabecalho).forEach { m ->
            val chave = m.groupValues[1].lowercase()
            val valor = m.groupValues[2].trim()
            if (valor.isEmpty()) return@forEach
            when (chave) {
              "tvg-id" -> pendenteId = valor
              "tvg-name" -> tvgName = valor
              "tvg-logo" -> if (valor.startsWith("http", ignoreCase = true)) pendenteLogo = valor
              "group-title" -> pendenteCategoria = traduzirCategoria(valor)
              "http-referrer", "referrer" -> pendenteReferer = valor
              "http-user-agent", "user-agent" -> pendenteUserAgent = valor
            }
          }
          pendenteNome = limparNomeCanal(tituloBruto.ifBlank { tvgName })
        }
        linha.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
          val opt = linha.substringAfter(":", "").trim()
          val eq = opt.indexOf('=')
          if (eq > 0) {
            val k = opt.substring(0, eq).trim().lowercase()
            val v = opt.substring(eq + 1).trim()
            if (v.isNotEmpty()) {
              when (k) {
                "http-user-agent" -> pendenteUserAgent = v
                "http-referrer", "http-referer" -> pendenteReferer = v
              }
            }
          }
        }
        linha.startsWith("#") -> Unit
        linha.startsWith("http://", ignoreCase = true) || linha.startsWith("https://", ignoreCase = true) -> {
          if (temExtInf && urlsVistas.add(linha)) {
            val nomeFinal = pendenteNome.ifBlank { "Canal ${saida.size + 1}" }
            val idFinal = pendenteId.ifBlank { "${nomeFinal}_${linha.hashCode()}" }
            saida.add(
              CanalTv(
                id = idFinal,
                nome = nomeFinal,
                logo = pendenteLogo,
                categoria = pendenteCategoria,
                url = linha,
                referer = pendenteReferer,
                userAgent = pendenteUserAgent
              )
            )
          }
          temExtInf = false
        }
      }
    }
    return saida
  }

  private fun limparNomeCanal(raw: String): String =
    raw
      .replace(Regex("""\s*\((?:Geo-blocked|Not 24/7|1080p|720p|480p|360p)\)""", RegexOption.IGNORE_CASE), "")
      .replace(Regex("""\s*\[(?:Geo-blocked|Not 24/7)\]""", RegexOption.IGNORE_CASE), "")
      .trim()

  private fun traduzirCategoria(raw: String): String {
    val primeira = raw.split(';').firstOrNull()?.trim().orEmpty()
    if (primeira.isEmpty() || primeira.equals("Undefined", ignoreCase = true)) return "Geral"
    return when (primeira.lowercase()) {
      "general" -> "Geral"
      "news" -> "Notícias"
      "sports", "sport" -> "Esportes"
      "movies", "movie" -> "Filmes"
      "series" -> "Séries"
      "kids" -> "Infantil"
      "animation" -> "Animação"
      "music" -> "Música"
      "entertainment" -> "Entretenimento"
      "documentary" -> "Documentários"
      "education" -> "Educação"
      "culture" -> "Cultura"
      "religious" -> "Religioso"
      "comedy" -> "Comédia"
      "lifestyle" -> "Variedades"
      "science" -> "Ciência"
      "family" -> "Família"
      "classic" -> "Clássicos"
      else -> primeira
    }
  }

  /* ----- canais favoritos locais por perfil ----- */

  private fun prefs(ctx: Context) =
    ctx.getSharedPreferences("iptv_favoritos", Context.MODE_PRIVATE)

  private fun chaveFavoritos(): String =
    "fav_urls:" + (Conta.perfil?.id ?: "sozinho")

  fun favoritos(ctx: Context): Set<String> {
    val cru = prefs(ctx).getString(chaveFavoritos(), null) ?: return emptySet()
    return try {
      val arr = JSONArray(cru)
      buildSet {
        for (i in 0 until arr.length()) {
          arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
        }
      }
    } catch (_: Exception) {
      emptySet()
    }
  }

  fun alternarFavorito(ctx: Context, url: String): Set<String> {
    val atual = favoritos(ctx).toMutableSet()
    if (!atual.add(url)) atual.remove(url)
    val arr = JSONArray()
    atual.forEach { arr.put(it) }
    prefs(ctx).edit().putString(chaveFavoritos(), arr.toString()).apply()
    return atual
  }
}
