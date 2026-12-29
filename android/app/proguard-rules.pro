# Conserva las clases JNA y los bindings UniFFI usados por reflexion nativa.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class uniffi.** { *; }
-keepclassmembers class uniffi.** { *; }
-keep class com.osma.app.widget.** { *; }

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Referencias AWT/desktop opcionales dentro de jna.aar que no existen en Android.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn java.beans.**

# Elimina llamadas Log.v/d/i y sus strings en compilaciones release.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
