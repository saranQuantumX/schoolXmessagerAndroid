# Proguard rules for SchoolXMessager
-keepattributes Signature
-keepattributes *Annotation*

# Retrofit & Gson
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.schoolx.schoolxmessenger.core.service.** { *; }
-keep class com.schoolx.schoolxmessenger.feature.**.** { *; }

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule

# [2026-11-21] Firebase Messaging ships its own consumer rules; nothing extra is needed here.
