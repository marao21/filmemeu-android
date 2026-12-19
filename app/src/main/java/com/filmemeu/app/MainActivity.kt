package com.filmemeu.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent as AndroidKeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.Atualizacao
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.InfoAtualizacao
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.ResultadoVinculoAparelho
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.player.AberturaMovFlix
import com.filmemeu.app.player.PlayerActivity
import com.filmemeu.app.ui.ABAS_PRINCIPAIS
import com.filmemeu.app.ui.ABA_MINHA
import com.filmemeu.app.ui.ABA_SHORTS
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.FaixaAvisoAdminManutencao
import com.filmemeu.app.ui.ModalAnuncioPopup
import com.filmemeu.app.ui.ModalAtualizacaoDisponivel
import com.filmemeu.app.ui.ModalLiberarPerfilOuPix
import com.filmemeu.app.ui.ModalPainelAdmin
import com.filmemeu.app.ui.TelaAparelhoBloqueado
import com.filmemeu.app.ui.TelaAtivacaoConta
import com.filmemeu.app.ui.TelaCatalogo
import com.filmemeu.app.ui.TelaDetalhe
import com.filmemeu.app.ui.TelaLogin
import com.filmemeu.app.ui.TelaManutencaoSistema
import com.filmemeu.app.ui.TelaPerfis
import com.filmemeu.app.ui.rememberEhTv
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * As telas, na ordem em que a casa abre:
 * entrada exclusiva Google -> escolha de perfil -> catalogo -> detalhe.
 */
private enum class Onde { ABRINDO, LOGIN, PERFIS, CATALOGO, DETALHE }

class MainActivity : ComponentActivity() {

  private var ignorarUpMouseBack = false
  private var ultimoBackMouseMs = 0L
  private var aoReceberDpadNaJanela: (() -> Boolean)? = null
  private var aoGarantirModoTecladoTv: (() -> Unit)? = null
  private var aoIrParaInicio: (() -> Unit)? = null

  companion object {
    const val EXTRA_IR_PARA_INICIO = "ir_para_inicio"
  }

  override fun onCreate(estado: Bundle?) {
    runCatching {
      enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
      )
    }
    super.onCreate(estado)
    setContent {
      Casa(
        aoRegistrarInterceptorDpad = { interceptor ->
          aoReceberDpadNaJanela = interceptor
        },
        aoRegistrarGarantirTeclado = { garantir ->
          aoGarantirModoTecladoTv = garantir
        },
        aoRegistrarIrParaInicio = { acao ->
          aoIrParaInicio = acao
        }
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(EXTRA_IR_PARA_INICIO, false)) {
      intent.removeExtra(EXTRA_IR_PARA_INICIO)
      aoIrParaInicio?.invoke()
    }
    window.decorView.post {
      runCatching {
        window.decorView.requestFocus()
        aoReceberDpadNaJanela?.invoke()
      }
    }
  }

  override fun onResume() {
    super.onResume()
    window.decorView.post {
      runCatching { window.decorView.requestFocus() }
    }
  }

  private fun dispararBackSemDuplicar() {
    val agora = android.os.SystemClock.uptimeMillis()
    if (agora - ultimoBackMouseMs < 220L) return
    ultimoBackMouseMs = agora
    aoGarantirModoTecladoTv?.invoke()
    onBackPressedDispatcher.onBackPressed()
    window.decorView.post {
      aoGarantirModoTecladoTv?.invoke()
    }
  }

  override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
    if ((ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS ||
        ev.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE) &&
      (ev.actionButton == MotionEvent.BUTTON_BACK || ev.actionButton == MotionEvent.BUTTON_SECONDARY)
    ) {
      if (ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS) {
        dispararBackSemDuplicar()
      }
      return true
    }
    return super.dispatchGenericMotionEvent(ev)
  }

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    val temBotaoBack = (ev.buttonState and (MotionEvent.BUTTON_BACK or MotionEvent.BUTTON_SECONDARY)) != 0
    val temPrimario = (ev.buttonState and MotionEvent.BUTTON_PRIMARY) != 0
    if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
      if (temBotaoBack && !temPrimario) {
        ignorarUpMouseBack = true
        dispararBackSemDuplicar()
        return true
      }
    } else if (ignorarUpMouseBack) {
      if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
        ignorarUpMouseBack = false
      }
      return true
    }
    if (temBotaoBack && !temPrimario) {
      return true
    }
    return super.dispatchTouchEvent(ev)
  }

  override fun dispatchKeyEvent(event: AndroidKeyEvent): Boolean {
    if (event.keyCode == AndroidKeyEvent.KEYCODE_BACK && event.action == AndroidKeyEvent.ACTION_DOWN) {
      aoGarantirModoTecladoTv?.invoke()
    }
    if (event.action == AndroidKeyEvent.ACTION_DOWN &&
      event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE &&
      event.repeatCount == 0
    ) {
      dispararBackSemDuplicar()
      return true
    }
    if (event.action == AndroidKeyEvent.ACTION_DOWN && ehTeclaNavegacaoDpad(event.keyCode)) {
      if (aoReceberDpadNaJanela?.invoke() == true) {
        return true
      }
    }
    val tratado = super.dispatchKeyEvent(event)
    if (event.keyCode == AndroidKeyEvent.KEYCODE_BACK && event.action == AndroidKeyEvent.ACTION_UP) {
      window.decorView.post {
        aoGarantirModoTecladoTv?.invoke()
      }
    }
    return tratado
  }
}

private fun ehTeclaNavegacaoDpad(keyCode: Int): Boolean = when (keyCode) {
  AndroidKeyEvent.KEYCODE_DPAD_UP,
  AndroidKeyEvent.KEYCODE_DPAD_DOWN,
  AndroidKeyEvent.KEYCODE_DPAD_LEFT,
  AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
  AndroidKeyEvent.KEYCODE_DPAD_CENTER,
  AndroidKeyEvent.KEYCODE_ENTER,
  AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
  AndroidKeyEvent.KEYCODE_BUTTON_A -> true
  else -> false
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Casa(
  aoRegistrarInterceptorDpad: ((() -> Boolean)?) -> Unit = {},
  aoRegistrarGarantirTeclado: ((() -> Unit)?) -> Unit = {},
  aoRegistrarIrParaInicio: ((() -> Unit)?) -> Unit = {}
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val usuarioAtual by Conta.authStateFlow().collectAsStateWithLifecycle(
    initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
  )
  val uidAtualObservado = usuarioAtual?.uid
  val (versaoLocalCodigo, versaoLocalNome) = remember(ctx) { Atualizacao.versaoInstalada(ctx) }
  val instaladoEmMs = remember(ctx) { Atualizacao.instaladoEmMs(ctx) }
  val atualizacaoFirestore by remember(ctx) {
    Atualizacao.observar(ctx)
  }.collectAsStateWithLifecycle(initialValue = null)
  var atualizacaoGitHub by remember { mutableStateOf<InfoAtualizacao?>(null) }
  var versaoRealGitHub by remember { mutableStateOf<InfoAtualizacao?>(null) }
  val atualizacaoRemota = remember(atualizacaoFirestore, atualizacaoGitHub, versaoRealGitHub) {
    Atualizacao.escolherMaisNova(atualizacaoFirestore, atualizacaoGitHub, versaoRealGitHub)
  }

  var onde by remember { mutableStateOf(if (Conta.entrou) Onde.PERFIS else Onde.ABRINDO) }
  val pilhaDetalhe = remember { mutableStateListOf<Item>() }
  var aba by remember { mutableStateOf(0) }
  var buscaAberta by remember { mutableStateOf(false) }
  var sessaoCatalogo by remember { mutableStateOf(0) }
  var resetInicioTick by remember { mutableIntStateOf(0) }
  var painelAdminAtualizacaoAberto by remember(uidAtualObservado) { mutableStateOf(false) }
  var modalRenovacaoAberto by remember(uidAtualObservado) { mutableStateOf(false) }
  var modalAtivacaoAberto by remember(uidAtualObservado) { mutableStateOf(false) }
  var versaoAdiadaCodigo by remember { mutableStateOf<Long?>(null) }

  val anunciosSistema by remember(ctx, uidAtualObservado) {
    PainelAdmin.observarAnuncios(ctx)
  }.collectAsStateWithLifecycle(initialValue = emptyList())
  val sistemaConfig by remember(ctx, uidAtualObservado) {
    PainelAdmin.observarSistemaConfig(ctx)
  }.collectAsStateWithLifecycle(initialValue = SistemaConfig())
  val statusAcesso by remember(ctx, uidAtualObservado) {
    LicencaAcesso.observarStatusAcesso(ctx)
  }.collectAsStateWithLifecycle(initialValue = StatusAcessoUsuario(ehAdmin = Conta.ehAdmin, carregado = false))
  val popupsDispensados = remember(uidAtualObservado) { mutableStateListOf<String>() }

  var vinculoAparelho by remember(uidAtualObservado) { mutableStateOf<ResultadoVinculoAparelho?>(null) }
  var vinculoTick by remember { mutableIntStateOf(0) }
  LaunchedEffect(uidAtualObservado, vinculoTick) {
    vinculoAparelho = if (uidAtualObservado == null || Conta.ehAdmin) {
      ResultadoVinculoAparelho.Liberado
    } else {
      LicencaAcesso.verificarOuVincularAparelho(ctx)
    }
  }

  // Controla a vinheta MovFlix -> M antes de entrar no Login, Perfis e Catalogo.
  var vinhetaAtiva by remember { mutableStateOf(true) }
  var vinhetaToken by remember { mutableIntStateOf(1) }
  var sessaoVerificada by remember { mutableStateOf(false) }
  var loginCarregando by remember { mutableStateOf(false) }
  var perfisCarregando by remember { mutableStateOf(true) }
  var catalogoCarregando by remember { mutableStateOf(true) }

  val podeAbrirPainelAdmin = Conta.ehAdmin && !ehTv
  val mostrarModalAtualizacao = !vinhetaAtiva &&
    onde != Onde.ABRINDO &&
    !(painelAdminAtualizacaoAberto && podeAbrirPainelAdmin) &&
    atualizacaoRemota != null &&
    atualizacaoRemota.versaoCodigo > versaoLocalCodigo &&
    (atualizacaoRemota.obrigatoria || versaoAdiadaCodigo != atualizacaoRemota.versaoCodigo)

  val emManutencaoBloqueado = sistemaConfig.manutencaoAtiva &&
    !Conta.ehAdmin &&
    uidAtualObservado != null &&
    onde != Onde.ABRINDO &&
    onde != Onde.LOGIN

  val bloqueadoOutroAparelho = if (
    uidAtualObservado != null &&
    !Conta.ehAdmin &&
    onde != Onde.ABRINDO &&
    onde != Onde.LOGIN
  ) {
    vinculoAparelho as? ResultadoVinculoAparelho.BloqueadoOutroEmail
  } else {
    null
  }

  var relogioLicencaMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(uidAtualObservado, Conta.ehAdmin, statusAcesso.assinaturaAteMs, statusAcesso.vencimentoManual) {
    relogioLicencaMs = System.currentTimeMillis()
    if (uidAtualObservado == null || Conta.ehAdmin) return@LaunchedEffect
    while (true) {
      delay(15_000L)
      relogioLicencaMs = System.currentTimeMillis()
    }
  }

  val motivoBloqueioLicenca = if (
    uidAtualObservado != null &&
    !Conta.ehAdmin &&
    onde != Onde.ABRINDO &&
    onde != Onde.LOGIN &&
    bloqueadoOutroAparelho == null &&
    statusAcesso.carregado
  ) {
    LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(statusAcesso, sistemaConfig, relogioLicencaMs)
  } else {
    null
  }
  val acessoLiberado = Conta.ehAdmin || (statusAcesso.carregado && motivoBloqueioLicenca == null)

  LaunchedEffect(motivoBloqueioLicenca, statusAcesso.carregado) {
    if (statusAcesso.carregado && motivoBloqueioLicenca == null) {
      modalAtivacaoAberto = false
    }
  }

  val anuncioPopupAtivo = remember(anunciosSistema, ehTv, popupsDispensados.size) {
    PainelAdmin.filtrarAnunciosAtivos(anunciosSistema, ehTv, AnuncioSistema.TIPO_POPUP)
      .firstOrNull { !popupsDispensados.contains(it.id) }
  }
  val mostrarPopupAnuncio = !vinhetaAtiva &&
    !emManutencaoBloqueado &&
    bloqueadoOutroAparelho == null &&
    motivoBloqueioLicenca == null &&
    !(modalAtivacaoAberto && motivoBloqueioLicenca != null) &&
    !(painelAdminAtualizacaoAberto && podeAbrirPainelAdmin) &&
    !mostrarModalAtualizacao &&
    (onde == Onde.PERFIS || onde == Onde.CATALOGO) &&
    anuncioPopupAtivo != null

  val overlayModalAtivo = vinhetaAtiva ||
    emManutencaoBloqueado ||
    bloqueadoOutroAparelho != null ||
    (modalAtivacaoAberto && motivoBloqueioLicenca != null) ||
    (painelAdminAtualizacaoAberto && podeAbrirPainelAdmin) ||
    modalRenovacaoAberto ||
    mostrarModalAtualizacao ||
    mostrarPopupAnuncio

  val vinhetaPronta = when (onde) {
    Onde.ABRINDO -> false
    Onde.LOGIN -> sessaoVerificada && !loginCarregando
    Onde.PERFIS -> !perfisCarregando || bloqueadoOutroAparelho != null
    Onde.CATALOGO -> !catalogoCarregando
    Onde.DETALHE -> true
  }

  // Timeout de seguranca para a vinheta nunca ficar presa se a rede ou Play Services falhar na TV Box.
  LaunchedEffect(vinhetaAtiva, vinhetaToken) {
    if (!vinhetaAtiva) return@LaunchedEffect
    delay(4200)
    if (onde == Onde.ABRINDO) {
      onde = if (Conta.entrou) Onde.PERFIS else Onde.LOGIN
    }
    sessaoVerificada = true
    loginCarregando = false
    perfisCarregando = false
    catalogoCarregando = false
    delay(900)
    vinhetaAtiva = false
  }

  // Se a sessao Firebase for encerrada enquanto o app estava em uma tela autenticada, volta ao Login.
  LaunchedEffect(usuarioAtual, sessaoVerificada) {
    if (sessaoVerificada && usuarioAtual == null && onde != Onde.LOGIN && onde != Onde.ABRINDO) {
      Conta.perfil = null
      pilhaDetalhe.clear()
      vinhetaAtiva = false
      onde = Onde.LOGIN
    }
  }

  /*
   * Verifica sessao Firebase existente ou tenta login silencioso com Google ao abrir (com timeout curto).
   * Sem conta Google autenticada, direciona obrigatoriamente para a tela de login.
   */
  LaunchedEffect(Unit) {
    val logado = if (Conta.entrou) {
      true
    } else {
      withTimeoutOrNull(1400L) {
        runCatching { Conta.entrarSilenciosoComGoogle(ctx) }.getOrDefault(false)
      } ?: false
    }
    sessaoVerificada = true
    if (logado && Conta.entrou) {
      perfisCarregando = true
      onde = Onde.PERFIS
      kotlinx.coroutines.coroutineScope {
        launch { withTimeoutOrNull(4000L) { runCatching { Conta.sincronizarUsuarioNoFirestore(ctx) } } }
        launch {
          delay(350)
          runCatching { com.filmemeu.app.data.Tmdb.preaquecer(infantil = false) }
        }
      }
    } else {
      loginCarregando = false
      perfisCarregando = false
      catalogoCarregando = false
      onde = Onde.LOGIN
      delay(350)
      runCatching { com.filmemeu.app.data.Tmdb.preaquecer(infantil = false) }
    }
  }

  fun sairDaConta() {
    escopo.launch {
      if (Conta.entrou) {
        Conta.sairSuspenso(ctx)
      } else {
        Conta.perfil = null
      }
      modalAtivacaoAberto = false
      pilhaDetalhe.clear()
      vinhetaAtiva = false
      onde = Onde.LOGIN
    }
  }

  fun abrirPlayerOuPedirAtivacao(abrir: () -> Unit) {
    if (Conta.ehAdmin) {
      abrir()
      return
    }
    val agora = System.currentTimeMillis()
    relogioLicencaMs = agora
    if (statusAcesso.carregado) {
      val motivoAgora = LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(statusAcesso, sistemaConfig, agora)
      if (motivoAgora != null) {
        modalAtivacaoAberto = true
      } else {
        abrir()
      }
      return
    }
    escopo.launch {
      val statusLive = LicencaAcesso.lerStatusAcesso(ctx)
      val motivoLive = LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(
        statusLive,
        sistemaConfig,
        System.currentTimeMillis()
      )
      if (motivoLive != null) {
        modalAtivacaoAberto = true
      } else {
        abrir()
      }
    }
  }

  LaunchedEffect(Unit) {
    aoRegistrarIrParaInicio {
      pilhaDetalhe.clear()
      buscaAberta = false
      aba = 0
      painelAdminAtualizacaoAberto = false
      if (Conta.entrou && Conta.perfil != null) {
        onde = Onde.CATALOGO
      }
      resetInicioTick++
    }
  }

  fun voltarDoDetalhe() {
    if (pilhaDetalhe.isNotEmpty()) {
      pilhaDetalhe.removeAt(pilhaDetalhe.lastIndex)
    }
    if (pilhaDetalhe.isEmpty()) {
      onde = Onde.CATALOGO
    }
  }

  BackHandler(enabled = !overlayModalAtivo && (onde == Onde.DETALHE || onde == Onde.CATALOGO)) {
    when {
      onde == Onde.DETALHE -> voltarDoDetalhe()
      onde == Onde.CATALOGO && buscaAberta -> buscaAberta = false
      onde == Onde.CATALOGO -> {
        perfisCarregando = false
        vinhetaAtiva = false
        onde = Onde.PERFIS
      }
      else -> Unit
    }
  }

  var resumeTick by remember { mutableIntStateOf(0) }
  LaunchedEffect(lifecycleOwner, versaoLocalCodigo, instaladoEmMs) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
      while (true) {
        val consultaGitHub = runCatching {
          Atualizacao.consultarGitHubCompleto(
            versaoLocalCodigo = versaoLocalCodigo,
            instaladoEmMs = instaladoEmMs
          )
        }.getOrNull()
        if (consultaGitHub != null && (consultaGitHub.versaoRealRepo != null || consultaGitHub.infoDisponivel != null)) {
          atualizacaoGitHub = consultaGitHub.infoDisponivel
          if (consultaGitHub.versaoRealRepo != null) {
            versaoRealGitHub = consultaGitHub.versaoRealRepo
          }
        }
        delay(300_000L)
      }
    }
  }
  LaunchedEffect(resumeTick) {
    if (resumeTick <= 0) return@LaunchedEffect
    val consultaGitHub = runCatching {
      Atualizacao.consultarGitHubCompleto(
        versaoLocalCodigo = versaoLocalCodigo,
        instaladoEmMs = instaladoEmMs
      )
    }.getOrNull()
    if (consultaGitHub != null && (consultaGitHub.versaoRealRepo != null || consultaGitHub.infoDisponivel != null)) {
      atualizacaoGitHub = consultaGitHub.infoDisponivel
      if (consultaGitHub.versaoRealRepo != null) {
        versaoRealGitHub = consultaGitHub.versaoRealRepo
      }
    }
  }
  LaunchedEffect(versaoRealGitHub, atualizacaoFirestore, uidAtualObservado) {
    val ghReal = versaoRealGitHub ?: return@LaunchedEffect
    if (uidAtualObservado != null && Conta.ehAdmin) {
      Atualizacao.sincronizarGitHubComFirestoreSeNecessario(ctx, ghReal, atualizacaoFirestore)
    }
  }
  var raizTemFoco by remember { mutableStateOf(false) }
  var recuperarFocoLogin by remember { mutableStateOf<(() -> Unit)?>(null) }
  var recuperarFocoPerfis by remember { mutableStateOf<(() -> Unit)?>(null) }
  var recuperarFocoCatalogo by remember { mutableStateOf<(() -> Unit)?>(null) }
  var recuperarFocoDetalhe by remember { mutableStateOf<(() -> Unit)?>(null) }

  fun recuperarFocoDaTelaAtual() {
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    when (onde) {
      Onde.LOGIN -> recuperarFocoLogin?.invoke()
      Onde.PERFIS -> recuperarFocoPerfis?.invoke()
      Onde.CATALOGO -> recuperarFocoCatalogo?.invoke()
      Onde.DETALHE -> recuperarFocoDetalhe?.invoke()
      Onde.ABRINDO -> Unit
    }
  }

  val telaAtualLabel = remember(onde, aba, buscaAberta, pilhaDetalhe.size) {
    when (onde) {
      Onde.ABRINDO -> "Abrindo"
      Onde.LOGIN -> "Login"
      Onde.PERFIS -> "Perfis"
      Onde.DETALHE -> pilhaDetalhe.lastOrNull()?.titulo?.let { "Detalhe: $it" } ?: "Detalhe"
      Onde.CATALOGO -> when {
        buscaAberta -> "Busca"
        aba == ABA_MINHA -> "Minha MovFlix"
        aba == ABA_SHORTS -> "Catálogo"
        aba in ABAS_PRINCIPAIS.indices -> ABAS_PRINCIPAIS[aba]
        else -> "Início"
      }
    }.take(60)
  }
  val telaAtualLatest by rememberUpdatedState(telaAtualLabel)

  LaunchedEffect(lifecycleOwner, uidAtualObservado) {
    val uid = uidAtualObservado ?: return@LaunchedEffect
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
      while (true) {
        delay(240_000L)
        if (Conta.usuarioId == uid) {
          runCatching { Conta.atualizarPresenca(ctx, online = true, telaAtual = telaAtualLatest, forcar = true) }
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      when (evento) {
        Lifecycle.Event.ON_RESUME -> {
          resumeTick++
          if (Conta.entrou) {
            escopo.launch {
              runCatching { Conta.atualizarPresenca(ctx, online = true, telaAtual = telaAtualLatest) }
            }
          }
        }
        Lifecycle.Event.ON_STOP -> {
          if (Conta.entrou) {
            CoroutineScope(NonCancellable).launch {
              runCatching { Conta.atualizarPresenca(ctx, online = false, telaAtual = telaAtualLatest) }
            }
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      aoRegistrarInterceptorDpad(null)
      aoRegistrarGarantirTeclado(null)
    }
  }

  LaunchedEffect(ehTv, overlayModalAtivo) {
    aoRegistrarInterceptorDpad {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      if (!overlayModalAtivo && !raizTemFoco) {
        recuperarFocoDaTelaAtual()
        true
      } else {
        false
      }
    }
    aoRegistrarGarantirTeclado {
      if (ehTv) {
        runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
        if (!overlayModalAtivo && !raizTemFoco) {
          recuperarFocoDaTelaAtual()
        }
      }
    }
  }

  LaunchedEffect(onde, overlayModalAtivo, buscaAberta, pilhaDetalhe.size, resumeTick, ehTv) {
    if (!ehTv || overlayModalAtivo || onde == Onde.ABRINDO) return@LaunchedEffect
    if (!raizTemFoco) {
      recuperarFocoDaTelaAtual()
    }
    delay(90)
    if (!raizTemFoco) {
      recuperarFocoDaTelaAtual()
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Cor.bg)
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .onFocusChanged { raizTemFoco = it.hasFocus }
      .onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown &&
          (ev.key == Key.DirectionUp ||
            ev.key == Key.DirectionDown ||
            ev.key == Key.DirectionLeft ||
            ev.key == Key.DirectionRight ||
            ev.key == Key.DirectionCenter ||
            ev.key == Key.Enter ||
            ev.key == Key.NumPadEnter ||
            ev.key == Key.ButtonA)
        ) {
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
        }
        false
      }
  ) {
    val compactoVinheta = maxWidth < 600.dp || maxHeight < 460.dp

    Box(
      Modifier
        .fillMaxSize()
        .focusProperties { canFocus = !overlayModalAtivo }
        .onPreviewKeyEvent { overlayModalAtivo }
    ) {
      val uidAtual = usuarioAtual?.uid
      if (onde == Onde.ABRINDO) {
        Box(Modifier.fillMaxSize().background(Color(0xFF040812)))
      } else if (onde == Onde.LOGIN || uidAtual == null) {
        TelaLogin(
          aoRegistrarRecuperarFoco = { recuperarFocoLogin = it },
          aoMudarCarregando = { carregando ->
            loginCarregando = carregando
            if (carregando) {
              if (!vinhetaAtiva) {
                vinhetaToken++
                vinhetaAtiva = true
              }
            } else if (onde == Onde.LOGIN && sessaoVerificada) {
              vinhetaAtiva = false
            }
          },
          aoEntrar = {
            pilhaDetalhe.clear()
            sessaoCatalogo++
            perfisCarregando = true
            loginCarregando = false
            if (!vinhetaAtiva) {
              vinhetaToken++
              vinhetaAtiva = true
            }
            onde = Onde.PERFIS
          }
        )
      } else {
        key(uidAtual) {
          when (onde) {
            Onde.ABRINDO, Onde.LOGIN -> Unit

            Onde.PERFIS -> TelaPerfis(
              visivel = !overlayModalAtivo,
              statusAcesso = statusAcesso,
              sistemaConfig = sistemaConfig,
              aoRegistrarRecuperarFoco = { recuperarFocoPerfis = it },
              aoMudarCarregamento = { perfisCarregando = it },
              aoEscolher = { perfil ->
                Conta.perfil = perfil
                aba = 0
                buscaAberta = false
                pilhaDetalhe.clear()
                sessaoCatalogo++
                catalogoCarregando = true
                vinhetaAtiva = false
                onde = Onde.CATALOGO
              },
              aoSair = { sairDaConta() },
              aoAbrirAtivacao = { modalAtivacaoAberto = true },
              aoAbrirAtualizacao = { painelAdminAtualizacaoAberto = true }
            )

            Onde.CATALOGO, Onde.DETALHE -> {
              val catalogoVisivel = (onde == Onde.CATALOGO)

              Box(
                Modifier
                  .fillMaxSize()
                  .graphicsLayer { alpha = if (catalogoVisivel) 1f else 0f }
                  .focusProperties {
                    canFocus = catalogoVisivel && !overlayModalAtivo
                    enter = { if (catalogoVisivel && !overlayModalAtivo) FocusRequester.Default else FocusRequester.Cancel }
                  }
                  .onPreviewKeyEvent { !catalogoVisivel || overlayModalAtivo }
                  .pointerInput(catalogoVisivel) {
                    if (!catalogoVisivel) {
                      awaitPointerEventScope {
                        while (true) {
                          awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                      }
                    }
                  }
              ) {
                TelaCatalogo(
                  aba = aba,
                  buscaAberta = buscaAberta,
                  visivel = catalogoVisivel && !overlayModalAtivo,
                  sessaoCatalogo = sessaoCatalogo,
                  resetInicioTick = resetInicioTick,
                  aoRegistrarRecuperarFoco = { recuperarFocoCatalogo = it },
                  aoMudarCarregamento = { catalogoCarregando = it },
                  aoTrocarAba = { novaAba ->
                    aba = novaAba
                    buscaAberta = false
                  },
                  aoAbrirBusca = {
                    buscaAberta = !buscaAberta
                  },
                  aoAbrirTitulo = { item ->
                    pilhaDetalhe.clear()
                    pilhaDetalhe.add(item)
                    onde = Onde.DETALHE
                  },
                  aoAssistirDireto = { item ->
                    abrirPlayerOuPedirAtivacao {
                      val parada = if (item.tipo.ehSerie) {
                        Guardados.ondeParouSerie(ctx, item.tipo, item.id)
                      } else {
                        Guardados.ParadaSerie(1, 1, Guardados.posicaoDe(ctx, item.tipo, item.id, 1, 1), 0f)
                      }
                      PlayerActivity.abrir(
                        ctx = ctx,
                        url = null,
                        referer = null,
                        titulo = item.titulo,
                        cartaz = item.cartaz,
                        tipo = item.tipo,
                        id = item.id,
                        temporada = parada.temporada,
                        episodio = parada.episodio,
                        posicao = parada.posicao,
                        fundo = item.fundo
                      )
                    }
                  },
                  aoTrocarPerfil = {
                    Conta.perfil = null
                    pilhaDetalhe.clear()
                    perfisCarregando = false
                    vinhetaAtiva = false
                    onde = Onde.PERFIS
                  },
                  aoSair = { sairDaConta() },
                  aoAbrirAtualizacao = { painelAdminAtualizacaoAberto = true },
                  anuncios = anunciosSistema,
                  sistemaConfig = sistemaConfig,
                  statusAcesso = statusAcesso,
                  aoAbrirRenovacao = { modalRenovacaoAberto = true },
                  acessoLiberado = acessoLiberado,
                  motivoBloqueioLicenca = motivoBloqueioLicenca,
                  aoAbrirAtivacao = { modalAtivacaoAberto = true }
                )
              }

              if (onde == Onde.DETALHE) {
                val item = pilhaDetalhe.lastOrNull()
                if (item == null) {
                  LaunchedEffect(Unit) { onde = Onde.CATALOGO }
                } else {
                  Box(
                    Modifier
                      .fillMaxSize()
                      .background(Cor.bg)
                  ) {
                    key(item.tipo, item.id, pilhaDetalhe.size) {
                      TelaDetalhe(
                        item = item,
                        abaAtual = aba,
                        aoRegistrarRecuperarFoco = { recuperarFocoDetalhe = it },
                        aoTrocarAba = { novaAba ->
                          aba = novaAba
                          buscaAberta = false
                          pilhaDetalhe.clear()
                          onde = Onde.CATALOGO
                        },
                        aoAbrirBusca = {
                          buscaAberta = true
                          pilhaDetalhe.clear()
                          onde = Onde.CATALOGO
                        },
                        aoTrocarPerfil = {
                          Conta.perfil = null
                          pilhaDetalhe.clear()
                          perfisCarregando = false
                          vinhetaAtiva = false
                          onde = Onde.PERFIS
                        },
                        aoSair = { sairDaConta() },
                        aoVoltar = { voltarDoDetalhe() },
                        aoAssistir = { temporada, episodio, posicao, iniciarDoInicio ->
                          abrirPlayerOuPedirAtivacao {
                            PlayerActivity.abrir(
                              ctx = ctx,
                              url = null,
                              referer = null,
                              titulo = item.titulo,
                              cartaz = item.cartaz,
                              tipo = item.tipo,
                              id = item.id,
                              temporada = temporada,
                              episodio = episodio,
                              posicao = posicao,
                              fundo = item.fundo,
                              iniciarDoInicio = iniciarDoInicio
                            )
                          }
                        },
                        aoAbrirOutro = { outro ->
                          pilhaDetalhe.add(outro)
                        },
                        aoAbrirAtualizacao = { painelAdminAtualizacaoAberto = true },
                        acessoLiberado = acessoLiberado
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (sistemaConfig.manutencaoAtiva && podeAbrirPainelAdmin && !vinhetaAtiva && uidAtualObservado != null) {
      Column(Modifier.fillMaxSize()) {
        FaixaAvisoAdminManutencao { painelAdminAtualizacaoAberto = true }
        Spacer(Modifier.weight(1f))
      }
    }

    if (emManutencaoBloqueado) {
      TelaManutencaoSistema(
        mensagem = sistemaConfig.manutencaoMensagem,
        aoSair = { sairDaConta() }
      )
    } else if (bloqueadoOutroAparelho != null) {
      TelaAparelhoBloqueado(
        emailMascarado = bloqueadoOutroAparelho.emailMascarado,
        modelo = bloqueadoOutroAparelho.modelo,
        aoTentarNovamente = { vinculoTick++ },
        aoSair = { sairDaConta() }
      )
    } else if (modalAtivacaoAberto && motivoBloqueioLicenca != null) {
      TelaAtivacaoConta(
        motivo = motivoBloqueioLicenca,
        statusAcesso = statusAcesso,
        sistemaConfig = sistemaConfig,
        aoDesbloqueado = {
          modalAtivacaoAberto = false
          perfisCarregando = false
          if (ehTv) recuperarFocoDaTelaAtual()
        },
        aoContinuarNavegando = {
          modalAtivacaoAberto = false
          if (ehTv) recuperarFocoDaTelaAtual()
        },
        aoSair = { sairDaConta() }
      )
    }

    if (modalRenovacaoAberto && !Conta.ehAdmin && statusAcesso.ativado && sistemaConfig.cobrancaAtiva) {
      ModalLiberarPerfilOuPix(
        statusAcesso = statusAcesso,
        sistemaConfig = sistemaConfig,
        modoRenovacao = true,
        aoLiberou = {
          modalRenovacaoAberto = false
          if (ehTv) recuperarFocoDaTelaAtual()
        },
        aoFechar = {
          modalRenovacaoAberto = false
          if (ehTv) recuperarFocoDaTelaAtual()
        }
      )
    }

    if (mostrarPopupAnuncio && anuncioPopupAtivo != null) {
      ModalAnuncioPopup(
        anuncio = anuncioPopupAtivo,
        aoFechar = {
          popupsDispensados.add(anuncioPopupAtivo.id)
          if (ehTv) recuperarFocoDaTelaAtual()
        }
      )
    }

    if (mostrarModalAtualizacao) {
      val info = atualizacaoRemota!!
      ModalAtualizacaoDisponivel(
        info = info,
        versaoInstaladaCodigo = versaoLocalCodigo,
        versaoInstaladaNome = versaoLocalNome,
        aoFechar = {
          versaoAdiadaCodigo = info.versaoCodigo
          if (ehTv) recuperarFocoDaTelaAtual()
        }
      )
    }

    if (painelAdminAtualizacaoAberto && podeAbrirPainelAdmin) {
      ModalPainelAdmin(
        atualizacaoPublicada = atualizacaoFirestore,
        aoFechar = {
          painelAdminAtualizacaoAberto = false
          if (ehTv) recuperarFocoDaTelaAtual()
        }
      )
    }

    // Vinheta cinematografica MovFlix -> M ao abrir o app, entrar na conta e escolher perfil.
    if (vinhetaAtiva) {
      Box(
        Modifier
          .fillMaxSize()
          .onPreviewKeyEvent { true }
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
              }
            }
          }
      ) {
        key(vinhetaToken) {
          AberturaMovFlix(
            videoPronto = vinhetaPronta,
            compacto = compactoVinheta,
            aoComecarZoom = {},
            aoTerminar = { vinhetaAtiva = false }
          )
        }
      }
    }
  }
}
