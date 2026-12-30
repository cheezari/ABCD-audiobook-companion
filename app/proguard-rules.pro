# platform: FFmpegKit native libraries invoke Java callbacks via JNI
-keep class com.arthenica.** { *; }
-dontwarn com.arthenica.**

# platform: Room instantiates generated Database implementations via reflection
-keep class * extends androidx.room.RoomDatabase { *; }
