package com.olerast.suflyor

import com.olerast.suflyor.doc.ImportError
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.inbox.InboxProtocol
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.inbox.InboxProtocol.Action
import com.olerast.suflyor.inbox.InboxProtocol.Known
import com.olerast.suflyor.net.Http
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class InboxProtocolTest {
    @Test fun onlyUntouchedSnapshotCanBeReplacedOrRemoved() {
        val para = Paragraph("hello")
        val doc = ScriptDocument("title", "TXT", listOf(para))
        val known = Known("abc", 1, InboxProtocol.fingerprint(doc))
        assertEquals(Action.Replace("abc"), InboxProtocol.decide(known, 2, doc))
        assertTrue(InboxProtocol.canRemove(known, 1, doc))
        assertFalse(InboxProtocol.canRemove(known, 2, doc))
        for (edited in listOf(doc.copy(title = "local"), doc.copy(speechLang = "ru"),
            doc.copy(paragraphs = listOf(para.copy(text = "changed"))),
            doc.copy(paragraphs = listOf(para.copy(kind = Paragraph.Kind.HEADING))),
            doc.copy(paragraphs = listOf(para.copy(emphasis = listOf(0..2)))))) {
            assertEquals(Action.Add, InboxProtocol.decide(known, 2, edited))
            assertFalse(InboxProtocol.canRemove(known, 1, edited))
        }
        val legacy = known.copy(textHash = InboxProtocol.hash("hello"))
        assertFalse(InboxProtocol.canRemove(legacy, 1, doc))
        // a script taken by 0.25 is still updated in place while its text is untouched, and never removed
        assertEquals(Action.Replace("abc"), InboxProtocol.decide(legacy, 2, doc))
        assertEquals(Action.Add, InboxProtocol.decide(legacy, 2, doc.copy(paragraphs = listOf(para.copy(text = "changed")))))
    }

    @Test fun deleteNeedsRevision() {
        val item = """{"id":"AAAAAAAAAAAA","origin":"BBBBBBBBBBBB","kind":"delete","revision":2}"""
        val json = """{"items":[$item]}"""
        assertEquals("delete", InboxProtocol.inbox(json).single().kind)
        assertTrue(InboxProtocol.inbox(json.replace(":2", ":0")).isEmpty())
    }
    @Test
    fun deviceWithLink() {
        val info = InboxProtocol.device(
            """{"token":"t","linked":false,"telegram":null,"model":"Pixel",
               "link":{"code":"abc","short":"4F7K2Q","url":"https://t.me/suflyorbot?start=abc","expires_in":600}}""",
        )
        assertFalse(info.linked)
        assertEquals("4F7K2Q", info.link!!.short)
        assertEquals(600, info.link!!.expiresInSec)
    }

    @Test
    fun linkToAnotherSiteIsDropped() {
        val info = InboxProtocol.device("""{"linked":false,"link":{"short":"4F7K2Q","url":"https://evil.example/x"}}""")
        assertNull(info.link)
        assertNull(InboxProtocol.device("""{"linked":false,"link":{"short":"<b>","url":"https://t.me/x"}}""").link)
    }

    @Test
    fun linkedDevice() {
        val info = InboxProtocol.device("""{"linked":true,"telegram":"@olerast","model":"Pixel"}""")
        assertTrue(info.linked)
        assertEquals("@olerast", info.telegram)
    }

    @Test
    fun token() {
        assertEquals("a".repeat(43), InboxProtocol.token("""{"token":"${"a".repeat(43)}"}"""))
        assertNull(InboxProtocol.token("""{"token":"short"}"""))
    }

    @Test
    fun inboxItems() {
        val items = InboxProtocol.inbox(
            """{"items":[
                {"id":"AAAAAAAAAAAAAAAA","origin":"AAAAAAAAAAAAAAAA","revision":1,"kind":"text","title":"Видео","filename":null,"size":10},
                {"id":"BBBBBBBBBBBBBBBB","origin":"CCCCCCCCCCCCCCCC","revision":2,"kind":"file","title":"Док","filename":"../../a.docx","size":99},
                {"id":"../etc/passwd","origin":"x","kind":"text","title":"bad"},
                {"id":"DDDDDDDDDDDDDDDD","origin":"DDDDDDDDDDDDDDDD","kind":"photo","title":"bad"}
            ]}""",
        )
        assertEquals(2, items.size)
        assertTrue(items[0].isText)
        assertNull(items[0].filename)
        assertEquals("a.docx", items[1].filename)
        assertEquals(2, items[1].revision)
    }

    @Test
    fun knownRoundTrip() {
        val k = Known("ab12cd34", 3, "f00d")
        assertEquals(k, Known.decode(k.encode()))
        assertNull(Known.decode("broken"))
        assertNull(Known.decode(null))
    }

    @Test
    fun revisions() {
        val doc = ScriptDocument("t", "TXT", listOf(Paragraph("one")))
        val known = Known("id1", 1, InboxProtocol.fingerprint(doc))
        assertEquals(Action.Add, InboxProtocol.decide(null, 1, null))
        assertEquals(Action.Skip, InboxProtocol.decide(known, 1, doc))
        assertEquals(Action.Replace("id1"), InboxProtocol.decide(known, 2, doc))
        // edited on the phone since: the new version comes next to it
        assertEquals(Action.Add, InboxProtocol.decide(known, 2, doc.copy(paragraphs = listOf(Paragraph("two")))))
        // deleted on the phone
        assertEquals(Action.Add, InboxProtocol.decide(known, 2, null))
    }

    @Test
    fun hashIsStable() {
        assertEquals(InboxProtocol.hash("текст"), InboxProtocol.hash("текст"))
        assertFalse(InboxProtocol.hash("a") == InboxProtocol.hash("b"))
    }

    @Test
    fun onlyTheBotServerIsAddedToTheAllowedHosts() {
        assertTrue(Http.allowed(URL("https://suflyor.olerast.com/v1/inbox")))
        assertFalse(Http.allowed(URL("http://suflyor.olerast.com/v1/inbox")))
        assertFalse(Http.allowed(URL("https://olerast.com/v1/inbox")))
        assertFalse(Http.allowed(URL("https://suflyor.olerast.com.evil.example/v1")))
    }

    @Test
    fun failureReasonsAreTheServersWords() {
        fun of(e: ImportError) = InboxProtocol.failure(ImportException(e))
        assertEquals("too_long", of(ImportError.TextTooLong(415, 300)))
        assertEquals("no_text", of(ImportError.PdfNoTextLayer))
        assertEquals("pdf_unsupported", of(ImportError.PdfUnsupported))
        assertEquals("password", of(ImportError.PdfPassword))
        assertEquals("unsupported", of(ImportError.LegacyDoc))
        assertEquals("other", InboxProtocol.failure(IllegalStateException()))
    }
}
