package com.filmemeu.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Offset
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
import android.content.Context
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.Fileira
import com.filmemeu.app.data.Genero
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Marca
import com.filmemeu.app.data.OrigemFileira
import com.filmemeu.app.data.Progresso
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Quantas fileiras de genero a casa monta, equilibrando variedade e fluidez na TV Box. */
private const val QUANTAS_FILEIRAS = 5

/** Cores especiais para categorias em destaque. */
private val COR_CATEGORIA_LANCAMENTOS = Pair(Color(0xFF0EA5E9), Color(0xFF0369A1))
private val COR_CATEGORIA_DORAMAS = Pair(Color(0xFFBE185D), Color(0xFF831843))
private val COR_CATEGORIA_RELIGIOSOS = Pair(Color(0xFFD97706), Color(0xFF92400E))

/** Subgeneros principais exibidos dentro da secao dedicada de Doramas. */
private val GENEROS_DORAMAS = listOf(
  Genero(18, "Drama"),
  Genero(35, "Comédia"),
  Genero(10759, "Ação e Aventura"),
  Genero(9648, "Mistério"),
  Genero(10765, "Ficção e Fantasia"),
  Genero(80, "Crime")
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
  itens.asSequence().mapNotNull { it.fundo }.take(limiteFundo).forEach { url ->
    loader.enqueue(
      ImageRequest.Builder(ctx)
        .data(url)
        .size(640, 360)
        .precision(Precision.INEXACT)
        .build()
    )
  }
}

/** Paleta de gradientes dos cartoes de categoria (igual ao web). */
private val CORES_CATEGORIAS = listOf(
  Pair(Color(0xFF7A2D3E), Color(0xFF4F1C2A)), // Acao (vinho)
  Pair(Color(0xFF244D85), Color(0xFF173259)), // Aventura (azul real)
  Pair(Color(0xFF156E5B), Color(0xFF0E493D)), // Animacao (esmeralda)
  Pair(Color(0xFF6B28C4), Color(0xFF471A87)), // Comedia (roxo)
  Pair(Color(0xFF8C5A23), Color(0xFF5D3A14)), // Crime (ambar)
  Pair(Color(0xFF822943), Color(0xFF54182B)), // Documentario (bordo)
  Pair(Color(0xFF1C5785), Color(0xFF113757)), // Drama (azul oceano)
  Pair(Color(0xFF2E6B47), Color(0xFF1B452D))  // Familia / outros (verde)
)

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

/**
 * A casa do MovFlix — alinhada visualmente a versao web / Smart TV:
 * - Banner de destaque sorteado a cada entrada (sem bolinhas de slide)
 * - Carrossel de foco fixo (Netflix TV) em TODAS as linhas de cartazes:
 *   foco parado na vaga fixa com escala 1.15 e fileira deslizando em 250 ms
 * - Carrossel centralizado na linha de Categorias
 * - Descer do cabecalho cai direto no primeiro card; subir da primeira fileira
 *   passa pelo botao Assistir do slide antes de voltar ao cabecalho
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaCatalogo(
  aba: Int,
  buscaAberta: Boolean,
  visivel: Boolean = true,
  sessaoCatalogo: Int = 0,
  aoMudarCarregamento: (Boolean) -> Unit = {},
  aoTrocarAba: (Int) -> Unit,
  aoAbrirBusca: () -> Unit,
  aoAbrirTitulo: (Item) -> Unit,
  aoAssistirDireto: (Item) -> Unit = aoAbrirTitulo,
  aoTrocarPerfil: () -> Unit,
  aoSair: () -> Unit
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val escopo = rememberCoroutineScope()
  val perfilId = Conta.perfil?.id
  val infantil = Conta.perfil?.infantil == true

  var busca by remember { mutableStateOf("") }
  var generoEscolhido by remember { mutableStateOf<Genero?>(null) }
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

  LaunchedEffect(carregando, fileiras.isEmpty(), aba, recado) {
    val carregandoInicial = carregando || (fileiras.isEmpty() && aba != ABA_MINHA && recado == null)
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

  val estadoFileiras = rememberLazyListState()
  val estadoMinha = rememberLazyListState()
  val estadoGrade = rememberLazyGridState()

  var focarCabecalho by remember { mutableStateOf<(() -> Unit)?>(null) }
  val focoAssistirDestaque = remember { FocusRequester() }
  val focoPrimeiroCardGrade = remember { FocusRequester() }
  val focoItemGradeSelecionado = remember { FocusRequester() }

  var focarPrimeiraFileira by remember { mutableStateOf<(() -> Unit)?>(null) }
  var focarPrimeiraLinhaMinha by remember { mutableStateOf<(() -> Unit)?>(null) }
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
  val inicio = aba == 0
  val naDorama = aba == ABA_DORAMAS
  val naMinha = aba == ABA_MINHA
  val naGrade = !buscaAberta && (generoEscolhido != null || verTodosTitulo != null)
  val chaveAba = "${aba}_${infantil}"

  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  var jaFocouEntrada by remember(sessaoCatalogo) { mutableStateOf(false) }
  var destaqueExpandido by remember(sessaoCatalogo) { mutableStateOf(!ehTv) }

  // Na TV Box, foca a aba Inicio do cabecalho e mantem o Hero limpo ate descer pelo D-pad.
  LaunchedEffect(buscaAberta, naMinha, naGrade, visivel, ehTv) {
    if (ehTv && inputMode.inputMode != InputMode.Touch && visivel && !jaFocouEntrada && ultimoOrigemFoco == null && !buscaAberta && !naMinha && !naGrade) {
      jaFocouEntrada = true
      destaqueExpandido = false
      estadoFileiras.scrollToItem(0)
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
    verTodosTitulo = null
    verTodosLista = emptyList()
    ultimoIndiceGrade = -1
    ultimoOrigemFoco = origemVolta
    origemAntesDaGrade = null
    restaurandoRetorno = true
    escopo.launch {
      delay(30)
      when {
        origemVolta == OrigemRetornoFoco.MINHA -> focarLinhaMinhaPorIndice?.invoke(linhaMinhaVolta)
        blocoVolta != null -> focarBlocoPorChave?.invoke(blocoVolta)
      }
      delay(140)
      restaurandoRetorno = false
    }
  }

  BackHandler(enabled = visivel && !buscaAberta && naGrade) {
    fecharGrade()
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
            estadoFileiras.scrollToItem(0)
            var focou = false
            repeat(8) {
              if (!focou) {
                focou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
                if (!focou) delay(28)
              }
            }
          }
          OrigemRetornoFoco.FILEIRA -> {
            destaqueExpandido = !ehTv
            val chave = ultimoBlocoKey
            if (chave != null) {
              focarBlocoPorChave?.invoke(chave)
            }
          }
          else -> Unit
        }
      }
    }
    delay(150)
    restaurandoRetorno = false
  }

  var buscaEstavaAberta by remember { mutableStateOf(false) }
  LaunchedEffect(buscaAberta) {
    if (buscaEstavaAberta && !buscaAberta && visivel) {
      delay(30)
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
    escopo.launch {
      when {
        naGrade -> estadoGrade.animateScrollToItem(0)
        naMinha -> estadoMinha.animateScrollToItem(0)
        !buscaAberta -> estadoFileiras.animateScrollToItem(0)
      }
      focarCabecalho?.invoke()
    }
  }

  fun entrarNoDestaque(viaDpad: Boolean = true) {
    destaqueExpandido = true
    escopo.launch {
      estadoFileiras.animateScrollToItem(0)
      if (!viaDpad || inputMode.inputMode == InputMode.Touch) return@launch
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
    if (naMinha) return@LaunchedEffect

    val emCache = CacheCatalogo.ler(chaveAba, sessaoCatalogo)
    if (emCache != null && emCache.fileiras.isNotEmpty()) {
      recado = null
      carregando = false
      carregandoFileiras.clear()
      generos = emCache.generos
      fileiras = emCache.fileiras
      destaques = emCache.destaques
      precarregarImagens(ctx, emCache.fileiras.first().itens, limiteCartaz = 8, limiteFundo = 2)
      return@LaunchedEffect
    }

    recado = null
    carregando = true
    carregandoFileiras.clear()
    fileiras = emptyList()
    destaques = emptyList()

    // Na entrada inicial usa a pagina 1 (ja aquecida no cache pelo preaquecer); nas proximas entradas varia 1..2.
    suspend fun paginaVariada(carregar: suspend (Int) -> List<Item>): Pair<List<Item>, Int> {
      val pag = if (sessaoCatalogo == 0) 1 else (1..2).random()
      val itens = carregar(pag)
      if (itens.size >= 6) return itens.shuffled() to pag
      val p1 = if (pag == 1) itens else carregar(1)
      return p1.shuffled() to 1
    }

    try {
      if (naDorama) {
        val generosDoramaVariados = GENEROS_DORAMAS.shuffled()
        generos = generosDoramaVariados
        coroutineScope {
          val vemRecentes = async { Tmdb.doramas(1, infantil, recentes = true) }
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

          vemSubgeneros.forEachIndexed { i, vem ->
            val (itens, pagGen) = vem.await()
            if (itens.isNotEmpty()) {
              montadas.add(
                Fileira(
                  nome = generosDoramaVariados[i].nome,
                  itens = itens,
                  tipo = Tipo.SERIE,
                  generoId = generosDoramaVariados[i].id,
                  origem = OrigemFileira.DORAMAS_GENERO,
                  paginaAtual = pagGen
                )
              )
            }
          }
          fileiras = montadas.toList()
        }
      } else {
        coroutineScope {
          // Fase 1 (topo imediato): generos + lancamentos (+ series no Inicio) para liberar a tela sem gargalo na TV Box.
          val vemGeneros = async { Tmdb.generos(tipoDaAba) }
          val vemNovidades = async { Tmdb.lancamentos(tipoDaAba, 1, infantil) }
          val vemSeries = async {
            if (inicio) Tmdb.lancamentos(Tipo.SERIE, 1, infantil) else emptyList()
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

          // Fase 2 (em segundo plano apos o topo desenhar): especiais + 5 generos embaralhados.
          val vemDoramas = async {
            if (inicio || aba == 2) paginaVariada { p -> Tmdb.doramas(p, infantil) } else emptyList<Item>() to 1
          }
          val vemReligiosos = async {
            if (inicio || aba == 1) paginaVariada { p -> Tmdb.religiosos(p, infantil) } else emptyList<Item>() to 1
          }
          val vemConsagrados = async { paginaVariada { p -> Tmdb.consagrados(tipoDaAba, p, infantil) } }
          val planos = listaGeneros.shuffled().take(QUANTAS_FILEIRAS)
          val vemListas = planos.map { g ->
            async { paginaVariada { p -> Tmdb.porGenero(tipoDaAba, g.id, p, infantil) } }
          }

          if (inicio || aba == 2) {
            val (listaDoramas, pagDoramas) = vemDoramas.await()
            if (listaDoramas.isNotEmpty()) {
              montadas.add(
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
              montadas.add(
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
            montadas.add(
              Fileira(
                nome = "Consagrados",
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

          vemListas.forEachIndexed { i, vem ->
            val (itens, pagGen) = vem.await()
            if (itens.isNotEmpty()) {
              montadas.add(
                Fileira(
                  nome = planos[i].nome,
                  itens = itens,
                  tipo = tipoDaAba,
                  generoId = planos[i].id,
                  origem = OrigemFileira.GENERO,
                  paginaAtual = pagGen
                )
              )
            }
          }
          // Publica o restante das fileiras de uma unica vez para evitar engasgos na UI.
          fileiras = montadas.toList()
        }
      }

      if (fileiras.isNotEmpty()) {
        CacheCatalogo.salvar(chaveAba, sessaoCatalogo, SnapshotAba(generos, fileiras, destaques))
      }
    } catch (_: Exception) {
      recado = "O catálogo está fora do ar por um instante. Tente de novo daqui a pouco."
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
    else -> Tmdb.porGenero(tipoDaAba, gen.id, pag, infantil)
  }

  LaunchedEffect(generoEscolhido, aba) {
    val gen = generoEscolhido ?: return@LaunchedEffect
    if (naMinha || buscaAberta) return@LaunchedEffect
    carregando = true
    pagina = 1
    grade = try {
      carregarPaginaCategoria(gen, 1).also { precarregarImagens(ctx, it, limiteCartaz = 12, limiteFundo = 0) }
    } catch (_: Exception) {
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
      retrato -> (maxHeight * 0.46f).coerceIn(290.dp, 420.dp)
      compacto -> (maxHeight * 0.68f).coerceIn(246.dp, 480.dp)
      else -> (maxHeight * 0.72f).coerceIn(246.dp, 480.dp)
    }

    Column(Modifier.fillMaxSize().background(Cor.bg)) {
      Box(
        Modifier
          .fillMaxWidth()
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
            if (!restaurandoRetorno && visivel && inputMode.inputMode != InputMode.Touch) {
              if (ehTv && !retrato) destaqueExpandido = false
              escopo.launch {
                when {
                  naGrade -> estadoGrade.animateScrollToItem(0)
                  naMinha -> estadoMinha.animateScrollToItem(0)
                  !buscaAberta -> estadoFileiras.animateScrollToItem(0)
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
            verTodosTitulo = null
            verTodosLista = emptyList()
            aoTrocarAba(novaAba)
          },
          aoTrocarPerfil = aoTrocarPerfil,
          aoSair = aoSair
        )
      }

      if (recado != null && !buscaAberta) {
        Text(
          recado!!,
          color = Cor.danger,
          fontSize = 13.sp,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
      }

      Box(Modifier.weight(1f).fillMaxWidth()) {
        val baseAtiva = visivel && !buscaAberta && !naGrade

        // Camada base (Fileiras / Minha MovFlix) permanece montada para preservar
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
          if (naMinha) {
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
              fileiras = fileiras,
              continuar = if (inicio) continuar else emptyList(),
              mostrarContinuar = inicio,
              destaques = destaques,
              rotuloDestaque = if (naDorama) "DORAMA EM DESTAQUE" else "LANÇAMENTO",
              destaqueExpandido = destaqueExpandido || !ehTv || retrato || inputMode.inputMode == InputMode.Touch,
              generos = remember(generos, naDorama) {
                if (naDorama) {
                  listOf(Genero(Tmdb.GENERO_DORAMAS, "Todos os Doramas")) + generos
                } else {
                  listOf(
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
              aoRegistrarFocoPrimeiraFileira = { focarPrimeiraFileira = it },
              aoRegistrarFocarBloco = { focarBlocoPorChave = it },
              aoExpandirDestaque = { entrarNoDestaque(viaDpad = false) },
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
                generoEscolhido = g
              },
              aoVerTodosFileira = { f ->
                origemAntesDaGrade = OrigemRetornoFoco.FILEIRA
                ultimoBlocoKey = BlocoCatalogo.DeFileira(f).chave
                ultimoIndiceGrade = -1
                if (f.generoId != null) {
                  generoEscolhido = Genero(f.generoId, f.nome)
                } else {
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
                Tmdb.GENERO_LANCAMENTOS -> "Últimos 12 meses"
                Tmdb.GENERO_DORAMAS -> "K-Dramas & Séries Asiáticas"
                Tmdb.GENERO_RELIGIOSOS -> "Fé, Bíblicos e Cristãos"
                else -> if (naDorama && generoEscolhido != null) "Doramas" else null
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
  }
}

@Composable
private fun Fileiras(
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
  aoRegistrarFocoPrimeiraFileira: (() -> Unit) -> Unit,
  aoRegistrarFocarBloco: ((String) -> Unit) -> Unit,
  aoExpandirDestaque: () -> Unit,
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
    val posCategorias = if (fileiras.size > 1) (fileiras.size / 2).coerceAtLeast(1) else fileiras.size
    fileiras.forEachIndexed { idx, f ->
      if (idx == posCategorias && generos.isNotEmpty()) {
        lista.add(BlocoCatalogo.DeCategorias)
      }
      lista.add(BlocoCatalogo.DeFileira(f))
    }
    if (fileiras.size <= 1 && generos.isNotEmpty()) {
      lista.add(BlocoCatalogo.DeCategorias)
    }
    lista
  }

  val focadoresDeBloco = remember { mutableStateMapOf<String, () -> Boolean>() }
  val temHero = destaques.isNotEmpty()
  val deslocamentoHero = if (temHero) 1 else 0

  fun focarBloco(indiceBloco: Int) {
    val bloco = blocos.getOrNull(indiceBloco) ?: return
    val indiceLista = deslocamentoHero + indiceBloco
    // Transfere o foco SINCRONAMENTE antes da rolagem sempre que o bloco ja estiver composto,
    // garantindo que a categoria abaixo ja entre com o cartao widescreen aberto (como a imagem 1).
    var jaFocou = focadoresDeBloco[bloco.chave]?.invoke() == true
    escopo.launch {
      if (indiceBloco == 0 && temHero) {
        if (estado.firstVisibleItemIndex > 1) {
          estado.scrollToItem(0)
        } else if (estado.firstVisibleItemIndex == 1 && estado.firstVisibleItemScrollOffset > 0) {
          estado.animateScrollToItem(0)
        }
      } else {
        val visivel = estado.layoutInfo.visibleItemsInfo.firstOrNull { it.index == indiceLista }
        val fora = visivel == null ||
          visivel.offset < 0 ||
          (visivel.offset + visivel.size) > estado.layoutInfo.viewportEndOffset
        if (fora) {
          if (!jaFocou) {
            estado.scrollToItem(indiceLista)
          } else {
            estado.animateScrollToItem(indiceLista)
          }
        }
      }

      if (!jaFocou) {
        repeat(8) {
          if (!jaFocou) {
            jaFocou = focadoresDeBloco[bloco.chave]?.invoke() == true
            if (!jaFocou) delay(16)
          }
        }
      }
    }
  }

  LaunchedEffect(blocos, temHero) {
    aoRegistrarFocoPrimeiraFileira {
      if (blocos.isNotEmpty()) focarBloco(0)
    }
    aoRegistrarFocarBloco { chave ->
      val idx = blocos.indexOfFirst { it.chave == chave }
      if (idx >= 0) focarBloco(idx)
    }
  }

  Box(Modifier.fillMaxSize()) {
    LazyColumn(
      state = estado,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 36.dp)
    ) {
      if (temHero) {
        item(key = "hero_destaque") {
          val seguro = qualDestaque.coerceIn(0, destaques.lastIndex)
          val atual = destaques[seguro]
          val chaveLogo = "${atual.tipo.chave}:${atual.id}"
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
            expandido = destaqueExpandido,
            focoAssistir = focoAssistirDestaque,
            aoExpandir = aoExpandirDestaque,
            aoSubir = aoSubirParaCabecalho,
            aoDescer = {
              aoColapsarDestaqueParaDescer()
              if (blocos.isNotEmpty()) focarBloco(0)
            },
            aoAssistir = { aoAssistirDestaque(atual) },
            aoInfo = { aoAbrirDoDestaque(atual) }
          )
        }
      }

      if (carregando && fileiras.isEmpty() && itensContinuar.isEmpty()) {
        item(key = "carregando") {
          Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Rodinha()
          }
        }
      }

      itemsIndexed(blocos, key = { _, b -> b.chave }) { idxBloco, bloco ->
        when (bloco) {
          BlocoCatalogo.DeContinuar -> {
            UmaFileiraContinuarInicio(
              itens = itensContinuar,
              mapaMarcas = mapaMarcas,
              compacto = compacto,
              retrato = retrato,
              ativo = ativo && itemParaExcluir == null,
              aoRegistrarFocador = { focadoresDeBloco[bloco.chave] = it },
              aoSubirDaLinha = {
                if (idxBloco == 0) {
                  aoSubirParaAssistir()
                } else {
                  focarBloco(idxBloco - 1)
                }
              },
              aoDescerDaLinha = {
                if (idxBloco + 1 < blocos.size) focarBloco(idxBloco + 1)
              },
              aoAbrir = { item -> aoAbrirDaFileira(bloco.chave, item) },
              aoSegurarOk = { item -> itemParaExcluir = item }
            )
          }

          is BlocoCatalogo.DeFileira -> {
            UmaFileira(
              f = bloco.fileira,
              compacto = compacto,
              retrato = retrato,
              ativo = ativo && itemParaExcluir == null,
              aoRegistrarFocador = { focadoresDeBloco[bloco.chave] = it },
              aoSubirDaLinha = {
                // Na subida da 1a fileira, passa pelo botao Assistir do slide antes do cabecalho.
                if (idxBloco == 0) {
                  aoSubirParaAssistir()
                } else {
                  focarBloco(idxBloco - 1)
                }
              },
              aoDescerDaLinha = {
                if (idxBloco + 1 < blocos.size) focarBloco(idxBloco + 1)
              },
              aoAbrir = { item -> aoAbrirDaFileira(bloco.chave, item) },
              aoPrecisarDeMais = { aoCarregarMaisFileira(bloco.fileira) },
              aoVerTodos = { aoVerTodosFileira(bloco.fileira) }
            )
          }

          BlocoCatalogo.DeCategorias -> {
            FileiraDeCategorias(
              generos = generos,
              compacto = compacto,
              retrato = retrato,
              aoRegistrarFocador = { focadoresDeBloco[bloco.chave] = it },
              aoSubirDaLinha = {
                if (idxBloco == 0) {
                  aoSubirParaAssistir()
                } else {
                  focarBloco(idxBloco - 1)
                }
              },
              aoDescerDaLinha = {
                if (idxBloco + 1 < blocos.size) focarBloco(idxBloco + 1)
              },
              aoGenero = aoGenero
            )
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
            if (blocos.isNotEmpty()) focarBloco(0)
          }
        },
        aoFechar = {
          itemParaExcluir = null
          escopo.launch {
            delay(40)
            if (blocos.isNotEmpty()) focarBloco(0)
          }
        }
      )
    }
  }
}

@Composable
private fun UmaFileiraContinuarInicio(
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
  val focoLinha = remember { FocusRequester() }

  LaunchedEffect(itens.size) {
    aoRegistrarFocador {
      runCatching { focoLinha.requestFocus(); true }.getOrDefault(false)
    }
  }

  Column(Modifier.padding(top = if (compacto) 10.dp else 14.dp)) {
    CabecalhoFileira(
      titulo = "Continuar assistindo",
      compacto = compacto
    )
    CarrosselFocoFixo(
      chaveLinha = "inicio_continuar",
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
        if (m != null && m.tipo.ehSerie) "T${m.temporada} · E${m.episodio}" else null
      },
      progressoDe = { item ->
        mapaMarcas["${item.tipo.chave}:${item.id}"]?.fracao
      },
      aoSegurarOk = aoSegurarOk
    )
  }
}

@Composable
private fun Destaque(
  item: Item,
  logoUrl: String?,
  rotulo: String,
  altura: Dp,
  compacto: Boolean,
  retrato: Boolean,
  expandido: Boolean,
  focoAssistir: FocusRequester,
  aoExpandir: () -> Unit,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoAssistir: () -> Unit,
  aoInfo: () -> Unit
) {
  val formaHero = RoundedCornerShape(14.dp)
  val fonteToque = remember { MutableInteractionSource() }

  Box(
    Modifier
      .fillMaxWidth()
      .height(altura)
      .padding(
        start = if (compacto) 12.dp else 22.dp,
        end = if (compacto) 12.dp else 22.dp,
        top = if (compacto) 2.dp else 4.dp,
        bottom = if (compacto) 6.dp else 8.dp
      )
      .clip(formaHero)
      .border(
        width = if (expandido) 1.5.dp else 1.dp,
        color = if (expandido) Color(0xCCFFFFFF) else Color(0x28FFFFFF),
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
              listOf(Color(0xE6080D1A), Color(0x99080D1A), Color(0x18080D1A))
            )
          )
      )
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                Color(0x22080D1A),
                if (retrato) Color(0x66080D1A) else Color.Transparent,
                Color(if (retrato) 0xF5080D1A else 0xE6080D1A)
              )
            )
          )
      )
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
        alturaMaxima = if (retrato) 72.dp else if (compacto) 78.dp else 112.dp,
        larguraMaxima = if (retrato) 260.dp else if (compacto) 270.dp else 400.dp,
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
          color = Color(0xFFE2E8F0),
          fontSize = if (compacto) 11.sp else 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
        if (item.nota != null) {
          Text(
            "★ ${item.nota}",
            color = Cor.warn,
            fontSize = if (compacto) 11.sp else 12.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Box(
          Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Cor.accentStrong)
            .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
          Text(
            rotulo,
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            maxLines = 1
          )
        }
      }

      AnimatedVisibility(
        visible = expandido,
        enter = fadeIn(tween(170)) + expandVertically(tween(170)),
        exit = fadeOut(tween(110)) + shrinkVertically(tween(110))
      ) {
        Column {
          if (item.sinopse.isNotEmpty()) {
            Vao(if (compacto) 5 else 8)
            Text(
              item.sinopse,
              color = Color(0xFFCBD5E1),
              fontSize = if (compacto) 11.5.sp else 13.5.sp,
              lineHeight = if (compacto) 15.sp else 18.sp,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.fillMaxWidth(
                when {
                  retrato -> 0.96f
                  compacto -> 0.72f
                  else -> 0.56f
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
              pequeno = compacto || retrato
            ) { aoAssistir() }
            Botao(
              "Mais informações",
              modifier = Modifier
                .testTag("hero_info_button")
                .let { if (retrato) it.weight(1.25f) else it },
              pequeno = compacto || retrato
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
  Row(
    Modifier
      .fillMaxWidth()
      .padding(
        start = if (compacto) 14.dp else 24.dp,
        end = if (compacto) 14.dp else 24.dp,
        bottom = if (compacto) 4.dp else 6.dp
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      titulo,
      color = Cor.text,
      fontSize = if (compacto) 15.sp else 18.sp,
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
    if (aoVerTodos != null) {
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
      .background(if (hovered) Color(0xFF1E2D4A) else Color(0xFF141E33))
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
      color = if (hovered) Cor.text else Cor.muted,
      fontSize = if (compacto) 11.5.sp else 12.5.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun UmaFileira(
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
  val chaveLinha = "${f.tipo.chave}_${f.nome}"
  val focoLinha = remember(chaveLinha) { FocusRequester() }

  LaunchedEffect(chaveLinha) {
    aoRegistrarFocador {
      runCatching { focoLinha.requestFocus(); true }.getOrDefault(false)
    }
  }

  Column(Modifier.padding(top = if (compacto) 10.dp else 16.dp)) {
    CabecalhoFileira(f.nome, compacto, aoVerTodos = aoVerTodos)
    CarrosselFocoFixo(
      chaveLinha = chaveLinha,
      itens = f.itens,
      compacto = compacto,
      retrato = retrato,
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

  LaunchedEffect(generos) {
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

  Column(Modifier.padding(top = if (compacto) 12.dp else 18.dp)) {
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
        val cores = when (g.id) {
          Tmdb.GENERO_LANCAMENTOS -> COR_CATEGORIA_LANCAMENTOS
          Tmdb.GENERO_DORAMAS -> COR_CATEGORIA_DORAMAS
          Tmdb.GENERO_RELIGIOSOS -> COR_CATEGORIA_RELIGIOSOS
          else -> {
            val offsetCor = (idx - 1).coerceAtLeast(0)
            CORES_CATEGORIAS[offsetCor % CORES_CATEGORIAS.size]
          }
        }
        CartaoCategoria(
          nome = g.nome,
          cores = cores,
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
  cores: Pair<Color, Color>,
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
  val forma = RoundedCornerShape(10.dp)

  LaunchedEffect(focado) {
    aoMudarFoco(focado)
  }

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
      .height(if (compacto) 66.dp else 90.dp)
      .clip(forma)
      .background(Brush.linearGradient(listOf(cores.first, cores.second)))
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = if (destaque) Color.White else Color(0x26FFFFFF),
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
      color = Color.White,
      fontSize = if (compacto) 12.5.sp else 15.sp,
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

    LazyVerticalGrid(
      columns = GridCells.Adaptive(larguraCard.dp),
      state = estado,
      contentPadding = PaddingValues(
        horizontal = if (compacto) 14.dp else 24.dp,
        vertical = 10.dp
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

  Box(Modifier.fillMaxSize()) {
    LazyColumn(
      state = estado,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 32.dp)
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
                if (minhaPos + 1 < ordemFocos.size) focarLinhaMinha(minhaPos + 1)
              },
              aoAbrir = { item -> aoAbrir(minhaPos.coerceAtLeast(0), item) },
              etiquetaEpisodioDe = { item ->
                val m = mapaMarcas["${item.tipo.chave}:${item.id}"]
                if (m != null && m.tipo.ehSerie) "T${m.temporada} · E${m.episodio}" else null
              },
              progressoDe = { item ->
                mapaMarcas["${item.tipo.chave}:${item.id}"]?.fracao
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
                if (minhaPos + 1 < ordemFocos.size) focarLinhaMinha(minhaPos + 1)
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
                if (minhaPos + 1 < ordemFocos.size) focarLinhaMinha(minhaPos + 1)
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
