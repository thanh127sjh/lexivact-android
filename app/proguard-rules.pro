# Attributes required for kotlinx.serialization, Room, and readable stack traces
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, EnclosingMethod
-keepattributes SourceFile, LineNumberTable
-dontnote kotlinx.serialization.AnnotationsKt

# Keep kotlinx.serialization runtime metadata & generated serializers
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lexivact.app.**$$serializer { *; }
-keepclassmembers class com.lexivact.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.lexivact.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers enum com.lexivact.app.domain.model.** { *; }

# Keep serializable domain DTOs, Room entities, remote models, and stored mock responses
-keep class com.lexivact.app.domain.model.** { *; }
-keep class com.lexivact.app.data.local.** { *; }
-keep class com.lexivact.app.data.remote.** { *; }
-keep class com.lexivact.app.data.repository.StoredMockResponse { *; }
-keep class com.lexivact.app.data.repository.StoredMockResponse$** { *; }

# Room database & generated DAO implementations
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep class androidx.room.** { *; }
-dontwarn androidx.room.paging.**

# WorkManager workers & manifest BroadcastReceiver instantiated reflectively
-keep class com.lexivact.app.service.DailyReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
    *;
}
-keep class com.lexivact.app.service.BootReminderReceiver {
    public <init>();
    *;
}
-keep class com.lexivact.app.widget.LexiVactWidgetProvider {
    public <init>();
    *;
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp 4.x optional platform integrations & compile-only annotations
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn okhttp3.internal.platform.**

# Kotlin Coroutines optional debug hooks
-dontwarn kotlinx.coroutines.debug.**
