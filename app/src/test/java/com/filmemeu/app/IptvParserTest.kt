package com.filmemeu.app

import com.filmemeu.app.data.Iptv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

class IptvParserTest {

  @Test
  fun parseM3u_agrupaLinksRepetidosDoMesmoCanalSemMisturarNumerados() {
    val m3u = """
      \uFEFF#EXTM3U
      #EXTINF:-1 tvg-id="Globo.br@SD" tvg-logo="https://img/globo.png" group-title="General",Rede Globo (720p)
      http://link1.example.com/globo.m3u8
      #EXTINF:-1 tvg-id="Globo.br@HD" group-title="General",Rede Globo [1080p] [Geo-blocked]
      https://link2.example.com/globo.m3u8
      #EXTINF:-1,Rede Globo - Backup
      https://link3.example.com/globo_alt.m3u8
      #EXTINF:-1,Rede Globo (818p)
      http://link4.example.com/live.ts
      #EXTINF:-1 group-title="Sports",SporTV
      https://sportv1.example.com/live.m3u8
      #EXTINF:-1 group-title="Sports",SporTV 2 HD
      https://sportv2.example.com/live.m3u8
      #EXTINF:-1 group-title="Sports",SporTV 3 (720p)
      https://sportv3.example.com/live.m3u8
      #EXTINF:-1 tvg-name="Canal, Extra",Canal, Extra (HD)
      #EXTGRP:News
      https://extra.example.com/news.m3u8
    """.trimIndent().replace("\\uFEFF", "\uFEFF")

    val canais = Iptv.parseM3u(BufferedReader(StringReader(m3u)))

    assertEquals(5, canais.size)

    val globo = canais.first { it.nome == "Rede Globo" }
    assertEquals(4, globo.alternativas.size)
    assertTrue(globo.url.startsWith("https://"))
    assertEquals("https://img/globo.png", globo.logo)

    assertTrue(canais.any { it.nome == "SporTV" })
    assertTrue(canais.any { it.nome == "SporTV 2" })
    assertTrue(canais.any { it.nome == "SporTV 3" })

    val extra = canais.first { it.nome == "Canal, Extra" }
    assertEquals("Notícias", extra.categoria)
  }

  @Test
  fun parseM3u_aceitaMaisDe2000Canais() {
    val sb = StringBuilder("#EXTM3U\n")
    for (i in 1..2500) {
      sb.append("#EXTINF:-1,Canal Teste $i\n")
      sb.append("https://stream.example.com/ch$i.m3u8\n")
    }
    val canais = Iptv.parseM3u(BufferedReader(StringReader(sb.toString())))
    assertEquals(2500, canais.size)
  }

  @Test
  fun parseM3u_separaOpcoesPipeRefererEUserAgentDaUrl() {
    val m3u = """
      #EXTM3U
      #EXTINF:-1 group-title="General",TV Cultura
      https://cdn.example.com/live/master.m3u8|Referer=https%3A%2F%2Fplayer.example.com%2F&User-Agent=VLC%2F3.0.20
    """.trimIndent()

    val canais = Iptv.parseM3u(BufferedReader(StringReader(m3u)))
    assertEquals(1, canais.size)
    val c = canais.first()
    assertEquals("https://cdn.example.com/live/master.m3u8", c.url)
    assertEquals("https://player.example.com/", c.referer)
    assertEquals("VLC/3.0.20", c.userAgent)
  }
}
