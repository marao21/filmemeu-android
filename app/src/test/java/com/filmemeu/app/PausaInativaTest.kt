package com.filmemeu.app

import com.filmemeu.app.player.LIMITE_PAUSA_INATIVA_MS
import com.filmemeu.app.player.deveContarPausaInativa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PausaInativaTest {

  @Test
  fun limitePausaEhCincoMinutos() {
    assertEquals(300_000L, LIMITE_PAUSA_INATIVA_MS)
  }

  @Test
  fun contaPausaSomenteQuandoUsuarioEstaRealmentePausado() {
    // Caso normal de pausa (inclusive com anuncio de pausa estatico na TV Box)
    assertTrue(
      deveContarPausaInativa(
        abertura = false,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = false,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = false,
        playWhenReady = false,
        modoAvancoTvAtivo = false
      )
    )

    // Buffering (playWhenReady = true) NAO deve contar como pausa do usuario
    assertFalse(
      deveContarPausaInativa(
        abertura = false,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = false,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = false,
        playWhenReady = true,
        modoAvancoTvAtivo = false
      )
    )

    // Reproduzindo normalmente NAO conta
    assertFalse(
      deveContarPausaInativa(
        abertura = false,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = false,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = true,
        playWhenReady = true,
        modoAvancoTvAtivo = false
      )
    )

    // Anuncio de video (break), abertura ou scrub ativo NAO contam
    assertFalse(
      deveContarPausaInativa(
        abertura = false,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = true,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = false,
        playWhenReady = false,
        modoAvancoTvAtivo = false
      )
    )
    assertFalse(
      deveContarPausaInativa(
        abertura = true,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = false,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = false,
        playWhenReady = false,
        modoAvancoTvAtivo = false
      )
    )
    assertFalse(
      deveContarPausaInativa(
        abertura = false,
        videoPronto = true,
        seekInicialPendente = false,
        emAnuncioVideo = false,
        trocandoServidor = false,
        comFalha = false,
        estaTocando = false,
        playWhenReady = false,
        modoAvancoTvAtivo = true
      )
    )
  }
}
