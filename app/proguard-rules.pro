# Production R8 / ProGuard hardening rules for Mix Video
# Obfuscation & shrinking are enabled for release builds in app/build.gradle.kts.

# Hide original source file paths from release APKs
-renamesourcefileattribute SourceFile

# Strip verbose/debug/info logs from release bytecode
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static boolean isLoggable(java.lang.String, int);
}

# Preserve Compose, Coroutines, and Reflection metadata needed by Room/Moshi
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Room Database entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class com.example.data.local.** { *; }
-keep interface com.example.data.local.MediaDao { *; }
-dontwarn androidx.room.paging.**

# Moshi JSON adapters & generated models
-keepclasseswithmembers class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class com.example.** { *; }
-dontwarn com.squareup.moshi.**

# Retrofit / OkHttp
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# AndroidX Media3 / ExoPlayer & MediaSession
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# LibVLC native JNI bindings (required so native decoder callbacks resolve)
-keep class org.videolan.libvlc.** { *; }
-keep interface org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

# Firebase / App Check / Play Services
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.errorprone.annotations.**

# Keep public data model classes used across serialization/UI safely
-keep class com.example.data.model.** { *; }

# Suppress harmless warnings from optional desktop/JDK annotations
-dontwarn javax.annotation.**
-dontwarn java.lang.invoke.**
-dontwarn org.jetbrains.annotations.**
