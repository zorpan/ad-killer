-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable

# Kotlinx Serialization
-keepclassmembers class com.zorpan.adkiller.engine.model.** {
    *;
}
-keepclassmembers class com.zorpan.adkiller.data.** {
    *;
}

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
