import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

fun envOrProp(name: String): String =
  (System.getenv(name) ?: (project.findProperty(name) as? String) ?: "").trim()

fun String.asBuildConfigString(): String =
  "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

fun normalizeSha256Hex(raw: String): String =
  raw.replace(":", "").replace(" ", "").trim().uppercase()

val releaseKeystorePath = envOrProp("KEYSTORE_PATH")
val releaseKeystorePassword = envOrProp("KEYSTORE_PASSWORD")
val releaseKeyAlias = envOrProp("KEY_ALIAS")
val releaseKeyPassword = envOrProp("KEY_PASSWORD")
val releaseKeystoreFile = if (releaseKeystorePath.isNotEmpty()) file(releaseKeystorePath) else null
val hasReleaseSigning =
  releaseKeystoreFile != null &&
    releaseKeystoreFile.isFile &&
    releaseKeystorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

val expectedCertSha256 = normalizeSha256Hex(envOrProp("EXPECTED_CERT_SHA256"))
val githubReleasesRepo = envOrProp("GITHUB_RELEASES_REPO")

val androidSdkRoot =
  System.getenv("ANDROID_SDK_ROOT")
    ?: System.getenv("ANDROID_HOME")
    ?: ""
val hasNdkInstalled =
  System.getenv("ANDROID_NDK_HOME")?.let { file(it).isDirectory } == true ||
    (androidSdkRoot.isNotEmpty() &&
      file("$androidSdkRoot/ndk").let { it.isDirectory && (it.listFiles()?.isNotEmpty() == true) })
val hasCmakeInstalled =
  androidSdkRoot.isNotEmpty() &&
    file("$androidSdkRoot/cmake").let { it.isDirectory && (it.listFiles()?.isNotEmpty() == true) }
val hasNativeToolchain = hasNdkInstalled && hasCmakeInstalled

android {
  namespace = "com.python.Nova"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.python.Nova"
    minSdk = 26
    targetSdk = 37
    versionCode = 1
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    buildConfigField("String", "EXPECTED_CERT_SHA256", expectedCertSha256.asBuildConfigString())
    buildConfigField("String", "GITHUB_RELEASES_REPO", githubReleasesRepo.asBuildConfigString())
    buildConfigField("boolean", "NATIVE_SECURITY_ENABLED", hasNativeToolchain.toString())

    if (hasNativeToolchain) {
      externalNativeBuild {
        cmake {
          cppFlags += listOf("-std=c++17", "-fvisibility=hidden", "-fno-exceptions", "-fno-rtti")
          arguments += listOf(
            "-DEXPECTED_CERT_SHA256_HEX=$expectedCertSha256",
            "-DNOVA_PACKAGE_NAME=com.python.Nova"
          )
        }
      }
    }

    // Build one lean APK containing only 64-bit and 32-bit ARM native libraries.
    ndk {
      abiFilters += listOf("arm64-v8a", "armeabi-v7a")
    }
  }

  androidResources {
    localeFilters += listOf("en", "hi")
  }

  if (hasNativeToolchain) {
    externalNativeBuild {
      cmake {
        path = file("src/main/cpp/CMakeLists.txt")
      }
    }
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = releaseKeystoreFile
        storePassword = releaseKeystorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
        enableV1Signing = false
        enableV2Signing = true
        enableV3Signing = true
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isDebuggable = false
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    jniLibs {
      excludes += listOf("lib/x86/**", "lib/x86_64/**")
    }
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "/META-INF/*.kotlin_module"
      excludes += "/DebugProbesKt.bin"
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Unused template dependencies are commented out to keep APK size lean.
dependencies {
  coreLibraryDesugaring(libs.desugar.jdk.libs)

  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.biometric)
  // CameraX removed: replaced with zero-permission Google Code Scanner (play-services-code-scanner).
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.swiperefreshlayout)
  implementation(libs.androidx.webkit)
  // Coil removed: home wallpaper uses built-in ImageDecoder / BitmapFactory.
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  implementation(libs.wireguard.tunnel)
  implementation(libs.tor.android)
  implementation(libs.zxing.core)
  implementation(libs.play.services.code.scanner)
  implementation(libs.mlkit.translate)
  implementation(libs.mlkit.language.id)
  implementation(libs.androidx.metrics.performance)
  implementation(libs.androidx.profileinstaller)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
