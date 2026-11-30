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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.data.Conta

/** As abas do cabecalho, com secao dedicada para Doramas. */
val ABAS_PRINCIPAIS = listOf("Início", "Filmes", "Séries", "Doramas")
const val ABA_DORAMAS = 3
const val ABA_MINHA = 4

/**
 * O cabecalho unificado do MovFlix, igual ao da versao web.
 *
 * Navegacao horizontal 100% explicita pelo D-pad entre:
 * Avatar <-> Busca (Lupa) <-> Início <-> Filmes <-> Séries <-> Doramas <-> Minha MovFlix,
 * com FocusRequesters fixos para nunca perder o cursor ao trocar de aba.
 */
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
  aoRegistrarFocarCabecalho: (() -> Unit) -> Unit = {},
  trocarAbaAoFocar: Boolean = false,
  aoFocarCabecalho: () -> Unit = {},
  aoDescerDoCabecalho: (() -> Boolean)? = null
) {
  var menuAberto by remember { mutableStateOf(false) }
  val p = Conta.perfil
  val tamAvatar = if (compacto) 34 else 40
  val inputMode = LocalInputModeManager.current
  val focusManager = LocalFocusManager.current

  // FocusRequesters fixos e permanentes por botao para nunca perder o foco durante recomposicoes.
  val focoAvatar = remember { FocusRequester() }
  val focoLupa = remember { FocusRequester() }
  val focosAbas = remember { List(ABAS_PRINCIPAIS.size) { FocusRequester() } }
  val focoMinha = remember { FocusRequester() }
  val focoTrocarPerfil = remember { FocusRequester() }
  val focoSair = remember { FocusRequester() }

  LaunchedEffect(abaSelecionada, buscaAberta) {
    aoRegistrarFocarCabecalho {
      val alvo = when {
        buscaAberta -> focoLupa
        abaSelecionada == ABA_MINHA -> focoMinha
        else -> focosAbas[abaSelecionada.coerceIn(0, ABAS_PRINCIPAIS.lastIndex)]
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
        Brush.verticalGradient(listOf(Color(0xFF0A1120), Color(0xEE0F172A)))
      )
      .padding(
        horizontal = if (compacto) 14.dp else 24.dp,
        vertical = if (compacto) 8.dp else 12.dp
      )
  ) {
    if (retrato) {
      // Layout smartphone retrato: linha superior (Avatar | MovFlix | Busca) e abas abaixo sem corte.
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
                direita = focoLupa,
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
            .clickable(interactionSource = fonteAvatar, indication = null) {
              if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
              menuAberto = !menuAberto
            }
            .padding(2.dp)
        ) {
          Cara(p?.figura ?: "sorriso", p?.cor ?: "#38bdf8", tamAvatar)
        }

        NomeMovFlix(tamanho = 20)

        BotaoLupa(
          ativa = buscaAberta,
          compacto = true,
          modifier = Modifier
            .focusRequester(focoLupa)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              tratarNavegacaoCabecalho(
                ev.key,
                esquerda = focoAvatar,
                direita = null,
                baixo = focoMinha
              )
            },
          aoTocar = {
            if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
            menuAberto = false
            aoAbrirBusca()
          }
        )
      }

      Spacer(Modifier.height(8.dp))

      Row(
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        ABAS_PRINCIPAIS.forEachIndexed { indice, nome ->
          val selecionada = !buscaAberta && abaSelecionada == indice
          val reqEsquerda = if (indice == 0) null else focosAbas[indice - 1]
          val reqDireita = if (indice == ABAS_PRINCIPAIS.lastIndex) focoMinha else focosAbas[indice + 1]
          BotaoAbaWeb(
            texto = nome,
            selecionada = selecionada,
            compacto = true,
            destaquePilula = false,
            trocarAoFocar = trocarAbaAoFocar,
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

        val minhaAtiva = !buscaAberta && abaSelecionada == ABA_MINHA
        BotaoAbaWeb(
          texto = "Minha MovFlix",
          selecionada = minhaAtiva,
          compacto = true,
          destaquePilula = true,
          trocarAoFocar = trocarAbaAoFocar,
          modifier = Modifier
            .focusRequester(focoMinha)
            .onPreviewKeyEvent { ev ->
              if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              tratarNavegacaoCabecalho(
                ev.key,
                esquerda = focosAbas.last(),
                direita = null,
                cima = focoLupa
              )
            },
          aoTocar = {
            if (inputMode.inputMode == InputMode.Touch) focusManager.clearFocus()
            menuAberto = false
            aoTrocarAba(ABA_MINHA)
          }
        )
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
          Conta.perfil?.nome ?: (Conta.email ?: ""),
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
                  runCatching { focoSair.requestFocus() }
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
                  runCatching { focoTrocarPerfil.requestFocus() }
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
  val tam = if (compacto) 36.dp else 38.dp
  Box(
    modifier
      .testTag("header_search_button")
      .size(tam)
      .clip(CircleShape)
      .background(
        when {
          destaque -> Color(0xFF1D3557)
          ativa -> Cor.line
          else -> Color.Transparent
        }
      )
      .border(
        width = if (destaque) 2.5.dp else if (ativa) 1.5.dp else 0.dp,
        color = when {
          destaque -> Color.White
          ativa -> Cor.accent
          else -> Color.Transparent
        },
        shape = CircleShape
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = "Buscar",
      tint = if (ativa || destaque) Cor.accent else Cor.text,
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
          destaquePilula && selecionada -> Color(0xFF14243D)
          mostrarFundoPilula -> Color(0xFF1C2942)
          else -> Color.Transparent
        }
      )
      .border(
        width = if (destaque) 2.dp else if (destaquePilula && selecionada) 1.5.dp else 0.dp,
        color = when {
          destaque -> Color.White
          destaquePilula && selecionada -> Cor.accent
          else -> Color.Transparent
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(
        horizontal = if (compacto) 12.dp else 16.dp,
        vertical = if (compacto) 7.dp else 8.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      texto,
      color = if (selecionada || destaque) Cor.text else Cor.muted,
      fontSize = if (compacto) 13.sp else 14.sp,
      fontWeight = if (selecionada || destaque) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1
    )
  }
}
