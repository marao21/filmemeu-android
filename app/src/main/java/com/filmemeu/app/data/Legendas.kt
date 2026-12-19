package com.filmemeu.app.data

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import com.filmemeu.app.net.Http
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class TamanhoLegenda(
  val chave: String,
  val rotulo: String,
  val fracao: Float,
  val previewSp: Float
) {
  PEQUENO("pequeno", "pequeno", 0.044f, 16f),
  MEDIO("medio", "médio", 0.056f, 21f),
  GRANDE("grande", "grande", 0.072f, 27f);

  companion object {
    fun de(chave: String?): TamanhoLegenda =
      entries.firstOrNull { it.chave == chave } ?: MEDIO
  }
}

enum class EstiloLegenda(
  val chave: String,
  val rotulo: String
) {
  SOMBRA("sombra", "sombra"),
  BRANCO_PRETO("branco_preto", "branco com preto"),
  AMARELO_PRETO("amarelo_preto", "amarelo com preto"),
  PRETO_BRANCO("preto_branco", "preto com branco");

  @OptIn(UnstableApi::class)
  fun captionStyleCompat(): CaptionStyleCompat = when (this) {
    SOMBRA -> CaptionStyleCompat(
      AndroidColor.WHITE,
      AndroidColor.TRANSPARENT,
      AndroidColor.TRANSPARENT,
      CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
      AndroidColor.BLACK,
      null
    )
    BRANCO_PRETO -> CaptionStyleCompat(
      AndroidColor.WHITE,
      AndroidColor.argb(235, 0, 0, 0),
      AndroidColor.TRANSPARENT,
      CaptionStyleCompat.EDGE_TYPE_NONE,
      AndroidColor.TRANSPARENT,
      null
    )
    AMARELO_PRETO -> CaptionStyleCompat(
      AndroidColor.rgb(255, 224, 51),
      AndroidColor.argb(235, 0, 0, 0),
      AndroidColor.TRANSPARENT,
      CaptionStyleCompat.EDGE_TYPE_NONE,
      AndroidColor.TRANSPARENT,
      null
    )
    PRETO_BRANCO -> CaptionStyleCompat(
      AndroidColor.BLACK,
      AndroidColor.argb(242, 255, 255, 255),
      AndroidColor.TRANSPARENT,
      CaptionStyleCompat.EDGE_TYPE_NONE,
      AndroidColor.TRANSPARENT,
      null
    )
  }

  companion object {
    fun de(chave: String?): EstiloLegenda =
      entries.firstOrNull { it.chave == chave } ?: SOMBRA
  }
}

data class PreferenciasLegenda(
  val tamanho: TamanhoLegenda = TamanhoLegenda.MEDIO,
  val estilo: EstiloLegenda = EstiloLegenda.SOMBRA,
  val idiomaPreferido: String? = null
)

data class LegendaOpcao(
  val id: String,
  val lang: String,
  val iso2: String,
  val rotulo: String,
  val url: String,
  val arquivoLocal: File? = null,
  val traduzidaDe: LegendaOpcao? = null
)

object Legendas {

  private const val PREFS_NOME = "movflix_legendas"
  const val PREFIXO_TRADUZIDA = "trad_pt_"
  private val TIMESTAMP_SRT = Regex("\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->")

  private val IDIOMAS_PRIORITARIOS = listOf(
    "pob", "por", "eng", "spa", "fra", "ita", "ger", "rus", "ara",
    "kor", "jpn", "chi", "tur", "pol", "dut", "hin", "ind", "tha",
    "vie", "swe", "nor", "dan", "fin", "gre", "heb", "rum", "hun",
    "cze", "ukr"
  )
  private val ORDEM_PRIORIDADE_TRADUCAO = listOf("eng", "spa", "fra", "ita", "ger", "pob", "por", "kor", "jpn")
  private val IDIOMAS_TRADUCAO_EXTRA = listOf("eng", "spa", "fra", "ita", "ger", "rus", "ara", "kor", "jpn", "chi")
  private val traducoesEmAndamento = ConcurrentHashMap<String, Deferred<File?>>()

  fun lerPreferencias(ctx: Context): PreferenciasLegenda {
    val p = ctx.getSharedPreferences(PREFS_NOME, Context.MODE_PRIVATE)
    return PreferenciasLegenda(
      tamanho = TamanhoLegenda.de(p.getString("tamanho", null)),
      estilo = EstiloLegenda.de(p.getString("estilo", null)),
      idiomaPreferido = p.getString("idioma", null)
    )
  }

  fun salvarPreferencias(ctx: Context, prefs: PreferenciasLegenda) {
    ctx.getSharedPreferences(PREFS_NOME, Context.MODE_PRIVATE).edit()
      .putString("tamanho", prefs.tamanho.chave)
      .putString("estilo", prefs.estilo.chave)
      .putString("idioma", prefs.idiomaPreferido)
      .apply()
  }

  internal fun normalizarLang(cru: String): String? {
    val limpo = cru.trim().lowercase()
    if (limpo.isEmpty()) return null
    return when (limpo) {
      "pob", "pt-br", "pt_br", "pb", "bra", "portuguese-brazilian", "portuguese (brazil)" -> "pob"
      "por", "pt", "pt-pt", "pt_pt", "portuguese" -> "por"
      "eng", "en", "en-us", "en-gb", "english" -> "eng"
      "spa", "es", "lat", "esl", "es-la", "es-es", "es-419", "spanish" -> "spa"
      "fra", "fre", "fr", "fr-fr", "french" -> "fra"
      "ita", "it", "italian" -> "ita"
      "ger", "deu", "de", "german" -> "ger"
      "rus", "ru", "russian" -> "rus"
      "ara", "ar", "arabic" -> "ara"
      "kor", "ko", "korean" -> "kor"
      "jpn", "ja", "japanese" -> "jpn"
      "chi", "zho", "zh", "chs", "cht", "zh-cn", "zh-tw", "chinese" -> "chi"
      "tur", "tr", "turkish" -> "tur"
      "pol", "pl", "polish" -> "pol"
      "dut", "nld", "nl", "dutch" -> "dut"
      "hin", "hi", "hindi" -> "hin"
      "ind", "id", "indonesian" -> "ind"
      "tha", "th", "thai" -> "tha"
      "vie", "vi", "vietnamese" -> "vie"
      "swe", "sv", "swedish" -> "swe"
      "nor", "no", "nob", "norwegian" -> "nor"
      "dan", "da", "danish" -> "dan"
      "fin", "fi", "finnish" -> "fin"
      "gre", "ell", "el", "greek" -> "gre"
      "heb", "he", "iw", "hebrew" -> "heb"
      "rum", "ron", "ro", "romanian" -> "rum"
      "hun", "hu", "hungarian" -> "hun"
      "cze", "ces", "cs", "czech" -> "cze"
      "ukr", "uk", "ukrainian" -> "ukr"
      else -> if (limpo.length in 2..3 && limpo.all { it.isLetter() }) limpo else null
    }
  }

  /**
   * Se o catalogo nao trouxer legenda nativa em Portugues (`pob` ou `por`), gera no topo
   * uma opcao "Português (BR)" traduzida a partir da melhor legenda disponivel.
   * Tambem completa automaticamente outras linguas populares que nao vieram nativas
   * (Espanhol, Francês, Italiano, Alemão, Russo, Árabe, Coreano, Japonês, Chinês),
   * traduzindo sob demanda apenas quando selecionadas.
   */
  fun comOpcaoTraduzidaAutomatica(ops: List<LegendaOpcao>): List<LegendaOpcao> {
    if (ops.isEmpty()) return ops
    val nativas = ops.filter { it.traduzidaDe == null }
    if (nativas.isEmpty()) return ops

    val jaTemPortugues = nativas.any { it.iso2 == "pt" || it.lang == "pob" || it.lang == "por" }
    val base = escolherMelhorBaseParaTraducao(nativas) ?: nativas.firstOrNull() ?: return nativas

    val extras = ArrayList<LegendaOpcao>()
    val idiomasJaNativos = nativas.map { it.lang }.toHashSet()
    val isoJaNativos = nativas.map { it.iso2 }.toHashSet()

    for (langDest in IDIOMAS_TRADUCAO_EXTRA) {
      val isoDest = iso2ParaLang(langDest)
      if (langDest !in idiomasJaNativos && isoDest !in isoJaNativos && langDest != base.lang) {
        extras.add(criarOpcaoTraducaoDe(base, langDest))
      }
    }

    return if (jaTemPortugues) {
      nativas + extras
    } else {
      listOf(criarOpcaoTraducaoDe(base, "pob")) + nativas + extras
    }
  }

  fun escolherMelhorBaseParaTraducao(ops: List<LegendaOpcao>): LegendaOpcao? {
    val candidatas = ops.filter { it.traduzidaDe == null }
    if (candidatas.isEmpty()) return null
    for (lang in ORDEM_PRIORIDADE_TRADUCAO) {
      candidatas.firstOrNull { it.lang == lang }?.let { return it }
    }
    return candidatas.firstOrNull()
  }

  fun criarOpcaoTraducaoDe(base: LegendaOpcao, langDestino: String = "pob"): LegendaOpcao {
    val prefixo = if (langDestino == "pob" || langDestino == "por") {
      PREFIXO_TRADUZIDA
    } else {
      "trad_${langDestino}_"
    }
    return LegendaOpcao(
      id = "$prefixo${base.id}",
      lang = langDestino,
      iso2 = iso2ParaLang(langDestino),
      rotulo = rotuloParaLang(langDestino),
      url = base.url,
      traduzidaDe = base
    )
  }

  /**
   * Busca legendas sincronizadas via OpenSubtitles v3 para o IMDb ID do titulo,
   * preservando o ranking original de popularidade/sincronia do OpenSubtitles.
   */
  suspend fun buscar(
    imdbId: String,
    tipo: Tipo,
    temporada: Int = 1,
    episodio: Int = 1
  ): List<LegendaOpcao> = withContext(Dispatchers.IO) {
    if (!imdbId.startsWith("tt")) return@withContext emptyList()
    val url = if (tipo.ehSerie) {
      "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$temporada:$episodio.json"
    } else {
      "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
    }

    val corpo = try {
      Http.texto(url, usarSonda = true)
    } catch (_: Exception) {
      return@withContext emptyList()
    }

    val arr = try {
      JSONObject(corpo).optJSONArray("subtitles")
    } catch (_: Exception) {
      null
    } ?: return@withContext emptyList()

    data class Bruto(
      val id: String,
      val lang: String,
      val url: String,
      val ordem: Int,
      val hi: Boolean
    )

    val porIdioma = LinkedHashMap<String, MutableList<Bruto>>()
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val lang = normalizarLang(o.optString("lang")) ?: continue
      val subUrl = o.optString("url").trim()
      val subId = o.optString("id").trim()
      if (!subUrl.startsWith("http") || subId.isEmpty()) continue
      val fileName = o.optString("subtitleFileName")
      val hi = fileName.contains(".HI.", ignoreCase = true) ||
        fileName.contains(".SDH.", ignoreCase = true)
      porIdioma.getOrPut(lang) { ArrayList() }.add(
        Bruto(
          id = subId,
          lang = lang,
          url = subUrl,
          ordem = i,
          hi = hi
        )
      )
    }

    val idiomasOrdenados = (IDIOMAS_PRIORITARIOS + porIdioma.keys).distinct()
    val resultado = ArrayList<LegendaOpcao>()
    for (lang in idiomasOrdenados) {
      val candidatos = porIdioma[lang] ?: continue
      // Preserva a ordem oficial do OpenSubtitles (apenas prioriza versoes sem HI/SDH)
      val ordenados = candidatos.sortedWith(
        compareBy<Bruto> { if (it.hi) 1 else 0 }
          .thenBy { it.ordem }
      )
      val limite = if (lang == "pob" || lang == "eng" || lang == "spa") 2 else 1
      ordenados.take(limite).forEachIndexed { idx, b ->
        val rotuloBase = rotuloParaLang(lang)
        val rotulo = if (idx == 0) rotuloBase else "$rotuloBase (Alt ${idx + 1})"
        resultado.add(
          LegendaOpcao(
            id = "${lang}_${b.id}",
            lang = lang,
            iso2 = iso2ParaLang(lang),
            rotulo = rotulo,
            url = b.url
          )
        )
      }
    }
    resultado
  }

  /**
   * Baixa e valida um arquivo `.srt` UTF-8 para o cache local (ou traduz automaticamente para
   * Portugues BR quando [LegendaOpcao.traduzidaDe] estiver preenchido).
   */
  suspend fun baixarSrt(
    ctx: Context,
    op: LegendaOpcao,
    aoProgressoTraducao: (Int) -> Unit = {}
  ): File? = withContext(Dispatchers.IO) {
    val dir = File(ctx.cacheDir, "legendas")
    if (!dir.exists()) dir.mkdirs()
    val arq = File(dir, "${op.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.srt")
    if (arq.exists() && arq.length() > 32L) {
      if (op.traduzidaDe != null) aoProgressoTraducao(100)
      return@withContext arq
    }

    val base = op.traduzidaDe
    if (base != null) {
      return@withContext baixarETraduzirComDeduplicacao(ctx, op, base, arq, aoProgressoTraducao)
    }

    try {
      val req = Request.Builder()
        .url(op.url)
        .header("user-agent", Http.UA)
        .build()

      Http.clienteSonda.newCall(req).execute().use { r ->
        if (!r.isSuccessful) return@withContext null
        val bytes = r.body?.bytes() ?: return@withContext null
        val decodificado = TradutorLegendas.decodificarBytesLegenda(bytes)
        val srt = TradutorLegendas.normalizarVttParaSrt(decodificado)
        if (srt.length < 24 || !TIMESTAMP_SRT.containsMatchIn(srt)) {
          return@withContext null
        }
        arq.writeText(srt, Charsets.UTF_8)
        arq
      }
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Cria uma copia local do `.srt` com todos os tempos deslocados por [deslocamentoMs]
   * (negativo adianta a legenda, positivo atrasa).
   */
  suspend fun aplicarDeslocamentoSrt(
    ctx: Context,
    op: LegendaOpcao,
    deslocamentoMs: Long
  ): File? = withContext(Dispatchers.IO) {
    val baseArq = op.arquivoLocal?.takeIf { it.exists() && it.length() > 32L }
      ?: baixarSrt(ctx, op)
      ?: return@withContext null
    if (deslocamentoMs == 0L) return@withContext baseArq

    val dir = File(ctx.cacheDir, "legendas")
    if (!dir.exists()) dir.mkdirs()
    val idLimpo = op.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    val arqSync = File(dir, "sync_${idLimpo}_${deslocamentoMs}.srt")
    val textoOrig = runCatching { baseArq.readText(Charsets.UTF_8) }.getOrNull() ?: return@withContext baseArq
    val deslocado = TradutorLegendas.deslocarSrt(textoOrig, deslocamentoMs)
    if (deslocado.length < 24 || !TIMESTAMP_SRT.containsMatchIn(deslocado)) {
      return@withContext baseArq
    }
    arqSync.writeText(deslocado, Charsets.UTF_8)
    arqSync
  }

  private suspend fun baixarETraduzirComDeduplicacao(
    ctx: Context,
    op: LegendaOpcao,
    base: LegendaOpcao,
    destino: File,
    aoProgressoTraducao: (Int) -> Unit
  ): File? = coroutineScope {
    traducoesEmAndamento[op.id]?.let { emCurso ->
      return@coroutineScope emCurso.await()
    }

    val promessa = CompletableDeferred<File?>()
    val anterior = traducoesEmAndamento.putIfAbsent(op.id, promessa)
    if (anterior != null) {
      return@coroutineScope anterior.await()
    }

    val tarefa = async(Dispatchers.IO) {
      try {
        val origemArq = base.arquivoLocal?.takeIf { it.exists() && it.length() > 32L }
          ?: baixarSrt(ctx, base)
        if (origemArq == null) {
          promessa.complete(null)
          return@async null
        }
        val srtOriginal = runCatching { origemArq.readText(Charsets.UTF_8) }.getOrNull()
        if (srtOriginal.isNullOrBlank()) {
          promessa.complete(null)
          return@async null
        }
        val traduzido = TradutorLegendas.traduzirSrtParaIdioma(
          conteudoSrt = srtOriginal,
          idiomaOrigemIso2 = base.iso2,
          idiomaDestinoIso2 = op.iso2,
          aoProgresso = aoProgressoTraducao
        )
        if (traduzido.isNullOrBlank() || !TIMESTAMP_SRT.containsMatchIn(traduzido)) {
          promessa.complete(null)
          return@async null
        }
        destino.writeText(traduzido, Charsets.UTF_8)
        promessa.complete(destino)
        destino
      } catch (_: Exception) {
        promessa.complete(null)
        null
      } finally {
        traducoesEmAndamento.remove(op.id, promessa)
      }
    }
    tarefa.await()
  }

  private fun rotuloParaLang(lang: String): String = when (lang) {
    "pob" -> "Português (BR)"
    "por" -> "Português"
    "eng" -> "Inglês"
    "spa" -> "Espanhol"
    "fra" -> "Francês"
    "ita" -> "Italiano"
    "ger" -> "Alemão"
    "rus" -> "Russo"
    "ara" -> "Árabe"
    "kor" -> "Coreano"
    "jpn" -> "Japonês"
    "chi" -> "Chinês"
    "tur" -> "Turco"
    "pol" -> "Polonês"
    "dut" -> "Holandês"
    "hin" -> "Hindi"
    "ind" -> "Indonésio"
    "tha" -> "Tailandês"
    "vie" -> "Vietnamita"
    "swe" -> "Sueco"
    "nor" -> "Norueguês"
    "dan" -> "Dinamarquês"
    "fin" -> "Finlandês"
    "gre" -> "Grego"
    "heb" -> "Hebraico"
    "rum" -> "Romeno"
    "hun" -> "Húngaro"
    "cze" -> "Tcheco"
    "ukr" -> "Ucraniano"
    else -> lang.uppercase()
  }

  private fun iso2ParaLang(lang: String): String = when (lang) {
    "pob", "por" -> "pt"
    "eng" -> "en"
    "spa" -> "es"
    "fra" -> "fr"
    "ita" -> "it"
    "ger" -> "de"
    "rus" -> "ru"
    "ara" -> "ar"
    "kor" -> "ko"
    "jpn" -> "ja"
    "chi" -> "zh"
    "tur" -> "tr"
    "pol" -> "pl"
    "dut" -> "nl"
    "hin" -> "hi"
    "ind" -> "id"
    "tha" -> "th"
    "vie" -> "vi"
    "swe" -> "sv"
    "nor" -> "no"
    "dan" -> "da"
    "fin" -> "fi"
    "gre" -> "el"
    "heb" -> "he"
    "rum" -> "ro"
    "hun" -> "hu"
    "cze" -> "cs"
    "ukr" -> "uk"
    else -> lang.take(2).ifEmpty { "und" }
  }
}
