# Reglas de R8 para FlareBelt.

# smbj (carpetas de Windows) y sus dependencias: usan reflexión y clases que Android no tiene.
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.**
-dontwarn java.lang.management.**

# smbj-rpc (listar carpetas compartidas) y lo que trae
-keep class com.rapid7.client.dcerpc.** { *; }
-dontwarn com.rapid7.client.dcerpc.**
-dontwarn com.google.common.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn org.apache.commons.**

# Beta 6: que no se pierda nada de lo que usa la conexión con Windows al achicar el APK.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions
-keep class org.slf4j.** { *; }
-keep class com.google.common.** { *; }
-keep class org.apache.commons.** { *; }
-keep class com.hierynomus.asn1.** { *; }
