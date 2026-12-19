package com.filmemeu.app.data

/**
 * Filme, serie e anime com o mesmo formato.
 *
 * E o mesmo acordo do site: a tela nao quer saber de onde veio o item nem
 * se o campo do TMDB se chamava `title` ou `name`.
 */
enum class Tipo(val chave: String, val rotulo: String) {
  FILME("filme", "Filmes"),
  SERIE("serie", "Series"),
  ANIME("anime", "Animacoes");

  /** No TMDB, serie e anime sao os dois `tv`. */
  val tmdb: String get() = if (this == FILME) "movie" else "tv"

  val ehSerie: Boolean get() = this != FILME

  companion object {
    fun de(chave: String?): Tipo {
      val norm = chave?.trim()?.lowercase().orEmpty()
      return when (norm) {
        "serie", "series", "tv", "show" -> SERIE
        "anime", "animes", "animacao", "animação", "animation" -> ANIME
        "filme", "filmes", "movie", "movies" -> FILME
        else -> entries.firstOrNull { it.chave == norm } ?: FILME
      }
    }
  }
}

data class Item(
  val id: Int,
  val tipo: Tipo,
  val titulo: String,
  val ano: Int?,
  val nota: Double?,
  val cartaz: String?,
  val fundo: String?,
  val sinopse: String,
  val categoria: String? = null,
  val logo: String? = null,
  val duracaoTexto: String? = null
)

data class Genero(val id: Int, val nome: String)

data class Temporada(val numero: Int, val nome: String, val episodios: Int)

data class Episodio(
  val numero: Int,
  val temporada: Int,
  val nome: String,
  val sinopse: String,
  val miniatura: String?,
  val duracaoMin: Int?
)

data class TrailerInfo(
  val key: String,
  val titulo: String,
  val tipo: String,
  val emPortugues: Boolean,
  val dublado: Boolean,
  val legendado: Boolean
)

/** Classificacao indicativa brasileira exibida ao iniciar o video (ex: A16 · violencia, violencia sexual). */
data class ClassificacaoIndicativa(
  val selo: String,
  val idade: Int,
  val descritores: String
)

/** De qual endpoint uma fileira puxa mais paginas ao rolar para o lado. */
enum class OrigemFileira {
  LANCAMENTOS,
  TOP_10,
  CONSAGRADOS,
  GENERO,
  DORAMAS,
  DORAMAS_RECENTES,
  DORAMAS_CONSAGRADOS,
  DORAMAS_GENERO,
  RELIGIOSOS
}

/** Uma fileira da casa: o nome em cima e os cartazes embaixo. */
data class Fileira(
  val nome: String,
  val itens: List<Item>,
  val tipo: Tipo,
  val generoId: Int? = null,
  val origem: OrigemFileira = OrigemFileira.GENERO,
  val paginaAtual: Int = 1,
  val temMais: Boolean = true,
  val ehTop10: Boolean = false
)

data class Perfil(
  val id: String,
  val nome: String,
  val infantil: Boolean,
  val cor: String,
  val figura: String,
  val sessao: String? = null,
  val vistoEm: String? = null
)

/**
 * De onde sai o video de um titulo.
 *
 * No site isto vinha de uma funcao que varria sites de terceiros. Aqui a
 * fonte e informada por quem usa o aplicativo: o endereco do arquivo que a
 * pessoa tem direito de assistir, com os cabecalhos que aquele servidor
 * exigir. Fica guardada no aparelho, por titulo, temporada e episodio.
 */
data class Fonte(
  val tipo: Tipo,
  val id: Int,
  val temporada: Int,
  val episodio: Int,
  val url: String,
  val referer: String? = null,
  val nome: String? = null,
  val ehHls: Boolean = true,
  val idioma: String = "pt-br",
  val idiomasEmbutidos: List<String> = emptyList(),
  val userAgent: String? = null,
  val cookie: String? = null
) {
  val chave: String get() = chaveDe(tipo, id, temporada, episodio)

  val rotuloIdioma: String
    get() = rotuloDeIdioma(idioma)

  companion object {
    fun chaveDe(tipo: Tipo, id: Int, temporada: Int, episodio: Int): String =
      if (tipo.ehSerie) "${tipo.chave}:$id:$temporada:$episodio" else "${tipo.chave}:$id"

    fun rotuloDeIdioma(codigo: String?): String {
      val norm = codigo?.trim()?.lowercase().orEmpty()
      return when {
        norm.isEmpty() || norm.startsWith("pt") || norm.contains("dub") -> "Português"
        norm.startsWith("en") -> "Inglês [original]"
        norm.startsWith("es") -> "Espanhol"
        norm.startsWith("ko") -> "Coreano [original]"
        norm.startsWith("ja") -> "Japonês [original]"
        norm.contains("orig") || norm.contains("leg") -> "Áudio original"
        else -> codigo?.trim()?.ifBlank { "Português" } ?: "Português"
      }
    }
  }
}

/** Onde a pessoa parou. */
data class Marca(
  val tipo: Tipo,
  val id: Int,
  val titulo: String,
  val cartaz: String?,
  val temporada: Int,
  val episodio: Int,
  val posicao: Long,
  val duracao: Long,
  val quando: Long,
  val fundo: String? = null,
  val terminou: Boolean = false
) {
  val fracao: Float
    get() = when {
      terminou -> 1f
      duracao <= 0 -> 0f
      else -> (posicao.toFloat() / duracao.toFloat()).coerceIn(0f, 1f)
    }
}
