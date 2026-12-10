# Keep kotlinx.serialization DTOs used for append-only clinical snapshots
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.prostatetracker.core.data.**$$serializer { *; }
-keepclassmembers class com.prostatetracker.core.data.** {
    *** Companion;
}
