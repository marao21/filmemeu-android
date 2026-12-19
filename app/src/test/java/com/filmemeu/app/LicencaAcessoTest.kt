package com.filmemeu.app

import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.MotivoBloqueioAcesso
import com.filmemeu.app.data.Perfil
import com.filmemeu.app.data.SistemaConfig
import com.filmemeu.app.data.StatusAcessoUsuario
import com.filmemeu.app.data.TipoCompraPix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LicencaAcessoTest {

  @Test
  fun normalizarECodigoAleatorio_followExpectedFormat() {
    assertEquals("MVF-AB23CD45", LicencaAcesso.normalizarCodigo("  mvf-ab23 cd45! "))
    assertEquals("MVF-AB23-CD45", LicencaAcesso.normalizarCodigo("  mvf-ab23-cd45! "))
    assertTrue(LicencaAcesso.codigoFormatoValido("MVF-AB23-CD45"))
    assertFalse(LicencaAcesso.codigoFormatoValido("AB"))

    val gerado = LicencaAcesso.gerarCodigoAleatorio("mvf")
    assertTrue(gerado.matches(Regex("^MVF-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{4}-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{4}$")))
    assertTrue(LicencaAcesso.codigoFormatoValido(gerado))
  }

  @Test
  fun mascararEmail_hidesUserPrefixSafely() {
    assertEquals("ma***@gmail.com", LicencaAcesso.mascararEmail("mario.silva@gmail.com"))
    assertEquals("co***@google.com", LicencaAcesso.mascararEmail("invalido"))
  }

  @Test
  fun contaPrecisaAtivacaoOuRenovacao_enforcesCodesAnd30DayBillingGracePeriod() {
    val dia0 = 1_700_000_000_000L
    val dia15 = dia0 + 15L * LicencaAcesso.UM_DIA_MS
    val dia30 = dia0 + 30L * LicencaAcesso.UM_DIA_MS
    val dia31 = dia0 + 31L * LicencaAcesso.UM_DIA_MS

    assertEquals("kellyzauso@gmail.com", com.filmemeu.app.data.Conta.EMAIL_ADMIN)

    val configSemCobranca = SistemaConfig(cobrancaAtiva = false, diasGratisAposAtivacao = 30)
    val contaNova = StatusAcessoUsuario(ativado = false, limitePerfis = 0, ehAdmin = false)
    val contaAtiva1Perfil = StatusAcessoUsuario(ativado = true, limitePerfis = 1, ehAdmin = false)
    val contaAtivaComAssinaturaAntiga = contaAtiva1Perfil.copy(assinaturaAteMs = dia30)
    val adminNaoAtivado = StatusAcessoUsuario(ativado = false, limitePerfis = 0, ehAdmin = true)
    val adminAtivado = StatusAcessoUsuario(ativado = true, limitePerfis = 5, assinaturaAteMs = dia0, ehAdmin = true)

    // Mesmo com cobranca desligada, conta comum precisa de codigo
    assertEquals(
      MotivoBloqueioAcesso.PRECISA_CODIGO,
      LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaNova, configSemCobranca, dia0)
    )
    // Enquanto Pix/cobranca estiver desligada, nenhuma conta tem data de 30 dias nem vence
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(contaAtiva1Perfil, configSemCobranca))
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(contaAtivaComAssinaturaAntiga, configSemCobranca))
    assertNull(LicencaAcesso.diasRestantesGratisOuPlano(contaAtiva1Perfil, configSemCobranca, dia15))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaAtiva1Perfil, configSemCobranca, dia31))
    // Admin nunca tem vencimento nem bloqueio
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(adminNaoAtivado, configSemCobranca))
    assertNull(LicencaAcesso.diasRestantesGratisOuPlano(adminAtivado, configSemCobranca, dia15))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(adminNaoAtivado, configSemCobranca, dia31))

    // Quando o admin liga a cobranca, todo usuario ativo ganha 1 mes calendario (ex: dia 14/11 -> 14/12 23:59:59)
    val fimPrimeiroMes = LicencaAcesso.adicionarPeriodoCalendarioMs(dia0, 30)
    val configComCobranca = SistemaConfig(
      cobrancaAtiva = true,
      cobrancaAtivadaEmMs = dia0,
      diasGratisAposAtivacao = 30
    )
    assertEquals(fimPrimeiroMes, LicencaAcesso.calcularVencimentoContaMs(contaAtiva1Perfil, configComCobranca))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaAtiva1Perfil, configComCobranca, dia15))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaAtiva1Perfil, configComCobranca, fimPrimeiroMes))
    assertEquals(15, LicencaAcesso.diasRestantesGratisOuPlano(contaAtiva1Perfil, configComCobranca, dia15))

    // Admin continua sem vencimento mesmo com cobranca/Pix ligada e apos 30 dias
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(adminNaoAtivado, configComCobranca))
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(adminAtivado, configComCobranca))
    assertNull(LicencaAcesso.diasRestantesGratisOuPlano(adminAtivado, configComCobranca, dia15))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(adminNaoAtivado, configComCobranca, dia31))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(adminAtivado, configComCobranca, dia31))

    // Apos o 30o dia, pede renovacao para usuarios comuns
    assertEquals(
      MotivoBloqueioAcesso.ASSINATURA_VENCIDA,
      LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaAtiva1Perfil, configComCobranca, dia31)
    )

    // Se tiver assinaturaAteMs estendida (codigo/Pix), segue liberado
    val contaRenovada = contaAtiva1Perfil.copy(assinaturaAteMs = dia0 + 60L * LicencaAcesso.UM_DIA_MS)
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(contaRenovada, configComCobranca, dia31))
  }

  @Test
  fun podeCriarPerfilAdulto_respectsLimitAndIgnoresInfantilProfile() {
    val perfilAdulto1 = Perfil("principal", "Mario", infantil = false, cor = "#38bdf8", figura = "sorriso")
    val perfilInfantil = Perfil("infantil", "Bryan", infantil = true, cor = "#f59e0b", figura = "sorriso")
    val perfilAdulto2 = Perfil("p2", "Maria", infantil = false, cor = "#38bdf8", figura = "sorriso")

    val licenca1 = StatusAcessoUsuario(ativado = true, limitePerfis = 1, incluiInfantil = true)
    assertFalse(LicencaAcesso.podeCriarPerfilAdulto(listOf(perfilAdulto1, perfilInfantil), licenca1))

    val licenca2 = StatusAcessoUsuario(ativado = true, limitePerfis = 2, incluiInfantil = true)
    assertTrue(LicencaAcesso.podeCriarPerfilAdulto(listOf(perfilAdulto1, perfilInfantil), licenca2))
    assertFalse(LicencaAcesso.podeCriarPerfilAdulto(listOf(perfilAdulto1, perfilInfantil, perfilAdulto2), licenca2))

    val admin = StatusAcessoUsuario(ativado = false, limitePerfis = 0, ehAdmin = true)
    assertTrue(LicencaAcesso.podeCriarPerfilAdulto(listOf(perfilAdulto1, perfilAdulto2), admin))
  }

  @Test
  fun calcularTelasSimultaneasECalcularValorPix_workCorrectly() {
    assertEquals(1, LicencaAcesso.calcularTelasSimultaneas(limitePerfis = 1, ehAdmin = false))
    assertEquals(2, LicencaAcesso.calcularTelasSimultaneas(limitePerfis = 2, ehAdmin = false))
    assertEquals(3, LicencaAcesso.calcularTelasSimultaneas(limitePerfis = 3, ehAdmin = false))
    assertEquals(99, LicencaAcesso.calcularTelasSimultaneas(limitePerfis = 0, ehAdmin = true))

    val config = SistemaConfig(
      precoPerfilCentavos = 1000,
      precoRenovacaoCentavos = 1500
    )
    assertEquals(2000, LicencaAcesso.calcularValorPixCentavos(config, TipoCompraPix.ATIVACAO, 2))
    assertEquals(1000, LicencaAcesso.calcularValorPixCentavos(config, TipoCompraPix.PERFIL_EXTRA, 1))
    assertEquals(2500, LicencaAcesso.calcularValorPixCentavos(config, TipoCompraPix.RENOVACAO, 2))
  }

  @Test
  fun vencimentoManualEFiltrarPerfisVisiveis_allowFullManualOverride() {
    val dia0 = 1_700_000_000_000L
    val dia5 = dia0 + 5L * LicencaAcesso.UM_DIA_MS
    val dia30 = dia0 + 30L * LicencaAcesso.UM_DIA_MS
    val config = SistemaConfig(cobrancaAtiva = true, cobrancaAtivadaEmMs = dia0, diasGratisAposAtivacao = 30)

    // Mesmo dentro dos 30 dias gratis globais, ajuste manual pode vencer na hora
    val expiradoManual = StatusAcessoUsuario(
      ativado = true,
      limitePerfis = 2,
      assinaturaAteMs = dia0 - LicencaAcesso.UM_DIA_MS,
      vencimentoManual = true
    )
    assertEquals(
      MotivoBloqueioAcesso.ASSINATURA_VENCIDA,
      LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(expiradoManual, config, dia5)
    )

    // Voltando para modo automatico segue o ciclo mensal padrao
    val fimPrimeiroMes = LicencaAcesso.adicionarPeriodoCalendarioMs(dia0, 30)
    val automatico = expiradoManual.copy(assinaturaAteMs = 0L, vencimentoManual = false)
    assertEquals(fimPrimeiroMes, LicencaAcesso.calcularVencimentoContaMs(automatico, config))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(automatico, config, dia5))

    // Reduzir perfis adultos e ocultar Infantil aplica imediatamente nos perfis visiveis
    val p1 = Perfil("principal", "Mario", infantil = false, cor = "#38bdf8", figura = "sorriso")
    val p2 = Perfil("p2", "Maria", infantil = false, cor = "#38bdf8", figura = "sorriso")
    val p3 = Perfil("p3", "Joao", infantil = false, cor = "#38bdf8", figura = "sorriso")
    val pKids = Perfil("infantil", "Infantil", infantil = true, cor = "#f59e0b", figura = "sorriso")
    val todos = listOf(p1, p2, p3, pKids)

    val reduzido = StatusAcessoUsuario(ativado = true, limitePerfis = 1, incluiInfantil = false)
    assertEquals(listOf(p1), LicencaAcesso.filtrarPerfisVisiveis(todos, reduzido))

    val doisComKids = StatusAcessoUsuario(ativado = true, limitePerfis = 2, incluiInfantil = true)
    assertEquals(listOf(p1, p2, pKids), LicencaAcesso.filtrarPerfisVisiveis(todos, doisComKids))

    val suspenso = StatusAcessoUsuario(ativado = false, limitePerfis = 0, incluiInfantil = false)
    assertEquals(emptyList<Perfil>(), LicencaAcesso.filtrarPerfisVisiveis(todos, suspenso))

    val admin = StatusAcessoUsuario(ativado = false, limitePerfis = 0, ehAdmin = true)
    assertEquals(todos, LicencaAcesso.filtrarPerfisVisiveis(todos, admin))
  }

  private fun brtMs(ano: Int, mes1a12: Int, dia: Int, hora: Int, min: Int, seg: Int = 0, ms: Int = 0): Long {
    return Calendar.getInstance(LicencaAcesso.TZ_BRASIL).apply {
      set(ano, mes1a12 - 1, dia, hora, min, seg)
      set(Calendar.MILLISECOND, ms)
    }.timeInMillis
  }

  @Test
  fun cicloMensal_aviso3Dias_e_regraRenovacaoDia16OuDia21() {
    val inicio16Dez = brtMs(2026, 12, 16, 10, 0)
    val esperado16JanFim = brtMs(2027, 1, 16, 23, 59, 59, 999)
    val esperado16FevFim = brtMs(2027, 2, 16, 23, 59, 59, 999)
    val esperado21FevFim = brtMs(2027, 2, 21, 23, 59, 59, 999)

    val config = SistemaConfig(
      cobrancaAtiva = true,
      cobrancaAtivadaEmMs = inicio16Dez,
      diasGratisAposAtivacao = 30
    )
    val conta = StatusAcessoUsuario(ativado = true, limitePerfis = 2, ehAdmin = false)

    // 16/12/26 -> encerra 16/01/27 as 23:59:59.999
    assertEquals(esperado16JanFim, LicencaAcesso.calcularVencimentoContaMs(conta, config))
    // No proprio dia 16/01/27 ainda entra
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(conta, config, brtMs(2027, 1, 16, 23, 50)))
    // Dia 17/01/27 nao entra mais
    assertEquals(
      MotivoBloqueioAcesso.ASSINATURA_VENCIDA,
      LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(conta, config, brtMs(2027, 1, 17, 0, 5))
    )

    // Aviso comeca exatamente 3 dias antes (13/01, 14/01, 15/01 e 16/01)
    assertNull(LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 12, 12, 0)))
    assertEquals(3, LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 13, 12, 0)))
    assertEquals(2, LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 14, 12, 0)))
    assertEquals(1, LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 15, 12, 0)))
    assertEquals(0, LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 16, 12, 0)))
    assertNull(LicencaAcesso.precisaAvisoVencimento3Dias(conta, config, brtMs(2027, 1, 17, 0, 5)))

    // Renovou 3 dias antes (13/01/27) -> continua no dia 16 (16/02/27)
    val baseAntecipada = LicencaAcesso.calcularBaseRenovacaoMs(esperado16JanFim, brtMs(2027, 1, 13, 14, 0))
    assertEquals(esperado16FevFim, LicencaAcesso.adicionarPeriodoCalendarioMs(baseAntecipada, 30))

    // Renovou atrasado/travado (21/01/27) -> muda o dia para 21 (21/02/27)
    val baseAtrasada = LicencaAcesso.calcularBaseRenovacaoMs(esperado16JanFim, brtMs(2027, 1, 21, 15, 30))
    assertEquals(esperado21FevFim, LicencaAcesso.adicionarPeriodoCalendarioMs(baseAtrasada, 30))
  }

  @Test
  fun liberacaoPorTempoSemCodigo_funcionaMesmoComCobrancaDesligada() {
    val configPixDesligado = SistemaConfig(cobrancaAtiva = false)
    val agora = 1_750_000_000_000L
    val limite2Horas = agora + 2L * LicencaAcesso.UMA_HORA_MS

    val teste2Horas = StatusAcessoUsuario(
      ativado = true,
      limitePerfis = 1,
      assinaturaAteMs = limite2Horas,
      vencimentoManual = true,
      ehAdmin = false
    )

    // Mesmo com Pix/cobranca desligado, prazo manual e respeitado
    assertEquals(limite2Horas, LicencaAcesso.calcularVencimentoContaMs(teste2Horas, configPixDesligado))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(teste2Horas, configPixDesligado, agora + 30 * 60_000L))
    assertEquals("1h 30min restantes", LicencaAcesso.formatarTempoRestanteCurto(limite2Horas, agora + 30 * 60_000L))
    // Sem aviso de cobranca mensal enquanto Pix estiver desligado
    assertNull(LicencaAcesso.precisaAvisoVencimento3Dias(teste2Horas, configPixDesligado, agora + 30 * 60_000L))

    // Passando das 2 horas, bloqueia a reproducao pedindo codigo/renovacao
    assertEquals(
      MotivoBloqueioAcesso.ASSINATURA_VENCIDA,
      LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(teste2Horas, configPixDesligado, limite2Horas + 1_000L)
    )

    // Sem prazo manual nunca vence
    val semPrazo = teste2Horas.copy(assinaturaAteMs = 0L, vencimentoManual = true)
    assertEquals(0L, LicencaAcesso.calcularVencimentoContaMs(semPrazo, SistemaConfig(cobrancaAtiva = true)))
    assertNull(LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(semPrazo, SistemaConfig(cobrancaAtiva = true), agora + 90L * LicencaAcesso.UM_DIA_MS))
  }

  @Test
  fun exportacaoCodigos_geraXmlESheetValidos() {
    val c1 = com.filmemeu.app.data.CodigoAtivacao(
      codigo = "MVF-1234-ABCD",
      qtdPerfis = 2,
      incluiInfantil = true,
      diasExtra = 0,
      usado = false,
      criadoEmMs = brtMs(2026, 12, 16, 14, 0)
    )
    val c2 = com.filmemeu.app.data.CodigoAtivacao(
      codigo = "MVF-9999-WXYZ",
      qtdPerfis = 0,
      incluiInfantil = false,
      diasExtra = 30,
      usado = true,
      usadoPorEmailMascarado = "ma***@gmail.com",
      usadoEmMs = brtMs(2026, 12, 16, 15, 30),
      criadoEmMs = brtMs(2026, 12, 16, 14, 5)
    )

    val xml = com.filmemeu.app.data.ExportacaoCodigos.formatarXmlCodigos(
      codigos = listOf(c1, c2),
      filtro = "todos",
      agoraMs = brtMs(2026, 12, 16, 16, 0)
    )
    assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
    assertTrue(xml.contains("<movflix_codigos filtro=\"todos\" total=\"2\""))
    assertTrue(xml.contains("<codigo>MVF-1234-ABCD</codigo>"))
    assertTrue(xml.contains("<inclui_infantil>sim</inclui_infantil>"))
    assertTrue(xml.contains("<status>usado</status>"))
    assertTrue(xml.contains("<usado_por>ma***@gmail.com</usado_por>"))
    assertTrue(xml.contains("</movflix_codigos>"))

    val csv = com.filmemeu.app.data.ExportacaoCodigos.formatarSheetCsvCodigos(listOf(c1, c2))
    assertTrue(csv.startsWith("\uFEFFCodigo;Status;Perfis;Telas;Infantil;ValidadeDias;CriadoEm;UsadoPor;UsadoEm"))
    assertTrue(csv.contains("MVF-1234-ABCD;DISPONIVEL;2;2;Sim;0;"))
    assertTrue(csv.contains("MVF-9999-WXYZ;USADO;0;0;Nao;30;"))
    assertTrue(csv.contains("ma***@gmail.com"))

    val texto = com.filmemeu.app.data.ExportacaoCodigos.formatarTextoListaCodigos(listOf(c1, c2))
    assertTrue(texto.contains("MVF-1234-ABCD — 2 perfis + Infantil"))
    assertTrue(texto.contains("MVF-9999-WXYZ — Somente renovação • +30 dias [USADO (ma***@gmail.com)]"))
  }

  @Test
  fun vidyNativo_urlsCandidatasECabecalhos_validos() {
    assertEquals(
      "https://www.vidy.st/pt/movie/550?autoplay=true",
      com.filmemeu.app.data.VidyNativo.urlEmbedVidy(com.filmemeu.app.data.Tipo.FILME, 550)
    )
    assertEquals(
      "https://www.vidy.st/movie/550?autoplay=true",
      com.filmemeu.app.data.VidyNativo.urlEmbedVidy(com.filmemeu.app.data.Tipo.FILME, 550, comPrefixoPt = false)
    )
    assertEquals(
      "https://www.vidy.st/pt/tv/1399/2/5?autoplay=true",
      com.filmemeu.app.data.VidyNativo.urlEmbedVidy(com.filmemeu.app.data.Tipo.SERIE, 1399, 2, 5)
    )
    assertEquals("pt-br", com.filmemeu.app.data.VidyNativo.resolverIdiomaVidy(listOf("pt-br", "en-us"), "pt-br"))
    assertEquals("en-us", com.filmemeu.app.data.VidyNativo.resolverIdiomaVidy(listOf("pt-br", "en-us"), "en-us"))
    assertEquals("en-us", com.filmemeu.app.data.VidyNativo.resolverIdiomaVidy(emptyList(), "en-us"))
    assertEquals("pt-br", com.filmemeu.app.data.VidyNativo.resolverIdiomaVidy(emptyList(), "pt-br"))

    assertTrue(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/hls/master.m3u8?token=abc"))
    assertTrue(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/video/720p.mp4"))
    assertTrue(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/hls/12345/playlist"))

    assertFalse(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/seg001.ts"))
    assertFalse(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/player.js"))
    assertFalse(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/thumb.jpg"))
    assertFalse(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/sub.vtt"))
    assertFalse(com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://doubleclick.net/video.mp4"))

    val headers = com.filmemeu.app.net.Http.cabecalhosVideo(
      referer = "https://www.vidy.st/movie/550?autoplay=true",
      userAgent = "CustomUA/1.0",
      cookie = "cf_clearance=abc123; session=xyz"
    )
    assertEquals("https://www.vidy.st/movie/550?autoplay=true", headers["Referer"])
    assertEquals("https://www.vidy.st", headers["Origin"])
    assertEquals("CustomUA/1.0", headers["User-Agent"])
    assertEquals("cf_clearance=abc123; session=xyz", headers["Cookie"])
  }

  @Test
  fun tradutorLegendas_e_opcoesPortugues_funcionamCorretamente() {
    val vtt = """
      WEBVTT

      00:01.250 --> 00:04.500 align:middle
      <i>Hello world</i>
      How are you?

      00:05.000 --> 00:08.100
      {\an8}Testing top line

      00:09.000 --> 00:11.000
      [dramatic music playing]

      00:12.000 --> 00:15.000
      Synced by 1XBET OpenSubtitles.org
    """.trimIndent()

    val srtNormalizado = com.filmemeu.app.data.TradutorLegendas.normalizarVttParaSrt(vtt)
    val blocos = com.filmemeu.app.data.TradutorLegendas.analisarSrt(srtNormalizado)
    assertEquals(2, blocos.size)
    assertEquals("00:00:01,250 --> 00:00:04,500", blocos[0].tempo)
    assertEquals("00:00:05,000 --> 00:00:08,100", blocos[1].tempo)

    val srtDeslocado = com.filmemeu.app.data.TradutorLegendas.deslocarSrt(
      "1\n00:22:32,000 --> 00:22:35,000\nMudança de regime.\n",
      -19_000L
    )
    val blocosSync = com.filmemeu.app.data.TradutorLegendas.analisarSrt(srtDeslocado)
    assertEquals(1, blocosSync.size)
    assertEquals("00:22:13,000 --> 00:22:16,000", blocosSync[0].tempo)

    val (limpo1, tag1) = com.filmemeu.app.data.TradutorLegendas.limparTextoParaTraducao(blocos[0].texto)
    assertEquals("Hello world How are you?", limpo1)
    assertNull(tag1)

    val (limpo2, tag2) = com.filmemeu.app.data.TradutorLegendas.limparTextoParaTraducao(blocos[1].texto)
    assertEquals("Testing top line", limpo2)
    assertEquals("{\\an8}", tag2)

    val win1252Bytes = byteArrayOf(
      'C'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'a'.code.toByte(),
      0xE7.toByte(), 0xE3.toByte(), 'o'.code.toByte()
    )
    assertEquals("Coração", com.filmemeu.app.data.TradutorLegendas.decodificarBytesLegenda(win1252Bytes))

    val jsonGtx = """[[["Olá mundo\nComo vai você?","Hello world\nHow are you?",null,null,1]],null,"en"]"""
    assertEquals(
      "Olá mundo\nComo vai você?",
      com.filmemeu.app.data.TradutorLegendas.extrairTextoTraduzidoGoogle(jsonGtx)
    )

    val opEng = com.filmemeu.app.data.LegendaOpcao("eng_1", "eng", "en", "Inglês", "https://example.com/en.srt")
    val opSpa = com.filmemeu.app.data.LegendaOpcao("spa_2", "spa", "es", "Espanhol", "https://example.com/es.srt")
    val comAuto = com.filmemeu.app.data.Legendas.comOpcaoTraduzidaAutomatica(listOf(opSpa, opEng))
    assertTrue(comAuto.size > 3)
    assertTrue(comAuto[0].id.startsWith(com.filmemeu.app.data.Legendas.PREFIXO_TRADUZIDA))
    assertEquals("Português (BR)", comAuto[0].rotulo)
    assertEquals("pt", comAuto[0].iso2)
    assertEquals(opEng, comAuto[0].traduzidaDe)
    assertTrue(comAuto.any { it.rotulo == "Francês" && it.traduzidaDe == opEng })
    assertTrue(comAuto.any { it.rotulo == "Italiano" && it.traduzidaDe == opEng })
    assertTrue(comAuto.any { it.rotulo == "Alemão" && it.traduzidaDe == opEng })
    // Espanhol ja era nativo, portanto nao gera traducao duplicada
    assertEquals(1, comAuto.count { it.iso2 == "es" })

    val opPt = com.filmemeu.app.data.LegendaOpcao("pob_9", "pob", "pt", "Português (BR)", "https://example.com/pt.srt")
    val jaTemPt = com.filmemeu.app.data.Legendas.comOpcaoTraduzidaAutomatica(listOf(opPt, opEng, comAuto[0]))
    assertEquals("pob_9", jaTemPt[0].id)
    assertTrue(jaTemPt.none { it.iso2 == "pt" && it.traduzidaDe != null })
    assertTrue(jaTemPt.any { it.rotulo == "Espanhol" && it.traduzidaDe == opEng })
  }

  @Test
  fun megaEmbedNativo_urls_e_catalogoJson_funcionamCorretamente() {
    assertEquals(
      "https://mgeb.space/embed/550?player=vidstack",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedDublado(com.filmemeu.app.data.Tipo.FILME, 550)
    )
    assertEquals(
      "https://mgeb.space/embed/1399/2/5?player=vidstack",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedDublado(com.filmemeu.app.data.Tipo.SERIE, 1399, 2, 5)
    )
    assertEquals(
      "https://nhdapi.com/embed/movie/550",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedLegendado(com.filmemeu.app.data.Tipo.FILME, 550)
    )
    assertEquals(
      "https://nhdapi.com/embed/tv/1399/2/5",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedLegendado(com.filmemeu.app.data.Tipo.SERIE, 1399, 2, 5)
    )
    assertEquals(
      "https://mgeb.space/api/movie",
      com.filmemeu.app.data.MegaEmbedNativo.urlCatalogoJson(com.filmemeu.app.data.Tipo.FILME)
    )
    assertEquals(
      "https://mgeb.space/api/series",
      com.filmemeu.app.data.MegaEmbedNativo.urlCatalogoJson(com.filmemeu.app.data.Tipo.SERIE)
    )

    assertTrue(com.filmemeu.app.data.MegaEmbedNativo.ehUrlStreamCandidata("https://cdn.mgeb.space/hls/master.m3u8?t=1"))
    assertTrue(com.filmemeu.app.data.MegaEmbedNativo.ehUrlStreamCandidata("https://cdn.nhdapi.com/video/720p.mp4"))
    assertFalse(com.filmemeu.app.data.MegaEmbedNativo.ehUrlStreamCandidata("https://mgeb.space/app.js"))
    assertFalse(com.filmemeu.app.data.MegaEmbedNativo.ehUrlStreamCandidata("https://doubleclick.net/ad.m3u8"))

    assertEquals(
      setOf(550, 1439930),
      com.filmemeu.app.data.MegaEmbedNativo.extrairIdsCatalogoJson("""[550, "1439930"]""")
    )
    assertEquals(
      setOf(123, 456),
      com.filmemeu.app.data.MegaEmbedNativo.extrairIdsCatalogoJson(
        """[{"tmdb_id": 123, "year": 2024}, {"tmdbId": "456", "year": 2025}]"""
      )
    )
  }

  @Test
  fun filtrosFilmeSemTrailer_duracaoMinima30Min_funcionamCorretamente() {
    assertEquals(1800, com.filmemeu.app.data.Fontes.duracaoMinimaPara(com.filmemeu.app.data.Tipo.FILME))
    assertEquals(0, com.filmemeu.app.data.Fontes.duracaoMinimaPara(com.filmemeu.app.data.Tipo.SERIE))

    val hlsTrailer = """
      #EXTM3U
      #EXT-X-TARGETDURATION:10
      #EXTINF:10.0,
      seg1.ts
      #EXTINF:10.0,
      seg2.ts
      #EXTINF:15.5,
      seg3.ts
      #EXT-X-ENDLIST
    """.trimIndent()
    assertTrue(com.filmemeu.app.data.Fontes.ehPlaylistVodCompleta(hlsTrailer))
    assertEquals(35.5, com.filmemeu.app.data.Fontes.calcularDuracaoPlaylistHlsSegundos(hlsTrailer), 0.01)

    val hlsAoVivo = """
      #EXTM3U
      #EXTINF:6.0,
      live1.ts
      #EXTINF:6.0,
      live2.ts
    """.trimIndent()
    assertFalse(com.filmemeu.app.data.Fontes.ehPlaylistVodCompleta(hlsAoVivo))

    // Constroi atomo MP4 'mvhd' v0 valido (108 bytes): timescale=1000, duration=120000 (120s = 2 min)
    val mp4Trailer = ByteArray(120)
    mp4Trailer[4] = 0; mp4Trailer[5] = 0; mp4Trailer[6] = 0; mp4Trailer[7] = 108 // size = 108
    mp4Trailer[8] = 'm'.code.toByte(); mp4Trailer[9] = 'v'.code.toByte()
    mp4Trailer[10] = 'h'.code.toByte(); mp4Trailer[11] = 'd'.code.toByte()
    mp4Trailer[12] = 0 // version 0
    // timescale (offset 8 + 16 = 24) = 1000 (0x000003E8)
    mp4Trailer[24] = 0; mp4Trailer[25] = 0; mp4Trailer[26] = 0x03; mp4Trailer[27] = 0xE8.toByte()
    // duration (offset 8 + 20 = 28) = 120000 (0x0001D4C0)
    mp4Trailer[28] = 0; mp4Trailer[29] = 0x01; mp4Trailer[30] = 0xD4.toByte(); mp4Trailer[31] = 0xC0.toByte()
    val durMp4 = com.filmemeu.app.data.Fontes.extrairDuracaoMp4Segundos(mp4Trailer)
    assertEquals(120.0, durMp4 ?: -1.0, 0.01)

    assertTrue(com.filmemeu.app.data.MegaEmbedNativo.ehUrlTrailer("https://cdn.example.com/trailer.mp4"))
    assertTrue(com.filmemeu.app.data.MegaEmbedNativo.ehUrlTrailer("https://cdn.example.com/trailers/master.m3u8"))
    assertFalse(com.filmemeu.app.data.MegaEmbedNativo.ehUrlTrailer("https://cdn.example.com/movie/trailer-park-boys/master.m3u8"))
    assertFalse(com.filmemeu.app.data.MegaEmbedNativo.ehUrlTrailer("https://cdn.example.com/hls/master.m3u8"))
  }

  @Test
  fun megaEmbedAntesDoVidy_quandoAudioEmIngles_priorizaCorretamente() {
    val megaPt = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 550,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.mgeb.space/pt.m3u8",
      nome = "MegaEmbed",
      ehHls = true,
      idioma = "pt-br"
    )
    val megaEn = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 550,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.nhdapi.com/en.m3u8",
      nome = "MegaEmbed",
      ehHls = true,
      idioma = "orig"
    )
    val vidyEn = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 550,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.vidy.st/en.m3u8",
      nome = "Vidy",
      ehHls = true,
      idioma = "en-us"
    )

    val ordemInglesMega = com.filmemeu.app.data.MegaEmbedNativo.ordenarFontesMega(
      listOf(megaPt, megaEn),
      preferirLegendado = true
    )
    assertEquals("orig", ordemInglesMega.first().idioma)

    val ordemPtMega = com.filmemeu.app.data.MegaEmbedNativo.ordenarFontesMega(
      listOf(megaEn, megaPt),
      preferirLegendado = false
    )
    assertEquals("pt-br", ordemPtMega.first().idioma)

    val ordemFontes = com.filmemeu.app.data.Fontes.ordenarFontesPrioridade(
      listOf(vidyEn, megaEn)
    )
    assertEquals("MegaEmbed", ordemFontes.first().nome)
    assertEquals("Vidy", ordemFontes.last().nome)

    assertTrue(com.filmemeu.app.player.ehAudioInglesOuOriginal("en-us"))
    assertTrue(com.filmemeu.app.player.ehAudioInglesOuOriginal("orig"))
    assertFalse(com.filmemeu.app.player.ehAudioInglesOuOriginal("pt-br"))

    val ordemFailover = com.filmemeu.app.player.ordenarCandidatosFailover(
      fontes = listOf(vidyEn, megaEn, megaPt),
      idiomaAtual = "en-us",
      nomeServidorAtual = "WatchPlay"
    )
    assertEquals("MegaEmbed", ordemFailover[0].nome)
    assertEquals("orig", ordemFailover[0].idioma)
    assertEquals("Vidy", ordemFailover[1].nome)
  }

  @Test
  fun trocarServidor_mantemPortugues_e_megaEmbedImdbUrlFunciona() {
    assertEquals(
      "https://mgeb.space/embed/tt1234567",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedImdbDublado(
        com.filmemeu.app.data.Tipo.FILME,
        "tt1234567",
        player = null
      )
    )
    assertEquals(
      "https://mgeb.space/embed/tt1234567/2/4?player=vidstack",
      com.filmemeu.app.data.MegaEmbedNativo.urlEmbedImdbDublado(
        com.filmemeu.app.data.Tipo.SERIE,
        "tt1234567",
        temporada = 2,
        episodio = 4
      )
    )

    val fontePt = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 1003596,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.example.com/pt.m3u8",
      nome = "MegaEmbed",
      ehHls = true,
      idioma = "pt-br"
    )
    val fonteMulti = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 1003596,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.example.com/multi.m3u8",
      nome = "Vidy",
      ehHls = true,
      idioma = "en-us",
      idiomasEmbutidos = listOf("pt-br", "en-us")
    )
    val fonteEn = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 1003596,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.example.com/en.m3u8",
      nome = "WatchPlay",
      ehHls = true,
      idioma = "en-us"
    )

    assertTrue(com.filmemeu.app.player.fonteSuportaPortugues(fontePt))
    assertTrue(com.filmemeu.app.player.fonteSuportaPortugues(fonteMulti))
    assertFalse(com.filmemeu.app.player.fonteSuportaPortugues(fonteEn))

    val menuPt = com.filmemeu.app.player.filtrarServidoresParaMenu(
      listOf(fontePt, fonteEn, fonteMulti),
      idiomaAtual = "pt-br"
    )
    assertEquals(2, menuPt.size)
    assertTrue(menuPt.none { it.url == fonteEn.url })

    val menuEn = com.filmemeu.app.player.filtrarServidoresParaMenu(
      listOf(fontePt, fonteEn, fonteMulti),
      idiomaAtual = "en-us"
    )
    assertEquals(3, menuEn.size)
  }

  @Test
  fun montarOpcoesAudioPlayer_mostraPortuguesEInglesQuandoDisponiveisEmServidoresOuFaixas() {
    val watchPt = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 999,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.wp.example/pt.m3u8",
      nome = "WatchPlay",
      ehHls = true,
      idioma = "pt-br"
    )
    val megaOrig = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 999,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.nhd.example/orig.m3u8",
      nome = "MegaEmbed",
      ehHls = true,
      idioma = "orig"
    )
    val vidyEn = com.filmemeu.app.data.Fonte(
      tipo = com.filmemeu.app.data.Tipo.FILME,
      id = 999,
      temporada = 1,
      episodio = 1,
      url = "https://cdn.vidy.example/en.m3u8",
      nome = "Vidy",
      ehHls = true,
      idioma = "en-us"
    )

    assertTrue(com.filmemeu.app.data.Fontes.possuiPortugues(listOf(watchPt)))
    assertFalse(com.filmemeu.app.data.Fontes.possuiInglesOuOriginal(listOf(watchPt)))
    assertTrue(com.filmemeu.app.data.Fontes.possuiInglesOuOriginal(listOf(watchPt, megaOrig)))
    assertTrue(com.filmemeu.app.data.Fontes.possuiInglesOuOriginal(listOf(watchPt, vidyEn)))

    val opcoesPtEEn = com.filmemeu.app.player.montarOpcoesAudioPlayer(
      fontesDisponiveis = listOf(watchPt, vidyEn),
      faixasAudioEmbutidas = emptyList(),
      idiomaAtual = "pt-br"
    )
    assertEquals(2, opcoesPtEEn.size)
    assertEquals("pt-br", opcoesPtEEn[0].idiomaNormalizado)
    assertEquals("Português", opcoesPtEEn[0].rotulo)
    assertEquals("en-us", opcoesPtEEn[1].idiomaNormalizado)
    assertEquals("Inglês [original]", opcoesPtEEn[1].rotulo)
    assertEquals(vidyEn.url, opcoesPtEEn[1].fonte?.url)

    val embPt = com.filmemeu.app.player.OpcaoAudioPlayer(
      chave = "emb_0_pt-br",
      rotulo = "Português",
      idiomaNormalizado = "pt-br"
    )
    val embEs = com.filmemeu.app.player.OpcaoAudioPlayer(
      chave = "emb_1_es",
      rotulo = "Espanhol",
      idiomaNormalizado = "es"
    )
    val mescladas = com.filmemeu.app.player.montarOpcoesAudioPlayer(
      fontesDisponiveis = listOf(watchPt, vidyEn),
      faixasAudioEmbutidas = listOf(embPt, embEs),
      idiomaAtual = "pt-br"
    )
    assertEquals(listOf("pt-br", "en-us", "es"), mescladas.map { it.idiomaNormalizado })
  }

  private fun criptografarMvm1ParaTeste(json: String, seed: String, mediaId: Int): String {
    fun imul(a: Long, b: Long): Long = ((a.toInt() * b.toInt()).toLong()) and 0xFFFFFFFFL
    fun mix32(x: Long): Long {
      var v = x and 0xFFFFFFFFL
      v = v xor (v ushr 16)
      v = imul(v, 2246822507L)
      v = v xor (v ushr 13)
      v = imul(v, 3266489909L)
      return (v xor (v ushr 16)) and 0xFFFFFFFFL
    }
    fun rotl32(e: Long, t: Int): Long {
      val k = t and 31
      val u = e and 0xFFFFFFFFL
      return if (k == 0) u else ((u shl k) or (u ushr (32 - k))) and 0xFFFFFFFFL
    }

    val entrada = ("mvm1$json").toByteArray(Charsets.UTF_8)
    var fnv = 2166136261L
    for (ch in seed) fnv = imul(fnv xor ch.code.toLong(), 16777619L)
    var s = mix32(mix32(fnv) xor mix32((mediaId.toLong() and 0xFFFFFFFFL) xor 2654435769L))
    val sparse = arrayOfNulls<Long>(61)
    for (i in 0 until 8) {
      val idx = (s % 61L).toInt()
      s = rotl32((s + 2654435769L) and 0xFFFFFFFFL, 7 + (i and 7))
      sparse[idx] = (s xor mix32(s)) and 0xFFFFFFFFL
      s = mix32((s + idx.toLong()) and 0xFFFFFFFFL)
    }
    var acc = mix32(2779096485L xor s)

    val out = ByteArray(entrada.size)
    var pos = 0
    var step = 0L
    while (pos < entrada.size) {
      val d = (acc % 61L).toInt()
      val iv = sparse[d]
      val r = if (iv != null) 0xFFFFFFFFL else 0L
      val sx = (iv ?: 0L) xor imul(2654435769L, step + 1L)
      var l = ((acc xor sx) or (acc and sx and r)) and 0xFFFFFFFFL
      l = (rotl32((l + acc) and 0xFFFFFFFFL, d and 31) xor rotl32(acc, (imul(d.toLong(), 7L) and 31L).toInt())) and 0xFFFFFFFFL
      acc = mix32((l + 2654435769L) and 0xFFFFFFFFL)
      sparse[d] = acc
      for (k in 0 until 4) {
        if (pos >= entrada.size) break
        out[pos] = (entrada[pos].toInt() xor ((acc ushr (k * 8)) and 0xFFL).toInt()).toByte()
        pos++
      }
      step++
    }
    return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(out)
  }

  @Test
  fun vidyMvm1_decoy10Horas_e_audioEmbutidoIngles_funcionamCorretamente() {
    val payloadJson = """{"sources":[{"url":"https://cdn.example.com/data-1.json?type=m3u8","quality":"auto"}]}"""
    val cifrado = criptografarMvm1ParaTeste(payloadJson, seed = "ab12cd34", mediaId = 617126)
    val decifrado = com.filmemeu.app.data.VidyNativo.decifrarPayloadMvm1(cifrado, seed = "ab12cd34", mediaId = 617126)
    assertEquals(payloadJson, decifrado)
    assertNull(com.filmemeu.app.data.VidyNativo.decifrarPayloadMvm1(cifrado, seed = "wrongseed", mediaId = 617126))

    assertTrue(
      com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/data-123.json?k=1&type=m3u8")
    )
    assertFalse(
      com.filmemeu.app.data.VidyNativo.ehUrlStreamCandidata("https://cdn.example.com/manifest.mpd")
    )

    assertEquals(6 * 3600, com.filmemeu.app.data.Fontes.duracaoMaximaPara(com.filmemeu.app.data.Tipo.FILME))
    assertEquals(0, com.filmemeu.app.data.Fontes.duracaoMaximaPara(com.filmemeu.app.data.Tipo.SERIE))

    val hlsDecoy10h = buildString {
      append("#EXTM3U\n")
      repeat(3600) { append("#EXTINF:10.0,\nseg$it.ts\n") }
      append("#EXT-X-ENDLIST\n")
    }
    val motivoDecoy = com.filmemeu.app.data.Fontes.validarDuracaoPlaylistHls(
      textoPlaylist = hlsDecoy10h,
      duracaoMinimaSegundos = com.filmemeu.app.data.Fontes.duracaoMinimaPara(com.filmemeu.app.data.Tipo.FILME),
      duracaoMaximaSegundos = com.filmemeu.app.data.Fontes.duracaoMaximaPara(com.filmemeu.app.data.Tipo.FILME)
    )
    assertTrue(motivoDecoy != null && motivoDecoy.contains("decoy"))

    val hlsFilme2h = buildString {
      append("#EXTM3U\n")
      repeat(720) { append("#EXTINF:10.0,\nseg$it.ts\n") }
      append("#EXT-X-ENDLIST\n")
    }
    assertNull(
      com.filmemeu.app.data.Fontes.validarDuracaoPlaylistHls(
        textoPlaylist = hlsFilme2h,
        duracaoMinimaSegundos = com.filmemeu.app.data.Fontes.duracaoMinimaPara(com.filmemeu.app.data.Tipo.FILME),
        duracaoMaximaSegundos = com.filmemeu.app.data.Fontes.duracaoMaximaPara(com.filmemeu.app.data.Tipo.FILME)
      )
    )

    // Faixa "tr" com AUTOSELECT=YES no Vidy nao deve vencer "en-us" quando audio ingles/original esta ativo
    assertEquals(
      1,
      com.filmemeu.app.player.escolherIndiceAudioEmbutidoAutomatico(
        idiomasDisponiveis = listOf("tr", "en-us"),
        selecionadoAtual = "tr",
        idiomaAtual = "en-us"
      )
    )
    // Mas se o usuario escolheu "tr" explicitamente, nao sobrescreve
    assertNull(
      com.filmemeu.app.player.escolherIndiceAudioEmbutidoAutomatico(
        idiomasDisponiveis = listOf("tr", "en-us"),
        selecionadoAtual = "tr",
        idiomaAtual = "tr"
      )
    )
  }

  @Test
  fun megaEmbedHtmlSources_includesHlsPhp_e_noReferrer_funcionamCorretamente() {
    val hlsProxyUrl = "https://cdn--xn.s13-st1001604.lat/includes/hls.php?url=v2.abc123&file=master.m3u8&referer=https%3A%2F%2Fembedplayer2.xyz%2F"
    assertTrue(com.filmemeu.app.data.MegaEmbedNativo.ehUrlStreamCandidata(hlsProxyUrl))

    val htmlComProxy = """
      <script>
        window.MEGAEMBED_PROXIES = [{"url":"https://cdn--xn.s13-st1001604.lat"}];
        var sources = [{"file":"$hlsProxyUrl","type":"hls","label":"Opção 1"}];
        var fallbackUrl = "";
      </script>
    """.trimIndent()
    val (cands1, vazio1) = com.filmemeu.app.data.MegaEmbedNativo.extrairCandidatasDeHtmlEmbed(htmlComProxy)
    assertFalse(vazio1)
    assertEquals(1, cands1.size)
    assertEquals(hlsProxyUrl, cands1[0].url)
    assertFalse(cands1[0].noReferrer)

    val htmlNoRef = """
      <script>
        var sources = [{"file":"https://strm1.uqload.vc/hls2/01/06547/master.m3u8?t=abc","type":"hls","direct":true,"noReferrer":true}];
        var fallbackUrl = "";
      </script>
    """.trimIndent()
    val (cands2, vazio2) = com.filmemeu.app.data.MegaEmbedNativo.extrairCandidatasDeHtmlEmbed(htmlNoRef)
    assertFalse(vazio2)
    assertEquals(1, cands2.size)
    assertTrue(cands2[0].noReferrer)

    val htmlVazio = """
      <script>
        window.MEGAEMBED_PROXIES = [];
        var sources = [];
        var fallbackUrl = "";
      </script>
    """.trimIndent()
    val (cands3, vazio3) = com.filmemeu.app.data.MegaEmbedNativo.extrairCandidatasDeHtmlEmbed(htmlVazio)
    assertTrue(cands3.isEmpty())
    assertTrue(vazio3)
  }
}
