package hu.maus145.dashboard.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import org.json.JSONObject
import java.util.Locale

enum class TankSceneMode(val urlFragment: String) { EXPLODED("exploded"), DRIVE("drive") }

/**
 * A térbeli E-100 vezérlője. A modell (`android/tankview`) egy WebView-ban fut az app saját fájljaiból, internet nélkül.
 * Csak megjelenít: a tankot vezérlő parancsok soha nem mennek át rajta.
 */
class TankSceneState(val mode: TankSceneMode) {
    var isReady by mutableStateOf(false)
        private set
    var failure by mutableStateOf<String?>(null)
        private set

    /** Az alkatrészek helye a nézet bal felső sarkától. */
    var anchors by mutableStateOf<Map<String, DpOffset>>(emptyMap())
        private set
    var headingDeg by mutableStateOf<Int?>(null)
        private set

    internal var webView: WebView? = null

    fun explode(on: Boolean) = run("explode($on)")
    fun turn(radians: Float) = run(String.format(Locale.US, "turn(%.4f)", radians))
    fun select(partId: String?) = run(if (partId == null) "select(null)" else "select('$partId')")
    fun fire() = run("fire()")
    fun machineGun(on: Boolean) = run("machineGun($on)")
    fun update(leftPct: Float, rightPct: Float, turretDeg: Float, gunDeg: Float) = run(
        String.format(Locale.US, "update({left:%.1f,right:%.1f,turret:%.1f,lift:%.1f})", leftPct, rightPct, turretDeg, gunDeg)
    )

    private fun run(call: String) {
        if (isReady) webView?.evaluateJavascript("view.$call", null)
    }

    internal fun fail(message: String) {
        isReady = false
        failure = message
    }

    internal fun release() {
        isReady = false
        webView = null
    }

    /** A lap ezen szól vissza; a hívások a WebView saját szálán érkeznek. */
    internal inner class Host(private val view: WebView) {
        @JavascriptInterface
        fun onReady() = onMain { isReady = true }

        @JavascriptInterface
        fun onFailed(message: String) = onMain { fail(message) }

        @JavascriptInterface
        fun onAnchors(json: String) = onMain {
            val parsed = JSONObject(json)
            anchors = parsed.keys().asSequence().associateWith { id ->
                val point = parsed.getJSONArray(id)
                DpOffset(point.getDouble(0).dp, point.getDouble(1).dp)
            }
        }

        @JavascriptInterface
        fun onHeading(degrees: Int) = onMain { headingDeg = degrees }

        private fun onMain(action: () -> Unit) {
            view.post { if (webView === view) action() }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TankScene(state: TankSceneState, modifier: Modifier = Modifier) {
    LifecycleStartEffect(state) {
        state.webView?.onResume()
        onStopOrDispose { state.webView?.onPause() }
    }

    if (state.failure != null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            SceneMessage("A térbeli kép ezen a telefonon nem indult el (${state.failure}). A vezérlés és az adatok ettől még működnek.")
        }
        return
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    state.webView = this
                    // Enélkül WRAP_CONTENT lenne, és a WebView 0 magasságú lapot adna: a modell sosem rajzolódna ki
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            state.fail("leállt a megjelenítő")
                            return true
                        }
                    }
                    addJavascriptInterface(state.Host(this), "Host")
                    loadUrl("file:///android_asset/tank/index.html#${state.mode.urlFragment}")
                }
            },
            onRelease = { view ->
                state.release()
                view.destroy()
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!state.isReady) SceneMessage("A térbeli modell betöltése…")
    }
}

@Composable
private fun SceneMessage(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 112.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun rememberTankSceneState(mode: TankSceneMode): TankSceneState = remember(mode) { TankSceneState(mode) }
