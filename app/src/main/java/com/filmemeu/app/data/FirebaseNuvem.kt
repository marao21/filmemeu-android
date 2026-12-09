package com.filmemeu.app.data

import android.content.Context
import android.util.Log
import com.filmemeu.app.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

/** Operacoes rastreadas no tratamento estruturado de erros do Cloud Firestore. */
enum class OperationType(val chave: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write")
}

/**
 * Ponto unico de acesso ao banco Firestore nomeado provisionado para este projeto.
 */
internal fun firestoreDb(ctx: Context): FirebaseFirestore =
  FirebaseFirestore.getInstance(ctx.applicationContext.getString(R.string.firestore_database_id))

/**
 * Registra erro estruturado no Logcat conforme o padrao de diagnostico do Firestore
 * e propaga a excecao original (preservando CancellationException).
 */
internal fun handleFirestoreError(
  error: Exception,
  operationType: OperationType,
  path: String?
): Nothing {
  if (error is CancellationException) throw error

  val user = Firebase.auth.currentUser
  val providers = JSONArray().apply {
    user?.providerData?.forEach { profile ->
      put(
        JSONObject()
          .put("providerId", profile.providerId)
          .put("displayName", profile.displayName ?: JSONObject.NULL)
          .put("email", profile.email ?: JSONObject.NULL)
          .put("photoUrl", profile.photoUrl?.toString() ?: JSONObject.NULL)
      )
    }
  }

  val authInfo = JSONObject()
    .put("userId", user?.uid ?: JSONObject.NULL)
    .put("email", user?.email ?: JSONObject.NULL)
    .put("emailVerified", user?.isEmailVerified ?: false)
    .put("isAnonymous", user?.isAnonymous ?: false)
    .put("providerInfo", providers)

  val errInfo = JSONObject()
    .put("error", error.localizedMessage ?: error.toString())
    .put("operationType", operationType.chave)
    .put("path", path ?: JSONObject.NULL)
    .put("authInfo", authInfo)

  Log.e("FirestoreError", "Firestore Error: $errInfo", error)
  throw error
}
