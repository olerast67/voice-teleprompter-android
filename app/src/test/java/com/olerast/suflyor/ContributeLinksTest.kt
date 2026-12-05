package com.olerast.suflyor

import com.olerast.suflyor.diag.ContributeLinks
import org.junit.Assert.assertEquals
import org.junit.Test

class ContributeLinksTest {
    @Test
    fun phoneReportFillsTheFormFields() {
        val url = ContributeLinks.phoneReport("samsung", "SM-S721B", "14", "0.11")
        assertEquals(
            "https://github.com/olerast67/voice-teleprompter-android/issues/new?template=phone_report.yml" +
                "&title=Phone%20report%3A%20samsung%20SM-S721B&phone=samsung%20SM-S721B&android=14&version=0.11",
            url,
        )
    }

    @Test
    fun makerIsNotRepeatedWhenTheModelStartsWithIt() {
        val url = ContributeLinks.phoneReport("Google", "Pixel 8", "15", "0.11")
        assertEquals(true, url.contains("&phone=Google%20Pixel%208&"))
        val xiaomi = ContributeLinks.phoneReport("Xiaomi", "Xiaomi 14", "14", "0.11")
        assertEquals(true, xiaomi.contains("&phone=Xiaomi%2014&"))
    }

    @Test
    fun specialCharactersAreEncoded() {
        val url = ContributeLinks.phoneReport("OnePlus", "CPH2581 & co", "14", "0.12-beta")
        assertEquals(true, url.contains("&phone=OnePlus%20CPH2581%20%26%20co&"))
    }
}
