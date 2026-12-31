# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kodex.agent.data.**$$serializer { *; }
-keepclassmembers class com.kodex.agent.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.kodex.agent.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# JSch uses reflection for some optional integrations.
-dontwarn com.jcraft.jsch.**
-keep class com.jcraft.jsch.** { *; }
