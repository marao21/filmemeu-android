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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.CanalTv
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.FavoritosNuvem
import com.filmemeu.app.data.FontePlaylistTv
import com.filmemeu.app.data.Iptv
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.player.PlayerActivity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Tela de TV ao vivo adaptada para smartphone e Smart TV, alimentada por listas M3U/IPTV.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaTvAoVivo(
  infantil: Boolean,
  compacto: Boolean,
  retrato: Boolean,
  ativo: Boolean,
  aoSubirParaCabecalho: () -> Unit,
  aoRegistrarFocarPrimeiroItem: ((() -> Unit)?) -> Unit = {},
  anuncioTv: AnuncioSistema? = null,
  acessoLiberado: Boolean = true,
  aoBloquearReproducao: () -> Unit = {}
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val perfilId = Conta.perfil?.id ?: "sozinho"

  val usuarioAtual by Conta.authStateFlow().collectAsStateWithLifecycle(
    initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
  )
  val uidAtual = usuarioAtual?.uid
  val ehAdmin = remember(uidAtual, usuarioAtual?.email, usuarioAtual?.isEmailVerified) { Conta.ehAdmin }
  val configNuvem by remember(uidAtual, ctx) {
    if (uidAtual != null) Iptv.observarConfigNuvem(ctx) else flowOf(null)
  }.collectAsStateWithLifecycle(initialValue = null)

  var fontes by remember(infantil, perfilId) { mutableStateOf(Iptv.fontesPara(ctx, infantil)) }
  var haListasOcultas by remember(infantil, perfilId) {
    mutableStateOf(Iptv.existemListasPadraoOcultas(ctx, infantil))
  }
  var fonteAtiva by remember(infantil, perfilId) {
    mutableStateOf<FontePlaylistTv?>(fontes.firstOrNull())
  }
  var mostrarGerenciarListas by remember(ehAdmin) { mutableStateOf(false) }

  var canais by remember { mutableStateOf<List<CanalTv>>(emptyList()) }
  var carregando by remember { mutableStateOf(fontes.isNotEmpty()) }
  var erro by remember { mutableStateOf<String?>(null) }
  var recarregarToken by remember { mutableIntStateOf(0) }
  var forcarRede by remember { mutableStateOf(false) }

  var buscaCanal by remember { mutableStateOf("") }
  var categoriaSelecionada by remember { mutableStateOf("Todos") }
  var favoritosEstado by remember(perfilId) { mutableStateOf(Iptv.favoritosEstado(ctx)) }

  LaunchedEffect(uidAtual, perfilId) {
    if (uidAtual == null) {
      favoritosEstado = Iptv.favoritosEstado(ctx)
      return@LaunchedEffect
    }
    FavoritosNuvem.observarFavoritosTv(ctx, uidAtual, perfilId).collect { estadoNuvem ->
      favoritosEstado = estadoNuvem
    }
  }

  val gridState = rememberLazyGridState()
  val inputMode = LocalInputModeManager.current
  val focoBuscaTv = remember { FocusRequester() }
  val focoPrimeiraFonte = remember { FocusRequester() }
  val focoPrimeiraCategoria = remember { FocusRequester() }
  val focoHeroTv = remember { FocusRequester() }
  val focoGerenciarListas = remember { FocusRequester() }
  val focoAtualizar = remember { FocusRequester() }
  val focosCanais = remember { mutableMapOf<Int, FocusRequester>() }

  fun focoDoCanal(indice: Int): FocusRequester = focosCanais.getOrPut(indice) { FocusRequester() }

  fun atualizarListas(selecionarChave: String? = null) {
    val novas = Iptv.fontesPara(ctx, infantil)
    fontes = novas
    haListasOcultas = Iptv.existemListasPadraoOcultas(ctx, infantil)
    val atualChave = fonteAtiva?.chave
    fonteAtiva = when {
      selecionarChave != null -> novas.firstOrNull { it.chave == selecionarChave } ?: novas.firstOrNull()
      atualChave != null -> novas.firstOrNull { it.chave == atualChave } ?: novas.firstOrNull()
      else -> novas.firstOrNull()
    }
    if (selecionarChave != null) {
      buscaCanal = ""
      escopo.launch { gridState.scrollToItem(0) }
    }
  }

  LaunchedEffect(configNuvem, infantil) {
    atualizarListas()
  }

  LaunchedEffect(fonteAtiva, recarregarToken) {
    val ativa = fonteAtiva
    if (ativa == null) {
      forcarRede = false
      canais = emptyList()
      erro = null
      carregando = false
      return@LaunchedEffect
    }
    carregando = true
    erro = null
    categoriaSelecionada = "Todos"
    try {
      val carregados = Iptv.carregarCanais(
        ctx = ctx,
        fonte = ativa,
        forcarAtualizacao = forcarRede
      )
      forcarRede = false
      canais = carregados
      if (carregados.isEmpty()) {
        erro = "Nenhum canal disponível nesta lista agora."
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      forcarRede = false
      canais = emptyList()
      erro = "Não foi possível carregar os canais agora. Confira a internet e tente novamente."
    } finally {
      carregando = false
    }
  }

  val categorias = remember(canais, favoritosEstado) {
    val cats = canais
      .map { it.categoria }
      .filter { it.isNotBlank() }
      .distinct()
      .sorted()
    buildList {
      add("Todos")
      if (canais.any { c -> Iptv.canalEhFavorito(c, favoritosEstado) }) add("Favoritos")
      addAll(cats)
    }
  }

  val canaisFiltrados = remember(canais, buscaCanal, categoriaSelecionada, favoritosEstado) {
    val termo = buscaCanal.trim().lowercase()
    canais.filter { canal ->
      val passaCat = when (categoriaSelecionada) {
        "Todos" -> true
        "Favoritos" -> Iptv.canalEhFavorito(canal, favoritosEstado)
        else -> canal.categoria == categoriaSelecionada
      }
      val passaBusca = termo.isEmpty() ||
        canal.nome.lowercase().contains(termo) ||
        canal.categoria.lowercase().contains(termo)
      passaCat && passaBusca
    }
  }

  val canalDestaque = remember(canaisFiltrados, favoritosEstado, buscaCanal) {
    if (buscaCanal.isNotBlank() || canaisFiltrados.isEmpty()) {
      null
    } else {
      canaisFiltrados.firstOrNull { c ->
        Iptv.canalEhFavorito(c, favoritosEstado)
      } ?: canaisFiltrados.first()
    }
  }

  fun canalEhFavorito(canal: CanalTv): Boolean =
    Iptv.canalEhFavorito(canal, favoritosEstado)

  fun abrirCanal(canal: CanalTv) {
    if (!acessoLiberado) {
      aoBloquearReproducao()
      return
    }
    val nomeLista = fonteAtiva?.rotulo ?: "TV ao Vivo"
    val fila = if (canaisFiltrados.any { it.url == canal.url || it.id == canal.id }) {
      canaisFiltrados
    } else {
      canais
    }
    val indice = fila.indexOfFirst { it.url == canal.url || it.id == canal.id }.coerceAtLeast(0)
    Iptv.definirFilaTv(fila, nomeLista)
    val alternativas = Iptv.alternativasParaCanal(canal)
    val principal = alternativas.firstOrNull()
    PlayerActivity.abrir(
      ctx = ctx,
      url = principal?.url ?: canal.url,
      referer = principal?.referer ?: canal.referer,
      titulo = canal.nome,
      cartaz = canal.logo,
      tipo = Tipo.FILME,
      id = 0,
      temporada = 1,
      episodio = 1,
      posicao = 0L,
      fundo = canal.logo,
      aoVivo = true,
      userAgent = principal?.userAgent ?: canal.userAgent,
      categoriaCanal = "$nomeLista · ${canal.categoria}",
      alternativasTv = alternativas,
      canalIndice = indice
    )
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color(0xFF0B1324),
            Cor.bg,
            Cor.bg
          )
        )
      )
  ) {
    if (ehTv) {
      GuiaTvBoxIptv(
        fontes = fontes,
        fonteAtiva = fonteAtiva,
        canais = canais,
        canaisFiltrados = canaisFiltrados,
        categorias = categorias,
        categoriaSelecionada = categoriaSelecionada,
        buscaCanal = buscaCanal,
        carregando = carregando,
        erro = erro,
        ehAdmin = ehAdmin,
        haListasOcultas = haListasOcultas,
        ativo = ativo && !mostrarGerenciarListas,
        compacto = compacto,
        acessoLiberado = acessoLiberado,
        canalEhFavorito = ::canalEhFavorito,
        aoSelecionarFonte = { fonte ->
          if (fonteAtiva?.chave != fonte.chave) {
            buscaCanal = ""
            fonteAtiva = fonte
          }
        },
        aoSelecionarCategoria = { cat -> categoriaSelecionada = cat },
        aoMudarBusca = { termo -> buscaCanal = termo },
        aoAbrirCanal = ::abrirCanal,
        aoAlternarFavorito = { canal ->
          favoritosEstado = Iptv.alternarFavorito(ctx, canal)
        },
        aoAtualizar = {
          forcarRede = true
          recarregarToken++
        },
        aoAbrirGerenciarListas = { mostrarGerenciarListas = true },
        aoRestaurarPadrao = {
          escopo.launch {
            Iptv.restaurarListasPadraoAdmin(ctx)
            atualizarListas()
          }
        },
        aoSubirParaCabecalho = aoSubirParaCabecalho,
        aoRegistrarFocarPrimeiroItem = aoRegistrarFocarPrimeiroItem,
        anuncioTv = anuncioTv
      )
    } else {
      val paddingH = if (compacto) 14.dp else 26.dp
      val usarLayoutLargo = !retrato && maxWidth >= 680.dp
      val colunas = when {
        maxWidth >= 1040.dp -> 4
        maxWidth >= 680.dp -> 3
        maxWidth >= 320.dp -> 2
        else -> 1
      }

      fun focarInicioDaGrade() {
        if (canalDestaque != null) {
          escopo.launch {
            gridState.scrollToItem(0)
            delay(24)
            runCatching { focoHeroTv.requestFocus() }
          }
        } else if (canaisFiltrados.isNotEmpty()) {
          escopo.launch {
            gridState.scrollToItem(0)
            delay(24)
            runCatching { focoDoCanal(0).requestFocus() }
          }
        }
      }

      fun focarTopoAcimaDaGrade() {
        when {
          fonteAtiva != null && categorias.size > 1 -> runCatching { focoPrimeiraCategoria.requestFocus() }
          fonteAtiva != null && usarLayoutLargo -> runCatching { focoBuscaTv.requestFocus() }
          fontes.isNotEmpty() || ehAdmin -> runCatching { focoPrimeiraFonte.requestFocus() }
          fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus() }
          else -> aoSubirParaCabecalho()
        }
      }

      LaunchedEffect(ativo, usarLayoutLargo, fonteAtiva != null, fontes.size, ehAdmin) {
        aoRegistrarFocarPrimeiroItem {
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          val focou = when {
            !usarLayoutLargo && fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus(); true }.getOrDefault(false)
            fontes.isNotEmpty() || ehAdmin -> runCatching { focoPrimeiraFonte.requestFocus(); true }.getOrDefault(false)
            fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus(); true }.getOrDefault(false)
            else -> false
          }
          if (!focou) {
            runCatching { focoAtualizar.requestFocus() }
          }
        }
      }

      Column(
        Modifier
          .fillMaxSize()
          .padding(top = if (compacto) 6.dp else 10.dp)
      ) {
      // Cabecalho da secao TV ao Vivo com emblema luminoso, contador ao vivo e acoes
      Row(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f)
        ) {
          Box(
            Modifier
              .size(if (compacto) 40.dp else 44.dp)
              .clip(RoundedCornerShape(13.dp))
              .background(
                Brush.linearGradient(
                  listOf(Cor.accent.copy(alpha = 0.28f), Cor.accentStrong.copy(alpha = 0.14f))
                )
              )
              .border(1.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Rounded.LiveTv,
              contentDescription = "TV ao vivo",
              tint = Cor.accent,
              modifier = Modifier.size(if (compacto) 21.dp else 23.dp)
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "TV ao Vivo",
                color = Color.White,
                fontSize = if (compacto) 19.sp else 23.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
              )
              Row(
                Modifier
                  .clip(raioPilula)
                  .background(Color(0x33EF4444))
                  .border(1.dp, Color(0x80EF4444), raioPilula)
                  .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                PontoAoVivoPulsante(tamanho = 6.dp)
                Text(
                  text = when {
                    fonteAtiva == null -> "SEM LISTA"
                    carregando -> "CARREGANDO"
                    else -> "${canaisFiltrados.size} CANAIS"
                  },
                  color = Color(0xFFFECACA),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp
                )
              }
            }
            Text(
              text = fonteAtiva?.let { "Sinal ativo: ${it.rotulo}" } ?: "Nenhuma lista selecionada",
              color = Color(0xFF94A3B8),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (ehAdmin) {
            BotaoGerenciarListasTv(
              compacto = compacto,
              focoBotao = focoGerenciarListas,
              aoTocar = { mostrarGerenciarListas = true },
              aoSubir = aoSubirParaCabecalho,
              aoDescer = {
                when {
                  !usarLayoutLargo && fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus() }
                  fontes.isNotEmpty() || ehAdmin -> runCatching { focoPrimeiraFonte.requestFocus() }
                  else -> focarInicioDaGrade()
                }
              }
            )
          }
          BotaoAtualizarTv(
            carregando = carregando || fonteAtiva == null,
            focoBotao = focoAtualizar,
            aoTocar = {
              forcarRede = true
              recarregarToken++
            },
            aoSubir = aoSubirParaCabecalho,
            aoDescer = {
              when {
                !usarLayoutLargo && fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus() }
                fontes.isNotEmpty() || ehAdmin -> runCatching { focoPrimeiraFonte.requestFocus() }
                else -> focarInicioDaGrade()
              }
            }
          )
        }
      }

      Spacer(Modifier.height(if (compacto) 10.dp else 12.dp))

      // No smartphone em modo retrato, a busca ganha largura total acima das pilulas; na TV e telas largas fica ao lado das categorias.
      if (!usarLayoutLargo && fonteAtiva != null) {
        CampoBuscaTv(
          valor = buscaCanal,
          aoMudar = { buscaCanal = it },
          focoCampo = focoBuscaTv,
          aoSubir = aoSubirParaCabecalho,
          aoDescer = {
            if (fontes.isNotEmpty() || ehAdmin) {
              runCatching { focoPrimeiraFonte.requestFocus() }
            } else {
              focarInicioDaGrade()
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = paddingH)
        )
        Spacer(Modifier.height(10.dp))
      }

      // Faixa de playlists IPTV (padrao + adicionadas pelo administrador)
      LazyRow(
        contentPadding = PaddingValues(horizontal = paddingH),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        itemsIndexed(fontes, key = { _, f -> f.chave }) { idx, fonte ->
          val selecionada = fonte.chave == fonteAtiva?.chave
          PilulaTvFiltro(
            texto = fonte.rotulo,
            selecionada = selecionada,
            tag = "tv_playlist_${fonte.chave}",
            modifier = Modifier
              .then(if (idx == 0) Modifier.focusRequester(focoPrimeiraFonte) else Modifier),
            aoSubir = {
              if (!usarLayoutLargo && fonteAtiva != null) {
                runCatching { focoBuscaTv.requestFocus() }
              } else {
                aoSubirParaCabecalho()
              }
            },
            aoDescer = {
              when {
                usarLayoutLargo && fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus() }
                fonteAtiva != null && categorias.size > 1 -> runCatching { focoPrimeiraCategoria.requestFocus() }
                else -> focarInicioDaGrade()
              }
            }
          ) {
            if (fonteAtiva?.chave != fonte.chave) {
              buscaCanal = ""
              fonteAtiva = fonte
              escopo.launch { gridState.scrollToItem(0) }
            }
          }
        }

        if (ehAdmin) {
          item(key = "__adicionar_lista__") {
            PilulaTvFiltro(
              texto = "+ Adicionar lista",
              selecionada = false,
              tag = "tv_add_playlist_chip",
              modifier = Modifier
                .then(if (fontes.isEmpty()) Modifier.focusRequester(focoPrimeiraFonte) else Modifier),
              aoSubir = {
                if (!usarLayoutLargo && fonteAtiva != null) {
                  runCatching { focoBuscaTv.requestFocus() }
                } else {
                  aoSubirParaCabecalho()
                }
              },
              aoDescer = {
                when {
                  usarLayoutLargo && fonteAtiva != null -> runCatching { focoBuscaTv.requestFocus() }
                  fonteAtiva != null && categorias.size > 1 -> runCatching { focoPrimeiraCategoria.requestFocus() }
                  else -> focarInicioDaGrade()
                }
              }
            ) {
              mostrarGerenciarListas = true
            }
          }
        }
      }

      if (fonteAtiva != null && (usarLayoutLargo || categorias.size > 1)) {
        Spacer(Modifier.height(8.dp))
        if (usarLayoutLargo) {
          Row(
            Modifier
              .fillMaxWidth()
              .padding(horizontal = paddingH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            CampoBuscaTv(
              valor = buscaCanal,
              aoMudar = { buscaCanal = it },
              focoCampo = focoBuscaTv,
              aoSubir = {
                if (fontes.isNotEmpty() || ehAdmin) {
                  runCatching { focoPrimeiraFonte.requestFocus() }
                } else {
                  aoSubirParaCabecalho()
                }
              },
              aoDescer = { focarInicioDaGrade() },
              aoDireita = if (categorias.size > 1) {
                { runCatching { focoPrimeiraCategoria.requestFocus() } }
              } else {
                null
              },
              modifier = Modifier.width(260.dp)
            )
            if (categorias.size > 1) {
              LazyRow(
                modifier = Modifier.weight(1f),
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
                    tag = "tv_category_${cat.lowercase()}",
                    modifier = if (catIdx == 0) Modifier.focusRequester(focoPrimeiraCategoria) else Modifier,
                    aoSubir = {
                      if (fontes.isNotEmpty() || ehAdmin) {
                        runCatching { focoPrimeiraFonte.requestFocus() }
                      } else {
                        aoSubirParaCabecalho()
                      }
                    },
                    aoDescer = { focarInicioDaGrade() }
                  ) {
                    categoriaSelecionada = cat
                    escopo.launch { gridState.scrollToItem(0) }
                  }
                }
              }
            }
          }
        } else if (categorias.size > 1) {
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
                tag = "tv_category_${cat.lowercase()}",
                modifier = if (catIdx == 0) Modifier.focusRequester(focoPrimeiraCategoria) else Modifier,
                aoSubir = {
                  if (fontes.isNotEmpty() || ehAdmin) {
                    runCatching { focoPrimeiraFonte.requestFocus() }
                  } else {
                    runCatching { focoBuscaTv.requestFocus() }
                  }
                },
                aoDescer = { focarInicioDaGrade() }
              ) {
                categoriaSelecionada = cat
                escopo.launch { gridState.scrollToItem(0) }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(if (compacto) 10.dp else 12.dp))

      if (anuncioTv != null) {
        FaixaAnuncioTv(
          anuncio = anuncioTv,
          compacto = compacto,
          modifier = Modifier.padding(horizontal = paddingH)
        )
        Spacer(Modifier.height(8.dp))
      }

      Box(Modifier.weight(1f).fillMaxWidth()) {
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
                    mostrarGerenciarListas = true
                  }
                  if (haListasOcultas) {
                    Botao(
                      texto = "Restaurar padrão",
                      jeito = Jeito.COMUM,
                      modifier = Modifier.testTag("tv_restore_defaults_empty_button")
                    ) {
                      escopo.launch {
                        Iptv.restaurarListasPadraoAdmin(ctx)
                        atualizarListas()
                      }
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
                text = "Carregando canais de ${ativa.rotulo}...",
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
                text = erro!!,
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
                  forcarRede = true
                  recarregarToken++
                }
                if (ehAdmin) {
                  Botao(
                    texto = "Gerenciar listas",
                    jeito = Jeito.COMUM,
                    modifier = Modifier.testTag("tv_error_manage_playlists_button")
                  ) {
                    mostrarGerenciarListas = true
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
                  buscaCanal = ""
                  categoriaSelecionada = "Todos"
                }
              }
            }
          }
          else -> {
            LazyVerticalGrid(
              state = gridState,
              columns = GridCells.Fixed(colunas),
              contentPadding = PaddingValues(
                start = paddingH,
                end = paddingH,
                top = 4.dp,
                bottom = if (ehTv) 32.dp else 112.dp
              ),
              horizontalArrangement = Arrangement.spacedBy(if (ehTv) 16.dp else 12.dp),
              verticalArrangement = Arrangement.spacedBy(if (ehTv) 16.dp else 12.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("tv_channels_grid")
            ) {
              if (canalDestaque != null) {
                val indiceHero = canaisFiltrados.indexOfFirst {
                  it.url == canalDestaque.url || it.id == canalDestaque.id
                }.coerceAtLeast(0)
                item(
                  key = "__destaque_tv__",
                  span = { GridItemSpan(colunas) }
                ) {
                  BannerDestaqueCanalTv(
                    canal = canalDestaque,
                    indiceNumero = indiceHero + 1,
                    nomeLista = ativa.rotulo,
                    favorito = canalEhFavorito(canalDestaque),
                    ehTv = ehTv,
                    compacto = compacto,
                    focoPrincipal = focoHeroTv,
                    aoSubir = { focarTopoAcimaDaGrade() },
                    aoDescer = {
                      if (canaisFiltrados.isNotEmpty()) {
                        val focou = runCatching { focoDoCanal(0).requestFocus(); true }.getOrDefault(false)
                        if (!focou) {
                          escopo.launch {
                            gridState.animateScrollToItem(1)
                            delay(24)
                            runCatching { focoDoCanal(0).requestFocus() }
                          }
                        }
                      }
                    },
                    aoAssistir = { abrirCanal(canalDestaque) },
                    aoFavoritar = {
                      favoritosEstado = Iptv.alternarFavorito(ctx, canalDestaque)
                    }
                  )
                }
              }

              val offsetHero = if (canalDestaque != null) 1 else 0
              itemsIndexed(
                items = canaisFiltrados,
                key = { idx, c -> "${c.url}#$idx" }
              ) { idx, canal ->
                CardCanalTvVisual(
                  canal = canal,
                  numeroCanal = idx + 1,
                  favorito = canalEhFavorito(canal),
                  ehTv = ehTv,
                  compacto = compacto,
                  focoCard = focoDoCanal(idx),
                  aoNavegarVertical = { subir ->
                    if (subir) {
                      if (idx < colunas) {
                        if (canalDestaque != null) {
                          val focouHero = runCatching { focoHeroTv.requestFocus(); true }.getOrDefault(false)
                          if (!focouHero) {
                            escopo.launch {
                              gridState.animateScrollToItem(0)
                              delay(24)
                              runCatching { focoHeroTv.requestFocus() }
                            }
                          }
                        } else {
                          focarTopoAcimaDaGrade()
                        }
                      } else {
                        val alvo = idx - colunas
                        val focou = runCatching { focoDoCanal(alvo).requestFocus(); true }.getOrDefault(false)
                        if (!focou) {
                          escopo.launch {
                            gridState.animateScrollToItem((offsetHero + alvo).coerceAtLeast(0))
                            delay(24)
                            runCatching { focoDoCanal(alvo).requestFocus() }
                          }
                        }
                      }
                      true
                    } else {
                      val proximo = idx + colunas
                      val alvo = when {
                        proximo <= canaisFiltrados.lastIndex -> proximo
                        (idx / colunas) < (canaisFiltrados.lastIndex / colunas) -> canaisFiltrados.lastIndex
                        else -> -1
                      }
                      if (alvo >= 0) {
                        val focou = runCatching { focoDoCanal(alvo).requestFocus(); true }.getOrDefault(false)
                        if (!focou) {
                          escopo.launch {
                            gridState.animateScrollToItem((offsetHero + alvo).coerceAtLeast(0))
                            delay(24)
                            runCatching { focoDoCanal(alvo).requestFocus() }
                          }
                        }
                      }
                      true
                    }
                  },
                  aoAssistir = { abrirCanal(canal) },
                  aoFavoritar = {
                    favoritosEstado = Iptv.alternarFavorito(ctx, canal)
                  }
                )
              }
            }
          }
        }
      }
    }
    }

    if (mostrarGerenciarListas && ehAdmin) {
      ModalGerenciarListasTv(
        fontes = fontes,
        fonteAtiva = fonteAtiva,
        haListasOcultas = haListasOcultas,
        compacto = compacto,
        aoSelecionarFonte = { f ->
          fonteAtiva = f
          buscaCanal = ""
          mostrarGerenciarListas = false
        },
        aoAdicionar = { nome, url ->
          val res = Iptv.adicionarListaAdmin(ctx, nome, url)
          res.onSuccess { adicionada ->
            atualizarListas(selecionarChave = adicionada.chave)
          }
          res
        },
        aoExcluir = { f ->
          val res = Iptv.excluirListaAdmin(ctx, f)
          if (res.isSuccess) {
            atualizarListas()
          }
          res
        },
        aoRestaurarPadrao = {
          val res = Iptv.restaurarListasPadraoAdmin(ctx)
          if (res.isSuccess) {
            atualizarListas()
          }
          res
        },
        aoFechar = { mostrarGerenciarListas = false }
      )
    }
  }
}

@Composable
private fun ModalGerenciarListasTv(
  fontes: List<FontePlaylistTv>,
  fonteAtiva: FontePlaylistTv?,
  haListasOcultas: Boolean,
  compacto: Boolean,
  aoSelecionarFonte: (FontePlaylistTv) -> Unit,
  aoAdicionar: suspend (nome: String?, url: String) -> Result<FontePlaylistTv>,
  aoExcluir: suspend (FontePlaylistTv) -> Result<Unit>,
  aoRestaurarPadrao: suspend () -> Result<Unit>,
  aoFechar: () -> Unit
) {
  BackHandler(onBack = aoFechar)

  val escopoModal = rememberCoroutineScope()
  var nomeNovo by remember { mutableStateOf("") }
  var urlNova by remember { mutableStateOf("") }
  var salvando by remember { mutableStateOf(false) }
  var erroForm by remember { mutableStateOf<String?>(null) }
  var sucessoForm by remember { mutableStateOf<String?>(null) }

  fun tentarAdicionar() {
    if (salvando) return
    salvando = true
    erroForm = null
    sucessoForm = null
    escopoModal.launch {
      val res = aoAdicionar(nomeNovo.trim().ifBlank { null }, urlNova)
      salvando = false
      res.onSuccess {
        nomeNovo = ""
        urlNova = ""
        erroForm = null
        sucessoForm = "Lista salva para todos os usuários!"
      }.onFailure { err ->
        erroForm = err.message ?: "Não foi possível salvar esta lista."
        sucessoForm = null
      }
    }
  }

  fun tentarExcluir(fonte: FontePlaylistTv) {
    if (salvando) return
    salvando = true
    erroForm = null
    sucessoForm = null
    escopoModal.launch {
      val res = aoExcluir(fonte)
      salvando = false
      res.onSuccess {
        sucessoForm = "Lista \"${fonte.rotulo}\" removida."
      }.onFailure { err ->
        erroForm = err.message ?: "Não foi possível remover esta lista."
      }
    }
  }

  fun tentarRestaurar() {
    if (salvando) return
    salvando = true
    erroForm = null
    sucessoForm = null
    escopoModal.launch {
      val res = aoRestaurarPadrao()
      salvando = false
      res.onSuccess {
        sucessoForm = "Listas padrão restauradas."
      }.onFailure { err ->
        erroForm = err.message ?: "Não foi possível restaurar as listas."
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xCC05060A))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { aoFechar() }
      .padding(if (compacto) 14.dp else 24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 620.dp)
        .heightIn(max = 680.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(Cor.panel)
        .border(1.dp, Cor.lineSoft, RoundedCornerShape(16.dp))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null
        ) {}
        .padding(if (compacto) 16.dp else 22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(Modifier.weight(1f)) {
          Text(
            text = "Gerenciar listas de TV",
            color = Cor.text,
            fontSize = if (compacto) 17.sp else 19.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Text(
            text = "Adicione links M3U/M3U8 ou exclua listas que não quiser usar.",
            color = Cor.muted,
            fontSize = 12.sp
          )
        }
        val fonteFechar = remember { MutableInteractionSource() }
        val fecharFocado by fonteFechar.collectIsFocusedAsState()
        Box(
          Modifier
            .testTag("tv_playlists_close_button")
            .size(48.dp)
            .clip(CircleShape)
            .background(if (fecharFocado) Color.White else Cor.bgSoft)
            .border(1.dp, if (fecharFocado) Color.White else Cor.lineSoft, CircleShape)
            .focusable(interactionSource = fonteFechar)
            .aoConfirmarTecla(aoConfirmar = aoFechar)
            .clickable(interactionSource = fonteFechar, indication = null) { aoFechar() },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Fechar gerenciador de listas",
            tint = if (fecharFocado) Cor.bg else Cor.text,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Column(
        Modifier
          .fillMaxWidth()
          .clip(raio)
          .background(Cor.bgSoft)
          .border(1.dp, Cor.line, raio)
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "Adicionar link M3U / M3U8",
          color = Cor.text,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
        Campo(
          rotulo = "Nome da lista (opcional)",
          valor = nomeNovo,
          aoMudar = { nomeNovo = it; erroForm = null; sucessoForm = null },
          dica = "Ex: Brasil IPTV",
          compacto = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tv_playlist_name_input")
        )
        Campo(
          rotulo = "Link da lista (.m3u ou .m3u8)",
          valor = urlNova,
          aoMudar = { urlNova = it; erroForm = null; sucessoForm = null },
          dica = "https://.../lista.m3u",
          compacto = true,
          acaoDoTeclado = ImeAction.Done,
          aoEnviar = { tentarAdicionar() },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tv_playlist_url_input")
        )
        if (erroForm != null) {
          Text(
            text = erroForm!!,
            color = Cor.danger,
            fontSize = 12.sp
          )
        } else if (sucessoForm != null) {
          Text(
            text = sucessoForm!!,
            color = Cor.mp4,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Botao(
            texto = if (salvando) "Salvando..." else "+ Adicionar",
            jeito = Jeito.PRIMARIO,
            pequeno = true,
            ligado = !salvando,
            modifier = Modifier.testTag("tv_playlist_add_submit_button")
          ) {
            tentarAdicionar()
          }
          if (haListasOcultas) {
            Botao(
              texto = "Restaurar padrão",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !salvando,
              modifier = Modifier.testTag("tv_playlists_restore_button")
            ) {
              tentarRestaurar()
            }
          }
        }
      }

      Text(
        text = "Listas ativas (${fontes.size})",
        color = Cor.muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
      )

      if (fontes.isEmpty()) {
        Text(
          text = "Nenhuma lista ativa no momento.",
          color = Cor.muted,
          fontSize = 13.sp,
          modifier = Modifier.padding(vertical = 8.dp)
        )
      } else {
        LazyColumn(
          Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(fontes, key = { it.chave }) { f ->
            val ativa = f.chave == fonteAtiva?.chave
            val fonteRow = remember { MutableInteractionSource() }
            val rowFocada by fonteRow.collectIsFocusedAsState()
            val fonteExcluir = remember { MutableInteractionSource() }
            val excluirFocado by fonteExcluir.collectIsFocusedAsState()

            Row(
              Modifier
                .fillMaxWidth()
                .clip(raio8)
                .background(if (ativa) Color(0xFF132238) else Cor.bgSoft)
                .border(
                  width = if (rowFocada || ativa) 1.5.dp else 1.dp,
                  color = when {
                    rowFocada -> Color.White
                    ativa -> Cor.accent
                    else -> Cor.line
                  },
                  shape = raio8
                )
                .focusable(interactionSource = fonteRow)
                .aoConfirmarTecla { aoSelecionarFonte(f) }
                .clickable(interactionSource = fonteRow, indication = null) { aoSelecionarFonte(f) }
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Column(Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = f.rotulo,
                    color = Cor.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Text(
                    text = if (f.personalizada) "Pessoal" else "Padrão",
                    color = if (f.personalizada) Cor.accent else Cor.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                      .clip(raioPilula)
                      .background(Cor.bg)
                      .padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
                Text(
                  text = f.url,
                  color = Cor.muted,
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Box(
                Modifier
                  .testTag("tv_delete_playlist_${f.chave}")
                  .semantics { contentDescription = "Excluir lista ${f.rotulo}" }
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(if (excluirFocado) Cor.danger else Color(0x1FF87171))
                  .border(
                    width = if (excluirFocado) 2.dp else 1.dp,
                    color = if (excluirFocado) Color.White else Color(0x44F87171),
                    shape = CircleShape
                  )
                  .focusable(enabled = !salvando, interactionSource = fonteExcluir)
                  .aoConfirmarTecla(habilitado = !salvando) { tentarExcluir(f) }
                  .clickable(enabled = !salvando, interactionSource = fonteExcluir, indication = null) { tentarExcluir(f) },
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = null,
                  tint = if (excluirFocado) Color.White else Cor.danger,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      }

      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
      ) {
        Botao(
          texto = "Fechar",
          jeito = Jeito.FANTASMA,
          pequeno = true,
          modifier = Modifier.testTag("tv_playlists_done_button")
        ) {
          aoFechar()
        }
      }
    }
  }
}
