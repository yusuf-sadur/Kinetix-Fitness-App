-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kinetix.pulse.shared.model.**$$serializer { *; }
-keepclassmembers class com.kinetix.pulse.shared.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.kinetix.pulse.shared.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
