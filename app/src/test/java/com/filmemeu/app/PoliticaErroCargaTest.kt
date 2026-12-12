package com.filmemeu.app

import androidx.media3.common.C
import com.filmemeu.app.data.Fontes
import com.filmemeu.app.net.Http
import com.filmemeu.app.player.PoliticaErroCarga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliticaErroCargaTest {

  @Test
  fun politicaErroCarga_falhaImediatamenteEm403_404_e_504AoVivo() {
    val politica = PoliticaErroCarga(aoVivoProvider = { true })
    assertEquals(1, politica.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))

    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(403, aoVivo = true, errorCount = 1))
    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(404, aoVivo = true, errorCount = 1))
    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(504, aoVivo = true, errorCount = 1))
  }

  @Test
  fun politicaErroCarga_vodFalhaRapidoEm403_404_ePermiteUmaTentativaEm504() {
    val politica = PoliticaErroCarga(aoVivoProvider = { false })
    assertEquals(2, politica.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))

    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(403, aoVivo = false, errorCount = 1))
    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(404, aoVivo = false, errorCount = 1))
    assertEquals(400L, PoliticaErroCarga.atrasoParaCodigoHttp(504, aoVivo = false, errorCount = 1))
    assertEquals(C.TIME_UNSET, PoliticaErroCarga.atrasoParaCodigoHttp(504, aoVivo = false, errorCount = 2))
    assertNull(PoliticaErroCarga.atrasoParaCodigoHttp(408, aoVivo = false, errorCount = 1))
  }

  @Test
  fun cabecalhosVideo_sanitizaCaracteresDeControle() {
    val cab = Http.cabecalhosVideo("https://site.example.com/player\r\nEvil:1", "VLC\n/3.0")
    assertFalse(cab["Referer"].orEmpty().contains("\n"))
    assertFalse(cab["Referer"].orEmpty().contains("\r"))
    assertFalse(cab["User-Agent"].orEmpty().contains("\n"))
    assertEquals("https://site.example.com", cab["Origin"])
  }

  @Test
  fun primeiroSegmentoHls_encontraMapaOuSegmento() {
    val playlistTs = """
      #EXTM3U
      #EXT-X-TARGETDURATION:6
      #EXTINF:6.0,
      seg001.ts
      #EXTINF:6.0,
      seg002.ts
    """.trimIndent()
    assertEquals("seg001.ts", Fontes.primeiroSegmentoHls(playlistTs))

    val playlistFmp4 = """
      #EXTM3U
      #EXT-X-MAP:URI="init.mp4"
      #EXTINF:4.0,
      chunk1.m4s
    """.trimIndent()
    assertEquals("init.mp4", Fontes.primeiroSegmentoHls(playlistFmp4))
    assertTrue(Fontes.primeiroSegmentoHls("#EXTM3U\n") == null)
  }
}
