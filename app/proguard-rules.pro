-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.omgchess.app.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.omgchess.app.** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.omgchess.app.** {
    *** Companion;
}

-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
