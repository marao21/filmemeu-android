package com.filmemeu.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.filmemeu.app.player.OkHttpDataSource
import kotlinx.coroutines.delay

/**
 * Banner promocional/informativo publicado pelo administrador para exibicao no catalogo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BannerAnuncioSistema(
  anuncio: AnuncioSistema,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoDispensar: () -> Unit
) {
  val ctx = LocalContext.current
  val temLink = anuncio.linkUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.linkUrl)
  val temImagem = anuncio.imagemUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.imagemUrl)

  Row(
    modifier = modifier
      .testTag("system_ad_banner_${anuncio.id}")
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(
        Brush.horizontalGradient(
          listOf(Color(0xFF0E1B31), Color(0xFF141D2E), Color(0xFF0F172A))
        )
      )
      .border(1.2.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
      .padding(horizontal = if (compacto) 12.dp else 16.dp, vertical = if (compacto) 10.dp else 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (temImagem) {
      AsyncImage(
        model = anuncio.imagemUrl,
        contentDescription = anuncio.titulo,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(width = if (compacto) 72.dp else 96.dp, height = if (compacto) 52.dp else 64.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(Cor.bgSoft)
      )
    } else {
      Box(
        Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(Cor.accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Campaign,
          contentDescription = null,
          tint = Cor.accent,
          modifier = Modifier.size(22.dp)
        )
      }
    }

    Column(
      Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "AVISO",
          color = Cor.accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp
        )
        Text(
          text = anuncio.titulo,
          color = Color.White,
          fontSize = if (compacto) 14.sp else 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Text(
        text = anuncio.mensagem,
        color = Color(0xFFCBD5E1),
        fontSize = if (compacto) 12.sp else 13.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
      )

      if (temLink) {
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BotaoAcaoAnuncio(
            rotulo = anuncio.botaoTexto.ifBlank { "Saiba mais" },
            tag = "system_ad_banner_cta_${anuncio.id}",
            aoTocar = { PainelAdmin.abrirLinkAnuncio(ctx, anuncio.linkUrl) }
          )
        }
      }
    }

    BotaoFecharDiscreto(
      tag = "system_ad_banner_close_${anuncio.id}",
      aoTocar = aoDispensar
    )
  }
}

/**
 * Faixa de anuncio exibida na area de TV ao Vivo / TV Guide.
 */
@Composable
fun FaixaAnuncioTv(
  anuncio: AnuncioSistema,
  compacto: Boolean,
  modifier: Modifier = Modifier
) {
  val ctx = LocalContext.current
  val temLink = anuncio.linkUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.linkUrl)

  Row(
    modifier = modifier
      .testTag("system_ad_tv_strip_${anuncio.id}")
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF101B2E))
      .border(1.dp, Cor.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
      .padding(horizontal = 12.dp, vertical = if (compacto) 7.dp else 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(
      imageVector = Icons.Rounded.Campaign,
      contentDescription = null,
      tint = Cor.accent,
      modifier = Modifier.size(18.dp)
    )
    Text(
      text = "${anuncio.titulo} — ${anuncio.mensagem}",
      color = Color(0xFFE2E8F0),
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    if (temLink) {
      BotaoAcaoAnuncio(
        rotulo = anuncio.botaoTexto.ifBlank { "Abrir" },
        tag = "system_ad_tv_cta_${anuncio.id}",
        aoTocar = { PainelAdmin.abrirLinkAnuncio(ctx, anuncio.linkUrl) }
      )
    }
  }
}

/**
 * Pop-up de anuncio/comunicado exibido ao entrar no app.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ModalAnuncioPopup(
  anuncio: AnuncioSistema,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoPrincipal = remember { FocusRequester() }
  val temLink = anuncio.linkUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.linkUrl)
  val temVideo = anuncio.videoUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.videoUrl)
  val temImagem = anuncio.imagemUrl.isNotBlank() && PainelAdmin.urlHttpValida(anuncio.imagemUrl)

  BackHandler(enabled = true) { aoFechar() }

  LaunchedEffect(anuncio.id, ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoPrincipal.requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xD9020617))
      .pointerInput(anuncio.id) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(20.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .border(1.5.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .verticalScroll(rememberScrollState())
        .padding(22.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x2638BDF8)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Campaign,
            contentDescription = null,
            tint = Cor.accent,
            modifier = Modifier.size(24.dp)
          )
        }
        Column(Modifier.weight(1f)) {
          Text(
            "COMUNICADO",
            color = Cor.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
          )
          Text(
            anuncio.titulo,
            color = Cor.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
          )
        }
      }

      if (temVideo) {
        Spacer(Modifier.height(14.dp))
        VideoPreviewAnuncioPopup(
          videoUrl = anuncio.videoUrl,
          imagemFallback = if (temImagem) anuncio.imagemUrl else null,
          titulo = anuncio.titulo
        )
      } else if (temImagem) {
        Spacer(Modifier.height(14.dp))
        AsyncImage(
          model = anuncio.imagemUrl,
          contentDescription = anuncio.titulo,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = 210.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Cor.bgSoft)
        )
      }

      Spacer(Modifier.height(14.dp))
      Text(
        anuncio.mensagem,
        color = Color(0xFFD6DCE8),
        fontSize = 14.sp,
        lineHeight = 20.sp
      )

      Spacer(Modifier.height(20.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (temLink) {
          Botao(
            texto = anuncio.botaoTexto.ifBlank { "Acessar" },
            jeito = Jeito.PRIMARIO,
            modifier = Modifier
              .testTag("system_ad_popup_cta")
              .focusRequester(focoPrincipal)
          ) {
            PainelAdmin.abrirLinkAnuncio(ctx, anuncio.linkUrl)
            aoFechar()
          }
          Botao(
            texto = "Fechar",
            jeito = Jeito.FANTASMA,
            modifier = Modifier.testTag("system_ad_popup_close")
          ) {
            aoFechar()
          }
        } else {
          Botao(
            texto = "Entendi",
            jeito = Jeito.PRIMARIO,
            modifier = Modifier
              .testTag("system_ad_popup_close")
              .focusRequester(focoPrincipal)
          ) {
            aoFechar()
          }
        }
      }
    }
  }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPreviewAnuncioPopup(
  videoUrl: String,
  imagemFallback: String?,
  titulo: String
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var erroVideo by remember(videoUrl) { mutableStateOf(false) }
  var semSom by remember(videoUrl) { mutableStateOf(false) }

  val adPlayer = remember(videoUrl) {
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
      .setAudioAttributes(audioAttrs, false)
      .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
      .build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
        volume = 1f
        val itemBuilder = MediaItem.Builder().setUri(videoUrl.trim())
        if (videoUrl.contains(".m3u8", ignoreCase = true)) {
          itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        setMediaItem(itemBuilder.build())
        playWhenReady = true
        prepare()
      }
  }

  DisposableEffect(adPlayer) {
    val obs = object : Player.Listener {
      override fun onPlayerError(error: PlaybackException) {
        erroVideo = true
      }
    }
    adPlayer.addListener(obs)
    onDispose {
      adPlayer.removeListener(obs)
      adPlayer.stop()
      adPlayer.release()
    }
  }

  DisposableEffect(lifecycleOwner, adPlayer) {
    val lifeObs = LifecycleEventObserver { _, ev ->
      when (ev) {
        Lifecycle.Event.ON_PAUSE -> adPlayer.pause()
        Lifecycle.Event.ON_RESUME -> if (!erroVideo) adPlayer.play()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifeObs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(lifeObs) }
  }

  if (erroVideo) {
    if (!imagemFallback.isNullOrBlank()) {
      AsyncImage(
        model = imagemFallback,
        contentDescription = titulo,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 140.dp, max = 210.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Cor.bgSoft)
      )
    }
    return
  }

  Box(
    Modifier
      .fillMaxWidth()
      .aspectRatio(16f / 9f)
      .clip(RoundedCornerShape(12.dp))
      .background(Color.Black)
      .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
  ) {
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

    Row(
      Modifier
        .align(Alignment.TopEnd)
        .padding(8.dp)
        .clip(CircleShape)
        .background(Color(0x99000000))
        .clickable {
          semSom = !semSom
          adPlayer.volume = if (semSom) 0f else 1f
        }
        .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Icon(
        imageVector = if (semSom) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
        contentDescription = if (semSom) "Ativar som" else "Silenciar",
        tint = Color.White,
        modifier = Modifier.size(16.dp)
      )
      Text(
        text = if (semSom) "Mudo" else "Som",
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

/**
 * Tela exibida para usuarios nao-administradores quando o Modo Manutencao esta ativo.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaManutencaoSistema(
  mensagem: String,
  aoSair: () -> Unit
) {
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoSair = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoSair.requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Cor.bg)
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 500.dp)
        .border(1.5.dp, Cor.warn.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(26.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(Color(0x26FBBF24)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Build,
          contentDescription = "Manutenção",
          tint = Cor.warn,
          modifier = Modifier.size(28.dp)
        )
      }
      Text(
        "MovFlix em Manutenção",
        color = Color.White,
        fontSize = 21.sp,
        fontWeight = FontWeight.Black
      )
      Text(
        mensagem.ifBlank {
          "Estamos realizando melhorias no sistema. Por favor, tente novamente em alguns minutos."
        },
        color = Color(0xFFCBD5E1),
        fontSize = 14.sp
      )
      Spacer(Modifier.height(6.dp))
      Botao(
        texto = "Trocar de conta / Sair",
        jeito = Jeito.FANTASMA,
        modifier = Modifier
          .testTag("maintenance_logout_button")
          .focusRequester(focoSair)
      ) {
        aoSair()
      }
    }
  }
}

/**
 * Aviso discreto exibido ao administrador quando o sistema esta em manutencao para usuarios comuns.
 */
@Composable
fun FaixaAvisoAdminManutencao(
  aoAbrirPainel: () -> Unit
) {
  Row(
    Modifier
      .fillMaxWidth()
      .background(Color(0xFF78350F))
      .clickable { aoAbrirPainel() }
      .padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(
      imageVector = Icons.Rounded.Build,
      contentDescription = null,
      tint = Cor.warn,
      modifier = Modifier.size(16.dp)
    )
    Text(
      "Modo Manutenção ATIVO (apenas kellyzauso@gmail.com acessa). Toque para abrir Painel Admin.",
      color = Color(0xFFFEF3C7),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
  }
}

/**
 * Aviso exibido a partir de 3 dias antes do vencimento mensal do plano para o usuario renovar sem perder o dia base.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FaixaAvisoVencimentoPlano(
  diasRestantes: Int,
  dataVencimentoTexto: String,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoRenovar: () -> Unit,
  aoDispensar: (() -> Unit)? = null
) {
  val urgente = diasRestantes <= 1
  val corBorda = if (urgente) Cor.danger else Cor.warn
  val fundo = if (urgente) {
    Brush.horizontalGradient(listOf(Color(0xFF3F1219), Color(0xFF281119)))
  } else {
    Brush.horizontalGradient(listOf(Color(0xFF342107), Color(0xFF1F160A)))
  }
  val titulo = when (diasRestantes) {
    0 -> "Seu plano vence hoje ($dataVencimentoTexto)"
    1 -> "Seu plano vence amanhã ($dataVencimentoTexto)"
    else -> "Seu plano vence em $diasRestantes dias ($dataVencimentoTexto)"
  }
  val subtitulo = when (diasRestantes) {
    0 -> "Renove hoje para continuar no seu dia todo mês. Amanhã o acesso será bloqueado."
    1 -> "Renove agora para manter sua data atual sem interromper o acesso."
    else -> "Renove antecipado para continuar sempre no mesmo dia todo mês."
  }

  Row(
    modifier = modifier
      .testTag("plan_expiry_warning_banner")
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(fundo)
      .border(1.2.dp, corBorda.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
      .padding(horizontal = if (compacto) 12.dp else 16.dp, vertical = if (compacto) 10.dp else 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(corBorda.copy(alpha = 0.18f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = Icons.Rounded.Warning,
        contentDescription = "Aviso de vencimento do plano",
        tint = corBorda,
        modifier = Modifier.size(22.dp)
      )
    }

    Column(
      Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = titulo,
        color = Color.White,
        fontSize = if (compacto) 13.5.sp else 14.5.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = subtitulo,
        color = Color(0xFFFDE68A),
        fontSize = if (compacto) 11.5.sp else 12.5.sp,
        lineHeight = 16.sp
      )
      Spacer(Modifier.height(2.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val fonteBtn = remember { MutableInteractionSource() }
        val focadoBtn by fonteBtn.collectIsFocusedAsState()
        val hoverBtn by fonteBtn.collectIsHoveredAsState()
        val destaqueBtn = focadoBtn || hoverBtn
        Row(
          Modifier
            .testTag("plan_expiry_warning_renew_button")
            .minimumInteractiveComponentSize()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (destaqueBtn) Color.White else corBorda)
            .hoverable(interactionSource = fonteBtn)
            .focusable(interactionSource = fonteBtn)
            .aoConfirmarTecla(aoConfirmar = aoRenovar)
            .clickable(interactionSource = fonteBtn, indication = null) { aoRenovar() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.Autorenew,
            contentDescription = null,
            tint = Color(0xFF090A0F),
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = "Renovar agora",
            color = Color(0xFF090A0F),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }
    }

    if (aoDispensar != null) {
      BotaoFecharDiscreto(
        tag = "plan_expiry_warning_dismiss",
        aoTocar = aoDispensar
      )
    }
  }
}

/**
 * Mensagem exibida caso a aba de TV ao Vivo seja temporariamente desativada no painel admin.
 */
@Composable
fun AvisoTvDesativadaAdmin() {
  Box(
    Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .widthIn(max = 460.dp)
        .border(1.dp, Cor.lineSoft, RoundedCornerShape(14.dp))
        .background(Cor.panel, RoundedCornerShape(14.dp))
        .padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = Icons.Rounded.LiveTv,
        contentDescription = null,
        tint = Cor.warn,
        modifier = Modifier.size(34.dp)
      )
      Text(
        "TV ao Vivo em pausa",
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        "Os canais ao vivo foram pausados temporariamente pelo administrador. Volte em breve!",
        color = Cor.muted,
        fontSize = 13.5.sp
      )
    }
  }
}

@Composable
private fun BotaoAcaoAnuncio(
  rotulo: String,
  tag: String,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover
  Row(
    Modifier
      .testTag(tag)
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(if (destaque) Color.White else Cor.accent)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      rotulo,
      color = Cor.sobreAccent,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.Bold
    )
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
      contentDescription = null,
      tint = Cor.sobreAccent,
      modifier = Modifier.size(14.dp)
    )
  }
}

@Composable
private fun BotaoFecharDiscreto(
  tag: String,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover
  Box(
    Modifier
      .testTag(tag)
      .size(48.dp)
      .clip(CircleShape)
      .background(if (destaque) Color(0x33FFFFFF) else Color.Transparent)
      .border(
        width = if (destaque) 1.5.dp else 0.dp,
        color = if (destaque) Color.White else Color.Transparent,
        shape = CircleShape
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Close,
      contentDescription = "Dispensar aviso",
      tint = Color(0xFFCBD5E1),
      modifier = Modifier.size(18.dp)
    )
  }
}
