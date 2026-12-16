# Wasl Release R8 / ProGuard Hardening Rules

# Keep WebRTC native JNI bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep Socket.IO & Engine.IO reflection classes
-keep class io.socket.** { *; }
-dontwarn io.socket.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep Firebase Messaging Service entry points
-keep class com.example.webrtccall.service.** { *; }
-keep class com.google.firebase.messaging.** { *; }

# Strip verbose debug logging in Release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
