package com.olerast.suflyor.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.MirrorMode
import com.olerast.suflyor.overlay.PrompterView
import com.olerast.suflyor.script.ScriptModel
import com.olerast.suflyor.session.SessionEngine

@Composable
fun Ic(@DrawableRes res: Int, description: String?, modifier: Modifier = Modifier, tint: Color = Palette.Text, size: Dp = 24.dp) {
    Icon(painterResource(res), description, modifier.size(size), tint = tint)
}

@Composable
fun ConfirmDeletionDialog(title: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(action, color = Palette.Danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel), color = Palette.Text) }
        },
    )
}

/** Top bar: optional back arrow, title, trailing actions. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Ic(R.drawable.ic_back, stringResource(R.string.common_cd_back)) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Accent,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = Palette.Surface,
    content: @Composable () -> Unit,
) {
    val shape = CardShape
    Surface(
        color = color,
        shape = shape,
        modifier = modifier.clip(shape).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) { content() }
}

val CardShape = RoundedCornerShape(18.dp)

/** Big bottom action: filled amber for the one main action, dark for the rest. */
@Composable
fun ActionButton(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val bg = if (primary) Palette.Accent else Palette.Surface
    val fg = if (primary) Palette.OnAccent else Palette.Text
    Row(
        modifier.fillMaxWidth().height(58.dp).clip(shape).background(bg).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(icon, null, tint = fg)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    PillContent(text, selected, Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick))
}

@Composable
fun ActionPill(text: String, highlighted: Boolean = false, onClick: () -> Unit) {
    PillContent(text, highlighted, Modifier.clickable(role = Role.Button, onClick = onClick))
}

@Composable
private fun PillContent(text: String, highlighted: Boolean, interaction: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.clip(shape)
            // SurfaceHigh, not Surface: pills also sit on bottom sheets, whose background is Surface.
            .background(if (highlighted) Palette.AccentSoft else Palette.SurfaceHigh)
            .then(interaction)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) Palette.Accent else Palette.TextSecondary,
        )
    }
}

@Composable
fun StatusDot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Setting with a value and −/+ buttons. */
@Composable
fun StepperRow(title: String, value: String, subtitle: String? = null, onMinus: () -> Unit, onPlus: () -> Unit) {
    // Each button's touch area is 5 dp larger than its circle on every side, so the paddings next to them are 5 dp smaller.
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 15.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
        }
        // The buttons name their setting: with seven steppers on one screen a bare "Decrease" says nothing.
        RoundIcon(R.drawable.ic_minus, stringResource(R.string.stepper_cd_decrease, title), onMinus)
        // Grows for longer values ("up to 14", "4 words") instead of wrapping inside the box.
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 46.dp),
            textAlign = TextAlign.Center,
        )
        RoundIcon(R.drawable.ic_plus, stringResource(R.string.stepper_cd_increase, title), onPlus)
    }
}

@Composable
fun RoundIcon(
    @DrawableRes res: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    bg: Color = Palette.SurfaceHigh,
    tint: Color = Palette.Text,
) {
    Box(
        // The circle keeps its size; the area that reacts to a touch is at least 48 dp.
        modifier.minimumInteractiveComponentSize().size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ic(res, description, tint = tint, size = size * 0.55f) }
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Palette.OnAccent,
                checkedTrackColor = Palette.Accent,
                uncheckedThumbColor = Palette.TextSecondary,
                uncheckedTrackColor = Palette.SurfaceHigh,
                uncheckedBorderColor = Palette.Outline,
            ),
        )
    }
}

/** Latest [SessionEngine.State] as Compose state. */
@Composable
fun rememberEngineState(): SessionEngine.State {
    val engine = App.instance.engine
    var state by remember { mutableStateOf(engine.state) }
    DisposableEffect(engine) {
        val listener: (SessionEngine.State) -> Unit = { state = it }
        engine.addListener(listener)
        onDispose { engine.removeListener(listener) }
    }
    return state
}

/** The teleprompter text view (shared with the floating window) inside Compose. */
@Composable
fun Prompter(
    model: ScriptModel,
    nextToken: Int,
    fontSp: Int,
    linesAbove: Float,
    modifier: Modifier = Modifier,
    mirrorX: Boolean = false,
    mirrorY: Boolean = false,
    sidePadStartDp: Int = 20,
    sidePadEndDp: Int = 16,
    onWordTap: (Int) -> Unit,
) {
    val highlight = App.instance.settings.wordHighlight
    AndroidView(
        factory = { ctx ->
            PrompterView(ctx).apply {
                val d = ctx.resources.displayMetrics.density
                setPadding((sidePadStartDp * d).toInt(), (10 * d).toInt(), (sidePadEndDp * d).toInt(), (10 * d).toInt())
            }
        },
        update = { v ->
            v.onWordTap = onWordTap
            v.setTextSizeSp(fontSp.toFloat())
            val d = v.resources.displayMetrics.density
            v.setPadding((sidePadStartDp * d).toInt(), (10 * d).toInt(), (sidePadEndDp * d).toInt(), (10 * d).toInt())
            if (v.tag !== model) {
                v.tag = model
                v.setScript(model)
            }
            v.linesAbove = linesAbove
            v.wordHighlight = highlight
            v.lineSpacing = App.instance.settings.lineSpacingPct / 100f
            v.mirrorX = mirrorX
            v.mirrorY = mirrorY
            v.setProgress(nextToken)
        },
        modifier = modifier,
    )
}

/** Thin level meter; red when the microphone gives only silence. */
@Composable
fun LevelMeter(db: Float, muted: Boolean, modifier: Modifier = Modifier) {
    val fraction = if (muted) 1f else ((db + 60f) / 60f).coerceIn(0f, 1f)
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
        Box(
            Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(2.dp))
                .background(if (muted) Palette.Danger else Palette.Success),
        )
    }
}

fun formatDuration(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** Wraps to a second line on narrow screens: every choice stays visible. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MirrorPicker(mode: MirrorMode, onChange: (MirrorMode) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MirrorMode.entries.forEach { m -> Pill(stringResource(m.label), m == mode) { onChange(m) } }
    }
}

/** Timed and sound scrolling speed with − and +, shown wherever the speed matters. */
@Composable
fun SpeedStepper(wpm: Int, onChange: (Int) -> Unit) {
    StepperRow(
        stringResource(R.string.settings_wpm_title),
        "$wpm",
        stringResource(R.string.speed_unit),
        onMinus = { onChange((wpm - WPM_STEP).coerceAtLeast(MIN_WPM)) },
        onPlus = { onChange((wpm + WPM_STEP).coerceAtMost(MAX_WPM)) },
    )
}

@Composable
fun wordsLabel(n: Int): String = pluralStringResource(R.plurals.words_count, n, n)
