# --- JNI & Rust Bridge ---
-keep class com.scott.aeroshi.RustBridge {
    native <methods>;
}

# Dipanggil lewat nama string dari rust/lib.rs ("onProgress")
-keep interface com.scott.aeroshi.ProgressListener {
    void onProgress(java.lang.String);
}
-keepclassmembers class * implements com.scott.aeroshi.ProgressListener {
    public void onProgress(java.lang.String);
}

# --- Media3 + libdav1d (siapkan untuk tahap preview) ---
-keep class com.scott.aeroshi.Dav1dVideoRenderer { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegDecoder {
    native <methods>;
}

-dontwarn androidx.media3.**

# --- Biar stack trace error tetap kebaca kalau crash ---
-keepattributes SourceFile,LineNumberTable

# --- Skip fase optimasi berat R8, tetap shrinking & obfuscation biar APK kecil ---
-dontoptimize
