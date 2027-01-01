import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import com.apexstudio.buildlogic.StripGpuImageDecoderTransform
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.attributes.Usage
import java.security.MessageDigest
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  // Baseline Profile (editor smoothness): registers the
  // generateReleaseBaselineProfile task used by BaselineProfileGenerator.
  alias(libs.plugins.androidx.baselineprofile)
}

// Identify the checked-out tree, including CI's synthetic PR merge commit.
val sourceCommit = providers.exec {
  workingDir(rootProject.projectDir)
  commandLine("git", "rev-parse", "HEAD")
  isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().ifEmpty { "unknown" } }.get()
val sourceRef = listOf(
  providers.environmentVariable("GITHUB_HEAD_REF").orNull,
  providers.environmentVariable("GITHUB_REF_NAME").orNull,
).firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotEmpty) } ?: "local"
val buildRun = providers.environmentVariable("GITHUB_RUN_ID")
  .orNull?.trim()?.takeIf(String::isNotEmpty) ?: "local"
fun buildString(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
// Large model weights are omitted from APK/AAB assets by default. Keep the 249.5 KB
// checksum-pinned person-segmentation model bundled: Background Replace uses it on
// Apply and has no in-panel download path. The 240 KB ESPCN model and 3.8 MB face
// landmarker also stay bundled for offline still-photo enhancement/cropping; use
// -PincludeBundledAiModels=true for the other bundled-fallback regression builds.
val includeBundledAiModels = providers.gradleProperty("includeBundledAiModels")
  .map(String::toBoolean).orElse(false)
val stagedAssets = layout.buildDirectory.dir("generated/runtimeAssets")
val stageRuntimeAssets by tasks.registering(org.gradle.api.tasks.Sync::class) {
  // Keep only plain task-local values in the action, not build-script providers.
  val stagedSegmenterAsset = stagedAssets.get().file("models/mediapipe/selfie_segmenter.tflite").asFile
  val expectedSegmenterSha256 = "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b"
  from(layout.projectDirectory.dir("src/main/assets"))
  if (!includeBundledAiModels.get()) {
    exclude(
      "models/mediapipe/mediapipe-hand-landmarker.task",
      "models/mediapipe/mediapipe-pose-landmarker.task",
      "models/whisper/*.onnx", "models/whisper/*.txt",
      "models/alignment/*.onnx",
      "models/background_removal/*.onnx"
    )
  }
  into(stagedAssets)
  doLast {
    check(stagedSegmenterAsset.isFile && stagedSegmenterAsset.length() == 249_537L) {
      "Background Replace requires the 249,537-byte bundled selfie_segmenter.tflite asset"
    }
    val digest = MessageDigest.getInstance("SHA-256")
    stagedSegmenterAsset.inputStream().buffered().use { input ->
      val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    val sha256 = digest.digest().joinToString("") {
      (it.toInt() and 0xff).toString(16).padStart(2, '0')
    }
    check(sha256 == expectedSegmenterSha256) {
      "Bundled selfie_segmenter.tflite checksum mismatch: $sha256"
    }
  }
}
val stagedDebugAssets = layout.buildDirectory.dir("generated/debugRuntimeAssets")
val stageDebugRuntimeAssets by tasks.registering(org.gradle.api.tasks.Sync::class) {
  from(layout.projectDirectory.dir("src/debug/assets"))
  if (!includeBundledAiModels.get()) exclude("models/style_transfer/*.onnx")
  into(stagedDebugAssets)
}
val identityAssets = layout.buildDirectory.dir("generated/buildIdentityAssets")
val generateBuildIdentity by tasks.registering {
  // Capture plain values now; the task action must not capture this script.
  val output = identityAssets.get().file("build-identity.properties").asFile
  val identityText = "commit=$sourceCommit\nref=$sourceRef\nrun=$buildRun\n"
  inputs.property("commit", sourceCommit)
  inputs.property("ref", sourceRef)
  inputs.property("run", buildRun)
  outputs.dir(identityAssets)
  doLast {
    output.parentFile.mkdirs()
    output.writeText(identityText)
  }
}
tasks.named("preBuild").configure { dependsOn(generateBuildIdentity, stageRuntimeAssets) }
tasks.matching { it.name == "preDebugBuild" || it.name == "mergeDebugAssets" }.configureEach {
  dependsOn(stageDebugRuntimeAssets)
}

// Royalty-free music library (Jamendo API): the free client ID is read from the
// JAMENDO_CLIENT_ID env var first, then from local.properties (same key).
// Get a free key at https://developer.jamendo.com/ — see README "Music library".
// Empty when unset: the app then shows the built-in offline tracks + device import.
fun musicApiKey(name: String): String {
  System.getenv(name)?.takeIf { it.isNotBlank() }?.let { return it }
  val props = Properties()
  val local = rootProject.file("local.properties")
  if (local.exists()) {
    local.inputStream().use { props.load(it) }
  }
  return props.getProperty(name, "")
}

// Drive config: env var, then local.properties, then gradle.properties.
fun driveConfig(name: String): String {
  musicApiKey(name).takeIf { it.isNotBlank() }?.let { return it }
  val props = Properties()
  val gradleProps = rootProject.file("gradle.properties")
  if (gradleProps.exists()) {
    gradleProps.inputStream().use { props.load(it) }
  }
  return props.getProperty(name, "")
}

android {
  namespace = "com.apexstudio.app"
  compileSdk = 36
  // Camera Kit is downloaded only after explicit user action through Play.
  dynamicFeatures += setOf(":feature:camerakit")

  defaultConfig {
    applicationId = "com.apexstudio.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 5
     versionName = "1.0.4"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }

    // The app ships English resources only (res/values, no values-*
    // locales), so strip library translations (AppCompat/Material/
    // Media3 etc.) from the APK instead of carrying every locale.
    // AAB language splits already limit Play download size; this also
    // shrinks the universal APK. Revisit when the app is localized
    // (AGP 8.8+ deprecates this in favour of localeFilters).
    resourceConfigurations += listOf("en")

    buildConfigField("String", "SOURCE_COMMIT", buildString(sourceCommit))
    buildConfigField("String", "SOURCE_REF", buildString(sourceRef))
    buildConfigField("String", "BUILD_RUN", buildString(buildRun))
    // Royalty-free music library: free Jamendo API client ID (empty = offline mode).
    buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${musicApiKey("JAMENDO_CLIENT_ID")}\"")
    // Google Drive manifest file id for the ApexStudio Filters Effects folder.
    // Set APEX_DRIVE_MANIFEST_ID as an env var or a local.properties key after
    // uploading apexstudio-drive-manifest.json (see packs/drive-studio/README.md).
    buildConfigField("String", "DRIVE_MANIFEST_FILE_ID", buildString(driveConfig("APEX_DRIVE_MANIFEST_ID")))
    // Full manifest download URL (optional). When set it wins over the file id.
    buildConfigField("String", "DRIVE_MANIFEST_URL", buildString(driveConfig("APEX_DRIVE_MANIFEST_URL")))
    // Optional custom Apex AI provider config for Script to Video (NOT ChatGPT).
    // Empty by default until securely configured via environment / build secrets.
    buildConfigField("String", "APEX_AI_API_KEY", buildString(driveConfig("APEX_AI_API_KEY")))
    buildConfigField("String", "APEX_AI_ENDPOINT", buildString(driveConfig("APEX_AI_ENDPOINT")))
  }

  sourceSets.getByName("main").assets.setSrcDirs(listOf(stagedAssets, identityAssets))
  sourceSets.getByName("debug").assets.setSrcDirs(listOf(stagedDebugAssets))
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      // Committed, stable debug identity (PKCS12) so the SHA-1 used
      // for Google sign-in never changes between CI builds. Debug
      // only — never used for release signing.
      storeFile = file("${rootDir}/debug.keystore")
      storeType = "PKCS12"
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
      // PR-C ("Blake" — APK size discipline): ship native libraries for arm64
      // only in release. This drops the x86_64/armeabi-v7a copies of heavy
      // native SDKs (notably Snap Camera Kit's ~96MB of .so files), roughly
      // halving their footprint. arm64-v8a covers effectively all real
      // devices (2017+); debug keeps x86_64 so emulator testing still works.
      ndk {
        abiFilters += listOf("arm64-v8a")
      }
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
      ndk {
        // Phone delivery omits emulator-only native copies; ordinary debug
        // builds retain x86_64 for local/emulator development.
        abiFilters += if (providers.gradleProperty("apexPhoneBuild").orNull == "true")
          listOf("arm64-v8a") else listOf("arm64-v8a", "x86_64")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  kotlinOptions {
    jvmTarget = "17"
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // The suite (mostly Robolectric/Compose) accumulates Robolectric
      // sandboxes, process-scoped caches and main-looper/animation state
      // for the life of a fork. CI evidence on PR #523 (18 Dec 2026):
      // forkEvery=1000 and forkEvery=100 both produced deterministic
      // AppNotIdleException failures at Compose setContent (60s each)
      // in editor panel classes (PhaseZeroToolbarTest 15, AiToolsPanelTest
      // 8, MaskPanelTest 5, EditorChromeTest 4, ...), even for content
      // with only finite animations, while neighbouring tests passed;
      // the Debug job then hit its 60-minute timeout. A manual test
      // clock fixed some classes but broke modal/lazy interactions in
      // others, so it is kept only where CI proved it (Adaptive,
      // ColorGrading, TextDuration; see ManualClockSettle.kt).
      // forkEvery=1 gives every test a fresh JVM so leaked frame
      // callbacks / looper state from an earlier test can never poison
      // a later one; maxParallelForks keeps the wall time bounded.
      // Measured 18 Dec 2026: Debug job green in ~33 minutes with
      // this configuration (previously 60-minute timeout/cancelled);
      // a Maven Central 429 flake can still fail dependency resolve,
      // and VFR emulator tests (LUT pixel threshold, portrait lock)
      // are known flakes under parallel CI load.
      // No test is skipped or weakened; this only isolates JVM state.
      all { test ->
        test.maxHeapSize = "2g"
        test.forkEvery = 1L
        test.maxParallelForks = 4
      }
      if (System.getenv("CI") == "true") {
        all { test ->
          test.addTestOutputListener(object : org.gradle.api.tasks.testing.TestOutputListener {
            override fun onOutput(
              testDescriptor: org.gradle.api.tasks.testing.TestDescriptor,
              outputEvent: org.gradle.api.tasks.testing.TestOutputEvent
            ) {
              if (
                testDescriptor.className == "com.apexstudio.app.ui.screens.editor.BackgroundReplacePanelTest" ||
                outputEvent.message.contains("PR300_WORKSPACE_DIAG")
              ) {
                print(outputEvent.message)
              }
            }
          })
          test.addTestListener(object : org.gradle.api.tasks.testing.TestListener {
            override fun beforeSuite(suite: org.gradle.api.tasks.testing.TestDescriptor) = Unit
            override fun afterSuite(
              suite: org.gradle.api.tasks.testing.TestDescriptor,
              result: org.gradle.api.tasks.testing.TestResult
            ) = Unit
            override fun beforeTest(testDescriptor: org.gradle.api.tasks.testing.TestDescriptor) {
              println("CI_TEST_STARTED ${testDescriptor.className}.${testDescriptor.name}")
            }
            override fun afterTest(
              testDescriptor: org.gradle.api.tasks.testing.TestDescriptor,
              result: org.gradle.api.tasks.testing.TestResult
            ) {
              println("CI_TEST_FINISHED ${testDescriptor.className}.${testDescriptor.name} ${result.resultType}")
              if (result.failedTestCount > 0) {
                if (testDescriptor.className == "com.apexstudio.app.ui.screens.editor.BackgroundReplacePanelTest") {
                  println("BRP_DIAG CI failure stack traces for ${testDescriptor.className}.${testDescriptor.name}")
                }
                result.exceptions.forEachIndexed { index, failure ->
                  println("CI_TEST_FAILURE ${testDescriptor.className}.${testDescriptor.name} exception=$index")
                  failure.printStackTrace(System.out)
                }
              }
            }
          })
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    jniLibs {
      // Compress native libraries in downloadable APKs. Android extracts them
      // at install time; installed storage is larger than the APK download.
      useLegacyPackaging = true
      // FFmpegKit and other native libs both provide libc++_shared.so — pick first to avoid duplicate packaging conflict.
      pickFirsts += listOf(
        "**/libc++_shared.so",
        "lib/**/libc++_shared.so",
        "**/libffmpegkit.so",
        "**/libjnidispatch.so"
      )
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

// Keep the upstream GPUImage AAR's APIs/resources, but replace only its bundled
// 4KB-aligned yuv-decoder JNI binaries with the local 16KB-aligned rebuild.
dependencies.registerTransform(StripGpuImageDecoderTransform::class.java) {
  from.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar")
  to.attribute(
    ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE,
    StripGpuImageDecoderTransform.OUTPUT_ARTIFACT_TYPE
  )
}
val gpuImageAarConfiguration = configurations.create("gpuImageAar") {
  isCanBeConsumed = false
  isCanBeResolved = true
  isTransitive = false
  attributes.attribute(
    Usage.USAGE_ATTRIBUTE,
    objects.named(Usage::class.java, Usage.JAVA_RUNTIME)
  )
}
dependencies.add(gpuImageAarConfiguration.name, "jp.co.cyberagent.android:gpuimage:2.1.0")
val gpuImageWithoutDecoder = gpuImageAarConfiguration.incoming.artifactView {
  attributes {
    attribute(
      ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE,
      StripGpuImageDecoderTransform.OUTPUT_ARTIFACT_TYPE
    )
  }
}.files

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // Community backend: Firebase Auth (Google sign-in, no guest) +
  // Firestore (free Spark). Credential Manager drives Google sign-in.
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.googleid)
  // TikTok Sign-in uses Firebase OAuthProvider (custom OIDC provider).
  implementation(libs.kotlinx.coroutines.play.services)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  // NOTE: ui-tooling-preview stays implementation: AGP rejects
  // compileOnly for Android (AAR) dependencies (verified CI
  // 15 Dec 2026, PR #499), and release compilation needs the
  // @Preview annotation on the classpath. R8 strips the unused
  // preview classes from the release DEX.
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.8.7")
  implementation(libs.androidx.navigation.compose)
  implementation(libs.coil.compose)

  // Local gesture camera: CameraX preview + lifecycle-bound frame analysis.
  implementation("androidx.camera:camera-camera2:1.4.1")
  implementation("androidx.camera:camera-lifecycle:1.4.1")
  implementation("androidx.camera:camera-view:1.4.1")

  // Media3 & Video/Audio Processing
  val media3Version = "1.11.1"
  implementation("androidx.media3:media3-exoplayer:$media3Version")
  implementation("androidx.media3:media3-ui:$media3Version")
  implementation("androidx.media3:media3-common:$media3Version")
  implementation("androidx.media3:media3-transformer:$media3Version")
  implementation("androidx.media3:media3-effect:$media3Version")
  implementation("androidx.media3:media3-session:$media3Version")
  implementation("androidx.media3:media3-datasource:$media3Version")

  // SplitInstall API for the Camera Kit Play on-demand feature.
  implementation(libs.play.feature.delivery)
  // Only the manifest-visible legal window theme lives in base. Camera Kit
  // SDK classes/native libraries remain in the on-demand feature.
  implementation("androidx.appcompat:appcompat:1.7.0")

  // FFmpeg (Hybrid Engine — handles operations Media3 cannot)
  // Non-GPL full build includes OpenH264 (not libx264), libmp3lame and concat support.
  // Maintained fork; this is a major-version/group change from the former
  // com.arthenica:ffmpeg-kit-full 6.0-2 coordinate. Do not infer source/API
  // compatibility from the artifact replacement; validate FFmpeg call sites.
  implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7")
  implementation("com.arthenica:smart-exception-java:0.2.1")

  // GStreamer (Hybrid Engine PR #2 — pipeline-based real-time effects & streaming)
  implementation("org.freedesktop.gstreamer:gst1-java-core:1.4.0") {
    exclude(group = "net.java.dev.jna", module = "jna")
  }
  // JNA >= 5.17 fixes Android 16 KB calls/RELRO boundaries; keep the Android AAR.
  implementation(libs.jna) {
    artifact {
      type = "aar"
      extension = "aar"
    }
  }

  // Serialization & Data
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
  implementation(files(gpuImageWithoutDecoder))
  implementation(project(":gpuimage-native"))
  implementation("com.google.mlkit:face-detection:16.1.7")
  // NOTE: ML Kit object-detection was evaluated for motion tracking (Wave 3)
  // and rejected: object-detection 16.2.7 needs vision-common <= 16.7.0 (its
  // ObjectDetector extends vision.common.internal.Detector, removed in 17.x),
  // while play-services-mlkit-face-detection 17.1.0 (above, via face-detection)
  // requires vision-common 17.2.0. The two cannot coexist in one module.
  // Motion tracking therefore uses face detection (already bundled) for
  // person tracks + a pure-Kotlin template tracker for everything else.
  // On-device caption translation (ML Kit Translate). Only the client
  // library ships in the APK; language packs (~30-50MB each) are NOT
  // bundled — they download on demand via ML Kit model management after
  // an explicit in-app confirmation (see CaptionTranslationEngine).
  implementation("com.google.mlkit:translate:17.0.3")
  // NOTE: ML Kit segmentation-selfie was removed (app-size work): it had zero
  // imports — all person segmentation goes through MediaPipe Tasks Vision
  // (PR-G, BackgroundReplaceEngine) with its model on-demand via PackManager.
  // Keeping the dep would bundle its ~249 KB .tflite model asset for nothing.

  // Phase 4: GitHub open-source integrations (all Apache-2.0/MIT/OFL)
  // Lottie animated stickers/overlays — https://github.com/airbnb/lottie-android
  implementation("com.airbnb.android:lottie:6.7.1")
  implementation("com.airbnb.android:lottie-compose:6.7.1")
  // Ken Burns pan/zoom for photo slideshow — https://github.com/flavioarfaria/KenBurnsView (Apache-2.0)
  implementation("com.flaviofaria:kenburnsview:1.0.7")
  // On-device Whisper speech recognition for auto-captions —
  // https://github.com/microsoft/onnxruntime (MIT). Official Maven
  // artifact, no NDK/JNI of our own. Model (~103MB in 3 file packs)
  // downloads on first use via PackManager, NOT bundled in the APK.
  implementation("com.microsoft.onnxruntime:onnxruntime-android:1.24.3")

  // On-device inference only; reviewed model files are required separately.
  implementation("org.tensorflow:tensorflow-lite:2.17.0")

  // PR-G: MediaPipe Tasks Vision for per-clip background replace
  // (person segmentation) — https://github.com/google-ai-edge/mediapipe
  // (Apache-2.0). Official Maven artifact (Google Maven). The
  // checksum-pinned segmentation model is bundled from src/main/assets
  // and staged into production APK/AAB assets by stageRuntimeAssets above.
  implementation("com.google.mediapipe:tasks-vision:0.10.35")

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)

  // Baseline Profile: installs the generated baseline-prof.txt into
  // release builds (faster cold start + first editor open). The profile
  // itself is generated on-device (BaselineProfileGenerator) — until it
  // lands in src/main/baseline-prof.txt this dep is a harmless no-op.
  implementation(libs.androidx.profileinstaller)

  // Baseline Profile generator (on-device only; never runs in CI).
  androidTestImplementation(libs.androidx.benchmark.macro.junit4)
  androidTestImplementation(libs.androidx.uiautomator)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.core)
  // Explicit: BaselineProfileGenerator imports InstrumentationRegistry
  // from the monitor artifact (do not rely on the transitive copy).
  androidTestImplementation(libs.androidx.test.monitor)
  androidTestImplementation(libs.androidx.test.runner)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
