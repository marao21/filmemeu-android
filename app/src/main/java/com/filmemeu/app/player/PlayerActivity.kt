package com.filmemeu.app.player

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.filmemeu.app.data.ClassificacaoIndicativa
import com.filmemeu.app.data.Fontes
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Marca
import com.filmemeu.app.data.Progresso
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.filmemeu.app.net.Http
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.LogoDoTitulo
import com.filmemeu.app.ui.Rodinha
import com.filmemeu.app.ui.Vao
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Player fullscreen do MovFlix, alinhado visualmente ao player da versao web:
 * - Tela cheia imersiva com barra inferior minimalista (titulo, play/pause,
 *   tempo 00:01 / 1:40:15, resolucao discreta e trilho com bolinha branca arrastavel/focavel).
 * - Funciona com toque no celular/tablet e com controle remoto em TV Box/Stick.
 */
class PlayerActivity : ComponentActivity() {

  companion object {
    private const val URL = "url"
    private const val REFERER = "referer"
    private const val TITULO = "titulo"
    private const val CARTAZ = "cartaz"
    private const val FUNDO = "fundo"
    private const val TIPO = "tipo"
    private const val ID = "id"
    private const val TEMPORADA = "temporada"
    private const val EPISODIO = "episodio"
    private const val POSICAO = "posicao"
    private const val INICIAR_DO_INICIO = "iniciar_do_inicio"

    fun abrir(
      ctx: Context,
      url: String?,
      referer: String?,
      titulo: String,
      cartaz: String?,
      tipo: Tipo,
      id: Int,
      temporada: Int,
      episodio: Int,
      posicao: Long,
      fundo: String? = null,
      iniciarDoInicio: Boolean = false
    ) {
      val i = Intent(ctx, PlayerActivity::class.java)
      if (!url.isNullOrBlank()) i.putExtra(URL, url)
      i.putExtra(REFERER, referer)
      i.putExtra(TITULO, titulo)
      i.putExtra(CARTAZ, cartaz)
      if (!fundo.isNullOrBlank()) i.putExtra(FUNDO, fundo)
      i.putExtra(TIPO, tipo.chave)
      i.putExtra(ID, id)
      i.putExtra(TEMPORADA, temporada)
      i.putExtra(EPISODIO, episodio)
      i.putExtra(POSICAO, posicao)
      i.putExtra(INICIAR_DO_INICIO, iniciarDoInicio)
      ctx.startActivity(i)
    }
  }

  override fun onCreate(estado: Bundle?) {
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )
    super.onCreate(estado)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    ativarTelaCheiaImersiva()

    val url = intent.getStringExtra(URL)
    val referer = intent.getStringExtra(REFERER)
    val titulo = intent.getStringExtra(TITULO) ?: ""
    val cartaz = intent.getStringExtra(CARTAZ)
    val fundo = intent.getStringExtra(FUNDO)
    val tipo = Tipo.de(intent.getStringExtra(TIPO))
    val id = intent.getIntExtra(ID, 0)
    val temporada = intent.getIntExtra(TEMPORADA, 1)
    val episodio = intent.getIntExtra(EPISODIO, 1)
    val posicao = intent.getLongExtra(POSICAO, 0L)
    val iniciarDoInicio = intent.getBooleanExtra(INICIAR_DO_INICIO, false)

    if (url.isNullOrBlank() && id <= 0) {
      finish()
      return
    }

    setContent {
      Palco(
        url = url,
        referer = referer,
        titulo = titulo,
        cartaz = cartaz,
        fundo = fundo,
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        posicao = posicao,
        iniciarDoInicio = iniciarDoInicio
      ) { finish() }
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) ativarTelaCheiaImersiva()
  }

  /**
   * Inicia direto em tela cheia sem acionar o popup "Viewing full screen / Got it"
   * do Android (que aparece quando BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE oculta
   * todas as barras de uma vez).
   */
  private fun ativarTelaCheiaImersiva() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode =
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isNavigationBarContrastEnforced = false
    }
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
    controller.hide(WindowInsetsCompat.Type.statusBars())
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun Palco(
  url: String?,
  referer: String?,
  titulo: String,
  cartaz: String?,
  fundo: String?,
  tipo: Tipo,
  id: Int,
  temporada: Int,
  episodio: Int,
  posicao: Long,
  iniciarDoInicio: Boolean,
  aoSair: () -> Unit
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var urlAtual by remember { mutableStateOf(url ?: "") }
  var refererAtual by remember { mutableStateOf(referer) }
  var tentativa by remember { mutableStateOf(0) }
  var tentouRenovar by remember { mutableStateOf(false) }
  var jaSaiuPorFalha by remember { mutableStateOf(false) }
  val refererRef = remember { AtomicReference(referer) }

  // Estado protegido do ponto de retomada para impedir que o polling zere a posicao durante o carregamento.
  var alvoRetomada by remember { mutableStateOf(if (iniciarDoInicio) 0L else posicao.coerceAtLeast(0L)) }
  var seekInicialPendente by remember { mutableStateOf(!iniciarDoInicio && posicao > 0L) }
  var jaComecouReproduzir by remember { mutableStateOf(false) }

  var tocando by remember { mutableStateOf(true) }
  var onde by remember { mutableStateOf(if (iniciarDoInicio) 0L else posicao.coerceAtLeast(0L)) }
  var quanto by remember { mutableStateOf(0L) }
  var guardado by remember { mutableStateOf(0L) }
  var qualidade by remember { mutableStateOf("") }
  var avisoPulo by remember { mutableStateOf<String?>(null) }

  var classificacao by remember { mutableStateOf<ClassificacaoIndicativa?>(null) }
  var logoTituloUrl by remember { mutableStateOf<String?>(null) }
  var nomeEpisodio by remember { mutableStateOf<String?>(null) }
  var totalEpisodios by remember { mutableStateOf(0) }
  var mostrarClassificacao by remember { mutableStateOf(false) }
  var jaExibiuClassificacao by remember { mutableStateOf(false) }

  var procurandoProximo by remember { mutableStateOf(false) }
  val escopo = rememberCoroutineScope()
  var carregando by remember { mutableStateOf(true) }
  var falha by remember { mutableStateOf<String?>(null) }
  var quieto by remember { mutableStateOf(true) }
  var abertura by remember { mutableStateOf(true) }
  var videoPronto by remember { mutableStateOf(false) }
  var ultimoToque by remember { mutableStateOf(0L) }

  var errosSeguidos by remember { mutableStateOf(0) }
  var pertoDeAcabarEstado by remember { mutableStateOf(false) }

  val player = remember {
    val fabricaHttp = OkHttpDataSource.Factory(Http.clienteVideo) {
      Http.cabecalhosVideo(refererRef.get())
    }
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
    val poucaRam = am?.isLowRamDevice == true
    val controleCarga = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ 15_000,
        /* maxBufferMs = */ if (poucaRam) 40_000 else 65_000,
        /* bufferForPlaybackMs = */ 1_200,
        /* bufferForPlaybackAfterRebufferMs = */ 2_500
      )
      .setTargetBufferBytes(if (poucaRam) 14 * 1024 * 1024 else 28 * 1024 * 1024)
      .setPrioritizeTimeOverSizeThresholds(true)
      .setBackBuffer(8_000, true)
      .build()

    // Adapta resolucao em 3.5s quando a rede oscilar e limita teto na TV Box para nao engasgar o decodificador.
    val fabricaAdaptativa = AdaptiveTrackSelection.Factory(
      /* minDurationForQualityIncreaseMs = */ 15_000,
      /* maxDurationForQualityDecreaseMs = */ 3_500,
      /* minDurationToRetainAfterDiscardMs = */ 15_000,
      /* bandwidthFraction = */ 0.65f
    )
    val seletorFaixas = DefaultTrackSelector(ctx, fabricaAdaptativa).apply {
      parameters = buildUponParameters()
        .setViewportSizeToPhysicalDisplaySize(ctx, true)
        .setMaxVideoSize(if (poucaRam) 1280 else 1920, if (poucaRam) 720 else 1080)
        .build()
    }

    val renderers = object : DefaultRenderersFactory(ctx) {
      override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
      ): AudioSink? {
        val base = super.buildAudioSink(
          context,
          enableFloatOutput,
          enableAudioTrackPlaybackParams
        ) ?: return null
        return TolerantAudioSink(base)
      }
    }.setEnableDecoderFallback(true)

    val audioAttrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    ExoPlayer.Builder(ctx, renderers)
      .setTrackSelector(seletorFaixas)
      .setMediaSourceFactory(
        DefaultMediaSourceFactory(fabricaHttp)
          .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))
      )
      .setLoadControl(controleCarga)
      .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
      .setHandleAudioBecomingNoisy(true)
      .build()
  }

  fun prepararNoPlayer(endereco: String, ehHls: Boolean, posInicial: Long) {
    val b = MediaItem.Builder().setUri(endereco)
    if (ehHls) b.setMimeType(MimeTypes.APPLICATION_M3U8)
    val posSegura = posInicial.coerceAtLeast(0L)
    alvoRetomada = posSegura
    seekInicialPendente = posSegura > 0L
    onde = posSegura
    jaComecouReproduzir = false
    videoPronto = false
    player.stop()
    val mediaItem = b.build()
    if (posSegura > 0L) {
      player.setMediaItem(mediaItem, posSegura)
    } else {
      player.setMediaItem(mediaItem)
    }
    // Enquanto a vinheta MovFlix -> M roda, pre-carrega o filme e inicia no zoom do M.
    player.playWhenReady = !abertura
    player.prepare()
  }

  fun salvarProgressoAtual(posicaoForcada: Long? = null) {
    if (posicaoForcada == null && (!jaComecouReproduzir || seekInicialPendente)) return
    val p = (posicaoForcada ?: player.currentPosition).coerceAtLeast(0L)
    val d = player.duration.takeIf { it > 0L } ?: quanto
    if (d <= 0L || id <= 0 || p < 1_000L) return
    val terminou = (p.toFloat() / d.toFloat()) >= 0.90f
    val marca = Marca(
      tipo = tipo,
      id = id,
      titulo = titulo,
      cartaz = cartaz,
      temporada = temporada,
      episodio = episodio,
      posicao = p,
      duracao = d,
      quando = System.currentTimeMillis(),
      fundo = fundo,
      terminou = terminou
    )
    Guardados.marcar(ctx, marca)
    val appCtx = ctx.applicationContext
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
      try {
        Progresso.guardar(appCtx, marca, terminou = terminou)
      } catch (_: Exception) {
      }
    }
  }

  // Pausa e salva progresso ao ir para segundo plano.
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      if (evento == Lifecycle.Event.ON_PAUSE) {
        salvarProgressoAtual()
        player.pause()
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  fun voltarPorIndisponivel() {
    if (jaSaiuPorFalha) return
    jaSaiuPorFalha = true
    android.widget.Toast.makeText(
      ctx,
      "Nenhum servidor abriu este título agora.",
      android.widget.Toast.LENGTH_SHORT
    ).show()
    aoSair()
  }

  // Busca classificacao indicativa, logo oficial PNG do TMDB e episodios da temporada (se serie) em paralelo.
  LaunchedEffect(id, tipo, temporada, episodio) {
    if (id > 0) {
      coroutineScope {
        launch { classificacao = Tmdb.classificacao(tipo, id) }
        launch { logoTituloUrl = Tmdb.logo(tipo, id) }
        if (tipo.ehSerie) {
          launch {
            val eps = runCatching { Tmdb.episodios(id, temporada) }.getOrNull().orEmpty()
            nomeEpisodio = eps.firstOrNull { it.numero == episodio }?.nome
            totalEpisodios = maxOf(eps.maxOfOrNull { it.numero } ?: 0, eps.size)
          }
        }
      }
    }
  }

  // Exibe a classificacao indicativa no canto superior esquerdo por 6 segundos ao iniciar o video.
  LaunchedEffect(abertura, videoPronto, classificacao) {
    if (!abertura && videoPronto && classificacao != null && !jaExibiuClassificacao) {
      jaExibiuClassificacao = true
      delay(350)
      mostrarClassificacao = true
      delay(6000)
      mostrarClassificacao = false
    }
  }

  LaunchedEffect(tentativa) {
    carregando = true
    falha = null

    coroutineScope {
      // Sincroniza em paralelo o ponto mais recente salvo na nuvem para este titulo/perfil
      // garantindo que qualquer dispositivo retome exatamente de onde parou.
      val nuvemAsync = if (tentativa == 0 && !iniciarDoInicio && id > 0) {
        async {
          withTimeoutOrNull(2500L) {
            Progresso.buscarTitulo(ctx, tipo, id)
          }
        }
      } else {
        null
      }

      suspend fun resolverPosicaoInicial(): Long {
        if (iniciarDoInicio) return 0L
        if (tentativa > 0 && alvoRetomada > 0L) return alvoRetomada

        val localPos = if (id > 0) Guardados.posicaoDe(ctx, tipo, id, temporada, episodio) else 0L
        val localQuando = if (id > 0) Guardados.quandoSalvo(ctx, tipo, id, temporada, episodio) else 0L
        val remoto = nuvemAsync?.await()

        val remotoServe = remoto != null &&
          !remoto.terminou &&
          remoto.posicao > 0L &&
          (!tipo.ehSerie || (remoto.temporada == temporada && remoto.episodio == episodio))

        return when {
          remotoServe && (localPos <= 0L || remoto!!.quando >= localQuando) -> remoto!!.posicao
          localPos > 0L -> localPos
          alvoRetomada > 0L -> alvoRetomada
          else -> 0L
        }
      }

      // 1) Se ja veio uma URL (ou se existe fonte guardada), valida e toca imediatamente.
      var candidataUrl = urlAtual
      var candidataRef = refererAtual

      if (candidataUrl.isBlank() && id > 0) {
        val guardada = Guardados.fonte(ctx, tipo, id, temporada, episodio)
        if (guardada != null) {
          candidataUrl = guardada.url
          candidataRef = guardada.referer
        }
      }

      if (candidataUrl.isNotBlank()) {
        refererRef.set(candidataRef)
        val ver = Fontes.verificar(candidataUrl, candidataRef)
        if (ver is Fontes.ResultadoVerificacao.Valida) {
          urlAtual = ver.urlFinal
          refererAtual = ver.referer
          refererRef.set(ver.referer)
          if (id > 0 && ver.urlFinal != candidataUrl) {
            Guardados.guardarFonte(
              ctx,
              com.filmemeu.app.data.Fonte(tipo, id, temporada, episodio, ver.urlFinal, ver.referer)
            )
          }
          val posRetomada = resolverPosicaoInicial()
          prepararNoPlayer(ver.urlFinal, ver.ehHls, posRetomada)
          return@coroutineScope
        }
        if (id > 0) Guardados.apagarFonte(ctx, tipo, id, temporada, episodio)
      }

      // 2) Busca em segundo plano por tras do player (sem travar a tela de informacoes).
      if (!tentouRenovar && id > 0) {
        tentouRenovar = true
        val nova = try {
          Fontes.procurar(
            tipo,
            id,
            temporada,
            episodio,
            ignorarUrl = candidataUrl.ifBlank { null }
          )
        } catch (_: Exception) {
          null
        }
        if (nova != null) {
          Guardados.guardarFonte(ctx, nova)
          urlAtual = nova.url
          refererAtual = nova.referer
          refererRef.set(nova.referer)
          val posRetomada = resolverPosicaoInicial()
          prepararNoPlayer(nova.url, nova.ehHls, posRetomada)
          return@coroutineScope
        }
      }

      // 3) Se nao houver fonte disponivel, retorna automaticamente para a pagina de informacoes.
      carregando = false
      abertura = false
      voltarPorIndisponivel()
    }
  }

  DisposableEffect(Unit) {
    val ouvinte = object : Player.Listener {
      override fun onIsPlayingChanged(estaTocando: Boolean) {
        tocando = estaTocando
        if (estaTocando) {
          jaComecouReproduzir = true
          videoPronto = true
          errosSeguidos = 0
        }
      }

      override fun onPlaybackStateChanged(estado: Int) {
        carregando = estado == Player.STATE_BUFFERING
        if (estado == Player.STATE_READY) {
          val alvo = alvoRetomada
          if (seekInicialPendente && alvo > 0L) {
            val dur = player.duration
            val alvoSeguro = if (dur > 10_000L) alvo.coerceAtMost(dur - 5_000L) else alvo
            if (abs(player.currentPosition - alvoSeguro) > 3_000L) {
              player.seekTo(alvoSeguro)
            }
            onde = alvoSeguro
            seekInicialPendente = false
          }
          jaComecouReproduzir = true
          videoPronto = true
          errosSeguidos = 0
        }
      }

      override fun onVideoSizeChanged(tamanho: VideoSize) {
        qualidade = if (tamanho.height > 0) "${tamanho.height}p" else ""
      }

      override fun onPlayerError(erro: PlaybackException) {
        if (jaComecouReproduzir && !seekInicialPendente && player.currentPosition > 0L) {
          alvoRetomada = player.currentPosition
          onde = player.currentPosition
          seekInicialPendente = true
        }
        if (errosSeguidos < 2 && id > 0) {
          errosSeguidos++
          tentouRenovar = true
          carregando = true
          falha = null
          escopo.launch {
            Guardados.apagarFonte(ctx, tipo, id, temporada, episodio)
            val nova = try {
              Fontes.procurar(tipo, id, temporada, episodio, ignorarUrl = urlAtual.ifBlank { null })
            } catch (_: Exception) {
              null
            }
            if (nova != null) {
              Guardados.guardarFonte(ctx, nova)
              urlAtual = nova.url
              refererAtual = nova.referer
              refererRef.set(nova.referer)
              tentativa++
            } else {
              carregando = false
              abertura = false
              voltarPorIndisponivel()
            }
          }
          return
        }
        carregando = false
        abertura = false
        voltarPorIndisponivel()
      }
    }
    player.addListener(ouvinte)
    onDispose {
      salvarProgressoAtual()
      player.removeListener(ouvinte)
      player.release()
    }
  }

  LaunchedEffect(Unit) {
    var ultimoEnvio = 0L
    while (true) {
      if (videoPronto && !seekInicialPendente) {
        val posAtual = player.currentPosition.coerceAtLeast(0L)
        val durAtual = player.duration.takeIf { it > 0L } ?: 0L
        val agora = System.currentTimeMillis()
        if (player.isPlaying && durAtual > 0L && posAtual >= 1_000L && agora - ultimoEnvio >= 10_000L) {
          ultimoEnvio = agora
          salvarProgressoAtual(posAtual)
        }
        val pertoAgora = durAtual > 0L &&
          (durAtual - posAtual) <= 300_000L &&
          (durAtual > 300_000L || posAtual >= (durAtual * 0.70f).toLong())
        if (pertoAgora != pertoDeAcabarEstado) {
          pertoDeAcabarEstado = pertoAgora
        }
        // So atualiza barra/tempo na Compose quando os controles estao visiveis (evita recomposicao constante durante o filme).
        if (!quieto) {
          onde = posAtual
          quanto = durAtual
          guardado = player.bufferedPosition.coerceAtLeast(0L)
        }
      } else if (alvoRetomada > 0L && !quieto) {
        onde = alvoRetomada
      }
      delay(if (quieto) 1000L else 400L)
    }
  }

  LaunchedEffect(ultimoToque, tocando) {
    if (ultimoToque == 0L && tocando) {
      quieto = true
      return@LaunchedEffect
    }
    quieto = false
    if (!tocando) return@LaunchedEffect
    delay(4000)
    quieto = true
  }

  LaunchedEffect(avisoPulo) {
    if (avisoPulo != null) {
      delay(900)
      avisoPulo = null
    }
  }

  fun acordar() {
    if (videoPronto && !seekInicialPendente) {
      onde = player.currentPosition.coerceAtLeast(0L)
      quanto = player.duration.takeIf { it > 0L } ?: quanto
      guardado = player.bufferedPosition.coerceAtLeast(0L)
    }
    ultimoToque = System.currentTimeMillis()
  }

  fun virarPlay() {
    acordar()
    if (player.isPlaying) {
      salvarProgressoAtual()
      player.pause()
    } else {
      player.play()
    }
  }

  fun correr(ms: Long) {
    acordar()
    val base = if (videoPronto && !seekInicialPendente) player.currentPosition else onde
    val alvo = (base + ms).coerceIn(0L, if (quanto > 0) quanto else Long.MAX_VALUE)
    seekInicialPendente = false
    alvoRetomada = alvo
    player.seekTo(alvo)
    onde = alvo
    if (jaComecouReproduzir) salvarProgressoAtual(alvo)
    avisoPulo = if (ms > 0) "+${ms / 1000}s" else "${ms / 1000}s"
  }

  val tituloExibido = if (tipo.ehSerie) "$titulo · T$temporada E$episodio" else titulo

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color.Black)
      .focusable()
      .onKeyEvent { evento ->
        if (evento.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (evento.key) {
          Key.DirectionCenter, Key.Enter, Key.Spacebar, Key.MediaPlayPause -> {
            virarPlay(); true
          }
          Key.DirectionLeft, Key.MediaRewind -> {
            correr(-10_000); true
          }
          Key.DirectionRight, Key.MediaFastForward -> {
            correr(10_000); true
          }
          Key.DirectionUp, Key.DirectionDown -> {
            acordar(); true
          }
          else -> false
        }
      }
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) {
        if (quieto) acordar() else quieto = true
      }
  ) {
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp

    // Video com PlayerView respeitando proporcao original.
    AndroidView(
      factory = { c ->
        PlayerView(c).apply {
          useController = false
          setKeepContentOnPlayerReset(true)
          setShutterBackgroundColor(android.graphics.Color.BLACK)
          resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
          this.player = player
        }
      },
      modifier = Modifier.fillMaxSize()
    )

    // Vinheta estilo Netflix: aparece "MovFlix", recolhe o nome deixando o "M"
    // centralizado e faz o zoom com feixes de luz revelando o filme.
    if (abertura) {
      AberturaMovFlix(
        videoPronto = videoPronto,
        compacto = compacto,
        aoComecarZoom = {
          if (!player.isPlaying) player.play()
        },
        aoTerminar = {
          abertura = false
          if (!player.isPlaying) player.play()
        }
      )
    }

    if (carregando && !abertura && falha == null) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Rodinha(tamanho = 50)
      }
    }

    // Feedback rapido ao avancar/voltar 10s no controle.
    if (avisoPulo != null && !abertura && falha == null) {
      Box(
        Modifier
          .align(Alignment.Center)
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xAA0B101B))
          .padding(horizontal = 18.dp, vertical = 10.dp)
      ) {
        Text(
          avisoPulo!!,
          color = Color.White,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }

    if (falha != null) {
      Box(
        Modifier.fillMaxSize().background(Color(0xEE0B1222)),
        contentAlignment = Alignment.Center
      ) {
        Column(
          Modifier.padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            "O filme não abriu",
            color = Cor.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
          )
          Vao(8)
          Text(falha!!, color = Cor.muted, fontSize = 13.sp)
          Vao(18)
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.filmemeu.app.ui.Botao(
              "Tentar novamente",
              jeito = com.filmemeu.app.ui.Jeito.PRIMARIO
            ) {
              tentouRenovar = false
              falha = null
              carregando = true
              tentativa++
            }
            com.filmemeu.app.ui.Botao(
              "Voltar",
              jeito = com.filmemeu.app.ui.Jeito.FANTASMA
            ) {
              aoSair()
            }
          }
        }
      }
    }

    // Classificacao indicativa estilo Netflix no canto superior esquerdo por alguns segundos.
    val infoClassificacao = classificacao
    AnimatedVisibility(
      visible = mostrarClassificacao && infoClassificacao != null && !abertura && falha == null,
      enter = fadeIn(animationSpec = tween(durationMillis = 450)),
      exit = fadeOut(animationSpec = tween(durationMillis = 700)),
      modifier = Modifier
        .align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          start = if (compacto) 16.dp else 32.dp,
          top = if (!quieto) {
            if (compacto) 58.dp else 68.dp
          } else {
            if (compacto) 18.dp else 30.dp
          },
          end = if (compacto) 16.dp else 32.dp
        ),
      label = "classificacao_indicativa"
    ) {
      if (infoClassificacao != null) {
        BannerClassificacaoIndicativa(
          info = infoClassificacao,
          compacto = compacto
        )
      }
    }

    val temProximoEpisodio = tipo.ehSerie && (totalEpisodios <= 0 || episodio < totalEpisodios)
    val rotuloProximoEpisodio = when {
      totalEpisodios > 0 -> {
        val faltam = totalEpisodios - episodio
        when {
          faltam <= 0 -> null
          faltam == 1 -> "Último episódio ▸"
          faltam == 2 -> "Faltam 2 episódios ▸"
          else -> "Próximo episódio ${episodio + 1} ▸"
        }
      }
      else -> "Próximo episódio ${episodio + 1} ▸"
    }

    val pertoDeAcabar = temProximoEpisodio && pertoDeAcabarEstado

    fun irParaProximoEpisodio() {
      if (procurandoProximo || !temProximoEpisodio) return
      acordar()
      salvarProgressoAtual()
      procurandoProximo = true
      escopo.launch {
        val proximo = episodio + 1
        val achada = try {
          Fontes.procurar(tipo, id, temporada, proximo)
        } catch (_: Exception) {
          null
        }
        procurandoProximo = false
        if (achada == null) {
          android.widget.Toast.makeText(
            ctx,
            "Não achei o episódio $proximo.",
            android.widget.Toast.LENGTH_SHORT
          ).show()
        } else {
          Guardados.guardarFonte(ctx, achada)
          PlayerActivity.abrir(
            ctx = ctx,
            url = achada.url,
            referer = achada.referer,
            titulo = titulo,
            cartaz = cartaz,
            tipo = tipo,
            id = id,
            temporada = temporada,
            episodio = proximo,
            posicao = Guardados.posicaoDe(ctx, tipo, id, temporada, proximo),
            fundo = fundo
          )
          aoSair()
        }
      }
    }

    // Botao discreto de voltar no canto superior esquerdo (some junto com os controles).
    AnimatedVisibility(
      visible = !quieto && !abertura && falha == null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = if (compacto) 12.dp else 18.dp, vertical = if (compacto) 10.dp else 14.dp),
      label = "voltar_topo"
    ) {
      BotaoVoltarPlayer { aoSair() }
    }

    // Faltando 5 minutos ou menos para acabar (se houver proximo episodio), mostra aviso/atalho no canto inferior direito.
    AnimatedVisibility(
      visible = pertoDeAcabar && rotuloProximoEpisodio != null && !abertura && falha == null,
      enter = fadeIn(animationSpec = tween(durationMillis = 300)),
      exit = fadeOut(animationSpec = tween(durationMillis = 300)),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          end = if (compacto) 16.dp else 24.dp,
          bottom = if (!quieto) {
            if (compacto) 72.dp else 92.dp
          } else {
            if (compacto) 16.dp else 24.dp
          }
        ),
      label = "proximo_episodio_flutuante"
    ) {
      if (rotuloProximoEpisodio != null) {
        BotaoProximoEpisodio(
          rotulo = rotuloProximoEpisodio,
          carregando = procurandoProximo,
          compacto = compacto,
          focavel = !quieto
        ) {
          irParaProximoEpisodio()
        }
      }
    }

    /* ----- Overlay inferior identico ao player web ----- */
    AnimatedVisibility(
      visible = !quieto && !abertura && falha == null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
      label = "controles_web"
    ) {
      Column(
        Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              listOf(
                Color.Transparent,
                Color(0xB8050810),
                Color(0xF2050810)
              )
            )
          )
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(
            start = if (compacto) 14.dp else 20.dp,
            end = if (compacto) 14.dp else 20.dp,
            top = if (compacto) 24.dp else 36.dp,
            bottom = if (compacto) 10.dp else 16.dp
          )
      ) {
        // Logo oficial do TMDB (ou nome estilizado se nao houver logo) + subtitulo do episodio, estilo Netflix.
        Row(
          Modifier
            .fillMaxWidth()
            .padding(bottom = if (compacto) 10.dp else 14.dp),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              text = "MOVFLIX",
              color = Cor.accent,
              fontSize = if (compacto) 11.sp else 12.5.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 1.1.sp,
              modifier = Modifier.padding(bottom = if (compacto) 3.dp else 5.dp)
            )

            LogoDoTitulo(
              titulo = titulo,
              logoUrl = logoTituloUrl,
              alturaMaxima = if (compacto) 48.dp else 72.dp,
              larguraMaxima = if (compacto) 220.dp else 320.dp,
              tamanhoFonteFallback = if (compacto) 20.sp else 28.sp,
              maxLinhasFallback = 1,
              sombraTexto = Shadow(
                color = Color(0xCC000000),
                offset = Offset(0f, 2f),
                blurRadius = 8f
              ),
              modifier = Modifier.testTag("player_title_logo")
            )

            if (tipo.ehSerie) {
              val subtituloSerie = if (!nomeEpisodio.isNullOrBlank() && nomeEpisodio != "Episódio $episodio") {
                "T$temporada:E$episodio · $nomeEpisodio"
              } else {
                "Temporada $temporada · Episódio $episodio"
              }
              Spacer(Modifier.height(if (compacto) 3.dp else 5.dp))
              Text(
                text = subtituloSerie,
                color = Color(0xFFE2E8F0),
                fontSize = if (compacto) 12.sp else 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        // Barra inferior minimalista: [▶/⏸]  00:01 / 1:40:15  720p  ●━━━━━━━━━━
        Row(
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB80B101B))
            .padding(
              horizontal = if (compacto) 6.dp else 8.dp,
              vertical = if (compacto) 5.dp else 7.dp
            ),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp)
        ) {
          BotaoQuadradoPlayer(
            icone = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            descricao = if (tocando) "Pausar" else "Reproduzir",
            tag = "player_play_pause_button",
            compacto = compacto
          ) { virarPlay() }

          Text(
            "${tempoWeb(onde)} / ${tempoWeb(quanto)}",
            color = Color(0xFFE2E8F0),
            fontSize = if (compacto) 11.5.sp else 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
          )

          if (qualidade.isNotEmpty()) {
            Text(
              qualidade,
              color = Color(0xFF94A3B8),
              fontSize = if (compacto) 10.5.sp else 11.5.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1
            )
          }

          TrilhoWeb(
            fracao = if (quanto > 0) (onde.toFloat() / quanto).coerceIn(0f, 1f) else 0f,
            guardada = if (quanto > 0) (guardado.toFloat() / quanto).coerceIn(0f, 1f) else 0f,
            modifier = Modifier.weight(1f),
            aoArrastar = { f ->
              acordar()
              if (quanto > 0) {
                val alvo = (quanto * f).toLong()
                seekInicialPendente = false
                alvoRetomada = alvo
                onde = alvo
                player.seekTo(alvo)
                if (jaComecouReproduzir) salvarProgressoAtual(alvo)
              }
            },
            aoPularTecla = { deltaMs -> correr(deltaMs) }
          )
        }
      }
    }
  }
}

/**
 * Faixa de classificacao indicativa exibida nos primeiros segundos da reproducao,
 * no estilo Netflix Brasil: barra vertical colorida | "Classificação" | selo oficial (AL/A10/A12/A14/A16/A18) | descritores.
 */
@Composable
private fun BannerClassificacaoIndicativa(
  info: ClassificacaoIndicativa,
  compacto: Boolean
) {
  val corSelo = when (info.idade) {
    0 -> Color(0xFF00A859)
    10 -> Color(0xFF0095DA)
    12 -> Color(0xFFF5C518)
    14 -> Color(0xFFF27A1A)
    16 -> Color(0xFFE52421)
    else -> Color(0xFF141414)
  }
  val corBarra = if (info.idade >= 18) Color(0xFFE52421) else corSelo
  val corTextoSelo = if (info.idade == 12) Color(0xFF111111) else Color.White
  val sombraTexto = Shadow(
    color = Color(0xCC000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f
  )

  Row(
    modifier = Modifier
      .testTag("player_content_rating_banner")
      .clip(RoundedCornerShape(8.dp))
      .background(
        Brush.horizontalGradient(
          listOf(Color(0x99000000), Color(0x66000000), Color(0x18000000))
        )
      )
      .padding(
        start = if (compacto) 8.dp else 10.dp,
        end = if (compacto) 16.dp else 22.dp,
        top = if (compacto) 6.dp else 8.dp,
        bottom = if (compacto) 6.dp else 8.dp
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      Modifier
        .width(if (compacto) 3.dp else 4.dp)
        .height(if (compacto) 26.dp else 32.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(corBarra)
    )
    Spacer(Modifier.width(if (compacto) 10.dp else 14.dp))
    Text(
      text = "Classificação",
      style = TextStyle(
        color = Color.White,
        fontSize = if (compacto) 14.sp else 18.sp,
        fontWeight = FontWeight.Bold,
        shadow = sombraTexto
      ),
      maxLines = 1
    )
    Spacer(Modifier.width(if (compacto) 9.dp else 12.dp))
    Box(
      modifier = Modifier
        .size(if (compacto) 26.dp else 32.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(corSelo)
        .then(
          if (info.idade >= 18) {
            Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp))
          } else {
            Modifier
          }
        ),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = info.selo,
        color = corTextoSelo,
        fontSize = if (compacto) 11.sp else 13.5.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1
      )
    }
    if (info.descritores.isNotBlank()) {
      Spacer(Modifier.width(if (compacto) 9.dp else 12.dp))
      Text(
        text = info.descritores,
        style = TextStyle(
          color = Color(0xFFF8FAFC),
          fontSize = if (compacto) 13.sp else 16.sp,
          fontWeight = FontWeight.SemiBold,
          shadow = sombraTexto
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun BotaoVoltarPlayer(aoTocar: () -> Unit) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)
  Row(
    Modifier
      .testTag("player_back_button")
      .clip(forma)
      .background(if (destaque) Color(0xCC1E293B) else Color(0x990D1320))
      .border(1.dp, if (destaque) Cor.accent else Color(0x28FFFFFF), forma)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
      contentDescription = "Voltar",
      tint = Color.White,
      modifier = Modifier.size(16.dp)
    )
    Text(
      "Voltar",
      color = Color.White,
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun BotaoProximoEpisodio(
  carregando: Boolean,
  compacto: Boolean,
  rotulo: String = "Próximo ▸",
  focavel: Boolean = true,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)
  Box(
    Modifier
      .testTag("player_next_episode_button")
      .clip(forma)
      .background(if (destaque) Cor.accentStrong else Color(0xCC141B2B))
      .border(1.dp, if (destaque) Color.White else Color(0x33FFFFFF), forma)
      .hoverable(interactionSource = fonte)
      .then(if (focavel) Modifier.focusable(interactionSource = fonte) else Modifier)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = if (compacto) 10.dp else 14.dp, vertical = if (compacto) 6.dp else 8.dp)
  ) {
    Text(
      if (carregando) "Procurando…" else rotulo,
      color = if (destaque) Cor.sobreAccent else Color.White,
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

/** Botao quadrado arredondado do player (play/pause). */
@Composable
private fun BotaoQuadradoPlayer(
  icone: ImageVector,
  descricao: String,
  tag: String,
  compacto: Boolean,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)
  val tam = if (compacto) 36.dp else 40.dp

  Box(
    Modifier
      .testTag(tag)
      .size(tam)
      .clip(forma)
      .background(if (destaque) Color(0xFF1F2D45) else Color(0xCC151B28))
      .border(
        width = if (destaque) 1.5.dp else 1.dp,
        color = if (destaque) Cor.accent else Color(0x26FFFFFF),
        shape = forma
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icone,
      contentDescription = descricao,
      tint = Color.White,
      modifier = Modifier.size(if (compacto) 19.dp else 22.dp)
    )
  }
}

/**
 * Trilho horizontal igual ao do player web:
 * linha discreta cinza, camada de buffer, progresso branco e bolinha branca
 * na ponta. Suporta toque direto, arrastar com o dedo e setas do controle.
 */
@Composable
private fun TrilhoWeb(
  fracao: Float,
  guardada: Float,
  modifier: Modifier = Modifier,
  aoArrastar: (Float) -> Unit,
  aoPularTecla: (Long) -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  var larguraPx by remember { mutableStateOf(1) }
  val f = fracao.coerceIn(0f, 1f)
  val g = guardada.coerceIn(0f, 1f)

  Box(
    modifier
      .height(30.dp)
      .onSizeChanged { if (it.width > 0) larguraPx = it.width }
      .focusable(interactionSource = fonte)
      .onKeyEvent { evento ->
        if (evento.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (evento.key) {
          Key.DirectionLeft -> {
            aoPularTecla(-10_000); true
          }
          Key.DirectionRight -> {
            aoPularTecla(10_000); true
          }
          else -> false
        }
      }
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          val alvo = (offset.x / larguraPx.toFloat()).coerceIn(0f, 1f)
          aoArrastar(alvo)
        }
      }
      .pointerInput(Unit) {
        detectHorizontalDragGestures { change, _ ->
          change.consume()
          val alvo = (change.position.x / larguraPx.toFloat()).coerceIn(0f, 1f)
          aoArrastar(alvo)
        }
      },
    contentAlignment = Alignment.CenterStart
  ) {
    val alturaLinha = if (focado) 6.dp else 4.dp
    // Fundo da barra
    Box(
      Modifier
        .fillMaxWidth()
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(Color(0x3DFFFFFF))
    )
    // Buffer
    Box(
      Modifier
        .fillMaxWidth(g)
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(Color(0x66FFFFFF))
    )
    // Progresso assistido
    Box(
      Modifier
        .fillMaxWidth(f)
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(if (focado) Cor.accent else Color(0xFFE2E8F0))
    )
    // Bolinha branca igual a imagem do player web
    val tamBolinha = if (focado) 14.dp else 11.dp
    Box(
      Modifier
        .offset {
          val x = (larguraPx * f).roundToInt() - (tamBolinha.roundToPx() / 2)
          IntOffset(x.coerceIn(0, (larguraPx - tamBolinha.roundToPx()).coerceAtLeast(0)), 0)
        }
        .size(tamBolinha)
        .clip(CircleShape)
        .background(Color.White)
        .border(
          width = if (focado) 2.dp else 0.dp,
          color = if (focado) Cor.accent else Color.Transparent,
          shape = CircleShape
        )
    )
  }
}

/** Formato igual ao web: 00:01 quando < 1h, e 1:40:15 quando passa de 1 hora. */
private fun tempoWeb(ms: Long): String {
  if (ms <= 0) return "00:00"
  val s = ms / 1000
  val h = s / 3600
  val m = (s % 3600) / 60
  val seg = s % 60
  return if (h > 0) {
    String.format("%d:%02d:%02d", h, m, seg)
  } else {
    String.format("%02d:%02d", m, seg)
  }
}

/**
 * Envolve o AudioSink padrao para ressincronizar automaticamente quando um
 * stream HLS/MPEG-TS apresenta um salto de PTS de audio acima de 200ms entre
 * segmentos sem a tag `#EXT-X-DISCONTINUITY`.
 */
@OptIn(UnstableApi::class)
private class TolerantAudioSink(
  private val delegate: AudioSink
) : AudioSink by delegate {

  override fun handleBuffer(
    buffer: ByteBuffer,
    presentationTimeUs: Long,
    encodedAccessUnitCount: Int
  ): Boolean {
    return try {
      delegate.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    } catch (_: AudioSink.UnexpectedDiscontinuityException) {
      delegate.handleDiscontinuity()
      delegate.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
  }
}
