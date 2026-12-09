package com.filmemeu.app.data

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import com.filmemeu.app.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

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
  val arquivoLocal: File? = null
)

object Legendas {

  private const val PREFS_NOME = "movflix_legendas"
  private val TIMESTAMP_SRT = Regex("\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->")

  private val IDIOMAS_SUPORTADOS = listOf("pob", "por", "eng", "spa", "fra", "ita", "ger", "kor", "jpn")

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

  /**
   * Busca legendas sincronizadas via OpenSubtitles v3 para o IMDb ID do titulo,
   * retornando opcoes limpas por idioma (Portugues BR, Portugues PT, Ingles, Espanhol, etc.).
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
      val nome: String,
      val utf8: Boolean,
      val hi: Boolean
    )

    val porIdioma = LinkedHashMap<String, MutableList<Bruto>>()
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val lang = o.optString("lang").trim().lowercase()
      if (lang !in IDIOMAS_SUPORTADOS) continue
      val subUrl = o.optString("url").trim()
      val subId = o.optString("id").trim()
      if (!subUrl.startsWith("http") || subId.isEmpty()) continue
      val fileName = o.optString("subtitleFileName")
      val enc = o.optString("SubEncoding")
      val hi = fileName.contains(".HI.", ignoreCase = true) ||
        fileName.contains(".SDH.", ignoreCase = true)
      porIdioma.getOrPut(lang) { ArrayList() }.add(
        Bruto(
          id = subId,
          lang = lang,
          url = subUrl,
          nome = fileName,
          utf8 = enc.equals("UTF-8", ignoreCase = true),
          hi = hi
        )
      )
    }

    val resultado = ArrayList<LegendaOpcao>()
    for (lang in IDIOMAS_SUPORTADOS) {
      val candidatos = porIdioma[lang] ?: continue
      val ordenados = candidatos.sortedWith(
        compareBy<Bruto> { if (it.hi) 1 else 0 }
          .thenBy { if (it.utf8) 0 else 1 }
      )
      val limite = if (lang == "pob" || lang == "eng") 2 else 1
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
   * Baixa e valida um arquivo `.srt` UTF-8 para o cache local para evitar falhas
   * de rede no MergingMediaSource durante a reproducao.
   */
  suspend fun baixarSrt(ctx: Context, op: LegendaOpcao): File? = withContext(Dispatchers.IO) {
    val dir = File(ctx.cacheDir, "legendas")
    if (!dir.exists()) dir.mkdirs()
    val arq = File(dir, "${op.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.srt")
    if (arq.exists() && arq.length() > 32L) {
      return@withContext arq
    }

    try {
      val req = Request.Builder()
        .url(op.url)
        .header("user-agent", Http.UA)
        .build()

      Http.clienteSonda.newCall(req).execute().use { r ->
        if (!r.isSuccessful) return@withContext null
        val texto = r.body?.string()?.trimStart('\uFEFF') ?: return@withContext null
        if (texto.length < 24 || !TIMESTAMP_SRT.containsMatchIn(texto)) {
          return@withContext null
        }
        arq.writeText(texto, Charsets.UTF_8)
        arq
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun rotuloParaLang(lang: String): String = when (lang) {
    "pob" -> "Português (BR)"
    "por" -> "Português"
    "eng" -> "Inglês"
    "spa" -> "Espanhol"
    "fra" -> "Francês"
    "ita" -> "Italiano"
    "ger" -> "Alemão"
    "kor" -> "Coreano"
    "jpn" -> "Japonês"
    else -> lang.uppercase()
  }

  private fun iso2ParaLang(lang: String): String = when (lang) {
    "pob", "por" -> "pt"
    "eng" -> "en"
    "spa" -> "es"
    "fra" -> "fr"
    "ita" -> "it"
    "ger" -> "de"
    "kor" -> "ko"
    "jpn" -> "ja"
    else -> "und"
  }
}
