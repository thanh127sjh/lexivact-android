# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Room generated implementations
-keep class * extends androidx.room.RoomDatabase { <init>(); }
