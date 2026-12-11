package com.example.xopvp.ui.legacy

import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.xopvp.data.session.SessionStore
import org.json.JSONObject

enum class LegacyTarget(val buttonId: String) {
    LOCAL_GAME("navGame"),
    ONLINE_GAME("onlineStartBtn"),
    PAID_TABLES("paidStartBtn"),
    WALLET("navRecharge"),
    ACCOUNT("navAccount"),
}

@Composable
fun LegacyWebView(target: LegacyTarget, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.rgb(8, 13, 24))
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportMultipleWindows(false)
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    private fun allowSupportLink(url: String): Boolean {
                        val uri = Uri.parse(url)
                        if (uri.scheme == "https" && uri.host == "t.me" && uri.path == "/Nmr14725") {
                            return try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                true
                            } catch (_: Exception) { true }
                        }
                        return false
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: return true
                        if (allowSupportLink(url)) return true
                        return request.url.host != "appassets.androidplatform.net"
                    }

                    @Deprecated("Retained for API 23 compatibility")
                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        val value = url ?: return true
                        if (allowSupportLink(value)) return true
                        return Uri.parse(value).host != "appassets.androidplatform.net"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (view == null || url?.startsWith("https://appassets.androidplatform.net/") != true) return
                        val session = SessionStore(context).load()
                        val sessionBootstrap = session?.let {
                            "localStorage.setItem('sham_token', ${JSONObject.quote(it.token)});" +
                                "localStorage.setItem('sham_username', ${JSONObject.quote(it.username)});"
                        } ?: "localStorage.removeItem('sham_token');localStorage.removeItem('sham_username');"
                        val script = """
                            (function () {
                                $sessionBootstrap
                                if (window.__shamComposeMounted) return;
                                window.__shamComposeMounted = true;
                                var style = document.createElement('style');
                                style.textContent = '.top,.bottom{display:none!important} body{padding-bottom:12px!important}';
                                document.head.appendChild(style);
                                var target = document.getElementById('__TARGET_ID__');
                                if (target) target.click();
                            })();
                        """.trimIndent().replace("__TARGET_ID__", target.buttonId)
                        view.evaluateJavascript(script, null)
                    }
                }
                val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
                loadDataWithBaseURL(
                    "https://appassets.androidplatform.net/",
                    html, "text/html", "UTF-8", null,
                )
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        },
    )
}