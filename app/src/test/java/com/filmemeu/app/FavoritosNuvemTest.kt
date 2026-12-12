package com.filmemeu.app

import com.filmemeu.app.data.CanalTv
import com.filmemeu.app.data.EstadoFavoritosTv
import com.filmemeu.app.data.FavoritosNuvem
import com.filmemeu.app.data.Iptv
import com.filmemeu.app.data.Item
import com.filmemeu.app.data.Tipo
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritosNuvemTest {

  @Test
  fun docIdsSatisfazemRegraFirestore() {
    val favId = FavoritosNuvem.docIdFavorito("principal", Tipo.SERIE, 1396)
    assertEquals("principal_serie_1396", favId)
    assertTrue(FavoritosNuvem.idValidoFirestore(favId))

    val tvId = FavoritosNuvem.docIdFavoritoTv("principal", "https://exemplo.com/live/globo.m3u8")
    assertTrue(FavoritosNuvem.idValidoFirestore(tvId))
    assertEquals(tvId, FavoritosNuvem.docIdFavoritoTv("principal", "https://exemplo.com/live/globo.m3u8"))
  }

  @Test
  fun payloadFavoritoOmiteCamposInvalidosOuVazios() {
    val itemSuja = Item(
      id = 550,
      tipo = Tipo.FILME,
      titulo = "  Clube da Luta  ",
      ano = 0, // fora de 1800..2200 -> deve ser omitido
      nota = 12.5, // fora de 0..10 -> deve ser omitida
      cartaz = "   ", // vazio -> deve ser omitido
      fundo = "null", // literal null -> deve ser omitido
      sinopse = ""
    )

    val createPayload = FavoritosNuvem.criarPayloadFavorito(
      uid = "user123",
      perfilId = "principal",
      item = itemSuja,
      salvoEmMs = 1700000000000L,
      paraAtualizar = false
    )

    assertEquals("user123", createPayload["userId"])
    assertEquals("principal", createPayload["perfilId"])
    assertEquals(550, createPayload["tmdbId"])
    assertEquals("filme", createPayload["kind"])
    assertEquals("Clube da Luta", createPayload["titulo"])
    assertFalse(createPayload.containsKey("ano"))
    assertFalse(createPayload.containsKey("nota"))
    assertFalse(createPayload.containsKey("poster"))
    assertFalse(createPayload.containsKey("backdrop"))
    assertFalse(createPayload.containsKey("sinopse"))
    assertTrue(createPayload["createdAt"] is FieldValue)
    assertTrue(createPayload["updatedAt"] is FieldValue)

    val updatePayload = FavoritosNuvem.criarPayloadFavorito(
      uid = "user123",
      perfilId = "principal",
      item = itemSuja.copy(ano = 1999, nota = 8.4),
      salvoEmMs = 1700000005000L,
      paraAtualizar = true
    )

    assertFalse(updatePayload.containsKey("userId"))
    assertFalse(updatePayload.containsKey("perfilId"))
    assertFalse(updatePayload.containsKey("tmdbId"))
    assertFalse(updatePayload.containsKey("kind"))
    assertFalse(updatePayload.containsKey("createdAt"))
    assertEquals(1999, updatePayload["ano"])
    assertEquals(8.4, updatePayload["nota"])
  }

  @Test
  fun normalizarUrlTvEPayloadRespeitamRegras() {
    assertEquals("https://cdn.site/live.m3u8", FavoritosNuvem.normalizarUrlTv("  HTTPS://cdn.site/live.m3u8 "))
    assertNull(FavoritosNuvem.normalizarUrlTv("rtmp://stream.site/live"))
    assertNull(FavoritosNuvem.normalizarUrlTv("http://"))

    val payloadCreate = FavoritosNuvem.criarPayloadFavoritoTv(
      uid = "uid1",
      perfilId = "principal",
      urlNormalizada = "https://cdn.site/live.m3u8",
      nome = "   ",
      salvoEmMs = 123456L,
      paraAtualizar = false
    )
    assertFalse(payloadCreate.containsKey("nome"))
    assertEquals("https://cdn.site/live.m3u8", payloadCreate["url"])

    val payloadUpdate = FavoritosNuvem.criarPayloadFavoritoTv(
      uid = "uid1",
      perfilId = "principal",
      urlNormalizada = "https://cdn.site/live.m3u8",
      nome = "TV Brasil",
      salvoEmMs = 123457L,
      paraAtualizar = true
    )
    assertFalse(payloadUpdate.containsKey("url"))
    assertFalse(payloadUpdate.containsKey("userId"))
    assertEquals("TV Brasil", payloadUpdate["nome"])
  }

  @Test
  fun canalEhFavoritoCasaPorUrlOuNomeNormalizadoEntreListas() {
    val estado = EstadoFavoritosTv(
      urls = setOf("https://lista1.example/tvbrasil.m3u8"),
      nomesChave = setOf(Iptv.normalizarChaveNome("TV Brasil"))
    )

    val canalMesmoNomeOutraUrl = CanalTv(
      id = "tvb2",
      nome = "TV Brasil",
      logo = null,
      categoria = "Geral",
      url = "https://lista2.example/outro-link.m3u8"
    )
    val canalOutroNome = CanalTv(
      id = "sbt",
      nome = "SBT",
      logo = null,
      categoria = "Geral",
      url = "https://lista2.example/sbt.m3u8"
    )

    assertTrue(Iptv.canalEhFavorito(canalMesmoNomeOutraUrl, estado))
    assertFalse(Iptv.canalEhFavorito(canalOutroNome, estado))
  }
}
