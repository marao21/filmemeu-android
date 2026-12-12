package com.filmemeu.app.data

import android.content.Context
import com.filmemeu.app.net.Http
import com.filmemeu.app.net.HttpErro
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Um link de reproducao de um canal de TV ao vivo (principal ou reserva).
 */
data class StreamCanalTv(
  val url: String,
  val referer: String? = null,
  val userAgent: String? = null
)

/**
 * Um canal de TV ao vivo vindo das playlists publicas do repositorio `iptv-org/iptv`
 * ou de listas M3U adicionadas pelo administrador, agrupando links repetidos do mesmo canal.
 */
data class CanalTv(
  val id: String,
  val nome: String,
  val logo: String?,
  val categoria: String,
  val url: String,
  val referer: String? = null,
  val userAgent: String? = null,
  val alternativas: List<StreamCanalTv> = listOf(StreamCanalTv(url, referer, userAgent))
)

/**
 * Uma fonte/playlist M3U (padrao `iptv-org/iptv` ou adicionada pelo usuario).
 */
data class FontePlaylistTv(
  val chave: String,
  val rotulo: String,
  val url: String,
  val infantilSeguro: Boolean = false,
  val personalizada: Boolean = false
)

/**
 * Leitor, gerenciador e cache das listas M3U de TV ao vivo.
 */
object Iptv {

  private const val TTL_CACHE_MS = 30L * 60L * 1000L
  private const val LIMITE_CANAIS_PLAYLIST = 25_000
  private const val DIR_CACHE_IPTV = "iptv_cache_v2"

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

  private const val COLECAO_CONFIG = "app_config"
  private const val DOC_IPTV = "iptv_listas"
  private const val DOC_PATH_IPTV = "$COLECAO_CONFIG/$DOC_IPTV"
  private const val CHAVE_CUSTOM_GLOBAL = "listas_custom_global"
  private const val CHAVE_OCULTAS_GLOBAL = "listas_ocultas_global"
  private const val MAX_CUSTOM_LISTAS = 30
  private const val MAX_OCULTAS_LISTAS = 20

  data class ConfigIptvNuvem(
    val custom: List<FontePlaylistTv>,
    val ocultas: Set<String>
  )

  private fun prefsListas(ctx: Context) =
    ctx.getSharedPreferences("iptv_listas", Context.MODE_PRIVATE)

  private fun lerListasCustom(ctx: Context): List<FontePlaylistTv> {
    val cru = prefsListas(ctx).getString(CHAVE_CUSTOM_GLOBAL, null) ?: return emptyList()
    return try {
      val arr = JSONArray(cru)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val chave = obj.optString("chave").trim()
          val rotulo = obj.optString("rotulo").trim()
          val url = obj.optString("url").trim()
          if (chave.isNotEmpty() && rotulo.isNotEmpty() && url.isNotEmpty()) {
            add(
              FontePlaylistTv(
                chave = chave,
                rotulo = rotulo,
                url = url,
                infantilSeguro = true,
                personalizada = true
              )
            )
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun salvarListasCustomLocal(ctx: Context, listas: List<FontePlaylistTv>) {
    val arr = JSONArray()
    listas.forEach { f ->
      arr.put(
        JSONObject()
          .put("chave", f.chave)
          .put("rotulo", f.rotulo)
          .put("url", f.url)
      )
    }
    prefsListas(ctx).edit().putString(CHAVE_CUSTOM_GLOBAL, arr.toString()).apply()
  }

  private fun lerOcultas(ctx: Context): Set<String> {
    val cru = prefsListas(ctx).getString(CHAVE_OCULTAS_GLOBAL, null) ?: return emptySet()
    return try {
      val arr = JSONArray(cru)
      buildSet {
        for (i in 0 until arr.length()) {
          arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
        }
      }
    } catch (_: Exception) {
      emptySet()
    }
  }

  private fun salvarOcultasLocal(ctx: Context, chaves: Set<String>) {
    val arr = JSONArray()
    chaves.forEach { arr.put(it) }
    prefsListas(ctx).edit().putString(CHAVE_OCULTAS_GLOBAL, arr.toString()).apply()
  }

  fun fontesPara(ctx: Context, infantil: Boolean): List<FontePlaylistTv> {
    val ocultas = lerOcultas(ctx)
    val custom = lerListasCustom(ctx)
    val padraoVisiveis = FONTES_PADRAO.filter {
      (!infantil || it.infantilSeguro) && it.chave !in ocultas
    }
    return custom + padraoVisiveis
  }

  fun fontesPara(infantil: Boolean): List<FontePlaylistTv> =
    if (infantil) FONTES_PADRAO.filter { it.infantilSeguro } else FONTES_PADRAO

  fun existemListasPadraoOcultas(ctx: Context, infantil: Boolean): Boolean {
    val ocultas = lerOcultas(ctx)
    return FONTES_PADRAO.any { (!infantil || it.infantilSeguro) && it.chave in ocultas }
  }

  private fun deSnapshotConfig(doc: DocumentSnapshot): ConfigIptvNuvem? {
    if (!doc.exists()) return null
    val customBruto = doc.get("custom") as? List<*> ?: emptyList<Any>()
    val custom = customBruto.mapNotNull { item ->
      val m = item as? Map<*, *> ?: return@mapNotNull null
      val chave = (m["chave"] as? String)?.trim().orEmpty()
      val rotulo = (m["rotulo"] as? String)?.trim().orEmpty()
      val url = (m["url"] as? String)?.trim().orEmpty()
      if (chave.isNotEmpty() && rotulo.isNotEmpty() && url.isNotEmpty()) {
        FontePlaylistTv(
          chave = chave,
          rotulo = rotulo,
          url = url,
          infantilSeguro = true,
          personalizada = true
        )
      } else {
        null
      }
    }.take(MAX_CUSTOM_LISTAS)

    val ocultasBruto = doc.get("ocultas") as? List<*> ?: emptyList<Any>()
    val ocultas = ocultasBruto
      .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
      .take(MAX_OCULTAS_LISTAS)
      .toSet()

    return ConfigIptvNuvem(custom = custom, ocultas = ocultas)
  }

  /**
   * Observa `/app_config/iptv_listas` no Firestore (somente quando autenticado) para
   * sincronizar em tempo real as listas configuradas pelo administrador.
   */
  fun observarConfigNuvem(ctx: Context): Flow<ConfigIptvNuvem?> = callbackFlow {
    if (!Conta.entrou) {
      trySend(null)
      awaitClose {}
      return@callbackFlow
    }
    val appCtx = ctx.applicationContext
    val registration = runCatching {
      val docRef = firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_IPTV)
      docRef.addSnapshotListener { snapshot, error ->
        if (error != null) {
          runCatching { handleFirestoreError(error, OperationType.GET, DOC_PATH_IPTV) }
          trySend(null)
          return@addSnapshotListener
        }
        val cfg = snapshot?.let { deSnapshotConfig(it) }
        if (cfg != null) {
          salvarListasCustomLocal(appCtx, cfg.custom)
          salvarOcultasLocal(appCtx, cfg.ocultas)
        }
        trySend(cfg)
      }
    }.onFailure {
      trySend(null)
    }.getOrNull()
    awaitClose { runCatching { registration?.remove() } }
  }

  fun sugerirNomeLista(url: String): String {
    val parsed = url.toHttpUrlOrNull()
    val seg = parsed?.pathSegments
      ?.lastOrNull { it.isNotBlank() }
      ?.replace(Regex("""\.(m3u8?|txt)$""", RegexOption.IGNORE_CASE), "")
      ?.replace(Regex("""[_-]+"""), " ")
      ?.trim()
      .orEmpty()
    val host = parsed?.host?.removePrefix("www.").orEmpty()
    return when {
      seg.isNotBlank() && !seg.equals("index", ignoreCase = true) && !seg.equals("all", ignoreCase = true) ->
        seg.replaceFirstChar { it.uppercaseChar() }.take(32)
      host.isNotBlank() -> host.take(32)
      else -> "Minha lista"
    }
  }

  private suspend fun salvarConfigAdminNoFirestore(
    ctx: Context,
    custom: List<FontePlaylistTv>,
    ocultas: Set<String>
  ): Result<Unit> {
    val appCtx = ctx.applicationContext
    val uid = Conta.usuarioId
    if (uid.isNullOrBlank() || !Conta.ehAdmin) {
      return Result.failure(
        IllegalStateException("Apenas o administrador (${Conta.EMAIL_ADMIN}) pode alterar as listas de TV.")
      )
    }

    val customLimitado = custom.take(MAX_CUSTOM_LISTAS)
    val ocultasLimitadas = ocultas.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(MAX_OCULTAS_LISTAS)
    val listaMaps = customLimitado.map { f ->
      mapOf(
        "chave" to f.chave.trim().take(80),
        "rotulo" to f.rotulo.trim().take(40),
        "url" to f.url.trim().take(500)
      )
    }

    val docRef = firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_IPTV)
    var operacao = OperationType.WRITE
    return try {
      val existente = try {
        operacao = OperationType.GET
        docRef.get().await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, DOC_PATH_IPTV)
      }

      if (!existente.exists()) {
        operacao = OperationType.CREATE
        val payload = mapOf(
          "custom" to listaMaps,
          "ocultas" to ocultasLimitadas,
          "atualizadoPorUid" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
      } else {
        operacao = OperationType.UPDATE
        val payload = mapOf(
          "custom" to listaMaps,
          "ocultas" to ocultasLimitadas,
          "atualizadoPorUid" to uid,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.update(payload).await()
      }

      salvarListasCustomLocal(appCtx, customLimitado)
      salvarOcultasLocal(appCtx, ocultasLimitadas.toSet())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, operacao, DOC_PATH_IPTV) }
      Result.failure(
        IllegalStateException("Não foi possível salvar no Firestore. Verifique a conexão e tente novamente.")
      )
    }
  }

  suspend fun adicionarListaAdmin(
    ctx: Context,
    nome: String?,
    urlBruta: String
  ): Result<FontePlaylistTv> {
    if (!Conta.ehAdmin || Conta.usuarioId.isNullOrBlank()) {
      return Result.failure(
        IllegalStateException("Apenas o administrador (${Conta.EMAIL_ADMIN}) pode adicionar listas de TV.")
      )
    }
    val url = urlBruta.trim()
    val httpUrl = url.toHttpUrlOrNull()
    if (httpUrl == null ||
      (httpUrl.scheme != "http" && httpUrl.scheme != "https") ||
      url.length < 8 ||
      url.length > 500
    ) {
      return Result.failure(
        IllegalArgumentException("Informe um link válido começando com http:// ou https:// (até 500 caracteres).")
      )
    }
    val rotulo = nome?.trim()?.take(40).orEmpty().ifBlank { sugerirNomeLista(url) }

    val ocultasAtuais = lerOcultas(ctx).toMutableSet()
    val customAtuais = lerListasCustom(ctx).toMutableList()

    // Se for exatamente uma lista padrao oculta e sem nome customizado, reativa ela.
    val padraoIgual = FONTES_PADRAO.firstOrNull { it.url.equals(url, ignoreCase = true) }
    if (padraoIgual != null && nome.isNullOrBlank() && ocultasAtuais.remove(padraoIgual.chave)) {
      return salvarConfigAdminNoFirestore(ctx, customAtuais, ocultasAtuais).map { padraoIgual }
    }

    val existenteIdx = customAtuais.indexOfFirst { it.url == url }
    val alvo = if (existenteIdx >= 0) {
      val atualizada = customAtuais[existenteIdx].copy(rotulo = rotulo)
      customAtuais[existenteIdx] = atualizada
      atualizada
    } else {
      if (customAtuais.size >= MAX_CUSTOM_LISTAS) {
        return Result.failure(
          IllegalStateException("Limite máximo de $MAX_CUSTOM_LISTAS listas personalizadas atingido.")
        )
      }
      val chave = "custom_${System.currentTimeMillis()}_${url.hashCode().toUInt()}"
      val nova = FontePlaylistTv(
        chave = chave,
        rotulo = rotulo,
        url = url,
        infantilSeguro = true,
        personalizada = true
      )
      customAtuais.add(0, nova)
      nova
    }

    return salvarConfigAdminNoFirestore(ctx, customAtuais, ocultasAtuais).map { alvo }
  }

  suspend fun excluirListaAdmin(ctx: Context, fonte: FontePlaylistTv): Result<Unit> {
    if (!Conta.ehAdmin || Conta.usuarioId.isNullOrBlank()) {
      return Result.failure(
        IllegalStateException("Apenas o administrador (${Conta.EMAIL_ADMIN}) pode remover listas de TV.")
      )
    }

    val ocultasAtuais = lerOcultas(ctx).toMutableSet()
    val customAtuais = lerListasCustom(ctx).toMutableList()
    if (fonte.personalizada) {
      customAtuais.removeAll { it.chave == fonte.chave }
    } else {
      ocultasAtuais.add(fonte.chave)
    }

    val res = salvarConfigAdminNoFirestore(ctx, customAtuais, ocultasAtuais)
    if (res.isSuccess) {
      cacheMemoria.remove(fonte.chave)
      runCatching {
        File(File(ctx.cacheDir, DIR_CACHE_IPTV), "${fonte.chave}.m3u").delete()
        File(File(ctx.cacheDir, "iptv_cache"), "${fonte.chave}.m3u").delete()
      }
    }
    return res
  }

  suspend fun restaurarListasPadraoAdmin(ctx: Context): Result<Unit> {
    if (!Conta.ehAdmin || Conta.usuarioId.isNullOrBlank()) {
      return Result.failure(
        IllegalStateException("Apenas o administrador (${Conta.EMAIL_ADMIN}) pode restaurar listas padrão.")
      )
    }
    val customAtuais = lerListasCustom(ctx)
    return salvarConfigAdminNoFirestore(ctx, customAtuais, emptySet())
  }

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

    val dirCache = File(ctx.cacheDir, DIR_CACHE_IPTV).apply { mkdirs() }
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

    val arqTemp = File(dirCache, "${fonte.chave}.m3u.tmp")
    val baixou = baixarPlaylistParaArquivo(fonte.url, arqTemp)
    if (baixou) {
      val parsed = runCatching {
        arqTemp.bufferedReader(Charsets.UTF_8).use { parseM3u(it) }
      }.getOrNull().orEmpty()
      if (parsed.isNotEmpty()) {
        if (arqCache.exists()) arqCache.delete()
        if (!arqTemp.renameTo(arqCache)) {
          runCatching { arqTemp.copyTo(arqCache, overwrite = true) }
          arqTemp.delete()
        }
        cacheMemoria[fonte.chave] = CachePlaylist(parsed, System.currentTimeMillis())
        return@withContext parsed
      }
      arqTemp.delete()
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

  private fun baixarPlaylistParaArquivo(url: String, destino: File): Boolean {
    val clienteLista = Http.cliente.newBuilder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .build()
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", Http.UA)
      .header("Accept", "*/*")
      .build()
    return clienteLista.newCall(req).execute().use { r ->
      if (!r.isSuccessful) throw HttpErro(r.code, "")
      val body = r.body ?: return@use false
      body.byteStream().use { input ->
        destino.outputStream().use { out ->
          input.copyTo(out)
        }
      }
      destino.length() > 8L
    }
  }

  private class GrupoCanalAcumulador(
    val id: String,
    var nome: String,
    var logo: String?,
    var categoria: String,
    val streams: LinkedHashMap<String, StreamCanalTv> = LinkedHashMap()
  )

  internal fun parseM3u(reader: BufferedReader): List<CanalTv> {
    val grupos = ArrayList<GrupoCanalAcumulador>(256)
    val indicePorChave = HashMap<String, Int>(256)
    val urlsVistas = HashSet<String>(512)

    var pendenteNome = ""
    var pendenteId = ""
    var pendenteLogo: String? = null
    var pendenteCategoria = "Geral"
    var pendenteReferer: String? = null
    var pendenteUserAgent: String? = null
    var temExtInf = false

    reader.forEachLine { raw ->
      if (grupos.size >= LIMITE_CANAIS_PLAYLIST) return@forEachLine
      val linha = raw.trimStart('\uFEFF').trim()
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

          val idxVirgula = encontrarVirgulaTituloExtInf(linha)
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
          val tituloLimpo = tituloBruto.takeIf { it.isNotBlank() && it != "-" } ?: tvgName
          pendenteNome = limparNomeCanal(tituloLimpo)
        }
        linha.startsWith("#EXTGRP:", ignoreCase = true) -> {
          val grp = linha.substringAfter(":", "").trim()
          if (grp.isNotEmpty() && pendenteCategoria == "Geral") {
            pendenteCategoria = traduzirCategoria(grp)
          }
        }
        linha.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
          val opt = linha.substringAfter(":", "").trim()
          val eq = opt.indexOf('=')
          if (eq > 0) {
            val k = opt.substring(0, eq).trim().lowercase()
            val v = opt.substring(eq + 1).trim().removeSurrounding("\"")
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
          val (urlLimpa, pipeReferer, pipeUserAgent) = separarOpcoesPipeUrl(linha)
          val refFinal = pipeReferer ?: pendenteReferer
          val uaFinal = pipeUserAgent ?: pendenteUserAgent
          if (temExtInf && urlLimpa.isNotEmpty() && urlsVistas.add(urlLimpa)) {
            val nomeFinal = pendenteNome.ifBlank { "Canal ${grupos.size + 1}" }
            val chaveGrupo = normalizarChaveNome(nomeFinal)
            val stream = StreamCanalTv(
              url = urlLimpa,
              referer = refFinal,
              userAgent = uaFinal
            )
            val idxExistente = if (chaveGrupo.isNotEmpty()) indicePorChave[chaveGrupo] else null
            if (idxExistente != null) {
              val g = grupos[idxExistente]
              g.streams.putIfAbsent(urlLimpa, stream)
              if (g.logo.isNullOrBlank() && !pendenteLogo.isNullOrBlank()) {
                g.logo = pendenteLogo
              }
              if (g.categoria == "Geral" && pendenteCategoria != "Geral") {
                g.categoria = pendenteCategoria
              }
            } else {
              val idFinal = pendenteId.ifBlank { "${nomeFinal}_${urlLimpa.hashCode()}" }
              val novo = GrupoCanalAcumulador(
                id = idFinal,
                nome = nomeFinal,
                logo = pendenteLogo,
                categoria = pendenteCategoria
              )
              novo.streams[urlLimpa] = stream
              if (chaveGrupo.isNotEmpty()) {
                indicePorChave[chaveGrupo] = grupos.size
              }
              grupos.add(novo)
            }
          }
          temExtInf = false
        }
      }
    }

    return grupos.map { g ->
      val streamsOrdenados = g.streams.values.sortedWith(
        compareBy<StreamCanalTv>(
          { if (it.url.startsWith("https://", ignoreCase = true)) 0 else 1 },
          {
            val u = it.url.lowercase()
            when {
              u.contains(".m3u8") || u.contains("/hls/") -> 0
              u.endsWith(".mp4") -> 1
              else -> 2
            }
          }
        )
      )
      val principal = streamsOrdenados.first()
      CanalTv(
        id = g.id,
        nome = g.nome,
        logo = g.logo,
        categoria = g.categoria,
        url = principal.url,
        referer = principal.referer,
        userAgent = principal.userAgent,
        alternativas = streamsOrdenados
      )
    }
  }

  @Volatile
  var filaTvAtiva: List<CanalTv> = emptyList()
    private set

  @Volatile
  var nomeListaTvAtiva: String = "TV ao Vivo"
    private set

  fun definirFilaTv(canais: List<CanalTv>, nomeLista: String) {
    filaTvAtiva = canais
    nomeListaTvAtiva = nomeLista.ifBlank { "TV ao Vivo" }
  }

  /**
   * Retorna todos os links conhecidos para o canal (da propria lista + de outras
   * listas ja carregadas em memoria), sem repeticao de URL.
   */
  fun alternativasParaCanal(canal: CanalTv): List<StreamCanalTv> {
    val vistos = LinkedHashSet<String>()
    val saida = ArrayList<StreamCanalTv>()
    fun adicionar(s: StreamCanalTv) {
      if (s.url.isNotBlank() && vistos.add(s.url)) {
        saida.add(s)
      }
    }
    canal.alternativas.forEach(::adicionar)
    if (saida.isEmpty()) {
      adicionar(StreamCanalTv(canal.url, canal.referer, canal.userAgent))
    }
    val chaveAlvo = normalizarChaveNome(canal.nome)
    if (chaveAlvo.isNotEmpty()) {
      cacheMemoria.values.forEach { cp ->
        cp.canais.forEach { outro ->
          if (normalizarChaveNome(outro.nome) == chaveAlvo) {
            outro.alternativas.forEach(::adicionar)
            if (outro.alternativas.isEmpty()) {
              adicionar(StreamCanalTv(outro.url, outro.referer, outro.userAgent))
            }
          }
        }
      }
    }
    return saida
  }

  internal fun separarOpcoesPipeUrl(linha: String): Triple<String, String?, String?> {
    val idxPipe = linha.indexOf('|')
    if (idxPipe <= 0) return Triple(linha.trim(), null, null)
    val urlLimpa = linha.substring(0, idxPipe).trim()
    val cauda = linha.substring(idxPipe + 1).trim()
    var ref: String? = null
    var ua: String? = null
    for (parte in cauda.split('&')) {
      val eq = parte.indexOf('=')
      if (eq <= 0) continue
      val chave = parte.substring(0, eq).trim().lowercase()
      val bruto = parte.substring(eq + 1).trim()
      val valor = runCatching {
        java.net.URLDecoder.decode(bruto, "UTF-8")
      }.getOrDefault(bruto).trim()
      if (valor.isEmpty()) continue
      when (chave) {
        "referer", "referrer", "http-referer", "http-referrer" -> ref = valor
        "user-agent", "http-user-agent" -> ua = valor
      }
    }
    return Triple(urlLimpa, ref, ua)
  }

  private fun encontrarVirgulaTituloExtInf(linha: String): Int {
    var entreAspas = false
    for (i in linha.indices) {
      val c = linha[i]
      if (c == '"') {
        entreAspas = !entreAspas
      } else if (c == ',' && !entreAspas) {
        return i
      }
    }
    return linha.lastIndexOf(',')
  }

  private val REGEX_TAG_COLCHETES = Regex(
    """\s*[\(\[]\s*(?:Geo-?blocked|Not\s*24/?7|\d{3,4}p(?:60|50)?|4K|UHD|FHD|HD|SD|H\.?265|H\.?264|HEVC|HLS|MPEG-?TS|Backup|Alt|Mirror|Principal|Reserva|Link\s*\d+|Op[cç][aã]o\s*\d+|Serv(?:er|idor)\s*\d+)\s*[\)\]]""",
    RegexOption.IGNORE_CASE
  )
  private val REGEX_SUFIXO_SEP = Regex(
    """\s*[-–|•]\s*(?:\d{3,4}p(?:60|50)?|4K|UHD|FHD|HD|SD|HEVC|Backup|Alt|Mirror|Link\s*\d+|Op[cç][aã]o\s*\d+|Serv(?:er|idor)\s*\d+)\s*$""",
    RegexOption.IGNORE_CASE
  )
  private val REGEX_SUFIXO_SOLTO = Regex(
    """(?<=\S)\s+(?:\d{3,4}p(?:60|50)?|4K|UHD|FHD|HD|SD|HEVC|Backup|Alt|Mirror|Link\s*\d+|Op[cç][aã]o\s*\d+|Serv(?:er|idor)\s*\d+)\s*$""",
    RegexOption.IGNORE_CASE
  )

  private fun limparNomeCanal(raw: String): String {
    var nome = raw.trim()
    repeat(3) {
      val proximo = nome
        .replace(REGEX_TAG_COLCHETES, "")
        .replace(REGEX_SUFIXO_SEP, "")
        .replace(REGEX_SUFIXO_SOLTO, "")
        .trim()
      if (proximo == nome || proximo.isEmpty()) return@repeat
      nome = proximo
    }
    return nome
      .replace(Regex("""\s{2,}"""), " ")
      .trim(' ', '-', '|', '•')
  }

  internal fun normalizarChaveNome(nome: String): String {
    val limpo = limparNomeCanal(nome)
    val semAcento = Normalizer.normalize(limpo, Normalizer.Form.NFD)
      .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
    return semAcento
      .lowercase()
      .replace("&", "e")
      .replace(Regex("""[^a-z0-9]"""), "")
  }

  internal fun buscarNomePorUrlEmCache(url: String): String? {
    val alvo = url.trim()
    if (alvo.isEmpty()) return null
    cacheMemoria.values.forEach { cp ->
      cp.canais.forEach { canal ->
        if (canal.url == alvo || canal.alternativas.any { it.url == alvo }) {
          return canal.nome
        }
      }
    }
    return null
  }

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

  /* ----- canais favoritos locais + nuvem por perfil ----- */

  private fun prefs(ctx: Context) =
    ctx.getSharedPreferences("iptv_favoritos", Context.MODE_PRIVATE)

  private fun perfilAtualId(): String =
    Conta.perfil?.id ?: "sozinho"

  private fun lerConjuntoPrefs(ctx: Context, chave: String): Set<String> {
    val cru = prefs(ctx).getString(chave, null) ?: return emptySet()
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

  private fun salvarConjuntoPrefs(ctx: Context, chave: String, valores: Set<String>) {
    val arr = JSONArray()
    valores.forEach { arr.put(it) }
    prefs(ctx).edit().putString(chave, arr.toString()).apply()
  }

  internal fun favoritosParaPerfil(ctx: Context, perfilId: String): Set<String> =
    lerConjuntoPrefs(ctx, "fav_urls:$perfilId")

  internal fun favoritosNomesParaPerfil(ctx: Context, perfilId: String): Set<String> =
    lerConjuntoPrefs(ctx, "fav_nomes:$perfilId")

  internal fun substituirFavoritos(
    ctx: Context,
    perfilId: String,
    urls: Set<String>,
    nomesChave: Set<String>
  ) {
    val arrUrls = JSONArray().apply { urls.forEach { put(it) } }
    val arrNomes = JSONArray().apply { nomesChave.forEach { put(it) } }
    prefs(ctx).edit()
      .putString("fav_urls:$perfilId", arrUrls.toString())
      .putString("fav_nomes:$perfilId", arrNomes.toString())
      .apply()
  }

  internal fun jaMigrouFavoritos(ctx: Context, uid: String, perfilId: String): Boolean =
    prefs(ctx).getBoolean("fav_tv_migrada_v1:$uid:$perfilId", false)

  internal fun marcarMigradoFavoritos(ctx: Context, uid: String, perfilId: String) {
    prefs(ctx).edit().putBoolean("fav_tv_migrada_v1:$uid:$perfilId", true).apply()
  }

  fun favoritos(ctx: Context): Set<String> =
    favoritosParaPerfil(ctx, perfilAtualId())

  fun favoritosEstado(ctx: Context): EstadoFavoritosTv {
    val perfil = perfilAtualId()
    return EstadoFavoritosTv(
      urls = favoritosParaPerfil(ctx, perfil),
      nomesChave = favoritosNomesParaPerfil(ctx, perfil)
    )
  }

  fun canalEhFavorito(canal: CanalTv, estado: EstadoFavoritosTv): Boolean {
    if (canal.url in estado.urls || canal.alternativas.any { it.url in estado.urls }) {
      return true
    }
    val chaveNome = normalizarChaveNome(canal.nome)
    return chaveNome.isNotEmpty() && chaveNome in estado.nomesChave
  }

  fun alternarFavorito(ctx: Context, canal: CanalTv): EstadoFavoritosTv {
    val perfil = perfilAtualId()
    val atual = favoritosEstado(ctx)
    val estavaFavorito = canalEhFavorito(canal, atual)

    val urlsRelacionadas = LinkedHashSet<String>().apply {
      if (canal.url.isNotBlank()) add(canal.url)
      canal.alternativas.forEach { if (it.url.isNotBlank()) add(it.url) }
    }
    val chaveNome = normalizarChaveNome(canal.nome)

    val novasUrls = atual.urls.toMutableSet()
    val novosNomes = atual.nomesChave.toMutableSet()
    if (estavaFavorito) {
      novasUrls.removeAll(urlsRelacionadas)
      if (chaveNome.isNotEmpty()) novosNomes.remove(chaveNome)
    } else {
      if (canal.url.isNotBlank()) novasUrls.add(canal.url)
      if (chaveNome.isNotEmpty()) novosNomes.add(chaveNome)
    }

    substituirFavoritos(ctx, perfil, novasUrls, novosNomes)
    FavoritosNuvem.agendarSyncCanalTv(
      ctx = ctx,
      urlsRelacionadas = urlsRelacionadas,
      urlPrincipal = canal.url,
      nome = canal.nome,
      adicionado = !estavaFavorito
    )
    return EstadoFavoritosTv(urls = novasUrls, nomesChave = novosNomes)
  }

  fun alternarFavorito(ctx: Context, url: String): Set<String> {
    val perfil = perfilAtualId()
    val atual = favoritosParaPerfil(ctx, perfil).toMutableSet()
    val adicionado = atual.add(url)
    if (!adicionado) atual.remove(url)
    salvarConjuntoPrefs(ctx, "fav_urls:$perfil", atual)
    FavoritosNuvem.agendarSyncCanalTv(
      ctx = ctx,
      urlsRelacionadas = listOf(url),
      urlPrincipal = url,
      nome = buscarNomePorUrlEmCache(url),
      adicionado = adicionado
    )
    return atual
  }
}
