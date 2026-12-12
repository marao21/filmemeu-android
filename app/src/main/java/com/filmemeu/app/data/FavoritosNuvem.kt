package com.filmemeu.app.data

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * Estado dos canais favoritos de TV ao vivo do perfil atual, combinando
 * URLs diretas e chaves normalizadas de nome para casar o mesmo canal
 * entre listas diferentes (celular e Smart TV).
 */
data class EstadoFavoritosTv(
  val urls: Set<String> = emptySet(),
  val nomesChave: Set<String> = emptySet()
)

/**
 * Sincronizacao em tempo real (Cloud Firestore) dos favoritos do perfil:
 * - "Minha lista" (filmes, series e animes) em `/users/{uid}/favoritos/{favoritoId}`
 * - "Favoritos" de TV ao vivo em `/users/{uid}/favoritos_tv/{favTvId}`
 *
 * Garante que o usuario logado na mesma conta Google veja exatamente os mesmos
 * favoritos no celular e na Smart TV, preservando isolamento por perfil.
 */
object FavoritosNuvem {

  private const val IMG_POSTER = "https://image.tmdb.org/t/p/w342"
  private const val IMG_BACKDROP = "https://image.tmdb.org/t/p/w1280"
  private const val PERFIL_CONVIDADO_ID = "sozinho"
  private const val PERFIL_INFANTIL_LOCAL_ID = "infantil_local"

  private val REGEX_ID = Regex("^[a-zA-Z0-9_\\-]+$")
  private val escopoNuvem = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mutexesMigracao = ConcurrentHashMap<String, Mutex>()

  private fun mutexDe(chave: String): Mutex =
    mutexesMigracao.getOrPut(chave) { Mutex() }

  internal fun idValidoFirestore(id: String?): Boolean =
    !id.isNullOrBlank() && id.length <= 128 && REGEX_ID.matches(id)

  private fun perfilSincronizavel(perfilId: String?): Boolean {
    if (perfilId.isNullOrBlank()) return false
    if (perfilId == PERFIL_CONVIDADO_ID || perfilId == PERFIL_INFANTIL_LOCAL_ID) return false
    return idValidoFirestore(perfilId)
  }

  internal fun docIdFavorito(perfilId: String, tipo: Tipo, tmdbId: Int): String =
    "${perfilId}_${tipo.chave}_$tmdbId"

  internal fun sha256Hex24(texto: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(24)
    for (i in 0 until 12) {
      val b = digest[i].toInt() and 0xFF
      if (b < 0x10) sb.append('0')
      sb.append(b.toString(16))
    }
    return sb.toString()
  }

  internal fun docIdFavoritoTv(perfilId: String, urlNormalizada: String): String =
    "${perfilId}_${sha256Hex24(urlNormalizada)}"

  internal fun normalizarUrlTv(urlBruta: String?): String? {
    val cru = urlBruta?.trim().orEmpty()
    if (cru.length < 8 || cru.length > 1000) return null
    val norm = when {
      cru.startsWith("https://") || cru.startsWith("http://") -> cru
      cru.startsWith("https://", ignoreCase = true) -> "https://" + cru.substring(8)
      cru.startsWith("http://", ignoreCase = true) -> "http://" + cru.substring(7)
      else -> return null
    }
    if (norm.length < 8 || norm.length > 1000) return null
    return norm
  }

  private fun normalizarImagem(valor: String?, prefixo: String): String? {
    val limpo = valor?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    return when {
      limpo.startsWith("http://", ignoreCase = true) ||
        limpo.startsWith("https://", ignoreCase = true) -> limpo
      limpo.startsWith("/") -> prefixo + limpo
      else -> "$prefixo/$limpo"
    }
  }

  private fun timestampMs(doc: DocumentSnapshot, campo: String): Long {
    val ts = doc.getTimestamp(campo, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      ?: return 0L
    return (ts.seconds * 1000L + ts.nanoseconds / 1_000_000L).coerceAtLeast(0L)
  }

  internal fun criarPayloadFavorito(
    uid: String,
    perfilId: String,
    item: Item,
    salvoEmMs: Long,
    paraAtualizar: Boolean
  ): Map<String, Any> {
    val tituloLimpo = item.titulo.trim().ifEmpty { "Sem nome" }.take(200)
    val posterLimpo = item.cartaz?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val backdropLimpo = item.fundo?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val anoValido = item.ano?.takeIf { it in 1800..2200 }
    val notaValida = item.nota?.takeIf { !it.isNaN() && !it.isInfinite() && it in 0.0..10.0 }
    val sinopseLimpa = item.sinopse.trim().takeIf { it.isNotEmpty() && it != "null" }?.take(2000)
    val salvoSeguro = salvoEmMs.coerceAtLeast(0L)

    return buildMap {
      if (!paraAtualizar) {
        put("userId", uid)
        put("perfilId", perfilId)
        put("tmdbId", item.id)
        put("kind", item.tipo.chave)
        put("createdAt", FieldValue.serverTimestamp())
      }
      put("titulo", tituloLimpo)
      if (posterLimpo != null) put("poster", posterLimpo)
      if (backdropLimpo != null) put("backdrop", backdropLimpo)
      if (anoValido != null) put("ano", anoValido)
      if (notaValida != null) put("nota", notaValida)
      if (sinopseLimpa != null) put("sinopse", sinopseLimpa)
      put("salvoEmMs", salvoSeguro)
      put("updatedAt", FieldValue.serverTimestamp())
    }
  }

  internal fun criarPayloadFavoritoTv(
    uid: String,
    perfilId: String,
    urlNormalizada: String,
    nome: String?,
    salvoEmMs: Long,
    paraAtualizar: Boolean
  ): Map<String, Any> {
    val nomeLimpo = nome?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(120)
    val salvoSeguro = salvoEmMs.coerceAtLeast(0L)

    return buildMap {
      if (!paraAtualizar) {
        put("userId", uid)
        put("perfilId", perfilId)
        put("url", urlNormalizada)
        put("createdAt", FieldValue.serverTimestamp())
      }
      if (nomeLimpo != null) put("nome", nomeLimpo)
      put("salvoEmMs", salvoSeguro)
      put("updatedAt", FieldValue.serverTimestamp())
    }
  }

  private fun itemDe(doc: DocumentSnapshot): Pair<Item, Long>? {
    val tmdbId = (doc.getLong("tmdbId") ?: 0L).toInt()
    if (tmdbId <= 0) return null
    val tipo = Tipo.de(doc.getString("kind") ?: return null)
    val titulo = doc.getString("titulo")?.trim()?.ifEmpty { "Sem nome" } ?: "Sem nome"
    val poster = normalizarImagem(doc.getString("poster"), IMG_POSTER)
    val backdrop = normalizarImagem(doc.getString("backdrop"), IMG_BACKDROP)
    val ano = doc.getLong("ano")?.toInt()?.takeIf { it in 1800..2200 }
    val nota = doc.getDouble("nota")?.takeIf { !it.isNaN() && !it.isInfinite() && it in 0.0..10.0 }
    val sinopse = doc.getString("sinopse")?.trim().orEmpty()
    val salvoEmMs = (doc.getLong("salvoEmMs") ?: 0L).coerceAtLeast(0L)
      .let { if (it > 0L) it else timestampMs(doc, "updatedAt") }

    return Item(
      id = tmdbId,
      tipo = tipo,
      titulo = titulo,
      ano = ano,
      nota = nota,
      cartaz = poster,
      fundo = backdrop,
      sinopse = sinopse
    ) to salvoEmMs
  }

  /* ----- Minha lista (filmes, series e animes) ----- */

  fun agendarSyncMinhaLista(ctx: Context, item: Item, adicionado: Boolean) {
    val appCtx = ctx.applicationContext
    val uid = Conta.usuarioId
    val perfilId = Conta.perfil?.id
    if (!Conta.entrou || uid.isNullOrBlank() || !perfilSincronizavel(perfilId)) return
    escopoNuvem.launch {
      runCatching {
        sincronizarItemMinhaLista(appCtx, uid, perfilId!!, item, adicionado)
      }
    }
  }

  suspend fun sincronizarItemMinhaLista(
    ctx: Context,
    uid: String,
    perfilId: String,
    item: Item,
    adicionado: Boolean,
    salvoEmMs: Long = System.currentTimeMillis()
  ) {
    if (!idValidoFirestore(uid) || !perfilSincronizavel(perfilId) || item.id <= 0) return
    val favoritoId = docIdFavorito(perfilId, item.tipo, item.id)
    if (!idValidoFirestore(favoritoId)) return
    val path = "users/$uid/favoritos/$favoritoId"
    val docRef = firestoreDb(ctx.applicationContext)
      .collection("users")
      .document(uid)
      .collection("favoritos")
      .document(favoritoId)

    if (!adicionado) {
      try {
        docRef.delete().await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, path)
      }
      return
    }

    val existente = try {
      docRef.get().await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
    }

    if (!existente.exists()) {
      val payload = criarPayloadFavorito(uid, perfilId, item, salvoEmMs, paraAtualizar = false)
      try {
        docRef.set(payload).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, path)
      }
    } else {
      val payload = criarPayloadFavorito(uid, perfilId, item, salvoEmMs, paraAtualizar = true)
      try {
        docRef.update(payload).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
      }
    }
  }

  private suspend fun migrarMinhaListaSeNecessario(
    ctx: Context,
    uid: String,
    perfilId: String
  ) {
    if (!idValidoFirestore(uid) || !perfilSincronizavel(perfilId)) return
    if (Guardados.jaMigrouMinha(ctx, uid, perfilId)) return

    mutexDe("minha:$uid:$perfilId").withLock {
      if (Guardados.jaMigrouMinha(ctx, uid, perfilId)) return@withLock

      val locais = LinkedHashMap<String, Item>()
      Guardados.minhaParaPerfil(ctx, perfilId).forEach { item ->
        if (item.id > 0) locais.putIfAbsent("${item.tipo.chave}:${item.id}", item)
      }
      val incluirConvidado = perfilId == "principal" &&
        !Guardados.jaMigrouMinha(ctx, uid, PERFIL_CONVIDADO_ID)
      if (incluirConvidado) {
        Guardados.minhaParaPerfil(ctx, PERFIL_CONVIDADO_ID).forEach { item ->
          if (item.id > 0) locais.putIfAbsent("${item.tipo.chave}:${item.id}", item)
        }
      }

      if (locais.isNotEmpty()) {
        val path = "users/$uid/favoritos"
        val snap = try {
          firestoreDb(ctx)
            .collection("users")
            .document(uid)
            .collection("favoritos")
            .whereEqualTo("perfilId", perfilId)
            .get()
            .await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.LIST, path)
        }

        val jaNaNuvem = snap.documents.mapNotNullTo(HashSet()) { doc ->
          val tmdbId = (doc.getLong("tmdbId") ?: 0L).toInt()
          val kind = doc.getString("kind")
          if (tmdbId > 0 && !kind.isNullOrBlank()) {
            "${Tipo.de(kind).chave}:$tmdbId"
          } else {
            null
          }
        }

        val baseMs = System.currentTimeMillis()
        locais.values.forEachIndexed { idx, item ->
          val chave = "${item.tipo.chave}:${item.id}"
          if (chave !in jaNaNuvem) {
            // Preserva a ordem local (o primeiro da lista local fica com timestamp mais recente).
            val salvoMs = (baseMs - idx * 100L).coerceAtLeast(0L)
            sincronizarItemMinhaLista(ctx, uid, perfilId, item, adicionado = true, salvoEmMs = salvoMs)
          }
        }
      }

      Guardados.marcarMigradaMinha(ctx, uid, perfilId)
      if (incluirConvidado) {
        Guardados.marcarMigradaMinha(ctx, uid, PERFIL_CONVIDADO_ID)
      }
    }
  }

  /**
   * Observa `/users/{uid}/favoritos` filtrando por `perfilId`, mantendo o cache
   * local de `Guardados.minha` e todos os aparelhos sincronizados em tempo real.
   */
  fun observarMinhaLista(ctx: Context, uid: String?, perfilId: String?): Flow<List<Item>> = callbackFlow {
    val appCtx = ctx.applicationContext
    if (!Conta.entrou || uid.isNullOrBlank() || !idValidoFirestore(uid) || !perfilSincronizavel(perfilId)) {
      trySend(Guardados.minha(appCtx))
      awaitClose {}
      return@callbackFlow
    }
    val perfil = perfilId!!
    trySend(Guardados.minhaParaPerfil(appCtx, perfil))

    launch(Dispatchers.IO) {
      runCatching {
        migrarMinhaListaSeNecessario(appCtx, uid, perfil)
      }
    }

    val path = "users/$uid/favoritos"
    val registration = runCatching {
      firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("favoritos")
        .whereEqualTo("perfilId", perfil)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            runCatching { handleFirestoreError(error, OperationType.LIST, path) }
            return@addSnapshotListener
          }
          if (snapshot == null) return@addSnapshotListener

          val ordenados = snapshot.documents
            .mapNotNull { itemDe(it) }
            .sortedByDescending { it.second }
          val vistos = HashSet<String>(ordenados.size)
          val lista = ArrayList<Item>(ordenados.size)
          for ((item, _) in ordenados) {
            if (vistos.add("${item.tipo.chave}:${item.id}")) {
              lista.add(item)
            }
          }
          Guardados.substituirMinha(appCtx, perfil, lista)
          trySend(lista)
        }
    }.getOrNull()

    awaitClose { runCatching { registration?.remove() } }
  }

  /* ----- Favoritos da TV ao vivo (IPTV) ----- */

  fun agendarSyncCanalTv(
    ctx: Context,
    urlsRelacionadas: Collection<String>,
    urlPrincipal: String,
    nome: String?,
    adicionado: Boolean
  ) {
    val appCtx = ctx.applicationContext
    val uid = Conta.usuarioId
    val perfilId = Conta.perfil?.id
    if (!Conta.entrou || uid.isNullOrBlank() || !perfilSincronizavel(perfilId)) return
    escopoNuvem.launch {
      runCatching {
        sincronizarCanalTv(
          ctx = appCtx,
          uid = uid,
          perfilId = perfilId!!,
          urlsRelacionadas = urlsRelacionadas,
          urlPrincipal = urlPrincipal,
          nome = nome,
          adicionado = adicionado
        )
      }
    }
  }

  suspend fun sincronizarCanalTv(
    ctx: Context,
    uid: String,
    perfilId: String,
    urlsRelacionadas: Collection<String>,
    urlPrincipal: String,
    nome: String?,
    adicionado: Boolean,
    salvoEmMs: Long = System.currentTimeMillis()
  ) {
    if (!idValidoFirestore(uid) || !perfilSincronizavel(perfilId)) return
    val appCtx = ctx.applicationContext
    val db = firestoreDb(appCtx)
    val colRef = db.collection("users").document(uid).collection("favoritos_tv")
    val pathColecao = "users/$uid/favoritos_tv"

    if (adicionado) {
      val urlNorm = normalizarUrlTv(urlPrincipal)
        ?: urlsRelacionadas.firstNotNullOfOrNull { normalizarUrlTv(it) }
        ?: return
      val favTvId = docIdFavoritoTv(perfilId, urlNorm)
      if (!idValidoFirestore(favTvId)) return
      val pathDoc = "$pathColecao/$favTvId"
      val docRef = colRef.document(favTvId)

      val existente = try {
        docRef.get().await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, pathDoc)
      }

      if (!existente.exists()) {
        val payload = criarPayloadFavoritoTv(uid, perfilId, urlNorm, nome, salvoEmMs, paraAtualizar = false)
        try {
          docRef.set(payload).await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.CREATE, pathDoc)
        }
      } else {
        val payload = criarPayloadFavoritoTv(uid, perfilId, urlNorm, nome, salvoEmMs, paraAtualizar = true)
        try {
          docRef.update(payload).await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.UPDATE, pathDoc)
        }
      }
      return
    }

    // Ao desfavoritar, remove todas as copias da nuvem associadas as URLs ou ao nome normalizado do canal.
    val urlsAlvo = buildSet {
      normalizarUrlTv(urlPrincipal)?.let(::add)
      urlPrincipal.trim().takeIf { it.isNotEmpty() }?.let(::add)
      urlsRelacionadas.forEach { u ->
        normalizarUrlTv(u)?.let(::add)
        u.trim().takeIf { it.isNotEmpty() }?.let(::add)
      }
    }
    val chaveNomeAlvo = nome?.let { Iptv.normalizarChaveNome(it) }.orEmpty()

    val snap = try {
      colRef.whereEqualTo("perfilId", perfilId).get().await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, pathColecao)
    }

    val idsParaApagar = LinkedHashSet<String>()
    snap.documents.forEach { doc ->
      val urlDoc = doc.getString("url")?.trim().orEmpty()
      val chaveDoc = doc.getString("nome")?.let { Iptv.normalizarChaveNome(it) }.orEmpty()
      val bateUrl = urlDoc.isNotEmpty() && (urlDoc in urlsAlvo || normalizarUrlTv(urlDoc) in urlsAlvo)
      val bateNome = chaveNomeAlvo.isNotEmpty() && chaveDoc == chaveNomeAlvo
      if (bateUrl || bateNome) {
        idsParaApagar.add(doc.id)
      }
    }
    urlsAlvo.forEach { u ->
      normalizarUrlTv(u)?.let { norm ->
        val idDireto = docIdFavoritoTv(perfilId, norm)
        if (idValidoFirestore(idDireto)) idsParaApagar.add(idDireto)
      }
    }

    if (idsParaApagar.isEmpty()) return
    try {
      db.runBatch { batch ->
        idsParaApagar.forEach { id ->
          batch.delete(colRef.document(id))
        }
      }.await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, pathColecao)
    }
  }

  private suspend fun migrarFavoritosTvSeNecessario(
    ctx: Context,
    uid: String,
    perfilId: String
  ) {
    if (!idValidoFirestore(uid) || !perfilSincronizavel(perfilId)) return
    if (Iptv.jaMigrouFavoritos(ctx, uid, perfilId)) return

    mutexDe("fav_tv:$uid:$perfilId").withLock {
      if (Iptv.jaMigrouFavoritos(ctx, uid, perfilId)) return@withLock

      val urlsLocais = LinkedHashSet<String>()
      Iptv.favoritosParaPerfil(ctx, perfilId).forEach { urlsLocais.add(it) }
      val incluirConvidado = perfilId == "principal" &&
        !Iptv.jaMigrouFavoritos(ctx, uid, PERFIL_CONVIDADO_ID)
      if (incluirConvidado) {
        Iptv.favoritosParaPerfil(ctx, PERFIL_CONVIDADO_ID).forEach { urlsLocais.add(it) }
      }

      if (urlsLocais.isNotEmpty()) {
        val path = "users/$uid/favoritos_tv"
        val snap = try {
          firestoreDb(ctx)
            .collection("users")
            .document(uid)
            .collection("favoritos_tv")
            .whereEqualTo("perfilId", perfilId)
            .get()
            .await()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.LIST, path)
        }

        val jaNaNuvem = snap.documents.mapNotNullTo(HashSet()) { doc ->
          doc.getString("url")?.let { normalizarUrlTv(it) } ?: doc.getString("url")?.trim()
        }

        val baseMs = System.currentTimeMillis()
        urlsLocais.forEachIndexed { idx, urlBruta ->
          val urlNorm = normalizarUrlTv(urlBruta) ?: return@forEachIndexed
          if (urlNorm !in jaNaNuvem) {
            val nome = Iptv.buscarNomePorUrlEmCache(urlBruta) ?: Iptv.buscarNomePorUrlEmCache(urlNorm)
            val salvoMs = (baseMs - idx * 100L).coerceAtLeast(0L)
            sincronizarCanalTv(
              ctx = ctx,
              uid = uid,
              perfilId = perfilId,
              urlsRelacionadas = listOf(urlNorm),
              urlPrincipal = urlNorm,
              nome = nome,
              adicionado = true,
              salvoEmMs = salvoMs
            )
          }
        }
      }

      Iptv.marcarMigradoFavoritos(ctx, uid, perfilId)
      if (incluirConvidado) {
        Iptv.marcarMigradoFavoritos(ctx, uid, PERFIL_CONVIDADO_ID)
      }
    }
  }

  /**
   * Observa `/users/{uid}/favoritos_tv` filtrando por `perfilId`, mantendo
   * os canais favoritos de TV ao vivo sincronizados em tempo real entre dispositivos.
   */
  fun observarFavoritosTv(ctx: Context, uid: String?, perfilId: String?): Flow<EstadoFavoritosTv> = callbackFlow {
    val appCtx = ctx.applicationContext
    if (!Conta.entrou || uid.isNullOrBlank() || !idValidoFirestore(uid) || !perfilSincronizavel(perfilId)) {
      trySend(Iptv.favoritosEstado(appCtx))
      awaitClose {}
      return@callbackFlow
    }
    val perfil = perfilId!!
    trySend(
      EstadoFavoritosTv(
        urls = Iptv.favoritosParaPerfil(appCtx, perfil),
        nomesChave = Iptv.favoritosNomesParaPerfil(appCtx, perfil)
      )
    )

    launch(Dispatchers.IO) {
      runCatching {
        migrarFavoritosTvSeNecessario(appCtx, uid, perfil)
      }
    }

    val path = "users/$uid/favoritos_tv"
    val registration = runCatching {
      firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("favoritos_tv")
        .whereEqualTo("perfilId", perfil)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            runCatching { handleFirestoreError(error, OperationType.LIST, path) }
            return@addSnapshotListener
          }
          if (snapshot == null) return@addSnapshotListener

          val urls = LinkedHashSet<String>()
          val nomesChave = LinkedHashSet<String>()
          snapshot.documents
            .sortedByDescending {
              (it.getLong("salvoEmMs") ?: 0L).coerceAtLeast(0L)
                .let { ms -> if (ms > 0L) ms else timestampMs(it, "updatedAt") }
            }
            .forEach { doc ->
              doc.getString("url")?.trim()?.takeIf { it.isNotEmpty() }?.let { urls.add(it) }
              doc.getString("nome")?.trim()?.takeIf { it.isNotEmpty() }?.let { nome ->
                val chave = Iptv.normalizarChaveNome(nome)
                if (chave.isNotEmpty()) nomesChave.add(chave)
              }
            }
          Iptv.substituirFavoritos(appCtx, perfil, urls, nomesChave)
          trySend(EstadoFavoritosTv(urls = urls, nomesChave = nomesChave))
        }
    }.getOrNull()

    awaitClose { runCatching { registration?.remove() } }
  }
}
