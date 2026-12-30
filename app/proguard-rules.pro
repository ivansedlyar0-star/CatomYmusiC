-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.catom.ymusic.data.api.**$$serializer { *; }
-keep,includedescriptorclasses class com.catom.ymusic.playback.**$$serializer { *; }
-keepclassmembers class com.catom.ymusic.data.api.** {
    *** Companion;
}
-keepclassmembers class com.catom.ymusic.playback.** {
    *** Companion;
}
-keepclasseswithmembers class com.catom.ymusic.data.api.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.catom.ymusic.playback.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers,allowobfuscation class * {
    @kotlinx.serialization.SerialName <fields>;
}

# OkHttp / Okio optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 & playback service
-keep class com.catom.ymusic.playback.PlaybackService { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
