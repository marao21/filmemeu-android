package com.filmemeu.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.filmemeu.app.data.TrailerInfo
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val LIMITE_SHORT_SEG = 120

private data class CandidatoShort(
  val item: Item,
  val motivo: String
)

private data class ClipeShort(
  val item: Item,
  val trailers: List<TrailerInfo>,
  val motivo: String
)

private fun formatarTempoShort(segundos: Float): String {
  val total = segundos.toInt().coerceAtLeast(0)
  val min = total / 60
  val seg = total % 60
  return "%d:%02d".format(min, seg)
}

/**
 * Aba Catálogo no celular: feed vertical de Shorts ("Para você") com prévias
 * rápidas de 1 a 2 minutos baseadas no histórico do perfil e troca por gesto de
 * baixo para cima.
 */
@Composable
fun TelaShorts(
  visivel: Boolean,
  sessaoCatalogo: Int,
  aoAbrirTitulo: (Item) -> Unit,
  aoAssistirDireto: (Item) -> Unit,
  aoExplorarGrade: (() -> Unit)? = null
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val escopo = rememberCoroutineScope()
  val perfilId = Conta.perfil?.id
  val infantil = Conta.perfil?.infantil == true
  val usuarioAtual by Conta.authStateFlow().collectAsStateWithLifecycle(
    initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
  )
  val uidAtual = usuarioAtual?.uid

  val clipes = remember(sessaoCatalogo, perfilId) { mutableStateListOf<ClipeShort>() }
  val vistosChaves = remember(sessaoCatalogo, perfilId) { HashSet<String>() }
  var carregandoInicial by remember(sessaoCatalogo, perfilId) { mutableStateOf(true) }
  var carregandoMais by remember(sessaoCatalogo, perfilId) { mutableStateOf(false) }
  var paginaDescoberta by remember(sessaoCatalogo, perfilId) { mutableIntStateOf(1) }
  var emPrimeiroPlano by remember { mutableStateOf(true) }
  var mutado by remember { mutableStateOf(false) }

  val detalhesCarregados = remember(sessaoCatalogo, perfilId) { mutableStateMapOf<String, Item>() }
  val salvosPorChave = remember(sessaoCatalogo, perfilId) { mutableStateMapOf<String, Boolean>() }

  LaunchedEffect(sessaoCatalogo, uidAtual, perfilId) {
    if (uidAtual == null || perfilId == null) {
      val chavesLocais = Guardados.minha(ctx).map { "${it.tipo.chave}:${it.id}" }.toSet()
      salvosPorChave.keys.toList().forEach { chave ->
        salvosPorChave[chave] = chave in chavesLocais
      }
      chavesLocais.forEach { salvosPorChave[it] = true }
      return@LaunchedEffect
    }
    FavoritosNuvem.observarMinhaLista(ctx, uidAtual, perfilId).collect { listaNuvem ->
      val chavesNuvem = listaNuvem.map { "${it.tipo.chave}:${it.id}" }.toSet()
      salvosPorChave.keys.toList().forEach { chave ->
        salvosPorChave[chave] = chave in chavesNuvem
      }
      chavesNuvem.forEach { salvosPorChave[it] = true }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      emPrimeiroPlano = evento != Lifecycle.Event.ON_PAUSE && evento != Lifecycle.Event.ON_STOP
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  suspend fun coletarLote(inicial: Boolean) {
    val fila = ArrayList<CandidatoShort>()
    val naFila = HashSet<String>()

    fun adicionarCandidato(item: Item, motivo: String) {
      val chave = "${item.tipo.chave}:${item.id}"
      if (!vistosChaves.contains(chave) && naFila.add(chave)) {
        fila.add(CandidatoShort(item, motivo))
      }
    }

    if (inicial) {
      val continuarLocal = Guardados.continuar(ctx)
      val salvosLocal = Guardados.minha(ctx)
      val sincronizado = runCatching { Progresso.sincronizar(ctx) }.getOrDefault(continuarLocal)

      // Marca quais itens já estão em "Minha lista" para feedback imediato.
      salvosLocal.forEach { s ->
        salvosPorChave["${s.tipo.chave}:${s.id}"] = true
      }

      val bases = ArrayList<Triple<Tipo, Int, String>>()
      val basesVistas = HashSet<String>()
      sincronizado.forEach { m ->
        if (bases.size < 4 && basesVistas.add("${m.tipo.chave}:${m.id}")) {
          bases.add(Triple(m.tipo, m.id, m.titulo))
        }
      }
      salvosLocal.forEach { s ->
        if (bases.size < 4 && basesVistas.add("${s.tipo.chave}:${s.id}")) {
          bases.add(Triple(s.tipo, s.id, s.titulo))
        }
      }

      val gruposPorBase = coroutineScope {
        bases.map { (tipoBase, idBase, tituloBase) ->
          async {
            val parecidos = runCatching { Tmdb.parecidos(tipoBase, idBase, infantil) }.getOrDefault(emptyList())
            tituloBase to parecidos
          }
        }.map { it.await() }
      }

      // Intercala recomendações baseadas em cada título visto para variar o feed.
      val maxPorBase = gruposPorBase.maxOfOrNull { it.second.size } ?: 0
      for (idx in 0 until maxPorBase) {
        gruposPorBase.forEach { (tituloBase, lista) ->
          val item = lista.getOrNull(idx) ?: return@forEach
          val curto = if (tituloBase.length > 26) tituloBase.take(25).trimEnd() + "…" else tituloBase
          adicionarCandidato(item, "Porque você viu $curto")
        }
      }
    }

    // Completa / continua com descobertas recentes e populares para nunca acabar.
    val pag = paginaDescoberta
    paginaDescoberta = pag + 1
    coroutineScope {
      val defFilmesAlta = async { runCatching { Tmdb.emAlta(Tipo.FILME, pag, infantil) }.getOrDefault(emptyList()) }
      val defLanc = async { runCatching { Tmdb.lancamentos(Tipo.FILME, pag, infantil) }.getOrDefault(emptyList()) }
      val defSeriesAlta = async { runCatching { Tmdb.emAlta(Tipo.SERIE, pag, infantil) }.getOrDefault(emptyList()) }

      val filmesAlta = defFilmesAlta.await()
      val lancamentos = defLanc.await()
      val seriesAlta = defSeriesAlta.await()
      val maxTam = maxOf(filmesAlta.size, lancamentos.size, seriesAlta.size)
      for (i in 0 until maxTam) {
        lancamentos.getOrNull(i)?.let { adicionarCandidato(it, "Lançamento para você") }
        filmesAlta.getOrNull(i)?.let { adicionarCandidato(it, "Em alta para você") }
        seriesAlta.getOrNull(i)?.let { adicionarCandidato(it, "Série recomendada") }
      }
    }

    // Busca trailers em lotes pequenos e adiciona na UI assim que chegam os primeiros.
    val blocos = fila.chunked(4)
    var adicionadosNesteLote = 0
    for (bloco in blocos) {
      if (adicionadosNesteLote >= 12) break
      val resolvidos = coroutineScope {
        bloco.map { cand ->
          async {
            val trs = runCatching { Tmdb.trailers(cand.item.tipo, cand.item.id, limite = 3) }.getOrDefault(emptyList())
            if (trs.isNotEmpty()) {
              ClipeShort(cand.item, trs, cand.motivo)
            } else {
              null
            }
          }
        }.mapNotNull { it.await() }
      }
      resolvidos.forEach { clipe ->
        val chave = "${clipe.item.tipo.chave}:${clipe.item.id}"
        if (vistosChaves.add(chave)) {
          clipes.add(clipe)
          adicionadosNesteLote++
        }
      }
      if (inicial && clipes.isNotEmpty()) {
        carregandoInicial = false
      }
    }
    carregandoInicial = false
  }

  LaunchedEffect(sessaoCatalogo, perfilId, infantil) {
    if (clipes.isNotEmpty()) {
      carregandoInicial = false
      return@LaunchedEffect
    }
    carregandoInicial = true
    coletarLote(inicial = true)
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xFF06080D))
  ) {
    when {
      carregandoInicial && clipes.isEmpty() -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
          ) {
            Rodinha()
            Text(
              "Preparando seus Shorts…",
              color = Cor.text,
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              "Selecionando prévias rápidas baseadas no que você assistiu.",
              color = Cor.muted,
              fontSize = 12.5.sp
            )
          }
        }
      }

      clipes.isEmpty() -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp)
          ) {
            Text(
              "Nenhum Short disponível no momento",
              color = Cor.text,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              "Verifique sua conexão e tente novamente.",
              color = Cor.muted,
              fontSize = 13.sp
            )
            Botao("Tentar de novo", jeito = Jeito.PRIMARIO, pilula = true) {
              carregandoInicial = true
              escopo.launch { coletarLote(inicial = true) }
            }
          }
        }
      }

      else -> {
        val pagerState = rememberPagerState(pageCount = { clipes.size })

        // Pré-carrega o próximo lote antes de chegar no fim dos Shorts.
        LaunchedEffect(pagerState.currentPage, clipes.size) {
          if (!carregandoMais && clipes.size - pagerState.currentPage <= 4) {
            carregandoMais = true
            coletarLote(inicial = false)
            carregandoMais = false
          }
        }

        // Busca detalhes (logo PNG, sinopse e categoria) do Short atual e do próximo.
        LaunchedEffect(pagerState.currentPage, clipes.size) {
          val indices = listOf(pagerState.currentPage, pagerState.currentPage + 1)
          indices.forEach { idx ->
            val alvo = clipes.getOrNull(idx)?.item ?: return@forEach
            val chave = "${alvo.tipo.chave}:${alvo.id}"
            if (detalhesCarregados[chave] == null) {
              launch {
                val det = runCatching { Tmdb.detalhe(alvo.tipo, alvo.id) }.getOrNull()
                if (det != null) {
                  detalhesCarregados[chave] = det
                }
              }
            }
            if (!salvosPorChave.containsKey(chave)) {
              salvosPorChave[chave] = Guardados.estaNaMinha(ctx, alvo.tipo, alvo.id)
            }
          }
        }

        VerticalPager(
          state = pagerState,
          beyondViewportPageCount = 1,
          modifier = Modifier
            .fillMaxSize()
            .testTag("shorts_vertical_pager")
        ) { page ->
          val clipe = clipes[page]
          val chaveItem = "${clipe.item.tipo.chave}:${clipe.item.id}"
          val det = detalhesCarregados[chaveItem]
          val itemExibido = remember(clipe.item, det) {
            if (det == null) clipe.item
            else clipe.item.copy(
              titulo = det.titulo.ifBlank { clipe.item.titulo },
              ano = clipe.item.ano ?: det.ano,
              nota = clipe.item.nota ?: det.nota,
              cartaz = clipe.item.cartaz ?: det.cartaz,
              fundo = clipe.item.fundo ?: det.fundo,
              sinopse = clipe.item.sinopse.ifBlank { det.sinopse },
              categoria = det.categoria ?: clipe.item.categoria,
              logo = det.logo ?: clipe.item.logo,
              duracaoTexto = det.duracaoTexto ?: clipe.item.duracaoTexto
            )
          }

          val paginaSelecionada = pagerState.currentPage == page
          val ativo = paginaSelecionada && visivel && emPrimeiroPlano

          var pausadoPeloUsuario by remember(page, chaveItem) { mutableStateOf(false) }
          var indiceTrailer by remember(page, chaveItem) { mutableIntStateOf(0) }
          var trailerPronto by remember(page, chaveItem, indiceTrailer) { mutableStateOf(false) }
          var todasPreviasFalharam by remember(page, chaveItem) { mutableStateOf(false) }
          var tempoAtualSeg by remember(page, chaveItem) { mutableFloatStateOf(0f) }
          var tempoTotalSeg by remember(page, chaveItem) { mutableFloatStateOf(LIMITE_SHORT_SEG.toFloat()) }

          LaunchedEffect(paginaSelecionada) {
            if (!paginaSelecionada) {
              pausadoPeloUsuario = false
            }
          }

          val naMinhaLista = salvosPorChave[chaveItem] ?: Guardados.estaNaMinha(ctx, itemExibido.tipo, itemExibido.id)
          val trailerAtual = clipe.trailers.getOrNull(indiceTrailer)

          Box(
            Modifier
              .fillMaxSize()
              .background(Color(0xFF06080D))
          ) {
            // 1) Capa/pôster imediato enquanto o vídeo vertical inicia.
            AsyncImage(
              model = itemExibido.cartaz ?: itemExibido.fundo,
              contentDescription = itemExibido.titulo,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )

            // 2) Vídeo vertical (prévia de 1 a 2 minutos) apenas na página atual e vizinhas.
            if (abs(pagerState.currentPage - page) <= 1 && trailerAtual != null && !todasPreviasFalharam) {
              TrailerShortEmbutido(
                videoKey = trailerAtual.key,
                ativo = ativo,
                pausadoPeloUsuario = pausadoPeloUsuario,
                mutado = mutado,
                duracaoMaximaSeg = LIMITE_SHORT_SEG,
                visivel = trailerPronto,
                modifier = Modifier
                  .fillMaxSize()
                  .alpha(if (trailerPronto) 1f else 0f),
                aoMudarEstado = { pronto, _, mudoAtual ->
                  if (pronto) trailerPronto = true
                  if (ativo && mudoAtual && !mutado) {
                    mutado = true
                  }
                },
                aoProgresso = { atual, total ->
                  tempoAtualSeg = atual.coerceAtLeast(0f)
                  tempoTotalSeg = total.coerceIn(1f, LIMITE_SHORT_SEG.toFloat())
                },
                aoTerminarClipe = {
                  if (ativo && !pausadoPeloUsuario) {
                    val proxima = page + 1
                    if (proxima < clipes.size) {
                      escopo.launch { pagerState.animateScrollToPage(proxima) }
                    }
                  }
                },
                aoErro = {
                  if (indiceTrailer + 1 < clipe.trailers.size) {
                    indiceTrailer++
                  } else {
                    todasPreviasFalharam = true
                  }
                }
              )
            }

            // 3) Vinhetas escuras no topo e na base para leitura confortável.
            Box(
              Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.TopCenter)
                .background(
                  Brush.verticalGradient(
                    listOf(Color(0xC806080D), Color(0x5506080D), Color.Transparent)
                  )
                )
            )
            Box(
              Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
                .align(Alignment.BottomCenter)
                .background(
                  Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xAA06080D), Color(0xF506080D))
                  )
                )
            )

            // 4) Toque em qualquer ponto livre para pausar/retomar (sem bloquear o deslize vertical).
            Box(
              Modifier
                .fillMaxSize()
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null
                ) {
                  pausadoPeloUsuario = !pausadoPeloUsuario
                }
            )

            // Indicador central discreto quando pausado pelo toque.
            AnimatedVisibility(
              visible = pausadoPeloUsuario,
              enter = fadeIn(),
              exit = fadeOut(),
              modifier = Modifier.align(Alignment.Center)
            ) {
              Box(
                Modifier
                  .size(72.dp)
                  .clip(CircleShape)
                  .background(Color(0x99090A0F))
                  .border(1.5.dp, Color(0x55FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = "Retomar prévia",
                  tint = Color.White,
                  modifier = Modifier.size(38.dp)
                )
              }
            }

            // 5) Cabeçalho flutuante do Short (respeitando área segura da barra de status).
            Row(
              Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                Modifier
                  .clip(RoundedCornerShape(999.dp))
                  .background(Color(0x990E131D))
                  .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(999.dp))
                  .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = Cor.accent,
                  modifier = Modifier.size(15.dp)
                )
                Text(
                  "Shorts • Para você",
                  color = Color.White,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                if (aoExplorarGrade != null) {
                  Box(
                    Modifier
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color(0x990E131D))
                      .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(999.dp))
                      .clickable { aoExplorarGrade() }
                      .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      "Explorar",
                      color = Color.White,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }

                Box(
                  Modifier
                    .testTag("shorts_mute_button")
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x990E131D))
                    .border(1.dp, Color(0x2EFFFFFF), CircleShape)
                    .clickable { mutado = !mutado },
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = if (mutado) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (mutado) "Ativar som" else "Desativar som",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                  )
                }
              }
            }

            // 6) Coluna lateral direita de ações rápidas + informações na base (acima da barra flutuante).
            Box(
              Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 12.dp, bottom = 92.dp)
            ) {
              Column(
                Modifier
                  .fillMaxWidth()
                  .padding(end = 68.dp)
                  .align(Alignment.BottomStart),
                verticalArrangement = Arrangement.spacedBy(7.dp)
              ) {
                // Motivo personalizado ("Porque você viu ...").
                Box(
                  Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xAA0D1B2A))
                    .border(1.dp, Cor.accent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                  Text(
                    text = clipe.motivo,
                    color = Cor.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }

                LogoDoTitulo(
                  titulo = itemExibido.titulo,
                  logoUrl = itemExibido.logo,
                  alturaMaxima = 54.dp,
                  larguraMaxima = 240.dp,
                  tamanhoFonteFallback = 24.sp,
                  sombraTexto = Shadow(Color.Black, Offset(0f, 2f), 8f)
                )

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  if (itemExibido.nota != null) {
                    Text(
                      "★ ${itemExibido.nota}",
                      color = Cor.warn,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold
                    )
                    Text("·", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                  }
                  if (itemExibido.ano != null) {
                    Text("${itemExibido.ano}", color = Color(0xFFE2E8F0), fontSize = 12.sp)
                    Text("·", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                  }
                  Text(
                    itemExibido.categoria ?: if (itemExibido.tipo.ehSerie) "Série" else "Filme",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }

                if (itemExibido.sinopse.isNotBlank()) {
                  Text(
                    text = itemExibido.sinopse,
                    color = Color(0xFFD6DCE6),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                }

                if (todasPreviasFalharam) {
                  Text(
                    text = "Prévia indisponível neste aparelho · Toque em Assistir",
                    color = Cor.warn,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                  )
                }

                Spacer(Modifier.height(2.dp))

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Row(
                    Modifier
                      .testTag("shorts_watch_button")
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color.White)
                      .clickable { aoAssistirDireto(itemExibido) }
                      .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = null,
                      tint = Color(0xFF090A0F),
                      modifier = Modifier.size(20.dp)
                    )
                    Text(
                      "Assistir",
                      color = Color(0xFF090A0F),
                      fontSize = 13.5.sp,
                      fontWeight = FontWeight.ExtraBold
                    )
                  }

                  Row(
                    Modifier
                      .testTag("shorts_details_button")
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color(0x99192130))
                      .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(999.dp))
                      .clickable { aoAbrirTitulo(itemExibido) }
                      .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Info,
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(17.dp)
                    )
                    Text(
                      "Detalhes",
                      color = Color.White,
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }

                // Barra de progresso discreta (1 a 2 minutos) + dica de deslize no 1o card.
                Row(
                  Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  val fracao = (tempoAtualSeg / tempoTotalSeg.coerceAtLeast(1f)).coerceIn(0f, 1f)
                  Box(
                    Modifier
                      .weight(1f)
                      .height(3.dp)
                      .clip(RoundedCornerShape(999.dp))
                      .background(Color(0x40FFFFFF))
                  ) {
                    Box(
                      Modifier
                        .fillMaxWidth(fracao)
                        .height(3.dp)
                        .background(Cor.accent)
                    )
                  }
                  Text(
                    "${formatarTempoShort(tempoAtualSeg)} / ${formatarTempoShort(tempoTotalSeg)}",
                    color = Color(0xFFC8D0DE),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                  )
                }

                if (page == 0 && !pausadoPeloUsuario) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.KeyboardArrowUp,
                      contentDescription = null,
                      tint = Color(0xB8FFFFFF),
                      modifier = Modifier.size(15.dp)
                    )
                    Text(
                      "Deslize para cima para o próximo",
                      color = Color(0xB8FFFFFF),
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Medium
                    )
                  }
                }
              }

              // Coluna de ícones laterais direitos (Minha lista, Info, Pausar/Tocar).
              Column(
                Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
              ) {
                AcaoLateralShort(
                  icone = if (naMinhaLista) Icons.Rounded.Check else Icons.Rounded.Add,
                  rotulo = if (naMinhaLista) "Na lista" else "Minha lista",
                  ativo = naMinhaLista,
                  tag = "shorts_mylist_button"
                ) {
                  val novoEstado = Guardados.virarNaMinha(ctx, itemExibido)
                  salvosPorChave[chaveItem] = novoEstado
                }

                AcaoLateralShort(
                  icone = if (pausadoPeloUsuario) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                  rotulo = if (pausadoPeloUsuario) "Tocar" else "Pausar",
                  ativo = pausadoPeloUsuario,
                  tag = "shorts_pause_button"
                ) {
                  pausadoPeloUsuario = !pausadoPeloUsuario
                }

                AcaoLateralShort(
                  icone = Icons.Rounded.Info,
                  rotulo = "Sobre",
                  ativo = false,
                  tag = "shorts_info_button"
                ) {
                  aoAbrirTitulo(itemExibido)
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
private fun AcaoLateralShort(
  icone: ImageVector,
  rotulo: String,
  ativo: Boolean,
  tag: String,
  aoTocar: () -> Unit
) {
  Column(
    Modifier
      .testTag(tag)
      .minimumInteractiveComponentSize()
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { aoTocar() },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Box(
      Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(if (ativo) Color.White else Color(0x99101622))
        .border(1.dp, if (ativo) Color.White else Color(0x38FFFFFF), CircleShape),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icone,
        contentDescription = rotulo,
        tint = if (ativo) Color(0xFF090A0F) else Color.White,
        modifier = Modifier.size(22.dp)
      )
    }
    Text(
      text = rotulo,
      color = Color.White,
      fontSize = 10.5.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1
    )
  }
}
