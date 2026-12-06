# Keep OkHttp / Okio internals used via reflection-free paths.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Compose runtime metadata
-keep class androidx.compose.runtime.** { *; }
