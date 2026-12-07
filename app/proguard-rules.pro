# MediaRo release rules. Keep only what reflection-based libraries need.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault

# Room generates implementations reflectively referenced at runtime.
-keep class id.my.mediaro.data.local.database.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-dontwarn androidx.room.paging.**

# Kotlin coroutines internals.
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# OkHttp / Okio optional platform integrations.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 uses reflection for extractor/renderer discovery.
-dontwarn androidx.media3.**

# Coil video frame decoder.
-dontwarn coil.**
