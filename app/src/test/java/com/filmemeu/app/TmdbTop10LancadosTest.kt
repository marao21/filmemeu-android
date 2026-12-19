package com.filmemeu.app

import com.filmemeu.app.data.Tmdb
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbTop10LancadosTest {

  @Test
  fun bloqueiaTitulosComDataFuturaOuSemDataOuSemVotos() {
    val hoje = "2026-12-14"

    // Titulo com data futura (ex: filme anunciado para 2027) -> bloqueado
    assertFalse(
      Tmdb.jaFoiLancado(
        dataLancamento = "2027-05-01",
        votos = 120,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )

    // Titulo que estreia amanha -> bloqueado
    assertFalse(
      Tmdb.jaFoiLancado(
        dataLancamento = "2026-12-15",
        votos = 10,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )

    // Sem data ou data invalida -> bloqueado
    assertFalse(
      Tmdb.jaFoiLancado(
        dataLancamento = "",
        votos = 50,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )
    assertFalse(
      Tmdb.jaFoiLancado(
        dataLancamento = "2026",
        votos = 50,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )

    // Data hoje mas 0 votos (quando exige voto minimo) -> bloqueado
    assertFalse(
      Tmdb.jaFoiLancado(
        dataLancamento = "2026-12-14",
        votos = 0,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )
  }

  @Test
  fun permiteTitulosJaLancadosAteHojeComVotosReais() {
    val hoje = "2026-12-14"

    // Lancado hoje com votos -> permitido
    assertTrue(
      Tmdb.jaFoiLancado(
        dataLancamento = "2026-12-14",
        votos = 3,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )

    // Lancado anteriormente com votos -> permitido
    assertTrue(
      Tmdb.jaFoiLancado(
        dataLancamento = "2025-11-20",
        votos = 450,
        hojeYyyyMmDd = hoje,
        exigirVotosMinimos = 1
      )
    )
  }
}
