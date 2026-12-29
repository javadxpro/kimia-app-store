# Keep Android framework entry points and WorkManager implementations.
-keep class androidx.work.** { *; }
-keepclassmembers class androidx.work.** { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**
# Coil and Compose use reflection for some preview/debug paths; keep model metadata.
-keepclassmembers class * implements android.os.Parcelable { *; }
