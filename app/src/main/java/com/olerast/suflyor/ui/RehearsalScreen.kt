package com.olerast.suflyor.ui

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.MirrorMode
import com.olerast.suflyor.overlay.OverlayController
import com.olerast.suflyor.session.SessionEngine

/**
 * Full-screen prompter that follows the voice inside the app: practice before recording, or the screen under
 * teleprompter glass (mirror), on a stand next to the camera or on a lectern. Remote keys work here too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RehearsalScreen(onBack: () -> Unit) {
    val app = App.instance
    val s = app.settings
    val state = rememberEngineState()
    @Suppress("UNUSED_VARIABLE")
    val layoutVersion = app.scripts.layoutVersion
    val view = LocalView.current
    var font by remember { mutableIntStateOf(s.fullScreenFontSp) }
    val mirror by s.mirrorMode.collectAsState()
    var wpm by remember { mutableIntStateOf(s.autoScrollWpm) }
    var padStart by remember { mutableIntStateOf(s.fullScreenPadStartDp) }
    var padEnd by remember { mutableIntStateOf(s.fullScreenPadEndDp) }
    var showView by remember { mutableStateOf(false) }
    var showSections by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        if (app.engine.state.mode != SessionEngine.Mode.IN_APP) app.engine.start(SessionEngine.Mode.IN_APP)
        onDispose {
            view.keepScreenOn = false
            if (app.engine.state.mode == SessionEngine.Mode.IN_APP) app.engine.stop()
        }
    }

    // Landscape has little height: all controls share one row under the text. Either way they can be hidden.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var hidden by remember { mutableStateOf(s.fullScreenControlsHidden) }
    val setHidden = { v: Boolean ->
        hidden = v
        s.fullScreenControlsHidden = v
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        if (!hidden && !landscape) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPart(state, onBack, Modifier.weight(1f))
                ViewPart(state, mirror, onView = { showView = true }, onSections = { showSections = true }, onHide = { setHidden(true) })
            }
        }
        // A failed microphone or recognizer would otherwise look like plain silence; shown with hidden controls too.
        state.error?.let { error ->
            Text(
                error.message(LocalContext.current),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Danger,
                // TalkBack users would not notice it otherwise: focus stays where it was.
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Prompter(
                model = app.scripts.model,
                nextToken = state.nextToken,
                fontSp = font,
                linesAbove = 1.5f,
                modifier = Modifier.fillMaxSize(),
                mirrorX = mirror.x,
                mirrorY = mirror.y,
                sidePadStartDp = padStart,
                sidePadEndDp = padEnd,
                onWordTap = { app.engine.jumpToToken(it) },
            )
            if (state.countdown > 0) {
                // A new node for each number: Compose sent no event when only the text changed, so TalkBack said just the "3".
                key(state.countdown) {
                    Text(
                        state.countdown.toString(),
                        color = Palette.Accent,
                        fontSize = 96.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            if (hidden) {
                RoundIcon(
                    R.drawable.ic_fullscreen_exit,
                    stringResource(R.string.rehearsal_show_controls),
                    { setHidden(false) },
                    size = 40.dp,
                    bg = Palette.SurfaceHigh.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
            }
        }
        if (!hidden) {
            if (landscape) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPart(state, onBack, Modifier.weight(1f))
                    Transport(state, compact = true, Modifier.padding(horizontal = 12.dp))
                    ViewPart(state, mirror, onView = { showView = true }, onSections = { showSections = true }, onHide = { setHidden(true) })
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    val inset = transportInset(maxWidth)
                    Transport(
                        state, compact = false,
                        Modifier.padding(horizontal = inset).horizontalScroll(rememberScrollState())
                            .widthIn(min = maxWidth - inset * 2),
                    )
                }
            }
        }
    }

    if (showSections) SectionsSheet(state.nextToken) { showSections = false }

    if (showView) {
        ModalBottomSheet(
            onDismissRequest = { showView = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
                Text(
                    stringResource(R.string.rehearsal_view),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_font_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("$font", style = MaterialTheme.typography.titleMedium)
                }
                Slider(
                    value = font.toFloat(),
                    onValueChange = {
                        font = ((it / 2).toInt() * 2).coerceIn(FULLSCREEN_MIN_FONT_SP, FULLSCREEN_MAX_FONT_SP)
                        s.fullScreenFontSp = font
                    },
                    valueRange = FULLSCREEN_MIN_FONT_SP.toFloat()..FULLSCREEN_MAX_FONT_SP.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_margin_start_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.settings_margin_value, padStart), style = MaterialTheme.typography.titleMedium)
                }
                Slider(
                    value = padStart.toFloat(),
                    onValueChange = {
                        padStart = ((it / 2).toInt() * 2).coerceIn(0, OverlayController.MAX_MARGIN_DP)
                        s.fullScreenPadStartDp = padStart
                    },
                    valueRange = 0f..OverlayController.MAX_MARGIN_DP.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_margin_end_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.settings_margin_value, padEnd), style = MaterialTheme.typography.titleMedium)
                }
                Slider(
                    value = padEnd.toFloat(),
                    onValueChange = {
                        padEnd = ((it / 2).toInt() * 2).coerceIn(0, OverlayController.MAX_MARGIN_DP)
                        s.fullScreenPadEndDp = padEnd
                    },
                    valueRange = 0f..OverlayController.MAX_MARGIN_DP.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Text(
                    stringResource(R.string.settings_mirror_title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                )
                Text(
                    stringResource(R.string.settings_mirror_pick_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    MirrorPicker(mirror, s::setMirrorMode)
                }
                SpeedStepper(wpm) {
                    wpm = it
                    s.autoScrollWpm = it
                }
            }
        }
    }
}

@StringRes
fun scrollLabel(scroll: SessionEngine.Scroll): Int = when (scroll) {
    SessionEngine.Scroll.VOICE -> R.string.scroll_mode_voice
    SessionEngine.Scroll.AUTO -> R.string.scroll_mode_auto
    SessionEngine.Scroll.SOUND -> R.string.scroll_mode_sound
}

@Composable
fun statusOf(s: SessionEngine.State): Pair<Color, String> = when {
    s.starting || s.loadingModel -> Palette.TextMuted to stringResource(R.string.rehearsal_status_starting)
    !s.listening -> Palette.TextMuted to stringResource(R.string.rehearsal_status_idle)
    s.error != null -> Palette.Danger to stringResource(R.string.rehearsal_status_error)
    s.paused -> Palette.Accent to stringResource(R.string.rehearsal_status_paused)
    s.scroll == SessionEngine.Scroll.AUTO ->
        Palette.Accent to stringResource(R.string.rehearsal_status_auto, App.instance.settings.autoScrollWpm)
    // Sound mode depends on hearing too: a silenced microphone must show before "while you talk".
    s.silencedBySystem == true -> Palette.Danger to stringResource(R.string.rehearsal_status_mic_busy)
    s.autoFallback -> Palette.Danger to stringResource(R.string.rehearsal_status_fallback)
    s.scroll == SessionEngine.Scroll.SOUND ->
        Palette.Accent to stringResource(R.string.rehearsal_status_sound, App.instance.settings.autoScrollWpm)
    else -> Palette.Success to stringResource(R.string.rehearsal_status_listening)
}

/** Back, the listening status and the level meter. */
@Composable
private fun StatusPart(state: SessionEngine.State, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Ic(R.drawable.ic_back, stringResource(R.string.common_cd_back)) }
        val (color, label) = statusOf(state)
        StatusDot(color)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = Palette.TextSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        LevelMeter(state.levelDb, state.silencedBySystem == true || state.digitalSilence, Modifier.width(48.dp))
    }
}

/** One labelled button for everything about how the text looks (size, margins, mirror, speed) and hiding the controls. */
@Composable
private fun ViewPart(state: SessionEngine.State, mirror: MirrorMode, onView: () -> Unit, onSections: () -> Unit, onHide: () -> Unit) {
    Spacer(Modifier.width(10.dp))
    val sections = App.instance.scripts.model.sections
    if (sections.isNotEmpty()) {
        val title = stringResource(R.string.sections_title)
        Text(
            "${App.instance.scripts.model.sectionAt(state.nextToken) + 1}/${sections.size}",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Palette.SurfaceHigh)
                .clickable(role = Role.Button, onClick = onSections).semantics { contentDescription = title }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Spacer(Modifier.width(8.dp))
    }
    Text(
        stringResource(R.string.rehearsal_view),
        style = MaterialTheme.typography.labelLarge,
        color = if (mirror != MirrorMode.OFF) Palette.Accent else Palette.Text,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Palette.SurfaceHigh)
            .clickable(role = Role.Button, onClick = onView).padding(horizontal = 14.dp, vertical = 8.dp),
    )
    Spacer(Modifier.width(8.dp))
    RoundIcon(R.drawable.ic_fullscreen, stringResource(R.string.rehearsal_hide_controls), onHide, size = 36.dp)
}

// Four 48 dp targets, one 68 dp target and four 8 dp gaps. Scroll if a translation needs more room.
internal fun transportInset(width: androidx.compose.ui.unit.Dp) =
    ((width - 292.dp) / 2).coerceIn(0.dp, 24.dp)

/** Restart, line back, pause, line forward and the scroll mode. Compact: smaller, without the mode's name. */
@Composable
private fun Transport(state: SessionEngine.State, compact: Boolean, modifier: Modifier = Modifier) {
    val app = App.instance
    val small = if (compact) 40.dp else 48.dp
    Row(
        modifier,
        horizontalArrangement = if (compact) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(R.drawable.ic_replay, stringResource(R.string.common_cd_restart), { app.engine.restart() }, size = small)
        if (!compact) Spacer(Modifier.width(8.dp))
        RoundIcon(R.drawable.ic_up, stringResource(R.string.common_cd_line_back), { app.engine.stepLine(-1) }, size = small)
        if (!compact) Spacer(Modifier.width(8.dp))
        RoundIcon(
            if (state.paused) R.drawable.ic_play else R.drawable.ic_pause,
            stringResource(if (state.paused) R.string.common_cd_resume else R.string.common_cd_pause),
            { app.engine.togglePause() },
            size = if (compact) 52.dp else 68.dp,
            bg = Palette.Accent,
            tint = Palette.OnAccent,
        )
        if (!compact) Spacer(Modifier.width(8.dp))
        RoundIcon(R.drawable.ic_down, stringResource(R.string.common_cd_line_forward), { app.engine.stepLine(1) }, size = small)
        if (!compact) Spacer(Modifier.width(8.dp))
        // The mode is named, not only drawn: three icons alone don't say what they do. Compact keeps only the icon.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RoundIcon(
                state.scroll.icon,
                stringResource(R.string.common_cd_scroll_mode),
                { app.engine.setScroll(state.scroll.next()) },
                size = small,
            )
            if (!compact) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(scrollLabel(state.scroll)), style = MaterialTheme.typography.labelSmall, color = Palette.TextSecondary)
            }
        }
    }
}
