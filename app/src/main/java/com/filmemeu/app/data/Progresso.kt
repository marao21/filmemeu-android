package com.filmemeu.app.data

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

internal const val INTERVALO_SYNC_PERFIL_MS = 120_000L

internal fun deveSincronizarPerfil(
  ultimaSyncMs: Long?,
  agoraMs: Long,
  forcar: Boolean = false,
  intervaloMs: Long = INTERVALO_SYNC_PERFIL_MS
): Boolean {
  if (forcar || ultimaSyncMs == null) return true
  if (agoraMs < ultimaSyncMs) return true
  return (agoraMs - ultimaSyncMs) >= intervaloMs
}

/**
 * Onde a pessoa parou, na CONTA e por PERFIL (TV, Android e Web) via Cloud Firestore.
 *
 * Armazena os registros em `/users/{uid}/progresso/{perfilId}_{kind}_{tmdbId}` e
 * sincroniza com `Guardados` para manter Minha MovFlix e o ponto de retomada das
 * series iguais em todos os aparelhos logados na mesma conta Google.
 */
object Progresso {

  private const val IMG_POSTER = "https://image.tmdb.org/t/p/w342"
  private const val IMG_BACKDROP = "https://image.tmdb.org/t/p/w1280"

  /** Quantos titulos puxamos do perfil na nuvem. */
  private const val QUANTOS = 40

  private val escopoNuvem = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val syncMutex = Mutex()
  private val docsConhecidos = ConcurrentHashMap.newKeySet<String>()
  private val ultimaSyncPorPerfil = ConcurrentHashMap<String, Long>()

  private fun chaveDoc(uid: String, registroId: String): String = "$uid/$registroId"

  private fun chavePerfil(uid: String, perfilId: String): String = "$uid/$perfilId"

  private fun normalizarImagem(valor: String?, prefixo: String): String? {
    val limpo = valor?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    return when {
      limpo.startsWith("http://", ignoreCase = true) ||
        limpo.startsWith("https://", ignoreCase = true) -> limpo
      limpo.startsWith("/") -> prefixo + limpo
      else -> "$prefixo/$limpo"
    }
  }

  private fun docId(perfilId: String, tipo: Tipo, id: Int): String =
    "${perfilId}_${tipo.chave}_$id"

  private fun marcaDe(doc: DocumentSnapshot): Marca? {
    val tipo = Tipo.de(doc.getString("kind") ?: return null)
    val terminou = doc.getBoolean("terminou") ?: false
    if (terminou && tipo == Tipo.FILME) return null
    val tmdbId = (doc.getLong("tmdbId") ?: 0L).toInt()
    if (tmdbId <= 0) return null

    val segundo = (doc.getLong("segundo") ?: 0L).coerceAtLeast(0L)
    val duracaoSeg = (doc.getLong("duracao") ?: 0L).coerceAtLeast(0L)
    val vistoEmMs = (doc.getLong("vistoEmMs") ?: 0L).coerceAtLeast(0L)
    return Marca(
      tipo = tipo,
      id = tmdbId,
      titulo = doc.getString("titulo")?.ifBlank { "Sem nome" } ?: "Sem nome",
      cartaz = normalizarImagem(doc.getString("poster"), IMG_POSTER),
      temporada = (doc.getLong("temporada") ?: 1L).toInt().coerceAtLeast(1),
      episodio = (doc.getLong("episodio") ?: 1L).toInt().coerceAtLeast(1),
      posicao = segundo * 1000L,
      duracao = duracaoSeg * 1000L,
      quando = vistoEmMs,
      fundo = normalizarImagem(doc.getString("backdrop"), IMG_BACKDROP),
      terminou = terminou
    )
  }

  /**
   * Busca na conta o historico do perfil atual, do mais recente para o mais antigo.
   */
  suspend fun listar(ctx: Context? = null): List<Marca> {
    val appCtx = ctx ?: return emptyList()
    val uid = Conta.usuarioId ?: return emptyList()
    val perfilId = Conta.perfil?.id ?: return emptyList()
    if (perfilId.isBlank() || !Conta.entrou) return emptyList()

    val path = "users/$uid/progresso"
    val snap = try {
      firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("progresso")
        .whereEqualTo("perfilId", perfilId)
        .get()
        .await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
    }

    snap.documents.forEach { doc ->
      docsConhecidos.add(chaveDoc(uid, doc.id))
    }

    return snap.documents
      .mapNotNull { marcaDe(it) }
      .sortedByDescending { it.quando }
      .take(QUANTOS)
  }

  /**
   * Remove de "Continuar assistindo" series e animes cujo ultimo episodio da
   * ultima temporada ja foi concluido (inclusive registros antigos ja salvos).
   */
  private suspend fun limparSeriesFinalizadas(ctx: Context) {
    val candidatas = Guardados.continuar(ctx).filter { m ->
      m.tipo.ehSerie && (m.terminou || m.fracao >= 0.90f)
    }
    if (candidatas.isEmpty()) return

    coroutineScope {
      candidatas.map { m ->
        async(Dispatchers.IO) {
          val temporadas = try {
            Tmdb.temporadas(m.id)
          } catch (_: Exception) {
            emptyList()
          }
          if (Guardados.ehUltimoEpisodioSerie(m.temporada, m.episodio, temporadas)) {
            Guardados.marcarSerieFinalizada(
              ctx = ctx,
              tipo = m.tipo,
              id = m.id,
              temporada = m.temporada,
              episodio = m.episodio,
              quando = m.quando
            )
          }
        }
      }.forEach { it.await() }
    }
  }

  /**
   * Sincroniza o perfil atual com o Firestore (com cache de 2 minutos para evitar
   * leituras repetidas ao trocar de tela) e devolve a lista mesclada de "Continuar assistindo".
   */
  suspend fun sincronizar(ctx: Context, forcar: Boolean = false): List<Marca> {
    val uid = Conta.usuarioId
    val perfilId = Conta.perfil?.id
    if (uid == null || perfilId.isNullOrBlank() || !Conta.entrou) {
      return Guardados.continuar(ctx)
    }

    val chave = chavePerfil(uid, perfilId)
    val agora = System.currentTimeMillis()
    if (!deveSincronizarPerfil(ultimaSyncPorPerfil[chave], agora, forcar)) {
      return Guardados.continuar(ctx)
    }

    return syncMutex.withLock {
      val agoraLock = System.currentTimeMillis()
      if (!deveSincronizarPerfil(ultimaSyncPorPerfil[chave], agoraLock, forcar)) {
        return@withLock Guardados.continuar(ctx)
      }

      var leuComSucesso = false
      val deLa = try {
        val lista = listar(ctx)
        leuComSucesso = true
        lista
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        emptyList()
      }
      if (leuComSucesso) {
        ultimaSyncPorPerfil[chave] = System.currentTimeMillis()
      }
      if (deLa.isNotEmpty()) {
        Guardados.absorver(ctx, deLa)
      }
      try {
        limparSeriesFinalizadas(ctx)
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
      }
      Guardados.continuar(ctx)
    }
  }

  /**
   * Busca diretamente na nuvem o progresso mais recente de um titulo especifico
   * para o perfil atual.
   */
  suspend fun buscarTitulo(ctx: Context?, tipo: Tipo, id: Int): Marca? {
    val appCtx = ctx ?: return null
    val uid = Conta.usuarioId ?: return null
    val perfilId = Conta.perfil?.id ?: return null
    if (perfilId.isBlank() || !Conta.entrou || id <= 0) return null

    val registroId = docId(perfilId, tipo, id)
    val chave = chaveDoc(uid, registroId)
    val path = "users/$uid/progresso/$registroId"
    val resultado = try {
      val doc = firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("progresso")
        .document(registroId)
        .get()
        .await()
      if (doc.exists()) {
        docsConhecidos.add(chave)
        marcaDe(doc)
      } else {
        docsConhecidos.remove(chave)
        null
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.GET, path) }
      null
    }

    if (resultado != null) {
      Guardados.absorver(appCtx, listOf(resultado))
    }
    return resultado
  }

  /**
   * Salva na nuvem onde o perfil atual parou.
   * Evita `get()` extra quando o documento ja e conhecido nesta sessao.
   */
  suspend fun guardar(ctx: Context?, marca: Marca, terminou: Boolean) {
    val appCtx = ctx ?: return
    val uid = Conta.usuarioId ?: return
    val perfilId = Conta.perfil?.id ?: return
    if (perfilId.isBlank() || !Conta.entrou || marca.id <= 0) return

    val registroId = docId(perfilId, marca.tipo, marca.id)
    val chave = chaveDoc(uid, registroId)
    val path = "users/$uid/progresso/$registroId"
    val docRef = firestoreDb(appCtx)
      .collection("users")
      .document(uid)
      .collection("progresso")
      .document(registroId)

    val tituloLimpo = marca.titulo.trim().ifEmpty { "Sem nome" }.take(200)
    val posterLimpo = marca.cartaz?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val backdropLimpo = marca.fundo?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val temporadaVal = marca.temporada.coerceAtLeast(1)
    val episodioVal = marca.episodio.coerceAtLeast(1)
    val segundoVal = Math.round(marca.posicao / 1000.0).coerceAtLeast(0L)
    val duracaoVal = if (marca.duracao > 0L) Math.round(marca.duracao / 1000.0).coerceAtLeast(0L) else 0L
    val vistoEmMs = System.currentTimeMillis().coerceAtLeast(0L)

    fun criarPayload() = buildMap<String, Any> {
      put("userId", uid)
      put("perfilId", perfilId)
      put("tmdbId", marca.id)
      put("kind", marca.tipo.chave)
      put("titulo", tituloLimpo)
      if (posterLimpo != null) put("poster", posterLimpo)
      if (backdropLimpo != null) put("backdrop", backdropLimpo)
      put("temporada", temporadaVal)
      put("episodio", episodioVal)
      put("segundo", segundoVal)
      put("duracao", duracaoVal)
      put("terminou", terminou)
      put("vistoEmMs", vistoEmMs)
      put("createdAt", FieldValue.serverTimestamp())
      put("updatedAt", FieldValue.serverTimestamp())
    }

    fun atualizarPayload() = buildMap<String, Any> {
      put("titulo", tituloLimpo)
      if (posterLimpo != null) put("poster", posterLimpo)
      if (backdropLimpo != null) put("backdrop", backdropLimpo)
      put("temporada", temporadaVal)
      put("episodio", episodioVal)
      put("segundo", segundoVal)
      put("duracao", duracaoVal)
      put("terminou", terminou)
      put("vistoEmMs", vistoEmMs)
      put("updatedAt", FieldValue.serverTimestamp())
    }

    if (docsConhecidos.contains(chave)) {
      try {
        docRef.update(atualizarPayload()).await()
        return
      } catch (e: CancellationException) {
        throw e
      } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
          docsConhecidos.remove(chave)
        } else {
          handleFirestoreError(e, OperationType.UPDATE, path)
        }
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
      }
    }

    val existente = try {
      docRef.get().await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
    }

    if (!existente.exists()) {
      try {
        docRef.set(criarPayload()).await()
        docsConhecidos.add(chave)
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, path)
      }
    } else {
      try {
        docRef.update(atualizarPayload()).await()
        docsConhecidos.add(chave)
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
      }
    }
  }

  /** Salva na nuvem sem depender do ciclo de vida da tela do player. */
  fun guardarEmSegundoPlano(ctx: Context?, marca: Marca, terminou: Boolean) {
    val appCtx = ctx?.applicationContext ?: return
    escopoNuvem.launch {
      try {
        guardar(appCtx, marca, terminou = terminou)
      } catch (_: Exception) {
      }
    }
  }

  /** Remove um titulo de "Continuar assistindo" tambem na nuvem para este perfil. */
  suspend fun apagar(ctx: Context?, tipo: Tipo, id: Int) {
    val appCtx = ctx ?: return
    val uid = Conta.usuarioId ?: return
    val perfilId = Conta.perfil?.id ?: return
    if (perfilId.isBlank() || !Conta.entrou || id <= 0) return

    val registroId = docId(perfilId, tipo, id)
    val chave = chaveDoc(uid, registroId)
    val path = "users/$uid/progresso/$registroId"
    docsConhecidos.remove(chave)
    try {
      firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("progresso")
        .document(registroId)
        .delete()
        .await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.DELETE, path) }
    }
  }
}
