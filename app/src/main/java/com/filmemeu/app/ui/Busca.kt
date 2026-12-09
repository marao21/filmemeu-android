package com.filmemeu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as itensIndexadosDaGrade
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer

private val TECLAS_BUSCA = listOf(
  listOf("a", "b", "c", "d", "e", "f"),
  listOf("g", "h", "i", "j", "k", "l"),
  listOf("m", "n", "o", "p", "q", "r"),
  listOf("s", "t", "u", "v", "w", "x"),
  listOf("y", "z", "0", "1", "2", "3"),
  listOf("4", "5", "6", "7", "8", "9")
)

private enum class AtalhoBusca(val rotulo: String, val tituloGrade: String) {
  EM_ALTA("Em Alta", "EM ALTA AGORA"),
  DORAMAS("Doramas", "DORAMAS"),
  RELIGIOSOS("Filmes Religiosos", "FILMES RELIGIOSOS"),
  LANCAMENTOS("Lançamentos", "LANÇAMENTOS"),
  ANIMES("Animes", "ANIMES")
}

private val PALAVRAS_DORAMA = setOf(
  "dorama", "doramas", "kdrama", "k-drama", "k drama", "coreano", "coreanos", "coreia", "novela coreana"
)

private val PALAVRAS_RELIGIOSO = setOf(
  "religioso", "religiosos", "religiao", "gospel", "cristao", "cristaos", "crista",
  "biblico", "biblicos", "biblia", "evangelico", "evangelicos", "catolico", "catolicos",
  "fe", "igreja", "deus", "jesus"
)

private fun normalizarBusca(s: String): String {
  val semAcento = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
  return semAcento.replace(Regex("\\s+"), " ")
}

private fun pareceBuscaDorama(q: String): Boolean {
  val n = normalizarBusca(q)
  return n in PALAVRAS_DORAMA || n.startsWith("doram") || n.startsWith("kdram") || n.contains("dorama")
}

private fun pareceBuscaReligioso(q: String): Boolean {
  val n = normalizarBusca(q)
  return n in PALAVRAS_RELIGIOSO ||
    n.startsWith("relig") ||
    n.startsWith("gosp") ||
    n.startsWith("crist") ||
    n.startsWith("bibl") ||
    n.startsWith("evangel")
}

/**
 * Tela de busca rapida com:
 * - Foco inicial direto no teclado da tela + navegacao previsivel pelo D-pad entre letras, atalhos e filmes
 * - Atalhos de 1 toque no topo: Em Alta, Doramas, Filmes Religiosos, Lançamentos, Animes
 * - Reconhecimento inteligente ao digitar ("dorama", "religioso", "gospel", "cristão", "bíblico"...)
 * - Paginacao automatica ao rolar a grade para baixo
 */
@Composable
fun TelaBusca(
  infantil: Boolean,
  termoInicial: String,
  visivel: Boolean = true,
  aoMudarTermo: (String) -> Unit,
  aoRegistrarFocarEntrada: (() -> Unit) -> Unit = {},
  aoSubirParaCabecalho: () -> Unit = {},
  aoAbrirTitulo: (Item) -> Unit
) {
  val escopo = rememberCoroutineScope()
  val estadoGrade = rememberLazyGridState()

  var termo by remember(termoInicial) { mutableStateOf(termoInicial) }
  var atalhoAtivo by remember { mutableStateOf(AtalhoBusca.EM_ALTA) }
  var listaAtalho by remember { mutableStateOf<List<Item>>(emptyList()) }
  var paginaAtalho by remember { mutableIntStateOf(1) }
  var carregandoMais by remember { mutableStateOf(false) }
  var resultados by remember { mutableStateOf<List<Item>>(emptyList()) }
  var carregando by remember { mutableStateOf(true) }
  var ultimoIndiceFocado by remember { mutableIntStateOf(-1) }
  var ultimaLinhaTecla by remember { mutableIntStateOf(0) }

  val ehTv = rememberEhTv()
  var mostrarTecladoRetrato by remember { mutableStateOf(false) }

  val focoCampo = remember { FocusRequester() }
  val focoEspaco = remember { FocusRequester() }
  val focoApagar = remember { FocusRequester() }
  val focoLimpar = remember { FocusRequester() }
  val focosTeclas = remember { List(TECLAS_BUSCA.size) { List(6) { FocusRequester() } } }
  val focosAtalhos = remember { List(AtalhoBusca.entries.size) { FocusRequester() } }
  val focoItemSelecionado = remember { FocusRequester() }
  val focosCardsVisiveis = remember { mutableMapOf<Int, FocusRequester>() }
  var jaFicouOculta by remember { mutableStateOf(false) }

  fun atualizar(novo: String) {
    termo = novo
    aoMudarTermo(novo)
  }

  suspend fun buscarPaginaAtalho(atalho: AtalhoBusca, pagina: Int): List<Item> = when (atalho) {
    AtalhoBusca.EM_ALTA -> coroutineScope {
      val f = async { Tmdb.emAlta(Tipo.FILME, pagina, infantil) }
      val s = async { Tmdb.emAlta(Tipo.SERIE, pagina, infantil) }
      intercalar(f.await(), s.await())
    }
    AtalhoBusca.DORAMAS -> Tmdb.doramas(pagina, infantil)
    AtalhoBusca.RELIGIOSOS -> Tmdb.religiosos(pagina, infantil)
    AtalhoBusca.LANCAMENTOS -> coroutineScope {
      val f = async { Tmdb.lancamentosDoAno(Tipo.FILME, pagina, infantil) }
      val s = async { Tmdb.lancamentosDoAno(Tipo.SERIE, pagina, infantil) }
      intercalar(f.await(), s.await())
    }
    AtalhoBusca.ANIMES -> Tmdb.porGenero(Tipo.ANIME, null, pagina, infantil)
  }

  // Carrega a lista do atalho selecionado (Em Alta, Doramas, Filmes Religiosos, etc.).
  LaunchedEffect(atalhoAtivo, infantil) {
    if (termo.isNotBlank()) return@LaunchedEffect
    ultimoIndiceFocado = -1
    carregando = true
    paginaAtalho = 1
    listaAtalho = try {
      buscarPaginaAtalho(atalhoAtivo, 1)
    } catch (_: Exception) {
      emptyList()
    }
    carregando = false
    estadoGrade.scrollToItem(0)
  }

  // Busca com debounce rapido e deteccao inteligente para "dorama" e "filmes religiosos".
  LaunchedEffect(termo, infantil) {
    val q = termo.trim()
    if (q.isEmpty()) {
      resultados = emptyList()
      carregando = listaAtalho.isEmpty()
      return@LaunchedEffect
    }
    ultimoIndiceFocado = -1
    carregando = true
    delay(180)
    resultados = try {
      coroutineScope {
        val f = async { Tmdb.buscar(Tipo.FILME, q, 1, infantil) }
        val s = async { Tmdb.buscar(Tipo.SERIE, q, 1, infantil) }
        val extrasDorama = if (pareceBuscaDorama(q)) {
          async {
            val p1 = Tmdb.doramas(1, infantil)
            val p2 = Tmdb.doramas(2, infantil)
            (p1 + p2).distinctBy { "${it.tipo.chave}:${it.id}" }
          }
        } else {
          null
        }
        val extrasReligioso = if (pareceBuscaReligioso(q)) {
          async {
            val p1 = Tmdb.religiosos(1, infantil)
            val p2 = Tmdb.religiosos(2, infantil)
            (p1 + p2).distinctBy { "${it.tipo.chave}:${it.id}" }
          }
        } else {
          null
        }

        val combinados = ArrayList<Item>()
        extrasDorama?.await()?.let { combinados.addAll(it) }
        extrasReligioso?.await()?.let { combinados.addAll(it) }
        combinados.addAll(intercalar(f.await(), s.await()))
        combinados.distinctBy { "${it.tipo.chave}:${it.id}" }
      }
    } catch (_: Exception) {
      emptyList()
    }
    carregando = false
    estadoGrade.scrollToItem(0)
  }

  val listaVisivel = if (termo.isBlank()) listaAtalho else resultados

  fun focarEntradaTeclado() {
    val focou = runCatching { focosTeclas[0][0].requestFocus(); true }.getOrDefault(false)
    if (!focou) {
      runCatching { focoEspaco.requestFocus() }
    }
  }

  fun focarGradeOuAtalho() {
    if (listaVisivel.isNotEmpty()) {
      val alvoIdx = if (ultimoIndiceFocado in listaVisivel.indices && focosCardsVisiveis.containsKey(ultimoIndiceFocado)) {
        ultimoIndiceFocado
      } else {
        estadoGrade.firstVisibleItemIndex.coerceIn(0, listaVisivel.lastIndex)
      }
      val rq = focosCardsVisiveis[alvoIdx]
        ?: focosCardsVisiveis.entries.minByOrNull { it.key }?.value
      if (rq != null && runCatching { rq.requestFocus(); true }.getOrDefault(false)) {
        return
      }
    }
    runCatching { focosAtalhos[atalhoAtivo.ordinal].requestFocus() }
  }

  fun focarGradePeloAtalho() {
    if (listaVisivel.isEmpty()) return
    val primeiroIdx = estadoGrade.firstVisibleItemIndex.coerceIn(0, listaVisivel.lastIndex)
    val rq = focosCardsVisiveis[primeiroIdx]
      ?: focosCardsVisiveis.entries.minByOrNull { it.key }?.value
    if (rq != null) {
      runCatching { rq.requestFocus() }
    }
  }

  LaunchedEffect(Unit) {
    aoRegistrarFocarEntrada {
      if (ehTv) {
        focarEntradaTeclado()
      } else {
        val ok = runCatching { focoCampo.requestFocus(); true }.getOrDefault(false)
        if (!ok) focarEntradaTeclado()
      }
    }
  }

  LaunchedEffect(visivel, ehTv) {
    if (!visivel) {
      jaFicouOculta = true
      return@LaunchedEffect
    }
    if (jaFicouOculta) {
      jaFicouOculta = false
      if (ultimoIndiceFocado in listaVisivel.indices) {
        delay(28)
        var focou = false
        repeat(8) {
          if (!focou) {
            focou = runCatching {
              (focosCardsVisiveis[ultimoIndiceFocado] ?: focoItemSelecionado).requestFocus()
              true
            }.getOrDefault(false)
            if (!focou) delay(30)
          }
        }
        if (focou) return@LaunchedEffect
      }
    }
    if (ehTv && ultimoIndiceFocado < 0) {
      delay(36)
      var focou = false
      repeat(6) {
        if (!focou) {
          focou = runCatching { focosTeclas[0][0].requestFocus(); true }.getOrDefault(false)
          if (!focou) delay(30)
        }
      }
    }
  }

  // Paginacao infinita ao rolar a grade dos atalhos (Doramas, Filmes Religiosos, etc.).
  LaunchedEffect(estadoGrade, listaVisivel.size, termo, atalhoAtivo) {
    if (termo.isNotBlank()) return@LaunchedEffect
    snapshotFlow { estadoGrade.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
      .collect { ultimo ->
        if (!carregandoMais && listaAtalho.isNotEmpty() && ultimo >= listaAtalho.size - 6) {
          carregandoMais = true
          escopo.launch {
            try {
              val prox = paginaAtalho + 1
              val novos = buscarPaginaAtalho(atalhoAtivo, prox)
              if (novos.isNotEmpty()) {
                val ja = listaAtalho.map { "${it.tipo.chave}:${it.id}" }.toHashSet()
                val filtrados = novos.filter { ja.add("${it.tipo.chave}:${it.id}") }
                if (filtrados.isNotEmpty()) {
                  listaAtalho = listaAtalho + filtrados
                  paginaAtalho = prox
                }
              }
            } catch (_: Exception) {
            } finally {
              carregandoMais = false
            }
          }
        }
      }
  }

  val tituloGrade = if (termo.isBlank()) {
    atalhoAtivo.tituloGrade
  } else {
    "RESULTADOS PARA \"${termo.trim().uppercase()}\""
  }

  BoxWithConstraints(Modifier.fillMaxSize().background(Cor.bg)) {
    val ehTv = rememberEhTv()
    val retrato = maxWidth < 600.dp
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp
    val larguraTeclado = if (compacto) 216.dp else 258.dp
    val larguraCard = if (retrato) 104 else if (compacto) 108 else 136

    if (retrato) {
      Column(
        Modifier
          .fillMaxSize()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Barra de busca em largura total no smartphone retrato
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val fonteCampo = remember { MutableInteractionSource() }
          val campoFocado by fonteCampo.collectIsFocusedAsState()
          Row(
            Modifier
              .weight(1f)
              .clip(raioPilula)
              .background(if (campoFocado) Color(0xFF1D3557) else Color(0xFF141E33))
              .border(
                width = if (campoFocado) 2.dp else 1.dp,
                color = if (campoFocado) Color.White else Cor.lineSoft,
                shape = raioPilula
              )
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = if (campoFocado) Cor.accent else Cor.muted,
              modifier = Modifier.size(18.dp)
            )
            Box(Modifier.weight(1f)) {
              if (termo.isEmpty()) {
                Text(
                  "Nome, dorama, religioso…",
                  color = if (campoFocado) Cor.text.copy(alpha = 0.78f) else Cor.placeholder,
                  fontSize = 13.sp,
                  maxLines = 1
                )
              }
              BasicTextField(
                value = termo,
                onValueChange = { atualizar(it) },
                singleLine = true,
                interactionSource = fonteCampo,
                textStyle = LocalTextStyle.current.copy(
                  color = Cor.text,
                  fontSize = 14.sp
                ),
                cursorBrush = SolidColor(Cor.accent),
                modifier = Modifier
                  .fillMaxWidth()
                  .focusRequester(focoCampo)
                  .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                      Key.DirectionUp -> {
                        aoSubirParaCabecalho()
                        true
                      }
                      Key.DirectionDown -> {
                        if (mostrarTecladoRetrato) {
                          runCatching { focosTeclas[0][0].requestFocus() }
                        } else {
                          runCatching { focosAtalhos[atalhoAtivo.ordinal].requestFocus() }
                        }
                        true
                      }
                      else -> false
                    }
                  }
                  .testTag("search_input_field")
              )
            }
          }

          if (termo.isNotEmpty()) {
            TeclaBusca(
              rotulo = "Limpar",
              compacto = true,
              modifier = Modifier.width(66.dp)
            ) {
              atualizar("")
            }
          }

          val fonteTeclado = remember { MutableInteractionSource() }
          val focadoTeclado by fonteTeclado.collectIsFocusedAsState()
          val hoveredTeclado by fonteTeclado.collectIsHoveredAsState()
          Box(
            Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                when {
                  mostrarTecladoRetrato -> Cor.accent
                  focadoTeclado || hoveredTeclado -> Color(0xFF223352)
                  else -> Color(0xFF141E33)
                }
              )
              .border(
                1.dp,
                if (mostrarTecladoRetrato || focadoTeclado || hoveredTeclado) Color.White else Cor.lineSoft,
                RoundedCornerShape(10.dp)
              )
              .hoverable(interactionSource = fonteTeclado)
              .focusable(interactionSource = fonteTeclado)
              .clickable(interactionSource = fonteTeclado, indication = null) {
                mostrarTecladoRetrato = !mostrarTecladoRetrato
              },
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Rounded.Keyboard,
              contentDescription = "Teclado na tela",
              tint = if (mostrarTecladoRetrato) Cor.sobreAccent else Cor.text,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        if (mostrarTecladoRetrato) {
          Column(
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(Color(0xFF0E1626))
              .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
              .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              TeclaBusca("espaço", compacto = true, modifier = Modifier.weight(1f)) {
                if (termo.isNotEmpty() && !termo.endsWith(" ")) atualizar("$termo ")
              }
              TeclaBusca("apagar", compacto = true, modifier = Modifier.weight(1f)) {
                if (termo.isNotEmpty()) atualizar(termo.dropLast(1))
              }
            }
            TECLAS_BUSCA.forEachIndexed { r, linha ->
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                linha.forEachIndexed { c, tecla ->
                  TeclaBusca(
                    rotulo = tecla,
                    compacto = true,
                    modifier = Modifier
                      .weight(1f)
                      .focusRequester(focosTeclas[r][c])
                  ) {
                    atualizar(termo + tecla)
                  }
                }
              }
            }
          }
        }

        Row(
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          AtalhoBusca.entries.forEachIndexed { idxChip, atalho ->
            val ativo = termo.isBlank() && atalhoAtivo == atalho
            ChipAtalhoBusca(
              texto = atalho.rotulo,
              ativo = ativo,
              compacto = true,
              tag = "search_shortcut_${atalho.name.lowercase()}",
              modifier = Modifier
                .focusRequester(focosAtalhos[idxChip])
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionUp -> {
                      runCatching { focoCampo.requestFocus() }
                      true
                    }
                    Key.DirectionDown -> {
                      focarGradePeloAtalho()
                      true
                    }
                    else -> false
                  }
                }
            ) {
              atualizar("")
              atalhoAtivo = atalho
            }
          }
        }

        Text(
          tituloGrade,
          color = Cor.text,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
          when {
            carregando && listaVisivel.isEmpty() -> {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Rodinha() }
            }
            listaVisivel.isEmpty() -> {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text("Nada encontrado", color = Cor.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                  Vao(6)
                  Text("Tente outro nome ou escolha um atalho acima.", color = Cor.muted, fontSize = 13.sp)
                }
              }
            }
            else -> {
              LazyVerticalGrid(
                columns = GridCells.Adaptive(larguraCard.dp),
                state = estadoGrade,
                contentPadding = PaddingValues(top = 2.dp, bottom = if (!ehTv) 104.dp else 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
              ) {
                itensIndexadosDaGrade(
                  items = listaVisivel,
                  key = { _, item -> "${item.tipo.chave}:${item.id}" }
                ) { idx, item ->
                  val rqCard = remember(idx) { FocusRequester() }
                  DisposableEffect(idx, rqCard) {
                    focosCardsVisiveis[idx] = rqCard
                    onDispose {
                      if (focosCardsVisiveis[idx] === rqCard) focosCardsVisiveis.remove(idx)
                    }
                  }
                  Cartaz(
                    item = item,
                    largura = larguraCard,
                    modifier = Modifier
                      .focusRequester(rqCard)
                      .let { m -> if (idx == ultimoIndiceFocado) m.focusRequester(focoItemSelecionado) else m },
                    aoMudarFoco = { focado -> if (focado) ultimoIndiceFocado = idx }
                  ) {
                    ultimoIndiceFocado = idx
                    aoAbrirTitulo(item)
                  }
                }
              }
            }
          }
        }
      }
      return@BoxWithConstraints
    }

    Row(
      Modifier
        .fillMaxSize()
        .padding(
          horizontal = if (compacto) 12.dp else 22.dp,
          vertical = if (compacto) 8.dp else 14.dp
        ),
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 14.dp else 22.dp)
    ) {
      // Painel esquerdo: campo de busca + teclado na tela (TV/Stick/Toque)
      Column(
        Modifier
          .width(larguraTeclado)
          .fillMaxHeight()
          .verticalScroll(rememberScrollState())
          .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp)
      ) {
        // Campo de busca com icone de lupa e destaque visivel quando focado
        val fonteCampo = remember { MutableInteractionSource() }
        val campoFocado by fonteCampo.collectIsFocusedAsState()
        Row(
          Modifier
            .fillMaxWidth()
            .clip(raioPilula)
            .background(if (campoFocado) Color(0xFF1D3557) else Color(0xFF141E33))
            .border(
              width = if (campoFocado) 2.5.dp else 1.dp,
              color = if (campoFocado) Color.White else Cor.lineSoft,
              shape = raioPilula
            )
            .padding(horizontal = 12.dp, vertical = if (compacto) 8.dp else 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = if (campoFocado) Cor.accent else Cor.muted,
            modifier = Modifier.size(16.dp)
          )
          Box(Modifier.weight(1f)) {
            if (termo.isEmpty()) {
              Text(
                "Nome, dorama, religioso…",
                color = if (campoFocado) Cor.text.copy(alpha = 0.78f) else Cor.placeholder,
                fontSize = if (compacto) 11.5.sp else 12.5.sp,
                maxLines = 1
              )
            }
            BasicTextField(
              value = termo,
              onValueChange = { atualizar(it) },
              singleLine = true,
              interactionSource = fonteCampo,
              textStyle = LocalTextStyle.current.copy(
                color = Cor.text,
                fontSize = if (compacto) 12.5.sp else 13.5.sp
              ),
              cursorBrush = SolidColor(Cor.accent),
              modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focoCampo)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionUp -> {
                      aoSubirParaCabecalho()
                      true
                    }
                    Key.DirectionDown -> {
                      runCatching { focoEspaco.requestFocus() }
                      true
                    }
                    Key.DirectionRight -> {
                      runCatching { focosAtalhos[atalhoAtivo.ordinal].requestFocus() }
                      true
                    }
                    Key.DirectionLeft -> true
                    else -> false
                  }
                }
                .testTag("search_input_field")
            )
          }
        }

        // Botoes espaco, apagar e limpar
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          TeclaBusca(
            rotulo = "espaço",
            compacto = compacto,
            modifier = Modifier
              .weight(1f)
              .focusRequester(focoEspaco)
              .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                  Key.DirectionUp -> {
                    runCatching { focoCampo.requestFocus() }
                    true
                  }
                  Key.DirectionDown -> {
                    runCatching { focosTeclas[0][0].requestFocus() }
                    true
                  }
                  Key.DirectionRight -> {
                    runCatching { focoApagar.requestFocus() }
                    true
                  }
                  Key.DirectionLeft -> true
                  else -> false
                }
              }
          ) {
            if (termo.isNotEmpty() && !termo.endsWith(" ")) atualizar("$termo ")
          }
          TeclaBusca(
            rotulo = "apagar",
            compacto = compacto,
            modifier = Modifier
              .weight(1f)
              .focusRequester(focoApagar)
              .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                  Key.DirectionUp -> {
                    runCatching { focoCampo.requestFocus() }
                    true
                  }
                  Key.DirectionDown -> {
                    runCatching { focosTeclas[0][3].requestFocus() }
                    true
                  }
                  Key.DirectionLeft -> {
                    runCatching { focoEspaco.requestFocus() }
                    true
                  }
                  Key.DirectionRight -> {
                    if (termo.isNotEmpty()) {
                      runCatching { focoLimpar.requestFocus() }
                    } else {
                      focarGradeOuAtalho()
                    }
                    true
                  }
                  else -> false
                }
              }
          ) {
            if (termo.isNotEmpty()) atualizar(termo.dropLast(1))
          }
          if (termo.isNotEmpty()) {
            TeclaBusca(
              rotulo = "limpar",
              compacto = compacto,
              modifier = Modifier
                .weight(0.9f)
                .focusRequester(focoLimpar)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionUp -> {
                      runCatching { focoCampo.requestFocus() }
                      true
                    }
                    Key.DirectionDown -> {
                      runCatching { focosTeclas[0][5].requestFocus() }
                      true
                    }
                    Key.DirectionLeft -> {
                      runCatching { focoApagar.requestFocus() }
                      true
                    }
                    Key.DirectionRight -> {
                      focarGradeOuAtalho()
                      true
                    }
                    else -> false
                  }
                }
            ) {
              runCatching { focoApagar.requestFocus() }
              atualizar("")
            }
          }
        }

        // Grade 6x6 a-z e 0-9
        TECLAS_BUSCA.forEachIndexed { r, linha ->
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compacto) 4.dp else 6.dp)
          ) {
            linha.forEachIndexed { c, tecla ->
              TeclaBusca(
                rotulo = tecla,
                compacto = compacto,
                modifier = Modifier
                  .weight(1f)
                  .focusRequester(focosTeclas[r][c])
                  .onFocusChanged { if (it.isFocused) ultimaLinhaTecla = r }
                  .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                      Key.DirectionUp -> {
                        if (r == 0) {
                          val alvo = when {
                            c < 3 -> focoEspaco
                            c >= 4 && termo.isNotEmpty() -> focoLimpar
                            else -> focoApagar
                          }
                          runCatching { alvo.requestFocus() }
                        } else {
                          runCatching { focosTeclas[r - 1][c].requestFocus() }
                        }
                        true
                      }
                      Key.DirectionDown -> {
                        if (r < TECLAS_BUSCA.lastIndex) {
                          runCatching { focosTeclas[r + 1][c].requestFocus() }
                        }
                        true
                      }
                      Key.DirectionLeft -> {
                        if (c > 0) {
                          runCatching { focosTeclas[r][c - 1].requestFocus() }
                        }
                        true
                      }
                      Key.DirectionRight -> {
                        if (c < linha.lastIndex) {
                          runCatching { focosTeclas[r][c + 1].requestFocus() }
                        } else {
                          focarGradeOuAtalho()
                        }
                        true
                      }
                      else -> false
                    }
                  }
              ) {
                atualizar(termo + tecla)
              }
            }
          }
        }
      }

      // Painel direito: atalhos rapidos + grade de resultados
      Column(Modifier.weight(1f).fillMaxHeight()) {
        // Chips rapidos de 1 clique: Em Alta, Doramas, Filmes Religiosos, Lancamentos, Animes
        Row(
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 3.dp)
            .padding(bottom = if (compacto) 6.dp else 8.dp),
          horizontalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          AtalhoBusca.entries.forEachIndexed { idxChip, atalho ->
            val ativo = termo.isBlank() && atalhoAtivo == atalho
            ChipAtalhoBusca(
              texto = atalho.rotulo,
              ativo = ativo,
              compacto = compacto,
              tag = "search_shortcut_${atalho.name.lowercase()}",
              modifier = Modifier
                .focusRequester(focosAtalhos[idxChip])
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when (ev.key) {
                    Key.DirectionUp -> {
                      aoSubirParaCabecalho()
                      true
                    }
                    Key.DirectionDown -> {
                      focarGradePeloAtalho()
                      true
                    }
                    Key.DirectionLeft -> {
                      if (idxChip == 0) {
                        val linhaAlvo = ultimaLinhaTecla.coerceIn(0, TECLAS_BUSCA.lastIndex)
                        runCatching { focosTeclas[linhaAlvo][5].requestFocus() }
                      } else {
                        runCatching { focosAtalhos[idxChip - 1].requestFocus() }
                      }
                      true
                    }
                    Key.DirectionRight -> {
                      if (idxChip < AtalhoBusca.entries.lastIndex) {
                        runCatching { focosAtalhos[idxChip + 1].requestFocus() }
                      }
                      true
                    }
                    else -> false
                  }
                }
            ) {
              atualizar("")
              atalhoAtivo = atalho
            }
          }
        }

        Text(
          tituloGrade,
          color = Cor.text,
          fontSize = if (compacto) 13.sp else 15.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp,
          modifier = Modifier.padding(bottom = if (compacto) 8.dp else 12.dp)
        )

        when {
          carregando && listaVisivel.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Rodinha()
            }
          }

          listaVisivel.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  "Nada encontrado",
                  color = Cor.text,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold
                )
                Vao(6)
                Text(
                  "Tente outro nome ou escolha um atalho acima.",
                  color = Cor.muted,
                  fontSize = 13.sp
                )
              }
            }
          }

          else -> {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(larguraCard.dp),
              state = estadoGrade,
              contentPadding = PaddingValues(
                start = 4.dp,
                top = 4.dp,
                end = 4.dp,
                bottom = if (!ehTv) 104.dp else 20.dp
              ),
              horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp),
              verticalArrangement = Arrangement.spacedBy(if (compacto) 12.dp else 16.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              itensIndexadosDaGrade(
                items = listaVisivel,
                key = { _, item -> "${item.tipo.chave}:${item.id}" }
              ) { idx, item ->
                val rqCard = remember(idx) { FocusRequester() }
                DisposableEffect(idx, rqCard) {
                  focosCardsVisiveis[idx] = rqCard
                  onDispose {
                    if (focosCardsVisiveis[idx] === rqCard) {
                      focosCardsVisiveis.remove(idx)
                    }
                  }
                }
                Cartaz(
                  item = item,
                  largura = larguraCard,
                  modifier = Modifier
                    .focusRequester(rqCard)
                    .let { m -> if (idx == ultimoIndiceFocado) m.focusRequester(focoItemSelecionado) else m }
                    .onPreviewKeyEvent { ev ->
                      if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                      val info = estadoGrade.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                      when (ev.key) {
                        Key.DirectionLeft -> {
                          if (info == null || info.column == 0) {
                            val linhaAlvo = ultimaLinhaTecla.coerceIn(0, TECLAS_BUSCA.lastIndex)
                            runCatching { focosTeclas[linhaAlvo][5].requestFocus() }
                            true
                          } else {
                            false
                          }
                        }
                        Key.DirectionUp -> {
                          if (info != null && info.row == 0 && estadoGrade.firstVisibleItemIndex == 0 && estadoGrade.firstVisibleItemScrollOffset == 0) {
                            runCatching { focosAtalhos[atalhoAtivo.ordinal].requestFocus() }
                            true
                          } else {
                            false
                          }
                        }
                        else -> false
                      }
                    },
                  aoMudarFoco = { focado ->
                    if (focado) ultimoIndiceFocado = idx
                  }
                ) {
                  ultimoIndiceFocado = idx
                  aoAbrirTitulo(item)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ChipAtalhoBusca(
  texto: String,
  ativo: Boolean,
  compacto: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  Box(
    modifier
      .testTag(tag)
      .zIndex(if (destaque) 2f else 0f)
      .graphicsLayer {
        val escala = if (destaque) 1.05f else 1f
        scaleX = escala
        scaleY = escala
      }
      .clip(raioPilula)
      .background(
        when {
          destaque -> Cor.accent
          ativo -> Color(0xFF0E3A5C)
          else -> Color(0xFF162136)
        }
      )
      .border(
        width = if (destaque) 2.5.dp else if (ativo) 1.5.dp else 1.dp,
        color = when {
          destaque -> Color.White
          ativo -> Cor.accent
          else -> Cor.lineSoft
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 11.dp else 14.dp,
        vertical = if (compacto) 6.dp else 8.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      texto,
      color = when {
        destaque -> Cor.sobreAccent
        ativo -> Cor.accent
        else -> Cor.text
      },
      fontSize = if (compacto) 11.5.sp else 12.5.sp,
      fontWeight = if (destaque || ativo) FontWeight.Bold else FontWeight.SemiBold,
      maxLines = 1
    )
  }
}

@Composable
private fun TeclaBusca(
  rotulo: String,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focada by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focada || hovered

  Box(
    modifier
      .height(if (compacto) 30.dp else 36.dp)
      .zIndex(if (destaque) 2f else 0f)
      .graphicsLayer {
        val escala = if (destaque) 1.07f else 1f
        scaleX = escala
        scaleY = escala
      }
      .clip(RoundedCornerShape(7.dp))
      .background(if (destaque) Cor.accent else Color(0xFF162136))
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = if (destaque) Color.White else Cor.lineSoft,
        shape = RoundedCornerShape(7.dp)
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Text(
      rotulo,
      color = if (destaque) Cor.sobreAccent else Cor.text,
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = if (destaque) FontWeight.ExtraBold else FontWeight.Medium,
      maxLines = 1
    )
  }
}

private fun intercalar(a: List<Item>, b: List<Item>): List<Item> {
  val saida = ArrayList<Item>(a.size + b.size)
  val max = maxOf(a.size, b.size)
  for (i in 0 until max) {
    if (i < a.size) saida.add(a[i])
    if (i < b.size) saida.add(b[i])
  }
  return saida.distinctBy { "${it.tipo.chave}:${it.id}" }
}
