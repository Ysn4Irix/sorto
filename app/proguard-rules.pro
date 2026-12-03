# Keep Room entities/DAOs and WorkManager workers safe under R8
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class com.sorto.app.worker.** { *; }
