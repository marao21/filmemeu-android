package com.filmemeu.app.ui

import android.annotation.SuppressLint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.viewinterop.AndroidView

private const val TRAILER_ORIGIN = "https://com.filmemeu.app"

/**
 * Trailer do YouTube embutido com autoplay automatico e audio ligado.
 *
 * Usa iframe explicito com `allow="autoplay; encrypted-media"`, Referer HTTPS
 * valido (`https://com.filmemeu.app`) e User-Agent limpo para rodar liso no
 * WebView do Android (TV Box, Fire Stick, tablet e celular).
 *
 * Protegido contra falhas do processo de renderizacao do WebView
 * (`onRenderProcessGone`) e liberacao segura em `onRelease`.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerEmbutido(
  videoKey: String,
  modifier: Modifier = Modifier,
  visivel: Boolean = true,
  mostrarControlesYoutube: Boolean = false,
  interativo: Boolean = false,
  aoCriarWebView: (WebView?) -> Unit = {},
  aoMudarEstado: (pronto: Boolean, tocando: Boolean, mudo: Boolean) -> Unit = { _, _, _ -> }
) {
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  var renderFalhou by remember(videoKey) { mutableStateOf(false) }

  if (renderFalhou) return

  val html = remember(videoKey, mostrarControlesYoutube) {
    val seguro = videoKey.replace(Regex("[^a-zA-Z0-9_-]"), "")
    val controls = if (mostrarControlesYoutube) "1" else "0"
    val embedUrl = "https://www.youtube.com/embed/$seguro" +
      "?autoplay=1&mute=0&controls=$controls&rel=0&modestbranding=1&playsinline=1" +
      "&loop=1&playlist=$seguro&iv_load_policy=3&fs=0&disablekb=1&enablejsapi=1" +
      "&origin=https%3A%2F%2Fcom.filmemeu.app"

    """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
        <style>
          html, body {
            margin: 0; padding: 0; width: 100%; height: 100%;
            background: #070C17; overflow: hidden;
          }
          .palco {
            position: fixed; inset: 0; overflow: hidden;
          }
          #yt {
            position: absolute;
            top: 50%; left: 50%;
            width: 100vw; height: 56.25vw;
            min-height: 100vh; min-width: 177.78vh;
            transform: translate(-50%, -50%) scale(1.04);
            border: 0;
            pointer-events: none;
          }
        </style>
      </head>
      <body>
        <div class="palco">
          <iframe
            id="yt"
            src="$embedUrl"
            allow="autoplay; encrypted-media; fullscreen; picture-in-picture"
            referrerpolicy="strict-origin-when-cross-origin"
            frameborder="0">
          </iframe>
        </div>
        <script>
          var ytPlayer = null;
          var jaTocou = false;
          var teveErro = false;

          function notificar(pronto, tocando, mudo) {
            try {
              if (window.AndroidTrailer) {
                window.AndroidTrailer.onEstado(!!pronto, !!tocando, !!mudo);
              }
            } catch (_) {}
          }

          function tentarTocarComAudio() {
            if (!ytPlayer) return;
            try {
              ytPlayer.unMute();
              ytPlayer.setVolume(100);
              ytPlayer.playVideo();
            } catch (_) {}
          }

          var tag = document.createElement('script');
          tag.src = 'https://www.youtube.com/iframe_api';
          document.head.appendChild(tag);

          function onYouTubeIframeAPIReady() {
            ytPlayer = new YT.Player('yt', {
              events: {
                onReady: function(e) {
                  if (teveErro) return;
                  tentarTocarComAudio();
                  setTimeout(function() {
                    if (!ytPlayer || teveErro) return;
                    var st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
                    if (st === 1) {
                      jaTocou = true;
                      var m = ytPlayer.isMuted ? ytPlayer.isMuted() : false;
                      notificar(true, true, m);
                    } else if (st !== 3) {
                      tentarTocarComAudio();
                      setTimeout(function() {
                        if (!ytPlayer || teveErro) return;
                        var st2 = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
                        if (st2 !== 1 && st2 !== 3) {
                          try {
                            ytPlayer.mute();
                            ytPlayer.playVideo();
                          } catch (_) {}
                        }
                      }, 1000);
                    }
                  }, 900);
                },
                onStateChange: function(e) {
                  if (teveErro) return;
                  var mudo = ytPlayer && ytPlayer.isMuted ? ytPlayer.isMuted() : false;
                  if (e.data === 1) {
                    jaTocou = true;
                    notificar(true, true, mudo);
                  } else if (e.data === 2) {
                    notificar(true, false, mudo);
                  } else if (e.data === 0) {
                    try { ytPlayer.playVideo(); } catch (_) {}
                  }
                },
                onError: function() {
                  teveErro = true;
                  notificar(false, false, false);
                }
              }
            });
          }

          window.tocarTrailer = function() {
            if (ytPlayer && ytPlayer.playVideo) ytPlayer.playVideo();
          };
          window.tocarComSom = function() {
            tentarTocarComAudio();
          };
          window.pausarTrailer = function() {
            if (ytPlayer && ytPlayer.pauseVideo) ytPlayer.pauseVideo();
          };
          window.mutarTrailer = function() {
            if (ytPlayer && ytPlayer.mute) {
              ytPlayer.mute();
              notificar(!teveErro, ytPlayer.getPlayerState && ytPlayer.getPlayerState() === 1, true);
            }
          };
          window.desmutarTrailer = function() {
            if (ytPlayer && ytPlayer.unMute) {
              ytPlayer.unMute();
              ytPlayer.setVolume(100);
              if (ytPlayer.getPlayerState && ytPlayer.getPlayerState() !== 1) {
                ytPlayer.playVideo();
              }
              notificar(!teveErro, true, false);
            }
          };
        </script>
      </body>
      </html>
    """.trimIndent()
  }

  AndroidView(
    factory = { ctx ->
      runCatching {
        object : WebView(ctx) {
          override fun onTouchEvent(event: MotionEvent?): Boolean =
            if (interativo) super.onTouchEvent(event) else false
        }.apply {
          setBackgroundColor(android.graphics.Color.TRANSPARENT)
          alpha = if (visivel) 1f else 0f
          isFocusable = false
          isFocusableInTouchMode = false
          descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
          isClickable = interativo
          isLongClickable = interativo
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.mediaPlaybackRequiresUserGesture = false
          settings.useWideViewPort = true
          settings.loadWithOverviewMode = true
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
          runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
          webChromeClient = WebChromeClient()
          webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?
            ): Boolean {
              mainHandler.post {
                aoCriarWebView(null)
                aoMudarEstado(false, false, false)
                renderFalhou = true
              }
              if (view != null && view.tag != "destruido") {
                view.tag = "destruido"
                runCatching {
                  (view.parent as? ViewGroup)?.removeView(view)
                  view.destroy()
                }
              }
              return true
            }
          }
          addJavascriptInterface(
            object {
              @JavascriptInterface
              fun onEstado(pronto: Boolean, tocando: Boolean, mudo: Boolean) {
                mainHandler.post {
                  aoMudarEstado(pronto, tocando, mudo)
                }
              }
            },
            "AndroidTrailer"
          )
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
          }
          loadDataWithBaseURL(
            TRAILER_ORIGIN,
            html,
            "text/html",
            "UTF-8",
            null
          )
          aoCriarWebView(this)
        }
      }.getOrElse {
        aoCriarWebView(null)
        View(ctx)
      }
    },
    update = { view ->
      if (view is WebView) {
        val alvoAlpha = if (visivel) 1f else 0f
        if (view.alpha != alvoAlpha) view.alpha = alvoAlpha
      }
    },
    onRelease = { view ->
      aoCriarWebView(null)
      if (view is WebView && view.tag != "destruido") {
        view.tag = "destruido"
        runCatching {
          view.removeJavascriptInterface("AndroidTrailer")
          view.webChromeClient = null
          view.stopLoading()
          view.onPause()
          view.removeAllViews()
          (view.parent as? ViewGroup)?.removeView(view)
        }
        mainHandler.post {
          runCatching { view.destroy() }
        }
      }
    },
    modifier = modifier.focusProperties { canFocus = false }
  )
}

/**
 * Player vertical de Shorts/Clipes (9:16 em tela cheia para celular).
 *
 * - Preenche a altura vertical inteira (crop estilo TikTok/Reels/Netflix Clipes)
 * - Retorna false em onTouchEvent para o gesto de arrastar de baixo para cima ir direto ao VerticalPager
 * - Toca apenas quando [ativo] && ![pausadoPeloUsuario]
 * - Reporta progresso em segundos (limitado a 1-2 minutos por clipe) e sinaliza fim ou erro
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerShortEmbutido(
  videoKey: String,
  ativo: Boolean,
  pausadoPeloUsuario: Boolean,
  mutado: Boolean,
  duracaoMaximaSeg: Int = 120,
  modifier: Modifier = Modifier,
  visivel: Boolean = true,
  aoMudarEstado: (pronto: Boolean, tocando: Boolean, mudo: Boolean) -> Unit = { _, _, _ -> },
  aoProgresso: (atualSeg: Float, totalSeg: Float) -> Unit = { _, _ -> },
  aoTerminarClipe: () -> Unit = {},
  aoErro: () -> Unit = {}
) {
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  var renderFalhou by remember(videoKey) { mutableStateOf(false) }
  var webViewRef by remember(videoKey) { mutableStateOf<WebView?>(null) }

  val ativoAtual by androidx.compose.runtime.rememberUpdatedState(ativo)
  val pausadoAtual by androidx.compose.runtime.rememberUpdatedState(pausadoPeloUsuario)
  val mutadoAtual by androidx.compose.runtime.rememberUpdatedState(mutado)
  val aoMudarEstadoAtual by androidx.compose.runtime.rememberUpdatedState(aoMudarEstado)
  val aoProgressoAtual by androidx.compose.runtime.rememberUpdatedState(aoProgresso)
  val aoTerminarAtual by androidx.compose.runtime.rememberUpdatedState(aoTerminarClipe)
  val aoErroAtual by androidx.compose.runtime.rememberUpdatedState(aoErro)

  if (renderFalhou) return

  val html = remember(videoKey, duracaoMaximaSeg) {
    val seguro = videoKey.replace(Regex("[^a-zA-Z0-9_-]"), "")
    val embedUrl = "https://www.youtube.com/embed/$seguro" +
      "?autoplay=0&mute=1&controls=0&rel=0&modestbranding=1&playsinline=1" +
      "&iv_load_policy=3&fs=0&disablekb=1&enablejsapi=1" +
      "&origin=https%3A%2F%2Fcom.filmemeu.app"

    """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
        <style>
          html, body {
            margin: 0; padding: 0; width: 100%; height: 100%;
            background: #070C17; overflow: hidden;
          }
          .palco {
            position: fixed; inset: 0; overflow: hidden;
          }
          #yt {
            position: absolute;
            top: 50%; left: 50%;
            width: 100vw; height: 56.25vw;
            min-height: 100vh; min-width: 177.78vh;
            transform: translate(-50%, -50%) scale(1.06);
            border: 0;
            pointer-events: none;
          }
        </style>
      </head>
      <body>
        <div class="palco">
          <iframe
            id="yt"
            src="$embedUrl"
            allow="autoplay; encrypted-media; fullscreen; picture-in-picture"
            referrerpolicy="strict-origin-when-cross-origin"
            frameborder="0">
          </iframe>
        </div>
        <script>
          var ytPlayer = null;
          var pronto = false;
          var teveErro = false;
          var desejaTocar = false;
          var desejaMudo = false;
          var fimNotificado = false;
          var limiteSeg = $duracaoMaximaSeg;

          function notificarEstado(p, tocando, mudo) {
            try {
              if (window.AndroidShort) {
                window.AndroidShort.onEstado(!!p, !!tocando, !!mudo);
              }
            } catch (_) {}
          }

          function aplicarEstado() {
            if (!ytPlayer || !pronto || teveErro) return;
            try {
              if (desejaMudo) {
                if (ytPlayer.mute) ytPlayer.mute();
              } else {
                if (ytPlayer.unMute) ytPlayer.unMute();
                if (ytPlayer.setVolume) ytPlayer.setVolume(100);
              }
              var st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
              if (desejaTocar) {
                if (st !== 1 && st !== 3 && ytPlayer.playVideo) {
                  ytPlayer.playVideo();
                }
              } else {
                if ((st === 1 || st === 3) && ytPlayer.pauseVideo) {
                  ytPlayer.pauseVideo();
                }
              }
            } catch (_) {}
          }

          setInterval(function() {
            if (!ytPlayer || !pronto || teveErro || !desejaTocar) return;
            try {
              var st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
              if (st === 1) {
                var atual = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0;
                var totalRaw = ytPlayer.getDuration ? ytPlayer.getDuration() : limiteSeg;
                var total = totalRaw > 0 ? Math.min(totalRaw, limiteSeg) : limiteSeg;
                if (window.AndroidShort) {
                  window.AndroidShort.onProgresso(atual, total);
                }
                if (atual >= limiteSeg && !fimNotificado) {
                  fimNotificado = true;
                  if (window.AndroidShort) window.AndroidShort.onFim();
                }
              }
            } catch (_) {}
          }, 250);

          var tag = document.createElement('script');
          tag.src = 'https://www.youtube.com/iframe_api';
          document.head.appendChild(tag);

          function onYouTubeIframeAPIReady() {
            ytPlayer = new YT.Player('yt', {
              events: {
                onReady: function() {
                  if (teveErro) return;
                  pronto = true;
                  notificarEstado(true, false, desejaMudo);
                  aplicarEstado();
                  setTimeout(function() {
                    if (!ytPlayer || teveErro || !desejaTocar) return;
                    var st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
                    if (st !== 1 && st !== 3 && !desejaMudo) {
                      try {
                        ytPlayer.mute();
                        ytPlayer.playVideo();
                        notificarEstado(true, true, true);
                      } catch (_) {}
                    }
                  }, 1100);
                },
                onStateChange: function(e) {
                  if (teveErro) return;
                  var mudo = ytPlayer && ytPlayer.isMuted ? ytPlayer.isMuted() : desejaMudo;
                  if (e.data === 1) {
                    fimNotificado = false;
                    notificarEstado(true, true, mudo);
                  } else if (e.data === 2) {
                    notificarEstado(true, false, mudo);
                  } else if (e.data === 0) {
                    if (!fimNotificado && window.AndroidShort) {
                      fimNotificado = true;
                      window.AndroidShort.onFim();
                    }
                  }
                },
                onError: function() {
                  teveErro = true;
                  notificarEstado(false, false, false);
                  try {
                    if (window.AndroidShort) window.AndroidShort.onErro();
                  } catch (_) {}
                }
              }
            });
          }

          window.syncShort = function(tocar, mudo) {
            desejaTocar = !!tocar;
            desejaMudo = !!mudo;
            aplicarEstado();
          };
          window.reiniciarShort = function() {
            fimNotificado = false;
            try {
              if (ytPlayer && ytPlayer.seekTo) ytPlayer.seekTo(0, true);
            } catch (_) {}
          };
        </script>
      </body>
      </html>
    """.trimIndent()
  }

  androidx.compose.runtime.LaunchedEffect(webViewRef, ativo, pausadoPeloUsuario, mutado) {
    val wv = webViewRef ?: return@LaunchedEffect
    val deveTocar = ativo && !pausadoPeloUsuario
    runCatching {
      if (ativo) wv.onResume()
      wv.evaluateJavascript("if(window.syncShort) window.syncShort($deveTocar, $mutado);", null)
    }
  }

  AndroidView(
    factory = { ctx ->
      runCatching {
        object : WebView(ctx) {
          override fun onTouchEvent(event: MotionEvent?): Boolean = false
        }.apply {
          setBackgroundColor(android.graphics.Color.TRANSPARENT)
          alpha = if (visivel) 1f else 0f
          isFocusable = false
          isFocusableInTouchMode = false
          descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
          isClickable = false
          isLongClickable = false
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.mediaPlaybackRequiresUserGesture = false
          settings.useWideViewPort = true
          settings.loadWithOverviewMode = true
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
          runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
          webChromeClient = WebChromeClient()
          webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?
            ): Boolean {
              mainHandler.post {
                webViewRef = null
                aoMudarEstadoAtual(false, false, false)
                renderFalhou = true
              }
              runCatching {
                (view?.parent as? ViewGroup)?.removeView(view)
                view?.destroy()
              }
              return true
            }
          }
          addJavascriptInterface(
            object {
              @JavascriptInterface
              fun onEstado(pronto: Boolean, tocando: Boolean, mudo: Boolean) {
                mainHandler.post {
                  aoMudarEstadoAtual(pronto, tocando, mudo)
                }
              }

              @JavascriptInterface
              fun onProgresso(atual: Float, total: Float) {
                mainHandler.post {
                  aoProgressoAtual(atual, total)
                }
              }

              @JavascriptInterface
              fun onFim() {
                mainHandler.post {
                  aoTerminarAtual()
                }
              }

              @JavascriptInterface
              fun onErro() {
                mainHandler.post {
                  aoErroAtual()
                }
              }
            },
            "AndroidShort"
          )
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
          }
          loadDataWithBaseURL(
            TRAILER_ORIGIN,
            html,
            "text/html",
            "UTF-8",
            null
          )
          webViewRef = this
          val deveTocarInicial = ativoAtual && !pausadoAtual
          postDelayed({
            runCatching {
              evaluateJavascript(
                "if(window.syncShort) window.syncShort($deveTocarInicial, $mutadoAtual);",
                null
              )
            }
          }, 350)
        }
      }.getOrElse {
        View(ctx)
      }
    },
    update = { view ->
      if (view is WebView) {
        val alvoAlpha = if (visivel) 1f else 0f
        if (view.alpha != alvoAlpha) view.alpha = alvoAlpha
        val deveTocar = ativo && !pausadoPeloUsuario
        runCatching {
          view.evaluateJavascript("if(window.syncShort) window.syncShort($deveTocar, $mutado);", null)
        }
      }
    },
    onRelease = { view ->
      webViewRef = null
      if (view is WebView) {
        runCatching {
          view.removeJavascriptInterface("AndroidShort")
          view.webChromeClient = null
          view.stopLoading()
          view.onPause()
          view.clearHistory()
          view.removeAllViews()
          (view.parent as? ViewGroup)?.removeView(view)
          view.destroy()
        }
      }
    },
    modifier = modifier.focusProperties { canFocus = false }
  )
}

