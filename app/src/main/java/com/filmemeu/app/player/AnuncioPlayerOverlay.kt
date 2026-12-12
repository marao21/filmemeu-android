package com.filmemeu.app.player

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.net.Http
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.Rodinha
import kotlinx.coroutines.delay

/**
 * Sobreposicao estilo YouTube para anuncios em video (pre-roll e mid-roll) durante filmes/series.
 * Libera o decoder de video do anuncio imediatamente antes de sinalizar `aoConcluirOuPular`
 * para que o player principal retome exatamente de onde parou sem conflito de codec em TV Box.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OverlayAnuncioPlayer(
  anuncio: AnuncioSistema,
  compacto: Boolean,
  ehTv: Boolean,
  aoConcluirOuPular: () -> Unit
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val inputMode = LocalInputModeManager.current

  val temVideo = anuncio.videoUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.videoUrl)
  val temImagem = anuncio.imagemUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.imagemUrl)
  val temLink = anuncio.linkUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.linkUrl)

  val pularApos = anuncio.pularAposSegundos.coerceIn(0L, PainelAdmin.MAX_PULAR_APOS_SEGUNDOS)
  val duracaoFallbackImagem = maxOf(pularApos, 8L).coerceAtLeast(5L)

  var carregandoVideo by remember(anuncio.id) { mutableStateOf(temVideo) }
  var erroVideo by remember(anuncio.id) { mutableStateOf(false) }
  var segundosDecorridos by remember(anuncio.id) { mutableLongStateOf(0L) }
  var duracaoVideoSeg by remember(anuncio.id) { mutableLongStateOf(0L) }
  var concluido by remember(anuncio.id) { mutableStateOf(false) }
  var pausadoPorLink by remember(anuncio.id) { mutableStateOf(false) }

  val focoCta = remember { FocusRequester() }
  val focoPular = remember { FocusRequester() }

  val adPlayer = remember(anuncio.id, temVideo) {
    if (!temVideo) {
      null
    } else {
      val fabricaHttp = OkHttpDataSource.Factory(Http.clienteVideo) {
        Http.cabecalhosVideo(null, null)
      }
      val fabricaDados = DefaultDataSource.Factory(ctx, fabricaHttp)
      val renderers = DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)
      val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

      ExoPlayer.Builder(ctx, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(fabricaDados))
        .setAudioAttributes(audioAttrs, true)
        .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
        .build().apply {
          val itemBuilder = MediaItem.Builder().setUri(anuncio.videoUrl.trim())
          if (anuncio.videoUrl.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
          }
          setMediaItem(itemBuilder.build())
          playWhenReady = true
          prepare()
        }
    }
  }

  fun encerrarELiberar() {
    if (concluido) return
    concluido = true
    runCatching {
      adPlayer?.stop()
      adPlayer?.release()
    }
    aoConcluirOuPular()
  }

  val podePular = when {
    erroVideo -> true
    pularApos == 0L -> !temVideo && segundosDecorridos >= duracaoFallbackImagem
    else -> segundosDecorridos >= pularApos
  }

  BackHandler(enabled = true) {
    if (podePular) {
      encerrarELiberar()
    }
  }

  DisposableEffect(adPlayer) {
    val obs = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        carregandoVideo = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
        if (playbackState == Player.STATE_READY) {
          val d = adPlayer?.duration ?: 0L
          if (d > 0L) duracaoVideoSeg = (d / 1000L).coerceAtLeast(1L)
        }
        if (playbackState == Player.STATE_ENDED) {
          encerrarELiberar()
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        erroVideo = true
        carregandoVideo = false
      }
    }
    adPlayer?.addListener(obs)
    onDispose {
      if (!concluido) {
        runCatching {
          adPlayer?.removeListener(obs)
          adPlayer?.stop()
          adPlayer?.release()
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner, adPlayer) {
    val lifeObs = LifecycleEventObserver { _, ev ->
      when (ev) {
        Lifecycle.Event.ON_PAUSE -> adPlayer?.pause()
        Lifecycle.Event.ON_RESUME -> {
          pausadoPorLink = false
          if (!erroVideo && !concluido) adPlayer?.play()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifeObs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(lifeObs) }
  }

  // Watchdog se o video do anuncio nao iniciar em 8s (libera botao pular para o usuario nunca travar)
  LaunchedEffect(anuncio.id, temVideo, carregandoVideo) {
    if (!temVideo || !carregandoVideo || erroVideo) return@LaunchedEffect
    delay(8_000L)
    if (carregandoVideo && !concluido) {
      erroVideo = true
      carregandoVideo = false
    }
  }

  // Relogio do anuncio (em video acompanha o ExoPlayer; sem video conta segundos para o card)
  LaunchedEffect(anuncio.id, temVideo, erroVideo, pausadoPorLink) {
    while (!concluido) {
      if (temVideo && !erroVideo && adPlayer != null) {
        val pos = (adPlayer.currentPosition.coerceAtLeast(0L) / 1000L)
        val dur = adPlayer.duration.takeIf { it > 0L }?.div(1000L) ?: duracaoVideoSeg
        if (dur > 0L) duracaoVideoSeg = dur
        segundosDecorridos = pos
      } else if (!temVideo && !pausadoPorLink) {
        if (segundosDecorridos >= duracaoFallbackImagem) {
          encerrarELiberar()
          break
        }
        delay(1_000L)
        segundosDecorridos++
        continue
      }
      delay(350L)
    }
  }

  LaunchedEffect(podePular, ehTv, temLink) {
    if (!ehTv) return@LaunchedEffect
    delay(40)
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    if (podePular) {
      runCatching { focoPular.requestFocus() }
    } else if (temLink) {
      runCatching { focoCta.requestFocus() }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("player_video_ad_overlay")
      .pointerInput(anuncio.id) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown &&
          (ev.key == Key.MediaPlayPause || ev.key == Key.Spacebar) &&
          adPlayer != null && !erroVideo
        ) {
          if (adPlayer.isPlaying) adPlayer.pause() else adPlayer.play()
          return@onPreviewKeyEvent true
        }
        false
      }
  ) {
    if (temVideo && !erroVideo && adPlayer != null) {
      AndroidView(
        factory = { context ->
          PlayerView(context).apply {
            player = adPlayer
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
          }
        },
        update = { view ->
          if (view.player !== adPlayer) view.player = adPlayer
        },
        modifier = Modifier.fillMaxSize()
      )
    } else if (temImagem) {
      AsyncImage(
        model = anuncio.imagemUrl,
        contentDescription = anuncio.titulo,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              listOf(Color(0xFF1E293B), Color(0xFF0B1120), Color.Black)
            )
          )
      )
    }

    if (carregandoVideo && temVideo && !erroVideo) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Rodinha(tamanho = 44)
      }
    }

    // Gradiente sutil na base para leitura dos controles do anuncio
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(if (compacto) 140.dp else 170.dp)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xCC020617), Color(0xF2020617))
          )
        )
    )

    // Indicador superior estilo YouTube
    Row(
      Modifier
        .align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = if (compacto) 14.dp else 24.dp, vertical = if (compacto) 12.dp else 18.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(Color(0xB8020617))
        .border(1.dp, Cor.warn.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(
        imageVector = Icons.Rounded.Campaign,
        contentDescription = null,
        tint = Cor.warn,
        modifier = Modifier.size(16.dp)
      )
      val restantes = when {
        temVideo && duracaoVideoSeg > 0L -> (duracaoVideoSeg - segundosDecorridos).coerceAtLeast(0L)
        !temVideo -> (duracaoFallbackImagem - segundosDecorridos).coerceAtLeast(0L)
        else -> null
      }
      Text(
        text = if (restantes != null) {
          "Anúncio • volta para o vídeo em ${restantes}s"
        } else {
          "Anúncio patrocinado • volta para o vídeo ao terminar"
        },
        color = Color.White,
        fontSize = if (compacto) 11.5.sp else 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    // Card inferior esquerdo com titulo, mensagem e botao de link
    Column(
      Modifier
        .align(Alignment.BottomStart)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          start = if (compacto) 14.dp else 24.dp,
          bottom = if (compacto) 14.dp else 22.dp,
          end = if (compacto) 160.dp else 210.dp
        )
        .widthIn(max = 460.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(
        text = anuncio.titulo,
        color = Color.White,
        fontSize = if (compacto) 14.5.sp else 17.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = anuncio.mensagem,
        color = Color(0xFFCBD5E1),
        fontSize = if (compacto) 12.sp else 13.5.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      if (temLink) {
        Spacer(Modifier.height(2.dp))
        BotaoOverlayAnuncio(
          rotulo = anuncio.botaoTexto.ifBlank { "Saiba mais" },
          destaquePrimario = true,
          tag = "player_video_ad_cta_button",
          iconeFinal = Icons.AutoMirrored.Rounded.OpenInNew,
          modifier = Modifier
            .focusRequester(focoCta)
            .focusProperties {
              right = if (podePular) focoPular else focoCta
            }
        ) {
          pausadoPorLink = true
          adPlayer?.pause()
          PainelAdmin.abrirLinkAnuncio(ctx, anuncio.linkUrl)
        }
      }
    }

    // Botao/contagem estilo YouTube "Pular anuncio" no canto inferior direito
    Box(
      Modifier
        .align(Alignment.BottomEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          end = if (compacto) 14.dp else 24.dp,
          bottom = if (compacto) 16.dp else 24.dp
        )
    ) {
      if (podePular) {
        BotaoOverlayAnuncio(
          rotulo = "Pular anúncio",
          destaquePrimario = false,
          tag = "player_video_ad_skip_button",
          iconeFinal = Icons.Rounded.SkipNext,
          modifier = Modifier
            .focusRequester(focoPular)
            .focusProperties {
              left = if (temLink) focoCta else focoPular
            }
        ) {
          encerrarELiberar()
        }
      } else {
        val faltaPular = if (pularApos > 0L) (pularApos - segundosDecorridos).coerceAtLeast(1L) else null
        Box(
          Modifier
            .testTag("player_video_ad_countdown")
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC0F172A))
            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Text(
            text = if (faltaPular != null) {
              "Pular em ${faltaPular}s"
            } else {
              "Anúncio em exibição"
            },
            color = Color(0xFFE2E8F0),
            fontSize = if (compacto) 12.sp else 13.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
private fun BotaoOverlayAnuncio(
  rotulo: String,
  destaquePrimario: Boolean,
  tag: String,
  iconeFinal: androidx.compose.ui.graphics.vector.ImageVector,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  val fundo = when {
    destaquePrimario -> if (destaque) Color.White else Cor.accent
    destaque -> Color.White
    else -> Color(0xE60F172A)
  }
  val corTexto = when {
    destaquePrimario -> Cor.sobreAccent
    destaque -> Color(0xFF0F172A)
    else -> Color.White
  }

  Row(
    modifier
      .testTag(tag)
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(fundo)
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Color(0x55FFFFFF),
        shape = RoundedCornerShape(10.dp)
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        val ok = ev.key == Key.DirectionCenter ||
          ev.key == Key.Enter ||
          ev.key == Key.NumPadEnter ||
          ev.key == Key.ButtonA ||
          ev.key == Key.Spacebar
        if (ok && ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
          aoTocar()
          true
        } else {
          false
        }
      }
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Text(
      text = rotulo,
      color = corTexto,
      fontSize = 13.5.sp,
      fontWeight = FontWeight.ExtraBold
    )
    Icon(
      imageVector = iconeFinal,
      contentDescription = null,
      tint = corTexto,
      modifier = Modifier.size(18.dp)
    )
  }
}

/**
 * Sobreposicao estilo Netflix ao pausar filmes e series exclusivamente na TV Box:
 * cartao emoldurado do titulo a esquerda com botao circular de Play + arte/video do anuncio
 * preenchendo o restante da tela com selo "Publicidade" no topo direito.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OverlayAnuncioPauseTv(
  anuncio: AnuncioSistema,
  tituloConteudo: String,
  cartazUrl: String?,
  fundoUrl: String?,
  ehSerie: Boolean,
  temporada: Int,
  episodio: Int,
  nomeEpisodio: String?,
  posicaoMs: Long,
  duracaoMs: Long,
  compacto: Boolean,
  aoDarPlay: () -> Unit,
  aoFecharSemPlay: () -> Unit
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val inputMode = LocalInputModeManager.current

  val temVideo = anuncio.videoUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.videoUrl)
  val temImagem = anuncio.imagemUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.imagemUrl)
  val temLink = anuncio.linkUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.linkUrl)
  val capaTitulo = cartazUrl?.takeIf { it.isNotBlank() } ?: fundoUrl?.takeIf { it.isNotBlank() }

  var erroVideo by remember(anuncio.id) { mutableStateOf(false) }
  var encerrado by remember(anuncio.id) { mutableStateOf(false) }

  val focoPlay = remember { FocusRequester() }
  val focoCta = remember { FocusRequester() }

  val adPlayer = remember(anuncio.id, temVideo) {
    if (!temVideo) {
      null
    } else {
      val fabricaHttp = OkHttpDataSource.Factory(Http.clienteVideo) {
        Http.cabecalhosVideo(null, null)
      }
      val fabricaDados = DefaultDataSource.Factory(ctx, fabricaHttp)
      val renderers = DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)
      ExoPlayer.Builder(ctx, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(fabricaDados))
        .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
        .build().apply {
          volume = 0f
          repeatMode = Player.REPEAT_MODE_ONE
          val itemBuilder = MediaItem.Builder().setUri(anuncio.videoUrl.trim())
          if (anuncio.videoUrl.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
          }
          setMediaItem(itemBuilder.build())
          playWhenReady = true
          prepare()
        }
    }
  }

  fun encerrarELiberar(retomarPlay: Boolean) {
    if (encerrado) return
    encerrado = true
    runCatching {
      adPlayer?.stop()
      adPlayer?.release()
    }
    if (retomarPlay) aoDarPlay() else aoFecharSemPlay()
  }

  BackHandler(enabled = true) {
    encerrarELiberar(retomarPlay = false)
  }

  DisposableEffect(adPlayer) {
    val obs = object : Player.Listener {
      override fun onPlayerError(error: PlaybackException) {
        erroVideo = true
      }
    }
    adPlayer?.addListener(obs)
    onDispose {
      if (!encerrado) {
        runCatching {
          adPlayer?.removeListener(obs)
          adPlayer?.stop()
          adPlayer?.release()
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner, adPlayer) {
    val lifeObs = LifecycleEventObserver { _, ev ->
      when (ev) {
        Lifecycle.Event.ON_PAUSE -> adPlayer?.pause()
        Lifecycle.Event.ON_RESUME -> if (!erroVideo && !encerrado) adPlayer?.play()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifeObs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(lifeObs) }
  }

  LaunchedEffect(anuncio.id) {
    delay(60)
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoPlay.requestFocus() }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("player_tv_pause_ad_overlay")
      .pointerInput(anuncio.id) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .onPreviewKeyEvent { ev ->
        if (ev.key == Key.MediaPlayPause || ev.key == Key.Spacebar) {
          if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
            encerrarELiberar(retomarPlay = true)
          }
          return@onPreviewKeyEvent true
        }
        false
      }
  ) {
    if (temVideo && !erroVideo && adPlayer != null) {
      AndroidView(
        factory = { context ->
          PlayerView(context).apply {
            player = adPlayer
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
          }
        },
        update = { view ->
          if (view.player !== adPlayer) view.player = adPlayer
        },
        modifier = Modifier.fillMaxSize()
      )
    } else if (temImagem) {
      AsyncImage(
        model = anuncio.imagemUrl,
        contentDescription = anuncio.titulo,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              listOf(Color(0xFF1E293B), Color(0xFF0B1120), Color.Black)
            )
          )
      )
    }

    // Vinhetas sutis na esquerda e na base para manter o cartao e os textos do anuncio sempre nitidos.
    Box(
      Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xD9020617), Color(0x66020617), Color.Transparent)
          )
        )
    )
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(if (compacto) 170.dp else 210.dp)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xAA020617), Color(0xEB020617))
          )
        )
    )

    // Selo "Publicidade" no canto superior direito igual ao layout Netflix.
    Box(
      Modifier
        .align(Alignment.TopEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = if (compacto) 14.dp else 24.dp, end = if (compacto) 16.dp else 28.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xBA0F172A))
        .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp))
        .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
      Text(
        text = "Publicidade",
        color = Color(0xFFF1F5F9),
        fontSize = if (compacto) 11.sp else 12.5.sp,
        fontWeight = FontWeight.SemiBold
      )
    }

    val larguraCard = (maxHeight * 0.44f).coerceIn(170.dp, 250.dp)

    Row(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          horizontal = if (compacto) 20.dp else 36.dp,
          vertical = if (compacto) 18.dp else 30.dp
        ),
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 20.dp else 34.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Cartao vertical emoldurado do titulo pausado (esquerda) com botao circular Play.
      Box(
        Modifier
          .width(larguraCard)
          .aspectRatio(0.70f)
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xFF0F172A))
          .border(1.5.dp, Color(0xE6FFFFFF), RoundedCornerShape(10.dp))
      ) {
        if (capaTitulo != null) {
          AsyncImage(
            model = capaTitulo,
            contentDescription = tituloConteudo,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Box(
            Modifier
              .fillMaxSize()
              .background(
                Brush.linearGradient(
                  listOf(Color(0xFF1E293B), Color(0xFF090D16))
                )
              )
          )
        }

        Box(
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .fillMaxSize(0.62f)
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color(0xCC020617), Color(0xF7020617))
              )
            )
        )

        Column(
          Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(if (compacto) 12.dp else 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = tituloConteudo.uppercase(),
            color = Color.White,
            fontSize = if (compacto) 16.sp else 20.sp,
            lineHeight = if (compacto) 19.sp else 23.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            BotaoPlayPauseTv(
              tag = "player_tv_pause_ad_play_button",
              modifier = Modifier
                .focusRequester(focoPlay)
                .focusProperties {
                  right = if (temLink) focoCta else focoPlay
                }
            ) {
              encerrarELiberar(retomarPlay = true)
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              if (ehSerie && temporada > 0 && episodio > 0) {
                val epLimpo = nomeEpisodio?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                Text(
                  text = "T$temporada: E$episodio$epLimpo",
                  color = Color(0xFFF8FAFC),
                  fontSize = if (compacto) 11.5.sp else 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Text(
                text = formatarRestantePauseTv(posicaoMs = posicaoMs, duracaoMs = duracaoMs),
                color = Color(0xFFCBD5E1),
                fontSize = if (compacto) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      // Copy e CTA opcional do patrocinador alinhados na base direita da tela.
      Column(
        Modifier
          .weight(1f)
          .align(Alignment.Bottom)
          .padding(bottom = if (compacto) 4.dp else 10.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = anuncio.titulo,
          color = Color.White,
          fontSize = if (compacto) 18.sp else 24.sp,
          fontWeight = FontWeight.Black,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = anuncio.mensagem,
          color = Color(0xFFE2E8F0),
          fontSize = if (compacto) 13.sp else 15.5.sp,
          lineHeight = if (compacto) 18.sp else 21.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
        if (temLink) {
          Spacer(Modifier.height(2.dp))
          BotaoOverlayAnuncio(
            rotulo = anuncio.botaoTexto.ifBlank { "Saiba mais" },
            destaquePrimario = true,
            tag = "player_tv_pause_ad_cta_button",
            iconeFinal = Icons.AutoMirrored.Rounded.OpenInNew,
            modifier = Modifier
              .focusRequester(focoCta)
              .focusProperties {
                left = focoPlay
                right = focoCta
              }
          ) {
            PainelAdmin.abrirLinkAnuncio(ctx, anuncio.linkUrl)
          }
        }
      }
    }
  }
}

@Composable
private fun BotaoPlayPauseTv(
  tag: String,
  modifier: Modifier = Modifier,
  aoDarPlay: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  Box(
    modifier
      .testTag(tag)
      .size(48.dp)
      .clip(CircleShape)
      .background(if (destaque) Color.White else Color(0xD9E2E8F0))
      .border(
        width = if (destaque) 2.5.dp else 1.5.dp,
        color = if (destaque) Cor.accent else Color.White,
        shape = CircleShape
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        val ok = ev.key == Key.DirectionCenter ||
          ev.key == Key.Enter ||
          ev.key == Key.NumPadEnter ||
          ev.key == Key.ButtonA ||
          ev.key == Key.Spacebar
        if (ok && ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
          aoDarPlay()
          true
        } else {
          false
        }
      }
      .clickable(interactionSource = fonte, indication = null) { aoDarPlay() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.PlayArrow,
      contentDescription = "Continuar reprodução",
      tint = Color(0xFF090D16),
      modifier = Modifier.size(30.dp)
    )
  }
}

private fun formatarRestantePauseTv(posicaoMs: Long, duracaoMs: Long): String {
  if (duracaoMs <= 0L) return "Pausado"
  val restanteMin = ((duracaoMs - posicaoMs).coerceAtLeast(0L) / 60_000L)
  return when {
    restanteMin >= 60L -> {
      val horas = restanteMin / 60L
      val mins = restanteMin % 60L
      if (mins > 0L) "Falta ${horas}h ${mins}m" else "Falta ${horas}h"
    }
    restanteMin >= 1L -> "Faltam $restanteMin min"
    else -> "Menos de 1 min"
  }
}
