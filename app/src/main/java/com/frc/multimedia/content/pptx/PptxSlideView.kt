package com.frc.multimedia.content.pptx

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Visor PPTX basado en WebView + pptx-renderer (Apache-2.0).
 * Todo el renderizado ocurre sin red: los assets se sirven con WebViewAssetLoader
 * y cualquier petición externa se bloquea.
 *
 * Si se pasa [onThumbnail], tras mostrar cada diapositiva se captura el área
 * exacta del escenario y se entrega en JPEG para enviarla al control remoto.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PptxSlideView(
    path: String,
    slideIndex: Int,
    modifier: Modifier = Modifier,
    onSlideCount: (Int) -> Unit = {},
    onThumbnail: ((ByteArray) -> Unit)? = null
) {
    var error by remember(path) { mutableStateOf<String?>(null) }
    var loaded by remember(path) { mutableStateOf(false) }
    var webView by remember(path) { mutableStateOf<WebView?>(null) }
    var shownSlide by remember(path) { mutableStateOf(-1) }
    var slideRect by remember(path) { mutableStateOf<Rect?>(null) }
    val currentOnThumbnail by rememberUpdatedState(onThumbnail)

    val bridge: PptxBridge = remember(path) {
        PptxBridge(
            onLoadedCallback = { count ->
                loaded = true
                onSlideCount(count)
            },
            onErrorCallback = { message ->
                webView = null
                error = message
            },
            onSlideCallback = { index, rect ->
                shownSlide = index
                slideRect = rect
            }
        )
    }

    LaunchedEffect(loaded, shownSlide, webView, slideRect) {
        val view = webView ?: return@LaunchedEffect
        val rect = slideRect ?: return@LaunchedEffect
        val callback = currentOnThumbnail ?: return@LaunchedEffect
        if (!loaded || shownSlide < 0) return@LaunchedEffect
        // Deja que el WebView pinte la diapositiva antes de capturarla.
        delay(180)
        val bitmap = ThumbnailStore.captureWebView(view, rect) ?: return@LaunchedEffect
        val bytes = withContext(Dispatchers.Default) {
            ThumbnailStore.compressBitmap(bitmap)
        }
        bitmap.recycle()
        Log.d("AdoroThumb", "captura WebView slide=$shownSlide rect=$rect jpeg=${bytes?.size}")
        if (bytes != null) callback(bytes)
    }

    if (error == null) key(path, onThumbnail != null) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                Log.d("AdoroPptx", "Abriendo visor para $path")
                val file = File(path)
                val loader = WebViewAssetLoader.Builder()
                    .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                    .addPathHandler(
                        "/pptx-file/",
                        object : WebViewAssetLoader.PathHandler {
                            override fun handle(path: String): WebResourceResponse? {
                                if (!file.exists()) return null
                                return WebResourceResponse(
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    null,
                                    FileInputStream(file)
                                )
                            }
                        }
                    )
                    .build()

                WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.setSupportZoom(false)
                    settings.loadsImagesAutomatically = true
                    if (onThumbnail != null) {
                        // Necesario para que draw() capture el contenido renderizado.
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    }
                    bridge.attach(this)
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                            // Solo se registran los avisos y errores del renderizador.
                            when (message.messageLevel()) {
                                ConsoleMessage.MessageLevel.ERROR,
                                ConsoleMessage.MessageLevel.WARNING ->
                                    Log.w(
                                        "AdoroPptx",
                                        "${message.message()} @${message.sourceId()}:${message.lineNumber()}"
                                    )
                                else -> Unit
                            }
                            return true
                        }
                    }
                    webViewClient = object : WebViewClientCompat() {
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            webView = null
                            error = "Se cerró el visor de la presentación."
                            return true
                        }

                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            val url: Uri = request.url
                            if (url.host == "appassets.androidplatform.net") {
                                return loader.shouldInterceptRequest(url)
                            }
                            // Bloqueo total de red: la app es 100 % offline.
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                403,
                                "Forbidden",
                                emptyMap(),
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                    }
                    val encoded = URLEncoder.encode("/pptx-file/presentation.pptx", "UTF-8")
                    loadUrl(
                        "https://appassets.androidplatform.net/assets/pptx/index.html" +
                            "?file=$encoded&slide=$slideIndex"
                    )
                    webView = this
                }
            },
            update = { view ->
                view.evaluateJavascript(
                    "window.adoroShowSlide && window.adoroShowSlide($slideIndex)",
                    null
                )
            },
            onRelease = { view ->
                // Se libera el WebView para no dejar memoria retenida.
                view.destroy()
            }
        )
    }

    if (error != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No se pudo renderizar el PPTX.\n${error ?: ""}\n\nSolución: exporta la presentación a PDF o imágenes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else if (!loaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}

private class PptxBridge(
    private val onLoadedCallback: (Int) -> Unit,
    private val onErrorCallback: (String) -> Unit,
    private val onSlideCallback: (Int, Rect) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun attach(view: WebView) {
        view.addJavascriptInterface(this, "AdoroBridge")
    }

    @JavascriptInterface
    fun onLoaded(count: Int) {
        Log.d("AdoroPptx", "onLoaded slides=$count")
        mainHandler.post { onLoadedCallback(count) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        Log.e("AdoroPptx", "onError: $message")
        mainHandler.post { onErrorCallback(message) }
    }

    @JavascriptInterface
    fun onSlide(index: Int, left: Double, top: Double, width: Double, height: Double) {
        val rect = Rect(
            left.roundToInt(),
            top.roundToInt(),
            (left + width).roundToInt(),
            (top + height).roundToInt()
        )
        mainHandler.post { onSlideCallback(index, rect) }
    }
}
