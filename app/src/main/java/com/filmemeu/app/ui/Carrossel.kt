package com.filmemeu.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.filmemeu.app.data.ClassificacaoIndicativa
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.roundToInt

private data class EnriquecimentoFoco(
  val detalhe: Item?,
  val classificacao: ClassificacaoIndicativa?
)

private object DetalhesFocoCache {
  private val mapa = ConcurrentHashMap<String, EnriquecimentoFoco>()

  fun ler(chave: String): EnriquecimentoFoco? = mapa[chave]

  fun salvar(chave: String, valor: EnriquecimentoFoco) {
    if (mapa.size > 160) mapa.clear()
    mapa[chave] = valor
  }
}

/**
 * Carrossel de foco fixo (fixed-focus carousel, estilo Netflix TV):
 * - Em repouso (sem foco), a fileira exibe cartazes verticais limpos (2:3) alinhados.
 * - Ao ganhar foco na TV, o item da vaga fixa a esquerda abre em formato 16:9 widescreen
 *   com imagem panoramica, logo oficial PNG e borda branca nitida, mantendo os vizinhos
 *   a direita em formato retrato na mesma altura exata.
 * - Diretamente abaixo do cartao 16:9 em foco aparece o bloco de metadados (tipo, genero,
 *   ano, classificacao indicativa e sinopse — ou episodio + barra + tempo restante).
 * - Nas fileiras Top 10, exibe numeros vazados gigantes (1..10) ao lado de cada titulo.
 */
@Composable
fun CarrosselFocoFixo(
  chaveLinha: String,
  itens: List<Item>,
  compacto: Boolean,
  retrato: Boolean = false,
  ehTop10: Boolean = false,
  focoLinha: FocusRequester,
  ativo: Boolean = true,
  aoSubirDaLinha: () -> Unit,
  aoDescerDaLinha: () -> Unit,
  aoAbrir: (Item) -> Unit,
  aoPrecisarDeMais: (() -> Unit)? = null,
  etiquetaEpisodioDe: ((Item) -> String?)? = null,
  progressoDe: ((Item) -> Float?)? = null,
  tempoRestanteDe: ((Item) -> String?)? = null,
  aoSegurarOk: ((Item) -> Unit)? = null
) {
  if (itens.isEmpty()) return

  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val densidade = LocalDensity.current
  val fonteLinha = remember { MutableInteractionSource() }
  val linhaFocada by fonteLinha.collectIsFocusedAsState()

  val itensAtuais by rememberUpdatedState(itens)
  val aoPrecisarAtual by rememberUpdatedState(aoPrecisarDeMais)
  val aoAbrirAtual by rememberUpdatedState(aoAbrir)
  val aoSegurarAtual by rememberUpdatedState(aoSegurarOk)

  // Em smartphone retrato, usa faixa horizontal fluida com scroll nativo por toque/mouse e suporte a D-pad.
  if (retrato) {
    val estadoRow = rememberLazyListState()
    LaunchedEffect(estadoRow, itens.size) {
      snapshotFlow { estadoRow.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
        .collect { ultimo ->
          if (itens.isNotEmpty() && ultimo >= itens.size - 6) {
            aoPrecisarAtual?.invoke()
          }
        }
    }
    LazyRow(
      state = estadoRow,
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(if (ehTop10) 6.dp else 10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .onPreviewKeyEvent { evento ->
          if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          when (evento.key) {
            Key.DirectionUp -> {
              aoSubirDaLinha(); true
            }
            Key.DirectionDown -> {
              aoDescerDaLinha(); true
            }
            else -> false
          }
        }
    ) {
      itemsIndexed(itens, key = { _, it -> "${it.tipo.chave}_${it.id}" }) { idx, item ->
        if (ehTop10) {
          Row(verticalAlignment = Alignment.Bottom) {
            NumeroTop10(
              posicao = idx + 1,
              compacto = true,
              largura = if (idx >= 9) 42.dp else 32.dp,
              alturaContainer = 156.dp,
              modifier = Modifier.offset(x = 8.dp)
            )
            Cartaz(
              item = item,
              largura = 104,
              etiquetaEpisodio = etiquetaEpisodioDe?.invoke(item),
              progresso = progressoDe?.invoke(item),
              mostrarRodape = false,
              modifier = if (idx == 0) Modifier.focusRequester(focoLinha) else Modifier,
              aoSegurar = if (aoSegurarAtual != null) ({ aoSegurarAtual?.invoke(item) }) else null
            ) {
              aoAbrirAtual(item)
            }
          }
        } else {
          Cartaz(
            item = item,
            largura = 110,
            etiquetaEpisodio = etiquetaEpisodioDe?.invoke(item),
            progresso = progressoDe?.invoke(item),
            mostrarRodape = false,
            modifier = if (idx == 0) Modifier.focusRequester(focoLinha) else Modifier,
            aoSegurar = if (aoSegurarAtual != null) ({ aoSegurarAtual?.invoke(item) }) else null
          ) {
            aoAbrirAtual(item)
          }
        }
      }
    }
    return
  }

  // Mantem a posicao atual na fileira mesmo quando mais paginas sao carregadas no fim.
  var indiceAtivo by remember(chaveLinha) { mutableIntStateOf(0) }
  if (indiceAtivo > itens.lastIndex) {
    indiceAtivo = itens.lastIndex
  }
  val deslocamentoPx = remember(chaveLinha) { Animatable(0f) }

  // Estado de segurar o botao OK (4 segundos) para abrir a opcao de excluir.
  var jobSegurar by remember(chaveLinha) { mutableStateOf<Job?>(null) }
  var segurouOk by remember(chaveLinha) { mutableStateOf(false) }
  var progressoSegurar by remember(chaveLinha) { mutableFloatStateOf(0f) }
  var indiceSegurando by remember(chaveLinha) { mutableIntStateOf(-1) }

  // Enriquecimento preguicoso (logo PNG + detalhes + classificacao) apenas do item focado apos 160ms.
  val detalhesEmTela = remember(chaveLinha) { mutableStateMapOf<String, EnriquecimentoFoco>() }

  fun cancelarSegurar() {
    jobSegurar?.cancel()
    jobSegurar = null
    progressoSegurar = 0f
    indiceSegurando = -1
  }

  fun iniciarSegurar(idx: Int) {
    val acao = aoSegurarAtual ?: return
    val alvo = itensAtuais.getOrNull(idx) ?: return
    cancelarSegurar()
    segurouOk = false
    indiceSegurando = idx
    jobSegurar = escopo.launch {
      val duracaoTotalMs = 4000L
      val inicioVisivelMs = 350L
      val t0 = System.currentTimeMillis()
      while (true) {
        val decorrido = System.currentTimeMillis() - t0
        if (decorrido >= duracaoTotalMs) break
        if (decorrido >= inicioVisivelMs) {
          progressoSegurar = ((decorrido - inicioVisivelMs).toFloat() /
            (duracaoTotalMs - inicioVisivelMs).toFloat()).coerceIn(0f, 1f)
        }
        delay(50)
      }
      segurouOk = true
      progressoSegurar = 0f
      indiceSegurando = -1
      jobSegurar = null
      acao(alvo)
    }
  }

  LaunchedEffect(linhaFocada, ativo) {
    if (!linhaFocada || !ativo) {
      cancelarSegurar()
      segurouOk = false
    }
  }

  DisposableEffect(chaveLinha) {
    onDispose { cancelarSegurar() }
  }

  val itemFocadoAtual = itens[indiceAtivo.coerceIn(0, itens.lastIndex)]
  val chaveFocadoAtual = "${itemFocadoAtual.tipo.chave}:${itemFocadoAtual.id}"

  // Carrega detalhes + logo + classificacao do item em foco com chamada unica e aquece os 2 proximos.
  LaunchedEffect(linhaFocada, ativo, chaveFocadoAtual) {
    if (!linhaFocada || !ativo) return@LaunchedEffect
    val loader = ctx.imageLoader
    fun aquecerLogo(url: String?) {
      if (url.isNullOrBlank()) return
      loader.enqueue(
        ImageRequest.Builder(ctx)
          .data(url)
          .size(360, 140)
          .precision(Precision.INEXACT)
          .build()
      )
    }

    val emCache = DetalhesFocoCache.ler(chaveFocadoAtual)
    if (emCache != null) {
      detalhesEmTela[chaveFocadoAtual] = emCache
      aquecerLogo(emCache.detalhe?.logo ?: itemFocadoAtual.logo)
    } else {
      delay(95)
      val (det, cls) = runCatching {
        Tmdb.enriquecerFoco(itemFocadoAtual.tipo, itemFocadoAtual.id)
      }.getOrNull() ?: (null to null)
      if (det != null || cls != null) {
        val enriq = EnriquecimentoFoco(det, cls)
        DetalhesFocoCache.salvar(chaveFocadoAtual, enriq)
        detalhesEmTela[chaveFocadoAtual] = enriq
        aquecerLogo(det?.logo ?: itemFocadoAtual.logo)
      }
    }

    // Pre-enriquece suavemente os 2 proximos itens da fileira para navegacao instantanea.
    delay(110)
    val fimPre = (indiceAtivo + 2).coerceAtMost(itensAtuais.lastIndex)
    for (proxIdx in (indiceAtivo + 1)..fimPre) {
      val prox = itensAtuais.getOrNull(proxIdx) ?: continue
      val chaveProx = "${prox.tipo.chave}:${prox.id}"
      val ja = DetalhesFocoCache.ler(chaveProx)
      if (ja != null) {
        detalhesEmTela.putIfAbsent(chaveProx, ja)
        aquecerLogo(ja.detalhe?.logo ?: prox.logo)
      } else {
        val (dProx, cProx) = runCatching { Tmdb.enriquecerFoco(prox.tipo, prox.id) }.getOrNull() ?: continue
        if (dProx != null || cProx != null) {
          val enriqProx = EnriquecimentoFoco(dProx, cProx)
          DetalhesFocoCache.salvar(chaveProx, enriqProx)
          detalhesEmTela[chaveProx] = enriqProx
          aquecerLogo(dProx?.logo ?: prox.logo)
        }
      }
    }
  }

  // Dispara pre-carregamento da proxima pagina antes de chegar no fim da fileira
  // e aquece as imagens vizinhas na fileira em foco com o mesmo tamanho de cache do CartaoVagaFoco.
  LaunchedEffect(chaveLinha, indiceAtivo, itens.size, linhaFocada) {
    val restantes = itens.size - 1 - indiceAtivo
    if (restantes <= 10) {
      aoPrecisarAtual?.invoke()
    }
    if (!linhaFocada) return@LaunchedEffect
    val loader = ctx.imageLoader
    val fimPreCartaz = (indiceAtivo + 3).coerceAtMost(itens.lastIndex)
    for (i in indiceAtivo..fimPreCartaz) {
      val it = itens[i]
      it.cartaz?.let { url ->
        loader.enqueue(
          ImageRequest.Builder(ctx)
            .data(url)
            .size(260, 390)
            .precision(Precision.INEXACT)
            .build()
        )
      }
      if (i <= indiceAtivo + 2) {
        (it.fundo ?: it.cartaz)?.let { url ->
          loader.enqueue(
            ImageRequest.Builder(ctx)
              .data(url)
              .size(640, 360)
              .precision(Precision.INEXACT)
              .build()
          )
        }
      }
    }
  }

  // Geometria responsiva: na TV Box (ehTv && !retrato) usa proporcao cinematografica estilo Netflix TV
  // com card em foco 16:9 ocupando ~48% da tela e vizinhos 2:3 na mesma altura exata.
  val ehTv = rememberEhTv()
  val modoTvBox = ehTv && !retrato
  var arrasteAcumulado by remember { mutableFloatStateOf(0f) }

  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val larguraTela = maxWidth
    val padH = when {
      modoTvBox -> if (larguraTela < 740.dp) 18.dp else 28.dp
      compacto -> 14.dp
      else -> 26.dp
    }
    val larguraWidescreen = if (modoTvBox) {
      (larguraTela * (if (ehTop10) 0.39f else 0.405f)).coerceIn(240.dp, 440.dp)
    } else {
      ((if (compacto) 136f else 174f) * (16f / 9f)).dp
    }
    val alturaCard = if (modoTvBox) {
      (larguraWidescreen.value * (9f / 16f)).dp
    } else {
      if (compacto) 136.dp else 174.dp
    }
    val larguraPoster = (alturaCard.value * (2f / 3f)).dp
    val sobreposicaoTop10 = when {
      !ehTop10 -> 0.dp
      modoTvBox -> if (compacto) 14.dp else 20.dp
      else -> 10.dp
    }
    val larguraGutterTop10 = when {
      !ehTop10 -> 0.dp
      modoTvBox -> if (compacto) 46.dp else 66.dp
      compacto -> 34.dp
      else -> 44.dp
    }
    val larguraSlotPoster = larguraPoster + larguraGutterTop10
    val larguraGutterFocoTop10 = when {
      !ehTop10 -> 0.dp
      modoTvBox -> if (compacto) 48.dp else 68.dp
      compacto -> 38.dp
      else -> 50.dp
    }
    val espaco = if (modoTvBox) (if (compacto) 12.dp else 14.dp) else (if (compacto) 10.dp else 12.dp)
    val folgaVertical = 4.dp
    val alturaFaixa = alturaCard + (folgaVertical * 2)

    val padHPx = with(densidade) { padH.toPx() }
    val larguraSlotPosterPx = with(densidade) { larguraSlotPoster.toPx() }
    val espacoPx = with(densidade) { espaco.toPx() }
    val larguraWidescreenPx = with(densidade) { larguraWidescreen.toPx() }
    val larguraGutterFocoTop10Px = with(densidade) { larguraGutterFocoTop10.toPx() }
    val larguraPrimeiroSlotPx = if (linhaFocada) {
      larguraWidescreenPx + larguraGutterFocoTop10Px
    } else {
      larguraSlotPosterPx
    }
    val passoPx = larguraSlotPosterPx + espacoPx

    fun deslizarPara(novoIndice: Int) {
      val lista = itensAtuais
      if (lista.isEmpty()) return
      val clamped = novoIndice.coerceIn(0, lista.lastIndex)
      if (clamped == indiceAtivo) return
      val direcao = clamped - indiceAtivo
      indiceAtivo = clamped
      escopo.launch {
        val inicio = (direcao * passoPx).coerceIn(-passoPx * 1.6f, passoPx * 1.6f)
        deslocamentoPx.snapTo(inicio)
        deslocamentoPx.animateTo(
          targetValue = 0f,
          animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing)
        )
      }
    }

    Column(Modifier.fillMaxWidth()) {
      Box(
        Modifier
          .fillMaxWidth()
          .height(alturaFaixa)
          .clipToBounds()
          .focusRequester(focoLinha)
          .focusable(interactionSource = fonteLinha)
          .onPreviewKeyEvent { evento ->
            val ehTeclaOk = evento.key == Key.DirectionCenter ||
              evento.key == Key.Enter ||
              evento.key == Key.NumPadEnter ||
              evento.key == Key.Spacebar ||
              evento.key == Key.ButtonA

            if (ehTeclaOk && aoSegurarAtual != null) {
              return@onPreviewKeyEvent when (evento.type) {
                KeyEventType.KeyDown -> {
                  if (jobSegurar == null && !segurouOk && itensAtuais.isNotEmpty()) {
                    iniciarSegurar(indiceAtivo.coerceIn(0, itensAtuais.lastIndex))
                  }
                  true
                }
                KeyEventType.KeyUp -> {
                  val jaDisparou = segurouOk
                  cancelarSegurar()
                  segurouOk = false
                  if (!jaDisparou && itensAtuais.isNotEmpty()) {
                    aoAbrirAtual(itensAtuais[indiceAtivo.coerceIn(0, itensAtuais.lastIndex)])
                  }
                  true
                }
                else -> true
              }
            }

            if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (evento.key) {
              Key.DirectionRight -> {
                cancelarSegurar()
                segurouOk = false
                if (indiceAtivo + 1 < itensAtuais.size) deslizarPara(indiceAtivo + 1)
                true
              }
              Key.DirectionLeft -> {
                cancelarSegurar()
                segurouOk = false
                if (indiceAtivo > 0) deslizarPara(indiceAtivo - 1)
                true
              }
              Key.DirectionUp -> {
                cancelarSegurar()
                segurouOk = false
                aoSubirDaLinha()
                true
              }
              Key.DirectionDown -> {
                cancelarSegurar()
                segurouOk = false
                aoDescerDaLinha()
                true
              }
              Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA -> {
                val lista = itensAtuais
                if (lista.isNotEmpty()) aoAbrirAtual(lista[indiceAtivo.coerceIn(0, lista.lastIndex)])
                true
              }
              else -> false
            }
          }
          .pointerInput(chaveLinha) {
            detectHorizontalDragGestures(
              onDragStart = { arrasteAcumulado = 0f },
              onHorizontalDrag = { change, dragAmount ->
                change.consume()
                arrasteAcumulado += dragAmount
                val limiar = passoPx * 0.45f
                while (arrasteAcumulado <= -limiar && indiceAtivo + 1 < itensAtuais.size) {
                  arrasteAcumulado += limiar
                  deslizarPara(indiceAtivo + 1)
                }
                while (arrasteAcumulado >= limiar && indiceAtivo > 0) {
                  arrasteAcumulado -= limiar
                  deslizarPara(indiceAtivo - 1)
                }
              }
            )
          }
      ) {
        val larguraViewportPx = with(densidade) { larguraTela.toPx() }
        val idxAtivo = indiceAtivo.coerceIn(0, itens.lastIndex)

        val visiveisDireita = ceil(
          ((larguraViewportPx - padHPx - larguraPrimeiroSlotPx) / passoPx).coerceAtLeast(1f)
        ).toInt() + 1
        val inicioJanela = (idxAtivo - 1).coerceAtLeast(0)
        val fimJanela = (idxAtivo + visiveisDireita).coerceAtMost(itens.lastIndex)

        // 1) Cartazes verticais (e numeros Top 10) das demais vagas da fileira.
        for (idx in inicioJanela..fimJanela) {
          val item = itens[idx]
          if (linhaFocada && idx == idxAtivo) continue

          val xBasePx = when {
            idx == idxAtivo -> padHPx
            idx < idxAtivo -> padHPx + (idx - idxAtivo) * passoPx
            else -> padHPx + larguraPrimeiroSlotPx + espacoPx + (idx - idxAtivo - 1) * passoPx
          }

          key(item.tipo.chave, item.id, idx) {
            Box(
              Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((xBasePx + deslocamentoPx.value).roundToInt(), 0) }
                .zIndex(1f)
            ) {
              if (ehTop10) {
                Box(Modifier.width(larguraSlotPoster).height(alturaCard)) {
                  NumeroTop10(
                    posicao = idx + 1,
                    compacto = compacto,
                    modoTvBox = modoTvBox,
                    largura = larguraGutterTop10 + sobreposicaoTop10,
                    alturaContainer = alturaCard,
                    modifier = Modifier.align(Alignment.BottomStart)
                  )
                  CartazSimples(
                    item = item,
                    largura = larguraPoster,
                    alturaCapa = alturaCard,
                    compacto = compacto,
                    etiquetaEpisodio = etiquetaEpisodioDe?.invoke(item),
                    progresso = progressoDe?.invoke(item),
                    progressoSegurar = if (indiceSegurando == idx) progressoSegurar else 0f,
                    permiteSegurar = aoSegurarAtual != null,
                    aoSegurarImediato = { aoSegurarAtual?.invoke(item) },
                    modifier = Modifier.align(Alignment.CenterEnd),
                    aoTocar = {
                      indiceAtivo = idx
                      aoAbrirAtual(item)
                    }
                  )
                }
              } else {
                CartazSimples(
                  item = item,
                  largura = larguraPoster,
                  alturaCapa = alturaCard,
                  compacto = compacto,
                  etiquetaEpisodio = etiquetaEpisodioDe?.invoke(item),
                  progresso = progressoDe?.invoke(item),
                  progressoSegurar = if (indiceSegurando == idx) progressoSegurar else 0f,
                  permiteSegurar = aoSegurarAtual != null,
                  aoSegurarImediato = { aoSegurarAtual?.invoke(item) },
                  aoTocar = {
                    indiceAtivo = idx
                    aoAbrirAtual(item)
                  }
                )
              }
            }
          }
        }

        // 2) Vaga fixa em foco (16:9 widescreen com logo oficial PNG e borda branca nitida).
        if (linhaFocada) {
          val itemAtivo = itens[idxAtivo]
          val chaveAtiva = "${itemAtivo.tipo.chave}:${itemAtivo.id}"
          val enriq = detalhesEmTela[chaveAtiva] ?: DetalhesFocoCache.ler(chaveAtiva)
          val itemComDetalhe = enriq?.detalhe
          val logoFinal = itemComDetalhe?.logo ?: itemAtivo.logo

          Box(
            Modifier
              .align(Alignment.CenterStart)
              .offset { IntOffset(padHPx.roundToInt(), 0) }
              .zIndex(3f)
          ) {
            if (ehTop10) {
              Box(Modifier.width(larguraGutterFocoTop10 + larguraWidescreen).height(alturaCard)) {
                NumeroTop10(
                  posicao = idxAtivo + 1,
                  compacto = compacto,
                  modoTvBox = modoTvBox,
                  largura = larguraGutterFocoTop10 + sobreposicaoTop10,
                  alturaContainer = alturaCard,
                  destacado = true,
                  modifier = Modifier.align(Alignment.BottomStart)
                )
                CartaoVagaFoco(
                  item = itemAtivo,
                  logoUrl = logoFinal,
                  largura = larguraWidescreen,
                  altura = alturaCard,
                  compacto = compacto,
                  modoTvBox = modoTvBox,
                  rankTop10 = idxAtivo + 1,
                  etiquetaEpisodio = etiquetaEpisodioDe?.invoke(itemAtivo),
                  progresso = progressoDe?.invoke(itemAtivo),
                  progressoSegurar = if (indiceSegurando == idxAtivo) progressoSegurar else 0f,
                  permiteSegurar = aoSegurarAtual != null,
                  aoSegurarImediato = { aoSegurarAtual?.invoke(itemAtivo) },
                  modifier = Modifier.align(Alignment.CenterEnd),
                  aoTocar = { aoAbrirAtual(itemAtivo) }
                )
              }
            } else {
              CartaoVagaFoco(
                item = itemAtivo,
                logoUrl = logoFinal,
                largura = larguraWidescreen,
                altura = alturaCard,
                compacto = compacto,
                modoTvBox = modoTvBox,
                rankTop10 = null,
                etiquetaEpisodio = etiquetaEpisodioDe?.invoke(itemAtivo),
                progresso = progressoDe?.invoke(itemAtivo),
                progressoSegurar = if (indiceSegurando == idxAtivo) progressoSegurar else 0f,
                permiteSegurar = aoSegurarAtual != null,
                aoSegurarImediato = { aoSegurarAtual?.invoke(itemAtivo) },
                aoTocar = { aoAbrirAtual(itemAtivo) }
              )
            }
          }
        }

        // Setas discretas nas bordas para clique com mouse/toque (ocultas na TV Box).
        if (!modoTvBox && idxAtivo > 0) {
          SetaCarrossel(
            esquerda = true,
            modifier = Modifier
              .align(Alignment.CenterStart)
              .padding(start = 6.dp)
              .zIndex(4f)
          ) { deslizarPara(idxAtivo - 1) }
        }
        if (!modoTvBox && idxAtivo < itens.lastIndex) {
          SetaCarrossel(
            esquerda = false,
            modifier = Modifier
              .align(Alignment.CenterEnd)
              .padding(end = 6.dp)
              .zIndex(4f)
          ) { deslizarPara(idxAtivo + 1) }
        }
      }

      // 3) Bloco de metadados e sinopse diretamente abaixo do cartao 16:9 em foco (estilo Netflix TV).
      val renderPainelFoco: @Composable () -> Unit = {
        val idxAtivo = indiceAtivo.coerceIn(0, itens.lastIndex)
        val itemAtivo = itens[idxAtivo]
        val chaveAtiva = "${itemAtivo.tipo.chave}:${itemAtivo.id}"
        val enriq = detalhesEmTela[chaveAtiva] ?: DetalhesFocoCache.ler(chaveAtiva)
        val det = enriq?.detalhe
        val cls = enriq?.classificacao
        val tituloExibicao = det?.titulo?.takeIf { it.isNotBlank() } ?: itemAtivo.titulo
        val sinopseExibicao = det?.sinopse?.takeIf { it.isNotBlank() } ?: itemAtivo.sinopse
        val categoriaExibicao = det?.categoria?.takeIf { it.isNotBlank() } ?: itemAtivo.categoria
        val anoExibicao = det?.ano ?: itemAtivo.ano
        val notaExibicao = det?.nota ?: itemAtivo.nota
        val duracaoExibicao = det?.duracaoTexto ?: itemAtivo.duracaoTexto
        val etiquetaEp = etiquetaEpisodioDe?.invoke(itemAtivo)
        val progressoItem = progressoDe?.invoke(itemAtivo)
        val tempoRestante = tempoRestanteDe?.invoke(itemAtivo)

        PainelInfoFocoNetflix(
          item = itemAtivo,
          titulo = tituloExibicao,
          categoria = categoriaExibicao,
          ano = anoExibicao,
          duracaoTexto = duracaoExibicao,
          nota = notaExibicao,
          sinopse = sinopseExibicao,
          classificacao = cls,
          etiquetaEpisodio = etiquetaEp,
          progresso = progressoItem,
          tempoRestante = tempoRestante,
          compacto = compacto,
          modoTvBox = modoTvBox,
          paddingEsquerda = padH + larguraGutterFocoTop10,
          larguraMax = if (modoTvBox) (larguraTela * 0.56f).coerceIn(larguraWidescreen, 560.dp) else if (compacto) 340.dp else 460.dp
        )
      }

      if (modoTvBox) {
        if (linhaFocada) {
          renderPainelFoco()
        }
      } else {
        AnimatedVisibility(
          visible = linhaFocada,
          enter = fadeIn(tween(90)) + expandVertically(tween(110)),
          exit = fadeOut(tween(60)) + shrinkVertically(tween(80))
        ) {
          renderPainelFoco()
        }
      }
    }
  }
}

/** Painel limpo abaixo do card 16:9 focado com metadados, selo de classificacao e sinopse. */
@Composable
private fun PainelInfoFocoNetflix(
  item: Item,
  titulo: String,
  categoria: String?,
  ano: Int?,
  duracaoTexto: String?,
  nota: Double?,
  sinopse: String,
  classificacao: ClassificacaoIndicativa?,
  etiquetaEpisodio: String?,
  progresso: Float?,
  tempoRestante: String?,
  compacto: Boolean,
  modoTvBox: Boolean = false,
  paddingEsquerda: Dp,
  larguraMax: Dp
) {
  Column(
    Modifier
      .padding(
        start = paddingEsquerda,
        end = if (modoTvBox) 28.dp else if (compacto) 14.dp else 26.dp,
        top = if (modoTvBox) (if (compacto) 5.dp else 7.dp) else (if (compacto) 6.dp else 8.dp),
        bottom = if (modoTvBox) 2.dp else if (compacto) 2.dp else 4.dp
      )
      .then(if (modoTvBox) Modifier.height(if (compacto) 54.dp else 62.dp) else Modifier)
      .widthIn(max = larguraMax)
  ) {
    if (progresso != null && progresso > 0f) {
      val linhaTituloEp = if (!etiquetaEpisodio.isNullOrBlank()) {
        etiquetaEpisodio
      } else {
        titulo
      }
      Text(
        text = linhaTituloEp,
        color = Color.White,
        fontSize = if (modoTvBox) (if (compacto) 13.sp else 14.5.sp) else (if (compacto) 12.sp else 13.5.sp),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(Modifier.height(5.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          Modifier
            .width(if (compacto) 110.dp else 148.dp)
            .height(3.5.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x40FFFFFF))
        ) {
          Box(
            Modifier
              .fillMaxWidth(progresso.coerceIn(0f, 1f))
              .height(3.5.dp)
              .background(Cor.accent)
          )
        }
        val textoTempo = tempoRestante ?: "${(progresso.coerceIn(0f, 1f) * 100f).roundToInt()}% assistido"
        Text(
          text = textoTempo,
          color = Color(0xFFC7CCD6),
          fontSize = if (modoTvBox) (if (compacto) 11.5.sp else 12.5.sp) else (if (compacto) 10.5.sp else 11.5.sp),
          fontWeight = FontWeight.Medium,
          maxLines = 1
        )
      }
    } else {
      val tipoTexto = when (item.tipo) {
        Tipo.FILME -> "Filme"
        Tipo.SERIE -> "Série"
        Tipo.ANIME -> "Anime"
      }
      val partesMeta = buildList {
        add(tipoTexto)
        categoria?.takeIf { it.isNotBlank() }?.let { add(it) }
        ano?.let { add("$it") }
        duracaoTexto?.takeIf { it.isNotBlank() }?.let { add(it) }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
      ) {
        Text(
          text = partesMeta.joinToString(" • "),
          color = Color(0xFFE5E7EB),
          fontSize = if (modoTvBox) (if (compacto) 12.5.sp else 14.sp) else (if (compacto) 11.sp else 12.5.sp),
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
        if (classificacao != null) {
          SeloClassificacao(selo = classificacao.selo, compacto = compacto && !modoTvBox)
        }
        if (nota != null && !modoTvBox) {
          Text(
            text = "★ $nota",
            color = Cor.warn,
            fontSize = if (compacto) 10.5.sp else 11.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
      if (sinopse.isNotBlank()) {
        Spacer(Modifier.height(if (modoTvBox) 4.dp else if (compacto) 3.dp else 4.dp))
        Text(
          text = sinopse,
          color = Color(0xFFD1D5DB),
          fontSize = if (modoTvBox) (if (compacto) 11.5.sp else 12.5.sp) else (if (compacto) 11.sp else 12.5.sp),
          lineHeight = if (modoTvBox) (if (compacto) 14.5.sp else 16.5.sp) else (if (compacto) 14.5.sp else 17.sp),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

/**
 * Cartao em foco na vaga fixa esquerda: 16:9 widescreen com backdrop, logo PNG oficial,
 * emblema MovFlix, tag discreta de destaque e borda branca nitida (estilo Netflix TV).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartaoVagaFoco(
  item: Item,
  logoUrl: String?,
  largura: Dp,
  altura: Dp,
  compacto: Boolean,
  modoTvBox: Boolean = false,
  rankTop10: Int? = null,
  etiquetaEpisodio: String?,
  progresso: Float?,
  progressoSegurar: Float,
  permiteSegurar: Boolean,
  aoSegurarImediato: () -> Unit,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val forma = RoundedCornerShape(if (modoTvBox) 8.dp else 10.dp)
  val aoSegurarAtual by rememberUpdatedState(aoSegurarImediato)
  val aoTocarAtual by rememberUpdatedState(aoTocar)

  val modInteracao = if (permiteSegurar) {
    Modifier.combinedClickable(
      onClick = { aoTocarAtual() },
      onLongClick = { aoSegurarAtual() }
    )
  } else {
    Modifier.clickable { aoTocarAtual() }
  }

  Box(
    modifier
      .width(largura)
      .height(altura)
      .clip(forma)
      .background(Color(0xFF0E1017))
      .border(2.dp, if (progressoSegurar > 0f) Cor.danger else Color.White, forma)
      .then(modInteracao)
  ) {
    val ctx = LocalContext.current
    val fundoUrl = item.fundo ?: item.cartaz
    val pedidoCartazFundo = remember(item.cartaz) {
      item.cartaz?.let {
        ImageRequest.Builder(ctx)
          .data(it)
          .size(260, 390)
          .precision(Precision.INEXACT)
          .build()
      }
    }
    val pedidoFundo = remember(fundoUrl) {
      fundoUrl?.let {
        ImageRequest.Builder(ctx)
          .data(it)
          .size(640, 360)
          .precision(Precision.INEXACT)
          .build()
      }
    }
    if (item.fundo != null && pedidoCartazFundo != null) {
      // Exibe imediatamente o cartaz ja em RAM como fundo provisorio para nunca mostrar caixa cinza vazia.
      AsyncImage(
        model = pedidoCartazFundo,
        contentDescription = null,
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.6f },
        contentScale = ContentScale.Crop
      )
    }
    AsyncImage(
      model = pedidoFundo,
      contentDescription = item.titulo,
      modifier = Modifier.fillMaxSize(),
      contentScale = ContentScale.Crop
    )

    val gradVertical = remember(modoTvBox) {
      Brush.verticalGradient(
        if (modoTvBox) {
          listOf(Color(0x0A090A0F), Color(0x14090A0F), Color(0xC2090A0F))
        } else {
          listOf(Color(0x14090A0F), Color(0x33090A0F), Color(0xE8090A0F))
        }
      )
    }
    val gradHorizontal = remember(modoTvBox) {
      Brush.horizontalGradient(
        if (modoTvBox) {
          listOf(Color(0x70090A0F), Color.Transparent)
        } else {
          listOf(Color(0x99090A0F), Color.Transparent)
        }
      )
    }

    // Vinheta escura na base e canto esquerdo para dar leitura imediata a logo oficial.
    Box(
      Modifier
        .fillMaxSize()
        .background(gradVertical)
    )
    Box(
      Modifier
        .fillMaxSize()
        .background(gradHorizontal)
    )

    // Monograma discreto "M" no canto superior direito.
    EmblemaMovFlix(
      compacto = compacto && !modoTvBox,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(if (modoTvBox) 10.dp else if (compacto) 6.dp else 8.dp)
    )

    // Logo oficial PNG do titulo (ou texto estilizado fallback) ancorada no canto inferior esquerdo.
    Box(
      Modifier
        .align(Alignment.BottomStart)
        .padding(
          start = if (modoTvBox) 16.dp else if (compacto) 10.dp else 14.dp,
          end = if (modoTvBox) 128.dp else if (compacto) 76.dp else 96.dp,
          bottom = if (progresso != null && progresso > 0f) 13.dp else if (modoTvBox) 14.dp else if (compacto) 9.dp else 12.dp
        )
    ) {
      LogoDoTitulo(
        titulo = item.titulo,
        logoUrl = logoUrl,
        alturaMaxima = if (modoTvBox) (if (compacto) 44.dp else 56.dp) else (if (compacto) 34.dp else 46.dp),
        larguraMaxima = if (modoTvBox) (if (compacto) 180.dp else 240.dp) else (if (compacto) 136.dp else 184.dp),
        tamanhoFonteFallback = if (modoTvBox) (if (compacto) 17.sp else 22.sp) else (if (compacto) 14.sp else 18.sp),
        maxLinhasFallback = 2,
        sombraTexto = Shadow(color = Color(0xCC000000), offset = Offset(0f, 2f), blurRadius = 8f)
      )
    }

    // Pilula discreta de destaque no canto inferior direito (igual aos selos do video).
    val textoTag = when {
      !etiquetaEpisodio.isNullOrBlank() -> "Continuar"
      rankTop10 != null && modoTvBox -> when {
        item.ano != null && item.ano >= 2024 -> "Novidade"
        item.nota != null && item.nota >= 8.0 -> "★ ${item.nota}"
        else -> null
      }
      rankTop10 != null -> "Top $rankTop10 hoje"
      item.nota != null && item.nota >= 8.0 -> "★ ${item.nota} Destaque"
      item.ano != null && item.ano >= 2025 -> "Novidade"
      item.nota != null -> "★ ${item.nota}"
      else -> null
    }
    if (textoTag != null) {
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .padding(
            end = if (modoTvBox) 12.dp else if (compacto) 8.dp else 10.dp,
            bottom = if (progresso != null && progresso > 0f) 12.dp else if (modoTvBox) 12.dp else if (compacto) 8.dp else 10.dp
          )
          .clip(RoundedCornerShape(5.dp))
          .background(Color(0xC2090A0F))
          .border(0.75.dp, Color(0x38FFFFFF), RoundedCornerShape(5.dp))
          .padding(horizontal = if (modoTvBox) 9.dp else 7.dp, vertical = if (modoTvBox) 4.dp else 3.dp)
      ) {
        Text(
          text = textoTag,
          color = Color.White,
          fontSize = if (modoTvBox) (if (compacto) 10.sp else 11.sp) else (if (compacto) 8.5.sp else 9.5.sp),
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      }
    }

    if (progressoSegurar > 0f) {
      IndicadorSegurarExcluir(progresso = progressoSegurar, compacto = compacto)
    }

    if (progresso != null && progresso > 0f) {
      Box(
        Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .height(3.5.dp)
          .background(Color(0x66090A0F))
      ) {
        Box(
          Modifier
            .fillMaxWidth(progresso.coerceIn(0f, 1f))
            .height(3.5.dp)
            .background(Cor.accent)
        )
      }
    }
  }
}

/** Numero vazado gigante (1..10) das fileiras Top 10, estilo Netflix TV. */
@Composable
private fun NumeroTop10(
  posicao: Int,
  compacto: Boolean,
  largura: Dp,
  alturaContainer: Dp,
  destacado: Boolean = false,
  modoTvBox: Boolean = false,
  modifier: Modifier = Modifier
) {
  val texto = "$posicao"
  val doisDigitos = posicao >= 10
  val tamFonte = if (modoTvBox) {
    (alturaContainer.value * (if (doisDigitos) 0.72f else 0.94f)).sp
  } else {
    when {
      compacto && doisDigitos -> 74.sp
      compacto -> 98.sp
      doisDigitos -> 96.sp
      else -> 128.sp
    }
  }
  val corBorda = if (destacado) Color(0xFFD6DAE3) else Color(0xFF7D8392)
  val estiloBase = TextStyle(
    fontSize = tamFonte,
    fontWeight = FontWeight.Black,
    letterSpacing = if (doisDigitos) (-12).sp else (-2).sp,
    lineHeight = tamFonte
  )
  val deslocY = if (modoTvBox) (alturaContainer.value * 0.045f).dp else 10.dp
  val deslocX = if (doisDigitos) (-4).dp else 0.dp

  Box(
    modifier = modifier
      .width(largura)
      .height(alturaContainer),
    contentAlignment = Alignment.BottomStart
  ) {
    // Preenchimento escuro para recortar limpo sobre o fundo obsidian.
    Text(
      text = texto,
      style = estiloBase.copy(color = Cor.bg),
      maxLines = 1,
      softWrap = false,
      textAlign = TextAlign.Start,
      modifier = Modifier.offset(x = deslocX, y = deslocY)
    )
    // Contorno vazado nitido na frente.
    Text(
      text = texto,
      style = estiloBase.copy(
        color = corBorda,
        drawStyle = Stroke(
          width = if (modoTvBox) (if (compacto) 3.2f else 4.2f) else (if (compacto) 2.8f else 3.8f),
          join = StrokeJoin.Round
        )
      ),
      maxLines = 1,
      softWrap = false,
      textAlign = TextAlign.Start,
      modifier = Modifier.offset(x = deslocX, y = deslocY)
    )
  }
}

/** Cartaz vertical limpo (2:3) sem poluicao de texto embaixo, igual ao estilo Netflix TV. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartazSimples(
  item: Item,
  largura: Dp,
  alturaCapa: Dp,
  compacto: Boolean,
  etiquetaEpisodio: String?,
  progresso: Float?,
  progressoSegurar: Float = 0f,
  permiteSegurar: Boolean = false,
  aoSegurarImediato: () -> Unit = {},
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val forma = RoundedCornerShape(8.dp)
  val fonteHover = remember { MutableInteractionSource() }
  val hovered by fonteHover.collectIsHoveredAsState()
  val aoSegurarAtual by rememberUpdatedState(aoSegurarImediato)
  val aoTocarAtual by rememberUpdatedState(aoTocar)

  val modInteracao = if (permiteSegurar) {
    Modifier.combinedClickable(
      interactionSource = fonteHover,
      indication = null,
      onClick = { aoTocarAtual() },
      onLongClick = { aoSegurarAtual() }
    )
  } else {
    Modifier.clickable(
      interactionSource = fonteHover,
      indication = null
    ) { aoTocarAtual() }
  }

  Box(
    modifier
      .width(largura)
      .height(alturaCapa)
      .hoverable(interactionSource = fonteHover)
      .then(modInteracao)
      .clip(forma)
      .border(
        width = if (progressoSegurar > 0f || hovered) 2.dp else 1.dp,
        color = when {
          progressoSegurar > 0f -> Cor.danger
          hovered -> Color.White
          else -> Color(0x1CFFFFFF)
        },
        shape = forma
      )
      .background(Cor.bgSoft)
  ) {
    if (item.cartaz != null) {
      val ctx = LocalContext.current
      val pedidoCartaz = remember(item.cartaz) {
        ImageRequest.Builder(ctx)
          .data(item.cartaz)
          .size(260, 390)
          .precision(Precision.INEXACT)
          .build()
      }
      AsyncImage(
        model = pedidoCartaz,
        contentDescription = item.titulo,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
    } else {
      Box(
        Modifier
          .fillMaxSize()
          .padding(8.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          item.titulo,
          color = Cor.text,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    if (progressoSegurar > 0f) {
      IndicadorSegurarExcluir(progresso = progressoSegurar, compacto = compacto)
    }

    if (!etiquetaEpisodio.isNullOrBlank()) {
      Box(
        Modifier
          .align(Alignment.BottomStart)
          .padding(start = 6.dp, bottom = if (progresso != null) 8.dp else 6.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(Color(0xCC090A0F))
          .padding(horizontal = 5.dp, vertical = 2.dp)
      ) {
        Text(
          etiquetaEpisodio,
          color = Color.White,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      }
    }

    if (progresso != null && progresso > 0f) {
      Box(
        Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .height(3.dp)
          .background(Color(0x66090A0F))
      ) {
        Box(
          Modifier
            .fillMaxWidth(progresso.coerceIn(0f, 1f))
            .height(3.dp)
            .background(Cor.accent)
        )
      }
    }
  }
}

/** Sobreposicao discreta exibida enquanto a pessoa segura OK por 4s para excluir. */
@Composable
private fun IndicadorSegurarExcluir(progresso: Float, compacto: Boolean) {
  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xCC090A0F)),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(horizontal = 12.dp)
    ) {
      Text(
        "Segure para excluir...",
        color = Color.White,
        fontSize = if (compacto) 9.5.sp else 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
      Vao(6)
      Box(
        Modifier
          .fillMaxWidth(0.78f)
          .height(4.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(Color(0x44FFFFFF))
      ) {
        Box(
          Modifier
            .fillMaxWidth(progresso.coerceIn(0f, 1f))
            .height(4.dp)
            .background(Cor.danger)
        )
      }
    }
  }
}

@Composable
private fun SetaCarrossel(
  esquerda: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val hovered by fonte.collectIsHoveredAsState()
  Box(
    modifier
      .size(34.dp)
      .clip(CircleShape)
      .background(if (hovered) Color.White else Color(0xCC090A0F))
      .border(1.dp, if (hovered) Color.White else Color(0x44FFFFFF), CircleShape)
      .hoverable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = if (esquerda) {
        Icons.AutoMirrored.Rounded.KeyboardArrowLeft
      } else {
        Icons.AutoMirrored.Rounded.KeyboardArrowRight
      },
      contentDescription = if (esquerda) "Anterior" else "Próximo",
      tint = if (hovered) Color(0xFF090A0F) else Color.White,
      modifier = Modifier.size(20.dp)
    )
  }
}

/**
 * Cartaz padrao para grades (Busca, Categorias/Ver todos, Relacionados e fileiras em retrato).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Cartaz(
  item: Item,
  largura: Int = 136,
  etiquetaEpisodio: String? = null,
  progresso: Float? = null,
  mostrarRodape: Boolean = true,
  modifier: Modifier = Modifier,
  aoMudarFoco: ((Boolean) -> Unit)? = null,
  aoSegurar: (() -> Unit)? = null,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)

  LaunchedEffect(focado) {
    aoMudarFoco?.invoke(focado)
  }

  val modClique = if (aoSegurar != null) {
    Modifier.combinedClickable(
      interactionSource = fonte,
      indication = null,
      onClick = { aoTocar() },
      onLongClick = { aoSegurar() }
    )
  } else {
    Modifier.clickable(interactionSource = fonte, indication = null) { aoTocar() }
  }

  Column(
    modifier
      .width(largura.dp)
      .zIndex(if (destaque) 2f else 0f)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .then(modClique)
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f)
        .graphicsLayer {
          val escala = if (destaque) 1.04f else 1f
          scaleX = escala
          scaleY = escala
        }
        .clip(forma)
        .border(
          width = if (destaque) 2.5.dp else 1.dp,
          color = if (destaque) Color.White else Color(0x1CFFFFFF),
          shape = forma
        )
        .background(Cor.bgSoft)
    ) {
      if (item.cartaz != null) {
        AsyncImage(
          model = item.cartaz,
          contentDescription = item.titulo,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop
        )
      } else {
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
          Text(
            item.titulo,
            color = Cor.text,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (mostrarRodape) {
        Box(
          Modifier
            .align(Alignment.TopStart)
            .padding(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xC8090A0F))
            .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
          Text(
            when (item.tipo) {
              Tipo.FILME -> "FILME"
              Tipo.SERIE -> "SÉRIE"
              Tipo.ANIME -> "ANIME"
            },
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
          )
        }
      }

      if (!etiquetaEpisodio.isNullOrBlank()) {
        Box(
          Modifier
            .align(Alignment.BottomStart)
            .padding(start = 7.dp, bottom = if (progresso != null) 10.dp else 7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xDD090A0F))
            .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
          Text(
            etiquetaEpisodio,
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      if (focado) {
        Box(
          Modifier
            .fillMaxSize()
            .background(Color(0x44000000)),
          contentAlignment = Alignment.Center
        ) {
          Row(
            Modifier
              .clip(RoundedCornerShape(999.dp))
              .background(Color.White)
              .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = Color(0xFF090A0F),
              modifier = Modifier.size(16.dp)
            )
            Text(
              "Abrir",
              color = Color(0xFF090A0F),
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      if (progresso != null && progresso > 0f) {
        Box(
          Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(3.5.dp)
            .background(Color(0x66090A0F))
        ) {
          Box(
            Modifier
              .fillMaxWidth(progresso.coerceIn(0f, 1f))
              .height(3.5.dp)
              .background(Cor.accent)
          )
        }
      }
    }

    if (mostrarRodape) {
      Vao(6)
      Text(
        item.titulo,
        color = Cor.text,
        fontSize = if (largura < 120) 12.sp else 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = if (largura < 120) 15.sp else 17.sp
      )
      if (item.nota != null || item.ano != null) {
        Spacer(Modifier.height(2.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          if (item.nota != null) {
            Text(
              "★ ${item.nota}",
              color = Cor.warn,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold
            )
          }
          if (item.ano != null) {
            Text(
              "${item.ano}",
              color = Cor.muted,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }
      }
    }
  }
}
