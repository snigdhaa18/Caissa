-keep class com.chessvision.ai.data.models.** { *; }
-keep class com.chessvision.ai.data.database.** { *; }
-keep class com.chessvision.ai.ai.** { *; }
-keep class com.chessvision.ai.engine.uci.StockfishNativeBridge { *; }
-keep class com.chessvision.ai.domain.analysis.** { *; }
-keep class org.opencv.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keepclassmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer();
}
-dontwarn org.opencv.**
-dontwarn org.tensorflow.lite.**
-dontwarn okhttp3.**
-dontwarn javax.annotation.**
