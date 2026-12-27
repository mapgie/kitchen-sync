# Ktor looks for an IntelliJ debugger through classes Android doesn't have
-dontwarn java.lang.management.**
-dontwarn org.slf4j.**

-keepattributes SourceFile,LineNumberTable

# Room — entities must survive minification (field names map to DB column names)
-keep class com.mapgie.kitchensync.data.db.entities.** { *; }

# Room — DAO interfaces are referenced by generated code; keep all members
-keep interface com.mapgie.kitchensync.data.db.dao.** { *; }
-keep class com.mapgie.kitchensync.data.db.dao.**_Impl { *; }

# Room — RoomDatabase subclass referenced by reflection at runtime
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# DataStore — Kotlin serialization internals used by Preferences DataStore
-keepclassmembers class * {
    @androidx.datastore.preferences.protobuf.ProtoField *;
}
