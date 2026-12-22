# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Keep stack trace line numbers readable while obfuscating
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses
-renamesourcefileattribute SourceFile

# VaultChat domain models & Room entities
-keep class com.example.domain.model.** { *; }
-keep class com.example.data.local.*Entity { *; }
-keep class com.example.data.local.VaultDatabase { *; }
-keep class com.example.data.local.VaultDatabase_Impl { *; }

# Transport & RTDB DTOs
-keep class com.example.data.transport.PeerDirectoryEntry { *; }
-keep class com.example.data.transport.IncomingRtdbEnvelope { *; }
-keep class com.example.data.transport.IncomingRtdbSignal { *; }
-keep class com.example.data.transport.P2pIncomingFileMeta { *; }
-keep class com.example.data.transport.TurnServerConfig { *; }

# Firebase Auth & Realtime Database reflection
-keepclassmembers class com.google.firebase.database.** { *; }
-keepclassmembers class com.google.firebase.auth.** { *; }
-dontwarn com.google.firebase.database.**
-dontwarn com.google.firebase.auth.**

# WebRTC native JNI bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-dontwarn org.chromium.**

# Android Keystore / crypto providers
-keepclassmembers class javax.crypto.** { *; }
-keepclassmembers class java.security.** { *; }

# Silence harmless optional coroutine / bytecode warnings
-dontwarn kotlinx.coroutines.debug.**
-dontwarn java.lang.instrument.**
