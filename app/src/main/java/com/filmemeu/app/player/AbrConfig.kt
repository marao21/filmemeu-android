package com.filmemeu.app.player

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter

/**
 * Configuracao centralizada de ABR (Adaptive Bitrate Streaming) para o ExoPlayer.
 *
 * Como funciona sem pausar o video:
 * - Para streams HLS (.m3u8 master playlist), o [DefaultTrackSelector] com
 *   [AdaptiveTrackSelection.Factory] consulta o [DefaultBandwidthMeter] a cada segmento
 *   e alterna automaticamente entre as variantes (ex.: 1080p, 720p, 480p, 360p)
 *   sem recarregar a URL nem interromper o buffer ja carregado.
 * - Para streams unicos (.mp4), o player mantém o controle de buffer e exibe a resolucao real.
 *
 * Onde ajustar:
 * - Resolucao minima/maxima: [MIN_LARGURA]/[MIN_ALTURA] e [MAX_LARGURA_PADRAO]/[MAX_ALTURA_PADRAO].
 * - Buffer: [MIN_BUFFER_MS], [MAX_BUFFER_MS_PADRAO], [BUFFER_INICIO_MS] e [BUFFER_REBUFFER_MS].
 * - Agressividade da troca ABR: [TEMPO_SUBIR_QUALIDADE_MS], [TEMPO_DESCER_QUALIDADE_MS] e [FRACAO_BANDA].
 */
@OptIn(UnstableApi::class)
object AbrConfig {

  const val ID_AUTO = "auto"

  // Limites de resolucao para selecao adaptativa automatica (ABR)
  const val MIN_LARGURA = 640
  const val MIN_ALTURA = 360 // Piso 360p na selecao automatica
  const val MAX_LARGURA_PADRAO = 1920
  const val MAX_ALTURA_PADRAO = 1080 // Teto 1080p em dispositivos padrao
  const val MAX_LARGURA_POUCA_RAM = 1280
  const val MAX_ALTURA_POUCA_RAM = 720 // Teto 720p em TV Box / celulares com pouca RAM

  // Tempos de buffer (em milissegundos)
  const val MIN_BUFFER_MS = 15_000 // Mantem pelo menos 15s na frente
  const val MAX_BUFFER_MS_PADRAO = 45_000 // Teto de 45s pre-carregados
  const val MAX_BUFFER_MS_POUCA_RAM = 28_000
  const val BUFFER_INICIO_MS = 850 // Comeca a reproduzir muito mais rapido (~0.85s)
  const val BUFFER_REBUFFER_MS = 2_200 // Retoma apos rebuffer com 2.2s estaveis
  const val BACK_BUFFER_MS = 4_000 // Mantem 4s atras para retrocesso rapido
  const val TARGET_BUFFER_BYTES_PADRAO = 20 * 1024 * 1024
  const val TARGET_BUFFER_BYTES_POUCA_RAM = 14 * 1024 * 1024

  // Parametros de adaptacao do bitrate (ABR)
  const val TEMPO_SUBIR_QUALIDADE_MS = 12_000 // Sobe qualidade apos 12s de banda folgada
  const val TEMPO_DESCER_QUALIDADE_MS = 1_600 // Cai rapido (1.6s) se a rede oscilar para nao travar
  const val MIN_RETER_AO_DESCARTAR_MS = 12_000
  const val FRACAO_BANDA = 0.65f // Usa ate 65% da banda medida para manter folga e evitar engasgos
  const val BITRATE_INICIAL_BPS = 1_800_000L // Estimativa inicial leve para abrir o primeiro segmento depressa

  fun ehDispositivoPoucaRam(ctx: Context): Boolean {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return am?.isLowRamDevice == true
  }

  fun maxLargura(poucaRam: Boolean): Int =
    if (poucaRam) MAX_LARGURA_POUCA_RAM else MAX_LARGURA_PADRAO

  fun maxAltura(poucaRam: Boolean): Int =
    if (poucaRam) MAX_ALTURA_POUCA_RAM else MAX_ALTURA_PADRAO

  fun criarMedidorBanda(ctx: Context): DefaultBandwidthMeter =
    DefaultBandwidthMeter.Builder(ctx)
      .setInitialBitrateEstimate(BITRATE_INICIAL_BPS)
      .setResetOnNetworkTypeChange(true)
      .build()

  fun criarSeletorFaixas(
    ctx: Context,
    poucaRam: Boolean,
    legendaAtiva: Boolean
  ): DefaultTrackSelector {
    val fabricaAdaptativa = AdaptiveTrackSelection.Factory(
      /* minDurationForQualityIncreaseMs = */ TEMPO_SUBIR_QUALIDADE_MS,
      /* maxDurationForQualityDecreaseMs = */ TEMPO_DESCER_QUALIDADE_MS,
      /* minDurationToRetainAfterDiscardMs = */ MIN_RETER_AO_DESCARTAR_MS,
      /* bandwidthFraction = */ FRACAO_BANDA
    )
    return DefaultTrackSelector(ctx, fabricaAdaptativa).apply {
      parameters = buildUponParameters()
        .setViewportSizeToPhysicalDisplaySize(ctx, true)
        .setMinVideoSize(MIN_LARGURA, MIN_ALTURA)
        .setMaxVideoSize(maxLargura(poucaRam), maxAltura(poucaRam))
        .setExceedVideoConstraintsIfNecessary(true)
        .setExceedRendererCapabilitiesIfNecessary(true)
        .setAllowVideoMixedMimeTypeAdaptiveness(true)
        .setAllowVideoNonSeamlessAdaptiveness(true)
        .setAllowAudioMixedMimeTypeAdaptiveness(true)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !legendaAtiva)
        .build()
    }
  }

  fun criarControleBuffer(poucaRam: Boolean): DefaultLoadControl =
    DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ MIN_BUFFER_MS,
        /* maxBufferMs = */ if (poucaRam) MAX_BUFFER_MS_POUCA_RAM else MAX_BUFFER_MS_PADRAO,
        /* bufferForPlaybackMs = */ BUFFER_INICIO_MS,
        /* bufferForPlaybackAfterRebufferMs = */ BUFFER_REBUFFER_MS
      )
      .setTargetBufferBytes(
        if (poucaRam) TARGET_BUFFER_BYTES_POUCA_RAM else TARGET_BUFFER_BYTES_PADRAO
      )
      .setPrioritizeTimeOverSizeThresholds(false)
      .setBackBuffer(BACK_BUFFER_MS, true)
      .build()

  /**
   * Lista as qualidades disponiveis no manifesto atual (.m3u8), sempre com "Auto" na frente.
   * Agrupa por altura (1080p, 720p, 480p, 360p...) escolhendo o maior bitrate suportado de cada degrau.
   */
  fun extrairQualidadesVideo(tracks: Tracks): List<OpcaoQualidadeVideo> {
    val melhoresPorAltura = LinkedHashMap<Int, OpcaoQualidadeVideo>()
    for (grupo in tracks.groups) {
      if (grupo.type != C.TRACK_TYPE_VIDEO || grupo.length <= 0) continue
      for (i in 0 until grupo.length) {
        if (!grupo.isTrackSupported(i)) continue
        val fmt = grupo.getTrackFormat(i)
        val altura = fmt.height
        if (altura <= 0) continue
        val largura = fmt.width.takeIf { it > 0 } ?: 0
        val bitrate = fmt.bitrate.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0
        val existente = melhoresPorAltura[altura]
        if (existente == null || bitrate > existente.bitrate) {
          melhoresPorAltura[altura] = OpcaoQualidadeVideo(
            id = "h_$altura",
            rotulo = "${altura}p",
            altura = altura,
            largura = largura,
            bitrate = bitrate,
            grupo = grupo.mediaTrackGroup,
            indiceFaixa = i
          )
        }
      }
    }
    val ordenadas = melhoresPorAltura.values.sortedByDescending { it.altura }
    val auto = OpcaoQualidadeVideo(
      id = ID_AUTO,
      rotulo = "Auto",
      altura = 0,
      largura = 0,
      bitrate = 0,
      grupo = null,
      indiceFaixa = -1
    )
    return if (ordenadas.size > 1) listOf(auto) + ordenadas else listOf(auto)
  }

  /**
   * Retorna a resolucao real em exibicao no momento (ex.: "1080p", "720p", "480p"),
   * combinando a faixa selecionada em [tracks] e o [videoSize] atual do player.
   */
  fun resolucaoAtivaAtual(tracks: Tracks, videoSize: VideoSize): String {
    if (videoSize.height > 0) return "${videoSize.height}p"
    for (grupo in tracks.groups) {
      if (grupo.type != C.TRACK_TYPE_VIDEO) continue
      for (i in 0 until grupo.length) {
        if (grupo.isTrackSelected(i)) {
          val h = grupo.getTrackFormat(i).height
          if (h > 0) return "${h}p"
        }
      }
    }
    return ""
  }

  /**
   * Aplica qualidade "Auto" (ABR adaptativo) ou trava em uma variante do manifesto
   * via TrackSelectionParameters, sem reiniciar o stream nem causar engasgos.
   */
  fun aplicarQualidadeVideo(
    seletor: DefaultTrackSelector,
    opcao: OpcaoQualidadeVideo?,
    poucaRam: Boolean,
    tetoAlturaAuto: Int? = null
  ) {
    val alturaMaxPermitida = if (tetoAlturaAuto != null && tetoAlturaAuto > 0) {
      minOf(maxAltura(poucaRam), tetoAlturaAuto)
    } else {
      maxAltura(poucaRam)
    }
    val larguraMaxPermitida = when {
      alturaMaxPermitida <= 360 -> 640
      alturaMaxPermitida <= 480 -> 854
      alturaMaxPermitida <= 720 -> 1280
      else -> maxLargura(poucaRam)
    }
    val builder = seletor.buildUponParameters()
      .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
      .setMinVideoSize(
        minOf(MIN_LARGURA, larguraMaxPermitida),
        minOf(MIN_ALTURA, alturaMaxPermitida)
      )
      .setMaxVideoSize(larguraMaxPermitida, alturaMaxPermitida)
      .setExceedVideoConstraintsIfNecessary(true)

    if (opcao != null && opcao.id != ID_AUTO && opcao.grupo != null && opcao.indiceFaixa >= 0) {
      builder.setOverrideForType(TrackSelectionOverride(opcao.grupo, opcao.indiceFaixa))
    }
    seletor.parameters = builder.build()
  }

  /**
   * Seleciona automaticamente o proximo degrau de qualidade abaixo do atual
   * (ex.: 1080p -> 720p -> 480p -> 360p) quando ha multiplas resolucoes no stream.
   */
  fun proximoDegrauQualidadeInferior(
    qualidadesDisponiveis: List<OpcaoQualidadeVideo>,
    qualidadeSelecionadaId: String,
    qualidadeAtualTexto: String,
    tetoAlturaAuto: Int?
  ): DegrauQualidade? {
    val degraus = qualidadesDisponiveis
      .filter { it.id != ID_AUTO && it.altura > 0 }
      .sortedByDescending { it.altura }
    if (degraus.size < 2) return null

    val alturaSelecionada = qualidadesDisponiveis
      .firstOrNull { it.id == qualidadeSelecionadaId && it.altura > 0 }
      ?.altura
    val alturaDetectadaTexto = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
      .find(qualidadeAtualTexto)
      ?.groupValues?.getOrNull(1)
      ?.toIntOrNull()
    val alturaReferencia = listOfNotNull(
      alturaSelecionada,
      alturaDetectadaTexto,
      tetoAlturaAuto
    ).minOrNull() ?: degraus.first().altura

    val proximo = degraus.firstOrNull { it.altura < alturaReferencia }
      ?: (if (qualidadeSelecionadaId == ID_AUTO && tetoAlturaAuto == null) degraus.getOrNull(1) else null)
      ?: return null

    return DegrauQualidade(
      opcao = proximo,
      altura = proximo.altura,
      rotulo = proximo.rotulo
    )
  }

  /**
   * Politica automatica de recuperacao quando o video comeca a travar:
   * 1) Primeiro tenta mudar para outro servidor/espelho disponivel;
   * 2) Se continuar travando apos a troca (ou se nao houver outro servidor), reduz a qualidade;
   * 3) Se ja estiver na menor qualidade, tenta outros espelhos restantes ou renova as fontes.
   */
  fun decidirAcaoTravamento(
    aoVivo: Boolean,
    temOutroServidorDisponivel: Boolean,
    trocasServidorAutomaticas: Int,
    temQualidadeInferior: Boolean,
    jaTentouErroFatal: Boolean = false
  ): AcaoTravamento {
    if (jaTentouErroFatal || aoVivo) {
      return when {
        temOutroServidorDisponivel -> AcaoTravamento.TROCAR_SERVIDOR
        temQualidadeInferior -> AcaoTravamento.REDUZIR_QUALIDADE
        else -> AcaoTravamento.TENTAR_RENOVAR
      }
    }
    return when {
      trocasServidorAutomaticas == 0 && temOutroServidorDisponivel -> AcaoTravamento.TROCAR_SERVIDOR
      temQualidadeInferior -> AcaoTravamento.REDUZIR_QUALIDADE
      temOutroServidorDisponivel -> AcaoTravamento.TROCAR_SERVIDOR
      else -> AcaoTravamento.TENTAR_RENOVAR
    }
  }
}

enum class AcaoTravamento {
  TROCAR_SERVIDOR,
  REDUZIR_QUALIDADE,
  TENTAR_RENOVAR
}

data class DegrauQualidade(
  val opcao: OpcaoQualidadeVideo,
  val altura: Int,
  val rotulo: String
)

data class OpcaoQualidadeVideo(
  val id: String,
  val rotulo: String,
  val altura: Int,
  val largura: Int,
  val bitrate: Int,
  val grupo: TrackGroup?,
  val indiceFaixa: Int
)
