# ApexStudio ProGuard rules
# Targeted rules only — most libraries bundle their own ProGuard rules.

# Keep line numbers for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- kotlinx-serialization (official R8 full-mode rules) ---
-keepattributes *Annotation*, InnerClasses, Signature
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
# Keep serializer entry points: Companion objects and generated $serializer classes
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- GPUImage (pre-2020 AAR, JNI-backed — R8 cannot verify JNI name binding) ---
# GPUImageFilter hierarchy is instantiated directly and bound via JNI by class/method name
-keep class jp.co.cyberagent.android.gpuimage.** { *; }
-dontwarn jp.co.cyberagent.android.gpuimage.**

# --- Native methods ---
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- Enums (used in serialization) ---
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Parcelable ---
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# NOTE (app-size): no keep rule needed for assets/ - AGP shrinkResources
# only shrinks res/ resources, never assets/. (R8 rejects both forms of
# this option as unknown, which broke the release build.)

# --- Phase 2: R8 Guard additions ---
# (Snap Camera Kit keep rules moved to :feature:camerakit/consumer-rules.pro,
# shipped with that module.)

# Media3 / CameraX: no broad keep here. Verified 15 Dec 2026 by
# inspecting the exact AARs in use: media3-common/datasource/
# exoplayer/ui 1.11.1 and camera-core/camera2 1.4.1 bundle
# proguard.txt consumer rules keeping their reflection surfaces
# (DefaultRenderersFactory renderer constructors, RtmpDataSource,
# PlayerView GL views, Camera2Config$DefaultProvider, Quirk
# subclasses); media3-effect/session/transformer and
# camera-lifecycle/view bundle none (direct-API only). A blanket
# `-keep class androidx.media3.** { *; }` (and the CameraX
# equivalent) pinned every class unshrunk/unobfuscated, which
# directly lowers the R8 shrinking/obfuscation coverage Google Play
# requires from 15 Feb 2027 for apps with >10 MB DEX (ApexStudio:
# ~22 MB). If a release-only Media3/CameraX failure appears, restore
# a targeted keep for the exact class in the stack trace, not the
# whole package. Release device test still required: playback,
# Transformer export, gesture-camera preview/capture.

# Pack/sticker assets: loaded via dynamic asset paths; assets/ are never
# shrunk, so no keep rule is needed (see note above).

# PackLoader data models are @Serializable — covered by kotlinx-serialization
# rules above. GpuColorProfile / GpuFilterConfig are constructed reflectively
# by PackLoader — keep their fields.
-keepclassmembers class com.apexstudio.app.data.filter.GpuColorProfile { *; }
-keepclassmembers class com.apexstudio.app.data.filter.GpuFilterConfig { *; }
-keepclassmembers class com.apexstudio.app.data.packs.PackLoader$* { *; }

# AI auto-captions: onnxruntime-android. Broad keep RETAINED:
# verified 15 Dec 2026 that onnxruntime-android 1.24.3 AAR bundles
# NO consumer R8 rules, and the native-methods keep above does not
# protect Java classes/methods native code resolves by name
# (FindClass/GetMethodID callbacks on the OrtSession bridge).
# classes.jar is only ~121 KB, so the coverage cost is small.
# Narrow only with a release-build auto-captions device test.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# PR-G: MediaPipe Tasks (JNI + reflection-heavy task graph; release
# builds have crashed without this keep — the native layer resolves
# task classes by name).
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# MediaPipe tasks-core uses Flogger to find the logging caller by walking a
# Throwable stack and skipping frames whose class is in the
# com.google.common.flogger package (including internal caller-finder classes
# in subpackages). Keeping only FluentLogger is NOT enough: R8 renames the
# internal flogger classes, the package-prefix check fails, and
# Graph.<clinit> throws "no caller found on the stack for:
# com.google.common.flogger.FluentLogger" (device crash 19 Dec 2026,
# ExceptionInInitializerError from ImageSegmenter.createFromOptions; Graph
# stays poisoned for the process, later attempts throw NoClassDefFoundError).
# Keep the WHOLE flogger package unrenamed.
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**

# MediaPipe's native graph code reads generated protobuf-lite fields outside
# Java bytecode. Keep only fields on generated messages, not the protobuf
# runtime's unrelated classes or methods.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Phase 4: Lottie. Broad keep RETAINED for now: verified
# 15 Dec 2026 that lottie 6.7.1 AAR bundles NO consumer R8 rules,
# and the failure mode (blank/frozen sticker animation) is silent.
# Narrow only after a release-build device test shows a Lottie
# sticker animation actually advancing under R8.
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**

# Phase 4: gl-transitions shader assets + Lottie animation assets

# --- FFmpegKit (PR #156) ---
# Broad keep retained deliberately: maintained-fork AAR consumer rules
# are unverified, and other FFmpegKit forks needed a full-package keep
# to fix release-only init failure. Export is core; revisit only after
# verifying this fork's bundled consumer rules + a release export test.
-keep class com.arthenica.ffmpegkit.** { *; }
-dontwarn com.arthenica.ffmpegkit.**
-dontwarn com.arthenica.smartexception.**

# --- GStreamer & JNA (Hybrid Engine PR #2) ---
# Broad keeps retained deliberately: gst1-java-core is a plain JAR with
# no consumer rules and binds elements/callbacks by name; JNA's own
# Android guidance prescribes keeping com.sun.jna.** because it
# resolves native bindings reflectively by class/member name.
-keep class org.freedesktop.gstreamer.** { *; }
-dontwarn org.freedesktop.gstreamer.**
-keep class com.sun.jna.** { *; }
-dontwarn com.sun.jna.**

# Launch VerifyError guard: do not inline/rename the Application entry point
# or the pack-registration callees it invokes from onCreate. R8 full-mode
# inlining produced an unverifiable ApexApp.onCreate (register v264 Float).
-keep class com.apexstudio.app.ApexApp { *; }
-keepclassmembers class com.apexstudio.app.data.packs.download.DownloadedPacks { *; }
-keepclassmembers class com.apexstudio.app.data.packs.download.PackManifestRepo { *; }
-keepclassmembers class com.apexstudio.app.data.drive.DriveStudioRepository { *; }


# EditorScreen VerifyError guard (crash evidence: E5.Tb register v263 Float):
# the huge EditorScreen composable must not be R8-inlined/merged into an
# unverifiable method. Keep its entry class and editor-package members.
-keep class com.apexstudio.app.ui.screens.editor.EditorScreenKt { *; }
-keepclassmembers class com.apexstudio.app.ui.screens.editor.** { *; }
