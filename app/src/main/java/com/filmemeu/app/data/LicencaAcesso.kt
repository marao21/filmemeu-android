package com.filmemeu.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.filmemeu.app.net.Http
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class StatusAcessoUsuario(
  val ativado: Boolean = false,
  val limitePerfis: Int = 0,
  val incluiInfantil: Boolean = false,
  val assinaturaAteMs: Long = 0L,
  val vencimentoManual: Boolean = false,
  val aparelhoHash: String = "",
  val ehAdmin: Boolean = false,
  val carregado: Boolean = false
)

data class CodigoAtivacao(
  val codigo: String = "",
  val qtdPerfis: Int = 1,
  val incluiInfantil: Boolean = false,
  val diasExtra: Int = 0,
  val usado: Boolean = false,
  val usadoPorUid: String = "",
  val usadoPorEmailMascarado: String = "",
  val usadoEmMs: Long = 0L,
  val criadoEmMs: Long = 0L
)

enum class MotivoBloqueioAcesso {
  PRECISA_CODIGO,
  ASSINATURA_VENCIDA
}

sealed class ResultadoVinculoAparelho {
  data object Liberado : ResultadoVinculoAparelho()
  data class BloqueadoOutroEmail(val emailMascarado: String, val modelo: String) : ResultadoVinculoAparelho()
  data class ErroRede(val mensagem: String) : ResultadoVinculoAparelho()
}

sealed class ResultadoTelaPlayer {
  data class Liberada(val emUso: Int, val limite: Int) : ResultadoTelaPlayer()
  data class LimiteAtingido(
    val emUso: Int,
    val limite: Int,
    val aparelhosAtivos: List<String>
  ) : ResultadoTelaPlayer()
}

enum class TipoCompraPix(val chave: String) {
  ATIVACAO("ativacao"),
  PERFIL_EXTRA("perfil_extra"),
  RENOVACAO("renovacao")
}

data class PixCobrancaGerada(
  val txId: String = "",
  val qrCodeCopiaECola: String = "",
  val qrCodeBase64: String? = null,
  val valorCentavos: Int = 0,
  val descricao: String = "",
  val expiraEmSegundos: Int = 900,
  val modoManual: Boolean = false,
  val chavePixManual: String = ""
)

data class ResultadoStatusPix(
  val pago: Boolean = false,
  val codigoAtivacao: String? = null,
  val atualizadoDiretoNoServidor: Boolean = false
)

/**
 * Motor completo de licenciamento, códigos únicos sem validade, vínculo único por aparelho,
 * período grátis de 30 dias após ativar cobrança, telas simultâneas e checkout Pix.
 */
object LicencaAcesso {

  const val COLECAO_CODIGOS = "codigos_ativacao"
  const val COLECAO_DISPOSITIVOS = "dispositivos"
  const val SUBCOLECAO_SESSOES = "sessoes_player"
  const val JANELA_TELA_ATIVA_MS = 360_000L // 6 minutos
  const val INTERVALO_RENOVAR_TELA_MS = 240_000L // 4 minutos
  const val UMA_HORA_MS = 3_600_000L
  const val UM_DIA_MS = 86_400_000L

  private const val PREFS_DEV = "movflix_device_lock"
  private const val KEY_FALLBACK_DEV = "fallback_device_id"
  private val ALFABETO_CODIGO = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
  private val rngSeguro = SecureRandom()
  internal val TZ_BRASIL: TimeZone = TimeZone.getTimeZone("America/Sao_Paulo")

  internal fun normalizarCodigo(bruto: String): String =
    bruto.trim()
      .uppercase(Locale.US)
      .replace(" ", "")
      .filter { it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }
      .take(32)

  internal fun codigoFormatoValido(codigo: String): Boolean =
    codigo.length in 4..32 && codigo.matches(Regex("^[A-Z0-9_\\-]+$"))

  internal fun mascararEmail(email: String?): String {
    val limpo = email?.trim().orEmpty()
    val at = limpo.indexOf('@')
    if (at <= 0 || at >= limpo.lastIndex) return "co***@google.com"
    val usuario = limpo.substring(0, at)
    val dominio = limpo.substring(at + 1)
    val prefixo = usuario.take(2)
    return "$prefixo***@$dominio".take(120)
  }

  internal fun gerarCodigoAleatorio(prefixo: String = "MVF"): String {
    val p = normalizarCodigo(prefixo).ifEmpty { "MVF" }.take(6)
    fun bloco(tam: Int): String = buildString(tam) {
      repeat(tam) {
        append(ALFABETO_CODIGO[rngSeguro.nextInt(ALFABETO_CODIGO.length)])
      }
    }
    return "$p-${bloco(4)}-${bloco(4)}"
  }

  internal fun sha256Hex(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { b -> "%02x".format(b) }
  }

  @SuppressLint("HardwareIds")
  fun hashAparelho(ctx: Context): String {
    val appCtx = ctx.applicationContext
    val androidId = runCatching {
      Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull()?.trim().orEmpty()
    val base = if (androidId.length >= 6 && !androidId.equals("9774d56d682e549c", ignoreCase = true)) {
      androidId
    } else {
      val prefs = appCtx.getSharedPreferences(PREFS_DEV, Context.MODE_PRIVATE)
      prefs.getString(KEY_FALLBACK_DEV, null)?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().also { novo ->
          prefs.edit().putString(KEY_FALLBACK_DEV, novo).apply()
        }
    }
    return sha256Hex("movflix_dev_v1:$base")
  }

  internal fun calcularTelasSimultaneas(limitePerfis: Int, ehAdmin: Boolean): Int {
    if (ehAdmin) return 99
    return limitePerfis.coerceAtLeast(1)
  }

  internal fun fimDoDiaMs(ms: Long): Long {
    val cal = Calendar.getInstance(TZ_BRASIL).apply {
      timeInMillis = ms
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
  }

  /**
   * Soma 1 mes exato (mesmo dia do proximo mes) para ciclos mensais (30d = 1 mes, 90d = 3 meses, 365d = 12 meses),
   * encerrando sempre as 23:59:59.999 daquela data (bloqueando no dia seguinte).
   */
  internal fun adicionarPeriodoCalendarioMs(baseMs: Long, diasOuMes: Int): Long {
    if (diasOuMes <= 0) return baseMs
    val cal = Calendar.getInstance(TZ_BRASIL).apply {
      timeInMillis = baseMs
      when {
        diasOuMes == 365 -> add(Calendar.MONTH, 12)
        diasOuMes % 30 == 0 -> add(Calendar.MONTH, diasOuMes / 30)
        else -> add(Calendar.DAY_OF_MONTH, diasOuMes)
      }
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
  }

  internal fun adicionarMesesCalendarioMs(baseMs: Long, meses: Int): Long {
    val cal = Calendar.getInstance(TZ_BRASIL).apply {
      timeInMillis = baseMs
      add(Calendar.MONTH, meses)
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
  }

  /**
   * Se renovar antes ou no dia do vencimento, mantem o dia base antigo; se ja estava vencido/travado,
   * passa a contar a partir da data atual da renovacao.
   */
  internal fun calcularBaseRenovacaoMs(vencimentoAtualMs: Long, agoraMs: Long): Long {
    return if (vencimentoAtualMs >= agoraMs) vencimentoAtualMs else agoraMs
  }

  internal fun calcularVencimentoContaMs(
    status: StatusAcessoUsuario,
    config: SistemaConfig
  ): Long {
    if (status.ehAdmin) return 0L
    if (status.vencimentoManual) {
      return status.assinaturaAteMs.coerceAtLeast(0L)
    }
    if (!config.cobrancaAtiva) return 0L
    val dias = config.diasGratisAposAtivacao.coerceIn(1, 365)
    val carenciaAteMs = if (config.cobrancaAtivadaEmMs > 0L) {
      adicionarPeriodoCalendarioMs(config.cobrancaAtivadaEmMs, dias)
    } else {
      0L
    }
    return maxOf(carenciaAteMs, status.assinaturaAteMs)
  }

  internal fun contaPrecisaAtivacaoOuRenovacao(
    status: StatusAcessoUsuario,
    config: SistemaConfig,
    agoraMs: Long = System.currentTimeMillis()
  ): MotivoBloqueioAcesso? {
    if (status.ehAdmin) return null
    if (!status.ativado || status.limitePerfis <= 0) {
      return MotivoBloqueioAcesso.PRECISA_CODIGO
    }
    val ateMs = calcularVencimentoContaMs(status, config)
    if (ateMs > 0L && agoraMs > ateMs) {
      return MotivoBloqueioAcesso.ASSINATURA_VENCIDA
    }
    return null
  }

  internal fun diasRestantesGratisOuPlano(
    status: StatusAcessoUsuario,
    config: SistemaConfig,
    agoraMs: Long = System.currentTimeMillis()
  ): Int? {
    if (status.ehAdmin || !status.ativado) return null
    val ateMs = calcularVencimentoContaMs(status, config)
    if (ateMs <= 0L) return null
    if (agoraMs > ateMs) return 0
    val hojeCal = Calendar.getInstance(TZ_BRASIL).apply {
      timeInMillis = agoraMs
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val vencCal = Calendar.getInstance(TZ_BRASIL).apply {
      timeInMillis = ateMs
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val diffMs = vencCal.timeInMillis - hojeCal.timeInMillis
    return ((diffMs + (UM_DIA_MS / 2L)) / UM_DIA_MS).toInt().coerceAtLeast(0)
  }

  internal fun precisaAvisoVencimento3Dias(
    status: StatusAcessoUsuario,
    config: SistemaConfig,
    agoraMs: Long = System.currentTimeMillis()
  ): Int? {
    if (!config.cobrancaAtiva) return null
    val ateMs = calcularVencimentoContaMs(status, config)
    if (ateMs <= 0L || agoraMs > ateMs) return null
    val dias = diasRestantesGratisOuPlano(status, config, agoraMs) ?: return null
    return if (dias in 0..3) dias else null
  }

  internal fun formatarTempoRestanteCurto(ateMs: Long, agoraMs: Long = System.currentTimeMillis()): String {
    if (ateMs <= 0L) return "Sem prazo"
    val diff = ateMs - agoraMs
    if (diff <= 0L) return "Expirado"
    val horas = diff / UMA_HORA_MS
    val minutos = ((diff % UMA_HORA_MS) / 60_000L).coerceAtLeast(1L)
    return when {
      horas < 1L -> "${minutos} min restantes"
      horas < 48L -> if (minutos > 0L && horas < 24L) "${horas}h ${minutos}min restantes" else "${horas}h restantes"
      else -> {
        val dias = ((diff + (UM_DIA_MS / 2L)) / UM_DIA_MS).toInt().coerceAtLeast(1)
        "$dias dia(s) restante(s)"
      }
    }
  }

  internal fun podeCriarPerfilAdulto(
    perfisAtuais: List<Perfil>,
    status: StatusAcessoUsuario
  ): Boolean {
    val adultos = perfisAtuais.count { !it.infantil }
    if (status.ehAdmin) return adultos < 10
    if (!status.ativado || status.limitePerfis <= 0) return false
    return adultos < status.limitePerfis
  }

  internal fun filtrarPerfisVisiveis(
    perfis: List<Perfil>,
    status: StatusAcessoUsuario
  ): List<Perfil> {
    if (status.ehAdmin) return perfis
    if (!status.ativado || status.limitePerfis <= 0) return emptyList()
    val maxAdultos = status.limitePerfis.coerceIn(1, 4)
    val adultos = perfis.filter { !it.infantil }.take(maxAdultos)
    val infantis = if (status.incluiInfantil) perfis.filter { it.infantil } else emptyList()
    return adultos + infantis
  }

  internal fun calcularValorPixCentavos(
    config: SistemaConfig,
    tipo: TipoCompraPix,
    qtdPerfis: Int
  ): Int {
    val perfis = qtdPerfis.coerceIn(1, 4)
    return when (tipo) {
      TipoCompraPix.RENOVACAO -> {
        val base = config.precoRenovacaoCentavos.coerceAtLeast(0)
        val extras = (perfis - 1).coerceAtLeast(0) * config.precoPerfilCentavos.coerceAtLeast(0)
        base + extras
      }
      TipoCompraPix.ATIVACAO,
      TipoCompraPix.PERFIL_EXTRA -> perfis * config.precoPerfilCentavos.coerceAtLeast(0)
    }
  }

  fun formatarMoedaCentavos(centavos: Int): String {
    val reais = centavos.coerceAtLeast(0) / 100.0
    return "R$ %.2f".format(Locale("pt", "BR"), reais)
  }

  private fun timestampMs(doc: DocumentSnapshot, field: String): Long {
    val ts = doc.getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return 0L
    return ts.seconds * 1000L + ts.nanoseconds / 1_000_000L
  }

  private fun statusDeSnapshot(doc: DocumentSnapshot?, ehAdmin: Boolean): StatusAcessoUsuario {
    if (doc == null || !doc.exists()) {
      return StatusAcessoUsuario(ehAdmin = ehAdmin, carregado = true)
    }
    return StatusAcessoUsuario(
      ativado = doc.getBoolean("ativado") ?: false,
      limitePerfis = (doc.get("limitePerfis") as? Number)?.toInt()?.coerceIn(0, 20) ?: 0,
      incluiInfantil = doc.getBoolean("incluiInfantil") ?: false,
      assinaturaAteMs = (doc.get("assinaturaAteMs") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
      vencimentoManual = doc.getBoolean("vencimentoManual") ?: false,
      aparelhoHash = doc.getString("aparelhoHash")?.trim().orEmpty(),
      ehAdmin = ehAdmin,
      carregado = true
    )
  }

  suspend fun lerStatusAcesso(ctx: Context): StatusAcessoUsuario {
    val ehAdmin = Conta.ehAdmin
    val uid = Conta.usuarioId ?: return StatusAcessoUsuario(ehAdmin = ehAdmin, carregado = true)
    val doc = runCatching {
      firestoreDb(ctx.applicationContext).collection("users").document(uid).get().await()
    }.getOrNull()
    return statusDeSnapshot(doc, ehAdmin)
  }

  fun observarStatusAcesso(ctx: Context): Flow<StatusAcessoUsuario> = flow {
    val uid = Conta.usuarioId
    val ehAdmin = Conta.ehAdmin
    if (uid.isNullOrBlank()) {
      emit(StatusAcessoUsuario(ehAdmin = ehAdmin, carregado = true))
      return@flow
    }
    val appCtx = ctx.applicationContext
    val path = "users/$uid"
    var tentativa = 0
    while (currentCoroutineContext().isActive && Conta.usuarioId == uid) {
      val erroCanal = Channel<Unit>(capacity = 1)
      val fluxo = callbackFlow {
        val reg = runCatching {
          firestoreDb(appCtx).collection("users").document(uid)
            .addSnapshotListener { snap, error ->
              if (error != null) {
                runCatching { handleFirestoreError(error, OperationType.GET, path) }
                erroCanal.trySend(Unit)
                close()
                return@addSnapshotListener
              }
              trySend(statusDeSnapshot(snap, Conta.ehAdmin))
            }
        }.onFailure {
          erroCanal.trySend(Unit)
          close()
        }.getOrNull()
        awaitClose { runCatching { reg?.remove() } }
      }
      emitAll(fluxo)
      if (erroCanal.tryReceive().isFailure) break
      tentativa++
      delay((2_500L * tentativa).coerceAtMost(20_000L))
    }
  }

  /**
   * Garante regra de 1 conta Google por smartphone/TV Box (sobrevive a logout e reinstalacao).
   * Conta administradora nunca e bloqueada.
   */
  suspend fun verificarOuVincularAparelho(ctx: Context): ResultadoVinculoAparelho {
    if (!Conta.entrou) return ResultadoVinculoAparelho.ErroRede("Faça login para continuar.")
    if (Conta.ehAdmin) return ResultadoVinculoAparelho.Liberado
    val uid = Conta.usuarioId ?: return ResultadoVinculoAparelho.ErroRede("Sessão inválida.")
    val appCtx = ctx.applicationContext
    val deviceHash = hashAparelho(appCtx)
    val db = firestoreDb(appCtx)
    val devRef = db.collection(COLECAO_DISPOSITIVOS).document(deviceHash)
    val path = "$COLECAO_DISPOSITIVOS/$deviceHash"

    return try {
      val existente = devRef.get().await()
      if (existente.exists()) {
        val donoUid = existente.getString("userId").orEmpty()
        if (donoUid == uid) {
          ResultadoVinculoAparelho.Liberado
        } else {
          ResultadoVinculoAparelho.BloqueadoOutroEmail(
            emailMascarado = existente.getString("emailMascarado") ?: "outra conta",
            modelo = existente.getString("modelo").orEmpty()
          )
        }
      } else {
        runCatching { Conta.sincronizarUsuarioNoFirestore(appCtx, forcar = true) }
        val payload = mapOf(
          "deviceHash" to deviceHash,
          "userId" to uid,
          "emailMascarado" to mascararEmail(Conta.email),
          "modelo" to Conta.modeloDispositivo(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
          devRef.set(payload).await()
          runCatching {
            db.collection("users").document(uid).update(
              mapOf(
                "aparelhoHash" to deviceHash,
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
          ResultadoVinculoAparelho.Liberado
        } catch (e: Exception) {
          // Se outro usuário gravou no mesmo instante, relê para mostrar a mensagem correta.
          val relido = runCatching { devRef.get().await() }.getOrNull()
          val donoUid = relido?.getString("userId").orEmpty()
          if (relido != null && relido.exists() && donoUid.isNotEmpty() && donoUid != uid) {
            ResultadoVinculoAparelho.BloqueadoOutroEmail(
              emailMascarado = relido.getString("emailMascarado") ?: "outra conta",
              modelo = relido.getString("modelo").orEmpty()
            )
          } else {
            runCatching { handleFirestoreError(e, OperationType.CREATE, path) }
            ResultadoVinculoAparelho.ErroRede("Não foi possível validar o aparelho. Verifique sua internet.")
          }
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.GET, path) }
      ResultadoVinculoAparelho.ErroRede("Sem conexão para verificar o aparelho agora.")
    }
  }

  /**
   * Resgata um código único de ativação (sem prazo antes do uso, válido globalmente só uma vez)
   * e soma seus perfis adultos/infantil na conta atual em transação atômica.
   */
  suspend fun resgatarCodigo(ctx: Context, codigoDigitado: String): Result<StatusAcessoUsuario> {
    val uid = Conta.usuarioId
      ?: return Result.failure(IllegalStateException("Entre com sua conta Google primeiro."))
    val codigoLimpo = normalizarCodigo(codigoDigitado)
    if (!codigoFormatoValido(codigoLimpo)) {
      return Result.failure(IllegalArgumentException("Digite um código válido (ex: MVF-XXXX-XXXX)."))
    }

    val appCtx = ctx.applicationContext
    val db = firestoreDb(appCtx)
    val codRef = db.collection(COLECAO_CODIGOS).document(codigoLimpo)
    val userRef = db.collection("users").document(uid)

    return try {
      Conta.sincronizarUsuarioNoFirestore(appCtx, forcar = true)
      val resultado = db.runTransaction { tx ->
        val codSnap = tx.get(codRef)
        if (!codSnap.exists()) {
          throw IllegalStateException("Código não encontrado. Confira as letras e números.")
        }
        val jaUsado = codSnap.getBoolean("usado") ?: false
        if (jaUsado) {
          throw IllegalStateException("Este código já foi usado e não pode ser reutilizado.")
        }

        val qtdPerfis = ((codSnap.get("qtdPerfis") as? Number)?.toInt() ?: 1).coerceIn(0, 4)
        val codInfantil = codSnap.getBoolean("incluiInfantil") ?: false
        val diasExtra = ((codSnap.get("diasExtra") as? Number)?.toInt() ?: 0).coerceIn(0, 3650)

        val userSnap = tx.get(userRef)
        val sysSnap = tx.get(db.collection("app_config").document("sistema_config"))
        val prevLim = ((userSnap.get("limitePerfis") as? Number)?.toInt() ?: 0).coerceIn(0, 4)
        val prevInf = userSnap.getBoolean("incluiInfantil") ?: false
        val prevAss = ((userSnap.get("assinaturaAteMs") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
        val prevManual = userSnap.getBoolean("vencimentoManual") ?: false

        if (qtdPerfis == 0 && prevLim <= 0) {
          throw IllegalStateException("Este código é só para renovação. Ative primeiro um código com perfis.")
        }

        val sysConfig = SistemaConfig(
          cobrancaAtiva = sysSnap.getBoolean("cobrancaAtiva") ?: false,
          cobrancaAtivadaEmMs = (sysSnap.get("cobrancaAtivadaEmMs") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
          diasGratisAposAtivacao = ((sysSnap.get("diasGratisAposAtivacao") as? Number)?.toInt() ?: 30).coerceIn(1, 365)
        )
        val vencAtualEfetivo = if (sysConfig.cobrancaAtiva && !prevManual && sysConfig.cobrancaAtivadaEmMs > 0L) {
          maxOf(
            prevAss,
            adicionarPeriodoCalendarioMs(sysConfig.cobrancaAtivadaEmMs, sysConfig.diasGratisAposAtivacao)
          )
        } else {
          prevAss
        }

        val novoLim = (prevLim + qtdPerfis).coerceIn(1, 4)
        val novoInf = prevInf || codInfantil
        val agoraMs = System.currentTimeMillis()
        val (novaAss, novoManual) = when {
          diasExtra > 0 -> {
            val base = calcularBaseRenovacaoMs(vencAtualEfetivo, agoraMs)
            adicionarPeriodoCalendarioMs(base, diasExtra) to false
          }
          prevManual && (!sysConfig.cobrancaAtiva || agoraMs > prevAss) -> 0L to false
          else -> prevAss to prevManual
        }

        tx.update(
          codRef,
          mapOf(
            "usado" to true,
            "usadoPorUid" to uid,
            "usadoPorEmailMascarado" to mascararEmail(Conta.email),
            "usadoEmMs" to agoraMs,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        tx.update(
          userRef,
          mapOf(
            "ativado" to true,
            "limitePerfis" to novoLim,
            "incluiInfantil" to novoInf,
            "assinaturaAteMs" to novaAss,
            "vencimentoManual" to novoManual,
            "ultimoCodigoUsado" to codigoLimpo,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )

        StatusAcessoUsuario(
          ativado = true,
          limitePerfis = novoLim,
          incluiInfantil = novoInf,
          assinaturaAteMs = novaAss,
          vencimentoManual = novoManual,
          aparelhoHash = userSnap.getString("aparelhoHash")?.trim().orEmpty(),
          ehAdmin = Conta.ehAdmin,
          carregado = true
        )
      }.await()

      Result.success(resultado)
    } catch (e: CancellationException) {
      throw e
    } catch (e: IllegalStateException) {
      Result.failure(e)
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.WRITE, "$COLECAO_CODIGOS/$codigoLimpo") }
      Result.failure(IllegalStateException("Não foi possível validar o código agora. Tente novamente."))
    }
  }

  /* ----- Telas simultâneas (no player) ----- */

  suspend fun reivindicarTelaPlayer(
    ctx: Context,
    perfilId: String,
    titulo: String
  ): ResultadoTelaPlayer {
    if (Conta.ehAdmin) return ResultadoTelaPlayer.Liberada(1, 99)
    val uid = Conta.usuarioId ?: return ResultadoTelaPlayer.Liberada(1, 1)
    val appCtx = ctx.applicationContext
    val db = firestoreDb(appCtx)
    val myHash = hashAparelho(appCtx)
    val agoraMs = System.currentTimeMillis()
    val userRef = db.collection("users").document(uid)
    val sessoesRef = userRef.collection(SUBCOLECAO_SESSOES)

    return try {
      val userSnap = userRef.get().await()
      val limitePerfis = ((userSnap.get("limitePerfis") as? Number)?.toInt() ?: 1).coerceIn(1, 20)
      val limiteTelas = calcularTelasSimultaneas(limitePerfis, ehAdmin = false)

      val snap = sessoesRef.get().await()
      val ativasOutros = snap.documents.filter { doc ->
        if (doc.id == myHash) return@filter false
        val ativoEm = (doc.get("ativoEmMs") as? Number)?.toLong() ?: 0L
        ativoEm > 0L && (agoraMs - ativoEm) in 0L..JANELA_TELA_ATIVA_MS
      }

      if (ativasOutros.size >= limiteTelas) {
        val nomes = ativasOutros.mapNotNull { doc ->
          doc.getString("titulo")?.takeIf { it.isNotBlank() } ?: "Outro aparelho"
        }
        return ResultadoTelaPlayer.LimiteAtingido(
          emUso = ativasOutros.size,
          limite = limiteTelas,
          aparelhosAtivos = nomes
        )
      }

      val docMeu = sessoesRef.document(myHash)
      val meuPayload = mapOf(
        "userId" to uid,
        "deviceId" to myHash,
        "perfilId" to perfilId.ifBlank { "principal" }.take(64),
        "titulo" to titulo.trim().take(200),
        "ativoEmMs" to agoraMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )
      docMeu.set(meuPayload).await()
      ResultadoTelaPlayer.Liberada(emUso = ativasOutros.size + 1, limite = limiteTelas)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Em falha momentânea de rede ao abrir o player, não trava quem já está na conta.
      ResultadoTelaPlayer.Liberada(1, 1)
    }
  }

  suspend fun renovarTelaPlayer(ctx: Context, perfilId: String, titulo: String) {
    if (Conta.ehAdmin) return
    val uid = Conta.usuarioId ?: return
    val appCtx = ctx.applicationContext
    val myHash = hashAparelho(appCtx)
    runCatching {
      firestoreDb(appCtx)
        .collection("users").document(uid)
        .collection(SUBCOLECAO_SESSOES).document(myHash)
        .update(
          mapOf(
            "perfilId" to perfilId.ifBlank { "principal" }.take(64),
            "titulo" to titulo.trim().take(200),
            "ativoEmMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
    }
  }

  suspend fun liberarTelaPlayer(ctx: Context) {
    if (Conta.ehAdmin) return
    val uid = Conta.usuarioId ?: return
    val appCtx = ctx.applicationContext
    val myHash = hashAparelho(appCtx)
    withContext(NonCancellable) {
      runCatching {
        firestoreDb(appCtx)
          .collection("users").document(uid)
          .collection(SUBCOLECAO_SESSOES).document(myHash)
          .delete()
          .await()
      }
    }
  }

  /* ----- Operações Admin (Códigos, Usuários e Desvínculo de Aparelho) ----- */

  fun observarCodigosAdmin(ctx: Context): Flow<List<CodigoAtivacao>> = flow {
    if (!Conta.ehAdmin) {
      emit(emptyList())
      return@flow
    }
    val appCtx = ctx.applicationContext
    var tentativa = 0
    while (currentCoroutineContext().isActive && Conta.ehAdmin) {
      val erroCanal = Channel<Unit>(capacity = 1)
      val fluxo = callbackFlow {
        val reg = runCatching {
          firestoreDb(appCtx).collection(COLECAO_CODIGOS)
            .addSnapshotListener { snap, error ->
              if (error != null) {
                runCatching { handleFirestoreError(error, OperationType.LIST, COLECAO_CODIGOS) }
                erroCanal.trySend(Unit)
                close()
                return@addSnapshotListener
              }
              val lista = snap?.documents.orEmpty().mapNotNull { doc ->
                val codigo = doc.getString("codigo")?.trim().orEmpty().ifEmpty { doc.id }
                if (codigo.isEmpty()) return@mapNotNull null
                CodigoAtivacao(
                  codigo = codigo,
                  qtdPerfis = ((doc.get("qtdPerfis") as? Number)?.toInt() ?: 1).coerceIn(0, 5),
                  incluiInfantil = doc.getBoolean("incluiInfantil") ?: false,
                  diasExtra = ((doc.get("diasExtra") as? Number)?.toInt() ?: 0).coerceIn(0, 3650),
                  usado = doc.getBoolean("usado") ?: false,
                  usadoPorUid = doc.getString("usadoPorUid")?.trim().orEmpty(),
                  usadoPorEmailMascarado = doc.getString("usadoPorEmailMascarado")?.trim().orEmpty(),
                  usadoEmMs = (doc.get("usadoEmMs") as? Number)?.toLong() ?: 0L,
                  criadoEmMs = timestampMs(doc, "createdAt")
                )
              }.sortedWith(
                compareBy<CodigoAtivacao> { it.usado }
                  .thenByDescending { it.usadoEmMs.coerceAtLeast(it.criadoEmMs) }
              )
              trySend(lista)
            }
        }.onFailure {
          erroCanal.trySend(Unit)
          close()
        }.getOrNull()
        awaitClose { runCatching { reg?.remove() } }
      }
      emitAll(fluxo)
      if (erroCanal.tryReceive().isFailure) break
      tentativa++
      delay((2_500L * tentativa).coerceAtMost(20_000L))
    }
  }

  suspend fun gerarCodigosAdmin(
    ctx: Context,
    quantidade: Int,
    qtdPerfis: Int,
    incluiInfantil: Boolean,
    diasExtra: Int
  ): Result<List<CodigoAtivacao>> {
    val uid = Conta.usuarioId
    if (uid.isNullOrBlank() || !Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    val qtd = quantidade.coerceIn(1, 50)
    val perfis = qtdPerfis.coerceIn(0, 4)
    val dias = if (perfis == 0) diasExtra.coerceIn(1, 3650) else diasExtra.coerceIn(0, 3650)

    val appCtx = ctx.applicationContext
    val db = firestoreDb(appCtx)
    val col = db.collection(COLECAO_CODIGOS)

    val gerados = ArrayList<CodigoAtivacao>(qtd)
    val vistos = HashSet<String>()
    while (gerados.size < qtd) {
      val code = gerarCodigoAleatorio("MVF")
      if (vistos.add(code)) {
        gerados.add(
          CodigoAtivacao(
            codigo = code,
            qtdPerfis = perfis,
            incluiInfantil = incluiInfantil,
            diasExtra = dias,
            usado = false,
            criadoEmMs = System.currentTimeMillis()
          )
        )
      }
    }

    return try {
      db.runBatch { batch ->
        for (c in gerados) {
          val payload = mapOf(
            "codigo" to c.codigo,
            "qtdPerfis" to c.qtdPerfis,
            "incluiInfantil" to c.incluiInfantil,
            "diasExtra" to c.diasExtra,
            "usado" to false,
            "criadoPorUid" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          batch.set(col.document(c.codigo), payload)
        }
      }.await()
      Result.success(gerados)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.WRITE, COLECAO_CODIGOS) }
      Result.failure(IllegalStateException("Não foi possível gerar os códigos agora."))
    }
  }

  suspend fun excluirCodigoAdmin(ctx: Context, codigo: String): Result<Unit> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    val codigoLimpo = normalizarCodigo(codigo)
    return try {
      firestoreDb(ctx.applicationContext)
        .collection(COLECAO_CODIGOS).document(codigoLimpo)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.DELETE, "$COLECAO_CODIGOS/$codigoLimpo") }
      Result.failure(IllegalStateException("Não foi possível excluir o código."))
    }
  }

  suspend fun atualizarLicencaUsuarioAdmin(
    ctx: Context,
    targetUid: String,
    ativado: Boolean,
    limitePerfis: Int,
    incluiInfantil: Boolean,
    assinaturaAteMs: Long,
    vencimentoManual: Boolean? = null
  ): Result<Unit> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    return try {
      val updates = buildMap<String, Any> {
        put("ativado", ativado)
        put("limitePerfis", limitePerfis.coerceIn(0, 20))
        put("incluiInfantil", incluiInfantil)
        put("assinaturaAteMs", assinaturaAteMs.coerceAtLeast(0L))
        if (vencimentoManual != null) {
          put("vencimentoManual", vencimentoManual)
        }
        put("updatedAt", FieldValue.serverTimestamp())
      }
      firestoreDb(ctx.applicationContext)
        .collection("users").document(targetUid)
        .update(updates)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid") }
      Result.failure(IllegalStateException("Não foi possível atualizar a licença do usuário."))
    }
  }

  suspend fun encerrarAcessoUsuarioAdmin(
    ctx: Context,
    targetUid: String
  ): Result<Unit> {
    return atualizarLicencaUsuarioAdmin(
      ctx = ctx,
      targetUid = targetUid,
      ativado = false,
      limitePerfis = 0,
      incluiInfantil = false,
      assinaturaAteMs = 0L,
      vencimentoManual = false
    )
  }

  suspend fun listarPerfisUsuarioAdmin(
    ctx: Context,
    targetUid: String
  ): Result<List<Perfil>> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    return try {
      val snap = firestoreDb(ctx.applicationContext)
        .collection("users").document(targetUid)
        .collection("perfis")
        .get()
        .await()
      val lista = snap.documents.mapNotNull { doc ->
        val nome = doc.getString("nome")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val infantil = doc.getBoolean("infantil") ?: false
        val cor = doc.getString("cor")?.ifBlank { null }
          ?: if (infantil) "#f59e0b" else "#38bdf8"
        val figura = doc.getString("figura")?.ifBlank { null } ?: "sorriso"
        val ts = timestampMs(doc, "createdAt")
        Triple(
          Perfil(
            id = doc.id,
            nome = nome,
            infantil = infantil,
            cor = cor,
            figura = figura
          ),
          infantil,
          ts
        )
      }.sortedWith(compareBy<Triple<Perfil, Boolean, Long>> { it.second }.thenBy { it.third })
        .map { it.first }
      Result.success(lista)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.LIST, "users/$targetUid/perfis") }
      Result.failure(IllegalStateException("Não foi possível carregar os perfis da conta."))
    }
  }

  suspend fun excluirPerfilUsuarioAdmin(
    ctx: Context,
    targetUid: String,
    perfilId: String
  ): Result<Unit> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    return try {
      firestoreDb(ctx.applicationContext)
        .collection("users").document(targetUid)
        .collection("perfis").document(perfilId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.DELETE, "users/$targetUid/perfis/$perfilId") }
      Result.failure(IllegalStateException("Não foi possível excluir o perfil."))
    }
  }

  suspend fun excluirContaUsuarioAdmin(
    ctx: Context,
    targetUid: String,
    aparelhoHash: String
  ): Result<Unit> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    if (targetUid == Conta.usuarioId) {
      return Result.failure(IllegalStateException("Não é possível excluir a própria conta administradora."))
    }
    val db = firestoreDb(ctx.applicationContext)
    return try {
      val docsDispositivos = linkedSetOf<String>()
      if (aparelhoHash.isNotBlank()) {
        docsDispositivos.add(aparelhoHash.trim())
      }
      val ligados = db.collection(COLECAO_DISPOSITIVOS)
        .whereEqualTo("userId", targetUid)
        .get()
        .await()
      for (doc in ligados.documents) {
        if (doc.id.isNotBlank()) docsDispositivos.add(doc.id)
      }
      for (hashDoc in docsDispositivos) {
        db.collection(COLECAO_DISPOSITIVOS).document(hashDoc).delete().await()
      }

      val userRef = db.collection("users").document(targetUid)
      val subcolecoes = listOf("perfis", "progresso", "favoritos", "favoritos_tv", SUBCOLECAO_SESSOES)
      for (sub in subcolecoes) {
        val snap = userRef.collection(sub).get().await()
        if (!snap.isEmpty) {
          for (chunk in snap.documents.chunked(400)) {
            db.runBatch { batch ->
              for (doc in chunk) {
                batch.delete(doc.reference)
              }
            }.await()
          }
        }
      }

      userRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.DELETE, "users/$targetUid") }
      Result.failure(
        IllegalStateException("Não foi possível excluir a conta: ${e.message ?: "tente novamente"}")
      )
    }
  }

  suspend fun desvincularAparelhoAdmin(
    ctx: Context,
    targetUid: String,
    aparelhoHash: String
  ): Result<Unit> {
    if (!Conta.ehAdmin) {
      return Result.failure(IllegalStateException("Acesso restrito ao administrador."))
    }
    val appCtx = ctx.applicationContext
    val db = firestoreDb(appCtx)
    return try {
      val docsParaApagar = linkedSetOf<String>()
      if (aparelhoHash.isNotBlank()) {
        docsParaApagar.add(aparelhoHash.trim())
      }
      val ligados = db.collection(COLECAO_DISPOSITIVOS)
        .whereEqualTo("userId", targetUid)
        .get()
        .await()
      for (doc in ligados.documents) {
        if (doc.id.isNotBlank()) {
          docsParaApagar.add(doc.id)
        }
      }
      for (hashDoc in docsParaApagar) {
        db.collection(COLECAO_DISPOSITIVOS).document(hashDoc).delete().await()
      }
      db.collection("users").document(targetUid)
        .update(
          mapOf(
            "aparelhoHash" to "",
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid") }
      Result.failure(
        IllegalStateException("Não foi possível desvincular o aparelho: ${e.message ?: "tente novamente"}")
      )
    }
  }

  /* ----- Pix Automático (via API configurada pelo Admin ou instrução Pix manual) ----- */

  suspend fun criarCobrancaPix(
    config: SistemaConfig,
    tipo: TipoCompraPix,
    qtdPerfis: Int,
    incluiInfantil: Boolean
  ): Result<PixCobrancaGerada> {
    val user = Firebase.auth.currentUser
      ?: return Result.failure(IllegalStateException("Entre com sua conta Google primeiro."))
    val valorCentavos = calcularValorPixCentavos(config, tipo, qtdPerfis)
    val desc = when (tipo) {
      TipoCompraPix.ATIVACAO -> "Ativação MovFlix ($qtdPerfis perfil${if (qtdPerfis > 1) "s" else ""})"
      TipoCompraPix.PERFIL_EXTRA -> "+$qtdPerfis perfil${if (qtdPerfis > 1) "s" else ""} MovFlix"
      TipoCompraPix.RENOVACAO -> "Renovação mensal MovFlix ($qtdPerfis perfil${if (qtdPerfis > 1) "s" else ""})"
    }

    val apiUrl = config.pixApiUrl.trim()
    if (apiUrl.isBlank()) {
      return Result.success(
        PixCobrancaGerada(
          txId = "",
          qrCodeCopiaECola = "",
          qrCodeBase64 = null,
          valorCentavos = valorCentavos,
          descricao = desc,
          modoManual = true,
          chavePixManual = config.chavePixManual.trim()
        )
      )
    }

    return try {
      val token = runCatching { user.getIdToken(false).await().token }.getOrNull().orEmpty()
      val jsonReq = JSONObject()
        .put("action", "create_pix")
        .put("uid", user.uid)
        .put("email", user.email.orEmpty())
        .put("tipo", tipo.chave)
        .put("qtdPerfis", qtdPerfis.coerceIn(1, 4))
        .put("incluiInfantil", incluiInfantil)
        .put("valorCentavos", valorCentavos)
        .put("descricao", desc)

      val headers = buildMap {
        put("Content-Type", "application/json")
        if (token.isNotBlank()) put("Authorization", "Bearer $token")
      }
      val body = jsonReq.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
      val respText = Http.enviar(url = apiUrl, corpo = body, cabecalhos = headers)
      val resp = JSONObject(respText)
      val txId = resp.optString("txId").ifBlank { resp.optString("id") }
      val copiaECola = resp.optString("qrCode").ifBlank { resp.optString("qr_code") }
      val base64 = resp.optString("qrCodeBase64").ifBlank { resp.optString("qr_code_base64") }
        .takeIf { it.isNotBlank() }
      val expira = resp.optInt("expiraEmSegundos", 900).coerceIn(60, 86_400)
      if (txId.isBlank() || copiaECola.isBlank()) {
        return Result.failure(IllegalStateException("A API Pix não retornou o código Copia e Cola."))
      }
      Result.success(
        PixCobrancaGerada(
          txId = txId,
          qrCodeCopiaECola = copiaECola,
          qrCodeBase64 = base64,
          valorCentavos = resp.optInt("valorCentavos", valorCentavos),
          descricao = desc,
          expiraEmSegundos = expira,
          modoManual = false,
          chavePixManual = config.chavePixManual.trim()
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException("Falha ao gerar cobrança Pix: ${e.message ?: "tente novamente"}"))
    }
  }

  suspend fun verificarStatusPix(
    config: SistemaConfig,
    txId: String
  ): Result<ResultadoStatusPix> {
    val apiUrl = config.pixApiUrl.trim()
    val user = Firebase.auth.currentUser
      ?: return Result.failure(IllegalStateException("Sessão expirada."))
    if (apiUrl.isBlank() || txId.isBlank()) {
      return Result.success(ResultadoStatusPix(pago = false))
    }

    return try {
      val token = runCatching { user.getIdToken(false).await().token }.getOrNull().orEmpty()
      val jsonReq = JSONObject()
        .put("action", "check_pix")
        .put("uid", user.uid)
        .put("txId", txId)
      val headers = buildMap {
        put("Content-Type", "application/json")
        if (token.isNotBlank()) put("Authorization", "Bearer $token")
      }
      val body = jsonReq.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
      val respText = Http.enviar(url = apiUrl, corpo = body, cabecalhos = headers)
      val resp = JSONObject(respText)
      Result.success(
        ResultadoStatusPix(
          pago = resp.optBoolean("paid", false) || resp.optBoolean("pago", false),
          codigoAtivacao = resp.optString("codigoAtivacao").takeIf { it.isNotBlank() },
          atualizadoDiretoNoServidor = resp.optBoolean("atualizadoNoServidor", false)
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException("Não foi possível consultar o pagamento Pix agora."))
    }
  }
}
