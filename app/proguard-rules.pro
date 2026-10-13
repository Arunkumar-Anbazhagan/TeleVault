# App Proguard rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room
-keepclassmembers class * {
    @androidx.room.* *;
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlinx Serialization
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keepclassmembers enum * {
    @kotlinx.serialization.Serializable *;
}
-keep,allowobfuscation,allowshrinking class * {
    <init>(...);
}

# Google Tink
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# WorkManager
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# TDLib (Native JNI bindings)
-keep class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

# Navigation Destinations
-keep class com.televault.app.navigation.** { *; }
-keep class * implements kotlinx.serialization.KSerializer { *; }

# ViewModels & Hilt
-keep class * extends androidx.lifecycle.ViewModel { *; }

# OkHttp DoH
-keep class okhttp3.dnsoverhttps.** { *; }

# Core Crypto & Security
-keep class com.televault.core.crypto.** { *; }
-dontwarn com.televault.core.crypto.**
-keep class com.televault.core.data.security.** { *; }
-keep class com.televault.core.data.model.** { *; }
-keep class com.televault.feature.backups.gist.** { *; }

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

