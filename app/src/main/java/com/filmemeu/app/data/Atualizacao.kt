package com.filmemeu.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.annotation.Keep
import androidx.core.content.pm.PackageInfoCompat
import com.filmemeu.app.net.Http
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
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
 * Gerencia a verificacao de novas versoes (Cloud Firestore `/app_config/atualizacao` e
 * release oficial `apk-latest` no GitHub) e a publicacao de atualizacoes pelo administrador.
 */
object Atualizacao {

  private const val COLECAO = "app_config"
  private const val DOCUMENTO = "atualizacao"
  private const val DOC_PATH = "$COLECAO/$DOCUMENTO"

  const val URL_APK_PADRAO =
    "https://github.com/marao21/filmemeu-android/releases/download/apk-latest/FilmeMeu.apk"

  private const val URL_VERSAO_JSON_PADRAO =
    "https://github.com/marao21/filmemeu-android/releases/download/apk-latest/versao.json"

  private const val URL_ASSETS_RELEASE =
    "https://github.com/marao21/filmemeu-android/releases/expanded_assets/apk-latest"

  private const val URL_API_RELEASE =
    "https://api.github.com/repos/marao21/filmemeu-android/releases/tags/apk-latest"

  private val URLS_GRADLE_REMOTO = listOf(
    "https://raw.githubusercontent.com/marao21/filmemeu-android/master/app/build.gradle.kts",
    "https://raw.githubusercontent.com/marao21/filmemeu-android/main/app/build.gradle.kts"
  )

  data class ResultadoConsultaGitHub(
    val infoDisponivel: InfoAtualizacao?,
    val versaoRealRepo: InfoAtualizacao?
  )

  private val REGEX_VERSION_CODE = Regex("""\bversionCode\s*=?\s*(\d+)""")
  private val REGEX_VERSION_NAME = Regex("""\bversionName\s*=?\s*["']([^"'\r\n]+)["']""")
  private val REGEX_JSON_VERSION_CODE = Regex(""""versionCode"\s*:\s*(\d+)""")
  private val REGEX_JSON_VERSION_NAME = Regex(""""versionName"\s*:\s*"([^"\r\n]+)"""")
  private val REGEX_ISO_UTC = Regex("""(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?""")
  private val REGEX_HTML_DATETIME = Regex("""datetime\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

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

  fun instaladoEmMs(ctx: Context): Long {
    val info = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)
      }
    }.getOrNull()
    return info?.lastUpdateTime?.takeIf { it > 0L } ?: 0L
  }

  internal fun normalizarUrlApk(url: String): String {
    val limpo = url.trim().trimEnd('/')
    val lower = limpo.lowercase(Locale.US)
    val baseRepo = "https://github.com/marao21/filmemeu-android"
    return when {
      lower == baseRepo ||
        lower == "$baseRepo.git" ||
        lower == "$baseRepo/releases" ||
        lower == "$baseRepo/releases/latest" ||
        lower == "$baseRepo/releases/tag/apk-latest" -> URL_APK_PADRAO
      else -> url.trim()
    }
  }

  internal fun extrairVersaoGradle(conteudo: String): Pair<Long, String>? {
    val codigo = REGEX_VERSION_CODE.find(conteudo)?.groupValues?.getOrNull(1)?.toLongOrNull()
      ?: return null
    if (codigo !in 1L..1_000_000L) return null
    val nome = REGEX_VERSION_NAME.find(conteudo)?.groupValues?.getOrNull(1)?.trim()
      ?.takeIf { it.isNotEmpty() && it.length <= 30 }
      ?: return null
    return codigo to nome
  }

  internal fun extrairVersaoJson(conteudo: String): Pair<Long, String>? {
    val codigo = REGEX_JSON_VERSION_CODE.find(conteudo)?.groupValues?.getOrNull(1)?.toLongOrNull()
      ?: return null
    if (codigo !in 1L..1_000_000L) return null
    val nome = REGEX_JSON_VERSION_NAME.find(conteudo)?.groupValues?.getOrNull(1)?.trim()
      ?.takeIf { it.isNotEmpty() && it.length <= 30 }
      ?: return null
    return codigo to nome
  }

  internal fun extrairDataIsoUtcMs(iso: String?): Long? {
    val texto = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = REGEX_ISO_UTC.find(texto) ?: return null
    val base = match.groupValues[1]
    val tz = match.groupValues.getOrNull(2).orEmpty()
    return runCatching {
      if (tz.isEmpty() || tz.equals("Z", ignoreCase = true)) {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }.parse(base)?.time
      } else {
        val offsetCompacto = tz.replace(":", "")
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse("$base$offsetCompacto")?.time
      }
    }.getOrNull()
  }

  internal fun extrairDataAssetReleaseHtml(html: String): Long? {
    val idxApk = html.indexOf("FilmeMeu.apk", ignoreCase = true)
    val janela = if (idxApk >= 0) {
      val fim = (idxApk + 2000).coerceAtMost(html.length)
      html.substring(idxApk, fim)
    } else {
      html
    }
    for (m in REGEX_HTML_DATETIME.findAll(janela)) {
      extrairDataIsoUtcMs(m.groupValues.getOrNull(1))?.let { return it }
    }
    if (idxApk >= 0) {
      for (m in REGEX_HTML_DATETIME.findAll(html)) {
        extrairDataIsoUtcMs(m.groupValues.getOrNull(1))?.let { return it }
      }
    }
    return null
  }

  internal fun extrairDataAssetReleaseJson(json: String): Long? {
    return runCatching {
      val obj = JSONObject(json)
      val assets = obj.optJSONArray("assets")
      if (assets != null) {
        for (i in 0 until assets.length()) {
          val asset = assets.optJSONObject(i) ?: continue
          val nome = asset.optString("name")
          if (nome.equals("FilmeMeu.apk", ignoreCase = true) || nome.endsWith(".apk", ignoreCase = true)) {
            extrairDataIsoUtcMs(asset.optString("updated_at"))?.let { return@runCatching it }
            extrairDataIsoUtcMs(asset.optString("created_at"))?.let { return@runCatching it }
          }
        }
      }
      extrairDataIsoUtcMs(obj.optString("published_at"))
    }.getOrNull()
  }

  internal fun avaliarReleaseGitHub(
    versaoLocalCodigo: Long,
    instaladoEmMs: Long,
    gradleVersao: Pair<Long, String>?,
    releaseUpdatedMs: Long,
    apkDisponivel: Boolean
  ): InfoAtualizacao? {
    if (!apkDisponivel) return null

    if (gradleVersao != null && gradleVersao.first > versaoLocalCodigo) {
      return InfoAtualizacao(
        versaoCodigo = gradleVersao.first,
        versaoNome = gradleVersao.second,
        urlApk = URL_APK_PADRAO,
        notas = "Nova versão disponível no repositório oficial.",
        obrigatoria = false,
        atualizadoEmMs = releaseUpdatedMs.takeIf { it > 0L } ?: System.currentTimeMillis()
      )
    }

    if (versaoLocalCodigo > 0L &&
      instaladoEmMs > 0L &&
      releaseUpdatedMs > instaladoEmMs + 180_000L &&
      (gradleVersao == null || gradleVersao.first >= versaoLocalCodigo)
    ) {
      val nomeBase = gradleVersao?.second?.takeIf { it.isNotBlank() }
      val nomeFinal = if (nomeBase != null) "$nomeBase (nova)" else "Nova atualização"
      return InfoAtualizacao(
        versaoCodigo = versaoLocalCodigo + 1L,
        versaoNome = nomeFinal.take(30),
        urlApk = URL_APK_PADRAO,
        notas = "Novo APK publicado em apk-latest no GitHub.",
        obrigatoria = false,
        atualizadoEmMs = releaseUpdatedMs
      )
    }

    return null
  }

  internal fun escolherMaisNova(
    firestore: InfoAtualizacao?,
    github: InfoAtualizacao?,
    githubRealRepo: InfoAtualizacao? = null
  ): InfoAtualizacao? {
    // Se o Firestore aponta para o APK oficial do GitHub com um codigo maior do que o APK realmente
    // publicado no GitHub (ex.: digitado errado no painel manual), evita loop infinito de atualizacao.
    val firestoreAjustado = if (
      firestore != null &&
      githubRealRepo != null &&
      normalizarUrlApk(firestore.urlApk) == URL_APK_PADRAO &&
      firestore.versaoCodigo > githubRealRepo.versaoCodigo
    ) {
      null
    } else {
      firestore
    }
    return when {
      firestoreAjustado == null -> github
      github == null -> firestoreAjustado
      github.versaoCodigo > firestoreAjustado.versaoCodigo -> github
      else -> firestoreAjustado
    }
  }

  private fun deSnapshot(doc: DocumentSnapshot): InfoAtualizacao? {
    if (!doc.exists()) return null
    val codigo = (doc.get("versaoCodigo") as? Number)?.toLong() ?: return null
    if (codigo < 1L) return null
    val nome = doc.getString("versaoNome")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val url = normalizarUrlApk(doc.getString("urlApk")?.trim().orEmpty()).takeIf { it.isNotEmpty() }
      ?: return null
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
   * Observa em tempo real `/app_config/atualizacao` com reconexao automatica em falhas transitorias.
   */
  fun observar(ctx: Context): Flow<InfoAtualizacao?> = flow {
    val appCtx = ctx.applicationContext
    var tentativa = 0
    while (currentCoroutineContext().isActive) {
      val erroCanal = Channel<Unit>(capacity = 1)
      val fluxoUnico = callbackFlow {
        val registration = runCatching {
          val docRef = firestoreDb(appCtx).collection(COLECAO).document(DOCUMENTO)
          docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
              runCatching { handleFirestoreError(error, OperationType.GET, DOC_PATH) }
              erroCanal.trySend(Unit)
              close()
              return@addSnapshotListener
            }
            trySend(snapshot?.let { deSnapshot(it) })
          }
        }.onFailure {
          erroCanal.trySend(Unit)
          close()
        }.getOrNull()
        awaitClose { runCatching { registration?.remove() } }
      }
      emitAll(fluxoUnico)
      if (erroCanal.tryReceive().isFailure) break
      tentativa++
      delay((2_000L * tentativa).coerceAtMost(20_000L))
    }
  }

  /**
   * Consulta o repositorio (`app/build.gradle.kts`) e a release `apk-latest` no GitHub.
   */
  suspend fun buscarNoGitHub(
    versaoLocalCodigo: Long = 0L,
    instaladoEmMs: Long = 0L
  ): InfoAtualizacao? = consultarGitHubCompleto(
    versaoLocalCodigo = versaoLocalCodigo,
    instaladoEmMs = instaladoEmMs
  ).infoDisponivel

  /**
   * Consulta a release `apk-latest` (`versao.json`) e o repositorio (`app/build.gradle.kts`) no GitHub.
   */
  suspend fun consultarGitHubCompleto(
    versaoLocalCodigo: Long = 0L,
    instaladoEmMs: Long = 0L
  ): ResultadoConsultaGitHub = withContext(Dispatchers.IO) {
    val cacheBuster = System.currentTimeMillis() / 10_000L

    var gradleVersao: Pair<Long, String>? = runCatching {
      val reqJson = Request.Builder()
        .url("$URL_VERSAO_JSON_PADRAO?cb=$cacheBuster")
        .header("User-Agent", Http.UA)
        .header("Cache-Control", "no-cache, no-store, max-age=0")
        .header("Pragma", "no-cache")
        .build()
      Http.clienteSonda.newCall(reqJson).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        extrairVersaoJson(resp.body?.string().orEmpty())
      }
    }.getOrNull()

    if (gradleVersao == null) {
      for (baseUrl in URLS_GRADLE_REMOTO) {
        val req = Request.Builder()
          .url("$baseUrl?cb=$cacheBuster")
          .header("User-Agent", Http.UA)
          .header("Cache-Control", "no-cache, no-store, max-age=0")
          .header("Pragma", "no-cache")
          .build()
        val parsed = runCatching {
          Http.clienteSonda.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            extrairVersaoGradle(resp.body?.string().orEmpty())
          }
        }.getOrNull()
        if (parsed != null) {
          gradleVersao = parsed
          break
        }
      }
    }

    var releaseUpdatedMs = runCatching {
      val reqHtml = Request.Builder()
        .url("$URL_ASSETS_RELEASE?cb=$cacheBuster")
        .header("User-Agent", Http.UA)
        .header("Cache-Control", "no-cache, no-store, max-age=0")
        .header("Pragma", "no-cache")
        .build()
      Http.clienteSonda.newCall(reqHtml).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        extrairDataAssetReleaseHtml(resp.body?.string().orEmpty())
      }
    }.getOrNull() ?: 0L

    if (releaseUpdatedMs <= 0L) {
      releaseUpdatedMs = runCatching {
        val reqApi = Request.Builder()
          .url(URL_API_RELEASE)
          .header("User-Agent", Http.UA)
          .header("Accept", "application/vnd.github+json")
          .header("Cache-Control", "no-cache")
          .build()
        Http.clienteSonda.newCall(reqApi).execute().use { resp ->
          if (!resp.isSuccessful) return@use null
          extrairDataAssetReleaseJson(resp.body?.string().orEmpty())
        }
      }.getOrNull() ?: 0L
    }

    var apkDisponivel = false
    val reqHead = Request.Builder()
      .url(URL_APK_PADRAO)
      .head()
      .header("User-Agent", Http.UA)
      .header("Cache-Control", "no-cache")
      .build()
    runCatching {
      Http.clienteSonda.newCall(reqHead).execute().use { resp ->
        if (resp.isSuccessful) {
          apkDisponivel = true
          if (releaseUpdatedMs <= 0L) {
            val lastMod = resp.header("Last-Modified")
            if (!lastMod.isNullOrBlank()) {
              releaseUpdatedMs = runCatching {
                SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(lastMod)?.time
              }.getOrNull() ?: 0L
            }
          }
        }
      }
    }

    if (!apkDisponivel) {
      val reqApk = Request.Builder()
        .url(URL_APK_PADRAO)
        .header("User-Agent", Http.UA)
        .header("Range", "bytes=0-0")
        .header("Cache-Control", "no-cache")
        .build()
      runCatching {
        Http.clienteSonda.newCall(reqApk).execute().use { resp ->
          apkDisponivel = resp.isSuccessful || resp.code == 206
          if (releaseUpdatedMs <= 0L) {
            val lastMod = resp.header("Last-Modified")
            if (!lastMod.isNullOrBlank()) {
              releaseUpdatedMs = runCatching {
                SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(lastMod)?.time
              }.getOrNull() ?: 0L
            }
          }
        }
      }
    }

    val infoDisponivel = avaliarReleaseGitHub(
      versaoLocalCodigo = versaoLocalCodigo,
      instaladoEmMs = instaladoEmMs,
      gradleVersao = gradleVersao,
      releaseUpdatedMs = releaseUpdatedMs,
      apkDisponivel = apkDisponivel
    )
    val versaoRealRepo = if (apkDisponivel && gradleVersao != null) {
      InfoAtualizacao(
        versaoCodigo = gradleVersao.first,
        versaoNome = gradleVersao.second,
        urlApk = URL_APK_PADRAO,
        notas = "Nova versão disponível no repositório oficial.",
        obrigatoria = false,
        atualizadoEmMs = releaseUpdatedMs.takeIf { it > 0L } ?: System.currentTimeMillis()
      )
    } else {
      null
    }
    ResultadoConsultaGitHub(
      infoDisponivel = infoDisponivel,
      versaoRealRepo = versaoRealRepo
    )
  }

  /**
   * Quando o administrador estiver conectado e o GitHub tiver uma versao oficial diferente da
   * gravada no Firestore (ex.: nova versao publicada no Git ou numero antigo/errado no Firestore),
   * sincroniza automaticamente o Firestore com o GitHub sem precisar abrir o painel manual.
   */
  suspend fun sincronizarGitHubComFirestoreSeNecessario(
    ctx: Context,
    githubRealRepo: InfoAtualizacao,
    firestoreAtual: InfoAtualizacao?
  ) {
    if (!Conta.ehAdmin) return
    val precisaSincronizar = when {
      firestoreAtual == null -> true
      githubRealRepo.versaoCodigo > firestoreAtual.versaoCodigo -> true
      normalizarUrlApk(firestoreAtual.urlApk) == URL_APK_PADRAO &&
        firestoreAtual.versaoCodigo != githubRealRepo.versaoCodigo -> true
      else -> false
    }
    if (!precisaSincronizar) return
    runCatching {
      publicar(
        ctx = ctx,
        versaoCodigo = githubRealRepo.versaoCodigo,
        versaoNome = githubRealRepo.versaoNome,
        urlApk = githubRealRepo.urlApk,
        notas = githubRealRepo.notas,
        obrigatoria = false
      )
    }
  }

  suspend fun buscar(ctx: Context, forcarServidor: Boolean = false): InfoAtualizacao? {
    val appCtx = ctx.applicationContext
    return try {
      val docRef = firestoreDb(appCtx).collection(COLECAO).document(DOCUMENTO)
      val doc = if (forcarServidor) {
        runCatching { docRef.get(Source.SERVER).await() }.getOrElse { docRef.get().await() }
      } else {
        docRef.get().await()
      }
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

    val urlLimpa = normalizarUrlApk(urlApk)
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
    val limpo = normalizarUrlApk(url)
    if (!limpo.startsWith("https://", ignoreCase = true) &&
      !limpo.startsWith("http://", ignoreCase = true)
    ) {
      return false
    }
    val uri = Uri.parse(limpo)
    val comCategoria = Intent(Intent.ACTION_VIEW, uri).apply {
      addCategory(Intent.CATEGORY_BROWSABLE)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val aberto = runCatching {
      ctx.startActivity(comCategoria)
      true
    }.getOrDefault(false)
    if (aberto) return true

    return runCatching {
      val simples = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      ctx.startActivity(simples)
      true
    }.getOrDefault(false)
  }
}
