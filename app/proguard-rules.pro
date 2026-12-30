# kotlinx.serialization — keep generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.forgeyn.studio.**$$serializer { *; }
-keepclassmembers class com.forgeyn.studio.** { *** Companion; }
-keepclasseswithmembers class com.forgeyn.studio.** { kotlinx.serialization.KSerializer serializer(...); }

# OkHttp platform warnings are noise in release builds
-dontwarn okhttp3.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.graalvm.nativeimage.**
-dontwarn com.oracle.svm.core.annotate.**

# security-crypto → Tink references compile-only annotations absent from
# the runtime classpath — standard for every EncryptedSharedPreferences app.
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
-dontwarn org.apache.http.**
-dontwarn javax.annotation.**
