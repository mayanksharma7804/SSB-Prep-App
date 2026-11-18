# ---- Razorpay Checkout ----
# Razorpay references proguard.annotation.* which isn't on the classpath, and uses reflection/JS bridges.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*
-dontwarn com.razorpay.**
-keep class com.razorpay.** { *; }
-optimizations !method/inlining/*
-dontwarn proguard.annotation.Keep
-dontwarn proguard.annotation.KeepClassMembers
-keepclasseswithmembers class * {
    public void onPayment*(...);
}

# ---- kotlinx.serialization (content JSON models) ----
-keepattributes InnerClasses,Signature,EnclosingMethod
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- Firestore model classes mapped via reflection (toObject) ----
-keep class com.ssbprep.core.data.remote.dto.** { *; }

# ---- Crashlytics: keep file/line info for readable stack traces ----
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
