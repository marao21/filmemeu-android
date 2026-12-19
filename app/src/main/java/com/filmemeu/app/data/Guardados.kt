package com.filmemeu.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * O que fica no aparelho: onde parou, a Minha MovFlix e as fontes.
 *
 * No site isto vivia no localStorage do navegador. Aqui e um arquivo de
 * preferencias do proprio Android, por perfil, para que o que uma pessoa
 * da casa deixou pela metade nao apareca na tela da outra.
 */
object Guardados {

  private fun prefs(ctx: Context) =
    ctx.getSharedPreferences("guardados", Context.MODE_PRIVATE)

  /** Cada perfil tem a sua gaveta. */
  private fun gaveta(nome: String): String {
    val p = Conta.perfil?.id ?: "sozinho"
    return nome + ":" + p
  }

  /* ----- continuar assistindo ----- */

  private fun marcaDe(o: JSONObject) = Marca(
    tipo = Tipo.de(o.optString("tipo")),
    id = o.optInt("id"),
    titulo = o.optString("titulo"),
    cartaz = o.optString("cartaz").takeIf { it.isNotEmpty() && it != "null" },
    temporada = o.optInt("temporada", 1).coerceAtLeast(1),
    episodio = o.optInt("episodio", 1).coerceAtLeast(1),
    posicao = o.optLong("posicao"),
    duracao = o.optLong("duracao"),
    quando = o.optLong("quando"),
    fundo = o.optString("fundo").takeIf { it.isNotEmpty() && it != "null" },
    terminou = o.optBoolean("terminou", false)
  )

  private fun jsonDe(m: Marca) = JSONObject()
    .put("tipo", m.tipo.chave)
    .put("id", m.id)
    .put("titulo", m.titulo)
    .put("cartaz", m.cartaz ?: "")
    .put("fundo", m.fundo ?: "")
    .put("temporada", m.temporada)
    .put("episodio", m.episodio)
    .put("posicao", m.posicao)
    .put("duracao", m.duracao)
    .put("quando", m.quando)
    .put("terminou", m.terminou)

  fun continuar(ctx: Context): List<Marca> {
    val cru = prefs(ctx).getString(gaveta("continuar"), null) ?: return emptyList()
    return try {
      val arr = JSONArray(cru)
      val saida = ArrayList<Marca>(arr.length())
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        saida.add(marcaDe(o))
      }
      saida.sortedByDescending { it.quando }
    } catch (_: Exception) {
      emptyList()
    }
  }

  /** Ponto de retomada de uma serie (temporada, episodio e posicao em ms). */
  data class ParadaSerie(
    val temporada: Int,
    val episodio: Int,
    val posicao: Long,
    val fracao: Float
  )

  private fun chaveMapaEpisodios(tipo: Tipo, id: Int): String =
    gaveta("ep_prog:${tipo.chave}:$id")

  private fun chaveUltimoEpisodio(tipo: Tipo, id: Int): String =
    gaveta("ep_ultimo:${tipo.chave}:$id")

  private fun lerMapaEpisodios(ctx: Context, tipo: Tipo, id: Int): JSONObject {
    val cru = prefs(ctx).getString(chaveMapaEpisodios(tipo, id), null) ?: return JSONObject()
    return try {
      JSONObject(cru)
    } catch (_: Exception) {
      JSONObject()
    }
  }

  private fun registrarEpisodio(ctx: Context, marca: Marca, vindoDaNuvem: Boolean = false) {
    if (!marca.tipo.ehSerie) return
    val fracao = marca.fracao
    val concluido = marca.terminou || fracao >= 0.90f
    val temSinalValido = concluido ||
      (marca.duracao > 0L && (marca.posicao >= 1_000L || fracao >= 0.01f)) ||
      (vindoDaNuvem && (marca.posicao > 0L || marca.temporada > 1 || marca.episodio > 1))
    if (!temSinalValido) return

    val mapa = lerMapaEpisodios(ctx, marca.tipo, marca.id)
    val chave = "${marca.temporada}:${marca.episodio}"
    val anterior = mapa.optJSONObject(chave)
    val fracaoAnterior = anterior?.optDouble("fracao", 0.0)?.toFloat() ?: 0f
    val fracaoSalva = when {
      concluido -> 1f
      fracaoAnterior >= 0.99f -> 1f
      fracao > 0f -> fracao.coerceIn(0f, 1f)
      else -> fracaoAnterior
    }
    mapa.put(
      chave,
      JSONObject()
        .put("posicao", if (concluido && marca.duracao > 0L) marca.duracao else marca.posicao)
        .put("duracao", marca.duracao)
        .put("fracao", fracaoSalva.toDouble())
        .put("quando", marca.quando)
    )

    val editor = prefs(ctx).edit()
      .putString(chaveMapaEpisodios(marca.tipo, marca.id), mapa.toString())

    // So sobrescreve o ponto mais recente se este registro for igual ou mais novo.
    val cruUltimo = prefs(ctx).getString(chaveUltimoEpisodio(marca.tipo, marca.id), null)
    val quandoAnterior = try {
      cruUltimo?.let { JSONObject(it).optLong("quando", 0L) } ?: 0L
    } catch (_: Exception) {
      0L
    }
    if (!vindoDaNuvem || cruUltimo == null || marca.quando >= quandoAnterior) {
      val ultimo = JSONObject()
        .put("temporada", marca.temporada)
        .put("episodio", marca.episodio)
        .put("posicao", marca.posicao)
        .put("duracao", marca.duracao)
        .put("fracao", (if (concluido) 1f else fracao).toDouble())
        .put("concluido", concluido)
        .put("quando", marca.quando)
      editor.putString(chaveUltimoEpisodio(marca.tipo, marca.id), ultimo.toString())
    }

    editor.apply()
  }

  private fun chavePosicaoFilme(tipo: Tipo, id: Int): String =
    gaveta("filme_pos:${tipo.chave}:$id")

  private fun salvarPosicaoFilme(ctx: Context, marca: Marca) {
    if (marca.tipo.ehSerie) return
    val ed = prefs(ctx).edit()
    val fracao = marca.fracao
    if (marca.terminou || fracao >= 0.95f) {
      ed.remove(chavePosicaoFilme(marca.tipo, marca.id))
    } else if (marca.posicao >= 1_000L) {
      val obj = JSONObject()
        .put("posicao", marca.posicao)
        .put("duracao", marca.duracao)
        .put("quando", marca.quando)
      ed.putString(chavePosicaoFilme(marca.tipo, marca.id), obj.toString())
    }
    ed.apply()
  }

  private fun chaveSerieFinalizada(tipo: Tipo, id: Int): String =
    gaveta("serie_finalizada:${tipo.chave}:$id")

  private data class SerieFinalizadaInfo(
    val temporada: Int,
    val episodio: Int,
    val quando: Long
  )

  private fun lerSerieFinalizada(ctx: Context, tipo: Tipo, id: Int): SerieFinalizadaInfo? {
    val cru = prefs(ctx).getString(chaveSerieFinalizada(tipo, id), null) ?: return null
    return try {
      val o = JSONObject(cru)
      SerieFinalizadaInfo(
        temporada = o.optInt("temporada", 1).coerceAtLeast(1),
        episodio = o.optInt("episodio", 1).coerceAtLeast(1),
        quando = o.optLong("quando", 0L)
      )
    } catch (_: Exception) {
      null
    }
  }

  internal fun ehUltimoEpisodioSerie(
    temporada: Int,
    episodio: Int,
    temporadas: List<Temporada>
  ): Boolean {
    if (temporadas.isEmpty()) return false
    if (temporadas.any { it.numero > temporada }) return false
    val tempAtual = temporadas.firstOrNull { it.numero == temporada } ?: return false
    return tempAtual.episodios > 0 && episodio >= tempAtual.episodios
  }

  internal fun deveExibirEmContinuar(
    marca: Marca,
    serieFinalizada: Boolean = false
  ): Boolean {
    val fracao = marca.fracao
    return if (marca.tipo.ehSerie) {
      !serieFinalizada && (marca.posicao >= 1_000L || fracao >= 0.01f || marca.terminou)
    } else {
      marca.posicao >= 1_000L && fracao < 0.95f && !marca.terminou
    }
  }

  internal fun deveIgnorarPorFinalizacao(
    m: Marca,
    finalizadaTemporada: Int,
    finalizadaEpisodio: Int,
    finalizadaQuando: Long
  ): Boolean {
    if (!m.tipo.ehSerie) return false
    if (m.temporada == finalizadaTemporada && m.episodio == finalizadaEpisodio) {
      return (m.terminou || m.fracao >= 0.90f) || m.quando <= finalizadaQuando
    }
    return m.quando <= finalizadaQuando
  }

  private fun foiIgnoradaPorFinalizacao(ctx: Context, m: Marca): Boolean {
    val fin = lerSerieFinalizada(ctx, m.tipo, m.id) ?: return false
    return deveIgnorarPorFinalizacao(m, fin.temporada, fin.episodio, fin.quando)
  }

  fun marcarSerieFinalizada(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporada: Int,
    episodio: Int,
    quando: Long = System.currentTimeMillis()
  ) {
    if (!tipo.ehSerie || id <= 0) return
    val payload = JSONObject()
      .put("temporada", temporada.coerceAtLeast(1))
      .put("episodio", episodio.coerceAtLeast(1))
      .put("quando", quando)
    val lista = continuar(ctx).toMutableList()
    val mudou = lista.removeAll { it.tipo == tipo && it.id == id }
    val ed = prefs(ctx).edit()
      .putString(chaveSerieFinalizada(tipo, id), payload.toString())
    if (mudou) {
      val arr = JSONArray()
      lista.take(30).forEach { arr.put(jsonDe(it)) }
      ed.putString(gaveta("continuar"), arr.toString())
    }
    ed.apply()
  }

  private fun limparSerieFinalizada(ctx: Context, tipo: Tipo, id: Int) {
    if (!tipo.ehSerie || id <= 0) return
    prefs(ctx).edit().remove(chaveSerieFinalizada(tipo, id)).apply()
  }

  /**
   * Guarda onde a pessoa parou, independente do tempo assistido (>= 1s).
   *
   * Terminado o filme (>= 95%), ele sai da fileira "Continuar assistindo".
   * Ja para series, o progresso de cada episodio fica guardado para exibir
   * a barra cheia nos episodios ja vistos; quando todos os episodios da serie
   * terminam ([serieFinalizada] = true), a serie tambem sai de "Continuar assistindo".
   */
  fun marcar(ctx: Context, marca: Marca, serieFinalizada: Boolean = false) {
    registrarEpisodio(ctx, marca, vindoDaNuvem = false)
    salvarPosicaoFilme(ctx, marca)

    if (marca.tipo.ehSerie && serieFinalizada) {
      marcarSerieFinalizada(
        ctx = ctx,
        tipo = marca.tipo,
        id = marca.id,
        temporada = marca.temporada,
        episodio = marca.episodio,
        quando = marca.quando
      )
      return
    }
    if (marca.tipo.ehSerie) {
      limparSerieFinalizada(ctx, marca.tipo, marca.id)
    }

    val lista = continuar(ctx).toMutableList()
    lista.removeAll { it.tipo == marca.tipo && it.id == marca.id }

    if (deveExibirEmContinuar(marca, serieFinalizada = false)) {
      lista.add(0, marca)
    }

    val arr = JSONArray()
    lista.take(30).forEach { arr.put(jsonDe(it)) }
    prefs(ctx).edit().putString(gaveta("continuar"), arr.toString()).apply()
  }

  /**
   * Traz para o aparelho o que a conta sabe sobre o perfil atual.
   *
   * Quem assistiu na TV ou no computador e abriu no Android (ou vice-versa)
   * recebe exatamente a mesma lista "Continuar assistindo" e o mesmo ponto
   * onde parou, mesclando pela data mais recente.
   */
  fun absorver(ctx: Context, deLa: List<Marca>) {
    if (deLa.isEmpty()) return

    val junto = LinkedHashMap<String, Marca>()
    continuar(ctx).forEach { m ->
      if (!foiIgnoradaPorFinalizacao(ctx, m)) {
        val chave = m.tipo.chave + ":" + m.id
        junto[chave] = m
      }
    }
    deLa.sortedBy { it.quando }.forEach { m ->
      if (m.tipo.ehSerie) registrarEpisodio(ctx, m, vindoDaNuvem = true)
      val chave = m.tipo.chave + ":" + m.id
      if (foiIgnoradaPorFinalizacao(ctx, m)) {
        junto.remove(chave)
      } else {
        if (m.tipo.ehSerie) limparSerieFinalizada(ctx, m.tipo, m.id)
        val tinha = junto[chave]
        if (tinha == null || m.quando >= tinha.quando) {
          // Preserva capa/fundo locais caso o registro remoto tenha vindo sem eles.
          val mesclada = m.copy(
            cartaz = m.cartaz ?: tinha?.cartaz,
            fundo = m.fundo ?: tinha?.fundo
          )
          junto[chave] = mesclada
          if (!mesclada.tipo.ehSerie) salvarPosicaoFilme(ctx, mesclada)
        }
      }
    }

    val arr = JSONArray()
    junto.values.sortedByDescending { it.quando }.take(30).forEach { arr.put(jsonDe(it)) }
    prefs(ctx).edit().putString(gaveta("continuar"), arr.toString()).apply()
  }

  /**
   * Retorna onde a pessoa parou na serie (ex: Temporada 2: E3).
   * Se o ultimo episodio foi concluido (>= 90%), avanca automaticamente para o proximo.
   */
  fun ondeParouSerie(
    ctx: Context,
    tipo: Tipo,
    id: Int,
    temporadas: List<Temporada> = emptyList()
  ): ParadaSerie {
    val cruUltimo = prefs(ctx).getString(chaveUltimoEpisodio(tipo, id), null)
    if (cruUltimo != null) {
      try {
        val o = JSONObject(cruUltimo)
        val t = o.optInt("temporada", 1).coerceAtLeast(1)
        val e = o.optInt("episodio", 1).coerceAtLeast(1)
        val pos = o.optLong("posicao", 0L)
        val fracao = o.optDouble("fracao", 0.0).toFloat()
        val concluido = o.optBoolean("concluido", fracao >= 0.90f)
        if (!concluido) {
          return ParadaSerie(t, e, pos, fracao)
        }
        // Avanca para o proximo episodio ou proxima temporada quando concluiu o anterior.
        val tempInfo = temporadas.firstOrNull { it.numero == t }
        if (tempInfo != null && e < tempInfo.episodios) {
          return ParadaSerie(t, e + 1, 0L, 0f)
        }
        val proxTemp = temporadas.firstOrNull { it.numero > t }
        if (proxTemp != null) {
          return ParadaSerie(proxTemp.numero, 1, 0L, 0f)
        }
        return ParadaSerie(t, e, 0L, 1f)
      } catch (_: Exception) {
      }
    }

    val m = continuar(ctx).firstOrNull { it.tipo == tipo && it.id == id }
    if (m != null) {
      return ParadaSerie(
        temporada = m.temporada.coerceAtLeast(1),
        episodio = m.episodio.coerceAtLeast(1),
        posicao = m.posicao,
        fracao = m.fracao
      )
    }

    val primeiraTemp = temporadas.firstOrNull()?.numero ?: 1
    return ParadaSerie(primeiraTemp, 1, 0L, 0f)
  }

  /**
   * Fracao assistida de um episodio especifico (0f = nao visto, 0..1 = em andamento, 1f = barra cheia).
   * Episodios anteriores ao ponto onde a pessoa parou tambem exibem a barra cheia (1f).
   */
  fun progressoEpisodio(ctx: Context, tipo: Tipo, id: Int, temporada: Int, episodio: Int): Float {
    val mapa = lerMapaEpisodios(ctx, tipo, id)
    val registro = mapa.optJSONObject("$temporada:$episodio")
    if (registro != null) {
      val f = registro.optDouble("fracao", 0.0).toFloat()
      if (f >= 0.90f) return 1f
      if (f > 0f) return f.coerceIn(0f, 1f)
    }

    // Se a pessoa ja avancou para um episodio/temporada posterior, os anteriores mostram barra cheia.
    val parada = ondeParouSerie(ctx, tipo, id)
    val jaPassou = temporada < parada.temporada ||
      (temporada == parada.temporada && episodio < parada.episodio)
    if (jaPassou && (parada.temporada > 1 || parada.episodio > 1 || parada.posicao > 0L)) {
      return 1f
    }

    return 0f
  }

  /** Resumo em memoria do progresso de uma serie para evitar releitura de JSON por episodio no scroll. */
  data class ResumoSerie(
    val parada: ParadaSerie,
    private val progressoPorEp: Map<String, Float>,
    private val posicaoPorEp: Map<String, Long>,
    private val marcaContinuar: Marca?
  ) {
    fun progressoDe(temporada: Int, episodio: Int): Float {
      progressoPorEp["$temporada:$episodio"]?.let { return it }
      val jaPassou = temporada < parada.temporada ||
        (temporada == parada.temporada && episodio < parada.episodio)
      if (jaPassou && (parada.temporada > 1 || parada.episodio > 1 || parada.posicao > 0L)) {
        return 1f
      }
      return 0f
    }

    fun posicaoDe(temporada: Int, episodio: Int): Long {
      posicaoPorEp["$temporada:$episodio"]?.let { return it }
      val m = marcaContinuar
      if (m != null && m.temporada == temporada && m.episodio == episodio && m.posicao > 0L) {
        return m.posicao
      }
      return 0L
    }
  }

  fun lerResumoSerie(ctx: Context, tipo: Tipo, id: Int): ResumoSerie {
    val mapa = lerMapaEpisodios(ctx, tipo, id)
    val progressoMap = HashMap<String, Float>()
    val posicaoMap = HashMap<String, Long>()
    val chaves = mapa.keys()
    while (chaves.hasNext()) {
      val k = chaves.next()
      val reg = mapa.optJSONObject(k) ?: continue
      val f = reg.optDouble("fracao", 0.0).toFloat()
      when {
        f >= 0.90f -> {
          progressoMap[k] = 1f
          posicaoMap[k] = 0L
        }
        f > 0f -> {
          progressoMap[k] = f.coerceIn(0f, 1f)
          posicaoMap[k] = reg.optLong("posicao", 0L)
        }
        else -> {
          posicaoMap[k] = reg.optLong("posicao", 0L)
        }
      }
    }
    val marca = if (tipo.ehSerie) {
      continuar(ctx).firstOrNull { it.tipo == tipo && it.id == id }
    } else {
      null
    }
    val parada = ondeParouSerie(ctx, tipo, id)
    return ResumoSerie(
      parada = parada,
      progressoPorEp = progressoMap,
      posicaoPorEp = posicaoMap,
      marcaContinuar = marca
    )
  }

  fun posicaoDe(ctx: Context, tipo: Tipo, id: Int, temporada: Int, episodio: Int): Long {
    if (tipo.ehSerie) {
      val mapa = lerMapaEpisodios(ctx, tipo, id)
      val reg = mapa.optJSONObject("$temporada:$episodio")
      if (reg != null) {
        val f = reg.optDouble("fracao", 0.0).toFloat()
        return if (f >= 0.90f) 0L else reg.optLong("posicao", 0L)
      }
    }
    val m = continuar(ctx).firstOrNull {
      it.tipo == tipo && it.id == id &&
        (!tipo.ehSerie || (it.temporada == temporada && it.episodio == episodio))
    }
    if (m != null && m.posicao > 0L) return m.posicao

    if (!tipo.ehSerie) {
      val cru = prefs(ctx).getString(chavePosicaoFilme(tipo, id), null)
      if (cru != null) {
        try {
          return JSONObject(cru).optLong("posicao", 0L)
        } catch (_: Exception) {
        }
      }
    }
    return 0L
  }

  /** Timestamp (epoch ms) do ultimo salvamento local de um titulo, para desempate com a nuvem. */
  fun quandoSalvo(ctx: Context, tipo: Tipo, id: Int, temporada: Int, episodio: Int): Long {
    if (tipo.ehSerie) {
      val reg = lerMapaEpisodios(ctx, tipo, id).optJSONObject("$temporada:$episodio")
      if (reg != null) return reg.optLong("quando", 0L)
    }
    val m = continuar(ctx).firstOrNull {
      it.tipo == tipo && it.id == id &&
        (!tipo.ehSerie || (it.temporada == temporada && it.episodio == episodio))
    }
    if (m != null) return m.quando
    if (!tipo.ehSerie) {
      val cru = prefs(ctx).getString(chavePosicaoFilme(tipo, id), null)
      if (cru != null) {
        return try {
          JSONObject(cru).optLong("quando", 0L)
        } catch (_: Exception) {
          0L
        }
      }
    }
    return 0L
  }

  fun esquecer(ctx: Context, tipo: Tipo, id: Int) {
    val lista = continuar(ctx).toMutableList()
    lista.removeAll { it.tipo == tipo && it.id == id }
    val arr = JSONArray()
    lista.forEach { arr.put(jsonDe(it)) }
    prefs(ctx).edit()
      .putString(gaveta("continuar"), arr.toString())
      .remove(chavePosicaoFilme(tipo, id))
      .apply()
  }

  /* ----- Minha MovFlix ----- */

  private fun lerMinhaPorChave(ctx: Context, chave: String): List<Item> {
    val cru = prefs(ctx).getString(chave, null) ?: return emptyList()
    return try {
      val arr = JSONArray(cru)
      val saida = ArrayList<Item>(arr.length())
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        saida.add(
          Item(
            id = o.optInt("id"),
            tipo = Tipo.de(o.optString("tipo")),
            titulo = o.optString("titulo"),
            ano = o.optInt("ano").takeIf { it > 0 },
            nota = o.optDouble("nota").takeIf { it > 0 },
            cartaz = o.optString("cartaz").takeIf { it.isNotEmpty() },
            fundo = o.optString("fundo").takeIf { it.isNotEmpty() },
            sinopse = o.optString("sinopse")
          )
        )
      }
      saida
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun salvarMinhaPorChave(ctx: Context, chave: String, lista: List<Item>) {
    val arr = JSONArray()
    lista.forEach {
      arr.put(
        JSONObject()
          .put("id", it.id).put("tipo", it.tipo.chave).put("titulo", it.titulo)
          .put("ano", it.ano ?: 0).put("nota", it.nota ?: 0.0)
          .put("cartaz", it.cartaz ?: "").put("fundo", it.fundo ?: "")
          .put("sinopse", it.sinopse)
      )
    }
    prefs(ctx).edit().putString(chave, arr.toString()).apply()
  }

  fun minha(ctx: Context): List<Item> =
    lerMinhaPorChave(ctx, gaveta("minha"))

  internal fun minhaParaPerfil(ctx: Context, perfilId: String): List<Item> =
    lerMinhaPorChave(ctx, "minha:$perfilId")

  internal fun substituirMinha(ctx: Context, perfilId: String, lista: List<Item>) {
    salvarMinhaPorChave(ctx, "minha:$perfilId", lista)
  }

  internal fun jaMigrouMinha(ctx: Context, uid: String, perfilId: String): Boolean =
    prefs(ctx).getBoolean("minha_migrada_v1:$uid:$perfilId", false)

  internal fun marcarMigradaMinha(ctx: Context, uid: String, perfilId: String) {
    prefs(ctx).edit().putBoolean("minha_migrada_v1:$uid:$perfilId", true).apply()
  }

  fun estaNaMinha(ctx: Context, tipo: Tipo, id: Int): Boolean =
    minha(ctx).any { it.tipo == tipo && it.id == id }

  /** Entra ou sai da lista, e devolve se ficou dentro. */
  fun virarNaMinha(ctx: Context, item: Item): Boolean {
    val lista = minha(ctx).toMutableList()
    val tinha = lista.removeAll { it.tipo == item.tipo && it.id == item.id }
    if (!tinha) lista.add(0, item)

    salvarMinhaPorChave(ctx, gaveta("minha"), lista)
    FavoritosNuvem.agendarSyncMinhaLista(ctx, item, adicionado = !tinha)
    return !tinha
  }

  /* ----- as fontes de video ----- */

  /**
   * O endereco do video de cada titulo, informado por quem usa o aplicativo.
   *
   * Guardado por titulo, temporada e episodio, para que escolher Assistir
   * de novo nao peca o endereco outra vez.
   */
  fun fonte(ctx: Context, tipo: Tipo, id: Int, temporada: Int, episodio: Int): Fonte? {
    val chave = Fonte.chaveDe(tipo, id, temporada, episodio)
    val cru = prefs(ctx).getString("fonte:" + chave, null) ?: return null
    return try {
      val o = JSONObject(cru)
      Fonte(
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        url = o.optString("url"),
        referer = o.optString("referer").takeIf { it.isNotEmpty() },
        nome = o.optString("nome").takeIf { it.isNotEmpty() },
        ehHls = o.optBoolean("ehHls", true),
        idioma = o.optString("idioma").ifBlank { "pt-br" },
        userAgent = o.optString("userAgent").takeIf { it.isNotEmpty() },
        cookie = o.optString("cookie").takeIf { it.isNotEmpty() }
      )
    } catch (_: Exception) {
      null
    }
  }

  fun guardarFonte(ctx: Context, fonte: Fonte) {
    val o = JSONObject()
      .put("url", fonte.url)
      .put("referer", fonte.referer ?: "")
      .put("nome", fonte.nome ?: "")
      .put("ehHls", fonte.ehHls)
      .put("idioma", fonte.idioma)
      .put("userAgent", fonte.userAgent ?: "")
      .put("cookie", fonte.cookie ?: "")
    prefs(ctx).edit().putString("fonte:" + fonte.chave, o.toString()).apply()
  }

  fun apagarFonte(ctx: Context, tipo: Tipo, id: Int, temporada: Int, episodio: Int) {
    prefs(ctx).edit().remove("fonte:" + Fonte.chaveDe(tipo, id, temporada, episodio)).apply()
  }
}
