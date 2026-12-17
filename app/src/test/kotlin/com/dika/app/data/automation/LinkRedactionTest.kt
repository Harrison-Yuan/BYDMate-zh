package com.dika.app.data.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Log lines keep the scheme, host and path of a link; tokens, numbers and coordinates go. The AMap
 * dialects (`bydautomap://`, `androidamap://`, `amapuri://`) are ordinary `scheme://` links, so the
 * generic rules below are what hides a home coordinate in a navigate command.
 */
class LinkRedactionTest {

    private fun log(text: String) = LinkRedaction.forLog(text)

    @Test fun `url label keeps scheme host and path, drops the query and fragment`() {
        assertEquals(
            "url:https://api.example.com/hook?<redacted>",
            log("url:https://api.example.com/hook?token=SECRET123&chat=42#frag"),
        )
        assertEquals("url:https://example.com/page", log("url:https://example.com/page#anchor"))
        assertEquals("url:https://example.com:8443/page", log("url:https://example.com:8443/page"))
    }

    @Test fun `user info in a link is dropped`() {
        assertEquals("https://example.com/path?<redacted>", log("https://alice:secret@example.com/path?token=abc"))
        assertEquals("url:https://example.com/path?<redacted>", log("url:https://alice:secret@example.com/path?token=abc"))
    }

    @Test fun `dial label drops the number whatever its length`() {
        assertEquals("dial:<phone>", log("dial:+375291234567"))
        assertEquals("dial:<phone>", log("dial:+375 (29) 123-45-67"))
        assertEquals("dial:<phone>", log("dial:123456"))
    }

    @Test fun `navigate labels drop the coordinates`() {
        assertEquals("navigate:<coords>", log("navigate:53.9045,27.5615"))
        assertEquals("navigate_show:<coords>", log("navigate_show:-33.86, 151.2"))
        assertEquals("navigate_search:<coords>", log("navigate_search:53.9045,27.5615"))
        assertEquals("navigate_show:<coords> (name len=4)", log("navigate_show:53.9045,27.5615 (Дача)"))
    }

    @Test fun `navigate labels drop coordinates in exponent form`() {
        assertEquals("navigate:<coords>", log("navigate:1.0E-4,27.5615"))
        assertEquals("navigate_show:<coords> (name len=3)", log("navigate_show:53.9,-1.0E-5 (Дом)"))
    }

    @Test fun `a point name is never logged, whatever it carries`() {
        val name = "https://host/p?token=SECRET и тел +375291234567, дом 53.9,27.5"
        val out = log("navigate_show:53.9,27.5 ($name)")
        assertEquals("navigate_show:<coords> (name len=${name.length})", out)
        assertTrue(out, "SECRET" !in out)
        assertTrue(out, "375291234567" !in out)
        assertTrue(out, "53.9" !in out)
    }

    @Test fun `search labels keep their text`() {
        assertEquals("navigate_search:Минск вокзал", log("navigate_search:Минск вокзал"))
    }

    /** The AMap dialects of a navigate deep link, as [ActionDispatcher] logs them. */
    @Test fun `amap deep links keep scheme and host or path only`() {
        assertEquals(
            "amapuri://route/plan/?<redacted>",
            log("amapuri://route/plan/?sourceApplication=DiKa&sname=&dlat=53.9045&dlon=27.5615&dev=0&t=0"),
        )
        assertEquals(
            "androidamap://viewMap?<redacted>",
            log("androidamap://viewMap?sourceApplication=DiKa&poiname=%D0%94%D0%BE%D0%BC&lat=53.9045&lon=27.5615&dev=0"),
        )
        assertEquals(
            "bydautomap://searchBase?<redacted>",
            log("bydautomap://searchBase?keyword=%D0%90%D0%97%D0%A1"),
        )
        assertEquals("bydautomap://launch_go_home", log("bydautomap://launch_go_home"))
    }

    // Privacy over debug detail: an id is indistinguishable from a coordinate by shape alone, so
    // both are masked. Was "a numeric id in a link path survives" before 3.20.
    @Test fun `a numeric id in a link path is masked too`() {
        assertEquals("https://api.example.com/firm/<n>", log("https://api.example.com/firm/70000001033556712"))
    }

    @Test fun `a percent-encoded coordinate in a link path is masked too`() {
        val out = log("https://api.example.com/geo/27.5615%2C53.9045")
        assertEquals("https://api.example.com/geo/<n>", out)
        assertTrue(out, out.substringAfter("example.com").none { it.isDigit() })
    }

    @Test fun `a plain-word path segment is left alone`() {
        assertEquals("amapuri://search/general", log("amapuri://search/general"))
    }

    @Test fun `geo and tel links and intent data are covered too`() {
        assertEquals("geo:<coords>?<redacted>", log("geo:53.9045,27.5615?q=home"))
        assertEquals("geo:<coords>", log("geo:1.0E-4,27.5615"))
        assertEquals("tel:<phone>", log("tel:+375291234567"))
        assertEquals("tel:<phone>", log("tel:123456"))
        assertEquals(
            "Intent { act=VIEW dat=https://api.example.com/x?<redacted> }",
            log("Intent { act=VIEW dat=https://api.example.com/x?token=SECRET }"),
        )
    }

    @Test fun `a link that does not parse is hidden whole`() {
        assertEquals("open <uri> failed", log("open https://example.com/a|b?token=SECRET failed"))
    }

    @Test fun `a phone number in free text is masked`() {
        assertEquals("Позвонить <phone>", log("Позвонить +375 29 123-45-67"))
    }

    @Test fun `text without a link, number or coordinates is unchanged`() {
        assertEquals("navigate_shortcut:home", log("navigate_shortcut:home"))
        assertEquals("app_launch:ru.yandex.music", log("app_launch:ru.yandex.music"))
    }

    @Test fun `the dump still hides a link whole`() {
        assertEquals("fail: <uri>", LinkRedaction.redactAll("fail: https://api.example.com/hook?token=SECRET"))
        assertEquals(
            "fail: <uri>",
            LinkRedaction.redactAll("fail: bydautomap://route?dlat=53.9045&dlon=27.5615"),
        )
    }
}
