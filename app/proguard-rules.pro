# Keep SDK entry points that use reflection or runtime class lookup.
-keep class com.razorpay.** { *; }
-keep class io.livekit.** { *; }
-keep class org.webrtc.** { *; }

# Preserve annotated members used by Firebase and Android runtime components.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
