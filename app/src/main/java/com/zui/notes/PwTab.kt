package com.zui.notes

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

private const val PW_HOME_URL = "https://pw.live"

/** Accept web navigation on any host; pw.live remains the tab's starting/home page. */
internal fun isHttpOrHttpsUrl(rawUrl: String): Boolean = try {
    val uri = URI(rawUrl)
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank() && uri.port in -1..65535
} catch (_: Exception) {
    false
}

private fun requiredAndroidPermissions(resources: Array<String>): Array<String>? {
    val mapped = mutableListOf<String>()
    for (resource in resources) {
        when (resource) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> mapped += Manifest.permission.CAMERA
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> mapped += Manifest.permission.RECORD_AUDIO
            else -> return null
        }
    }
    return mapped.distinct().toTypedArray()
}

/** Normalize an address entered from the Go to website dialog; plain text becomes a search. */
internal fun normalizeBrowserAddress(input: String): String {
    val value = input.trim()
    if (value.isEmpty()) return PW_HOME_URL
    if (isHttpOrHttpsUrl(value)) return value
    if (Regex("^(?:localhost|(?:[0-9]{1,3}\\.){3}[0-9]{1,3}|[^:/?#]+\\.[^:/?#]+):[0-9]{1,5}(?:[/?#].*)?$", RegexOption.IGNORE_CASE).matches(value)) {
        return "https://$value"
    }
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(value)) return value
    return if (value.any(Char::isWhitespace) || !value.contains('.')) {
        val query = URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
        "https://www.google.com/search?q=$query"
    } else "https://$value"
}

/** Hand off app/deep links to Android so WebView never shows ERR_UNKNOWN_URL_SCHEME. */
private fun openExternalApp(view: WebView, rawUrl: String): Boolean {
    val uri = Uri.parse(rawUrl)
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme != null && scheme in setOf("http", "https", "about", "javascript", "data", "blob", "file", "content")) return false
    return try {
        val intent = if (scheme == "intent") Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
        else Intent(Intent.ACTION_VIEW, uri)
        if (view.context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            view.context.startActivity(intent)
        } catch (noHandler: android.content.ActivityNotFoundException) {
            val fallback = intent.getStringExtra("browser_fallback_url")
            if (fallback != null && isHttpOrHttpsUrl(fallback)) view.loadUrl(fallback)
            else Toast.makeText(view.context, "No installed app can open this link. Return to the page and choose another option.", Toast.LENGTH_LONG).show()
        }
        true
    } catch (_: Exception) {
        Toast.makeText(view.context, "This app link could not be opened.", Toast.LENGTH_LONG).show()
        true
    }
}

private fun requestDefaultRole(context: Context, roleName: String, label: String) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(roleName)) {
                context.startActivity(roleManager.createRequestRoleIntent(roleName))
                return
            }
        }
        Toast.makeText(context, "Set the default $label in Android Settings > Default apps.", Toast.LENGTH_LONG).show()
        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    } catch (_: Exception) {
        Toast.makeText(context, "Could not open the default $label setting.", Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun PwTabScreen(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
    initialUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val startupUrl = initialUrl?.takeIf(::isHttpOrHttpsUrl) ?: PW_HOME_URL
    val activity = context as? Activity
    var browser by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var browserMenuOpen by remember { mutableStateOf(false) }
    var addressDialogOpen by remember { mutableStateOf(false) }
    var addressInput by remember { mutableStateOf("") }
    var fullScreenCustomView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var locationPromptOrigin by remember { mutableStateOf<String?>(null) }
    var showLocationPrompt by remember { mutableStateOf(false) }
    var geolocationCallback by remember { mutableStateOf<GeolocationPermissions.Callback?>(null) }
    var downloadNotice by remember { mutableStateOf<String?>(null) }

    fun hideCustomView() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        fullScreenCustomView = null
        onFullscreenChange(false)
    }
    var pendingFileChooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingWebPermission by remember { mutableStateOf<PermissionRequest?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selectedUris ->
        pendingFileChooser?.onReceiveValue(selectedUris.toTypedArray())
        pendingFileChooser = null
    }
    val webPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val request = pendingWebPermission
        if (request != null) {
            val requestedPermissions = requiredAndroidPermissions(request.resources)
            val granted = requestedPermissions != null && requestedPermissions.all { permission ->
                results[permission] == true || ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            try {
                if (granted) request.grant(request.resources) else request.deny()
            } catch (_: Exception) {
                // A page may have cancelled its permission prompt while Android's dialog was open.
            }
            pendingWebPermission = null
        }
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val origin = locationPromptOrigin
        val allowed = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        try { if (origin != null) geolocationCallback?.invoke(origin, allowed, allowed) }
        catch (_: Exception) { }
        geolocationCallback = null
        locationPromptOrigin = null
    }

    BackHandler(enabled = fullScreenCustomView != null || isFullscreen || canGoBack) {
        when {
            fullScreenCustomView != null -> hideCustomView()
            isFullscreen -> onFullscreenChange(false)
            else -> browser?.goBack()
        }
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
        if (fullScreenCustomView == null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = { browser?.goBack() }, enabled = canGoBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = { browser?.goForward() }, enabled = canGoForward) {
                    Icon(Icons.Default.ArrowForward, contentDescription = "Forward")
                }
                IconButton(onClick = { browser?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload page")
                }
                IconButton(onClick = { browser?.loadUrl(PW_HOME_URL) }) {
                    Icon(Icons.Default.Home, contentDescription = "Open pw.live homepage")
                }
                Box {
                    IconButton(onClick = { browserMenuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Browser options")
                    }
                    DropdownMenu(expanded = browserMenuOpen, onDismissRequest = { browserMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Go to website or search") },
                            onClick = {
                                browserMenuOpen = false
                                addressInput = browser?.url.orEmpty()
                                addressDialogOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Copy page link") },
                            onClick = {
                                browserMenuOpen = false
                                browser?.url?.let { pageUrl ->
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Page link", pageUrl))
                                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { androidx.compose.material3.Text("Share page") },
                            onClick = {
                                browserMenuOpen = false
                                browser?.url?.let { pageUrl ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, pageUrl)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share page"))
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { androidx.compose.material3.Text("Open in browser app") },
                            onClick = {
                                browserMenuOpen = false
                                browser?.url?.let { pageUrl ->
                                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))) }
                                    catch (_: Exception) { Toast.makeText(context, "No browser app can open this page.", Toast.LENGTH_LONG).show() }
                                }
                            },
                        )
                    DropdownMenuItem(
                        text = { Text("Downloads") },
                        onClick = {
                            browserMenuOpen = false
                            try { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                            catch (_: Exception) { Toast.makeText(context, "Open Downloads from your device's Files app.", Toast.LENGTH_LONG).show() }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Set as default browser") },
                        onClick = {
                            browserMenuOpen = false
                            requestDefaultRole(context, RoleManager.ROLE_BROWSER, "browser")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Set as default file explorer") },
                        onClick = {
                            browserMenuOpen = false
                            requestDefaultRole(context, "android.app.role.FILES", "file explorer")
                        },
                    )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onFullscreenChange(!isFullscreen) }) {
                    Icon(
                        if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                    )
                }
            }
        }
        if (fullScreenCustomView == null) downloadNotice?.let { notice ->
            androidx.compose.material3.Text(
                text = notice,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                color = MaterialTheme.colorScheme.primary,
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
                        settings.databaseEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = true
                        settings.setGeolocationEnabled(true)
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        // Keep target=_blank links in this WebView rather than silently dropping them.
                        settings.setSupportMultipleWindows(false)
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                                if (fullScreenCustomView != null) customViewCallback?.onCustomViewHidden()
                                customViewCallback = callback
                                fullScreenCustomView = view
                                onFullscreenChange(true)
                            }

                            override fun onHideCustomView() {
                                hideCustomView()
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String,
                                callback: GeolocationPermissions.Callback,
                            ) {
                                try { geolocationCallback?.invoke(locationPromptOrigin.orEmpty(), false, false) }
                                catch (_: Exception) { }
                                locationPromptOrigin = origin
                                geolocationCallback = callback
                                showLocationPrompt = true
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: WebChromeClient.FileChooserParams?,
                            ): Boolean {
                                pendingFileChooser?.onReceiveValue(null)
                                pendingFileChooser = filePathCallback
                                val acceptedTypes = fileChooserParams?.acceptTypes
                                    ?.filter { it.isNotBlank() }
                                    ?.toTypedArray()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: arrayOf("*/*")
                                return try {
                                    filePicker.launch(acceptedTypes)
                                    true
                                } catch (_: Exception) {
                                    pendingFileChooser?.onReceiveValue(null)
                                    pendingFileChooser = null
                                    false
                                }
                            }

                            override fun onPermissionRequest(request: PermissionRequest) {
                                val androidPermissions = requiredAndroidPermissions(request.resources)
                                if (androidPermissions == null) {
                                    request.deny()
                                    return
                                }
                                val missing = androidPermissions.filter { permission ->
                                    ContextCompat.checkSelfPermission(viewContext, permission) != PackageManager.PERMISSION_GRANTED
                                }
                                if (missing.isEmpty()) {
                                    request.grant(request.resources)
                                } else {
                                    pendingWebPermission?.deny()
                                    pendingWebPermission = request
                                    webPermissionLauncher.launch(missing.toTypedArray())
                                }
                            }

                            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                                if (pendingWebPermission === request) pendingWebPermission = null
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url.toString()
                                return if (isHttpOrHttpsUrl(url)) false else openExternalApp(view, url)
                            }

                            @Suppress("DEPRECATION")
                            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                                return if (isHttpOrHttpsUrl(url)) false else openExternalApp(view, url)
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                                downloadNotice = null
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                super.onPageFinished(view, url)
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                super.onReceivedError(view, request, error)
                                if (request.isForMainFrame) {
                                    canGoBack = view.canGoBack()
                                    canGoForward = view.canGoForward()
                                }
                            }

                            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                                // Keep Android's certificate validation; do not expose users to invalid TLS.
                                handler.cancel()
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
                                    .setDescription("Downloading from ${downloadUri.host ?: "the web"}")
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                mimeType?.takeIf { it.isNotBlank() }?.let { request.setMimeType(it) }
                                CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
                                userAgent?.takeIf { it.isNotBlank() }?.let { request.addRequestHeader("User-Agent", it) }
                                this.url?.let { request.addRequestHeader("Referer", it) }
                                val downloads = viewContext.getSystemService(DownloadManager::class.java)
                                    ?: error("Android download service is unavailable.")
                                downloads.enqueue(request)
                                downloadNotice = "Download started: $fileName. Check your Downloads."
                                Toast.makeText(viewContext, "Download started: $fileName", Toast.LENGTH_LONG).show()
                            } catch (error: Exception) {
                                downloadNotice = "Could not start download: ${error.message ?: "please try again."}"
                                Toast.makeText(viewContext, "Could not start download", Toast.LENGTH_LONG).show()
                            }
                        })
                        browser = this
                        loadUrl(startupUrl)
                    }
                },
            )
            fullScreenCustomView?.let { customView ->
                AndroidView(factory = { customView }, modifier = Modifier.fillMaxSize())
            }
        }
    }

    if (showLocationPrompt) {
        val origin = locationPromptOrigin.orEmpty()
        AlertDialog(
            onDismissRequest = {
                showLocationPrompt = false
                try { geolocationCallback?.invoke(origin, false, false) } catch (_: Exception) { }
                geolocationCallback = null
                locationPromptOrigin = null
            },
            title = { Text("Allow location access?") },
            text = { Text("$origin is requesting your device location. You can allow or deny this website request.") },
            confirmButton = {
                TextButton(onClick = {
                    showLocationPrompt = false
                    try {
                        locationPermissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    } catch (_: Exception) {
                        try { geolocationCallback?.invoke(origin, false, false) } catch (_: Exception) { }
                        geolocationCallback = null
                        locationPromptOrigin = null
                    }
                }) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLocationPrompt = false
                    try { geolocationCallback?.invoke(origin, false, false) } catch (_: Exception) { }
                    geolocationCallback = null
                    locationPromptOrigin = null
                }) { Text("Don't allow") }
            },
        )
    }

    if (addressDialogOpen) {
        AlertDialog(
            onDismissRequest = { addressDialogOpen = false },
            title = { Text("Go to website or search") },
            text = {
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    singleLine = true,
                    placeholder = { Text("Website address or search terms") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    browser?.loadUrl(normalizeBrowserAddress(addressInput))
                    addressDialogOpen = false
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { addressDialogOpen = false }) { Text("Cancel") } },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileChooser?.onReceiveValue(null)
            pendingFileChooser = null
            pendingWebPermission?.deny()
            pendingWebPermission = null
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
