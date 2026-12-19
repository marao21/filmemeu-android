package com.filmemeu.app

import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.INTERVALO_SYNC_PERFIL_MS
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.deveSincronizarPerfil
import com.filmemeu.app.player.INTERVALO_SALVAR_LOCAL_MS
import com.filmemeu.app.player.INTERVALO_SALVAR_NUVEM_MS
import com.filmemeu.app.player.deveDescartarEnvioNuvemDuplicado
import com.filmemeu.app.player.deveEnviarCheckpointPeriodicoNuvem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaFirestoreOtimizacaoTest {

  @Test
  fun intervalosEstaoConfiguradosParaLocal10sENuvem10Min() {
    assertEquals(10_000L, INTERVALO_SALVAR_LOCAL_MS)
    assertEquals(600_000L, INTERVALO_SALVAR_NUVEM_MS)
    assertTrue(PainelAdmin.JANELA_ONLINE_MS > 240_000L)
  }

  @Test
  fun checkpointPeriodicoNuvemEnviaACada10MinutosOuAoConcluir() {
    val inicio = 1_000_000L

    // Com 5 minutos ainda nao envia checkpoint periodico (so salva local)
    assertFalse(
      deveEnviarCheckpointPeriodicoNuvem(
        ultimoEnvioNuvemElapsedMs = inicio,
        agoraElapsedMs = inicio + 300_000L,
        terminouAgora = false,
        jaEnviouTerminouNuvem = false
      )
    )

    // Com 10 minutos completos envia checkpoint para o Firestore
    assertTrue(
      deveEnviarCheckpointPeriodicoNuvem(
        ultimoEnvioNuvemElapsedMs = inicio,
        agoraElapsedMs = inicio + 600_000L,
        terminouAgora = false,
        jaEnviouTerminouNuvem = false
      )
    )

    // Ao atingir 90% pela primeira vez envia imediatamente, sem repetir no ciclo seguinte
    assertTrue(
      deveEnviarCheckpointPeriodicoNuvem(
        ultimoEnvioNuvemElapsedMs = inicio,
        agoraElapsedMs = inicio + 120_000L,
        terminouAgora = true,
        jaEnviouTerminouNuvem = false
      )
    )
    assertFalse(
      deveEnviarCheckpointPeriodicoNuvem(
        ultimoEnvioNuvemElapsedMs = inicio,
        agoraElapsedMs = inicio + 130_000L,
        terminouAgora = true,
        jaEnviouTerminouNuvem = true
      )
    )
  }

  @Test
  fun descartarEnvioDuplicadoEvitaGravacoesRepetidasNaMesmaPosicao() {
    // Primeiro envio nunca e descartado
    assertFalse(
      deveDescartarEnvioNuvemDuplicado(
        posicaoAtualMs = 180_000L,
        ultimaPosicaoEnviadaMs = -1L,
        temporadaAtual = 1,
        episodioAtual = 1,
        ultimoEpEnviado = null,
        terminouAtual = false,
        ultimoTerminouEnviado = false,
        serieFinalizadaAtual = false,
        ultimaSerieFinalizadaEnviada = false
      )
    )

    // Mesmo episodio e mesma posicao (ex: pausou e depois ON_PAUSE / onDispose / auto-exit) -> descarta
    assertTrue(
      deveDescartarEnvioNuvemDuplicado(
        posicaoAtualMs = 181_500L,
        ultimaPosicaoEnviadaMs = 180_000L,
        temporadaAtual = 1,
        episodioAtual = 1,
        ultimoEpEnviado = 1 to 1,
        terminouAtual = false,
        ultimoTerminouEnviado = false,
        serieFinalizadaAtual = false,
        ultimaSerieFinalizadaEnviada = false
      )
    )

    // Avancou >= 3 segundos -> envia
    assertFalse(
      deveDescartarEnvioNuvemDuplicado(
        posicaoAtualMs = 185_000L,
        ultimaPosicaoEnviadaMs = 180_000L,
        temporadaAtual = 1,
        episodioAtual = 1,
        ultimoEpEnviado = 1 to 1,
        terminouAtual = false,
        ultimoTerminouEnviado = false,
        serieFinalizadaAtual = false,
        ultimaSerieFinalizadaEnviada = false
      )
    )

    // Trocou episodio ou concluiu serie -> envia mesmo na mesma posicao
    assertFalse(
      deveDescartarEnvioNuvemDuplicado(
        posicaoAtualMs = 180_000L,
        ultimaPosicaoEnviadaMs = 180_000L,
        temporadaAtual = 1,
        episodioAtual = 2,
        ultimoEpEnviado = 1 to 1,
        terminouAtual = false,
        ultimoTerminouEnviado = false,
        serieFinalizadaAtual = false,
        ultimaSerieFinalizadaEnviada = false
      )
    )
    assertFalse(
      deveDescartarEnvioNuvemDuplicado(
        posicaoAtualMs = 180_000L,
        ultimaPosicaoEnviadaMs = 180_000L,
        temporadaAtual = 1,
        episodioAtual = 1,
        ultimoEpEnviado = 1 to 1,
        terminouAtual = true,
        ultimoTerminouEnviado = true,
        serieFinalizadaAtual = true,
        ultimaSerieFinalizadaEnviada = false
      )
    )
  }

  @Test
  fun sincronizacaoPerfilRespeitaJanelaDeDoisMinutos() {
    assertEquals(120_000L, INTERVALO_SYNC_PERFIL_MS)
    assertTrue(deveSincronizarPerfil(ultimaSyncMs = null, agoraMs = 10_000L))
    assertFalse(deveSincronizarPerfil(ultimaSyncMs = 10_000L, agoraMs = 90_000L))
    assertTrue(deveSincronizarPerfil(ultimaSyncMs = 10_000L, agoraMs = 130_000L))
    assertTrue(deveSincronizarPerfil(ultimaSyncMs = 10_000L, agoraMs = 20_000L, forcar = true))
  }

  @Test
  fun presencaFiltraAtualizacoesRedundantesMasEnviaTrocasDeEstado() {
    val t0 = 1_000_000L

    // Mesma tela em menos de 3 min -> nao reenvia
    assertFalse(
      Conta.deveEnviarPresenca(
        mesmoUid = true,
        onlineAtual = true,
        onlineAnterior = true,
        telaAtual = "Início",
        telaAnterior = "Início",
        ultimoEnvioMs = t0,
        agoraMs = t0 + 30_000L
      )
    )

    // Troca rapida de tela (< 45s) -> nao reenvia
    assertFalse(
      Conta.deveEnviarPresenca(
        mesmoUid = true,
        onlineAtual = true,
        onlineAnterior = true,
        telaAtual = "Detalhe: Filme",
        telaAnterior = "Início",
        ultimoEnvioMs = t0,
        agoraMs = t0 + 20_000L
      )
    )

    // Troca de tela apos 45s -> envia
    assertTrue(
      Conta.deveEnviarPresenca(
        mesmoUid = true,
        onlineAtual = true,
        onlineAnterior = true,
        telaAtual = "Detalhe: Filme",
        telaAnterior = "Início",
        ultimoEnvioMs = t0,
        agoraMs = t0 + 50_000L
      )
    )

    // Ficou offline (ON_STOP) -> envia imediatamente mesmo 2s depois
    assertTrue(
      Conta.deveEnviarPresenca(
        mesmoUid = true,
        onlineAtual = false,
        onlineAnterior = true,
        telaAtual = "Início",
        telaAnterior = "Início",
        ultimoEnvioMs = t0,
        agoraMs = t0 + 2_000L
      )
    )
  }
}
