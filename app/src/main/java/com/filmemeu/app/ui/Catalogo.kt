package com.filmemeu.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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

/** Quantas fileiras de genero a casa monta, como no site. */
private const val QUANTAS_FILEIRAS = 8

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
  limiteCartaz: Int = 5,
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

/** Blocos verticais da tela principal (fileiras de cards + faixa de Categorias). */
private sealed interface BlocoCatalogo {
  val chave: String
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

  var jaFocouEntrada by remember(sessaoCatalogo) { mutableStateOf(false) }

  // Ao entrar no sistema pela primeira vez, mostra o destaque no topo com o cursor no botao ▶ Assistir.
  LaunchedEffect(destaques.isNotEmpty(), buscaAberta, naMinha, naGrade, visivel) {
    if (visivel && !jaFocouEntrada && ultimoOrigemFoco == null && destaques.isNotEmpty() && !buscaAberta && !naMinha && !naGrade) {
      jaFocouEntrada = true
      estadoFileiras.scrollToItem(0)
      var focou = false
      repeat(8) {
        if (!focou) {
          delay(30)
          focou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
        }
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
            var focou = false
            repeat(8) {
              if (!focou) {
                focou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
                if (!focou) delay(28)
              }
            }
          }
          OrigemRetornoFoco.FILEIRA -> {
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
        ultimoOrigemFoco == OrigemRetornoFoco.FILEIRA && ultimoBlocoKey != null -> focarBlocoPorChave?.invoke(ultimoBlocoKey!!)
        else -> runCatching { focoAssistirDestaque.requestFocus() }
      }
    }
    buscaEstavaAberta = buscaAberta
  }

  fun subirParaCabecalho() {
    escopo.launch {
      when {
        naGrade -> estadoGrade.animateScrollToItem(0)
        naMinha -> estadoMinha.animateScrollToItem(0)
        !buscaAberta -> estadoFileiras.animateScrollToItem(0)
      }
      focarCabecalho?.invoke()
    }
  }

  fun subirParaAssistirDoSlide() {
    escopo.launch {
      estadoFileiras.animateScrollToItem(0)
      var tentou = false
      repeat(4) {
        if (!tentou) {
          tentou = runCatching { focoAssistirDestaque.requestFocus(); true }.getOrDefault(false)
          if (!tentou) delay(30)
        }
      }
      if (!tentou) focarCabecalho?.invoke()
    }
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

    // Escolhe pagina variada (1..3) para as secoes que mudam a cada entrada, garantindo variedade real.
    suspend fun paginaVariada(carregar: suspend (Int) -> List<Item>): Pair<List<Item>, Int> {
      val pag = (1..3).random()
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
            precarregarImagens(ctx, recentes)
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
            precarregarImagens(ctx, alta, limiteCartaz = 4, limiteFundo = 1)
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
          // Lancamentos sempre pagina 1 com os mais novos; demais secoes variam pagina e ordem a cada entrada.
          val vemGeneros = async { Tmdb.generos(tipoDaAba) }
          val vemNovidades = async { Tmdb.lancamentos(tipoDaAba, 1, infantil) }
          val vemSeries = async {
            if (inicio) Tmdb.lancamentos(Tipo.SERIE, 1, infantil) else emptyList()
          }
          val vemDoramas = async {
            if (inicio || aba == 2) paginaVariada { p -> Tmdb.doramas(p, infantil) } else emptyList<Item>() to 1
          }
          val vemReligiosos = async {
            if (inicio || aba == 1) paginaVariada { p -> Tmdb.religiosos(p, infantil) } else emptyList<Item>() to 1
          }
          val vemConsagrados = async { paginaVariada { p -> Tmdb.consagrados(tipoDaAba, p, infantil) } }

          val listaGeneros = vemGeneros.await()
          generos = listaGeneros
          // Seleciona e embaralha os generos a cada entrada para renovar as fileiras mostradas.
          val planos = listaGeneros.shuffled().take(QUANTAS_FILEIRAS)
          val vemListas = planos.map { g ->
            async { paginaVariada { p -> Tmdb.porGenero(tipoDaAba, g.id, p, infantil) } }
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
            precarregarImagens(ctx, novidades)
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
              precarregarImagens(ctx, series, limiteCartaz = 4, limiteFundo = 1)
            }
          }

          // Publica o topo imediatamente em uma unica atualizacao.
          if (montadas.isNotEmpty()) {
            fileiras = montadas.toList()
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
              precarregarImagens(ctx, listaDoramas, limiteCartaz = 4, limiteFundo = 1)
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
              precarregarImagens(ctx, listaReligiosos, limiteCartaz = 4, limiteFundo = 1)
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
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp
    val larguraCardGrade = if (compacto) 110 else 138
    val alturaHero = (maxHeight * if (compacto) 0.56f else 0.52f).coerceIn(200.dp, 380.dp)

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
          aoRegistrarFocarCabecalho = { focarCabecalho = it },
          trocarAbaAoFocar = true,
          aoFocarCabecalho = {
            if (!restaurandoRetorno && visivel) {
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
            // Descida de qualquer botao do cabecalho cai direto no primeiro card da 1a linha ou teclado da busca.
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
              fileiras.isNotEmpty() -> {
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
        ) {
          if (naMinha) {
            MinhaMovFlix(
              continuar = continuar,
              salvos = salvos,
              porqueViuTitulo = porqueViuTitulo,
              porqueViuItens = porqueViuItens,
              carregando = carregandoMinha,
              compacto = compacto,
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
              destaques = destaques,
              rotuloDestaque = if (naDorama) "DORAMA EM DESTAQUE" else "LANÇAMENTO",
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
              carregando = carregando,
              ativo = baseAtiva,
              estado = estadoFileiras,
              focoAssistirDestaque = focoAssistirDestaque,
              aoRegistrarFocoPrimeiraFileira = { focarPrimeiraFileira = it },
              aoRegistrarFocarBloco = { focarBlocoPorChave = it },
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
              .pointerInput(Unit) {
                awaitPointerEventScope {
                  while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                  }
                }
              }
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
              .pointerInput(Unit) {
                awaitPointerEventScope {
                  while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                  }
                }
              }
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
  destaques: List<Item>,
  rotuloDestaque: String,
  generos: List<Genero>,
  alturaHero: Dp,
  compacto: Boolean,
  carregando: Boolean,
  ativo: Boolean,
  estado: LazyListState,
  focoAssistirDestaque: FocusRequester,
  aoRegistrarFocoPrimeiraFileira: (() -> Unit) -> Unit,
  aoRegistrarFocarBloco: ((String) -> Unit) -> Unit,
  aoSubirParaCabecalho: () -> Unit,
  aoSubirParaAssistir: () -> Unit,
  aoAbrirDoDestaque: (Item) -> Unit,
  aoAbrirDaFileira: (String, Item) -> Unit,
  aoAssistirDestaque: (Item) -> Unit,
  aoCarregarMaisFileira: (Fileira) -> Unit,
  aoGenero: (Genero) -> Unit,
  aoVerTodosFileira: (Fileira) -> Unit
) {
  val escopo = rememberCoroutineScope()
  var qualDestaque by remember(destaques) { mutableIntStateOf(0) }

  LaunchedEffect(destaques, ativo, estado.firstVisibleItemIndex) {
    if (!ativo || destaques.size <= 1 || estado.firstVisibleItemIndex > 0) return@LaunchedEffect
    while (true) {
      delay(7000)
      qualDestaque = (qualDestaque + 1) % destaques.size
    }
  }

  val blocos = remember(fileiras, generos) {
    val lista = ArrayList<BlocoCatalogo>()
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

  LazyColumn(
    state = estado,
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 36.dp)
  ) {
    if (temHero) {
      item(key = "hero_destaque") {
        val seguro = qualDestaque.coerceIn(0, destaques.lastIndex)
        Destaque(
          item = destaques[seguro],
          rotulo = rotuloDestaque,
          altura = alturaHero,
          compacto = compacto,
          focoAssistir = focoAssistirDestaque,
          aoSubir = aoSubirParaCabecalho,
          aoDescer = { if (blocos.isNotEmpty()) focarBloco(0) },
          aoAssistir = { aoAssistirDestaque(destaques[seguro]) },
          aoInfo = { aoAbrirDoDestaque(destaques[seguro]) }
        )
      }
    }

    if (carregando && fileiras.isEmpty()) {
      item(key = "carregando") {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
          Rodinha()
        }
      }
    }

    itemsIndexed(blocos, key = { _, b -> b.chave }) { idxBloco, bloco ->
      when (bloco) {
        is BlocoCatalogo.DeFileira -> {
          UmaFileira(
            f = bloco.fileira,
            compacto = compacto,
            ativo = ativo,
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
}

@Composable
private fun Destaque(
  item: Item,
  rotulo: String,
  altura: Dp,
  compacto: Boolean,
  focoAssistir: FocusRequester,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoAssistir: () -> Unit,
  aoInfo: () -> Unit
) {
  Box(Modifier.fillMaxWidth().height(altura)) {
    Crossfade(targetState = item, label = "destaque_banner") { atual ->
      Box(Modifier.fillMaxSize()) {
        AsyncImage(
          model = atual.fundo ?: atual.cartaz,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop
        )
        Box(
          Modifier
            .fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xE60F172A), Color(0x990F172A), Color(0x220F172A))
              )
            )
        )
        Box(
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color(0x330F172A), Color.Transparent, Cor.bg)
              )
            )
        )
      }
    }

    Column(
      Modifier
        .align(Alignment.BottomStart)
        .padding(
          horizontal = if (compacto) 16.dp else 28.dp,
          vertical = if (compacto) 14.dp else 24.dp
        )
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (item.nota != null) {
          Text(
            "★ ${item.nota}",
            color = Cor.accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
          )
          Text("·", color = Cor.accent, fontSize = 11.5.sp)
        }
        Text(
          rotulo,
          color = Cor.accent,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp
        )
      }

      Vao(4)
      Text(
        item.titulo,
        color = Cor.text,
        fontSize = if (compacto) 22.sp else 32.sp,
        fontWeight = FontWeight.Black,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )

      if (item.sinopse.isNotEmpty()) {
        Vao(if (compacto) 4 else 8)
        Text(
          item.sinopse,
          color = Color(0xFFCBD5E1),
          fontSize = if (compacto) 12.sp else 14.sp,
          maxLines = if (compacto) 2 else 3,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth(if (compacto) 0.68f else 0.54f)
        )
      }

      Vao(if (compacto) 10 else 16)
      Row(
        Modifier.onPreviewKeyEvent { evento ->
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
          modifier = Modifier.focusRequester(focoAssistir),
          jeito = Jeito.PRIMARIO,
          pequeno = compacto
        ) { aoAssistir() }
        Botao("Mais informações", pequeno = compacto) { aoInfo() }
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
  Box(
    Modifier
      .focusProperties { canFocus = false }
      .clip(RoundedCornerShape(8.dp))
      .background(Color(0xFF141E33))
      .border(1.dp, Cor.lineSoft, RoundedCornerShape(8.dp))
      .clickable { aoTocar() }
      .padding(
        horizontal = if (compacto) 10.dp else 12.dp,
        vertical = if (compacto) 5.dp else 6.dp
      )
  ) {
    Text(
      "Ver todos ›",
      color = Cor.muted,
      fontSize = if (compacto) 11.5.sp else 12.5.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun UmaFileira(
  f: Fileira,
  compacto: Boolean,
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
  val larguraCardCat = if (compacto) 142.dp else 192.dp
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
  val forma = RoundedCornerShape(10.dp)

  LaunchedEffect(focado) {
    aoMudarFoco(focado)
  }

  Box(
    modifier
      .padding(vertical = 4.dp)
      .graphicsLayer {
        if (focado) {
          scaleX = 1.04f
          scaleY = 1.04f
        }
      }
      .width(largura)
      .height(if (compacto) 66.dp else 90.dp)
      .clip(forma)
      .background(Brush.linearGradient(listOf(cores.first, cores.second)))
      .border(
        width = if (focado) 2.5.dp else 1.dp,
        color = if (focado) Color.White else Color(0x26FFFFFF),
        shape = forma
      )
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
  val focoBotaoExcluir = remember { FocusRequester() }
  val focoBotaoCancelar = remember { FocusRequester() }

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

  LaunchedEffect(itemParaExcluir) {
    if (itemParaExcluir != null) {
      var focou = false
      repeat(6) {
        if (!focou) {
          delay(24)
          focou = runCatching { focoBotaoExcluir.requestFocus(); true }.getOrDefault(false)
        }
      }
    }
  }

  BackHandler(enabled = ativo && itemParaExcluir != null) {
    itemParaExcluir = null
    if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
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
              compacto = compacto,
              dica = "Segure OK por 4s para excluir"
            )
            CarrosselFocoFixo(
              chaveLinha = "minha_continuar",
              itens = itensContinuar,
              compacto = compacto,
              focoLinha = focoContinuar,
              ativo = ativo,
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
              focoLinha = focoPorqueViu,
              ativo = ativo,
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
              focoLinha = focoSalvos,
              ativo = ativo,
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
      Box(
        Modifier
          .fillMaxSize()
          .background(Color(0xCC060A14))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
          ) {
            itemParaExcluir = null
          },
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

          Vao(if (compacto) 14.dp.value.toInt() else 18)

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
          ) {
            aoEsquecer(alvo.tipo, alvo.id)
            itemParaExcluir = null
            escopo.launch {
              delay(40)
              if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
            }
          }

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
          ) {
            itemParaExcluir = null
            escopo.launch {
              delay(40)
              if (ordemFocos.isNotEmpty()) focarLinhaMinha(0)
            }
          }
        }
      }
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
  val forma = RoundedCornerShape(999.dp)

  val fundo = when {
    perigo && focado -> Cor.danger
    perigo -> Color(0xFF451A22)
    focado -> Color.White
    else -> Color(0xFF1A253B)
  }
  val corTexto = when {
    perigo -> Color.White
    focado -> Color(0xFF06101F)
    else -> Cor.text
  }
  val borda = when {
    focado -> Color.White
    perigo -> Cor.danger.copy(alpha = 0.7f)
    else -> Cor.lineSoft
  }

  Row(
    modifier
      .fillMaxWidth()
      .clip(forma)
      .background(fundo)
      .border(width = if (focado) 2.dp else 1.dp, color = borda, shape = forma)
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
