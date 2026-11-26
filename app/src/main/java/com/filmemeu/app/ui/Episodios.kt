package com.filmemeu.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.filmemeu.app.data.Episodio
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Temporada
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tela "Episodios e mais" estilo Netflix na TV:
 * - Coluna esquerda: titulo da serie, metadados e lista de temporadas ("Temporada 1 · X episodios")
 * - Coluna direita: lista vertical de episodios com miniatura 16:9, etiqueta "T1:E1",
 *   barra de progresso cheia (para episodios ja vistos) ou parcial, titulo, sinopse e duracao.
 */
@Composable
fun TelaEpisodios(
  item: Item,
  temporadas: List<Temporada>,
  temporadaInicial: Int,
  episodioInicial: Int,
  recarregarVersao: Int,
  compacto: Boolean,
  aoVoltar: () -> Unit,
  aoEscolherEpisodio: (temporada: Int, episodio: Int, posicao: Long) -> Unit
) {
  BackHandler { aoVoltar() }

  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  val temporadasValidas = remember(temporadas) {
    if (temporadas.isNotEmpty()) temporadas else listOf(Temporada(1, "Temporada 1", 1))
  }

  var temporadaSelecionada by remember(item.id, temporadaInicial) {
    mutableIntStateOf(
      temporadasValidas.firstOrNull { it.numero == temporadaInicial }?.numero
        ?: temporadasValidas.first().numero
    )
  }

  val cacheEpisodios = remember(item.id) { mutableStateMapOf<Int, List<Episodio>>() }
  var carregandoEps by remember(item.id) { mutableStateOf(false) }

  val estadoListaEps = rememberLazyListState()
  val focosTemporadas = remember(temporadasValidas) {
    List(temporadasValidas.size) { FocusRequester() }
  }

  val listaEpisodios = cacheEpisodios[temporadaSelecionada] ?: emptyList()
  val focosEpisodios = remember(temporadaSelecionada, listaEpisodios.size) {
    List(listaEpisodios.size) { FocusRequester() }
  }
  var jaFocouInicial by remember(item.id) { mutableStateOf(false) }

  // Carrega os episodios reais da temporada selecionada no TMDB (com fallback numerado).
  LaunchedEffect(item.id, temporadaSelecionada) {
    if (cacheEpisodios.containsKey(temporadaSelecionada)) return@LaunchedEffect
    carregandoEps = true
    val buscados = try {
      Tmdb.episodios(item.id, temporadaSelecionada)
    } catch (_: Exception) {
      emptyList()
    }
    cacheEpisodios[temporadaSelecionada] = if (buscados.isNotEmpty()) {
      buscados
    } else {
      val qtd = temporadasValidas.firstOrNull { it.numero == temporadaSelecionada }?.episodios ?: 1
      (1..qtd).map { num ->
        Episodio(
          numero = num,
          temporada = temporadaSelecionada,
          nome = "Episódio $num",
          sinopse = "",
          miniatura = item.fundo ?: item.cartaz,
          duracaoMin = null
        )
      }
    }
    carregandoEps = false
  }

  // Ao abrir "Episodios e mais", foca automaticamente no episodio onde a pessoa parou.
  LaunchedEffect(listaEpisodios.size, temporadaSelecionada) {
    if (!jaFocouInicial && listaEpisodios.isNotEmpty()) {
      jaFocouInicial = true
      val idxAlvo = listaEpisodios
        .indexOfFirst { it.temporada == temporadaInicial && it.numero == episodioInicial }
        .takeIf { it >= 0 } ?: 0
      estadoListaEps.scrollToItem(idxAlvo)
      var focou = false
      repeat(6) {
        if (!focou) {
          delay(28)
          focou = runCatching { focosEpisodios[idxAlvo].requestFocus(); true }.getOrDefault(false)
        }
      }
    }
  }

  fun focarTemporadaAtual() {
    val idx = temporadasValidas.indexOfFirst { it.numero == temporadaSelecionada }.coerceAtLeast(0)
    runCatching { focosTemporadas[idx].requestFocus() }
  }

  fun focarPrimeiroEpisodio() {
    if (focosEpisodios.isEmpty()) return
    escopo.launch {
      val idx = listaEpisodios
        .indexOfFirst { it.temporada == temporadaInicial && it.numero == episodioInicial }
        .takeIf { it >= 0 } ?: 0
      estadoListaEps.animateScrollToItem(idx)
      var focou = false
      repeat(5) {
        if (!focou) {
          focou = runCatching { focosEpisodios[idx].requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(24)
        }
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xFF060B16))
  ) {
    // Fundo sutil desfocado/escurecido com a arte da serie, mantendo alta legibilidade.
    if (item.fundo != null) {
      AsyncImage(
        model = item.fundo,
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

    Row(
      Modifier
        .fillMaxSize()
        .padding(
          horizontal = if (compacto) 16.dp else 32.dp,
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
          verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          modifier = Modifier
            .weight(1f)
            .onPreviewKeyEvent { evento ->
              if (evento.type == KeyEventType.KeyDown && evento.key == Key.DirectionRight) {
                focarPrimeiroEpisodio()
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
                  temporadaSelecionada = t.numero
                  escopo.launch { estadoListaEps.scrollToItem(0) }
                }
              },
              aoClicar = {
                temporadaSelecionada = t.numero
                focarPrimeiroEpisodio()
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
            contentPadding = PaddingValues(vertical = 4.dp),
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
              val progresso = remember(recarregarVersao, ep.temporada, ep.numero) {
                Guardados.progressoEpisodio(ctx, item.tipo, item.id, ep.temporada, ep.numero)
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
                val pos = Guardados.posicaoDe(ctx, item.tipo, item.id, ep.temporada, ep.numero)
                aoEscolherEpisodio(ep.temporada, ep.numero, pos)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LinhaTemporada(
  titulo: String,
  quantidade: String,
  selecionada: Boolean,
  compacto: Boolean,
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
      .fillMaxWidth()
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
      modifier = Modifier.weight(1f)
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
      AsyncImage(
        model = episodio.miniatura ?: imagemFallback,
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
private fun BotaoVoltarEpisodios(compacto: Boolean, aoTocar: () -> Unit) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val forma = RoundedCornerShape(8.dp)
  Box(
    Modifier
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
