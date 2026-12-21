# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.onlychat.app.**$$serializer { *; }
-keepclassmembers class dev.onlychat.app.** {
    *** Companion;
}
-keepclasseswithmembers class dev.onlychat.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# BouncyCastle (Argon2id only): strip unused providers/modules cleanly
-dontwarn org.bouncycastle.**
