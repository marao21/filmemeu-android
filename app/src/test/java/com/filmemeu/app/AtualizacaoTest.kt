package com.filmemeu.app

import com.filmemeu.app.data.Atualizacao
import com.filmemeu.app.data.InfoAtualizacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AtualizacaoTest {

  @Test
  fun extraiVersaoDeGradleKtsEGroovy() {
    val gradleKts = """
      android {
        defaultConfig {
          applicationId = "com.filmemeu.app"
          minSdk = 23
          targetSdk = 36
          versionCode = 59
          versionName = "6.8"
        }
      }
    """.trimIndent()

    assertEquals(59L to "6.8", Atualizacao.extrairVersaoGradle(gradleKts))

    val groovy = """
      defaultConfig {
        versionCode 60
        versionName '6.9-beta'
      }
    """.trimIndent()
    assertEquals(60L to "6.9-beta", Atualizacao.extrairVersaoGradle(groovy))
    assertNull(Atualizacao.extrairVersaoGradle("android { compileSdk = 36 }"))
  }

  @Test
  fun escolheSempreAVersaoMaisNovaPrefereFirestoreEmEmpate() {
    val fs58 = InfoAtualizacao(
      versaoCodigo = 58,
      versaoNome = "6.7",
      urlApk = "https://exemplo.com/fs.apk",
      notas = "Notas Firestore",
      obrigatoria = true
    )
    val gh59 = InfoAtualizacao(
      versaoCodigo = 59,
      versaoNome = "6.8",
      urlApk = Atualizacao.URL_APK_PADRAO,
      notas = "GitHub",
      obrigatoria = false
    )
    val gh58 = gh59.copy(versaoCodigo = 58, versaoNome = "6.7")

    assertEquals(gh59, Atualizacao.escolherMaisNova(fs58, gh59))
    assertEquals(fs58, Atualizacao.escolherMaisNova(fs58, gh58))
    assertEquals(gh59, Atualizacao.escolherMaisNova(null, gh59))
    assertEquals(fs58, Atualizacao.escolherMaisNova(fs58, null))
    assertNull(Atualizacao.escolherMaisNova(null, null))
  }

  @Test
  fun normalizaLinksDeRepositorioGitHubParaApkDireto() {
    assertEquals(
      Atualizacao.URL_APK_PADRAO,
      Atualizacao.normalizarUrlApk("https://github.com/marao21/filmemeu-android")
    )
    assertEquals(
      Atualizacao.URL_APK_PADRAO,
      Atualizacao.normalizarUrlApk("https://github.com/marao21/filmemeu-android/releases/tag/apk-latest/")
    )
    assertEquals(
      "https://meuservidor.com/app.apk",
      Atualizacao.normalizarUrlApk("https://meuservidor.com/app.apk")
    )
  }

  @Test
  fun extraiDataDeReleaseGitHubHtml() {
    val html = """
      <li>
        <a href="/marao21/filmemeu-android/releases/download/apk-latest/FilmeMeu.apk">FilmeMeu.apk</a>
        <span><relative-time datetime="2026-12-10T20:15:30Z"></relative-time></span>
      </li>
    """.trimIndent()
    val ms = Atualizacao.extrairDataAssetReleaseHtml(html)
    assertNotNull(ms)
    assertEquals(Atualizacao.extrairDataIsoUtcMs("2026-12-10T20:15:30Z"), ms)
  }

  @Test
  fun detectaAtualizacaoPorCodigoOuPorUploadMaisNovoNoApkLatest() {
    val instaladoOntemMs = 1_700_000_000_000L
    val uploadHojeMs = instaladoOntemMs + 600_000L

    // 1. Codigo maior no build.gradle.kts dispara imediatamente
    val porCodigo = Atualizacao.avaliarReleaseGitHub(
      versaoLocalCodigo = 58L,
      instaladoEmMs = instaladoOntemMs,
      gradleVersao = 59L to "6.8",
      releaseUpdatedMs = instaladoOntemMs,
      apkDisponivel = true
    )
    assertNotNull(porCodigo)
    assertEquals(59L, porCodigo?.versaoCodigo)

    // 2. Mesmo sem mudar versionCode, upload mais recente que a instalacao dispara
    val porUpload = Atualizacao.avaliarReleaseGitHub(
      versaoLocalCodigo = 58L,
      instaladoEmMs = instaladoOntemMs,
      gradleVersao = 58L to "6.7",
      releaseUpdatedMs = uploadHojeMs,
      apkDisponivel = true
    )
    assertNotNull(porUpload)
    assertEquals(59L, porUpload?.versaoCodigo)
    assertEquals(Atualizacao.URL_APK_PADRAO, porUpload?.urlApk)

    // 3. Se o aparelho acabou de instalar depois do upload, nao notifica em loop
    val jaAtualizado = Atualizacao.avaliarReleaseGitHub(
      versaoLocalCodigo = 58L,
      instaladoEmMs = uploadHojeMs + 120_000L,
      gradleVersao = 58L to "6.7",
      releaseUpdatedMs = uploadHojeMs,
      apkDisponivel = true
    )
    assertNull(jaAtualizado)

    // 4. Se a versao instalada ja for maior que a do repositorio, timestamp recente nao dispara downgrade
    val instaladoMaisNovo = Atualizacao.avaliarReleaseGitHub(
      versaoLocalCodigo = 74L,
      instaladoEmMs = instaladoOntemMs,
      gradleVersao = 71L to "7.1",
      releaseUpdatedMs = uploadHojeMs,
      apkDisponivel = true
    )
    assertNull(instaladoMaisNovo)
  }

  @Test
  fun extraiVersaoJsonDoManifestoDoRelease() {
    val json = """{"versionCode":74,"versionName":"7.4","builtAtMs":1765540000000}"""
    assertEquals(74L to "7.4", Atualizacao.extrairVersaoJson(json))
    assertNull(Atualizacao.extrairVersaoJson("""{"versionCode":0,"versionName":"1.0"}"""))
    assertNull(Atualizacao.extrairVersaoJson("""invalid"""))
  }

  @Test
  fun ignoraFirestoreInfladoQuandoGitHubRealEstaAbaixo() {
    val fs73 = InfoAtualizacao(
      versaoCodigo = 73,
      versaoNome = "73",
      urlApk = Atualizacao.URL_APK_PADRAO,
      notas = "novidade no app smartphone",
      obrigatoria = false
    )
    val ghReal71 = InfoAtualizacao(
      versaoCodigo = 71,
      versaoNome = "7.1",
      urlApk = Atualizacao.URL_APK_PADRAO,
      notas = "Nova versão disponível no repositório oficial.",
      obrigatoria = false
    )
    // Aparelho 71 ja tem o mesmo APK do apk-latest (71), entao nao entra em loop por causa do 73 manual
    assertNull(Atualizacao.escolherMaisNova(fs73, null, ghReal71))

    // Se houver APK customizado externo (nao o apk-latest), ainda respeita o Firestore
    val fsExterno = fs73.copy(urlApk = "https://servidor-proprio.com/app73.apk")
    assertEquals(fsExterno, Atualizacao.escolherMaisNova(fsExterno, null, ghReal71))
  }
}
