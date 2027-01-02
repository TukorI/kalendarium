# Kalendarium R8 / ProGuard rules for Google Play Release AAB & APK

# Preserve line numbers and source filenames for readable Google Play Console stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep WorkManager CoroutineWorker instantiated via reflection
-keep class com.example.sync.CalDavSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep AndroidManifest entry points (Activity, BroadcastReceivers, AppWidgets)
-keep class com.example.MainActivity { *; }
-keep class com.example.notifications.EventReminderReceiver { *; }
-keep class com.example.widget.KalendariumAgendaWidget { *; }
-keep class com.example.widget.KalendariumMonthWidget { *; }

# Keep Room database, entities, and DAOs safe from aggressive shrinking
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
