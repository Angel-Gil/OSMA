# Conserva las clases JNA y los bindings UniFFI usados por reflexion nativa.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class uniffi.** { *; }
-keepclassmembers class uniffi.** { *; }
-keep class com.ytma.app.widget.** { *; }

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Referencias AWT/desktop opcionales dentro de jna.aar que no existen en Android.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn java.beans.**
