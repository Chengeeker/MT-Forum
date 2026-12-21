package bbs.binmt.cc

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
fun BrowserDialog(url: String, onAuthenticated: (() -> Unit)? = null, onClose: () -> Unit) {
    var view by remember { mutableStateOf<WebView?>(null) }
    var error by remember { mutableStateOf("") }
    var current by remember { mutableStateOf(url) }
    var progress by remember { mutableIntStateOf(0) }
    var canBack by remember { mutableStateOf(false) }
    val originalAuth = remember { authCookie() }
    var authenticated by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val loginCompleted by rememberUpdatedState(onAuthenticated)
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val barColor =
        if (colors.surface == Color.Black) Color.Black
        else if (colors.surface.luminance() < .5f) Color(0xFF111215) else colors.surface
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
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = barColor) {
            Column(Modifier.systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth()
                        .height(56.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(barColor.copy(alpha = .95f), barColor.copy(alpha = .45f))
                            )
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.width(56.dp)) {
                        Icon(Icons.Outlined.Close, "关闭浏览器")
                    }
                    Text(
                        runCatching { java.net.URI(current).host }.getOrDefault("网页"),
                        Modifier.weight(1f).padding(start = 16.dp),
                        maxLines = 1,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { view?.goBack() }, enabled = canBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "后退")
                    }
                    IconButton(onClick = { view?.reload() }) { Icon(Icons.Outlined.Refresh, "刷新") }
                }
                if (error.isEmpty() && progress == 0)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (error.isEmpty() && progress < 100)
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                if (error.isNotBlank())
                    Row(
                        Modifier.fillMaxWidth().background(colors.surfaceContainer).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(error, Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                notice = ""
                                view?.reload()
                            }
                        ) { Text("重试") }
                    }
                if (notice.isNotBlank())
                    Row(
                        Modifier.fillMaxWidth().background(colors.surfaceContainer).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(notice, Modifier.weight(1f))
                        TextButton(onClick = { notice = "" }) { Text("知道了") }
                    }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            view = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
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
                                    }

                                    override fun onReceivedError(
                                        web: WebView,
                                        request: WebResourceRequest,
                                        failure: WebResourceError,
                                    ) {
                                        if (request.isForMainFrame)
                                            error = "网页加载失败：${failure.description}"
                                    }

                                    override fun onReceivedHttpError(
                                        web: WebView,
                                        request: WebResourceRequest,
                                        response: WebResourceResponse,
                                    ) {
                                        if (request.isForMainFrame)
                                            error = "网页返回 HTTP ${response.statusCode}"
                                    }

                                    override fun onReceivedSslError(
                                        web: WebView,
                                        handler: SslErrorHandler,
                                        sslError: SslError,
                                    ) {
                                        handler.cancel()
                                        error = "网页 HTTPS 证书校验失败，已停止加载。"
                                    }

                                    override fun onPageFinished(web: WebView, value: String) {
                                        CookieManager.getInstance().flush()
                                        current = value
                                        canBack = web.canGoBack()
                                        progress = 100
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
                                    override fun onCreateWindow(
                                        view: WebView,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message,
                                    ): Boolean {
                                        val popup =
                                            WebView(view.context).apply {
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = true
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
                                                                view.loadUrl(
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
                                                                        error =
                                                                            "没有可打开此链接的应用"
                                                                    }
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

                                    override fun onProgressChanged(web: WebView, value: Int) {
                                        progress = value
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
                                                error = "无法打开文件选择器"
                                            }
                                        return true
                                    }
                                }
                            setDownloadListener { target, disposition, mimeType, _, _ ->
                                if (startDownload(context, target, disposition, mimeType)) {
                                    error = ""
                                    notice = "已交给系统下载，可在通知栏查看进度。"
                                } else
                                    error = "此链接需要使用系统浏览器下载。"
                            }
                            loadUrl(url)
                        }
                    },
                )
            }
        }
        BackHandler { if (view?.canGoBack() == true) view?.goBack() else onClose() }
    }
    DisposableEffect(Unit) {
        onDispose {
            upload?.onReceiveValue(null)
            view?.stopLoading()
            view?.destroy()
        }
    }
}
