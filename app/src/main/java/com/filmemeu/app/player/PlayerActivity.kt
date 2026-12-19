package com.filmemeu.app.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import android.view.KeyEvent as AndroidKeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.filmemeu.app.MainActivity
import com.filmemeu.app.data.AnuncioSistema
import com.filmemeu.app.data.ClassificacaoIndicativa
import com.filmemeu.app.data.Conta
import com.filmemeu.app.data.EstiloLegenda
import com.filmemeu.app.data.Fonte
import com.filmemeu.app.data.Fontes
import com.filmemeu.app.data.Guardados
import com.filmemeu.app.data.Iptv
import com.filmemeu.app.data.LegendaOpcao
import com.filmemeu.app.data.Legendas
import com.filmemeu.app.data.LicencaAcesso
import com.filmemeu.app.data.Marca
import com.filmemeu.app.data.PainelAdmin
import com.filmemeu.app.data.PreferenciasLegenda
import com.filmemeu.app.data.Progresso
import com.filmemeu.app.data.ResultadoTelaPlayer
import com.filmemeu.app.data.StreamCanalTv
import com.filmemeu.app.data.TamanhoLegenda
import com.filmemeu.app.data.Tipo
import com.filmemeu.app.data.Tmdb
import com.filmemeu.app.net.Http
import com.filmemeu.app.ui.Cor
import com.filmemeu.app.ui.LogoDoTitulo
import com.filmemeu.app.ui.ModalLimiteTelasPlayer
import com.filmemeu.app.ui.Rodinha
import com.filmemeu.app.ui.Vao
import com.filmemeu.app.ui.rememberEhTv
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/** Opcao de audio disponivel no player (via servidor/idioma alternativo ou faixa embutida). */
internal data class OpcaoAudioPlayer(
  val chave: String,
  val rotulo: String,
  val idiomaNormalizado: String,
  val fonte: Fonte? = null,
  val idiomaAlvoEmbutido: String? = null,
  val grupoEmbutido: TrackGroup? = null,
  val indiceFaixaEmbutida: Int = 0
)

private fun normalizarCodigoIdioma(raw: String?): String {
  val n = raw?.trim()?.lowercase().orEmpty()
  return when {
    n.isEmpty() -> "pt-br"
    n == "por" || n == "pob" || n == "pt" || n.startsWith("pt-") || n.contains("dub") || n.contains("portugu") -> "pt-br"
    n == "eng" || n == "en" || n.startsWith("en-") || n.contains("ingl") || n.contains("english") -> "en-us"
    n == "spa" || n == "es" || n.startsWith("es-") -> "es"
    n == "kor" || n == "ko" -> "ko"
    n == "jpn" || n == "ja" -> "ja"
    else -> n
  }
}

private fun idiomasEquivalentes(a: String?, b: String?): Boolean =
  normalizarCodigoIdioma(a) == normalizarCodigoIdioma(b)

internal fun ehAudioInglesOuOriginal(idioma: String?): Boolean {
  val n = normalizarCodigoIdioma(idioma)
  return n == "en-us" || n == "orig" || n.startsWith("en")
}

internal fun fonteSuportaPortugues(fonte: Fonte): Boolean =
  normalizarCodigoIdioma(fonte.idioma).startsWith("pt") ||
    fonte.idiomasEmbutidos.any { normalizarCodigoIdioma(it).startsWith("pt") }

internal fun escolherIndiceAudioEmbutidoAutomatico(
  idiomasDisponiveis: List<String>,
  selecionadoAtual: String?,
  idiomaAtual: String
): Int? {
  if (idiomasDisponiveis.size <= 1 || selecionadoAtual == null) return null
  val selNorm = normalizarCodigoIdioma(selecionadoAtual)
  val querPt = normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
  if (querPt && !selNorm.startsWith("pt")) {
    val idxPt = idiomasDisponiveis.indexOfFirst { normalizarCodigoIdioma(it).startsWith("pt") }
    if (idxPt >= 0) return idxPt
  }
  val querEn = ehAudioInglesOuOriginal(idiomaAtual)
  if (querEn && !selNorm.startsWith("en")) {
    val idxEn = idiomasDisponiveis.indexOfFirst { normalizarCodigoIdioma(it).startsWith("en") }
    if (idxEn >= 0) return idxEn
  }
  return null
}

internal fun filtrarServidoresParaMenu(
  fontes: List<Fonte>,
  idiomaAtual: String
): List<Fonte> {
  val distintas = fontes.distinctBy { it.url }
  val querPortugues = normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
  if (!querPortugues) return distintas
  val somentePt = distintas.filter { fonteSuportaPortugues(it) }
  return if (somentePt.isNotEmpty()) somentePt else distintas
}

internal fun montarOpcoesAudioPlayer(
  fontesDisponiveis: List<Fonte>,
  faixasAudioEmbutidas: List<OpcaoAudioPlayer>,
  idiomaAtual: String
): List<OpcaoAudioPlayer> {
  val mapa = LinkedHashMap<String, OpcaoAudioPlayer>()
  val incluirEmbutidas = faixasAudioEmbutidas.size > 1
  if (incluirEmbutidas) {
    for (op in faixasAudioEmbutidas) {
      val norm = normalizarCodigoIdioma(op.idiomaNormalizado)
      if (!mapa.containsKey(norm)) {
        mapa[norm] = op.copy(idiomaNormalizado = norm)
      }
    }
  }
  for (f in fontesDisponiveis) {
    if (f.idiomasEmbutidos.size > 1) {
      for (embLang in f.idiomasEmbutidos) {
        val norm = normalizarCodigoIdioma(embLang)
        if (!mapa.containsKey(norm)) {
          mapa[norm] = OpcaoAudioPlayer(
            chave = "srv_$norm",
            rotulo = Fonte.rotuloDeIdioma(norm),
            idiomaNormalizado = norm,
            fonte = f,
            idiomaAlvoEmbutido = norm
          )
        }
      }
    } else {
      val norm = normalizarCodigoIdioma(f.idioma)
      if (!mapa.containsKey(norm)) {
        mapa[norm] = OpcaoAudioPlayer(
          chave = "srv_$norm",
          rotulo = Fonte.rotuloDeIdioma(norm),
          idiomaNormalizado = norm,
          fonte = f,
          idiomaAlvoEmbutido = null
        )
      }
    }
  }
  if (mapa.isEmpty()) {
    val norm = normalizarCodigoIdioma(idiomaAtual)
    mapa[norm] = OpcaoAudioPlayer(
      chave = "srv_$norm",
      rotulo = Fonte.rotuloDeIdioma(norm),
      idiomaNormalizado = norm
    )
  }
  return mapa.values.sortedBy { op ->
    val n = normalizarCodigoIdioma(op.idiomaNormalizado)
    when {
      n.startsWith("pt") -> 0
      n.startsWith("en") -> 1
      n == "orig" -> 2
      else -> 3
    }
  }
}

internal fun prioridadeServidorFailover(nome: String?, ehHls: Boolean): Int = when {
  nome.equals("OK.ru", ignoreCase = true) -> 0
  nome.equals("WatchPlay", ignoreCase = true) -> 1
  nome.equals("VIP Player", ignoreCase = true) -> 2
  nome.equals("Blogger", ignoreCase = true) -> 2
  nome.equals("MegaEmbed", ignoreCase = true) -> 3
  nome.equals("Vidy", ignoreCase = true) -> 6
  ehHls -> 4
  else -> 5
}

internal fun ordenarCandidatosFailover(
  fontes: List<Fonte>,
  idiomaAtual: String,
  nomeServidorAtual: String
): List<Fonte> {
  val inglesAtual = ehAudioInglesOuOriginal(idiomaAtual)
  return fontes.sortedWith(
    compareBy<Fonte>(
      {
        when {
          idiomasEquivalentes(it.idioma, idiomaAtual) -> 0
          inglesAtual && ehAudioInglesOuOriginal(it.idioma) -> 0
          else -> 1
        }
      },
      {
        if (nomeServidorAtual.isNotBlank() &&
          it.nome?.equals(nomeServidorAtual, ignoreCase = true) == true
        ) 1 else 0
      },
      { prioridadeServidorFailover(it.nome, it.ehHls) }
    )
  )
}

internal const val LIMITE_PAUSA_INATIVA_MS = 5L * 60L * 1000L
internal const val INTERVALO_SALVAR_LOCAL_MS = 10_000L
internal const val INTERVALO_SALVAR_NUVEM_MS = 600_000L // 10 minutos
internal const val DEBOUNCE_SEEK_NUVEM_MS = 1_200L
internal const val LIMIAR_DEDUP_POSICAO_NUVEM_MS = 3_000L

internal fun deveEnviarCheckpointPeriodicoNuvem(
  ultimoEnvioNuvemElapsedMs: Long,
  agoraElapsedMs: Long,
  terminouAgora: Boolean,
  jaEnviouTerminouNuvem: Boolean,
  intervaloNuvemMs: Long = INTERVALO_SALVAR_NUVEM_MS
): Boolean {
  if (terminouAgora && !jaEnviouTerminouNuvem) return true
  if (agoraElapsedMs < ultimoEnvioNuvemElapsedMs) return true
  return (agoraElapsedMs - ultimoEnvioNuvemElapsedMs) >= intervaloNuvemMs
}

internal fun deveDescartarEnvioNuvemDuplicado(
  posicaoAtualMs: Long,
  ultimaPosicaoEnviadaMs: Long,
  temporadaAtual: Int,
  episodioAtual: Int,
  ultimoEpEnviado: Pair<Int, Int>?,
  terminouAtual: Boolean,
  ultimoTerminouEnviado: Boolean,
  serieFinalizadaAtual: Boolean,
  ultimaSerieFinalizadaEnviada: Boolean,
  limiarPosicaoMs: Long = LIMIAR_DEDUP_POSICAO_NUVEM_MS
): Boolean {
  if (ultimaPosicaoEnviadaMs < 0L) return false
  if (ultimoEpEnviado != (temporadaAtual to episodioAtual)) return false
  if (terminouAtual != ultimoTerminouEnviado) return false
  if (serieFinalizadaAtual && !ultimaSerieFinalizadaEnviada) return false
  return kotlin.math.abs(posicaoAtualMs - ultimaPosicaoEnviadaMs) < limiarPosicaoMs
}

internal fun deveContarPausaInativa(
  abertura: Boolean,
  videoPronto: Boolean,
  seekInicialPendente: Boolean,
  emAnuncioVideo: Boolean,
  trocandoServidor: Boolean,
  comFalha: Boolean,
  estaTocando: Boolean,
  playWhenReady: Boolean,
  modoAvancoTvAtivo: Boolean
): Boolean =
  !abertura &&
    videoPronto &&
    !seekInicialPendente &&
    !emAnuncioVideo &&
    !trocandoServidor &&
    !comFalha &&
    !estaTocando &&
    !playWhenReady &&
    !modoAvancoTvAtivo

/**
 * Player fullscreen do MovFlix com:
 * - Troca automatica de espelhos em caso de queda de servidor;
 * - Botao de idiomas de audio (quando houver mais de um idioma no stream/servidores);
 * - Legendas reais estilo Netflix (atalhos na barra inferior + modal Audio e Legendas +
 *   personalizacao de tamanho e estilo: sombra, branco com preto, amarelo com preto, preto com branco);
 * - Navegacao D-pad e botao Voltar/Mouse-Back sem perda de cursor na TV Box.
 */
class PlayerActivity : ComponentActivity() {

  private var ignorarUpMouseBack = false
  private var aoReceberDpadNaJanela: (() -> Boolean)? = null

  companion object {
    private const val URL = "url"
    private const val REFERER = "referer"
    private const val TITULO = "titulo"
    private const val CARTAZ = "cartaz"
    private const val FUNDO = "fundo"
    private const val TIPO = "tipo"
    private const val ID = "id"
    private const val TEMPORADA = "temporada"
    private const val EPISODIO = "episodio"
    private const val POSICAO = "posicao"
    private const val INICIAR_DO_INICIO = "iniciar_do_inicio"
    private const val AO_VIVO = "ao_vivo"
    private const val USER_AGENT = "user_agent"
    private const val CATEGORIA_CANAL = "categoria_canal"
    private const val ALTERNATIVAS_TV = "alternativas_tv"
    private const val CANAL_INDICE = "canal_indice"

    private fun parseAlternativasTv(
      raw: String?,
      urlPrincipal: String?,
      refererPrincipal: String?,
      userAgentPrincipal: String?
    ): List<StreamCanalTv> {
      val vistos = LinkedHashSet<String>()
      val saida = ArrayList<StreamCanalTv>()
      fun adicionar(url: String?, referer: String?, ua: String?) {
        val limpa = url?.trim().orEmpty()
        if (limpa.isNotEmpty() && vistos.add(limpa)) {
          saida.add(StreamCanalTv(limpa, referer?.takeIf { it.isNotBlank() }, ua?.takeIf { it.isNotBlank() }))
        }
      }
      adicionar(urlPrincipal, refererPrincipal, userAgentPrincipal)
      if (!raw.isNullOrBlank()) {
        runCatching {
          val arr = JSONArray(raw)
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            adicionar(
              url = obj.optString("u"),
              referer = obj.optString("r"),
              ua = obj.optString("ua")
            )
          }
        }
      }
      return saida
    }

    fun abrir(
      ctx: Context,
      url: String?,
      referer: String?,
      titulo: String,
      cartaz: String?,
      tipo: Tipo,
      id: Int,
      temporada: Int,
      episodio: Int,
      posicao: Long,
      fundo: String? = null,
      iniciarDoInicio: Boolean = false,
      aoVivo: Boolean = false,
      userAgent: String? = null,
      categoriaCanal: String? = null,
      alternativasTv: List<StreamCanalTv> = emptyList(),
      canalIndice: Int = 0
    ) {
      val i = Intent(ctx, PlayerActivity::class.java)
      if (!url.isNullOrBlank()) i.putExtra(URL, url)
      i.putExtra(REFERER, referer)
      i.putExtra(TITULO, titulo)
      i.putExtra(CARTAZ, cartaz)
      if (!fundo.isNullOrBlank()) i.putExtra(FUNDO, fundo)
      i.putExtra(TIPO, tipo.chave)
      i.putExtra(ID, id)
      i.putExtra(TEMPORADA, temporada)
      i.putExtra(EPISODIO, episodio)
      i.putExtra(POSICAO, posicao)
      i.putExtra(INICIAR_DO_INICIO, iniciarDoInicio)
      i.putExtra(AO_VIVO, aoVivo)
      if (!userAgent.isNullOrBlank()) i.putExtra(USER_AGENT, userAgent)
      if (!categoriaCanal.isNullOrBlank()) i.putExtra(CATEGORIA_CANAL, categoriaCanal)
      i.putExtra(CANAL_INDICE, canalIndice)
      if (alternativasTv.isNotEmpty()) {
        val arr = JSONArray()
        alternativasTv.take(20).forEach { s ->
          arr.put(
            JSONObject()
              .put("u", s.url)
              .apply {
                if (!s.referer.isNullOrBlank()) put("r", s.referer)
                if (!s.userAgent.isNullOrBlank()) put("ua", s.userAgent)
              }
          )
        }
        i.putExtra(ALTERNATIVAS_TV, arr.toString())
      }
      ctx.startActivity(i)
    }
  }

  override fun onCreate(estado: Bundle?) {
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )
    super.onCreate(estado)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    ativarTelaCheiaImersiva()

    val url = intent.getStringExtra(URL)
    val referer = intent.getStringExtra(REFERER)
    val titulo = intent.getStringExtra(TITULO) ?: ""
    val cartaz = intent.getStringExtra(CARTAZ)
    val fundo = intent.getStringExtra(FUNDO)
    val tipo = Tipo.de(intent.getStringExtra(TIPO))
    val id = intent.getIntExtra(ID, 0)
    val temporada = intent.getIntExtra(TEMPORADA, 1)
    val episodio = intent.getIntExtra(EPISODIO, 1)
    val posicao = intent.getLongExtra(POSICAO, 0L)
    val iniciarDoInicio = intent.getBooleanExtra(INICIAR_DO_INICIO, false)
    val aoVivo = intent.getBooleanExtra(AO_VIVO, false)
    val userAgent = intent.getStringExtra(USER_AGENT)
    val categoriaCanal = intent.getStringExtra(CATEGORIA_CANAL)
    val canalIndice = intent.getIntExtra(CANAL_INDICE, 0)
    val alternativasTv = if (aoVivo) {
      parseAlternativasTv(intent.getStringExtra(ALTERNATIVAS_TV), url, referer, userAgent)
    } else {
      emptyList()
    }

    if (url.isNullOrBlank() && id <= 0) {
      finish()
      return
    }

    setContent {
      Palco(
        url = url,
        referer = referer,
        titulo = titulo,
        cartaz = cartaz,
        fundo = fundo,
        tipo = tipo,
        id = id,
        temporada = temporada,
        episodio = episodio,
        posicao = posicao,
        iniciarDoInicio = iniciarDoInicio,
        aoVivo = aoVivo,
        userAgent = userAgent,
        categoriaCanal = categoriaCanal,
        alternativasTv = alternativasTv,
        canalIndice = canalIndice,
        aoRegistrarInterceptorDpad = { interceptor ->
          aoReceberDpadNaJanela = interceptor
        },
        aoSairParaInicio = {
          val inicioIntent = Intent(this@PlayerActivity, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_IR_PARA_INICIO, true)
          }
          startActivity(inicioIntent)
          finish()
        },
        aoSair = { finish() }
      )
    }
  }

  override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
    if ((ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS ||
        ev.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE) &&
      (ev.actionButton == MotionEvent.BUTTON_BACK || ev.actionButton == MotionEvent.BUTTON_SECONDARY)
    ) {
      if (ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS) {
        onBackPressedDispatcher.onBackPressed()
      }
      return true
    }
    return super.dispatchGenericMotionEvent(ev)
  }

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
      val temBotaoBack = (ev.buttonState and (MotionEvent.BUTTON_BACK or MotionEvent.BUTTON_SECONDARY)) != 0
      val temPrimario = (ev.buttonState and MotionEvent.BUTTON_PRIMARY) != 0
      if (temBotaoBack && !temPrimario) {
        ignorarUpMouseBack = true
        onBackPressedDispatcher.onBackPressed()
        return true
      }
    } else if (ignorarUpMouseBack) {
      if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
        ignorarUpMouseBack = false
      }
      return true
    }
    return super.dispatchTouchEvent(ev)
  }

  override fun dispatchKeyEvent(event: AndroidKeyEvent): Boolean {
    if (event.action == AndroidKeyEvent.ACTION_DOWN && ehTeclaNavegacaoDpadPlayer(event.keyCode)) {
      if (aoReceberDpadNaJanela?.invoke() == true) {
        return true
      }
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) ativarTelaCheiaImersiva()
  }

  private fun ativarTelaCheiaImersiva() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode =
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isNavigationBarContrastEnforced = false
    }
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
    controller.hide(WindowInsetsCompat.Type.statusBars())
  }
}

private fun ehTeclaNavegacaoDpadPlayer(keyCode: Int): Boolean = when (keyCode) {
  AndroidKeyEvent.KEYCODE_DPAD_UP,
  AndroidKeyEvent.KEYCODE_DPAD_DOWN,
  AndroidKeyEvent.KEYCODE_DPAD_LEFT,
  AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
  AndroidKeyEvent.KEYCODE_DPAD_CENTER,
  AndroidKeyEvent.KEYCODE_ENTER,
  AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
  AndroidKeyEvent.KEYCODE_BUTTON_A -> true
  else -> false
}

@kotlin.OptIn(UnstableApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun Palco(
  url: String?,
  referer: String?,
  titulo: String,
  cartaz: String?,
  fundo: String?,
  tipo: Tipo,
  id: Int,
  temporada: Int,
  episodio: Int,
  posicao: Long,
  iniciarDoInicio: Boolean,
  aoVivo: Boolean = false,
  userAgent: String? = null,
  categoriaCanal: String? = null,
  alternativasTv: List<StreamCanalTv> = emptyList(),
  canalIndice: Int = 0,
  aoRegistrarInterceptorDpad: ((() -> Boolean)?) -> Unit = {},
  aoSairParaInicio: () -> Unit = {},
  aoSair: () -> Unit
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val inputMode = LocalInputModeManager.current
  val ehTv = rememberEhTv()
  val escopo = rememberCoroutineScope()

  val focoOculto = remember { FocusRequester() }
  val focoVoltar = remember { FocusRequester() }
  val focoReiniciar = remember { FocusRequester() }
  val focoOpcoes = remember { FocusRequester() }
  val focoProximo = remember { FocusRequester() }
  val focoPlayPause = remember { FocusRequester() }
  val focoCanalAnterior = remember { FocusRequester() }
  val focoProximoCanal = remember { FocusRequester() }
  val focoTrilho = remember { FocusRequester() }
  val focoBtnOutro = remember { FocusRequester() }
  val focoBtnEstilo = remember { FocusRequester() }
  val focoTentarNovamente = remember { FocusRequester() }

  var ocultoTemFoco by remember { mutableStateOf(false) }
  var controleTemFoco by remember { mutableStateOf(false) }
  var trilhoTemFoco by remember { mutableStateOf(false) }
  var proximoFocado by remember { mutableStateOf(false) }
  var painelAudioTemFoco by remember { mutableStateOf(false) }
  var painelEstiloTemFoco by remember { mutableStateOf(false) }
  var falhaTemFoco by remember { mutableStateOf(false) }
  var recuperarFocoPainelAudio by remember { mutableStateOf<(() -> Unit)?>(null) }
  var recuperarFocoPainelEstilo by remember { mutableStateOf<(() -> Unit)?>(null) }

  val filaCanaisTv = remember(aoVivo) {
    if (aoVivo) Iptv.filaTvAtiva else emptyList()
  }
  var indiceCanalAtual by remember {
    mutableIntStateOf(
      if (filaCanaisTv.isNotEmpty()) canalIndice.coerceIn(0, filaCanaisTv.lastIndex) else 0
    )
  }
  var tituloCanalAtual by remember { mutableStateOf(titulo) }
  var categoriaCanalAtual by remember { mutableStateOf(categoriaCanal) }
  var direcaoAutoPulo by remember { mutableIntStateOf(1) }
  var avisoTrocaCanal by remember { mutableStateOf<String?>(null) }
  val canaisTentadosCiclo = remember { HashSet<Int>() }

  val temNavegacaoCanais = aoVivo && filaCanaisTv.size > 1
  val indiceCanalAnterior = if (temNavegacaoCanais) {
    (indiceCanalAtual - 1 + filaCanaisTv.size) % filaCanaisTv.size
  } else {
    -1
  }
  val indiceProximoCanal = if (temNavegacaoCanais) {
    (indiceCanalAtual + 1) % filaCanaisTv.size
  } else {
    -1
  }
  val canalAnterior = filaCanaisTv.getOrNull(indiceCanalAnterior)
  val proximoCanal = filaCanaisTv.getOrNull(indiceProximoCanal)

  var urlAtual by remember { mutableStateOf(url ?: "") }
  var refererAtual by remember { mutableStateOf(referer) }
  var ehHlsAtual by remember { mutableStateOf(true) }
  var idiomaAtual by remember { mutableStateOf("pt-br") }
  var idiomaDesejadoAoCarregar by remember { mutableStateOf<String?>(null) }
  var tentativa by remember { mutableIntStateOf(0) }
  var tentouRenovar by remember { mutableStateOf(false) }
  var jaSaiuPorFalha by remember { mutableStateOf(false) }
  val refererRef = remember { AtomicReference(referer) }
  val userAgentRef = remember { AtomicReference(userAgent) }
  val cookieRef = remember { AtomicReference<String?>(null) }

  val fontesTvIniciais = remember(aoVivo, url, alternativasTv) {
    if (!aoVivo) {
      emptyList()
    } else {
      val lista = if (alternativasTv.isNotEmpty()) {
        alternativasTv
      } else {
        listOfNotNull(url?.takeIf { it.isNotBlank() }?.let { StreamCanalTv(it, referer, userAgent) })
      }
      lista.mapIndexed { idx, s ->
        val pareceHls = s.url.contains(".m3u8", ignoreCase = true) ||
          s.url.contains("/hls/", ignoreCase = true)
        Fonte(
          tipo = tipo,
          id = 0,
          temporada = 1,
          episodio = 1,
          url = s.url,
          referer = s.referer,
          nome = "Link ${idx + 1}",
          ehHls = pareceHls,
          idioma = "pt-br"
        )
      }
    }
  }
  val userAgentsPorUrl = remember {
    mutableStateMapOf<String, String?>().apply {
      if (aoVivo) {
        if (!url.isNullOrBlank()) put(url, userAgent)
        alternativasTv.forEach { put(it.url, it.userAgent) }
      }
    }
  }

  // Fontes disponiveis (espelhos de backup + streams em outros idiomas)
  var fontesDisponiveis by remember(fontesTvIniciais) { mutableStateOf(fontesTvIniciais) }
  var faixasAudioEmbutidas by remember { mutableStateOf<List<OpcaoAudioPlayer>>(emptyList()) }

  // Legendas reais (OpenSubtitles v3 + faixas embutidas) e preferencias visuais Netflix
  var prefsLegenda by remember { mutableStateOf(Legendas.lerPreferencias(ctx)) }
  var legendasDisponiveis by remember { mutableStateOf<List<LegendaOpcao>>(emptyList()) }
  var faixasLegendaEmbutidas by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
  var legendaAtivaId by remember {
    mutableStateOf(
      prefsLegenda.idiomaPreferido?.takeUnless { it == "off" }
    )
  }
  var carregandoLegendas by remember { mutableStateOf(false) }
  var progressoTraducaoLegenda by remember { mutableStateOf<Int?>(null) }
  var idiomaTraduzindo by remember { mutableStateOf<String?>(null) }

  // Overlays Netflix: "Outro..." (Audio e Legendas) e "Engrenagem" (Tamanho e Estilo)
  var painelAudioLegendasAberto by remember { mutableStateOf(false) }
  var painelEstiloLegendaAberto by remember { mutableStateOf(false) }
  var ultimoPainelOverlay by remember { mutableStateOf<FocusRequester?>(null) }

  // Estado protegido do ponto de retomada e controle de envio para a nuvem
  var alvoRetomada by remember { mutableStateOf(if (iniciarDoInicio) 0L else posicao.coerceAtLeast(0L)) }
  var seekInicialPendente by remember { mutableStateOf(!iniciarDoInicio && posicao > 0L) }
  var jaComecouReproduzir by remember { mutableStateOf(false) }
  var ultimoEnvioNuvemElapsedMs by remember(id, tipo, temporada, episodio) {
    mutableLongStateOf(android.os.SystemClock.elapsedRealtime())
  }
  var ultimaPosEnviadaNuvemMs by remember(id, tipo, temporada, episodio) { mutableLongStateOf(-1L) }
  var ultimoEpEnviadoNuvem by remember(id, tipo) { mutableStateOf<Pair<Int, Int>?>(null) }
  var ultimoTerminouEnviadoNuvem by remember(id, tipo, temporada, episodio) { mutableStateOf(false) }
  var ultimaSerieFinalizadaEnviadaNuvem by remember(id, tipo, temporada, episodio) { mutableStateOf(false) }
  var seekNuvemPendenteTick by remember(id, tipo, temporada, episodio) { mutableIntStateOf(0) }
  var seekNuvemPendentePosMs by remember(id, tipo, temporada, episodio) { mutableLongStateOf(0L) }

  var tocando by remember { mutableStateOf(true) }
  var onde by remember { mutableStateOf(if (iniciarDoInicio) 0L else posicao.coerceAtLeast(0L)) }
  var quanto by remember { mutableStateOf(0L) }
  var guardado by remember { mutableStateOf(0L) }
  var qualidade by remember { mutableStateOf("") }
  val poucaRam = remember { AbrConfig.ehDispositivoPoucaRam(ctx) }
  var qualidadesDisponiveis by remember {
    mutableStateOf(
      listOf(OpcaoQualidadeVideo(AbrConfig.ID_AUTO, "Auto", 0, 0, 0, null, -1))
    )
  }
  var qualidadeSelecionadaId by remember { mutableStateOf(AbrConfig.ID_AUTO) }
  var avisoPulo by remember { mutableStateOf<String?>(null) }

  // Scrub estilo Netflix TV Box (faixa de miniaturas 10s a 10s acima da barra)
  val modoTvPlayer = ehTv
  var modoAvancoTvAtivo by remember { mutableStateOf(false) }
  var posicaoScrubMs by remember { mutableStateOf(0L) }
  var tocavaAntesScrub by remember { mutableStateOf(false) }
  var ultimoPassoScrubAt by remember { mutableStateOf(0L) }
  val extratorMiniaturas = remember { ExtratorMiniaturasScrub() }

  var classificacao by remember { mutableStateOf<ClassificacaoIndicativa?>(null) }
  var logoTituloUrl by remember { mutableStateOf<String?>(null) }
  var nomeEpisodio by remember { mutableStateOf<String?>(null) }
  var totalEpisodios by remember { mutableIntStateOf(0) }
  var temProximaTemporada by remember { mutableStateOf(false) }
  var temporadasCarregadas by remember(id, tipo, temporada, episodio) { mutableStateOf(false) }
  var proximaTemporadaNumero by remember(id, tipo, temporada, episodio) { mutableIntStateOf(temporada + 1) }
  var mostrarClassificacao by remember { mutableStateOf(false) }
  var jaExibiuClassificacao by remember { mutableStateOf(false) }

  var procurandoProximo by remember { mutableStateOf(false) }
  var autoAvancarAoFinal by remember { mutableStateOf(false) }
  var jaAutoAvancou by remember { mutableStateOf(false) }
  var carregando by remember { mutableStateOf(true) }
  var falha by remember { mutableStateOf<String?>(null) }
  var quieto by remember { mutableStateOf(true) }
  var abertura by remember { mutableStateOf(true) }
  var videoPronto by remember { mutableStateOf(false) }
  var ultimoToque by remember { mutableStateOf(0L) }

  var errosSeguidos by remember { mutableIntStateOf(0) }
  var pertoDeAcabarEstado by remember { mutableStateOf(false) }
  var trocandoServidor by remember { mutableStateOf(false) }
  val urlsComFalha = remember(url, id, temporada, episodio) { HashSet<String>() }
  var urlOriginalServidorAtual by remember(url, id, temporada, episodio) { mutableStateOf(url.orEmpty()) }
  var nomeServidorAtual by remember(url, id, temporada, episodio) { mutableStateOf("") }
  var trocasServidorAutomaticas by remember(url, id, temporada, episodio) { mutableIntStateOf(0) }
  var tetoAlturaAuto by remember(url, id, temporada, episodio) { mutableStateOf<Int?>(null) }
  var ultimoAutoAjusteAtMs by remember(url, id, temporada, episodio) { mutableLongStateOf(0L) }
  val rebuffersRecentes = remember { ArrayDeque<Long>() }
  var ultimoEstadoReproducao by remember { mutableIntStateOf(Player.STATE_IDLE) }
  var ultimoSeekAtMs by remember { mutableStateOf(0L) }

  val anunciosSistema by remember {
    PainelAdmin.observarAnuncios(ctx)
  }.collectAsStateWithLifecycle(initialValue = emptyList())
  val anunciosVideoAtivos = remember(anunciosSistema, ehTv) {
    PainelAdmin.filtrarAnunciosAtivos(anunciosSistema, ehTv, AnuncioSistema.TIPO_PLAYER_VIDEO)
  }
  val anunciosPauseTvAtivos = remember(anunciosSistema, ehTv, aoVivo) {
    if (!ehTv || aoVivo) {
      emptyList()
    } else {
      PainelAdmin.filtrarAnunciosAtivos(anunciosSistema, true, AnuncioSistema.TIPO_TV_PAUSA)
    }
  }
  var anuncioBreakAtivo by remember { mutableStateOf<AnuncioSistema?>(null) }
  var retomarAposAnuncio by remember { mutableStateOf(false) }
  var breaksPlanejadosFilme by remember(url, id, temporada, episodio) {
    mutableStateOf<List<PainelAdmin.BreakAnuncioPlanejado>?>(null)
  }
  var anunciosBreakExibidosIds by remember(url, id, temporada, episodio) { mutableStateOf(setOf<String>()) }
  var segundosAssistidosFilme by remember(url, id, temporada, episodio) { mutableLongStateOf(0L) }
  var anuncioPauseTvAtivo by remember { mutableStateOf<AnuncioSistema?>(null) }
  var indicePauseTvAnuncio by remember(url, id, temporada, episodio) { mutableIntStateOf(0) }
  var suprimirPauseAdNestePause by remember(url, id, temporada, episodio) { mutableStateOf(false) }
  val emAnuncioVideo = anuncioBreakAtivo != null
  val emAnuncioPauseTv = anuncioPauseTvAtivo != null
  val emOverlayAnuncio = emAnuncioVideo || emAnuncioPauseTv

  var telaVerificada by remember { mutableStateOf(Conta.ehAdmin) }
  var limiteTelasBloqueio by remember { mutableStateOf<ResultadoTelaPlayer.LimiteAtingido?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      extratorMiniaturas.limpar()
      if (!Conta.ehAdmin) {
        CoroutineScope(NonCancellable).launch { LicencaAcesso.liberarTelaPlayer(ctx) }
      }
    }
  }
  LaunchedEffect(urlAtual) {
    extratorMiniaturas.limpar()
  }

  val medidorBanda = remember { AbrConfig.criarMedidorBanda(ctx) }

  val selecaoDeFaixas = remember {
    AbrConfig.criarSeletorFaixas(
      ctx = ctx,
      poucaRam = poucaRam,
      legendaAtiva = legendaAtivaId != null
    )
  }

  val player = remember {
    val fabricaHttp = OkHttpDataSource.Factory(Http.clienteVideo) {
      Http.cabecalhosVideo(refererRef.get(), userAgentRef.get(), cookieRef.get())
    }
    // DefaultDataSource permite streams HTTP/HTTPS e arquivos locais file:// (.srt) de legendas.
    val fabricaDados = DefaultDataSource.Factory(ctx, fabricaHttp)
    val controleCarga = AbrConfig.criarControleBuffer(poucaRam)

    val renderers = object : DefaultRenderersFactory(ctx) {
      override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
      ): AudioSink? {
        val base = super.buildAudioSink(
          context,
          enableFloatOutput,
          enableAudioTrackPlaybackParams
        ) ?: return null
        return TolerantAudioSink(base)
      }
    }.setEnableDecoderFallback(true)

    val audioAttrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    ExoPlayer.Builder(ctx, renderers)
      .setBandwidthMeter(medidorBanda)
      .setTrackSelector(selecaoDeFaixas)
      .setMediaSourceFactory(
        DefaultMediaSourceFactory(fabricaDados)
          .setLoadErrorHandlingPolicy(PoliticaErroCarga { aoVivo })
      )
      .setLoadControl(controleCarga)
      .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
      .setHandleAudioBecomingNoisy(true)
      .setWakeMode(C.WAKE_MODE_NETWORK)
      .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
      .build()
  }

  fun construirConfiguracoesLegenda(
    opcoes: List<LegendaOpcao>,
    ativaId: String?
  ): List<MediaItem.SubtitleConfiguration> {
    return opcoes.mapNotNull { op ->
      val arq = op.arquivoLocal ?: return@mapNotNull null
      if (!arq.exists() || arq.length() < 16L) return@mapNotNull null
      val flags = if (ativaId == op.id || ativaId == op.lang) C.SELECTION_FLAG_DEFAULT else 0
      MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(arq))
        .setId("sub_${op.id}")
        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
        .setLanguage(op.iso2)
        .setLabel(op.rotulo)
        .setSelectionFlags(flags)
        .build()
    }
  }

  fun aplicarSelecaoDeLegendaNasFaixas(ativaId: String?) {
    val builder = selecaoDeFaixas.buildUponParameters()
    if (ativaId == null) {
      builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      selecaoDeFaixas.parameters = builder.build()
      return
    }
    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)

    val op = legendasDisponiveis.firstOrNull { it.id == ativaId || it.lang == ativaId }
    val alvoGrupo = player.currentTracks.groups.firstOrNull { grp ->
      if (grp.type != C.TRACK_TYPE_TEXT) return@firstOrNull false
      val f = grp.getTrackFormat(0)
      val idFaixa = f.id.orEmpty()
      val label = f.label.orEmpty()
      val lang = f.language.orEmpty()
      when {
        op != null -> idFaixa == "sub_${op.id}" ||
          idFaixa.endsWith(":sub_${op.id}") ||
          (label == op.rotulo && lang == op.iso2)
        else -> idFaixa == ativaId || label == ativaId || lang == ativaId
      }
    }
    if (alvoGrupo != null) {
      builder.setOverrideForType(TrackSelectionOverride(alvoGrupo.mediaTrackGroup, 0))
    } else if (op != null) {
      builder.setPreferredTextLanguage(op.iso2)
    }
    selecaoDeFaixas.parameters = builder.build()
  }

  fun prepararNoPlayer(
    endereco: String,
    ehHls: Boolean,
    posInicial: Long,
    forcarPlayWhenReady: Boolean? = null
  ) {
    ehHlsAtual = ehHls
    val b = MediaItem.Builder().setUri(endereco)
    if (ehHls) b.setMimeType(MimeTypes.APPLICATION_M3U8)
    val configsLegenda = construirConfiguracoesLegenda(legendasDisponiveis, legendaAtivaId)
    if (configsLegenda.isNotEmpty()) {
      b.setSubtitleConfigurations(configsLegenda)
    }
    val posSegura = posInicial.coerceAtLeast(0L)
    alvoRetomada = posSegura
    seekInicialPendente = posSegura > 0L
    onde = posSegura
    jaComecouReproduzir = false
    videoPronto = false
    rebuffersRecentes.clear()
    qualidade = ""
    qualidadeSelecionadaId = AbrConfig.ID_AUTO
    qualidadesDisponiveis = listOf(OpcaoQualidadeVideo(AbrConfig.ID_AUTO, "Auto", 0, 0, 0, null, -1))
    AbrConfig.aplicarQualidadeVideo(selecaoDeFaixas, null, poucaRam, tetoAlturaAuto)
    val manterPlay = forcarPlayWhenReady ?: !abertura
    player.stop()
    val mediaItem = b.build()
    if (posSegura > 0L) {
      player.setMediaItem(mediaItem, posSegura)
    } else {
      player.setMediaItem(mediaItem)
    }
    player.playWhenReady = manterPlay
    player.prepare()
    aplicarSelecaoDeLegendaNasFaixas(legendaAtivaId)
  }

  fun atualizarMediaComLegendaLocal(novaLegendaId: String?) {
    legendaAtivaId = novaLegendaId
    val op = legendasDisponiveis.firstOrNull { it.id == novaLegendaId || it.lang == novaLegendaId }
    val prefParaSalvar = when {
      novaLegendaId == null -> "off"
      op != null -> op.lang
      else -> novaLegendaId
    }
    prefsLegenda = prefsLegenda.copy(idiomaPreferido = prefParaSalvar)
    Legendas.salvarPreferencias(ctx, prefsLegenda)

    if (novaLegendaId == null) {
      aplicarSelecaoDeLegendaNasFaixas(null)
      return
    }

    val jaTemNoPlayer = player.currentTracks.groups.any { grp ->
      if (grp.type != C.TRACK_TYPE_TEXT) return@any false
      val f = grp.getTrackFormat(0)
      if (op != null) {
        f.id == "sub_${op.id}" || f.id.orEmpty().endsWith(":sub_${op.id}") ||
          (f.label == op.rotulo && f.language == op.iso2)
      } else {
        f.id == novaLegendaId || f.label == novaLegendaId || f.language == novaLegendaId
      }
    }

    if (jaTemNoPlayer) {
      aplicarSelecaoDeLegendaNasFaixas(novaLegendaId)
    } else if (op != null && urlAtual.isNotBlank()) {
      escopo.launch {
        carregandoLegendas = true
        if (op.traduzidaDe != null) {
          idiomaTraduzindo = op.rotulo
          progressoTraducaoLegenda = 0
        }
        val arq = op.arquivoLocal ?: Legendas.baixarSrt(ctx, op) { pct ->
          progressoTraducaoLegenda = pct
        }
        carregandoLegendas = false
        progressoTraducaoLegenda = null
        idiomaTraduzindo = null
        if (arq != null) {
          legendasDisponiveis = legendasDisponiveis.map {
            if (it.id == op.id) it.copy(arquivoLocal = arq) else it
          }
          val posAtual = if (videoPronto && !seekInicialPendente) {
            player.currentPosition.coerceAtLeast(0L)
          } else {
            alvoRetomada
          }
          val estavaTocando = player.playWhenReady
          prepararNoPlayer(urlAtual, ehHlsAtual, posAtual, forcarPlayWhenReady = estavaTocando)
        } else {
          android.widget.Toast.makeText(
            ctx,
            "Não foi possível carregar esta legenda agora.",
            android.widget.Toast.LENGTH_SHORT
          ).show()
        }
      }
    } else {
      aplicarSelecaoDeLegendaNasFaixas(novaLegendaId)
    }
  }

  fun selecionarServidor(nova: Fonte) {
    val emPortuguesAgora = !aoVivo && normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
    val alvo = if (emPortuguesAgora && !fonteSuportaPortugues(nova)) {
      val mesmoServidorPt = fontesDisponiveis.firstOrNull {
        !nova.nome.isNullOrBlank() &&
          it.nome.equals(nova.nome, ignoreCase = true) &&
          fonteSuportaPortugues(it)
      }
      if (mesmoServidorPt != null) {
        mesmoServidorPt
      } else if (fontesDisponiveis.any { fonteSuportaPortugues(it) }) {
        android.widget.Toast.makeText(
          ctx,
          "Áudio em português mantido. Use Áudio se quiser trocar para inglês.",
          android.widget.Toast.LENGTH_SHORT
        ).show()
        return
      } else {
        nova
      }
    } else {
      nova
    }
    if (alvo.url == urlAtual) return
    val posAtual = if (videoPronto && !seekInicialPendente) {
      player.currentPosition.coerceAtLeast(0L)
    } else {
      alvoRetomada
    }
    val estavaTocando = player.playWhenReady
    urlsComFalha.remove(alvo.url)
    urlOriginalServidorAtual = alvo.url
    nomeServidorAtual = alvo.nome.orEmpty()
    trocasServidorAutomaticas = 0
    rebuffersRecentes.clear()
    val idiomaAlvo = if (emPortuguesAgora && fonteSuportaPortugues(alvo)) {
      "pt-br"
    } else {
      normalizarCodigoIdioma(alvo.idioma)
    }
    idiomaDesejadoAoCarregar = idiomaAlvo
    urlAtual = alvo.url
    refererAtual = alvo.referer
    refererRef.set(alvo.referer)
    if (aoVivo) {
      userAgentRef.set(userAgentsPorUrl[alvo.url] ?: userAgent)
      cookieRef.set(null)
    } else {
      userAgentRef.set(alvo.userAgent)
      cookieRef.set(alvo.cookie)
    }
    idiomaAtual = idiomaAlvo
    if (id > 0) Guardados.guardarFonte(ctx, alvo)
    carregando = true
    prepararNoPlayer(alvo.url, alvo.ehHls, posAtual, forcarPlayWhenReady = estavaTocando)
  }

  fun selecionarAudio(opcao: OpcaoAudioPlayer) {
    val idiomaAlvo = opcao.idiomaAlvoEmbutido ?: opcao.idiomaNormalizado
    if (opcao.grupoEmbutido != null) {
      idiomaDesejadoAoCarregar = null
      val builder = selecaoDeFaixas.buildUponParameters()
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .setOverrideForType(TrackSelectionOverride(opcao.grupoEmbutido, opcao.indiceFaixaEmbutida))
      selecaoDeFaixas.parameters = builder.build()
      idiomaAtual = normalizarCodigoIdioma(opcao.idiomaNormalizado)
    } else if (opcao.fonte != null && opcao.fonte.url != urlAtual) {
      val posAtual = if (videoPronto && !seekInicialPendente) {
        player.currentPosition.coerceAtLeast(0L)
      } else {
        alvoRetomada
      }
      val estavaTocando = player.playWhenReady
      val nova = opcao.fonte
      urlsComFalha.remove(nova.url)
      urlOriginalServidorAtual = nova.url
      nomeServidorAtual = nova.nome.orEmpty()
      trocasServidorAutomaticas = 0
      rebuffersRecentes.clear()
      idiomaDesejadoAoCarregar = idiomaAlvo
      urlAtual = nova.url
      refererAtual = nova.referer
      refererRef.set(nova.referer)
      userAgentRef.set(nova.userAgent)
      cookieRef.set(nova.cookie)
      idiomaAtual = normalizarCodigoIdioma(idiomaAlvo)
      if (id > 0) Guardados.guardarFonte(ctx, nova)
      carregando = true
      prepararNoPlayer(nova.url, nova.ehHls, posAtual, forcarPlayWhenReady = estavaTocando)
    } else if (opcao.idiomaAlvoEmbutido != null) {
      val alvoNorm = normalizarCodigoIdioma(opcao.idiomaAlvoEmbutido)
      val grpMatch = player.currentTracks.groups.firstOrNull { grp ->
        if (grp.type != C.TRACK_TYPE_AUDIO || grp.length == 0) return@firstOrNull false
        val fmt = grp.getTrackFormat(0)
        val lang = normalizarCodigoIdioma(fmt.language.orEmpty().ifBlank { fmt.label })
        idiomasEquivalentes(lang, alvoNorm)
      }
      if (grpMatch != null) {
        idiomaDesejadoAoCarregar = null
        selecaoDeFaixas.parameters = selecaoDeFaixas.buildUponParameters()
          .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
          .setOverrideForType(TrackSelectionOverride(grpMatch.mediaTrackGroup, 0))
          .build()
      } else {
        idiomaDesejadoAoCarregar = alvoNorm
      }
      idiomaAtual = alvoNorm
    }
  }

  fun salvarProgressoAtual(
    posicaoForcada: Long? = null,
    sincronizarNuvem: Boolean = true
  ) {
    if (posicaoForcada == null && (!jaComecouReproduzir || seekInicialPendente)) return
    val p = (posicaoForcada ?: player.currentPosition).coerceAtLeast(0L)
    val d = player.duration.takeIf { it > 0L } ?: quanto
    if (d <= 0L || id <= 0 || p < 1_000L) return
    val terminou = (p.toFloat() / d.toFloat()) >= 0.90f
    val ehFinalDaSerie = tipo.ehSerie &&
      temporadasCarregadas &&
      totalEpisodios > 0 &&
      episodio >= totalEpisodios &&
      !temProximaTemporada
    val serieFinalizada = terminou && ehFinalDaSerie
    val marca = Marca(
      tipo = tipo,
      id = id,
      titulo = titulo,
      cartaz = cartaz,
      temporada = temporada,
      episodio = episodio,
      posicao = p,
      duracao = d,
      quando = System.currentTimeMillis(),
      fundo = fundo,
      terminou = terminou
    )
    Guardados.marcar(ctx, marca, serieFinalizada = serieFinalizada)
    if (!sincronizarNuvem) return

    val descartarDuplicado = deveDescartarEnvioNuvemDuplicado(
      posicaoAtualMs = p,
      ultimaPosicaoEnviadaMs = ultimaPosEnviadaNuvemMs,
      temporadaAtual = temporada,
      episodioAtual = episodio,
      ultimoEpEnviado = ultimoEpEnviadoNuvem,
      terminouAtual = terminou,
      ultimoTerminouEnviado = ultimoTerminouEnviadoNuvem,
      serieFinalizadaAtual = serieFinalizada,
      ultimaSerieFinalizadaEnviada = ultimaSerieFinalizadaEnviadaNuvem
    )
    if (descartarDuplicado) return

    ultimoEnvioNuvemElapsedMs = android.os.SystemClock.elapsedRealtime()
    ultimaPosEnviadaNuvemMs = p
    ultimoEpEnviadoNuvem = temporada to episodio
    ultimoTerminouEnviadoNuvem = terminou
    if (serieFinalizada) ultimaSerieFinalizadaEnviadaNuvem = true
    Progresso.guardarEmSegundoPlano(ctx, marca, terminou = terminou)
  }

  fun fecharComSeguranca() {
    salvarProgressoAtual()
    if (!Conta.ehAdmin) {
      CoroutineScope(NonCancellable).launch { LicencaAcesso.liberarTelaPlayer(ctx) }
    }
    aoSair()
  }

  BackHandler(enabled = true) {
    when {
      emOverlayAnuncio -> Unit
      modoAvancoTvAtivo -> {
        modoAvancoTvAtivo = false
        if (tocavaAntesScrub) player.play()
        ultimoToque = System.currentTimeMillis()
      }
      painelEstiloLegendaAberto -> {
        ultimoToque = System.currentTimeMillis()
        painelEstiloLegendaAberto = false
        escopo.launch {
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          delay(40)
          runCatching { (ultimoPainelOverlay ?: focoBtnEstilo).requestFocus() }
        }
      }
      painelAudioLegendasAberto -> {
        ultimoToque = System.currentTimeMillis()
        painelAudioLegendasAberto = false
        escopo.launch {
          runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          delay(40)
          runCatching { (ultimoPainelOverlay ?: focoBtnOutro).requestFocus() }
        }
      }
      else -> fecharComSeguranca()
    }
  }

  // Pausa e salva progresso ao ir para segundo plano.
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, evento ->
      if (evento == Lifecycle.Event.ON_PAUSE) {
        if (!emAnuncioVideo) {
          salvarProgressoAtual()
          player.pause()
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  fun voltarPorIndisponivel(mensagem: String = "Nenhum servidor abriu este título agora.") {
    if (jaSaiuPorFalha) return
    jaSaiuPorFalha = true
    android.widget.Toast.makeText(
      ctx,
      mensagem,
      android.widget.Toast.LENGTH_SHORT
    ).show()
    aoSair()
  }

  // Busca metadados (classificacao, logo, episodios) + espelhos/idiomas + legendas reais em paralelo.
  LaunchedEffect(id, tipo, temporada, episodio) {
    if (id > 0) {
      coroutineScope {
        launch { classificacao = Tmdb.classificacao(tipo, id) }
        launch { logoTituloUrl = Tmdb.logo(tipo, id) }
        if (tipo.ehSerie) {
          launch {
            val eps = runCatching { Tmdb.episodios(id, temporada) }.getOrNull().orEmpty()
            nomeEpisodio = eps.firstOrNull { it.numero == episodio }?.nome
            val qtdEps = maxOf(eps.maxOfOrNull { it.numero } ?: 0, eps.size)
            if (qtdEps > totalEpisodios) totalEpisodios = qtdEps
          }
          launch {
            val temps = runCatching { Tmdb.temporadas(id) }.getOrNull().orEmpty()
            val proxTemp = temps.filter { it.numero > temporada }.minByOrNull { it.numero }
            temProximaTemporada = proxTemp != null
            if (proxTemp != null) proximaTemporadaNumero = proxTemp.numero
            val qtdTemp = temps.firstOrNull { it.numero == temporada }?.episodios ?: 0
            if (qtdTemp > totalEpisodios) totalEpisodios = qtdTemp
            if (temps.isNotEmpty()) {
              temporadasCarregadas = true
              if (jaComecouReproduzir && !seekInicialPendente && totalEpisodios > 0 &&
                episodio >= totalEpisodios && !temProximaTemporada
              ) {
                val durAtual = player.duration.takeIf { it > 0L } ?: quanto
                val posAtual = player.currentPosition.coerceAtLeast(0L)
                if (durAtual > 0L && (posAtual.toFloat() / durAtual.toFloat()) >= 0.90f) {
                  salvarProgressoAtual(posAtual)
                }
              }
            }
          }
        }
        launch {
          val todas = runCatching {
            Fontes.procurarTodas(tipo, id, temporada, episodio) { parciais ->
              withContext(Dispatchers.Main.immediate) {
                val mescladas = Fontes.ordenarFontesPrioridade(
                  (fontesDisponiveis + parciais).distinctBy { it.url }
                )
                fontesDisponiveis = mescladas
              }
            }
          }.getOrDefault(emptyList())
          if (todas.isNotEmpty()) {
            val mescladas = Fontes.ordenarFontesPrioridade(
              (fontesDisponiveis + todas).distinctBy { it.url }
            )
            fontesDisponiveis = mescladas
            mescladas.firstOrNull {
              it.url == urlAtual || it.url == urlOriginalServidorAtual
            }?.let { ativa ->
              if (faixasAudioEmbutidas.size <= 1) {
                idiomaAtual = ativa.idioma
              }
              if (nomeServidorAtual.isBlank()) nomeServidorAtual = ativa.nome.orEmpty()
            }
          }
        }
        launch {
          val imdb = Tmdb.imdbId(tipo, id) ?: return@launch
          val opsBrutas = Legendas.buscar(imdb, tipo, temporada, episodio)
          if (opsBrutas.isEmpty()) return@launch
          val ops = Legendas.comOpcaoTraduzidaAutomatica(opsBrutas)

          // Pre-baixa PT-BR, Ingles e Espanhol diretos para troca e traducao instantaneas.
          val prioritarias = ArrayList<LegendaOpcao>()
          ops.firstOrNull { it.lang == "pob" && it.traduzidaDe == null }?.let(prioritarias::add)
          ops.firstOrNull { it.lang == "por" && it.traduzidaDe == null }?.let(prioritarias::add)
          ops.firstOrNull { it.lang == "eng" && it.traduzidaDe == null }?.let(prioritarias::add)
          ops.firstOrNull { it.lang == "spa" && it.traduzidaDe == null }?.let(prioritarias::add)
          val prefLang = prefsLegenda.idiomaPreferido?.takeUnless { it == "off" }
          if (prefLang != null && prioritarias.none { it.id == prefLang || it.lang == prefLang }) {
            ops.firstOrNull { (it.id == prefLang || it.lang == prefLang) && it.traduzidaDe == null }
              ?.let(prioritarias::add)
          }

          val baixadas = prioritarias.distinctBy { it.id }.map { op ->
            async {
              val arq = Legendas.baixarSrt(ctx, op)
              op.id to arq
            }
          }.awaitAll().toMap()

          val prontas = ops.map { op ->
            val arq = baixadas[op.id]
            if (arq != null) op.copy(arquivoLocal = arq) else op
          }
          legendasDisponiveis = prontas

          // Reaplica apenas se o usuario ja havia escolhido uma legenda antes (priorizando PT nativo).
          val alvoPref = when {
            prefsLegenda.idiomaPreferido == "off" -> null
            prefsLegenda.idiomaPreferido != null ->
              prontas.firstOrNull {
                it.id == prefsLegenda.idiomaPreferido ||
                  it.lang == prefsLegenda.idiomaPreferido ||
                  (prefsLegenda.idiomaPreferido?.startsWith(Legendas.PREFIXO_TRADUZIDA) == true && it.iso2 == "pt")
              }?.id
            else -> null
          }

          if (alvoPref != null) {
            legendaAtivaId = alvoPref
            val opAlvo = prontas.firstOrNull { it.id == alvoPref }
            if (urlAtual.isNotBlank() && !jaSaiuPorFalha && telaVerificada && limiteTelasBloqueio == null) {
              val jaNoPlayer = player.currentTracks.groups.any { grp ->
                grp.type == C.TRACK_TYPE_TEXT && (
                  grp.getTrackFormat(0).id == "sub_$alvoPref" ||
                    grp.getTrackFormat(0).id.orEmpty().endsWith(":sub_$alvoPref")
                  )
              }
              if (!jaNoPlayer) {
                if (opAlvo != null && opAlvo.arquivoLocal == null) {
                  atualizarMediaComLegendaLocal(alvoPref)
                } else {
                  val posAtual = if (videoPronto && !seekInicialPendente) {
                    player.currentPosition.coerceAtLeast(0L)
                  } else {
                    alvoRetomada
                  }
                  prepararNoPlayer(
                    urlAtual,
                    ehHlsAtual,
                    posAtual,
                    forcarPlayWhenReady = player.playWhenReady
                  )
                }
              }
            }
          }

          // Se nao havia legenda nativa em Portugues, prepara apenas a traducao PT-BR em segundo plano.
          val tradAuto = prontas.firstOrNull {
            it.traduzidaDe != null && it.lang == "pob" && it.arquivoLocal == null
          }
          if (tradAuto != null && tradAuto.id != alvoPref) {
            launch {
              val arqTrad = Legendas.baixarSrt(ctx, tradAuto)
              if (arqTrad != null) {
                legendasDisponiveis = legendasDisponiveis.map {
                  if (it.id == tradAuto.id) it.copy(arquivoLocal = arqTrad) else it
                }
              }
            }
          }
        }
      }
    }
  }

  LaunchedEffect(abertura, videoPronto, classificacao) {
    if (!abertura && videoPronto && classificacao != null && !jaExibiuClassificacao) {
      jaExibiuClassificacao = true
      delay(350)
      mostrarClassificacao = true
      delay(6000)
      mostrarClassificacao = false
    }
  }

  val statusPlayer by remember(ctx) {
    LicencaAcesso.observarStatusAcesso(ctx)
  }.collectAsStateWithLifecycle(
    initialValue = com.filmemeu.app.data.StatusAcessoUsuario(ehAdmin = Conta.ehAdmin, carregado = false)
  )
  val configPlayer by remember(ctx) {
    PainelAdmin.observarSistemaConfig(ctx)
  }.collectAsStateWithLifecycle(initialValue = com.filmemeu.app.data.SistemaConfig())

  LaunchedEffect(statusPlayer, configPlayer, Unit) {
    if (Conta.ehAdmin) return@LaunchedEffect
    while (isActive) {
      if (statusPlayer.carregado &&
        LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(statusPlayer, configPlayer) != null
      ) {
        player.playWhenReady = false
        player.pause()
        android.widget.Toast.makeText(
          ctx,
          "Tempo de acesso encerrado. Ative ou renove sua conta.",
          android.widget.Toast.LENGTH_LONG
        ).show()
        aoSair()
        break
      }
      delay(15_000L)
    }
  }

  LaunchedEffect(Unit) {
    if (Conta.ehAdmin) {
      telaVerificada = true
      return@LaunchedEffect
    }
    val stInicial = LicencaAcesso.lerStatusAcesso(ctx)
    if (LicencaAcesso.contaPrecisaAtivacaoOuRenovacao(stInicial, configPlayer) != null) {
      android.widget.Toast.makeText(
        ctx,
        "Ative ou renove sua conta para assistir.",
        android.widget.Toast.LENGTH_LONG
      ).show()
      aoSair()
      return@LaunchedEffect
    }
    val perfilId = Conta.perfil?.id ?: "principal"
    val res = LicencaAcesso.reivindicarTelaPlayer(ctx, perfilId, titulo)
    if (res is ResultadoTelaPlayer.LimiteAtingido) {
      limiteTelasBloqueio = res
      telaVerificada = false
      carregando = false
      abertura = false
      player.playWhenReady = false
      player.pause()
    } else {
      telaVerificada = true
      while (isActive) {
        delay(LicencaAcesso.INTERVALO_RENOVAR_TELA_MS)
        if (limiteTelasBloqueio == null) {
          LicencaAcesso.renovarTelaPlayer(ctx, Conta.perfil?.id ?: "principal", tituloCanalAtual)
        }
      }
    }
  }

  LaunchedEffect(tentativa, telaVerificada) {
    if (limiteTelasBloqueio != null || !telaVerificada) return@LaunchedEffect
    carregando = true
    falha = null

    coroutineScope {
      val nuvemAsync = if (tentativa == 0 && !iniciarDoInicio && id > 0) {
        async {
          withTimeoutOrNull(2500L) {
            Progresso.buscarTitulo(ctx, tipo, id)
          }
        }
      } else {
        null
      }

      suspend fun resolverPosicaoInicial(): Long {
        if (iniciarDoInicio) return 0L
        if (tentativa > 0 && alvoRetomada > 0L) return alvoRetomada

        val localPos = if (id > 0) Guardados.posicaoDe(ctx, tipo, id, temporada, episodio) else 0L
        val localQuando = if (id > 0) Guardados.quandoSalvo(ctx, tipo, id, temporada, episodio) else 0L
        val remoto = nuvemAsync?.await()

        val remotoServe = remoto != null &&
          !remoto.terminou &&
          remoto.posicao > 0L &&
          (!tipo.ehSerie || (remoto.temporada == temporada && remoto.episodio == episodio))

        return when {
          remotoServe && (localPos <= 0L || remoto!!.quando >= localQuando) -> remoto!!.posicao
          localPos > 0L -> localPos
          alvoRetomada > 0L -> alvoRetomada
          else -> 0L
        }
      }

      var candidataUrl = urlAtual
      var candidataRef = refererAtual
      var candidataHls = ehHlsAtual
      var candidataUa: String? = null
      var candidataCookie: String? = null
      var candidataNome = ""

      if (candidataUrl.isBlank() && id > 0) {
        val guardada = Guardados.fonte(ctx, tipo, id, temporada, episodio)
        if (guardada != null) {
          candidataUrl = guardada.url
          candidataRef = guardada.referer
          candidataHls = guardada.ehHls
          candidataUa = guardada.userAgent
          candidataCookie = guardada.cookie
          candidataNome = guardada.nome.orEmpty()
          idiomaAtual = guardada.idioma
        }
      }

      if (candidataUrl.isNotBlank()) {
        refererRef.set(candidataRef)
        if (aoVivo) {
          player.stop()
          player.clearMediaItems()
          val uaCandidato = userAgentsPorUrl[candidataUrl] ?: userAgent
          userAgentRef.set(uaCandidato)
          cookieRef.set(null)
          val ver = withTimeoutOrNull(4_500L) {
            Fontes.verificar(
              url = candidataUrl,
              referer = candidataRef,
              userAgent = uaCandidato,
              verificarSegmentoHls = true,
              permitirFallbackUa = true
            )
          }
          if (ver is Fontes.ResultadoVerificacao.Valida) {
            urlAtual = ver.urlFinal
            refererAtual = ver.referer
            ehHlsAtual = ver.ehHls
            refererRef.set(ver.referer)
            userAgentRef.set(ver.userAgentFinal ?: uaCandidato)
            prepararNoPlayer(ver.urlFinal, ver.ehHls, 0L)
            return@coroutineScope
          }
          urlsComFalha.add(candidataUrl)
          val proximoLinkTv = fontesDisponiveis.firstOrNull {
            it.url != candidataUrl && it.url !in urlsComFalha
          }
          if (proximoLinkTv != null) {
            errosSeguidos++
            urlAtual = proximoLinkTv.url
            refererAtual = proximoLinkTv.referer
            ehHlsAtual = proximoLinkTv.ehHls
            refererRef.set(proximoLinkTv.referer)
            userAgentRef.set(userAgentsPorUrl[proximoLinkTv.url] ?: userAgent)
            tentativa++
            return@coroutineScope
          }
          // Nao envia URL que ja falhou na verificacao (403/404/504/timeout) ao ExoPlayer.
        } else {
          userAgentRef.set(candidataUa)
          cookieRef.set(candidataCookie)
          val ver = Fontes.verificar(
            url = candidataUrl,
            referer = candidataRef,
            userAgent = candidataUa,
            cookie = candidataCookie,
            duracaoMinimaSegundos = Fontes.duracaoMinimaPara(tipo)
          )
          if (ver is Fontes.ResultadoVerificacao.Valida) {
            urlOriginalServidorAtual = candidataUrl
            if (candidataNome.isNotBlank()) nomeServidorAtual = candidataNome
            urlAtual = ver.urlFinal
            refererAtual = ver.referer
            ehHlsAtual = ver.ehHls
            refererRef.set(ver.referer)
            userAgentRef.set(ver.userAgentFinal ?: candidataUa)
            cookieRef.set(candidataCookie)
            if (id > 0 && ver.urlFinal != candidataUrl) {
              Guardados.guardarFonte(
                ctx,
                Fonte(
                  tipo = tipo,
                  id = id,
                  temporada = temporada,
                  episodio = episodio,
                  url = ver.urlFinal,
                  referer = ver.referer,
                  nome = nomeServidorAtual.ifBlank { null },
                  ehHls = ver.ehHls,
                  idioma = idiomaAtual,
                  userAgent = ver.userAgentFinal ?: candidataUa,
                  cookie = candidataCookie
                )
              )
            }
            val posRetomada = resolverPosicaoInicial()
            prepararNoPlayer(ver.urlFinal, ver.ehHls, posRetomada)
            return@coroutineScope
          }
          if (id > 0) Guardados.apagarFonte(ctx, tipo, id, temporada, episodio)
        }
      }

      if (!tentouRenovar && id > 0) {
        tentouRenovar = true
        val nova = try {
          Fontes.procurar(
            tipo,
            id,
            temporada,
            episodio,
            ignorarUrl = candidataUrl.ifBlank { null }
          ) ?: if (candidataUrl.isNotBlank()) {
            // Se nenhum outro espelho abriu, tenta re-obter o servidor principal sem ignora-lo.
            Fontes.procurar(tipo, id, temporada, episodio, ignorarUrl = null)
          } else {
            null
          }
        } catch (_: Exception) {
          null
        }
        if (nova != null) {
          Guardados.guardarFonte(ctx, nova)
          urlOriginalServidorAtual = nova.url
          nomeServidorAtual = nova.nome.orEmpty()
          urlAtual = nova.url
          refererAtual = nova.referer
          ehHlsAtual = nova.ehHls
          idiomaAtual = nova.idioma
          refererRef.set(nova.referer)
          userAgentRef.set(nova.userAgent)
          cookieRef.set(nova.cookie)
          if (fontesDisponiveis.none { it.url == nova.url }) {
            fontesDisponiveis = (fontesDisponiveis + nova).distinctBy { it.url }
          }
          val posRetomada = resolverPosicaoInicial()
          prepararNoPlayer(nova.url, nova.ehHls, posRetomada)
          return@coroutineScope
        }
      }

      carregando = false
      abertura = false
      if (aoVivo) {
        val destinoInd = (indiceCanalAtual + direcaoAutoPulo + filaCanaisTv.size).takeIf { temNavegacaoCanais }
        if (destinoInd != null && canaisTentadosCiclo.size < filaCanaisTv.size.coerceAtMost(30)) {
          canaisTentadosCiclo.add(indiceCanalAtual)
          val prox = (indiceCanalAtual + direcaoAutoPulo + filaCanaisTv.size) % filaCanaisTv.size
          val nomeProx = filaCanaisTv.getOrNull(prox)?.nome ?: "próximo canal"
          val alts = filaCanaisTv.getOrNull(prox)?.let { Iptv.alternativasParaCanal(it) }.orEmpty()
          if (alts.isNotEmpty()) {
            val destino = filaCanaisTv[prox]
            userAgentsPorUrl.clear()
            alts.forEach { userAgentsPorUrl[it.url] = it.userAgent }
            fontesDisponiveis = alts.mapIndexed { idx, s ->
              val pareceHls = s.url.contains(".m3u8", ignoreCase = true) ||
                s.url.contains("/hls/", ignoreCase = true)
              Fonte(tipo, 0, 1, 1, s.url, s.referer, "Link ${idx + 1}", pareceHls, "pt-br")
            }
            urlsComFalha.clear()
            errosSeguidos = 0
            indiceCanalAtual = prox
            tituloCanalAtual = destino.nome
            categoriaCanalAtual = "${Iptv.nomeListaTvAtiva} · ${destino.categoria}"
            avisoTrocaCanal = "Canal indisponível · Mudando para $nomeProx"
            val p = alts.first()
            ehHlsAtual = p.url.contains(".m3u8", ignoreCase = true) ||
              p.url.contains("/hls/", ignoreCase = true)
            urlAtual = p.url
            refererAtual = p.referer
            refererRef.set(p.referer)
            userAgentRef.set(p.userAgent)
            tentativa++
            return@coroutineScope
          }
        }
        voltarPorIndisponivel("Nenhum canal disponível nesta lista agora.")
      } else {
        voltarPorIndisponivel()
      }
    }
  }

  fun mudarParaCanal(novoIndice: Int, direcao: Int, motivoAutoPulo: String? = null) {
    if (!aoVivo || filaCanaisTv.isEmpty()) return
    player.stop()
    player.clearMediaItems()
    val idxSeguro = ((novoIndice % filaCanaisTv.size) + filaCanaisTv.size) % filaCanaisTv.size
    val destino = filaCanaisTv[idxSeguro]
    val alts = Iptv.alternativasParaCanal(destino).ifEmpty {
      listOf(StreamCanalTv(destino.url, destino.referer, destino.userAgent))
    }
    val novasFontes = alts.mapIndexed { idx, s ->
      val pareceHls = s.url.contains(".m3u8", ignoreCase = true) ||
        s.url.contains("/hls/", ignoreCase = true)
      Fonte(
        tipo = tipo,
        id = 0,
        temporada = 1,
        episodio = 1,
        url = s.url,
        referer = s.referer,
        nome = "Link ${idx + 1}",
        ehHls = pareceHls,
        idioma = "pt-br"
      )
    }
    userAgentsPorUrl.clear()
    alts.forEach { userAgentsPorUrl[it.url] = it.userAgent }
    fontesDisponiveis = novasFontes
    urlsComFalha.clear()
    errosSeguidos = 0
    falha = null
    carregando = true
    videoPronto = false
    jaComecouReproduzir = false
    rebuffersRecentes.clear()
    if (motivoAutoPulo == null) {
      canaisTentadosCiclo.clear()
      avisoTrocaCanal = null
      abertura = false
      ultimoToque = System.currentTimeMillis()
      quieto = false
    } else {
      abertura = false
      avisoTrocaCanal = motivoAutoPulo
    }
    direcaoAutoPulo = direcao
    indiceCanalAtual = idxSeguro
    tituloCanalAtual = destino.nome
    categoriaCanalAtual = "${Iptv.nomeListaTvAtiva} · ${destino.categoria}"
    val primeira = alts.first()
    val primeiraHls = primeira.url.contains(".m3u8", ignoreCase = true) ||
      primeira.url.contains("/hls/", ignoreCase = true)
    urlAtual = primeira.url
    refererAtual = primeira.referer
    ehHlsAtual = primeiraHls
    refererRef.set(primeira.referer)
    userAgentRef.set(primeira.userAgent)
    tentativa++
  }

  fun tentarReduzirQualidadeAutomaticamente(): Boolean {
    val degrau = AbrConfig.proximoDegrauQualidadeInferior(
      qualidadesDisponiveis = qualidadesDisponiveis,
      qualidadeSelecionadaId = qualidadeSelecionadaId,
      qualidadeAtualTexto = qualidade,
      tetoAlturaAuto = tetoAlturaAuto
    ) ?: return false

    qualidadeSelecionadaId = degrau.opcao.id
    tetoAlturaAuto = degrau.altura
    AbrConfig.aplicarQualidadeVideo(
      seletor = selecaoDeFaixas,
      opcao = degrau.opcao,
      poucaRam = poucaRam,
      tetoAlturaAuto = degrau.altura
    )
    qualidade = degrau.rotulo
    rebuffersRecentes.clear()
    ultimoAutoAjusteAtMs = System.currentTimeMillis()
    avisoTrocaCanal = "Conexão lenta · Qualidade ajustada para ${degrau.rotulo}"
    return true
  }

  fun tentarReservaOuRenovar(
    mensagemOscilacao: String,
    permitirQualidadeComoUltimoRecurso: Boolean = false
  ) {
    if (trocandoServidor) return
    if (!aoVivo && jaComecouReproduzir && !seekInicialPendente && player.currentPosition > 0L) {
      alvoRetomada = player.currentPosition
      onde = player.currentPosition
      seekInicialPendente = true
    }

    if (aoVivo) {
      player.stop()
      player.clearMediaItems()
      val falhaUrl = urlAtual
      if (falhaUrl.isNotBlank()) urlsComFalha.add(falhaUrl)
      if (urlOriginalServidorAtual.isNotBlank()) urlsComFalha.add(urlOriginalServidorAtual)
      val proximoLink = fontesDisponiveis.firstOrNull {
        it.url != falhaUrl && it.url != urlOriginalServidorAtual && it.url !in urlsComFalha
      }
      val maxTentativasTv = (fontesDisponiveis.size - 1).coerceIn(0, 20)
      val rotuloProxTv = proximoLink?.nome?.takeIf { it.isNotBlank() } ?: "link reserva"
      if (proximoLink != null && errosSeguidos < maxTentativasTv) {
        trocandoServidor = true
        errosSeguidos++
        carregando = true
        falha = null
        ultimoAutoAjusteAtMs = System.currentTimeMillis()
        escopo.launch {
          try {
            delay(120L)
            urlOriginalServidorAtual = proximoLink.url
            nomeServidorAtual = proximoLink.nome.orEmpty()
            avisoTrocaCanal = "Canal oscilando · Trocando para $rotuloProxTv"
            urlAtual = proximoLink.url
            refererAtual = proximoLink.referer
            ehHlsAtual = proximoLink.ehHls
            refererRef.set(proximoLink.referer)
            userAgentRef.set(userAgentsPorUrl[proximoLink.url] ?: userAgent)
            tentativa++
          } finally {
            trocandoServidor = false
          }
        }
        return
      }
      if (temNavegacaoCanais) {
        canaisTentadosCiclo.add(indiceCanalAtual)
        val limiteCiclo = filaCanaisTv.size.coerceAtMost(30)
        if (canaisTentadosCiclo.size < limiteCiclo) {
          var alvoIdx = (indiceCanalAtual + direcaoAutoPulo + filaCanaisTv.size) % filaCanaisTv.size
          var passos = 0
          while (alvoIdx in canaisTentadosCiclo && passos < filaCanaisTv.size) {
            alvoIdx = (alvoIdx + direcaoAutoPulo + filaCanaisTv.size) % filaCanaisTv.size
            passos++
          }
          val nomeProx = filaCanaisTv.getOrNull(alvoIdx)?.nome ?: "próximo canal"
          mudarParaCanal(
            novoIndice = alvoIdx,
            direcao = direcaoAutoPulo,
            motivoAutoPulo = "Canal indisponível · Mudando para $nomeProx"
          )
          return
        }
      }
      carregando = false
      abertura = false
      voltarPorIndisponivel("Nenhum canal disponível nesta lista agora.")
      return
    }

    if (errosSeguidos < 5 && id > 0) {
      trocandoServidor = true
      errosSeguidos++
      tentouRenovar = true
      carregando = true
      falha = null
      val falhaUrl = urlAtual
      val falhaOriginalUrl = urlOriginalServidorAtual
      if (falhaUrl.isNotBlank()) urlsComFalha.add(falhaUrl)
      if (falhaOriginalUrl.isNotBlank()) urlsComFalha.add(falhaOriginalUrl)
      val posRetomadaSegura = alvoRetomada.coerceAtLeast(0L)
      escopo.launch {
        try {
          delay(250L * errosSeguidos)
          val manterPortugues = normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
          val candidatosFiltrados = fontesDisponiveis.filter {
            it.url != falhaUrl &&
              it.url != falhaOriginalUrl &&
              it.url !in urlsComFalha
          }
          val candidatosPrioritarios = if (manterPortugues) {
            candidatosFiltrados.filter { fonteSuportaPortugues(it) }
          } else {
            candidatosFiltrados
          }
          val candidatosOrdenados = ordenarCandidatosFailover(
            fontes = candidatosPrioritarios,
            idiomaAtual = idiomaAtual,
            nomeServidorAtual = nomeServidorAtual
          )

          var escolhida: Fonte? = null
          var originalEscolhidaUrl: String? = null
          for (cand in candidatosOrdenados) {
            val ver = Fontes.verificar(
              url = cand.url,
              referer = cand.referer,
              userAgent = cand.userAgent,
              cookie = cand.cookie,
              duracaoMinimaSegundos = Fontes.duracaoMinimaPara(tipo),
              duracaoMaximaSegundos = Fontes.duracaoMaximaPara(tipo)
            )
            if (ver is Fontes.ResultadoVerificacao.Valida) {
              escolhida = cand.copy(
                url = ver.urlFinal,
                referer = ver.referer,
                ehHls = ver.ehHls,
                idiomasEmbutidos = ver.idiomasHls,
                userAgent = ver.userAgentFinal ?: cand.userAgent
              )
              originalEscolhidaUrl = cand.url
              break
            } else {
              urlsComFalha.add(cand.url)
            }
          }

          val audioEmIngles = ehAudioInglesOuOriginal(idiomaAtual)
          val escolheuVidyAntesDoMega = escolhida?.nome.equals("Vidy", ignoreCase = true) &&
            fontesDisponiveis.none { it.nome.equals("MegaEmbed", ignoreCase = true) }

          if (escolheuVidyAntesDoMega && id > 0) {
            val megaPrimeiro = Fontes.procurarMegaEmbed(
              tipo = tipo,
              id = id,
              temporada = temporada,
              episodio = episodio,
              ignorarUrl = falhaUrl,
              preferirLegendado = audioEmIngles
            )?.takeUnless { it.url in urlsComFalha }
            if (megaPrimeiro != null && (!manterPortugues || fonteSuportaPortugues(megaPrimeiro))) {
              escolhida = megaPrimeiro
              originalEscolhidaUrl = megaPrimeiro.url
            }
          }

          val nova = escolhida ?: run {
            Guardados.apagarFonte(ctx, tipo, id, temporada, episodio)
            val todas = runCatching {
              Fontes.procurarTodas(tipo, id, temporada, episodio)
            }.getOrDefault(emptyList()).filter { it.url !in urlsComFalha }
            if (todas.isNotEmpty()) fontesDisponiveis = todas

            val restantes = todas.filter {
              it.url != falhaUrl &&
                it.url != falhaOriginalUrl &&
                it.url !in urlsComFalha
            }
            val candidatasTodas = ordenarCandidatosFailover(
              fontes = if (manterPortugues) {
                restantes.filter { fonteSuportaPortugues(it) }
              } else {
                restantes
              },
              idiomaAtual = idiomaAtual,
              nomeServidorAtual = nomeServidorAtual
            )
            val melhorDeTodas = candidatasTodas.firstOrNull()
            val melhorEhVidySemMega = melhorDeTodas?.nome.equals("Vidy", ignoreCase = true) &&
              todas.none { it.nome.equals("MegaEmbed", ignoreCase = true) }

            val megaDireto = if (melhorDeTodas == null || melhorEhVidySemMega) {
              Fontes.procurarMegaEmbed(
                tipo = tipo,
                id = id,
                temporada = temporada,
                episodio = episodio,
                ignorarUrl = falhaUrl,
                preferirLegendado = audioEmIngles
              )?.takeUnless { it.url in urlsComFalha }
            } else {
              null
            }

            if (manterPortugues) {
              val ptMega = megaDireto?.takeIf { fonteSuportaPortugues(it) }
              val ptTodas = melhorDeTodas
              val ptVidy = if (ptMega == null && ptTodas == null) {
                Fontes.procurarVidyTodas(tipo, id, temporada, episodio, ignorarUrl = falhaUrl)
                  .firstOrNull { it.url !in urlsComFalha && fonteSuportaPortugues(it) }
              } else {
                null
              }
              ptMega ?: ptTodas ?: ptVidy
            } else {
              megaDireto
                ?: melhorDeTodas
                ?: Fontes.procurarVidy(tipo, id, temporada, episodio, ignorarUrl = falhaUrl)
                  ?.takeUnless { it.url in urlsComFalha }
            }
          }

          if (nova != null) {
            Guardados.guardarFonte(ctx, nova)
            urlOriginalServidorAtual = originalEscolhidaUrl ?: nova.url
            nomeServidorAtual = nova.nome.orEmpty()
            urlAtual = nova.url
            refererAtual = nova.referer
            ehHlsAtual = nova.ehHls
            idiomaAtual = normalizarCodigoIdioma(nova.idioma)
            refererRef.set(nova.referer)
            userAgentRef.set(nova.userAgent)
            cookieRef.set(nova.cookie)
            if (fontesDisponiveis.none { it.url == nova.url }) {
              fontesDisponiveis = (fontesDisponiveis + nova).distinctBy { it.url }
            }
            trocasServidorAutomaticas++
            ultimoAutoAjusteAtMs = System.currentTimeMillis()
            rebuffersRecentes.clear()
            val rotuloAlvo = nova.nome?.takeIf { it.isNotBlank() } ?: "outro servidor"
            avisoTrocaCanal = "Oscilação detectada · Trocando para $rotuloAlvo"
            prepararNoPlayer(nova.url, nova.ehHls, posRetomadaSegura, forcarPlayWhenReady = true)
          } else if (permitirQualidadeComoUltimoRecurso && tentarReduzirQualidadeAutomaticamente()) {
            carregando = false
          } else {
            carregando = false
            abertura = false
            if (jaComecouReproduzir) {
              falha = mensagemOscilacao
            } else {
              voltarPorIndisponivel()
            }
          }
        } finally {
          trocandoServidor = false
        }
      }
      return
    }
    if (permitirQualidadeComoUltimoRecurso && tentarReduzirQualidadeAutomaticamente()) {
      carregando = false
      return
    }
    carregando = false
    abertura = false
    if (jaComecouReproduzir) {
      falha = "A conexão com o servidor caiu."
    } else {
      voltarPorIndisponivel()
    }
  }

  fun recuperarDeTravamento(mensagem: String, ehErroFatal: Boolean = false) {
    if (trocandoServidor) return
    val agora = System.currentTimeMillis()
    if (!ehErroFatal && (agora - ultimoAutoAjusteAtMs) < 4_500L) return

    val temOutroServidor = fontesDisponiveis.any {
      it.url != urlAtual &&
        it.url != urlOriginalServidorAtual &&
        it.url !in urlsComFalha
    }
    val temQualidadeInferior = AbrConfig.proximoDegrauQualidadeInferior(
      qualidadesDisponiveis = qualidadesDisponiveis,
      qualidadeSelecionadaId = qualidadeSelecionadaId,
      qualidadeAtualTexto = qualidade,
      tetoAlturaAuto = tetoAlturaAuto
    ) != null

    val acao = AbrConfig.decidirAcaoTravamento(
      aoVivo = aoVivo,
      temOutroServidorDisponivel = temOutroServidor,
      trocasServidorAutomaticas = trocasServidorAutomaticas,
      temQualidadeInferior = temQualidadeInferior,
      jaTentouErroFatal = ehErroFatal
    )

    if (acao == AcaoTravamento.REDUZIR_QUALIDADE && tentarReduzirQualidadeAutomaticamente()) {
      return
    }

    tentarReservaOuRenovar(
      mensagemOscilacao = mensagem,
      permitirQualidadeComoUltimoRecurso = !ehErroFatal
    )
  }

  DisposableEffect(Unit) {
    val ouvinte = object : Player.Listener {
      override fun onIsPlayingChanged(estaTocando: Boolean) {
        tocando = estaTocando
        if (estaTocando) {
          carregando = false
          jaComecouReproduzir = true
          videoPronto = true
          errosSeguidos = 0
          if (aoVivo) canaisTentadosCiclo.clear()
        }
      }

      override fun onTracksChanged(tracks: Tracks) {
        val audios = ArrayList<OpcaoAudioPlayer>()
        val textos = ArrayList<Pair<String, String>>()
        val desejado = idiomaDesejadoAoCarregar
        var indiceSelecionadoAtual: String? = null
        var grupoParaForcar: TrackGroup? = null

        for (grp in tracks.groups) {
          if (grp.type == C.TRACK_TYPE_AUDIO && grp.length > 0) {
            val fmt = grp.getTrackFormat(0)
            val langRaw = fmt.language.orEmpty().lowercase()
            val norm = normalizarCodigoIdioma(langRaw.ifBlank { fmt.label })
            val rotulo = fmt.label?.takeIf { it.isNotBlank() }?.let { lbl ->
              when {
                lbl.equals("Portuguese", ignoreCase = true) || lbl.equals("Português", ignoreCase = true) -> "Português"
                lbl.equals("English", ignoreCase = true) || lbl.equals("Inglês", ignoreCase = true) -> "Inglês [original]"
                else -> lbl
              }
            } ?: Fonte.rotuloDeIdioma(norm)

            if (grp.isSelected) {
              indiceSelecionadoAtual = norm
            }
            if (desejado != null && grupoParaForcar == null) {
              val matchExato = idiomasEquivalentes(desejado, norm)
              val matchOrig = normalizarCodigoIdioma(desejado) == "orig" && !norm.startsWith("pt")
              if (matchExato || matchOrig) {
                grupoParaForcar = grp.mediaTrackGroup
              }
            }

            audios.add(
              OpcaoAudioPlayer(
                chave = "emb_${audios.size}_$norm",
                rotulo = rotulo,
                idiomaNormalizado = norm,
                grupoEmbutido = grp.mediaTrackGroup,
                indiceFaixaEmbutida = 0
              )
            )
          } else if (grp.type == C.TRACK_TYPE_TEXT && grp.length > 0) {
            val fmt = grp.getTrackFormat(0)
            val trackId = fmt.id.orEmpty()
            val labelCru = fmt.label.orEmpty()
            // Evita duplicar faixas externas .srt que o MergingMediaSource injeta no player
            val ehNossaExterna = trackId.contains("sub_") ||
              legendasDisponiveis.any {
                it.id == trackId ||
                  (labelCru.isNotBlank() && it.rotulo.equals(labelCru, ignoreCase = true) && it.iso2 == fmt.language.orEmpty())
              }
            if (!ehNossaExterna) {
              val label = labelCru.takeIf { it.isNotBlank() }
                ?: fmt.language?.let { Fonte.rotuloDeIdioma(it) }
                ?: "Legenda ${textos.size + 1}"
              textos.add((trackId.ifBlank { label }) to label)
            }
          }
        }
        faixasAudioEmbutidas = audios
        faixasLegendaEmbutidas = textos
        qualidadesDisponiveis = AbrConfig.extrairQualidadesVideo(tracks)
        val resTracks = AbrConfig.resolucaoAtivaAtual(tracks, player.videoSize)
        if (resTracks.isNotEmpty()) qualidade = resTracks

        if (grupoParaForcar != null && desejado != null) {
          idiomaDesejadoAoCarregar = null
          selecaoDeFaixas.parameters = selecaoDeFaixas.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setOverrideForType(TrackSelectionOverride(grupoParaForcar, 0))
            .build()
          idiomaAtual = normalizarCodigoIdioma(desejado)
        } else if (audios.size > 1 && indiceSelecionadoAtual != null) {
          val idxAuto = escolherIndiceAudioEmbutidoAutomatico(
            idiomasDisponiveis = audios.map { it.idiomaNormalizado },
            selecionadoAtual = indiceSelecionadoAtual,
            idiomaAtual = idiomaAtual
          )
          val opAuto = idxAuto?.let { audios.getOrNull(it) }
          val grupoAuto = opAuto?.grupoEmbutido
          if (opAuto != null && grupoAuto != null) {
            selecaoDeFaixas.parameters = selecaoDeFaixas.buildUponParameters()
              .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
              .setOverrideForType(TrackSelectionOverride(grupoAuto, 0))
              .build()
            idiomaAtual = opAuto.idiomaNormalizado
          } else {
            idiomaAtual = indiceSelecionadoAtual
          }
        }

        // Garante que a faixa de legenda selecionada pelo usuario seja a efetivamente ativa no player
        val legAlvo = legendaAtivaId
        if (legAlvo != null) {
          val opAlvo = legendasDisponiveis.firstOrNull { it.id == legAlvo || it.lang == legAlvo }
          val jaSelecionada = tracks.groups.any { grp ->
            if (grp.type != C.TRACK_TYPE_TEXT || !grp.isSelected || grp.length == 0) return@any false
            val fmt = grp.getTrackFormat(0)
            val idF = fmt.id.orEmpty()
            if (opAlvo != null) {
              idF == "sub_${opAlvo.id}" || idF.endsWith(":sub_${opAlvo.id}") ||
                (fmt.label == opAlvo.rotulo && fmt.language == opAlvo.iso2)
            } else {
              idF == legAlvo || fmt.label == legAlvo || fmt.language == legAlvo
            }
          }
          if (!jaSelecionada) {
            aplicarSelecaoDeLegendaNasFaixas(legAlvo)
          }
        }
      }

      override fun onPlaybackStateChanged(estado: Int) {
        carregando = estado == Player.STATE_BUFFERING
        val agora = System.currentTimeMillis()
        if (estado == Player.STATE_BUFFERING &&
          ultimoEstadoReproducao == Player.STATE_READY &&
          jaComecouReproduzir &&
          !seekInicialPendente &&
          !abertura &&
          !trocandoServidor &&
          !modoAvancoTvAtivo &&
          player.playWhenReady &&
          (id > 0 || aoVivo) &&
          (agora - ultimoSeekAtMs) > 4_000L &&
          (agora - ultimoAutoAjusteAtMs) > 4_500L
        ) {
          rebuffersRecentes.addLast(agora)
          while (rebuffersRecentes.isNotEmpty() && (agora - rebuffersRecentes.first()) > 45_000L) {
            rebuffersRecentes.removeFirst()
          }
          if (rebuffersRecentes.size >= 2) {
            rebuffersRecentes.clear()
            recuperarDeTravamento("O servidor atual está travando.")
          }
        }
        ultimoEstadoReproducao = estado

        if (estado == Player.STATE_READY) {
          val dur = player.duration
          val ehTrailerCurto = dur < Fontes.DURACAO_MINIMA_FILME_SEG * 1000L
          val ehDecoyIrreal = dur >= Fontes.DURACAO_MAXIMA_FILME_SEG * 1000L
          if (!aoVivo && tipo == Tipo.FILME && dur > 0L && dur != C.TIME_UNSET &&
            (ehTrailerCurto || ehDecoyIrreal)
          ) {
            player.stop()
            player.clearMediaItems()
            if (urlAtual.isNotBlank()) urlsComFalha.add(urlAtual)
            if (urlOriginalServidorAtual.isNotBlank()) urlsComFalha.add(urlOriginalServidorAtual)
            fontesDisponiveis = fontesDisponiveis.filterNot {
              it.url == urlAtual || it.url == urlOriginalServidorAtual
            }
            Guardados.apagarFonte(ctx, tipo, id, temporada, episodio)
            tentarReservaOuRenovar(
              mensagemOscilacao = if (ehDecoyIrreal) {
                "Vídeo inválido descartado. Buscando outro servidor..."
              } else {
                "Trailer descartado (< 30 min). Filme completo indisponível."
              },
              permitirQualidadeComoUltimoRecurso = false
            )
            return
          }
          val alvo = alvoRetomada
          if (seekInicialPendente && alvo > 0L) {
            val alvoSeguro = if (dur > 10_000L) alvo.coerceAtMost(dur - 5_000L) else alvo
            if (abs(player.currentPosition - alvoSeguro) > 3_000L) {
              ultimoSeekAtMs = System.currentTimeMillis()
              player.seekTo(alvoSeguro)
            }
            onde = alvoSeguro
            seekInicialPendente = false
          }
          jaComecouReproduzir = true
          videoPronto = true
          errosSeguidos = 0
          if (aoVivo) canaisTentadosCiclo.clear()
        }
        if (estado == Player.STATE_ENDED) {
          if (aoVivo) {
            recuperarDeTravamento("Transmissão encerrada, mudando de canal...", ehErroFatal = true)
          } else if (jaComecouReproduzir && !seekInicialPendente && !jaAutoAvancou) {
            jaAutoAvancou = true
            val dur = player.duration.takeIf { it > 0L } ?: quanto
            if (dur > 0L) {
              onde = dur
              quanto = dur
              salvarProgressoAtual(dur)
            } else {
              salvarProgressoAtual()
            }
            autoAvancarAoFinal = true
          }
        }
      }

      override fun onVideoSizeChanged(tamanho: VideoSize) {
        val res = AbrConfig.resolucaoAtivaAtual(player.currentTracks, tamanho)
        if (res.isNotEmpty()) qualidade = res
      }

      override fun onPlayerError(erro: PlaybackException) {
        recuperarDeTravamento("O servidor oscilou durante a reprodução.", ehErroFatal = true)
      }
    }
    player.addListener(ouvinte)
    onDispose {
      salvarProgressoAtual()
      player.removeListener(ouvinte)
      player.release()
    }
  }

  // Watchdog inicial para TV ao vivo: se o canal nao iniciar em 6.5s, tenta outro link ou passa para o proximo automaticamente.
  LaunchedEffect(aoVivo, videoPronto, carregando, falha, trocandoServidor, urlAtual, indiceCanalAtual) {
    if (!aoVivo || videoPronto || !carregando || falha != null || trocandoServidor) return@LaunchedEffect
    delay(6_500L)
    if (!videoPronto && carregando && falha == null && !trocandoServidor) {
      recuperarDeTravamento("Este canal demorou muito para responder.", ehErroFatal = true)
    }
  }

  // Watchdog continuo de travamento: detecta buffering prolongado ou congelamento mesmo com micro-oscilacoes
  // entre BUFFERING e READY, trocando de servidor automaticamente e reduzindo a qualidade se continuar travando.
  LaunchedEffect(abertura, falha, trocandoServidor, emOverlayAnuncio, modoAvancoTvAtivo, urlAtual, indiceCanalAtual) {
    if (abertura || falha != null || trocandoServidor || emOverlayAnuncio || modoAvancoTvAtivo || (!aoVivo && id <= 0)) {
      return@LaunchedEffect
    }
    var ultimaPos = player.currentPosition.coerceAtLeast(0L)
    var travadoAcumuladoMs = 0L
    var semVideoAcumuladoMs = 0L
    while (true) {
      delay(500L)
      val agora = System.currentTimeMillis()
      val emCooldown = (agora - ultimoSeekAtMs) < 4_000L || (agora - ultimoAutoAjusteAtMs) < 4_500L
      if (!player.playWhenReady ||
        player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE ||
        seekInicialPendente ||
        emCooldown
      ) {
        ultimaPos = player.currentPosition.coerceAtLeast(0L)
        travadoAcumuladoMs = 0L
        semVideoAcumuladoMs = 0L
        continue
      }
      val posAgora = player.currentPosition.coerceAtLeast(0L)
      val estadoAgora = player.playbackState
      val semQuadroVideo = !aoVivo &&
        tipo == Tipo.FILME &&
        estadoAgora == Player.STATE_READY &&
        player.isPlaying &&
        posAgora > 4_000L &&
        (player.videoSize.width <= 0 || player.videoSize.height <= 0)
      if (semQuadroVideo) {
        semVideoAcumuladoMs += 500L
        if (semVideoAcumuladoMs >= 4_500L) {
          semVideoAcumuladoMs = 0L
          recuperarDeTravamento("Este servidor não entregou imagem de vídeo.", ehErroFatal = true)
          continue
        }
      } else {
        semVideoAcumuladoMs = 0L
      }

      val avancando = estadoAgora == Player.STATE_READY &&
        player.isPlaying &&
        (posAgora - ultimaPos) >= 200L
      if (avancando) {
        ultimaPos = posAgora
        travadoAcumuladoMs = 0L
      } else if (
        estadoAgora == Player.STATE_BUFFERING ||
        (videoPronto && estadoAgora == Player.STATE_READY && abs(posAgora - ultimaPos) < 200L)
      ) {
        travadoAcumuladoMs += 500L
        val limiteMs = when {
          aoVivo -> 6_000L
          !videoPronto -> 9_000L
          else -> 7_000L
        }
        if (travadoAcumuladoMs >= limiteMs) {
          travadoAcumuladoMs = 0L
          recuperarDeTravamento("O servidor atual está travando.", ehErroFatal = !videoPronto)
        }
      } else {
        ultimaPos = posAgora
        travadoAcumuladoMs = 0L
      }
    }
  }

  // Planeja de 1 a 5 anuncios aleatorios para o filme em momentos nao programados conforme a duracao, sem repetir ate todos passarem.
  LaunchedEffect(aoVivo, videoPronto, seekInicialPendente, anunciosVideoAtivos) {
    if (aoVivo || !videoPronto || seekInicialPendente || anunciosVideoAtivos.isEmpty()) return@LaunchedEffect
    if (breaksPlanejadosFilme == null) {
      val durTotalMs = (player.duration.takeIf { it > 0L } ?: quanto).coerceAtLeast(0L)
      val posAtualMs = player.currentPosition.coerceAtLeast(0L)
      val restanteMs = if (durTotalMs > 0L) (durTotalMs - posAtualMs).coerceAtLeast(0L) else 0L
      breaksPlanejadosFilme = PainelAdmin.planejarBreaksFilme(
        ctx = ctx,
        ativos = anunciosVideoAtivos,
        duracaoRestanteMs = restanteMs
      )
    }
  }

  val breaksRestantes = remember(breaksPlanejadosFilme, anunciosVideoAtivos, anunciosBreakExibidosIds) {
    val plano = breaksPlanejadosFilme ?: return@remember emptyList()
    plano.mapNotNull { slot ->
      if (slot.anuncioId in anunciosBreakExibidosIds) return@mapNotNull null
      val ad = anunciosVideoAtivos.firstOrNull { it.id == slot.anuncioId } ?: return@mapNotNull null
      slot to ad
    }
  }

  LaunchedEffect(
    aoVivo,
    abertura,
    videoPronto,
    seekInicialPendente,
    falha,
    emOverlayAnuncio,
    tocando,
    modoAvancoTvAtivo,
    painelAudioLegendasAberto,
    painelEstiloLegendaAberto,
    breaksRestantes
  ) {
    if (aoVivo || abertura || !videoPronto || seekInicialPendente || falha != null || emOverlayAnuncio ||
      !tocando || modoAvancoTvAtivo || painelAudioLegendasAberto || painelEstiloLegendaAberto ||
      breaksRestantes.isEmpty()
    ) {
      return@LaunchedEffect
    }
    val (proximoSlot, candidato) = breaksRestantes.first()
    while (true) {
      delay(1_000L)
      if (!player.isPlaying) continue
      val pos = player.currentPosition.coerceAtLeast(0L)
      val dur = player.duration.takeIf { it > 0L } ?: quanto
      if (dur > 0L && (dur - pos) <= 120_000L) continue
      segundosAssistidosFilme++
      if (segundosAssistidosFilme >= proximoSlot.emSegundosAssistidos) {
        anunciosBreakExibidosIds = anunciosBreakExibidosIds + candidato.id
        PainelAdmin.registrarAnuncioPlayerExibido(ctx, candidato.id, anunciosVideoAtivos)
        retomarAposAnuncio = true
        salvarProgressoAtual(pos)
        player.pause()
        quieto = true
        anuncioBreakAtivo = candidato
        break
      }
    }
  }

  // Anuncio estilo Netflix ao pausar filmes/series exclusivamente na TV Box (aguarda 1.2s para nao interromper scrub ou menus).
  LaunchedEffect(tocando) {
    if (tocando) {
      suprimirPauseAdNestePause = false
      if (anuncioPauseTvAtivo != null) {
        anuncioPauseTvAtivo = null
      }
    }
  }
  LaunchedEffect(
    ehTv,
    aoVivo,
    abertura,
    videoPronto,
    seekInicialPendente,
    falha,
    emOverlayAnuncio,
    tocando,
    modoAvancoTvAtivo,
    painelAudioLegendasAberto,
    painelEstiloLegendaAberto,
    suprimirPauseAdNestePause,
    anunciosPauseTvAtivos
  ) {
    if (!ehTv || aoVivo || abertura || !videoPronto || seekInicialPendente || falha != null ||
      emOverlayAnuncio || tocando || modoAvancoTvAtivo ||
      painelAudioLegendasAberto || painelEstiloLegendaAberto || suprimirPauseAdNestePause ||
      anunciosPauseTvAtivos.isEmpty()
    ) {
      return@LaunchedEffect
    }
    delay(1_200L)
    if (ehTv && !aoVivo && !abertura && videoPronto && !seekInicialPendente && falha == null &&
      !emAnuncioVideo && anuncioPauseTvAtivo == null && !player.isPlaying && !tocando &&
      !modoAvancoTvAtivo && !painelAudioLegendasAberto && !painelEstiloLegendaAberto &&
      !suprimirPauseAdNestePause && anunciosPauseTvAtivos.isNotEmpty()
    ) {
      onde = player.currentPosition.coerceAtLeast(0L)
      val durAtual = player.duration.takeIf { it > 0L } ?: 0L
      if (durAtual > 0L) quanto = durAtual
      val candidato = anunciosPauseTvAtivos[indicePauseTvAnuncio % anunciosPauseTvAtivos.size]
      indicePauseTvAnuncio++
      quieto = true
      anuncioPauseTvAtivo = candidato
    }
  }

  // Se o video ficar em pausa por 5 minutos sem voltar a dar play, salva o ponto atual
  // em "Continuar assistindo" e retorna para a tela inicial.
  LaunchedEffect(Unit) {
    var pausadoDesdeElapsedMs: Long? = null
    var ultimoToqueVisto = ultimoToque
    var jaSaiuPorPausa = false
    while (!jaSaiuPorPausa) {
      delay(1_000L)
      val agoraElapsed = android.os.SystemClock.elapsedRealtime()
      val emPausa = deveContarPausaInativa(
        abertura = abertura,
        videoPronto = videoPronto,
        seekInicialPendente = seekInicialPendente,
        emAnuncioVideo = emAnuncioVideo,
        trocandoServidor = trocandoServidor,
        comFalha = falha != null,
        estaTocando = tocando || player.isPlaying,
        playWhenReady = player.playWhenReady,
        modoAvancoTvAtivo = modoAvancoTvAtivo
      )
      if (!emPausa) {
        pausadoDesdeElapsedMs = null
        ultimoToqueVisto = ultimoToque
        continue
      }
      if (ultimoToque != ultimoToqueVisto) {
        ultimoToqueVisto = ultimoToque
        pausadoDesdeElapsedMs = agoraElapsed
        continue
      }
      val inicioPausa = pausadoDesdeElapsedMs
      if (inicioPausa == null) {
        pausadoDesdeElapsedMs = agoraElapsed
      } else if (agoraElapsed - inicioPausa >= LIMITE_PAUSA_INATIVA_MS) {
        jaSaiuPorPausa = true
        val posPausa = player.currentPosition.takeIf { it > 0L } ?: onde.coerceAtLeast(0L)
        if (posPausa >= 1_000L) {
          salvarProgressoAtual(posPausa)
        } else {
          salvarProgressoAtual()
        }
        anuncioPauseTvAtivo = null
        android.widget.Toast.makeText(
          ctx,
          "Player fechado após 5 minutos em pausa",
          android.widget.Toast.LENGTH_SHORT
        ).show()
        aoSairParaInicio()
      }
    }
  }

  LaunchedEffect(avisoTrocaCanal) {
    if (avisoTrocaCanal != null) {
      delay(3200)
      avisoTrocaCanal = null
    }
  }

  LaunchedEffect(seekNuvemPendenteTick) {
    if (seekNuvemPendenteTick <= 0) return@LaunchedEffect
    delay(DEBOUNCE_SEEK_NUVEM_MS)
    if (jaComecouReproduzir) {
      salvarProgressoAtual(seekNuvemPendentePosMs, sincronizarNuvem = true)
    }
  }

  LaunchedEffect(Unit) {
    var ultimoEnvioLocalElapsed = 0L
    while (true) {
      if (videoPronto && !seekInicialPendente && !emOverlayAnuncio) {
        val posAtual = player.currentPosition.coerceAtLeast(0L)
        val durAtual = player.duration.takeIf { it > 0L } ?: 0L
        val agoraElapsed = android.os.SystemClock.elapsedRealtime()
        if (player.isPlaying && durAtual > 0L && posAtual >= 1_000L &&
          agoraElapsed - ultimoEnvioLocalElapsed >= INTERVALO_SALVAR_LOCAL_MS
        ) {
          ultimoEnvioLocalElapsed = agoraElapsed
          val terminouAgora = (posAtual.toFloat() / durAtual.toFloat()) >= 0.90f
          val enviarNuvemAgora = deveEnviarCheckpointPeriodicoNuvem(
            ultimoEnvioNuvemElapsedMs = ultimoEnvioNuvemElapsedMs,
            agoraElapsedMs = agoraElapsed,
            terminouAgora = terminouAgora,
            jaEnviouTerminouNuvem = ultimoTerminouEnviadoNuvem
          )
          salvarProgressoAtual(posAtual, sincronizarNuvem = enviarNuvemAgora)
        }
        val pertoAgora = durAtual > 0L &&
          (durAtual - posAtual) <= 180_000L &&
          (durAtual > 180_000L || posAtual >= (durAtual * 0.70f).toLong())
        if (pertoAgora != pertoDeAcabarEstado) {
          pertoDeAcabarEstado = pertoAgora
        }
        if (durAtual > 0L) quanto = durAtual
        if (!quieto) {
          onde = posAtual
          guardado = player.bufferedPosition.coerceAtLeast(0L)
        }
      } else if (alvoRetomada > 0L && !quieto && !emOverlayAnuncio) {
        onde = alvoRetomada
      }
      delay(if (quieto) 1000L else 400L)
    }
  }

  LaunchedEffect(ultimoToque, tocando, painelAudioLegendasAberto, painelEstiloLegendaAberto, modoAvancoTvAtivo) {
    if (painelAudioLegendasAberto || painelEstiloLegendaAberto || modoAvancoTvAtivo) {
      quieto = false
      return@LaunchedEffect
    }
    if (ultimoToque == 0L && tocando) {
      quieto = true
      return@LaunchedEffect
    }
    quieto = false
    if (!tocando) return@LaunchedEffect
    delay(4500)
    quieto = true
  }

  LaunchedEffect(avisoPulo) {
    if (avisoPulo != null) {
      delay(900)
      avisoPulo = null
    }
  }

  fun acordar() {
    if (videoPronto && !seekInicialPendente) {
      onde = player.currentPosition.coerceAtLeast(0L)
      quanto = player.duration.takeIf { it > 0L } ?: quanto
      guardado = player.bufferedPosition.coerceAtLeast(0L)
    }
    ultimoToque = System.currentTimeMillis()
  }

  fun virarPlay() {
    acordar()
    if (player.isPlaying) {
      salvarProgressoAtual()
      player.pause()
    } else {
      player.play()
    }
  }

  fun correr(ms: Long) {
    if (aoVivo) {
      acordar()
      return
    }
    acordar()
    val base = if (videoPronto && !seekInicialPendente) player.currentPosition else onde
    val alvo = (base + ms).coerceIn(0L, if (quanto > 0) quanto else Long.MAX_VALUE)
    seekInicialPendente = false
    alvoRetomada = alvo
    ultimoSeekAtMs = System.currentTimeMillis()
    player.seekTo(alvo)
    onde = alvo
    if (jaComecouReproduzir) {
      salvarProgressoAtual(alvo, sincronizarNuvem = false)
      seekNuvemPendentePosMs = alvo
      seekNuvemPendenteTick++
    }
    avisoPulo = if (ms > 0) "+${ms / 1000}s" else "${ms / 1000}s"
  }

  fun reiniciarDoInicio() {
    if (aoVivo) {
      acordar()
      tentativa++
      return
    }
    modoAvancoTvAtivo = false
    acordar()
    seekInicialPendente = false
    alvoRetomada = 0L
    ultimoSeekAtMs = System.currentTimeMillis()
    player.seekTo(0L)
    onde = 0L
    if (jaComecouReproduzir) salvarProgressoAtual(0L)
    player.play()
  }

  fun iniciarOuMoverScrub(deltaMs: Long) {
    if (aoVivo) {
      acordar()
      return
    }
    acordar()
    val limiteMax = quanto.takeIf { it > 0L } ?: Long.MAX_VALUE
    if (!modoAvancoTvAtivo) {
      tocavaAntesScrub = player.isPlaying || player.playWhenReady
      if (player.isPlaying) player.pause()
      val base = if (videoPronto && !seekInicialPendente) player.currentPosition.coerceAtLeast(0L) else onde
      val blocoBase = (base / 10_000L) * 10_000L
      val inicial = if (deltaMs > 0L) {
        (blocoBase + 10_000L).coerceIn(0L, limiteMax)
      } else {
        (if (base - blocoBase >= 2_500L) blocoBase else (blocoBase - 10_000L)).coerceIn(0L, limiteMax)
      }
      posicaoScrubMs = inicial
      modoAvancoTvAtivo = true
    } else {
      posicaoScrubMs = (posicaoScrubMs + deltaMs).coerceIn(0L, limiteMax)
    }
    ultimoPassoScrubAt = System.currentTimeMillis()
  }

  fun confirmarScrubTv() {
    if (!modoAvancoTvAtivo) return
    val alvo = posicaoScrubMs.coerceIn(0L, quanto.takeIf { it > 0L } ?: Long.MAX_VALUE)
    modoAvancoTvAtivo = false
    seekInicialPendente = false
    alvoRetomada = alvo
    onde = alvo
    ultimoSeekAtMs = System.currentTimeMillis()
    player.seekTo(alvo)
    if (jaComecouReproduzir) salvarProgressoAtual(alvo)
    player.play()
    acordar()
  }

  fun cancelarScrubTv() {
    if (!modoAvancoTvAtivo) return
    modoAvancoTvAtivo = false
    if (tocavaAntesScrub) player.play()
    acordar()
  }

  // Confirma automaticamente 2.2s apos a ultima passada no controle remoto caso o usuario nao aperte OK.
  LaunchedEffect(modoAvancoTvAtivo, ultimoPassoScrubAt) {
    if (!modoAvancoTvAtivo) return@LaunchedEffect
    delay(2200)
    if (modoAvancoTvAtivo) {
      confirmarScrubTv()
    }
  }

  val temProximoNaTemporada = tipo.ehSerie && (totalEpisodios <= 0 || episodio < totalEpisodios)
  val temProximoEpisodio = temProximoNaTemporada || (tipo.ehSerie && temProximaTemporada)
  val rotuloProximoEpisodio = when {
    !tipo.ehSerie -> null
    totalEpisodios > 0 -> {
      val faltam = totalEpisodios - episodio
      when {
        faltam <= 0 -> if (temProximaTemporada) "Temporada ${temporada + 1}: E1 ▸" else null
        faltam == 1 -> "Último episódio ▸"
        faltam == 2 -> "Faltam 2 episódios ▸"
        else -> "Próximo episódio ${episodio + 1} ▸"
      }
    }
    else -> "Próximo episódio ${episodio + 1} ▸"
  }
  val pertoDeAcabar = temProximoEpisodio && pertoDeAcabarEstado
  val mostrarBotaoProximo =
    pertoDeAcabar &&
      rotuloProximoEpisodio != null &&
      !abertura &&
      falha == null &&
      !painelAudioLegendasAberto &&
      !painelEstiloLegendaAberto

  fun irParaProximoEpisodio(automatico: Boolean = false) {
    if (procurandoProximo || !temProximoEpisodio) return
    if (!automatico) acordar()
    val dur = player.duration.takeIf { it > 0L } ?: quanto
    if (automatico && dur > 0L) {
      salvarProgressoAtual(dur)
    } else {
      salvarProgressoAtual()
    }
    procurandoProximo = true
    escopo.launch {
      val proximaTemp = if (totalEpisodios > 0 && episodio >= totalEpisodios && temProximaTemporada) {
        proximaTemporadaNumero
      } else {
        temporada
      }
      val proximoEp = if (proximaTemp != temporada) 1 else episodio + 1
      val achada = try {
        Fontes.procurar(tipo, id, proximaTemp, proximoEp)
      } catch (_: Exception) {
        null
      }
      procurandoProximo = false
      if (achada == null) {
        android.widget.Toast.makeText(
          ctx,
          if (proximaTemp != temporada) {
            "Não achei T$proximaTemp E$proximoEp."
          } else {
            "Não achei o episódio $proximoEp."
          },
          android.widget.Toast.LENGTH_SHORT
        ).show()
        if (automatico) aoSair()
      } else {
        Guardados.guardarFonte(ctx, achada)
        PlayerActivity.abrir(
          ctx = ctx,
          url = achada.url,
          referer = achada.referer,
          titulo = titulo,
          cartaz = cartaz,
          tipo = tipo,
          id = id,
          temporada = proximaTemp,
          episodio = proximoEp,
          posicao = Guardados.posicaoDe(ctx, tipo, id, proximaTemp, proximoEp),
          fundo = fundo
        )
        aoSair()
      }
    }
  }

  LaunchedEffect(autoAvancarAoFinal) {
    if (!autoAvancarAoFinal) return@LaunchedEffect
    if (temProximoEpisodio) {
      irParaProximoEpisodio(automatico = true)
    } else {
      aoSair()
    }
  }

  // Lista unificada de opcoes de audio (faixas embutidas multi-audio + streams/masters com outros idiomas).
  val opcoesAudio = remember(fontesDisponiveis, faixasAudioEmbutidas, idiomaAtual) {
    montarOpcoesAudioPlayer(
      fontesDisponiveis = fontesDisponiveis,
      faixasAudioEmbutidas = faixasAudioEmbutidas,
      idiomaAtual = idiomaAtual
    )
  }

  val focosAudioBarra = remember(opcoesAudio.size) {
    List(opcoesAudio.size) { FocusRequester() }
  }

  // Intercepta D-pad a nivel de Activity caso InputMode.Touch tenha removido o foco.
  DisposableEffect(Unit) {
    onDispose { aoRegistrarInterceptorDpad(null) }
  }

  LaunchedEffect(
    quieto,
    pertoDeAcabar,
    abertura,
    falha,
    emOverlayAnuncio,
    painelAudioLegendasAberto,
    painelEstiloLegendaAberto,
    rotuloProximoEpisodio
  ) {
    aoRegistrarInterceptorDpad {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      if (emOverlayAnuncio) return@aoRegistrarInterceptorDpad false
      if (abertura) {
        abertura = false
        acordar()
        return@aoRegistrarInterceptorDpad true
      }
      when {
        falha != null && !falhaTemFoco -> {
          runCatching { focoTentarNovamente.requestFocus() }
          true
        }
        painelEstiloLegendaAberto && !painelEstiloTemFoco -> {
          recuperarFocoPainelEstilo?.invoke()
          true
        }
        painelAudioLegendasAberto && !painelAudioTemFoco -> {
          recuperarFocoPainelAudio?.invoke()
          true
        }
        !painelAudioLegendasAberto && !painelEstiloLegendaAberto && !quieto && !controleTemFoco -> {
          runCatching { focoPlayPause.requestFocus() }
          true
        }
        quieto && !ocultoTemFoco && !proximoFocado -> {
          val alvo = if (pertoDeAcabar && rotuloProximoEpisodio != null) focoProximo else focoOculto
          runCatching { alvo.requestFocus() }
          false
        }
        else -> false
      }
    }
  }

  // Gerencia foco do D-pad: nunca permite foco perdido na TV Box.
  LaunchedEffect(
    quieto,
    pertoDeAcabar,
    abertura,
    falha,
    emOverlayAnuncio,
    rotuloProximoEpisodio,
    painelAudioLegendasAberto,
    painelEstiloLegendaAberto
  ) {
    if (abertura || emOverlayAnuncio) return@LaunchedEffect
    if (falha != null) {
      if (ehTv) {
        runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
        delay(40)
        runCatching { focoTentarNovamente.requestFocus() }
      }
      return@LaunchedEffect
    }
    if (painelAudioLegendasAberto || painelEstiloLegendaAberto) return@LaunchedEffect

    if (pertoDeAcabar && rotuloProximoEpisodio != null && quieto) {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      repeat(8) {
        if (!proximoFocado) {
          runCatching { focoProximo.requestFocus() }
          delay(40)
        }
      }
    } else if (quieto) {
      if (ehTv || inputMode.inputMode != InputMode.Touch) {
        runCatching { focoOculto.requestFocus() }
      }
    } else if ((ehTv || inputMode.inputMode != InputMode.Touch) && !controleTemFoco) {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      delay(40)
      runCatching { focoPlayPause.requestFocus() }
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(Color.Black)
      .onPreviewKeyEvent { evento ->
        if (emOverlayAnuncio) return@onPreviewKeyEvent false
        if (evento.type == KeyEventType.KeyDown) {
          if (ehTv) runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
          if (!quieto) ultimoToque = System.currentTimeMillis()
          if (modoTvPlayer && modoAvancoTvAtivo && !painelAudioLegendasAberto && !painelEstiloLegendaAberto) {
            when (evento.key) {
              Key.DirectionLeft, Key.MediaRewind -> {
                iniciarOuMoverScrub(-10_000L); return@onPreviewKeyEvent true
              }
              Key.DirectionRight, Key.MediaFastForward -> {
                iniciarOuMoverScrub(10_000L); return@onPreviewKeyEvent true
              }
              Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA, Key.Spacebar, Key.MediaPlayPause -> {
                confirmarScrubTv(); return@onPreviewKeyEvent true
              }
              Key.DirectionUp, Key.DirectionDown -> {
                confirmarScrubTv(); return@onPreviewKeyEvent true
              }
              else -> Unit
            }
          }
          val ehSetaOuOk = evento.key == Key.DirectionUp ||
            evento.key == Key.DirectionDown ||
            evento.key == Key.DirectionLeft ||
            evento.key == Key.DirectionRight ||
            evento.key == Key.DirectionCenter ||
            evento.key == Key.Enter ||
            evento.key == Key.NumPadEnter ||
            evento.key == Key.ButtonA
          if (!quieto &&
            !painelAudioLegendasAberto &&
            !painelEstiloLegendaAberto &&
            !controleTemFoco &&
            ehSetaOuOk
          ) {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            runCatching { focoPlayPause.requestFocus() }
            return@onPreviewKeyEvent true
          }
        }
        false
      }
      .onKeyEvent { evento ->
        if (emOverlayAnuncio) return@onKeyEvent false
        if (evento.type != KeyEventType.KeyDown) return@onKeyEvent false
        if (painelAudioLegendasAberto || painelEstiloLegendaAberto) return@onKeyEvent false
        val semControleFocado = quieto || !controleTemFoco
        when (evento.key) {
          Key.Spacebar, Key.MediaPlayPause -> {
            if (modoAvancoTvAtivo) confirmarScrubTv() else virarPlay()
            true
          }
          Key.MediaRewind -> {
            if (aoVivo) {
              if (temNavegacaoCanais) mudarParaCanal(indiceCanalAnterior, -1)
              true
            } else {
              if (modoTvPlayer) iniciarOuMoverScrub(-10_000L) else correr(-10_000)
              true
            }
          }
          Key.MediaFastForward -> {
            if (aoVivo) {
              if (temNavegacaoCanais) mudarParaCanal(indiceProximoCanal, 1)
              true
            } else {
              if (modoTvPlayer) iniciarOuMoverScrub(10_000L) else correr(10_000)
              true
            }
          }
          Key.ChannelUp -> {
            if (temNavegacaoCanais) {
              mudarParaCanal(indiceProximoCanal, 1)
              true
            } else {
              false
            }
          }
          Key.ChannelDown -> {
            if (temNavegacaoCanais) {
              mudarParaCanal(indiceCanalAnterior, -1)
              true
            } else {
              false
            }
          }
          Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
            if (modoAvancoTvAtivo) {
              confirmarScrubTv(); true
            } else if ((proximoFocado && mostrarBotaoProximo) || (quieto && pertoDeAcabar && rotuloProximoEpisodio != null)) {
              irParaProximoEpisodio(); true
            } else if (semControleFocado) {
              virarPlay()
              escopo.launch {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                delay(40)
                if (!controleTemFoco && !quieto) {
                  runCatching { focoPlayPause.requestFocus() }
                }
              }
              true
            } else {
              false
            }
          }
          Key.DirectionLeft -> {
            if (aoVivo && semControleFocado && temNavegacaoCanais) {
              mudarParaCanal(indiceCanalAnterior, -1); true
            } else if (modoTvPlayer && (semControleFocado || trilhoTemFoco)) {
              iniciarOuMoverScrub(-10_000L); true
            } else if (semControleFocado) {
              correr(-10_000); true
            } else {
              false
            }
          }
          Key.DirectionRight -> {
            if (aoVivo && semControleFocado && temNavegacaoCanais) {
              mudarParaCanal(indiceProximoCanal, 1); true
            } else if (modoTvPlayer && (semControleFocado || trilhoTemFoco)) {
              iniciarOuMoverScrub(10_000L); true
            } else if (semControleFocado) {
              correr(10_000); true
            } else {
              false
            }
          }
          Key.DirectionUp, Key.DirectionDown -> {
            if (semControleFocado) {
              acordar()
              escopo.launch {
                runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
                delay(40)
                val alvo = if (pertoDeAcabar && rotuloProximoEpisodio != null) {
                  focoProximo
                } else {
                  focoPlayPause
                }
                runCatching { alvo.requestFocus() }
              }
              true
            } else {
              false
            }
          }
          else -> false
        }
      }
      .pointerInput(Unit) {
        detectTapGestures {
          if (emOverlayAnuncio) return@detectTapGestures
          if (abertura) {
            abertura = false
            acordar()
          } else if (painelAudioLegendasAberto) {
            acordar()
            painelAudioLegendasAberto = false
          } else if (painelEstiloLegendaAberto) {
            acordar()
            painelEstiloLegendaAberto = false
          } else if (quieto) {
            acordar()
          } else {
            quieto = true
          }
        }
      }
  ) {
    val compacto = maxHeight < 460.dp || maxWidth < 740.dp

    // Ancora invisivel de foco usada APENAS quando os controles estao ocultos.
    Box(
      Modifier
        .size(1.dp)
        .focusRequester(focoOculto)
        .onFocusChanged { ocultoTemFoco = it.isFocused }
        .focusProperties {
          canFocus = quieto &&
            !emOverlayAnuncio &&
            !painelAudioLegendasAberto &&
            !painelEstiloLegendaAberto &&
            falha == null
        }
        .focusable()
    )

    // Video isolado em composable proprio para evitar re-layout durante atualizacoes do HUD.
    SuperficieVideoPlayer(
      player = player,
      prefsLegenda = prefsLegenda
    )

    if (abertura) {
      AberturaMovFlix(
        videoPronto = videoPronto,
        compacto = compacto,
        esperaMaximaMs = 2_000L,
        aoComecarZoom = {
          if (!player.isPlaying) player.play()
        },
        aoTerminar = {
          abertura = false
          if (!videoPronto) acordar()
          if (!player.isPlaying) player.play()
        }
      )
    }

    if ((carregando || procurandoProximo || carregandoLegendas) && !abertura && falha == null) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Rodinha(tamanho = 50)
          if (progressoTraducaoLegenda != null && !painelAudioLegendasAberto) {
            Text(
              text = "Traduzindo legenda para Português (${progressoTraducaoLegenda}%)...",
              color = Color.White,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xBB0B101B))
                .padding(horizontal = 14.dp, vertical = 7.dp)
            )
          }
        }
      }
    }

    if (avisoPulo != null && !abertura && falha == null) {
      Box(
        Modifier
          .align(Alignment.Center)
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xAA0B101B))
          .padding(horizontal = 18.dp, vertical = 10.dp)
      ) {
        Text(
          avisoPulo!!,
          color = Color.White,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }

    AnimatedVisibility(
      visible = avisoTrocaCanal != null && !abertura && falha == null && !emOverlayAnuncio,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = if (compacto) 16.dp else 24.dp, start = 20.dp, end = 20.dp),
      label = "aviso_troca_canal_tv"
    ) {
      if (avisoTrocaCanal != null) {
        Box(
          Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD90B101B))
            .border(1.dp, Cor.accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
          Text(
            text = avisoTrocaCanal!!,
            color = Color.White,
            fontSize = if (compacto) 12.5.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    if (falha != null && !aoVivo) {
      Box(
        Modifier
          .fillMaxSize()
          .background(Color(0xEE0B1222))
          .onFocusChanged { falhaTemFoco = it.hasFocus },
        contentAlignment = Alignment.Center
      ) {
        Column(
          Modifier.padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            "O vídeo oscilou",
            color = Cor.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
          )
          Vao(8)
          Text(falha!!, color = Cor.muted, fontSize = 13.sp)
          Vao(18)
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.filmemeu.app.ui.Botao(
              "Tentar novamente",
              modifier = Modifier
                .focusRequester(focoTentarNovamente)
                .testTag("player_retry_button"),
              jeito = com.filmemeu.app.ui.Jeito.PRIMARIO
            ) {
              urlsComFalha.clear()
              trocasServidorAutomaticas = 0
              tetoAlturaAuto = null
              tentouRenovar = false
              errosSeguidos = 0
              falha = null
              carregando = true
              tentativa++
            }
            com.filmemeu.app.ui.Botao(
              "Voltar",
              modifier = Modifier.testTag("player_error_back_button"),
              jeito = com.filmemeu.app.ui.Jeito.FANTASMA
            ) {
              aoSair()
            }
          }
        }
      }
    }

    val infoClassificacao = classificacao
    AnimatedVisibility(
      visible = mostrarClassificacao && infoClassificacao != null && !abertura && falha == null,
      enter = fadeIn(animationSpec = tween(durationMillis = 450)),
      exit = fadeOut(animationSpec = tween(durationMillis = 700)),
      modifier = Modifier
        .align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(
          start = if (compacto) 16.dp else 32.dp,
          top = if (!quieto) {
            if (compacto) 58.dp else 68.dp
          } else {
            if (compacto) 18.dp else 30.dp
          },
          end = if (compacto) 16.dp else 32.dp
        ),
      label = "classificacao_indicativa"
    ) {
      if (infoClassificacao != null) {
        BannerClassificacaoIndicativa(
          info = infoClassificacao,
          compacto = compacto
        )
      }
    }

    val controlesVisiveis =
      (!quieto || modoAvancoTvAtivo) && !abertura && !emOverlayAnuncio && falha == null && !painelAudioLegendasAberto && !painelEstiloLegendaAberto

    // Controles principais: na TV Box seguem o visual simples Netflix (topo: Voltar/Reiniciar/OPÇÕES + título à direita; base: barra + faixa de miniaturas ao avançar/voltar).
    Box(
      Modifier
        .fillMaxSize()
        .focusProperties { canFocus = controlesVisiveis || (mostrarBotaoProximo && quieto) }
        .onFocusChanged { controleTemFoco = it.hasFocus }
    ) {
      if (modoTvPlayer) {
        AnimatedVisibility(
          visible = controlesVisiveis,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = if (compacto) 18.dp else 28.dp, vertical = if (compacto) 14.dp else 20.dp),
          label = "topo_tv_simples"
        ) {
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                BotaoIconeTopoTv(
                  icone = Icons.AutoMirrored.Rounded.ArrowBack,
                  descricao = "Voltar",
                  tag = "player_back_button",
                  modifier = Modifier
                    .focusRequester(focoVoltar)
                    .focusProperties {
                      up = focoVoltar
                      left = focoVoltar
                      right = if (aoVivo) focoVoltar else focoReiniciar
                      down = if (aoVivo) focoPlayPause else focoOpcoes
                    }
                ) { fecharComSeguranca() }

                if (!aoVivo) {
                  BotaoIconeTopoTv(
                    icone = Icons.Rounded.Replay,
                    descricao = "Reiniciar do início",
                    tag = "player_restart_button",
                    modifier = Modifier
                      .focusRequester(focoReiniciar)
                      .focusProperties {
                        up = focoReiniciar
                        left = focoVoltar
                        right = focoReiniciar
                        down = focoOpcoes
                      }
                  ) { reiniciarDoInicio() }
                }
              }

              if (!aoVivo) {
                BotaoOpcoesTv(
                  tag = "player_options_button",
                  modifier = Modifier
                    .focusRequester(focoOpcoes)
                    .focusProperties {
                      up = focoVoltar
                      left = focoOpcoes
                      right = if (mostrarBotaoProximo) focoProximo else focoOpcoes
                      down = focoPlayPause
                    }
                ) {
                  modoAvancoTvAtivo = false
                  acordar()
                  ultimoPainelOverlay = focoOpcoes
                  painelAudioLegendasAberto = true
                }
              }
            }

            val tituloTopo = when {
              aoVivo -> tituloCanalAtual
              tipo.ehSerie -> "$titulo · T$temporada:E$episodio"
              else -> titulo
            }
            Text(
              text = tituloTopo,
              style = TextStyle(
                color = Color.White,
                fontSize = if (compacto) 16.sp else 19.sp,
                fontWeight = FontWeight.Bold,
                shadow = Shadow(color = Color(0xCC000000), offset = Offset(0f, 2f), blurRadius = 8f)
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .padding(top = 6.dp, start = 16.dp)
                .widthIn(max = 420.dp)
                .testTag("player_top_title")
            )
          }
        }
      } else {
        AnimatedVisibility(
          visible = controlesVisiveis,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier
            .align(Alignment.TopStart)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = if (compacto) 12.dp else 18.dp, vertical = if (compacto) 10.dp else 14.dp),
          label = "voltar_topo"
        ) {
          BotaoVoltarPlayer(
            modifier = Modifier
              .focusRequester(focoVoltar)
              .focusProperties {
                up = focoVoltar
                left = focoVoltar
                down = focoPlayPause
                right = if (mostrarBotaoProximo) focoProximo else focoVoltar
              }
          ) { fecharComSeguranca() }
        }
      }

      AnimatedVisibility(
        visible = mostrarBotaoProximo && !modoAvancoTvAtivo,
        enter = fadeIn(animationSpec = tween(durationMillis = 300)),
        exit = fadeOut(animationSpec = tween(durationMillis = 300)),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(
            end = if (compacto) 16.dp else 24.dp,
            bottom = if (!quieto) {
              if (compacto) 118.dp else 144.dp
            } else {
              if (compacto) 16.dp else 24.dp
            }
          ),
        label = "proximo_episodio_flutuante"
      ) {
        if (rotuloProximoEpisodio != null) {
          BotaoProximoEpisodio(
            rotulo = rotuloProximoEpisodio,
            carregando = procurandoProximo,
            compacto = compacto,
            focavel = true,
            selecionado = quieto && pertoDeAcabar,
            modifier = Modifier
              .focusRequester(focoProximo)
              .onFocusChanged { proximoFocado = it.isFocused }
              .focusProperties {
                if (!quieto) {
                  up = if (modoTvPlayer) focoOpcoes else focoVoltar
                  down = focoTrilho
                  left = focoPlayPause
                  right = focoProximo
                }
              }
          ) {
            irParaProximoEpisodio()
          }
        }
      }

      AnimatedVisibility(
        visible = controlesVisiveis,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter),
        label = "controles_web"
      ) {
        val tempoExibido = if (modoTvPlayer && modoAvancoTvAtivo) posicaoScrubMs else onde
        val tempoDireita = if (modoTvPlayer && quanto > 0L) {
          tempoWeb((quanto - tempoExibido).coerceAtLeast(0L))
        } else {
          tempoWeb(quanto)
        }

        Column(
          Modifier
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Transparent,
                  Color(0xB8050810),
                  Color(0xF2050810)
                )
              )
            )
            .pointerInput(Unit) {
              detectTapGestures { acordar() }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(
              start = if (compacto) 14.dp else 26.dp,
              end = if (compacto) 14.dp else 26.dp,
              top = if (compacto) 24.dp else 36.dp,
              bottom = if (compacto) 10.dp else 16.dp
            )
        ) {
          if (!modoTvPlayer) {
            Row(
              Modifier
                .fillMaxWidth()
                .padding(bottom = if (compacto) 10.dp else 14.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(Modifier.weight(1f)) {
                Text(
                  text = "MOVFLIX",
                  color = Cor.accent,
                  fontSize = if (compacto) 11.sp else 12.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 1.1.sp,
                  modifier = Modifier.padding(bottom = if (compacto) 3.dp else 5.dp)
                )

                LogoDoTitulo(
                  titulo = if (aoVivo) tituloCanalAtual else titulo,
                  logoUrl = if (aoVivo) null else logoTituloUrl,
                  alturaMaxima = if (compacto) 46.dp else 70.dp,
                  larguraMaxima = if (compacto) 220.dp else 320.dp,
                  tamanhoFonteFallback = if (compacto) 20.sp else 28.sp,
                  maxLinhasFallback = 1,
                  sombraTexto = Shadow(
                    color = Color(0xCC000000),
                    offset = Offset(0f, 2f),
                    blurRadius = 8f
                  ),
                  modifier = Modifier.testTag("player_title_logo")
                )

                if (tipo.ehSerie) {
                  val subtituloSerie = if (!nomeEpisodio.isNullOrBlank() && nomeEpisodio != "Episódio $episodio") {
                    "T$temporada:E$episodio · $nomeEpisodio"
                  } else {
                    "Temporada $temporada · Episódio $episodio"
                  }
                  Spacer(Modifier.height(if (compacto) 3.dp else 5.dp))
                  Text(
                    text = subtituloSerie,
                    color = Color(0xFFE2E8F0),
                    fontSize = if (compacto) 12.sp else 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }

          if (modoTvPlayer && modoAvancoTvAtivo) {
            FaixaMiniaturasScrub(
              posicaoAlvoMs = posicaoScrubMs,
              duracaoMs = quanto,
              urlVideo = urlAtual,
              ehHls = ehHlsAtual,
              referer = refererAtual,
              fundoFallback = fundo ?: cartaz,
              compacto = compacto,
              extrator = extratorMiniaturas
            )
            Spacer(Modifier.height(6.dp))
          }

          // Barra de progresso estilo Netflix ou indicador AO VIVO + passagem de canais para TV
          if (aoVivo) {
            Row(
              Modifier
                .fillMaxWidth()
                .padding(vertical = if (compacto) 2.dp else 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp)
            ) {
              BotaoIconePlayPausePlayer(
                tocando = tocando,
                compacto = compacto,
                tag = "player_play_pause_button",
                modifier = Modifier
                  .focusRequester(focoPlayPause)
                  .focusProperties {
                    up = focoVoltar
                    left = focoPlayPause
                    right = if (temNavegacaoCanais) focoCanalAnterior else focoPlayPause
                    down = if (temNavegacaoCanais) focoCanalAnterior else focoPlayPause
                  }
              ) {
                virarPlay()
              }

              Row(
                Modifier
                  .clip(RoundedCornerShape(999.dp))
                  .background(Color(0x33EF4444))
                  .border(1.dp, Color(0x88EF4444), RoundedCornerShape(999.dp))
                  .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Box(
                  Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                )
                Text(
                  text = "AO VIVO",
                  color = Color.White,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.8.sp
                )
              }

              val subCat = categoriaCanalAtual
              if (!subCat.isNullOrBlank()) {
                Text(
                  text = subCat,
                  color = Color(0xFFCBD5E1),
                  fontSize = if (compacto) 12.5.sp else 14.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false)
                )
              }
            }

            if (temNavegacaoCanais && canalAnterior != null && proximoCanal != null) {
              Spacer(Modifier.height(if (compacto) 6.dp else 8.dp))
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compacto) 8.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                BotaoTrocaCanalTv(
                  rotuloDirecao = "Canal anterior",
                  nomeCanal = canalAnterior.nome,
                  avancar = false,
                  compacto = compacto,
                  tag = "player_tv_prev_channel_button",
                  modifier = Modifier
                    .weight(1f)
                    .focusRequester(focoCanalAnterior)
                    .focusProperties {
                      up = focoPlayPause
                      left = focoCanalAnterior
                      right = focoProximoCanal
                      down = focoCanalAnterior
                    }
                ) {
                  mudarParaCanal(indiceCanalAnterior, -1)
                }

                BotaoTrocaCanalTv(
                  rotuloDirecao = "Próximo canal",
                  nomeCanal = proximoCanal.nome,
                  avancar = true,
                  compacto = compacto,
                  tag = "player_tv_next_channel_button",
                  modifier = Modifier
                    .weight(1f)
                    .focusRequester(focoProximoCanal)
                    .focusProperties {
                      up = focoPlayPause
                      left = focoCanalAnterior
                      right = focoProximoCanal
                      down = focoProximoCanal
                    }
                ) {
                  mudarParaCanal(indiceProximoCanal, 1)
                }
              }
            }
          } else {
            Row(
              Modifier
                .fillMaxWidth()
                .padding(vertical = if (compacto) 2.dp else 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compacto) 10.dp else 14.dp)
            ) {
              BotaoIconePlayPausePlayer(
                tocando = tocando && !modoAvancoTvAtivo,
                compacto = compacto,
                tag = "player_play_pause_button",
                modifier = Modifier
                  .focusRequester(focoPlayPause)
                  .focusProperties {
                    up = when {
                      mostrarBotaoProximo -> focoProximo
                      modoTvPlayer -> focoOpcoes
                      else -> focoVoltar
                    }
                    left = focoPlayPause
                    right = focoTrilho
                    down = focosAudioBarra.firstOrNull() ?: focoBtnOutro
                  }
              ) {
                if (modoAvancoTvAtivo) confirmarScrubTv() else virarPlay()
              }

              Text(
                tempoWeb(tempoExibido),
                color = Color.White,
                fontSize = if (compacto) 12.5.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
              )

              TrilhoWeb(
                fracao = if (quanto > 0) (tempoExibido.toFloat() / quanto).coerceIn(0f, 1f) else 0f,
                guardada = if (quanto > 0) (guardado.toFloat() / quanto).coerceIn(0f, 1f) else 0f,
                corProgresso = Cor.accent,
                modifier = Modifier
                  .weight(1f)
                  .focusRequester(focoTrilho)
                  .onFocusChanged { trilhoTemFoco = it.isFocused }
                  .focusProperties {
                    up = when {
                      mostrarBotaoProximo -> focoProximo
                      modoTvPlayer -> focoOpcoes
                      else -> focoVoltar
                    }
                    left = focoPlayPause
                    right = focoTrilho
                    down = focoBtnOutro
                  },
                aoArrastar = { f ->
                  acordar()
                  if (quanto > 0) {
                    val alvo = (quanto * f).toLong()
                    seekInicialPendente = false
                    alvoRetomada = alvo
                    onde = alvo
                    ultimoSeekAtMs = System.currentTimeMillis()
                    player.seekTo(alvo)
                    if (jaComecouReproduzir) salvarProgressoAtual(alvo, sincronizarNuvem = false)
                  }
                },
                aoSoltarArrasto = {
                  if (jaComecouReproduzir && quanto > 0) {
                    salvarProgressoAtual(alvoRetomada, sincronizarNuvem = true)
                  }
                },
                aoPularTecla = { deltaMs ->
                  if (modoTvPlayer) iniciarOuMoverScrub(deltaMs) else correr(deltaMs)
                }
              )

              Text(
                tempoDireita,
                color = Color.White,
                fontSize = if (compacto) 12.5.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
              )
            }
          }

          if (!aoVivo && (!modoTvPlayer || !modoAvancoTvAtivo)) {
            Spacer(Modifier.height(if (compacto) 8.dp else 12.dp))

            // Barra inferior: todos os idiomas de audio disponiveis + [Outro...] (audio/legendas) + [⚙] (estilo da legenda)
            val esquerdaDoOutro = focosAudioBarra.lastOrNull() ?: focoBtnOutro

            Row(
              Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compacto) 8.dp else 10.dp)
            ) {
              opcoesAudio.forEachIndexed { idx, opcao ->
                val ativo = idiomasEquivalentes(idiomaAtual, opcao.idiomaNormalizado)
                val focoAtual = focosAudioBarra[idx]
                val tagAudio = when (idx) {
                  0 -> "player_audio_primary_pill"
                  1 -> "player_audio_secondary_pill"
                  else -> "player_audio_pill_$idx"
                }
                PilulaNetflixPlayer(
                  texto = opcao.rotulo,
                  selecionado = ativo,
                  compacto = compacto,
                  tag = tagAudio,
                  modifier = Modifier
                    .focusRequester(focoAtual)
                    .focusProperties {
                      up = focoPlayPause
                      down = focoAtual
                      left = if (idx > 0) focosAudioBarra[idx - 1] else focoAtual
                      right = if (idx < opcoesAudio.lastIndex) focosAudioBarra[idx + 1] else focoBtnOutro
                    }
                ) {
                  acordar()
                  selecionarAudio(opcao)
                }
              }

              PilulaNetflixPlayer(
                texto = "Outro...",
                selecionado = false,
                icone = if (legendaAtivaId != null) Icons.Rounded.ClosedCaption else null,
                compacto = compacto,
                tag = "player_audio_subtitles_more_pill",
                modifier = Modifier
                  .focusRequester(focoBtnOutro)
                  .focusProperties {
                    up = focoTrilho
                    down = focoBtnOutro
                    left = esquerdaDoOutro
                    right = focoBtnEstilo
                  }
              ) {
                acordar()
                ultimoPainelOverlay = focoBtnOutro
                painelAudioLegendasAberto = true
              }

              BotaoRedondoEngrenagem(
                compacto = compacto,
                tag = "player_subtitle_style_button",
                modifier = Modifier
                  .focusRequester(focoBtnEstilo)
                  .focusProperties {
                    up = focoTrilho
                    down = focoBtnEstilo
                    left = focoBtnOutro
                    right = focoBtnEstilo
                  }
              ) {
                acordar()
                ultimoPainelOverlay = focoBtnEstilo
                painelEstiloLegendaAberto = true
              }
            }
          }
        }
      }
    }

    // Modal "Outro..." -> Qualidade ABR, Servidores, Audio e Legendas completas
    if (!aoVivo && painelAudioLegendasAberto && !abertura && falha == null) {
      val servidoresDisponiveis = remember(fontesDisponiveis, idiomaAtual) {
        filtrarServidoresParaMenu(fontesDisponiveis, idiomaAtual)
      }
      var buscandoVidy by remember { mutableStateOf(false) }
      var buscandoMegaEmbed by remember { mutableStateOf(false) }
      val podeBuscarVidy = id > 0 && fontesDisponiveis.none {
        it.nome.equals("Vidy", ignoreCase = true)
      }
      val podeBuscarMegaEmbed = id > 0 && fontesDisponiveis.none {
        it.nome.equals("MegaEmbed", ignoreCase = true)
      }
      val isosEmbutidos = remember(faixasLegendaEmbutidas) {
        buildSet {
          for ((idF, label) in faixasLegendaEmbutidas) {
            val l = "$idF $label".lowercase()
            if (l.contains("portug") || l == "pt" || l.contains("pt-br") || l.contains("pob") || l.contains("por")) add("pt")
            if (l.contains("espan") || l.contains("span") || l == "es" || l.contains("spa")) add("es")
            if (l.contains("engl") || l.contains("ingl") || l == "en" || l.contains("eng")) add("en")
            if (l.contains("fran") || l.contains("fren") || l == "fr" || l.contains("fra")) add("fr")
            if (l.contains("ital") || l == "it" || l.contains("ita")) add("it")
            if (l.contains("alem") || l.contains("germ") || l == "de" || l.contains("ger") || l.contains("deu")) add("de")
            if (l.contains("russ") || l == "ru" || l.contains("rus")) add("ru")
            if (l.contains("arab") || l.contains("árab") || l == "ar" || l.contains("ara")) add("ar")
            if (l.contains("kore") || l.contains("core") || l == "ko" || l.contains("kor")) add("ko")
            if (l.contains("japa") || l.contains("japo") || l == "ja" || l.contains("jpn")) add("ja")
            if (l.contains("chin") || l == "zh" || l.contains("chi") || l.contains("zho")) add("zh")
          }
        }
      }
      val legendasParaMenu = remember(legendasDisponiveis, isosEmbutidos) {
        if (isosEmbutidos.isEmpty()) legendasDisponiveis
        else legendasDisponiveis.filter { it.traduzidaDe == null || it.iso2 !in isosEmbutidos }
      }
      PainelAudioELegendas(
        compacto = compacto,
        qualidadesVideo = qualidadesDisponiveis,
        qualidadeSelecionadaId = qualidadeSelecionadaId,
        qualidadeAtual = qualidade,
        servidoresDisponiveis = servidoresDisponiveis,
        urlAtualServidor = urlAtual,
        podeBuscarVidy = podeBuscarVidy,
        buscandoVidy = buscandoVidy,
        podeBuscarMegaEmbed = podeBuscarMegaEmbed,
        buscandoMegaEmbed = buscandoMegaEmbed,
        opcoesAudio = opcoesAudio,
        idiomaAudioAtivo = idiomaAtual,
        legendas = legendasParaMenu,
        faixasLegendaEmbutidas = faixasLegendaEmbutidas,
        legendaAtivaId = legendaAtivaId,
        carregandoLegendas = carregandoLegendas,
        progressoTraducao = progressoTraducaoLegenda,
        idiomaTraduzindo = idiomaTraduzindo,
        aoMudarFoco = { painelAudioTemFoco = it },
        aoRegistrarRecuperarFoco = { recuperarFocoPainelAudio = it },
        aoSelecionarQualidade = { op ->
          qualidadeSelecionadaId = op.id
          tetoAlturaAuto = op.altura.takeIf { it > 0 }
          AbrConfig.aplicarQualidadeVideo(selecaoDeFaixas, op, poucaRam, tetoAlturaAuto)
        },
        aoSelecionarServidor = { fonte ->
          selecionarServidor(fonte)
        },
        aoBuscarVidy = {
          if (!buscandoVidy && id > 0) {
            buscandoVidy = true
            escopo.launch {
              val vidyFontes = Fontes.procurarVidyTodas(tipo, id, temporada, episodio)
              buscandoVidy = false
              if (vidyFontes.isNotEmpty()) {
                val novaLista = Fontes.ordenarFontesPrioridade(
                  (fontesDisponiveis + vidyFontes).distinctBy { it.url }
                )
                fontesDisponiveis = novaLista
                val emPortuguesAgora = normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
                val vidyPt = vidyFontes.firstOrNull { fonteSuportaPortugues(it) }
                if (emPortuguesAgora && vidyPt == null && novaLista.any { fonteSuportaPortugues(it) }) {
                  android.widget.Toast.makeText(
                    ctx,
                    "Vidy carregado (áudio em inglês/original em Áudio). Mantendo português.",
                    android.widget.Toast.LENGTH_SHORT
                  ).show()
                } else {
                  selecionarServidor(vidyPt ?: vidyFontes.first())
                  painelAudioLegendasAberto = false
                }
              } else {
                android.widget.Toast.makeText(
                  ctx,
                  "Vidy indisponível para este título agora.",
                  android.widget.Toast.LENGTH_SHORT
                ).show()
              }
            }
          }
        },
        aoBuscarMegaEmbed = {
          if (!buscandoMegaEmbed && id > 0) {
            buscandoMegaEmbed = true
            escopo.launch {
              val megaFontes = Fontes.procurarMegaEmbedTodas(tipo, id, temporada, episodio)
              buscandoMegaEmbed = false
              if (megaFontes.isNotEmpty()) {
                val novaLista = Fontes.ordenarFontesPrioridade(
                  (fontesDisponiveis + megaFontes).distinctBy { it.url }
                )
                fontesDisponiveis = novaLista
                val emPortuguesAgora = normalizarCodigoIdioma(idiomaAtual).startsWith("pt")
                val megaPt = megaFontes.firstOrNull { fonteSuportaPortugues(it) }
                if (emPortuguesAgora && megaPt == null && novaLista.any { fonteSuportaPortugues(it) }) {
                  android.widget.Toast.makeText(
                    ctx,
                    "MegaEmbed sem versão dublada neste título. Mantendo português.",
                    android.widget.Toast.LENGTH_SHORT
                  ).show()
                } else {
                  selecionarServidor(megaPt ?: megaFontes.first())
                  painelAudioLegendasAberto = false
                }
              } else {
                android.widget.Toast.makeText(
                  ctx,
                  if (tipo == Tipo.FILME) "MegaEmbed sem filme completo agora (apenas trailer ou indisponível)."
                  else "MegaEmbed indisponível para este título agora.",
                  android.widget.Toast.LENGTH_SHORT
                ).show()
              }
            }
          }
        },
        aoSelecionarAudio = { op ->
          selecionarAudio(op)
        },
        aoSelecionarLegenda = { novaId ->
          atualizarMediaComLegendaLocal(novaId)
        },
        aoFechar = {
          acordar()
          painelAudioLegendasAberto = false
          escopo.launch {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            delay(40)
            runCatching { (ultimoPainelOverlay ?: focoBtnOutro).requestFocus() }
          }
        }
      )
    }

    // Overlay estilo Foto 2 Netflix: Tamanho e Estilo da legenda
    if (!aoVivo && painelEstiloLegendaAberto && !abertura && falha == null) {
      PainelEstiloLegendaNetflix(
        compacto = compacto,
        prefs = prefsLegenda,
        aoMudarFoco = { painelEstiloTemFoco = it },
        aoRegistrarRecuperarFoco = { recuperarFocoPainelEstilo = it },
        aoMudarTamanho = { novoTamanho ->
          val atualizado = prefsLegenda.copy(tamanho = novoTamanho)
          prefsLegenda = atualizado
          Legendas.salvarPreferencias(ctx, atualizado)
        },
        aoMudarEstilo = { novoEstilo ->
          val atualizado = prefsLegenda.copy(estilo = novoEstilo)
          prefsLegenda = atualizado
          Legendas.salvarPreferencias(ctx, atualizado)
        },
        aoFechar = {
          acordar()
          painelEstiloLegendaAberto = false
          escopo.launch {
            runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
            delay(40)
            runCatching { (ultimoPainelOverlay ?: focoBtnEstilo).requestFocus() }
          }
        }
      )
    }

    val adBreakAtual = anuncioBreakAtivo
    if (!aoVivo && adBreakAtual != null && !abertura && falha == null) {
      OverlayAnuncioPlayer(
        anuncio = adBreakAtual,
        compacto = compacto,
        ehTv = ehTv,
        aoConcluirOuPular = {
          anuncioBreakAtivo = null
          if (retomarAposAnuncio) {
            retomarAposAnuncio = false
            escopo.launch {
              delay(120L)
              if (falha == null && anuncioBreakAtivo == null) {
                player.play()
              }
            }
          }
        }
      )
    }

    val adPauseTvAtual = anuncioPauseTvAtivo
    if (ehTv && !aoVivo && adPauseTvAtual != null && !abertura && falha == null && adBreakAtual == null) {
      OverlayAnuncioPauseTv(
        anuncio = adPauseTvAtual,
        tituloConteudo = titulo,
        cartazUrl = cartaz,
        fundoUrl = fundo,
        ehSerie = tipo.ehSerie,
        temporada = temporada,
        episodio = episodio,
        nomeEpisodio = nomeEpisodio,
        posicaoMs = onde.coerceAtLeast(0L),
        duracaoMs = quanto.coerceAtLeast(0L),
        compacto = compacto,
        aoDarPlay = {
          val tinhaVideoAd = adPauseTvAtual.videoUrl.isNotBlank() && PainelAdmin.urlHttpValida(adPauseTvAtual.videoUrl)
          suprimirPauseAdNestePause = false
          anuncioPauseTvAtivo = null
          if (tinhaVideoAd) {
            escopo.launch {
              delay(100L)
              if (falha == null && anuncioBreakAtivo == null && anuncioPauseTvAtivo == null) {
                player.play()
              }
            }
          } else {
            player.play()
          }
        },
        aoFecharSemPlay = {
          suprimirPauseAdNestePause = true
          anuncioPauseTvAtivo = null
          acordar()
        }
      )
    }

    val bloqueioTelas = limiteTelasBloqueio
    if (bloqueioTelas != null) {
      ModalLimiteTelasPlayer(
        emUso = bloqueioTelas.emUso,
        limite = bloqueioTelas.limite,
        aparelhosAtivos = bloqueioTelas.aparelhosAtivos,
        aoVoltar = { fecharComSeguranca() }
      )
    }
  }
}

/**
 * Garante disparo unico para botoes do player no D-pad (OK/Enter/A) e ponteiro/toque:
 * consome tanto o KeyDown quanto o KeyUp no botao focado para evitar duplo-disparo
 * ou vazamento de KeyUp para overlays/controles que acabaram de abrir ou fechar.
 */
@Composable
private fun Modifier.acaoBotaoPlayer(
  fonte: MutableInteractionSource,
  habilitado: Boolean = true,
  aoTocar: () -> Unit
): Modifier {
  val acaoAtual by rememberUpdatedState(aoTocar)
  var okPressionado by remember { mutableStateOf(false) }
  DisposableEffect(Unit) {
    onDispose { okPressionado = false }
  }
  return this
    .onPreviewKeyEvent { ev ->
      val ehOk = ev.key == Key.DirectionCenter ||
        ev.key == Key.Enter ||
        ev.key == Key.NumPadEnter ||
        ev.key == Key.ButtonA ||
        ev.key == Key.Spacebar
      if (!ehOk || !habilitado) return@onPreviewKeyEvent false
      when (ev.type) {
        KeyEventType.KeyDown -> {
          if (ev.nativeKeyEvent.repeatCount == 0) {
            okPressionado = true
          }
          true
        }
        KeyEventType.KeyUp -> {
          if (okPressionado) {
            okPressionado = false
            acaoAtual()
          }
          true
        }
        else -> true
      }
    }
    .clickable(enabled = habilitado, interactionSource = fonte, indication = null) {
      acaoAtual()
    }
}

@Composable
private fun PilulaNetflixPlayer(
  texto: String,
  selecionado: Boolean,
  icone: ImageVector? = null,
  compacto: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val emFoco = focado || hovered

  val fundo = when {
    selecionado -> Color(0xFFF8FAFC)
    emFoco -> Color(0xCC475569)
    else -> Color(0x99334155)
  }
  val corTexto = if (selecionado) Color(0xFF0F172A) else Color.White
  val bordaCor = when {
    emFoco && selecionado -> Cor.accent
    emFoco -> Color.White
    selecionado -> Color.White
    else -> Color(0x33FFFFFF)
  }

  Row(
    modifier
      .testTag(tag)
      .heightIn(min = if (compacto) 38.dp else 44.dp)
      .clip(RoundedCornerShape(50))
      .background(fundo)
      .border(if (emFoco) 3.dp else 1.dp, bordaCor, RoundedCornerShape(50))
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = if (compacto) 12.dp else 16.dp, vertical = if (compacto) 7.dp else 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (selecionado) {
      Icon(
        imageVector = Icons.Rounded.Check,
        contentDescription = null,
        tint = corTexto,
        modifier = Modifier.size(if (compacto) 15.dp else 17.dp)
      )
    } else if (icone != null) {
      Icon(
        imageVector = icone,
        contentDescription = null,
        tint = corTexto,
        modifier = Modifier.size(if (compacto) 16.dp else 18.dp)
      )
    }
    Text(
      text = texto,
      color = corTexto,
      fontSize = if (compacto) 12.sp else 13.5.sp,
      fontWeight = if (selecionado || emFoco) FontWeight.Bold else FontWeight.SemiBold,
      maxLines = 1
    )
  }
}

@Composable
private fun BotaoTrocaCanalTv(
  rotuloDirecao: String,
  nomeCanal: String,
  avancar: Boolean,
  compacto: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  Row(
    modifier = modifier
      .testTag(tag)
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (destaque) Color(0xFFF8FAFC) else Color(0xAA1E293B))
      .border(
        width = if (destaque) 2.5.dp else 1.dp,
        color = if (destaque) Cor.accent else Color(0x44FFFFFF),
        shape = RoundedCornerShape(12.dp)
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = if (compacto) 10.dp else 14.dp, vertical = if (compacto) 6.dp else 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = if (avancar) Arrangement.End else Arrangement.Start
  ) {
    val corPrincipal = if (destaque) Color(0xFF0F172A) else Color.White
    val corRotulo = if (destaque) Color(0xFF334155) else Color(0xFF94A3B8)

    if (!avancar) {
      Icon(
        imageVector = Icons.Rounded.SkipPrevious,
        contentDescription = rotuloDirecao,
        tint = if (destaque) Color(0xFF0F172A) else Cor.accent,
        modifier = Modifier.size(if (compacto) 22.dp else 24.dp)
      )
      Spacer(Modifier.width(8.dp))
    }

    Column(
      modifier = Modifier.weight(1f, fill = false),
      horizontalAlignment = if (avancar) Alignment.End else Alignment.Start
    ) {
      Text(
        text = rotuloDirecao.uppercase(),
        color = corRotulo,
        fontSize = if (compacto) 9.5.sp else 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        maxLines = 1
      )
      Text(
        text = nomeCanal,
        color = corPrincipal,
        fontSize = if (compacto) 12.5.sp else 14.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    if (avancar) {
      Spacer(Modifier.width(8.dp))
      Icon(
        imageVector = Icons.Rounded.SkipNext,
        contentDescription = rotuloDirecao,
        tint = if (destaque) Color(0xFF0F172A) else Cor.accent,
        modifier = Modifier.size(if (compacto) 22.dp else 24.dp)
      )
    }
  }
}

@Composable
private fun BotaoRedondoEngrenagem(
  compacto: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val emFoco = focado || hovered
  val tam = if (compacto) 38.dp else 44.dp

  Box(
    modifier
      .testTag(tag)
      .size(tam)
      .clip(CircleShape)
      .background(if (emFoco) Color(0xFFF8FAFC) else Color(0x99334155))
      .border(if (emFoco) 2.5.dp else 1.dp, if (emFoco) Color.White else Color(0x33FFFFFF), CircleShape)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Rounded.Settings,
      contentDescription = "Aparência das legendas",
      tint = if (emFoco) Color(0xFF0F172A) else Color.White,
      modifier = Modifier.size(if (compacto) 19.dp else 22.dp)
    )
  }
}

/**
 * Overlay de personalizacao visual das legendas estilo Netflix TV (Foto 2):
 * - Previa em tempo real ("Suas legendas vão ficar assim")
 * - Tamanho: pequeno / médio / grande
 * - Estilo: sombra / branco com preto / amarelo com preto / preto com branco
 */
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PainelEstiloLegendaNetflix(
  compacto: Boolean,
  prefs: PreferenciasLegenda,
  aoMudarFoco: (Boolean) -> Unit = {},
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoMudarTamanho: (TamanhoLegenda) -> Unit,
  aoMudarEstilo: (EstiloLegenda) -> Unit,
  aoFechar: () -> Unit
) {
  val inputMode = LocalInputModeManager.current
  val focosTamanho = remember { List(TamanhoLegenda.entries.size) { FocusRequester() } }
  val focosEstilo = remember { List(EstiloLegenda.entries.size) { FocusRequester() } }
  val focoFechar = remember { FocusRequester() }

  LaunchedEffect(prefs.tamanho) {
    val idxTamanho = TamanhoLegenda.entries.indexOf(prefs.tamanho).coerceAtLeast(0)
    aoRegistrarRecuperarFoco {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      runCatching { focosTamanho[idxTamanho].requestFocus() }
    }
  }

  LaunchedEffect(Unit) {
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    delay(40)
    val idxTamanho = TamanhoLegenda.entries.indexOf(prefs.tamanho).coerceAtLeast(0)
    runCatching { focosTamanho[idxTamanho].requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          0.0f to Color(0x22000000),
          0.45f to Color(0x55000000),
          1.0f to Color(0xEB050810)
        )
      )
      .onFocusChanged { aoMudarFoco(it.hasFocus) }
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .padding(horizontal = if (compacto) 18.dp else 44.dp, vertical = if (compacto) 16.dp else 30.dp)
      .pointerInput(Unit) {
        detectTapGestures { aoFechar() }
      }
  ) {
    // Botao discreto de fechar no topo direito
    val fonteFechar = remember { MutableInteractionSource() }
    val fecharFocado by fonteFechar.collectIsFocusedAsState()
    val fecharHovered by fonteFechar.collectIsHoveredAsState()
    val fecharDestaque = fecharFocado || fecharHovered
    Box(
      Modifier
        .align(Alignment.TopEnd)
        .testTag("subtitle_style_close_button")
        .size(48.dp)
        .clip(CircleShape)
        .background(if (fecharDestaque) Color.White else Color(0x991E293B))
        .border(1.5.dp, if (fecharDestaque) Color.White else Color(0x44FFFFFF), CircleShape)
        .focusRequester(focoFechar)
        .focusProperties { down = focosEstilo.first() }
        .hoverable(interactionSource = fonteFechar)
        .focusable(interactionSource = fonteFechar)
        .acaoBotaoPlayer(fonteFechar, aoTocar = aoFechar),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = Icons.Rounded.Close,
        contentDescription = "Fechar estilo das legendas",
        tint = if (fecharDestaque) Color(0xFF0F172A) else Color.White,
        modifier = Modifier.size(22.dp)
      )
    }

    // Previa em tempo real acima das opcoes
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = if (compacto) 114.dp else 142.dp)
        .pointerInput(Unit) { detectTapGestures {} },
      contentAlignment = Alignment.Center
    ) {
      val fundoPrevia = when (prefs.estilo) {
        EstiloLegenda.SOMBRA -> Color.Transparent
        EstiloLegenda.BRANCO_PRETO, EstiloLegenda.AMARELO_PRETO -> Color(0xEB000000)
        EstiloLegenda.PRETO_BRANCO -> Color(0xF2FFFFFF)
      }
      val corTextoPrevia = when (prefs.estilo) {
        EstiloLegenda.SOMBRA, EstiloLegenda.BRANCO_PRETO -> Color.White
        EstiloLegenda.AMARELO_PRETO -> Color(0xFFFFE033)
        EstiloLegenda.PRETO_BRANCO -> Color(0xFF0F172A)
      }
      val sombraPrevia = if (prefs.estilo == EstiloLegenda.SOMBRA) {
        Shadow(color = Color.Black, offset = Offset(0f, 2f), blurRadius = 8f)
      } else {
        null
      }

      Text(
        text = "Suas legendas vão ficar assim",
        style = TextStyle(
          color = corTextoPrevia,
          fontSize = prefs.tamanho.previewSp.sp,
          fontWeight = FontWeight.SemiBold,
          shadow = sombraPrevia
        ),
        modifier = Modifier
          .testTag("subtitle_style_preview")
          .clip(RoundedCornerShape(4.dp))
          .background(fundoPrevia)
          .padding(horizontal = 12.dp, vertical = 4.dp)
      )
    }

    // Controles de Tamanho e Estilo na base, exatamente como a Foto 2 da Netflix
    Row(
      Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .pointerInput(Unit) { detectTapGestures {} },
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 22.dp else 44.dp),
      verticalAlignment = Alignment.Bottom
    ) {
      // Grupo Tamanho
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Tamanho: ${prefs.tamanho.rotulo}",
          color = Color.White,
          fontSize = if (compacto) 13.sp else 15.sp,
          fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TamanhoLegenda.entries.forEachIndexed { idx, tam ->
            val selecionado = prefs.tamanho == tam
            val fonte = remember { MutableInteractionSource() }
            val focado by fonte.collectIsFocusedAsState()
            val hovered by fonte.collectIsHoveredAsState()
            val destaque = focado || hovered

            val fontAa = when (tam) {
              TamanhoLegenda.PEQUENO -> 13.sp
              TamanhoLegenda.MEDIO -> 17.sp
              TamanhoLegenda.GRANDE -> 21.sp
            }

            Row(
              Modifier
                .testTag("subtitle_size_${tam.chave}")
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selecionado) Color(0xFFF8FAFC) else Color(0x99334155))
                .border(
                  width = if (destaque) 3.dp else 1.dp,
                  color = when {
                    destaque && selecionado -> Cor.accent
                    destaque -> Color.White
                    selecionado -> Color.White
                    else -> Color(0x33FFFFFF)
                  },
                  shape = RoundedCornerShape(50)
                )
                .focusRequester(focosTamanho[idx])
                .focusProperties {
                  up = focoFechar
                  down = focosTamanho[idx]
                  left = if (idx > 0) focosTamanho[idx - 1] else focosTamanho[idx]
                  right = if (idx < focosTamanho.lastIndex) focosTamanho[idx + 1] else focosEstilo.first()
                }
                .hoverable(interactionSource = fonte)
                .focusable(interactionSource = fonte)
                .acaoBotaoPlayer(fonte) { aoMudarTamanho(tam) }
                .padding(horizontal = if (compacto) 14.dp else 18.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (selecionado) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  tint = Color(0xFF0F172A),
                  modifier = Modifier.size(16.dp)
                )
              }
              Text(
                text = "Aa",
                color = if (selecionado) Color(0xFF0F172A) else Color.White,
                fontSize = fontAa,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }
      }

      // Grupo Estilo (sombra, branco com preto, amarelo com preto, preto com branco)
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Estilo: ${prefs.estilo.rotulo}",
          color = Color.White,
          fontSize = if (compacto) 13.sp else 15.sp,
          fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          EstiloLegenda.entries.forEachIndexed { idx, est ->
            val selecionado = prefs.estilo == est
            val fonte = remember { MutableInteractionSource() }
            val focado by fonte.collectIsFocusedAsState()
            val hovered by fonte.collectIsHoveredAsState()
            val destaque = focado || hovered

            val corCaixaAa = when (est) {
              EstiloLegenda.SOMBRA -> Color.Transparent
              EstiloLegenda.BRANCO_PRETO, EstiloLegenda.AMARELO_PRETO -> Color.Black
              EstiloLegenda.PRETO_BRANCO -> Color.White
            }
            val corLetraAa = when (est) {
              EstiloLegenda.SOMBRA, EstiloLegenda.BRANCO_PRETO -> Color.White
              EstiloLegenda.AMARELO_PRETO -> Color(0xFFFFE033)
              EstiloLegenda.PRETO_BRANCO -> Color(0xFF0F172A)
            }

            Row(
              Modifier
                .testTag("subtitle_style_${est.chave}")
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selecionado) Color(0xAA475569) else Color(0x99334155))
                .border(
                  width = if (destaque) 3.dp else if (selecionado) 2.dp else 1.dp,
                  color = when {
                    destaque && selecionado -> Cor.accent
                    destaque || selecionado -> Color.White
                    else -> Color(0x33FFFFFF)
                  },
                  shape = RoundedCornerShape(50)
                )
                .focusRequester(focosEstilo[idx])
                .focusProperties {
                  up = focoFechar
                  down = focosEstilo[idx]
                  left = if (idx > 0) focosEstilo[idx - 1] else focosTamanho.last()
                  right = if (idx < focosEstilo.lastIndex) focosEstilo[idx + 1] else focosEstilo[idx]
                }
                .hoverable(interactionSource = fonte)
                .focusable(interactionSource = fonte)
                .acaoBotaoPlayer(fonte) { aoMudarEstilo(est) }
                .padding(horizontal = if (compacto) 12.dp else 16.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (selecionado) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
              }
              Box(
                Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(corCaixaAa)
                  .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "Aa",
                  style = TextStyle(
                    color = corLetraAa,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = if (est == EstiloLegenda.SOMBRA) {
                      Shadow(Color.Black, Offset(0f, 1.5f), 5f)
                    } else {
                      null
                    }
                  )
                )
              }
            }
          }
        }
      }

    }
  }
}

/**
 * Modal "Audio, Legendas e Qualidade (ABR)" estilo Netflix ("Outro..." / "OPÇÕES").
 */
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PainelAudioELegendas(
  compacto: Boolean,
  qualidadesVideo: List<OpcaoQualidadeVideo>,
  qualidadeSelecionadaId: String,
  qualidadeAtual: String,
  servidoresDisponiveis: List<Fonte>,
  urlAtualServidor: String,
  podeBuscarVidy: Boolean = false,
  buscandoVidy: Boolean = false,
  podeBuscarMegaEmbed: Boolean = false,
  buscandoMegaEmbed: Boolean = false,
  opcoesAudio: List<OpcaoAudioPlayer>,
  idiomaAudioAtivo: String,
  legendas: List<LegendaOpcao>,
  faixasLegendaEmbutidas: List<Pair<String, String>>,
  legendaAtivaId: String?,
  carregandoLegendas: Boolean,
  progressoTraducao: Int? = null,
  idiomaTraduzindo: String? = null,
  aoMudarFoco: (Boolean) -> Unit = {},
  aoRegistrarRecuperarFoco: (() -> Unit) -> Unit = {},
  aoSelecionarQualidade: (OpcaoQualidadeVideo) -> Unit,
  aoSelecionarServidor: (Fonte) -> Unit,
  aoBuscarVidy: () -> Unit = {},
  aoBuscarMegaEmbed: () -> Unit = {},
  aoSelecionarAudio: (OpcaoAudioPlayer) -> Unit,
  aoSelecionarLegenda: (String?) -> Unit,
  aoFechar: () -> Unit
) {
  val inputMode = LocalInputModeManager.current
  val temVariosServidores = servidoresDisponiveis.size > 1 || podeBuscarVidy || podeBuscarMegaEmbed
  val totalBotoesServidor = servidoresDisponiveis.size +
    (if (podeBuscarMegaEmbed) 1 else 0) +
    (if (podeBuscarVidy) 1 else 0)
  val totalLegendas = 1 + legendas.size + faixasLegendaEmbutidas.size
  val focosQualidade = remember(qualidadesVideo.size) { List(qualidadesVideo.size.coerceAtLeast(1)) { FocusRequester() } }
  val focosServidor = remember(totalBotoesServidor) { List(totalBotoesServidor.coerceAtLeast(1)) { FocusRequester() } }
  val focosAudio = remember(opcoesAudio.size) { List(opcoesAudio.size.coerceAtLeast(1)) { FocusRequester() } }
  val focosLegenda = remember(totalLegendas) { List(totalLegendas.coerceAtLeast(1)) { FocusRequester() } }
  val focoFechar = remember { FocusRequester() }

  LaunchedEffect(totalLegendas) {
    aoRegistrarRecuperarFoco {
      runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
      runCatching { focosLegenda.firstOrNull()?.requestFocus() }
    }
  }

  LaunchedEffect(Unit) {
    runCatching { inputMode.requestInputMode(InputMode.Keyboard) }
    delay(40)
    runCatching { focosLegenda.firstOrNull()?.requestFocus() }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xD9050810))
      .onFocusChanged { aoMudarFoco(it.hasFocus) }
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .pointerInput(Unit) {
        detectTapGestures { aoFechar() }
      },
    contentAlignment = Alignment.Center
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .widthIn(max = 760.dp)
        .padding(if (compacto) 16.dp else 28.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF0F172A))
        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
        .pointerInput(Unit) { detectTapGestures {} }
        .padding(if (compacto) 16.dp else 24.dp)
    ) {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Áudio, Legendas e Qualidade",
          color = Color.White,
          fontSize = if (compacto) 18.sp else 21.sp,
          fontWeight = FontWeight.Bold
        )
        val fonteFechar = remember { MutableInteractionSource() }
        val fecharFoc by fonteFechar.collectIsFocusedAsState()
        val fecharHover by fonteFechar.collectIsHoveredAsState()
        val fecharDest = fecharFoc || fecharHover
        Box(
          Modifier
            .testTag("audio_subtitles_modal_close")
            .size(48.dp)
            .clip(CircleShape)
            .background(if (fecharDest) Color.White else Color(0x33FFFFFF))
            .focusRequester(focoFechar)
            .focusProperties {
              down = focosQualidade.first()
              left = focosQualidade.first()
            }
            .hoverable(interactionSource = fonteFechar)
            .focusable(interactionSource = fonteFechar)
            .acaoBotaoPlayer(fonteFechar, aoTocar = aoFechar),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Fechar",
            tint = if (fecharDest) Color(0xFF0F172A) else Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Spacer(Modifier.height(10.dp))

      // Selecao de Qualidade ABR (Auto nativo + resolucoes do manifesto .m3u8 sem reiniciar o video)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Qualidade (ABR automático)",
          color = Cor.accent,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold
        )
        Row(
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          qualidadesVideo.forEachIndexed { idx, op ->
            val ativa = op.id == qualidadeSelecionadaId
            val rotuloChip = if (op.id == AbrConfig.ID_AUTO && qualidadeAtual.isNotEmpty()) {
              "Auto ($qualidadeAtual)"
            } else {
              op.rotulo
            }
            PilulaNetflixPlayer(
              texto = rotuloChip,
              selecionado = ativa,
              compacto = true,
              tag = "modal_quality_${op.id}",
              modifier = Modifier
                .focusRequester(focosQualidade[idx])
                .focusProperties {
                  up = focoFechar
                  down = when {
                    temVariosServidores -> focosServidor.first()
                    idx == 0 && opcoesAudio.isNotEmpty() -> focosAudio.first()
                    else -> focosLegenda.first()
                  }
                  left = if (idx > 0) focosQualidade[idx - 1] else focosQualidade[idx]
                  right = if (idx < qualidadesVideo.lastIndex) focosQualidade[idx + 1] else focosQualidade[idx]
                }
            ) {
              aoSelecionarQualidade(op)
              aoFechar()
            }
          }
        }
      }

      if (temVariosServidores) {
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Servidor (troca automática se travar)",
            color = Cor.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
          Row(
            Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            val nomesRepetidos = servidoresDisponiveis
              .groupingBy { it.nome?.takeIf { n -> n.isNotBlank() } ?: "Servidor" }
              .eachCount()
            servidoresDisponiveis.forEachIndexed { idx, srv ->
              val ativo = srv.url == urlAtualServidor
              val nomeSrv = srv.nome?.takeIf { it.isNotBlank() } ?: "Servidor"
              val rotuloSrv = if ((nomesRepetidos[nomeSrv] ?: 0) > 1) {
                "$nomeSrv · ${Fonte.rotuloDeIdioma(srv.idioma)}"
              } else {
                nomeSrv
              }
              PilulaNetflixPlayer(
                texto = rotuloSrv,
                selecionado = ativo,
                compacto = true,
                tag = "modal_server_$idx",
                modifier = Modifier
                  .focusRequester(focosServidor[idx])
                  .focusProperties {
                    up = focosQualidade.first()
                    down = if (idx == 0 && opcoesAudio.isNotEmpty()) focosAudio.first() else focosLegenda.first()
                    left = if (idx > 0) focosServidor[idx - 1] else focosServidor[idx]
                    right = if (idx + 1 < totalBotoesServidor) focosServidor[idx + 1] else focosServidor[idx]
                  }
              ) {
                aoSelecionarServidor(srv)
                aoFechar()
              }
            }
            if (podeBuscarMegaEmbed) {
              val idxMega = servidoresDisponiveis.size
              PilulaNetflixPlayer(
                texto = if (buscandoMegaEmbed) "Buscando MegaEmbed..." else "MegaEmbed",
                selecionado = false,
                compacto = true,
                tag = "modal_server_megaembed",
                modifier = Modifier
                  .focusRequester(focosServidor[idxMega])
                  .focusProperties {
                    up = focosQualidade.first()
                    down = if (opcoesAudio.isNotEmpty()) focosAudio.first() else focosLegenda.first()
                    left = if (idxMega > 0) focosServidor[idxMega - 1] else focosServidor[idxMega]
                    right = if (idxMega + 1 < totalBotoesServidor) focosServidor[idxMega + 1] else focosServidor[idxMega]
                  }
              ) {
                aoBuscarMegaEmbed()
              }
            }
            if (podeBuscarVidy) {
              val idxVidy = servidoresDisponiveis.size + (if (podeBuscarMegaEmbed) 1 else 0)
              PilulaNetflixPlayer(
                texto = if (buscandoVidy) "Buscando Vidy..." else "Vidy (Multi)",
                selecionado = false,
                compacto = true,
                tag = "modal_server_vidy",
                modifier = Modifier
                  .focusRequester(focosServidor[idxVidy])
                  .focusProperties {
                    up = focosQualidade.first()
                    down = if (opcoesAudio.isNotEmpty()) focosAudio.first() else focosLegenda.first()
                    left = if (idxVidy > 0) focosServidor[idxVidy - 1] else focosServidor[idxVidy]
                    right = focosServidor[idxVidy]
                  }
              ) {
                aoBuscarVidy()
              }
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))

      Row(
        Modifier.fillMaxWidth().heightIn(max = if (compacto) 190.dp else 280.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
      ) {
        // Coluna Áudio
        Column(
          Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "Áudio",
            color = Cor.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
          opcoesAudio.forEachIndexed { idx, op ->
            val ativo = idiomasEquivalentes(idiomaAudioAtivo, op.idiomaNormalizado)
            ItemModalAudioLegenda(
              texto = op.rotulo,
              selecionado = ativo,
              tag = "modal_audio_option_$idx",
              modifier = Modifier
                .focusRequester(focosAudio[idx])
                .focusProperties {
                  left = focosAudio[idx]
                  right = focosLegenda.first()
                  up = if (idx > 0) focosAudio[idx - 1] else if (temVariosServidores) focosServidor.first() else focosQualidade.first()
                  down = if (idx < opcoesAudio.lastIndex) focosAudio[idx + 1] else focosAudio[idx]
                }
            ) {
              aoSelecionarAudio(op)
              aoFechar()
            }
          }
        }

        // Coluna Legendas
        Column(
          Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Legendas",
              color = Cor.accent,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
            if (progressoTraducao != null) {
              val nomeIdioma = idiomaTraduzindo ?: "legenda"
              Text("Traduzindo $nomeIdioma ($progressoTraducao%)...", color = Cor.accent, fontSize = 11.sp)
            } else if (carregandoLegendas) {
              Text("Carregando...", color = Cor.muted, fontSize = 11.sp)
            }
          }

          ItemModalAudioLegenda(
            texto = "Desativadas",
            selecionado = legendaAtivaId == null,
            tag = "modal_subtitle_off",
            modifier = Modifier
              .focusRequester(focosLegenda[0])
              .focusProperties {
                left = focosAudio.first()
                right = focosLegenda[0]
                up = if (temVariosServidores) focosServidor.first() else focosQualidade.first()
                down = if (totalLegendas > 1) focosLegenda[1] else focosLegenda[0]
              }
          ) {
            aoSelecionarLegenda(null)
            aoFechar()
          }

          legendas.forEachIndexed { idx, leg ->
            val pos = idx + 1
            val ativo = legendaAtivaId == leg.id || legendaAtivaId == leg.lang
            ItemModalAudioLegenda(
              texto = leg.rotulo,
              selecionado = ativo,
              tag = "modal_subtitle_${leg.id}",
              modifier = Modifier
                .focusRequester(focosLegenda[pos])
                .focusProperties {
                  left = focosAudio.first()
                  right = focosLegenda[pos]
                  up = focosLegenda[pos - 1]
                  down = if (pos + 1 < totalLegendas) focosLegenda[pos + 1] else focosLegenda[pos]
                }
            ) {
              aoSelecionarLegenda(leg.id)
              aoFechar()
            }
          }

          faixasLegendaEmbutidas.forEachIndexed { idx, (idFaixa, label) ->
            val pos = 1 + legendas.size + idx
            val ativo = legendaAtivaId == idFaixa
            ItemModalAudioLegenda(
              texto = label,
              selecionado = ativo,
              tag = "modal_embedded_subtitle_$idx",
              modifier = Modifier
                .focusRequester(focosLegenda[pos])
                .focusProperties {
                  left = focosAudio.first()
                  right = focosLegenda[pos]
                  up = focosLegenda[pos - 1]
                  down = if (pos + 1 < totalLegendas) focosLegenda[pos + 1] else focosLegenda[pos]
                }
            ) {
              aoSelecionarLegenda(idFaixa)
              aoFechar()
            }
          }

          if (legendas.isEmpty() && faixasLegendaEmbutidas.isEmpty()) {
            Text(
              text = "Nenhuma legenda encontrada para este título.",
              color = Cor.muted,
              fontSize = 12.sp,
              modifier = Modifier.padding(top = 6.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ItemModalAudioLegenda(
  texto: String,
  selecionado: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered

  Row(
    modifier
      .testTag(tag)
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(
        when {
          destaque -> Color(0xFF1E3A5F)
          selecionado -> Color(0xFF1B2840)
          else -> Color(0xFF141D2E)
        }
      )
      .border(
        width = if (destaque) 2.dp else 1.dp,
        color = if (destaque) Color.White else if (selecionado) Cor.accent else Color(0x22FFFFFF),
        shape = RoundedCornerShape(8.dp)
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (selecionado) {
      Icon(
        imageVector = Icons.Rounded.Check,
        contentDescription = null,
        tint = Cor.accent,
        modifier = Modifier.size(16.dp)
      )
    } else {
      Spacer(Modifier.size(16.dp))
    }
    Text(
      text = texto,
      color = Color.White,
      fontSize = 13.5.sp,
      fontWeight = if (selecionado || destaque) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun BannerClassificacaoIndicativa(
  info: ClassificacaoIndicativa,
  compacto: Boolean
) {
  val corSelo = when (info.idade) {
    0 -> Color(0xFF00A859)
    10 -> Color(0xFF0095DA)
    12 -> Color(0xFFF5C518)
    14 -> Color(0xFFF27A1A)
    16 -> Color(0xFFE52421)
    else -> Color(0xFF141414)
  }
  val corBarra = if (info.idade >= 18) Color(0xFFE52421) else corSelo
  val corTextoSelo = if (info.idade == 12) Color(0xFF111111) else Color.White
  val sombraTexto = Shadow(
    color = Color(0xCC000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f
  )

  Row(
    modifier = Modifier
      .testTag("player_content_rating_banner")
      .clip(RoundedCornerShape(8.dp))
      .background(
        Brush.horizontalGradient(
          listOf(Color(0x99000000), Color(0x66000000), Color(0x18000000))
        )
      )
      .padding(
        start = if (compacto) 8.dp else 10.dp,
        end = if (compacto) 16.dp else 22.dp,
        top = if (compacto) 6.dp else 8.dp,
        bottom = if (compacto) 6.dp else 8.dp
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      Modifier
        .width(if (compacto) 3.dp else 4.dp)
        .height(if (compacto) 26.dp else 32.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(corBarra)
    )
    Spacer(Modifier.width(if (compacto) 10.dp else 14.dp))
    Text(
      text = "Classificação",
      style = TextStyle(
        color = Color.White,
        fontSize = if (compacto) 14.sp else 18.sp,
        fontWeight = FontWeight.Bold,
        shadow = sombraTexto
      ),
      maxLines = 1
    )
    Spacer(Modifier.width(if (compacto) 9.dp else 12.dp))
    Box(
      modifier = Modifier
        .size(if (compacto) 26.dp else 32.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(corSelo)
        .then(
          if (info.idade >= 18) {
            Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp))
          } else {
            Modifier
          }
        ),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = info.selo,
        color = corTextoSelo,
        fontSize = if (compacto) 11.sp else 13.5.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1
      )
    }
    if (info.descritores.isNotBlank()) {
      Spacer(Modifier.width(if (compacto) 9.dp else 12.dp))
      Text(
        text = info.descritores,
        style = TextStyle(
          color = Color(0xFFF8FAFC),
          fontSize = if (compacto) 13.sp else 16.sp,
          fontWeight = FontWeight.SemiBold,
          shadow = sombraTexto
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun BotaoVoltarPlayer(
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val forma = RoundedCornerShape(8.dp)
  Row(
    modifier
      .testTag("player_back_button")
      .heightIn(min = 48.dp)
      .clip(forma)
      .background(if (destaque) Color(0xCC1E293B) else Color(0x990D1320))
      .border(if (destaque) 2.dp else 1.dp, if (destaque) Color.White else Color(0x28FFFFFF), forma)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
      contentDescription = "Voltar",
      tint = Color.White,
      modifier = Modifier.size(16.dp)
    )
    Text(
      "Voltar",
      color = Color.White,
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun BotaoProximoEpisodio(
  carregando: Boolean,
  compacto: Boolean,
  rotulo: String = "Próximo ▸",
  focavel: Boolean = true,
  selecionado: Boolean = false,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered || selecionado
  val forma = RoundedCornerShape(8.dp)
  Box(
    modifier
      .testTag("player_next_episode_button")
      .heightIn(min = 48.dp)
      .clip(forma)
      .background(if (destaque) Cor.accentStrong else Color(0xCC141B2B))
      .border(if (destaque) 2.dp else 1.dp, if (destaque) Color.White else Color(0x33FFFFFF), forma)
      .hoverable(interactionSource = fonte)
      .focusProperties { canFocus = focavel }
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = if (compacto) 12.dp else 16.dp, vertical = if (compacto) 8.dp else 10.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      if (carregando) "Procurando…" else rotulo,
      color = if (destaque) Cor.sobreAccent else Color.White,
      fontSize = if (compacto) 12.sp else 13.sp,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
private fun BotaoIconePlayPausePlayer(
  tocando: Boolean,
  compacto: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  val tam = if (compacto) 44.dp else 48.dp

  Box(
    modifier
      .testTag(tag)
      .size(tam)
      .clip(CircleShape)
      .background(if (destaque) Color(0x44FFFFFF) else Color.Transparent)
      .border(
        width = if (destaque) 2.dp else 0.dp,
        color = if (destaque) Color.White else Color.Transparent,
        shape = CircleShape
      )
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
      contentDescription = if (tocando) "Pausar" else "Reproduzir",
      tint = Color.White,
      modifier = Modifier.size(if (compacto) 28.dp else 32.dp)
    )
  }
}

@Composable
private fun BotaoIconeTopoTv(
  icone: ImageVector,
  descricao: String,
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  Box(
    modifier
      .testTag(tag)
      .size(44.dp)
      .clip(CircleShape)
      .background(if (destaque) Color(0x44FFFFFF) else Color(0x55000000))
      .border(if (destaque) 2.dp else 0.dp, if (destaque) Color.White else Color.Transparent, CircleShape)
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icone,
      contentDescription = descricao,
      tint = Color.White,
      modifier = Modifier.size(24.dp)
    )
  }
}

@Composable
private fun BotaoOpcoesTv(
  tag: String,
  modifier: Modifier = Modifier,
  aoTocar: () -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  val hovered by fonte.collectIsHoveredAsState()
  val destaque = focado || hovered
  Box(
    modifier
      .testTag(tag)
      .heightIn(min = 38.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (destaque) Color.White else Color(0x55000000))
      .border(if (destaque) 2.dp else 0.dp, if (destaque) Color.White else Color.Transparent, RoundedCornerShape(6.dp))
      .hoverable(interactionSource = fonte)
      .focusable(interactionSource = fonte)
      .acaoBotaoPlayer(fonte, aoTocar = aoTocar)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = "OPÇÕES",
      style = TextStyle(
        color = if (destaque) Color(0xFF090A0F) else Color.White,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp,
        shadow = if (destaque) null else Shadow(Color.Black, Offset(0f, 1.5f), 4f)
      ),
      maxLines = 1
    )
  }
}

@Composable
private fun FaixaMiniaturasScrub(
  posicaoAlvoMs: Long,
  duracaoMs: Long,
  urlVideo: String,
  ehHls: Boolean,
  referer: String?,
  fundoFallback: String?,
  compacto: Boolean,
  extrator: ExtratorMiniaturasScrub
) {
  val offsets = listOf(-2, -1, 0, 1, 2)
  val larguraCentral = if (compacto) 156.dp else 204.dp
  val alturaCentral = if (compacto) 88.dp else 115.dp
  val larguraLado = if (compacto) 128.dp else 166.dp
  val alturaLado = if (compacto) 72.dp else 94.dp

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(alturaCentral + 20.dp)
      .testTag("player_scrub_filmstrip"),
    contentAlignment = Alignment.Center
  ) {
    // Linha guia vertical branca no centro, ligando o card em foco ate a barra de tempo
    Box(
      Modifier
        .width(2.dp)
        .height(alturaCentral + 20.dp)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xCCFFFFFF), Color.White)
          )
        )
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      offsets.forEach { deltaIdx ->
        val alvoCardMs = posicaoAlvoMs + deltaIdx * 10_000L
        val valido = alvoCardMs >= 0L && (duracaoMs <= 0L || alvoCardMs <= duracaoMs)
        val ehCentro = deltaIdx == 0
        val w = if (ehCentro) larguraCentral else larguraLado
        val h = if (ehCentro) alturaCentral else alturaLado

        var frameBitmap by remember(alvoCardMs / 10_000L, urlVideo) {
          mutableStateOf(if (valido) extrator.lerCache(alvoCardMs) else null)
        }

        LaunchedEffect(valido, alvoCardMs / 10_000L, urlVideo, ehHls, referer) {
          if (!valido || urlVideo.isBlank() || frameBitmap != null) return@LaunchedEffect
          frameBitmap = extrator.extrair(alvoCardMs, urlVideo, ehHls, referer)
        }

        Box(
          Modifier
            .width(w)
            .height(h)
            .clip(RoundedCornerShape(if (ehCentro) 6.dp else 4.dp))
            .background(Color(0xE60B0F17))
            .border(
              width = if (ehCentro) 2.5.dp else 1.dp,
              color = if (ehCentro) Color.White else if (valido) Color(0x33FFFFFF) else Color(0x18FFFFFF),
              shape = RoundedCornerShape(if (ehCentro) 6.dp else 4.dp)
            ),
          contentAlignment = Alignment.Center
        ) {
          if (valido) {
            if (frameBitmap != null) {
              Image(
                bitmap = frameBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else if (!fundoFallback.isNullOrBlank()) {
              AsyncImage(
                model = fundoFallback,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
              Box(Modifier.fillMaxSize().background(Color(0x66000000)))
            }
            if (!ehCentro) {
              Box(Modifier.fillMaxSize().background(Color(0x4D000000)))
            }
            if (frameBitmap == null) {
              Text(
                text = tempoWeb(alvoCardMs),
                color = Color.White,
                fontSize = if (ehCentro) 13.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(Color(0xAA000000))
                  .padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
        }
      }
    }
  }
}

private class ExtratorMiniaturasScrub {
  private val cache = LruCache<Long, ImageBitmap>(36)
  private val mutex = Mutex()
  @Volatile
  private var urlMapeada: String? = null
  @Volatile
  private var segmentosHls: List<Triple<Long, Long, String>> = emptyList()

  fun lerCache(tempoMs: Long): ImageBitmap? =
    cache.get(tempoMs.coerceAtLeast(0L) / 10_000L)

  fun limpar() {
    cache.evictAll()
    urlMapeada = null
    segmentosHls = emptyList()
  }

  private suspend fun resolverSegmentosHls(
    urlPlaylist: String,
    referer: String?
  ): List<Triple<Long, Long, String>> {
    if (urlMapeada == urlPlaylist && segmentosHls.isNotEmpty()) return segmentosHls
    val cabecalhos = Http.cabecalhosVideo(referer)
    var playlistAlvo = urlPlaylist
    var corpo = runCatching { Http.texto(playlistAlvo, cabecalhos, usarSonda = true) }.getOrNull()
      ?: return emptyList()

    // Se for master playlist, pega o stream de menor banda para decodificar miniaturas rapido.
    if (corpo.contains("#EXT-X-STREAM-INF")) {
      val linhas = corpo.lines()
      var melhorUri: String? = null
      var menorBw = Long.MAX_VALUE
      var i = 0
      while (i < linhas.size) {
        val l = linhas[i].trim()
        if (l.startsWith("#EXT-X-STREAM-INF")) {
          val bw = Regex("BANDWIDTH=(\\d+)").find(l)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 999_999_999L
          val prox = linhas.drop(i + 1).firstOrNull { it.trim().isNotEmpty() && !it.trim().startsWith("#") }?.trim()
          if (!prox.isNullOrBlank() && bw < menorBw) {
            menorBw = bw
            melhorUri = runCatching { URI(playlistAlvo).resolve(prox).toString() }.getOrNull()
          }
        }
        i++
      }
      if (!melhorUri.isNullOrBlank()) {
        playlistAlvo = melhorUri
        corpo = runCatching { Http.texto(playlistAlvo, cabecalhos, usarSonda = true) }.getOrNull()
          ?: return emptyList()
      }
    }

    val saida = ArrayList<Triple<Long, Long, String>>()
    var acumuladoMs = 0L
    var durProxMs = 0L
    for (linhaRaw in corpo.lines()) {
      val l = linhaRaw.trim()
      if (l.isEmpty()) continue
      if (l.startsWith("#EXTINF:")) {
        val numStr = l.removePrefix("#EXTINF:").substringBefore(",").trim()
        val segs = numStr.toDoubleOrNull() ?: 0.0
        durProxMs = (segs * 1000.0).toLong().coerceAtLeast(1000L)
      } else if (!l.startsWith("#") && durProxMs > 0L) {
        val absUrl = runCatching { URI(playlistAlvo).resolve(l).toString() }.getOrNull()
        if (!absUrl.isNullOrBlank()) {
          val fim = acumuladoMs + durProxMs
          saida.add(Triple(acumuladoMs, fim, absUrl))
          acumuladoMs = fim
        }
        durProxMs = 0L
      }
    }
    urlMapeada = urlPlaylist
    segmentosHls = saida
    return saida
  }

  suspend fun extrair(
    tempoMs: Long,
    urlVideo: String,
    ehHls: Boolean,
    referer: String?
  ): ImageBitmap? {
    val balde = tempoMs.coerceAtLeast(0L) / 10_000L
    cache.get(balde)?.let { return it }
    return withContext(Dispatchers.IO) {
      mutex.withLock {
        cache.get(balde)?.let { return@withLock it }
        val alvoMs = balde * 10_000L
        val cabecalhos = Http.cabecalhosVideo(referer)
        var fonteAlvo = urlVideo
        var tempoNaFonteUs = alvoMs * 1000L

        if (ehHls) {
          val segs = resolverSegmentosHls(urlVideo, referer)
          val encontrado = segs.firstOrNull { alvoMs >= it.first && alvoMs < it.second }
            ?: segs.lastOrNull()
            ?: return@withLock null
          fonteAlvo = encontrado.third
          tempoNaFonteUs = ((alvoMs - encontrado.first).coerceAtLeast(0L)) * 1000L
        }

        val mmr = MediaMetadataRetriever()
        try {
          mmr.setDataSource(fonteAlvo, cabecalhos)
          val raw = (
            mmr.getFrameAtTime(tempoNaFonteUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
              ?: if (ehHls) mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) else null
          ) ?: return@withLock null
          val scaled = if (raw.width > 240) {
            val h = ((raw.height.toFloat() / raw.width.toFloat()) * 224f).roundToInt().coerceAtLeast(64)
            Bitmap.createScaledBitmap(raw, 224, h, true).also {
              if (it !== raw) raw.recycle()
            }
          } else {
            raw
          }
          val img = scaled.asImageBitmap()
          cache.put(balde, img)
          img
        } catch (_: Exception) {
          null
        } finally {
          runCatching { mmr.release() }
        }
      }
    }
  }
}

@Composable
private fun TrilhoWeb(
  fracao: Float,
  guardada: Float,
  corProgresso: Color = Cor.accent,
  modifier: Modifier = Modifier,
  aoArrastar: (Float) -> Unit,
  aoSoltarArrasto: () -> Unit = {},
  aoPularTecla: (Long) -> Unit
) {
  val fonte = remember { MutableInteractionSource() }
  val focado by fonte.collectIsFocusedAsState()
  var larguraPx by remember { mutableIntStateOf(1) }
  val f = fracao.coerceIn(0f, 1f)
  val g = guardada.coerceIn(0f, 1f)

  Box(
    modifier
      .height(34.dp)
      .onSizeChanged { if (it.width > 0) larguraPx = it.width }
      .focusable(interactionSource = fonte)
      .onKeyEvent { evento ->
        if (evento.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (evento.key) {
          Key.DirectionLeft -> {
            aoPularTecla(-10_000); true
          }
          Key.DirectionRight -> {
            aoPularTecla(10_000); true
          }
          else -> false
        }
      }
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          val alvo = (offset.x / larguraPx.toFloat()).coerceIn(0f, 1f)
          aoArrastar(alvo)
          aoSoltarArrasto()
        }
      }
      .pointerInput(Unit) {
        detectHorizontalDragGestures(
          onDragEnd = { aoSoltarArrasto() },
          onDragCancel = { aoSoltarArrasto() }
        ) { change, _ ->
          change.consume()
          val alvo = (change.position.x / larguraPx.toFloat()).coerceIn(0f, 1f)
          aoArrastar(alvo)
        }
      },
    contentAlignment = Alignment.CenterStart
  ) {
    val alturaLinha = if (focado) 6.dp else 4.dp
    Box(
      Modifier
        .fillMaxWidth()
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(Color(0x3DFFFFFF))
    )
    Box(
      Modifier
        .fillMaxWidth(g)
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(Color(0x66FFFFFF))
    )
    Box(
      Modifier
        .fillMaxWidth(f)
        .height(alturaLinha)
        .clip(RoundedCornerShape(50))
        .background(corProgresso)
    )
    val tamBolinha = if (focado) 14.dp else 11.dp
    Box(
      Modifier
        .offset {
          val x = (larguraPx * f).roundToInt() - (tamBolinha.roundToPx() / 2)
          IntOffset(x.coerceIn(0, (larguraPx - tamBolinha.roundToPx()).coerceAtLeast(0)), 0)
        }
        .size(tamBolinha)
        .clip(CircleShape)
        .background(Color.White)
        .border(
          width = if (focado) 2.dp else 0.dp,
          color = if (focado) corProgresso else Color.Transparent,
          shape = CircleShape
        )
    )
  }
}

private fun tempoWeb(ms: Long): String {
  if (ms <= 0) return "00:00"
  val s = ms / 1000
  val h = s / 3600
  val m = (s % 3600) / 60
  val seg = s % 60
  return if (h > 0) {
    String.format("%d:%02d:%02d", h, m, seg)
  } else {
    String.format("%02d:%02d", m, seg)
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun SuperficieVideoPlayer(
  player: ExoPlayer,
  prefsLegenda: PreferenciasLegenda
) {
  AndroidView(
    factory = { c ->
      PlayerView(c).apply {
        useController = false
        isFocusable = false
        isFocusableInTouchMode = false
        descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        setUseArtwork(false)
        setKeepContentOnPlayerReset(true)
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        subtitleView?.apply {
          setApplyEmbeddedStyles(false)
          setApplyEmbeddedFontSizes(false)
          setStyle(prefsLegenda.estilo.captionStyleCompat())
          setFractionalTextSize(prefsLegenda.tamanho.fracao)
        }
        tag = prefsLegenda
        this.player = player
      }
    },
    update = { view ->
      if (view.tag != prefsLegenda) {
        view.tag = prefsLegenda
        view.subtitleView?.apply {
          setApplyEmbeddedStyles(false)
          setApplyEmbeddedFontSizes(false)
          setStyle(prefsLegenda.estilo.captionStyleCompat())
          setFractionalTextSize(prefsLegenda.tamanho.fracao)
        }
      }
    },
    modifier = Modifier.fillMaxSize().focusProperties { canFocus = false }
  )
}

@OptIn(UnstableApi::class)
private class TolerantAudioSink(
  private val delegate: AudioSink
) : AudioSink by delegate {

  override fun handleBuffer(
    buffer: ByteBuffer,
    presentationTimeUs: Long,
    encodedAccessUnitCount: Int
  ): Boolean {
    return try {
      delegate.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    } catch (_: AudioSink.UnexpectedDiscontinuityException) {
      delegate.handleDiscontinuity()
      delegate.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
  }
}
