package com.filmemeu.app

import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Marca
import com.filmemeu.app.data.Temporada
import com.filmemeu.app.data.Tipo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardadosSerieFinalizadaTest {

  private fun marcaSerie(
    temporada: Int,
    episodio: Int,
    posicao: Long = 120_000L,
    duracao: Long = 3_600_000L,
    quando: Long = 10_000L,
    terminou: Boolean = false
  ) = Marca(
    tipo = Tipo.SERIE,
    id = 200123,
    titulo = "Sorriso Real",
    cartaz = null,
    temporada = temporada,
    episodio = episodio,
    posicao = posicao,
    duracao = duracao,
    quando = quando,
    terminou = terminou
  )

  @Test
  fun detectaUltimoEpisodioSomenteNaUltimaTemporada() {
    val umaTemporada = listOf(Temporada(1, "Temporada 1", 16))
    assertFalse(Guardados.ehUltimoEpisodioSerie(1, 15, umaTemporada))
    assertTrue(Guardados.ehUltimoEpisodioSerie(1, 16, umaTemporada))

    val duasTemporadas = listOf(
      Temporada(1, "Temporada 1", 16),
      Temporada(2, "Temporada 2", 10)
    )
    assertFalse(Guardados.ehUltimoEpisodioSerie(1, 16, duasTemporadas))
    assertFalse(Guardados.ehUltimoEpisodioSerie(2, 9, duasTemporadas))
    assertTrue(Guardados.ehUltimoEpisodioSerie(2, 10, duasTemporadas))

    assertFalse(Guardados.ehUltimoEpisodioSerie(1, 16, emptyList()))
  }

  @Test
  fun mantemEpisodioIntermediarioERemoveSerieFinalizada() {
    val epIntermediarioConcluido = marcaSerie(
      temporada = 1,
      episodio = 5,
      posicao = 3_500_000L,
      duracao = 3_600_000L,
      terminou = true
    )
    assertTrue(Guardados.deveExibirEmContinuar(epIntermediarioConcluido, serieFinalizada = false))

    val ultimoEpConcluido = marcaSerie(
      temporada = 1,
      episodio = 16,
      posicao = 3_500_000L,
      duracao = 3_600_000L,
      terminou = true
    )
    assertFalse(Guardados.deveExibirEmContinuar(ultimoEpConcluido, serieFinalizada = true))
  }

  @Test
  fun evitaRessuscitarSerieFinalizadaMasPermiteReassistir() {
    val mesmoFinalConcluido = marcaSerie(temporada = 1, episodio = 16, quando = 20_000L, terminou = true)
    assertTrue(
      Guardados.deveIgnorarPorFinalizacao(
        m = mesmoFinalConcluido,
        finalizadaTemporada = 1,
        finalizadaEpisodio = 16,
        finalizadaQuando = 10_000L
      )
    )

    val registroAntigoIncompleto = marcaSerie(temporada = 1, episodio = 16, quando = 9_000L, terminou = false)
    assertTrue(
      Guardados.deveIgnorarPorFinalizacao(
        m = registroAntigoIncompleto,
        finalizadaTemporada = 1,
        finalizadaEpisodio = 16,
        finalizadaQuando = 10_000L
      )
    )

    val reassistirInicio = marcaSerie(temporada = 1, episodio = 1, quando = 30_000L, terminou = false)
    assertFalse(
      Guardados.deveIgnorarPorFinalizacao(
        m = reassistirInicio,
        finalizadaTemporada = 1,
        finalizadaEpisodio = 16,
        finalizadaQuando = 10_000L
      )
    )

    val reassistirUltimoEp = marcaSerie(temporada = 1, episodio = 16, quando = 30_000L, terminou = false)
    assertFalse(
      Guardados.deveIgnorarPorFinalizacao(
        m = reassistirUltimoEp,
        finalizadaTemporada = 1,
        finalizadaEpisodio = 16,
        finalizadaQuando = 10_000L
      )
    )
  }
}
