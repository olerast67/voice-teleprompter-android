package com.olerast.suflyor

import android.media.AudioDeviceInfo
import com.olerast.suflyor.speech.MicChoice
import com.olerast.suflyor.speech.MicChoice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MicChoiceTest {
    private val usb = MicChoice(Kind.USB, "Wireless: mic 2")
    private val phone = MicChoice(Kind.PHONE, "")

    @Test
    fun keySurvivesSavingWithAnyName() {
        for (c in listOf(MicChoice.AUTO, phone, usb)) assertEquals(c, MicChoice.parse(c.key))
        assertEquals(MicChoice.AUTO, MicChoice.parse(null))
        assertEquals(MicChoice.AUTO, MicChoice.parse("SOMETHING:new"))
    }

    @Test
    fun namesOnlyDevicesAPersonCanPlugIn() {
        assertEquals(phone, MicChoice.of(AudioDeviceInfo.TYPE_BUILTIN_MIC, "SM-S721B"))
        assertEquals(usb, MicChoice.of(AudioDeviceInfo.TYPE_USB_DEVICE, " Wireless: mic 2 "))
        assertNull(MicChoice.of(AudioDeviceInfo.TYPE_TELEPHONY, "SM-S721B"))
    }

    @Test
    fun anUnpluggedChoiceStaysInTheList() {
        assertEquals(listOf(MicChoice.AUTO, phone, usb), MicChoice.offered(listOf(phone), usb))
        assertEquals(listOf(MicChoice.AUTO, phone, usb), MicChoice.offered(listOf(usb, phone), usb))
        assertEquals(listOf(MicChoice.AUTO, phone), MicChoice.offered(listOf(phone), MicChoice.AUTO))
    }
}
