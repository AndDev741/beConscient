package org.beconscient.collector.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The local time, refreshed on the minute and whenever the home screen comes back. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(Unit) {
        now = LocalDateTime.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + 50)
            now = LocalDateTime.now()
        }
    }
    return now
}

private const val MINUTE_MS = 60_000L

/**
 * Clock, the block in force, today's focus, the folders and the pinned apps as
 * text. Swipe up for every app. [breakLeft] is the time left in a break and the
 * length of the round after it.
 */
@Composable
fun HomeScreen(
    now: LocalDateTime,
    settings: LauncherSettings,
    apps: List<LaunchableApp>,
    breakLeft: Pair<Long, Long>?,
    today: String?,
    onOpen: (LaunchableApp) -> Unit,
    onMenu: (LaunchableApp) -> Unit,
    onFolder: (String) -> Unit,
    onFolderMenu: (String) -> Unit,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
    onFocus: () -> Unit,
) {
    val context = LocalContext.current
    val timePattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val block = settings.blockAt(now)
    val byPackage = apps.associateBy { it.id }
    val pinned = settings.pinned.mapNotNull { byPackage[it] }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val swipeUp by rememberUpdatedState(onAllApps)
    // Home is the root: back has nowhere to go
    BackHandler { }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -SWIPE_DP.dp.toPx()) swipeUp() },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            }
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Text(now.format(DateTimeFormatter.ofPattern(timePattern)), fontSize = 72.sp, fontWeight = FontWeight.Light)
        Text(
            now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", LocalLocale.current.platformLocale)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp,
        )
        if (block != null) {
            Spacer(Modifier.height(12.dp))
            Text("${block.range()} · ${block.name}", fontSize = 16.sp)
        }
        if (breakLeft != null) {
            Spacer(Modifier.height(12.dp))
            Text("Break · ${mmss(breakLeft.first)} left, then ${breakLeft.second / 60_000} min of focus", fontSize = 16.sp)
        }
        if (today != null) {
            Spacer(Modifier.height(12.dp))
            Text(today, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
        }
        // The folders and pinned apps sit centred between the header and the
        // buttons, and scroll when there are too many to fit. Scrolling stays off
        // while they fit, so a swipe up over them still opens every app.
        val scroll = rememberScrollState()
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fadingEdges(scroll)
                    .verticalScroll(scroll, enabled = scroll.maxValue > 0),
            ) {
                if (pinned.isEmpty() && settings.folders.isEmpty()) {
                    Text(
                        "Swipe up for your apps. Long-press one to pin it here or put it in a folder.",
                        color = dim,
                        fontSize = 16.sp,
                    )
                }
                for (folder in settings.folders) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = { onFolder(folder.id) }, onLongClick = { onFolderMenu(folder.id) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            folder.name,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Light,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        )
                        Text(appCount(folder.apps.count { it in byPackage }), color = dim, fontSize = 14.sp)
                    }
                }
                for (app in pinned) {
                    Text(
                        app.label,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = { onOpen(app) }, onLongClick = { onMenu(app) })
                            .padding(vertical = 10.dp),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onSettings) { Text("settings", color = dim) }
            if (breakLeft == null) TextButton(onClick = onFocus) { Text("focus", color = dim) }
            TextButton(onClick = onAllApps) { Text("all apps", color = dim) }
        }
    }
}

private const val SWIPE_DP = 80

/**
 * Fades the list out toward an edge it can still scroll past, so a row cut in
 * half never sits flush against the clock or the buttons. Apply it before the
 * scroll modifier, where it draws over the visible window.
 */
private fun Modifier.fadingEdges(state: ScrollableState, length: Dp = 48.dp) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val px = minOf(length.toPx(), size.height / 2)
        if (state.canScrollBackward) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = px),
                size = Size(size.width, px),
                blendMode = BlendMode.DstIn,
            )
        }
        if (state.canScrollForward) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - px, endY = size.height),
                topLeft = Offset(0f, size.height - px),
                size = Size(size.width, px),
                blendMode = BlendMode.DstIn,
            )
        }
    }

private fun appCount(n: Int) = if (n == 1) "1 app" else "$n apps"

/** The apps in one folder, as text. Back returns home. */
@Composable
fun FolderScreen(
    folder: Folder,
    apps: List<LaunchableApp>,
    onOpen: (LaunchableApp) -> Unit,
    onMenu: (LaunchableApp) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val byPackage = apps.associateBy { it.id }
    val inside = folder.apps.mapNotNull { byPackage[it] }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Text(folder.name, fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light)
        Text(appCount(inside.size), color = dim, fontSize = 16.sp)
        Spacer(Modifier.height(24.dp))
        val list = rememberLazyListState()
        LazyColumn(Modifier.weight(1f).fadingEdges(list), state = list) {
            items(inside, key = { it.id }) { app ->
                Text(
                    app.label,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onOpen(app) }, onLongClick = { onMenu(app) })
                        .padding(vertical = 10.dp),
                )
            }
            if (inside.isEmpty()) {
                item { Text("Empty. Long-press an app in all apps to add it here.", color = dim, fontSize = 16.sp) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onClose) { Text("back", color = dim) }
            TextButton(onClick = onEdit) { Text("edit", color = dim) }
        }
    }
}

/** Every app as text, with search. Go on the keyboard opens the first match. */
@Composable
fun AllAppsScreen(
    apps: List<LaunchableApp>,
    settings: LauncherSettings,
    onOpen: (LaunchableApp) -> Unit,
    onMenu: (LaunchableApp) -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim()
    val shown = if (needle.isEmpty()) apps else apps.filter { it.label.contains(needle, ignoreCase = true) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 32.dp, vertical = 16.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let(onOpen) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onOpen(app) }, onLongClick = { onMenu(app) })
                        .padding(vertical = 12.dp),
                ) {
                    Text(app.label, fontSize = 22.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
                    if (app.id in settings.controlled) {
                        Text("pause", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/**
 * Long-press menu: pin to home, folders, pause before opening, allow during
 * focus, app info. A shortcut has "remove" in place of the focus and app info
 * entries. [folder] is the folder the app was pressed in, if any.
 */
@Composable
fun AppMenu(
    app: LaunchableApp,
    settings: LauncherSettings,
    allowedInFocus: Boolean,
    folder: Folder?,
    onTogglePinned: () -> Unit,
    onAddToFolder: () -> Unit,
    onRemoveFromFolder: () -> Unit,
    onToggleControlled: () -> Unit,
    onToggleAllowed: () -> Unit,
    onAppInfo: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pinned = app.id in settings.pinned
    val controlled = app.id in settings.controlled
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column {
                MenuItem(if (pinned) "Unpin from home" else "Pin to home", onTogglePinned)
                if (folder != null) MenuItem("Remove from ${folder.name}", onRemoveFromFolder)
                MenuItem("Add to folder", onAddToFolder)
                MenuItem(if (controlled) "Stop pausing before opening" else "Pause before opening", onToggleControlled)
                // A focus period sees the app that made the shortcut, so its own entry holds that switch
                if (app.shortcutId == null) {
                    MenuItem(if (allowedInFocus) "Block during focus" else "Allow during focus", onToggleAllowed)
                }
                if (app.shortcutId == null) MenuItem("App info", onAppInfo) else MenuItem("Remove from the launcher", onRemove)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 18.sp, modifier = Modifier.fillMaxWidth())
    }
}

/** Ticks the folders [app] is in, and makes a new folder with it inside. */
@Composable
fun FolderPicker(
    app: LaunchableApp,
    folders: List<Folder>,
    onToggle: (String) -> Unit,
    onNew: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val create = { if (name.isNotBlank()) onNew(name) else onDismiss() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(folders, key = { it.id }) { f ->
                        val inside = app.id in f.apps
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(f.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = inside, onCheckedChange = { onToggle(f.id) })
                            Text(f.name, fontSize = 18.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(Folder.NAME_MAX) },
                    label = { Text("New folder") },
                    placeholder = { Text("Gym") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { create() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = create) { Text(if (name.isBlank()) "Done" else "Create") } },
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

/** Renames or deletes [folder]. Deleting asks for a second tap and leaves the apps alone. */
@Composable
fun FolderMenu(folder: Folder, onRename: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(folder.id) { mutableStateOf(folder.name) }
    var deleting by remember(folder.id) { mutableStateOf(false) }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(folder.name) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(Folder.NAME_MAX) },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                MenuItem(if (deleting) "Tap again to delete" else "Delete folder") {
                    if (deleting) onDelete() else deleting = true
                }
                Text("The apps stay on the phone and in all apps.", color = dim, fontSize = 14.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = dim) } },
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}
