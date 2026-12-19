package com.filmemeu.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.Perfil
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.data.UsuarioPainel
import kotlinx.coroutines.launch

/**
 * Modal de controle manual completo de uma conta pelo Administrador:
 * ativar/suspender acesso, ajustar perfis (1..4 + Infantil), excluir perfis criados,
 * editar validade/renovacao manualmente, desvincular aparelho e excluir conta.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModalGerenciarUsuarioAdmin(
  usuario: UsuarioPainel,
  sistemaConfig: SistemaConfig,
  agoraMs: Long,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  var trabalhando by remember { mutableStateOf(false) }
  var confirmarExclusao by remember(usuario.uid) { mutableStateOf(false) }
  var perfisConta by remember(usuario.uid) { mutableStateOf<List<Perfil>>(emptyList()) }
  var carregandoPerfis by remember(usuario.uid) { mutableStateOf(true) }
  var erroPerfis by remember(usuario.uid) { mutableStateOf<String?>(null) }
  var reloadPerfisTick by remember(usuario.uid) { mutableIntStateOf(0) }
  var feedbackErro by remember(usuario.uid) { mutableStateOf<String?>(null) }
  var feedbackOk by remember(usuario.uid) { mutableStateOf<String?>(null) }

  BackHandler(enabled = true) {
    if (confirmarExclusao) confirmarExclusao = false else aoFechar()
  }

  LaunchedEffect(usuario.uid, reloadPerfisTick) {
    carregandoPerfis = true
    erroPerfis = null
    val res = LicencaAcesso.listarPerfisUsuarioAdmin(ctx, usuario.uid)
    carregandoPerfis = false
    res.onSuccess { perfisConta = it }
      .onFailure { erroPerfis = it.message ?: "Não foi possível listar os perfis." }
  }

  val nome = usuario.displayName.ifBlank { usuario.email.substringBefore("@").ifBlank { "Usuário" } }
  val statusSnapshot = remember(usuario) {
    StatusAcessoUsuario(
      ativado = usuario.ativado,
      limitePerfis = usuario.limitePerfis,
      incluiInfantil = usuario.incluiInfantil,
      assinaturaAteMs = usuario.assinaturaAteMs,
      vencimentoManual = usuario.vencimentoManual,
      aparelhoHash = usuario.aparelhoHash,
      ehAdmin = false,
      carregado = true
    )
  }
  val vencimentoMs = remember(statusSnapshot, sistemaConfig) {
    LicencaAcesso.calcularVencimentoContaMs(statusSnapshot, sistemaConfig)
  }

  fun executarAcao(
    sucessoMsg: String,
    recarregarPerfis: Boolean = false,
    fecharAoConcluir: Boolean = false,
    bloco: suspend () -> Result<Unit>
  ) {
    if (trabalhando) return
    trabalhando = true
    feedbackErro = null
    feedbackOk = null
    escopo.launch {
      val res = bloco()
      trabalhando = false
      res.onSuccess {
        if (fecharAoConcluir) {
          Toast.makeText(ctx, sucessoMsg, Toast.LENGTH_LONG).show()
          aoFechar()
        } else {
          feedbackOk = sucessoMsg
          if (recarregarPerfis) reloadPerfisTick++
        }
      }.onFailure {
        feedbackErro = it.message ?: "Erro ao executar ação."
      }
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color(0xEB020617))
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
        .widthIn(max = 680.dp)
        .fillMaxHeight(0.92f)
        .border(1.5.dp, Cor.lineSoft, RoundedCornerShape(16.dp))
        .background(Cor.panel, RoundedCornerShape(16.dp))
        .padding(if (compacto) 14.dp else 20.dp)
    ) {
      // Cabecalho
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
            imageVector = Icons.Rounded.ManageAccounts,
            contentDescription = null,
            tint = Cor.accent,
            modifier = Modifier.size(22.dp)
          )
        }
        Column(Modifier.weight(1f)) {
          Text(
            text = "Gerenciar: $nome",
            color = Color.White,
            fontSize = if (compacto) 16.sp else 18.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = usuario.email.ifBlank { usuario.uid },
            color = Cor.muted,
            fontSize = 12.sp,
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
            .testTag("admin_manage_user_close_button")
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
            contentDescription = "Fechar gerenciamento",
            tint = if (destaqueFechar) Cor.sobreAccent else Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Spacer(Modifier.height(10.dp))
      Box(Modifier.fillMaxWidth().height(1.dp).background(Cor.line))
      Spacer(Modifier.height(10.dp))

      Column(
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (feedbackErro != null) {
          Text(feedbackErro!!, color = Cor.danger, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
        if (feedbackOk != null) {
          Text(feedbackOk!!, color = Cor.mp4, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }

        // 1. Status e acesso manual (Ativar / Encerrar)
        Column(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
            .background(Cor.bg, RoundedCornerShape(12.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Status da conta (Autônomo / Manual)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (usuario.ativado) {
              EtiquetaInfoAdmin("Ativa • ${usuario.limitePerfis.coerceAtLeast(1)} perfil(is)", Cor.mp4)
            } else {
              EtiquetaInfoAdmin("Suspensa / Aguardando código", Cor.warn)
            }
            if (usuario.dispositivo.isNotBlank()) {
              val devLabel = if (usuario.modelo.isNotBlank()) "${usuario.dispositivo} • ${usuario.modelo}" else usuario.dispositivo
              EtiquetaInfoAdmin(devLabel, Cor.accent)
            }
            EtiquetaInfoAdmin(
              if (usuario.aparelhoHash.isNotBlank()) "Aparelho travado" else "Aparelho livre",
              if (usuario.aparelhoHash.isNotBlank()) Color(0xFFA78BFA) else Cor.muted
            )
          }
          Text(
            "Encerrar bloqueia o cliente na hora sem apagar os perfis e o histórico. Você pode reativar quando quiser.",
            color = Cor.muted,
            fontSize = 11.5.sp
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (usuario.ativado) {
              BotaoPequenoIcone(
                texto = "Encerrar acesso",
                icone = Icons.Rounded.Block,
                corTexto = Cor.warn,
                habilitado = !trabalhando,
                tag = "admin_manage_suspend_button"
              ) {
                executarAcao("Acesso encerrado! O cliente voltou para a tela de ativação.") {
                  LicencaAcesso.encerrarAcessoUsuarioAdmin(ctx, usuario.uid)
                }
              }
            } else {
              BotaoPequenoIcone(
                texto = "Ativar conta (1 perfil)",
                icone = Icons.Rounded.CheckCircle,
                corTexto = Cor.mp4,
                habilitado = !trabalhando,
                tag = "admin_manage_activate_button"
              ) {
                executarAcao("Conta ativada manualmente com 1 perfil!") {
                  LicencaAcesso.atualizarLicencaUsuarioAdmin(
                    ctx = ctx,
                    targetUid = usuario.uid,
                    ativado = true,
                    limitePerfis = 1,
                    incluiInfantil = usuario.incluiInfantil,
                    assinaturaAteMs = usuario.assinaturaAteMs
                  )
                }
              }
            }

            if (usuario.aparelhoHash.isNotBlank()) {
              BotaoPequenoIcone(
                texto = "Desvincular aparelho",
                icone = Icons.Rounded.LinkOff,
                corTexto = Cor.accent,
                habilitado = !trabalhando,
                tag = "admin_manage_unlink_button"
              ) {
                executarAcao("Aparelho desvinculado! Outro e-mail já pode entrar nele.") {
                  LicencaAcesso.desvincularAparelhoAdmin(ctx, usuario.uid, usuario.aparelhoHash)
                }
              }
            }
          }
        }

        // 2. Perfis e Telas (Manual 1..4 + Infantil + lista real)
        Column(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
            .background(Cor.bg, RoundedCornerShape(12.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Perfis e Telas Simultâneas", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
          Text(
            "Ajuste livremente a quantidade de perfis adultos (aumente ou reduza quando precisar), mesmo que tenha sido liberada por código ou Pix.",
            color = Cor.muted,
            fontSize = 11.5.sp
          )

          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 3, 4).forEach { qtd ->
              val selecionado = usuario.ativado && usuario.limitePerfis == qtd
              ChipOpcaoAdmin(
                texto = "$qtd perfil${if (qtd > 1) "s" else ""}",
                selecionado = selecionado,
                tag = "admin_manage_profiles_$qtd"
              ) {
                executarAcao("Limite alterado para $qtd perfil(is)!") {
                  LicencaAcesso.atualizarLicencaUsuarioAdmin(
                    ctx = ctx,
                    targetUid = usuario.uid,
                    ativado = true,
                    limitePerfis = qtd,
                    incluiInfantil = usuario.incluiInfantil,
                    assinaturaAteMs = usuario.assinaturaAteMs
                  )
                }
              }
            }
          }

          ToggleOpcaoAdmin(
            rotulo = if (usuario.incluiInfantil) "Perfil Infantil: Liberado" else "Perfil Infantil: Bloqueado",
            ativo = usuario.incluiInfantil,
            corAtivo = Cor.warn,
            tag = "admin_manage_kids_toggle"
          ) {
            val novoKids = !usuario.incluiInfantil
            val limFinal = if (usuario.ativado) usuario.limitePerfis.coerceIn(1, 4) else 1
            executarAcao(if (novoKids) "Perfil Infantil liberado!" else "Perfil Infantil removido.") {
              LicencaAcesso.atualizarLicencaUsuarioAdmin(
                ctx = ctx,
                targetUid = usuario.uid,
                ativado = true,
                limitePerfis = limFinal,
                incluiInfantil = novoKids,
                assinaturaAteMs = usuario.assinaturaAteMs
              )
            }
          }

          Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text("Perfis criados nesta conta", color = Color(0xFFE2E8F0), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            IconButton(
              onClick = { reloadPerfisTick++ },
              enabled = !carregandoPerfis && !trabalhando,
              modifier = Modifier.testTag("admin_manage_reload_profiles")
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = "Recarregar perfis", tint = Cor.accent, modifier = Modifier.size(18.dp))
            }
          }

          if (carregandoPerfis) {
            Text("Carregando perfis...", color = Cor.muted, fontSize = 12.sp)
          } else if (erroPerfis != null) {
            Text(erroPerfis!!, color = Cor.danger, fontSize = 12.sp)
          } else if (perfisConta.isEmpty()) {
            Text("Nenhum perfil criado ainda nesta conta.", color = Cor.muted, fontSize = 12.sp)
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              perfisConta.forEach { p ->
                Row(
                  Modifier
                    .fillMaxWidth()
                    .border(1.dp, Cor.lineSoft, RoundedCornerShape(9.dp))
                    .background(Cor.panel, RoundedCornerShape(9.dp))
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Column(Modifier.weight(1f)) {
                    Text(p.nome, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      if (p.infantil) "Perfil Infantil" else "Perfil Adulto",
                      color = if (p.infantil) Cor.warn else Cor.muted,
                      fontSize = 11.sp
                    )
                  }
                  IconButton(
                    onClick = {
                      executarAcao("Perfil \"${p.nome}\" excluído!", recarregarPerfis = true) {
                        LicencaAcesso.excluirPerfilUsuarioAdmin(ctx, usuario.uid, p.id)
                      }
                    },
                    enabled = !trabalhando,
                    modifier = Modifier.testTag("admin_manage_delete_profile_${p.id}")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Excluir perfil ${p.nome}",
                      tint = Cor.danger,
                      modifier = Modifier.size(20.dp)
                    )
                  }
                }
              }
            }
          }
        }

        // 3. Liberacao por tempo (sem codigo) / Renovacao e validade manual
        Column(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
            .background(Cor.bg, RoundedCornerShape(12.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Liberar por Tempo (sem código) e Validade", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
          val vencidoAgora = vencimentoMs > 0L && agoraMs > vencimentoMs
          val textoValidade = when {
            usuario.vencimentoManual && usuario.assinaturaAteMs == 0L ->
              "Sem prazo de vencimento (liberado manualmente)."
            vencimentoMs > 0L && vencidoAgora ->
              "Vencido em ${formatarDataHoraCurta(vencimentoMs)}" +
                if (usuario.vencimentoManual) " (prazo manual)" else ""
            vencimentoMs > 0L ->
              "Vence em ${formatarDataHoraCurta(vencimentoMs)} • ${LicencaAcesso.formatarTempoRestanteCurto(vencimentoMs, agoraMs)}" +
                if (usuario.vencimentoManual) " (sem código / manual)" else " (automático)"
            !sistemaConfig.cobrancaAtiva ->
              "Sem vencimento agora (cobrança desligada). Você pode liberar horas/dias abaixo mesmo sem código."
            else -> "Sem data definida (segue regra padrão)."
          }
          Text(
            text = textoValidade,
            color = if (vencidoAgora) Cor.danger else Color(0xFFBAE6FD),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "Libera o cliente para assistir pelo tempo escolhido mesmo sem código e mesmo com Pix desligado. Ao acabar o tempo, volta a pedir código.",
            color = Cor.muted,
            fontSize = 11.5.sp
          )

          fun concederTempoSemCodigo(duracaoMs: Long, tituloTempo: String) {
            val agora = System.currentTimeMillis()
            val novoAte = agora + duracaoMs
            executarAcao("Acesso liberado por $tituloTempo (até ${formatarDataHoraCurta(novoAte)})!") {
              LicencaAcesso.atualizarLicencaUsuarioAdmin(
                ctx = ctx,
                targetUid = usuario.uid,
                ativado = true,
                limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                incluiInfantil = usuario.incluiInfantil,
                assinaturaAteMs = novoAte,
                vencimentoManual = true
              )
            }
          }

          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao(
              texto = "+2 horas",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_grant_2h")
            ) {
              concederTempoSemCodigo(2L * LicencaAcesso.UMA_HORA_MS, "2 horas")
            }

            Botao(
              texto = "+24h (1 dia)",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_grant_24h")
            ) {
              concederTempoSemCodigo(LicencaAcesso.UM_DIA_MS, "24 horas")
            }

            Botao(
              texto = "+3 dias",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_grant_3d")
            ) {
              concederTempoSemCodigo(3L * LicencaAcesso.UM_DIA_MS, "3 dias")
            }

            Botao(
              texto = "+7 dias",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_grant_7d")
            ) {
              concederTempoSemCodigo(7L * LicencaAcesso.UM_DIA_MS, "7 dias")
            }
          }

          var tempoPersonalizadoTexto by remember(usuario.uid) { mutableStateOf("2") }
          var unidadeEmHoras by remember(usuario.uid) { mutableStateOf(true) }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Campo(
              rotulo = null,
              valor = tempoPersonalizadoTexto,
              aoMudar = { tempoPersonalizadoTexto = it.filter { ch -> ch.isDigit() }.take(3) },
              dica = "Qtd",
              compacto = true,
              modifier = Modifier
                .widthIn(min = 72.dp, max = 96.dp)
                .align(Alignment.CenterVertically)
                .testTag("admin_manage_custom_time_input")
            )
            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
              ChipOpcaoAdmin(
                texto = "Horas",
                selecionado = unidadeEmHoras,
                tag = "admin_manage_unit_hours"
              ) { unidadeEmHoras = true }
            }
            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
              ChipOpcaoAdmin(
                texto = "Dias",
                selecionado = !unidadeEmHoras,
                tag = "admin_manage_unit_days"
              ) { unidadeEmHoras = false }
            }
            Botao(
              texto = "Liberar tempo",
              jeito = Jeito.PRIMARIO,
              pequeno = true,
              ligado = !trabalhando && (tempoPersonalizadoTexto.toIntOrNull() ?: 0) > 0,
              modifier = Modifier
                .align(Alignment.CenterVertically)
                .testTag("admin_manage_grant_custom_time")
            ) {
              val qtd = (tempoPersonalizadoTexto.toIntOrNull() ?: 0).coerceIn(1, 365)
              if (unidadeEmHoras) {
                concederTempoSemCodigo(qtd.toLong() * LicencaAcesso.UMA_HORA_MS, "$qtd hora(s)")
              } else {
                concederTempoSemCodigo(qtd.toLong() * LicencaAcesso.UM_DIA_MS, "$qtd dia(s)")
              }
            }
          }

          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao(
              texto = "+1 mês",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_add_30d")
            ) {
              val agora = System.currentTimeMillis()
              val refAtual = maxOf(vencimentoMs, usuario.assinaturaAteMs)
              val base = LicencaAcesso.calcularBaseRenovacaoMs(refAtual, agora)
              val novoAte = LicencaAcesso.adicionarMesesCalendarioMs(base, 1)
              executarAcao("Validade estendida até ${formatarDataCurta(novoAte)}") {
                LicencaAcesso.atualizarLicencaUsuarioAdmin(
                  ctx = ctx,
                  targetUid = usuario.uid,
                  ativado = true,
                  limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                  incluiInfantil = usuario.incluiInfantil,
                  assinaturaAteMs = novoAte,
                  vencimentoManual = true
                )
              }
            }

            Botao(
              texto = "+3 meses",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_add_90d")
            ) {
              val agora = System.currentTimeMillis()
              val refAtual = maxOf(vencimentoMs, usuario.assinaturaAteMs)
              val base = LicencaAcesso.calcularBaseRenovacaoMs(refAtual, agora)
              val novoAte = LicencaAcesso.adicionarMesesCalendarioMs(base, 3)
              executarAcao("Validade estendida até ${formatarDataCurta(novoAte)}") {
                LicencaAcesso.atualizarLicencaUsuarioAdmin(
                  ctx = ctx,
                  targetUid = usuario.uid,
                  ativado = true,
                  limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                  incluiInfantil = usuario.incluiInfantil,
                  assinaturaAteMs = novoAte,
                  vencimentoManual = true
                )
              }
            }

            Botao(
              texto = "-1 mês",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_sub_30d")
            ) {
              val atualRef = maxOf(vencimentoMs, usuario.assinaturaAteMs).takeIf { it > 0L }
                ?: System.currentTimeMillis()
              val novoAte = LicencaAcesso.adicionarMesesCalendarioMs(atualRef, -1).coerceAtLeast(1L)
              executarAcao("Validade reduzida para ${formatarDataCurta(novoAte)}") {
                LicencaAcesso.atualizarLicencaUsuarioAdmin(
                  ctx = ctx,
                  targetUid = usuario.uid,
                  ativado = usuario.ativado,
                  limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                  incluiInfantil = usuario.incluiInfantil,
                  assinaturaAteMs = novoAte,
                  vencimentoManual = true
                )
              }
            }

            Botao(
              texto = "Sem prazo",
              jeito = Jeito.COMUM,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_unlimited_time")
            ) {
              executarAcao("Conta liberada sem prazo de vencimento!") {
                LicencaAcesso.atualizarLicencaUsuarioAdmin(
                  ctx = ctx,
                  targetUid = usuario.uid,
                  ativado = true,
                  limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                  incluiInfantil = usuario.incluiInfantil,
                  assinaturaAteMs = 0L,
                  vencimentoManual = true
                )
              }
            }

            Botao(
              texto = "Vencer agora",
              jeito = Jeito.PERIGO,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_expire_now")
            ) {
              val passado = (System.currentTimeMillis() - 60_000L).coerceAtLeast(1L)
              executarAcao("Prazo encerrado! Ao tentar assistir, pedirá código ou renovação.") {
                LicencaAcesso.atualizarLicencaUsuarioAdmin(
                  ctx = ctx,
                  targetUid = usuario.uid,
                  ativado = true,
                  limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                  incluiInfantil = usuario.incluiInfantil,
                  assinaturaAteMs = passado,
                  vencimentoManual = true
                )
              }
            }

            if (usuario.vencimentoManual || usuario.assinaturaAteMs > 0L) {
              Botao(
                texto = "Voltar ao automático",
                jeito = Jeito.FANTASMA,
                pequeno = true,
                ligado = !trabalhando,
                modifier = Modifier.testTag("admin_manage_auto_billing")
              ) {
                executarAcao("Conta voltou a seguir a regra automática de cobrança.") {
                  LicencaAcesso.atualizarLicencaUsuarioAdmin(
                    ctx = ctx,
                    targetUid = usuario.uid,
                    ativado = usuario.ativado,
                    limitePerfis = usuario.limitePerfis.coerceIn(0, 4),
                    incluiInfantil = usuario.incluiInfantil,
                    assinaturaAteMs = 0L,
                    vencimentoManual = false
                  )
                }
              }
            }
          }
        }

        // 4. Excluir conta definitivamente
        Column(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.danger.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .background(Color(0x16EF4444), RoundedCornerShape(12.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Excluir conta do sistema", color = Cor.danger, fontSize = 14.sp, fontWeight = FontWeight.Bold)
          Text(
            "Apaga cadastro, perfis, favoritos, histórico e libera o aparelho vinculado. Se o usuário entrar de novo com Google, começará zerado (precisará de novo código/Pix).",
            color = Color(0xFFE2E8F0),
            fontSize = 11.5.sp
          )

          if (!confirmarExclusao) {
            Botao(
              texto = "Excluir conta",
              jeito = Jeito.PERIGO,
              pequeno = true,
              ligado = !trabalhando,
              modifier = Modifier.testTag("admin_manage_delete_account_ask")
            ) { confirmarExclusao = true }
          } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              BotaoPequenoIcone(
                texto = if (trabalhando) "Excluindo..." else "Confirmar exclusão definitiva",
                icone = Icons.Rounded.DeleteForever,
                corTexto = Cor.danger,
                habilitado = !trabalhando,
                tag = "admin_manage_delete_account_confirm"
              ) {
                executarAcao("Conta excluída do sistema.", fecharAoConcluir = true) {
                  LicencaAcesso.excluirContaUsuarioAdmin(ctx, usuario.uid, usuario.aparelhoHash)
                }
              }
              Botao(
                texto = "Cancelar",
                jeito = Jeito.FANTASMA,
                pequeno = true,
                ligado = !trabalhando,
                modifier = Modifier.testTag("admin_manage_delete_account_cancel")
              ) { confirmarExclusao = false }
            }
          }
        }
      }
    }
  }
}
