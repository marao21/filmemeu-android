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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.filmemeu.app.data.Atualizacao
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.InfoAtualizacao
import com.filmemeu.app.data.Item
import com.filmemeu.app.player.AberturaMovFlix
import com.filmemeu.app.player.PlayerActivity
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.ModalAtualizacaoDisponivel
import com.filmemeu.app.ui.ModalPublicarAtualizacao
import com.filmemeu.app.ui.TelaCatalogo
import com.filmemeu.app.ui.TelaDetalhe
import com.filmemeu.app.ui.TelaLogin
import com.filmemeu.app.ui.TelaPerfis
import com.filmemeu.app.ui.rememberEhTv
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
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
        }
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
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
  aoRegistrarGarantirTeclado: ((() -> Unit)?) -> Unit = {}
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
  val atualizacaoRemota by remember(uidAtualObservado, ctx) {
    if (uidAtualObservado != null) Atualizacao.observar(ctx) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)

  var onde by remember { mutableStateOf(if (Conta.entrou) Onde.PERFIS else Onde.ABRINDO) }
  var modoConvidado by remember { mutableStateOf(false) }
  val pilhaDetalhe = remember { mutableStateListOf<Item>() }
  var aba by remember { mutableStateOf(0) }
  var buscaAberta by remember { mutableStateOf(false) }
  var sessaoCatalogo by remember { mutableStateOf(0) }
  var painelAdminAtualizacaoAberto by remember(uidAtualObservado) { mutableStateOf(false) }
  var versaoAdiadaCodigo by remember(uidAtualObservado) { mutableStateOf<Long?>(null) }

  // Controla a vinheta MovFlix -> M antes de entrar no Login, Perfis e Catalogo.
  var vinhetaAtiva by remember { mutableStateOf(true) }
  var vinhetaToken by remember { mutableIntStateOf(1) }
  var sessaoVerificada by remember { mutableStateOf(false) }
  var loginCarregando by remember { mutableStateOf(false) }
  var perfisCarregando by remember { mutableStateOf(true) }
  var catalogoCarregando by remember { mutableStateOf(true) }

  val mostrarModalAtualizacao = !vinhetaAtiva &&
    uidAtualObservado != null &&
    onde != Onde.ABRINDO &&
    onde != Onde.LOGIN &&
    !painelAdminAtualizacaoAberto &&
    atualizacaoRemota != null &&
    atualizacaoRemota!!.versaoCodigo > versaoLocalCodigo &&
    (atualizacaoRemota!!.obrigatoria || versaoAdiadaCodigo != atualizacaoRemota!!.versaoCodigo)

  val overlayModalAtivo = vinhetaAtiva || painelAdminAtualizacaoAberto || mostrarModalAtualizacao

  val vinhetaPronta = when (onde) {
    Onde.ABRINDO -> false
    Onde.LOGIN -> sessaoVerificada && !loginCarregando
    Onde.PERFIS -> !perfisCarregando
    Onde.CATALOGO -> !catalogoCarregando
    Onde.DETALHE -> true
  }

  // Timeout de seguranca para a vinheta nunca ficar presa se a rede ou Play Services falhar na TV Box.
  LaunchedEffect(vinhetaAtiva, vinhetaToken) {
    if (!vinhetaAtiva) return@LaunchedEffect
    delay(4200)
    if (onde == Onde.ABRINDO) {
      if (Conta.entrou) {
        onde = Onde.PERFIS
      } else {
        Conta.entrarComoConvidado()
        modoConvidado = true
        onde = Onde.CATALOGO
      }
    }
    sessaoVerificada = true
    loginCarregando = false
    perfisCarregando = false
    catalogoCarregando = false
    delay(900)
    vinhetaAtiva = false
  }

  // Se a sessao Firebase for encerrada enquanto o app estava em uma tela autenticada, volta ao Login.
  LaunchedEffect(usuarioAtual, sessaoVerificada, modoConvidado) {
    if (usuarioAtual != null && modoConvidado) {
      modoConvidado = false
    } else if (sessaoVerificada && usuarioAtual == null && !modoConvidado && onde != Onde.LOGIN && onde != Onde.ABRINDO) {
      Conta.perfil = null
      pilhaDetalhe.clear()
      vinhetaAtiva = false
      onde = Onde.LOGIN
    }
  }

  /*
   * Verifica sessao Firebase existente ou tenta login silencioso com Google ao abrir (com timeout curto).
   * Se nao houver conta Google no aparelho, abre direto no catalogo em modo local por enquanto.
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
      modoConvidado = false
      perfisCarregando = true
      onde = Onde.PERFIS
      kotlinx.coroutines.coroutineScope {
        launch { withTimeoutOrNull(4000L) { runCatching { Conta.sincronizarUsuarioNoFirestore(ctx) } } }
        launch { runCatching { com.filmemeu.app.data.Tmdb.preaquecer(infantil = false) } }
      }
    } else {
      Conta.entrarComoConvidado()
      modoConvidado = true
      aba = 0
      buscaAberta = false
      catalogoCarregando = true
      onde = Onde.CATALOGO
      runCatching { com.filmemeu.app.data.Tmdb.preaquecer(infantil = false) }
    }
  }

  fun sairDaConta() {
    escopo.launch {
      modoConvidado = false
      if (Conta.entrou) {
        Conta.sairSuspenso(ctx)
      } else {
        Conta.perfil = null
      }
      pilhaDetalhe.clear()
      vinhetaAtiva = false
      onde = Onde.LOGIN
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

  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      if (evento == Lifecycle.Event.ON_RESUME) {
        resumeTick++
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
        if (ehTv && ev.type == KeyEventType.KeyDown &&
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
      val chaveSessao = uidAtual ?: "convidado"
      if (onde == Onde.ABRINDO) {
        Box(Modifier.fillMaxSize().background(Color(0xFF040812)))
      } else if (onde == Onde.LOGIN || (uidAtual == null && !modoConvidado)) {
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
            modoConvidado = false
            pilhaDetalhe.clear()
            sessaoCatalogo++
            perfisCarregando = true
            loginCarregando = false
            if (!vinhetaAtiva) {
              vinhetaToken++
              vinhetaAtiva = true
            }
            onde = Onde.PERFIS
          },
          aoContinuarSemLogin = {
            Conta.entrarComoConvidado()
            modoConvidado = true
            aba = 0
            buscaAberta = false
            pilhaDetalhe.clear()
            sessaoCatalogo++
            catalogoCarregando = true
            loginCarregando = false
            vinhetaAtiva = false
            onde = Onde.CATALOGO
          }
        )
      } else {
        key(chaveSessao) {
          when (onde) {
            Onde.ABRINDO, Onde.LOGIN -> Unit

            Onde.PERFIS -> TelaPerfis(
              visivel = !overlayModalAtivo,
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
                  },
                  aoTrocarPerfil = {
                    Conta.perfil = null
                    pilhaDetalhe.clear()
                    perfisCarregando = false
                    vinhetaAtiva = false
                    onde = Onde.PERFIS
                  },
                  aoSair = { sairDaConta() },
                  aoAbrirAtualizacao = { painelAdminAtualizacaoAberto = true }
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
                        },
                        aoAbrirOutro = { outro ->
                          pilhaDetalhe.add(outro)
                        },
                        aoAbrirAtualizacao = { painelAdminAtualizacaoAberto = true }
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

    if (painelAdminAtualizacaoAberto && Conta.ehAdmin) {
      ModalPublicarAtualizacao(
        atualizacaoPublicada = atualizacaoRemota,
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
