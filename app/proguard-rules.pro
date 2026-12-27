# Native JNI bridge for hev-socks5-tunnel
-keep class hev.htproxy.** { *; }

# Keep kotlinx.serialization models and companion serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.comssincy.app.model.**$$serializer { *; }
-keepclassmembers class com.comssincy.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.comssincy.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.comssincy.app.data.GitHubUpdates$**$$serializer { *; }
-keepclassmembers class com.comssincy.app.data.GitHubUpdates$** {
    *** Companion;
}
-keepclasseswithmembers class com.comssincy.app.data.GitHubUpdates$** {
    kotlinx.serialization.KSerializer serializer(...);
}
