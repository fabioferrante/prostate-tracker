# Keep kotlinx.serialization serializers for AppPreferences and DualWrapHeader
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.prostatetracker.core.security.**$$serializer { *; }
-keepclassmembers class com.prostatetracker.core.security.** {
    *** Companion;
}
