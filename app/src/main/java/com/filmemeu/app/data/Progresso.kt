package com.filmemeu.app.data

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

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

    return snap.documents
      .mapNotNull { marcaDe(it) }
      .sortedByDescending { it.quando }
      .take(QUANTOS)
  }

  /**
   * Sincroniza o perfil atual com o Firestore e devolve a lista mesclada de "Continuar assistindo".
   */
  suspend fun sincronizar(ctx: Context): List<Marca> {
    val deLa = try {
      listar(ctx)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    }
    if (deLa.isNotEmpty()) {
      Guardados.absorver(ctx, deLa)
    }
    return Guardados.continuar(ctx)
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
    val path = "users/$uid/progresso/$registroId"
    val resultado = try {
      val doc = firestoreDb(appCtx)
        .collection("users")
        .document(uid)
        .collection("progresso")
        .document(registroId)
        .get()
        .await()
      if (doc.exists()) marcaDe(doc) else null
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
   */
  suspend fun guardar(ctx: Context?, marca: Marca, terminou: Boolean) {
    val appCtx = ctx ?: return
    val uid = Conta.usuarioId ?: return
    val perfilId = Conta.perfil?.id ?: return
    if (perfilId.isBlank() || !Conta.entrou || marca.id <= 0) return

    val registroId = docId(perfilId, marca.tipo, marca.id)
    val path = "users/$uid/progresso/$registroId"
    val docRef = firestoreDb(appCtx)
      .collection("users")
      .document(uid)
      .collection("progresso")
      .document(registroId)

    val existente = try {
      docRef.get().await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
    }

    val tituloLimpo = marca.titulo.trim().ifEmpty { "Sem nome" }.take(200)
    val posterLimpo = marca.cartaz?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val backdropLimpo = marca.fundo?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.take(500)
    val temporadaVal = marca.temporada.coerceAtLeast(1)
    val episodioVal = marca.episodio.coerceAtLeast(1)
    val segundoVal = Math.round(marca.posicao / 1000.0).coerceAtLeast(0L)
    val duracaoVal = if (marca.duracao > 0L) Math.round(marca.duracao / 1000.0).coerceAtLeast(0L) else 0L
    val vistoEmMs = System.currentTimeMillis().coerceAtLeast(0L)

    if (!existente.exists()) {
      val createPayload = buildMap<String, Any> {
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
      try {
        docRef.set(createPayload).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, path)
      }
    } else {
      val updatePayload = buildMap<String, Any> {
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
      try {
        docRef.update(updatePayload).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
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
    val path = "users/$uid/progresso/$registroId"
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
