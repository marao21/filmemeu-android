package com.filmemeu.app.data

import android.content.Context
import com.filmemeu.app.net.Http
import com.filmemeu.app.net.HttpErro
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Onde a pessoa parou, na CONTA e por PERFIL (TV, Android e Web).
 *
 * Usa a tabela `progresso` do Supabase filtrada por `perfil_id`, renovando
 * automaticamente a sessao se o token expirar (HTTP 401) e sincronizando com
 * `Guardados` para manter Minha MovFlix e o ponto de retomada das series iguais
 * em todos os aparelhos logados no mesmo perfil.
 */
object Progresso {

  private val JSON = "application/json; charset=utf-8".toMediaType()
  private const val IMG_POSTER = "https://image.tmdb.org/t/p/w342"
  private const val IMG_BACKDROP = "https://image.tmdb.org/t/p/w1280"

  /** Quantos titulos puxamos do perfil na nuvem. */
  private const val QUANTOS = 40

  private const val COLUNAS =
    "tmdb_id,kind,titulo,poster,backdrop,temporada,episodio,segundo,duracao,terminou,visto_em"

  /** Cache da chave de conflito aceita pela tabela `progresso` no Supabase. */
  @Volatile
  private var conflitoPreferido = "perfil_id,tmdb_id,kind"

  private fun normalizarImagem(valor: String?, prefixo: String): String? {
    val limpo = valor?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    return when {
      limpo.startsWith("http://", ignoreCase = true) ||
        limpo.startsWith("https://", ignoreCase = true) -> limpo
      limpo.startsWith("/") -> prefixo + limpo
      else -> "$prefixo/$limpo"
    }
  }

  private suspend fun <T> comRenovacao(ctx: Context?, bloco: suspend () -> T): T {
    return try {
      bloco()
    } catch (e: HttpErro) {
      if (e.codigo == 401 && ctx != null && Conta.renovar(ctx)) {
        bloco()
      } else {
        throw e
      }
    }
  }

  private fun analisarLista(arr: JSONArray): List<Marca> {
    val saida = ArrayList<Marca>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val tipo = Tipo.de(o.optString("kind"))
      val terminou = o.optBoolean("terminou", false)
      if (terminou && tipo == Tipo.FILME) continue
      val tmdbId = o.optInt("tmdb_id", 0)
      if (tmdbId <= 0) continue

      val segundo = o.optLong("segundo", 0L).coerceAtLeast(0L)
      val duracaoSeg = o.optLong("duracao", 0L).coerceAtLeast(0L)
      saida.add(
        Marca(
          tipo = tipo,
          id = tmdbId,
          titulo = o.optString("titulo").ifBlank { "Sem nome" },
          cartaz = normalizarImagem(o.optString("poster"), IMG_POSTER),
          temporada = o.optInt("temporada", 1).coerceAtLeast(1),
          episodio = o.optInt("episodio", 1).coerceAtLeast(1),
          // O site conta em segundos; o player daqui, em milesimos.
          posicao = segundo * 1000L,
          duracao = duracaoSeg * 1000L,
          quando = instante(o.optString("visto_em")),
          fundo = normalizarImagem(o.optString("backdrop"), IMG_BACKDROP),
          terminou = terminou
        )
      )
    }
    return saida
  }

  /**
   * Busca na conta o historico do perfil atual, do mais recente para o mais antigo.
   */
  suspend fun listar(ctx: Context? = null): List<Marca> {
    val perfilAtual = Conta.perfil ?: return emptyList()
    val perfilId = perfilAtual.id
    if (perfilId.isBlank() || !Conta.entrou) return emptyList()

    val urlPerfil = Conta.base + "/rest/v1/progresso?select=" + COLUNAS +
      "&perfil_id=eq." + perfilId +
      "&order=visto_em.desc&limit=" + QUANTOS

    val arrPerfil = comRenovacao(ctx) { Http.lista(urlPerfil, Conta.cabecalhosDaConta()) }
    val listaPerfil = analisarLista(arrPerfil)
    if (listaPerfil.isNotEmpty()) return listaPerfil

    // Compatibilidade com contas antigas que gravaram progresso sem perfil_id (apenas perfil adulto).
    val dono = Conta.usuarioId
    if (!perfilAtual.infantil && !dono.isNullOrBlank()) {
      val urlLegado = Conta.base + "/rest/v1/progresso?select=" + COLUNAS +
        "&user_id=eq." + dono +
        "&perfil_id=is.null" +
        "&order=visto_em.desc&limit=" + QUANTOS
      val arrLegado = runCatching {
        comRenovacao(ctx) { Http.lista(urlLegado, Conta.cabecalhosDaConta()) }
      }.getOrNull()
      if (arrLegado != null) {
        return analisarLista(arrLegado)
      }
    }

    return emptyList()
  }

  /**
   * Sincroniza o perfil atual com o Supabase e devolve a lista mesclada de "Continuar assistindo".
   */
  suspend fun sincronizar(ctx: Context): List<Marca> {
    val deLa = try {
      listar(ctx)
    } catch (_: Exception) {
      emptyList()
    }
    if (deLa.isNotEmpty()) {
      Guardados.absorver(ctx, deLa)
    }
    return Guardados.continuar(ctx)
  }

  /**
   * Busca diretamente na nuvem o progresso mais recente de um titulo especifico
   * para o perfil atual (garantindo retomada instantanea ao trocar de aparelho).
   */
  suspend fun buscarTitulo(ctx: Context?, tipo: Tipo, id: Int): Marca? {
    val perfilAtual = Conta.perfil ?: return null
    val perfilId = perfilAtual.id
    if (perfilId.isBlank() || !Conta.entrou || id <= 0) return null

    val urlPerfil = Conta.base + "/rest/v1/progresso?select=" + COLUNAS +
      "&perfil_id=eq." + perfilId +
      "&tmdb_id=eq." + id +
      "&kind=eq." + tipo.chave +
      "&order=visto_em.desc&limit=1"

    val achado = runCatching {
      val arr = comRenovacao(ctx) { Http.lista(urlPerfil, Conta.cabecalhosDaConta()) }
      analisarLista(arr).firstOrNull()
    }.getOrNull()

    val resultado = achado ?: run {
      val dono = Conta.usuarioId
      if (!perfilAtual.infantil && !dono.isNullOrBlank()) {
        val urlLegado = Conta.base + "/rest/v1/progresso?select=" + COLUNAS +
          "&user_id=eq." + dono +
          "&perfil_id=is.null&tmdb_id=eq." + id +
          "&kind=eq." + tipo.chave +
          "&order=visto_em.desc&limit=1"
        runCatching {
          val arr = comRenovacao(ctx) { Http.lista(urlLegado, Conta.cabecalhosDaConta()) }
          analisarLista(arr).firstOrNull()
        }.getOrNull()
      } else {
        null
      }
    }

    if (resultado != null && ctx != null) {
      Guardados.absorver(ctx, listOf(resultado))
    }
    return resultado
  }

  /**
   * Manda para a conta onde o perfil atual parou.
   */
  suspend fun guardar(ctx: Context?, marca: Marca, terminou: Boolean) {
    val dono = Conta.usuarioId ?: return
    val perfil = Conta.perfil?.id ?: return
    if (!Conta.entrou) return

    val linha = JSONObject()
      .put("user_id", dono)
      .put("perfil_id", perfil)
      .put("tmdb_id", marca.id)
      .put("kind", marca.tipo.chave)
      .put("titulo", marca.titulo)
      .put("poster", marca.cartaz ?: JSONObject.NULL)
      .put("backdrop", marca.fundo ?: JSONObject.NULL)
      .put("temporada", if (marca.tipo.ehSerie) marca.temporada else JSONObject.NULL)
      .put("episodio", if (marca.tipo.ehSerie) marca.episodio else JSONObject.NULL)
      .put("segundo", Math.round(marca.posicao / 1000.0))
      .put("duracao", if (marca.duracao > 0) Math.round(marca.duracao / 1000.0) else JSONObject.NULL)
      .put("terminou", terminou)
      .put("visto_em", agoraEmTexto())

    val corpoStr = linha.toString()

    suspend fun enviarComConflito(conflito: String) {
      comRenovacao(ctx) {
        Http.enviar(
          Conta.base + "/rest/v1/progresso?on_conflict=" + conflito,
          corpoStr.toRequestBody(JSON),
          Conta.cabecalhosDaConta() +
            ("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
      }
    }

    val principal = conflitoPreferido
    val alternativo = if (principal == "perfil_id,tmdb_id,kind") {
      "user_id,tmdb_id,kind"
    } else {
      "perfil_id,tmdb_id,kind"
    }

    try {
      enviarComConflito(principal)
    } catch (e: HttpErro) {
      if (e.codigo == 400) {
        enviarComConflito(alternativo)
        conflitoPreferido = alternativo
      } else {
        throw e
      }
    }
  }

  /** Remove um titulo de "Continuar assistindo" tambem na nuvem para este perfil. */
  suspend fun apagar(ctx: Context?, tipo: Tipo, id: Int) {
    val perfilAtual = Conta.perfil ?: return
    val perfil = perfilAtual.id
    if (!Conta.entrou) return
    val url = Conta.base + "/rest/v1/progresso?perfil_id=eq." + perfil +
      "&tmdb_id=eq." + id +
      "&kind=eq." + tipo.chave
    runCatching {
      comRenovacao(ctx) {
        Http.enviar(
          url,
          "".toRequestBody(JSON),
          Conta.cabecalhosDaConta() + ("Prefer" to "return=minimal"),
          "DELETE"
        )
      }
    }
    val dono = Conta.usuarioId
    if (!perfilAtual.infantil && !dono.isNullOrBlank()) {
      val urlLegado = Conta.base + "/rest/v1/progresso?user_id=eq." + dono +
        "&perfil_id=is.null&tmdb_id=eq." + id +
        "&kind=eq." + tipo.chave
      runCatching {
        comRenovacao(ctx) {
          Http.enviar(
            urlLegado,
            "".toRequestBody(JSON),
            Conta.cabecalhosDaConta() + ("Prefer" to "return=minimal"),
            "DELETE"
          )
        }
      }
    }
  }

  /* ----- datas ----- */

  private fun instante(texto: String?): Long {
    if (texto.isNullOrEmpty()) return 0L
    return try {
      val limpo = texto.substringBefore('.').substringBefore('+').trimEnd('Z')
      val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
      f.timeZone = java.util.TimeZone.getTimeZone("UTC")
      f.parse(limpo)?.time ?: 0L
    } catch (_: Exception) {
      0L
    }
  }

  private fun agoraEmTexto(): String {
    val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
    f.timeZone = java.util.TimeZone.getTimeZone("UTC")
    return f.format(java.util.Date())
  }
}
