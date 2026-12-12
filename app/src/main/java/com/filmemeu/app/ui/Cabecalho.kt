package com.filmemeu.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.R
import com.filmemeu.app.data.Conta

/** As abas do cabecalho, com secao dedicada para Doramas. */
val ABAS_PRINCIPAIS = listOf("Início", "Filmes", "Séries", "Doramas", "TV")
const val ABA_DORAMAS = 3
const val ABA_TV = 4
const val ABA_MINHA = 5
const val ABA_SHORTS = 6

/**
 * O cabecalho unificado do MovFlix, igual ao da versao web.
 *
 * Navegacao horizontal 100% explicita pelo D-pad entre:
 * Avatar <-> Busca (Lupa) <-> Início <-> Filmes <-> Séries <-> Doramas <-> Minha MovFlix,
 * com FocusRequesters fixos para nunca perder o cursor ao trocar de aba.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CabecalhoMovFlix(
  abaSelecionada: Int,
  buscaAberta: Boolean,
  compacto: Boolean,
  retrato: Boolean = false,
  aoAbrirBusca: () -> Unit,
  aoTrocarAba: (Int) -> Unit,
  aoTrocarPerfil: () -> Unit,
  aoSair: () -> Unit,
  aoAbrirAtualizacao: (() -> Unit)? = null,
  aoRegistrarFocarCabecalho: (() -> Unit) -> Unit = {},
  trocarAbaAoFocar: Boolean = false,
  aoFocarCabecalho: () -> Unit = {},
  aoDescerDoCabecalho: (() -> Boolean)? = null
) {
  var menuAberto by remember { mutableStateOf(false) }
  val ehTv = rememberEhTv()
  val ehAdmin = Conta.ehAdmin && !ehTv && aoAbrirAtualizacao != null
  val p = Conta.perfil
  val tamAvatar = if (compacto) 34 else if (ehTv && !retrato) 36 else 40
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  // FocusRequesters fixos e permanentes por botao para nunca perder o foco durante recomposicoes.
  val focoAvatar = remember { FocusRequester() }
  val focoLupa = remember { FocusRequester() }
  val focosAbas = remember { List(ABAS_PRINCIPAIS.size) { FocusRequester() } }
  val focoMinha = remember { FocusRequester() }
  val focoTrocarPerfil = remember { FocusRequester() }
  val focoAdminAtualizacao = remember { FocusRequester() }
  val focoSair = remember { FocusRequester() }

  BackHandler(enabled = menuAberto) {
    menuAberto = false
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoAvatar.requestFocus() }
  }

  LaunchedEffect(abaSelecionada, buscaAberta, ehTv) {
    aoRegistrarFocarCabecalho {
      menuAberto = false
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      val alvo = when {
        buscaAberta -> if (ehTv) focoLupa else focoAvatar
        abaSelecionada == ABA_MINHA -> if (ehTv) focoMinha else focoAvatar
        abaSelecionada in ABAS_PRINCIPAIS.indices -> focosAbas[abaSelecionada]
        else -> focoAvatar
      }
      runCatching { alvo.requestFocus() }
    }
  }

  fun tratarNavegacaoCabecalho(
    evKey: Key,
    esquerda: FocusRequester?,
    direita: FocusRequester?,
    cima: FocusRequester? = null,
    baixo: FocusRequester? = null
  ): Boolean {
    return when (evKey) {
      Key.DirectionLeft -> {
        if (esquerda != null) {
          menuAberto = false
          runCatching { esquerda.requestFocus() }
        }
        true
      }
      Key.DirectionRight -> {
        if (direita != null) {
          menuAberto = false
          runCatching { direita.requestFocus() }
        }
        true
      }
      Key.DirectionUp -> {
        if (cima != null) {
          runCatching { cima.requestFocus() }
        }
        true
      }
      Key.DirectionDown -> {
        if (menuAberto) {
          runCatching { focoTrocarPerfil.requestFocus() }
          true
        } else if (baixo != null) {
          runCatching { baixo.requestFocus() }
          true
        } else {
          aoDescerDoCabecalho?.invoke() == true
        }
      }
      else -> false
    }
  }

  Column(
    Modifier
      .fillMaxWidth()
      .onFocusChanged { estado ->
        if (estado.hasFocus && inputMode.inputMode != InputMode.Touch) {
          aoFocarCabecalho()
        }
      }
      .background(
        Brush.verticalGradient(listOf(Color(0xF2090A0F), Color(0xCC090A0F), Color(0x66090A0F)))
      )
      .padding(
        horizontal = if (compacto) 14.dp else 24.dp,
        vertical = if (compacto) 6.dp else if (ehTv && !retrato) 7.dp else 10.dp
      )
  ) {
    if (!ehTv) {
      // Layout exclusivo para smartphone: topo limpo sem corte de "Minha MovFlix"
      // (a navegacao principal de Inicio / Catalogo / Buscar / Minha MovFlix fica na barra inferior flutuante).
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        val fonteAvatar = remember { MutableInteractionSource() }
        val focadoAvatar by fonteAvatar.collectIsFocusedAsState()
        val hoverAvatar by fonteAvatar.collectIsHoveredAsState()
        val destaqueAvatar = focadoAvatar || hoverAvatar
        Box(
          Modifier
            .testTag("profile_menu_button")
            .focusRequester(focoAvatar)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              tratarNavegacaoCabecalho(
                ev.key,
                esquerda = null,
                direita = focosAbas[0],
                baixo = focosAbas[0]
              )
            }
            .border(
              width = if (destaqueAvatar || menuAberto) 2.5.dp else 1.dp,
              color = when {
                destaqueAvatar -> Color.White
                menuAberto -> Cor.accent
                else -> Cor.lineSoft
              },
              shape = RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .hoverable(interactionSource = fonteAvatar)
            .focusable(interactionSource = fonteAvatar)
            .aoConfirmarTecla {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = !menuAberto
            }
            .clickable(interactionSource = fonteAvatar, indication = null) {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = !menuAberto
            }
            .padding(2.dp)
        ) {
          Cara(p?.figura ?: "sorriso", p?.cor ?: "#38bdf8", tamAvatar)
        }

        NomeMovFlix(tamanho = if (retrato) 20 else 21)

        // Espaco equivalente ao avatar para manter a marca centralizada no celular.
        Spacer(Modifier.width((tamAvatar + 6).dp))
      }

      Spacer(Modifier.height(8.dp))

      Row(
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ABAS_PRINCIPAIS.forEachIndexed { indice, nome ->
          val selecionada = !buscaAberta && abaSelecionada == indice
          val reqEsquerda = if (indice == 0) null else focosAbas[indice - 1]
          val reqDireita = if (indice == ABAS_PRINCIPAIS.lastIndex) null else focosAbas[indice + 1]
          BotaoAbaWeb(
            texto = nome,
            selecionada = selecionada,
            compacto = true,
            destaquePilula = false,
            trocarAoFocar = false,
            modifier = Modifier
              .focusRequester(focosAbas[indice])
              .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                tratarNavegacaoCabecalho(
                  ev.key,
                  esquerda = reqEsquerda,
                  direita = reqDireita,
                  cima = focoAvatar
                )
              },
            aoTocar = {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = false
              aoTrocarAba(indice)
            }
          )
        }
      }
    } else {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Avatar do perfil no canto esquerdo, conectado diretamente a Lupa pela seta direita.
        val fonteAvatar = remember { MutableInteractionSource() }
        val focadoAvatar by fonteAvatar.collectIsFocusedAsState()
        val hoverAvatar by fonteAvatar.collectIsHoveredAsState()
        val destaqueAvatar = focadoAvatar || hoverAvatar
        Box(
          Modifier
            .testTag("profile_menu_button")
            .focusRequester(focoAvatar)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              tratarNavegacaoCabecalho(ev.key, esquerda = null, direita = focoLupa)
            }
            .border(
              width = if (destaqueAvatar || menuAberto) 2.5.dp else 1.dp,
              color = when {
                destaqueAvatar -> Color.White
                menuAberto -> Cor.accent
                else -> Cor.lineSoft
              },
              shape = RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .hoverable(interactionSource = fonteAvatar)
            .focusable(interactionSource = fonteAvatar)
            .aoConfirmarTecla {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = !menuAberto
            }
            .clickable(interactionSource = fonteAvatar, indication = null) {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = !menuAberto
            }
            .padding(2.dp)
        ) {
          Cara(p?.figura ?: "sorriso", p?.cor ?: "#38bdf8", tamAvatar)
        }

        // Centro: lupa + abas principais + divisor + Minha MovFlix
        Box(
          Modifier
            .weight(1f)
            .padding(horizontal = if (compacto) 8.dp else 16.dp),
          contentAlignment = Alignment.Center
        ) {
          Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compacto) 4.dp else 8.dp)
          ) {
            BotaoLupa(
              ativa = buscaAberta,
              compacto = compacto,
              modifier = Modifier
                .focusRequester(focoLupa)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  tratarNavegacaoCabecalho(ev.key, esquerda = focoAvatar, direita = focosAbas[0])
                },
              aoTocar = {
                if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
                menuAberto = false
                aoAbrirBusca()
              }
            )

            ABAS_PRINCIPAIS.forEachIndexed { indice, nome ->
              val selecionada = !buscaAberta && abaSelecionada == indice
              val reqEsquerda = if (indice == 0) focoLupa else focosAbas[indice - 1]
              val reqDireita = if (indice == ABAS_PRINCIPAIS.lastIndex) focoMinha else focosAbas[indice + 1]
              BotaoAbaWeb(
                texto = nome,
                selecionada = selecionada,
                compacto = compacto,
                destaquePilula = false,
                trocarAoFocar = trocarAbaAoFocar,
                modifier = Modifier
                  .focusRequester(focosAbas[indice])
                  .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    tratarNavegacaoCabecalho(ev.key, esquerda = reqEsquerda, direita = reqDireita)
                  },
                aoTocar = {
                  if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
                  menuAberto = false
                  aoTrocarAba(indice)
                }
              )
            }

            // Divisor vertical fino antes de "Minha MovFlix", igual ao web.
            Box(
              Modifier
                .padding(horizontal = if (compacto) 4.dp else 8.dp)
                .width(1.dp)
                .height(if (compacto) 18.dp else 22.dp)
                .background(Cor.lineSoft)
            )

            val minhaAtiva = !buscaAberta && abaSelecionada == ABA_MINHA
            BotaoAbaWeb(
              texto = "Minha MovFlix",
              selecionada = minhaAtiva,
              compacto = compacto,
              destaquePilula = true,
              trocarAoFocar = trocarAbaAoFocar,
              modifier = Modifier
                .focusRequester(focoMinha)
                .onPreviewKeyEvent { ev ->
                  if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  tratarNavegacaoCabecalho(ev.key, esquerda = focosAbas.last(), direita = null)
                },
              aoTocar = {
                if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
                menuAberto = false
                aoTrocarAba(ABA_MINHA)
              }
            )
          }
        }

        if (!compacto) {
          Spacer(Modifier.width((tamAvatar + 6).dp))
        }
      }
    }

    if (menuAberto) {
      Vao(8)
      Row(
        Modifier
          .border(1.dp, Cor.lineSoft, raio)
          .background(Cor.panel, raio)
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Text(
          Conta.perfil?.nome ?: (Conta.email ?: "Conta"),
          color = Cor.accent,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold
        )
        BotaoTexto(
          "Trocar de perfil",
          tamanho = 13,
          modifier = Modifier
            .focusRequester(focoTrocarPerfil)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when (ev.key) {
                Key.DirectionUp -> {
                  runCatching { focoAvatar.requestFocus() }
                  true
                }
                Key.DirectionRight -> {
                  runCatching { (if (ehAdmin) focoAdminAtualizacao else focoSair).requestFocus() }
                  true
                }
                Key.DirectionLeft -> true
                Key.DirectionDown -> {
                  menuAberto = false
                  aoDescerDoCabecalho?.invoke() == true
                }
                else -> false
              }
            }
        ) {
          menuAberto = false
          aoTrocarPerfil()
        }
        if (ehAdmin) {
          BotaoTexto(
            stringResource(R.string.admin_panel_menu),
            tamanho = 13,
            modifier = Modifier
              .testTag("admin_update_menu_button")
              .focusRequester(focoAdminAtualizacao)
              .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                  Key.DirectionUp -> {
                    runCatching { focoAvatar.requestFocus() }
                    true
                  }
                  Key.DirectionLeft -> {
                    runCatching { focoTrocarPerfil.requestFocus() }
                    true
                  }
                  Key.DirectionRight -> {
                    runCatching { focoSair.requestFocus() }
                    true
                  }
                  Key.DirectionDown -> {
                    menuAberto = false
                    aoDescerDoCabecalho?.invoke() == true
                  }
                  else -> false
                }
              }
          ) {
            menuAberto = false
            aoAbrirAtualizacao?.invoke()
          }
        }
        BotaoTexto(
          "Sair",
          tamanho = 13,
          modifier = Modifier
            .focusRequester(focoSair)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when (ev.key) {
                Key.DirectionUp -> {
                  runCatching { focoAvatar.requestFocus() }
                  true
                }
                Key.DirectionLeft -> {
                  runCatching { (if (ehAdmin) focoAdminAtualizacao else focoTrocarPerfil).requestFocus() }
                  true
                }
                Key.DirectionRight -> true
                Key.DirectionDown -> {
                  menuAberto = false
                  aoDescerDoCabecalho?.invoke() == true
                }
                else -> false
              }
            }
        ) {
          menuAberto = false
          aoSair()
        }
      }
    }
  }
}

@Composable
private fun BotaoLupa(
  ativa: Boolean,
  compacto: Boolean,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val tam = if (compacto) 34.dp else 36.dp
  Box(
    modifier
      .testTag("header_search_button")
      .size(tam)
      .clip(CircleShape)
      .background(
        when {
          destaque -> Color.White
          ativa -> Color(0x30FFFFFF)
          else -> Color.Transparent
        }
      )
      .border(
        width = if (destaque) 2.dp else if (ativa) 1.dp else 0.dp,
        color = when {
          destaque -> Color.White
          ativa -> Color(0x66FFFFFF)
          else -> Color.Transparent
        },
        shape = CircleShape
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = "Buscar",
      tint = when {
        destaque -> Color(0xFF090A0F)
        ativa -> Color.White
        else -> Color(0xFFD1D5DB)
      },
      modifier = Modifier.size(if (compacto) 18.dp else 20.dp)
    )
  }
}

@Composable
private fun BotaoAbaWeb(
  texto: String,
  selecionada: Boolean,
  compacto: Boolean,
  destaquePilula: Boolean,
  trocarAoFocar: Boolean = false,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focada by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focada || hovered
  val inputMode = LocalInputModeManager.current
  val aoTocarAtual by rememberUpdatedState(aoTocar)
  val selecionadaAtual by rememberUpdatedState(selecionada)

  // Atualiza a pagina automaticamente apenas quando o foco do D-pad/teclado entra nesta aba.
  LaunchedEffect(focada, trocarAoFocar) {
    if (focada && trocarAoFocar && !selecionadaAtual && inputMode.inputMode != InputMode.Touch) {
      aoTocarAtual()
    }
  }

  val mostrarFundoPilula = selecionada || destaque

  Box(
    modifier
      .testTag("header_tab_${texto.lowercase()}")
      .clip(raioPilula)
      .background(
        when {
          destaque -> Color.White
          destaquePilula && selecionada -> Color(0x36FFFFFF)
          mostrarFundoPilula -> Color(0x28FFFFFF)
          else -> Color.Transparent
        }
      )
      .border(
        width = if (destaque) 2.dp else if (destaquePilula && selecionada) 1.dp else 0.dp,
        color = when {
          destaque -> Color.White
          destaquePilula && selecionada -> Color(0x55FFFFFF)
          else -> Color.Transparent
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 12.dp else 16.dp,
        vertical = if (compacto) 6.dp else 7.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      texto,
      color = when {
        destaque -> Color(0xFF090A0F)
        selecionada -> Color.White
        else -> Color(0xFFB6BCC8)
      },
      fontSize = if (compacto) 13.sp else 14.sp,
      fontWeight = if (selecionada || destaque) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1
    )
  }
}

/**
 * Barra de navegacao inferior flutuante exclusiva para smartphone (!ehTv),
 * inspirada na capsula inferior da Netflix:
 * Início | Catálogo (Shorts) | Buscar | Minha MovFlix (com o avatar do perfil).
 */
@Composable
fun BarraInferiorSmartphone(
  abaSelecionada: Int,
  buscaAberta: Boolean,
  naGrade: Boolean = false,
  emDetalhe: Boolean = false,
  aoIrInicio: () -> Unit,
  aoAbrirCatalogoShorts: () -> Unit,
  aoAbrirBusca: () -> Unit,
  aoAbrirMinha: () -> Unit,
  modifier: Modifier = Modifier
) {
  val p = Conta.perfil

  val inicioAtivo = !buscaAberta && !emDetalhe && !naGrade && abaSelecionada in 0..ABA_DORAMAS
  val catalogoAtivo = !buscaAberta && !emDetalhe && abaSelecionada == ABA_SHORTS
  val buscaAtiva = buscaAberta
  val minhaAtiva = !buscaAberta && !emDetalhe && abaSelecionada == ABA_MINHA

  Column(
    modifier = modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Row(
      Modifier
        .testTag("smartphone_bottom_nav")
        .widthIn(max = 440.dp)
        .fillMaxWidth()
        .height(64.dp)
        .shadow(18.dp, RoundedCornerShape(999.dp))
        .clip(RoundedCornerShape(999.dp))
        .background(Color(0xEB222630))
        .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(999.dp))
        .padding(4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ItemBarraInferior(
        rotulo = "Início",
        ativo = inicioAtivo,
        tag = "bottom_nav_home",
        modifier = Modifier.weight(1f),
        aoTocar = aoIrInicio,
        icone = {
          Icon(
            imageVector = if (inicioAtivo) Icons.Rounded.Home else Icons.Outlined.Home,
            contentDescription = "Início",
            tint = if (inicioAtivo) Color.White else Color(0xFFB8BECA),
            modifier = Modifier.size(22.dp)
          )
        }
      )

      ItemBarraInferior(
        rotulo = "Catálogo",
        ativo = catalogoAtivo,
        tag = "bottom_nav_catalog",
        modifier = Modifier.weight(1f),
        aoTocar = aoAbrirCatalogoShorts,
        icone = {
          Icon(
            imageVector = if (catalogoAtivo) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
            contentDescription = "Catálogo",
            tint = if (catalogoAtivo) Color.White else Color(0xFFB8BECA),
            modifier = Modifier.size(22.dp)
          )
        }
      )

      ItemBarraInferior(
        rotulo = "Buscar",
        ativo = buscaAtiva,
        tag = "bottom_nav_search",
        modifier = Modifier.weight(1f),
        aoTocar = aoAbrirBusca,
        icone = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Buscar",
            tint = if (buscaAtiva) Color.White else Color(0xFFB8BECA),
            modifier = Modifier.size(22.dp)
          )
        }
      )

      ItemBarraInferior(
        rotulo = "Minha MovFlix",
        ativo = minhaAtiva,
        tag = "bottom_nav_profile",
        modifier = Modifier.weight(1f),
        aoTocar = aoAbrirMinha,
        icone = {
          Box(
            Modifier
              .size(23.dp)
              .clip(RoundedCornerShape(6.dp))
              .border(
                width = if (minhaAtiva) 1.5.dp else 0.dp,
                color = if (minhaAtiva) Color.White else Color.Transparent,
                shape = RoundedCornerShape(6.dp)
              ),
            contentAlignment = Alignment.Center
          ) {
            Cara(p?.figura ?: "sorriso", p?.cor ?: "#38bdf8", 22)
          }
        }
      )
    }
  }
}

@Composable
private fun ItemBarraInferior(
  rotulo: String,
  ativo: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit,
  icone: @Composable () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  Column(
    modifier
      .testTag(tag)
      .fillMaxHeight()
      .clip(RoundedCornerShape(999.dp))
      .background(if (ativo) Color(0x28FFFFFF) else Color.Transparent)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 4.dp, vertical = 5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    icone()
    Spacer(Modifier.height(2.dp))
    Text(
      text = rotulo,
      color = if (ativo) Color.White else Color(0xFFB8BECA),
      fontSize = 10.sp,
      fontWeight = if (ativo) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

