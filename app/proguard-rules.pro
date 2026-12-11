# SiagaOps Lite R8 / ProGuard Optimization Rules

# Keep annotations and line numbers for clean crash diagnostics
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep all @Keep-annotated classes & members (including Firestore models)
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve Firestore data models and no-arg constructors for CustomClassMapper reflection
-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** {
    public <init>(...);
    public *** get*(...);
    public void set*(...);
}

# Keep Firestore & Firebase annotations
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.Timestamp { *; }
-dontwarn com.google.firebase.firestore.**

# Keep Jetpack Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# Keep Kotlin Coroutines & Play Services Location
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn com.google.android.gms.**

# Strip verbose debug logs in lite/release builds for smaller DEX & faster execution
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
