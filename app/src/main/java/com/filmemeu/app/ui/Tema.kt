package com.filmemeu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision

/** Garante resposta imediata de cliques pelo controle remoto (OK / Enter / NumPadEnter / ButtonA) na TV Box. */
fun Modifier.aoConfirmarTecla(
  habilitado: Boolean = true,
  aoConfirmar: () -> Unit
): Modifier = this.onPreviewKeyEvent { ev ->
  if (!habilitado) return@onPreviewKeyEvent false
  val ehOk = ev.key == Key.DirectionCenter ||
    ev.key == Key.Enter ||
    ev.key == Key.NumPadEnter ||
    ev.key == Key.ButtonA
  if (!ehOk) return@onPreviewKeyEvent false
  when (ev.type) {
    KeyEventType.KeyDown -> {
      if (ev.nativeKeyEvent.repeatCount == 0) {
        aoConfirmar()
      }
      true
    }
    KeyEventType.KeyUp -> true
    else -> false
  }
}

/** Identifica dispositivos de TV (TV Box / Google TV / sem tela de toque). */
@Composable
fun rememberEhTv(): Boolean {
  val ctx = LocalContext.current
  return remember(ctx) {
    val pm = ctx.packageManager
    val uiMode = ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val modoTv = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val leanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val semToque = !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val semTelefonia = !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) &&
      ctx.resources.configuration.navigation == Configuration.NAVIGATION_DPAD
    modoTv || leanback || semToque || semTelefonia
  }
}

/**
 * As cores do site, uma a uma.
 *
 * Sao as mesmas do :root do style.css. Mudando ali, muda aqui: e a unica
 * forma de o aplicativo e o site continuarem parecendo a mesma casa.
 */
object Cor {
  val bg = Color(0xFF090A0F)
  val bgSoft = Color(0xFF13151D)
  val panel = Color(0xFF181B24)
  val line = Color(0xFF222633)
  val lineSoft = Color(0xFF2D3242)
  val text = Color(0xFFF8FAFC)
  val muted = Color(0xFFA1A7B5)
  val accent = Color(0xFF38BDF8)
  val accentStrong = Color(0xFF0EA5E9)
  val hls = Color(0xFFA78BFA)
  val mp4 = Color(0xFF34D399)
  val warn = Color(0xFFFBBF24)
  val danger = Color(0xFFF87171)

  /** A cor do texto dentro do botao primario. */
  val sobreAccent = Color(0xFF06101B)
  val placeholder = Color(0xFF6B7280)
}

/** --radius: 10px */
val raio = RoundedCornerShape(10.dp)
val raio8 = RoundedCornerShape(8.dp)
val raioPilula = RoundedCornerShape(999.dp)

val corpo = TextStyle(color = Cor.text, fontSize = 15.sp, lineHeight = 23.sp)

/**
 * Como o botao do site se parece.
 *
 * Tres jeitos, os mesmos tres do CSS: o comum, o primario e o fantasma. O
 * foco existe aqui de verdade, e nao so no hover, porque numa TV o controle
 * remoto nao tem onde passar o mouse: o anel de foco e a unica forma de
 * saber onde se esta.
 */
enum class Jeito { COMUM, PRIMARIO, FANTASMA, PERIGO }

@Composable
fun Botao(
  texto: String,
  modifier: Modifier = Modifier,
  jeito: Jeito = Jeito.COMUM,
  pequeno: Boolean = false,
  ligado: Boolean = true,
  pilula: Boolean = false,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = if (pilula) raioPilula else raio8

  val fundo = when (jeito) {
    Jeito.PRIMARIO -> if (pilula) {
      if (destaque) Color.White else Color(0xFFE5E7EB)
    } else {
      if (destaque) Cor.accent else Cor.accentStrong
    }
    Jeito.FANTASMA -> if (destaque) Color(0x28FFFFFF) else Color.Transparent
    Jeito.PERIGO -> if (destaque) Color(0xFF991B1B) else Color(0xFF7F1D1D)
    Jeito.COMUM -> if (pilula) {
      if (destaque) Color(0x44FFFFFF) else Color(0x29FFFFFF)
    } else {
      if (destaque) Cor.line else Cor.bgSoft
    }
  }
  val letra = when (jeito) {
    Jeito.PRIMARIO -> if (pilula) Color(0xFF090A0F) else Cor.sobreAccent
    Jeito.FANTASMA -> if (destaque) Cor.text else Cor.muted
    Jeito.PERIGO -> Cor.text
    Jeito.COMUM -> Color.White
  }
  val borda = when (jeito) {
    Jeito.PRIMARIO -> if (destaque) Color.White else if (pilula) Color(0xFFE5E7EB) else Cor.accentStrong
    Jeito.FANTASMA -> if (destaque) Color.White else Color.Transparent
    Jeito.PERIGO -> if (destaque) Color.White else Color(0xFF991B1B)
    Jeito.COMUM -> if (destaque) Color.White else Cor.lineSoft
  }

  Box(
    modifier = modifier
      .alpha(if (ligado) 1f else 0.55f)
      .border(if (destaque) 2.dp else 1.dp, borda, forma)
      .background(fundo, forma)
      .hoverable(enabled = ligado, interactionSource = fonte)
      .focusable(enabled = ligado, interactionSource = fonte)
      .aoConfirmarTecla(habilitado = ligado, aoConfirmar = aoTocar)
      .clickable(enabled = ligado, interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (pequeno) 14.dp else 18.dp,
        vertical = if (pequeno) 8.dp else 11.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      texto,
      color = letra,
      fontSize = if (pequeno) 13.sp else 14.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1
    )
  }
}

/** O `link-button` do site: texto puro que se acende ao receber o foco ou hover. */
@Composable
fun BotaoTexto(
  texto: String,
  modifier: Modifier = Modifier,
  tamanho: Int = 13,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  Text(
    texto,
    color = if (focado || hovered) Cor.text else Cor.muted,
    fontSize = tamanho.sp,
    modifier = modifier
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(vertical = 6.dp, horizontal = 4.dp)
  )
}

/**
 * O campo de texto do site.
 *
 * O contorno acende no foco, igual ao `:focus` do CSS: numa TV e por ele
 * que a pessoa sabe que o que digitar vai cair ali.
 */
@Composable
fun Campo(
  rotulo: String?,
  valor: String,
  aoMudar: (String) -> Unit,
  modifier: Modifier = Modifier,
  dica: String = "",
  senha: Boolean = false,
  email: Boolean = false,
  numero: Boolean = false,
  compacto: Boolean = false,
  acaoDoTeclado: ImeAction = ImeAction.Next,
  aoEnviar: (() -> Unit)? = null
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  var mostrarSenha by remember { mutableStateOf(false) }

  androidx.compose.foundation.layout.Column(modifier) {
    if (rotulo != null) {
      Text(
        rotulo,
        color = Cor.muted,
        fontSize = if (compacto) 12.sp else 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = if (compacto) 4.dp else 6.dp)
      )
    }
    Row(
      Modifier
        .fillMaxWidth()
        .border(if (focado) 2.dp else 1.dp, if (focado) Cor.accentStrong else Cor.lineSoft, raio8)
        .background(Cor.bg, raio8)
        .padding(
          start = 12.dp,
          end = if (senha) 6.dp else 12.dp,
          top = if (compacto) 6.dp else 8.dp,
          bottom = if (compacto) 6.dp else 8.dp
        ),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        Modifier
          .weight(1f)
          .padding(vertical = if (compacto) 2.dp else 3.dp)
      ) {
        if (valor.isEmpty() && dica.isNotEmpty()) {
          Text(dica, color = Cor.placeholder, fontSize = if (compacto) 13.sp else 14.sp)
        }
        BasicTextField(
          value = valor,
          onValueChange = aoMudar,
          singleLine = true,
          interactionSource = fonte,
          textStyle = LocalTextStyle.current.copy(
            color = Cor.text,
            fontSize = if (compacto) 13.sp else 14.sp
          ),
          cursorBrush = SolidColor(Cor.accent),
          visualTransformation =
            if (senha && !mostrarSenha) PasswordVisualTransformation() else VisualTransformation.None,
          keyboardOptions = KeyboardOptions(
            keyboardType = when {
              senha -> KeyboardType.Password
              email -> KeyboardType.Email
              numero -> KeyboardType.Number
              else -> KeyboardType.Text
            },
            imeAction = acaoDoTeclado
          ),
          keyboardActions = KeyboardActions(
            onDone = { aoEnviar?.invoke() }
          ),
          modifier = Modifier.fillMaxWidth()
        )
      }

      if (senha) {
        val fonteOlho = remember { MutableInteractionSource() }
        val focadoOlho by fonteOlho.collectIsFocusedAsState()
        Box(
          Modifier
            .testTag("toggle_password_visibility")
            .size(if (compacto) 28.dp else 32.dp)
            .clip(CircleShape)
            .background(if (focadoOlho) Color(0xFF1A2942) else Color.Transparent)
            .border(
              width = if (focadoOlho) 1.5.dp else 0.dp,
              color = if (focadoOlho) Cor.accent else Color.Transparent,
              shape = CircleShape
            )
            .focusable(interactionSource = fonteOlho)
            .clickable(interactionSource = fonteOlho, indication = null) {
              mostrarSenha = !mostrarSenha
            },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (mostrarSenha) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (mostrarSenha) "Ocultar senha" else "Mostrar senha",
            tint = if (focadoOlho || mostrarSenha) Cor.accent else Cor.muted,
            modifier = Modifier.size(if (compacto) 17.dp else 19.dp)
          )
        }
      }
    }
  }
}

/** O selo do cartaz: FILME, SERIE, ANIME. */
@Composable
fun Selo(texto: String, cor: Color = Cor.accent, modifier: Modifier = Modifier) {
  Text(
    texto,
    color = cor,
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    modifier = modifier
      .background(Color(0xCC0F172A), raioPilula)
      .padding(horizontal = 7.dp, vertical = 3.dp)
  )
}

/**
 * A ficha de categoria, com o estado ligado do site.
 *
 * Ligada, ela fica com a cor de destaque e a borda acesa; e o `is-on` do
 * `.genre-chip`.
 */
@Composable
fun Ficha(
  texto: String,
  ligada: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val focada = focado || hovered
  Box(
    modifier
      .border(1.dp, if (ligada || focada) Cor.accentStrong else Cor.lineSoft, raioPilula)
      .background(if (ligada) Cor.accentStrong else Cor.bgSoft, raioPilula)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 14.dp, vertical = 7.dp)
  ) {
    Text(
      texto,
      color = if (ligada) Cor.sobreAccent else if (focada) Cor.text else Cor.muted,
      fontSize = 13.sp,
      fontWeight = if (ligada) FontWeight.SemiBold else FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * A troca de abas do catalogo: Inicio, Filmes, Series, Animacoes, Minha.
 *
 * E o `.kind-switch` do site, com a aba escolhida sublinhada pela cor de
 * destaque.
 */
@Composable
fun Abas(
  nomes: List<String>,
  escolhida: Int,
  modifier: Modifier = Modifier,
  aoEscolher: (Int) -> Unit
) {
  Row(
    modifier.horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    nomes.forEachIndexed { i, nome ->
      val fonte = remember(i) { MutableInteractionSource() }
      val focado by fonte.collectIsFocusedAsState()
      val hovered by fonte.collectIsHoveredAsState()
      val focada = focado || hovered
      val ligada = i == escolhida
      Box(
        Modifier
          .background(if (ligada) Cor.line else Color.Transparent, raio8)
          .border(1.dp, if (focada) Cor.accentStrong else Color.Transparent, raio8)
          .hoverable(interactionSource = fonte)
          .focusable(interactionSource = fonte)
          .clickable(interactionSource = fonte, indication = null) { aoEscolher(i) }
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        Text(
          nome,
          color = if (ligada) Cor.accent else if (focada) Cor.text else Cor.muted,
          fontSize = 14.sp,
          fontWeight = if (ligada) FontWeight.Bold else FontWeight.SemiBold,
          maxLines = 1
        )
      }
    }
  }
}

/** A rodinha do site, enquanto o filme nao vem. */
@Composable
fun Rodinha(modifier: Modifier = Modifier, tamanho: Int = 34) {
  androidx.compose.material3.CircularProgressIndicator(
    modifier = modifier.size(tamanho.dp),
    color = Cor.accent,
    strokeWidth = 3.dp
  )
}

/**
 * Exibe a logo oficial PNG do titulo vinda do TMDB (estilo Netflix).
 * Enquanto carrega ou caso o titulo nao tenha logo no TMDB, exibe o nome estilizado em destaque.
 */
@Composable
fun LogoDoTitulo(
  titulo: String,
  logoUrl: String?,
  alturaMaxima: Dp,
  larguraMaxima: Dp,
  tamanhoFonteFallback: TextUnit,
  modifier: Modifier = Modifier,
  maxLinhasFallback: Int = 2,
  sombraTexto: Shadow? = null
) {
  var carregou by remember(logoUrl) { mutableStateOf(false) }
  var falhou by remember(logoUrl) { mutableStateOf(false) }
  val temLogo = !logoUrl.isNullOrBlank() && !falhou

  Box(
    modifier = modifier,
    contentAlignment = Alignment.CenterStart
  ) {
    if (!temLogo || !carregou) {
      Text(
        text = titulo,
        style = TextStyle(
          color = Color.White,
          fontSize = tamanhoFonteFallback,
          fontWeight = FontWeight.Black,
          shadow = sombraTexto
        ),
        maxLines = maxLinhasFallback,
        overflow = TextOverflow.Ellipsis
      )
    }

    if (temLogo) {
      val ctxLogo = LocalContext.current
      val pedidoLogo = remember(logoUrl) {
        ImageRequest.Builder(ctxLogo)
          .data(logoUrl)
          .size(360, 140)
          .precision(Precision.INEXACT)
          .build()
      }
      AsyncImage(
        model = pedidoLogo,
        contentDescription = titulo,
        contentScale = ContentScale.Fit,
        alignment = Alignment.CenterStart,
        onSuccess = { carregou = true },
        onError = { falhou = true },
        modifier = Modifier
          .width(larguraMaxima)
          .heightIn(max = alturaMaxima)
          .alpha(if (carregou) 1f else 0f)
      )
    }
  }
}

/** Selo oficial de classificacao indicativa brasileira (AL, A10, A12, A14, A16, A18), estilo Netflix. */
@Composable
fun SeloClassificacao(
  selo: String,
  compacto: Boolean = false,
  modifier: Modifier = Modifier
) {
  val norm = selo.trim().uppercase()
  val fundo = when {
    norm == "AL" || norm == "L" -> Color(0xFF0C9447)
    norm.contains("10") -> Color(0xFF0A7EC2)
    norm.contains("12") -> Color(0xFFF5C518)
    norm.contains("14") -> Color(0xFFE67E22)
    norm.contains("16") -> Color(0xFFD92B2B)
    norm.contains("18") -> Color(0xFF141414)
    else -> Color(0xFF334155)
  }
  val corTexto = if (norm.contains("12")) Color(0xFF111111) else Color.White
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(3.dp))
      .background(fundo)
      .then(
        if (norm.contains("18")) {
          Modifier.border(0.75.dp, Color(0x66FFFFFF), RoundedCornerShape(3.dp))
        } else {
          Modifier
        }
      )
      .padding(
        horizontal = if (compacto) 4.dp else 5.dp,
        vertical = if (compacto) 1.dp else 1.5.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = norm,
      color = corTexto,
      fontSize = if (compacto) 8.5.sp else 9.5.sp,
      fontWeight = FontWeight.Black,
      lineHeight = if (compacto) 10.sp else 11.sp
    )
  }
}

/** Monograma discreto da MovFlix no canto dos cartoes expandidos (analogamente ao N no canto). */
@Composable
fun EmblemaMovFlix(
  compacto: Boolean = false,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(4.dp))
      .background(Color(0x99090A0F))
      .padding(horizontal = if (compacto) 5.dp else 6.dp, vertical = 2.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = "M",
      color = Cor.accent,
      fontSize = if (compacto) 11.sp else 14.sp,
      fontWeight = FontWeight.Black,
      letterSpacing = (-0.5).sp
    )
  }
}
