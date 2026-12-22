package bbs.binmt.cc

import android.webkit.CookieManager
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

class ForumClient(private val context: android.content.Context? = null) {
    /**
     * Posts the forum's own login form without a WebView. The CDN challenge is solved in
     * [request], so the same native transport that reads pages also signs in.
     */
    suspend fun login(
        username: String,
        password: String,
        field: String,
        questionId: Int,
        answer: String,
        remember: Boolean,
    ) {
        require(field == "username" || field == "email")
        val before = authCookie()
        val entry = "$ORIGIN/member.php?mod=logging&action=login"
        val (loginUrl, source) = request(entry, null)
        val document = Jsoup.parse(source, loginUrl)
        val form = document.selectFirst("form#loginform, form[id^=loginform_]")
        if (form == null) {
            val message = formMessage(document)
            error(if (message.isNullOrBlank()) "论坛登录页暂时不可用，请稍后重试" else message)
        }
        if (document.selectFirst("[name=seccodeverify], [name=secanswer]") != null)
            error("官网要求额外验证码，请改用 QQ 授权登录。")
        val action =
            safeUrl(form.attr("action"), loginUrl) ?: error("论坛登录地址异常，请稍后重试")
        require(sameOrigin(action)) { "论坛登录地址异常，请稍后重试" }
        val formhash = form.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
        require(formhash.isNotBlank()) { "论坛登录表单缺少校验值，请稍后重试" }
        val fields =
            buildList {
                add("formhash" to formhash)
                add("referer" to "$ORIGIN/")
                add("loginfield" to field)
                add("username" to username)
                add("password" to password)
                add("questionid" to questionId.toString())
                if (answer.isNotBlank()) add("answer" to answer)
                add("cookietime" to if (remember) "31104000" else "0")
            }
        val (resultUrl, result) = request(action, fields)
        val after = authCookie()
        if (after.isNotBlank() && after != before) return
        val message = formMessage(Jsoup.parse(result, resultUrl))
        error(
            when {
                message.isNullOrBlank() -> "登录失败，请检查账号和密码后重试"
                message.contains("欢迎您回来") || message.contains("登录成功") -> return
                else -> message
            }
        )
    }

    private fun formMessage(document: org.jsoup.nodes.Document): String? =
        document
            .select(
                "#messagetext, .alert_error, .alert_info, .comiis_password_top p, #returnmessage_"
            )
            .map { it.text().trim() }
            .firstOrNull { it.isNotBlank() }

    suspend fun preview(url: String): Page {
        val result = request(url, null)
        return withContext(Dispatchers.Default) { ForumParser.parse(result.second, result.first) }
    }

    suspend fun load(url: String, fields: Map<String, String>? = null): Page {
        // Attachments answer with a binary body; parsing them as a page used to fail inside the
        // WebView fallback with an English "Failed requirement." assertion.
        if (fields == null && isFileLink(url)) error("这是附件链接，请直接点击下载")
        val session = authCookie()
        val response = source(url, fields?.entries?.map { it.key to it.value })
        val page =
            try {
                withContext(Dispatchers.Default) {
                    ForumParser.parse(response.second, response.first)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (fields != null || context == null || !readOnlyPage(url)) throw failure
                val fallback = WebsiteSession(context).read(url)
                withContext(Dispatchers.Default) {
                    ForumParser.parse(fallback.second, fallback.first)
                }
            }
        check(session == authCookie()) { "账号已变化，请刷新后继续" }
        return page.copy(forms = page.forms.map { it.copy(session = session) })
    }

    suspend fun source(
        url: String,
        fields: List<Pair<String, String>>? = null,
    ): Pair<String, String> =
        try {
            request(url, fields)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            // A write is never retried through a browser, even when its response was lost.
            if (fields != null || context == null || !readOnlyPage(url)) throw failure
            WebsiteSession(context).read(url)
        }

    internal suspend fun sourceWithCookie(url:String,cookie:String) = request(url,null,cookie)

    private suspend fun request(
        url: String,
        fields: List<Pair<String, String>>?,
        cookieOverride: String? = null,
    ): Pair<String, String> =
        withContext(Dispatchers.IO) {
            var target = url
            var body = fields?.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
            var wafToken: String? = null
            var challenge = 0
            repeat(6) {
                require(sameOrigin(target)) { "拒绝向站外发送论坛请求" }
                val connection = URL(target).openConnection() as HttpURLConnection
                val cancellation =
                    launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                        try {
                            awaitCancellation()
                        } finally {
                            connection.disconnect()
                        }
                    }
                val session = authCookie()
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 15000
                    connection.readTimeout = 20000
                    connection.setRequestProperty("User-Agent", USER_AGENT)
                    connection.setRequestProperty("Referer", "$ORIGIN/")
                    // Always read the live jar: the WAF token is appended on top of it, so the
                    // Discuz session cookies the server just issued are never dropped.
                    val stored = cookieOverride ?: CookieManager.getInstance().getCookie(target)
                    val header = mergeCookie(stored.orEmpty(), "acw_sc__v2", wafToken)
                    if (header.isNotBlank()) connection.setRequestProperty("Cookie", header)
                    body?.let {
                        connection.requestMethod = "POST"
                        connection.doOutput = true
                        connection.setRequestProperty(
                            "Content-Type",
                            "application/x-www-form-urlencoded; charset=UTF-8",
                        )
                        connection.outputStream.use { output ->
                            output.write(it.toByteArray(Charsets.UTF_8))
                        }
                    }
                    val status = connection.responseCode
                    val cookies =
                        connection.headerFields
                            .filterKeys { it?.equals("Set-Cookie", true) == true }
                            .values
                            .flatten()
                    if(cookieOverride==null)withContext(Dispatchers.Main) {
                        check(authCookie() == session) { "账号已变化，请重试" }
                        cookies.forEach { cookie ->
                            suspendCancellableCoroutine<Unit> { continuation ->
                                CookieManager.getInstance().setCookie(target, cookie) {
                                    if (continuation.isActive) continuation.resume(Unit)
                                }
                            }
                        }
                    }
                    if (status in listOf(301, 302, 303, 307, 308)) {
                        val next = safeUrl(connection.getHeaderField("Location").orEmpty(), target)
                        require(next != null && sameOrigin(next)) { "网站跳转到外部地址，请使用官网入口继续" }
                        if (body != null && status in listOf(307, 308))
                            error("提交遇到重定向，请先核对官网结果，避免重复提交")
                        target = next
                        body = null
                    } else {
                        check(status in 200..299) { "网站请求失败（HTTP $status），请稍后重试" }
                        val bytes =
                            connection.inputStream.use { it.readNBytesCompat(4 * 1024 * 1024) }
                        val source = bytes.toString(Charsets.UTF_8)
                        // The CDN answers unsolved visitors with a JavaScript challenge page.
                        val token = if (challenge < 2) solveWafChallenge(source) else null
                        if (token != null) {
                            challenge++
                            // The retry must not race the asynchronous CookieManager write, so the
                            // token also rides along with the header of the next request.
                            wafToken = token
                            if (cookieOverride == null) withContext(Dispatchers.Main) {
                                CookieManager.getInstance()
                                    .setCookie("$ORIGIN/", "acw_sc__v2=$token; Path=/; Max-Age=3600")
                            }
                        } else {
                            return@withContext target to source
                        }
                    }
                } finally {
                    cancellation.cancel()
                    connection.disconnect()
                }
            }
            error("网站重定向次数过多")
        }

    private fun mergeCookie(raw: String, name: String, value: String?): String {
        val pairs = raw.split(';').map { it.trim() }.filter { '=' in it }
        val kept = if (value == null) pairs else pairs.filter { it.substringBefore('=') != name }
        return (if (value == null) kept else kept + "$name=$value").joinToString("; ")
    }
}

fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        check(output.size() + count <= limit) { "响应超出大小限制" }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
