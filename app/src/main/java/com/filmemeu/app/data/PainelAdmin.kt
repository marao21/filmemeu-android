package com.filmemeu.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.CancellationException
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
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class UsuarioPainel(
  val uid: String = "",
  val displayName: String = "",
  val email: String = "",
  val online: Boolean = false,
  val lastSeenMs: Long = 0L,
  val dispositivo: String = "",
  val modelo: String = "",
  val versaoApp: String = "",
  val telaAtual: String = "",
  val ativado: Boolean = false,
  val limitePerfis: Int = 0,
  val incluiInfantil: Boolean = false,
  val assinaturaAteMs: Long = 0L,
  val vencimentoManual: Boolean = false,
  val aparelhoHash: String = "",
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L
) {
  fun estaOnlineAgora(agoraMs: Long = System.currentTimeMillis()): Boolean =
    online && lastSeenMs > 0L && (agoraMs - lastSeenMs) <= PainelAdmin.JANELA_ONLINE_MS
}

@Keep
@IgnoreExtraProperties
data class AnuncioSistema(
  val id: String = "",
  val ativo: Boolean = true,
  val tipo: String = TIPO_BANNER,
  val titulo: String = "",
  val mensagem: String = "",
  val imagemUrl: String = "",
  val videoUrl: String = "",
  val botaoTexto: String = "",
  val linkUrl: String = "",
  val destino: String = DESTINO_TODOS,
  val intervaloSegundos: Long = 0L,
  val intervaloAleatorio: Boolean = false,
  val pularAposSegundos: Long = 5L,
  val criadoEmMs: Long = 0L
) {
  fun combinaComDispositivo(ehTv: Boolean): Boolean = when (destino) {
    DESTINO_TV -> ehTv
    DESTINO_CELULAR -> !ehTv
    else -> true
  }

  companion object {
    const val TIPO_BANNER = "banner"
    const val TIPO_POPUP = "popup"
    const val TIPO_TV_RODAPE = "tv_rodape"
    const val TIPO_PLAYER_VIDEO = "player_video"
    const val TIPO_TV_PAUSA = "tv_pausa"

    const val DESTINO_TODOS = "todos"
    const val DESTINO_CELULAR = "celular"
    const val DESTINO_TV = "tv"
  }
}

@Keep
@IgnoreExtraProperties
data class SistemaConfig(
  val manutencaoAtiva: Boolean = false,
  val manutencaoMensagem: String = "",
  val tvAoVivoAtiva: Boolean = true,
  val cobrancaAtiva: Boolean = false,
  val cobrancaAtivadaEmMs: Long = 0L,
  val diasGratisAposAtivacao: Int = 30,
  val precoPerfilCentavos: Int = 1000,
  val precoRenovacaoCentavos: Int = 1500,
  val chavePixManual: String = "",
  val pixApiUrl: String = PainelAdmin.PIX_API_URL_PADRAO,
  val atualizadoEmMs: Long = 0L
)

data class ResumoPainelAdmin(
  val totalUsuarios: Int = 0,
  val totalOnline: Int = 0,
  val totalTvBox: Int = 0,
  val onlineTvBox: Int = 0,
  val totalCelular: Int = 0,
  val onlineCelular: Int = 0,
  val versoesResumo: List<Pair<String, Int>> = emptyList()
)

/**
 * Dados e controles administrativos exclusivos da conta `kellyzauso@gmail.com`:
 * contagem em tempo real de usuarios e dispositivos online, anuncios/avisos do sistema e
 * chaves globais (manutencao e TV ao vivo).
 */
object PainelAdmin {

  const val JANELA_ONLINE_MS = 360_000L
  const val PIX_API_URL_PADRAO = "https://qdrpsdmdewlhueuzlqxo.supabase.co/functions/v1/pix"
  const val MAX_ANUNCIOS = 50
  const val MIN_ANUNCIOS_POR_FILME = 1
  const val MAX_ANUNCIOS_POR_FILME = 5
  const val MAX_INTERVALO_SEGUNDOS = 86_400L
  const val MAX_PULAR_APOS_SEGUNDOS = 120L

  private const val PREFS_ROTACAO = "filmemeu_ads_rotacao"
  private const val CHAVE_CICLO_PLAYER = "ciclo_player_video_ids"

  data class BreakAnuncioPlanejado(
    val anuncioId: String,
    val emSegundosAssistidos: Long
  )

  private const val COLECAO_USERS = "users"
  private const val COLECAO_CONFIG = "app_config"
  private const val DOC_ANUNCIOS = "sistema_anuncio"
  private const val DOC_SISTEMA = "sistema_config"
  private const val PATH_ANUNCIOS = "$COLECAO_CONFIG/$DOC_ANUNCIOS"
  private const val PATH_SISTEMA = "$COLECAO_CONFIG/$DOC_SISTEMA"

  internal fun calcularResumoAdmin(
    usuarios: List<UsuarioPainel>,
    agoraMs: Long = System.currentTimeMillis()
  ): ResumoPainelAdmin {
    var onlineCount = 0
    var tvTotal = 0
    var tvOnline = 0
    var celTotal = 0
    var celOnline = 0
    val versoes = linkedMapOf<String, Int>()

    for (u in usuarios) {
      val on = u.estaOnlineAgora(agoraMs)
      if (on) onlineCount++

      val ehTv = u.dispositivo.equals("TV Box", ignoreCase = true)
      if (ehTv) {
        tvTotal++
        if (on) tvOnline++
      } else if (u.dispositivo.isNotBlank()) {
        celTotal++
        if (on) celOnline++
      }

      val v = u.versaoApp.trim()
      if (v.isNotEmpty()) {
        versoes[v] = (versoes[v] ?: 0) + 1
      }
    }

    val resumoVersoes = versoes.entries
      .sortedByDescending { it.value }
      .map { it.key to it.value }

    return ResumoPainelAdmin(
      totalUsuarios = usuarios.size,
      totalOnline = onlineCount,
      totalTvBox = tvTotal,
      onlineTvBox = tvOnline,
      totalCelular = celTotal,
      onlineCelular = celOnline,
      versoesResumo = resumoVersoes
    )
  }

  internal fun filtrarAnunciosAtivos(
    anuncios: List<AnuncioSistema>,
    ehTv: Boolean,
    tipo: String
  ): List<AnuncioSistema> {
    return anuncios.filter { ad ->
      ad.ativo && ad.tipo == tipo && ad.combinaComDispositivo(ehTv)
    }
  }

  internal fun sortearQuantidadeAnunciosFilme(
    totalDisponiveis: Int,
    duracaoRestanteMs: Long,
    random: kotlin.random.Random = kotlin.random.Random
  ): Int {
    if (totalDisponiveis <= 0) return 0
    val durSeg = (duracaoRestanteMs / 1000L).coerceAtLeast(0L)
    if (durSeg in 1L..299L) return 0
    val maxPorDuracao = when {
      durSeg in 1L..1199L -> 2
      durSeg in 1200L..2999L -> 4
      else -> MAX_ANUNCIOS_POR_FILME
    }
    val teto = minOf(MAX_ANUNCIOS_POR_FILME, maxPorDuracao, totalDisponiveis)
    if (teto <= 1) return teto
    return random.nextInt(MIN_ANUNCIOS_POR_FILME, teto + 1)
  }

  /**
   * Gera `quantidade` momentos aleatorios (em segundos assistidos) ao longo da duracao do filme,
   * sem usar tempos fixos (5, 10, 15, 20 ou 30 min) e evitando os primeiros/ultimos minutos.
   */
  internal fun gerarTemposAleatoriosFilmeSeg(
    quantidade: Int,
    duracaoRestanteMs: Long,
    random: kotlin.random.Random = kotlin.random.Random
  ): List<Long> {
    if (quantidade <= 0) return emptyList()
    val durSeg = (duracaoRestanteMs / 1000L).coerceAtLeast(0L)
    if (durSeg > 0L) {
      if (durSeg < 300L) return emptyList()
      val inicioSeg = minOf(240L, (durSeg * 0.10).toLong().coerceAtLeast(90L))
      val fimSeg = (durSeg - 120L).coerceAtLeast(inicioSeg + 30L)
      val janela = (fimSeg - inicioSeg).coerceAtLeast(30L)
      if (quantidade == 1) {
        return listOf(if (fimSeg > inicioSeg) random.nextLong(inicioSeg, fimSeg + 1L) else inicioSeg)
      }
      val fatia = janela.toDouble() / quantidade.toDouble()
      val minGap = (janela / (quantidade * 2L)).coerceIn(90L, 300L)
      val saida = ArrayList<Long>(quantidade)
      var anterior = inicioSeg - minGap
      for (i in 0 until quantidade) {
        val segInicio = inicioSeg + (i * fatia).toLong()
        val segFim = if (i == quantidade - 1) fimSeg else (inicioSeg + ((i + 1) * fatia).toLong() - 1L)
        val folga = ((segFim - segInicio) * 0.15).toLong().coerceAtMost(90L)
        val lo = maxOf(segInicio + folga, anterior + minGap).coerceAtMost(segFim)
        val hi = (segFim - folga).coerceAtLeast(lo)
        val sorteado = if (hi > lo) random.nextLong(lo, hi + 1L) else lo
        saida.add(sorteado.coerceIn(inicioSeg, fimSeg))
        anterior = saida.last()
      }
      return saida
    }
    val saida = ArrayList<Long>(quantidade)
    var acumulado = 0L
    repeat(quantidade) {
      acumulado += random.nextLong(360L, 1_081L)
      saida.add(acumulado)
    }
    return saida
  }

  /**
   * Seleciona ate `maxPorFilme` (1 a 5) anuncios para o filme atual priorizando os que ainda
   * nao passaram na rodada corrente, sempre embaralhando aleatoriamente para nunca repetir
   * entre filmes ate que todos os anuncios cadastrados tenham passado.
   */
  internal fun sortearAnunciosCiclo(
    ativos: List<AnuncioSistema>,
    jaExibidosIds: Set<String>,
    maxPorFilme: Int = MAX_ANUNCIOS_POR_FILME,
    random: kotlin.random.Random = kotlin.random.Random
  ): List<AnuncioSistema> {
    if (ativos.isEmpty() || maxPorFilme <= 0) return emptyList()
    val limite = minOf(maxPorFilme, ativos.size)
    val naoExibidos = ativos.filter { it.id !in jaExibidosIds }.shuffled(random)
    if (naoExibidos.size >= limite) {
      return naoExibidos.take(limite)
    }
    val idsUsados = naoExibidos.mapTo(HashSet()) { it.id }
    val novoCiclo = ativos.filter { it.id !in idsUsados }.shuffled(random)
    return (naoExibidos + novoCiclo).take(limite)
  }

  internal fun registrarAnuncioExibidoCiclo(
    adId: String,
    ativosIds: Set<String>,
    jaExibidosIds: Set<String>
  ): Set<String> {
    if (ativosIds.isEmpty()) return emptySet()
    val validos = jaExibidosIds.intersect(ativosIds)
    val atualizado = if (adId in ativosIds) validos + adId else validos
    return if (atualizado.size >= ativosIds.size) emptySet() else atualizado
  }

  fun planejarBreaksFilme(
    ctx: Context,
    ativos: List<AnuncioSistema>,
    duracaoRestanteMs: Long
  ): List<BreakAnuncioPlanejado> {
    if (ativos.isEmpty()) return emptyList()
    val qtd = sortearQuantidadeAnunciosFilme(ativos.size, duracaoRestanteMs)
    if (qtd <= 0) return emptyList()
    val tempos = gerarTemposAleatoriosFilmeSeg(qtd, duracaoRestanteMs)
    if (tempos.isEmpty()) return emptyList()
    val prefs = ctx.applicationContext.getSharedPreferences(PREFS_ROTACAO, Context.MODE_PRIVATE)
    val jaExibidos = prefs.getStringSet(CHAVE_CICLO_PLAYER, emptySet()).orEmpty()
    val escolhidos = sortearAnunciosCiclo(ativos = ativos, jaExibidosIds = jaExibidos, maxPorFilme = tempos.size)
    return escolhidos.zip(tempos).map { (ad, seg) ->
      BreakAnuncioPlanejado(anuncioId = ad.id, emSegundosAssistidos = seg)
    }
  }

  fun registrarAnuncioPlayerExibido(
    ctx: Context,
    adId: String,
    ativos: List<AnuncioSistema>
  ) {
    val ativosIds = ativos.mapTo(HashSet()) { it.id }
    val prefs = ctx.applicationContext.getSharedPreferences(PREFS_ROTACAO, Context.MODE_PRIVATE)
    val atuais = prefs.getStringSet(CHAVE_CICLO_PLAYER, emptySet()).orEmpty()
    val proximo = registrarAnuncioExibidoCiclo(adId = adId, ativosIds = ativosIds, jaExibidosIds = atuais)
    prefs.edit().putStringSet(CHAVE_CICLO_PLAYER, proximo).apply()
  }

  internal fun urlHttpValida(url: String): Boolean {
    val limpo = url.trim()
    return limpo.length in 8..500 &&
      (limpo.startsWith("https://", ignoreCase = true) || limpo.startsWith("http://", ignoreCase = true))
  }

  internal fun validarESanitizarAnuncio(bruto: AnuncioSistema): Result<AnuncioSistema> {
    val titulo = bruto.titulo.trim()
    if (titulo.isEmpty()) {
      return Result.failure(IllegalArgumentException("Informe o título do anúncio."))
    }
    val mensagem = bruto.mensagem.trim()
    if (mensagem.isEmpty()) {
      return Result.failure(IllegalArgumentException("Informe a mensagem do anúncio."))
    }

    val tipo = when (bruto.tipo.trim()) {
      AnuncioSistema.TIPO_BANNER,
      AnuncioSistema.TIPO_POPUP,
      AnuncioSistema.TIPO_TV_RODAPE,
      AnuncioSistema.TIPO_PLAYER_VIDEO,
      AnuncioSistema.TIPO_TV_PAUSA -> bruto.tipo.trim()
      else -> AnuncioSistema.TIPO_BANNER
    }

    val destino = if (tipo == AnuncioSistema.TIPO_TV_PAUSA) {
      AnuncioSistema.DESTINO_TV
    } else {
      when (bruto.destino.trim()) {
        AnuncioSistema.DESTINO_TODOS,
        AnuncioSistema.DESTINO_CELULAR,
        AnuncioSistema.DESTINO_TV -> bruto.destino.trim()
        else -> AnuncioSistema.DESTINO_TODOS
      }
    }

    val imagem = bruto.imagemUrl.trim()
    if (imagem.isNotEmpty() && !urlHttpValida(imagem)) {
      return Result.failure(IllegalArgumentException("A URL da imagem deve começar com https:// ou http://."))
    }

    val video = bruto.videoUrl.trim()
    if (video.isNotEmpty() && !urlHttpValida(video)) {
      return Result.failure(IllegalArgumentException("A URL do vídeo deve começar com https:// ou http://."))
    }

    val link = bruto.linkUrl.trim()
    if (link.isNotEmpty() && !urlHttpValida(link)) {
      return Result.failure(IllegalArgumentException("O link de ação deve começar com https:// ou http://."))
    }

    val botao = bruto.botaoTexto.trim()
    if (link.isNotEmpty() && botao.isEmpty()) {
      return Result.failure(IllegalArgumentException("Informe o texto do botão para abrir o link."))
    }

    if (tipo == AnuncioSistema.TIPO_PLAYER_VIDEO && video.isEmpty() && imagem.isEmpty()) {
      return Result.failure(
        IllegalArgumentException("Para anúncio no vídeo (YouTube), informe uma URL de vídeo (MP4/M3U8) ou imagem.")
      )
    }

    val idLimpo = bruto.id.trim()
      .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
      .ifEmpty { "ad_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
      .take(64)

    val ehBreakPlayer = tipo == AnuncioSistema.TIPO_PLAYER_VIDEO
    val intervaloAleatorioFinal = if (ehBreakPlayer) true else bruto.intervaloAleatorio
    val intervaloSegundosLimpo = if (intervaloAleatorioFinal && bruto.intervaloSegundos <= 0L) {
      900L
    } else {
      bruto.intervaloSegundos.coerceIn(0L, MAX_INTERVALO_SEGUNDOS)
    }

    return Result.success(
      AnuncioSistema(
        id = idLimpo,
        ativo = bruto.ativo,
        tipo = tipo,
        titulo = titulo.take(80),
        mensagem = mensagem.take(400),
        imagemUrl = imagem.take(500),
        videoUrl = video.take(500),
        botaoTexto = botao.take(40),
        linkUrl = link.take(500),
        destino = destino,
        intervaloSegundos = intervaloSegundosLimpo,
        intervaloAleatorio = intervaloAleatorioFinal,
        pularAposSegundos = bruto.pularAposSegundos.coerceIn(0L, MAX_PULAR_APOS_SEGUNDOS),
        criadoEmMs = bruto.criadoEmMs.takeIf { it > 0L } ?: System.currentTimeMillis()
      )
    )
  }

  /**
   * Converte o anuncio para mapa Firestore mantendo estrita paridade com `isValidAnuncioEntry` em `firestore.rules`
   * (campos opcionais vazios sao omitidos do mapa para nao falharem nas regex/min-length das regras).
   */
  internal fun anuncioParaFirestoreMap(ad: AnuncioSistema): Map<String, Any> = buildMap {
    put("id", ad.id.take(64))
    put("ativo", ad.ativo)
    put("tipo", ad.tipo)
    put("titulo", ad.titulo.take(80))
    put("mensagem", ad.mensagem.take(400))
    put("destino", ad.destino)
    if (ad.imagemUrl.isNotBlank()) put("imagemUrl", ad.imagemUrl.trim().take(500))
    if (ad.videoUrl.isNotBlank()) put("videoUrl", ad.videoUrl.trim().take(500))
    if (ad.botaoTexto.isNotBlank()) put("botaoTexto", ad.botaoTexto.trim().take(40))
    if (ad.linkUrl.isNotBlank()) put("linkUrl", ad.linkUrl.trim().take(500))
    val intervaloLimpo = if (ad.intervaloAleatorio && ad.intervaloSegundos <= 0L) {
      900L
    } else {
      ad.intervaloSegundos.coerceIn(0L, MAX_INTERVALO_SEGUNDOS)
    }
    put("intervaloSegundos", intervaloLimpo)
    if (ad.intervaloAleatorio) put("intervaloAleatorio", true)
    put("pularAposSegundos", ad.pularAposSegundos.coerceIn(0L, MAX_PULAR_APOS_SEGUNDOS))
    if (ad.criadoEmMs >= 0L) put("criadoEmMs", ad.criadoEmMs)
  }

  private fun timestampMs(doc: DocumentSnapshot, field: String): Long {
    val ts = doc.getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return 0L
    return ts.seconds * 1000L + ts.nanoseconds / 1_000_000L
  }

  private fun usuarioDeSnapshot(doc: DocumentSnapshot): UsuarioPainel {
    val uid = doc.getString("uid")?.ifBlank { doc.id } ?: doc.id
    val displayName = doc.getString("displayName")?.trim().orEmpty()
    val email = doc.getString("email")?.trim().orEmpty()
    val online = doc.getBoolean("online") ?: false
    val lastSeenMs = (doc.get("lastSeenMs") as? Number)?.toLong() ?: 0L
    val dispositivo = doc.getString("dispositivo")?.trim().orEmpty()
    val modelo = doc.getString("modelo")?.trim().orEmpty()
    val versaoApp = doc.getString("versaoApp")?.trim().orEmpty()
    val telaAtual = doc.getString("telaAtual")?.trim().orEmpty()
    val ativado = doc.getBoolean("ativado") ?: false
    val limitePerfis = (doc.get("limitePerfis") as? Number)?.toInt()?.coerceIn(0, 20) ?: 0
    val incluiInfantil = doc.getBoolean("incluiInfantil") ?: false
    val assinaturaAteMs = (doc.get("assinaturaAteMs") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
    val vencimentoManual = doc.getBoolean("vencimentoManual") ?: false
    val aparelhoHash = doc.getString("aparelhoHash")?.trim().orEmpty()
    return UsuarioPainel(
      uid = uid,
      displayName = displayName,
      email = email,
      online = online,
      lastSeenMs = lastSeenMs,
      dispositivo = dispositivo,
      modelo = modelo,
      versaoApp = versaoApp,
      telaAtual = telaAtual,
      ativado = ativado,
      limitePerfis = limitePerfis,
      incluiInfantil = incluiInfantil,
      assinaturaAteMs = assinaturaAteMs,
      vencimentoManual = vencimentoManual,
      aparelhoHash = aparelhoHash,
      createdAtMs = timestampMs(doc, "createdAt"),
      updatedAtMs = timestampMs(doc, "updatedAt")
    )
  }

  @Suppress("UNCHECKED_CAST")
  private fun anunciosDeSnapshot(doc: DocumentSnapshot?): List<AnuncioSistema> {
    if (doc == null || !doc.exists()) return emptyList()
    val raw = doc.get("anuncios") as? List<*> ?: return emptyList()
    return raw.mapNotNull { item ->
      val m = item as? Map<*, *> ?: return@mapNotNull null
      val id = (m["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
      val titulo = (m["titulo"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
      val mensagem = (m["mensagem"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
      val ativo = (m["ativo"] as? Boolean) ?: true
      val tipo = (m["tipo"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: AnuncioSistema.TIPO_BANNER
      val destino = (m["destino"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: AnuncioSistema.DESTINO_TODOS
      val imagemUrl = (m["imagemUrl"] as? String)?.trim().orEmpty()
      val videoUrl = (m["videoUrl"] as? String)?.trim().orEmpty()
      val botaoTexto = (m["botaoTexto"] as? String)?.trim().orEmpty()
      val linkUrl = (m["linkUrl"] as? String)?.trim().orEmpty()
      val intervaloSegundos = ((m["intervaloSegundos"] as? Number)?.toLong() ?: 0L)
        .coerceIn(0L, MAX_INTERVALO_SEGUNDOS)
      val intervaloAleatorio = (m["intervaloAleatorio"] as? Boolean) ?: false
      val pularAposSegundos = ((m["pularAposSegundos"] as? Number)?.toLong() ?: 5L)
        .coerceIn(0L, MAX_PULAR_APOS_SEGUNDOS)
      val criadoEmMs = (m["criadoEmMs"] as? Number)?.toLong() ?: 0L
      AnuncioSistema(
        id = id,
        ativo = ativo,
        tipo = tipo,
        titulo = titulo,
        mensagem = mensagem,
        imagemUrl = imagemUrl,
        videoUrl = videoUrl,
        botaoTexto = botaoTexto,
        linkUrl = linkUrl,
        destino = destino,
        intervaloSegundos = intervaloSegundos,
        intervaloAleatorio = intervaloAleatorio,
        pularAposSegundos = pularAposSegundos,
        criadoEmMs = criadoEmMs
      )
    }
  }

  private fun sistemaDeSnapshot(doc: DocumentSnapshot?): SistemaConfig {
    if (doc == null || !doc.exists()) return SistemaConfig()
    return SistemaConfig(
      manutencaoAtiva = doc.getBoolean("manutencaoAtiva") ?: false,
      manutencaoMensagem = doc.getString("manutencaoMensagem")?.trim().orEmpty(),
      tvAoVivoAtiva = doc.getBoolean("tvAoVivoAtiva") ?: true,
      cobrancaAtiva = doc.getBoolean("cobrancaAtiva") ?: false,
      cobrancaAtivadaEmMs = (doc.get("cobrancaAtivadaEmMs") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
      diasGratisAposAtivacao = ((doc.get("diasGratisAposAtivacao") as? Number)?.toInt() ?: 30).coerceIn(1, 365),
      precoPerfilCentavos = ((doc.get("precoPerfilCentavos") as? Number)?.toInt() ?: 1000).coerceIn(0, 1_000_000),
      precoRenovacaoCentavos = ((doc.get("precoRenovacaoCentavos") as? Number)?.toInt() ?: 1500).coerceIn(0, 1_000_000),
      chavePixManual = doc.getString("chavePixManual")?.trim().orEmpty(),
      pixApiUrl = if (doc.contains("pixApiUrl")) {
        doc.getString("pixApiUrl")?.trim().orEmpty()
      } else {
        PIX_API_URL_PADRAO
      },
      atualizadoEmMs = timestampMs(doc, "updatedAt")
    )
  }

  /**
   * Observa a colecao `/users` em tempo real. Disponivel exclusivamente para `kellyzauso@gmail.com`.
   */
  fun observarUsuariosAdmin(ctx: Context): Flow<List<UsuarioPainel>> = flow {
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
          firestoreDb(appCtx).collection(COLECAO_USERS)
            .addSnapshotListener { snap, error ->
              if (error != null) {
                runCatching { handleFirestoreError(error, OperationType.LIST, COLECAO_USERS) }
                erroCanal.trySend(Unit)
                close()
                return@addSnapshotListener
              }
              val lista = snap?.documents.orEmpty()
                .map { usuarioDeSnapshot(it) }
                .sortedWith(
                  compareByDescending<UsuarioPainel> { it.estaOnlineAgora() }
                    .thenByDescending { it.lastSeenMs.coerceAtLeast(it.updatedAtMs) }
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

  /**
   * Observa anuncios publicados pelo administrador em `/app_config/sistema_anuncio`.
   */
  fun observarAnuncios(ctx: Context): Flow<List<AnuncioSistema>> = flow {
    if (!Conta.entrou) {
      emit(emptyList())
      return@flow
    }
    val appCtx = ctx.applicationContext
    var tentativa = 0
    while (currentCoroutineContext().isActive && Conta.entrou) {
      val erroCanal = Channel<Unit>(capacity = 1)
      val fluxo = callbackFlow {
        val reg = runCatching {
          firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_ANUNCIOS)
            .addSnapshotListener { snap, error ->
              if (error != null) {
                runCatching { handleFirestoreError(error, OperationType.GET, PATH_ANUNCIOS) }
                erroCanal.trySend(Unit)
                close()
                return@addSnapshotListener
              }
              trySend(anunciosDeSnapshot(snap))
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
   * Observa chaves globais do sistema (`/app_config/sistema_config`).
   */
  fun observarSistemaConfig(ctx: Context): Flow<SistemaConfig> = flow {
    if (!Conta.entrou) {
      emit(SistemaConfig())
      return@flow
    }
    val appCtx = ctx.applicationContext
    var tentativa = 0
    while (currentCoroutineContext().isActive && Conta.entrou) {
      val erroCanal = Channel<Unit>(capacity = 1)
      val fluxo = callbackFlow {
        val reg = runCatching {
          firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_SISTEMA)
            .addSnapshotListener { snap, error ->
              if (error != null) {
                runCatching { handleFirestoreError(error, OperationType.GET, PATH_SISTEMA) }
                erroCanal.trySend(Unit)
                close()
                return@addSnapshotListener
              }
              trySend(sistemaDeSnapshot(snap))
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

  suspend fun salvarAnunciosAdmin(
    ctx: Context,
    anuncios: List<AnuncioSistema>
  ): Result<List<AnuncioSistema>> {
    val uid = Conta.usuarioId
    if (uid.isNullOrBlank() || !Conta.ehAdmin) {
      return Result.failure(
        IllegalStateException("Apenas a conta administradora (${Conta.EMAIL_ADMIN}) pode gerenciar anúncios.")
      )
    }

    val sanitizados = ArrayList<AnuncioSistema>(anuncios.size.coerceAtMost(MAX_ANUNCIOS))
    for (item in anuncios.take(MAX_ANUNCIOS)) {
      val res = validarESanitizarAnuncio(item)
      if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
      sanitizados.add(res.getOrThrow())
    }

    val listaMaps = sanitizados.map { anuncioParaFirestoreMap(it) }
    val appCtx = ctx.applicationContext
    val docRef = firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_ANUNCIOS)
    var operacao = OperationType.WRITE

    return try {
      val existente = try {
        operacao = OperationType.GET
        docRef.get().await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, PATH_ANUNCIOS)
      }

      if (!existente.exists()) {
        operacao = OperationType.CREATE
        val payload = mapOf(
          "anuncios" to listaMaps,
          "atualizadoPorUid" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
      } else {
        operacao = OperationType.UPDATE
        val updates = mapOf(
          "anuncios" to listaMaps,
          "atualizadoPorUid" to uid,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.update(updates).await()
      }
      Result.success(sanitizados)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, operacao, PATH_ANUNCIOS) }
      Result.failure(
        IllegalStateException("Não foi possível salvar os anúncios no Firestore. Tente novamente.")
      )
    }
  }

  suspend fun salvarSistemaConfigAdmin(
    ctx: Context,
    config: SistemaConfig
  ): Result<SistemaConfig> {
    val uid = Conta.usuarioId
    if (uid.isNullOrBlank() || !Conta.ehAdmin) {
      return Result.failure(
        IllegalStateException("Apenas a conta administradora (${Conta.EMAIL_ADMIN}) pode alterar configurações do sistema.")
      )
    }

    val mensagemLimpa = config.manutencaoMensagem.trim().take(400)
    val chavePixLimpa = config.chavePixManual.trim().take(200)
    val pixUrlLimpa = config.pixApiUrl.trim().take(500)
    if (pixUrlLimpa.isNotEmpty() && !urlHttpValida(pixUrlLimpa)) {
      return Result.failure(
        IllegalArgumentException("A URL da API Pix deve começar com https:// ou http://.")
      )
    }
    val diasGratisLimpo = config.diasGratisAposAtivacao.coerceIn(1, 365)
    val precoPerfilLimpo = config.precoPerfilCentavos.coerceIn(0, 1_000_000)
    val precoRenovacaoLimpo = config.precoRenovacaoCentavos.coerceIn(0, 1_000_000)
    val ativadaEmFinal = if (config.cobrancaAtiva) {
      config.cobrancaAtivadaEmMs.takeIf { it > 0L } ?: System.currentTimeMillis()
    } else {
      0L
    }

    val appCtx = ctx.applicationContext
    val docRef = firestoreDb(appCtx).collection(COLECAO_CONFIG).document(DOC_SISTEMA)
    var operacao = OperationType.WRITE

    return try {
      val existente = try {
        operacao = OperationType.GET
        docRef.get().await()
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, PATH_SISTEMA)
      }

      if (!existente.exists()) {
        operacao = OperationType.CREATE
        val payload = mapOf(
          "manutencaoAtiva" to config.manutencaoAtiva,
          "manutencaoMensagem" to mensagemLimpa,
          "tvAoVivoAtiva" to config.tvAoVivoAtiva,
          "cobrancaAtiva" to config.cobrancaAtiva,
          "cobrancaAtivadaEmMs" to ativadaEmFinal,
          "diasGratisAposAtivacao" to diasGratisLimpo,
          "precoPerfilCentavos" to precoPerfilLimpo,
          "precoRenovacaoCentavos" to precoRenovacaoLimpo,
          "chavePixManual" to chavePixLimpa,
          "pixApiUrl" to pixUrlLimpa,
          "atualizadoPorUid" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
      } else {
        operacao = OperationType.UPDATE
        val updates = mapOf(
          "manutencaoAtiva" to config.manutencaoAtiva,
          "manutencaoMensagem" to mensagemLimpa,
          "tvAoVivoAtiva" to config.tvAoVivoAtiva,
          "cobrancaAtiva" to config.cobrancaAtiva,
          "cobrancaAtivadaEmMs" to ativadaEmFinal,
          "diasGratisAposAtivacao" to diasGratisLimpo,
          "precoPerfilCentavos" to precoPerfilLimpo,
          "precoRenovacaoCentavos" to precoRenovacaoLimpo,
          "chavePixManual" to chavePixLimpa,
          "pixApiUrl" to pixUrlLimpa,
          "atualizadoPorUid" to uid,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.update(updates).await()
      }

      Result.success(
        config.copy(
          manutencaoMensagem = mensagemLimpa,
          cobrancaAtivadaEmMs = ativadaEmFinal,
          diasGratisAposAtivacao = diasGratisLimpo,
          precoPerfilCentavos = precoPerfilLimpo,
          precoRenovacaoCentavos = precoRenovacaoLimpo,
          chavePixManual = chavePixLimpa,
          pixApiUrl = pixUrlLimpa,
          atualizadoEmMs = System.currentTimeMillis()
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      runCatching { handleFirestoreError(e, operacao, PATH_SISTEMA) }
      Result.failure(
        IllegalStateException("Não foi possível atualizar as configurações do sistema.")
      )
    }
  }

  /**
   * Abre link seguro de anuncio (`https://` / `http://`) no navegador externo.
   */
  fun abrirLinkAnuncio(ctx: Context, url: String): Boolean {
    val limpo = url.trim()
    if (!urlHttpValida(limpo)) return false
    val uri = Uri.parse(limpo)
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
      addCategory(Intent.CATEGORY_BROWSABLE)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
      ctx.startActivity(intent)
      true
    }.getOrDefault(false)
  }
}
