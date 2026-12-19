package com.filmemeu.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as itensIndexadosDaGrade
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.ClassificacaoIndicativa
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.FavoritosNuvem
import com.filmemeu.app.data.Fileira
import com.filmemeu.app.data.Genero
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.Marca
import com.filmemeu.app.data.OrigemFileira
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.Progresso
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Tamanho do lote de requisicoes paralelas ao carregar todas as categorias em segundo plano. */
private const val LOTE_CARREGAMENTO_GENEROS = 3

/** Subgeneros principais exibidos dentro da secao dedicada de Doramas. */
private val GENEROS_DORAMAS = listOf(
  Genero(18, "Drama"),
  Genero(35, "Comédia"),
  Genero(10749, "Romance"),
  Genero(10759, "Ação e Aventura"),
  Genero(9648, "Mistério"),
  Genero(10765, "Ficção e Fantasia"),
  Genero(80, "Crime"),
  Genero(10751, "Família"),
  Genero(10766, "Novela")
)

/** Fileiras extras de series exibidas na aba Inicio para ampliar o catalogo estilo Netflix. */
private val GENEROS_SERIES_INICIO = listOf(
  Genero(18, "Séries de Drama"),
  Genero(35, "Séries de Comédia"),
  Genero(10759, "Séries de Ação e Aventura"),
  Genero(9648, "Séries de Mistério"),
  Genero(10765, "Séries de Ficção e Fantasia"),
  Genero(80, "Séries Policiais")
)

/** Snapshot em memoria por aba para troca instantanea (0 ms) e retorno rapido do detalhe. */
private data class SnapshotAba(
  val generos: List<Genero>,
  val fileiras: List<Fileira>,
  val destaques: List<Item>
)

private object CacheCatalogo {
  private val abas = ConcurrentHashMap<String, SnapshotAba>()
  @Volatile
  private var sessaoAtual: Int = -1

  fun ler(chave: String, sessao: Int): SnapshotAba? {
    if (sessaoAtual != sessao) return null
    return abas[chave]
  }

  fun salvar(chave: String, sessao: Int, snap: SnapshotAba) {
    if (sessaoAtual != sessao) {
      abas.clear()
      sessaoAtual = sessao
    }
    abas[chave] = snap
  }
}

/** Aquece o cache de imagens do Coil em tamanho adequado para abertura instantanea sem pesar na TV Box. */
private fun precarregarImagens(
  ctx: Context,
  itens: List<Item>,
  limiteCartaz: Int = 4,
  limiteFundo: Int = 1
) {
  val loader = ctx.imageLoader
  itens.take(limiteCartaz).forEach { item ->
    item.cartaz?.let { url ->
      loader.enqueue(
        ImageRequest.Builder(ctx)
          .data(url)
          .size(260, 390)
          .precision(Precision.INEXACT)
          .build()
      )
    }
  }
  itens.asSequence().mapNotNull { it.fundo ?: it.cartaz }.take(limiteFundo).forEach { url ->
    loader.enqueue(
      ImageRequest.Builder(ctx)
        .data(url)
        .size(640, 360)
        .precision(Precision.INEXACT)
        .build()
    )
  }
}

/** Blocos verticais da tela principal (continuar assistindo, fileiras de cards e faixa de Categorias). */
private sealed interface BlocoCatalogo {
  val chave: String
  data object DeContinuar : BlocoCatalogo {
    override val chave: String = "bloco_continuar"
  }
  data class DeFileira(val fileira: Fileira) : BlocoCatalogo {
    override val chave: String = "f_${fileira.tipo.chave}_${fileira.nome}"
  }
  data object DeCategorias : BlocoCatalogo {
    override val chave: String = "bloco_categorias"
  }
}

private enum class OrigemRetornoFoco { HERO, FILEIRA, MINHA, GRADE }

private fun intercalarFilmesESeries(filmes: List<Item>, series: List<Item>): List<Item> {
  if (series.isEmpty()) return filmes
  if (filmes.isEmpty()) return series
  val saida = ArrayList<Item>(filmes.size + series.size)
  val vistos = HashSet<String>(filmes.size + series.size)
  val maxLen = maxOf(filmes.size, series.size)
  for (i in 0 until maxLen) {
    filmes.getOrNull(i)?.let { item ->
      if (vistos.add("${item.tipo.chave}:${item.id}")) saida.add(item)
    }
    series.getOrNull(i)?.let { item ->
      if (vistos.add("${item.tipo.chave}:${item.id}")) saida.add(item)
    }
  }
  return saida
}

private fun generoSerieEquivalente(filmeGeneroId: Int): Int? = when (filmeGeneroId) {
  28, 12 -> 10759
  14, 878 -> 10765
  10752 -> 10768
  16, 35, 80, 99, 18, 10751, 9648, 37 -> filmeGeneroId
  else -> null
}

/**
 * A casa do MovFlix — alinhada visualmente a versao web / Smart TV:
 * - Banner de destaque sorteado a cada entrada (sem bolinhas de slide)
 * - Carrossel de foco fixo (Netflix TV) em TODAS as linhas de cartazes:
 *   foco parado na vaga fixa com escala 1.15 e fileira deslizando em 250 ms
 * - Carrossel centralizado na linha de Categorias
 * - Descer do cabecalho cai direto no primeiro card; subir da primeira fileira
 *   passa pelo botao Assistir do slide antes de voltar ao cabecalho
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun TelaCatalogo(
  aba: Int,
  buscaAberta: Boolean,
  visivel: Boolean = true,
  sessaoCatalogo: Int = 0,
  resetInicioTick: Int = 0,
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoMudarCarregamento: (Boolean) -> Unit = {},
  aoTrocarAba: (Int) -> Unit,
  aoAbrirBusca: () -> Unit,
  aoAbrirTitulo: (Item) -> Unit,
  aoAssistirDireto: (Item) -> Unit = aoAbrirTitulo,
  aoTrocarPerfil: () -> Unit,
  aoSair: () -> Unit,
  aoAbrirAtualizacao: (() -> Unit)? = null,
  anuncios: List<AnuncioSistema> = emptyList(),
  sistemaConfig: SistemaConfig = SistemaConfig(),
  statusAcesso: StatusAcessoUsuario = StatusAcessoUsuario(),
  aoAbrirRenovacao: () -> Unit = {},
  acessoLiberado: Boolean = true,
  motivoBloqueioLicenca: com.filmemeu.app.data.MotivoBloqueioAcesso? = null,
  aoAbrirAtivacao: () -> Unit = {}
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val escopo = rememberCoroutineScope()
  val perfilId = Conta.perfil?.id
  val infantil = Conta.perfil?.infantil == true
  val usuarioAtual by Conta.authStateFlow().collectAsStateWithLifecycle(
    initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
  )
  val uidAtual = usuarioAtual?.uid

  var busca by remember { mutableStateOf("") }
  var generoEscolhido by remember { mutableStateOf<Genero?>(null) }
  var tipoCategoriaEscolhida by remember { mutableStateOf<Tipo?>(null) }
  var verTodosTitulo by remember { mutableStateOf<String?>(null) }
  var verTodosLista by remember { mutableStateOf<List<Item>>(emptyList()) }

  var generos by remember { mutableStateOf<List<Genero>>(emptyList()) }
  var fileiras by remember { mutableStateOf<List<Fileira>>(emptyList()) }
  var destaques by remember { mutableStateOf<List<Item>>(emptyList()) }
  var grade by remember { mutableStateOf<List<Item>>(emptyList()) }
  var pagina by remember { mutableStateOf(1) }
  var carregando by remember { mutableStateOf(false) }
  var carregandoMinha by remember { mutableStateOf(false) }
  var recado by remember { mutableStateOf<String?>(null) }
  val carregandoFileiras = remember { mutableStateMapOf<String, Boolean>() }
  var continuar by remember { mutableStateOf<List<Marca>>(emptyList()) }
  var salvos by remember { mutableStateOf<List<Item>>(emptyList()) }

  LaunchedEffect(uidAtual, perfilId) {
    if (perfilId == null) {
      salvos = emptyList()
      return@LaunchedEffect
    }
    if (uidAtual == null) {
      salvos = Guardados.minha(ctx)
      return@LaunchedEffect
    }
    FavoritosNuvem.observarMinhaLista(ctx, uidAtual, perfilId).collect { listaNuvem ->
      salvos = listaNuvem
    }
  }

  LaunchedEffect(carregando, fileiras.isEmpty(), aba, recado) {
    val carregandoInicial = carregando ||
      (fileiras.isEmpty() && aba != ABA_MINHA && aba != ABA_SHORTS && aba != ABA_TV && recado == null)
    aoMudarCarregamento(carregandoInicial)
  }
  var porqueViuTitulo by remember { mutableStateOf<String?>(null) }
  var porqueViuItens by remember { mutableStateOf<List<Item>>(emptyList()) }
  var versaoRetorno by remember { mutableIntStateOf(0) }

  // Ao voltar do player ou segundo plano, atualiza os dados do perfil na conta.
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      if (evento == Lifecycle.Event.ON_RESUME) {
        versaoRetorno++
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  // Assim que entra no perfil (ou volta do player), sincroniza o historico do perfil na conta
  // para que TV e Android mostrem exatamente o que este perfil assistiu.
  LaunchedEffect(perfilId, versaoRetorno) {
    if (perfilId == null) return@LaunchedEffect
    continuar = Guardados.continuar(ctx)
    salvos = Guardados.minha(ctx)
    val sincronizado = Progresso.sincronizar(ctx)
    continuar = sincronizado
  }

  LaunchedEffect(visivel, perfilId) {
    if (visivel && perfilId != null) {
      continuar = Guardados.continuar(ctx)
    }
  }

  val estadoFileiras = rememberLazyListState()
  val estadoMinha = rememberLazyListState()
  val estadoGrade = rememberLazyGridState()

  LaunchedEffect(resetInicioTick) {
    if (resetInicioTick <= 0) return@LaunchedEffect
    generoEscolhido = null
    tipoCategoriaEscolhida = null
    verTodosTitulo = null
    verTodosLista = emptyList()
    continuar = Guardados.continuar(ctx)
    runCatching { estadoFileiras.scrollToItem(0, 0) }
  }

  var focarCabecalho by remember { mutableStateOf<(() -> Unit)?>(null) }
  val focoAssistirDestaque = remember { FocusRequester() }
  val focoPrimeiroCardGrade = remember { FocusRequester() }
  val focoItemGradeSelecionado = remember { FocusRequester() }

  var focarPrimeiraFileira by remember { mutableStateOf<(() -> Unit)?>(null) }
  var focarPrimeiraLinhaMinha by remember { mutableStateOf<(() -> Unit)?>(null) }
  var focarPrimeiroItemTv by remember { mutableStateOf<(() -> Unit)?>(null) }
  var focarBlocoPorChave by remember { mutableStateOf<((String) -> Unit)?>(null) }
  var focarLinhaMinhaPorIndice by remember { mutableStateOf<((Int) -> Unit)?>(null) }
  var focarBuscaEntrada by remember { mutableStateOf<(() -> Unit)?>(null) }

  var ultimoOrigemFoco by remember(sessaoCatalogo) { mutableStateOf<OrigemRetornoFoco?>(null) }
  var origemAntesDaGrade by remember(sessaoCatalogo) { mutableStateOf<OrigemRetornoFoco?>(null) }
  var ultimoBlocoKey by remember(sessaoCatalogo) { mutableStateOf<String?>(null) }
  var ultimaLinhaMinhaIdx by remember(sessaoCatalogo) { mutableIntStateOf(0) }
  var ultimoIndiceGrade by remember(sessaoCatalogo) { mutableIntStateOf(-1) }
  var jaFicouOculto by remember { mutableStateOf(false) }
  var restaurandoRetorno by remember { mutableStateOf(false) }

  val tipoDaAba = when (aba) {
    2, ABA_DORAMAS -> Tipo.SERIE
    else -> Tipo.FILME
  }
  val ehTv = rememberEhTv()
  val inicio = aba == 0
  val naDorama = aba == ABA_DORAMAS
  val naTv = aba == ABA_TV
  val naMinha = aba == ABA_MINHA
  val naShorts = !ehTv && aba == ABA_SHORTS
  val naGrade = !buscaAberta && !naShorts && !naTv && (generoEscolhido != null || verTodosTitulo != null)
  val chaveAba = "${aba}_${infantil}"
  val inputMode = LocalInputModeManager.current
  var jaFocouEntrada by remember(sessaoCatalogo) { mutableStateOf(false) }
  var destaqueExpandido by remember(sessaoCatalogo) { mutableStateOf(!ehTv) }
  var cabecalhoTemFoco by remember { mutableStateOf(false) }
  var subindoParaCabecalho by remember { mutableStateOf(false) }
  var resetarCicloInicio by remember { mutableIntStateOf(0) }

  LaunchedEffect(buscaAberta, naGrade, naMinha, destaques.size, visivel) {
    aoRegistrarRecuperarFoco {
      if (!visivel) return@aoRegistrarRecuperarFoco
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      when {
        buscaAberta -> focarBuscaEntrada?.invoke()
        naGrade && ultimoIndiceGrade >= 0 -> runCatching { focoItemGradeSelecionado.requestFocus() }
        naGrade -> runCatching { focoPrimeiroCardGrade.requestFocus() }
        naMinha && (continuar.isNotEmpty() || porqueViuItens.isNotEmpty() || salvos.isNotEmpty()) ->
          focarPrimeiraLinhaMinha?.invoke()
        ultimoOrigemFoco == OrigemRetornoFoco.HERO && destaques.isNotEmpty() -> {
          destaqueExpandido = true
          focarBlocoPorChave?.invoke("__hero__") ?: runCatching { focoAssistirDestaque.requestFocus() }
        }
        ultimoOrigemFoco == OrigemRetornoFoco.FILEIRA && ultimoBlocoKey != null -> {
          focarBlocoPorChave?.invoke(ultimoBlocoKey!!)
        }
        else -> focarCabecalho?.invoke()
      }
    }
  }

  // Na TV Box, foca a aba Inicio do cabecalho e mantem o Hero limpo ate descer pelo D-pad.
  LaunchedEffect(buscaAberta, naMinha, naGrade, visivel, ehTv) {
    if (ehTv && visivel && !jaFocouEntrada && ultimoOrigemFoco == null && !buscaAberta && !naMinha && !naGrade) {
      jaFocouEntrada = true
      destaqueExpandido = false
      estadoFileiras.scrollToItem(0)
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      repeat(10) {
        val focar = focarCabecalho
        if (focar != null) {
          focar()
          return@LaunchedEffect
        }
        delay(25)
      }
    }
  }

  LaunchedEffect(aba) {
    generoEscolhido = null
    tipoCategoriaEscolhida = null
    verTodosTitulo = null
    verTodosLista = emptyList()
    ultimoOrigemFoco = null
    origemAntesDaGrade = null
    ultimoBlocoKey = null
    ultimaLinhaMinhaIdx = 0
    ultimoIndiceGrade = -1
    destaqueExpandido = !ehTv
    estadoFileiras.scrollToItem(0)
    estadoMinha.scrollToItem(0)
  }

  fun fecharGrade() {
    val origemVolta = origemAntesDaGrade
    val blocoVolta = ultimoBlocoKey
    val linhaMinhaVolta = ultimaLinhaMinhaIdx
    generoEscolhido = null
    tipoCategoriaEscolhida = null
    verTodosTitulo = null
    verTodosLista = emptyList()
    ultimoIndiceGrade = -1
    ultimoOrigemFoco = origemVolta
    origemAntesDaGrade = null
    restaurandoRetorno = true
    escopo.launch {
      if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      delay(30)
      when {
        origemVolta == OrigemRetornoFoco.MINHA -> focarLinhaMinhaPorIndice?.invoke(linhaMinhaVolta)
        blocoVolta != null -> focarBlocoPorChave?.invoke(blocoVolta)
        ehTv -> focarCabecalho?.invoke()
      }
      delay(140)
      restaurandoRetorno = false
    }
  }

  BackHandler(enabled = visivel && !buscaAberta && naGrade) {
    fecharGrade()
  }

  BackHandler(enabled = visivel && !buscaAberta && naShorts) {
    aoTrocarAba(0)
  }

  BackHandler(enabled = visivel && !buscaAberta && naTv && !ehTv) {
    aoTrocarAba(0)
  }

  // Ao entrar numa categoria ou "Ver todos", leva o foco inicial para o 1o card da grade.
  LaunchedEffect(naGrade, generoEscolhido, verTodosTitulo, grade.size, verTodosLista.size) {
    if (!visivel || !naGrade) return@LaunchedEffect
    if (ultimoIndiceGrade >= 0) return@LaunchedEffect
    val lista = if (verTodosTitulo != null) verTodosLista else grade
    if (lista.isEmpty()) return@LaunchedEffect
    estadoGrade.scrollToItem(0)
    var focou = false
    repeat(6) {
      if (!focou) {
        delay(28)
        focou = runCatching { focoPrimeiroCardGrade.requestFocus(); true }.getOrDefault(false)
      }
    }
  }

  // Ao voltar do detalhe (ou do player), restaura o foco exatamente no ponto de origem sem ir ao topo.
  LaunchedEffect(visivel) {
    if (!visivel) {
      jaFicouOculto = true
      restaurandoRetorno = true
      return@LaunchedEffect
    }
    if (!jaFicouOculto) {
      restaurandoRetorno = false
      return@LaunchedEffect
    }
    jaFicouOculto = false
    restaurandoRetorno = true
    versaoRetorno++

    delay(28)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    when {
      buscaAberta -> Unit // TelaBusca cuida da restauracao no ultimoIndiceFocado
      naGrade && ultimoOrigemFoco == OrigemRetornoFoco.GRADE && ultimoIndiceGrade >= 0 -> {
        var focou = false
        repeat(8) {
          if (!focou) {
            focou = runCatching { focoItemGradeSelecionado.requestFocus(); true }.getOrDefault(false)
            if (!focou) delay(28)
          }
        }
      }
      naMinha && ultimoOrigemFoco == OrigemRetornoFoco.MINHA -> {
        focarLinhaMinhaPorIndice?.invoke(ultimaLinhaMinhaIdx)
      }
      !naMinha && !naGrade -> {
        when (ultimoOrigemFoco) {
          OrigemRetornoFoco.HERO -> {
            destaqueExpandido = true
            focarBlocoPorChave?.invoke("__hero__") ?: run {
              estadoFileiras.scrollToItem(0)
              var focou = false
              repeat(8) {
                if (!focou) {
                  focou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
                  if (!focou) delay(28)
                }
              }
            }
          }
          OrigemRetornoFoco.FILEIRA -> {
            destaqueExpandido = !ehTv
            val chave = ultimoBlocoKey
            if (chave != null) {
              focarBlocoPorChave?.invoke(chave)
            } else {
              focarCabecalho?.invoke()
            }
          }
          else -> {
            if (ehTv) focarCabecalho?.invoke()
          }
        }
      }
      else -> if (ehTv) focarCabecalho?.invoke()
    }
    delay(150)
    restaurandoRetorno = false
  }

  var buscaEstavaAberta by remember { mutableStateOf(false) }
  LaunchedEffect(buscaAberta) {
    if (buscaEstavaAberta && !buscaAberta && visivel) {
      delay(30)
      if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      when {
        naGrade && ultimoIndiceGrade >= 0 -> runCatching { focoItemGradeSelecionado.requestFocus() }
        naGrade -> runCatching { focoPrimeiroCardGrade.requestFocus() }
        naMinha -> focarLinhaMinhaPorIndice?.invoke(ultimaLinhaMinhaIdx)
        ultimoOrigemFoco == OrigemRetornoFoco.FILEIRA && ultimoBlocoKey != null -> {
          destaqueExpandido = !ehTv
          focarBlocoPorChave?.invoke(ultimoBlocoKey!!)
        }
        else -> {
          destaqueExpandido = !ehTv
          focarCabecalho?.invoke()
        }
      }
    }
    buscaEstavaAberta = buscaAberta
  }

  fun subirParaCabecalho() {
    destaqueExpandido = !ehTv
    resetarCicloInicio++
    subindoParaCabecalho = true
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    // Foca a aba ativa imediatamente e impede aoFocarCabecalho de cancelar esta rolagem.
    focarCabecalho?.invoke()
    escopo.launch {
      try {
        when {
          naGrade -> estadoGrade.scrollToItem(0)
          naMinha -> estadoMinha.scrollToItem(0, 0)
          !buscaAberta -> estadoFileiras.scrollToItem(0, 0)
        }
        repeat(8) {
          if (cabecalhoTemFoco) return@repeat
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          focarCabecalho?.invoke()
          delay(16)
        }
      } finally {
        subindoParaCabecalho = false
      }
    }
  }

  val roladoNoCatalogo = if (naMinha) {
    estadoMinha.firstVisibleItemIndex > 0 || estadoMinha.firstVisibleItemScrollOffset > 0
  } else {
    estadoFileiras.firstVisibleItemIndex > 0 || estadoFileiras.firstVisibleItemScrollOffset > 0
  }
  val precisaVoltarCabecalho = visivel && !buscaAberta && !naGrade && !naShorts && (
    roladoNoCatalogo || (ehTv && (!cabecalhoTemFoco || destaqueExpandido))
    )

  BackHandler(enabled = precisaVoltarCabecalho) {
    subirParaCabecalho()
  }

  fun entrarNoDestaque(viaDpad: Boolean = true) {
    destaqueExpandido = true
    escopo.launch {
      if (estadoFileiras.firstVisibleItemIndex > 3 || estadoFileiras.firstVisibleItemIndex == 0) {
        estadoFileiras.scrollToItem(0, 0)
      } else {
        estadoFileiras.animateScrollToItem(0, 0)
      }
      if (!viaDpad) return@launch
      if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      else if (inputMode.inputMode == InputMode.Touch) return@launch
      var focou = false
      repeat(14) {
        if (!focou) {
          focou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(20)
        }
      }
      if (!focou && ehTv) {
        destaqueExpandido = false
        focarCabecalho?.invoke()
      } else if (ehTv) {
        if (estadoFileiras.firstVisibleItemIndex == 0 && estadoFileiras.firstVisibleItemScrollOffset != 0) {
          estadoFileiras.scrollToItem(0, 0)
        }
        delay(60)
        if (estadoFileiras.firstVisibleItemIndex == 0 && estadoFileiras.firstVisibleItemScrollOffset != 0) {
          estadoFileiras.scrollToItem(0, 0)
        }
      }
    }
  }

  fun subirParaAssistirDoSlide() {
    entrarNoDestaque(viaDpad = true)
  }

  /* ----- carregamento da Minha MovFlix (recarrega ao voltar do player) ----- */

  LaunchedEffect(perfilId, naMinha, infantil, versaoRetorno) {
    if (!naMinha) return@LaunchedEffect
    continuar = Guardados.continuar(ctx)
    salvos = Guardados.minha(ctx)
    carregandoMinha = true
    continuar = Progresso.sincronizar(ctx)
    salvos = Guardados.minha(ctx)
    carregandoMinha = false
    val base = continuar.firstOrNull()?.let { Triple(it.tipo, it.id, it.titulo) }
      ?: salvos.firstOrNull()?.let { Triple(it.tipo, it.id, it.titulo) }
    if (base != null) {
      porqueViuTitulo = base.third
      porqueViuItens = try {
        Tmdb.parecidos(base.first, base.second, infantil)
      } catch (_: Exception) {
        emptyList()
      }
    } else {
      porqueViuTitulo = null
      porqueViuItens = emptyList()
    }
  }

  /* ----- carregamento das fileiras (com cache por aba e busca paralela) ----- */

  LaunchedEffect(aba, infantil, sessaoCatalogo) {
    if (naMinha || naShorts || naTv) return@LaunchedEffect

    val emCache = CacheCatalogo.ler(chaveAba, sessaoCatalogo)
    if (emCache != null && emCache.fileiras.isNotEmpty()) {
      recado = null
      carregando = false
      carregandoFileiras.clear()
      generos = emCache.generos
      fileiras = emCache.fileiras
      destaques = emCache.destaques
      emCache.fileiras.take(2).forEach { f ->
        precarregarImagens(ctx, f.itens, limiteCartaz = 6, limiteFundo = 2)
      }
      return@LaunchedEffect
    }

    recado = null
    carregando = true
    carregandoFileiras.clear()
    fileiras = emptyList()
    destaques = emptyList()

    suspend fun <T> seguro(padrao: T, bloco: suspend () -> T): T = try {
      bloco()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      padrao
    }

    // Na entrada inicial usa a pagina 1 (ja aquecida no cache pelo preaquecer); nas proximas entradas varia 1..2.
    suspend fun paginaVariada(carregar: suspend (Int) -> List<Item>): Pair<List<Item>, Int> {
      val pag = if (sessaoCatalogo == 0) 1 else (1..2).random()
      val itens = seguro(emptyList()) { carregar(pag) }
      if (itens.size >= 6) return itens.shuffled() to pag
      val p1 = if (pag == 1) itens else seguro(emptyList()) { carregar(1) }
      return p1.shuffled() to 1
    }

    try {
      if (naDorama) {
        val generosDoramaVariados = GENEROS_DORAMAS.shuffled()
        generos = emptyList()
        coroutineScope {
          val vemRecentes = async { seguro(emptyList()) { Tmdb.doramas(1, infantil, recentes = true) } }
          val vemAlta = async { paginaVariada { p -> Tmdb.doramas(p, infantil) } }
          val vemConsagrados = async { paginaVariada { p -> Tmdb.doramas(p, infantil, consagrados = true) } }
          val vemSubgeneros = generosDoramaVariados.map { g ->
            async { paginaVariada { p -> Tmdb.doramas(p, infantil, generoId = g.id) } }
          }

          val montadas = ArrayList<Fileira>()

          // Doramas Recentes sempre no topo em ordem cronologica (sem misturar).
          val recentes = vemRecentes.await()
          if (recentes.isNotEmpty()) {
            montadas.add(
              Fileira(
                nome = "Doramas Recentes",
                itens = recentes,
                tipo = Tipo.SERIE,
                generoId = Tmdb.GENERO_DORAMAS,
                origem = OrigemFileira.DORAMAS_RECENTES
              )
            )
            fileiras = montadas.toList()
            destaques = recentes.filter { it.fundo != null }.take(8)
            carregando = false
            precarregarImagens(ctx, recentes, limiteCartaz = 4, limiteFundo = 1)
          }

          val (alta, pagAlta) = vemAlta.await()
          if (alta.isNotEmpty()) {
            montadas.add(
              Fileira(
                nome = "Doramas em Alta",
                itens = alta,
                tipo = Tipo.SERIE,
                generoId = Tmdb.GENERO_DORAMAS,
                origem = OrigemFileira.DORAMAS,
                paginaAtual = pagAlta
              )
            )
            if (destaques.isEmpty()) {
              destaques = alta.filter { it.fundo != null }.shuffled().take(8)
            }
          }

          val (consagrados, pagCons) = vemConsagrados.await()
          if (consagrados.isNotEmpty()) {
            montadas.add(
              Fileira(
                nome = "Doramas Consagrados",
                itens = consagrados,
                tipo = Tipo.SERIE,
                generoId = Tmdb.GENERO_DORAMAS,
                origem = OrigemFileira.DORAMAS_CONSAGRADOS,
                paginaAtual = pagCons
              )
            )
            if (destaques.isEmpty()) {
              destaques = consagrados.filter { it.fundo != null }.shuffled().take(8)
            }
          }

          val generosDoramaComItens = ArrayList<Genero>()
          vemSubgeneros.forEachIndexed { i, vem ->
            val (itens, pagGen) = vem.await()
            if (itens.isNotEmpty()) {
              val g = generosDoramaVariados[i]
              generosDoramaComItens.add(g)
              montadas.add(
                Fileira(
                  nome = g.nome,
                  itens = itens,
                  tipo = Tipo.SERIE,
                  generoId = g.id,
                  origem = OrigemFileira.DORAMAS_GENERO,
                  paginaAtual = pagGen
                )
              )
            }
          }
          generos = generosDoramaComItens
          fileiras = montadas.toList()
        }
      } else {
        coroutineScope {
          // Fase 1 (topo imediato): generos + lancamentos (+ series no Inicio) para liberar a tela sem gargalo na TV Box.
          val vemGeneros = async { seguro(emptyList()) { Tmdb.generos(tipoDaAba) } }
          val vemNovidades = async { seguro(emptyList()) { Tmdb.lancamentos(tipoDaAba, 1, infantil) } }
          val vemSeries = async {
            if (inicio) seguro(emptyList()) { Tmdb.lancamentos(Tipo.SERIE, 1, infantil) } else emptyList()
          }

          val montadas = ArrayList<Fileira>()

          val novidades = vemNovidades.await()
          if (novidades.isNotEmpty()) {
            val nome = if (tipoDaAba == Tipo.FILME) "Lançamentos" else "No ar agora"
            montadas.add(
              Fileira(
                nome = nome,
                itens = novidades,
                tipo = tipoDaAba,
                generoId = Tmdb.GENERO_LANCAMENTOS,
                origem = OrigemFileira.LANCAMENTOS
              )
            )
            // Destaque inicial dentre os lancamentos mais recentes.
            destaques = novidades.filter { it.fundo != null }.take(8)
            precarregarImagens(ctx, novidades, limiteCartaz = 4, limiteFundo = 1)
          }

          if (inicio) {
            val series = vemSeries.await()
            if (series.isNotEmpty()) {
              montadas.add(
                Fileira(
                  nome = "Séries no ar agora",
                  itens = series,
                  tipo = Tipo.SERIE,
                  generoId = Tmdb.GENERO_LANCAMENTOS,
                  origem = OrigemFileira.LANCAMENTOS
                )
              )
            }
          }

          // Publica o topo imediatamente e libera a UI antes de iniciar as fileiras secundarias.
          if (montadas.isNotEmpty()) {
            fileiras = montadas.toList()
            carregando = false
          }

          val listaGeneros = vemGeneros.await()
          generos = listaGeneros
          delay(120)

          // Fase 2A (publicacao rapida apos o topo): Top 10 Brasil, Porque voce viu, especiais + 5 primeiros generos.
          val planosTodos = listaGeneros.shuffled()
          val planosIniciais = planosTodos.take(LOTE_CARREGAMENTO_GENEROS)
          val planosRestantes = planosTodos.drop(LOTE_CARREGAMENTO_GENEROS)
          val continuarAtual = continuar.ifEmpty { Guardados.continuar(ctx) }
          val salvosAtual = salvos.ifEmpty { Guardados.minha(ctx) }
          val historicoBase = if (inicio) {
            continuarAtual.firstOrNull()?.let { Triple(it.tipo, it.id, it.titulo) }
              ?: salvosAtual.firstOrNull()?.let { Triple(it.tipo, it.id, it.titulo) }
          } else {
            null
          }

          val vemTop10Filmes = async {
            if (inicio || aba == 1) runCatching { Tmdb.top10(Tipo.FILME, infantil) }.getOrDefault(emptyList())
            else emptyList()
          }
          val vemTop10Series = async {
            if (inicio || aba == 2) runCatching { Tmdb.top10(Tipo.SERIE, infantil) }.getOrDefault(emptyList())
            else emptyList()
          }
          val vemPorqueViu = async {
            if (historicoBase != null) {
              runCatching { Tmdb.parecidos(historicoBase.first, historicoBase.second, infantil) }.getOrDefault(emptyList())
            } else {
              emptyList()
            }
          }
          val vemDoramas = async {
            if (inicio || aba == 2) paginaVariada { p -> Tmdb.doramas(p, infantil) } else emptyList<Item>() to 1
          }
          val vemReligiosos = async {
            if (inicio || aba == 1) paginaVariada { p -> Tmdb.religiosos(p, infantil) } else emptyList<Item>() to 1
          }
          val vemConsagrados = async { paginaVariada { p -> Tmdb.consagrados(tipoDaAba, p, infantil) } }
          val vemSeriesConsagradas = async {
            if (inicio) paginaVariada { p -> Tmdb.consagrados(Tipo.SERIE, p, infantil) } else emptyList<Item>() to 1
          }
          val vemListasIniciais = planosIniciais.map { g ->
            async { paginaVariada { p -> Tmdb.porGenero(tipoDaAba, g.id, p, infantil) } }
          }

          fun adicionarUnica(f: Fileira) {
            val chave = "${f.tipo.chave}:${f.nome}"
            if (montadas.none { "${it.tipo.chave}:${it.nome}" == chave }) {
              montadas.add(f)
            }
          }

          if (inicio || aba == 1) {
            val topFilmes = vemTop10Filmes.await()
            if (topFilmes.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = if (infantil) "Top 10 em filmes infantis hoje" else "Brasil: top 10 em filmes hoje",
                  itens = topFilmes,
                  tipo = Tipo.FILME,
                  origem = OrigemFileira.TOP_10,
                  temMais = false,
                  ehTop10 = true
                )
              )
            }
          }

          if (inicio || aba == 2) {
            val topSeries = vemTop10Series.await()
            if (topSeries.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = if (infantil) "Top 10 em séries infantis hoje" else "Brasil: top 10 em séries hoje",
                  itens = topSeries,
                  tipo = Tipo.SERIE,
                  origem = OrigemFileira.TOP_10,
                  temMais = false,
                  ehTop10 = true
                )
              )
            }
          }

          if (historicoBase != null) {
            val parecidos = vemPorqueViu.await()
            if (parecidos.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = "Porque você viu ${historicoBase.third}",
                  itens = parecidos,
                  tipo = historicoBase.first,
                  origem = OrigemFileira.CONSAGRADOS,
                  temMais = false
                )
              )
            }
          }

          if (inicio || aba == 2) {
            val (listaDoramas, pagDoramas) = vemDoramas.await()
            if (listaDoramas.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = "Doramas",
                  itens = listaDoramas,
                  tipo = Tipo.SERIE,
                  generoId = Tmdb.GENERO_DORAMAS,
                  origem = OrigemFileira.DORAMAS,
                  paginaAtual = pagDoramas
                )
              )
            }
          }

          if (inicio || aba == 1) {
            val (listaReligiosos, pagReligiosos) = vemReligiosos.await()
            if (listaReligiosos.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = "Filmes Religiosos",
                  itens = listaReligiosos,
                  tipo = Tipo.FILME,
                  generoId = Tmdb.GENERO_RELIGIOSOS,
                  origem = OrigemFileira.RELIGIOSOS,
                  paginaAtual = pagReligiosos
                )
              )
            }
          }

          val (consagrados, pagConsagrados) = vemConsagrados.await()
          if (consagrados.isNotEmpty()) {
            adicionarUnica(
              Fileira(
                nome = if (inicio) "Consagrados do cinema" else "Consagrados",
                itens = consagrados,
                tipo = tipoDaAba,
                origem = OrigemFileira.CONSAGRADOS,
                paginaAtual = pagConsagrados
              )
            )
            if (destaques.isEmpty()) {
              destaques = consagrados.filter { it.fundo != null }.shuffled().take(8)
            }
          }

          if (inicio) {
            val (seriesConsagradas, pagSeriesCons) = vemSeriesConsagradas.await()
            if (seriesConsagradas.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = "Séries aclamadas",
                  itens = seriesConsagradas,
                  tipo = Tipo.SERIE,
                  origem = OrigemFileira.CONSAGRADOS,
                  paginaAtual = pagSeriesCons
                )
              )
            }
          }

          val idsGenerosVazios = HashSet<Int>()

          vemListasIniciais.forEachIndexed { i, vem ->
            val (itens, pagGen) = vem.await()
            val g = planosIniciais[i]
            if (itens.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = g.nome,
                  itens = itens,
                  tipo = tipoDaAba,
                  generoId = g.id,
                  origem = OrigemFileira.GENERO,
                  paginaAtual = pagGen
                )
              )
            } else {
              val serieEquiv = if (inicio) generoSerieEquivalente(g.id) else null
              val temSeriesEquiv = serieEquiv != null && runCatching {
                Tmdb.porGenero(Tipo.SERIE, serieEquiv, 1, infantil).isNotEmpty()
              }.getOrDefault(false)
              if (!temSeriesEquiv) idsGenerosVazios.add(g.id)
            }
          }

          if (idsGenerosVazios.isNotEmpty()) {
            generos = listaGeneros.filterNot { it.id in idsGenerosVazios }
          }
          fileiras = montadas.toList()
          carregando = false

          // Fase 2B: carrega TODOS os demais generos do TMDB + series/animes extras em lotes suaves sem travar a TV Box.
          for (lote in planosRestantes.chunked(LOTE_CARREGAMENTO_GENEROS)) {
            delay(50)
            val resultadosLote = lote.map { g ->
              g to async { paginaVariada { p -> Tmdb.porGenero(tipoDaAba, g.id, p, infantil) } }
            }
            resultadosLote.forEach { (g, deferred) ->
              val (itens, pagGen) = deferred.await()
              if (itens.isNotEmpty()) {
                adicionarUnica(
                  Fileira(
                    nome = g.nome,
                    itens = itens,
                    tipo = tipoDaAba,
                    generoId = g.id,
                    origem = OrigemFileira.GENERO,
                    paginaAtual = pagGen
                  )
                )
              } else {
                val serieEquiv = if (inicio) generoSerieEquivalente(g.id) else null
                val temSeriesEquiv = serieEquiv != null && runCatching {
                  Tmdb.porGenero(Tipo.SERIE, serieEquiv, 1, infantil).isNotEmpty()
                }.getOrDefault(false)
                if (!temSeriesEquiv) idsGenerosVazios.add(g.id)
              }
            }
            if (idsGenerosVazios.isNotEmpty()) {
              generos = listaGeneros.filterNot { it.id in idsGenerosVazios }
            }
            fileiras = montadas.toList()
          }

          if (inicio) {
            for (loteSeries in GENEROS_SERIES_INICIO.shuffled().chunked(LOTE_CARREGAMENTO_GENEROS)) {
              delay(50)
              val vemLote = loteSeries.map { g ->
                g to async { paginaVariada { p -> Tmdb.porGenero(Tipo.SERIE, g.id, p, infantil) } }
              }
              vemLote.forEach { (g, deferred) ->
                val (itens, pagGen) = deferred.await()
                if (itens.isNotEmpty()) {
                  adicionarUnica(
                    Fileira(
                      nome = g.nome,
                      itens = itens,
                      tipo = Tipo.SERIE,
                      generoId = g.id,
                      origem = OrigemFileira.GENERO,
                      paginaAtual = pagGen
                    )
                  )
                }
              }
              fileiras = montadas.toList()
            }

            val (animes, pagAnimes) = runCatching {
              paginaVariada { p -> Tmdb.porGenero(Tipo.ANIME, null, p, infantil) }
            }.getOrDefault(emptyList<Item>() to 1)
            if (animes.isNotEmpty()) {
              adicionarUnica(
                Fileira(
                  nome = "Animes e Animações",
                  itens = animes,
                  tipo = Tipo.ANIME,
                  generoId = null,
                  origem = OrigemFileira.GENERO,
                  paginaAtual = pagAnimes
                )
              )
              fileiras = montadas.toList()
            }
          }
        }
      }

      if (fileiras.isNotEmpty()) {
        recado = null
        CacheCatalogo.salvar(chaveAba, sessaoCatalogo, SnapshotAba(generos, fileiras, destaques))
      } else if (destaques.isEmpty()) {
        recado = "O catálogo está fora do ar por um instante. Tente de novo daqui a pouco."
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      if (fileiras.isEmpty() && destaques.isEmpty()) {
        recado = "O catálogo está fora do ar por um instante. Tente de novo daqui a pouco."
      } else {
        recado = null
      }
    }
    carregando = false
  }

  /**
   * Pre-carrega automaticamente a proxima pagina de uma fileira horizontal
   * antes que ela chegue ao fim, evitando qualquer espaco vazio no final.
   */
  fun carregarMaisNaFileira(alvo: Fileira) {
    val chave = "${alvo.tipo.chave}_${alvo.nome}"
    if (carregandoFileiras[chave] == true) return
    val atual = fileiras.firstOrNull { "${it.tipo.chave}_${it.nome}" == chave } ?: return
    if (!atual.temMais) return

    carregandoFileiras[chave] = true
    escopo.launch {
      try {
        val proxima = atual.paginaAtual + 1
        var recebidos = when (atual.origem) {
          OrigemFileira.LANCAMENTOS -> {
            val viaPadrao = Tmdb.lancamentos(atual.tipo, proxima, infantil)
            if (viaPadrao.isNotEmpty()) {
              viaPadrao
            } else {
              Tmdb.lancamentosDoAno(atual.tipo, proxima, infantil)
            }
          }
          OrigemFileira.TOP_10 -> emptyList()
          OrigemFileira.CONSAGRADOS -> Tmdb.consagrados(atual.tipo, proxima, infantil)
          OrigemFileira.GENERO -> Tmdb.porGenero(atual.tipo, atual.generoId, proxima, infantil)
          OrigemFileira.DORAMAS -> Tmdb.doramas(proxima, infantil)
          OrigemFileira.DORAMAS_RECENTES -> Tmdb.doramas(proxima, infantil, recentes = true)
          OrigemFileira.DORAMAS_CONSAGRADOS -> Tmdb.doramas(proxima, infantil, consagrados = true)
          OrigemFileira.DORAMAS_GENERO -> Tmdb.doramas(proxima, infantil, generoId = atual.generoId)
          OrigemFileira.RELIGIOSOS -> Tmdb.religiosos(proxima, infantil)
        }

        val existentes = atual.itens.map { "${it.tipo.chave}:${it.id}" }.toHashSet()
        var novos = recebidos.filter { existentes.add("${it.tipo.chave}:${it.id}") }

        // Se a pagina de lancamentos de cinema repetiu tudo, continua pelos lancamentos do ano.
        if (novos.isEmpty() && atual.origem == OrigemFileira.LANCAMENTOS) {
          recebidos = Tmdb.lancamentosDoAno(atual.tipo, proxima, infantil)
          novos = recebidos.filter { existentes.add("${it.tipo.chave}:${it.id}") }
        }

        if (novos.isNotEmpty()) {
          precarregarImagens(ctx, novos, limiteCartaz = 8, limiteFundo = 0)
        }

        val atualizadas = fileiras.map { f ->
          if ("${f.tipo.chave}_${f.nome}" == chave) {
            if (novos.isNotEmpty()) {
              f.copy(itens = f.itens + novos, paginaAtual = proxima, temMais = true)
            } else if (recebidos.isEmpty()) {
              f.copy(paginaAtual = proxima, temMais = false)
            } else {
              f.copy(paginaAtual = proxima, temMais = proxima < 25)
            }
          } else {
            f
          }
        }
        fileiras = atualizadas
        if (atualizadas.isNotEmpty()) {
          CacheCatalogo.salvar(chaveAba, sessaoCatalogo, SnapshotAba(generos, atualizadas, destaques))
        }
      } catch (_: Exception) {
        // Silencioso: tenta novamente no proximo avanco se houver falha momentanea de rede.
      } finally {
        carregandoFileiras[chave] = false
      }
    }
  }

  /* ----- a grade: categoria selecionada ----- */

  suspend fun carregarPaginaCategoria(gen: Genero, pag: Int): List<Item> = when {
    gen.id == Tmdb.GENERO_DORAMAS -> Tmdb.doramas(pag, infantil)
    gen.id == Tmdb.GENERO_RELIGIOSOS -> Tmdb.religiosos(pag, infantil)
    naDorama && gen.id > 0 -> Tmdb.doramas(pag, infantil, generoId = gen.id)
    tipoCategoriaEscolhida != null -> Tmdb.porGenero(tipoCategoriaEscolhida!!, gen.id, pag, infantil)
    inicio && gen.id == Tmdb.GENERO_LANCAMENTOS -> coroutineScope {
      val vemFilmes = async { runCatching { Tmdb.lancamentosDoAno(Tipo.FILME, pag, infantil) }.getOrDefault(emptyList()) }
      val vemSeries = async { runCatching { Tmdb.lancamentosDoAno(Tipo.SERIE, pag, infantil) }.getOrDefault(emptyList()) }
      intercalarFilmesESeries(vemFilmes.await(), vemSeries.await())
    }
    inicio && gen.id > 0 -> {
      val serieGeneroId = generoSerieEquivalente(gen.id)
      if (serieGeneroId != null) {
        coroutineScope {
          val vemFilmes = async { runCatching { Tmdb.porGenero(Tipo.FILME, gen.id, pag, infantil) }.getOrDefault(emptyList()) }
          val vemSeries = async { runCatching { Tmdb.porGenero(Tipo.SERIE, serieGeneroId, pag, infantil) }.getOrDefault(emptyList()) }
          intercalarFilmesESeries(vemFilmes.await(), vemSeries.await())
        }
      } else {
        Tmdb.porGenero(Tipo.FILME, gen.id, pag, infantil)
      }
    }
    else -> Tmdb.porGenero(tipoDaAba, gen.id, pag, infantil)
  }

  LaunchedEffect(generoEscolhido, tipoCategoriaEscolhida, aba) {
    val gen = generoEscolhido
    if (gen == null) {
      if (fileiras.isNotEmpty() || destaques.isNotEmpty()) recado = null
      return@LaunchedEffect
    }
    if (naMinha || buscaAberta) return@LaunchedEffect
    recado = null
    carregando = true
    pagina = 1
    grade = try {
      carregarPaginaCategoria(gen, 1).also { precarregarImagens(ctx, it, limiteCartaz = 12, limiteFundo = 0) }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      recado = "Não deu para carregar a lista."
      emptyList()
    }
    carregando = false
  }

  fun maisUmaPagina() {
    val gen = generoEscolhido ?: return
    if (carregando) return
    escopo.launch {
      carregando = true
      val proxima = pagina + 1
      val novos = try {
        carregarPaginaCategoria(gen, proxima)
      } catch (_: Exception) {
        emptyList()
      }
      if (novos.isNotEmpty()) {
        val ja = grade.map { "${it.tipo.chave}:${it.id}" }.toHashSet()
        val unicos = novos.filter { ja.add("${it.tipo.chave}:${it.id}") }
        if (unicos.isNotEmpty()) {
          grade = grade + unicos
        }
        pagina = proxima
      }
      carregando = false
    }
  }

  BoxWithConstraints(Modifier.fillMaxSize().background(Cor.bg)) {
    val retrato = maxWidth < 600.dp
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp
    val larguraCardGrade = if (retrato) 104 else if (compacto) 110 else 138
    val alturaHero = when {
      retrato -> (maxHeight * 0.46f).coerceIn(280.dp, 410.dp)
      compacto -> (maxHeight * 0.62f).coerceIn(230.dp, 420.dp)
      else -> (maxHeight * 0.64f).coerceIn(246.dp, 440.dp)
    }

    var catalogoTemFoco by remember { mutableStateOf(false) }

    Column(
      Modifier
        .fillMaxSize()
        .background(Cor.bg)
        .onFocusChanged { catalogoTemFoco = it.hasFocus }
        .onPreviewKeyEvent { ev ->
          if (visivel && !restaurandoRetorno && !catalogoTemFoco && ev.type == KeyEventType.KeyDown &&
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
            when {
              buscaAberta -> focarBuscaEntrada?.invoke()
              naGrade -> runCatching { focoPrimeiroCardGrade.requestFocus() }
              naTv -> focarPrimeiroItemTv?.invoke()
              else -> focarCabecalho?.invoke()
            }
            true
          } else {
            false
          }
        }
    ) {
      if (!naShorts || buscaAberta) {
        Box(
          Modifier
            .fillMaxWidth()
            .onFocusChanged { cabecalhoTemFoco = it.hasFocus }
            .focusProperties {
              val cabecalhoHabilitado = visivel && !restaurandoRetorno
              canFocus = cabecalhoHabilitado
              enter = { if (cabecalhoHabilitado) FocusRequester.Default else FocusRequester.Cancel }
            }
        ) {
          CabecalhoMovFlix(
            abaSelecionada = aba,
            buscaAberta = buscaAberta,
            compacto = compacto,
            retrato = retrato,
            aoRegistrarFocarCabecalho = { focarCabecalho = it },
            trocarAbaAoFocar = ehTv && !retrato,
            aoFocarCabecalho = {
              if (!subindoParaCabecalho && !restaurandoRetorno && visivel && inputMode.inputMode != InputMode.Touch) {
                if (ehTv && !retrato) destaqueExpandido = false
                escopo.launch {
                  when {
                    naGrade && estadoGrade.firstVisibleItemIndex > 0 -> estadoGrade.animateScrollToItem(0)
                    naMinha && (estadoMinha.firstVisibleItemIndex > 0 || estadoMinha.firstVisibleItemScrollOffset > 0) -> {
                      if (estadoMinha.firstVisibleItemIndex > 4) {
                        estadoMinha.scrollToItem(0, 0)
                      } else {
                        estadoMinha.animateScrollToItem(0, 0)
                      }
                    }
                    !buscaAberta && (estadoFileiras.firstVisibleItemIndex > 0 || estadoFileiras.firstVisibleItemScrollOffset > 0) -> {
                      if (estadoFileiras.firstVisibleItemIndex > 4) {
                        estadoFileiras.scrollToItem(0, 0)
                      } else {
                        estadoFileiras.animateScrollToItem(0, 0)
                      }
                    }
                  }
                }
              }
            },
            aoDescerDoCabecalho = {
              // Do cabecalho nas abas principais, desce primeiro para revelar o Hero (Assistir / Mais informacoes).
              when {
                buscaAberta -> {
                  focarBuscaEntrada?.invoke()
                  true
                }
                naGrade -> {
                  val lista = if (verTodosTitulo != null) verTodosLista else grade
                  if (lista.isNotEmpty()) {
                    escopo.launch {
                      estadoGrade.scrollToItem(0)
                      delay(24)
                      runCatching { focoPrimeiroCardGrade.requestFocus() }
                    }
                    true
                  } else {
                    false
                  }
                }
                naMinha -> {
                  if (continuar.isNotEmpty() || porqueViuItens.isNotEmpty() || salvos.isNotEmpty()) {
                    focarPrimeiraLinhaMinha?.invoke()
                    true
                  } else {
                    false
                  }
                }
                naTv -> {
                  focarPrimeiroItemTv?.invoke()
                  true
                }
                destaques.isNotEmpty() -> {
                  entrarNoDestaque(viaDpad = true)
                  true
                }
                (inicio && continuar.isNotEmpty()) || fileiras.isNotEmpty() -> {
                  focarPrimeiraFileira?.invoke()
                  true
                }
                else -> false
              }
            },
            aoAbrirBusca = aoAbrirBusca,
            aoTrocarAba = { novaAba ->
              busca = ""
              generoEscolhido = null
              tipoCategoriaEscolhida = null
              verTodosTitulo = null
              verTodosLista = emptyList()
              aoTrocarAba(novaAba)
            },
            aoTrocarPerfil = aoTrocarPerfil,
            aoSair = aoSair,
            aoAbrirAtualizacao = aoAbrirAtualizacao
          )
        }
      }

      val bannersDispensados = remember { mutableStateListOf<String>() }
      var avisoVencimentoDispensado by remember(statusAcesso.assinaturaAteMs, sistemaConfig.cobrancaAtivadaEmMs) {
        mutableStateOf(false)
      }
      val diasAvisoVencimento = remember(statusAcesso, sistemaConfig) {
        LicencaAcesso.precisaAvisoVencimento3Dias(statusAcesso, sistemaConfig)
      }
      val vencimentoContaMs = remember(statusAcesso, sistemaConfig) {
        LicencaAcesso.calcularVencimentoContaMs(statusAcesso, sistemaConfig)
      }
      val anuncioBanner = remember(anuncios, ehTv, bannersDispensados.size) {
        PainelAdmin.filtrarAnunciosAtivos(anuncios, ehTv, AnuncioSistema.TIPO_BANNER)
          .firstOrNull { !bannersDispensados.contains(it.id) }
      }
      val anuncioTv = remember(anuncios, ehTv) {
        PainelAdmin.filtrarAnunciosAtivos(anuncios, ehTv, AnuncioSistema.TIPO_TV_RODAPE)
          .firstOrNull()
      }

      if (!acessoLiberado &&
        motivoBloqueioLicenca == com.filmemeu.app.data.MotivoBloqueioAcesso.ASSINATURA_VENCIDA &&
        !buscaAberta && !naGrade && !naShorts && !naMinha
      ) {
        Row(
          Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compacto) 14.dp else 24.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF172033))
            .border(1.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.VpnKey,
            contentDescription = null,
            tint = Cor.accent,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Acesso expirado • Você pode navegar, mas precisa ativar ou renovar para assistir.",
            color = Color(0xFFE2E8F0),
            fontSize = if (compacto) 11.5.sp else 12.5.sp,
            modifier = Modifier.weight(1f)
          )
          Botao(
            texto = "Ativar conta",
            jeito = Jeito.PRIMARIO,
            pequeno = true,
            modifier = Modifier.testTag("catalog_preview_activate_button")
          ) {
            aoAbrirAtivacao()
          }
        }
      }

      if (!avisoVencimentoDispensado && !buscaAberta && !naGrade && !naTv && !naShorts && !naMinha &&
        diasAvisoVencimento != null && vencimentoContaMs > 0L
      ) {
        FaixaAvisoVencimentoPlano(
          diasRestantes = diasAvisoVencimento,
          dataVencimentoTexto = formatarDataCurta(vencimentoContaMs),
          compacto = compacto,
          modifier = Modifier.padding(
            horizontal = if (compacto) 14.dp else 24.dp,
            vertical = 6.dp
          ),
          aoRenovar = aoAbrirRenovacao,
          aoDispensar = { avisoVencimentoDispensado = true }
        )
      }

      if (!buscaAberta && !naGrade && !naTv && !naShorts && !naMinha && anuncioBanner != null) {
        BannerAnuncioSistema(
          anuncio = anuncioBanner,
          compacto = compacto,
          modifier = Modifier.padding(
            horizontal = if (compacto) 14.dp else 24.dp,
            vertical = 6.dp
          ),
          aoDispensar = { bannersDispensados.add(anuncioBanner.id) }
        )
      }

      val mostrarRecado = recado != null && !buscaAberta && !naMinha && !naShorts && !naTv &&
        (if (naGrade) grade.isEmpty() && verTodosLista.isEmpty() else fileiras.isEmpty() && destaques.isEmpty())
      if (mostrarRecado) {
        Text(
          recado!!,
          color = Cor.danger,
          fontSize = 13.sp,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
      }

      Box(Modifier.weight(1f).fillMaxWidth()) {
        val baseAtiva = visivel && !buscaAberta && !naGrade

        // Camada base (Fileiras / Minha MovFlix / TV ao Vivo) permanece montada para preservar
        // rolagem vertical, card selecionado de cada carrossel e categoria ativa.
        Box(
          Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (!buscaAberta && !naGrade) 1f else 0f }
            .focusProperties {
              canFocus = baseAtiva
              enter = { if (baseAtiva) FocusRequester.Default else FocusRequester.Cancel }
            }
            .onPreviewKeyEvent { !baseAtiva }
            .pointerInput(baseAtiva) {
              if (!baseAtiva) {
                awaitPointerEventScope {
                  while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                  }
                }
              }
            }
        ) {
          if (naTv) {
            if (!sistemaConfig.tvAoVivoAtiva && !Conta.ehAdmin) {
              AvisoTvDesativadaAdmin()
            } else {
              TelaTvAoVivo(
                infantil = infantil,
                compacto = compacto,
                retrato = retrato,
                ativo = baseAtiva,
                aoSubirParaCabecalho = { subirParaCabecalho() },
                aoRegistrarFocarPrimeiroItem = { focarPrimeiroItemTv = it },
                anuncioTv = anuncioTv,
                acessoLiberado = acessoLiberado,
                aoBloquearReproducao = aoAbrirAtivacao
              )
            }
          } else if (naShorts) {
            if (!acessoLiberado) {
              Box(
                Modifier
                  .fillMaxSize()
                  .background(Cor.bg)
                  .padding(24.dp),
                contentAlignment = Alignment.Center
              ) {
                Column(
                  Modifier
                    .widthIn(max = 420.dp)
                    .border(1.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .background(Cor.panel, RoundedCornerShape(16.dp))
                    .padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Cor.accent,
                    modifier = Modifier.size(34.dp)
                  )
                  Text(
                    text = "Ative sua conta para ver vídeos",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                  )
                  Text(
                    text = "As prévias em vídeo dos Shorts ficam bloqueadas até a ativação. Você pode continuar explorando filmes e séries ou inserir seu código agora.",
                    color = Cor.muted,
                    fontSize = 13.sp
                  )
                  Botao(
                    texto = "Ativar conta",
                    jeito = Jeito.PRIMARIO,
                    modifier = Modifier.testTag("shorts_locked_activate_button")
                  ) {
                    aoAbrirAtivacao()
                  }
                  Botao(
                    texto = "Explorar catálogo",
                    jeito = Jeito.FANTASMA,
                    modifier = Modifier.testTag("shorts_locked_explore_button")
                  ) {
                    aoTrocarAba(0)
                  }
                }
              }
            } else {
              TelaShorts(
                visivel = baseAtiva,
                sessaoCatalogo = sessaoCatalogo,
                aoAbrirTitulo = aoAbrirTitulo,
                aoAssistirDireto = aoAssistirDireto,
                aoExplorarGrade = { aoTrocarAba(1) }
              )
            }
          } else if (naMinha) {
            MinhaMovFlix(
              continuar = continuar,
              salvos = salvos,
              porqueViuTitulo = porqueViuTitulo,
              porqueViuItens = porqueViuItens,
              carregando = carregandoMinha,
              compacto = compacto,
              retrato = retrato,
              ativo = baseAtiva,
              estado = estadoMinha,
              aoRegistrarFocoPrimeiraLinha = { focarPrimeiraLinhaMinha = it },
              aoRegistrarFocarLinha = { focarLinhaMinhaPorIndice = it },
              aoSubirParaCabecalho = { subirParaCabecalho() },
              aoAbrir = { linhaIdx, item ->
                ultimoOrigemFoco = OrigemRetornoFoco.MINHA
                ultimaLinhaMinhaIdx = linhaIdx
                aoAbrirTitulo(item)
              },
              aoVerTodosRecomendados = { linhaIdx ->
                if (porqueViuTitulo != null && porqueViuItens.isNotEmpty()) {
                  origemAntesDaGrade = OrigemRetornoFoco.MINHA
                  ultimaLinhaMinhaIdx = linhaIdx
                  ultimoIndiceGrade = -1
                  verTodosTitulo = "Porque você viu $porqueViuTitulo"
                  verTodosLista = porqueViuItens
                }
              },
              aoEsquecer = { tipo, id ->
                Guardados.esquecer(ctx, tipo, id)
                continuar = Guardados.continuar(ctx)
                escopo.launch { Progresso.apagar(ctx, tipo, id) }
              }
            )
          } else {
            Fileiras(
              chaveTab = chaveAba,
              fileiras = fileiras,
              continuar = if (inicio) continuar else emptyList(),
              mostrarContinuar = inicio,
              destaques = destaques,
              rotuloDestaque = if (naDorama) "DORAMA EM DESTAQUE" else "LANÇAMENTO",
              destaqueExpandido = destaqueExpandido || !ehTv || retrato || inputMode.inputMode == InputMode.Touch,
              generos = remember(generos, aba, naDorama) {
                when {
                  naDorama -> listOf(Genero(Tmdb.GENERO_DORAMAS, "Todos os Doramas")) + generos
                  aba == 1 -> listOf(
                    Genero(Tmdb.GENERO_LANCAMENTOS, "Lançamentos"),
                    Genero(Tmdb.GENERO_RELIGIOSOS, "Filmes Religiosos")
                  ) + generos
                  aba == 2 -> listOf(
                    Genero(Tmdb.GENERO_LANCAMENTOS, "Lançamentos"),
                    Genero(Tmdb.GENERO_DORAMAS, "Doramas")
                  ) + generos
                  else -> listOf(
                    Genero(Tmdb.GENERO_LANCAMENTOS, "Lançamentos"),
                    Genero(Tmdb.GENERO_DORAMAS, "Doramas"),
                    Genero(Tmdb.GENERO_RELIGIOSOS, "Filmes Religiosos")
                  ) + generos
                }
              },
              alturaHero = alturaHero,
              compacto = compacto,
              retrato = retrato,
              carregando = carregando,
              ativo = baseAtiva,
              estado = estadoFileiras,
              focoAssistirDestaque = focoAssistirDestaque,
              cabecalhoFocado = cabecalhoTemFoco,
              subindoCabecalho = subindoParaCabecalho,
              resetarCicloInicio = resetarCicloInicio,
              aoRegistrarFocoPrimeiraFileira = { focarPrimeiraFileira = it },
              aoRegistrarFocarBloco = { focarBlocoPorChave = it },
              aoExpandirDestaque = { entrarNoDestaque(viaDpad = false) },
              aoMarcarDestaqueExpandido = { destaqueExpandido = true },
              aoColapsarDestaqueParaDescer = { if (ehTv && !retrato) destaqueExpandido = false },
              aoSubirParaCabecalho = { subirParaCabecalho() },
              aoSubirParaAssistir = {
                if (destaques.isNotEmpty()) subirParaAssistirDoSlide() else subirParaCabecalho()
              },
              aoAbrirDoDestaque = { item ->
                ultimoOrigemFoco = OrigemRetornoFoco.HERO
                aoAbrirTitulo(item)
              },
              aoAbrirDaFileira = { chaveBloco, item ->
                ultimoOrigemFoco = OrigemRetornoFoco.FILEIRA
                ultimoBlocoKey = chaveBloco
                aoAbrirTitulo(item)
              },
              aoAssistirDestaque = { item ->
                ultimoOrigemFoco = OrigemRetornoFoco.HERO
                aoAssistirDireto(item)
              },
              aoCarregarMaisFileira = { f -> carregarMaisNaFileira(f) },
              aoGenero = { g ->
                origemAntesDaGrade = OrigemRetornoFoco.FILEIRA
                ultimoBlocoKey = BlocoCatalogo.DeCategorias.chave
                ultimoIndiceGrade = -1
                tipoCategoriaEscolhida = null
                generoEscolhido = g
              },
              aoVerTodosFileira = { f ->
                origemAntesDaGrade = OrigemRetornoFoco.FILEIRA
                ultimoBlocoKey = BlocoCatalogo.DeFileira(f).chave
                ultimoIndiceGrade = -1
                if (f.generoId != null) {
                  tipoCategoriaEscolhida = f.tipo
                  generoEscolhido = Genero(f.generoId, f.nome)
                } else {
                  tipoCategoriaEscolhida = null
                  verTodosTitulo = f.nome
                  verTodosLista = f.itens
                }
              },
              aoEsquecerContinuar = { tipo, id ->
                Guardados.esquecer(ctx, tipo, id)
                continuar = Guardados.continuar(ctx)
                escopo.launch { Progresso.apagar(ctx, tipo, id) }
              }
            )
          }
        }

        if (naGrade) {
          val gradeAtiva = visivel && !buscaAberta
          Box(
            Modifier
              .fillMaxSize()
              .background(Cor.bg)
              .focusProperties {
                canFocus = gradeAtiva
                enter = { if (gradeAtiva) FocusRequester.Default else FocusRequester.Cancel }
              }
          ) {
            Grade(
              itens = if (verTodosTitulo != null) verTodosLista else grade,
              titulo = verTodosTitulo ?: generoEscolhido?.nome ?: "Catálogo",
              subtitulo = when (generoEscolhido?.id) {
                Tmdb.GENERO_LANCAMENTOS -> when {
                  tipoCategoriaEscolhida == Tipo.SERIE || aba == 2 -> "Séries • Últimos 12 meses"
                  tipoCategoriaEscolhida == Tipo.FILME || aba == 1 -> "Filmes • Últimos 12 meses"
                  else -> "Filmes e Séries • Últimos 12 meses"
                }
                Tmdb.GENERO_DORAMAS -> "K-Dramas & Séries Asiáticas"
                Tmdb.GENERO_RELIGIOSOS -> "Filmes • Fé, Bíblicos e Cristãos"
                else -> when {
                  naDorama && generoEscolhido != null -> "Doramas"
                  tipoCategoriaEscolhida == Tipo.SERIE || aba == 2 -> "Séries"
                  tipoCategoriaEscolhida == Tipo.FILME || aba == 1 -> "Filmes"
                  inicio && generoEscolhido != null && generoSerieEquivalente(generoEscolhido!!.id) != null -> "Filmes e Séries"
                  inicio && generoEscolhido != null -> "Filmes"
                  else -> null
                }
              },
              larguraCard = larguraCardGrade,
              compacto = compacto,
              carregando = carregando && verTodosTitulo == null,
              estado = estadoGrade,
              focoPrimeiroCard = focoPrimeiroCardGrade,
              ultimoIndiceSelecionado = ultimoIndiceGrade,
              focoItemSelecionado = focoItemGradeSelecionado,
              aoVoltar = { fecharGrade() },
              aoAbrir = { idx, item ->
                ultimoOrigemFoco = OrigemRetornoFoco.GRADE
                ultimoIndiceGrade = idx
                aoAbrirTitulo(item)
              },
              aoCarregarMais = { maisUmaPagina() }
            )
          }
        }

        if (buscaAberta) {
          Box(
            Modifier
              .fillMaxSize()
              .background(Cor.bg)
          ) {
            TelaBusca(
              infantil = infantil,
              termoInicial = busca,
              visivel = visivel,
              aoMudarTermo = { busca = it },
              aoRegistrarFocarEntrada = { focarBuscaEntrada = it },
              aoSubirParaCabecalho = { focarCabecalho?.invoke() },
              aoAbrirTitulo = aoAbrirTitulo
            )
          }
        }
      }
    }

    if (!ehTv) {
      BarraInferiorSmartphone(
        abaSelecionada = aba,
        buscaAberta = buscaAberta,
        naGrade = naGrade,
        emDetalhe = false,
        aoIrInicio = {
          busca = ""
          generoEscolhido = null
          tipoCategoriaEscolhida = null
          verTodosTitulo = null
          verTodosLista = emptyList()
          aoTrocarAba(0)
        },
        aoAbrirCatalogoShorts = {
          busca = ""
          generoEscolhido = null
          tipoCategoriaEscolhida = null
          verTodosTitulo = null
          verTodosLista = emptyList()
          aoTrocarAba(ABA_SHORTS)
        },
        aoAbrirBusca = {
          aoAbrirBusca()
        },
        aoAbrirMinha = {
          busca = ""
          generoEscolhido = null
          tipoCategoriaEscolhida = null
          verTodosTitulo = null
          verTodosLista = emptyList()
          aoTrocarAba(ABA_MINHA)
        },
        modifier = Modifier.align(Alignment.BottomCenter)
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Fileiras(
  chaveTab: String,
  fileiras: List<Fileira>,
  continuar: List<Marca>,
  mostrarContinuar: Boolean,
  destaques: List<Item>,
  rotuloDestaque: String,
  destaqueExpandido: Boolean,
  generos: List<Genero>,
  alturaHero: Dp,
  compacto: Boolean,
  retrato: Boolean,
  carregando: Boolean,
  ativo: Boolean,
  estado: LazyListState,
  focoAssistirDestaque: FocusRequester,
  cabecalhoFocado: Boolean,
  subindoCabecalho: Boolean,
  resetarCicloInicio: Int,
  aoRegistrarFocoPrimeiraFileira: (() -> Unit) -> Unit,
  aoRegistrarFocarBloco: ((String) -> Unit) -> Unit,
  aoExpandirDestaque: () -> Unit,
  aoMarcarDestaqueExpandido: () -> Unit,
  aoColapsarDestaqueParaDescer: () -> Unit,
  aoSubirParaCabecalho: () -> Unit,
  aoSubirParaAssistir: () -> Unit,
  aoAbrirDoDestaque: (Item) -> Unit,
  aoAbrirDaFileira: (String, Item) -> Unit,
  aoAssistirDestaque: (Item) -> Unit,
  aoCarregarMaisFileira: (Fileira) -> Unit,
  aoGenero: (Genero) -> Unit,
  aoVerTodosFileira: (Fileira) -> Unit,
  aoEsquecerContinuar: (Tipo, Int) -> Unit
) {
  val escopo = rememberCoroutineScope()
  var qualDestaque by remember(destaques) { mutableIntStateOf(0) }
  val logosDestaque = remember { mutableStateMapOf<String, String>() }

  val itensContinuar = remember(continuar) {
    continuar.map { m -> Item(m.id, m.tipo, m.titulo, null, null, m.cartaz, m.fundo, "") }
  }
  val mapaMarcas = remember(continuar) {
    continuar.associateBy { "${it.tipo.chave}:${it.id}" }
  }
  var itemParaExcluir by remember { mutableStateOf<Item?>(null) }

  LaunchedEffect(destaques, ativo, destaqueExpandido, estado.firstVisibleItemIndex) {
    if (!ativo || destaqueExpandido || destaques.size <= 1 || estado.firstVisibleItemIndex > 0) {
      return@LaunchedEffect
    }
    while (true) {
      delay(12_000)
      qualDestaque = (qualDestaque + 1) % destaques.size
    }
  }

  val blocos = remember(fileiras, generos, itensContinuar, mostrarContinuar) {
    val lista = ArrayList<BlocoCatalogo>()
    if (mostrarContinuar && itensContinuar.isNotEmpty()) {
      lista.add(BlocoCatalogo.DeContinuar)
    }
    // Posicao fixa da faixa de categorias apos as primeiras 4 fileiras para nao pular ao carregar lotes.
    val posCategorias = minOf(4, fileiras.size)
    fileiras.forEachIndexed { idx, f ->
      if (idx == posCategorias && generos.isNotEmpty()) {
        lista.add(BlocoCatalogo.DeCategorias)
      }
      lista.add(BlocoCatalogo.DeFileira(f))
    }
    if (fileiras.size < posCategorias && generos.isNotEmpty()) {
      lista.add(BlocoCatalogo.DeCategorias)
    }
    lista
  }

  val ctxFileiras = LocalContext.current
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focadoresPorSlot = remember(chaveTab) { mutableStateMapOf<Int, Pair<String, () -> Boolean>>() }
  var jobScrollSlot by remember(chaveTab) { mutableStateOf<Job?>(null) }
  var ciclosVisiveis by remember(chaveTab) { mutableIntStateOf(3) }
  var passouDoNovoInicio by remember(chaveTab) { mutableStateOf(false) }

  LaunchedEffect(resetarCicloInicio) {
    if (resetarCicloInicio > 0) {
      passouDoNovoInicio = false
    }
  }

  val temHero = destaques.isNotEmpty()
  val deslocamentoHero = if (temHero) 1 else 0
  val tamanhoCiclo = deslocamentoHero + blocos.size
  val ciclosEfetivos = if (tamanhoCiclo > 0 && blocos.isNotEmpty()) ciclosVisiveis else if (tamanhoCiclo > 0) 1 else 0
  val totalSlots = ciclosEfetivos * tamanhoCiclo

  // Pre-aquece os 2 primeiros cards das 2 fileiras logo abaixo durante a rolagem vertical.
  LaunchedEffect(estado, blocos, tamanhoCiclo, deslocamentoHero) {
    if (blocos.isEmpty() || tamanhoCiclo <= 0) return@LaunchedEffect
    snapshotFlow { estado.firstVisibleItemIndex }
      .distinctUntilChanged()
      .collect { primeiroIdx ->
        for (delta in 1..2) {
          val pos = (primeiroIdx + delta) % tamanhoCiclo
          if (temHero && pos == 0) continue
          val bloco = blocos.getOrNull(pos - deslocamentoHero)
          if (bloco is BlocoCatalogo.DeFileira) {
            precarregarImagens(ctxFileiras, bloco.fileira.itens, limiteCartaz = 4, limiteFundo = 1)
          } else if (bloco is BlocoCatalogo.DeContinuar) {
            precarregarImagens(ctxFileiras, itensContinuar, limiteCartaz = 4, limiteFundo = 1)
          }
        }
      }
  }

  LaunchedEffect(estado, totalSlots, tamanhoCiclo, blocos.size, ehTv, retrato, temHero, destaqueExpandido, cabecalhoFocado, subindoCabecalho) {
    if (tamanhoCiclo <= 0 || blocos.isEmpty()) return@LaunchedEffect
    snapshotFlow {
      Triple(
        estado.firstVisibleItemIndex,
        estado.firstVisibleItemScrollOffset,
        estado.isScrollInProgress
      )
    }
      .distinctUntilChanged()
      .collect { (primeiroVisivel, offsetVisivel, rolando) ->
        val ultimoVisivel = estado.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (totalSlots > 0 && ultimoVisivel >= totalSlots - maxOf(6, tamanhoCiclo / 2)) {
          ciclosVisiveis += 2
        }

        if (subindoCabecalho || cabecalhoFocado) {
          passouDoNovoInicio = false
          return@collect
        }

        if (primeiroVisivel >= tamanhoCiclo) {
          passouDoNovoInicio = true
          if (!rolando) {
            val destino = primeiroVisivel % tamanhoCiclo
            if (destino == 0 && temHero) aoMarcarDestaqueExpandido()
            estado.scrollToItem(destino, offsetVisivel)
            passouDoNovoInicio = false
            if (ehTv && inputMode.inputMode != InputMode.Touch) {
              var focou = false
              repeat(6) {
                if (!focou) {
                  focou = focadoresPorSlot[destino]?.second?.invoke() == true
                  if (!focou) delay(16)
                }
              }
            }
          }
        } else if (passouDoNovoInicio) {
          // Depois que o novo banner inicial (card 3) passou para o topo (Imagem 2),
          // bloqueia voltar para cima aos ultimos cards (Imagem 4) e fixa no novo inicio.
          passouDoNovoInicio = false
          if (temHero) aoMarcarDestaqueExpandido()
          estado.scrollToItem(0, 0)
          if (ehTv && inputMode.inputMode != InputMode.Touch) {
            var focou = false
            repeat(6) {
              if (!focou) {
                focou = focadoresPorSlot[0]?.second?.invoke() == true
                if (!focou) delay(16)
              }
            }
          }
        } else if (ehTv && !retrato && temHero && destaqueExpandido && primeiroVisivel == 0 && offsetVisivel > 0 && !rolando) {
          estado.scrollToItem(0, 0)
        }
      }
  }

  fun focarSlot(slotAlvo: Int) {
    if (tamanhoCiclo <= 0 || slotAlvo < 0) return
    if (blocos.isNotEmpty() && slotAlvo >= totalSlots - maxOf(4, tamanhoCiclo / 2)) {
      ciclosVisiveis += 2
    }
    val limite = maxOf(totalSlots, ciclosVisiveis * tamanhoCiclo)
    if (slotAlvo >= limite) return
    val modoTvBox = ehTv && !retrato
    val posNoCiclo = slotAlvo % tamanhoCiclo
    val ehHeroAlvo = temHero && posNoCiclo == 0

    // Cancela qualquer animacao anterior para que toques rapidos no D-pad deslizem direto ao destino.
    jobScrollSlot?.cancel()

    // Transfere o foco SINCRONAMENTE antes da rolagem sempre que o slot ja estiver composto.
    var jaFocou = focadoresPorSlot[slotAlvo]?.second?.invoke() == true
    jobScrollSlot = escopo.launch {
      if (slotAlvo == 0 && temHero) {
        if (estado.firstVisibleItemIndex > 3 || estado.firstVisibleItemIndex == 0) {
          estado.scrollToItem(0, 0)
        } else {
          estado.animateScrollToItem(0, 0)
        }
      } else if (modoTvBox) {
        val perto = kotlin.math.abs(slotAlvo - estado.firstVisibleItemIndex) <= 6
        if (!jaFocou && !perto) {
          estado.scrollToItem(slotAlvo, 0)
        } else {
          estado.animateScrollToItem(slotAlvo, 0)
        }
      } else {
        val visivel = estado.layoutInfo.visibleItemsInfo.firstOrNull { it.index == slotAlvo }
        val fora = visivel == null ||
          visivel.offset < 0 ||
          (visivel.offset + visivel.size) > estado.layoutInfo.viewportEndOffset
        if (fora) {
          val perto = kotlin.math.abs(slotAlvo - estado.firstVisibleItemIndex) <= 6
          if (!jaFocou && !perto) {
            estado.scrollToItem(slotAlvo)
          } else {
            estado.animateScrollToItem(slotAlvo)
          }
        }
      }

      if (!jaFocou) {
        repeat(8) {
          if (!jaFocou) {
            jaFocou = focadoresPorSlot[slotAlvo]?.second?.invoke() == true
            if (!jaFocou) delay(16)
          }
        }
        if (modoTvBox && !ehHeroAlvo) {
          val aposComposicao = estado.layoutInfo.visibleItemsInfo.firstOrNull { it.index == slotAlvo }
          if (aposComposicao == null || aposComposicao.offset < -2 || aposComposicao.offset > 4) {
            estado.scrollToItem(slotAlvo, 0)
          }
        }
      }
    }
  }

  LaunchedEffect(blocos, temHero, ciclosEfetivos, tamanhoCiclo) {
    aoRegistrarFocoPrimeiraFileira {
      if (blocos.isNotEmpty()) focarSlot(deslocamentoHero)
    }
    aoRegistrarFocarBloco { chave ->
      if (tamanhoCiclo <= 0) return@aoRegistrarFocarBloco
      val visivelBase = estado.firstVisibleItemIndex
      val candidatos = if (chave == "__hero__") {
        if (temHero) (0 until ciclosEfetivos).map { it * tamanhoCiclo } else emptyList()
      } else {
        val idx = blocos.indexOfFirst { it.chave == chave }
        if (idx >= 0) (0 until ciclosEfetivos).map { it * tamanhoCiclo + deslocamentoHero + idx } else emptyList()
      }
      val alvo = candidatos.minByOrNull { kotlin.math.abs(it - visivelBase) }
      if (alvo != null) focarSlot(alvo)
    }
  }

  val specPadrao = LocalBringIntoViewSpec.current
  val specRolagemTv = remember(specPadrao, ehTv, retrato) {
    if (!ehTv || retrato) {
      specPadrao
    } else {
      object : BringIntoViewSpec {
        override fun calculateScrollDistance(
          offset: Float,
          size: Float,
          containerSize: Float
        ): Float = 0f
      }
    }
  }

  Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides specRolagemTv) {
      LazyColumn(
        state = estado,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (!ehTv) 104.dp else 24.dp)
      ) {
      if (carregando && fileiras.isEmpty() && itensContinuar.isEmpty()) {
        item(key = "carregando") {
          Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Rodinha()
          }
        }
      } else if (totalSlots > 0) {
        items(
          count = totalSlots,
          key = { slot ->
            val ciclo = slot / tamanhoCiclo
            val pos = slot % tamanhoCiclo
            if (temHero && pos == 0) {
              "c${ciclo}_hero_destaque"
            } else {
              val bloco = blocos[pos - deslocamentoHero]
              "c${ciclo}_${bloco.chave}"
            }
          }
        ) { slot ->
          val ciclo = slot / tamanhoCiclo
          val pos = slot % tamanhoCiclo

          if (temHero && pos == 0) {
            val chaveSlot = "c${ciclo}_hero_destaque"
            val focoHeroLocal = remember(chaveSlot) { FocusRequester() }
            val focoUsado = if (ciclo == 0) focoAssistirDestaque else focoHeroLocal
            val seguro = qualDestaque.coerceIn(0, destaques.lastIndex)
            val atual = destaques[seguro]
            val chaveLogo = "${atual.tipo.chave}:${atual.id}"

            LaunchedEffect(slot, chaveSlot, focoUsado) {
              focadoresPorSlot[slot] = chaveSlot to {
                runCatching { focoUsado.requestFocus(); true }.getOrDefault(false)
              }
            }
            DisposableEffect(slot, chaveSlot) {
              onDispose {
                if (focadoresPorSlot[slot]?.first == chaveSlot) {
                  focadoresPorSlot.remove(slot)
                }
              }
            }

            LaunchedEffect(chaveLogo) {
              if (atual.logo.isNullOrBlank() && logosDestaque[chaveLogo] == null) {
                val encontrada = runCatching { Tmdb.logo(atual.tipo, atual.id) }.getOrNull()
                if (!encontrada.isNullOrBlank()) {
                  logosDestaque[chaveLogo] = encontrada
                }
              }
            }

            Destaque(
              item = atual,
              logoUrl = atual.logo ?: logosDestaque[chaveLogo],
              rotulo = rotuloDestaque,
              altura = alturaHero,
              compacto = compacto,
              retrato = retrato,
              topoExtra = 0.dp,
              expandido = destaqueExpandido || ciclo > 0,
              focoAssistir = focoUsado,
              aoExpandir = aoExpandirDestaque,
              aoSubir = {
                if (slot == 0) {
                  aoSubirParaCabecalho()
                } else {
                  focarSlot(slot - 1)
                }
              },
              aoDescer = {
                if (ciclo == 0) aoColapsarDestaqueParaDescer()
                if (blocos.isNotEmpty()) focarSlot(slot + 1)
              },
              aoAssistir = { aoAssistirDestaque(atual) },
              aoInfo = { aoAbrirDoDestaque(atual) }
            )
          } else {
            val bloco = blocos[pos - deslocamentoHero]
            val chaveSlot = "c${ciclo}_${bloco.chave}"
            DisposableEffect(slot, chaveSlot) {
              onDispose {
                if (focadoresPorSlot[slot]?.first == chaveSlot) {
                  focadoresPorSlot.remove(slot)
                }
              }
            }

            val subirDaLinha: () -> Unit = {
              when {
                slot == 0 -> aoSubirParaCabecalho()
                slot == 1 && temHero -> aoSubirParaAssistir()
                else -> focarSlot(slot - 1)
              }
            }
            val descerDaLinha: () -> Unit = { focarSlot(slot + 1) }
            val espacoFimCiclo = if (pos == tamanhoCiclo - 1) {
              if (compacto || retrato) 16.dp else 22.dp
            } else {
              0.dp
            }

            Box(Modifier.padding(bottom = espacoFimCiclo)) {
              when (bloco) {
                BlocoCatalogo.DeContinuar -> {
                  UmaFileiraContinuarInicio(
                    chaveLinha = chaveSlot,
                    slot = slot,
                    itens = itensContinuar,
                    mapaMarcas = mapaMarcas,
                    compacto = compacto,
                    retrato = retrato,
                    ativo = ativo && itemParaExcluir == null,
                    aoRegistrarFocador = { focador -> focadoresPorSlot[slot] = chaveSlot to focador },
                    aoSubirDaLinha = subirDaLinha,
                    aoDescerDaLinha = descerDaLinha,
                    aoAbrir = { item -> aoAbrirDaFileira(bloco.chave, item) },
                    aoSegurarOk = { item -> itemParaExcluir = item }
                  )
                }

                is BlocoCatalogo.DeFileira -> {
                  UmaFileira(
                    chaveLinha = chaveSlot,
                    slot = slot,
                    f = bloco.fileira,
                    compacto = compacto,
                    retrato = retrato,
                    ativo = ativo && itemParaExcluir == null,
                    aoRegistrarFocador = { focador -> focadoresPorSlot[slot] = chaveSlot to focador },
                    aoSubirDaLinha = subirDaLinha,
                    aoDescerDaLinha = descerDaLinha,
                    aoAbrir = { item -> aoAbrirDaFileira(bloco.chave, item) },
                    aoPrecisarDeMais = { aoCarregarMaisFileira(bloco.fileira) },
                    aoVerTodos = { aoVerTodosFileira(bloco.fileira) }
                  )
                }

                BlocoCatalogo.DeCategorias -> {
                  FileiraDeCategorias(
                    slot = slot,
                    generos = generos,
                    compacto = compacto,
                    retrato = retrato,
                    aoRegistrarFocador = { focador -> focadoresPorSlot[slot] = chaveSlot to focador },
                    aoSubirDaLinha = subirDaLinha,
                    aoDescerDaLinha = descerDaLinha,
                    aoGenero = aoGenero
                  )
                }
              }
            }
          }
        }
      }
      }
    }

    val alvo = itemParaExcluir
    if (alvo != null) {
      DialogoExcluirContinuar(
        alvo = alvo,
        compacto = compacto,
        ativo = ativo,
        aoConfirmar = {
          aoEsquecerContinuar(alvo.tipo, alvo.id)
          itemParaExcluir = null
          escopo.launch {
            delay(40)
            if (blocos.isNotEmpty()) focarSlot(deslocamentoHero)
          }
        },
        aoFechar = {
          itemParaExcluir = null
          escopo.launch {
            delay(40)
            if (blocos.isNotEmpty()) focarSlot(deslocamentoHero)
          }
        }
      )
    }
  }
}

private fun formatarTempoRestante(m: Marca): String? {
  if (m.duracao <= 0L) return null
  val restanteMin = ((m.duracao - m.posicao).coerceAtLeast(0L) / 60_000L).toInt()
  return when {
    restanteMin >= 60 -> {
      val h = restanteMin / 60
      val min = restanteMin % 60
      if (min > 0) "${h}h ${min}min restante(s)" else "${h}h restante(s)"
    }
    restanteMin > 0 -> "${restanteMin}min restante(s)"
    else -> "Quase terminando"
  }
}

@Composable
private fun UmaFileiraContinuarInicio(
  chaveLinha: String,
  slot: Int,
  itens: List<Item>,
  mapaMarcas: Map<String, Marca>,
  compacto: Boolean,
  retrato: Boolean,
  ativo: Boolean,
  aoRegistrarFocador: (() -> Boolean) -> Unit,
  aoSubirDaLinha: () -> Unit,
  aoDescerDaLinha: () -> Unit,
  aoAbrir: (Item) -> Unit,
  aoSegurarOk: (Item) -> Unit
) {
  val focoLinha = remember(chaveLinha) { FocusRequester() }

  LaunchedEffect(slot, chaveLinha, itens.size) {
    aoRegistrarFocador {
      runCatching { focoLinha.requestFocus(); true }.getOrDefault(false)
    }
  }

  val ehTv = rememberEhTv()
  Column(Modifier.padding(top = if (ehTv && !retrato) (if (compacto) 2.dp else 6.dp) else if (compacto) 8.dp else 12.dp)) {
    CabecalhoFileira(
      titulo = "Continuar assistindo",
      compacto = compacto
    )
    CarrosselFocoFixo(
      chaveLinha = chaveLinha,
      itens = itens,
      compacto = compacto,
      retrato = retrato,
      focoLinha = focoLinha,
      ativo = ativo,
      aoSubirDaLinha = aoSubirDaLinha,
      aoDescerDaLinha = aoDescerDaLinha,
      aoAbrir = aoAbrir,
      etiquetaEpisodioDe = { item ->
        val m = mapaMarcas["${item.tipo.chave}:${item.id}"]
        if (m != null && m.tipo.ehSerie) "T${m.temporada} E${m.episodio} • Episódio ${m.episodio}" else null
      },
      progressoDe = { item ->
        mapaMarcas["${item.tipo.chave}:${item.id}"]?.fracao
      },
      tempoRestanteDe = { item ->
        mapaMarcas["${item.tipo.chave}:${item.id}"]?.let(::formatarTempoRestante)
      },
      aoSegurarOk = aoSegurarOk
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Destaque(
  item: Item,
  logoUrl: String?,
  rotulo: String,
  altura: Dp,
  compacto: Boolean,
  retrato: Boolean,
  topoExtra: Dp = 0.dp,
  expandido: Boolean,
  focoAssistir: FocusRequester,
  aoExpandir: () -> Unit,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoAssistir: () -> Unit,
  aoInfo: () -> Unit
) {
  val ehTv = rememberEhTv()
  val formaHero = RoundedCornerShape(14.dp)
  val fonteToque = remember { MutableInteractionSource() }
  var classificacao by remember(item.tipo, item.id) { mutableStateOf<ClassificacaoIndicativa?>(null) }
  val bloquearBringIntoViewHero = remember(ehTv, retrato) {
    object : BringIntoViewResponder {
      override fun calculateRectForParent(localRect: Rect): Rect = localRect
      override suspend fun bringChildIntoView(localRect: () -> Rect?) {
        // Impede que focar Assistir / Mais informacoes empurre o banner para baixo do cabecalho na TV Box.
      }
    }
  }

  LaunchedEffect(item.tipo, item.id) {
    classificacao = runCatching { Tmdb.classificacao(item.tipo, item.id) }.getOrNull()
  }

  Box(
    Modifier
      .fillMaxWidth()
      .then(if (ehTv && !retrato) Modifier.bringIntoViewResponder(bloquearBringIntoViewHero) else Modifier)
      .padding(top = topoExtra)
      .height(altura)
      .padding(
        start = if (compacto) 12.dp else 22.dp,
        end = if (compacto) 12.dp else 22.dp,
        top = if (compacto) 2.dp else 4.dp,
        bottom = if (compacto) 4.dp else 6.dp
      )
      .clip(formaHero)
      .border(
        width = if (expandido) 1.5.dp else 1.dp,
        color = if (expandido) Color(0x88FFFFFF) else Color(0x22FFFFFF),
        shape = formaHero
      )
      .clickable(interactionSource = fonteToque, indication = null) {
        if (!expandido) aoExpandir() else aoInfo()
      }
  ) {
    val ctx = LocalContext.current
    val fundoUrl = item.fundo ?: item.cartaz
    val pedidoHero = remember(fundoUrl) {
      fundoUrl?.let {
        ImageRequest.Builder(ctx)
          .data(it)
          .size(960, 540)
          .precision(Precision.INEXACT)
          .build()
      }
    }
    Box(Modifier.fillMaxSize()) {
      AsyncImage(
        model = pedidoHero,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              listOf(Color(0xEB090A0F), Color(0x9E090A0F), Color(0x14090A0F))
            )
          )
      )
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                Color(0x1A090A0F),
                if (retrato) Color(0x55090A0F) else Color.Transparent,
                Color(if (retrato) 0xF5090A0F else 0xEC090A0F)
              )
            )
          )
      )
    }

    if (!retrato) {
      Row(
        Modifier
          .align(Alignment.BottomEnd)
          .padding(
            end = if (compacto) 16.dp else 26.dp,
            bottom = if (compacto) 16.dp else 24.dp
          ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB8090A0F))
            .border(0.75.dp, Color(0x30FFFFFF), RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
          Text(
            text = rotulo,
            color = Color.White,
            fontSize = if (compacto) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
        }
        if (item.nota != null) {
          Box(
            Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xB8090A0F))
              .border(0.75.dp, Color(0x30FFFFFF), RoundedCornerShape(6.dp))
              .padding(horizontal = 9.dp, vertical = 4.dp)
          ) {
            Text(
              text = "★ ${item.nota} no TMDB",
              color = Cor.warn,
              fontSize = if (compacto) 9.5.sp else 10.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          }
        }
      }
    }

    Column(
      Modifier
        .align(Alignment.BottomStart)
        .padding(
          horizontal = if (retrato) 16.dp else if (compacto) 18.dp else 28.dp,
          vertical = if (compacto || retrato) 14.dp else 22.dp
        )
    ) {
      LogoDoTitulo(
        titulo = item.titulo,
        logoUrl = logoUrl,
        alturaMaxima = if (retrato) 70.dp else if (compacto) 74.dp else 104.dp,
        larguraMaxima = if (retrato) 250.dp else if (compacto) 260.dp else 380.dp,
        tamanhoFonteFallback = if (compacto || retrato) 24.sp else 34.sp,
        maxLinhasFallback = 2
      )

      Vao(6)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        val tipoLabel = when (item.tipo) {
          Tipo.FILME -> "Filme"
          Tipo.SERIE -> "Série"
          Tipo.ANIME -> "Anime"
        }
        val meta = buildList {
          add(tipoLabel)
          item.categoria?.takeIf { it.isNotBlank() }?.let { add(it) }
          item.ano?.let { add("$it") }
        }.joinToString(" • ")

        Text(
          meta,
          color = Color(0xFFE5E7EB),
          fontSize = if (compacto) 11.sp else 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
        if (classificacao != null) {
          SeloClassificacao(selo = classificacao!!.selo, compacto = compacto)
        }
        if (item.nota != null && retrato) {
          Text(
            "★ ${item.nota}",
            color = Cor.warn,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      AnimatedVisibility(
        visible = expandido,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(100))
      ) {
        Column {
          if (item.sinopse.isNotEmpty()) {
            Vao(if (compacto) 5 else 8)
            Text(
              item.sinopse,
              color = Color(0xFFD1D5DB),
              fontSize = if (compacto) 11.5.sp else 13.sp,
              lineHeight = if (compacto) 15.sp else 18.sp,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.fillMaxWidth(
                when {
                  retrato -> 0.96f
                  compacto -> 0.72f
                  else -> 0.54f
                }
              )
            )
          }

          Vao(if (compacto) 8 else 12)
          Row(
            Modifier
              .then(if (retrato) Modifier.fillMaxWidth() else Modifier)
              .onPreviewKeyEvent { evento ->
                if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (evento.key) {
                  Key.DirectionUp -> {
                    aoSubir(); true
                  }
                  Key.DirectionDown -> {
                    aoDescer(); true
                  }
                  else -> false
                }
              },
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Botao(
              "▶ Assistir",
              modifier = Modifier
                .testTag("hero_watch_button")
                .focusRequester(focoAssistir)
                .let { if (retrato) it.weight(1f) else it },
              jeito = Jeito.PRIMARIO,
              pequeno = compacto || retrato,
              pilula = true
            ) { aoAssistir() }
            Botao(
              "Mais informações",
              modifier = Modifier
                .testTag("hero_info_button")
                .let { if (retrato) it.weight(1.25f) else it },
              pequeno = compacto || retrato,
              pilula = true
            ) { aoInfo() }
          }
        }
      }
    }
  }
}

@Composable
private fun CabecalhoFileira(
  titulo: String,
  compacto: Boolean,
  dica: String? = null,
  aoVerTodos: (() -> Unit)? = null
) {
  val ehTv = rememberEhTv()
  val padH = when {
    ehTv -> if (compacto) 18.dp else 28.dp
    compacto -> 14.dp
    else -> 24.dp
  }
  Row(
    Modifier
      .fillMaxWidth()
      .padding(
        start = padH,
        end = padH,
        bottom = if (ehTv) (if (compacto) 4.dp else 6.dp) else (if (compacto) 4.dp else 6.dp)
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      titulo,
      color = Cor.text,
      fontSize = if (ehTv) (if (compacto) 16.sp else 19.sp) else (if (compacto) 15.sp else 18.sp),
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    if (!dica.isNullOrBlank()) {
      Text(
        dica,
        color = Cor.muted,
        fontSize = if (compacto) 10.5.sp else 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1
      )
    }
    if (aoVerTodos != null && !ehTv) {
      BotaoVerTodos(compacto = compacto, aoTocar = aoVerTodos)
    }
  }
}

@Composable
private fun BotaoVerTodos(compacto: Boolean, aoTocar: () -> Unit) {
  val fonte = remember { MutableInteractionSource() }
  val hovered by fonte.collectIsHoveredAsState()
  Box(
    Modifier
      .focusProperties { canFocus = false }
      .clip(RoundedCornerShape(8.dp))
      .background(if (hovered) Color(0x33FFFFFF) else Color(0xFF171A23))
      .border(1.dp, if (hovered) Color.White else Cor.lineSoft, RoundedCornerShape(8.dp))
      .hoverable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 10.dp else 12.dp,
        vertical = if (compacto) 5.dp else 6.dp
      )
  ) {
    Text(
      "Ver todos ›",
      color = if (hovered) Color.White else Cor.muted,
      fontSize = if (compacto) 11.5.sp else 12.5.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun UmaFileira(
  chaveLinha: String,
  slot: Int,
  f: Fileira,
  compacto: Boolean,
  retrato: Boolean,
  ativo: Boolean,
  aoRegistrarFocador: (() -> Boolean) -> Unit,
  aoSubirDaLinha: () -> Unit,
  aoDescerDaLinha: () -> Unit,
  aoAbrir: (Item) -> Unit,
  aoPrecisarDeMais: () -> Unit,
  aoVerTodos: () -> Unit
) {
  val focoLinha = remember(chaveLinha) { FocusRequester() }

  LaunchedEffect(slot, chaveLinha) {
    aoRegistrarFocador {
      runCatching { focoLinha.requestFocus(); true }.getOrDefault(false)
    }
  }

  val ehTv = rememberEhTv()
  Column(Modifier.padding(top = if (ehTv && !retrato) (if (compacto) 2.dp else 6.dp) else if (compacto) 8.dp else 14.dp)) {
    CabecalhoFileira(f.nome, compacto, aoVerTodos = aoVerTodos)
    CarrosselFocoFixo(
      chaveLinha = chaveLinha,
      itens = f.itens,
      compacto = compacto,
      retrato = retrato,
      ehTop10 = f.ehTop10,
      focoLinha = focoLinha,
      ativo = ativo,
      aoSubirDaLinha = aoSubirDaLinha,
      aoDescerDaLinha = aoDescerDaLinha,
      aoAbrir = aoAbrir,
      aoPrecisarDeMais = aoPrecisarDeMais
    )
  }
}

/**
 * Fileira de Categorias com cursor CENTRALIZADO no meio da tela.
 */
@Composable
private fun FileiraDeCategorias(
  slot: Int,
  generos: List<Genero>,
  compacto: Boolean,
  retrato: Boolean,
  aoRegistrarFocador: (() -> Boolean) -> Unit,
  aoSubirDaLinha: () -> Unit,
  aoDescerDaLinha: () -> Unit,
  aoGenero: (Genero) -> Unit
) {
  val escopo = rememberCoroutineScope()
  val densidade = LocalDensity.current
  val estadoCat = rememberLazyListState()
  val focos = remember(generos) { List(generos.size) { FocusRequester() } }
  var indiceAtivo by remember(generos) { mutableIntStateOf(0) }

  val padH = if (compacto) 14.dp else 24.dp
  val larguraCardCat = if (retrato) 134.dp else if (compacto) 142.dp else 192.dp
  val larguraCardPx = with(densidade) { larguraCardCat.roundToPx() }

  suspend fun centralizarCategoria(idx: Int) {
    val viewportW = estadoCat.layoutInfo.viewportSize.width
    val itemW = estadoCat.layoutInfo.visibleItemsInfo
      .firstOrNull { it.index == idx }?.size ?: larguraCardPx
    val offsetCentro = if (viewportW > itemW) -((viewportW - itemW) / 2) else 0
    estadoCat.animateScrollToItem(idx, scrollOffset = offsetCentro)
  }

  fun moverParaCategoria(destino: Int) {
    if (generos.isEmpty()) return
    val idx = destino.coerceIn(0, generos.lastIndex)
    indiceAtivo = idx
    escopo.launch {
      centralizarCategoria(idx)
      var focou = false
      repeat(4) {
        if (!focou) {
          focou = runCatching { focos[idx].requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(24)
        }
      }
    }
  }

  LaunchedEffect(slot, generos) {
    aoRegistrarFocador {
      if (generos.isEmpty()) {
        false
      } else {
        val alvo = indiceAtivo.coerceIn(0, generos.lastIndex)
        val ok = runCatching { focos[alvo].requestFocus(); true }.getOrDefault(false)
        if (!ok) {
          moverParaCategoria(alvo)
          true
        } else {
          escopo.launch { centralizarCategoria(alvo) }
          true
        }
      }
    }
  }

  val ehTv = rememberEhTv()
  Column(Modifier.padding(top = if (ehTv && !retrato) (if (compacto) 6.dp else 8.dp) else if (compacto) 12.dp else 18.dp)) {
    CabecalhoFileira("Categorias", compacto)
    LazyRow(
      state = estadoCat,
      contentPadding = PaddingValues(horizontal = padH),
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp),
      modifier = Modifier.onPreviewKeyEvent { evento ->
        if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (evento.key) {
          Key.DirectionUp -> {
            aoSubirDaLinha(); true
          }
          Key.DirectionDown -> {
            aoDescerDaLinha(); true
          }
          Key.DirectionRight -> {
            if (indiceAtivo + 1 < generos.size) {
              moverParaCategoria(indiceAtivo + 1)
            }
            true
          }
          Key.DirectionLeft -> {
            if (indiceAtivo > 0) {
              moverParaCategoria(indiceAtivo - 1)
            }
            true
          }
          else -> false
        }
      }
    ) {
      itemsIndexed(generos) { idx, g ->
        CartaoCategoria(
          nome = g.nome,
          largura = larguraCardCat,
          compacto = compacto,
          modifier = Modifier.focusRequester(focos[idx]),
          aoMudarFoco = { focado ->
            if (focado) {
              indiceAtivo = idx
              escopo.launch { centralizarCategoria(idx) }
            }
          }
        ) {
          aoGenero(g)
        }
      }
    }
  }
}

@Composable
private fun CartaoCategoria(
  nome: String,
  largura: Dp,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoMudarFoco: (Boolean) -> Unit = {},
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(12.dp)

  LaunchedEffect(focado) {
    aoMudarFoco(focado)
  }

  val ehTv = rememberEhTv()
  Box(
    modifier
      .padding(vertical = 4.dp)
      .graphicsLayer {
        if (destaque) {
          scaleX = 1.04f
          scaleY = 1.04f
        }
      }
      .width(largura)
      .height(if (ehTv) (if (compacto) 46.dp else 52.dp) else (if (compacto) 58.dp else 72.dp))
      .clip(forma)
      .background(
        if (destaque) {
          Brush.linearGradient(listOf(Color.White, Color(0xFFE5E7EB)))
        } else {
          Brush.linearGradient(listOf(Color(0xFF1D202B), Color(0xFF14161E)))
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Color(0x28FFFFFF),
        shape = forma
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      nome.uppercase(),
      color = if (destaque) Color(0xFF090A0F) else Color.White,
      fontSize = if (compacto) 12.5.sp else 14.5.sp,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 0.9.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/** A grade de uma categoria ou "Ver todos". */
@Composable
private fun Grade(
  itens: List<Item>,
  titulo: String,
  subtitulo: String? = null,
  larguraCard: Int,
  compacto: Boolean,
  carregando: Boolean,
  estado: LazyGridState,
  focoPrimeiroCard: FocusRequester,
  ultimoIndiceSelecionado: Int,
  focoItemSelecionado: FocusRequester,
  aoVoltar: () -> Unit,
  aoAbrir: (Int, Item) -> Unit,
  aoCarregarMais: () -> Unit
) {
  LaunchedEffect(estado, itens.size) {
    snapshotFlow { estado.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
      .collect { ultimo ->
        if (itens.isNotEmpty() && ultimo >= itens.size - 4) aoCarregarMais()
      }
  }

  Column(Modifier.fillMaxSize()) {
    Row(
      Modifier
        .fillMaxWidth()
        .padding(
          horizontal = if (compacto) 14.dp else 24.dp,
          vertical = if (compacto) 8.dp else 12.dp
        ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Botao("← Voltar", jeito = Jeito.FANTASMA, pequeno = true) { aoVoltar() }
      Text(
        titulo,
        color = Cor.text,
        fontSize = if (compacto) 16.sp else 19.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      if (!subtitulo.isNullOrBlank()) {
        Box(
          Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF14243D))
            .border(1.dp, Cor.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
          Text(
            subtitulo,
            color = Cor.accent,
            fontSize = if (compacto) 10.5.sp else 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
          )
        }
      }
    }

    if (itens.isEmpty() && carregando) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Rodinha() }
      return@Column
    }

    if (itens.isEmpty()) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text("Nada encontrado", color = Cor.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Vao(6)
          Text("Tente outra categoria.", color = Cor.muted, fontSize = 13.sp)
        }
      }
      return@Column
    }

    val ehTvGrade = rememberEhTv()
    LazyVerticalGrid(
      columns = GridCells.Adaptive(larguraCard.dp),
      state = estado,
      contentPadding = PaddingValues(
        start = if (compacto) 14.dp else 24.dp,
        top = 10.dp,
        end = if (compacto) 14.dp else 24.dp,
        bottom = if (!ehTvGrade) 104.dp else 10.dp
      ),
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp),
      verticalArrangement = Arrangement.spacedBy(if (compacto) 14.dp else 18.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      itensIndexadosDaGrade(itens) { idx, item ->
        val modFoco = when {
          idx == ultimoIndiceSelecionado && idx == 0 -> {
            Modifier.focusRequester(focoItemSelecionado).focusRequester(focoPrimeiroCard)
          }
          idx == ultimoIndiceSelecionado -> Modifier.focusRequester(focoItemSelecionado)
          idx == 0 -> Modifier.focusRequester(focoPrimeiroCard)
          else -> Modifier
        }
        Cartaz(
          item = item,
          largura = larguraCard,
          modifier = modFoco
        ) { aoAbrir(idx, item) }
      }
    }
  }
}

/**
 * Minha MovFlix usando o mesmo carrossel de foco fixo em todas as fileiras:
 * 1. Continuar assistindo
 * 2. Porque voce viu [ultimo titulo]
 * 3. Minha lista
 */
@Composable
private fun MinhaMovFlix(
  continuar: List<Marca>,
  salvos: List<Item>,
  porqueViuTitulo: String?,
  porqueViuItens: List<Item>,
  carregando: Boolean,
  compacto: Boolean,
  retrato: Boolean,
  ativo: Boolean,
  estado: LazyListState,
  aoRegistrarFocoPrimeiraLinha: (() -> Unit) -> Unit,
  aoRegistrarFocarLinha: ((Int) -> Unit) -> Unit,
  aoSubirParaCabecalho: () -> Unit,
  aoAbrir: (Int, Item) -> Unit,
  aoVerTodosRecomendados: (Int) -> Unit,
  aoEsquecer: (Tipo, Int) -> Unit
) {
  val escopo = rememberCoroutineScope()
  val itensContinuar = remember(continuar) {
    continuar.map { m -> Item(m.id, m.tipo, m.titulo, null, null, m.cartaz, m.fundo, "") }
  }
  val mapaMarcas = remember(continuar) {
    continuar.associateBy { "${it.tipo.chave}:${it.id}" }
  }

  val focoContinuar = remember { FocusRequester() }
  val focoPorqueViu = remember { FocusRequester() }
  val focoSalvos = remember { FocusRequester() }

  var itemParaExcluir by remember { mutableStateOf<Item?>(null) }

  val ordemFocos = remember(itensContinuar, porqueViuTitulo, porqueViuItens, salvos) {
    buildList {
      if (itensContinuar.isNotEmpty()) add(focoContinuar)
      if (porqueViuTitulo != null && porqueViuItens.isNotEmpty()) add(focoPorqueViu)
      if (salvos.isNotEmpty()) add(focoSalvos)
    }
  }

  fun focarLinhaMinha(idx: Int) {
    if (ordemFocos.isEmpty()) return
    val seguro = idx.coerceIn(0, ordemFocos.lastIndex)
    val alvo = ordemFocos[seguro]
    var ok = runCatching { alvo.requestFocus(); true }.getOrDefault(false)
    escopo.launch {
      val visivel = estado.layoutInfo.visibleItemsInfo.firstOrNull { it.index == seguro }
      val fora = visivel == null ||
        visivel.offset < 0 ||
        (visivel.offset + visivel.size) > estado.layoutInfo.viewportEndOffset
      if (fora) {
        if (!ok) estado.scrollToItem(seguro) else estado.animateScrollToItem(seguro)
      }
      if (!ok) {
        repeat(8) {
          if (!ok) {
            ok = runCatching { alvo.requestFocus(); true }.getOrDefault(false)
            if (!ok) delay(16)
          }
        }
      }
      delay(175)
      val aposExpansao = estado.layoutInfo.visibleItemsInfo.firstOrNull { it.index == seguro }
      val cortado = aposExpansao == null ||
        aposExpansao.offset < 0 ||
        (aposExpansao.offset + aposExpansao.size) > estado.layoutInfo.viewportEndOffset
      if (cortado) {
        estado.animateScrollToItem(seguro)
      }
    }
  }

  LaunchedEffect(ordemFocos) {
    aoRegistrarFocoPrimeiraLinha {
      if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
    }
    aoRegistrarFocarLinha { idx ->
      if (ordemFocos.isNotEmpty()) focarLinhaMinha(idx)
    }
  }

  val ehTvMinha = rememberEhTv()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(
      state = estado,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = if (!ehTvMinha) 104.dp else 32.dp)
    ) {
      if (itensContinuar.isNotEmpty()) {
        item(key = "minha_continuar") {
          val minhaPos = ordemFocos.indexOf(focoContinuar)
          Column(Modifier.padding(top = if (compacto) 10.dp else 16.dp)) {
            CabecalhoFileira(
              titulo = "Continuar assistindo",
              compacto = compacto
            )
            CarrosselFocoFixo(
              chaveLinha = "minha_continuar",
              itens = itensContinuar,
              compacto = compacto,
              retrato = retrato,
              focoLinha = focoContinuar,
              ativo = ativo && itemParaExcluir == null,
              aoSubirDaLinha = {
                if (minhaPos <= 0) aoSubirParaCabecalho() else focarLinhaMinha(minhaPos - 1)
              },
              aoDescerDaLinha = {
                if (minhaPos + 1 < ordemFocos.size) {
                  focarLinhaMinha(minhaPos + 1)
                } else if (ordemFocos.isNotEmpty()) {
                  focarLinhaMinha(0)
                }
              },
              aoAbrir = { item -> aoAbrir(minhaPos.coerceAtLeast(0), item) },
              etiquetaEpisodioDe = { item ->
                val m = mapaMarcas["${item.tipo.chave}:${item.id}"]
                if (m != null && m.tipo.ehSerie) "T${m.temporada} E${m.episodio} • Episódio ${m.episodio}" else null
              },
              progressoDe = { item ->
                mapaMarcas["${item.tipo.chave}:${item.id}"]?.fracao
              },
              tempoRestanteDe = { item ->
                mapaMarcas["${item.tipo.chave}:${item.id}"]?.let(::formatarTempoRestante)
              },
              aoSegurarOk = { item -> itemParaExcluir = item }
            )
          }
        }
      }

      if (porqueViuTitulo != null && porqueViuItens.isNotEmpty()) {
        item(key = "minha_porque_viu") {
          val minhaPos = ordemFocos.indexOf(focoPorqueViu)
          Column(Modifier.padding(top = if (compacto) 12.dp else 18.dp)) {
            CabecalhoFileira(
              titulo = "Porque você viu $porqueViuTitulo",
              compacto = compacto,
              aoVerTodos = { aoVerTodosRecomendados(minhaPos.coerceAtLeast(0)) }
            )
            CarrosselFocoFixo(
              chaveLinha = "minha_porque_viu_${porqueViuTitulo}",
              itens = porqueViuItens,
              compacto = compacto,
              retrato = retrato,
              focoLinha = focoPorqueViu,
              ativo = ativo && itemParaExcluir == null,
              aoSubirDaLinha = {
                if (minhaPos <= 0) aoSubirParaCabecalho() else focarLinhaMinha(minhaPos - 1)
              },
              aoDescerDaLinha = {
                if (minhaPos + 1 < ordemFocos.size) {
                  focarLinhaMinha(minhaPos + 1)
                } else if (ordemFocos.isNotEmpty()) {
                  focarLinhaMinha(0)
                }
              },
              aoAbrir = { item -> aoAbrir(minhaPos.coerceAtLeast(0), item) }
            )
          }
        }
      }

      if (salvos.isNotEmpty()) {
        item(key = "minha_lista") {
          val minhaPos = ordemFocos.indexOf(focoSalvos)
          Column(Modifier.padding(top = if (compacto) 12.dp else 18.dp)) {
            CabecalhoFileira("Minha lista", compacto)
            CarrosselFocoFixo(
              chaveLinha = "minha_lista",
              itens = salvos,
              compacto = compacto,
              retrato = retrato,
              focoLinha = focoSalvos,
              ativo = ativo && itemParaExcluir == null,
              aoSubirDaLinha = {
                if (minhaPos <= 0) aoSubirParaCabecalho() else focarLinhaMinha(minhaPos - 1)
              },
              aoDescerDaLinha = {
                if (minhaPos + 1 < ordemFocos.size) {
                  focarLinhaMinha(minhaPos + 1)
                } else if (ordemFocos.isNotEmpty()) {
                  focarLinhaMinha(0)
                }
              },
              aoAbrir = { item -> aoAbrir(minhaPos.coerceAtLeast(0), item) }
            )
          }
        }
      }

      if (carregando && continuar.isEmpty() && salvos.isEmpty()) {
        item(key = "minha_carregando") {
          Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
            Rodinha()
          }
        }
      } else if (continuar.isEmpty() && salvos.isEmpty()) {
        item(key = "minha_vazia") {
          Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                "A sua MovFlix está vazia",
                color = Cor.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
              )
              Vao(6)
              Text(
                "O que você começar a assistir ou salvar aparece aqui.",
                color = Cor.muted,
                fontSize = 13.sp
              )
            }
          }
        }
      }
    }

    val alvo = itemParaExcluir
    if (alvo != null) {
      DialogoExcluirContinuar(
        alvo = alvo,
        compacto = compacto,
        ativo = ativo,
        aoConfirmar = {
          aoEsquecer(alvo.tipo, alvo.id)
          itemParaExcluir = null
          escopo.launch {
            delay(40)
            if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
          }
        },
        aoFechar = {
          itemParaExcluir = null
          escopo.launch {
            delay(40)
            if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
          }
        }
      )
    }
  }
}

@Composable
private fun DialogoExcluirContinuar(
  alvo: Item,
  compacto: Boolean,
  ativo: Boolean,
  aoConfirmar: () -> Unit,
  aoFechar: () -> Unit
) {
  val focoBotaoExcluir = remember { FocusRequester() }
  val focoBotaoCancelar = remember { FocusRequester() }

  LaunchedEffect(alvo) {
    var focou = false
    repeat(6) {
      if (!focou) {
        delay(24)
        focou = runCatching { focoBotaoExcluir.requestFocus(); true }.getOrDefault(false)
      }
    }
  }

  BackHandler(enabled = ativo) {
    aoFechar()
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xCC060A14))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { aoFechar() },
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .widthIn(min = 280.dp, max = if (compacto) 340.dp else 400.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(Cor.panel)
        .border(1.dp, Cor.lineSoft, RoundedCornerShape(14.dp))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null
        ) {}
        .padding(if (compacto) 16.dp else 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (alvo.cartaz != null || alvo.fundo != null) {
          AsyncImage(
            model = alvo.cartaz ?: alvo.fundo,
            contentDescription = alvo.titulo,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .width(if (compacto) 44.dp else 54.dp)
              .height(if (compacto) 64.dp else 78.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(Cor.bgSoft)
          )
        }
        Column(Modifier.weight(1f)) {
          Text(
            alvo.titulo,
            color = Cor.text,
            fontSize = if (compacto) 15.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Vao(4)
          Text(
            "Excluir de Continuar assistindo?",
            color = Cor.muted,
            fontSize = if (compacto) 12.sp else 13.sp
          )
        }
      }

      Vao(if (compacto) 14 else 18)

      BotaoModalExcluir(
        texto = "Excluir de Continuar assistindo",
        icone = Icons.Rounded.DeleteOutline,
        perigo = true,
        compacto = compacto,
        modifier = Modifier
          .testTag("confirm_remove_continue_button")
          .focusRequester(focoBotaoExcluir)
          .onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
              runCatching { focoBotaoCancelar.requestFocus() }
              true
            } else {
              false
            }
          }
      ) { aoConfirmar() }

      Vao(8)

      BotaoModalExcluir(
        texto = "Cancelar",
        icone = Icons.Rounded.Close,
        perigo = false,
        compacto = compacto,
        modifier = Modifier
          .testTag("cancel_remove_continue_button")
          .focusRequester(focoBotaoCancelar)
          .onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
              runCatching { focoBotaoExcluir.requestFocus() }
              true
            } else {
              false
            }
          }
      ) { aoFechar() }
    }
  }
}

@Composable
private fun BotaoModalExcluir(
  texto: String,
  icone: androidx.compose.ui.graphics.vector.ImageVector,
  perigo: Boolean,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(999.dp)

  val fundo = when {
    perigo && destaque -> Cor.danger
    perigo -> Color(0xFF451A22)
    destaque -> Color.White
    else -> Color(0xFF1A253B)
  }
  val corTexto = when {
    perigo -> Color.White
    destaque -> Color(0xFF06101F)
    else -> Cor.text
  }
  val borda = when {
    destaque -> Color.White
    perigo -> Cor.danger.copy(alpha = 0.7f)
    else -> Cor.lineSoft
  }

  Row(
    modifier
      .fillMaxWidth()
      .clip(forma)
      .background(fundo)
      .border(width = if (destaque) 2.dp else 1.dp, color = borda, shape = forma)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 14.dp else 18.dp,
        vertical = if (compacto) 9.dp else 11.dp
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center
  ) {
    Icon(
      imageVector = icone,
      contentDescription = null,
      tint = corTexto,
      modifier = Modifier.size(if (compacto) 17.dp else 19.dp)
    )
    Spacer(Modifier.width(8.dp))
    Text(
      texto,
      color = corTexto,
      fontSize = if (compacto) 13.sp else 14.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
