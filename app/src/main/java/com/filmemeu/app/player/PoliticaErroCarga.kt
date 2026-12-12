package com.filmemeu.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * Politica de erros de rede do ExoPlayer com falha rapida para codigos HTTP
 * definitivos (403, 404, 410, 451) e erros 5xx em TV ao vivo (como 504),
 * evitando novas tentativas inuteis antes de acionar os links reserva.
 */
@OptIn(UnstableApi::class)
class PoliticaErroCarga(
  private val aoVivoProvider: () -> Boolean
) : DefaultLoadErrorHandlingPolicy() {

  override fun getMinimumLoadableRetryCount(dataType: Int): Int =
    if (aoVivoProvider()) 1 else 2

  override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
    val codigo = extrairCodigoHttp(loadErrorInfo.exception)
    if (codigo != null) {
      atrasoParaCodigoHttp(codigo, aoVivoProvider(), loadErrorInfo.errorCount)?.let { return it }
    }
    return super.getRetryDelayMsFor(loadErrorInfo)
  }

  companion object {
    internal fun atrasoParaCodigoHttp(codigo: Int, aoVivo: Boolean, errorCount: Int): Long? {
      if (codigo == 401 || codigo == 403 || codigo == 404 || codigo == 410 || codigo == 451) {
        return C.TIME_UNSET
      }
      if (codigo in 500..599) {
        if (aoVivo) return C.TIME_UNSET
        return if (errorCount <= 1) 400L else C.TIME_UNSET
      }
      return null
    }

    internal fun extrairCodigoHttp(erro: Throwable?): Int? {
      var atual: Throwable? = erro
      var profundidade = 0
      while (atual != null && profundidade < 8) {
        if (atual is HttpDataSource.InvalidResponseCodeException) {
          return atual.responseCode
        }
        atual = atual.cause
        profundidade++
      }
      return null
    }
  }
}
