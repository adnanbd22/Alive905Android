# Scoped R8 keep rules for Alive 90.5FM classes & JSON-serialized models
-keepclassmembers class au.com.alive905.radio.data.** {
    <init>(...);
    *** get*(...);
    *** is*(...);
}

# Keep Media3 / ExoPlayer session & service entry points
-keep class androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.exoplayer.ExoPlayer { *; }
-dontwarn androidx.media3.**

# Keep OkHttp / Okio optional platform hooks cleanly
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Strip verbose/debug/info/warn Log calls in release APKs
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}

# Keep Chromecast OptionsProvider instantiated via manifest reflection
-keep class au.com.alive905.radio.cast.Alive905CastOptionsProvider { *; }

# Keep Home Screen AppWidgetProvider & widget receivers instantiated via manifest reflection
-keep class au.com.alive905.radio.widget.** { *; }
