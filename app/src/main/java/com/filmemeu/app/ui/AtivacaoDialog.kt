package com.filmemeu.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.MotivoBloqueioAcesso
import com.filmemeu.app.data.PixCobrancaGerada
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.data.TipoCompraPix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun copiarTextoComAviso(ctx: Context, rotulo: String, texto: String) {
  val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  cm?.setPrimaryClip(ClipData.newPlainText(rotulo, texto))
  Toast.makeText(ctx, "$rotulo copiado!", Toast.LENGTH_SHORT).show()
}

/**
 * Bloqueio exibido quando o aparelho ja esta vinculado a outro e-mail Google.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaAparelhoBloqueado(
  emailMascarado: String,
  modelo: String,
  aoTentarNovamente: () -> Unit,
  aoSair: () -> Unit
) {
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoPrincipal = remember { FocusRequester() }

  LaunchedEffect(ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoPrincipal.requestFocus() }
  }

  BackHandler(enabled = true) { aoSair() }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xF5020617))
      .pointerInput(Unit) {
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
        .verticalScroll(rememberScrollState())
        .border(1.5.dp, Cor.danger.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Cor.danger.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = Cor.danger,
          modifier = Modifier.size(30.dp)
        )
      }

      Text(
        text = "Aparelho vinculado a outra conta",
        color = Color.White,
        fontSize = 20.sp,
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center
      )

      Text(
        text = "Este dispositivo${if (modelo.isNotBlank()) " ($modelo)" else ""} já está vinculado à conta $emailMascarado. Só é permitido usar 1 e-mail Google por aparelho.",
        color = Color(0xFFE2E8F0),
        fontSize = 14.sp,
        textAlign = TextAlign.Center
      )

      Text(
        text = "Entre com a conta vinculada acima ou peça ao administrador para desvincular este aparelho.",
        color = Cor.muted,
        fontSize = 12.5.sp,
        textAlign = TextAlign.Center
      )

      Spacer(Modifier.height(4.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Botao(
          texto = "Trocar conta",
          jeito = Jeito.PRIMARIO,
          modifier = Modifier
            .focusRequester(focoPrincipal)
            .testTag("device_lock_switch_account_button")
        ) { aoSair() }

        Botao(
          texto = "Verificar de novo",
          jeito = Jeito.COMUM,
          modifier = Modifier.testTag("device_lock_retry_button")
        ) { aoTentarNovamente() }
      }
    }
  }
}

/**
 * Portao obrigatorio na entrada da conta: pede codigo de ativacao unico (ou renovacao Pix quando a cobranca estiver ligada).
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun TelaAtivacaoConta(
  motivo: MotivoBloqueioAcesso,
  statusAcesso: StatusAcessoUsuario,
  sistemaConfig: SistemaConfig,
  aoDesbloqueado: () -> Unit,
  aoContinuarNavegando: (() -> Unit)? = null,
  aoSair: () -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoInicial = remember { FocusRequester() }

  var codigo by remember { mutableStateOf("") }
  var trabalhando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var sucesso by remember { mutableStateOf<String?>(null) }
  var mostrarPix by remember(sistemaConfig.cobrancaAtiva, sistemaConfig.pixApiUrl) {
    mutableStateOf(sistemaConfig.cobrancaAtiva && sistemaConfig.pixApiUrl.isNotBlank())
  }

  LaunchedEffect(ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoInicial.requestFocus() }
  }

  BackHandler(enabled = true) {
    when {
      mostrarPix -> mostrarPix = false
      aoContinuarNavegando != null -> aoContinuarNavegando()
      else -> aoSair()
    }
  }

  fun enviarCodigo() {
    if (trabalhando) return
    erro = null
    sucesso = null
    trabalhando = true
    escopo.launch {
      val res = LicencaAcesso.resgatarCodigo(ctx, codigo)
      trabalhando = false
      res.onSuccess { novo ->
        sucesso = "Conta liberada com ${novo.limitePerfis} perfil(is)!"
        aoDesbloqueado()
      }.onFailure {
        erro = it.message ?: "Não foi possível validar o código."
      }
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color(0xF5020617))
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(20.dp),
    contentAlignment = Alignment.Center
  ) {
    val compacto = maxWidth < 540.dp

    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .verticalScroll(rememberScrollState())
        .border(1.5.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(if (compacto) 18.dp else 26.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Cor.accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (mostrarPix) Icons.Rounded.QrCode2 else Icons.Rounded.VpnKey,
            contentDescription = null,
            tint = Cor.accent,
            modifier = Modifier.size(24.dp)
          )
        }
        Column(Modifier.weight(1f)) {
          Text(
            text = when {
              mostrarPix -> "Pagamento via Pix"
              motivo == MotivoBloqueioAcesso.ASSINATURA_VENCIDA -> "Plano vencido"
              else -> "Ativar conta MovFlix"
            },
            color = Color.White,
            fontSize = if (compacto) 18.sp else 20.sp,
            fontWeight = FontWeight.Black
          )
          val emailStr = Conta.email?.takeIf { it.isNotBlank() } ?: "Conta conectada"
          Text(emailStr, color = Cor.muted, fontSize = 12.sp)
        }
      }

      if (!mostrarPix) {
        val vencimentoBloqueioMs = remember(statusAcesso, sistemaConfig) {
          LicencaAcesso.calcularVencimentoContaMs(statusAcesso, sistemaConfig)
        }
        Text(
          text = if (motivo == MotivoBloqueioAcesso.ASSINATURA_VENCIDA) {
            val textoVenc = if (vencimentoBloqueioMs > 0L) {
              " em ${formatarDataHoraCurta(vencimentoBloqueioMs)}"
            } else {
              ""
            }
            "Seu acesso encerrou$textoVenc. Você ainda pode explorar o catálogo, mas para assistir filmes, séries ou TV ao vivo informe um código válido${if (sistemaConfig.cobrancaAtiva) " ou renove via Pix" else ""}."
          } else {
            "Para assistir filmes, séries ou canais de TV ao vivo, informe o código de ativação único da sua conta. Cada código libera a quantidade de perfis escolhida e só pode ser usado uma vez."
          },
          color = Color(0xFFE2E8F0),
          fontSize = 13.5.sp
        )

        Campo(
          rotulo = "Código de ativação",
          valor = codigo,
          aoMudar = { codigo = LicencaAcesso.normalizarCodigo(it) },
          dica = "Ex: MVF-XXXX-XXXX",
          acaoDoTeclado = ImeAction.Done,
          aoEnviar = { enviarCodigo() },
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoInicial)
            .testTag("activation_code_input")
        )

        if (erro != null) {
          Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        if (sucesso != null) {
          Text(sucesso!!, color = Cor.mp4, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Botao(
            texto = if (trabalhando) "Validando..." else "Ativar código",
            jeito = Jeito.PRIMARIO,
            ligado = !trabalhando && codigo.isNotBlank(),
            modifier = Modifier.testTag("activate_code_button")
          ) { enviarCodigo() }

          if (sistemaConfig.cobrancaAtiva) {
            Botao(
              texto = if (motivo == MotivoBloqueioAcesso.ASSINATURA_VENCIDA) "Renovar via Pix" else "Comprar com Pix",
              jeito = Jeito.COMUM,
              ligado = !trabalhando,
              modifier = Modifier.testTag("open_pix_checkout_button")
            ) {
              erro = null
              mostrarPix = true
            }
          }

          if (aoContinuarNavegando != null) {
            Botao(
              texto = "Continuar navegando",
              jeito = Jeito.COMUM,
              ligado = !trabalhando,
              modifier = Modifier.testTag("activation_continue_browsing_button")
            ) { aoContinuarNavegando() }
          }

          Botao(
            texto = "Sair da conta",
            jeito = Jeito.FANTASMA,
            ligado = !trabalhando,
            modifier = Modifier.testTag("activation_signout_button")
          ) { aoSair() }
        }
      } else {
        PainelCheckoutPix(
          sistemaConfig = sistemaConfig,
          tipoInicial = if (motivo == MotivoBloqueioAcesso.ASSINATURA_VENCIDA) {
            TipoCompraPix.RENOVACAO
          } else {
            TipoCompraPix.ATIVACAO
          },
          perfisPadrao = statusAcesso.limitePerfis.coerceIn(1, 4),
          aoConfirmado = { aoDesbloqueado() },
          aoVoltarParaCodigo = { mostrarPix = false }
        )
        if (aoContinuarNavegando != null) {
          Botao(
            texto = "Continuar navegando",
            jeito = Jeito.FANTASMA,
            modifier = Modifier.testTag("activation_pix_continue_browsing_button")
          ) { aoContinuarNavegando() }
        }
      }
    }
  }
}

/**
 * Dialog exibido quando o usuario toca em "+ Novo perfil" ja tendo atingido o limite atual.
 * Mesmo com a cobranca desligada, pede um novo codigo para liberar outro perfil.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun ModalLiberarPerfilOuPix(
  statusAcesso: StatusAcessoUsuario,
  sistemaConfig: SistemaConfig,
  modoRenovacao: Boolean = false,
  aoLiberou: () -> Unit,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoInicial = remember { FocusRequester() }

  var codigo by remember { mutableStateOf("") }
  var trabalhando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var mostrarPix by remember(sistemaConfig.cobrancaAtiva, sistemaConfig.pixApiUrl) {
    mutableStateOf(sistemaConfig.cobrancaAtiva && sistemaConfig.pixApiUrl.isNotBlank())
  }

  LaunchedEffect(ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoInicial.requestFocus() }
  }

  BackHandler(enabled = true) {
    if (mostrarPix) mostrarPix = false else aoFechar()
  }

  fun validar() {
    if (trabalhando) return
    erro = null
    trabalhando = true
    escopo.launch {
      val res = LicencaAcesso.resgatarCodigo(ctx, codigo)
      trabalhando = false
      res.onSuccess {
        val msg = if (it.limitePerfis > statusAcesso.limitePerfis) {
          "Novo limite: ${it.limitePerfis} perfil(is)!"
        } else {
          "Assinatura renovada com sucesso!"
        }
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        aoLiberou()
      }.onFailure {
        erro = it.message ?: "Não foi possível ativar o código."
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xDE020617))
      .pointerInput(Unit) {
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
        .verticalScroll(rememberScrollState())
        .border(1.5.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(
        text = when {
          modoRenovacao && mostrarPix -> "Renovar plano via Pix"
          modoRenovacao -> "Renovar assinatura"
          mostrarPix -> "Adicionar perfil com Pix"
          else -> "Liberar mais perfil"
        },
        color = Color.White,
        fontSize = 19.sp,
        fontWeight = FontWeight.Black
      )

      val telas = LicencaAcesso.calcularTelasSimultaneas(statusAcesso.limitePerfis, statusAcesso.ehAdmin)
      Text(
        text = if (modoRenovacao) {
          "Seu plano atual tem ${statusAcesso.limitePerfis.coerceAtLeast(1)} perfil(is) ($telas tela(s) simultânea(s)). Renovando até o vencimento você mantém seu dia fixo todo mês; se já estiver bloqueado, o dia passa a ser o da renovação."
        } else {
          "Sua conta tem ${statusAcesso.limitePerfis} perfil(is) adulto(s) ($telas tela(s) simultânea(s)). Para criar outro perfil e liberar mais uma tela ao mesmo tempo, ative um novo código."
        },
        color = Color(0xFFE2E8F0),
        fontSize = 13.sp
      )

      if (!mostrarPix) {
        Campo(
          rotulo = if (modoRenovacao) "Código de renovação" else "Código para perfil adicional",
          valor = codigo,
          aoMudar = { codigo = LicencaAcesso.normalizarCodigo(it) },
          dica = "Ex: MVF-XXXX-XXXX",
          acaoDoTeclado = ImeAction.Done,
          aoEnviar = { validar() },
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoInicial)
            .testTag("extra_profile_code_input")
        )

        if (erro != null) {
          Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Botao(
            texto = when {
              trabalhando -> "Validando..."
              modoRenovacao -> "Aplicar código"
              else -> "Liberar perfil"
            },
            jeito = Jeito.PRIMARIO,
            ligado = !trabalhando && codigo.isNotBlank(),
            modifier = Modifier.testTag("extra_profile_activate_button")
          ) { validar() }

          if (sistemaConfig.cobrancaAtiva) {
            Botao(
              texto = if (modoRenovacao) "Renovar via Pix" else "Pagar com Pix",
              jeito = Jeito.COMUM,
              ligado = !trabalhando,
              modifier = Modifier.testTag("extra_profile_pix_button")
            ) { mostrarPix = true }
          }

          Botao(
            texto = "Fechar",
            jeito = Jeito.FANTASMA,
            ligado = !trabalhando,
            modifier = Modifier.testTag("extra_profile_close_button")
          ) { aoFechar() }
        }
      } else {
        PainelCheckoutPix(
          sistemaConfig = sistemaConfig,
          tipoInicial = if (modoRenovacao) TipoCompraPix.RENOVACAO else TipoCompraPix.PERFIL_EXTRA,
          perfisPadrao = if (modoRenovacao) statusAcesso.limitePerfis.coerceIn(1, 4) else 1,
          aoConfirmado = { aoLiberou() },
          aoVoltarParaCodigo = { mostrarPix = false }
        )
      }
    }
  }
}

/**
 * Painel reutilizavel de checkout Pix Automatico (QR/Copia e Cola via pixApiUrl ou chave manual).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PainelCheckoutPix(
  sistemaConfig: SistemaConfig,
  tipoInicial: TipoCompraPix,
  perfisPadrao: Int,
  aoConfirmado: () -> Unit,
  aoVoltarParaCodigo: () -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  var qtdPerfis by remember { mutableIntStateOf(perfisPadrao.coerceIn(1, 4)) }
  var incluiInfantil by remember { mutableStateOf(false) }
  var cobranca by remember { mutableStateOf<PixCobrancaGerada?>(null) }
  var gerando by remember { mutableStateOf(false) }
  var verificando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var statusTexto by remember { mutableStateOf<String?>(null) }

  val valorPrevisto = remember(sistemaConfig, tipoInicial, qtdPerfis) {
    LicencaAcesso.calcularValorPixCentavos(sistemaConfig, tipoInicial, qtdPerfis)
  }

  // Polling automatico quando ha cobranca Pix via API configurada
  LaunchedEffect(cobranca?.txId, cobranca?.modoManual) {
    val c = cobranca ?: return@LaunchedEffect
    if (c.modoManual || c.txId.isBlank()) return@LaunchedEffect
    while (true) {
      delay(4_500L)
      val status = LicencaAcesso.verificarStatusPix(sistemaConfig, c.txId).getOrNull() ?: continue
      if (status.pago) {
        if (!status.codigoAtivacao.isNullOrBlank()) {
          LicencaAcesso.resgatarCodigo(ctx, status.codigoAtivacao)
        } else {
          LicencaAcesso.lerStatusAcesso(ctx)
        }
        statusTexto = "Pagamento confirmado! Liberando acesso..."
        aoConfirmado()
        break
      }
    }
  }

  if (cobranca == null) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = if (tipoInicial == TipoCompraPix.PERFIL_EXTRA) {
          "Quantos perfis deseja adicionar?"
        } else {
          "Escolha quantos perfis deseja no seu plano:"
        },
        color = Cor.muted,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(1, 2, 3, 4).forEach { q ->
          ChipOpcaoAdmin(
            texto = "$q perfil${if (q > 1) "s" else ""}",
            selecionado = qtdPerfis == q,
            tag = "pix_qty_$q"
          ) { qtdPerfis = q }
        }
      }

      if (tipoInicial != TipoCompraPix.RENOVACAO) {
        ChipOpcaoAdmin(
          texto = if (incluiInfantil) "✓ Inclui perfil Infantil" else "+ Incluir perfil Infantil",
          selecionado = incluiInfantil,
          tag = "pix_toggle_kids"
        ) { incluiInfantil = !incluiInfantil }
      }

      Text(
        text = "Valor: ${LicencaAcesso.formatarMoedaCentavos(valorPrevisto)}",
        color = Cor.mp4,
        fontSize = 18.sp,
        fontWeight = FontWeight.Black
      )

      if (erro != null) {
        Text(erro!!, color = Cor.danger, fontSize = 12.5.sp)
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Botao(
          texto = if (gerando) "Gerando Pix..." else "Gerar Pix",
          jeito = Jeito.PRIMARIO,
          ligado = !gerando,
          modifier = Modifier.testTag("pix_generate_button")
        ) {
          if (gerando) return@Botao
          gerando = true
          erro = null
          escopo.launch {
            val res = LicencaAcesso.criarCobrancaPix(
              config = sistemaConfig,
              tipo = tipoInicial,
              qtdPerfis = qtdPerfis,
              incluiInfantil = incluiInfantil
            )
            gerando = false
            res.onSuccess { cobranca = it }
              .onFailure { erro = it.message ?: "Erro ao gerar Pix." }
          }
        }

        Botao(
          texto = "Digitar código",
          jeito = Jeito.FANTASMA,
          ligado = !gerando
        ) { aoVoltarParaCodigo() }
      }
    }
  } else {
    val c = cobranca!!
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "${c.descricao} • ${LicencaAcesso.formatarMoedaCentavos(c.valorCentavos)}",
        color = Color.White,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold
      )

      if (!c.modoManual) {
        val qrBitmap = remember(c.qrCodeBase64) {
          runCatching {
            val b64 = c.qrCodeBase64?.substringAfter("base64,", c.qrCodeBase64)?.trim().orEmpty()
            if (b64.isEmpty()) return@runCatching null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
          }.getOrNull()
        }
        if (qrBitmap != null) {
          Box(
            Modifier
              .align(Alignment.CenterHorizontally)
              .clip(RoundedCornerShape(12.dp))
              .background(Color.White)
              .padding(8.dp)
          ) {
            Image(
              bitmap = qrBitmap,
              contentDescription = "QR Code Pix",
              modifier = Modifier.size(180.dp)
            )
          }
        }

        Text(
          text = "Copie o código Pix abaixo e pague no app do seu banco. A liberação acontece automaticamente em segundos.",
          color = Color(0xFFE2E8F0),
          fontSize = 12.5.sp
        )

        Box(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, RoundedCornerShape(8.dp))
            .background(Cor.bg, RoundedCornerShape(8.dp))
            .padding(10.dp)
        ) {
          Text(c.qrCodeCopiaECola, color = Cor.accent, fontSize = 11.sp, maxLines = 3)
        }

        if (statusTexto != null) {
          Text(statusTexto!!, color = Cor.mp4, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
        if (erro != null) {
          Text(erro!!, color = Cor.danger, fontSize = 12.5.sp)
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Botao(
            texto = "Copiar Pix",
            jeito = Jeito.PRIMARIO,
            modifier = Modifier.testTag("pix_copy_code_button")
          ) {
            copiarTextoComAviso(ctx, "Código Pix", c.qrCodeCopiaECola)
          }

          Botao(
            texto = if (verificando) "Conferindo..." else "Já paguei",
            jeito = Jeito.COMUM,
            ligado = !verificando
          ) {
            if (verificando) return@Botao
            verificando = true
            erro = null
            escopo.launch {
              val res = LicencaAcesso.verificarStatusPix(sistemaConfig, c.txId)
              verificando = false
              res.onSuccess { st ->
                if (st.pago) {
                  if (!st.codigoAtivacao.isNullOrBlank()) {
                    LicencaAcesso.resgatarCodigo(ctx, st.codigoAtivacao)
                  } else {
                    LicencaAcesso.lerStatusAcesso(ctx)
                  }
                  aoConfirmado()
                } else {
                  statusTexto = "Pagamento ainda aguardando compensação..."
                }
              }.onFailure {
                erro = it.message
              }
            }
          }

          Botao(texto = "Voltar", jeito = Jeito.FANTASMA) {
            cobranca = null
            aoVoltarParaCodigo()
          }
        }
      } else {
        Text(
          text = if (c.chavePixManual.isNotBlank()) {
            "Envie ${LicencaAcesso.formatarMoedaCentavos(c.valorCentavos)} para a chave Pix abaixo e depois informe o código de ativação recebido:"
          } else {
            "O Pix automático ainda está sendo finalizado pelo administrador. Solicite um código de ativação ou tente novamente mais tarde."
          },
          color = Color(0xFFE2E8F0),
          fontSize = 13.sp
        )

        if (c.chavePixManual.isNotBlank()) {
          Box(
            Modifier
              .fillMaxWidth()
              .border(1.dp, Cor.lineSoft, RoundedCornerShape(8.dp))
              .background(Cor.bg, RoundedCornerShape(8.dp))
              .padding(12.dp)
          ) {
            Text("Chave Pix: ${c.chavePixManual}", color = Cor.accent, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (c.chavePixManual.isNotBlank()) {
            Botao(texto = "Copiar chave Pix", jeito = Jeito.PRIMARIO) {
              copiarTextoComAviso(ctx, "Chave Pix", c.chavePixManual)
            }
          }
          Botao(texto = "Tenho o código", jeito = Jeito.COMUM) {
            cobranca = null
            aoVoltarParaCodigo()
          }
        }
      }
    }
  }
}

/**
 * Overlay do player quando o numero de telas simultaneas ultrapassa os perfis contratados.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ModalLimiteTelasPlayer(
  emUso: Int,
  limite: Int,
  aparelhosAtivos: List<String>,
  aoVoltar: () -> Unit
) {
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoVoltar = remember { FocusRequester() }

  LaunchedEffect(ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoVoltar.requestFocus() }
  }

  BackHandler(enabled = true) { aoVoltar() }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xEB020617))
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 500.dp)
        .border(1.5.dp, Cor.warn.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        Modifier
          .size(52.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Cor.warn.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.Devices,
          contentDescription = null,
          tint = Cor.warn,
          modifier = Modifier.size(28.dp)
        )
      }

      Text(
        text = "Limite de telas em uso ($emUso/$limite)",
        color = Color.White,
        fontSize = 19.sp,
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center
      )

      Text(
        text = if (limite <= 1) {
          "Sua conta libera 1 tela por vez. Feche a reprodução no outro aparelho ou adicione mais um perfil na tela \"Quem vai assistir?\" para assistir na TV e no celular ao mesmo tempo."
        } else {
          "Já existem $emUso aparelhos reproduzindo ao mesmo tempo (máximo de $limite para seus perfis). Feche um deles ou libere mais um perfil."
        },
        color = Color(0xFFE2E8F0),
        fontSize = 13.5.sp,
        textAlign = TextAlign.Center
      )

      if (aparelhosAtivos.isNotEmpty()) {
        Text(
          text = "Assistindo agora: ${aparelhosAtivos.take(3).joinToString(", ")}",
          color = Cor.muted,
          fontSize = 12.sp,
          textAlign = TextAlign.Center
        )
      }

      Botao(
        texto = "Voltar",
        jeito = Jeito.PRIMARIO,
        modifier = Modifier
          .focusRequester(focoVoltar)
          .testTag("screen_limit_back_button")
      ) { aoVoltar() }
    }
  }
}
