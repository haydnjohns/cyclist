# Keep kotlinx.serialization models intact under R8 full mode
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.todoapp.voice.contract.**$$serializer { *; }
-keepclassmembers class com.todoapp.voice.contract.** {
    *** Companion;
}

# Keep Room entities and generated database/DAO constructors
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.todoapp.voice.data.TaskEntity { *; }
-keep class com.todoapp.voice.data.TaskDatabase_Impl { *; }
-keep class com.todoapp.voice.data.TaskDao_Impl { *; }
