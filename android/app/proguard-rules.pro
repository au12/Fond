# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class com.au12.fond.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.au12.fond.**$$serializer { *; }
-keepclassmembers class com.au12.fond.** { *** Companion; }

# QuickJS (Zipline) calls back into these from native code.
-keep class app.cash.zipline.** { *; }

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
