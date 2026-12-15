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

# Media3 / CameraX: no broad keep here. Both ship consumer R8 rules in
# their AARs covering their reflection/JNI surfaces; a blanket
# `-keep class androidx.media3.** { *; }` (and the CameraX equivalent)
# pinned every class unshrunk/unobfuscated, which directly lowers the
# R8 shrinking/obfuscation coverage Google Play requires from
# 15 Feb 2027 for apps with >10 MB DEX (ApexStudio: ~22 MB). If a
# release-only Media3/CameraX failure appears, restore a targeted
# keep for the exact class in the stack trace, not the whole package.

# Pack/sticker assets: loaded via dynamic asset paths; assets/ are never
# shrunk, so no keep rule is needed (see note above).

# PackLoader data models are @Serializable — covered by kotlinx-serialization
# rules above. GpuColorProfile / GpuFilterConfig are constructed reflectively
# by PackLoader — keep their fields.
-keepclassmembers class com.apexstudio.app.data.filter.GpuColorProfile { *; }
-keepclassmembers class com.apexstudio.app.data.filter.GpuFilterConfig { *; }
-keepclassmembers class com.apexstudio.app.data.packs.PackLoader$* { *; }

# AI auto-captions: onnxruntime-android. No broad keep: the AAR bundles
# consumer R8 rules for its JNI bridge, app code calls the API directly
# (kept by reference), and the native-methods keep above covers JNI
# entry points. The old blanket keep pinned the whole package
# unshrunk/unobfuscated (see Media3 note above).

# PR-G: MediaPipe Tasks (JNI + reflection-heavy task graph; release
# builds have crashed without this keep — the native layer resolves
# task classes by name).
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# MediaPipe tasks-core uses Flogger to find the logging caller by walking a
# Throwable stack for FluentLogger. R8 can rename or inline that stack anchor,
# causing Graph.<clinit> to throw "no caller found on the stack" at startup.
-keep class com.google.common.flogger.FluentLogger { *; }

# MediaPipe's native graph code reads generated protobuf-lite fields outside
# Java bytecode. Keep only fields on generated messages, not the protobuf
# runtime's unrelated classes or methods.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Phase 4: Lottie. No broad keep: lottie-android bundles consumer R8
# rules for the model classes it reflects over. The old blanket keep
# pinned the whole package unshrunk/unobfuscated (see Media3 note
# above). Device-check a Lottie sticker animation on the release
# build: failure mode would be a blank/frozen animation, not a crash.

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
