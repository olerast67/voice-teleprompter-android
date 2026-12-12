package com.olerast.suflyor.speech

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.olerast.suflyor.diag.DiagLog

/**
 * A microphone to listen with, remembered by kind and name: Android gives a device a new id each time it is plugged
 * in. Auto ([key] empty) leaves the choice to Android.
 */
data class MicChoice(val kind: Kind, val name: String) {
    enum class Kind { AUTO, PHONE, WIRED, USB, BLUETOOTH }

    val key: String get() = if (kind == Kind.AUTO) "" else "${kind.name}:$name"

    companion object {
        val AUTO = MicChoice(Kind.AUTO, "")

        fun parse(key: String?): MicChoice {
            if (key.isNullOrEmpty()) return AUTO
            val kind = Kind.entries.firstOrNull { it.name == key.substringBefore(':') } ?: return AUTO
            return if (kind == Kind.AUTO) AUTO else MicChoice(kind, key.substringAfter(':', ""))
        }

        /** The phone has several built-in microphones under one entry: Android picks among them by itself. */
        fun of(type: Int, productName: String?): MicChoice? {
            val kind = when (type) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> return MicChoice(Kind.PHONE, "")
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> return MicChoice(Kind.WIRED, "")
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> Kind.USB
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> Kind.BLUETOOTH
                else -> return null
            }
            return MicChoice(kind, productName.orEmpty().trim())
        }

        /** What to offer: the connected ones once each, and the chosen one even while it is unplugged. */
        fun offered(connected: List<MicChoice>, chosen: MicChoice): List<MicChoice> =
            (listOf(AUTO) + connected.sortedBy { it.kind } + chosen).distinct()
    }
}

object MicDevices {
    fun connected(context: Context): List<MicChoice> = inputs(context.getSystemService(AudioManager::class.java))
        .mapNotNull { choiceOf(it) }.distinct()

    internal fun inputs(audio: AudioManager): List<AudioDeviceInfo> = audio.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()

    internal fun choiceOf(d: AudioDeviceInfo) = MicChoice.of(d.type, d.productName?.toString())
}

/**
 * Keeps the microphone of one session on the chosen device. While it is unplugged Android's own choice is used, and
 * the device is taken again when it comes back. A Bluetooth headset sends its microphone only over a call link, so
 * that link is asked for while the session runs. Main thread, except [device].
 */
class MicRouter(context: Context, private val choice: () -> MicChoice, private val onChange: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var linked = false
    private var lastLogged: String? = null

    @Volatile
    private var chosen: AudioDeviceInfo? = null

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = update()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = update()
    }

    /** The connected device to record from; null lets Android choose. */
    fun device(): AudioDeviceInfo? = chosen

    fun start() {
        update(notify = false)
        audio.registerAudioDeviceCallback(callback, main)
    }

    fun stop() {
        audio.unregisterAudioDeviceCallback(callback)
        chosen = null
        link(null)
    }

    /** After a change of the setting or of what is plugged in. */
    fun update(notify: Boolean = true) {
        val want = choice()
        val found = if (want == MicChoice.AUTO) null else MicDevices.inputs(audio).firstOrNull { MicDevices.choiceOf(it) == want }
        val changed = found?.id != chosen?.id
        chosen = found
        val line = "Microphone: " + when {
            want == MicChoice.AUTO -> "auto"
            found == null -> "${want.kind} is not connected, Android chooses"
            else -> "${want.kind}"
        }
        if (line != lastLogged) DiagLog.i(line)
        lastLogged = line
        link(found?.takeIf { want.kind == MicChoice.Kind.BLUETOOTH })
        if (notify && changed) onChange()
    }

    /** Opens or closes the Bluetooth call link. */
    @Suppress("DEPRECATION")
    private fun link(mic: AudioDeviceInfo?) {
        if (mic == null && !linked) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val target = mic?.let { m ->
                    audio.availableCommunicationDevices.let { all ->
                        all.firstOrNull { it.type == m.type && it.address == m.address } ?: all.firstOrNull { it.type == m.type }
                    }
                }
                if (target != null) linked = audio.setCommunicationDevice(target) else {
                    audio.clearCommunicationDevice()
                    linked = false
                }
            } else if (mic != null) {
                audio.startBluetoothSco()
                linked = true
            } else {
                audio.stopBluetoothSco()
                linked = false
            }
        }.onFailure { DiagLog.e("Bluetooth microphone link failed", it) }
    }
}
