# Keep OkHttp / Okio classes
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes *Annotation*

# Keep Project Mitra data models
-keep class com.mitra.assistant.data.** { *; }

# Keep AndroidX Security Crypto & Google Tink protobuf classes used by EncryptedSharedPreferences
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
