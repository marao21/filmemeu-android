package com.filmemeu.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.ResultadoLoginGoogle
import kotlinx.coroutines.launch

private object GoogleCores {
  val Azul = Color(0xFF4285F4)
  val Vermelho = Color(0xFFEA4335)
  val Amarelo = Color(0xFFFBBC05)
  val Verde = Color(0xFF34A853)
  val TextoEscuro = Color(0xFF1F2937)
}

/**
 * Tela de entrada exclusiva via conta Google (Credential Manager + Firebase Auth).
 *
 * Responsiva para celular (retrato/paisagem), tablet e TV com foco inicial no botao do Google.
 */
@Composable
fun TelaLogin(
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoMudarCarregando: (Boolean) -> Unit = {},
  aoEntrar: () -> Unit,
  aoContinuarSemLogin: (() -> Unit)? = null
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val focoBotaoGoogle = remember { FocusRequester() }

  var recado by remember { mutableStateOf<String?>(null) }
  var erro by remember { mutableStateOf(false) }
  var trabalhando by remember { mutableStateOf(false) }
  var jaIniciouEnvio by remember { mutableStateOf(false) }

  LaunchedEffect(trabalhando) {
    if (trabalhando) {
      jaIniciouEnvio = true
      aoMudarCarregando(true)
    } else if (jaIniciouEnvio) {
      jaIniciouEnvio = false
      aoMudarCarregando(false)
    }
  }

  LaunchedEffect(Unit) {
    aoRegistrarRecuperarFoco {
      runCatching { focoBotaoGoogle.requestFocus() }
    }
    runCatching { focoBotaoGoogle.requestFocus() }
  }

  fun entrarComGoogle() {
    if (trabalhando) return
    recado = null
    erro = false
    trabalhando = true

    escopo.launch {
      val resultado = Conta.entrarComGoogle(ctx)
      trabalhando = false
      when (resultado) {
        ResultadoLoginGoogle.Sucesso -> aoEntrar()
        ResultadoLoginGoogle.Cancelado -> {
          recado = null
          erro = false
        }
        is ResultadoLoginGoogle.Erro -> {
          recado = resultado.mensagem
          erro = true
        }
      }
    }
  }

  val subtitulo = "Conecte sua conta Google para sincronizar seus perfis e continuar de onde parou em qualquer aparelho."

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Cor.bg)
  ) {
    val telaLarga = maxWidth >= 560.dp
    val alturaCompacta = maxHeight < 460.dp
    val larguraMax = if (maxWidth >= 900.dp) 760.dp else 680.dp
    val paddingExterno = if (alturaCompacta) 12.dp else 24.dp
    val paddingPainel = if (alturaCompacta) 18.dp else 28.dp

    @Composable
    fun PainelGoogle(modifier: Modifier = Modifier) {
      Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Text(
          "Acesso exclusivo Google",
          color = Cor.text,
          fontSize = if (alturaCompacta) 16.sp else 18.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(if (alturaCompacta) 6.dp else 8.dp))
        Text(
          "Sem senha para lembrar. Entre com um toque usando a conta Google do aparelho.",
          color = Cor.muted,
          fontSize = if (alturaCompacta) 12.sp else 13.5.sp,
          textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(if (alturaCompacta) 14.dp else 20.dp))

        BotaoGoogle(
          carregando = trabalhando,
          compacto = alturaCompacta,
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoBotaoGoogle)
        ) {
          entrarComGoogle()
        }

        if (aoContinuarSemLogin != null) {
          Spacer(Modifier.height(if (alturaCompacta) 10.dp else 12.dp))
          Botao(
            texto = "Continuar sem login",
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("skip_login_button"),
            jeito = Jeito.COMUM,
            pequeno = alturaCompacta,
            ligado = !trabalhando
          ) {
            aoContinuarSemLogin()
          }
        }

        if (recado != null) {
          Spacer(Modifier.height(if (alturaCompacta) 10.dp else 14.dp))
          Text(
            recado!!,
            color = if (erro) Cor.danger else Cor.muted,
            fontSize = if (alturaCompacta) 12.sp else 13.sp,
            textAlign = TextAlign.Center
          )
        }
      }
    }

    Column(
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(paddingExterno),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      if (telaLarga) {
        Row(
          Modifier
            .widthIn(max = larguraMax)
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, raio)
            .background(Cor.panel, raio)
            .padding(paddingPainel),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(
            Modifier
              .weight(0.44f)
              .padding(end = if (alturaCompacta) 16.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            MarcaMovFlix(tamanho = if (alturaCompacta) 48 else 60)
            Spacer(Modifier.height(if (alturaCompacta) 10.dp else 14.dp))
            Text(
              "MovFlix",
              color = Cor.text,
              fontSize = if (alturaCompacta) 22.sp else 28.sp,
              fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
              subtitulo,
              color = Cor.muted,
              fontSize = if (alturaCompacta) 12.sp else 13.5.sp,
              textAlign = TextAlign.Center
            )
          }

          Box(
            Modifier
              .width(1.dp)
              .height(if (alturaCompacta) 140.dp else 185.dp)
              .background(Cor.lineSoft)
          )

          PainelGoogle(
            Modifier
              .weight(0.56f)
              .padding(start = if (alturaCompacta) 16.dp else 24.dp)
          )
        }
      } else {
        Column(
          Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, raio)
            .background(Cor.panel, raio)
            .padding(paddingPainel),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          MarcaMovFlix(tamanho = if (alturaCompacta) 44 else 56)
          Spacer(Modifier.height(if (alturaCompacta) 8.dp else 14.dp))
          Text(
            "MovFlix",
            color = Cor.text,
            fontSize = if (alturaCompacta) 22.sp else 26.sp,
            fontWeight = FontWeight.Bold
          )
          Spacer(Modifier.height(6.dp))
          Text(
            subtitulo,
            color = Cor.muted,
            fontSize = if (alturaCompacta) 12.sp else 13.5.sp,
            textAlign = TextAlign.Center
          )
          Spacer(Modifier.height(if (alturaCompacta) 14.dp else 22.dp))
          PainelGoogle(Modifier.fillMaxWidth())
        }
      }
    }
  }
}

@Composable
private fun BotaoGoogle(
  carregando: Boolean,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  Row(
    modifier = modifier
      .testTag("google_sign_in_button")
      .heightIn(min = 50.dp)
      .alpha(if (carregando) 0.72f else 1f)
      .clip(raio8)
      .background(Color.White)
      .border(
        width = if (destaque) 3.dp else 1.dp,
        color = if (destaque) Cor.accent else Cor.lineSoft,
        shape = raio8
      )
      .hoverable(enabled = !carregando, interactionSource = fonte)
      .focusable(enabled = !carregando, interactionSource = fonte)
      .aoConfirmarTecla(habilitado = !carregando, aoConfirmar = aoTocar)
      .clickable(enabled = !carregando, interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 16.dp, vertical = if (compacto) 10.dp else 13.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (carregando) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        color = GoogleCores.Azul,
        strokeWidth = 2.5.dp
      )
      Spacer(Modifier.width(10.dp))
      Text(
        "Conectando com o Google...",
        color = GoogleCores.TextoEscuro,
        fontSize = if (compacto) 13.5.sp else 15.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
    } else {
      IconeGoogleG(Modifier.size(20.dp))
      Spacer(Modifier.width(12.dp))
      Text(
        "Continuar com o Google",
        color = GoogleCores.TextoEscuro,
        fontSize = if (compacto) 14.sp else 15.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun IconeGoogleG(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val traco = size.minDimension * 0.20f
    val margem = traco / 2f
    val diametro = size.minDimension - traco
    val topLeft = Offset(margem, margem)
    val arcSize = Size(diametro, diametro)

    drawArc(
      color = GoogleCores.Vermelho,
      startAngle = -145f,
      sweepAngle = 105f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = traco, cap = StrokeCap.Butt)
    )
    drawArc(
      color = GoogleCores.Amarelo,
      startAngle = 140f,
      sweepAngle = 78f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = traco, cap = StrokeCap.Butt)
    )
    drawArc(
      color = GoogleCores.Verde,
      startAngle = 42f,
      sweepAngle = 102f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = traco, cap = StrokeCap.Butt)
    )
    drawArc(
      color = GoogleCores.Azul,
      startAngle = -5f,
      sweepAngle = 52f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = traco, cap = StrokeCap.Butt)
    )
    val yCentro = size.height / 2f
    drawLine(
      color = GoogleCores.Azul,
      start = Offset(size.width * 0.50f, yCentro),
      end = Offset(size.width * 0.92f, yCentro),
      strokeWidth = traco,
      cap = StrokeCap.Butt
    )
  }
}

/**
 * A marca da casa: o M em destaque, como no site.
 */
@Composable
fun MarcaMovFlix(tamanho: Int = 40, modifier: Modifier = Modifier) {
  Box(
    modifier
      .size(tamanho.dp)
      .background(Cor.accent, RoundedCornerShape((tamanho / 4).dp)),
    contentAlignment = Alignment.Center
  ) {
    Text(
      "M",
      color = Cor.bg,
      fontSize = (tamanho * 0.58f).sp,
      fontWeight = FontWeight.Black
    )
  }
}

/** O nome escrito como no site: o M aceso, o resto claro. */
@Composable
fun NomeMovFlix(tamanho: Int = 20, modifier: Modifier = Modifier) {
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Text("M", color = Cor.accent, fontSize = tamanho.sp, fontWeight = FontWeight.Black)
    Text("ovFlix", color = Cor.text, fontSize = tamanho.sp, fontWeight = FontWeight.Bold)
  }
}

/** Um espaco em branco com a altura pedida, para o ritmo do site. */
@Composable
fun Vao(altura: Int) {
  Spacer(Modifier.height(altura.dp))
}

/** O mesmo, na horizontal. */
@Composable
fun VaoH(largura: Int) {
  Spacer(Modifier.width(largura.dp))
}
