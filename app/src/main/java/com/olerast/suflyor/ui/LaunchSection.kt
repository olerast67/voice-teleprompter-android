package com.olerast.suflyor.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.LaunchEntry
import com.olerast.suflyor.overlay.LaunchTarget
import com.olerast.suflyor.overlay.LaunchTargets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IconSize = 40.dp

/**
 * "Suflyor over an app": one tap on an app starts the floating prompter and opens that app. The last one used comes
 * first and is highlighted; Other adds any app with a launcher icon to the row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LaunchSection(onLaunch: (LaunchTarget) -> Unit, modifier: Modifier = Modifier) {
    val app = App.instance
    val context = LocalContext.current
    var keys by remember { mutableStateOf(app.settings.launchRecent) }
    val row = remember(keys) { LaunchTargets.row(context, keys) }
    var showAll by remember { mutableStateOf(false) }

    fun launch(target: LaunchTarget) {
        showAll = false
        keys = LaunchTargets.used(keys, target.key)
        app.settings.launchRecent = keys
        onLaunch(target)
    }

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_layers, null, tint = Palette.Accent, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.script_action_overlay), style = MaterialTheme.typography.labelLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEachIndexed { i, entry ->
                Tile(entry.label, highlighted = i == 0, Modifier.weight(1f), onClick = { launch(entry.target) }) {
                    EntryIcon(entry, IconSize)
                }
            }
            Tile(stringResource(R.string.script_launch_other), highlighted = false, Modifier.weight(1f), onClick = { showAll = true }) {
                Box(Modifier.size(IconSize).clip(CircleShape).background(Palette.Outline), contentAlignment = Alignment.Center) {
                    Ic(R.drawable.ic_plus, null, tint = Palette.Text, size = 22.dp)
                }
            }
            // Empty slots keep every tile the same width when fewer apps are in the row.
            repeat(LaunchTargets.ROW - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    if (showAll) {
        ModalBottomSheet(
            onDismissRequest = { showAll = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            val apps by produceState<List<LaunchEntry>?>(null) {
                value = withContext(Dispatchers.IO) {
                    listOfNotNull(LaunchTargets.entry(context, LaunchTarget.Camera)) + LaunchTargets.installedApps(context)
                }
            }
            Text(
                stringResource(R.string.script_action_overlay),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Palette.Accent)
                }
            } else {
                LazyColumn(Modifier.padding(bottom = 20.dp)) {
                    items(list, key = { it.target.key }) { entry ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(role = Role.Button) { launch(entry.target) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EntryIcon(entry, 36.dp)
                            Spacer(Modifier.width(16.dp))
                            Text(entry.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, highlighted: Boolean, modifier: Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) Palette.AccentSoft else Palette.SurfaceHigh)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(top = 12.dp, bottom = 10.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon()
        Text(
            label,
            // Five tiles share a phone's width: "Instagram" has to fit without an ellipsis.
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (highlighted) Palette.Accent else Palette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EntryIcon(entry: LaunchEntry, size: Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap = remember(entry.target.key, px) { entry.icon?.toBitmap(px, px)?.asImageBitmap() }
    if (bitmap != null) {
        Image(bitmap, null, Modifier.size(size))
    } else {
        // The camera when a chooser handles video, or the window alone: the app's own drawings.
        val res = if (entry.target == LaunchTarget.WindowOnly) R.drawable.ic_layers else R.drawable.ic_camera
        Box(Modifier.size(size).clip(CircleShape).background(Palette.Outline), contentAlignment = Alignment.Center) {
            Ic(res, null, tint = Palette.Text, size = size * 0.55f)
        }
    }
}
