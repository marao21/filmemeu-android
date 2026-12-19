package com.filmemeu.app.data

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.filmemeu.app.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

sealed class ResultadoLoginGoogle {
  data object Sucesso : ResultadoLoginGoogle()
  data object Cancelado : ResultadoLoginGoogle()
  data class Erro(val mensagem: String) : ResultadoLoginGoogle()
}

/**
 * Conta Google (Firebase Auth via Jetpack Credential Manager) e perfis no Cloud Firestore.
 */
object Conta {

  const val EMAIL_ADMIN = "kellyzauso@gmail.com"

  /** O perfil escolhido na tela "Quem vai assistir?". */
  var perfil: Perfil? = null

  val entrou: Boolean
    get() = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
  val usuarioId: String?
    get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
  val email: String?
    get() = runCatching { Firebase.auth.currentUser?.email }.getOrNull()
  val ehAdmin: Boolean
    get() = runCatching {
      Firebase.auth.currentUser?.let { user ->
        user.isEmailVerified && user.email?.trim().equals(EMAIL_ADMIN, ignoreCase = true)
      } == true
    }.getOrDefault(false)
  val nomeUsuario: String?
    get() = runCatching {
      Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
        ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
    }.getOrNull()

  fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = runCatching { Firebase.auth }.getOrNull()
    if (auth == null) {
      trySend(null)
      awaitClose {}
      return@callbackFlow
    }
    trySend(auth.currentUser)
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    awaitClose { runCatching { auth.removeAuthStateListener(listener) } }
  }

  private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

  /**
   * Tenta entrar silenciosamente com uma conta Google ja autorizada neste aparelho.
   */
  suspend fun entrarSilenciosoComGoogle(ctx: Context): Boolean {
    if (entrou) {
      runCatching { sincronizarUsuarioNoFirestore(ctx) }
      return true
    }

    val webClientId = runCatching { ctx.getString(R.string.default_web_client_id).trim() }.getOrDefault("")
    if (webClientId.isEmpty()) return false

    return try {
      val credentialManager = CredentialManager.create(ctx)
      val option = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(true)
        .build()

      val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()

      val activityCtx = ctx.findActivity() ?: ctx
      val response = credentialManager.getCredential(context = activityCtx, request = request)
      val credential = response.credential
      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleIdCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
        Firebase.auth.signInWithCredential(firebaseCred).await()
        runCatching { sincronizarUsuarioNoFirestore(ctx) }
        true
      } else {
        false
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: NoCredentialException) {
      false
    } catch (_: GetCredentialCancellationException) {
      false
    } catch (t: Throwable) {
      Log.w("Auth", "Silent Google sign-in skipped", t)
      false
    }
  }

  /**
   * Inicia o fluxo interativo oficial do Google Sign-In via Credential Manager.
   */
  suspend fun entrarComGoogle(ctx: Context): ResultadoLoginGoogle {
    val webClientId = ctx.getString(R.string.default_web_client_id).trim()
    if (webClientId.isEmpty()) {
      return ResultadoLoginGoogle.Erro("Configuracao do Google Sign-In ausente neste projeto.")
    }

    return try {
      val credentialManager = CredentialManager.create(ctx)
      val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
      val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

      val activityCtx = ctx.findActivity() ?: ctx
      val response = credentialManager.getCredential(context = activityCtx, request = request)
      val credential = response.credential
      if (credential !is CustomCredential ||
        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        return ResultadoLoginGoogle.Erro("Credencial Google invalida.")
      }

      val googleIdCred = GoogleIdTokenCredential.createFrom(credential.data)
      val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
      Firebase.auth.signInWithCredential(firebaseCred).await()
      sincronizarUsuarioNoFirestore(ctx)
      ResultadoLoginGoogle.Sucesso
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google sign-in cancelled by user", e)
      ResultadoLoginGoogle.Cancelado
    } catch (e: NoCredentialException) {
      Log.w("Auth", "No Google credentials available", e)
      ResultadoLoginGoogle.Erro("Nenhuma conta Google disponivel neste aparelho.")
    } catch (e: GetCredentialException) {
      Log.e("Auth", "Credential Manager error", e)
      ResultadoLoginGoogle.Erro("Nao foi possivel entrar com o Google agora. Tente novamente.")
    } catch (e: Exception) {
      Log.e("Auth", "Google sign-in failed", e)
      ResultadoLoginGoogle.Erro("Falha ao conectar com o Google. Confira a internet e tente novamente.")
    }
  }

  fun ehDispositivoTv(ctx: Context): Boolean = runCatching {
    val pm = ctx.packageManager
    val uiMode = ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val modoTv = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val leanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val semToque = !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val semTelefonia = !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) &&
      ctx.resources.configuration.navigation == Configuration.NAVIGATION_DPAD
    modoTv || leanback || semToque || semTelefonia
  }.getOrDefault(false)

  fun tipoDispositivo(ctx: Context): String = if (ehDispositivoTv(ctx)) "TV Box" else "Smartphone"

  fun modeloDispositivo(): String {
    val fabricante = Build.MANUFACTURER?.trim().orEmpty()
    val modelo = Build.MODEL?.trim().orEmpty()
    val combinado = when {
      fabricante.isEmpty() -> modelo
      modelo.startsWith(fabricante, ignoreCase = true) -> modelo
      else -> "$fabricante $modelo"
    }.trim()
    return combinado.ifEmpty { "Android" }.take(80)
  }

  fun versaoAppResumo(ctx: Context): String {
    val (codigo, nome) = Atualizacao.versaoInstalada(ctx)
    return "v$nome ($codigo)".take(30)
  }

  private const val INTERVALO_SYNC_USUARIO_MS = 120_000L
  private const val INTERVALO_MIN_PRESENCA_MESMA_TELA_MS = 180_000L
  private const val INTERVALO_MIN_PRESENCA_TELA_DIFERENTE_MS = 45_000L

  @Volatile private var uidDocConfirmado: String? = null
  @Volatile private var ultimoSyncUsuarioMs: Long = 0L
  @Volatile private var ultimoEnvioPresencaUid: String? = null
  @Volatile private var ultimoEnvioPresencaMs: Long = 0L
  @Volatile private var ultimoOnlinePresenca: Boolean? = null
  @Volatile private var ultimaTelaPresenca: String? = null

  internal fun deveEnviarPresenca(
    mesmoUid: Boolean,
    onlineAtual: Boolean,
    onlineAnterior: Boolean?,
    telaAtual: String?,
    telaAnterior: String?,
    ultimoEnvioMs: Long,
    agoraMs: Long,
    forcar: Boolean = false
  ): Boolean {
    if (forcar || !mesmoUid || onlineAnterior == null) return true
    if (onlineAtual != onlineAnterior) return true
    if (agoraMs < ultimoEnvioMs) return true
    val decorrido = agoraMs - ultimoEnvioMs
    val telaMudou = telaAtual != null && telaAtual != telaAnterior
    return if (telaMudou) {
      decorrido >= INTERVALO_MIN_PRESENCA_TELA_DIFERENTE_MS
    } else {
      decorrido >= INTERVALO_MIN_PRESENCA_MESMA_TELA_MS
    }
  }

  /**
   * Cria ou atualiza o documento raiz `/users/{uid}` preservando `createdAt` e gravando telemetria de presenca.
   */
  suspend fun sincronizarUsuarioNoFirestore(
    ctx: Context,
    telaAtual: String = "Início",
    forcar: Boolean = false
  ) {
    val user = Firebase.auth.currentUser ?: return
    val uid = user.uid
    val agoraMs = System.currentTimeMillis()
    if (!forcar &&
      uid == uidDocConfirmado &&
      agoraMs >= ultimoSyncUsuarioMs &&
      (agoraMs - ultimoSyncUsuarioMs) < INTERVALO_SYNC_USUARIO_MS
    ) {
      return
    }

    val path = "users/$uid"
    val docRef = firestoreDb(ctx).collection("users").document(uid)

    val displayName = user.displayName?.trim()?.take(100)
    val emailLimpo = user.email?.trim()?.take(200)
    val dispositivo = tipoDispositivo(ctx).take(30)
    val modelo = modeloDispositivo().take(80)
    val versaoApp = versaoAppResumo(ctx).take(30)
    val telaLimpa = telaAtual.trim().ifEmpty { "Início" }.take(60)

    val updates = buildMap<String, Any> {
      if (!displayName.isNullOrEmpty()) put("displayName", displayName)
      if (!emailLimpo.isNullOrEmpty()) put("email", emailLimpo)
      put("online", true)
      put("lastSeenMs", agoraMs)
      put("dispositivo", dispositivo)
      put("modelo", modelo)
      put("versaoApp", versaoApp)
      put("telaAtual", telaLimpa)
      put("updatedAt", FieldValue.serverTimestamp())
    }

    if (uid == uidDocConfirmado) {
      val atualizouDireto = try {
        docRef.update(updates).await()
        true
      } catch (e: CancellationException) {
        throw e
      } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
        if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND) {
          uidDocConfirmado = null
          false
        } else {
          handleFirestoreError(e, OperationType.UPDATE, path)
        }
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
      }
      if (atualizouDireto) {
        ultimoSyncUsuarioMs = agoraMs
        ultimoEnvioPresencaUid = uid
        ultimoEnvioPresencaMs = agoraMs
        ultimoOnlinePresenca = true
        ultimaTelaPresenca = telaLimpa
        return
      }
    }

    val existente = try {
      docRef.get().await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
    }

    if (!existente.exists()) {
      val payload = buildMap<String, Any> {
        put("uid", uid)
        if (!displayName.isNullOrEmpty()) put("displayName", displayName)
        if (!emailLimpo.isNullOrEmpty()) put("email", emailLimpo)
        put("online", true)
        put("lastSeenMs", agoraMs)
        put("dispositivo", dispositivo)
        put("modelo", modelo)
        put("versaoApp", versaoApp)
        put("telaAtual", telaLimpa)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
      }
      try {
        docRef.set(payload).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, path)
      }
    } else {
      try {
        docRef.update(updates).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, path)
      }
    }

    uidDocConfirmado = uid
    ultimoSyncUsuarioMs = agoraMs
    ultimoEnvioPresencaUid = uid
    ultimoEnvioPresencaMs = agoraMs
    ultimoOnlinePresenca = true
    ultimaTelaPresenca = telaLimpa
  }

  /**
   * Atualiza status online/offline e tela atual do usuario autenticado em `/users/{uid}`.
   */
  suspend fun atualizarPresenca(
    ctx: Context,
    online: Boolean,
    telaAtual: String? = null,
    forcar: Boolean = false
  ) {
    val user = Firebase.auth.currentUser ?: return
    val uid = user.uid
    val agoraMs = System.currentTimeMillis()
    val telaLimpa = telaAtual?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
    if (!deveEnviarPresenca(
        mesmoUid = uid == ultimoEnvioPresencaUid,
        onlineAtual = online,
        onlineAnterior = ultimoOnlinePresenca,
        telaAtual = telaLimpa,
        telaAnterior = ultimaTelaPresenca,
        ultimoEnvioMs = ultimoEnvioPresencaMs,
        agoraMs = agoraMs,
        forcar = forcar
      )
    ) {
      return
    }

    val path = "users/$uid"
    val docRef = firestoreDb(ctx).collection("users").document(uid)
    val dispositivo = tipoDispositivo(ctx).take(30)
    val modelo = modeloDispositivo().take(80)
    val versaoApp = versaoAppResumo(ctx).take(30)

    runCatching {
      val updates = buildMap<String, Any> {
        put("online", online)
        put("lastSeenMs", agoraMs)
        put("dispositivo", dispositivo)
        put("modelo", modelo)
        put("versaoApp", versaoApp)
        if (telaLimpa != null) put("telaAtual", telaLimpa)
        put("updatedAt", FieldValue.serverTimestamp())
      }
      docRef.update(updates).await()
      uidDocConfirmado = uid
      ultimoEnvioPresencaUid = uid
      ultimoEnvioPresencaMs = agoraMs
      ultimoOnlinePresenca = online
      if (telaLimpa != null) ultimaTelaPresenca = telaLimpa
    }.onFailure {
      // Se o documento ainda nao existia ao tentar update (apenas quando ficar online), sincroniza do zero.
      if (online) {
        runCatching { sincronizarUsuarioNoFirestore(ctx, telaLimpa ?: "Início", forcar = true) }
      } else {
        Log.w("Auth", "Presence offline update skipped for $path", it)
      }
    }
  }

  suspend fun sairSuspenso(ctx: Context) {
    perfil = null
    withContext(NonCancellable) {
      runCatching { atualizarPresenca(ctx, online = false, telaAtual = "Desconectado", forcar = true) }
      uidDocConfirmado = null
      ultimoSyncUsuarioMs = 0L
      ultimoEnvioPresencaUid = null
      ultimoEnvioPresencaMs = 0L
      ultimoOnlinePresenca = null
      ultimaTelaPresenca = null
      try {
        CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "clearCredentialState failed", e)
      }
      Firebase.auth.signOut()
    }
  }

  /* ----- os perfis ----- */

  suspend fun listarPerfis(ctx: Context): List<Perfil> {
    if (!entrou) return emptyList()
    val uid = usuarioId ?: return emptyList()
    val path = "users/$uid/perfis"
    val snap = try {
      firestoreDb(ctx).collection("users").document(uid).collection("perfis").get().await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
    }

    data class PerfilOrdenado(val perfil: Perfil, val criadoEmMs: Long)

    return snap.documents.mapNotNull { doc ->
      val nome = doc.getString("nome")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      val infantil = doc.getBoolean("infantil") ?: false
      val cor = doc.getString("cor")?.ifBlank { null }
        ?: if (infantil) "#f59e0b" else "#38bdf8"
      val figura = doc.getString("figura")?.ifBlank { null } ?: "sorriso"
      val createdAt = doc.getTimestamp("createdAt") ?: Timestamp(0, 0)
      val criadoMs = createdAt.seconds * 1000L + createdAt.nanoseconds / 1_000_000L
      PerfilOrdenado(
        perfil = Perfil(
          id = doc.id,
          nome = nome,
          infantil = infantil,
          cor = cor,
          figura = figura
        ),
        criadoEmMs = criadoMs
      )
    }
      .sortedWith(compareBy<PerfilOrdenado> { it.perfil.infantil }.thenBy { it.criadoEmMs })
      .map { it.perfil }
  }

  /**
   * Garante o perfil principal e cria o perfil Infantil apenas quando liberado pela licenca (ou admin).
   */
  suspend fun garantirPerfis(
    ctx: Context,
    incluiInfantilLiberado: Boolean? = null
  ): List<Perfil> {
    if (!entrou) return emptyList()
    val uid = usuarioId ?: return emptyList()
    runCatching { sincronizarUsuarioNoFirestore(ctx) }

    val podeInfantil = ehAdmin || (incluiInfantilLiberado ?: LicencaAcesso.lerStatusAcesso(ctx).incluiInfantil)
    val lista = listarPerfis(ctx)
    val db = firestoreDb(ctx)
    val perfisRef = db.collection("users").document(uid).collection("perfis")

    if (lista.isEmpty()) {
      val nomeDono = (nomeUsuario ?: "Eu").trim().ifEmpty { "Eu" }.take(30)
      val principal = mapOf(
        "userId" to uid,
        "nome" to nomeDono,
        "infantil" to false,
        "cor" to "#38bdf8",
        "figura" to "sorriso",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )
      val infantil = mapOf(
        "userId" to uid,
        "nome" to "Infantil",
        "infantil" to true,
        "cor" to "#f59e0b",
        "figura" to "sorriso",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )

      try {
        db.runBatch { batch ->
          batch.set(perfisRef.document("principal"), principal)
          if (podeInfantil) {
            batch.set(perfisRef.document("infantil"), infantil)
          }
        }.await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$uid/perfis")
      }
      return listarPerfis(ctx)
    }

    if (podeInfantil && lista.none { it.infantil }) {
      val infantil = mapOf(
        "userId" to uid,
        "nome" to "Infantil",
        "infantil" to true,
        "cor" to "#f59e0b",
        "figura" to "sorriso",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )
      try {
        perfisRef.document("infantil").set(infantil).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$uid/perfis/infantil")
      }
      return listarPerfis(ctx)
    }

    return lista
  }

  suspend fun salvarPerfil(ctx: Context, id: String?, nome: String, cor: String, figura: String) {
    val uid = usuarioId ?: return
    val nomeLimpo = nome.trim().take(30)
    if (nomeLimpo.isEmpty()) return
    val corLimpa = cor.trim().ifEmpty { "#38bdf8" }.take(20)
    val figuraLimpa = figura.trim().ifEmpty { "sorriso" }.take(40)
    val perfisRef = firestoreDb(ctx).collection("users").document(uid).collection("perfis")

    if (id == null) {
      if (!ehAdmin) {
        val status = LicencaAcesso.lerStatusAcesso(ctx)
        val atuais = listarPerfis(ctx)
        if (!LicencaAcesso.podeCriarPerfilAdulto(atuais, status)) {
          throw IllegalStateException("Limite de perfis atingido. Ative um novo código para liberar mais perfis.")
        }
      }
      val docRef = perfisRef.document()
      val payload = mapOf(
        "userId" to uid,
        "nome" to nomeLimpo,
        "infantil" to false,
        "cor" to corLimpa,
        "figura" to figuraLimpa,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )
      try {
        docRef.set(payload).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$uid/perfis/${docRef.id}")
      }
    } else {
      val updates = mapOf(
        "nome" to nomeLimpo,
        "cor" to corLimpa,
        "figura" to figuraLimpa,
        "updatedAt" to FieldValue.serverTimestamp()
      )
      try {
        perfisRef.document(id).update(updates).await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid/perfis/$id")
      }
    }
  }

  suspend fun apagarPerfil(ctx: Context, id: String) {
    val uid = usuarioId ?: return
    val path = "users/$uid/perfis/$id"
    try {
      firestoreDb(ctx).collection("users").document(uid).collection("perfis").document(id)
        .delete()
        .await()
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
    }
  }
}
