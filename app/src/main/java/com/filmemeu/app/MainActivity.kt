package com.filmemeu.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Item
import com.filmemeu.app.player.AberturaMovFlix
import com.filmemeu.app.player.PlayerActivity
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.TelaCatalogo
import com.filmemeu.app.ui.TelaDetalhe
import com.filmemeu.app.ui.TelaLogin
import com.filmemeu.app.ui.TelaPerfis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * As telas, na ordem em que a casa abre.
 *
 * E o mesmo caminho do site: a porta de entrada, depois quem vai assistir, e
 * so entao o catalogo. O player e uma tela separada, porque ela fica em
 * paisagem e sem nada em volta.
 */
private enum class Onde { ABRINDO, LOGIN, PERFIS, CATALOGO, DETALHE }

class MainActivity : ComponentActivity() {

  override fun onCreate(estado: Bundle?) {
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )
    super.onCreate(estado)
    setContent { Casa() }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Casa() {
  val ctx = LocalContext.current

  var onde by remember { mutableStateOf(Onde.ABRINDO) }
  val pilhaDetalhe = remember { mutableStateListOf<Item>() }
  var aba by remember { mutableStateOf(0) }
  var buscaAberta by remember { mutableStateOf(false) }
  var sessaoCatalogo by remember { mutableStateOf(0) }

  // Controla a vinheta MovFlix -> M antes de entrar no Login, Perfis e Catalogo.
  var vinhetaAtiva by remember { mutableStateOf(true) }
  var vinhetaToken by remember { mutableIntStateOf(1) }
  var sessaoVerificada by remember { mutableStateOf(false) }
  var loginCarregando by remember { mutableStateOf(false) }
  var perfisCarregando by remember { mutableStateOf(true) }
  var catalogoCarregando by remember { mutableStateOf(true) }

  val vinhetaPronta = when (onde) {
    Onde.ABRINDO -> false
    Onde.LOGIN -> sessaoVerificada && !loginCarregando
    Onde.PERFIS -> !perfisCarregando
    Onde.CATALOGO -> !catalogoCarregando
    Onde.DETALHE -> true
  }

  // Timeout de seguranca para a vinheta nunca ficar presa se a rede falhar.
  LaunchedEffect(vinhetaAtiva, vinhetaToken) {
    if (!vinhetaAtiva) return@LaunchedEffect
    delay(10000)
    sessaoVerificada = true
    loginCarregando = false
    perfisCarregando = false
    catalogoCarregando = false
  }

  /*
   * Quem ja entrou nao entra de novo.
   *
   * A sessao fica guardada no aparelho e e renovada ao abrir: numa TV o
   * aplicativo fica dias no ar, e sem renovar a casa parava de carregar
   * sozinha depois de uma hora.
   */
  LaunchedEffect(Unit) {
    Conta.recuperar(ctx)
    sessaoVerificada = true
    if (Conta.entrou) {
      // Entra direto na escolha de perfil e renova a sessao + pre-aquece o catalogo em paralelo.
      perfisCarregando = true
      onde = Onde.PERFIS
      kotlinx.coroutines.coroutineScope {
        launch {
          try {
            Conta.renovar(ctx)
          } catch (_: Exception) {
          }
        }
        launch {
          com.filmemeu.app.data.Tmdb.preaquecer(infantil = false)
        }
      }
    } else {
      onde = Onde.LOGIN
    }
  }

  fun voltarDoDetalhe() {
    if (pilhaDetalhe.isNotEmpty()) {
      pilhaDetalhe.removeAt(pilhaDetalhe.lastIndex)
    }
    if (pilhaDetalhe.isEmpty()) {
      onde = Onde.CATALOGO
    }
  }

  BackHandler(enabled = !vinhetaAtiva && (onde == Onde.DETALHE || onde == Onde.CATALOGO)) {
    when {
      onde == Onde.DETALHE -> voltarDoDetalhe()
      onde == Onde.CATALOGO && buscaAberta -> buscaAberta = false
      // Do catalogo, o Voltar devolve a escolha de perfil, como o site faz.
      onde == Onde.CATALOGO -> {
        perfisCarregando = true
        vinhetaToken++
        vinhetaAtiva = true
        onde = Onde.PERFIS
      }
      else -> Unit
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Cor.bg)
      .windowInsetsPadding(WindowInsets.safeDrawing)
  ) {
    val compactoVinheta = maxWidth < 600.dp || maxHeight < 460.dp

    Box(
      Modifier
        .fillMaxSize()
        .focusProperties { canFocus = !vinhetaAtiva }
    ) {
      when (onde) {
        Onde.ABRINDO -> Box(Modifier.fillMaxSize().background(Color(0xFF040812)))

        Onde.LOGIN -> TelaLogin(
          aoMudarCarregando = { carregando ->
            loginCarregando = carregando
            if (carregando) {
              if (!vinhetaAtiva) {
                vinhetaToken++
                vinhetaAtiva = true
              }
            } else if (onde == Onde.LOGIN && sessaoVerificada) {
              vinhetaAtiva = false
            }
          },
          aoEntrar = {
            pilhaDetalhe.clear()
            sessaoCatalogo++
            perfisCarregando = true
            loginCarregando = false
            if (!vinhetaAtiva) {
              vinhetaToken++
              vinhetaAtiva = true
            }
            onde = Onde.PERFIS
          }
        )

        Onde.PERFIS -> TelaPerfis(
          aoMudarCarregamento = { perfisCarregando = it },
          aoEscolher = { perfil ->
            Conta.perfil = perfil
            aba = 0
            buscaAberta = false
            pilhaDetalhe.clear()
            sessaoCatalogo++
            catalogoCarregando = true
            vinhetaToken++
            vinhetaAtiva = true
            onde = Onde.CATALOGO
          },
          aoSair = {
            pilhaDetalhe.clear()
            onde = Onde.LOGIN
          }
        )

        Onde.CATALOGO, Onde.DETALHE -> {
          val catalogoVisivel = (onde == Onde.CATALOGO)

          // Mantem TelaCatalogo montada por baixo de TelaDetalhe para preservar
          // fileira, categoria, rolagem vertical/horizontal e card focado ao voltar.
          Box(
            Modifier
              .fillMaxSize()
              .graphicsLayer { alpha = if (catalogoVisivel) 1f else 0f }
              .focusProperties {
                canFocus = catalogoVisivel && !vinhetaAtiva
                enter = { if (catalogoVisivel && !vinhetaAtiva) FocusRequester.Default else FocusRequester.Cancel }
              }
              .onPreviewKeyEvent { !catalogoVisivel || vinhetaAtiva }
              .pointerInput(catalogoVisivel) {
                if (!catalogoVisivel) {
                  awaitPointerEventScope {
                    while (true) {
                      awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                  }
                }
              }
          ) {
            TelaCatalogo(
              aba = aba,
              buscaAberta = buscaAberta,
              visivel = catalogoVisivel && !vinhetaAtiva,
              sessaoCatalogo = sessaoCatalogo,
              aoMudarCarregamento = { catalogoCarregando = it },
              aoTrocarAba = { novaAba ->
                aba = novaAba
                buscaAberta = false
              },
              aoAbrirBusca = {
                buscaAberta = !buscaAberta
              },
              aoAbrirTitulo = { item ->
                pilhaDetalhe.clear()
                pilhaDetalhe.add(item)
                onde = Onde.DETALHE
              },
              aoAssistirDireto = { item ->
                val parada = if (item.tipo.ehSerie) {
                  Guardados.ondeParouSerie(ctx, item.tipo, item.id)
                } else {
                  Guardados.ParadaSerie(1, 1, Guardados.posicaoDe(ctx, item.tipo, item.id, 1, 1), 0f)
                }
                PlayerActivity.abrir(
                  ctx = ctx,
                  url = null,
                  referer = null,
                  titulo = item.titulo,
                  cartaz = item.cartaz,
                  tipo = item.tipo,
                  id = item.id,
                  temporada = parada.temporada,
                  episodio = parada.episodio,
                  posicao = parada.posicao,
                  fundo = item.fundo
                )
              },
              aoTrocarPerfil = {
                Conta.perfil = null
                pilhaDetalhe.clear()
                perfisCarregando = true
                vinhetaToken++
                vinhetaAtiva = true
                onde = Onde.PERFIS
              },
              aoSair = {
                Conta.sair(ctx)
                pilhaDetalhe.clear()
                vinhetaAtiva = false
                onde = Onde.LOGIN
              }
            )
          }

          if (onde == Onde.DETALHE) {
            val item = pilhaDetalhe.lastOrNull()
            if (item == null) {
              LaunchedEffect(Unit) { onde = Onde.CATALOGO }
            } else {
              Box(
                Modifier
                  .fillMaxSize()
                  .background(Cor.bg)
              ) {
                key(item.tipo, item.id, pilhaDetalhe.size) {
                  TelaDetalhe(
                    item = item,
                    abaAtual = aba,
                    aoTrocarAba = { novaAba ->
                      aba = novaAba
                      buscaAberta = false
                      pilhaDetalhe.clear()
                      onde = Onde.CATALOGO
                    },
                    aoAbrirBusca = {
                      buscaAberta = true
                      pilhaDetalhe.clear()
                      onde = Onde.CATALOGO
                    },
                    aoTrocarPerfil = {
                      Conta.perfil = null
                      pilhaDetalhe.clear()
                      perfisCarregando = true
                      vinhetaToken++
                      vinhetaAtiva = true
                      onde = Onde.PERFIS
                    },
                    aoSair = {
                      Conta.sair(ctx)
                      pilhaDetalhe.clear()
                      onde = Onde.LOGIN
                    },
                    aoVoltar = { voltarDoDetalhe() },
                    aoAssistir = { temporada, episodio, posicao, iniciarDoInicio ->
                      PlayerActivity.abrir(
                        ctx = ctx,
                        url = null,
                        referer = null,
                        titulo = item.titulo,
                        cartaz = item.cartaz,
                        tipo = item.tipo,
                        id = item.id,
                        temporada = temporada,
                        episodio = episodio,
                        posicao = posicao,
                        fundo = item.fundo,
                        iniciarDoInicio = iniciarDoInicio
                      )
                    },
                    aoAbrirOutro = { outro ->
                      pilhaDetalhe.add(outro)
                    }
                  )
                }
              }
            }
          }
        }
      }
    }

    // Vinheta cinematografica MovFlix -> M ao abrir o app, entrar na conta e escolher perfil.
    if (vinhetaAtiva) {
      Box(
        Modifier
          .fillMaxSize()
          .onPreviewKeyEvent { true }
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
              }
            }
          }
      ) {
        key(vinhetaToken) {
          AberturaMovFlix(
            videoPronto = vinhetaPronta,
            compacto = compactoVinheta,
            aoComecarZoom = {},
            aoTerminar = { vinhetaAtiva = false }
          )
        }
      }
    }
  }
}
