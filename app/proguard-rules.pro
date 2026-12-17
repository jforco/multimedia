# Reglas de R8 para Adoro.
#
# kotlinx.serialization: sus reglas vienen con la librería
# (META-INF/com.android.tools/r8/kotlinx-serialization-*.pro), así que no se repiten aquí.
# Los modelos se pueden ofuscar: el JSON usa los nombres que el compilador guarda como
# texto en cada serializador, no los nombres de los campos. Comprobado con la autoprueba
# de «Ajustes → Diagnóstico» sobre el APK de entrega (ver PRUEBAS.md).

# --- WebView ----------------------------------------------------------------
# El visor de PPTX llama a estos métodos desde JavaScript (AdoroBridge).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
