# PDFBox Android & BouncyCastle
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# Jsoup
-dontwarn org.jsoup.**

# ML Kit & Firebase Components DI
-keep class com.google.mlkit.common.** { *; }
-keep class com.google.mlkit.nl.translate.** { *; }
-keep class com.google.firebase.components.** { *; }

# WorkManager, Room, and App Startup
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.startup.Initializer {
    <init>();
}
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }
