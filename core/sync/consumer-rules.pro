# Keep kotlinx.serialization models for E2EE sync envelopes and manifests
-keepattributes *Annotation*, InnerClasses
-keep class com.prostatetracker.core.sync.**$$serializer { *; }
-keepclassmembers class com.prostatetracker.core.sync.** {
    *** Companion;
}
