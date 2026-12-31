package com.auratask.app

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Battery2Bar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun TaskEditorDialog(
    initial: TaskItem?,
    defaultProjectId: Long,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit,
    onDelete: ((TaskItem) -> Unit)?,
) {
    val context = LocalContext.current
    val key = initial?.id ?: -1L
    var title by remember(key) { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember(key) { mutableStateOf(initial?.description.orEmpty()) }
    var dueMillis by remember(key) { mutableLongStateOf(initial?.dueMillis ?: 0L) }
    var priority by remember(key) { mutableIntStateOf(initial?.priority ?: 4) }
    var energy by remember(key) { mutableIntStateOf(initial?.energy ?: 2) }
    var recurrence by remember(key) { mutableIntStateOf(initial?.recurrence ?: 0) }
    var tags by remember(key) { mutableStateOf(initial?.tags.orEmpty()) }
    var durationText by remember(key) { mutableStateOf(if ((initial?.durationMin ?: 0) > 0) initial!!.durationMin.toString() else "") }
    var projectId by remember(key) { mutableLongStateOf(initial?.projectId ?: defaultProjectId) }
    var subtasks by remember(key) { mutableStateOf(initial?.subtasks ?: emptyList()) }
    var linkedFileIds by remember(key) { mutableStateOf(initial?.linkedFileIds ?: emptyList()) }
    var newSubtask by remember(key) { mutableStateOf("") }
    var tempSubId by remember(key) { mutableLongStateOf(data.nextId + 5000L) }
    var showAttachPicker by remember { mutableStateOf(false) }

    val openDatePicker = {
        val cal = Calendar.getInstance().apply {
            if (dueMillis > 0L) timeInMillis = dueMillis
        }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val updated = Calendar.getInstance().apply {
                    timeInMillis = if (dueMillis > 0L) dueMillis else Store.at(System.currentTimeMillis(), 18, 0, 0)
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                dueMillis = updated.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    val openTimePicker = {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (dueMillis > 0L) dueMillis else Store.at(System.currentTimeMillis(), 18, 0, 0)
        }
        TimePickerDialog(
            context,
            { _, h, min ->
                val updated = Calendar.getInstance().apply {
                    timeInMillis = if (dueMillis > 0L) dueMillis else Store.at(System.currentTimeMillis(), h, min, 0)
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                dueMillis = updated.timeInMillis
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            true,
        ).show()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(if (initial == null) s.newTask else s.editTask, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = s.close) }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(s.title) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(s.description) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Due Date & Time
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = openDatePicker, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CalendarMonth, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (dueMillis > 0L) formatDue(dueMillis, isPersian).substringBefore(" • ") else s.dueDate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(onClick = openTimePicker, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Filled.Schedule, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (dueMillis > 0L) formatTime(dueMillis, isPersian) else s.dueTime)
                        }
                        if (dueMillis > 0L) {
                            IconButton(onClick = { dueMillis = 0L }) {
                                Icon(Icons.Filled.Close, contentDescription = s.clear, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Priority
                    Text(s.priority, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in 1..4) {
                            val c = priorityColor(p)
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(c)) },
                                label = { Text("P${num(p, isPersian)}") },
                            )
                        }
                    }

                    // Energy
                    Text(s.energy, style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = energy == 1,
                            onClick = { energy = 1 },
                            leadingIcon = { Icon(Icons.Outlined.Battery2Bar, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(s.energyLow) },
                        )
                        FilterChip(
                            selected = energy == 2,
                            onClick = { energy = 2 },
                            leadingIcon = { Icon(Icons.Filled.Bolt, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(s.energyMed) },
                        )
                        FilterChip(
                            selected = energy == 3,
                            onClick = { energy = 3 },
                            leadingIcon = { Icon(Icons.Filled.Whatshot, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(s.energyHigh) },
                        )
                    }

                    // Recurrence
                    Text(s.recurrence, style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to s.recNone, 1 to s.recDaily, 2 to s.recWeekly, 3 to s.recMonthly).forEach { (r, label) ->
                            FilterChip(
                                selected = recurrence == r,
                                onClick = { recurrence = r },
                                leadingIcon = if (r > 0) ({ Icon(Icons.Filled.Repeat, null, modifier = Modifier.size(14.dp)) }) else null,
                                label = { Text(label) },
                            )
                        }
                    }

                    // Project
                    if (data.projects.isNotEmpty()) {
                        Text(s.project, style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = projectId == 0L, onClick = { projectId = 0L }, label = { Text(s.inboxShort) })
                            data.projects.forEach { proj ->
                                FilterChip(
                                    selected = projectId == proj.id,
                                    onClick = { projectId = proj.id },
                                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(proj.colorArgb))) },
                                    label = { Text(proj.name) },
                                )
                            }
                        }
                    }

                    // Tags + Duration
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tags,
                            onValueChange = { tags = it },
                            label = { Text(s.tags) },
                            placeholder = { Text(s.tagsHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { durationText = it.filter { ch -> ch.isDigit() || ch in '۰'..'۹' } },
                            label = { Text(s.minutes) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(0.8f),
                        )
                    }

                    // Subtasks
                    Text(s.subtasks, style = MaterialTheme.typography.labelMedium)
                    subtasks.forEach { sub ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = sub.done,
                                onCheckedChange = { checked ->
                                    subtasks = subtasks.map { if (it.id == sub.id) it.copy(done = checked) else it }
                                },
                            )
                            Text(
                                sub.title,
                                modifier = Modifier.weight(1f),
                                textDecoration = if (sub.done) TextDecoration.LineThrough else null,
                            )
                            IconButton(onClick = { subtasks = subtasks.filterNot { it.id == sub.id } }) {
                                Icon(Icons.Filled.Close, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newSubtask,
                            onValueChange = { newSubtask = it },
                            placeholder = { Text(s.addSubtask) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val t = newSubtask.trim()
                                if (t.isNotEmpty()) {
                                    subtasks = subtasks + SubTask(tempSubId++, t, false)
                                    newSubtask = ""
                                }
                            },
                        ) { Icon(Icons.Filled.Add, null) }
                    }

                    // v1.6: Attached Files from library
                    if (data.files.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(s.attachedFiles, style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { showAttachPicker = true }) {
                                Icon(Icons.Filled.AttachFile, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.attachFile)
                            }
                        }
                        if (linkedFileIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                linkedFileIds.forEach { fid ->
                                    val sf = data.files.firstOrNull { it.id == fid } ?: return@forEach
                                    InputChip(
                                        selected = true,
                                        onClick = { linkedFileIds = linkedFileIds - fid },
                                        leadingIcon = { Icon(kindIcon(fileKind(sf.name, sf.mimeType)), null, modifier = Modifier.size(16.dp)) },
                                        trailingIcon = { Icon(Icons.Filled.Close, null, modifier = Modifier.size(14.dp)) },
                                        label = { Text(sf.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (initial != null && onDelete != null) {
                        TextButton(
                            onClick = { onDelete(initial) },
                            colors = ButtonDefaults.textButtonColors(contentColor = RedP),
                        ) {
                            Icon(Icons.Filled.Delete, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.delete)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text(s.cancel) }
                        Button(
                            enabled = title.trim().isNotEmpty(),
                            onClick = {
                                val finalDue = if (recurrence > 0 && dueMillis <= 0L) {
                                    Store.at(System.currentTimeMillis(), 18, 0, 1)
                                } else {
                                    dueMillis
                                }
                                val dur = normalizeDigits(durationText).toIntOrNull()?.coerceAtLeast(0) ?: 0
                                val saved = (initial ?: TaskItem(id = 0L, title = "")).copy(
                                    title = title.trim(),
                                    description = description.trim(),
                                    dueMillis = finalDue,
                                    priority = priority,
                                    energy = energy,
                                    recurrence = recurrence,
                                    tags = tags.trim(),
                                    durationMin = dur,
                                    projectId = projectId,
                                    subtasks = subtasks,
                                    linkedFileIds = linkedFileIds,
                                )
                                onSave(saved)
                            },
                            shape = RoundedCornerShape(14.dp),
                        ) { Text(s.save) }
                    }
                }
            }
        }
    }

    if (showAttachPicker) {
        AlertDialog(
            onDismissRequest = { showAttachPicker = false },
            title = { Text(s.attachFile) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(data.files, key = { it.id }) { sf ->
                        val checked = sf.id in linkedFileIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    linkedFileIds = if (checked) linkedFileIds - sf.id else linkedFileIds + sf.id
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    linkedFileIds = if (checked) linkedFileIds - sf.id else linkedFileIds + sf.id
                                },
                            )
                            Icon(kindIcon(fileKind(sf.name, sf.mimeType)), null, tint = kindColor(fileKind(sf.name, sf.mimeType)), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(sf.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showAttachPicker = false }) { Text(s.done) } },
        )
    }
}

@Composable
fun ProjectEditorDialog(
    initial: ProjectItem?,
    s: S,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var color by remember(initial?.id) { mutableLongStateOf(initial?.colorArgb ?: 0xFF0E7C6BL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) s.newProject else s.editProject) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.projectName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(s.color, style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AuraAccentPalette.forEach { argb ->
                        val selected = argb == color
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { color = argb },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (initial != null && onDelete != null) {
                    TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = RedP)) {
                        Text(s.delete)
                    }
                }
                Button(enabled = name.trim().isNotEmpty(), onClick = { onSave(name.trim(), color) }) {
                    Text(s.save)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}

@Composable
fun FocusDialog(
    task: TaskItem,
    attachedFiles: List<StoredFile> = emptyList(),
    s: S,
    isPersian: Boolean,
    soundEnabled: Boolean,
    onDismiss: () -> Unit,
    onToggleSubtask: (Long) -> Unit,
    onOpenFile: (StoredFile) -> Unit = {},
    onComplete: () -> Unit,
) {
    val context = LocalContext.current
    var modeMin by remember { mutableIntStateOf(25) }
    var remainingSec by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }
    var endWallMillis by remember { mutableLongStateOf(0L) }
    var noiseMode by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.5f) }
    val noisePlayer = remember { NoisePlayer() }

    DisposableEffect(Unit) {
        onDispose { noisePlayer.stop() }
    }

    LaunchedEffect(running, endWallMillis) {
        while (running) {
            val left = ((endWallMillis - System.currentTimeMillis()) / 1000L).toInt()
            if (left <= 0) {
                remainingSec = 0
                running = false
                Feedback.timerDone(context, soundEnabled)
            } else {
                remainingSec = left
                delay(250L)
            }
        }
    }

    val totalSec = (modeMin * 60).coerceAtLeast(1)
    val progress = 1f - (remainingSec.toFloat() / totalSec.toFloat())
    val mm = (remainingSec / 60).toString().padStart(2, '0')
    val ss = (remainingSec % 60).toString().padStart(2, '0')

    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant

    Dialog(onDismissRequest = { noisePlayer.stop(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(auraBackgroundBrush()),
            color = Color.Transparent,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CenterFocusStrong, null, tint = primary)
                        Text(s.pomodoro, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = { noisePlayer.stop(); onDismiss() }) {
                        Icon(Icons.Filled.Close, contentDescription = s.close)
                    }
                }

                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                // Preset chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25 to s.focusMin, 5 to s.shortBreak, 15 to s.longBreak).forEach { (m, label) ->
                        FilterChip(
                            selected = modeMin == m,
                            onClick = {
                                modeMin = m
                                running = false
                                remainingSec = m * 60
                            },
                            label = { Text(label) },
                        )
                    }
                }

                // Circular progress ring
                Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 14.dp.toPx()
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val topLeft = Offset(stroke / 2f, stroke / 2f)
                        drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(primary, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            num("$mm:$ss", isPersian),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (remainingSec == 0) {
                            Text(s.focusDone, style = MaterialTheme.typography.labelMedium, color = primary)
                        }
                    }
                }

                // Controls
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = {
                            running = false
                            remainingSec = modeMin * 60
                        },
                        modifier = Modifier.size(52.dp),
                    ) { Icon(Icons.Filled.RestartAlt, contentDescription = s.reset) }

                    Button(
                        onClick = {
                            if (running) {
                                running = false
                            } else {
                                if (remainingSec <= 0) remainingSec = modeMin * 60
                                endWallMillis = System.currentTimeMillis() + remainingSec * 1000L
                                running = true
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                    ) {
                        Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (running) s.pause else s.start)
                    }

                    FilledTonalIconButton(
                        onClick = { noisePlayer.stop(); onComplete(); onDismiss() },
                        modifier = Modifier.size(52.dp),
                    ) { Icon(Icons.Filled.Check, contentDescription = s.done, tint = Emerald) }
                }

                // Ambient sound card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.ambient, style = MaterialTheme.typography.titleSmall)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple(0, s.off, Icons.AutoMirrored.Filled.VolumeOff),
                                Triple(1, s.rain, Icons.Filled.WaterDrop),
                                Triple(2, s.brownNoise, Icons.Filled.GraphicEq),
                                Triple(3, s.wind, Icons.Filled.Air),
                            ).forEach { (m, label, icon) ->
                                FilterChip(
                                    selected = noiseMode == m,
                                    onClick = {
                                        noiseMode = m
                                        noisePlayer.volume = volume
                                        noisePlayer.start(m)
                                    },
                                    leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(label) },
                                )
                            }
                        }
                        if (noiseMode != 0) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, null, modifier = Modifier.size(18.dp))
                                Slider(
                                    value = volume,
                                    onValueChange = { volume = it; noisePlayer.volume = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Attached study files (PDF / Word / PowerPoint) right inside Focus screen
                if (attachedFiles.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.attachedFiles, style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                attachedFiles.forEach { sf ->
                                    val k = fileKind(sf.name, sf.mimeType)
                                    AssistChip(
                                        onClick = { onOpenFile(sf) },
                                        leadingIcon = { Icon(kindIcon(k), null, tint = kindColor(k), modifier = Modifier.size(16.dp)) },
                                        label = { Text(sf.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Subtasks inside focus screen
                if (task.subtasks.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(s.subtasks, style = MaterialTheme.typography.titleSmall)
                            task.subtasks.forEach { sub ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onToggleSubtask(sub.id) }) {
                                    Checkbox(checked = sub.done, onCheckedChange = { onToggleSubtask(sub.id) })
                                    Text(sub.title, textDecoration = if (sub.done) TextDecoration.LineThrough else null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BrainDumpDialog(
    items: List<String>,
    s: S,
    onDismiss: () -> Unit,
    onAddLines: (List<String>) -> Unit,
    onConvert: (Int) -> Unit,
    onDelete: (Int) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 620.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lightbulb, null, tint = MaterialTheme.colorScheme.secondary)
                        Text(s.brainDump, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = s.close) }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(s.brainDumpHint) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val lines = draft.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (lines.isNotEmpty()) {
                            onAddLines(lines)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text(s.add) }

                LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items.size) { idx ->
                        val text = items[idx]
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onConvert(idx) }) {
                                    Icon(Icons.Filled.AddCircle, contentDescription = s.convertToTask, tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onDelete(idx) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = s.delete, tint = RedP)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WindDownDialog(
    remaining: List<TaskItem>,
    s: S,
    onDismiss: () -> Unit,
    onComplete: (TaskItem) -> Unit,
    onMoveTomorrow: (TaskItem) -> Unit,
    onMoveAllTomorrow: () -> Unit,
    onDelete: (TaskItem) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 600.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Nightlight, null, tint = MaterialTheme.colorScheme.secondary)
                        Text(s.windDown, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = s.close) }
                }

                if (remaining.isEmpty()) {
                    EmptyState(icon = Icons.Filled.Spa, text = s.windDownEmpty)
                } else {
                    Button(onClick = onMoveAllTomorrow, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.moveAllTomorrow)
                    }
                    LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(remaining, key = { it.id }) { t ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = { onComplete(t) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(s.done)
                                        }
                                        OutlinedButton(onClick = { onMoveTomorrow(t) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                            Text(s.moveTomorrow)
                                        }
                                        TextButton(onClick = { onDelete(t) }, colors = ButtonDefaults.textButtonColors(contentColor = RedP)) {
                                            Text(s.drop)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    data: AppData,
    s: S,
    onDismiss: () -> Unit,
    onUpdatePrefs: (language: String, dark: Boolean, sound: Boolean) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: (String) -> Unit,
) {
    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var exactOk by remember { mutableStateOf(Reminders.canExact(context)) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                exactOk = Reminders.canExact(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.let(onImportJson)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 640.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Settings, null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.settings, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = s.close) }
                }

                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Language
                    Text(s.language, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = data.language == "fa", onClick = { onUpdatePrefs("fa", data.darkTheme, data.soundEnabled) }, label = { Text("فارسی") })
                        FilterChip(selected = data.language == "en", onClick = { onUpdatePrefs("en", data.darkTheme, data.soundEnabled) }, label = { Text("English") })
                    }

                    // Theme
                    Text(s.theme, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = data.darkTheme,
                            onClick = { onUpdatePrefs(data.language, true, data.soundEnabled) },
                            leadingIcon = { Icon(Icons.Filled.DarkMode, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(s.dark) },
                        )
                        FilterChip(
                            selected = !data.darkTheme,
                            onClick = { onUpdatePrefs(data.language, false, data.soundEnabled) },
                            leadingIcon = { Icon(Icons.Filled.LightMode, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(s.light) },
                        )
                    }

                    // Sound
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.sound, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = data.soundEnabled, onCheckedChange = { onUpdatePrefs(data.language, data.darkTheme, it) })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Notifications
                    Text(s.notifications, style = MaterialTheme.typography.titleSmall)
                    Text(if (notifGranted) s.notifGranted else s.notifDenied, style = MaterialTheme.typography.bodySmall, color = if (notifGranted) Emerald else MaterialTheme.colorScheme.error)
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text(s.enableNotifications)
                        }
                    }

                    Text(s.exactAlarm, style = MaterialTheme.typography.titleSmall)
                    Text(if (exactOk) s.exactAlarmOk else s.exactAlarmOff, style = MaterialTheme.typography.bodySmall, color = if (exactOk) Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!exactOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OutlinedButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }
                        }) { Text(s.openSettings) }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Backup
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    ) {
                        Text(s.importWarn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onExportJson, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Filled.FileDownload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.exportJson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Filled.FileUpload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.importJson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Text(
                        "AuraTask v1.8 — PDF / Word / PowerPoint Reader",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
