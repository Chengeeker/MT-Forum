package bbs.binmt.cc

import org.junit.Assert.assertEquals
import org.junit.Test

class LoginPageStateTest {
    @Test
    fun verificationPageWaitsInsteadOfReportingAFormChange() {
        val challenge =
            """<html><script>var arg1='ABC';document.cookie='acw_sc__v2='+arg1;</script></html>"""
        assertEquals("challenge", WebsiteSession.loginPageState(challenge))
        val form =
            """<form id="loginform_LUMYi" action="member.php?mod=logging&amp;action=login">
            <input name="username"><input name="password" type="password">
            <button name="loginsubmit">登录</button></form>"""
        assertEquals("form", WebsiteSession.loginPageState(form))
        val mobileForm =
            """<form id="loginform" method="post"
            action="member.php?mod=logging&amp;action=login&amp;loginsubmit=yes&amp;loginhash=LcTTM">
            <input type="hidden" name="fastloginfield" value="username">
            <input name="username"><input name="password" type="password">
            <button name="submit" type="submit">登录</button></form>"""
        assertEquals("form", WebsiteSession.loginPageState(mobileForm))
        assertEquals(
            "message",
            WebsiteSession.loginPageState("""<div id="messagetext">密码错误</div>"""),
        )
        assertEquals("challenge", WebsiteSession.loginPageState("<p>登录页暂时不可用</p>"))
    }

    @Test
    fun cdnChallengeIsSolvedWithThePublishedTableAndKey() {
        // Captured verbatim from https://bbs.binmt.cc for a visitor the CDN has not cleared yet.
        val table = listOf("mJKZmgTStNvVyq","C3rYAw5N","y2fSBa","o2v4CgLYzxm9","y29VA2LL","mteZmZy3mNLbu2PszW","C2vHCMnO","D2HPBguGkhrYDwuPihT9","mJq1ndi0rKHuthnj","AM9PBG","nNH1rKHOuq","Bg9JyxrPB24","Dg9tDhjPBMC","Aw5PDa","mJi2odi1nwnMre1IyG","n0HxChPJva","CMvSB2fK","DgvZDa","y2HHAw4","xcTCkYaQkd86w2eTEKeTwL8KxvSWltLHlxPblvPFjf0Qkq","y29UC3rYDwn0B3i","y291BNrLCG","o21HEc1Hz2u9mZyWmdTWyxrOps87","zgvIDq","ywn0Aw9U","Dg9htvrtDhjPBMC","yxbWBhK","mJbiru1MChi","kcGOlISPkYKRksSK","z2DLCG","nKHJq01Aqq","nJe5nZu5ogH1twPUDa","C3rHDgvpyMPLy3q","mZu5mdu5mNbcB2Pxyq","mZaWmde3nJaWmdG1nJaWnJa2mtuWmtuZmZaWmZy5mdaYnZGWmdm3nq","BgvUz3rO","mtqWnti2shvUBNDv","zNvUy3rPB24GkLWOicPCkq","BM93","C2XPy2u","Aw5WDxq","ntm5BwrLuMXi")
        val page = "<html><script>var arg1='6E46F6011D25B65AD1F1E9D9B55B271EF8BB43D0';var N=[" +
            table.joinToString(",") { "'" + it + "'" } + "];</script></html>"
        assertEquals("6b29ed03d174659bbd77d0425ee68e06f8cb872e", solveWafChallenge(page))
        assertEquals(null, solveWafChallenge("<html><body id=\"wp\">首页</body></html>"))
    }
}
