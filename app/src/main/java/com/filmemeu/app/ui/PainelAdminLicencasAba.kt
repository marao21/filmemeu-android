package com.filmemeu.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.data.CodigoAtivacao
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.ExportacaoCodigos
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.SistemaConfig
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun centavosParaTextoInput(centavos: Int): String {
  val reais = centavos.coerceAtLeast(0) / 100.0
  return "%.2f".format(Locale.US, reais).replace('.', ',')
}

private fun textoReaisParaCentavos(texto: String, padrao: Int): Int {
  val limpo = texto.trim()
    .replace("R$", "", ignoreCase = true)
    .replace(" ", "")
    .replace(",", ".")
  val valor = limpo.toDoubleOrNull() ?: return padrao
  return (valor * 100.0).toInt().coerceIn(0, 1_000_000)
}

internal fun formatarDataCurta(ms: Long): String {
  if (ms <= 0L) return "--/--/----"
  val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply {
    timeZone = LicencaAcesso.TZ_BRASIL
  }
  return fmt.format(Date(ms))
}

internal fun formatarDataHoraCurta(ms: Long): String {
  if (ms <= 0L) return "--/--/---- --:--"
  val fmt = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR")).apply {
    timeZone = LicencaAcesso.TZ_BRASIL
  }
  return fmt.format(Date(ms))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AbaAdminLicencasEPix(
  sistemaConfig: SistemaConfig,
  codigos: List<CodigoAtivacao>,
  compacto: Boolean
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  // Configuracoes de cobranca e Pix
  var cobrancaAtiva by remember(sistemaConfig) { mutableStateOf(sistemaConfig.cobrancaAtiva) }
  var diasGratisTexto by remember(sistemaConfig) {
    mutableStateOf(sistemaConfig.diasGratisAposAtivacao.toString())
  }
  var precoPerfilTexto by remember(sistemaConfig) {
    mutableStateOf(centavosParaTextoInput(sistemaConfig.precoPerfilCentavos))
  }
  var precoRenovacaoTexto by remember(sistemaConfig) {
    mutableStateOf(centavosParaTextoInput(sistemaConfig.precoRenovacaoCentavos))
  }
  var chavePixManual by remember(sistemaConfig) { mutableStateOf(sistemaConfig.chavePixManual) }
  var pixApiUrl by remember(sistemaConfig) {
    mutableStateOf(sistemaConfig.pixApiUrl.ifBlank { PainelAdmin.PIX_API_URL_PADRAO })
  }
  var salvandoConfig by remember { mutableStateOf(false) }
  var msgConfigErro by remember { mutableStateOf<String?>(null) }
  var msgConfigOk by remember { mutableStateOf<String?>(null) }

  // Gerador de codigos unicos
  var qtdGerar by remember { mutableIntStateOf(5) }
  var qtdPerfisCodigo by remember { mutableIntStateOf(1) }
  var incluiInfantilCodigo by remember { mutableStateOf(true) }
  var diasExtraCodigo by remember { mutableIntStateOf(0) }
  var gerandoCodigos by remember { mutableStateOf(false) }
  var ultimoLoteGerado by remember { mutableStateOf<List<CodigoAtivacao>>(emptyList()) }
  var msgCodigosErro by remember { mutableStateOf<String?>(null) }
  var msgCodigosOk by remember { mutableStateOf<String?>(null) }

  // Filtro da lista de codigos
  var filtroCodigos by remember { mutableStateOf("disponiveis") }
  var conteudoPendenteSalvar by remember { mutableStateOf("") }

  val salvarXmlLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/xml")
  ) { uri ->
    if (uri != null && conteudoPendenteSalvar.isNotEmpty()) {
      ExportacaoCodigos.salvarArquivoEmUri(ctx, uri, conteudoPendenteSalvar)
        .onSuccess { Toast.makeText(ctx, "Arquivo XML salvo!", Toast.LENGTH_SHORT).show() }
        .onFailure { Toast.makeText(ctx, it.message ?: "Erro ao salvar XML.", Toast.LENGTH_SHORT).show() }
    }
  }

  val salvarSheetLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/csv")
  ) { uri ->
    if (uri != null && conteudoPendenteSalvar.isNotEmpty()) {
      ExportacaoCodigos.salvarArquivoEmUri(ctx, uri, conteudoPendenteSalvar)
        .onSuccess { Toast.makeText(ctx, "Planilha Sheet (.csv) salva!", Toast.LENGTH_SHORT).show() }
        .onFailure { Toast.makeText(ctx, it.message ?: "Erro ao salvar planilha.", Toast.LENGTH_SHORT).show() }
    }
  }

  val disponiveis = remember(codigos) { codigos.filter { !it.usado } }
  val usados = remember(codigos) { codigos.filter { it.usado } }
  val codigosVisiveis = remember(codigos, disponiveis, usados, filtroCodigos) {
    when (filtroCodigos) {
      "disponiveis" -> disponiveis
      "usados" -> usados
      else -> codigos
    }
  }

  Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // 1. Cobranca e Periodo Gratis de 30 Dias + Pix Automatico
    Column(
      Modifier
        .fillMaxWidth()
        .border(
          1.dp,
          if (cobrancaAtiva) Cor.mp4.copy(alpha = 0.55f) else Cor.lineSoft,
          RoundedCornerShape(12.dp)
        )
        .background(Cor.bg, RoundedCornerShape(12.dp))
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Rounded.QrCode2,
          contentDescription = null,
          tint = if (cobrancaAtiva) Cor.mp4 else Cor.accent
        )
        Column(Modifier.weight(1f)) {
          Text("Cobrança e Pix Automático", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Text(
            if (cobrancaAtiva) {
              val baseMs = sistemaConfig.cobrancaAtivadaEmMs.takeIf { it > 0L } ?: System.currentTimeMillis()
              val fimGratis = LicencaAcesso.adicionarPeriodoCalendarioMs(
                baseMs,
                sistemaConfig.diasGratisAposAtivacao.coerceIn(1, 365)
              )
              "LIGADA • Contas ativas encerram em ${formatarDataCurta(fimGratis)} (bloqueia no dia seguinte; aviso 3 dias antes; ${Conta.EMAIL_ADMIN} nunca vence)."
            } else {
              "DESLIGADA • Nenhuma conta tem data de vencimento agora. Ao ligar o Pix, o ciclo mensal passa a valer (ex: dia 16 -> vence dia 16 do mês seguinte, bloqueia dia 17; ${Conta.EMAIL_ADMIN} nunca vence)."
            },
            color = if (cobrancaAtiva) Cor.mp4 else Cor.muted,
            fontSize = 12.sp
          )
        }
      }

      ToggleOpcaoAdmin(
        rotulo = if (cobrancaAtiva) "Sistema de cobrança: LIGADO" else "Sistema de cobrança: Desligado (só códigos)",
        ativo = cobrancaAtiva,
        corAtivo = Cor.mp4,
        tag = "admin_billing_toggle"
      ) { cobrancaAtiva = !cobrancaAtiva }

      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Campo(
          rotulo = "Dias grátis ao ligar",
          valor = diasGratisTexto,
          aoMudar = { v -> diasGratisTexto = v.filter { it.isDigit() }.take(3) },
          numero = true,
          compacto = true,
          modifier = Modifier.weight(1f).testTag("admin_grace_days_input")
        )
        Campo(
          rotulo = "Por perfil (R$)",
          valor = precoPerfilTexto,
          aoMudar = { if (it.length <= 10) precoPerfilTexto = it },
          compacto = true,
          modifier = Modifier.weight(1f).testTag("admin_profile_price_input")
        )
        if (!compacto) {
          Campo(
            rotulo = "Renovação (R$)",
            valor = precoRenovacaoTexto,
            aoMudar = { if (it.length <= 10) precoRenovacaoTexto = it },
            compacto = true,
            modifier = Modifier.weight(1f).testTag("admin_renewal_price_input")
          )
        }
      }
      if (compacto) {
        Campo(
          rotulo = "Valor base da renovação mensal (R$)",
          valor = precoRenovacaoTexto,
          aoMudar = { if (it.length <= 10) precoRenovacaoTexto = it },
          compacto = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_renewal_price_input")
        )
      }

      Campo(
        rotulo = "Chave Pix manual (opcional para fallback)",
        valor = chavePixManual,
        aoMudar = { if (it.length <= 200) chavePixManual = it },
        dica = "Ex: seuemail@pix.com ou CPF/CNPJ/Aleatória",
        compacto = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_manual_pix_key_input")
      )

      Campo(
        rotulo = "URL da API Pix Automático (Supabase / Mercado Pago)",
        valor = pixApiUrl,
        aoMudar = { if (it.length <= 500) pixApiUrl = it },
        dica = PainelAdmin.PIX_API_URL_PADRAO,
        compacto = true,
        acaoDoTeclado = ImeAction.Done,
        modifier = Modifier.fillMaxWidth().testTag("admin_pix_api_url_input")
      )

      Text(
        text = "Com essa URL preenchida, o cliente paga o Pix no app e a conta ou perfil extra ativa na hora sem você precisar gerar código.",
        color = Cor.muted,
        fontSize = 11.5.sp
      )

      if (msgConfigErro != null) {
        Text(msgConfigErro!!, color = Cor.danger, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
      }
      if (msgConfigOk != null) {
        Text(msgConfigOk!!, color = Cor.mp4, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
      }

      Botao(
        texto = if (salvandoConfig) "Salvando..." else "Salvar cobrança e Pix",
        jeito = Jeito.PRIMARIO,
        ligado = !salvandoConfig,
        modifier = Modifier.testTag("admin_save_billing_button")
      ) {
        if (salvandoConfig) return@Botao
        salvandoConfig = true
        msgConfigErro = null
        msgConfigOk = null
        val dias = (diasGratisTexto.toIntOrNull() ?: 30).coerceIn(1, 365)
        val precoPerfil = textoReaisParaCentavos(precoPerfilTexto, sistemaConfig.precoPerfilCentavos)
        val precoRenov = textoReaisParaCentavos(precoRenovacaoTexto, sistemaConfig.precoRenovacaoCentavos)
        val ativadaEm = if (cobrancaAtiva) {
          sistemaConfig.cobrancaAtivadaEmMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        } else {
          0L
        }
        escopo.launch {
          val res = PainelAdmin.salvarSistemaConfigAdmin(
            ctx = ctx,
            config = sistemaConfig.copy(
              cobrancaAtiva = cobrancaAtiva,
              cobrancaAtivadaEmMs = ativadaEm,
              diasGratisAposAtivacao = dias,
              precoPerfilCentavos = precoPerfil,
              precoRenovacaoCentavos = precoRenov,
              chavePixManual = chavePixManual,
              pixApiUrl = pixApiUrl
            )
          )
          salvandoConfig = false
          res.onSuccess {
            msgConfigOk = if (it.cobrancaAtiva) {
              "Cobrança ativada com $dias dias grátis a partir de hoje!"
            } else {
              "Configurações de cobrança e Pix salvas!"
            }
          }.onFailure {
            msgConfigErro = it.message ?: "Não foi possível salvar."
          }
        }
      }
    }

    // 2. Gerador de Codigos de Ativacao (Uso unico, sem prazo antes de usar)
    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, Cor.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
        .background(Cor.bg, RoundedCornerShape(12.dp))
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = Cor.accent)
        Column(Modifier.weight(1f)) {
          Text("Gerador de Códigos (sem validade)", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Text(
            "Gere códigos antes para distribuir. Não expiram aguardando uso e cada código só pode ser ativado 1 única vez.",
            color = Cor.muted,
            fontSize = 12.sp
          )
        }
      }

      Text("Quantidade para gerar", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(1, 5, 10, 20).forEach { q ->
          ChipOpcaoAdmin(
            texto = "$q código${if (q > 1) "s" else ""}",
            selecionado = qtdGerar == q,
            tag = "admin_gen_qty_$q"
          ) { qtdGerar = q }
        }
      }

      Text("Perfis adultos liberados (e telas simultâneas)", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ChipOpcaoAdmin(
          texto = "Só renovação",
          selecionado = qtdPerfisCodigo == 0,
          tag = "admin_gen_profiles_0"
        ) {
          qtdPerfisCodigo = 0
          if (diasExtraCodigo <= 0) diasExtraCodigo = 30
        }
        listOf(1, 2, 3, 4).forEach { p ->
          ChipOpcaoAdmin(
            texto = "$p perfil${if (p > 1) "s" else ""}",
            selecionado = qtdPerfisCodigo == p,
            tag = "admin_gen_profiles_$p"
          ) { qtdPerfisCodigo = p }
        }
      }

      ToggleOpcaoAdmin(
        rotulo = if (incluiInfantilCodigo) "Inclui perfil Infantil (+1 perfil kids)" else "Sem perfil Infantil (somente adultos)",
        ativo = incluiInfantilCodigo,
        corAtivo = Cor.warn,
        tag = "admin_gen_kids_toggle"
      ) { incluiInfantilCodigo = !incluiInfantilCodigo }

      Text("Validade mensal (Padrão 0d = acompanha o vencimento ao ligar a cobrança)", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        val opcoesDias = if (qtdPerfisCodigo == 0) {
          listOf(30 to "+1 mês", 90 to "+3 meses", 365 to "+1 ano")
        } else {
          listOf(0 to "Padrão (0d)", 30 to "+1 mês", 90 to "+3 meses", 365 to "+1 ano")
        }
        opcoesDias.forEach { (d, rot) ->
          ChipOpcaoAdmin(
            texto = rot,
            selecionado = diasExtraCodigo == d,
            tag = "admin_gen_days_$d"
          ) { diasExtraCodigo = d }
        }
      }

      if (msgCodigosErro != null) {
        Text(msgCodigosErro!!, color = Cor.danger, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
      }
      if (msgCodigosOk != null) {
        Text(msgCodigosOk!!, color = Cor.mp4, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Botao(
          texto = if (gerandoCodigos) "Gerando..." else "Gerar $qtdGerar código(s)",
          jeito = Jeito.PRIMARIO,
          ligado = !gerandoCodigos,
          modifier = Modifier.testTag("admin_generate_codes_button")
        ) {
          if (gerandoCodigos) return@Botao
          gerandoCodigos = true
          msgCodigosErro = null
          msgCodigosOk = null
          escopo.launch {
            val res = LicencaAcesso.gerarCodigosAdmin(
              ctx = ctx,
              quantidade = qtdGerar,
              qtdPerfis = qtdPerfisCodigo,
              incluiInfantil = incluiInfantilCodigo,
              diasExtra = diasExtraCodigo
            )
            gerandoCodigos = false
            res.onSuccess { lote ->
              ultimoLoteGerado = lote
              msgCodigosOk = "${lote.size} código(s) criado(s) e prontos para envio!"
            }.onFailure {
              msgCodigosErro = it.message ?: "Erro ao gerar códigos."
            }
          }
        }

        if (ultimoLoteGerado.isNotEmpty()) {
          Botao(
            texto = "Copiar lote gerado",
            jeito = Jeito.COMUM,
            modifier = Modifier.testTag("admin_copy_generated_batch_button")
          ) {
            copiarTextoComAviso(
              ctx,
              "Códigos gerados",
              ExportacaoCodigos.formatarTextoListaCodigos(ultimoLoteGerado)
            )
          }

          Botao(
            texto = "Enviar XML (lote)",
            jeito = Jeito.COMUM,
            modifier = Modifier.testTag("admin_share_generated_batch_xml")
          ) {
            ExportacaoCodigos.compartilharArquivoCodigos(
              ctx = ctx,
              nomeArquivo = "movflix-lote-codigos.xml",
              mimeType = "text/xml",
              conteudo = ExportacaoCodigos.formatarXmlCodigos(ultimoLoteGerado, "lote_gerado")
            ).onFailure {
              Toast.makeText(ctx, "Não foi possível abrir o compartilhamento.", Toast.LENGTH_SHORT).show()
            }
          }

          Botao(
            texto = "Enviar Sheet (lote)",
            jeito = Jeito.COMUM,
            modifier = Modifier.testTag("admin_share_generated_batch_sheet")
          ) {
            ExportacaoCodigos.compartilharArquivoCodigos(
              ctx = ctx,
              nomeArquivo = "movflix-lote-codigos.csv",
              mimeType = "text/csv",
              conteudo = ExportacaoCodigos.formatarSheetCsvCodigos(ultimoLoteGerado)
            ).onFailure {
              Toast.makeText(ctx, "Não foi possível abrir o compartilhamento.", Toast.LENGTH_SHORT).show()
            }
          }
        }
      }
    }

    // 3. Lista e gerenciamento dos codigos criados
    Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = "Códigos gerados (${disponiveis.size} disponíveis / ${usados.size} usados)",
        color = Color.White,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f)
      )
      if (disponiveis.isNotEmpty()) {
        BotaoPequenoIcone(
          texto = "Copiar disponíveis",
          icone = Icons.Rounded.ContentCopy,
          corTexto = Cor.accent,
          tag = "admin_copy_all_available_codes"
        ) {
          val txt = disponiveis.joinToString("\n") { c ->
            val kids = if (c.incluiInfantil) " + Infantil" else ""
            val desc = if (c.qtdPerfis == 0) "Renov +${c.diasExtra}d$kids" else "${c.qtdPerfis}p$kids"
            "${c.codigo} — $desc"
          }
          copiarTextoComAviso(ctx, "Códigos disponíveis", txt)
        }
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      ChipOpcaoAdmin(
        texto = "Disponíveis (${disponiveis.size})",
        selecionado = filtroCodigos == "disponiveis",
        tag = "admin_codes_filter_available"
      ) { filtroCodigos = "disponiveis" }
      ChipOpcaoAdmin(
        texto = "Usados (${usados.size})",
        selecionado = filtroCodigos == "usados",
        tag = "admin_codes_filter_used"
      ) { filtroCodigos = "usados" }
      ChipOpcaoAdmin(
        texto = "Todos (${codigos.size})",
        selecionado = filtroCodigos == "todos",
        tag = "admin_codes_filter_all"
      ) { filtroCodigos = "todos" }
    }

    if (codigosVisiveis.isNotEmpty()) {
      Column(
        Modifier
          .fillMaxWidth()
          .border(1.dp, Cor.lineSoft, RoundedCornerShape(10.dp))
          .background(Cor.bg, RoundedCornerShape(10.dp))
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = "Exportar ou copiar todos os ${codigosVisiveis.size} códigos (${filtroCodigos}):",
          color = Cor.muted,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          BotaoPequenoIcone(
            texto = "Copiar tudo",
            icone = Icons.Rounded.ContentCopy,
            corTexto = Color.White,
            tag = "admin_copy_all_filtered_codes"
          ) {
            copiarTextoComAviso(
              ctx,
              "Lista de códigos",
              ExportacaoCodigos.formatarTextoListaCodigos(codigosVisiveis)
            )
          }
          BotaoPequenoIcone(
            texto = "Copiar XML",
            icone = Icons.Rounded.Description,
            corTexto = Cor.accent,
            tag = "admin_copy_codes_xml"
          ) {
            copiarTextoComAviso(
              ctx,
              "XML dos códigos",
              ExportacaoCodigos.formatarXmlCodigos(codigosVisiveis, filtroCodigos)
            )
          }
          BotaoPequenoIcone(
            texto = "Copiar Sheet",
            icone = Icons.Rounded.Description,
            corTexto = Cor.mp4,
            tag = "admin_copy_codes_sheet"
          ) {
            copiarTextoComAviso(
              ctx,
              "Planilha Sheet dos códigos",
              ExportacaoCodigos.formatarSheetCsvCodigos(codigosVisiveis)
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          BotaoPequenoIcone(
            texto = "Enviar .XML",
            icone = Icons.Rounded.Share,
            corTexto = Cor.accent,
            tag = "admin_share_codes_xml"
          ) {
            ExportacaoCodigos.compartilharArquivoCodigos(
              ctx = ctx,
              nomeArquivo = "movflix-codigos-$filtroCodigos.xml",
              mimeType = "text/xml",
              conteudo = ExportacaoCodigos.formatarXmlCodigos(codigosVisiveis, filtroCodigos)
            ).onFailure {
              Toast.makeText(ctx, "Não foi possível compartilhar o XML.", Toast.LENGTH_SHORT).show()
            }
          }
          BotaoPequenoIcone(
            texto = "Enviar Sheet (.csv)",
            icone = Icons.Rounded.Share,
            corTexto = Cor.mp4,
            tag = "admin_share_codes_sheet"
          ) {
            ExportacaoCodigos.compartilharArquivoCodigos(
              ctx = ctx,
              nomeArquivo = "movflix-codigos-$filtroCodigos.csv",
              mimeType = "text/csv",
              conteudo = ExportacaoCodigos.formatarSheetCsvCodigos(codigosVisiveis)
            ).onFailure {
              Toast.makeText(ctx, "Não foi possível compartilhar a planilha.", Toast.LENGTH_SHORT).show()
            }
          }
          BotaoPequenoIcone(
            texto = "Salvar .XML",
            icone = Icons.Rounded.Download,
            corTexto = Color(0xFFE2E8F0),
            tag = "admin_save_codes_xml"
          ) {
            conteudoPendenteSalvar = ExportacaoCodigos.formatarXmlCodigos(codigosVisiveis, filtroCodigos)
            runCatching {
              salvarXmlLauncher.launch("movflix-codigos-$filtroCodigos.xml")
            }.onFailure {
              Toast.makeText(ctx, "Use Copiar XML ou Enviar .XML neste aparelho.", Toast.LENGTH_SHORT).show()
            }
          }
          BotaoPequenoIcone(
            texto = "Salvar Sheet (.csv)",
            icone = Icons.Rounded.Download,
            corTexto = Color(0xFFE2E8F0),
            tag = "admin_save_codes_sheet"
          ) {
            conteudoPendenteSalvar = ExportacaoCodigos.formatarSheetCsvCodigos(codigosVisiveis)
            runCatching {
              salvarSheetLauncher.launch("movflix-codigos-$filtroCodigos.csv")
            }.onFailure {
              Toast.makeText(ctx, "Use Copiar Sheet ou Enviar Sheet neste aparelho.", Toast.LENGTH_SHORT).show()
            }
          }
        }
      }
    }

    if (codigosVisiveis.isEmpty()) {
      Text(
        text = "Nenhum código nesta lista ainda.",
        color = Cor.muted,
        fontSize = 13.sp,
        modifier = Modifier.padding(vertical = 8.dp)
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        codigosVisiveis.take(120).forEach { c ->
          Column(
            Modifier
              .fillMaxWidth()
              .border(
                1.dp,
                if (c.usado) Cor.lineSoft else Cor.mp4.copy(alpha = 0.4f),
                RoundedCornerShape(10.dp)
              )
              .background(Cor.bg, RoundedCornerShape(10.dp))
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Row(
              Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = c.codigo,
                color = if (c.usado) Cor.muted else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f)
              )
              Text(
                text = if (c.usado) "USADO" else "DISPONÍVEL",
                color = if (c.usado) Cor.muted else Cor.mp4,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                  .clip(raioPilula)
                  .background(if (c.usado) Color(0x1E64748B) else Color(0x2434D399))
                  .padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              EtiquetaInfoAdmin(
                if (c.qtdPerfis == 0) {
                  "Somente renovação"
                } else {
                  "${c.qtdPerfis} perfil${if (c.qtdPerfis > 1) "s" else ""} (${c.qtdPerfis} tela${if (c.qtdPerfis > 1) "s" else ""})"
                },
                Cor.accent
              )
              if (c.incluiInfantil) {
                EtiquetaInfoAdmin("+ Infantil", Cor.warn)
              }
              if (c.diasExtra > 0) {
                EtiquetaInfoAdmin("+${c.diasExtra} dias", Cor.mp4)
              }
              if (c.usado && c.usadoPorEmailMascarado.isNotBlank()) {
                EtiquetaInfoAdmin("Usado por: ${c.usadoPorEmailMascarado}", Color(0xFFE2E8F0))
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (!c.usado) {
                BotaoPequenoIcone(
                  texto = "Copiar",
                  icone = Icons.Rounded.ContentCopy,
                  corTexto = Cor.accent,
                  tag = "admin_copy_code_${c.codigo}"
                ) {
                  copiarTextoComAviso(ctx, "Código", c.codigo)
                }
              }
              Spacer(Modifier.weight(1f))
              BotaoPequenoIcone(
                texto = "Excluir",
                icone = Icons.Rounded.DeleteOutline,
                corTexto = Cor.danger,
                tag = "admin_delete_code_${c.codigo}"
              ) {
                escopo.launch { LicencaAcesso.excluirCodigoAdmin(ctx, c.codigo) }
              }
            }
          }
        }
      }
    }
  }
}
