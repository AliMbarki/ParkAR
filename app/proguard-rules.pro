# These libraries are called from native code (JNI) or read their own classes by name:
# R8 must neither rename nor remove them.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.android.filament.** { *; }
-keep class com.google.ar.** { *; }

# Compile-time only classes referenced by MediaPipe, absent on Android.
-dontwarn com.google.mediapipe.proto.**
-dontwarn com.google.auto.value.**
-dontwarn javax.lang.model.**
-dontwarn javax.annotation.processing.**
-dontwarn autovalue.shaded.**

# Optional MediaPipe backend for image embeddings: not used here, not shipped with the library.
-dontwarn com.google.ai.edge.litertlm.**

# MediaPipe logging (Flogger) finds its caller by class name on the stack: renaming it stops the
# car detector from loading.
-keep class com.google.common.flogger.** { *; }

# ML Kit (plate reading) creates its components by name: without these rules they fail to load
# (NoSuchMethodException at startup).
-keep class com.google.android.gms.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Keep readable class names in crash reports.
-dontobfuscate
