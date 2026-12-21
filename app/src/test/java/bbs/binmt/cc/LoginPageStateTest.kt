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
}
