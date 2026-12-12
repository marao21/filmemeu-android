package com.filmemeu.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filmemeu.app.R
import com.filmemeu.app.data.Atualizacao
import com.filmemeu.app.data.InfoAtualizacao
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dialogo exibido quando o Firestore aponta uma versao mais nova que a instalada neste aparelho.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ModalAtualizacaoDisponivel(
  info: InfoAtualizacao,
  versaoInstaladaCodigo: Long,
  versaoInstaladaNome: String,
  aoFechar: () -> Unit
) {
  val ctx = LocalContext.current
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val focoAtualizar = remember { FocusRequester() }
  val focoDepois = remember { FocusRequester() }
  var avisoNavegador by remember(info.urlApk) { mutableStateOf(false) }

  BackHandler(enabled = true) {
    if (!info.obrigatoria) aoFechar()
  }

  LaunchedEffect(info.versaoCodigo, ehTv) {
    delay(60)
    if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    runCatching { focoAtualizar.requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xD9020617))
      .pointerInput(info.obrigatoria) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(20.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .border(1.5.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
        .background(Cor.panel, RoundedCornerShape(14.dp))
        .verticalScroll(rememberScrollState())
        .padding(24.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Cor.accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = stringResource(R.string.update_badge),
            tint = Cor.accent,
            modifier = Modifier.size(24.dp)
          )
        }
        Column {
          Text(
            stringResource(R.string.update_badge),
            color = Cor.accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
          )
          Text(
            stringResource(R.string.update_title),
            color = Cor.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
          )
        }
      }

      Spacer(Modifier.height(16.dp))

      Row(
        Modifier
          .fillMaxWidth()
          .border(1.dp, Cor.lineSoft, raio8)
          .background(Cor.bg, raio8)
          .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Neste aparelho", color = Cor.muted, fontSize = 11.5.sp)
          Text(
            "v$versaoInstaladaNome ($versaoInstaladaCodigo)",
            color = Cor.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Text("→", color = Cor.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Column(horizontalAlignment = Alignment.End) {
          Text("Nova versão", color = Cor.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
          Text(
            "v${info.versaoNome} (${info.versaoCodigo})",
            color = Cor.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }

      if (info.notas.isNotBlank()) {
        Spacer(Modifier.height(14.dp))
        Text("Novidades", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
          info.notas,
          color = Color(0xFFE2E8F0),
          fontSize = 14.sp,
          lineHeight = 20.sp
        )
      }

      if (info.obrigatoria) {
        Spacer(Modifier.height(12.dp))
        Text(
          stringResource(R.string.update_required_note),
          color = Cor.warn,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      if (avisoNavegador) {
        Spacer(Modifier.height(12.dp))
        Column(
          Modifier
            .fillMaxWidth()
            .border(1.dp, Cor.warn.copy(alpha = 0.5f), raio8)
            .background(Color(0x33FBBF24), raio8)
            .padding(10.dp)
        ) {
          Text(
            stringResource(R.string.update_no_browser),
            color = Cor.warn,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          Spacer(Modifier.height(4.dp))
          Text(
            info.urlApk,
            color = Cor.text,
            fontSize = 12.sp
          )
        }
      }

      Spacer(Modifier.height(20.dp))

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Botao(
          texto = stringResource(R.string.update_now),
          jeito = Jeito.PRIMARIO,
          modifier = Modifier
            .testTag("update_now_button")
            .focusRequester(focoAtualizar)
            .focusProperties {
              if (!info.obrigatoria) right = focoDepois
            }
            .onPreviewKeyEvent { ev ->
              if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight && !info.obrigatoria) {
                runCatching { focoDepois.requestFocus() }
                true
              } else {
                false
              }
            }
        ) {
          val abriu = Atualizacao.abrirLinkAtualizacao(ctx, info.urlApk)
          if (!abriu) {
            runCatching {
              val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("MovFlix APK", info.urlApk))
            }
          }
          avisoNavegador = !abriu
        }

        if (!info.obrigatoria) {
          Botao(
            texto = stringResource(R.string.update_later),
            jeito = Jeito.COMUM,
            modifier = Modifier
              .testTag("update_later_button")
              .focusRequester(focoDepois)
              .focusProperties { left = focoAtualizar }
              .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                  runCatching { focoAtualizar.requestFocus() }
                  true
                } else {
                  false
                }
              }
          ) {
            aoFechar()
          }
        }
      }
    }
  }
}

/**
 * Painel exclusivo do administrador (`kellyzauso@gmail.com`) para publicar uma nova versao no Firestore.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ModalPublicarAtualizacao(
  atualizacaoPublicada: InfoAtualizacao?,
  aoFechar: () -> Unit
) {
  BackHandler(enabled = true) { aoFechar() }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xD9020617))
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
          }
        }
      }
      .padding(20.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 580.dp)
        .border(1.5.dp, Cor.lineSoft, RoundedCornerShape(14.dp))
        .background(Cor.panel, RoundedCornerShape(14.dp))
        .verticalScroll(rememberScrollState())
        .padding(22.dp)
    ) {
      ConteudoPublicarAtualizacao(
        atualizacaoPublicada = atualizacaoPublicada,
        mostrarBotaoFechar = true,
        aoFechar = aoFechar
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ConteudoPublicarAtualizacao(
  atualizacaoPublicada: InfoAtualizacao?,
  mostrarBotaoFechar: Boolean = false,
  focarCampoInicial: Boolean = true,
  aoFechar: () -> Unit = {}
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  val ehTv = rememberEhTv()
  val inputMode = LocalInputModeManager.current
  val (versaoLocalCodigo, versaoLocalNome) = remember(ctx) { Atualizacao.versaoInstalada(ctx) }

  var versaoPublicadaAtual by remember(atualizacaoPublicada) { mutableStateOf(atualizacaoPublicada) }
  var versaoGitHubRepo by remember { mutableStateOf<InfoAtualizacao?>(null) }
  var carregandoGitHub by remember { mutableStateOf(true) }
  var mostrarManual by remember { mutableStateOf(false) }

  val codigoInicial = remember(versaoPublicadaAtual, versaoLocalCodigo) {
    val publicado = versaoPublicadaAtual?.versaoCodigo ?: 0L
    if (publicado > versaoLocalCodigo) publicado.toString() else (versaoLocalCodigo + 1L).toString()
  }
  val nomeInicial = remember(versaoPublicadaAtual, versaoLocalNome, versaoLocalCodigo) {
    val publicado = versaoPublicadaAtual?.versaoCodigo ?: 0L
    if (publicado > versaoLocalCodigo) {
      versaoPublicadaAtual?.versaoNome ?: versaoLocalNome
    } else {
      versaoLocalNome
    }
  }

  var codigoTexto by remember(codigoInicial) { mutableStateOf(codigoInicial) }
  var nomeTexto by remember(nomeInicial) { mutableStateOf(nomeInicial) }
  var urlTexto by remember(versaoPublicadaAtual) {
    mutableStateOf(
      versaoPublicadaAtual?.urlApk?.takeIf { it.isNotBlank() }?.let { Atualizacao.normalizarUrlApk(it) }
        ?: Atualizacao.URL_APK_PADRAO
    )
  }
  var notasTexto by remember(versaoPublicadaAtual) { mutableStateOf(versaoPublicadaAtual?.notas ?: "") }
  var obrigatoria by remember(versaoPublicadaAtual) { mutableStateOf(versaoPublicadaAtual?.obrigatoria ?: false) }

  var salvando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var sucesso by remember { mutableStateOf<String?>(null) }

  val focoSincronizar = remember { FocusRequester() }
  val focoToggleManual = remember { FocusRequester() }
  val focoCodigo = remember { FocusRequester() }
  val focoNome = remember { FocusRequester() }
  val focoUrl = remember { FocusRequester() }
  val focoNotas = remember { FocusRequester() }
  val focoObrigatoria = remember { FocusRequester() }
  val focoPublicar = remember { FocusRequester() }
  val focoFechar = remember { FocusRequester() }

  LaunchedEffect(focarCampoInicial) {
    val remoto = Atualizacao.buscar(ctx)
    if (remoto != null) {
      versaoPublicadaAtual = remoto
    }
    val gh = runCatching {
      Atualizacao.consultarGitHubCompleto(
        versaoLocalCodigo = versaoLocalCodigo,
        instaladoEmMs = 0L
      ).versaoRealRepo
    }.getOrNull()
    versaoGitHubRepo = gh
    carregandoGitHub = false
    if (focarCampoInicial) {
      delay(60)
      if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      runCatching {
        if (gh != null) focoSincronizar.requestFocus() else focoToggleManual.requestFocus()
      }
    }
  }

  fun salvar() {
    if (salvando) return
    erro = null
    sucesso = null
    val codigo = codigoTexto.trim().toLongOrNull()
    if (codigo == null || codigo < 1L) {
      erro = "Informe um número válido no código da versão."
      return
    }
    salvando = true
    escopo.launch {
      val res = Atualizacao.publicar(
        ctx = ctx,
        versaoCodigo = codigo,
        versaoNome = nomeTexto,
        urlApk = urlTexto,
        notas = notasTexto,
        obrigatoria = obrigatoria
      )
      salvando = false
      res.onSuccess { publicada ->
        versaoPublicadaAtual = publicada
        sucesso = "Publicado no Firestore! Aparelhos abaixo do código ${publicada.versaoCodigo} verão o aviso."
      }.onFailure { falha ->
        erro = falha.message ?: "Não foi possível publicar a atualização."
      }
    }
  }

  fun sincronizarComGitHub() {
    val gh = versaoGitHubRepo
    if (gh == null) {
      erro = "Não foi possível ler a versão do GitHub agora. Tente novamente em instantes."
      return
    }
    if (salvando) return
    erro = null
    sucesso = null
    salvando = true
    escopo.launch {
      val res = Atualizacao.publicar(
        ctx = ctx,
        versaoCodigo = gh.versaoCodigo,
        versaoNome = gh.versaoNome,
        urlApk = Atualizacao.URL_APK_PADRAO,
        notas = gh.notas,
        obrigatoria = false
      )
      salvando = false
      res.onSuccess { publicada ->
        versaoPublicadaAtual = publicada
        codigoTexto = publicada.versaoCodigo.toString()
        nomeTexto = publicada.versaoNome
        urlTexto = publicada.urlApk
        notasTexto = publicada.notas
        obrigatoria = false
        sucesso = "Sincronizado com o GitHub! Firestore agora aponta para v${publicada.versaoNome} (código ${publicada.versaoCodigo})."
      }.onFailure { falha ->
        erro = falha.message ?: "Não foi possível sincronizar com o GitHub."
      }
    }
  }

  val firestoreMaiorQueGitHub = versaoPublicadaAtual != null &&
    versaoGitHubRepo != null &&
    versaoPublicadaAtual!!.versaoCodigo > versaoGitHubRepo!!.versaoCodigo

  Column(Modifier.fillMaxWidth()) {
    Text(
      stringResource(R.string.admin_update_title),
      color = Cor.text,
      fontSize = 18.sp,
      fontWeight = FontWeight.Black
    )
    Spacer(Modifier.height(10.dp))

    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, Cor.lineSoft, raio8)
        .background(Cor.bg, raio8)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        "Neste aparelho: v$versaoLocalNome (código $versaoLocalCodigo)",
        color = Cor.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        when {
          carregandoGitHub -> "No GitHub (apk-latest): consultando..."
          versaoGitHubRepo != null ->
            "No GitHub (apk-latest): v${versaoGitHubRepo!!.versaoNome} (código ${versaoGitHubRepo!!.versaoCodigo})"
          else -> "No GitHub (apk-latest): não encontrado no momento"
        },
        color = Color(0xFF93C5FD),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        if (versaoPublicadaAtual != null) {
          val alerta = if (firestoreMaiorQueGitHub) " (maior que o APK no GitHub)" else ""
          "No Firestore: v${versaoPublicadaAtual!!.versaoNome} (código ${versaoPublicadaAtual!!.versaoCodigo})$alerta"
        } else {
          "No Firestore: nenhuma versão salva"
        },
        color = if (firestoreMaiorQueGitHub) Cor.warn else Cor.muted,
        fontSize = 12.5.sp,
        fontWeight = if (firestoreMaiorQueGitHub) FontWeight.SemiBold else FontWeight.Normal
      )
    }

    Spacer(Modifier.height(10.dp))

    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, Cor.accent.copy(alpha = 0.35f), raio8)
        .background(Color(0x1A38BDF8), raio8)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        "Atualização 100% automática via GitHub",
        color = Color(0xFFBAE6FD),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        "Quando você subir um novo código no repositório Git, o GitHub gera o APK em apk-latest e todos os aparelhos detectam a atualização sozinhos — sem precisar preencher este formulário.",
        color = Color(0xFF93C5FD),
        fontSize = 12.sp,
        lineHeight = 17.sp
      )
    }

    if (firestoreMaiorQueGitHub) {
      Spacer(Modifier.height(10.dp))
      Text(
        "O Firestore está marcando código ${versaoPublicadaAtual!!.versaoCodigo}, mas o APK do GitHub está em ${versaoGitHubRepo!!.versaoCodigo}. Toque abaixo para corrigir agora.",
        color = Cor.warn,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
      )
    }

    Spacer(Modifier.height(12.dp))

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Botao(
        texto = if (salvando) "Sincronizando..." else "Sincronizar Firestore com GitHub",
        jeito = Jeito.PRIMARIO,
        ligado = !salvando && versaoGitHubRepo != null,
        modifier = Modifier
          .testTag("admin_sync_github_button")
          .focusRequester(focoSincronizar)
          .focusProperties {
            down = focoToggleManual
            if (mostrarBotaoFechar) right = focoFechar
          }
      ) {
        sincronizarComGitHub()
      }

      if (mostrarBotaoFechar && !mostrarManual) {
        Botao(
          texto = stringResource(R.string.admin_update_close),
          jeito = Jeito.FANTASMA,
          ligado = !salvando,
          modifier = Modifier
            .testTag("admin_close_update_button")
            .focusRequester(focoFechar)
            .focusProperties { left = focoSincronizar }
        ) {
          aoFechar()
        }
      }

      if (salvando && !mostrarManual) {
        Spacer(Modifier.width(4.dp))
        Rodinha(
          modifier = Modifier.align(Alignment.CenterVertically),
          tamanho = 22
        )
      }
    }

    if (erro != null && !mostrarManual) {
      Spacer(Modifier.height(10.dp))
      Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    if (sucesso != null && !mostrarManual) {
      Spacer(Modifier.height(10.dp))
      Text(sucesso!!, color = Cor.mp4, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    Spacer(Modifier.height(14.dp))

    val fonteManual = remember { MutableInteractionSource() }
    val focadoManual by fonteManual.collectIsFocusedAsState()
    val hoveredManual by fonteManual.collectIsHoveredAsState()
    val destaqueManual = focadoManual || hoveredManual

    Row(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("admin_toggle_manual_update")
        .focusRequester(focoToggleManual)
        .focusProperties {
          up = focoSincronizar
          if (mostrarManual) down = focoCodigo
        }
        .clip(raio8)
        .background(Cor.bg, raio8)
        .border(
          width = if (destaqueManual) 2.dp else 1.dp,
          color = if (destaqueManual) Color.White else Cor.lineSoft,
          shape = raio8
        )
        .hoverable(interactionSource = fonteManual)
        .focusable(interactionSource = fonteManual)
        .clickable(interactionSource = fonteManual, indication = null) {
          mostrarManual = !mostrarManual
        }
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        "Ajuste manual (opcional)",
        color = Cor.muted,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
      )
      Icon(
        imageVector = if (mostrarManual) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = null,
        tint = Cor.muted,
        modifier = Modifier.size(20.dp)
      )
    }

    AnimatedVisibility(visible = mostrarManual) {
      Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(12.dp))

        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Campo(
            rotulo = "Código da versão",
            valor = codigoTexto,
            aoMudar = { if (it.length <= 7 && it.all { ch -> ch.isDigit() }) codigoTexto = it },
            modifier = Modifier
              .weight(1f)
              .testTag("admin_version_code_input")
              .focusRequester(focoCodigo)
              .focusProperties {
                up = focoToggleManual
                right = focoNome
                down = focoUrl
              },
            dica = "${versaoLocalCodigo + 1}",
            numero = true,
            compacto = true,
            acaoDoTeclado = ImeAction.Next
          )
          Campo(
            rotulo = "Nome da versão",
            valor = nomeTexto,
            aoMudar = { if (it.length <= 30) nomeTexto = it },
            modifier = Modifier
              .weight(1f)
              .testTag("admin_version_name_input")
              .focusRequester(focoNome)
              .focusProperties {
                up = focoToggleManual
                left = focoCodigo
                down = focoUrl
              },
            dica = versaoLocalNome,
            compacto = true,
            acaoDoTeclado = ImeAction.Next
          )
        }

        val codigoDigitado = codigoTexto.trim().toLongOrNull() ?: 0L
        if (codigoDigitado in 1L..versaoLocalCodigo) {
          Spacer(Modifier.height(10.dp))
          Column(
            Modifier
              .fillMaxWidth()
              .border(1.dp, Cor.warn.copy(alpha = 0.55f), raio8)
              .background(Color(0x26FBBF24), raio8)
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              "Atenção: este aparelho já está no código $versaoLocalCodigo (v$versaoLocalNome). Com o código $codigoDigitado, aparelhos em $codigoDigitado ou acima não serão notificados.",
              color = Cor.warn,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold
            )
            BotaoTexto("Usar próximo código (${versaoLocalCodigo + 1L})", tamanho = 13) {
              codigoTexto = (versaoLocalCodigo + 1L).toString()
            }
          }
        }

        Spacer(Modifier.height(10.dp))

        Campo(
          rotulo = "Link do APK / Download",
          valor = urlTexto,
          aoMudar = { if (it.length <= 500) urlTexto = it },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_apk_url_input")
            .focusRequester(focoUrl)
            .focusProperties {
              up = focoCodigo
              down = focoNotas
            },
          dica = Atualizacao.URL_APK_PADRAO,
          compacto = true,
          acaoDoTeclado = ImeAction.Next
        )
        if (Atualizacao.normalizarUrlApk(urlTexto) != Atualizacao.URL_APK_PADRAO) {
          Spacer(Modifier.height(4.dp))
          BotaoTexto("Usar link oficial (.apk)", tamanho = 13) {
            urlTexto = Atualizacao.URL_APK_PADRAO
          }
        }

        Spacer(Modifier.height(10.dp))

        Campo(
          rotulo = "Novidades (opcional)",
          valor = notasTexto,
          aoMudar = { if (it.length <= 500) notasTexto = it },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_notes_input")
            .focusRequester(focoNotas)
            .focusProperties {
              up = focoUrl
              down = focoObrigatoria
            },
          dica = "Correções de legenda e melhorias no player",
          compacto = true,
          acaoDoTeclado = ImeAction.Done,
          aoEnviar = { salvar() }
        )

        Spacer(Modifier.height(12.dp))

        val fonteToggle = remember { MutableInteractionSource() }
        val focadoToggle by fonteToggle.collectIsFocusedAsState()
        val hoveredToggle by fonteToggle.collectIsHoveredAsState()
        val destaqueToggle = focadoToggle || hoveredToggle

        Row(
          Modifier
            .testTag("admin_mandatory_toggle")
            .focusRequester(focoObrigatoria)
            .focusProperties {
              up = focoNotas
              down = focoPublicar
            }
            .clip(raio8)
            .background(if (obrigatoria) Color(0x3338BDF8) else Cor.bg, raio8)
            .border(
              width = if (destaqueToggle) 2.dp else 1.dp,
              color = if (destaqueToggle) Color.White else if (obrigatoria) Cor.accent else Cor.lineSoft,
              shape = raio8
            )
            .hoverable(interactionSource = fonteToggle)
            .focusable(interactionSource = fonteToggle)
            .clickable(interactionSource = fonteToggle, indication = null) { obrigatoria = !obrigatoria }
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (obrigatoria) Cor.accent else Cor.muted,
            modifier = Modifier.size(18.dp)
          )
          Text(
            if (obrigatoria) "${stringResource(R.string.admin_update_mandatory)}: Sim" else "${stringResource(R.string.admin_update_mandatory)}: Não",
            color = Cor.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }

        if (erro != null) {
          Spacer(Modifier.height(10.dp))
          Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        if (sucesso != null) {
          Spacer(Modifier.height(10.dp))
          Text(sucesso!!, color = Cor.mp4, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(16.dp))

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Botao(
            texto = if (salvando) "Publicando..." else stringResource(R.string.admin_update_publish),
            jeito = Jeito.PRIMARIO,
            ligado = !salvando,
            modifier = Modifier
              .testTag("admin_publish_update_button")
              .focusRequester(focoPublicar)
              .focusProperties {
                up = focoObrigatoria
                if (mostrarBotaoFechar) right = focoFechar
              }
              .onPreviewKeyEvent { ev ->
                if (mostrarBotaoFechar && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                  runCatching { focoFechar.requestFocus() }
                  true
                } else {
                  false
                }
              }
          ) {
            salvar()
          }

          if (mostrarBotaoFechar) {
            Botao(
              texto = stringResource(R.string.admin_update_close),
              jeito = Jeito.FANTASMA,
              ligado = !salvando,
              modifier = Modifier
                .testTag("admin_close_update_button")
                .focusRequester(focoFechar)
                .focusProperties {
                  up = focoObrigatoria
                  left = focoPublicar
                }
                .onPreviewKeyEvent { ev ->
                  if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                    runCatching { focoPublicar.requestFocus() }
                    true
                  } else {
                    false
                  }
                }
            ) {
              aoFechar()
            }
          }

          if (salvando) {
            Spacer(Modifier.width(4.dp))
            Rodinha(
              modifier = Modifier.align(Alignment.CenterVertically),
              tamanho = 22
            )
          }
        }
      }
    }
  }
}
