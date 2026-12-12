# Keep crash stack traces readable in the in-app error log
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Workers are created by WorkManager by class name
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# Widgets and activity aliases are referenced from the manifest
-keep class com.davoa.mysteam.widget.** { *; }

-dontwarn org.slf4j.**
