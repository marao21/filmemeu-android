package com.filmemeu.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.filmemeu.app.ui.Cor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Vinheta cinematografica de abertura do MovFlix (estilo Netflix) antes do filme:
 * 1) Surge o nome completo "MovFlix" no centro com brilho sutil.
 * 2) O sufixo "ovFlix" recolhe/fecha suavemente para dentro do "M", deixando
 *    apenas o "M" brilhando centralizado na tela.
 * 3) Assim que o filme esta pronto por tras, feixes verticais cinematograficos
 *    acendem e o "M" da um zoom dramatico revelando o filme ja em reproducao.
 */
@Composable
fun AberturaMovFlix(
  videoPronto: Boolean,
  compacto: Boolean,
  esperaMaximaMs: Long = 0L,
  aoComecarZoom: () -> Unit,
  aoTerminar: () -> Unit
) {
  val prontoAtual by rememberUpdatedState(videoPronto)
  val aoZoomAtual by rememberUpdatedState(aoComecarZoom)
  val aoTerminarAtual by rememberUpdatedState(aoTerminar)

  val entrada = remember { Animatable(0f) }
  val recolherNome = remember { Animatable(0f) }
  val zoomM = remember { Animatable(0f) }
  var esperandoVideo by remember { mutableStateOf(false) }

  // Pulso suave do brilho azul e do nome "MovFlix" enquanto aguarda o carregamento.
  val pulsoInfinito = rememberInfiniteTransition(label = "pulso_m")
  val pulso by pulsoInfinito.animateFloat(
    initialValue = 0.88f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "pulso_brilho"
  )

  LaunchedEffect(Unit) {
    // Fase 1: aparece "MovFlix" completo com presenca cinematografica.
    entrada.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
    )

    // Mantem o nome completo "MovFlix" pulsando ate o video/tela estar pronto para entrar.
    esperandoVideo = true
    if (!prontoAtual) {
      if (esperaMaximaMs > 0L) {
        kotlinx.coroutines.withTimeoutOrNull(esperaMaximaMs) {
          snapshotFlow { prontoAtual }.first { it }
        }
      } else {
        snapshotFlow { prontoAtual }.first { it }
      }
    } else {
      delay(120)
    }
    esperandoVideo = false

    // Fase 2: ao entrar, recolhe "ovFlix" para o "M" e ja faz o zoom direto para dentro.
    recolherNome.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 220, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))
    )

    // Fase 3: inicia o video e faz o zoom estilo Netflix atraves do "M".
    aoZoomAtual()
    zoomM.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 320, easing = CubicBezierEasing(0.35f, 0f, 0.15f, 1f))
    )
    aoTerminarAtual()
  }

  val pEntrada = entrada.value
  val pRecolher = recolherNome.value
  val pZoom = zoomM.value

  val fundoAlpha = (1f - ((pZoom - 0.35f) / 0.65f).coerceIn(0f, 1f))
  val letraAlpha = pEntrada * (1f - ((pZoom - 0.18f) / 0.82f).coerceIn(0f, 1f))
  val escalaBase = 0.88f + (0.12f * pEntrada) + (0.28f * pRecolher)
  val escalaPulso = if (esperandoVideo) 0.98f + (pulso - 0.88f) * 0.22f else 1f
  val escalaZoom = 1f + (pZoom * pZoom * 7.2f)
  val escalaFinal = escalaBase * escalaPulso * escalaZoom

  val tamanhoFonte = if (compacto) 52.sp else 74.sp
  val larguraRestoFracao = (1f - pRecolher).coerceIn(0f, 1f)
  val alphaResto = (1f - pRecolher * 1.45f).coerceIn(0f, 1f)

  Box(
    Modifier
      .fillMaxSize()
      .graphicsLayer { alpha = fundoAlpha }
      .background(Color(0xFF040812)),
    contentAlignment = Alignment.Center
  ) {
    // Brilho radial e feixes verticais estilo Netflix na cor do MovFlix.
    Canvas(Modifier.fillMaxSize()) {
      val centro = Offset(size.width / 2f, size.height / 2f)
      val raioBase = size.minDimension * (0.34f + 0.12f * pRecolher + 0.45f * pZoom)
      val intensidadeGlow = (0.22f * pEntrada + 0.18f * pRecolher) *
        (if (esperandoVideo) pulso else 1f) *
        (1f - pZoom * 0.7f)

      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Cor.accent.copy(alpha = intensidadeGlow.coerceIn(0f, 0.55f)),
            Color(0xFF0284C7).copy(alpha = (intensidadeGlow * 0.45f).coerceIn(0f, 0.3f)),
            Color.Transparent
          ),
          center = centro,
          radius = raioBase.coerceAtLeast(1f)
        ),
        radius = raioBase,
        center = centro
      )

      // Feixes de luz verticais (efeito ribbon Netflix) quando o "M" fica sozinho e abre para o filme.
      val forcaFeixes = (pRecolher * 0.45f + pZoom * 0.95f).coerceIn(0f, 1f) *
        (1f - ((pZoom - 0.55f) / 0.45f).coerceIn(0f, 1f))
      if (forcaFeixes > 0.01f) {
        val coresFeixes = listOf(
          Color(0xFF38BDF8),
          Color(0xFF0EA5E9),
          Color(0xFF818CF8),
          Color(0xFF0284C7),
          Color(0xFF7DD3FC),
          Color(0xFF38BDF8),
          Color(0xFF6366F1),
          Color(0xFF0EA5E9)
        )
        val total = coresFeixes.size
        val larguraFaixa = size.width * (0.045f + 0.08f * pZoom)
        val aberturaTotal = size.width * (0.22f + 0.95f * pZoom)
        for (i in 0 until total) {
          val t = (i.toFloat() / (total - 1)) - 0.5f
          val x = centro.x + t * aberturaTotal
          val alphaFeixe = (forcaFeixes * (0.34f - kotlin.math.abs(t) * 0.25f)).coerceIn(0f, 0.45f)
          drawRect(
            brush = Brush.verticalGradient(
              colors = listOf(
                Color.Transparent,
                coresFeixes[i].copy(alpha = alphaFeixe),
                coresFeixes[i].copy(alpha = alphaFeixe * 1.25f),
                coresFeixes[i].copy(alpha = alphaFeixe),
                Color.Transparent
              )
            ),
            topLeft = Offset(x - larguraFaixa / 2f, 0f),
            size = Size(larguraFaixa, size.height)
          )
        }
      }
    }

    // Marca "MovFlix" -> recolhe "ovFlix" suavemente ate sobrar apenas o "M" no centro -> zoom.
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.graphicsLayer {
        scaleX = escalaFinal
        scaleY = escalaFinal
        alpha = letraAlpha
      }
    ) {
      Box(contentAlignment = Alignment.Center) {
        // Sombra suave ciano para dar profundidade cinematografica ao "M".
        Text(
          "M",
          color = Color(0xFF0284C7).copy(alpha = (0.45f + 0.35f * pRecolher).coerceIn(0f, 0.8f)),
          fontSize = tamanhoFonte,
          fontWeight = FontWeight.Black,
          modifier = Modifier.graphicsLayer {
            translationX = 3f
            translationY = 4f
          }
        )
        Text(
          "M",
          color = Cor.accent,
          fontSize = tamanhoFonte,
          fontWeight = FontWeight.Black
        )
      }

      // Sufixo "ovFlix" que encolhe a largura ate 0 px, centralizando o "M" automaticamente.
      Box(
        modifier = Modifier
          .clipToBounds()
          .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val larguraAtual = (placeable.width * larguraRestoFracao).roundToInt().coerceAtLeast(0)
            layout(larguraAtual, placeable.height) {
              if (larguraAtual > 0) {
                placeable.placeRelative(0, 0)
              }
            }
          }
          .graphicsLayer {
            alpha = alphaResto
            translationX = -pRecolher * 18f
          }
      ) {
        Text(
          "ovFlix",
          color = Cor.text,
          fontSize = tamanhoFonte,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      }
    }
  }
}
