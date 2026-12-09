package com.filmemeu.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.annotation.Keep
import androidx.core.content.pm.PackageInfoCompat
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

@Keep
@IgnoreExtraProperties
data class InfoAtualizacao(
  val versaoCodigo: Long = 0L,
  val versaoNome: String = "",
  val urlApk: String = "",
  val notas: String = "",
  val obrigatoria: Boolean = false,
  val atualizadoEmMs: Long = 0L
)

/**
 * Gerencia a verificacao de novas versoes e a publicacao de atualizacoes via Cloud Firestore
 * (`/app_config/atualizacao`).
 */
object Atualizacao {

  private const val COLECAO = "app_config"
  private const val DOCUMENTO = "atualizacao"
  private const val DOC_PATH = "$COLECAO/$DOCUMENTO"

  fun versaoInstalada(ctx: Context): Pair<Long, String> {
    val info = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)
      }
    }.getOrNull()
    val codigo = info?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 1L
    val nome = info?.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0"
    return codigo to nome
  }

  private fun deSnapshot(doc: DocumentSnapshot): InfoAtualizacao? {
    if (!doc.exists()) return null
    val codigo = (doc.get("versaoCodigo") as? Number)?.toLong() ?: return null
    if (codigo < 1L) return null
    val nome = doc.getString("versaoNome")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val url = doc.getString("urlApk")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val notas = doc.getString("notas")?.trim().orEmpty()
    val obrigatoria = doc.getBoolean("obrigatoria") ?: false
    val ts = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    val ms = ts?.let { it.seconds * 1000L + it.nanoseconds / 1_000_000L } ?: 0L
    return InfoAtualizacao(
      versaoCodigo = codigo,
      versaoNome = nome,
      urlApk = url,
      notas = notas,
      obrigatoria = obrigatoria,
      atualizadoEmMs = ms
    )
  }

  /**
   * Observa em tempo real `/app_config/atualizacao` para avisar aparelhos com versao antiga.
   */
  fun observar(ctx: Context): Flow<InfoAtualizacao?> = callbackFlow {
    val appCtx = ctx.applicationContext
    val registration = runCatching {
      val docRef = firestoreDb(appCtx).collection(COLECAO).document(DOCUMENTO)
      docRef.addSnapshotListener { snapshot, error ->
        if (error != null) {
          runCatching { handleFirestoreError(error, OperationType.GET, DOC_PATH) }
          trySend(null)
          return@addSnapshotListener
        }
        trySend(snapshot?.let { deSnapshot(it) })
      }
    }.onFailure {
      trySend(null)
    }.getOrNull()
    awaitClose { runCatching { registration?.remove() } }
  }

  suspend fun buscar(ctx: Context): InfoAtualizacao? {
    val appCtx = ctx.applicationContext
    return try {
      val doc = firestoreDb(appCtx).collection(COLECAO).document(DOCUMENTO).get().await()
      deSnapshot(doc)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.GET, DOC_PATH) }
      null
    }
  }

  suspend fun publicar(
    ctx: Context,
    versaoCodigo: Long,
    versaoNome: String,
    urlApk: String,
    notas: String,
    obrigatoria: Boolean
  ): Result<InfoAtualizacao> {
    val appCtx = ctx.applicationContext
    val uid = Conta.usuarioId
    if (uid.isNullOrBlank() || !Conta.ehAdmin) {
      return Result.failure(
        IllegalStateException("Apenas a conta administradora (${Conta.EMAIL_ADMIN}) pode publicar atualizações.")
      )
    }

    if (versaoCodigo !in 1L..1_000_000L) {
      return Result.failure(IllegalArgumentException("Informe um código de versão entre 1 e 1000000."))
    }

    val nomeLimpo = versaoNome.trim()
    if (nomeLimpo.isEmpty() || nomeLimpo.length > 30) {
      return Result.failure(IllegalArgumentException("Informe o nome da versão (1 a 30 caracteres)."))
    }

    val urlLimpa = urlApk.trim()
    if (urlLimpa.length < 8 ||
      urlLimpa.length > 500 ||
      (!urlLimpa.startsWith("https://", ignoreCase = true) && !urlLimpa.startsWith("http://", ignoreCase = true))
    ) {
      return Result.failure(IllegalArgumentException("Informe um link válido começando com https:// ou http://."))
    }

    val notasLimpas = notas.trim().take(500)
    val docRef = firestoreDb(appCtx).collection(COLECAO).document(DOCUMENTO)
    var operacao = OperationType.WRITE

    return try {
      val existente = try {
        operacao = OperationType.GET
        docRef.get().await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, DOC_PATH)
      }

      if (!existente.exists()) {
        operacao = OperationType.CREATE
        val createPayload = buildMap<String, Any> {
          put("versaoCodigo", versaoCodigo)
          put("versaoNome", nomeLimpo)
          put("urlApk", urlLimpa)
          if (notasLimpas.isNotEmpty()) put("notas", notasLimpas)
          put("obrigatoria", obrigatoria)
          put("atualizadoPorUid", uid)
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }
        docRef.set(createPayload).await()
      } else {
        operacao = OperationType.UPDATE
        val updatePayload = buildMap<String, Any> {
          put("versaoCodigo", versaoCodigo)
          put("versaoNome", nomeLimpo)
          put("urlApk", urlLimpa)
          put("notas", notasLimpas)
          put("obrigatoria", obrigatoria)
          put("atualizadoPorUid", uid)
          put("updatedAt", FieldValue.serverTimestamp())
        }
        docRef.update(updatePayload).await()
      }

      Result.success(
        InfoAtualizacao(
          versaoCodigo = versaoCodigo,
          versaoNome = nomeLimpo,
          urlApk = urlLimpa,
          notas = notasLimpas,
          obrigatoria = obrigatoria,
          atualizadoEmMs = System.currentTimeMillis()
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, operacao, DOC_PATH) }
      Result.failure(
        IllegalStateException("Não foi possível salvar no Firestore. Verifique a conexão e tente novamente.")
      )
    }
  }

  /**
   * Abre o link de atualizacao no navegador/instalador externo do sistema sem usar permissoes restritas.
   */
  fun abrirLinkAtualizacao(ctx: Context, url: String): Boolean {
    val limpo = url.trim()
    if (!limpo.startsWith("https://", ignoreCase = true) &&
      !limpo.startsWith("http://", ignoreCase = true)
    ) {
      return false
    }
    return runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(limpo)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      ctx.startActivity(intent)
      true
    }.getOrDefault(false)
  }
}
