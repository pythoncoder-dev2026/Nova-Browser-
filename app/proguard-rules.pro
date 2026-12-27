# Nova Browser - Precise R8 Full Mode Keep Rules
# No broad catch-all rules; only keep classes/members strictly required by JNI/reflection.

# Strip source file names while preserving minimal stack trace line info for crash diagnostics.
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Remove all android.util.Log calls in release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static boolean isLoggable(java.lang.String, int);
}

# Native C++ anti-tamper / cert-verification JNI bridge (must keep class & method names in R8 full mode).
-keep class com.python.Nova.security.NativeSecurity {
    <init>();
    native <methods>;
}

# Local crash reporter & hidden developer file logger (survives android.util.Log stripping).
-keep class com.python.Nova.security.CrashReporter { *; }
-keep class com.python.Nova.logging.DevLogger { *; }

# Room Database: keep generated implementations and database constructor only.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public static ** getInstance(...);
}
-dontwarn androidx.room.paging.**

# WireGuard GoBackend native library (libwg-go.so / libwg-quick.so / libwg.so) JNI callbacks.
-keep class com.wireguard.android.backend.GoBackend {
    private static native <methods>;
    public <init>(android.content.Context);
}
-keep class com.wireguard.android.backend.GoBackend$VpnService {
    <init>();
    public int protect(int);
}
-keep class com.wireguard.android.backend.GoBackend$GhettoCompletableFuture {
    <fields>;
    <methods>;
}
-keep class com.wireguard.android.util.SharedLibraryLoader {
    public static void loadSharedLibrary(android.content.Context, java.lang.String);
}

# Guardian Project tor-android (libtor.so) JNI callbacks and jtorctl classes.
-keep class org.torproject.jni.TorService {
    <fields>;
    <methods>;
}
-keep class org.torproject.jni.TorService$LocalBinder {
    <methods>;
}
-keep class org.torproject.jni.GeoipUtils {
    <methods>;
}
-keep class net.freehaven.tor.control.** { *; }

# ML Kit Translate & Language Identification JNI bridges (exact package members).
-keep class com.google.mlkit.nl.translate.internal.** { *; }
-keep class com.google.mlkit.nl.languageid.internal.** { *; }
-keep class com.google.mlkit.common.internal.** { *; }
-keepclassmembers class com.google.android.gms.common.api.internal.** { *; }
-dontwarn com.google.android.gms.**
-dontwarn com.google.mlkit.**

# AndroidX BiometricPrompt callback classes referenced by framework/compat shims.
-keepclassmembers class androidx.biometric.BiometricPrompt$CryptoObject {
    public <init>(javax.crypto.Cipher);
    public javax.crypto.Cipher getCipher();
}
-dontwarn androidx.biometric.**

# AndroidX WebKit (no @JavascriptInterface exposed anywhere in Nova Browser).
-dontwarn androidx.webkit.**
-dontwarn org.chromium.**

# OkHttp optional TLS providers not bundled on Android.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Kotlin coroutines / DataStore / CameraX / Coil / ZXing warnings for optional compileOnly deps.
-dontwarn kotlinx.coroutines.debug.**
-dontwarn kotlinx.serialization.**
-dontwarn androidx.camera.**
-dontwarn com.google.zxing.**
-dontwarn coil.**
-dontwarn com.google.errorprone.annotations.**
