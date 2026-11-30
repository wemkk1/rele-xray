# ============================================================
# Veyro ProGuard / R8 rules
# ============================================================

# --- JNI native bridge ---
-keep class com.veyro.vpn.native.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- libXray (Go JNI) ---
-keep class libXray.** { *; }
-keep class go.** { *; }

# --- Kotlin Serialization ---
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep @kotlinx.serialization.Serializable class * {
    *;
}
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kotlinx.serialization.** { *; }

# --- Room (DAOs, entities, database) ---
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * implements androidx.room.RoomDatabase$Callback { *; }
-keep class * implements androidx.room.migration.Migration { *; }

# --- ZXing & CameraX ---
-keep class com.google.zxing.** { *; }
-keep class androidx.camera.** { *; }

# --- OkHttp 5.1.1 ---
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }

# --- Glance widgets ---
-keep class androidx.glance.** { *; }

# --- DataStore ---
-keep class androidx.datastore.** { *; }

# --- Kotlin coroutines ---
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# --- Remove verbose logging in release ---
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- Keep BuildConfig ---
-keep class com.veyro.vpn.BuildConfig { *; }

# --- General Android ---
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
