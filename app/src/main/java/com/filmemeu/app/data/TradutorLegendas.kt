package com.filmemeu.app.data

import com.filmemeu.app.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicInteger

data class BlocoSrt(
  val numero: Int,
  val tempo: String,
  val texto: String
)

/**
 * Parser, normalizador e tradutor automatico de legendas `.srt` / `.vtt` para Portugues (BR).
 * Preserva integralmente os timestamps e tags de posicao (`{\an8}`), traduzindo em lotes
 * paralelos com divisao automatica caso algum lote mude a contagem de linhas.
 */
object TradutorLegendas {

  private val TIMESTAMP_SRT_OU_VTT = Regex(
    """^(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})(.*)$"""
  )
  private val TAG_POSICAO_ASS = Regex("""^\{\\an\d+\}""")
  private val TAGS_ESTILO_HTML = Regex("""</?(?:i|b|u|font|span)[^>]*>""", RegexOption.IGNORE_CASE)
  private val MAX_CUES_POR_LOTE = 24
  private val MAX_CHARS_POR_LOTE = 1500

  /** Decodifica UTF-8 (com/sem BOM), UTF-16 ou fallback seguro Windows-1252 para acentos PT/ES/FR. */
  fun decodificarBytesLegenda(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    if (bytes.size >= 3 &&
      bytes[0] == 0xEF.toByte() &&
      bytes[1] == 0xBB.toByte() &&
      bytes[2] == 0xBF.toByte()
    ) {
      return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    if (ehUtf8Valido(bytes)) {
      return String(bytes, Charsets.UTF_8)
    }
    return String(bytes, Charset.forName("windows-1252"))
  }

  private fun ehUtf8Valido(bytes: ByteArray): Boolean {
    var i = 0
    while (i < bytes.size) {
      val b = bytes[i].toInt() and 0xFF
      val extras = when {
        b <= 0x7F -> 0
        b in 0xC2..0xDF -> 1
        b in 0xE0..0xEF -> 2
        b in 0xF0..0xF4 -> 3
        else -> return false
      }
      if (i + extras >= bytes.size) return false
      for (k in 1..extras) {
        val cont = bytes[i + k].toInt() and 0xFF
        if ((cont and 0xC0) != 0x80) return false
      }
      i += extras + 1
    }
    return true
  }

  private fun formatarTempoSrt(h: String?, m: String, s: String, ms: String): String {
    val hora = (h ?: "00").padStart(2, '0')
    return "$hora:$m:$s,$ms"
  }

  /** Normaliza conteudo `.vtt` ou `.srt` para linhas SRT limpas com timestamps `HH:MM:SS,mmm`. */
  fun normalizarVttParaSrt(conteudoBruto: String): String {
    val limpo = conteudoBruto
      .trimStart('\uFEFF')
      .replace("\r\n", "\n")
      .replace('\r', '\n')
    val blocos = analisarSrt(limpo)
    return if (blocos.isNotEmpty()) reconstruirSrt(blocos) else limpo
  }

  fun analisarSrt(conteudoBruto: String): List<BlocoSrt> {
    val texto = conteudoBruto
      .trimStart('\uFEFF')
      .replace("\r\n", "\n")
      .replace('\r', '\n')
    val linhas = texto.split('\n')
    val saida = ArrayList<BlocoSrt>()
    var i = 0
    var contador = 1

    while (i < linhas.size) {
      val linha = linhas[i].trim()
      if (linha.isEmpty() ||
        linha.equals("WEBVTT", ignoreCase = true) ||
        linha.startsWith("WEBVTT ", ignoreCase = true)
      ) {
        i++
        continue
      }

      if (linha.startsWith("NOTE", ignoreCase = true) ||
        linha.startsWith("STYLE", ignoreCase = true) ||
        linha.startsWith("REGION", ignoreCase = true)
      ) {
        while (i < linhas.size && linhas[i].trim().isNotEmpty()) i++
        continue
      }

      var idxTempo = i
      var match = TIMESTAMP_SRT_OU_VTT.matchEntire(linha)
      if (match == null && i + 1 < linhas.size) {
        val prox = linhas[i + 1].trim()
        val mProx = TIMESTAMP_SRT_OU_VTT.matchEntire(prox)
        if (mProx != null) {
          idxTempo = i + 1
          match = mProx
        }
      }

      if (match == null) {
        i++
        continue
      }

      val g = match.groupValues
      val inicio = formatarTempoSrt(g[1].ifEmpty { null }, g[2], g[3], g[4])
      val fim = formatarTempoSrt(g[5].ifEmpty { null }, g[6], g[7], g[8])
      val tempoSrt = "$inicio --> $fim"

      val textoLinhas = ArrayList<String>()
      var j = idxTempo + 1
      while (j < linhas.size) {
        val l = linhas[j]
        if (l.trim().isEmpty()) break
        textoLinhas.add(l.trimEnd())
        j++
      }

      val corpoCue = textoLinhas.joinToString("\n").trim()
      if (corpoCue.isNotEmpty() && !ehRuidoOuPropaganda(corpoCue)) {
        saida.add(BlocoSrt(numero = contador++, tempo = tempoSrt, texto = corpoCue))
      }
      i = j + 1
    }
    return saida
  }

  internal fun ehRuidoOuPropaganda(corpoCue: String): Boolean {
    val semHtml = TAGS_ESTILO_HTML.replace(corpoCue, "")
    val semPos = TAG_POSICAO_ASS.replace(semHtml, "").trim()
    if (semPos.isEmpty()) return true

    val lower = semPos.lowercase()
    val marcasSpam = listOf(
      "opensubtitles", "subscene", "podnapisi", "subdl.com", "yify", "yts.mx",
      "1xbet", "betway", "t.me/", "synced by", "sync &", "corrected by",
      "encoded by", "ripped by", "subtitles by", "advertise your product",
      "legenda por", "legendas por", "traduzido por"
    )
    if (marcasSpam.any { lower.contains(it) }) return true

    // Remove linhas que sao apenas efeitos sonoros/musica entre [] () ou notas musicais ♪
    val linhasSemSom = semPos.lines().map { it.trim() }.filter { linha ->
      if (linha.isEmpty()) return@filter false
      val soNotas = linha.all { it == '♪' || it == '♫' || it == '♬' || it == ' ' || it == '-' }
      if (soNotas) return@filter false
      val soColchete = (linha.startsWith("[") && linha.endsWith("]")) ||
        (linha.startsWith("(") && linha.endsWith(")")) ||
        (linha.startsWith("♪") && linha.endsWith("♪"))
      !soColchete
    }
    return linhasSemSom.isEmpty()
  }

  private fun parseTempoSrtMs(parte: String): Long? {
    val m = Regex("""(\d{2,3}):(\d{2}):(\d{2}),(\d{3})""").matchEntire(parte.trim()) ?: return null
    val g = m.groupValues
    val h = g[1].toLongOrNull() ?: return null
    val min = g[2].toLongOrNull() ?: return null
    val s = g[3].toLongOrNull() ?: return null
    val ms = g[4].toLongOrNull() ?: return null
    return ((h * 3600L) + (min * 60L) + s) * 1000L + ms
  }

  private fun formatarMsParaSrt(totalMs: Long): String {
    val seguro = totalMs.coerceAtLeast(0L)
    val h = seguro / 3_600_000L
    val m = (seguro % 3_600_000L) / 60_000L
    val s = (seguro % 60_000L) / 1000L
    val ms = seguro % 1000L
    return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
  }

  /** Desloca todos os tempos do `.srt` por `deslocamentoMs` (negativo adianta, positivo atrasa). */
  fun deslocarSrt(conteudoBruto: String, deslocamentoMs: Long): String {
    val blocos = analisarSrt(conteudoBruto)
    if (blocos.isEmpty()) return conteudoBruto
    if (deslocamentoMs == 0L) return reconstruirSrt(blocos)

    val deslocados = ArrayList<BlocoSrt>(blocos.size)
    for (b in blocos) {
      val partes = b.tempo.split("-->")
      if (partes.size != 2) continue
      val ini = parseTempoSrtMs(partes[0]) ?: continue
      val fim = parseTempoSrtMs(partes[1]) ?: continue
      val novoFim = fim + deslocamentoMs
      if (novoFim <= 0L) continue
      val novoIni = (ini + deslocamentoMs).coerceAtLeast(0L)
      val fimAjustado = if (novoFim > novoIni) novoFim else novoIni + 200L
      deslocados.add(
        b.copy(tempo = "${formatarMsParaSrt(novoIni)} --> ${formatarMsParaSrt(fimAjustado)}")
      )
    }
    return reconstruirSrt(deslocados)
  }

  fun reconstruirSrt(blocos: List<BlocoSrt>): String {
    if (blocos.isEmpty()) return ""
    val sb = StringBuilder(blocos.size * 64)
    blocos.forEachIndexed { idx, b ->
      sb.append(idx + 1).append('\n')
      sb.append(b.tempo).append('\n')
      sb.append(b.texto.trim()).append("\n\n")
    }
    return sb.toString()
  }

  internal fun limparTextoParaTraducao(texto: String): Pair<String, String?> {
    val trimado = texto.trim()
    val matchPos = TAG_POSICAO_ASS.find(trimado)
    val tagPos = matchPos?.value
    val semPos = if (matchPos != null) trimado.removePrefix(matchPos.value).trimStart() else trimado
    val semHtml = TAGS_ESTILO_HTML.replace(semPos, "")
    val linhaUnica = semHtml
      .replace('\n', ' ')
      .replace(Regex("""\s{2,}"""), " ")
      .trim()
    return linhaUnica to tagPos
  }

  internal fun formatarCueTraduzido(texto: String, tagPosicao: String?): String {
    val limpo = texto.replace(Regex("""\s{2,}"""), " ").trim()
    val quebrado = quebrarEmDuasLinhas(limpo)
    return if (tagPosicao != null) "$tagPosicao$quebrado" else quebrado
  }

  private fun quebrarEmDuasLinhas(texto: String, limite: Int = 44): String {
    if (texto.length <= limite) return texto
    val meio = texto.length / 2
    var melhorEspaco = -1
    var melhorDist = Int.MAX_VALUE
    for (idx in texto.indices) {
      if (texto[idx] == ' ') {
        val dist = kotlin.math.abs(idx - meio)
        if (dist < melhorDist && idx >= 10 && texto.length - idx >= 8) {
          melhorDist = dist
          melhorEspaco = idx
        }
      }
    }
    if (melhorEspaco <= 0) return texto
    val p1 = texto.substring(0, melhorEspaco).trimEnd()
    val p2 = texto.substring(melhorEspaco + 1).trimStart()
    return "$p1\n$p2"
  }

  internal fun extrairTextoTraduzidoGoogle(corpoJson: String): String? {
    val trimmed = corpoJson.trim()
    if (!trimmed.startsWith("[")) return null
    val root = runCatching { lerArrayJson(trimmed, IntArray(1)) }.getOrNull() ?: return null
    val primeiro = root.firstOrNull() ?: return null
    return when (primeiro) {
      is List<*> -> {
        val sb = StringBuilder()
        for (item in primeiro) {
          val seg = item as? List<*> ?: continue
          val pedaco = seg.firstOrNull() as? String ?: continue
          if (pedaco.isNotEmpty()) sb.append(pedaco)
        }
        sb.toString().takeIf { it.isNotEmpty() }
      }
      is String -> {
        val sb = StringBuilder()
        for (item in root) {
          val s = item as? String ?: continue
          if (s.isNotEmpty()) sb.append(s)
        }
        sb.toString().takeIf { it.isNotEmpty() }
      }
      else -> null
    }
  }

  private fun pularEspacos(s: String, pos: IntArray) {
    while (pos[0] < s.length && s[pos[0]].isWhitespace()) pos[0]++
  }

  private fun lerValorJson(s: String, pos: IntArray): Any? {
    pularEspacos(s, pos)
    if (pos[0] >= s.length) return null
    return when (s[pos[0]]) {
      '[' -> lerArrayJson(s, pos)
      '"' -> lerStringJson(s, pos)
      '{' -> {
        pularObjetoJson(s, pos)
        null
      }
      't', 'f', 'n' -> {
        while (pos[0] < s.length && s[pos[0]].isLetter()) pos[0]++
        null
      }
      else -> {
        while (pos[0] < s.length && s[pos[0]] !in charArrayOf(',', ']', '}', ' ', '\n', '\r', '\t')) {
          pos[0]++
        }
        null
      }
    }
  }

  private fun lerArrayJson(s: String, pos: IntArray): List<Any?> {
    val lista = ArrayList<Any?>()
    if (pos[0] >= s.length || s[pos[0]] != '[') return lista
    pos[0]++
    while (pos[0] < s.length) {
      pularEspacos(s, pos)
      if (pos[0] >= s.length) break
      if (s[pos[0]] == ']') {
        pos[0]++
        return lista
      }
      lista.add(lerValorJson(s, pos))
      pularEspacos(s, pos)
      if (pos[0] < s.length && s[pos[0]] == ',') pos[0]++
    }
    return lista
  }

  private fun lerStringJson(s: String, pos: IntArray): String {
    if (pos[0] >= s.length || s[pos[0]] != '"') return ""
    pos[0]++
    val sb = StringBuilder()
    while (pos[0] < s.length) {
      val c = s[pos[0]++]
      if (c == '"') return sb.toString()
      if (c == '\\' && pos[0] < s.length) {
        when (val esc = s[pos[0]++]) {
          '"', '\\', '/' -> sb.append(esc)
          'b' -> sb.append('\b')
          'f' -> sb.append('\u000C')
          'n' -> sb.append('\n')
          'r' -> sb.append('\r')
          't' -> sb.append('\t')
          'u' -> if (pos[0] + 4 <= s.length) {
            val hex = s.substring(pos[0], pos[0] + 4)
            pos[0] += 4
            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
          }
          else -> sb.append(esc)
        }
      } else {
        sb.append(c)
      }
    }
    return sb.toString()
  }

  private fun pularObjetoJson(s: String, pos: IntArray) {
    if (pos[0] >= s.length || s[pos[0]] != '{') return
    pos[0]++
    var prof = 1
    while (pos[0] < s.length && prof > 0) {
      when (s[pos[0]]) {
        '"' -> lerStringJson(s, pos)
        '{' -> { prof++; pos[0]++ }
        '}' -> { prof--; pos[0]++ }
        else -> pos[0]++
      }
    }
  }

  private fun normalizarCodigoGoogle(codigo: String, paraDestino: Boolean = false): String {
    val limpo = codigo.trim().lowercase()
    return when (limpo) {
      "", "und" -> if (paraDestino) "pt" else "auto"
      "pob", "por", "pt", "pt-br", "pt_br" -> "pt"
      "eng", "en" -> "en"
      "spa", "es" -> "es"
      "fra", "fre", "fr" -> "fr"
      "ita", "it" -> "it"
      "ger", "deu", "de" -> "de"
      "rus", "ru" -> "ru"
      "ara", "ar" -> "ar"
      "kor", "ko" -> "ko"
      "jpn", "ja" -> "ja"
      "chi", "zho", "zh" -> if (paraDestino) "zh-CN" else "zh-CN"
      "tur", "tr" -> "tr"
      "pol", "pl" -> "pl"
      "dut", "nld", "nl" -> "nl"
      "hin", "hi" -> "hi"
      "ind", "id" -> "id"
      "tha", "th" -> "th"
      "vie", "vi" -> "vi"
      "ukr", "uk" -> "uk"
      else -> limpo
    }
  }

  private fun traduzirTextoHttp(texto: String, sl: String, tl: String = "pt"): String? {
    if (texto.isBlank()) return texto
    // 1) Endpoint principal (gtx POST)
    try {
      val form = FormBody.Builder()
        .add("q", texto)
        .build()
      val url = "https://translate.googleapis.com/translate_a/single" +
        "?client=gtx&sl=${URLEncoder.encode(sl, "UTF-8")}&tl=${URLEncoder.encode(tl, "UTF-8")}&dt=t"
      val req = Request.Builder()
        .url(url)
        .header("User-Agent", Http.UA)
        .post(form)
        .build()
      Http.cliente.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          val body = resp.body?.string().orEmpty()
          val parsed = extrairTextoTraduzidoGoogle(body)
          if (!parsed.isNullOrBlank()) return parsed
        }
      }
    } catch (_: Exception) {
    }

    // 2) Endpoint secundario de contingencia
    return try {
      val form = FormBody.Builder()
        .add("q", texto)
        .build()
      val url = "https://clients5.google.com/translate_a/t" +
        "?client=dict-chrome-ex&sl=${URLEncoder.encode(sl, "UTF-8")}&tl=${URLEncoder.encode(tl, "UTF-8")}"
      val req = Request.Builder()
        .url(url)
        .header("User-Agent", Http.UA)
        .post(form)
        .build()
      Http.cliente.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return null
        val body = resp.body?.string().orEmpty()
        extrairTextoTraduzidoGoogle(body)
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun traduzirLoteComDivisao(lote: List<String>, sl: String, tl: String): List<String>? {
    if (lote.isEmpty()) return emptyList()
    val payload = lote.joinToString("\n")
    val traduzido = traduzirTextoHttp(payload, sl, tl)
    if (traduzido != null) {
      val linhas = traduzido.replace("\r\n", "\n").split('\n')
      if (lote.size == 1) {
        return listOf(linhas.joinToString(" ").trim().ifEmpty { lote[0] })
      }
      if (linhas.size == lote.size) {
        return linhas.mapIndexed { idx, s -> s.trim().ifEmpty { lote[idx] } }
      }
    } else if (lote.size == 1) {
      return null
    }

    if (lote.size == 1) return null
    val meio = lote.size / 2
    val esq = traduzirLoteComDivisao(lote.subList(0, meio), sl, tl)
    val dir = traduzirLoteComDivisao(lote.subList(meio, lote.size), sl, tl)
    if (esq == null && dir == null) return null
    return (esq ?: lote.subList(0, meio)) + (dir ?: lote.subList(meio, lote.size))
  }

  /**
   * Traduz todos os blocos de um `.srt` para Portugues (BR) preservando exatamente todos os
   * timestamps originais. Retorna `null` se a rede estiver indisponivel e a traducao falhar.
   */
  suspend fun traduzirSrtParaPortugues(
    conteudoSrt: String,
    idiomaOrigemIso2: String = "auto",
    aoProgresso: (Int) -> Unit = {}
  ): String? = traduzirSrtParaIdioma(
    conteudoSrt = conteudoSrt,
    idiomaOrigemIso2 = idiomaOrigemIso2,
    idiomaDestinoIso2 = "pt",
    aoProgresso = aoProgresso
  )

  /**
   * Traduz todos os blocos de um `.srt` para o idioma de destino [idiomaDestinoIso2]
   * preservando exatamente os timestamps originais.
   */
  suspend fun traduzirSrtParaIdioma(
    conteudoSrt: String,
    idiomaOrigemIso2: String = "auto",
    idiomaDestinoIso2: String = "pt",
    aoProgresso: (Int) -> Unit = {}
  ): String? = withContext(Dispatchers.IO) {
    val blocos = analisarSrt(conteudoSrt)
    if (blocos.isEmpty()) return@withContext null

    val tl = normalizarCodigoGoogle(idiomaDestinoIso2, paraDestino = true)
    val slBruto = normalizarCodigoGoogle(idiomaOrigemIso2, paraDestino = false)
    val sl = if (slBruto == tl) "auto" else slBruto

    val preparados = blocos.map { b -> limparTextoParaTraducao(b.texto) }

    // Monta lotes respeitando limite de falas e caracteres para baixa latencia
    val lotes = ArrayList<IntRange>()
    var inicio = 0
    var chars = 0
    for (idx in preparados.indices) {
      val tam = preparados[idx].first.length + 1
      val passou = (idx - inicio) >= MAX_CUES_POR_LOTE ||
        (chars > 0 && chars + tam > MAX_CHARS_POR_LOTE)
      if (passou) {
        lotes.add(inicio until idx)
        inicio = idx
        chars = 0
      }
      chars += tam
    }
    if (inicio < preparados.size) {
      lotes.add(inicio until preparados.size)
    }

    val semaforo = Semaphore(3)
    val concluidos = AtomicInteger(0)
    val falhas = AtomicInteger(0)
    aoProgresso(5)

    val traducoesPorIndice = Array<String?>(blocos.size) { null }

    coroutineScope {
      lotes.map { faixa ->
        async {
          semaforo.withPermit {
            val entradas = faixa.map { i -> preparados[i].first }
            val res = traduzirLoteComDivisao(entradas, sl, tl)
            if (res == null) {
              falhas.incrementAndGet()
            } else {
              faixa.forEachIndexed { offset, idxGlobal ->
                traducoesPorIndice[idxGlobal] = res.getOrNull(offset)
              }
            }
            val done = concluidos.incrementAndGet()
            val pct = (done * 100 / lotes.size.coerceAtLeast(1)).coerceIn(5, 99)
            aoProgresso(pct)
          }
        }
      }.awaitAll()
    }

    // Se quase todos os lotes falharam (sem internet / bloqueado), aborta sem salvar lixo
    if (falhas.get() > (lotes.size * 0.6)) {
      return@withContext null
    }

    val traduzidos = blocos.mapIndexed { idx, b ->
      val (origLimpo, tagPos) = preparados[idx]
      val textoFinal = traducoesPorIndice[idx]?.takeIf { it.isNotBlank() } ?: origLimpo
      b.copy(texto = formatarCueTraduzido(textoFinal, tagPos))
    }

    aoProgresso(100)
    reconstruirSrt(traduzidos)
  }
}
