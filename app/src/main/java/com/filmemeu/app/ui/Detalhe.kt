package com.filmemeu.app.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.FavoritosNuvem
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Progresso
import com.filmemeu.app.data.Temporada
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A pagina de informacoes do titulo:
 * - Filmes: botao principal "▶ Assistir" (ou "▶ Continuar assistindo") + "+ Minha lista"
 * - Series/Animacoes (estilo Netflix TV):
 *   1) Pilula principal mostrando onde a pessoa parou: "▶ Temporada X: EY"
 *   2) "Episódios e mais" abrindo a tela de temporadas e episodios com miniaturas e barra cheia
 *   3) "+ Minha lista" / "✓ Na minha lista"
 * - Foco inicial sempre no botao principal de assistir; apertar para baixo desce para Relacionados.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun TelaDetalhe(
  item: Item,
  abaAtual: Int,
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoTrocarAba: (Int) -> Unit,
  aoAbrirBusca: () -> Unit,
  aoTrocarPerfil: () -> Unit,
  aoSair: () -> Unit,
  aoVoltar: () -> Unit,
  aoAssistir: (temporada: Int, episodio: Int, posicao: Long, iniciarDoInicio: Boolean) -> Unit,
  aoAbrirOutro: (Item) -> Unit,
  aoAbrirAtualizacao: (() -> Unit)? = null,
  acessoLiberado: Boolean = true
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val infantil = Conta.perfil?.infantil == true
  val perfilId = Conta.perfil?.id
  val usuarioAtual by Conta.authStateFlow().collectAsStateWithLifecycle(
    initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
  )
  val uidAtual = usuarioAtual?.uid

  var itemAtual by remember(item.id, item.tipo) { mutableStateOf(item) }
  var temporadas by remember(item.id) { mutableStateOf<List<Temporada>>(emptyList()) }
  var parecidos by remember(item.id) { mutableStateOf<List<Item>>(emptyList()) }
  var trailerKey by remember(item.id) { mutableStateOf<String?>(null) }
  var trailerPronto by remember(item.id) { mutableStateOf(false) }
  var trailerWebView by remember(item.id) { mutableStateOf<WebView?>(null) }
  var naMinha by remember(item.id) { mutableStateOf(Guardados.estaNaMinha(ctx, item.tipo, item.id)) }
  var episodiosAbertos by remember(item.id) { mutableStateOf(false) }
  var recarregarProgresso by remember(item.id) { mutableIntStateOf(0) }

  LaunchedEffect(item.id, item.tipo, uidAtual, perfilId) {
    if (uidAtual == null || perfilId == null) {
      naMinha = Guardados.estaNaMinha(ctx, item.tipo, item.id)
      return@LaunchedEffect
    }
    FavoritosNuvem.observarMinhaLista(ctx, uidAtual, perfilId).collect { lista ->
      naMinha = lista.any { it.tipo == item.tipo && it.id == item.id }
    }
  }

  val escopo = rememberCoroutineScope()

  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val estadoRolagem = rememberScrollState()
  val estadoRelacionados = rememberLazyListState()
  var focarCabecalho by remember(item.id) { mutableStateOf<(() -> Unit)?>(null) }
  val focoVoltar = remember(item.id) { FocusRequester() }
  val focoAssistir = remember(item.id) { FocusRequester() }
  val focoEpisodios = remember(item.id) { FocusRequester() }
  val focoReiniciar = remember(item.id) { FocusRequester() }
  val focoMinhaLista = remember(item.id) { FocusRequester() }
  val focoPrimeiroRelacionado = remember(item.id) { FocusRequester() }

  var detalheTemFoco by remember(item.id) { mutableStateOf(false) }
  var assistirFocado by remember(item.id) { mutableStateOf(false) }
  var minhaListaFocada by remember(item.id) { mutableStateOf(false) }
  var relacionadoFocado by remember(item.id) { mutableStateOf(false) }
  var emRelacionados by remember(item.id) { mutableStateOf(false) }
  var recuperarFocoEpisodios by remember(item.id) { mutableStateOf<(() -> Unit)?>(null) }

  LaunchedEffect(item.id, episodiosAbertos) {
    if (!episodiosAbertos) {
      recuperarFocoEpisodios = null
    }
    aoRegistrarRecuperarFoco {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      if (episodiosAbertos) {
        recuperarFocoEpisodios?.invoke()
      } else {
        runCatching { focoAssistir.requestFocus() }
      }
    }
  }

  // Atualiza automaticamente o ponto de parada ao voltar do player.
  DisposableEffect(lifecycleOwner, trailerWebView, episodiosAbertos) {
    val obs = LifecycleEventObserver { _, evento ->
      if (evento == Lifecycle.Event.ON_RESUME) {
        recarregarProgresso++
      }
      val wv = trailerWebView ?: return@LifecycleEventObserver
      runCatching {
        if (evento == Lifecycle.Event.ON_PAUSE || evento == Lifecycle.Event.ON_STOP) {
          wv.evaluateJavascript("if(window.pausarTrailer) window.pausarTrailer();", null)
          wv.onPause()
        } else if (evento == Lifecycle.Event.ON_RESUME && !episodiosAbertos) {
          wv.onResume()
          wv.evaluateJavascript("if(window.tocarComSom) window.tocarComSom();", null)
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  // Mantem a rolagem da tela de informacoes travada no topo na TV Box enquanto nao entrar em Relacionados.
  LaunchedEffect(ehTv, item.id) {
    if (!ehTv) return@LaunchedEffect
    snapshotFlow {
      Triple(estadoRolagem.value, estadoRolagem.isScrollInProgress, emRelacionados)
    }.collect { (valor, rolando, nosRelacionados) ->
      if (!nosRelacionados && valor != 0 && !rolando) {
        estadoRolagem.scrollTo(0)
      }
    }
  }

  // Ao abrir o titulo, voltar do player ou voltar da tela de episodios, foca o botao principal na TV Box.
  LaunchedEffect(item.id, episodiosAbertos, ehTv, recarregarProgresso) {
    if (episodiosAbertos) return@LaunchedEffect
    if (recarregarProgresso == 0) {
      emRelacionados = false
      estadoRolagem.scrollTo(0)
    }
    if (!ehTv) return@LaunchedEffect
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    repeat(8) {
      if (!detalheTemFoco && !assistirFocado) {
        delay(24)
        runCatching { focoAssistir.requestFocus() }
      }
    }
  }

  LaunchedEffect(item.id) {
    // Sincroniza progresso da conta para refletir o episodio exato visto na TV ou outro Android.
    launch {
      Progresso.sincronizar(ctx)
      recarregarProgresso++
    }
    // Completa detalhes (fundo, sinopse, ano, nota, categoria e logo PNG) pelo TMDB quando faltar algum campo.
    if (itemAtual.logo == null ||
      itemAtual.categoria.isNullOrBlank() ||
      itemAtual.sinopse.isBlank() ||
      itemAtual.fundo == null ||
      itemAtual.ano == null
    ) {
      val completo = try {
        Tmdb.detalhe(item.tipo, item.id)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (_: Exception) {
        null
      }
      if (completo != null) {
        itemAtual = itemAtual.copy(
          titulo = completo.titulo.ifBlank { itemAtual.titulo },
          ano = itemAtual.ano ?: completo.ano,
          nota = itemAtual.nota ?: completo.nota,
          cartaz = itemAtual.cartaz ?: completo.cartaz,
          fundo = itemAtual.fundo ?: completo.fundo,
          sinopse = itemAtual.sinopse.ifBlank { completo.sinopse },
          categoria = completo.categoria ?: itemAtual.categoria,
          logo = completo.logo ?: itemAtual.logo
        )
      }
    }
    if (item.tipo.ehSerie) {
      temporadas = try {
        Tmdb.temporadas(item.id)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (_: Exception) {
        emptyList()
      }
      if (temporadas.isNotEmpty()) {
        val parada = Guardados.ondeParouSerie(ctx, item.tipo, item.id, temporadas)
        if (parada.fracao >= 1f && Guardados.ehUltimoEpisodioSerie(parada.temporada, parada.episodio, temporadas)) {
          Guardados.marcarSerieFinalizada(ctx, item.tipo, item.id, parada.temporada, parada.episodio)
          recarregarProgresso++
        }
      }
    }
    parecidos = try {
      Tmdb.parecidos(item.tipo, item.id, infantil)
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    }
    if (acessoLiberado && !episodiosAbertos) {
      // Aguarda a abertura da tela assentar antes de iniciar o WebView do trailer na TV Box.
      delay(750)
      if (!episodiosAbertos) {
        trailerKey = try {
          Tmdb.trailer(item.tipo, item.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (_: Exception) {
          null
        }
      }
    } else {
      trailerKey = null
    }
  }

  val paradaSerie = remember(recarregarProgresso, item.id, temporadas) {
    if (item.tipo.ehSerie) {
      Guardados.ondeParouSerie(ctx, item.tipo, item.id, temporadas)
    } else {
      Guardados.ParadaSerie(1, 1, Guardados.posicaoDe(ctx, item.tipo, item.id, 1, 1), 0f)
    }
  }
  val marcaFilme = remember(recarregarProgresso, item.id) {
    if (item.tipo.ehSerie) {
      null
    } else {
      Guardados.continuar(ctx).firstOrNull { it.tipo == item.tipo && it.id == item.id }
    }
  }
  val ondeFilme = remember(recarregarProgresso, item.id) {
    if (item.tipo.ehSerie) 0L else Guardados.posicaoDe(ctx, item.tipo, item.id, 1, 1)
  }

  fun pausarTrailerAntesDeSair() {
    trailerWebView?.let { wv ->
      runCatching {
        wv.evaluateJavascript("if(window.pausarTrailer) window.pausarTrailer();", null)
        wv.onPause()
      }
    }
  }

  fun descerParaRelacionados() {
    if (parecidos.isEmpty()) return
    emRelacionados = true
    escopo.launch {
      if (estadoRelacionados.firstVisibleItemIndex > 0 ||
        estadoRelacionados.firstVisibleItemScrollOffset > 0
      ) {
        estadoRelacionados.scrollToItem(0)
      }
      estadoRolagem.animateScrollTo(estadoRolagem.maxValue)
      repeat(10) {
        if (!relacionadoFocado) {
          runCatching { focoPrimeiroRelacionado.requestFocus() }
          delay(25)
        }
      }
    }
  }

  fun subirParaAssistir() {
    emRelacionados = false
    escopo.launch {
      estadoRolagem.animateScrollTo(0)
      repeat(8) {
        if (!assistirFocado) {
          runCatching { focoAssistir.requestFocus() }
          delay(24)
        }
      }
    }
  }

  fun subirParaMinhaLista() {
    emRelacionados = false
    escopo.launch {
      runCatching { focoMinhaLista.requestFocus() }
      estadoRolagem.animateScrollTo(0)
      repeat(8) {
        if (!minhaListaFocada) {
          runCatching { focoMinhaLista.requestFocus() }
          delay(24)
        }
      }
    }
  }

  fun subirParaVoltar() {
    emRelacionados = false
    escopo.launch {
      estadoRolagem.animateScrollTo(0)
      repeat(6) {
        runCatching { focoVoltar.requestFocus() }
        delay(24)
      }
    }
  }

  val alphaTrailer by animateFloatAsState(
    targetValue = if (trailerPronto) 1f else 0f,
    label = "trailer_alpha"
  )

  BackHandler(enabled = !episodiosAbertos) {
    pausarTrailerAntesDeSair()
    aoVoltar()
  }

  BoxWithConstraints(Modifier.fillMaxSize().background(Cor.bg)) {
    val retrato = maxWidth < 600.dp
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp
    val alturaHeroMin = if (retrato) 320.dp else if (compacto) 275.dp else 410.dp
    val larguraCard = if (retrato) 104 else if (compacto) 110 else 138

    if (episodiosAbertos && itemAtual.tipo.ehSerie) {
      TelaEpisodios(
        item = itemAtual,
        temporadas = temporadas,
        temporadaInicial = paradaSerie.temporada,
        episodioInicial = paradaSerie.episodio,
        recarregarVersao = recarregarProgresso,
        compacto = compacto,
        retrato = retrato,
        aoRegistrarRecuperarFoco = { recuperarFocoEpisodios = it },
        aoVoltar = { episodiosAbertos = false },
        aoEscolherEpisodio = { temp, ep, pos ->
          pausarTrailerAntesDeSair()
          aoAssistir(temp, ep, pos, false)
        }
      )
      return@BoxWithConstraints
    }

    Column(
      Modifier
        .fillMaxSize()
        .background(Cor.bg)
        .onFocusChanged { detalheTemFoco = it.hasFocus }
        .onPreviewKeyEvent { evento ->
          if (!detalheTemFoco && evento.type == KeyEventType.KeyDown) {
            when (evento.key) {
              Key.DirectionUp -> {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                runCatching { focoVoltar.requestFocus() }
                true
              }
              Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.DirectionCenter, Key.Enter -> {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                runCatching { focoAssistir.requestFocus() }
                true
              }
              else -> false
            }
          } else {
            false
          }
        }
    ) {
      CabecalhoMovFlix(
        abaSelecionada = abaAtual,
        buscaAberta = false,
        compacto = compacto,
        retrato = retrato,
        trocarAbaAoFocar = false,
        aoRegistrarFocarCabecalho = { focarCabecalho = it },
        aoFocarCabecalho = {
          if (inputMode.inputMode != InputMode.Touch) {
            emRelacionados = false
            escopo.launch { estadoRolagem.animateScrollTo(0) }
          }
        },
        aoDescerDoCabecalho = {
          subirParaVoltar()
          true
        },
        aoAbrirBusca = {
          pausarTrailerAntesDeSair()
          aoAbrirBusca()
        },
        aoTrocarAba = { novaAba ->
          pausarTrailerAntesDeSair()
          aoTrocarAba(novaAba)
        },
        aoTrocarPerfil = {
          pausarTrailerAntesDeSair()
          aoTrocarPerfil()
        },
        aoSair = {
          pausarTrailerAntesDeSair()
          aoSair()
        },
        aoAbrirAtualizacao = aoAbrirAtualizacao
      )

      val specPadraoDetalhe = LocalBringIntoViewSpec.current
      val specDetalheTv = remember(specPadraoDetalhe, ehTv) {
        if (!ehTv) {
          specPadraoDetalhe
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

      val bloquearBringIntoViewDetalheHero = remember(ehTv) {
        object : BringIntoViewResponder {
          override fun calculateRectForParent(localRect: Rect): Rect = localRect
          override suspend fun bringChildIntoView(localRect: () -> Rect?) {
            // Impede auto-rolagem da coluna de detalhes ao navegar pelos botoes do Hero na TV Box.
          }
        }
      }

      CompositionLocalProvider(LocalBringIntoViewSpec provides specDetalheTv) {
      Column(
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(estadoRolagem)
      ) {
        Box(
          Modifier
            .fillMaxWidth()
            .then(if (ehTv) Modifier.bringIntoViewResponder(bloquearBringIntoViewDetalheHero) else Modifier)
            .heightIn(min = alturaHeroMin)
            .background(Color(0xFF070C17))
        ) {
          AsyncImage(
            model = itemAtual.fundo ?: itemAtual.cartaz,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop
          )

          val chave = trailerKey
          if (!chave.isNullOrBlank()) {
            key(chave) {
              TrailerEmbutido(
                videoKey = chave,
                visivel = trailerPronto,
                modifier = Modifier
                  .matchParentSize()
                  .alpha(alphaTrailer),
                aoCriarWebView = { trailerWebView = it },
                aoMudarEstado = { pronto, _, _ ->
                  trailerPronto = pronto
                }
              )
            }
          }

          Box(
            Modifier
              .matchParentSize()
              .background(
                Brush.horizontalGradient(
                  listOf(Color(0xF00B1222), Color(0xB80B1222), Color(0x1F0B1222))
                )
              )
          )
          Box(
            Modifier
              .matchParentSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0x220B1222), Color.Transparent, Cor.bg)
                )
              )
          )

          Column(
            Modifier
              .align(Alignment.CenterStart)
              .padding(
                horizontal = if (compacto) 16.dp else 30.dp,
                vertical = if (compacto) 12.dp else 18.dp
              )
          ) {
            BotaoVoltarCatalogo(
              compacto = compacto,
              modifier = Modifier
                .focusRequester(focoVoltar)
                .onFocusChanged { if (it.hasFocus && ehTv) emRelacionados = false }
                .focusProperties { down = focoAssistir }
                .onPreviewKeyEvent { evento ->
                  if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionUp) {
                    emRelacionados = false
                    escopo.launch { estadoRolagem.animateScrollTo(0) }
                    focarCabecalho?.invoke()
                    true
                  } else {
                    false
                  }
                }
            ) {
              pausarTrailerAntesDeSair()
              aoVoltar()
            }
            Vao(if (compacto) 8 else 12)

            LogoDoTitulo(
              titulo = itemAtual.titulo,
              logoUrl = itemAtual.logo,
              alturaMaxima = if (retrato) 64.dp else if (compacto) 56.dp else 84.dp,
              larguraMaxima = if (retrato) 280.dp else if (compacto) 240.dp else 360.dp,
              tamanhoFonteFallback = if (compacto || retrato) 24.sp else 34.sp,
              modifier = Modifier
                .testTag("detail_title_logo")
                .fillMaxWidth(if (retrato) 0.92f else if (compacto) 0.65f else 0.50f)
            )
            Vao(8)

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (itemAtual.nota != null) {
                Text(
                  "★ ${itemAtual.nota}",
                  color = Cor.warn,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold
                )
                Text("·", color = Cor.muted, fontSize = 13.sp)
              }
              if (itemAtual.ano != null) {
                Text("${itemAtual.ano}", color = Cor.muted, fontSize = 13.sp)
                Text("·", color = Cor.muted, fontSize = 13.sp)
              }
              Text(
                when {
                  itemAtual.tipo == Tipo.FILME -> "Filme"
                  temporadas.size == 1 -> "1 temporada"
                  temporadas.size > 1 -> "${temporadas.size} temporadas"
                  itemAtual.tipo == Tipo.ANIME -> "Animação"
                  else -> "Série"
                },
                color = Cor.muted,
                fontSize = 13.sp
              )
              val cat = itemAtual.categoria
              if (!cat.isNullOrBlank()) {
                Text("·", color = Cor.muted, fontSize = 13.sp)
                Box(
                  Modifier
                    .testTag("detail_category_badge")
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF14243D))
                    .border(1.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                  Text(
                    cat,
                    color = Cor.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                  )
                }
              }
            }

            if (itemAtual.sinopse.isNotEmpty()) {
              Vao(if (compacto) 8 else 12)
              Text(
                itemAtual.sinopse,
                color = Color(0xFFCBD5E1),
                fontSize = if (compacto) 12.5.sp else 14.sp,
                lineHeight = if (compacto) 18.sp else 20.sp,
                maxLines = if (retrato) 5 else if (compacto) 3 else 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(if (retrato) 0.96f else if (compacto) 0.58f else 0.42f)
              )
            }

            Vao(if (compacto) 10 else 14)

            if (item.tipo.ehSerie) {
              // Layout estilo Netflix TV (um botao abaixo do outro):
              // 1) Pilula principal: "▶ Temporada X: EY" (onde a pessoa parou)
              // 2) "Episódios e mais" (abre tela de temporadas + episodios com barra cheia)
              // 3) "+ Minha lista" / "✓ Na minha lista"
              Column(
                verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp),
                modifier = if (retrato) Modifier.fillMaxWidth() else Modifier.widthIn(max = if (compacto) 260.dp else 320.dp)
              ) {
                BotaoPilulaPrincipal(
                  rotulo = "Temporada ${paradaSerie.temporada}: E${paradaSerie.episodio}",
                  progresso = paradaSerie.fracao,
                  compacto = compacto,
                  focoModifier = Modifier
                    .testTag("detail_watch_button")
                    .focusRequester(focoAssistir)
                    .onFocusChanged {
                      assistirFocado = it.hasFocus
                      if (it.hasFocus && ehTv) emRelacionados = false
                    }
                    .focusProperties {
                      up = focoVoltar
                      down = focoEpisodios
                    }
                ) {
                  pausarTrailerAntesDeSair()
                  aoAssistir(paradaSerie.temporada, paradaSerie.episodio, paradaSerie.posicao, false)
                }

                BotaoAcaoListaDetalhe(
                  icone = Icons.Rounded.VideoLibrary,
                  texto = "Episódios e mais",
                  tag = "detail_episodes_button",
                  compacto = compacto,
                  modifier = Modifier
                    .focusRequester(focoEpisodios)
                    .onFocusChanged { if (it.hasFocus && ehTv) emRelacionados = false }
                    .focusProperties {
                      up = focoAssistir
                      down = focoMinhaLista
                    }
                ) {
                  pausarTrailerAntesDeSair()
                  episodiosAbertos = true
                }

                BotaoAcaoListaDetalhe(
                  icone = if (naMinha) Icons.Rounded.Check else Icons.Rounded.Add,
                  texto = if (naMinha) "Na minha lista" else "Minha lista",
                  tag = "detail_mylist_button",
                  compacto = compacto,
                  modifier = Modifier
                    .focusRequester(focoMinhaLista)
                    .onFocusChanged {
                      minhaListaFocada = it.hasFocus
                      if (it.hasFocus && ehTv) emRelacionados = false
                    }
                    .focusProperties {
                      up = focoEpisodios
                      if (parecidos.isNotEmpty()) down = focoPrimeiroRelacionado
                    }
                    .onPreviewKeyEvent { evento ->
                      if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionDown) {
                        if (parecidos.isNotEmpty()) {
                          descerParaRelacionados()
                          true
                        } else {
                          ehTv
                        }
                      } else {
                        false
                      }
                    }
                ) {
                  naMinha = Guardados.virarNaMinha(ctx, itemAtual)
                }
              }
            } else {
              // Mesmo layout vertical das series (um abaixo do outro):
              // 1) Pilula principal: "▶ Continuar assistindo" ou "▶ Assistir"
              // 2) "Assistir do início" (quando ja comecou a ver)
              // 3) "+ Minha lista" / "✓ Na minha lista"
              val temReiniciar = ondeFilme > 0
              Column(
                verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp),
                modifier = if (retrato) Modifier.fillMaxWidth() else Modifier.widthIn(max = if (compacto) 260.dp else 320.dp)
              ) {
                BotaoPilulaPrincipal(
                  rotulo = if (temReiniciar) "Continuar assistindo" else "Assistir",
                  progresso = marcaFilme?.fracao ?: 0f,
                  compacto = compacto,
                  focoModifier = Modifier
                    .testTag("detail_watch_button")
                    .focusRequester(focoAssistir)
                    .onFocusChanged {
                      assistirFocado = it.hasFocus
                      if (it.hasFocus && ehTv) emRelacionados = false
                    }
                    .focusProperties {
                      up = focoVoltar
                      down = if (temReiniciar) focoReiniciar else focoMinhaLista
                    }
                ) {
                  pausarTrailerAntesDeSair()
                  aoAssistir(1, 1, ondeFilme, false)
                }

                if (temReiniciar) {
                  BotaoAcaoListaDetalhe(
                    icone = Icons.Rounded.Replay,
                    texto = "Assistir do início",
                    tag = "detail_restart_button",
                    compacto = compacto,
                    modifier = Modifier
                      .focusRequester(focoReiniciar)
                      .onFocusChanged { if (it.hasFocus && ehTv) emRelacionados = false }
                      .focusProperties {
                        up = focoAssistir
                        down = focoMinhaLista
                      }
                  ) {
                    pausarTrailerAntesDeSair()
                    aoAssistir(1, 1, 0L, true)
                  }
                }

                BotaoAcaoListaDetalhe(
                  icone = if (naMinha) Icons.Rounded.Check else Icons.Rounded.Add,
                  texto = if (naMinha) "Na minha lista" else "Minha lista",
                  tag = "detail_mylist_button",
                  compacto = compacto,
                  modifier = Modifier
                    .focusRequester(focoMinhaLista)
                    .onFocusChanged {
                      minhaListaFocada = it.hasFocus
                      if (it.hasFocus && ehTv) emRelacionados = false
                    }
                    .focusProperties {
                      up = if (temReiniciar) focoReiniciar else focoAssistir
                      if (parecidos.isNotEmpty()) down = focoPrimeiroRelacionado
                    }
                    .onPreviewKeyEvent { evento ->
                      if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionDown) {
                        if (parecidos.isNotEmpty()) {
                          descerParaRelacionados()
                          true
                        } else {
                          ehTv
                        }
                      } else {
                        false
                      }
                    }
                ) {
                  naMinha = Guardados.virarNaMinha(ctx, itemAtual)
                }
              }
            }
          }
        }

        if (parecidos.isNotEmpty()) {
          Column(
            Modifier.padding(
              top = if (compacto) 14.dp else 20.dp,
              bottom = if (!ehTv) 104.dp else 30.dp
            )
          ) {
            Text(
              "Relacionados",
              color = Cor.text,
              fontSize = if (compacto) 15.sp else 18.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(
                start = if (compacto) 14.dp else 24.dp,
                bottom = if (compacto) 8.dp else 12.dp
              )
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides specPadraoDetalhe) {
              LazyRow(
                state = estadoRelacionados,
                contentPadding = PaddingValues(horizontal = if (compacto) 14.dp else 24.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp),
                modifier = Modifier
                  .onFocusChanged { estado ->
                    relacionadoFocado = estado.hasFocus
                    if (estado.hasFocus) {
                      emRelacionados = true
                      escopo.launch { estadoRolagem.animateScrollTo(estadoRolagem.maxValue) }
                    }
                  }
                  .onPreviewKeyEvent { evento ->
                    if (evento.type == KeyEventType.KeyDown) {
                      when (evento.key) {
                        Key.DirectionUp -> {
                          subirParaMinhaLista()
                          true
                        }
                        Key.DirectionDown -> true
                        else -> false
                      }
                    } else {
                      false
                    }
                  }
              ) {
                itemsIndexed(parecidos) { idx, p ->
                  Cartaz(
                    item = p,
                    largura = larguraCard,
                    modifier = if (idx == 0) Modifier.focusRequester(focoPrimeiroRelacionado) else Modifier
                  ) {
                    pausarTrailerAntesDeSair()
                    aoAbrirOutro(p)
                  }
                }
              }
            }
          }
        } else if (!ehTv) {
          Spacer(Modifier.height(104.dp))
        }
      }
      }
    }

    if (!ehTv) {
      BarraInferiorSmartphone(
        abaSelecionada = abaAtual,
        buscaAberta = false,
        naGrade = false,
        emDetalhe = true,
        aoIrInicio = {
          pausarTrailerAntesDeSair()
          aoTrocarAba(0)
        },
        aoAbrirCatalogoShorts = {
          pausarTrailerAntesDeSair()
          aoTrocarAba(ABA_SHORTS)
        },
        aoAbrirBusca = {
          pausarTrailerAntesDeSair()
          aoAbrirBusca()
        },
        aoAbrirMinha = {
          pausarTrailerAntesDeSair()
          aoTrocarAba(ABA_MINHA)
        },
        modifier = Modifier.align(Alignment.BottomCenter)
      )
    }
  }
}

/**
 * Pilula principal da tela de informacoes (filmes e series), estilo Netflix TV.
 */
@Composable
private fun BotaoPilulaPrincipal(
  rotulo: String,
  progresso: Float,
  compacto: Boolean,
  focoModifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(999.dp)

  Column(Modifier.fillMaxWidth()) {
    Row(
      focoModifier
        .fillMaxWidth()
        .clip(forma)
        .background(if (destaque) Color.White else Cor.accent)
        .border(
          width = if (destaque) 2.5.dp else 0.dp,
          color = if (destaque) Cor.accent else Color.Transparent,
          shape = forma
        )
        .hoverable(interactionSource = fonte)
        .focusable(interactionSource = fonte)
        .clickable(interactionSource = fonte, indication = null) { aoTocar() }
        .padding(
          horizontal = if (compacto) 16.dp else 20.dp,
          vertical = if (compacto) 9.dp else 11.dp
        ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = Icons.Rounded.PlayArrow,
        contentDescription = null,
        tint = Color(0xFF06101F),
        modifier = Modifier.size(if (compacto) 20.dp else 24.dp)
      )
      Text(
        rotulo,
        color = Color(0xFF06101F),
        fontSize = if (compacto) 13.5.sp else 15.5.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    if (progresso > 0.02f && progresso < 0.95f) {
      Spacer(Modifier.height(5.dp))
      Box(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp)
          .height(3.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(Color(0x55FFFFFF))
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

/**
 * Linha de acao abaixo do botao principal da serie ("Episódios e mais", "Minha lista").
 */
@Composable
private fun BotaoAcaoListaDetalhe(
  icone: ImageVector,
  texto: String,
  tag: String,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(999.dp)

  Row(
    modifier
      .fillMaxWidth()
      .testTag(tag)
      .clip(forma)
      .background(if (destaque) Color.White else Color(0x660F172A))
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Cor.accent else Color(0x26FFFFFF),
        shape = forma
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 14.dp else 18.dp,
        vertical = if (compacto) 8.dp else 10.dp
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(
      imageVector = icone,
      contentDescription = null,
      tint = if (destaque) Color(0xFF06101F) else Color(0xFFE2E8F0),
      modifier = Modifier.size(if (compacto) 17.dp else 20.dp)
    )
    Text(
      texto,
      color = if (destaque) Color(0xFF06101F) else Color(0xFFE2E8F0),
      fontSize = if (compacto) 13.sp else 14.5.sp,
      fontWeight = if (destaque) FontWeight.Bold else FontWeight.SemiBold,
      maxLines = 1
    )
  }
}

@Composable
private fun BotaoVoltarCatalogo(
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)
  Box(
    modifier
      .testTag("detail_back_button")
      .clip(forma)
      .background(if (destaque) Cor.line else Color(0xAA0F172A))
      .border(1.dp, if (destaque) Cor.accent else Cor.lineSoft, forma)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 10.dp else 14.dp,
        vertical = if (compacto) 6.dp else 8.dp
      )
  ) {
    Text(
      "← Voltar ao catálogo",
      color = if (destaque) Cor.text else Color(0xFFCBD5E1),
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = FontWeight.Medium
    )
  }
}
