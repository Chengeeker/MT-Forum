package bbs.binmt.cc

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import android.net.http.SslError
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirpackage bbs.binmt.cc

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import android.net.http.SslError
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Opens an external page in the system browser engine through Chrome Custom Tabs, the same way
 * Telegram does. The toolbar, title, domain, back/forward, refresh and the overflow menu belong to
 * the browser app (Via, Chrome, HeyTap), so pages start rendering inside that toolbar immediately
 * instead of waiting for an in-app window to compose.
 */
private const val CUSTOM_TABS_SERVICE = "android.support.customtabs.action.CustomTabsService"

/** Browsers that answer Custom Tabs, preferred in the order Telegram-style apps use. */
private fun customTabBrowsers(context: Context): List<String> {
    val manager = context.packageManager
    val service = Intent(CUSTOM_TABS_SERVICE)
    val found =
        runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    manager.queryIntentServices(
                        service,
                        android.content.pm.PackageManager.ResolveInfoFlags.of(0),
                    )
                else manager.queryIntentServices(service, 0)
            }
            .getOrDefault(emptyList())
            .mapNotNull { it.serviceInfo?.packageName }
            .distinct()
    if (found.isEmpty()) return emptyList()
    val preferred =
        listOf(
            "mark.via",
            "mark.via.gp",
            "com.android.chrome",
            "com.brave.browser",
            "org.mozilla.firefox",
        )
    val fallback =
        runCatching {
                manager.resolveActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://bbs.binmt.cc/")),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
                )?.activityInfo?.packageName
            }
            .getOrNull()
    return (listOfNotNull(fallback) + preferred + found).distinct().filter { it in found }
}

private var warmTabClient: CustomTabsClient? = null

/** Bind once so the first link opens with a warmed toolbar instead of a white frame. */
fun warmCustomTabs(context: Context) {
    if (warmTabClient != null) return
    val pkg = customTabBrowsers(context).firstOrNull() ?: return
    runCatching {
        CustomTabsClient.bindCustomTabsService(
            context,
            pkg,
            object : CustomTabsServiceConnection() {
                override fun onCustomTabsServiceConnected(
                    name: android.content.ComponentName,
                    client: CustomTabsClient,
                ) {
                    warmTabClient = client
                    runCatching { client.warmup(0) }
                }

                override fun onServiceDisconnected(name: android.content.ComponentName) {
                    warmTabClient = null
                }
            },
        )
    }
}

fun openWebPage(context: Context, url: String, onError: (String) -> Unit = {}) {
    val target = Uri.parse(url)
    if (target.scheme !in setOf("http", "https") || target.host.isNullOrBlank()) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, target)) }
            .onFailure { onError("没有可打开此链接的应用") }
        return
    }
    val builder =
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
    // Naming the package keeps Android from silently falling back to an in-app WebView;
    // Via then draws the exact toolbar the user expects.
    val pkg = customTabBrowsers(context).firstOrNull()
    if (pkg != null) {
        val intent = builder.build().apply { this.intent.setPackage(pkg) }
        if (runCatching { intent.launchUrl(context, target) }.isSuccess) return
    }
    if (runCatching { builder.build().launchUrl(context, target) }.isSuccess) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, target)) }
        .onFailure { onError("没有可打开外部浏览器的应用") }
}

internal fun startDownload(
    context: Context,
    target: String,
    contentDisposition: String? = null,
    mimeType: String? = null,
): Boolean {
    val url = browserUrl(target) ?: return false
    val filename =
        runCatching { URLUtil.guessFileName(url, contentDisposition, mimeType) }
            .getOrNull()
            .orEmpty()
            .ifBlank { "MT论坛下载" }
    return try {
        val request =
            DownloadManager.Request(Uri.parse(url))
                .setTitle(filename)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
        if (!mimeType.isNullOrBlank()) request.setMimeType(mimeType)
        // Forum attachments are served only to a signed-in session, so DownloadManager needs
        // the same session cookie the in-app HTTP client uses.
        if (sameOrigin(url)) {
            request.addRequestHeader("User-Agent", USER_AGENT)
            request.addRequestHeader("Referer", "$ORIGIN/")
            runCatching { CookieManager.getInstance().getCookie(url) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { request.addRequestHeader("Cookie", it) }
        }
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        true
    } catch (_: Exception) {
        false
    }
}

private fun browserHost(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull().orEmpty().removePrefix("www.")

internal fun isForumAttachment(url: String): Boolean = sameOrigin(url) && isFileLink(url)

fun downloadAttachment(context: Context, url: String, onError: (String) -> Unit) {
    if (!startDownload(context, url)) onError("附件下载启动失败，请稍后重试")
}

/**
 * In-app browser drawn inside the app window (not a dialog window), so the toolbar is on screen
 * in the very first frame and the content area uses the theme background instead of system white.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    url: String,
    onAuthenticated: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val background =
        if (colors.surface == Color.Black) Color.Black
        else if (colors.surface.luminance() < .5f) Color(0xFF111215) else colors.surface
    val backgroundArgb = background.toArgb()
    var view by remember { mutableStateOf<WebView?>(null) }
    var error by remember { mutableStateOf("") }
    var current by remember(url) { mutableStateOf(url) }
    var title by remember(url) { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var painted by remember(url) { mutableStateOf(false) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val originalAuth = remember(url) { authCookie() }
    var authenticated by remember(url) { mutableStateOf(false) }
    val loginCompleted by rememberUpdatedState(onAuthenticated)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val host = remember(current) { browserHost(current) }
    val heading = title.ifBlank { host.ifBlank { "网页浏览" } }
    var upload by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            upload?.onReceiveValue(
                WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            )
            upload = null
        }
    // Keep the themed backdrop painted until the engine has real content, so no white frame shows.
    val contentAlpha by animateFloatAsState(if (painted) 1f else 0f, label = "browserContent")

    DisposableEffect(Unit) {
        onDispose {
            upload?.onReceiveValue(null)
            view?.stopLoading()
            view?.destroy()
            view = null
        }
    }
    BackHandler { if (view?.canGoBack() == true) view?.goBack() else onClose() }

    Column(Modifier.fillMaxSize().background(background)) {
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(60.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Close, "关闭浏览器", tint = colors.onSurface)
            }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                    heading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                if (host.isNotBlank())
                    Text(
                        host,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
            }
            IconButton(
                onClick = {
                    error = ""
                    notice = ""
                    view?.reload()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Outlined.Refresh, "刷新", tint = colors.onSurface)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.MoreVert, "更多操作", tint = colors.onSurface)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("后退") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(20.dp))
                        },
                        enabled = canBack,
                        onClick = {
                            menu = false
                            view?.goBack()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("前进") },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowForward,
                                null,
                                Modifier.size(20.dp),
                            )
                        },
                        enabled = canForward,
                        onClick = {
                            menu = false
                            view?.goForward()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("复制链接") },
                        leadingIcon = {
                            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(20.dp))
                        },
                        enabled = current.isNotBlank(),
                        onClick = {
                            menu = false
                            runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("链接", current)) }
                                .onSuccess { notice = "链接已复制" }
                                .onFailure { notice = "无法复制链接" }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("在外部浏览器打开") },
                        leadingIcon = {
                            Icon(Icons.Outlined.OpenInBrowser, null, Modifier.size(20.dp))
                        },
                        enabled = current.isNotBlank(),
                        onClick = {
                            menu = false
                            runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current)))
                                }
                                .onFailure { notice = "没有可用的外部浏览器" }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享") },
                        leadingIcon = { Icon(Icons.Outlined.Share, null, Modifier.size(20.dp)) },
                        enabled = current.isNotBlank(),
                        onClick = {
                            menu = false
                            runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND)
                                                .setType("text/plain")
                                                .putExtra(Intent.EXTRA_TEXT, current),
                                            "分享链接",
                                        )
                                    )
                                }
                                .onFailure { notice = "无法打开系统分享" }
                        },
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(background)) {
            if (loading && error.isBlank())
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxSize(),
                )
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(background)) {
            AndroidView(
                modifier =
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = contentAlpha }
                        .then(if (painted) Modifier else Modifier.background(background)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        view = this
                        setBackgroundColor(backgroundArgb)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.setSupportMultipleWindows(true)
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        webViewClient =
                            object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    web: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    if (request.url.scheme !in setOf("http", "https")) {
                                        runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        if (request.url.scheme == "mailto")
                                                            Intent.ACTION_SENDTO
                                                        else Intent.ACTION_VIEW,
                                                        request.url,
                                                    )
                                                )
                                            }
                                            .onFailure { error = "没有可打开此链接的应用" }
                                        return true
                                    }
                                    val next = browserUrl(request.url.toString())
                                    if (next == null) {
                                        error = "已阻止不安全或不支持的链接"
                                        return true
                                    }
                                    // Everything stays inside this view: the OAuth handshake has
                                    // to run on the forum origin so the session cookie lands here.
                                    return false
                                }

                                override fun onPageStarted(
                                    web: WebView,
                                    value: String,
                                    icon: android.graphics.Bitmap?,
                                ) {
                                    current = value
                                    error = ""
                                    progress = 0
                                    loading = true
                                    painted = false
                                }

                                override fun onPageCommitVisible(web: WebView, value: String) {
                                    painted = true
                                }

                                override fun onReceivedError(
                                    web: WebView,
                                    request: WebResourceRequest,
                                    failure: WebResourceError,
                                ) {
                                    if (request.isForMainFrame) {
                                        error = "网页加载失败：${failure.description}"
                                        loading = false
                                        painted = true
                                    }
                                }

                                override fun onReceivedHttpError(
                                    web: WebView,
                                    request: WebResourceRequest,
                                    response: WebResourceResponse,
                                ) {
                                    if (request.isForMainFrame) {
                                        error = "网页返回 HTTP ${response.statusCode}"
                                        loading = false
                                        painted = true
                                    }
                                }

                                override fun onReceivedSslError(
                                    web: WebView,
                                    handler: SslErrorHandler,
                                    sslError: SslError,
                                ) {
                                    handler.cancel()
                                    error = "网页 HTTPS 证书校验失败，已停止加载。"
                                    loading = false
                                    painted = true
                                }

                                override fun onPageFinished(web: WebView, value: String) {
                                    CookieManager.getInstance().flush()
                                    current = value
                                    canBack = web.canGoBack()
                                    canForward = web.canGoForward()
                                    progress = 100
                                    loading = false
                                    painted = true
                                    if (
                                        !authenticated &&
                                            sameOrigin(value) &&
                                            authCookie().isNotBlank() &&
                                            authCookie() != originalAuth
                                    ) {
                                        authenticated = true
                                        loginCompleted?.invoke()
                                    }
                                }
                            }
                        webChromeClient =
                            object : WebChromeClient() {
                                override fun onReceivedTitle(web: WebView, value: String?) {
                                    if (!value.isNullOrBlank() && !value.contains("404"))
                                        title = value
                                }

                                override fun onProgressChanged(web: WebView, value: Int) {
                                    progress = value
                                    loading = value < 100
                                    if (value > 0 && web.contentHeight > 0) painted = true
                                }

                                override fun onCreateWindow(
                                    web: WebView,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: android.os.Message,
                                ): Boolean {
                                    val popup =
                                        WebView(web.context).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.setSupportMultipleWindows(false)
                                            webViewClient =
                                                object : WebViewClient() {
                                                    override fun shouldOverrideUrlLoading(
                                                        popup: WebView,
                                                        request: WebResourceRequest,
                                                    ): Boolean {
                                                        if (
                                                            request.url.scheme in
                                                                setOf("http", "https")
                                                        )
                                                            web.loadUrl(request.url.toString())
                                                        else
                                                            runCatching {
                                                                    context.startActivity(
                                                                        Intent(
                                                                            Intent.ACTION_VIEW,
                                                                            request.url,
                                                                        )
                                                                    )
                                                                }
                                                                .onFailure {
                                                                    notice = "没有可打开此链接的应用"
                                                                }
                                                        destroy()
                                                        return true
                                                    }
                                                }
                                        }
                                    (resultMsg.obj as WebView.WebViewTransport).webView = popup
                                    resultMsg.sendToTarget()
                                    return true
                                }

                                override fun onShowFileChooser(
                                    web: WebView,
                                    callback: ValueCallback<Array<Uri>>,
                                    params: FileChooserParams,
                                ): Boolean {
                                    if (!sameOrigin(web.url.orEmpty())) return false
                                    upload?.onReceiveValue(null)
                                    upload = callback
                                    runCatching { picker.launch(params.createIntent()) }
                                        .onFailure {
                                            callback.onReceiveValue(null)
                                            upload = null
                                            notice = "无法打开文件选择器"
                                        }
                                    return true
                                }
                            }
                        setDownloadListener { target, disposition, mimeType, _, _ ->
                            if (startDownload(context, target, disposition, mimeType)) {
                                notice = "已交给系统下载，可在通知栏查看进度。"
                            } else {
                                notice = "此链接需要使用系统浏览器下载。"
                            }
                        }
                        loadUrl(url)
                    }
                },
            )
            if (error.isNotBlank())
                Surface(Modifier.fillMaxSize(), color = background) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Outlined.WifiOff,
                            null,
                            Modifier.size(48.dp),
                            tint = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("网页无法打开", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                error = ""
                                loading = true
                                view?.let {
                                    if (it.url.isNullOrBlank()) it.loadUrl(url) else it.reload()
                                }
                            }
                        ) {
                            Text("重新加载")
                        }
                    }
                }
            if (notice.isNotBlank())
                Surface(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            notice,
                            Modifier.weight(1f).padding(vertical = 14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { notice = "" }) { Text("知道了") }
                    }
                }
        }
    }
}
