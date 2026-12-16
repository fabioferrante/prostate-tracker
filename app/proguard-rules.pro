# Prostate Tracker — ProGuard / R8 Rules (Release)

# Remove chamadas de android.util.Log em builds release (segurança PHI/PII)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.prostatetracker.**$$serializer { *; }
-keepclassmembers class com.prostatetracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.prostatetracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Google Identity Services / Play Services Auth (AuthorizationClient)
-keep class com.google.android.gms.auth.api.** { *; }
-keep class com.google.android.gms.common.api.** { *; }
-dontwarn com.google.android.gms.auth.api.**

# Atualizador GitHub Releases (flavor personal — Kotlinx Serialization + FileProvider)
-keep class com.prostatetracker.app.updater.GitHubReleaseDto { *; }
-keep class com.prostatetracker.app.updater.GitHubAssetDto { *; }
-keep class androidx.core.content.FileProvider { *; }
