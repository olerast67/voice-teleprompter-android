# sherpa-onnx: the native library creates these classes and reads their fields by name through JNI.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Enum names are saved to the script library and settings (paragraph kind, camera target, key actions).
-keepclassmembers enum com.olerast.suflyor.** { *; }

# WorkManager (online build) creates its Room database by reflection. Room 2.6's own rule keeps the class but not,
# under R8 full mode, its no-argument constructor: without this line the online APK crashes at start.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
