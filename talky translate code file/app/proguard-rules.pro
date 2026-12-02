# Add project specific ProGuard rules here.

# --- Shrinking Optimization: Scope Keep Rules ---

# Guava & Futures (Fix for AbstractResolvableFuture crash)
-keep class androidx.concurrent.futures.AbstractResolvableFuture { *; }
-keep interface com.google.common.util.concurrent.ListenableFuture { *; }
-dontwarn com.google.common.util.concurrent.**
-dontwarn androidx.concurrent.futures.**

# ML Kit - Translation & Internals (Narrowed Preservation)
-keep class com.google.mlkit.nl.translate.** { *; }
-keep class com.google.android.gms.internal.mlkit_translate.** { *; }
-keep class com.google.android.gms.tflite.** { *; }
-keep class com.google.android.gms.common.internal.safeparcel.SafeParcelable { *; }
-keep @com.google.android.gms.common.annotation.KeepForSdk class *
-keepclassmembers class * {
    @com.google.android.gms.common.annotation.KeepForSdk <fields>;
    @com.google.android.gms.common.annotation.KeepForSdk <methods>;
}

# Hilt / Dagger - Narrowed to Entry Points and Modules
-keep @dagger.hilt.android.AndroidEntryPoint class *
-keep @dagger.Module class *
-keep @javax.inject.Inject class *
-keep @dagger.hilt.EntryPoint class *
-keep class * implements dagger.hilt.internal.GeneratedComponent { *; }
-keep class * implements dagger.hilt.internal.UnsafeCasts { *; }

# Room - Preserve Entities and DAOs
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class * { *; }
-keep class * extends androidx.room.RoomDatabase

# Coroutines & Lifecycle
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keepclassmembers class * implements androidx.lifecycle.LifecycleObserver {
    <init>(...);
}

# --- App-Specific Preservation: Model & Serialization Layer ---

# Keep Domain Models (Reflection/Serialization safety)
-keepclassmembers class com.example.offlinevoiceassistant.domain.models.** {
    <fields>;
    <init>(...);
}
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses

# WhisperJNI Preservation
-keep class io.github.givimad.whisperjni.** { *; }
-keepclassmembers class io.github.givimad.whisperjni.WhisperJNI {
    native <methods>;
}
-dontwarn io.github.givimad.whisperjni.**

# ReLinker — used for robust native .so loading
-keep class com.getkeepsafe.relinker.** { *; }
-dontwarn com.getkeepsafe.relinker.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
