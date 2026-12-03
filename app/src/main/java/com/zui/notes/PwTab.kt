package com.zui.notes

import android.app.Activity
import android.app.DownloadManager
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.URLUtil
import android.webkit.WebView
import android.webkit.WebResourceError
import android.webkit.WebViewClient
import android.widget.Toast
import android.webkit.WebChromeClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.net.URI
import java.util.Locale

private const val PW_HOME_URL = "https://pw.live"

private fun returnToPwPage(view: WebView, fallbackUrl: String) {
    if (isAllowedPwUrl(view.url.orEmpty())) {
        view.visibility = WebView.VISIBLE
        view.settings.javaScriptEnabled = true
        return
    }
    val history = view.copyBackForwardList()
    val current = history.currentIndex
    val currentEntryIsPw = current >= 0 && isAllowedPwUrl(history.getItemAtIndex(current).url)
    if (currentEntryIsPw) {
        view.loadUrl(fallbackUrl)
        return
    }
    val priorPwPage = (current - 1 downTo 0).firstOrNull { isAllowedPwUrl(history.getItemAtIndex(it).url) }
    if (priorPwPage != null) view.goBackOrForward(priorPwPage - current) else view.loadUrl(fallbackUrl)
}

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
internal fun PwTabScreen(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalContext.current as? Activity
    var browser by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var blockedNavigation by remember { mutableStateOf(false) }
    var downloadNotice by remember { mutableStateOf<String?>(null) }
    var lastAllowedUrl by remember { mutableStateOf(PW_HOME_URL) }

    BackHandler(enabled = isFullscreen || canGoBack) {
        if (isFullscreen) onFullscreenChange(false) else browser?.goBack()
    }
    DisposableEffect(activity, isFullscreen) {
        val controller = activity?.window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        if (controller != null) {
            if (isFullscreen) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (blockedNavigation || downloadNotice != null) {
            Text(
                text = if (blockedNavigation) "Navigation blocked. This tab only opens pw.live and its subdomains." else downloadNotice.orEmpty(),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                color = if (blockedNavigation) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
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
                            val scheme = request.url.scheme?.lowercase(Locale.ROOT)
                            if (request.isForMainFrame && (scheme == "http" || scheme == "https")) {
                                // Let WebView inspect the response so its DownloadListener can
                                // hand external-hosted files to Android's Downloads service.
                                // A non-PW page stays hidden and is discarded below.
                                blockedNavigation = true
                                downloadNotice = null
                                view.visibility = WebView.INVISIBLE
                                view.settings.javaScriptEnabled = false
                                return false
                            }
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
                                view.visibility = WebView.INVISIBLE
                                view.settings.javaScriptEnabled = false
                                return
                            }
                            view.settings.javaScriptEnabled = true
                            view.visibility = WebView.VISIBLE
                            blockedNavigation = false
                            downloadNotice = null
                            lastAllowedUrl = url
                            canGoBack = view.canGoBack()
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            if (!isAllowedPwUrl(url)) {
                                view.stopLoading()
                                returnToPwPage(view, lastAllowedUrl)
                                return
                            }
                            canGoBack = view.canGoBack()
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            super.onReceivedError(view, request, error)
                            if (request.isForMainFrame && !isAllowedPwUrl(request.url.toString())) {
                                view.stopLoading()
                                returnToPwPage(view, lastAllowedUrl)
                            }
                        }

                        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                            handler.cancel()
                            blockedNavigation = true
                            if (!isAllowedPwUrl(view.url.orEmpty())) returnToPwPage(view, lastAllowedUrl)
                        }
                    }
                    setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        try {
                            val downloadUri = Uri.parse(url)
                            require(downloadUri.scheme.equals("http", ignoreCase = true) || downloadUri.scheme.equals("https", ignoreCase = true)) {
                                "This download link is not an HTTP or HTTPS URL."
                            }
                            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                            val request = DownloadManager.Request(downloadUri)
                                .setTitle(fileName)
                                .setDescription("Downloading from PW")
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            mimeType?.takeIf { it.isNotBlank() }?.let { request.setMimeType(it) }
                            CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
                            userAgent?.takeIf { it.isNotBlank() }?.let { request.addRequestHeader("User-Agent", it) }
                            this.url?.let { request.addRequestHeader("Referer", it) }
                            val downloads = viewContext.getSystemService(DownloadManager::class.java)
                                ?: error("Android download service is unavailable.")
                            downloads.enqueue(request)
                            blockedNavigation = false
                            downloadNotice = "Download started: $fileName. Check your Downloads."
                            Toast.makeText(viewContext, "Download started: $fileName", Toast.LENGTH_LONG).show()
                            if (!isAllowedPwUrl(this.url.orEmpty())) returnToPwPage(this, lastAllowedUrl)
                        } catch (error: Exception) {
                            downloadNotice = "Could not start download: ${error.message ?: "please try again."}"
                            Toast.makeText(viewContext, "Could not start download", Toast.LENGTH_LONG).show()
                            if (!isAllowedPwUrl(this.url.orEmpty())) returnToPwPage(this, lastAllowedUrl)
                        }
                    })
                    browser = this
                    loadUrl(PW_HOME_URL)
                }
                },
            )
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = CircleShape,
                shadowElevation = 4.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isFullscreen) {
                        IconButton(onClick = { browser?.goBack() }, enabled = canGoBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back within pw.live")
                        }
                        IconButton(onClick = { browser?.reload() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload pw.live")
                        }
                        IconButton(onClick = { browser?.loadUrl(PW_HOME_URL) }) {
                            Icon(Icons.Default.Home, contentDescription = "Open pw.live home")
                        }
                    }
                    IconButton(onClick = { onFullscreenChange(!isFullscreen) }) {
                        Icon(
                            if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                        )
                    }
                }
            }
        }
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
