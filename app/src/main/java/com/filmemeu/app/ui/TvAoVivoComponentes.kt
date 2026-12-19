package com.filmemeu.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.filmemeu.app.data.CanalTv

/**
 * Paleta vibrante por categoria de canal para dar ritmo visual a grade e ao destaque.
 */
internal fun corCategoriaTv(categoria: String): Color {
  val norm = categoria.trim().lowercase()
  return when {
    norm.contains("esport") || norm.contains("sport") || norm.contains("futebol") -> Color(0xFF10B981)
    norm.contains("film") || norm.contains("cine") || norm.contains("movie") -> Color(0xFFA78BFA)
    norm.contains("notic") || norm.contains("notíc") || norm.contains("news") || norm.contains("jornal") -> Color(0xFFFB7185)
    norm.contains("infant") || norm.contains("kid") || norm.contains("anima") || norm.contains("desenh") -> Color(0xFFFBBF24)
    norm.contains("music") || norm.contains("músic") || norm.contains("cultur") || norm.contains("art") -> Color(0xFFF472B6)
    norm.contains("doc") || norm.contains("ciênc") || norm.contains("scienc") -> Color(0xFF2DD4BF)
    else -> Cor.accent
  }
}

@Composable
internal fun PontoAoVivoPulsante(
  cor: Color = Color(0xFFEF4444),
  tamanho: Dp = 7.dp
) {
  val transicao = rememberInfiniteTransition(label = "pulso_ao_vivo")
  val alphaPulso by transicao.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900),
      repeatMode = RepeatMode.Reverse
    ),
    label = "pulso_alpha"
  )
  Box(
    Modifier
      .size(tamanho)
      .graphicsLayer { alpha = alphaPulso }
      .clip(CircleShape)
      .background(cor)
  )
}

@Composable
internal fun EmblemaLogoCanalTv(
  canal: CanalTv,
  corDestaque: Color,
  largura: Dp,
  altura: Dp,
  raioBorda: Dp = 12.dp,
  modifier: Modifier = Modifier
) {
  val ctx = LocalContext.current
  var logoFalhou by remember(canal.logo) { mutableStateOf(false) }
  val temLogo = !canal.logo.isNullOrBlank() && !logoFalhou

  Box(
    modifier = modifier
      .size(width = largura, height = altura)
      .clip(RoundedCornerShape(raioBorda))
      .background(
        if (temLogo) {
          Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0)))
        } else {
          Brush.linearGradient(
            listOf(
              corDestaque.copy(alpha = 0.30f),
              Color(0xFF131D31)
            )
          )
        }
      )
      .border(
        width = 1.dp,
        color = if (temLogo) Color(0x66FFFFFF) else corDestaque.copy(alpha = 0.45f),
        shape = RoundedCornerShape(raioBorda)
      ),
    contentAlignment = Alignment.Center
  ) {
    if (temLogo) {
      AsyncImage(
        model = ImageRequest.Builder(ctx)
          .data(canal.logo)
          .crossfade(true)
          .build(),
        contentDescription = canal.nome,
        contentScale = ContentScale.Fit,
        onError = { logoFalhou = true },
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 8.dp, vertical = 6.dp)
      )
    } else {
      val iniciais = canal.nome
        .split(" ", "-", "/")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "TV" }
      Text(
        text = iniciais,
        color = Color.White,
        fontSize = (altura.value * 0.34f).coerceIn(14f, 26f).sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.8.sp
      )
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BannerDestaqueCanalTv(
  canal: CanalTv,
  indiceNumero: Int,
  nomeLista: String,
  favorito: Boolean,
  ehTv: Boolean,
  compacto: Boolean,
  focoPrincipal: FocusRequester = remember { FocusRequester() },
  aoSubir: (() -> Unit)? = null,
  aoDescer: (() -> Unit)? = null,
  aoAssistir: () -> Unit,
  aoFavoritar: () -> Unit
) {
  val corCat = corCategoriaTv(canal.categoria)
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  val fonteFav = remember { MutableInteractionSource() }
  val favFocado by fonteFav.collectIsFocusedAsState()
  val favHovered by fonteFav.collectIsHoveredAsState()
  val favDestaque = favFocado || favHovered

  val escala by animateFloatAsState(
    targetValue = if (destaque && ehTv) 1.015f else 1f,
    animationSpec = spring(stiffness = 500f),
    label = "hero_tv_scale"
  )

  val numeroTexto = "CH ${indiceNumero.toString().padStart(2, '0')}"

  // Container visual externo NAO e focusable para evitar focos aninhados entre card e favorito.
  Row(
    Modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = escala
        scaleY = escala
      }
      .shadow(
        elevation = if (destaque) 16.dp else 8.dp,
        shape = RoundedCornerShape(18.dp),
        ambientColor = corCat.copy(alpha = 0.35f),
        spotColor = corCat.copy(alpha = 0.45f)
      )
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.linearGradient(
          listOf(
            Color(0xFF13223A),
            Color(0xFF0D1526),
            Color(0xFF10192D)
          )
        )
      )
      .background(
        Brush.radialGradient(
          colors = listOf(corCat.copy(alpha = 0.24f), Color.Transparent),
          radius = if (ehTv) 700f else 480f
        )
      )
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = if (destaque) Color.White else corCat.copy(alpha = 0.40f),
        shape = RoundedCornerShape(18.dp)
      )
      .padding(horizontal = if (compacto) 14.dp else 22.dp, vertical = if (compacto) 14.dp else 18.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 16.dp)
  ) {
    Row(
      Modifier
        .weight(1f)
        .focusRequester(focoPrincipal)
        .hoverable(interactionSource = fonte)
        .focusable(interactionSource = fonte)
        .onPreviewKeyEvent { ev ->
          if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          when (ev.key) {
            Key.DirectionUp -> {
              if (aoSubir != null) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoSubir()
                true
              } else {
                false
              }
            }
            Key.DirectionDown -> {
              if (aoDescer != null) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoDescer()
                true
              } else {
                false
              }
            }
            else -> false
          }
        }
        .aoConfirmarTecla(aoConfirmar = aoAssistir)
        .clickable(interactionSource = fonte, indication = null) {
          if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
          aoAssistir()
        },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 12.dp else 18.dp)
    ) {
      EmblemaLogoCanalTv(
        canal = canal,
        corDestaque = corCat,
        largura = if (ehTv) 124.dp else if (compacto) 84.dp else 102.dp,
        altura = if (ehTv) 80.dp else if (compacto) 60.dp else 68.dp,
        raioBorda = 14.dp
      )

      Column(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(if (compacto) 5.dp else 6.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            Modifier
              .clip(raioPilula)
              .background(Color(0x38EF4444))
              .border(1.dp, Color(0x88EF4444), raioPilula)
              .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            PontoAoVivoPulsante(tamanho = 6.dp)
            Text(
              text = "DESTAQUE AO VIVO",
              color = Color.White,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.7.sp
            )
          }

          Box(
            Modifier
              .clip(raioPilula)
              .background(Color(0x28FFFFFF))
              .padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            Text(
              text = numeroTexto,
              color = Color(0xFFE2E8F0),
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.6.sp
            )
          }
        }

        Text(
          text = canal.nome,
          color = Color.White,
          fontSize = if (ehTv) 22.sp else if (compacto) 17.sp else 19.sp,
          fontWeight = FontWeight.Black,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "$nomeLista · ${canal.categoria}",
            color = Color(0xFFCBD5E1),
            fontSize = if (ehTv) 13.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (canal.alternativas.size > 1) {
            Row(
              Modifier
                .clip(raioPilula)
                .background(corCat.copy(alpha = 0.18f))
                .border(1.dp, corCat.copy(alpha = 0.45f), raioPilula)
                .padding(horizontal = 7.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.SignalCellularAlt,
                contentDescription = null,
                tint = corCat,
                modifier = Modifier.size(11.dp)
              )
              Text(
                text = "${canal.alternativas.size} links",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        if (!ehTv || !compacto) {
          Row(
            Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              Modifier
                .clip(raioPilula)
                .background(
                  Brush.horizontalGradient(
                    listOf(Cor.accent, Cor.accentStrong)
                  )
                )
                .padding(horizontal = if (ehTv) 16.dp else 13.dp, vertical = if (ehTv) 8.dp else 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Cor.sobreAccent,
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = "Assistir agora",
                color = Cor.sobreAccent,
                fontSize = if (ehTv) 13.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold
              )
            }
          }
        }
      }
    }

    Box(
      Modifier
        .testTag("tv_hero_favorite_button")
        .semantics { contentDescription = if (favorito) "Remover dos favoritos" else "Favoritar canal" }
        .size(48.dp)
        .clip(CircleShape)
        .background(if (favDestaque) Color.White else Color(0x33090A0F))
        .border(
          width = if (favDestaque) 2.dp else 1.dp,
          color = if (favDestaque) Color.White else Color(0x33FFFFFF),
          shape = CircleShape
        )
        .hoverable(interactionSource = fonteFav)
        .focusable(interactionSource = fonteFav)
        .onPreviewKeyEvent { ev ->
          if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          when (ev.key) {
            Key.DirectionUp -> {
              if (aoSubir != null) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoSubir()
                true
              } else {
                false
              }
            }
            Key.DirectionDown -> {
              if (aoDescer != null) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoDescer()
                true
              } else {
                false
              }
            }
            else -> false
          }
        }
        .aoConfirmarTecla(aoConfirmar = aoFavoritar)
        .clickable(interactionSource = fonteFav, indication = null) {
          if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
          aoFavoritar()
        },
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline,
        contentDescription = null,
        tint = when {
          favDestaque -> Color(0xFF090A0F)
          favorito -> Cor.warn
          else -> Color(0xFFE2E8F0)
        },
        modifier = Modifier.size(21.dp)
      )
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CardCanalTvVisual(
  canal: CanalTv,
  numeroCanal: Int,
  favorito: Boolean,
  ehTv: Boolean,
  compacto: Boolean,
  focoCard: FocusRequester = remember { FocusRequester() },
  aoNavegarVertical: ((subir: Boolean) -> Boolean)? = null,
  aoAssistir: () -> Unit,
  aoFavoritar: () -> Unit
) {
  val corCat = corCategoriaTv(canal.categoria)
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  val fonteFav = remember { MutableInteractionSource() }
  val favFocado by fonteFav.collectIsFocusedAsState()
  val favHovered by fonteFav.collectIsHoveredAsState()
  val favDestaque = favFocado || favHovered

  val escala by animateFloatAsState(
    targetValue = if (destaque) (if (ehTv) 1.04f else 1.02f) else 1f,
    animationSpec = spring(stiffness = 520f),
    label = "tv_card_scale"
  )
  val corBorda by animateColorAsState(
    targetValue = if (destaque) Color.White else Color(0xFF232C42),
    label = "tv_card_border"
  )

  val numeroStr = numeroCanal.toString().padStart(2, '0')

  // Container visual externo NAO recebe foco; corpo e favorito sao irmaos para navegacao livre.
  Box(
    Modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = escala
        scaleY = escala
      }
      .shadow(
        elevation = if (destaque) 14.dp else 4.dp,
        shape = RoundedCornerShape(16.dp),
        ambientColor = if (destaque) corCat.copy(alpha = 0.4f) else Color.Black,
        spotColor = if (destaque) corCat.copy(alpha = 0.5f) else Color.Black
      )
      .clip(RoundedCornerShape(16.dp))
      .background(
        Brush.verticalGradient(
          if (destaque) {
            listOf(Color(0xFF1D2B44), Color(0xFF11192B))
          } else {
            listOf(Color(0xFF151C2C), Color(0xFF0E1320))
          }
        )
      )
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = corBorda,
        shape = RoundedCornerShape(16.dp)
      )
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .focusRequester(focoCard)
        .hoverable(interactionSource = fonte)
        .focusable(interactionSource = fonte)
        .onPreviewKeyEvent { ev ->
          if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          when (ev.key) {
            Key.DirectionUp -> {
              runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
              aoNavegarVertical?.invoke(true) == true
            }
            Key.DirectionDown -> {
              runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
              aoNavegarVertical?.invoke(false) == true
            }
            else -> false
          }
        }
        .aoConfirmarTecla(aoConfirmar = aoAssistir)
        .clickable(interactionSource = fonte, indication = null) {
          if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
          aoAssistir()
        }
    ) {
      // Palco superior com brilho da categoria, numero do canal e emblema legivel do canal
      Box(
        Modifier
          .fillMaxWidth()
          .height(if (ehTv) 104.dp else if (compacto) 88.dp else 96.dp)
          .background(
            Brush.radialGradient(
              colors = listOf(
                corCat.copy(alpha = if (destaque) 0.34f else 0.18f),
                Color.Transparent
              ),
              radius = 280f
            )
          )
          .padding(8.dp)
      ) {
        Row(
          Modifier
            .align(Alignment.TopStart)
            .clip(raioPilula)
            .background(Color(0xB3090A0F))
            .border(1.dp, Color(0x33FFFFFF), raioPilula)
            .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Box(
            Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(corCat)
          )
          Text(
            text = numeroStr,
            color = Color(0xFFE2E8F0),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }

        EmblemaLogoCanalTv(
          canal = canal,
          corDestaque = corCat,
          largura = if (ehTv) 104.dp else 88.dp,
          altura = if (ehTv) 54.dp else 46.dp,
          raioBorda = 11.dp,
          modifier = Modifier.align(Alignment.Center)
        )
      }

      // Rodape do card com titulo, categoria, links extras e chamada visual de reproducao
      Column(
        Modifier
          .fillMaxWidth()
          .background(Color(0x7A090D16))
          .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        Text(
          text = canal.nome,
          color = Color.White,
          fontSize = if (ehTv) 14.5.sp else 13.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Text(
              text = canal.categoria,
              color = Color(0xFF94A3B8),
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (canal.alternativas.size > 1) {
              Box(
                Modifier
                  .clip(raioPilula)
                  .background(corCat.copy(alpha = 0.16f))
                  .padding(horizontal = 5.dp, vertical = 1.dp)
              ) {
                Text(
                  text = "${canal.alternativas.size}x",
                  color = corCat,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }
          }

          Box(
            Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(if (destaque) Cor.accent else Color(0x26FFFFFF)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = "Assistir ${canal.nome}",
              tint = if (destaque) Cor.sobreAccent else Color.White,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }

    // Botao de favorito irmao do card (sem aninhamento) no canto superior direito
    Box(
      Modifier
        .align(Alignment.TopEnd)
        .padding(top = 6.dp, end = 6.dp)
        .testTag("tv_favorite_button_${canal.id}")
        .semantics { contentDescription = if (favorito) "Remover dos favoritos" else "Favoritar canal" }
        .size(48.dp)
        .clip(CircleShape)
        .background(
          when {
            favDestaque -> Color.White
            favorito -> Color(0x33FBBF24)
            else -> Color(0x66090A0F)
          }
        )
        .border(
          width = if (favDestaque) 2.dp else 0.dp,
          color = if (favDestaque) Color.White else Color.Transparent,
          shape = CircleShape
        )
        .hoverable(interactionSource = fonteFav)
        .focusable(interactionSource = fonteFav)
        .onPreviewKeyEvent { ev ->
          if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          when (ev.key) {
            Key.DirectionUp -> {
              runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
              aoNavegarVertical?.invoke(true) == true
            }
            Key.DirectionDown -> {
              runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
              aoNavegarVertical?.invoke(false) == true
            }
            else -> false
          }
        }
        .aoConfirmarTecla(aoConfirmar = aoFavoritar)
        .clickable(interactionSource = fonteFav, indication = null) {
          if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
          aoFavoritar()
        },
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline,
        contentDescription = null,
        tint = when {
          favDestaque -> Color(0xFF090A0F)
          favorito -> Cor.warn
          else -> Color(0xFFCBD5E1)
        },
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CampoBuscaTv(
  valor: String,
  aoMudar: (String) -> Unit,
  modifier: Modifier = Modifier,
  focoCampo: FocusRequester = remember { FocusRequester() },
  aoSubir: (() -> Unit)? = null,
  aoDescer: (() -> Unit)? = null,
  aoEsquerda: (() -> Unit)? = null,
  aoDireita: (() -> Unit)? = null
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val focusManager = LocalFocusManager.current
  val teclado = LocalSoftwareKeyboardController.current
  val inputMode = LocalInputModeManager.current

  fun sairParaCima() {
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    teclado?.hide()
    if (aoSubir != null) aoSubir() else focusManager.moveFocus(FocusDirection.Up)
  }

  fun sairParaBaixo() {
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    teclado?.hide()
    if (aoDescer != null) aoDescer() else focusManager.moveFocus(FocusDirection.Down)
  }

  Row(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(Color(0xFF101624))
      .border(
        width = if (focado) 2.dp else 1.dp,
        color = if (focado) Cor.accent else Color(0xFF263149),
        shape = RoundedCornerShape(14.dp)
      )
      .padding(start = 12.dp, top = 6.dp, end = if (valor.isNotEmpty()) 4.dp else 12.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = null,
      tint = if (focado) Cor.accent else Cor.muted,
      modifier = Modifier.size(19.dp)
    )
    Box(Modifier.weight(1f)) {
      if (valor.isEmpty()) {
        Text(
          text = "Buscar canal ou categoria...",
          color = Cor.placeholder,
          fontSize = 13.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      BasicTextField(
        value = valor,
        onValueChange = aoMudar,
        singleLine = true,
        interactionSource = fonte,
        textStyle = LocalTextStyle.current.copy(
          color = Cor.text,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Medium
        ),
        cursorBrush = SolidColor(Cor.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
          onSearch = { sairParaBaixo() }
        ),
        modifier = Modifier
          .fillMaxWidth()
          .focusRequester(focoCampo)
          .onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (ev.key) {
              Key.DirectionUp -> {
                sairParaCima()
                true
              }
              Key.DirectionDown -> {
                sairParaBaixo()
                true
              }
              Key.DirectionLeft -> if (valor.isEmpty()) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                teclado?.hide()
                if (aoEsquerda != null) aoEsquerda() else focusManager.moveFocus(FocusDirection.Left)
                true
              } else {
                false
              }
              Key.DirectionRight -> if (valor.isEmpty()) {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                teclado?.hide()
                if (aoDireita != null) aoDireita() else focusManager.moveFocus(FocusDirection.Right)
                true
              } else {
                false
              }
              Key.Escape -> if (focado) {
                sairParaCima()
                true
              } else {
                false
              }
              else -> false
            }
          }
          .testTag("tv_search_input")
      )
    }
    if (valor.isNotEmpty()) {
      val fonteLimpar = remember { MutableInteractionSource() }
      val limparFocado by fonteLimpar.collectIsFocusedAsState()
      Box(
        Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (limparFocado) Color.White else Color.Transparent)
          .hoverable(interactionSource = fonteLimpar)
          .focusable(interactionSource = fonteLimpar)
          .onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (ev.key) {
              Key.DirectionUp -> {
                sairParaCima()
                true
              }
              Key.DirectionDown -> {
                sairParaBaixo()
                true
              }
              else -> false
            }
          }
          .aoConfirmarTecla {
            aoMudar("")
            runCatching { focoCampo.requestFocus() }
          }
          .clickable(interactionSource = fonteLimpar, indication = null) {
            aoMudar("")
            if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
          },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Limpar busca",
          tint = if (limparFocado) Cor.bg else Cor.muted,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PilulaTvFiltro(
  texto: String,
  selecionada: Boolean,
  compacta: Boolean = false,
  tag: String,
  corIndicador: Color? = null,
  modifier: Modifier = Modifier,
  aoSubir: (() -> Unit)? = null,
  aoDescer: (() -> Unit)? = null,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focada by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focada || hovered
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  Row(
    modifier = modifier
      .testTag(tag)
      .heightIn(min = if (compacta) 38.dp else 44.dp)
      .clip(raioPilula)
      .background(
        when {
          destaque -> Brush.horizontalGradient(listOf(Color.White, Color(0xFFE2E8F0)))
          selecionada -> Brush.horizontalGradient(listOf(Cor.accent, Cor.accentStrong))
          else -> Brush.horizontalGradient(listOf(Color(0xFF151C2C), Color(0xFF111624)))
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = when {
          destaque -> Color.White
          selecionada -> Cor.accent
          else -> Color(0xFF28324A)
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key) {
          Key.DirectionUp -> if (aoSubir != null) {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoSubir()
            true
          } else {
            false
          }
          Key.DirectionDown -> if (aoDescer != null) {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoDescer()
            true
          } else {
            false
          }
          else -> false
        }
      }
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) {
        if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
        aoTocar()
      }
      .padding(
        horizontal = if (compacta) 13.dp else 16.dp,
        vertical = if (compacta) 7.dp else 9.dp
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (corIndicador != null && !selecionada && !destaque) {
      Box(
        Modifier
          .size(6.dp)
          .clip(CircleShape)
          .background(corIndicador)
      )
    }
    Text(
      text = texto,
      color = when {
        destaque -> Color(0xFF090A0F)
        selecionada -> Cor.sobreAccent
        else -> Color(0xFFE2E8F0)
      },
      fontSize = if (compacta) 12.sp else 13.sp,
      fontWeight = if (selecionada || destaque) FontWeight.ExtraBold else FontWeight.SemiBold,
      maxLines = 1
    )
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BotaoAtualizarTv(
  carregando: Boolean,
  focoBotao: FocusRequester = remember { FocusRequester() },
  aoTocar: () -> Unit,
  aoSubir: () -> Unit,
  aoDescer: (() -> Unit)? = null
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  Box(
    Modifier
      .testTag("tv_refresh_button")
      .size(48.dp)
      .clip(CircleShape)
      .background(if (destaque) Color.White else Color(0xFF161E30))
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Color(0xFF2C3852),
        shape = CircleShape
      )
      .focusRequester(focoBotao)
      .hoverable(enabled = !carregando, interactionSource = fonte)
      .focusable(enabled = !carregando, interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key) {
          Key.DirectionUp -> {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoSubir()
            true
          }
          Key.DirectionDown -> if (aoDescer != null) {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoDescer()
            true
          } else {
            false
          }
          else -> false
        }
      }
      .aoConfirmarTecla(habilitado = !carregando, aoConfirmar = aoTocar)
      .clickable(enabled = !carregando, interactionSource = fonte, indication = null) {
        if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
        aoTocar()
      },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Refresh,
      contentDescription = "Atualizar canais",
      tint = if (destaque) Cor.bg else Cor.text,
      modifier = Modifier.size(20.dp)
    )
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BotaoGerenciarListasTv(
  compacto: Boolean,
  focoBotao: FocusRequester = remember { FocusRequester() },
  aoTocar: () -> Unit,
  aoSubir: () -> Unit,
  aoDescer: (() -> Unit)? = null
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  Row(
    Modifier
      .testTag("tv_manage_playlists_button")
      .heightIn(min = 48.dp)
      .clip(raioPilula)
      .background(if (destaque) Color.White else Color(0xFF161E30))
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Color(0xFF2C3852),
        shape = raioPilula
      )
      .focusRequester(focoBotao)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key) {
          Key.DirectionUp -> {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoSubir()
            true
          }
          Key.DirectionDown -> if (aoDescer != null) {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoDescer()
            true
          } else {
            false
          }
          else -> false
        }
      }
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) {
        if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
        aoTocar()
      }
      .padding(horizontal = if (compacto) 12.dp else 15.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
      contentDescription = "Gerenciar listas de TV",
      tint = if (destaque) Cor.bg else Cor.accent,
      modifier = Modifier.size(19.dp)
    )
    Text(
      text = "Listas",
      color = if (destaque) Cor.bg else Cor.text,
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold
    )
  }
}
