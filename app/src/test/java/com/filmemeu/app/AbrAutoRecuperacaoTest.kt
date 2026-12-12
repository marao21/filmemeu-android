package com.filmemeu.app

import com.filmemeu.app.player.AbrConfig
import com.filmemeu.app.player.AcaoTravamento
import com.filmemeu.app.player.OpcaoQualidadeVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AbrAutoRecuperacaoTest {

  private fun qualidadesExemplo(): List<OpcaoQualidadeVideo> = listOf(
    OpcaoQualidadeVideo(AbrConfig.ID_AUTO, "Auto", 0, 0, 0, null, -1),
    OpcaoQualidadeVideo("h_1080", "1080p", 1080, 1920, 4_500_000, null, 0),
    OpcaoQualidadeVideo("h_720", "720p", 720, 1280, 2_400_000, null, 1),
    OpcaoQualidadeVideo("h_480", "480p", 480, 854, 1_100_000, null, 2),
    OpcaoQualidadeVideo("h_360", "360p", 360, 640, 650_000, null, 3)
  )

  @Test
  fun reduzQualidadeProgressivamenteQuandoHaMultiplasResolucoes() {
    val lista = qualidadesExemplo()

    val passo1 = AbrConfig.proximoDegrauQualidadeInferior(
      qualidadesDisponiveis = lista,
      qualidadeSelecionadaId = AbrConfig.ID_AUTO,
      qualidadeAtualTexto = "720p",
      tetoAlturaAuto = null
    )
    assertNotNull(passo1)
    assertEquals(480, passo1?.altura)
    assertEquals("480p", passo1?.rotulo)

    val passo2 = AbrConfig.proximoDegrauQualidadeInferior(
      qualidadesDisponiveis = lista,
      qualidadeSelecionadaId = passo1!!.opcao.id,
      qualidadeAtualTexto = "480p",
      tetoAlturaAuto = passo1.altura
    )
    assertNotNull(passo2)
    assertEquals(360, passo2?.altura)
    assertEquals("360p", passo2?.rotulo)

    val passo3 = AbrConfig.proximoDegrauQualidadeInferior(
      qualidadesDisponiveis = lista,
      qualidadeSelecionadaId = passo2!!.opcao.id,
      qualidadeAtualTexto = "360p",
      tetoAlturaAuto = passo2.altura
    )
    assertNull(passo3)
  }

  @Test
  fun naoInventaReducaoQuandoStreamTemApenasUmaResolucao() {
    val unica = listOf(OpcaoQualidadeVideo(AbrConfig.ID_AUTO, "Auto", 0, 0, 0, null, -1))
    assertNull(
      AbrConfig.proximoDegrauQualidadeInferior(
        qualidadesDisponiveis = unica,
        qualidadeSelecionadaId = AbrConfig.ID_AUTO,
        qualidadeAtualTexto = "720p",
        tetoAlturaAuto = null
      )
    )
  }

  @Test
  fun primeiroTrocaDeServidorEDepoisReduzQualidadeSeContinuarTravando() {
    // 1a trava com outro servidor disponivel -> troca de servidor automaticamente
    assertEquals(
      AcaoTravamento.TROCAR_SERVIDOR,
      AbrConfig.decidirAcaoTravamento(
        aoVivo = false,
        temOutroServidorDisponivel = true,
        trocasServidorAutomaticas = 0,
        temQualidadeInferior = true
      )
    )

    // Ja trocou de servidor e continuou travando com qualidade inferior disponivel -> reduz qualidade
    assertEquals(
      AcaoTravamento.REDUZIR_QUALIDADE,
      AbrConfig.decidirAcaoTravamento(
        aoVivo = false,
        temOutroServidorDisponivel = true,
        trocasServidorAutomaticas = 1,
        temQualidadeInferior = true
      )
    )

    // Ja reduziu ate a menor qualidade possivel e ainda ha outro espelho -> tenta proximo espelho
    assertEquals(
      AcaoTravamento.TROCAR_SERVIDOR,
      AbrConfig.decidirAcaoTravamento(
        aoVivo = false,
        temOutroServidorDisponivel = true,
        trocasServidorAutomaticas = 1,
        temQualidadeInferior = false
      )
    )

    // Sem espelhos extras e sem qualidade inferior -> tenta renovar/reconectar
    assertEquals(
      AcaoTravamento.TENTAR_RENOVAR,
      AbrConfig.decidirAcaoTravamento(
        aoVivo = false,
        temOutroServidorDisponivel = false,
        trocasServidorAutomaticas = 1,
        temQualidadeInferior = false
      )
    )
  }
}
