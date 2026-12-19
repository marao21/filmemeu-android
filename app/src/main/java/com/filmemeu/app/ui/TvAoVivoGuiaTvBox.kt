package com.filmemeu.app.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.CanalTv
import com.filmemeu.app.data.FontePlaylistTv
import com.filmemeu.app.data.Iptv
import com.filmemeu.app.net.Http
import com.filmemeu.app.player.AbrConfig
import com.filmemeu.app.player.OkHttpDataSource
import com.filmemeu.app.player.PoliticaErroCarga
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private val GuiaBgEscuro = Color(0xFF070A10)
private val GuiaLinhaBgA = Color(0xFF0B0F18)
private val GuiaLinhaBgB = Color(0xFF0E131F)
private val GuiaDivisor = Color(0xFF1C2436)
private val GuiaAzulAtivo = Color(0xFF2563EB)
private val GuiaCanalAtivo = Color(0xFF152238)

/**
 * Guia de TV estilo TV Box (EPG + previa ao vivo em 16:9 + lista de canais com 2 acoes:
 * Adicionar aos favoritos e Dar play).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun GuiaTvBoxIptv(
  fontes: List<FontePlaylistTv>,
  fonteAtiva: FontePlaylistTv?,
  canais: List<CanalTv>,
  canaisFiltrados: List<CanalTv>,
  categorias: List<String>,
  categoriaSelecionada: String,
  buscaCanal: String,
  carregando: Boolean,
  erro: String?,
  ehAdmin: Boolean,
  haListasOcultas: Boolean,
  ativo: Boolean,
  compacto: Boolean,
  acessoLiberado: Boolean = true,
  canalEhFavorito: (CanalTv) -> Boolean,
  aoSelecionarFonte: (FontePlaylistTv) -> Unit,
  aoSelecionarCategoria: (String) -> Unit,
  aoMudarBusca: (String) -> Unit,
  aoAbrirCanal: (CanalTv) -> Unit,
  aoAlternarFavorito: (CanalTv) -> Unit,
  aoAtualizar: () -> Unit,
  aoAbrirGerenciarListas: () -> Unit,
  aoRestaurarPadrao: () -> Unit,
  aoSubirParaCabecalho: () -> Unit,
  aoRegistrarFocarPrimeiroItem: ((() -> Unit)?) -> Unit,
  anuncioTv: AnuncioSistema? = null
) {
  val escopo = rememberCoroutineScope()
  val inputMode = LocalInputModeManager.current
  val listState = rememberLazyListState()
  val paddingH = if (compacto) 16.dp else 24.dp

  var indiceSelecionado by remember(fonteAtiva?.chave, categoriaSelecionada, buscaCanal) {
    mutableIntStateOf(0)
  }
  var mostrarSeletorLista by remember { mutableStateOf(false) }

  LaunchedEffect(canaisFiltrados.size) {
    if (canaisFiltrados.isEmpty()) {
      indiceSelecionado = 0
    } else if (indiceSelecionado > canaisFiltrados.lastIndex) {
      indiceSelecionado = 0
    }
  }

  val canalSelecionado = canaisFiltrados.getOrNull(indiceSelecionado)

  val focoSeletorLista = remember { FocusRequester() }
  val focoBuscaTv = remember { FocusRequester() }
  val focoGerenciarListas = remember { FocusRequester() }
  val focoAtualizar = remember { FocusRequester() }
  val focoPrimeiraCategoria = remember { FocusRequester() }
  val focoHeroPlay = remember { FocusRequester() }
  val focoHeroFav = remember { FocusRequester() }
  val focosCanais = remember { mutableMapOf<Int, FocusRequester>() }

  fun focoDoCanal(idx: Int): FocusRequester = focosCanais.getOrPut(idx) { FocusRequester() }

  fun focarTopoGuia() {
    val focou = runCatching { focoSeletorLista.requestFocus(); true }.getOrDefault(false)
    if (!focou) {
      runCatching { focoAtualizar.requestFocus() }
    }
  }

  fun focarAbaixoCabecalhoGuia() {
    when {
      fonteAtiva != null && categorias.size > 1 -> runCatching { focoPrimeiraCategoria.requestFocus() }
      canalSelecionado != null -> runCatching { focoHeroPlay.requestFocus() }
      canaisFiltrados.isNotEmpty() -> runCatching { focoDoCanal(0).requestFocus() }
      else -> Unit
    }
  }

  fun focarHeroOuLista() {
    when {
      canalSelecionado != null -> runCatching { focoHeroPlay.requestFocus() }
      canaisFiltrados.isNotEmpty() -> {
        escopo.launch {
          listState.scrollToItem(0)
          delay(24)
          runCatching { focoDoCanal(0).requestFocus() }
        }
      }
      else -> Unit
    }
  }

  fun focarCanalNaLista(indiceAlvo: Int) {
    if (canaisFiltrados.isEmpty()) return
    val idx = indiceAlvo.coerceIn(0, canaisFiltrados.lastIndex)
    indiceSelecionado = idx
    val focouDireto = runCatching { focoDoCanal(idx).requestFocus(); true }.getOrDefault(false)
    if (!focouDireto) {
      escopo.launch {
        listState.animateScrollToItem(idx)
        delay(28)
        runCatching { focoDoCanal(idx).requestFocus() }
      }
    }
  }

  LaunchedEffect(ativo, fonteAtiva?.chave, canaisFiltrados.size, ehAdmin) {
    aoRegistrarFocarPrimeiroItem {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      when {
        canaisFiltrados.isNotEmpty() -> focarCanalNaLista(indiceSelecionado)
        fontes.isNotEmpty() -> focarTopoGuia()
        else -> runCatching { focoAtualizar.requestFocus() }
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(GuiaBgEscuro)
  ) {
    Column(
      Modifier
        .fillMaxSize()
        .padding(top = 6.dp)
    ) {
      // Cabecalho estilo TV Guide com seletor de playlist e contagem de canais
      Row(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "TV Guide",
          color = Color.White,
          fontSize = if (compacto) 20.sp else 23.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )

        SeletorPlaylistTvGuide(
          rotulo = fonteAtiva?.rotulo ?: "Selecionar lista",
          quantidade = when {
            fonteAtiva == null -> 0
            carregando && canais.isEmpty() -> 0
            else -> canaisFiltrados.size
          },
          focoSeletor = focoSeletorLista,
          modifier = Modifier.weight(1f, fill = false),
          aoSubir = aoSubirParaCabecalho,
          aoDescer = { focarAbaixoCabecalhoGuia() },
          aoTocar = { mostrarSeletorLista = true }
        )

        Spacer(Modifier.weight(1f))

        if (fonteAtiva != null) {
          CampoBuscaTv(
            valor = buscaCanal,
            aoMudar = aoMudarBusca,
            focoCampo = focoBuscaTv,
            aoSubir = aoSubirParaCabecalho,
            aoDescer = { focarAbaixoCabecalhoGuia() },
            aoEsquerda = { runCatching { focoSeletorLista.requestFocus() } },
            aoDireita = {
              if (ehAdmin) {
                runCatching { focoGerenciarListas.requestFocus() }
              } else {
                runCatching { focoAtualizar.requestFocus() }
              }
            },
            modifier = Modifier.width(230.dp)
          )
        }

        if (ehAdmin) {
          BotaoGerenciarListasTv(
            compacto = true,
            focoBotao = focoGerenciarListas,
            aoTocar = aoAbrirGerenciarListas,
            aoSubir = aoSubirParaCabecalho,
            aoDescer = { focarAbaixoCabecalhoGuia() }
          )
        }

        BotaoAtualizarTv(
          carregando = carregando || fonteAtiva == null,
          focoBotao = focoAtualizar,
          aoTocar = aoAtualizar,
          aoSubir = aoSubirParaCabecalho,
          aoDescer = { focarAbaixoCabecalhoGuia() }
        )
      }

      // Faixa enxuta de categorias (inclui Favoritos) para troca rapida no controle
      if (fonteAtiva != null && categorias.size > 1) {
        Spacer(Modifier.height(8.dp))
        LazyRow(
          contentPadding = PaddingValues(horizontal = paddingH),
          horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          itemsIndexed(categorias, key = { _, cat -> cat }) { catIdx, cat ->
            PilulaTvFiltro(
              texto = cat,
              selecionada = categoriaSelecionada == cat,
              compacta = true,
              corIndicador = when (cat) {
                "Todos" -> null
                "Favoritos" -> Cor.warn
                else -> corCategoriaTv(cat)
              },
              tag = "tv_guide_category_${cat.lowercase()}",
              modifier = if (catIdx == 0) Modifier.focusRequester(focoPrimeiraCategoria) else Modifier,
              aoSubir = { focarTopoGuia() },
              aoDescer = { focarHeroOuLista() }
            ) {
              aoSelecionarCategoria(cat)
              escopo.launch { listState.scrollToItem(0) }
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      if (anuncioTv != null) {
        FaixaAnuncioTv(
          anuncio = anuncioTv,
          compacto = compacto,
          modifier = Modifier.padding(horizontal = paddingH)
        )
        Spacer(Modifier.height(8.dp))
      }

      val ativa = fonteAtiva
      when {
        ativa == null -> {
          Column(
            Modifier
              .fillMaxSize()
              .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = if (ehAdmin) "Nenhuma lista de TV adicionada." else "Nenhuma lista de TV disponível no momento.",
              color = Cor.text,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            if (ehAdmin) {
              Spacer(Modifier.height(6.dp))
              Text(
                text = "Adicione um link M3U/M3U8 ou restaure as listas padrão.",
                color = Cor.muted,
                fontSize = 13.sp
              )
              Spacer(Modifier.height(16.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Botao(
                  texto = "+ Adicionar lista",
                  jeito = Jeito.PRIMARIO,
                  modifier = Modifier.testTag("tv_empty_add_playlist_button")
                ) {
                  aoAbrirGerenciarListas()
                }
                if (haListasOcultas) {
                  Botao(
                    texto = "Restaurar padrão",
                    jeito = Jeito.COMUM,
                    modifier = Modifier.testTag("tv_restore_defaults_empty_button")
                  ) {
                    aoRestaurarPadrao()
                  }
                }
              }
            }
          }
        }
        carregando && canais.isEmpty() -> {
          Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Rodinha()
            Spacer(Modifier.height(12.dp))
            Text(
              text = "Carregando guia de ${ativa.rotulo}...",
              color = Cor.muted,
              fontSize = 13.sp
            )
          }
        }
        erro != null && canais.isEmpty() -> {
          Column(
            Modifier
              .fillMaxSize()
              .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = erro,
              color = Cor.danger,
              fontSize = 14.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Botao(
                texto = "Tentar novamente",
                jeito = Jeito.PRIMARIO,
                modifier = Modifier.testTag("tv_retry_button")
              ) {
                aoAtualizar()
              }
              if (ehAdmin) {
                Botao(
                  texto = "Gerenciar listas",
                  jeito = Jeito.COMUM,
                  modifier = Modifier.testTag("tv_error_manage_playlists_button")
                ) {
                  aoAbrirGerenciarListas()
                }
              }
            }
          }
        }
        canaisFiltrados.isEmpty() -> {
          Column(
            Modifier
              .fillMaxSize()
              .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.Rounded.SearchOff,
              contentDescription = null,
              tint = Cor.muted,
              modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
              text = "Nenhum canal encontrado com esse filtro.",
              color = Cor.muted,
              fontSize = 14.sp
            )
            if (buscaCanal.isNotBlank() || categoriaSelecionada != "Todos") {
              Spacer(Modifier.height(12.dp))
              Botao(
                texto = "Limpar filtros",
                jeito = Jeito.COMUM,
                pequeno = true
              ) {
                aoMudarBusca("")
                aoSelecionarCategoria("Todos")
              }
            }
          }
        }
        else -> {
          val canalHero = canalSelecionado ?: canaisFiltrados.first()
          val ehFavHero = canalEhFavorito(canalHero)

          // Hero com previa de video ao vivo 16:9 a esquerda + detalhes e 2 botoes (Dar play / Favoritos) a direita
          HeroPreviaCanalTvGuide(
            canal = canalHero,
            numeroCanal = indiceSelecionado + 1,
            nomeLista = ativa.rotulo,
            favorito = ehFavHero,
            previewAtivo = ativo && !mostrarSeletorLista && acessoLiberado,
            previewBloqueado = !acessoLiberado,
            paddingH = paddingH,
            focoPlay = focoHeroPlay,
            focoFavorito = focoHeroFav,
            aoSubir = {
              if (categorias.size > 1) {
                runCatching { focoPrimeiraCategoria.requestFocus() }
              } else {
                focarTopoGuia()
              }
            },
            aoDescer = { focarCanalNaLista(indiceSelecionado) },
            aoDarPlay = { aoAbrirCanal(canalHero) },
            aoAlternarFavorito = { aoAlternarFavorito(canalHero) }
          )

          Spacer(Modifier.height(10.dp))

          // Barra divisoria do guia (espelhando o cabecalho da grade EPG)
          Box(
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF0C1018))
              .border(1.dp, GuiaDivisor)
          ) {
            Row(
              Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = paddingH),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                Modifier.weight(0.42f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text(
                  text = "${ativa.rotulo} · ${canaisFiltrados.size} canais",
                  color = Color(0xFFCBD5E1),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Box(
                Modifier
                  .width(1.5.dp)
                  .fillMaxHeight()
                  .background(Color(0xFFEF4444))
              )
              Row(
                Modifier
                  .weight(0.58f)
                  .padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  PontoAoVivoPulsante(tamanho = 6.dp)
                  Text(
                    text = "Ao Vivo · $categoriaSelecionada",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
                Text(
                  text = "Favoritos e Player em cada canal",
                  color = Color(0xFF94A3B8),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Medium
                )
              }
            }
          }

          // Lista de canais estilo TV Guide com 2 botoes (Adicionar aos favoritos + Dar play)
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("tv_guide_channels_list")
          ) {
            itemsIndexed(
              items = canaisFiltrados,
              key = { idx, c -> "${c.url}#$idx" }
            ) { idx, canal ->
              LinhaCanalTvGuide(
                canal = canal,
                numeroCanal = idx + 1,
                selecionado = idx == indiceSelecionado,
                favorito = canalEhFavorito(canal),
                alternateBg = idx % 2 == 1,
                paddingH = paddingH,
                focoLinha = focoDoCanal(idx),
                aoFocarOuPassar = { indiceSelecionado = idx },
                aoSubir = {
                  if (idx > 0) {
                    focarCanalNaLista(idx - 1)
                  } else {
                    runCatching { focoHeroPlay.requestFocus() }
                  }
                },
                aoDescer = {
                  if (idx < canaisFiltrados.lastIndex) {
                    focarCanalNaLista(idx + 1)
                  }
                },
                aoDarPlay = { aoAbrirCanal(canal) },
                aoAlternarFavorito = { aoAlternarFavorito(canal) }
              )
            }
          }
        }
      }
    }

    if (mostrarSeletorLista) {
      ModalSelecionarPlaylistTvGuide(
        fontes = fontes,
        fonteAtiva = fonteAtiva,
        ehAdmin = ehAdmin,
        aoSelecionar = { fonte ->
          mostrarSeletorLista = false
          aoSelecionarFonte(fonte)
        },
        aoAbrirGerenciar = {
          mostrarSeletorLista = false
          aoAbrirGerenciarListas()
        },
        aoFechar = { mostrarSeletorLista = false }
      )
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SeletorPlaylistTvGuide(
  rotulo: String,
  quantidade: Int,
  focoSeletor: FocusRequester,
  modifier: Modifier = Modifier,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  Row(
    modifier = modifier
      .testTag("tv_guide_playlist_selector")
      .heightIn(min = 48.dp)
      .widthIn(min = 240.dp, max = 380.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (destaque) Color.White else Color(0xFF151C2A))
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Color(0xFF28344B),
        shape = RoundedCornerShape(10.dp)
      )
      .focusRequester(focoSeletor)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key) {
          Key.DirectionUp -> {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoSubir()
            true
          }
          Key.DirectionDown -> {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            aoDescer()
            true
          }
          else -> false
        }
      }
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) {
        if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
        aoTocar()
      }
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
      contentDescription = "Selecionar lista de TV",
      tint = if (destaque) Cor.bg else Color(0xFF94A3B8),
      modifier = Modifier.size(18.dp)
    )
    Text(
      text = rotulo.uppercase(),
      color = if (destaque) Cor.bg else Color.White,
      fontSize = 13.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = quantidade.toString(),
      color = if (destaque) Color(0xFF334155) else Color(0xFF94A3B8),
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold
    )
    Icon(
      imageVector = Icons.Rounded.KeyboardArrowDown,
      contentDescription = null,
      tint = if (destaque) Cor.bg else Color(0xFF94A3B8),
      modifier = Modifier.size(18.dp)
    )
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HeroPreviaCanalTvGuide(
  canal: CanalTv,
  numeroCanal: Int,
  nomeLista: String,
  favorito: Boolean,
  previewAtivo: Boolean,
  previewBloqueado: Boolean = false,
  paddingH: androidx.compose.ui.unit.Dp,
  focoPlay: FocusRequester,
  focoFavorito: FocusRequester,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoDarPlay: () -> Unit,
  aoAlternarFavorito: () -> Unit
) {
  val corCat = corCategoriaTv(canal.categoria)
  val numeroStr = numeroCanal.toString().padStart(2, '0')
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  Row(
    Modifier
      .fillMaxWidth()
      .padding(horizontal = paddingH),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(18.dp)
  ) {
    // Janela 16:9 com previa ao vivo do canal selecionado
    Box(
      Modifier
        .width(274.dp)
        .aspectRatio(16f / 9f)
        .clip(RoundedCornerShape(8.dp))
        .background(Color.Black)
        .border(1.dp, Color(0xFF28344B), RoundedCornerShape(8.dp))
        .clickable { aoDarPlay() }
    ) {
      PreviewCanalTvAoVivo(
        canal = canal,
        ativo = previewAtivo,
        corDestaque = corCat,
        modifier = Modifier.fillMaxSize()
      )

      if (previewBloqueado) {
        Box(
          Modifier
            .fillMaxSize()
            .background(Color(0xBB020617)),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Ative a conta para assistir",
            color = Color(0xFFE2E8F0),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      Row(
        Modifier
          .align(Alignment.TopStart)
          .padding(8.dp)
          .clip(raioPilula)
          .background(Color(0xB3090A0F))
          .border(1.dp, Color(0x44FFFFFF), raioPilula)
          .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        PontoAoVivoPulsante(tamanho = 6.dp)
        Text(
          text = "AO VIVO · $numeroStr",
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.5.sp
        )
      }
    }

    // Coluna de informacoes + barra de sinal + 2 botoes principais (Dar play e Adicionar aos favoritos)
    Column(
      Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = "$numeroStr · ${canal.nome.uppercase()}",
          color = Color(0xFF94A3B8),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
        if (canal.alternativas.size > 1) {
          Row(
            Modifier
              .clip(raioPilula)
              .background(corCat.copy(alpha = 0.18f))
              .border(1.dp, corCat.copy(alpha = 0.45f), raioPilula)
              .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.SignalCellularAlt,
              contentDescription = null,
              tint = corCat,
              modifier = Modifier.size(11.dp)
            )
            Text(
              text = "${canal.alternativas.size} links",
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      Text(
        text = canal.nome,
        color = Color.White,
        fontSize = 20.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      Text(
        text = "Ao Vivo · $nomeLista · ${canal.categoria}",
        color = Color(0xFFCBD5E1),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      // Barra azul caracteristica do TV Guide
      Row(
        Modifier
          .fillMaxWidth(0.75f)
          .height(3.5.dp)
          .clip(raioPilula)
          .background(Color(0xFF1E293B))
      ) {
        Box(
          Modifier
            .fillMaxWidth(0.72f)
            .fillMaxHeight()
            .background(GuiaAzulAtivo)
        )
      }

      Spacer(Modifier.height(2.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        val fontePlay = remember { MutableInteractionSource() }
        val playFocado by fontePlay.collectIsFocusedAsState()
        val playHovered by fontePlay.collectIsHoveredAsState()
        val playDestaque = playFocado || playHovered

        Row(
          Modifier
            .testTag("tv_guide_hero_play")
            .semantics { contentDescription = "Dar play em ${canal.nome}" }
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (playDestaque) Color.White else GuiaAzulAtivo)
            .border(
              width = if (playDestaque) 2.5.dp else 1.dp,
              color = if (playDestaque) Color.White else Color(0xFF60A5FA),
              shape = RoundedCornerShape(10.dp)
            )
            .focusRequester(focoPlay)
            .hoverable(interactionSource = fontePlay)
            .focusable(interactionSource = fontePlay)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when (ev.key) {
                Key.DirectionUp -> {
                  runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                  aoSubir()
                  true
                }
                Key.DirectionDown -> {
                  runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                  aoDescer()
                  true
                }
                Key.DirectionRight -> {
                  runCatching { focoFavorito.requestFocus() }
                  true
                }
                else -> false
              }
            }
            .aoConfirmarTecla(aoConfirmar = aoDarPlay)
            .clickable(interactionSource = fontePlay, indication = null) {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              aoDarPlay()
            }
            .padding(horizontal = 18.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = if (playDestaque) Cor.bg else Color.White,
            modifier = Modifier.size(19.dp)
          )
          Text(
            text = "Dar play",
            color = if (playDestaque) Cor.bg else Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }

        val fonteFav = remember { MutableInteractionSource() }
        val favFocado by fonteFav.collectIsFocusedAsState()
        val favHovered by fonteFav.collectIsHoveredAsState()
        val favDestaque = favFocado || favHovered

        Row(
          Modifier
            .testTag("tv_guide_hero_favorite")
            .semantics {
              contentDescription = if (favorito) "Remover ${canal.nome} dos favoritos" else "Adicionar ${canal.nome} aos favoritos"
            }
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
              when {
                favDestaque -> Color.White
                favorito -> Color(0x33FBBF24)
                else -> Color(0xFF161E30)
              }
            )
            .border(
              width = if (favDestaque) 2.5.dp else 1.dp,
              color = when {
                favDestaque -> Color.White
                favorito -> Cor.warn.copy(alpha = 0.7f)
                else -> Color(0xFF2D3952)
              },
              shape = RoundedCornerShape(10.dp)
            )
            .focusRequester(focoFavorito)
            .hoverable(interactionSource = fonteFav)
            .focusable(interactionSource = fonteFav)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when (ev.key) {
                Key.DirectionUp -> {
                  runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                  aoSubir()
                  true
                }
                Key.DirectionDown -> {
                  runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                  aoDescer()
                  true
                }
                Key.DirectionLeft -> {
                  runCatching { focoPlay.requestFocus() }
                  true
                }
                else -> false
              }
            }
            .aoConfirmarTecla(aoConfirmar = aoAlternarFavorito)
            .clickable(interactionSource = fonteFav, indication = null) {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              aoAlternarFavorito()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          Icon(
            imageVector = if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = null,
            tint = when {
              favDestaque -> Cor.bg
              favorito -> Cor.warn
              else -> Color(0xFFE2E8F0)
            },
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = if (favorito) "Nos favoritos" else "Adicionar aos favoritos",
            color = when {
              favDestaque -> Cor.bg
              favorito -> Color(0xFFFDE68A)
              else -> Color(0xFFE2E8F0)
            },
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LinhaCanalTvGuide(
  canal: CanalTv,
  numeroCanal: Int,
  selecionado: Boolean,
  favorito: Boolean,
  alternateBg: Boolean,
  paddingH: androidx.compose.ui.unit.Dp,
  focoLinha: FocusRequester,
  aoFocarOuPassar: () -> Unit,
  aoSubir: () -> Unit,
  aoDescer: () -> Unit,
  aoDarPlay: () -> Unit,
  aoAlternarFavorito: () -> Unit
) {
  val corCat = corCategoriaTv(canal.categoria)
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current
  val numeroStr = numeroCanal.toString().padStart(2, '0')

  val fonteCanal = remember { MutableInteractionSource() }
  val canalFocado by fonteCanal.collectIsFocusedAsState()
  val canalHovered by fonteCanal.collectIsHoveredAsState()

  val fonteFav = remember { MutableInteractionSource() }
  val favFocado by fonteFav.collectIsFocusedAsState()
  val favHovered by fonteFav.collectIsHoveredAsState()

  val fontePlay = remember { MutableInteractionSource() }
  val playFocado by fontePlay.collectIsFocusedAsState()
  val playHovered by fontePlay.collectIsHoveredAsState()

  val focoFav = remember { FocusRequester() }
  val focoPlay = remember { FocusRequester() }

  val destaqueLinha = selecionado || canalFocado || canalHovered || favFocado || favHovered || playFocado || playHovered
  val favDestaque = favFocado || favHovered
  val playDestaque = playFocado || playHovered

  Column(Modifier.fillMaxWidth()) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(62.dp)
        .pointerInput(canal.id, numeroCanal) {
          awaitPointerEventScope {
            while (true) {
              val ev = awaitPointerEvent()
              if (ev.type == PointerEventType.Enter || ev.type == PointerEventType.Move) {
                aoFocarOuPassar()
              }
            }
          }
        }
    ) {
      // Coluna esquerda: Logo + Numero + Nome do canal + ponto ao vivo
      Row(
        Modifier
          .weight(0.42f)
          .fillMaxHeight()
          .background(
            when {
              destaqueLinha -> GuiaCanalAtivo
              alternateBg -> GuiaLinhaBgB
              else -> GuiaLinhaBgA
            }
          )
          .border(
            width = if (canalFocado) 2.dp else 0.dp,
            color = if (canalFocado) Color.White else Color.Transparent
          )
          .focusRequester(focoLinha)
          .onFocusChanged { st ->
            if (st.isFocused) aoFocarOuPassar()
          }
          .hoverable(interactionSource = fonteCanal)
          .focusable(interactionSource = fonteCanal)
          .onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (ev.key) {
              Key.DirectionUp -> {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoSubir()
                true
              }
              Key.DirectionDown -> {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                aoDescer()
                true
              }
              Key.DirectionRight -> {
                runCatching {
                  inputMode.requestInputMode(InputMode.Keyboard)
                  focoFav.requestFocus()
                }
                true
              }
              else -> false
            }
          }
          .aoConfirmarTecla(aoConfirmar = aoDarPlay)
          .clickable(interactionSource = fonteCanal, indication = null) {
            if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
            aoFocarOuPassar()
            aoDarPlay()
          }
          .padding(start = paddingH, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        EmblemaLogoCanalTv(
          canal = canal,
          corDestaque = corCat,
          largura = 40.dp,
          altura = 28.dp,
          raioBorda = 6.dp
        )

        Text(
          text = numeroStr,
          color = if (destaqueLinha) Color.White else Color(0xFF94A3B8),
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )

        Text(
          text = canal.nome,
          color = if (destaqueLinha) Color.White else Color(0xFFE2E8F0),
          fontSize = 14.sp,
          fontWeight = if (destaqueLinha) FontWeight.ExtraBold else FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )

        if (destaqueLinha) {
          PontoAoVivoPulsante(tamanho = 6.dp)
        } else if (favorito) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = "Canal favorito",
            tint = Cor.warn,
            modifier = Modifier.size(15.dp)
          )
        }
      }

      Box(
        Modifier
          .width(1.dp)
          .fillMaxHeight()
          .background(GuiaDivisor)
      )

      // Coluna direita: destaque azul TV Guide + os 2 botoes (Adicionar aos favoritos e Dar play)
      Row(
        Modifier
          .weight(0.58f)
          .fillMaxHeight()
          .background(
            when {
              destaqueLinha -> GuiaAzulAtivo
              alternateBg -> GuiaLinhaBgB
              else -> GuiaLinhaBgA
            }
          )
          .padding(start = 14.dp, end = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          Modifier
            .weight(1f)
            .padding(end = 10.dp),
          verticalArrangement = Arrangement.Center
        ) {
          Text(
            text = if (destaqueLinha) "Ao Vivo · ${canal.nome}" else "Ao Vivo · ${canal.categoria}",
            color = if (destaqueLinha) Color.White else Color(0xFFCBD5E1),
            fontSize = 13.5.sp,
            fontWeight = if (destaqueLinha) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (destaqueLinha || canal.alternativas.size > 1) {
            Text(
              text = buildString {
                append(canal.categoria)
                if (canal.alternativas.size > 1) append(" · ${canal.alternativas.size} links")
              },
              color = if (destaqueLinha) Color(0xFFDBEAFE) else Color(0xFF64748B),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (destaqueLinha) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Botao 1: Adicionar aos favoritos
            Row(
              Modifier
                .testTag("tv_guide_row_fav_$numeroCanal")
                .semantics {
                  contentDescription = if (favorito) "Remover ${canal.nome} dos favoritos" else "Adicionar ${canal.nome} aos favoritos"
                }
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                  when {
                    favDestaque -> Color.White
                    favorito -> Color(0xFF0F172A)
                    else -> Color(0x33090A0F)
                  }
                )
                .border(
                  width = if (favDestaque) 2.dp else 1.dp,
                  color = when {
                    favDestaque -> Color.White
                    favorito -> Cor.warn
                    else -> Color(0x88FFFFFF)
                  },
                  shape = RoundedCornerShape(8.dp)
                )
                .focusRequester(focoFav)
                .onFocusChanged { st ->
                  if (st.isFocused) aoFocarOuPassar()
                }
                .hoverable(interactionSource = fonteFav)
                .focusable(interactionSource = fonteFav)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionLeft -> {
                      runCatching { focoLinha.requestFocus() }
                      true
                    }
                    Key.DirectionRight -> {
                      runCatching { focoPlay.requestFocus() }
                      true
                    }
                    Key.DirectionUp -> {
                      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                      aoSubir()
                      true
                    }
                    Key.DirectionDown -> {
                      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                      aoDescer()
                      true
                    }
                    else -> false
                  }
                }
                .aoConfirmarTecla(aoConfirmar = aoAlternarFavorito)
                .clickable(interactionSource = fonteFav, indication = null) {
                  if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
                  aoAlternarFavorito()
                }
                .padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = when {
                  favDestaque -> Cor.bg
                  favorito -> Cor.warn
                  else -> Color.White
                },
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = if (favorito) "Nos favoritos" else "Adicionar aos favoritos",
                color = if (favDestaque) Cor.bg else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }

            // Botao 2: Dar play
            Row(
              Modifier
                .testTag("tv_guide_row_play_$numeroCanal")
                .semantics { contentDescription = "Dar play em ${canal.nome}" }
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (playDestaque) Color.White else Color(0xFF0F172A))
                .border(
                  width = if (playDestaque) 2.dp else 1.dp,
                  color = if (playDestaque) Color.White else Color(0xAAFFFFFF),
                  shape = RoundedCornerShape(8.dp)
                )
                .focusRequester(focoPlay)
                .onFocusChanged { st ->
                  if (st.isFocused) aoFocarOuPassar()
                }
                .hoverable(interactionSource = fontePlay)
                .focusable(interactionSource = fontePlay)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionLeft -> {
                      runCatching { focoFav.requestFocus() }
                      true
                    }
                    Key.DirectionUp -> {
                      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                      aoSubir()
                      true
                    }
                    Key.DirectionDown -> {
                      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                      aoDescer()
                      true
                    }
                    else -> false
                  }
                }
                .aoConfirmarTecla(aoConfirmar = aoDarPlay)
                .clickable(interactionSource = fontePlay, indication = null) {
                  if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
                  aoDarPlay()
                }
                .padding(horizontal = 13.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (playDestaque) Cor.bg else Color.White,
                modifier = Modifier.size(17.dp)
              )
              Text(
                text = "Dar play",
                color = if (playDestaque) Cor.bg else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
              )
            }
          }
        }
      }
    }

    Box(
      Modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(GuiaDivisor)
    )
  }
}

/**
 * Reprodutor compacto de previa ao vivo em 16:9 no topo do TV Guide.
 * Usa o mesmo OkHttpDataSource com cabecalhos do canal, troca suave com debounce
 * e pausa automaticamente quando o usuario abre o player em tela cheia ou sai da aba.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PreviewCanalTvAoVivo(
  canal: CanalTv,
  ativo: Boolean,
  corDestaque: Color,
  modifier: Modifier = Modifier
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val refererRef = remember { AtomicReference<String?>(canal.referer) }
  val userAgentRef = remember { AtomicReference<String?>(canal.userAgent) }
  var lifecycleResumido by remember { mutableStateOf(true) }
  var videoRenderizado by remember { mutableStateOf(false) }
  var previaFalhou by remember { mutableStateOf(false) }
  var tentativaAlternativa by remember { mutableIntStateOf(0) }

  val alternativas = remember(canal.id, canal.url, canal.alternativas) {
    Iptv.alternativasParaCanal(canal)
  }

  val player = remember {
    val fabricaHttp = OkHttpDataSource.Factory(Http.clienteVideo) {
      Http.cabecalhosVideo(refererRef.get(), userAgentRef.get())
    }
    val fabricaDados = DefaultDataSource.Factory(ctx, fabricaHttp)
    val controleCarga = AbrConfig.criarControleBuffer(poucaRam = true)
    val selecaoFaixas = AbrConfig.criarSeletorFaixas(
      ctx = ctx,
      poucaRam = true,
      legendaAtiva = false
    )
    val renderers = DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)
    val audioAttrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    ExoPlayer.Builder(ctx, renderers)
      .setTrackSelector(selecaoFaixas)
      .setMediaSourceFactory(
        DefaultMediaSourceFactory(fabricaDados)
          .setLoadErrorHandlingPolicy(PoliticaErroCarga { true })
      )
      .setLoadControl(controleCarga)
      .setAudioAttributes(audioAttrs, false)
      .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
      .build()
  }

  DisposableEffect(lifecycleOwner, player) {
    val obs = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> lifecycleResumido = true
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          lifecycleResumido = false
          player.pause()
          player.playWhenReady = false
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      runCatching {
        player.stop()
        player.release()
      }
    }
  }

  DisposableEffect(player, canal.id, alternativas.size) {
    val listener = object : Player.Listener {
      override fun onRenderedFirstFrame() {
        videoRenderizado = true
        previaFalhou = false
      }

      override fun onPlayerError(error: PlaybackException) {
        if (tentativaAlternativa + 1 < alternativas.size) {
          tentativaAlternativa++
        } else {
          previaFalhou = true
        }
      }
    }
    player.addListener(listener)
    onDispose {
      player.removeListener(listener)
    }
  }

  LaunchedEffect(canal.id, canal.url) {
    tentativaAlternativa = 0
    videoRenderizado = false
    previaFalhou = false
  }

  LaunchedEffect(ativo, lifecycleResumido, canal.id, canal.url, tentativaAlternativa) {
    if (!ativo || !lifecycleResumido || alternativas.isEmpty()) {
      player.playWhenReady = false
      player.pause()
      player.stop()
      return@LaunchedEffect
    }
    videoRenderizado = false
    previaFalhou = false
    delay(380)
    val stream = alternativas.getOrNull(tentativaAlternativa) ?: return@LaunchedEffect
    refererRef.set(stream.referer ?: canal.referer)
    userAgentRef.set(stream.userAgent ?: canal.userAgent)
    player.setMediaItem(MediaItem.fromUri(stream.url))
    player.prepare()
    player.playWhenReady = true
  }

  Box(modifier.background(Color(0xFF060910))) {
    AndroidView(
      factory = { c ->
        PlayerView(c).apply {
          useController = false
          isFocusable = false
          isFocusableInTouchMode = false
          descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
          setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
          artworkDisplayMode = PlayerView.ARTWORK_DISPLAY_MODE_OFF
          setKeepContentOnPlayerReset(false)
          setShutterBackgroundColor(android.graphics.Color.BLACK)
          resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
          this.player = player
        }
      },
      modifier = Modifier.fillMaxSize()
    )

    if (!videoRenderizado) {
      Column(
        Modifier
          .fillMaxSize()
          .background(Color(0xFF080D18))
          .padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        EmblemaLogoCanalTv(
          canal = canal,
          corDestaque = corDestaque,
          largura = 112.dp,
          altura = 62.dp,
          raioBorda = 10.dp
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = if (previaFalhou) "Clique em Dar play para abrir" else "Carregando prévia...",
          color = Color(0xFF94A3B8),
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1
        )
      }
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ModalSelecionarPlaylistTvGuide(
  fontes: List<FontePlaylistTv>,
  fonteAtiva: FontePlaylistTv?,
  ehAdmin: Boolean,
  aoSelecionar: (FontePlaylistTv) -> Unit,
  aoAbrirGerenciar: () -> Unit,
  aoFechar: () -> Unit
) {
  BackHandler(onBack = aoFechar)
  val focoInicial = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    delay(40)
    runCatching { focoInicial.requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xCC04060B))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { aoFechar() }
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 460.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF111827))
        .border(1.dp, Color(0xFF28354D), RoundedCornerShape(14.dp))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null
        ) {}
        .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Selecionar lista de canais",
          color = Color.White,
          fontSize = 17.sp,
          fontWeight = FontWeight.ExtraBold
        )
        val fonteFechar = remember { MutableInteractionSource() }
        val fecharFocado by fonteFechar.collectIsFocusedAsState()
        Box(
          Modifier
            .testTag("tv_guide_playlist_modal_close")
            .size(48.dp)
            .clip(CircleShape)
            .background(if (fecharFocado) Color.White else Color(0xFF1A2233))
            .focusable(interactionSource = fonteFechar)
            .aoConfirmarTecla(aoConfirmar = aoFechar)
            .clickable(interactionSource = fonteFechar, indication = null) { aoFechar() },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Fechar seletor de listas",
            tint = if (fecharFocado) Cor.bg else Color.White,
            modifier = Modifier.size(19.dp)
          )
        }
      }

      LazyColumn(
        Modifier
          .fillMaxWidth()
          .heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        itemsIndexed(fontes, key = { _, f -> f.chave }) { idx, fonte ->
          val selecionada = fonte.chave == fonteAtiva?.chave
          val src = remember { MutableInteractionSource() }
          val focada by src.collectIsFocusedAsState()
          val hovered by src.collectIsHoveredAsState()
          val destaque = focada || hovered

          Row(
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                when {
                  destaque -> Color.White
                  selecionada -> GuiaAzulAtivo
                  else -> Color(0xFF172033)
                }
              )
              .then(if (idx == 0) Modifier.focusRequester(focoInicial) else Modifier)
              .hoverable(interactionSource = src)
              .focusable(interactionSource = src)
              .aoConfirmarTecla { aoSelecionar(fonte) }
              .clickable(interactionSource = src, indication = null) { aoSelecionar(fonte) }
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = fonte.rotulo,
              color = if (destaque) Cor.bg else Color.White,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold
            )
            if (selecionada) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Lista selecionada",
                tint = if (destaque) Cor.bg else Color.White,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }

      if (ehAdmin) {
        Botao(
          texto = "Gerenciar / Adicionar listas",
          jeito = Jeito.COMUM,
          pequeno = true,
          modifier = Modifier.fillMaxWidth()
        ) {
          aoAbrirGerenciar()
        }
      }
    }
  }
}
