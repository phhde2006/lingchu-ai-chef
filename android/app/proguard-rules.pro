# Keep kotlinx.serialization & okhttp
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.lingchu.aichef.data.**$$serializer { *; }
-keepclassmembers class com.lingchu.aichef.data.** { *** Companion; }
-keepclasseswithmembers class com.lingchu.aichef.data.** { kotlinx.serialization.KSerializer serializer(...); }

# Keep Glance AppWidget ActionCallback no-arg constructors for reflection on widget tap
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
