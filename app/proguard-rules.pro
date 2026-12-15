# Reglas de R8 para Adoro.

# --- kotlinx.serialization -------------------------------------------------
# Los serializadores se generan en tiempo de compilación; hay que conservarlos.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.frc.multimedia.** {
    *** Companion;
}
-keepclasseswithmembers class com.frc.multimedia.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <1>$<2> {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Modelos propios (se serializan en el catálogo y en el protocolo) -------
-keep class com.frc.multimedia.core.model.** { *; }
-keep class com.frc.multimedia.connection.** { *; }

# --- WebView ----------------------------------------------------------------
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- Coil -------------------------------------------------------------------
-dontwarn okio.**
-dontwarn okhttp3.**
