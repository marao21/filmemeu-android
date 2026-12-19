package com.filmemeu.app

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.filmemeu.app.data.Tmdb
import com.filmemeu.app.net.Http
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit

/**
 * Inicializacao global do MovFlix otimizada para TV Box, Stick, tablet e celular:
 * - Cache de memoria calibrado (18% da RAM) e cache em disco (100 MB) para cartazes.
 * - RGB_565 + bitmaps de hardware para menor uso de memoria e rolagem fluida.
 * - Pool HTTP balanceado (20 conexoes totais / 10 por host) sem saturar a CPU da TV Box.
 * - Cache local em disco para respostas JSON do catalogo TMDB.
 */
class MovFlixApp : Application(), ImageLoaderFactory {

  companion object {
    @Volatile
    var instancia: MovFlixApp? = null
      private set

    @Volatile
    private var atividadeAtualRef: WeakReference<Activity>? = null

    fun atividadeEmPrimeiroPlano(): Activity? {
      val act = atividadeAtualRef?.get() ?: return null
      if (act.isFinishing || act.isDestroyed) return null
      return act
    }
  }

  override fun onCreate() {
    super.onCreate()
    instancia = this
    registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
      override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        atividadeAtualRef = WeakReference(activity)
      }

      override fun onActivityStarted(activity: Activity) {
        atividadeAtualRef = WeakReference(activity)
      }

      override fun onActivityResumed(activity: Activity) {
        atividadeAtualRef = WeakReference(activity)
      }

      override fun onActivityPaused(activity: Activity) = Unit
      override fun onActivityStopped(activity: Activity) = Unit
      override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
      override fun onActivityDestroyed(activity: Activity) {
        if (atividadeAtualRef?.get() === activity) {
          atividadeAtualRef = null
        }
      }
    })
    runCatching { Tmdb.iniciarCache(this) }
  }

  override fun newImageLoader(): ImageLoader {
    val am = getSystemService(android.app.ActivityManager::class.java)
    val poucaRam = am?.isLowRamDevice == true
    val dispatcher = Dispatcher().apply {
      maxRequests = if (poucaRam) 12 else 16
      maxRequestsPerHost = if (poucaRam) 6 else 8
    }
    val imgHttp = OkHttpClient.Builder()
      .dispatcher(dispatcher)
      .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .addInterceptor { chain ->
        chain.proceed(
          chain.request().newBuilder()
            .header("User-Agent", Http.UA)
            .build()
        )
      }
      .build()

    return ImageLoader.Builder(this)
      .okHttpClient(imgHttp)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(if (poucaRam) 0.14 else 0.18)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "img_cache"))
          .maxSizeBytes(if (poucaRam) 64L * 1024L * 1024L else 100L * 1024L * 1024L)
          .build()
      }
      .bitmapConfig(Bitmap.Config.RGB_565)
      .allowHardware(true)
      .allowRgb565(true)
      .crossfade(false)
      .respectCacheHeaders(false)
      .build()
  }
}
