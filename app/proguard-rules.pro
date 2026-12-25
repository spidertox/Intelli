# ProGuard & R8 optimization rules for Intelli

# Match the focus workaround in IntelliApplication in optimized release builds (b/469958424).
-assumevalues class androidx.compose.ui.ComposeUiFlags {
    public static boolean isBypassUnfocusableComposeViewEnabled return false;
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepnames class kotlinx.serialization.PolymorphicSerializer
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
    @kotlinx.serialization.Serializable <fields>;
}

# PostHog Android SDK (AAR ships consumer-rules.pro; keep source line numbers for R8 stack trace deobfuscation)
-keepattributes SourceFile,LineNumberTable
-dontwarn com.posthog.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil Image Loader
-keep class coil.** { *; }
-dontwarn coil.**

# JSch SSH
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

# Sora Editor
-keep class io.github.rosemoe.sora.** { *; }
-dontwarn io.github.rosemoe.sora.**

# Termux Terminal Emulator & JNI
-keep class com.termux.terminal.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Commons Compress & XZ
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }

# Markwon & JLaTeXMath
-dontwarn io.noties.markwon.**
-dontwarn ru.noties.jlatexmath.**
-keep class io.noties.markwon.** { *; }
-keep class ru.noties.jlatexmath.** { *; }

# JLaTeXMath core engine (org.scilab.forge.jlatexmath) —
# MacroInfo dispatches *_macro methods via java.lang.reflect.Method;
# R8 renaming these breaks \begin{aligned}, \begin{matrix}, etc.
-keep class org.scilab.forge.jlatexmath.** { *; }
-dontwarn org.scilab.forge.jlatexmath.**

# Guava ListenableFuture
-keep class com.google.common.util.concurrent.ListenableFuture { *; }
-dontwarn com.google.common.util.concurrent.**

# Android Architecture Components
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Strip out Debug and Verbose logs from the release binary
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
# WorkManager's Room database is created by reflection; R8 full mode strips its no-arg constructor.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Shizuku starts this class by name (from this APK) in a process of its own
-keep class ai.intelli.data.adb.DeviceShellService { <init>(...); }
# The virtual screen helper: Shizuku starts the service by name, app_process the main class (docs/vscreen)
-keep class ai.intelli.data.vscreen.VScreenService { <init>(...); }
-keep class ai.intelli.data.vscreen.VScreenMain { public static void main(java.lang.String[]); }

# Keep CREATOR on every Parcelable, so view states saved by library or system views
# (e.g. androidx ViewPager$SavedState) can be read back when the activity is recreated
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class androidx.viewpager.widget.ViewPager$SavedState {
    public static final ** CREATOR;
}

# Home-screen widgets: Glance tells widget types apart by their GlanceAppWidget class name, and starts a widget
# button's ActionCallback by its class name. v2.0.5-beta.10 merged ChatsWidget, ActionsWidget and ScriptsWidget into
# one class, so redrawing "the Chats widgets" drew every Intelli widget as Chats. Keep each one whole and named.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { <init>(); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# Hub WebSocket transport (data/remote/core/hubws): its proto3 JSON codec reads the generated messages' @WireField
# fields, their ADAPTERs and enum constants by reflection (classes named in the annotations). Unused messages may
# still be removed; the ones kept keep their names and these members.
-keepnames class exa.language_server_pb.**
-keepclassmembers class exa.language_server_pb.** {
    @com.squareup.wire.WireField <fields>;
    public static final com.squareup.wire.ProtoAdapter ADAPTER;
}
-keepclassmembers enum exa.language_server_pb.** {
    public static **[] values();
    <fields>;
}

# On-device models (LiteRT-LM): its native library calls back into these classes by name (message callbacks, tools)
# and the AAR ships no keep rules.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# Issue #7: release 2.0.13 (158) crashes on first composition (MainActivity / CHAT) with
#   java.lang.VerifyError: Verifier rejected class w82: Object w82.invoke(Object, Object)
#   failed to verify: [0x5D9] Rejecting invocation, expected 0 argument registers,
#   method signature has 1 or more
# "expected 0 argument registers" is the ART verifier reading an invoke/range whose
# argument-count byte wrapped to 0: R8 whole-program optimization (inlining /
# specialization of @Composable methods and their lambdas, proguard-android-optimize.txt,
# AGP 9.5.1 / Kotlin 2.3.20) emitted a call wider than the dex format allows, so ART
# rejects the lambda class before any app code in it can run. Debug builds are unaffected
# (R8 never runs), which matches the report (release-only, 5 s uptime, first screen).
# Same failure family as the known R8 unverifiable-dex bug in Compose code
# (https://issuetracker.google.com/issues/573664753), whose documented workaround is to
# exclude @Composable methods from R8 optimization. Apply it to androidx Compose and to
# Intelli's own composables (the rejected class is an app-side Compose lambda reached
# from MainActivity), while leaving shrinking/obfuscation of everything else on.
# Remove these once the bundled R8 is fixed and a release build is verified on device;
# if a future release still VerifyErrors, the fallback is -dontoptimize for one release.
-keepclasseswithmembers class androidx.** {
    @androidx.compose.runtime.Composable <methods>;
}
-keepclassmembers class androidx.** {
    @androidx.compose.runtime.Composable <methods>;
}
-keepclasseswithmembers class ai.intelli.** {
    @androidx.compose.runtime.Composable <methods>;
}
-keepclassmembers class ai.intelli.** {
    @androidx.compose.runtime.Composable <methods>;
}

# Issue #7 fallback (v2.0.15): v2.0.14 with only the @Composable keep rules above
# still crashes on launch on the reporter's device, so optimization is now off
# entirely for this release. Shrinking and obfuscation stay on; only R8's
# whole-program optimization (the step emitting the unverifiable invoke/range)
# is disabled. Trade-off: slightly larger/slower APK for one release.
# Remove -dontoptimize once a release build is verified on device and the
# bundled R8 fix is confirmed; keep the @Composable rules above either way.
-dontoptimize

# WebView @JavascriptInterface bridges (browser & YouTube background media tracking)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

