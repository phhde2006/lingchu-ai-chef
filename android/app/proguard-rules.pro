# Keep kotlinx.serialization & okhttp
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.lingchu.aichef.data.**$$serializer { *; }
-keepclassmembers class com.lingchu.aichef.data.** { *** Companion; }
-keepclasseswithmembers class com.lingchu.aichef.data.** { kotlinx.serialization.KSerializer serializer(...); }
