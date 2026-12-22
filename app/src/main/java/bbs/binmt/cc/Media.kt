package bbs.binmt.cc

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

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
        if (!mimeType.isNullOrBlank()) request.setMimeType(mimeType)
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        true
    } catch (_: Exception) {
        false
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserDialog(
    url: String,
    onAuthenticated: (() -> Unit)? = null,
    openForum: ((String) -> Unit)? = null,
    onClose: () -> Unit,
) {
    var view by remember { mutableStateOf<WebView?>(null) }
    var error by remember { mutableStateOf("") }
    var current by remember { mutableStateOf(url) }
    var title by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    val originalAuth = remember { authCookie() }
    var authenticated by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val loginCompleted by rememberUpdatedState(onAuthenticated)
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val barColor =
        if (colors.surface == androidx.compose.ui.graphics.Color.Black)
            androidx.compose.ui.graphics.Color.Black
        else colors.surface
    val host =
        remember(current) {
            runCatching { java.net.URI(current).host }
                .getOrNull()
                .orEmpty()
                .removePrefix("www.")
        }
    val heading = title.ifBlank { host.ifBlank { "网页浏览" } }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val openNative by rememberUpdatedState(openForum)
    var upload by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            upload?.onReceiveValue(
                WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            )
            upload = null
        }
    Dialog(
        onDismissRequest = onClose,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Surface(Modifier.fillMaxSize(), color = barColor) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                Row(
                    Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, "关闭浏览器")
                    }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(
                            heading,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        if (host.isNotBlank() && !heading.equals(host, true))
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
                        Icon(Icons.Outlined.Refresh, "刷新")
                    }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.MoreVert, "更多操作")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("后退") },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.ArrowBack,
                                        null,
                                        Modifier.size(20.dp),
                                    )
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
                            DropdownMenuItem(
                                text = { Text("刷新") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Refresh, null, Modifier.size(20.dp))
                                },
                                onClick = {
                                    menu = false
                                    error = ""
                                    view?.reload()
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
                                    runCatching {
                                            clipboard.setPrimaryClip(
                                                ClipData.newPlainText("链接", current)
                                            )
                                        }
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
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(current))
                                            )
                                        }
                                        .onFailure { notice = "没有可用的外部浏览器" }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("分享") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Share, null, Modifier.size(20.dp))
                                },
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
                if (loading && error.isBlank())
                    LinearProgressIndicator(
                        progress =
                            if (progress > 0) {
                                { progress / 100f }
                            } else null,
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                    )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                view = this
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.useWideViewPort = true
                                settings.mixedContentMode =
                                    WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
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
                                                                if (
                                                                    request.url.scheme == "mailto"
                                                                )
                                                                    Intent.ACTION_SENDTO
                                                                else Intent.ACTION_VIEW,
                                                                request.url,
                                                            )
                                                        )
                                                    }
                                                    .onFailure {
                                                        error = "没有可打开此链接的应用"
                                                    }
                                                return true
                                            }
                                            val next = browserUrl(request.url.toString())
                                            if (next == null) {
                                                error = "已阻止不安全或不支持的链接"
                                                return true
                                            }
                                            if (
                                                request.isForMainFrame &&
                                                    sameOrigin(next) &&
                                                    next != web.url &&
                                                    isForumContentLink(next)
                                            ) {
                                                openNative?.invoke(next)
                                                return true
                                            }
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
                                        }

                                        override fun onReceivedError(
                                            web: WebView,
                                            request: WebResourceRequest,
                                            failure: WebResourceError,
                                        ) {
                                            if (request.isForMainFrame) {
                                                error = "网页加载失败：${failure.description}"
                                                loading = false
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
                                        }

                                        override fun onPageFinished(web: WebView, value: String) {
                                            CookieManager.getInstance().flush()
                                            current = value
                                            canBack = web.canGoBack()
                                            canForward = web.canGoForward()
                                            progress = 100
                                            loading = false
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
                                        override fun onReceivedTitle(
                                            web: WebView,
                                            value: String?,
                                        ) {
                                            if (!value.isNullOrBlank()) title = value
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
                                                                ) {
                                                                    web.loadUrl(
                                                                        request.url.toString()
                                                                    )
                                                                } else {
                                                                    runCatching {
                                                                            context.startActivity(
                                                                                Intent(
                                                                                    Intent.ACTION_VIEW,
                                                                                    request.url,
                                                                                )
                                                                            )
                                                                        }
                                                                        .onFailure {
                                                                            notice =
                                                                                "没有可打开此链接的应用"
                                                                        }
                                                                }
                                                                destroy()
                                                                return true
                                                            }
                                                        }
                                                }
                                            (resultMsg.obj as WebView.WebViewTransport).webView =
                                                popup
                                            resultMsg.sendToTarget()
                                            return true
                                        }

                                        override fun onProgressChanged(web: WebView, value: Int) {
                                            progress = value
                                            loading = value < 100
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
                        Surface(Modifier.fillMaxSize(), color = barColor) {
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
                                            if (it.url.isNullOrBlank()) it.loadUrl(url)
                                            else it.reload()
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
    }
    BackHandler { if (view?.canGoBack() == true) view?.goBack() else onClose() }
    DisposableEffect(Unit) {
        onDispose {
            upload?.onReceiveValue(null)
            view?.stopLoading()
            view?.destroy()
        }
    }
}
