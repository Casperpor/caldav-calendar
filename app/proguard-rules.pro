# --- Room ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class com.example.caldavcalendar.model.** { *; }
-keep class com.example.caldavcalendar.data.** { *; }

# --- Kotlin / Coroutines ---
-keep class kotlin.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# --- OkHttp ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- Compose ---
-dontwarn androidx.compose.**

# --- Сохранение служебных файлов ---
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod