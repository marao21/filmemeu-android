package com.filmemeu.app.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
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
import androidx.compose.ui.focus.focusProperties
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.filmemeu.app.data.CanalTv
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.FontePlaylistTv
import com.filmemeu.app.data.Iptv
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.player.PlayerActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Tela de TV ao vivo alimentada pelas listas abertas do repositorio `iptv-org/iptv`.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaTvAoVivo(
  infantil: Boolean,
  compacto: Boolean,
  retrato: Boolean,
  ativo: Boolean,
  aoSubirParaCabecalho: () -> Unit,
  aoRegistrarFocarPrimeiroItem: ((() -> Unit)?) -> Unit = {}
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val perfilId = Conta.perfil?.id ?: "sozinho"

  val fontes = remember(infantil) { Iptv.fontesPara(infantil) }
  var fonteAtiva by remember(infantil) { mutableStateOf(fontes.first()) }
  var canais by remember { mutableStateOf<List<CanalTv>>(emptyList()) }
  var carregando by remember { mutableStateOf(true) }
  var erro by remember { mutableStateOf<String?>(null) }
  var recarregarToken by remember { mutableIntStateOf(0) }
  var forcarRede by remember { mutableStateOf(false) }

  var buscaCanal by remember { mutableStateOf("") }
  var categoriaSelecionada by remember { mutableStateOf("Todos") }
  var favoritos by remember(perfilId) { mutableStateOf(Iptv.favoritos(ctx)) }

  val gridState = rememberLazyGridState()
  val focoPrimeiraFonte = remember { FocusRequester() }

  LaunchedEffect(ativo) {
    aoRegistrarFocarPrimeiroItem {
      runCatching { focoPrimeiraFonte.requestFocus() }
    }
  }

  LaunchedEffect(fonteAtiva, recarregarToken) {
    carregando = true
    erro = null
    categoriaSelecionada = "Todos"
    try {
      val carregados = Iptv.carregarCanais(
        ctx = ctx,
        fonte = fonteAtiva,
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

  val categorias = remember(canais, favoritos) {
    val cats = canais
      .map { it.categoria }
      .filter { it.isNotBlank() }
      .distinct()
      .sorted()
    buildList {
      add("Todos")
      if (canais.any { it.url in favoritos }) add("Favoritos")
      addAll(cats)
    }
  }

  val canaisFiltrados = remember(canais, buscaCanal, categoriaSelecionada, favoritos) {
    val termo = buscaCanal.trim().lowercase()
    canais.filter { canal ->
      val passaCat = when (categoriaSelecionada) {
        "Todos" -> true
        "Favoritos" -> canal.url in favoritos
        else -> canal.categoria == categoriaSelecionada
      }
      val passaBusca = termo.isEmpty() ||
        canal.nome.lowercase().contains(termo) ||
        canal.categoria.lowercase().contains(termo)
      passaCat && passaBusca
    }
  }

  fun abrirCanal(canal: CanalTv) {
    PlayerActivity.abrir(
      ctx = ctx,
      url = canal.url,
      referer = canal.referer,
      titulo = canal.nome,
      cartaz = canal.logo,
      tipo = Tipo.FILME,
      id = 0,
      temporada = 1,
      episodio = 1,
      posicao = 0L,
      fundo = canal.logo,
      aoVivo = true,
      userAgent = canal.userAgent,
      categoriaCanal = "${fonteAtiva.rotulo} · ${canal.categoria}"
    )
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Cor.bg)
  ) {
    val paddingH = if (compacto) 14.dp else 24.dp
    val colunas = when {
      maxWidth >= 1040.dp -> 4
      maxWidth >= 700.dp -> 3
      maxWidth >= 460.dp -> 2
      else -> 1
    }

    Column(
      Modifier
        .fillMaxSize()
        .padding(top = if (compacto) 6.dp else 10.dp)
    ) {
      // Faixa superior da TV ao Vivo: titulo + selo iptv-org + botao atualizar
      Row(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f)
        ) {
          Box(
            Modifier
              .size(if (compacto) 34.dp else 38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Cor.accent.copy(alpha = 0.16f))
              .border(1.dp, Cor.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Rounded.LiveTv,
              contentDescription = "TV ao vivo",
              tint = Cor.accent,
              modifier = Modifier.size(if (compacto) 18.dp else 20.dp)
            )
          }
          Column {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "TV ao Vivo",
                color = Cor.text,
                fontSize = if (compacto) 18.sp else 21.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
              )
              Box(
                Modifier
                  .clip(raioPilula)
                  .background(Color(0x2EEF4444))
                  .border(1.dp, Color(0x66EF4444), raioPilula)
                  .padding(horizontal = 8.dp, vertical = 2.dp)
              ) {
                Text(
                  text = if (carregando) "CARREGANDO" else "${canaisFiltrados.size} CANAIS",
                  color = Color(0xFFFCA5A5),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.6.sp
                )
              }
            }
            Text(
              text = "Canais abertos e gratuitos (${fonteAtiva.rotulo})",
              color = Cor.muted,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        BotaoAtualizarTv(
          carregando = carregando,
          aoTocar = {
            forcarRede = true
            recarregarToken++
          },
          aoSubir = aoSubirParaCabecalho
        )
      }

      Spacer(Modifier.height(10.dp))

      // Playlists principais (Brasil, Portugues, Esportes, Filmes, Noticias, Infantil...)
      LazyRow(
        contentPadding = PaddingValues(horizontal = paddingH),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        itemsIndexed(fontes, key = { _, f -> f.chave }) { idx, fonte ->
          val selecionada = fonte.chave == fonteAtiva.chave
          PilulaTvFiltro(
            texto = fonte.rotulo,
            selecionada = selecionada,
            tag = "tv_playlist_${fonte.chave}",
            modifier = Modifier
              .then(if (idx == 0) Modifier.focusRequester(focoPrimeiraFonte) else Modifier)
              .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                  aoSubirParaCabecalho()
                  true
                } else {
                  false
                }
              }
          ) {
            if (fonteAtiva.chave != fonte.chave) {
              buscaCanal = ""
              fonteAtiva = fonte
              escopo.launch { gridState.scrollToItem(0) }
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      // Busca rapida + filtros de subcategoria do M3U
      Row(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Campo(
          rotulo = null,
          valor = buscaCanal,
          aoMudar = { buscaCanal = it },
          dica = "Buscar canal...",
          modifier = Modifier
            .width(if (retrato) 170.dp else 240.dp)
            .testTag("tv_search_input")
        )

        if (categorias.size > 1) {
          LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            itemsIndexed(categorias, key = { _, cat -> cat }) { _, cat ->
              PilulaTvFiltro(
                texto = cat,
                selecionada = categoriaSelecionada == cat,
                compacta = true,
                tag = "tv_category_${cat.lowercase()}"
              ) {
                categoriaSelecionada = cat
                escopo.launch { gridState.scrollToItem(0) }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
          carregando && canais.isEmpty() -> {
            Column(
              Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Rodinha()
              Spacer(Modifier.height(12.dp))
              Text(
                text = "Carregando canais de ${fonteAtiva.rotulo}...",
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
              Botao(
                texto = "Tentar novamente",
                jeito = Jeito.PRIMARIO,
                modifier = Modifier.testTag("tv_retry_button")
              ) {
                forcarRede = true
                recarregarToken++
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
                bottom = if (ehTv) 28.dp else 96.dp
              ),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("tv_channels_grid")
            ) {
              itemsIndexed(
                items = canaisFiltrados,
                key = { idx, c -> "${c.url}#$idx" }
              ) { idx, canal ->
                CardCanalTv(
                  canal = canal,
                  favorito = canal.url in favoritos,
                  compacto = compacto,
                  naPrimeiraLinha = idx < colunas,
                  aoSubirPrimeiraLinha = aoSubirParaCabecalho,
                  aoAssistir = { abrirCanal(canal) },
                  aoFavoritar = {
                    favoritos = Iptv.alternarFavorito(ctx, canal.url)
                  }
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BotaoAtualizarTv(
  carregando: Boolean,
  aoTocar: () -> Unit,
  aoSubir: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  Box(
    Modifier
      .testTag("tv_refresh_button")
      .size(48.dp)
      .clip(CircleShape)
      .background(if (destaque) Color.White else Cor.panel)
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else Cor.lineSoft,
        shape = CircleShape
      )
      .hoverable(enabled = !carregando, interactionSource = fonte)
      .focusable(enabled = !carregando, interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
          aoSubir()
          true
        } else {
          false
        }
      }
      .aoConfirmarTecla(habilitado = !carregando, aoConfirmar = aoTocar)
      .clickable(enabled = !carregando, interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Refresh,
      contentDescription = "Atualizar canais",
      tint = if (destaque) Cor.bg else Cor.text,
      modifier = Modifier.size(20.dp)
    )
  }
}

@Composable
private fun PilulaTvFiltro(
  texto: String,
  selecionada: Boolean,
  compacta: Boolean = false,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focada by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focada || hovered

  Box(
    modifier = modifier
      .testTag(tag)
      .heightIn(min = if (compacta) 38.dp else 44.dp)
      .clip(raioPilula)
      .background(
        when {
          destaque -> Color.White
          selecionada -> Cor.accent
          else -> Cor.panel
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = when {
          destaque -> Color.White
          selecionada -> Cor.accent
          else -> Cor.lineSoft
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacta) 12.dp else 16.dp,
        vertical = if (compacta) 7.dp else 9.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = texto,
      color = when {
        destaque -> Color(0xFF090A0F)
        selecionada -> Cor.sobreAccent
        else -> Cor.text
      },
      fontSize = if (compacta) 12.sp else 13.sp,
      fontWeight = if (selecionada || destaque) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1
    )
  }
}

@Composable
private fun CardCanalTv(
  canal: CanalTv,
  favorito: Boolean,
  compacto: Boolean,
  naPrimeiraLinha: Boolean,
  aoSubirPrimeiraLinha: () -> Unit,
  aoAssistir: () -> Unit,
  aoFavoritar: () -> Unit
) {
  val ctx = LocalContext.current
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  val fonteFav = remember { MutableInteractionSource() }
  val favFocado by fonteFav.collectIsFocusedAsState()
  val favHovered by fonteFav.collectIsHoveredAsState()
  val favDestaque = favFocado || favHovered

  var logoFalhou by remember(canal.logo) { mutableStateOf(false) }

  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = if (compacto) 76.dp else 84.dp)
      .clip(raio)
      .background(
        Brush.horizontalGradient(
          if (destaque) listOf(Color(0xFF1E293B), Color(0xFF162032))
          else listOf(Cor.panel, Color(0xFF131620))
        )
      )
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = if (destaque) Color.White else Cor.lineSoft,
        shape = raio
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .onPreviewKeyEvent { ev ->
        if (naPrimeiraLinha && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
          aoSubirPrimeiraLinha()
          true
        } else {
          false
        }
      }
      .aoConfirmarTecla(aoConfirmar = aoAssistir)
      .clickable(interactionSource = fonte, indication = null) { aoAssistir() }
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      Modifier
        .size(if (compacto) 48.dp else 54.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color(0xFF0E1320))
        .border(1.dp, Cor.line, RoundedCornerShape(10.dp)),
      contentAlignment = Alignment.Center
    ) {
      if (!canal.logo.isNullOrBlank() && !logoFalhou) {
        AsyncImage(
          model = ImageRequest.Builder(ctx)
            .data(canal.logo)
            .crossfade(true)
            .build(),
          contentDescription = canal.nome,
          contentScale = ContentScale.Fit,
          onError = { logoFalhou = true },
          modifier = Modifier
            .fillMaxSize()
            .padding(6.dp)
        )
      } else {
        val iniciais = canal.nome
          .split(" ")
          .filter { it.isNotBlank() }
          .take(2)
          .joinToString("") { it.first().uppercaseChar().toString() }
          .ifEmpty { "TV" }
        Text(
          text = iniciais,
          color = Cor.accent,
          fontSize = 16.sp,
          fontWeight = FontWeight.Black
        )
      }
    }

    Spacer(Modifier.width(12.dp))

    Column(Modifier.weight(1f)) {
      Text(
        text = canal.nome,
        color = Cor.text,
        fontSize = if (compacto) 14.sp else 15.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(Modifier.height(4.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Box(
          Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(Cor.accent)
        )
        Text(
          text = canal.categoria,
          color = Cor.muted,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    Box(
      Modifier
        .testTag("tv_favorite_button_${canal.id}")
        .semantics { contentDescription = if (favorito) "Remover dos favoritos" else "Favoritar canal" }
        .size(48.dp)
        .clip(CircleShape)
        .border(
          width = if (favDestaque) 2.dp else 0.dp,
          color = if (favDestaque) Cor.accent else Color.Transparent,
          shape = CircleShape
        )
        .hoverable(interactionSource = fonteFav)
        .focusable(interactionSource = fonteFav)
        .aoConfirmarTecla(aoConfirmar = aoFavoritar)
        .clickable(interactionSource = fonteFav, indication = null) { aoFavoritar() },
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline,
        contentDescription = null,
        tint = if (favorito) Cor.warn else if (favDestaque) Cor.text else Cor.muted,
        modifier = Modifier.size(20.dp)
      )
    }

    if (destaque) {
      Spacer(Modifier.width(2.dp))
      Box(
        Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(Cor.accent),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.PlayArrow,
          contentDescription = "Assistir",
          tint = Cor.sobreAccent,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}
