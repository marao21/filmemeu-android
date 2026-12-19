package com.filmemeu.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formatadores e exportacao (texto, XML e planilha CSV/Sheet) dos codigos de ativacao gerados.
 */
object ExportacaoCodigos {

  private fun formatarDataHoraExport(ms: Long): String {
    if (ms <= 0L) return ""
    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")).apply {
      timeZone = LicencaAcesso.TZ_BRASIL
    }
    return fmt.format(Date(ms))
  }

  private fun escaparXml(texto: String): String = buildString(texto.length) {
    for (ch in texto) {
      when (ch) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&apos;")
        else -> append(ch)
      }
    }
  }

  private fun escaparCsvCelula(valor: String): String {
    val seguro = if (valor.startsWith("=") || valor.startsWith("+") || valor.startsWith("-") || valor.startsWith("@")) {
      "'$valor"
    } else {
      valor
    }
    val precisaAspas = seguro.contains(';') || seguro.contains(',') || seguro.contains('"') || seguro.contains('\n') || seguro.contains('\r')
    return if (precisaAspas) {
      "\"${seguro.replace("\"", "\"\"")}\""
    } else {
      seguro
    }
  }

  private fun descricaoPlano(c: CodigoAtivacao): String {
    val kids = if (c.incluiInfantil) " + Infantil" else ""
    val base = if (c.qtdPerfis == 0) {
      "Somente renovação"
    } else {
      val rotuloPerfil = if (c.qtdPerfis > 1) "perfis" else "perfil"
      "${c.qtdPerfis} $rotuloPerfil$kids"
    }
    val dias = if (c.diasExtra > 0) " • +${c.diasExtra} dias" else " • Padrão (0d)"
    return base + dias
  }

  internal fun formatarTextoListaCodigos(codigos: List<CodigoAtivacao>): String =
    codigos.joinToString("\n") { c ->
      val status = if (c.usado) {
        val quem = c.usadoPorEmailMascarado.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        "USADO$quem"
      } else {
        "DISPONÍVEL"
      }
      "${c.codigo} — ${descricaoPlano(c)} [$status]"
    }

  internal fun formatarSheetCsvCodigos(codigos: List<CodigoAtivacao>): String {
    val sb = StringBuilder()
    sb.append('\uFEFF') // BOM UTF-8 para Excel e Google Planilhas abrirem acentos corretamente
    sb.append("Codigo;Status;Perfis;Telas;Infantil;ValidadeDias;CriadoEm;UsadoPor;UsadoEm\n")
    for (c in codigos) {
      val status = if (c.usado) "USADO" else "DISPONIVEL"
      val infantil = if (c.incluiInfantil) "Sim" else "Nao"
      val validade = if (c.diasExtra > 0) "${c.diasExtra}" else "0"
      val telas = if (c.qtdPerfis == 0) 0 else c.qtdPerfis
      val linha = listOf(
        c.codigo,
        status,
        c.qtdPerfis.toString(),
        telas.toString(),
        infantil,
        validade,
        formatarDataHoraExport(c.criadoEmMs),
        c.usadoPorEmailMascarado,
        formatarDataHoraExport(c.usadoEmMs)
      ).joinToString(";") { escaparCsvCelula(it) }
      sb.append(linha).append('\n')
    }
    return sb.toString()
  }

  internal fun formatarXmlCodigos(
    codigos: List<CodigoAtivacao>,
    filtro: String,
    agoraMs: Long = System.currentTimeMillis()
  ): String {
    val sb = StringBuilder()
    sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    sb.append("<movflix_codigos filtro=\"${escaparXml(filtro)}\" total=\"${codigos.size}\" gerado_em=\"${escaparXml(formatarDataHoraExport(agoraMs))}\">\n")
    for (c in codigos) {
      val status = if (c.usado) "usado" else "disponivel"
      val infantil = if (c.incluiInfantil) "sim" else "nao"
      val telas = if (c.qtdPerfis == 0) 0 else c.qtdPerfis
      sb.append("  <codigo_ativacao>\n")
      sb.append("    <codigo>${escaparXml(c.codigo)}</codigo>\n")
      sb.append("    <status>$status</status>\n")
      sb.append("    <perfis>${c.qtdPerfis}</perfis>\n")
      sb.append("    <telas_simultaneas>$telas</telas_simultaneas>\n")
      sb.append("    <inclui_infantil>$infantil</inclui_infantil>\n")
      sb.append("    <dias_extra>${c.diasExtra}</dias_extra>\n")
      sb.append("    <criado_em>${escaparXml(formatarDataHoraExport(c.criadoEmMs))}</criado_em>\n")
      sb.append("    <usado_por>${escaparXml(c.usadoPorEmailMascarado)}</usado_por>\n")
      sb.append("    <usado_em>${escaparXml(formatarDataHoraExport(c.usadoEmMs))}</usado_em>\n")
      sb.append("  </codigo_ativacao>\n")
    }
    sb.append("</movflix_codigos>\n")
    return sb.toString()
  }

  fun compartilharArquivoCodigos(
    ctx: Context,
    nomeArquivo: String,
    mimeType: String,
    conteudo: String
  ): Result<Unit> = runCatching {
    val pasta = File(ctx.cacheDir, "exports").apply { mkdirs() }
    val arquivo = File(pasta, nomeArquivo)
    arquivo.writeText(conteudo, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", arquivo)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, nomeArquivo)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Enviar $nomeArquivo").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    ctx.startActivity(chooser)
  }

  fun salvarArquivoEmUri(ctx: Context, uri: Uri, conteudo: String): Result<Unit> = runCatching {
    ctx.contentResolver.openOutputStream(uri)?.use { out ->
      out.write(conteudo.toByteArray(Charsets.UTF_8))
      out.flush()
    } ?: error("Não foi possível gravar o arquivo selecionado.")
  }
}
