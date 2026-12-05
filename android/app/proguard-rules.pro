# MuxVPN PROMAX R8 / ProGuard rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.cybermux.muxvpn.vpn.** { *; }
-keep class hev.htproxy.** { *; }
-keep class kotlinx.serialization.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn hev.htproxy.**
