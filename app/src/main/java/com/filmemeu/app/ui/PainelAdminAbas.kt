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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.minimumInteractiveComponentSize
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.ResumoPainelAdmin
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.data.UsuarioPainel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AbaAdminUsuarios(
  usuarios: List<UsuarioPainel>,
  resumo: ResumoPainelAdmin,
  sistemaConfig: SistemaConfig,
  agoraMs: Long,
  compacto: Boolean,
  aoGerenciarUsuario: (UsuarioPainel) -> Unit = {}
) {
  var filtro by remember { mutableStateOf("todos") }
  var busca by remember { mutableStateOf("") }

  val filtrados = remember(usuarios, filtro, busca, agoraMs) {
    val q = busca.trim().lowercase()
    usuarios.filter { u ->
      val on = u.estaOnlineAgora(agoraMs)
      val passaFiltro = when (filtro) {
        "online" -> on
        "tv" -> u.dispositivo.equals("TV Box", ignoreCase = true)
        "celular" -> !u.dispositivo.equals("TV Box", ignoreCase = true) && u.dispositivo.isNotBlank()
        else -> true
      }
      val passaBusca = q.isEmpty() ||
        u.displayName.lowercase().contains(q) ||
        u.email.lowercase().contains(q) ||
        u.modelo.lowercase().contains(q) ||
        u.versaoApp.lowercase().contains(q)
      passaFiltro && passaBusca
    }
  }

  Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Cards de metricas em tempo real
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      maxItemsInEachRow = if (compacto) 2 else 4
    ) {
      CardMetricaAdmin(
        titulo = "Online agora",
        valor = "${resumo.totalOnline}",
        subtitulo = "nos últimos 3 min",
        cor = Cor.mp4,
        icone = Icons.Rounded.People,
        tag = "admin_kpi_online",
        modifier = Modifier.weight(1f)
      )
      CardMetricaAdmin(
        titulo = "Total de pessoas",
        valor = "${resumo.totalUsuarios}",
        subtitulo = "contas cadastradas",
        cor = Cor.accent,
        icone = Icons.Rounded.People,
        tag = "admin_kpi_total",
        modifier = Modifier.weight(1f)
      )
      CardMetricaAdmin(
        titulo = "TV Box",
        valor = "${resumo.totalTvBox}",
        subtitulo = "${resumo.onlineTvBox} online agora",
        cor = Color(0xFFA78BFA),
        icone = Icons.Rounded.Tv,
        tag = "admin_kpi_tv",
        modifier = Modifier.weight(1f)
      )
      CardMetricaAdmin(
        titulo = "Celular",
        valor = "${resumo.totalCelular}",
        subtitulo = "${resumo.onlineCelular} online agora",
        cor = Cor.warn,
        icone = Icons.Rounded.PhoneAndroid,
        tag = "admin_kpi_phone",
        modifier = Modifier.weight(1f)
      )
    }

    if (resumo.versoesResumo.isNotEmpty()) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          "Versões em uso:",
          color = Cor.muted,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.align(Alignment.CenterVertically)
        )
        resumo.versoesResumo.take(6).forEach { (versao, qtd) ->
          Text(
            text = "$versao: $qtd",
            color = Color(0xFFBAE6FD),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
              .clip(raioPilula)
              .background(Color(0x1F38BDF8))
              .padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }
    }

    // Busca + filtros
    Campo(
      rotulo = null,
      valor = busca,
      aoMudar = { busca = it },
      dica = "Buscar por nome, e-mail, aparelho ou versão...",
      compacto = true,
      acaoDoTeclado = ImeAction.Search,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("admin_users_search_input")
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      val opcoesFiltro = listOf(
        "todos" to "Todos (${usuarios.size})",
        "online" to "Online (${resumo.totalOnline})",
        "tv" to "TV Box (${resumo.totalTvBox})",
        "celular" to "Celular (${resumo.totalCelular})"
      )
      opcoesFiltro.forEach { (chave, rotulo) ->
        ChipOpcaoAdmin(
          texto = rotulo,
          selecionado = filtro == chave,
          tag = "admin_users_filter_$chave"
        ) { filtro = chave }
      }
    }

    if (filtrados.isEmpty()) {
      Box(
        Modifier
          .fillMaxWidth()
          .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
          .background(Cor.bg, RoundedCornerShape(12.dp))
          .padding(20.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          "Nenhum usuário encontrado para esse filtro.",
          color = Cor.muted,
          fontSize = 13.5.sp
        )
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        filtrados.forEach { u ->
          CardUsuarioAdmin(
            usuario = u,
            sistemaConfig = sistemaConfig,
            agoraMs = agoraMs,
            aoGerenciar = { aoGerenciarUsuario(u) }
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AbaAdminAnuncios(
  anuncios: List<AnuncioSistema>,
  compacto: Boolean
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  var editandoId by remember { mutableStateOf<String?>(null) }
  var mostrandoForm by remember { mutableStateOf(false) }

  var titulo by remember { mutableStateOf("") }
  var mensagem by remember { mutableStateOf("") }
  var tipo by remember { mutableStateOf(AnuncioSistema.TIPO_BANNER) }
  var destino by remember { mutableStateOf(AnuncioSistema.DESTINO_TODOS) }
  var ativo by remember { mutableStateOf(true) }
  var imagemUrl by remember { mutableStateOf("") }
  var videoUrl by remember { mutableStateOf("") }
  var intervaloSegundosTexto by remember { mutableStateOf("900") }
  var intervaloAleatorio by remember { mutableStateOf(true) }
  var pularAposSegundosTexto by remember { mutableStateOf("5") }
  var botaoTexto by remember { mutableStateOf("") }
  var linkUrl by remember { mutableStateOf("") }

  var salvando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var sucesso by remember { mutableStateOf<String?>(null) }

  fun limparForm() {
    editandoId = null
    titulo = ""
    mensagem = ""
    tipo = AnuncioSistema.TIPO_BANNER
    destino = AnuncioSistema.DESTINO_TODOS
    ativo = true
    imagemUrl = ""
    videoUrl = ""
    intervaloSegundosTexto = "900"
    intervaloAleatorio = true
    pularAposSegundosTexto = "5"
    botaoTexto = ""
    linkUrl = ""
    erro = null
  }

  fun abrirEdicao(ad: AnuncioSistema) {
    editandoId = ad.id
    titulo = ad.titulo
    mensagem = ad.mensagem
    tipo = ad.tipo
    destino = ad.destino
    ativo = ad.ativo
    imagemUrl = ad.imagemUrl
    videoUrl = ad.videoUrl
    intervaloSegundosTexto = ad.intervaloSegundos.toString()
    intervaloAleatorio = ad.intervaloAleatorio
    pularAposSegundosTexto = ad.pularAposSegundos.toString()
    botaoTexto = ad.botaoTexto
    linkUrl = ad.linkUrl
    erro = null
    sucesso = null
    mostrandoForm = true
  }

  fun persistirLista(novaLista: List<AnuncioSistema>, msgSucesso: String) {
    if (salvando) return
    salvando = true
    erro = null
    sucesso = null
    escopo.launch {
      val res = PainelAdmin.salvarAnunciosAdmin(ctx, novaLista)
      salvando = false
      res.onSuccess {
        sucesso = msgSucesso
        mostrandoForm = false
        limparForm()
      }.onFailure {
        erro = it.message ?: "Não foi possível salvar os anúncios."
      }
    }
  }

  fun salvarFormulario() {
    val intervaloSec = intervaloSegundosTexto.trim().toLongOrNull() ?: 0L
    val pularSec = pularAposSegundosTexto.trim().toLongOrNull() ?: 5L
    val novoBruto = AnuncioSistema(
      id = editandoId.orEmpty(),
      ativo = ativo,
      tipo = tipo,
      titulo = titulo,
      mensagem = mensagem,
      imagemUrl = imagemUrl,
      videoUrl = videoUrl,
      botaoTexto = botaoTexto,
      linkUrl = linkUrl,
      destino = destino,
      intervaloSegundos = intervaloSec,
      intervaloAleatorio = intervaloAleatorio,
      pularAposSegundos = pularSec,
      criadoEmMs = anuncios.firstOrNull { it.id == editandoId }?.criadoEmMs ?: System.currentTimeMillis()
    )
    val validado = PainelAdmin.validarESanitizarAnuncio(novoBruto)
    if (validado.isFailure) {
      erro = validado.exceptionOrNull()?.message
      return
    }
    val limpo = validado.getOrThrow()
    val atualizada = if (editandoId == null) {
      if (anuncios.size >= PainelAdmin.MAX_ANUNCIOS) {
        erro = "Limite máximo de ${PainelAdmin.MAX_ANUNCIOS} anúncios atingido. Exclua algum antigo primeiro."
        return
      }
      listOf(limpo) + anuncios
    } else {
      anuncios.map { if (it.id == limpo.id) limpo else it }
    }
    persistirLista(atualizada, "Anúncio salvo e publicado para os usuários!")
  }

  Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(Modifier.weight(1f)) {
        Text(
          "Anúncios e avisos no app",
          color = Cor.text,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          "${anuncios.count { it.ativo }} ativos de ${anuncios.size} cadastrados (máx. ${PainelAdmin.MAX_ANUNCIOS})",
          color = Cor.muted,
          fontSize = 12.sp
        )
      }
      if (!mostrandoForm) {
        Botao(
          texto = "+ Novo anúncio",
          jeito = Jeito.PRIMARIO,
          pequeno = true,
          ligado = !salvando,
          modifier = Modifier.testTag("admin_new_ad_button")
        ) {
          limparForm()
          sucesso = null
          mostrandoForm = true
        }
      }
    }

    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, Cor.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
        .background(Color(0x1238BDF8), RoundedCornerShape(10.dp))
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Text(
        "Como funcionam os anúncios (até ${PainelAdmin.MAX_ANUNCIOS})",
        color = Color(0xFFBAE6FD),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
      Text(
        "• Suporta imagem (JPG/PNG), vídeo por link (MP4/M3U8) e botão com link externo.\n" +
          "• Banner no Catálogo: aparece no topo das abas Início, Filmes, Séries e Doramas.\n" +
          "• Pop-up na Entrada: janela sobreposta ao abrir o app (reproduz vídeo se tiver URL).\n" +
          "• Faixa na TV ao Vivo: barra fixa acima da grade de canais.\n" +
          "• Intervalo no Vídeo (YouTube): cadastre quantos anúncios quiser (vídeo ou imagem). Não usa tempo fixo: o player escolhe de ${PainelAdmin.MIN_ANUNCIOS_POR_FILME} a ${PainelAdmin.MAX_ANUNCIOS_POR_FILME} anúncios por filme em momentos aleatórios conforme a duração e nunca repete até todos passarem.\n" +
          "• Pause na TV (Netflix): aparece só na TV Box quando o usuário pausa um filme/série, mostrando o pôster do título + botão Play ao lado do seu anúncio.",
        color = Color(0xFFCBD5E1),
        fontSize = 11.5.sp,
        lineHeight = 16.sp
      )
    }

    if (erro != null) {
      Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    if (sucesso != null) {
      Text(sucesso!!, color = Cor.mp4, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    if (mostrandoForm) {
      Column(
        Modifier
          .fillMaxWidth()
          .border(1.dp, Cor.accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
          .background(Cor.bg, RoundedCornerShape(12.dp))
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          if (editandoId == null) "Criar novo anúncio" else "Editar anúncio",
          color = Cor.accent,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.Bold
        )

        Text("Formato de exibição", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ChipOpcaoAdmin("Banner no Catálogo", tipo == AnuncioSistema.TIPO_BANNER, "admin_ad_type_banner") {
            tipo = AnuncioSistema.TIPO_BANNER
          }
          ChipOpcaoAdmin("Pop-up na Entrada", tipo == AnuncioSistema.TIPO_POPUP, "admin_ad_type_popup") {
            tipo = AnuncioSistema.TIPO_POPUP
          }
          ChipOpcaoAdmin("Faixa na TV ao Vivo", tipo == AnuncioSistema.TIPO_TV_RODAPE, "admin_ad_type_tv") {
            tipo = AnuncioSistema.TIPO_TV_RODAPE
          }
          ChipOpcaoAdmin("Intervalo no Vídeo (YouTube)", tipo == AnuncioSistema.TIPO_PLAYER_VIDEO, "admin_ad_type_player_video") {
            tipo = AnuncioSistema.TIPO_PLAYER_VIDEO
            if (editandoId == null) {
              intervaloAleatorio = true
              intervaloSegundosTexto = "900"
            }
          }
          ChipOpcaoAdmin("Pause na TV (Netflix)", tipo == AnuncioSistema.TIPO_TV_PAUSA, "admin_ad_type_tv_pause") {
            tipo = AnuncioSistema.TIPO_TV_PAUSA
            destino = AnuncioSistema.DESTINO_TV
          }
        }

        Text("Público / Aparelhos", color = Cor.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (tipo == AnuncioSistema.TIPO_TV_PAUSA) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipOpcaoAdmin("Só TV Box (automático)", true, "admin_ad_target_tv") {
              destino = AnuncioSistema.DESTINO_TV
            }
          }
          Text(
            "O anúncio de Pause estilo Netflix aparece exclusivamente na TV Box ao pausar filmes ou séries.",
            color = Cor.muted,
            fontSize = 11.5.sp
          )
        } else {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipOpcaoAdmin("Todos", destino == AnuncioSistema.DESTINO_TODOS, "admin_ad_target_all") {
              destino = AnuncioSistema.DESTINO_TODOS
            }
            ChipOpcaoAdmin("Só Celular", destino == AnuncioSistema.DESTINO_CELULAR, "admin_ad_target_phone") {
              destino = AnuncioSistema.DESTINO_CELULAR
            }
            ChipOpcaoAdmin("Só TV Box", destino == AnuncioSistema.DESTINO_TV, "admin_ad_target_tv") {
              destino = AnuncioSistema.DESTINO_TV
            }
          }
        }

        Campo(
          rotulo = "Título (obrigatório)",
          valor = titulo,
          aoMudar = { if (it.length <= 80) titulo = it },
          dica = "Ex: Patrocinador / Novidade no app!",
          compacto = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_ad_title_input")
        )
        Campo(
          rotulo = "Mensagem (obrigatório)",
          valor = mensagem,
          aoMudar = { if (it.length <= 400) mensagem = it },
          dica = "Ex: Conheça os lançamentos e ofertas exclusivas.",
          compacto = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_ad_message_input")
        )
        Campo(
          rotulo = "URL do vídeo MP4 / M3U8 (opcional — Pop-up, Vídeo e Pause TV)",
          valor = videoUrl,
          aoMudar = { if (it.length <= 500) videoUrl = it },
          dica = "https://.../anuncio.mp4",
          compacto = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_ad_video_input")
        )
        Campo(
          rotulo = "URL da imagem / banner (opcional)",
          valor = imagemUrl,
          aoMudar = { if (it.length <= 500) imagemUrl = it },
          dica = "https://...",
          compacto = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_ad_image_input")
        )

        if (tipo == AnuncioSistema.TIPO_PLAYER_VIDEO) {
          Column(
            Modifier
              .fillMaxWidth()
              .border(1.dp, Cor.lineSoft, RoundedCornerShape(10.dp))
              .background(Cor.panel, RoundedCornerShape(10.dp))
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              "Regras no Player (tempo aleatório • ${PainelAdmin.MIN_ANUNCIOS_POR_FILME} a ${PainelAdmin.MAX_ANUNCIOS_POR_FILME} por filme)",
              color = Cor.accent,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              "Não usa tempo fixo (5, 10, 15 ou 20 min). Conforme a duração do filme, o sistema sorteia de ${PainelAdmin.MIN_ANUNCIOS_POR_FILME} a ${PainelAdmin.MAX_ANUNCIOS_POR_FILME} anúncios (vídeo ou imagem) em horários aleatórios e nunca repete até todos os cadastrados passarem.",
              color = Cor.muted,
              fontSize = 11.5.sp,
              lineHeight = 16.sp
            )
            Campo(
              rotulo = "Pular após seg (0 = sem pular)",
              valor = pularAposSegundosTexto,
              aoMudar = { s -> pularAposSegundosTexto = s.filter { it.isDigit() }.take(3) },
              dica = "5",
              compacto = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_ad_skip_input")
            )
          }
        }

        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Campo(
            rotulo = "Texto do botão (opcional)",
            valor = botaoTexto,
            aoMudar = { if (it.length <= 40) botaoTexto = it },
            dica = "Ex: Saiba mais",
            compacto = true,
            modifier = Modifier.weight(1f).testTag("admin_ad_button_input")
          )
          Campo(
            rotulo = "Link ao tocar (opcional)",
            valor = linkUrl,
            aoMudar = { if (it.length <= 500) linkUrl = it },
            dica = "https://...",
            compacto = true,
            modifier = Modifier.weight(1.4f).testTag("admin_ad_link_input")
          )
        }

        ToggleOpcaoAdmin(
          rotulo = if (ativo) "Status: Visível para os usuários" else "Status: Pausado (oculto)",
          ativo = ativo,
          tag = "admin_ad_active_toggle"
        ) { ativo = !ativo }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Botao(
            texto = if (salvando) "Salvando..." else "Salvar anúncio",
            jeito = Jeito.PRIMARIO,
            pequeno = true,
            ligado = !salvando,
            modifier = Modifier.testTag("admin_save_ad_button")
          ) {
            salvarFormulario()
          }
          Botao(
            texto = "Cancelar",
            jeito = Jeito.FANTASMA,
            pequeno = true,
            ligado = !salvando,
            modifier = Modifier.testTag("admin_cancel_ad_button")
          ) {
            mostrandoForm = false
            limparForm()
          }
        }
      }
    }

    if (anuncios.isEmpty() && !mostrandoForm) {
      Box(
        Modifier
          .fillMaxWidth()
          .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
          .background(Cor.bg, RoundedCornerShape(12.dp))
          .padding(20.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Rounded.Campaign, contentDescription = null, tint = Cor.muted, modifier = Modifier.size(28.dp))
          Text("Nenhum anúncio ativo no momento.", color = Cor.muted, fontSize = 13.5.sp)
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        anuncios.forEach { ad ->
          CardAnuncioAdmin(
            ad = ad,
            compacto = compacto,
            habilitado = !salvando,
            aoAlternarAtivo = {
              val atualizada = anuncios.map { if (it.id == ad.id) it.copy(ativo = !it.ativo) else it }
              persistirLista(atualizada, if (!ad.ativo) "Anúncio ativado!" else "Anúncio pausado.")
            },
            aoEditar = { abrirEdicao(ad) },
            aoExcluir = {
              val atualizada = anuncios.filterNot { it.id == ad.id }
              persistirLista(atualizada, "Anúncio removido.")
            }
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AbaAdminSistema(
  sistemaConfig: SistemaConfig
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()

  var manutencaoAtiva by remember(sistemaConfig) { mutableStateOf(sistemaConfig.manutencaoAtiva) }
  var manutencaoMensagem by remember(sistemaConfig) { mutableStateOf(sistemaConfig.manutencaoMensagem) }
  var tvAoVivoAtiva by remember(sistemaConfig) { mutableStateOf(sistemaConfig.tvAoVivoAtiva) }

  var salvando by remember { mutableStateOf(false) }
  var erro by remember { mutableStateOf<String?>(null) }
  var sucesso by remember { mutableStateOf<String?>(null) }

  Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Text(
      "Controles Gerais do Sistema",
      color = Cor.text,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold
    )

    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, if (manutencaoAtiva) Cor.warn.copy(alpha = 0.6f) else Cor.lineSoft, RoundedCornerShape(12.dp))
        .background(Cor.bg, RoundedCornerShape(12.dp))
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(Icons.Rounded.Build, contentDescription = null, tint = if (manutencaoAtiva) Cor.warn else Cor.muted)
        Column(Modifier.weight(1f)) {
          Text("Modo Manutenção", color = Cor.text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
          Text(
            "Bloqueia temporariamente contas comuns com um aviso na tela. O administrador continua acessando normalmente.",
            color = Cor.muted,
            fontSize = 12.sp
          )
        }
      }

      ToggleOpcaoAdmin(
        rotulo = if (manutencaoAtiva) "Modo Manutenção: LIGADO" else "Modo Manutenção: Desligado",
        ativo = manutencaoAtiva,
        corAtivo = Cor.warn,
        tag = "admin_maintenance_toggle"
      ) { manutencaoAtiva = !manutencaoAtiva }

      Campo(
        rotulo = "Mensagem de manutenção para os usuários",
        valor = manutencaoMensagem,
        aoMudar = { if (it.length <= 400) manutencaoMensagem = it },
        dica = "Ex: Voltamos em 15 minutos com melhorias nos canais.",
        compacto = true,
        acaoDoTeclado = ImeAction.Done,
        modifier = Modifier.fillMaxWidth().testTag("admin_maintenance_message_input")
      )
    }

    Column(
      Modifier
        .fillMaxWidth()
        .border(1.dp, Cor.lineSoft, RoundedCornerShape(12.dp))
        .background(Cor.bg, RoundedCornerShape(12.dp))
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = if (tvAoVivoAtiva) Cor.mp4 else Cor.danger)
        Column(Modifier.weight(1f)) {
          Text("Aba TV ao Vivo", color = Cor.text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
          Text(
            "Liga ou pausa o acesso aos canais ao vivo para todos os usuários.",
            color = Cor.muted,
            fontSize = 12.sp
          )
        }
      }

      ToggleOpcaoAdmin(
        rotulo = if (tvAoVivoAtiva) "TV ao Vivo: Liberada para todos" else "TV ao Vivo: Pausada",
        ativo = tvAoVivoAtiva,
        corAtivo = Cor.mp4,
        tag = "admin_tv_toggle"
      ) { tvAoVivoAtiva = !tvAoVivoAtiva }
    }

    if (erro != null) {
      Text(erro!!, color = Cor.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    if (sucesso != null) {
      Text(sucesso!!, color = Cor.mp4, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Botao(
        texto = if (salvando) "Salvando..." else "Salvar configurações",
        jeito = Jeito.PRIMARIO,
        ligado = !salvando,
        modifier = Modifier.testTag("admin_save_system_button")
      ) {
        if (salvando) return@Botao
        salvando = true
        erro = null
        sucesso = null
        escopo.launch {
          val res = PainelAdmin.salvarSistemaConfigAdmin(
            ctx = ctx,
            config = sistemaConfig.copy(
              manutencaoAtiva = manutencaoAtiva,
              manutencaoMensagem = manutencaoMensagem,
              tvAoVivoAtiva = tvAoVivoAtiva
            )
          )
          salvando = false
          res.onSuccess {
            sucesso = "Configurações do sistema aplicadas em tempo real!"
          }.onFailure {
            erro = it.message ?: "Erro ao salvar configurações."
          }
        }
      }
    }
  }
}

@Composable
private fun CardMetricaAdmin(
  titulo: String,
  valor: String,
  subtitulo: String,
  cor: Color,
  icone: ImageVector,
  tag: String,
  modifier: Modifier = Modifier
) {
  Column(
    modifier
      .testTag(tag)
      .border(1.dp, cor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
      .background(Cor.bg, RoundedCornerShape(12.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(16.dp))
      Text(titulo, color = Cor.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    Text(valor, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
    Text(subtitulo, color = cor, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardUsuarioAdmin(
  usuario: UsuarioPainel,
  sistemaConfig: SistemaConfig,
  agoraMs: Long,
  aoGerenciar: () -> Unit
) {
  val ctx = LocalContext.current
  val escopo = rememberCoroutineScope()
  var atualizando by remember { mutableStateOf(false) }

  val ehContaAdmin = usuario.email.trim().equals(Conta.EMAIL_ADMIN, ignoreCase = true)
  val online = usuario.estaOnlineAgora(agoraMs)
  val nome = usuario.displayName.ifBlank { usuario.email.substringBefore("@").ifBlank { "Usuário" } }
  val vistoEmTexto = remember(usuario.lastSeenMs, usuario.updatedAtMs, online, agoraMs) {
    val ref = usuario.lastSeenMs.takeIf { it > 0L } ?: usuario.updatedAtMs
    when {
      online -> "Agora"
      ref <= 0L -> "Sem registro"
      else -> formatarTempoRelativo(agoraMs - ref)
    }
  }
  val vencimentoMs = remember(usuario, sistemaConfig, ehContaAdmin) {
    if (ehContaAdmin || !usuario.ativado) {
      0L
    } else {
      LicencaAcesso.calcularVencimentoContaMs(
        status = StatusAcessoUsuario(
          ativado = usuario.ativado,
          limitePerfis = usuario.limitePerfis,
          incluiInfantil = usuario.incluiInfantil,
          assinaturaAteMs = usuario.assinaturaAteMs,
          vencimentoManual = usuario.vencimentoManual,
          ehAdmin = false
        ),
        config = sistemaConfig
      )
    }
  }

  Column(
    Modifier
      .fillMaxWidth()
      .border(
        1.dp,
        if (online) Cor.mp4.copy(alpha = 0.45f) else Cor.lineSoft,
        RoundedCornerShape(11.dp)
      )
      .background(Cor.bg, RoundedCornerShape(11.dp))
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        Modifier
          .size(9.dp)
          .clip(CircleShape)
          .background(if (online) Cor.mp4 else Color(0xFF64748B))
      )
      Column(Modifier.weight(1f)) {
        Text(
          text = nome,
          color = Color.White,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (usuario.email.isNotBlank()) {
          Text(
            text = usuario.email,
            color = Cor.muted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      Text(
        text = if (online) "ONLINE" else "OFFLINE",
        color = if (online) Cor.mp4 else Cor.muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
          .clip(raioPilula)
          .background(if (online) Color(0x2434D399) else Color(0x1E64748B))
          .padding(horizontal = 9.dp, vertical = 3.dp)
      )
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      if (usuario.dispositivo.isNotBlank()) {
        EtiquetaInfoAdmin(
          if (usuario.modelo.isNotBlank()) "${usuario.dispositivo} • ${usuario.modelo}" else usuario.dispositivo,
          Cor.accent
        )
      }
      if (usuario.versaoApp.isNotBlank()) {
        EtiquetaInfoAdmin(usuario.versaoApp, Color(0xFF93C5FD))
      }
      if (usuario.telaAtual.isNotBlank()) {
        EtiquetaInfoAdmin("Tela: ${usuario.telaAtual}", Color(0xFFE2E8F0))
      }
      EtiquetaInfoAdmin("Visto: $vistoEmTexto", Cor.muted)
      if (ehContaAdmin) {
        EtiquetaInfoAdmin("ADMINISTRADOR • Acesso vitalício (não vence)", Cor.mp4)
      } else {
        if (usuario.ativado) {
          val txtPerfis = "${usuario.limitePerfis.coerceAtLeast(1)} perfil(is)" +
            if (usuario.incluiInfantil) " + Infantil" else ""
          EtiquetaInfoAdmin("Ativo • $txtPerfis", Cor.mp4)
          if (vencimentoMs > 0L) {
            val vencida = agoraMs > vencimentoMs
            val faltaMs = vencimentoMs - agoraMs
            val textoData = if (vencida || faltaMs < 48L * LicencaAcesso.UMA_HORA_MS) {
              formatarDataHoraCurta(vencimentoMs)
            } else {
              formatarDataCurta(vencimentoMs)
            }
            EtiquetaInfoAdmin(
              texto = if (vencida) "Vencido em $textoData" else "Vence em $textoData",
              cor = if (vencida) Cor.danger else Color(0xFFBAE6FD)
            )
          } else if (usuario.vencimentoManual) {
            EtiquetaInfoAdmin("Sem prazo (manual)", Color(0xFF93C5FD))
          } else if (!sistemaConfig.cobrancaAtiva) {
            EtiquetaInfoAdmin("Sem vencimento (Pix desligado)", Color(0xFF93C5FD))
          }
        } else {
          EtiquetaInfoAdmin("Modo prévia (sem código)", Cor.warn)
        }
        if (usuario.aparelhoHash.isNotBlank()) {
          EtiquetaInfoAdmin("Aparelho travado", Color(0xFFA78BFA))
        }
      }
    }

    if (!ehContaAdmin) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        BotaoPequenoIcone(
          texto = "Gerenciar conta",
          icone = Icons.Rounded.ManageAccounts,
          corTexto = Color.White,
          habilitado = !atualizando,
          tag = "admin_user_manage_${usuario.uid}"
        ) { aoGerenciar() }

        if (usuario.limitePerfis < 4) {
          BotaoPequenoIcone(
            texto = "+1 perfil",
            icone = Icons.Rounded.PersonAdd,
            corTexto = Cor.accent,
            habilitado = !atualizando,
            tag = "admin_user_add_profile_${usuario.uid}"
          ) {
            atualizando = true
            escopo.launch {
              val novoLim = (usuario.limitePerfis + 1).coerceIn(1, 4)
              val res = LicencaAcesso.atualizarLicencaUsuarioAdmin(
                ctx = ctx,
                targetUid = usuario.uid,
                ativado = true,
                limitePerfis = novoLim,
                incluiInfantil = usuario.incluiInfantil,
                assinaturaAteMs = usuario.assinaturaAteMs
              )
              atualizando = false
              val msg = if (res.isSuccess) "Liberado para $novoLim perfil(is)" else "Erro ao atualizar"
              Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
          }
        }

        if (sistemaConfig.cobrancaAtiva) {
          BotaoPequenoIcone(
            texto = "+1 mês",
            icone = Icons.Rounded.MoreTime,
            corTexto = Cor.mp4,
            habilitado = !atualizando,
            tag = "admin_user_add_30d_${usuario.uid}"
          ) {
            atualizando = true
            escopo.launch {
              val agora = System.currentTimeMillis()
              val refAtual = maxOf(vencimentoMs, usuario.assinaturaAteMs)
              val base = LicencaAcesso.calcularBaseRenovacaoMs(refAtual, agora)
              val novoAte = LicencaAcesso.adicionarMesesCalendarioMs(base, 1)
              val res = LicencaAcesso.atualizarLicencaUsuarioAdmin(
                ctx = ctx,
                targetUid = usuario.uid,
                ativado = true,
                limitePerfis = usuario.limitePerfis.coerceIn(1, 4),
                incluiInfantil = usuario.incluiInfantil,
                assinaturaAteMs = novoAte,
                vencimentoManual = true
              )
              atualizando = false
              val msg = if (res.isSuccess) "Renovado +1 mês até ${formatarDataCurta(novoAte)}" else "Erro ao renovar"
              Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
          }
        }

        if (usuario.aparelhoHash.isNotBlank()) {
          BotaoPequenoIcone(
            texto = "Desvincular aparelho",
            icone = Icons.Rounded.LinkOff,
            corTexto = Cor.warn,
            habilitado = !atualizando,
            tag = "admin_user_unlink_device_${usuario.uid}"
          ) {
            atualizando = true
            escopo.launch {
              val res = LicencaAcesso.desvincularAparelhoAdmin(ctx, usuario.uid, usuario.aparelhoHash)
              atualizando = false
              val msg = if (res.isSuccess) {
                "Aparelho desvinculado! Outro e-mail já pode entrar nele."
              } else {
                res.exceptionOrNull()?.message ?: "Erro ao desvincular"
              }
              Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardAnuncioAdmin(
  ad: AnuncioSistema,
  compacto: Boolean,
  habilitado: Boolean,
  aoAlternarAtivo: () -> Unit,
  aoEditar: () -> Unit,
  aoExcluir: () -> Unit
) {
  Column(
    Modifier
      .fillMaxWidth()
      .border(1.dp, if (ad.ativo) Cor.accent.copy(alpha = 0.4f) else Cor.lineSoft, RoundedCornerShape(12.dp))
      .background(Cor.bg, RoundedCornerShape(12.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = if (ad.ativo) "ATIVO" else "PAUSADO",
        color = if (ad.ativo) Cor.mp4 else Cor.muted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
          .clip(raioPilula)
          .background(if (ad.ativo) Color(0x2434D399) else Color(0x1E64748B))
          .padding(horizontal = 8.dp, vertical = 3.dp)
      )
      val nomeTipo = when (ad.tipo) {
        AnuncioSistema.TIPO_POPUP -> "Pop-up"
        AnuncioSistema.TIPO_TV_RODAPE -> "Faixa TV"
        AnuncioSistema.TIPO_PLAYER_VIDEO -> "Intervalo Vídeo"
        AnuncioSistema.TIPO_TV_PAUSA -> "Pause TV (Netflix)"
        else -> "Banner"
      }
      val nomeDestino = when (ad.destino) {
        AnuncioSistema.DESTINO_CELULAR -> "Celular"
        AnuncioSistema.DESTINO_TV -> "TV Box"
        else -> "Todos"
      }
      EtiquetaInfoAdmin("$nomeTipo • $nomeDestino", Cor.accent)
      if (ad.tipo == AnuncioSistema.TIPO_PLAYER_VIDEO) {
        val regraPular = if (ad.pularAposSegundos <= 0L) "Sem pular" else "Pular ${ad.pularAposSegundos}s"
        EtiquetaInfoAdmin("Tempo aleatório • $regraPular", Cor.warn)
      }
      Spacer(Modifier.weight(1f))
    }

    Text(ad.titulo, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    Text(ad.mensagem, color = Color(0xFFCBD5E1), fontSize = 12.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)

    if (ad.videoUrl.isNotBlank()) {
      Text("Vídeo: ${ad.videoUrl}", color = Cor.mp4, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (ad.linkUrl.isNotBlank()) {
      Text("Link: ${ad.linkUrl}", color = Cor.accent, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Botao(
        texto = if (ad.ativo) "Pausar" else "Ativar",
        jeito = Jeito.COMUM,
        pequeno = true,
        ligado = habilitado,
        modifier = Modifier.testTag("admin_ad_toggle_${ad.id}")
      ) { aoAlternarAtivo() }

      BotaoPequenoIcone(
        texto = "Editar",
        icone = Icons.Rounded.Edit,
        habilitado = habilitado,
        tag = "admin_ad_edit_${ad.id}",
        aoTocar = aoEditar
      )

      BotaoPequenoIcone(
        texto = "Excluir",
        icone = Icons.Rounded.DeleteOutline,
        corTexto = Cor.danger,
        habilitado = habilitado,
        tag = "admin_ad_delete_${ad.id}",
        aoTocar = aoExcluir
      )
    }
  }
}

@Composable
internal fun EtiquetaInfoAdmin(texto: String, cor: Color) {
  Text(
    text = texto,
    color = cor,
    fontSize = 11.sp,
    fontWeight = FontWeight.Medium,
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .background(Color(0x16FFFFFF))
      .padding(horizontal = 7.dp, vertical = 2.dp)
  )
}

@Composable
internal fun ChipOpcaoAdmin(
  texto: String,
  selecionado: Boolean,
  tag: String,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  Box(
    Modifier
      .testTag(tag)
      .minimumInteractiveComponentSize()
      .heightIn(min = 40.dp)
      .clip(raioPilula)
      .background(
        when {
          selecionado -> Cor.accentStrong
          destaque -> Color(0x33FFFFFF)
          else -> Cor.bgSoft
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = when {
          destaque -> Color.White
          selecionado -> Cor.accent
          else -> Cor.lineSoft
        },
        shape = raioPilula
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoTocar)
      .clickable(interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 13.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = texto,
      color = if (selecionado) Cor.sobreAccent else Cor.text,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1
    )
  }
}

@Composable
internal fun ToggleOpcaoAdmin(
  rotulo: String,
  ativo: Boolean,
  corAtivo: Color = Cor.accent,
  tag: String,
  aoAlternar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  Row(
    Modifier
      .testTag(tag)
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(raio8)
      .background(if (ativo) corAtivo.copy(alpha = 0.16f) else Cor.bgSoft, raio8)
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else if (ativo) corAtivo else Cor.lineSoft,
        shape = raio8
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .aoConfirmarTecla(aoConfirmar = aoAlternar)
      .clickable(interactionSource = fonte, indication = null) { aoAlternar() }
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(
      imageVector = Icons.Rounded.CheckCircle,
      contentDescription = null,
      tint = if (ativo) corAtivo else Cor.muted,
      modifier = Modifier.size(18.dp)
    )
    Text(
      text = rotulo,
      color = Cor.text,
      fontSize = 13.5.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
internal fun BotaoPequenoIcone(
  texto: String,
  icone: ImageVector,
  corTexto: Color = Color.White,
  habilitado: Boolean = true,
  tag: String,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hover by fonte.collectIsHoveredAsState()
  val destaque = focado || hover

  Row(
    Modifier
      .testTag(tag)
      .minimumInteractiveComponentSize()
      .heightIn(min = 40.dp)
      .clip(raio8)
      .background(if (destaque) Cor.line else Cor.bgSoft)
      .border(if (destaque) 1.5.dp else 1.dp, if (destaque) Color.White else Cor.lineSoft, raio8)
      .hoverable(enabled = habilitado, interactionSource = fonte)
      .focusable(enabled = habilitado, interactionSource = fonte)
      .aoConfirmarTecla(habilitado = habilitado, aoConfirmar = aoTocar)
      .clickable(enabled = habilitado, interactionSource = fonte, indication = null) { aoTocar() }
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Icon(icone, contentDescription = null, tint = corTexto, modifier = Modifier.size(15.dp))
    Text(texto, color = corTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
  }
}

private fun formatarTempoRelativo(deltaMs: Long): String {
  if (deltaMs < 60_000L) return "Agora"
  val minutos = deltaMs / 60_000L
  if (minutos < 60L) return "há ${minutos} min"
  val horas = minutos / 60L
  if (horas < 24L) return "há ${horas} h"
  val dias = horas / 24L
  return if (dias == 1L) "há 1 dia" else "há $dias dias"
}
