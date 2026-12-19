package com.filmemeu.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.filmemeu.app.data.Episodio
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Temporada
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.filmemeu.app.data.TrailerInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tela "Episodios e mais" estilo Netflix na TV:
 * - Coluna esquerda: titulo da serie, metadados e lista de temporadas ("Temporada 1 · X episodios")
 * - Coluna direita: lista vertical de episodios com miniatura 16:9, etiqueta "T1:E1",
 *   barra de progresso cheia (para episodios ja vistos) ou parcial, titulo, sinopse e duracao.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaEpisodios(
  item: Item,
  temporadas: List<Temporada>,
  temporadaInicial: Int,
  episodioInicial: Int,
  recarregarVersao: Int,
  compacto: Boolean,
  retrato: Boolean = false,
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoVoltar: () -> Unit,
  aoEscolherEpisodio: (temporada: Int, episodio: Int, posicao: Long) -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current

  val temporadasValidas = remember(temporadas) {
    if (temporadas.isNotEmpty()) temporadas else listOf(Temporada(1, "Temporada 1", 1))
  }

  var temporadaSelecionada by remember(item.id) {
    mutableIntStateOf(
      temporadasValidas.firstOrNull { it.numero == temporadaInicial }?.numero
        ?: temporadasValidas.first().numero
    )
  }

  val cacheEpisodios = remember(item.id) { mutableStateMapOf<Int, List<Episodio>>() }
  var temporadaCarregando by remember(item.id) { mutableStateOf<Int?>(null) }
  var jaDisparouCargaInicial by remember(item.id) { mutableStateOf(false) }
  var trailers by remember(item.id) { mutableStateOf<List<TrailerInfo>>(emptyList()) }
  var trailerAtivo by remember(item.id) { mutableStateOf<TrailerInfo?>(null) }
  var indiceTrailerRetorno by remember(item.id) { mutableIntStateOf(-1) }
  var episodiosTemFoco by remember { mutableStateOf(false) }
  var jobFoco by remember(item.id) { mutableStateOf<Job?>(null) }

  // Snapshot unico do progresso em memoria (zero parsing de JSON por cartao no scroll da TV Box).
  val resumoSerie = remember(item.tipo, item.id, recarregarVersao) {
    Guardados.lerResumoSerie(ctx, item.tipo, item.id)
  }

  BackHandler(enabled = trailerAtivo == null) { aoVoltar() }

  val estadoListaEps = rememberLazyListState()
  val estadoListaTemps = rememberLazyListState()
  val focosTemporadas = remember(temporadasValidas) {
    List(temporadasValidas.size) { FocusRequester() }
  }

  val listaEpisodios = cacheEpisodios[temporadaSelecionada] ?: emptyList()
  val carregandoEps = temporadaCarregando == temporadaSelecionada && listaEpisodios.isEmpty()
  val focosEpisodios = remember(temporadaSelecionada, listaEpisodios.size) {
    List(listaEpisodios.size) { FocusRequester() }
  }
  val focosTrailers = remember(item.id, trailers.size) {
    List(trailers.size) { FocusRequester() }
  }
  var jaFocouInicial by remember(item.id) { mutableStateOf(false) }

  DisposableEffect(item.id) {
    onDispose {
      jobFoco?.cancel()
      jobFoco = null
    }
  }

  // Busca de 1 a 2 trailers (priorizando portugues) com timeout curto para nao segurar rede na TV Box.
  LaunchedEffect(item.id) {
    trailers = try {
      withTimeoutOrNull(10_000L) {
        Tmdb.trailers(item.tipo, item.id, limite = 2)
      } ?: emptyList()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    }
  }

  // Carrega os episodios reais da temporada selecionada com debounce na navegacao rapida por D-pad.
  LaunchedEffect(item.id, temporadaSelecionada) {
    val tempAlvo = temporadaSelecionada
    if (cacheEpisodios.containsKey(tempAlvo)) {
      if (temporadaCarregando == tempAlvo) temporadaCarregando = null
      return@LaunchedEffect
    }
    if (jaDisparouCargaInicial) {
      delay(if (ehTv) 220L else 80L)
    } else {
      jaDisparouCargaInicial = true
    }
    if (cacheEpisodios.containsKey(tempAlvo)) return@LaunchedEffect

    temporadaCarregando = tempAlvo
    try {
      val buscados = try {
        withTimeoutOrNull(12_000L) {
          Tmdb.episodios(item.id, tempAlvo)
        } ?: emptyList()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        emptyList()
      }
      if (tempAlvo == temporadaSelecionada) {
        cacheEpisodios[tempAlvo] = if (buscados.isNotEmpty()) {
          buscados
        } else {
          val qtd = (temporadasValidas.firstOrNull { it.numero == tempAlvo }?.episodios ?: 1).coerceAtLeast(1)
          (1..qtd).map { num ->
            Episodio(
              numero = num,
              temporada = tempAlvo,
              nome = "Episódio $num",
              sinopse = "",
              miniatura = item.fundo ?: item.cartaz,
              duracaoMin = null
            )
          }
        }
      }
    } finally {
      if (temporadaCarregando == tempAlvo) {
        temporadaCarregando = null
      }
    }
  }

  // Ao abrir "Episodios e mais", rola para o episodio atual e foca apenas na TV Box.
  LaunchedEffect(listaEpisodios.size, temporadaSelecionada) {
    if (!jaFocouInicial && listaEpisodios.isNotEmpty()) {
      jaFocouInicial = true
      val idxAlvo = if (temporadaSelecionada == temporadaInicial) {
        listaEpisodios
          .indexOfFirst { it.temporada == temporadaInicial && it.numero == episodioInicial }
          .takeIf { it >= 0 } ?: 0
      } else {
        0
      }
      runCatching { estadoListaEps.scrollToItem(idxAlvo) }
      if (!ehTv) return@LaunchedEffect
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      var focou = false
      repeat(5) {
        if (!focou && idxAlvo in focosEpisodios.indices) {
          delay(28)
          focou = runCatching { focosEpisodios[idxAlvo].requestFocus(); true }.getOrDefault(false)
        }
      }
    }
  }

  fun focarTemporadaAtual() {
    val idx = temporadasValidas.indexOfFirst { it.numero == temporadaSelecionada }.coerceAtLeast(0)
    if (idx !in focosTemporadas.indices) return
    jobFoco?.cancel()
    jobFoco = escopo.launch {
      if (!retrato) {
        runCatching { estadoListaTemps.scrollToItem(idx) }
      }
      var focou = false
      repeat(4) {
        if (!focou && idx in focosTemporadas.indices) {
          focou = runCatching { focosTemporadas[idx].requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(24)
        }
      }
    }
  }

  fun focarPrimeiroEpisodio(preferirEpisodioInicial: Boolean = false) {
    if (focosEpisodios.isEmpty()) return
    val tempSnapshot = temporadaSelecionada
    val focosSnapshot = focosEpisodios
    val epsSnapshot = listaEpisodios
    val idx = if (preferirEpisodioInicial && tempSnapshot == temporadaInicial) {
      epsSnapshot
        .indexOfFirst { it.temporada == temporadaInicial && it.numero == episodioInicial }
        .takeIf { it >= 0 } ?: 0
    } else {
      0
    }
    if (idx !in focosSnapshot.indices) return
    jobFoco?.cancel()
    jobFoco = escopo.launch {
      if (temporadaSelecionada != tempSnapshot) return@launch
      runCatching { estadoListaEps.scrollToItem(idx) }
      var focou = false
      repeat(4) {
        if (!focou && temporadaSelecionada == tempSnapshot && idx in focosSnapshot.indices) {
          focou = runCatching { focosSnapshot[idx].requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(24)
        }
      }
    }
  }

  LaunchedEffect(temporadaSelecionada, listaEpisodios.size) {
    aoRegistrarRecuperarFoco {
      if (trailerAtivo != null) return@aoRegistrarRecuperarFoco
      if (focosEpisodios.isNotEmpty()) {
        focarPrimeiroEpisodio(preferirEpisodioInicial = temporadaSelecionada == temporadaInicial)
      } else {
        focarTemporadaAtual()
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xFF060B16))
      .onFocusChanged { episodiosTemFoco = it.hasFocus }
      .onPreviewKeyEvent { ev ->
        if (ehTv && trailerAtivo == null && !episodiosTemFoco && ev.type == KeyEventType.KeyDown &&
          (ev.key == Key.DirectionUp ||
            ev.key == Key.DirectionDown ||
            ev.key == Key.DirectionLeft ||
            ev.key == Key.DirectionRight ||
            ev.key == Key.DirectionCenter ||
            ev.key == Key.Enter)
        ) {
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          if (focosEpisodios.isNotEmpty()) {
            focarPrimeiroEpisodio(preferirEpisodioInicial = temporadaSelecionada == temporadaInicial)
          } else {
            focarTemporadaAtual()
          }
          true
        } else {
          false
        }
      }
  ) {
    // Fundo sutil com tamanho reduzido para poupar memoria e evitar travamentos na TV Box.
    if (item.fundo != null) {
      val reqFundo = remember(item.fundo) {
        ImageRequest.Builder(ctx)
          .data(item.fundo)
          .size(640, 360)
          .crossfade(false)
          .build()
      }
      AsyncImage(
        model = reqFundo,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        alpha = 0.14f
      )
    }
    Box(
      Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xF5060B16), Color(0xEB060B16), Color(0xD9060B16))
          )
        )
    )

    if (retrato) {
      Column(
        Modifier
          .fillMaxSize()
          .focusProperties { canFocus = trailerAtivo == null }
          .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          BotaoVoltarEpisodios(compacto = true) { aoVoltar() }
          Text(
            item.titulo.uppercase(),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          itemsIndexed(temporadasValidas) { idx, t ->
            val selecionada = t.numero == temporadaSelecionada
            LinhaTemporada(
              titulo = if (temporadasValidas.size == 1 && t.nome.isNotBlank() && !t.nome.startsWith("Season", ignoreCase = true)) {
                t.nome
              } else {
                "Temp. ${t.numero}"
              },
              quantidade = if (t.episodios == 1) "1 ep." else "${t.episodios} eps.",
              selecionada = selecionada,
              compacto = true,
              preencherLargura = false,
              modifier = Modifier.focusRequester(focosTemporadas[idx]),
              aoFocar = {
                if (inputMode.inputMode != InputMode.Touch && temporadaSelecionada != t.numero) {
                  temporadaSelecionada = t.numero
                  escopo.launch { estadoListaEps.scrollToItem(0) }
                }
              },
              aoClicar = {
                temporadaSelecionada = t.numero
                escopo.launch { estadoListaEps.scrollToItem(0) }
              }
            )
          }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
          if (carregandoEps && listaEpisodios.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Rodinha()
            }
          } else {
            LazyColumn(
              state = estadoListaEps,
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              itemsIndexed(
                listaEpisodios,
                key = { _, ep -> "${ep.temporada}_${ep.numero}" }
              ) { idx, ep ->
                val progresso = remember(resumoSerie, ep.temporada, ep.numero) {
                  resumoSerie.progressoDe(ep.temporada, ep.numero)
                }
                CartaoEpisodioNetflix(
                  episodio = ep,
                  imagemFallback = item.fundo ?: item.cartaz,
                  progresso = progresso,
                  compacto = true,
                  modifier = if (idx < focosEpisodios.size) {
                    Modifier.focusRequester(focosEpisodios[idx])
                  } else {
                    Modifier
                  }
                ) {
                  val pos = resumoSerie.posicaoDe(ep.temporada, ep.numero)
                  aoEscolherEpisodio(ep.temporada, ep.numero, pos)
                }
              }

              if (listaEpisodios.isNotEmpty() && trailers.isNotEmpty()) {
                item(key = "cabecalho_trailers") {
                  CabecalhoTrailersEpisodios(
                    temPortugues = trailers.any { it.emPortugues },
                    compacto = true
                  )
                }

                itemsIndexed(
                  trailers,
                  key = { _, t -> "trailer_${t.key}" }
                ) { idx, t ->
                  CartaoTrailerEpisodios(
                    indice = idx,
                    trailer = t,
                    imagemFallback = item.fundo ?: item.cartaz,
                    compacto = true,
                    modifier = if (idx < focosTrailers.size) {
                      Modifier.focusRequester(focosTrailers[idx])
                    } else {
                      Modifier
                    }
                  ) {
                    indiceTrailerRetorno = idx
                    trailerAtivo = t
                  }
                }
              }
            }
          }
        }
      }
    } else {
    Row(
      Modifier
        .fillMaxSize()
        .focusProperties { canFocus = trailerAtivo == null }
        .padding(
          horizontal = if (compacto) 20.dp else 32.dp,
          vertical = if (compacto) 12.dp else 24.dp
        ),
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 18.dp else 32.dp)
    ) {
      /* ----- Coluna esquerda: titulo, metadados e temporadas ----- */
      Column(
        Modifier
          .weight(if (compacto) 0.37f else 0.35f)
          .fillMaxHeight()
      ) {
        BotaoVoltarEpisodios(compacto = compacto) { aoVoltar() }

        Spacer(Modifier.height(if (compacto) 10.dp else 18.dp))

        Text(
          item.titulo.uppercase(),
          color = Color.White,
          fontSize = if (compacto) 20.sp else 28.sp,
          fontWeight = FontWeight.Black,
          letterSpacing = 0.6.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(6.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          if (item.ano != null) {
            Text("${item.ano}", color = Color(0xFFCBD5E1), fontSize = if (compacto) 11.5.sp else 13.sp)
            Text("·", color = Cor.muted, fontSize = if (compacto) 11.5.sp else 13.sp)
          }
          Text(
            if (temporadasValidas.size == 1) {
              "1 temporada"
            } else {
              "${temporadasValidas.size} temporadas"
            },
            color = Color(0xFFCBD5E1),
            fontSize = if (compacto) 11.5.sp else 13.sp
          )
          if (item.nota != null) {
            Text("·", color = Cor.muted, fontSize = if (compacto) 11.5.sp else 13.sp)
            Text(
              "★ ${item.nota}",
              color = Cor.warn,
              fontSize = if (compacto) 11.5.sp else 13.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        Spacer(Modifier.height(if (compacto) 14.dp else 22.dp))

        LazyColumn(
          state = estadoListaTemps,
          verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          modifier = Modifier
            .weight(1f)
            .onPreviewKeyEvent { evento ->
              if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionRight) {
                focarPrimeiroEpisodio(preferirEpisodioInicial = temporadaSelecionada == temporadaInicial)
                true
              } else {
                false
              }
            }
        ) {
          itemsIndexed(temporadasValidas) { idx, t ->
            val selecionada = t.numero == temporadaSelecionada
            LinhaTemporada(
              titulo = if (temporadasValidas.size == 1 && t.nome.isNotBlank() && !t.nome.startsWith("Season", ignoreCase = true)) {
                t.nome
              } else {
                "Temporada ${t.numero}"
              },
              quantidade = if (t.episodios == 1) "1 episódio" else "${t.episodios} episódios",
              selecionada = selecionada,
              compacto = compacto,
              modifier = Modifier.focusRequester(focosTemporadas[idx]),
              aoFocar = {
                if (temporadaSelecionada != t.numero) {
                  jobFoco?.cancel()
                  temporadaSelecionada = t.numero
                  escopo.launch { runCatching { estadoListaEps.scrollToItem(0) } }
                }
              },
              aoClicar = {
                val mudou = temporadaSelecionada != t.numero
                temporadaSelecionada = t.numero
                if (mudou) {
                  escopo.launch { runCatching { estadoListaEps.scrollToItem(0) } }
                }
                focarPrimeiroEpisodio(preferirEpisodioInicial = !mudou && t.numero == temporadaInicial)
              }
            )
          }
        }
      }

      /* ----- Coluna direita: lista de episodios estilo Netflix ----- */
      Box(
        Modifier
          .weight(if (compacto) 0.63f else 0.65f)
          .fillMaxHeight()
      ) {
        if (carregandoEps && listaEpisodios.isEmpty()) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Rodinha()
          }
        } else {
          LazyColumn(
            state = estadoListaEps,
            verticalArrangement = Arrangement.spacedBy(if (compacto) 12.dp else 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
            modifier = Modifier
              .fillMaxSize()
              .onPreviewKeyEvent { evento ->
                if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionLeft) {
                  focarTemporadaAtual()
                  true
                } else {
                  false
                }
              }
          ) {
            itemsIndexed(
              listaEpisodios,
              key = { _, ep -> "${ep.temporada}_${ep.numero}" }
            ) { idx, ep ->
              val progresso = remember(resumoSerie, ep.temporada, ep.numero) {
                resumoSerie.progressoDe(ep.temporada, ep.numero)
              }
              CartaoEpisodioNetflix(
                episodio = ep,
                imagemFallback = item.fundo ?: item.cartaz,
                progresso = progresso,
                compacto = compacto,
                modifier = if (idx < focosEpisodios.size) {
                  Modifier.focusRequester(focosEpisodios[idx])
                } else {
                  Modifier
                }
              ) {
                val pos = resumoSerie.posicaoDe(ep.temporada, ep.numero)
                aoEscolherEpisodio(ep.temporada, ep.numero, pos)
              }
            }

            if (listaEpisodios.isNotEmpty() && trailers.isNotEmpty()) {
              item(key = "cabecalho_trailers") {
                CabecalhoTrailersEpisodios(
                  temPortugues = trailers.any { it.emPortugues },
                  compacto = compacto
                )
              }

              itemsIndexed(
                trailers,
                key = { _, t -> "trailer_${t.key}" }
              ) { idx, t ->
                CartaoTrailerEpisodios(
                  indice = idx,
                  trailer = t,
                  imagemFallback = item.fundo ?: item.cartaz,
                  compacto = compacto,
                  modifier = if (idx < focosTrailers.size) {
                    Modifier.focusRequester(focosTrailers[idx])
                  } else {
                    Modifier
                  }
                ) {
                  indiceTrailerRetorno = idx
                  trailerAtivo = t
                }
              }
            }
          }
        }
      }
    }
    }

    val ativo = trailerAtivo
    if (ativo != null) {
      OverlayTrailerEpisodio(
        trailer = ativo,
        tituloSerie = item.titulo,
        fundoFallback = item.fundo ?: item.cartaz,
        compacto = compacto,
        aoFechar = {
          trailerAtivo = null
          val idxRetorno = indiceTrailerRetorno
          if (idxRetorno in focosTrailers.indices) {
            escopo.launch {
              delay(36)
              runCatching { focosTrailers[idxRetorno].requestFocus() }
            }
          }
        }
      )
    }
  }
}

@Composable
private fun LinhaTemporada(
  titulo: String,
  quantidade: String,
  selecionada: Boolean,
  compacto: Boolean,
  preencherLargura: Boolean = true,
  modifier: Modifier = Modifier,
  aoFocar: () -> Unit,
  aoClicar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focada by fonte.collectIsFocusedAsState()

  LaunchedEffect(focada) {
    if (focada) aoFocar()
  }

  val forma = RoundedCornerShape(999.dp)
  Row(
    modifier
      .then(if (preencherLargura) Modifier.fillMaxWidth() else Modifier)
      .testTag("season_row_${titulo.lowercase()}")
      .clip(forma)
      .background(
        when {
          focada -> Color(0xFFD6DEE9)
          selecionada -> Color(0xFF28354D)
          else -> Color.Transparent
        }
      )
      .border(
        width = if (focada) 2.dp else if (selecionada) 1.dp else 0.dp,
        color = when {
          focada -> Color.White
          selecionada -> Color(0x55FFFFFF)
          else -> Color.Transparent
        },
        shape = forma
      )
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoClicar() }
      .padding(
        horizontal = if (compacto) 14.dp else 18.dp,
        vertical = if (compacto) 9.dp else 12.dp
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(
      titulo,
      color = if (focada) Color(0xFF0A101E) else Color.White,
      fontSize = if (compacto) 13.sp else 15.sp,
      fontWeight = if (focada || selecionada) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = if (preencherLargura) Modifier.weight(1f) else Modifier
    )
    Spacer(Modifier.width(8.dp))
    Text(
      quantidade,
      color = if (focada) Color(0xFF1E293B) else Color(0xFF94A3B8),
      fontSize = if (compacto) 11.5.sp else 13.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1
    )
  }
}

@Composable
private fun CartaoEpisodioNetflix(
  episodio: Episodio,
  imagemFallback: String?,
  progresso: Float,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val formaThumb = RoundedCornerShape(8.dp)
  val formaLinha = RoundedCornerShape(10.dp)
  val larguraThumb = if (compacto) 152.dp else 214.dp

  Row(
    modifier
      .fillMaxWidth()
      .testTag("episode_card_t${episodio.temporada}_e${episodio.numero}")
      .clip(formaLinha)
      .background(if (focado) Color(0x22FFFFFF) else Color.Transparent)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(if (compacto) 5.dp else 7.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(if (compacto) 12.dp else 16.dp)
  ) {
    // Miniatura 16:9 com etiqueta "T1:E1" e barra de progresso embaixo (barra cheia se ja visto).
    Box(
      Modifier
        .width(larguraThumb)
        .aspectRatio(16f / 9f)
        .clip(formaThumb)
        .background(Color(0xFF111A2E))
        .border(
          width = if (focado) 2.5.dp else 1.dp,
          color = if (focado) Color.White else Color(0x28FFFFFF),
          shape = formaThumb
        )
    ) {
      val ctxThumb = LocalContext.current
      val urlThumb = episodio.miniatura ?: imagemFallback
      val reqThumb = remember(urlThumb, compacto) {
        urlThumb?.let {
          ImageRequest.Builder(ctxThumb)
            .data(it)
            .size(if (compacto) 320 else 428, if (compacto) 180 else 240)
            .crossfade(false)
            .build()
        }
      }
      AsyncImage(
        model = reqThumb,
        contentDescription = episodio.nome,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )

      // Gradiente inferior discreto para leitura da etiqueta T1:E1 e barra.
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color.Transparent, Color(0xCC060B16))
            )
          )
      )

      Text(
        "T${episodio.temporada}:E${episodio.numero}",
        color = Color.White,
        fontSize = if (compacto) 12.sp else 14.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(
            start = if (compacto) 8.dp else 10.dp,
            bottom = if (progresso > 0f) 9.dp else 6.dp
          )
      )

      // Barra de progresso na parte inferior (100% cheia quando ja assistido).
      if (progresso > 0f) {
        Box(
          Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(if (compacto) 4.dp else 4.5.dp)
            .background(Color(0x99000000))
        ) {
          Box(
            Modifier
              .fillMaxWidth(progresso.coerceIn(0f, 1f))
              .fillMaxHeight()
              .background(Cor.accent)
          )
        }
      }
    }

    // Titulo, sinopse e duracao do episodio a direita da miniatura.
    Column(
      Modifier
        .weight(1f)
        .padding(top = 2.dp)
    ) {
      Text(
        episodio.nome,
        color = Color.White,
        fontSize = if (compacto) 13.5.sp else 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      if (episodio.sinopse.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
          episodio.sinopse,
          color = Color(0xFFCBD5E1),
          fontSize = if (compacto) 11.sp else 13.sp,
          lineHeight = if (compacto) 15.sp else 18.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (episodio.duracaoMin != null) {
        Spacer(Modifier.height(4.dp))
        Text(
          "(${episodio.duracaoMin}min)",
          color = Color(0xFF94A3B8),
          fontSize = if (compacto) 11.sp else 12.5.sp,
          fontWeight = FontWeight.Medium
        )
      }
    }
  }
}

@Composable
private fun CabecalhoTrailersEpisodios(temPortugues: Boolean, compacto: Boolean) {
  Column(
    Modifier
      .fillMaxWidth()
      .padding(top = if (compacto) 6.dp else 10.dp)
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(Color(0x22FFFFFF))
    )
    Spacer(Modifier.height(if (compacto) 10.dp else 14.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        "Trailers",
        color = Color.White,
        fontSize = if (compacto) 15.sp else 18.sp,
        fontWeight = FontWeight.Bold
      )
      if (temPortugues) {
        Box(
          Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Cor.accent.copy(alpha = 0.22f))
            .border(1.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
          Text(
            "Português",
            color = Color(0xFF93C5FD),
            fontSize = if (compacto) 10.sp else 11.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
  }
}

@Composable
private fun CartaoTrailerEpisodios(
  indice: Int,
  trailer: TrailerInfo,
  imagemFallback: String?,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val formaThumb = RoundedCornerShape(8.dp)
  val formaLinha = RoundedCornerShape(10.dp)
  val larguraThumb = if (compacto) 152.dp else 214.dp
  val thumbUrl = remember(trailer.key) {
    "https://img.youtube.com/vi/${trailer.key}/mqdefault.jpg"
  }
  val subtituloIdioma = remember(trailer) {
    buildString {
      append(if (trailer.emPortugues) "Português" else "Áudio original")
      if (trailer.dublado) append(" · Dublado")
      else if (trailer.legendado) append(" · Legendado")
    }
  }

  Row(
    modifier
      .fillMaxWidth()
      .testTag("trailer_card_${indice + 1}")
      .clip(formaLinha)
      .background(if (focado) Color(0x22FFFFFF) else Color.Transparent)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(if (compacto) 5.dp else 7.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(if (compacto) 12.dp else 16.dp)
  ) {
    Box(
      Modifier
        .width(larguraThumb)
        .aspectRatio(16f / 9f)
        .clip(formaThumb)
        .background(Color(0xFF111A2E))
        .border(
          width = if (focado) 2.5.dp else 1.dp,
          color = if (focado) Color.White else Color(0x28FFFFFF),
          shape = formaThumb
        )
    ) {
      val ctxThumbTrailer = LocalContext.current
      if (imagemFallback != null) {
        val reqFallback = remember(imagemFallback, compacto) {
          ImageRequest.Builder(ctxThumbTrailer)
            .data(imagemFallback)
            .size(if (compacto) 320 else 428, if (compacto) 180 else 240)
            .crossfade(false)
            .build()
        }
        AsyncImage(
          model = reqFallback,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
          alpha = 0.35f
        )
      }
      val reqTrailer = remember(thumbUrl, compacto) {
        ImageRequest.Builder(ctxThumbTrailer)
          .data(thumbUrl)
          .size(if (compacto) 320 else 428, if (compacto) 180 else 240)
          .crossfade(false)
          .build()
      }
      AsyncImage(
        model = reqTrailer,
        contentDescription = trailer.titulo,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )

      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color(0x44060B16), Color(0xCC060B16))
            )
          )
      )

      Box(
        Modifier
          .align(Alignment.Center)
          .size(if (compacto) 34.dp else 42.dp)
          .clip(CircleShape)
          .background(if (focado) Cor.accent else Color(0xAA060B16))
          .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          Icons.Rounded.PlayArrow,
          contentDescription = "Assistir ${trailer.titulo}",
          tint = Color.White,
          modifier = Modifier.size(if (compacto) 20.dp else 24.dp)
        )
      }

      Text(
        "${trailer.tipo.uppercase()} ${indice + 1}",
        color = Color.White,
        fontSize = if (compacto) 10.5.sp else 12.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(start = if (compacto) 8.dp else 10.dp, bottom = 6.dp)
      )
    }

    Column(
      Modifier
        .weight(1f)
        .padding(top = 2.dp)
    ) {
      Text(
        trailer.titulo,
        color = Color.White,
        fontSize = if (compacto) 13.5.sp else 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(Modifier.height(4.dp))
      Text(
        subtituloIdioma,
        color = if (trailer.emPortugues) Color(0xFF93C5FD) else Color(0xFFCBD5E1),
        fontSize = if (compacto) 11.sp else 13.sp,
        fontWeight = FontWeight.Medium
      )
      Spacer(Modifier.height(4.dp))
      Text(
        "Clique ou aperte OK para assistir",
        color = Color(0xFF94A3B8),
        fontSize = if (compacto) 10.5.sp else 12.sp
      )
    }
  }
}

private tailrec fun Context.encontrarActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.encontrarActivity()
  else -> null
}

@Composable
private fun OverlayTrailerEpisodio(
  trailer: TrailerInfo,
  tituloSerie: String,
  fundoFallback: String?,
  compacto: Boolean,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val activity = remember(ctx) { ctx.encontrarActivity() }
  val lifecycleOwner = LocalLifecycleOwner.current
  var webView by remember(trailer.key) { mutableStateOf<WebView?>(null) }
  var pronto by remember(trailer.key) { mutableStateOf(false) }
  var tocando by remember(trailer.key) { mutableStateOf(true) }
  var mudo by remember(trailer.key) { mutableStateOf(false) }
  var indisponivel by remember(trailer.key) { mutableStateOf(false) }
  val focoVoltar = remember(trailer.key) { FocusRequester() }

  BackHandler { aoFechar() }

  // Gira a tela para horizontal (sensorLandscape) igual ao PlayerActivity e oculta barras do sistema.
  DisposableEffect(activity) {
    val act = activity ?: return@DisposableEffect onDispose {}
    val orientacaoAnterior = act.requestedOrientation
    val window = act.window
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
    onDispose {
      act.requestedOrientation = orientacaoAnterior
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  LaunchedEffect(trailer.key, pronto) {
    if (pronto) {
      indisponivel = false
    } else {
      delay(6500)
      if (!pronto) indisponivel = true
    }
  }

  DisposableEffect(lifecycleOwner, webView) {
    val obs = LifecycleEventObserver { _, evento ->
      val wv = webView ?: return@LifecycleEventObserver
      runCatching {
        if (evento == Lifecycle.Event.ON_PAUSE || evento == Lifecycle.Event.ON_STOP) {
          wv.evaluateJavascript("if(window.pausarTrailer) window.pausarTrailer();", null)
          wv.onPause()
        } else if (evento == Lifecycle.Event.ON_RESUME) {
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

  LaunchedEffect(trailer.key) {
    repeat(5) {
      delay(30)
      if (runCatching { focoVoltar.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xFF040812))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {}
      )
  ) {
      if (fundoFallback != null && !pronto) {
        AsyncImage(
          model = fundoFallback,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
          alpha = 0.25f
        )
      }

      TrailerEmbutido(
        videoKey = trailer.key,
        modifier = Modifier.fillMaxSize(),
        visivel = pronto,
        mostrarControlesYoutube = false,
        aoCriarWebView = { webView = it },
        aoMudarEstado = { p, t, m ->
          pronto = p
          tocando = t
          mudo = m
        }
      )

      if (!pronto) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          if (indisponivel) {
            Text(
              "Trailer indisponível no YouTube neste dispositivo.",
              color = Color(0xFFE2E8F0),
              fontSize = if (compacto) 13.sp else 15.sp,
              fontWeight = FontWeight.Medium
            )
          } else {
            Rodinha()
          }
        }
      }

      // Faixa superior discreta com controles acessiveis por D-pad e toque.
      Row(
        Modifier
          .fillMaxWidth()
          .align(Alignment.TopStart)
          .background(
            Brush.verticalGradient(
              listOf(Color(0xE6040812), Color(0x88040812), Color.Transparent)
            )
          )
          .padding(
            horizontal = if (compacto) 16.dp else 28.dp,
            vertical = if (compacto) 12.dp else 20.dp
          ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        BotaoVoltarEpisodios(
          compacto = compacto,
          modifier = Modifier.focusRequester(focoVoltar)
        ) {
          aoFechar()
        }

        Column(Modifier.weight(1f)) {
          Text(
            trailer.titulo,
            color = Color.White,
            fontSize = if (compacto) 14.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            "$tituloSerie · ${if (trailer.emPortugues) "Português" else "Áudio original"}",
            color = Color(0xFFCBD5E1),
            fontSize = if (compacto) 11.sp else 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        BotaoAcaoTrailer(
          icone = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          rotulo = if (tocando) "Pausar" else "Continuar",
          compacto = compacto,
          tag = "trailer_play_pause_button"
        ) {
          webView?.let { wv ->
            val cmd = if (tocando) {
              "if(window.pausarTrailer) window.pausarTrailer();"
            } else {
              "if(window.tocarTrailer) window.tocarTrailer();"
            }
            wv.evaluateJavascript(cmd, null)
            tocando = !tocando
          }
        }

        BotaoAcaoTrailer(
          icone = if (mudo) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
          rotulo = if (mudo) "Ativar som" else "Silenciar",
          compacto = compacto,
          tag = "trailer_mute_button"
        ) {
          webView?.let { wv ->
            val cmd = if (mudo) {
              "if(window.desmutarTrailer) window.desmutarTrailer();"
            } else {
              "if(window.mutarTrailer) window.mutarTrailer();"
            }
            wv.evaluateJavascript(cmd, null)
            mudo = !mudo
          }
        }
      }
    }
}

@Composable
private fun BotaoAcaoTrailer(
  icone: ImageVector,
  rotulo: String,
  compacto: Boolean,
  tag: String,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val forma = RoundedCornerShape(8.dp)
  Row(
    Modifier
      .testTag(tag)
      .clip(forma)
      .background(if (focado) Cor.line else Color(0xAA0F172A))
      .border(1.dp, if (focado) Cor.accent else Cor.lineSoft, forma)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 10.dp else 14.dp,
        vertical = if (compacto) 6.dp else 8.dp
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(
      icone,
      contentDescription = rotulo,
      tint = if (focado) Color.White else Color(0xFFCBD5E1),
      modifier = Modifier.size(if (compacto) 16.dp else 18.dp)
    )
    Text(
      rotulo,
      color = if (focado) Color.White else Color(0xFFCBD5E1),
      fontSize = if (compacto) 11.5.sp else 13.sp,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun BotaoVoltarEpisodios(
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val forma = RoundedCornerShape(8.dp)
  Box(
    modifier
      .testTag("episodes_back_button")
      .clip(forma)
      .background(if (focado) Cor.line else Color(0xAA0F172A))
      .border(1.dp, if (focado) Cor.accent else Cor.lineSoft, forma)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 10.dp else 14.dp,
        vertical = if (compacto) 6.dp else 8.dp
      )
  ) {
    Text(
      "← Voltar",
      color = if (focado) Cor.text else Color(0xFFCBD5E1),
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = FontWeight.Medium
    )
  }
}
