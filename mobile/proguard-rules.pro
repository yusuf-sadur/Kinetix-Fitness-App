# Keep YSK Fitness serialization models, shared logic, WorkManager workers, and Room entities for R8 release builds
-keep class com.kinetix.pulse.shared.model.** { *; }
-keep class com.kinetix.pulse.shared.data.** { *; }
-keep class com.kinetix.pulse.shared.logic.** { *; }
-keep class com.kinetix.pulse.reminder.** { *; }
-keepclassmembers class * implements kotlinx.serialization.KSerializer { *; }
