package com.olerast.suflyor.ui

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.speech.MicChoice
import com.olerast.suflyor.speech.MicDevices

/** Connected microphones, updated as they are plugged in and out. */
@Composable
fun rememberMics(): List<MicChoice> {
    val context = LocalContext.current
    var mics by remember { mutableStateOf(MicDevices.connected(context)) }
    DisposableEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { mics = MicDevices.connected(context) }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { mics = MicDevices.connected(context) }
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
    return mics
}

/** Something besides the phone's own microphone is connected, or was chosen: worth a button next to the script. */
fun offersMic(connected: List<MicChoice>, chosen: MicChoice): Boolean =
    chosen != MicChoice.AUTO || connected.any { it.kind != MicChoice.Kind.PHONE }

fun micLabel(context: Context, mic: MicChoice, connected: List<MicChoice>): String {
    val name = mic.name.ifEmpty {
        context.getString(
            when (mic.kind) {
                MicChoice.Kind.AUTO -> R.string.speech_lang_auto
                MicChoice.Kind.PHONE -> R.string.mic_phone
                MicChoice.Kind.WIRED -> R.string.mic_wired
                MicChoice.Kind.USB -> R.string.mic_usb
                MicChoice.Kind.BLUETOOTH -> R.string.mic_bluetooth
            },
        )
    }
    val missing = mic != MicChoice.AUTO && mic !in connected
    return if (missing) context.getString(R.string.mic_not_connected, name) else name
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicPicker(modifier: Modifier = Modifier, onPicked: () -> Unit = {}) {
    val app = App.instance
    val context = LocalContext.current
    val connected = rememberMics()
    val chosen = app.settings.mic
    FlowRow(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MicChoice.offered(connected, chosen).forEach { mic ->
            Pill(micLabel(context, mic, connected), mic == chosen) {
                app.settings.mic = mic
                app.engine.onMicChanged()
                onPicked()
            }
        }
    }
}

@Composable
fun micChip(connected: List<MicChoice>): String =
    stringResource(R.string.mic_chip, micLabel(LocalContext.current, App.instance.settings.mic, connected))
