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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.filmemeu.app.R
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.InfoAtualizacao
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.SistemaConfig
import kotlinx.coroutines.delay

/**
 * Painel Administrativo completo, bloqueado exclusivamente para a conta `kellyzauso@gmail.com`.
 * Reune contagem em tempo real de pessoas e dispositivos online, gestao de anuncios no sistema,
 * chaves globais (modo manutencao / TV ao Vivo) e publicacao de atualizacao do app.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ModalPainelAdmin(
  atualizacaoPublicada: InfoAtualizacao?,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val ehAdmin = Conta.ehAdmin && !ehTv

  BackHandler(enabled = true) { aoFechar() }

  val focoPrimeiraAba = remember { FocusRequester() }
  LaunchedEffect(ehAdmin) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoPrimeiraAba.requestFocus() }
  }

  if (!ehAdmin) {
    Box(
      Modifier
        .fillMaxSize()
        .background(Color(0xD9020617))
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Column(
        Modifier
          .widthIn(max = 460.dp)
          .border(1.5.dp, Cor.danger.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
          .background(Cor.panel, RoundedCornerShape(14.dp))
          .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Acesso restrito", color = Cor.danger, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
          if (ehTv) {
            "O Painel Administrativo fica disponível apenas no smartphone para a conta ${Conta.EMAIL_ADMIN}."
          } else {
            "Este painel é exclusivo da conta administradora (${Conta.EMAIL_ADMIN})."
          },
          color = Cor.muted,
          fontSize = 13.5.sp
        )
        Botao(texto = "Fechar", jeito = Jeito.PRIMARIO, modifier = Modifier.focusRequester(focoPrimeiraAba)) {
          aoFechar()
        }
      }
    }
    return
  }

  val usuarios by remember(ctx) { PainelAdmin.observarUsuariosAdmin(ctx) }
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val anuncios by remember(ctx) { PainelAdmin.observarAnuncios(ctx) }
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val sistemaConfig by remember(ctx) { PainelAdmin.observarSistemaConfig(ctx) }
    .collectAsStateWithLifecycle(initialValue = SistemaConfig())
  val codigos by remember(ctx) { LicencaAcesso.observarCodigosAdmin(ctx) }
    .collectAsStateWithLifecycle(initialValue = emptyList())

  var agoraMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(15_000L)
      agoraMs = System.currentTimeMillis()
    }
  }

  val resumo = remember(usuarios, agoraMs) {
    PainelAdmin.calcularResumoAdmin(usuarios, agoraMs)
  }

  var abaAdmin by remember { mutableIntStateOf(0) }
  var usuarioGerenciandoUid by remember { mutableStateOf<String?>(null) }
  val usuarioGerenciando = remember(usuarios, usuarioGerenciandoUid) {
    usuarioGerenciandoUid?.let { uid -> usuarios.firstOrNull { it.uid == uid } }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color(0xE0020617))
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(horizontal = 14.dp, vertical = 14.dp),
    contentAlignment = Alignment.Center
  ) {
    val compacto = maxWidth < 600.dp

    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 860.dp)
        .fillMaxHeight(0.94f)
        .border(1.5.dp, Cor.lineSoft, RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(if (compacto) 14.dp else 20.dp)
    ) {
      // Cabecalho do Painel Admin
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Color(0x2638BDF8)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.AdminPanelSettings,
            contentDescription = stringResource(R.string.admin_panel_title),
            tint = Cor.accent,
            modifier = Modifier.size(22.dp)
          )
        }

        Column(Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.admin_panel_title),
            color = Color.White,
            fontSize = if (compacto) 17.sp else 20.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${Conta.EMAIL_ADMIN} • ${resumo.totalOnline} online agora de ${resumo.totalUsuarios}",
            color = Cor.mp4,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        val fonteFechar = remember { MutableInteractionSource() }
        val focadoFechar by fonteFechar.collectIsFocusedAsState()
        val hoverFechar by fonteFechar.collectIsHoveredAsState()
        val destaqueFechar = focadoFechar || hoverFechar

        Box(
          Modifier
            .testTag("admin_panel_close_button")
            .size(48.dp)
            .clip(CircleShape)
            .background(if (destaqueFechar) Color.White else Cor.bgSoft)
            .border(1.dp, if (destaqueFechar) Color.White else Cor.lineSoft, CircleShape)
            .hoverable(interactionSource = fonteFechar)
            .focusable(interactionSource = fonteFechar)
            .aoConfirmarTecla(aoConfirmar = aoFechar)
            .clickable(interactionSource = fonteFechar, indication = null) { aoFechar() },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.admin_update_close),
            tint = if (destaqueFechar) Cor.sobreAccent else Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      // Abas do painel administrativo
      Row(
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        AbaBotaoAdmin(
          rotulo = "Usuários (${resumo.totalOnline}/${resumo.totalUsuarios})",
          icone = Icons.Rounded.People,
          selecionada = abaAdmin == 0,
          tag = "admin_tab_users",
          modifier = Modifier.focusRequester(focoPrimeiraAba)
        ) { abaAdmin = 0 }

        AbaBotaoAdmin(
          rotulo = "Anúncios (${anuncios.count { it.ativo }})",
          icone = Icons.Rounded.Campaign,
          selecionada = abaAdmin == 1,
          tag = "admin_tab_ads"
        ) { abaAdmin = 1 }

        AbaBotaoAdmin(
          rotulo = "Sistema",
          icone = Icons.Rounded.Build,
          selecionada = abaAdmin == 2,
          tag = "admin_tab_system"
        ) { abaAdmin = 2 }

        AbaBotaoAdmin(
          rotulo = "Atualização",
          icone = Icons.Rounded.SystemUpdate,
          selecionada = abaAdmin == 3,
          tag = "admin_tab_update"
        ) { abaAdmin = 3 }

        AbaBotaoAdmin(
          rotulo = "Códigos e Pix (${codigos.count { !it.usado }})",
          icone = Icons.Rounded.VpnKey,
          selecionada = abaAdmin == 4,
          tag = "admin_tab_codes_pix"
        ) { abaAdmin = 4 }
      }

      Spacer(Modifier.height(12.dp))
      Box(Modifier.fillMaxWidth().height(1.dp).background(Cor.line))
      Spacer(Modifier.height(12.dp))

      Column(
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        when (abaAdmin) {
          0 -> AbaAdminUsuarios(
            usuarios = usuarios,
            resumo = resumo,
            sistemaConfig = sistemaConfig,
            agoraMs = agoraMs,
            compacto = compacto,
            aoGerenciarUsuario = { u -> usuarioGerenciandoUid = u.uid }
          )
          1 -> AbaAdminAnuncios(
            anuncios = anuncios,
            compacto = compacto
          )
          2 -> AbaAdminSistema(
            sistemaConfig = sistemaConfig
          )
          3 -> ConteudoPublicarAtualizacao(
            atualizacaoPublicada = atualizacaoPublicada,
            mostrarBotaoFechar = false,
            focarCampoInicial = false,
            aoFechar = aoFechar
          )
          4 -> AbaAdminLicencasEPix(
            sistemaConfig = sistemaConfig,
            codigos = codigos,
            compacto = compacto
          )
        }
      }
    }

    if (usuarioGerenciando != null) {
      ModalGerenciarUsuarioAdmin(
        usuario = usuarioGerenciando,
        sistemaConfig = sistemaConfig,
        agoraMs = agoraMs,
        aoFechar = { usuarioGerenciandoUid = null }
      )
    }
  }
}

@Composable
private fun AbaBotaoAdmin(
  rotulo: String,
  icone: ImageVector,
  selecionada: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  Row(
    modifier
      .testTag(tag)
      .heightIn(min = 44.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(
        when {
          selecionada -> Cor.accentStrong
          destaque -> Color(0x33FFFFFF)
          else -> Cor.bg
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = when {
          destaque -> Color.White
          selecionada -> Cor.accent
          else -> Cor.lineSoft
        },
        shape = RoundedCornerShape(10.dp)
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 14.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Icon(
      imageVector = icone,
      contentDescription = null,
      tint = if (selecionada) Cor.sobreAccent else Cor.text,
      modifier = Modifier.size(16.dp)
    )
    Text(
      text = rotulo,
      color = if (selecionada) Cor.sobreAccent else Cor.text,
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1
    )
  }
}
