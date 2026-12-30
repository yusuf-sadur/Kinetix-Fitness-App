# Keep YSK Fitness serialization models, shared enums, and Wear services for R8 release builds
-keep class com.kinetix.pulse.shared.model.** { *; }
-keep class com.kinetix.pulse.shared.data.** { *; }
-keep class com.kinetix.pulse.shared.logic.** { *; }
-keep class com.kinetix.pulse.wear.** { *; }
-keep class com.kinetix.pulse.service.** { *; }
-keepclassmembers class * implements kotlinx.serialization.KSerializer { *; }
