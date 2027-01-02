# Keep TDLib JNI bridge classes and fields
-keep class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

# Keep Room entities/DAOs and Gson serialization models
-keep class com.example.avcatalog.data.** { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# Keep OkHttp / Jsoup safe
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-keep class org.jsoup.** { *; }

# Keep Media3 / ExoPlayer reflection hooks
-dontwarn androidx.media3.**
