package com.zui.notes

import android.net.http.SslError
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URI
import java.util.Locale

private const val PW_HOME_URL = "https://pw.live"

/** True only for HTTP(S) URLs hosted on pw.live or one of its own subdomains. */
internal fun isAllowedPwUrl(rawUrl: String): Boolean {
    return try {
        val uri = URI(rawUrl)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        val validPort = when {
            uri.port == -1 -> true
            scheme == "https" -> uri.port == 443
            scheme == "http" -> uri.port == 80
            else -> false
        }
        (scheme == "https" || scheme == "http") &&
            validPort && uri.rawUserInfo == null &&
            (host == "pw.live" || host.endsWith(".pw.live"))
    } catch (_: Exception) {
        false
    }
}

@Composable
internal fun PwTabScreen(modifier: Modifier = Modifier) {
    var browser by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var blockedNavigation by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = { browser?.goBack() }, enabled = canGoBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back within pw.live")
            }
            IconButton(onClick = { browser?.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload pw.live")
            }
            IconButton(onClick = { browser?.loadUrl(PW_HOME_URL) }) {
                Icon(Icons.Default.Home, contentDescription = "Open pw.live home")
            }
            Text("PW · pw.live", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        if (blockedNavigation) {
            Text(
                "Navigation blocked. This tab only opens pw.live and its subdomains.",
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (isAllowedPwUrl(request.url.toString())) return false
                            blockedNavigation = true
                            return true
                        }

                        @Suppress("DEPRECATION")
                        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                            if (isAllowedPwUrl(url)) return false
                            blockedNavigation = true
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            if (!isAllowedPwUrl(url)) {
                                blockedNavigation = true
                                view.stopLoading()
                                return
                            }
                            blockedNavigation = false
                            canGoBack = view.canGoBack()
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            canGoBack = view.canGoBack()
                        }

                        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                            handler.cancel()
                            blockedNavigation = true
                        }
                    }
                    setDownloadListener(DownloadListener { _, _, _, _, _ -> blockedNavigation = true })
                    browser = this
                    loadUrl(PW_HOME_URL)
                }
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            browser?.apply {
                stopLoading()
                webChromeClient = null
                webViewClient = WebViewClient()
                removeAllViews()
                destroy()
            }
            browser = null
        }
    }
}
