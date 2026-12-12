package com.filmemeu.app

import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.UsuarioPainel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PainelAdminTest {

  @Test
  fun calcularResumoAdmin_countsOnlineAndDeviceBreakdownAccurately() {
    val agora = 1_700_000_000_000L
    val usuarios = listOf(
      UsuarioPainel(
        uid = "u1",
        online = true,
        lastSeenMs = agora - 30_000L, // 30s -> online
        dispositivo = "TV Box",
        versaoApp = "v7.0 (70)"
      ),
      UsuarioPainel(
        uid = "u2",
        online = true,
        lastSeenMs = agora - 600_000L, // 10 min -> stale/offline
        dispositivo = "TV Box",
        versaoApp = "v6.9 (59)"
      ),
      UsuarioPainel(
        uid = "u3",
        online = true,
        lastSeenMs = agora - 40_000L, // 40s -> online
        dispositivo = "Smartphone",
        versaoApp = "v7.0 (70)"
      ),
      UsuarioPainel(
        uid = "u4",
        online = false,
        lastSeenMs = agora - 10_000L, // explicitly offline
        dispositivo = "Smartphone",
        versaoApp = "v7.0 (70)"
      )
    )

    val resumo = PainelAdmin.calcularResumoAdmin(usuarios, agoraMs = agora)
    assertEquals(4, resumo.totalUsuarios)
    assertEquals(2, resumo.totalOnline)
    assertEquals(2, resumo.totalTvBox)
    assertEquals(1, resumo.onlineTvBox)
    assertEquals(2, resumo.totalCelular)
    assertEquals(1, resumo.onlineCelular)
    assertEquals("v7.0 (70)", resumo.versoesResumo.first().first)
    assertEquals(3, resumo.versoesResumo.first().second)
  }

  @Test
  fun validarESanitizarAnuncio_rejectsUnsafeUrlsAndOmitsBlankOptionalFields() {
    val badLink = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        titulo = "Promo",
        mensagem = "Msg",
        botaoTexto = "Abrir",
        linkUrl = "javascript:alert(1)"
      )
    )
    assertTrue(badLink.isFailure)

    val missingButton = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        titulo = "Promo",
        mensagem = "Msg",
        botaoTexto = "",
        linkUrl = "https://example.com/promo"
      )
    )
    assertTrue(missingButton.isFailure)

    val validSemOpcionais = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        id = "ad_test_1",
        titulo = "Novos Canais",
        mensagem = "Canais atualizados!",
        tipo = AnuncioSistema.TIPO_BANNER,
        destino = AnuncioSistema.DESTINO_TODOS,
        imagemUrl = "   ",
        botaoTexto = "",
        linkUrl = ""
      )
    )
    assertTrue(validSemOpcionais.isSuccess)
    val map = PainelAdmin.anuncioParaFirestoreMap(validSemOpcionais.getOrThrow())
    assertFalse(map.containsKey("imagemUrl"))
    assertFalse(map.containsKey("botaoTexto"))
    assertFalse(map.containsKey("linkUrl"))
    assertEquals("ad_test_1", map["id"])
  }

  @Test
  fun filtrarAnunciosAtivos_respectsActiveTypeAndDeviceTarget() {
    val ads = listOf(
      AnuncioSistema(id = "1", ativo = true, tipo = AnuncioSistema.TIPO_BANNER, destino = AnuncioSistema.DESTINO_TV, titulo = "A", mensagem = "M"),
      AnuncioSistema(id = "2", ativo = false, tipo = AnuncioSistema.TIPO_BANNER, destino = AnuncioSistema.DESTINO_TODOS, titulo = "B", mensagem = "M"),
      AnuncioSistema(id = "3", ativo = true, tipo = AnuncioSistema.TIPO_BANNER, destino = AnuncioSistema.DESTINO_CELULAR, titulo = "C", mensagem = "M"),
      AnuncioSistema(id = "4", ativo = true, tipo = AnuncioSistema.TIPO_POPUP, destino = AnuncioSistema.DESTINO_TODOS, titulo = "D", mensagem = "M")
    )

    val tvBanners = PainelAdmin.filtrarAnunciosAtivos(ads, ehTv = true, tipo = AnuncioSistema.TIPO_BANNER)
    assertEquals(listOf("1"), tvBanners.map { it.id })

    val phoneBanners = PainelAdmin.filtrarAnunciosAtivos(ads, ehTv = false, tipo = AnuncioSistema.TIPO_BANNER)
    assertEquals(listOf("3"), phoneBanners.map { it.id })

    val tvPopups = PainelAdmin.filtrarAnunciosAtivos(ads, ehTv = true, tipo = AnuncioSistema.TIPO_POPUP)
    assertEquals(listOf("4"), tvPopups.map { it.id })
  }

  @Test
  fun validarESanitizarAnuncio_supportsVideoAdsPlayerBreaksAndUpTo50Limit() {
    assertEquals(50, PainelAdmin.MAX_ANUNCIOS)

    val badVideo = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        tipo = AnuncioSistema.TIPO_PLAYER_VIDEO,
        titulo = "Patrocinador",
        mensagem = "Msg",
        videoUrl = "ftp://cdn.example.com/ad.mp4"
      )
    )
    assertTrue(badVideo.isFailure)

    val missingMediaForPlayer = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        tipo = AnuncioSistema.TIPO_PLAYER_VIDEO,
        titulo = "Sem mídia",
        mensagem = "Msg"
      )
    )
    assertTrue(missingMediaForPlayer.isFailure)

    val validVideoBreak = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        id = "yt_break_1",
        tipo = AnuncioSistema.TIPO_PLAYER_VIDEO,
        titulo = "Oferta Especial",
        mensagem = "Aproveite o desconto!",
        videoUrl = "https://cdn.example.com/promo.mp4",
        botaoTexto = "Abrir site",
        linkUrl = "https://example.com/oferta",
        destino = AnuncioSistema.DESTINO_TODOS,
        intervaloSegundos = 600L,
        pularAposSegundos = 500L // should clamp to 120L
      )
    )
    assertTrue(validVideoBreak.isSuccess)
    val sanitized = validVideoBreak.getOrThrow()
    assertEquals(600L, sanitized.intervaloSegundos)
    assertEquals(120L, sanitized.pularAposSegundos)

    val firestoreMap = PainelAdmin.anuncioParaFirestoreMap(sanitized)
    assertEquals("https://cdn.example.com/promo.mp4", firestoreMap["videoUrl"])
    assertEquals(600L, firestoreMap["intervaloSegundos"])
    assertEquals(120L, firestoreMap["pularAposSegundos"])
    assertFalse(firestoreMap.containsKey("imagemUrl"))

    val filteredBreaks = PainelAdmin.filtrarAnunciosAtivos(
      listOf(sanitized),
      ehTv = true,
      tipo = AnuncioSistema.TIPO_PLAYER_VIDEO
    )
    assertEquals(listOf("yt_break_1"), filteredBreaks.map { it.id })
  }

  @Test
  fun validarESanitizarAnuncio_tvPauseAdForcesTvBoxTargetOnly() {
    val sanitizedRes = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        id = "tv_pause_1",
        tipo = AnuncioSistema.TIPO_TV_PAUSA,
        destino = AnuncioSistema.DESTINO_CELULAR, // deve ser forcado para TV Box
        titulo = "Coca-Cola Zero",
        mensagem = "Pausa no drama? Aproveite um refresco!",
        imagemUrl = "https://cdn.example.com/pause_ad.jpg"
      )
    )
    assertTrue(sanitizedRes.isSuccess)
    val sanitized = sanitizedRes.getOrThrow()
    assertEquals(AnuncioSistema.TIPO_TV_PAUSA, sanitized.tipo)
    assertEquals(AnuncioSistema.DESTINO_TV, sanitized.destino)

    val tvMatches = PainelAdmin.filtrarAnunciosAtivos(
      listOf(sanitized),
      ehTv = true,
      tipo = AnuncioSistema.TIPO_TV_PAUSA
    )
    assertEquals(listOf("tv_pause_1"), tvMatches.map { it.id })

    val phoneMatches = PainelAdmin.filtrarAnunciosAtivos(
      listOf(sanitized),
      ehTv = false,
      tipo = AnuncioSistema.TIPO_TV_PAUSA
    )
    assertTrue(phoneMatches.isEmpty())
  }

  @Test
  fun sortearAnunciosCiclo_limits1To5PerMovieAndNeverRepeatsUntilAllPass() {
    assertEquals(1, PainelAdmin.MIN_ANUNCIOS_POR_FILME)
    assertEquals(5, PainelAdmin.MAX_ANUNCIOS_POR_FILME)
    val pool = (1..10).map { idx ->
      AnuncioSistema(
        id = "ad_$idx",
        ativo = true,
        tipo = AnuncioSistema.TIPO_PLAYER_VIDEO,
        titulo = "Anuncio $idx",
        mensagem = "Mensagem $idx",
        imagemUrl = "https://cdn.example.com/ad_$idx.jpg"
      )
    }
    val poolIds = pool.mapTo(HashSet()) { it.id }
    val rng = kotlin.random.Random(42)

    val dur90MinMs = 90L * 60_000L
    val qtds90Min = (1..25).map {
      PainelAdmin.sortearQuantidadeAnunciosFilme(pool.size, dur90MinMs, rng)
    }
    assertTrue(qtds90Min.all { it in 1..5 })
    assertTrue(qtds90Min.toSet().size >= 3) // varia entre 1 e 5

    // Simula varios filmes consecutivos: nenhum anuncio repete ate todos os 10 passarem
    var jaExibidos = emptySet<String>()
    val vistosNaRodada = mutableSetOf<String>()
    var completouRodada = false
    for (filme in 1..6) {
      val qtd = PainelAdmin.sortearQuantidadeAnunciosFilme(pool.size, dur90MinMs, rng)
      val escolhidos = PainelAdmin.sortearAnunciosCiclo(
        ativos = pool,
        jaExibidosIds = jaExibidos,
        maxPorFilme = qtd,
        random = rng
      )
      assertEquals(qtd, escolhidos.size)
      assertEquals(qtd, escolhidos.map { it.id }.toSet().size) // nunca repete no mesmo filme

      for (ad in escolhidos) {
        if (!completouRodada) {
          assertTrue("Ad repetido antes de passar todos: ${ad.id}", ad.id !in vistosNaRodada)
          vistosNaRodada.add(ad.id)
          if (vistosNaRodada.size == pool.size) completouRodada = true
        }
        jaExibidos = PainelAdmin.registrarAnuncioExibidoCiclo(ad.id, poolIds, jaExibidos)
      }
    }
    assertTrue(completouRodada)
    assertEquals(poolIds, vistosNaRodada)
  }

  @Test
  fun gerarTemposAleatoriosFilmeSeg_spreadsBreaksRandomlyWithinMovieDuration() {
    val rng = kotlin.random.Random(99)
    val dur90MinMs = 90L * 60_000L // 5400s
    val tempos = PainelAdmin.gerarTemposAleatoriosFilmeSeg(5, dur90MinMs, rng)
    assertEquals(5, tempos.size)
    assertEquals(tempos.sorted(), tempos)
    assertTrue(tempos.first() >= 180L)
    assertTrue(tempos.last() <= 5400L - 120L)
    // Os intervalos nao sao fixos iguais entre si
    val gaps = tempos.zipWithNext { a, b -> b - a }
    assertTrue(gaps.all { it >= 90L })
    assertTrue(gaps.toSet().size > 1)

    // Mesmo para video de 2h, todos os tempos ficam dentro da janela segura
    val dur120MinMs = 120L * 60_000L
    val tempos2h = PainelAdmin.gerarTemposAleatoriosFilmeSeg(4, dur120MinMs, rng)
    assertEquals(4, tempos2h.size)
    assertTrue(tempos2h.first() >= 180L && tempos2h.last() <= 7200L - 120L)

    // Sanitizacao sempre habilita intervaloAleatorio para player_video
    val sanitizado = PainelAdmin.validarESanitizarAnuncio(
      AnuncioSistema(
        id = "ad_rand",
        tipo = AnuncioSistema.TIPO_PLAYER_VIDEO,
        titulo = "Random",
        mensagem = "Msg",
        imagemUrl = "https://cdn.example.com/ad.png"
      )
    ).getOrThrow()
    assertTrue(sanitizado.intervaloAleatorio)
    val map = PainelAdmin.anuncioParaFirestoreMap(sanitizado)
    assertEquals(true, map["intervaloAleatorio"])
  }
}
