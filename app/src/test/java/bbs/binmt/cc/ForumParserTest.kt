package bbs.binmt.cc

import org.junit.Assert.*
import org.junit.Test
import org.jsoup.Jsoup

class ForumParserTest {
    private fun fixture(name: String) = javaClass.getResource("/fixtures/$name.html")!!.readText()

    @Test
    fun challengeIsNotAnEmptyGuidePage() {
        try {
            ForumParser.parse("<html><script>document.cookie='acw_sc__v2=x'</script></html>", HOME_LATEST)
            fail("A verification response must trigger the browser fallback")
        } catch (_: IllegalStateException) {}
    }

    @Test
    fun trustBoundaryRejectsCredentialsPortsAndOtherHosts() {
        assertNull(safeUrl("https://user@bbs.binmt.cc/"))
        assertNull(safeUrl("javascript:alert(1)"))
        assertNull(safeUrl(""))
        assertNull(safeUrl("http://bbs.binmt.cc/"))
        assertFalse(sameOrigin("https://bbs.binmt.cc.evil.example/"))
        assertFalse(sameOrigin("https://bbs.binmt.cc:444/"))
        assertEquals("https://bbs.binmt.cc/thread-123-1-1.html", safeUrl("thread-123-1-1.html"))
    }

    @Test
    fun realArticleDownloadLinksRemainBrowserTargets() {
        val links =
            listOf(
                "https://wwbes.lanzoue.com/ihgl54kfghdg",
                "https://yuju.99kpk.top:81/pan/758/AndLua%2B_10-Pro.apk",
                "https://yuju.99kpk.top:81/doc/visit.php?appid=758&id=fc11ad9fa993",
            )
        links.forEach { assertEquals(it, browserUrl(it)) }
        assertTrue(browserUrl("http://example.test/file")?.startsWith("http://") == true)
        assertNull(browserUrl("file:///sdcard/a.apk"))
        assertNull(browserUrl("javascript:alert(1)"))
    }

    @Test
    fun forumAttachmentsAreDownloadsAndNeverParsedAsPages() {
        assertTrue(isFileLink("$ORIGIN/forum.php?mod=attachment&aid=MTIzfGFiY2Q"))
        assertTrue(isFileLink("$ORIGIN/data/attachment/forum/202601/01/abc.apk"))
        assertFalse(isFileLink("$ORIGIN/thread-123-1-1.html"))
        assertFalse(isFileLink("$ORIGIN/forum.php?mod=viewthread&tid=123"))
        assertFalse(isFileLink("https://wwbes.lanzoue.com/ihgl54kfghdg"))
    }

    @Test
    fun realFixturesParseHomeBoardsThreadAndPagination() {
        val home = ForumParser.parse(fixture("home"), "$ORIGIN/")
        assertEquals(12, home.boards.size)
        assertTrue(home.links.isNotEmpty())
        for (name in listOf("board", "guide", "search", "favorites", "user-topics")) {
            val page = ForumParser.parse(fixture(name), "$ORIGIN/forum.php")
            assertTrue("$name should expose real links", page.links.isNotEmpty())
            assertTrue(page.links.all { sameOrigin(it.url) })
        }
        val thread = ForumParser.parse(fixture("thread"), "$ORIGIN/thread-123-1-1.html")
        assertTrue(thread.posts.isNotEmpty())
        assertTrue(
            thread.posts.all { !it.html.contains("<script") && !it.html.contains("nowrap=") }
        )
    }

    @Test
    fun sanitizedBodyKeepsTextButDropsExecutableMarkupAndFixedWidth() {
        val page =
            ForumParser.parse(
                "<h1>Title</h1><div id='postmessage_1'><nobr style='white-space:nowrap' width='900'>Long body</nobr><a href='javascript:alert(1)' onclick='bad()'>link</a><script>secret()</script></div>",
                "$ORIGIN/",
            )
        assertTrue(page.posts.single().html.contains("Long body"))
        assertFalse(page.posts.single().html.contains("javascript:"))
        assertFalse(page.posts.single().html.contains("onclick"))
        assertFalse(page.posts.single().html.contains("width="))
    }

    @Test
    fun mobileThreadPostsKeepRealArticleLinks() {
        val links =
            listOf(
                "https://wwbes.lanzoue.com/ihgl54kfghdg",
                "https://yuju.99kpk.top:81/pan/758/AndLua%2B_10-Pro.apk",
                "https://yuju.99kpk.top:81/doc/visit.php?appid=758&id=fc11ad9fa993",
            )
        val source =
            """<div id="wp"><div id="ct"><h1>AndLua+_Pro10.0开发工具重装上线</h1>
            <div class="comiis_postlist">
              <div class="comiis_postli" id="pid12339833">
                <div class="comiis_postli_top">
                  <a href="/home.php?mod=space&amp;uid=112076&amp;do=profile"
                     class="postli_top_tximg"><img class="top_tximg"
                     src="https://cdn.binmt.cc/avatar.jpg"></a>
                  <a href="/home.php?mod=space&amp;uid=112076&amp;do=profile"
                     class="top_user">Android逆向</a>
                  <a href="/home.php?mod=spacecp&amp;ac=usergroup&amp;gid=14"
                     class="top_lev">Lv.5 大学生</a>
                  <span class="comiis_postli_time"><span class="kmtime">昨天 22:41</span></span>
                </div>
                <div class="comiis_message">
                  <div class="comiis_messages">
                    <div class="comiis_a">
                      <a href="${links[0]}" target="_blank">蓝秦云下载</a><br>
                      <a href="${links[1]}" target="_blank">真链下载</a><br>
                      <a href="${links[2]}" target="_blank">官网下载</a>
                    </div>
                  </div>
                </div>
              </div>
            </div></div></div>"""
        val post = ForumParser.parse(source, "$ORIGIN/thread-178806-1-1.html").posts.single()
        assertEquals("12339833", post.id)
        assertEquals("Android逆向", post.author)
        assertEquals("Lv.5 大学生", post.role)
        assertEquals(links, Jsoup.parseBodyFragment(post.html).select("a[href]").map { it.attr("href") })
    }

    @Test
    fun formsPreserveTokensAndRequireSameOrigin() {
        val source =
            "<form action='/submit' method='post'><input type='hidden' name='formhash' value='token'><textarea name='message'>draft</textarea><input type='submit' name='send' value='yes'></form>"
        val form = ForumParser.parse(source, "$ORIGIN/").forms.single()
        assertTrue(form.supported)
        assertEquals("token", form.fields.first().value)
        assertFalse(
            ForumParser.parse(source.replace("/submit", "https://evil.example/submit"), "$ORIGIN/")
                .forms
                .single()
                .supported
        )
        assertFalse(
            ForumParser.parse(
                    source.replace("</form>", "<input name='seccodeverify'></form>"),
                    "$ORIGIN/",
                )
                .forms
                .single()
                .supported
        )
    }

    @Test
    fun unknownOrBlockedPagesAreFailuresNotEmptySuccess() {
        for (source in listOf("<html>unexpected</html>", "<title>403 Forbidden</title>")) {
            assertThrows(IllegalStateException::class.java) {
                ForumParser.parse(source, "$ORIGIN/")
            }
        }
    }

    @Test
    fun responseSizeIsBounded() {
        assertThrows(IllegalStateException::class.java) {
            ByteArray(17).inputStream().readNBytesCompat(16)
        }
        assertEquals(16, ByteArray(16).inputStream().readNBytesCompat(16).size)
    }

    @Test
    fun emptyNotificationsAreExplicitAndProfileFieldsAreVisible() {
        assertTrue(
            ForumParser.parse(fixture("messages_system"), "$ORIGIN/home.php")
                .notice
                .contains("当前没有")
        )
        assertTrue(
            ForumParser.parse(fixture("user-profile"), "$ORIGIN/home.php").details.any {
                it.contains("注册时间")
            }
        )
    }
}
