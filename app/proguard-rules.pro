# kotlinx.serialization (modelos de la API de GitHub)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.drmusic.player.update.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.drmusic.player.update.**$$serializer { *; }
