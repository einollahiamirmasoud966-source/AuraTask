package com.auratask.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedDraft(
    val name: String,
    val storedName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

fun libraryDir(context: Context): File =
    File(context.filesDir, "library").apply { if (!exists()) mkdirs() }

fun storedFileOnDisk(context: Context, storedFile: StoredFile): File? {
    val clean = sanitizeStoredName(storedFile.storedName)
    if (clean.isEmpty()) return null
    val f = File(libraryDir(context), clean)
    return if (f.exists() && f.isFile) f else null
}

fun cleanupOrphanedLibrary(context: Context, files: List<StoredFile>) {
    val keep = files.mapNotNull { sanitizeStoredName(it.storedName).takeIf { n -> n.isNotEmpty() } }.toSet()
    runCatching {
        libraryDir(context).listFiles()?.forEach { f ->
            if (f.isFile && f.name !in keep) f.delete()
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val n = c.getString(idx)
                    if (!n.isNullOrBlank()) return n.trim()
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "file"
}

fun copyIntoLibrary(context: Context, uri: Uri): ImportedDraft? = runCatching {
    val displayName = queryDisplayName(context, uri)
    val ext = fileExtension(displayName)
    val mime = effectiveMime(displayName, context.contentResolver.getType(uri).orEmpty())
    val storedName = if (ext.isNotEmpty()) "${UUID.randomUUID()}.$ext" else UUID.randomUUID().toString()
    val dest = File(libraryDir(context), storedName)
    var total = 0L
    context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(dest).use { output ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                total += n
            }
        }
    } ?: return null
    if (total <= 0L) {
        dest.delete()
        return null
    }
    ImportedDraft(name = displayName, storedName = storedName, mimeType = mime, sizeBytes = total)
}.getOrNull()

fun openStoredFileExternal(context: Context, storedFile: StoredFile, s: S, onMessage: (String) -> Unit) {
    val disk = storedFileOnDisk(context, storedFile)
    if (disk == null) {
        onMessage(s.fileMissing)
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", disk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, effectiveMime(storedFile.name, storedFile.mimeType))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, s.openExternal))
    }.onFailure {
        onMessage(s.noAppToOpen)
    }
}

fun shareStoredFile(context: Context, storedFile: StoredFile, s: S, onMessage: (String) -> Unit) {
    val disk = storedFileOnDisk(context, storedFile)
    if (disk == null) {
        onMessage(s.fileMissing)
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", disk)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = effectiveMime(storedFile.name, storedFile.mimeType)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, storedFile.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, s.share))
    }.onFailure {
        onMessage(s.noAppToOpen)
    }
}

fun kindColor(kind: FileKind): Color = when (kind) {
    FileKind.PDF -> Color(0xFFD64545)
    FileKind.WORD -> Color(0xFF2E7FC2)
    FileKind.PRESENTATION -> Color(0xFFD97706)
    FileKind.SPREADSHEET -> Color(0xFF2FA36B)
    FileKind.TEXT -> Color(0xFF5B8C5A)
    FileKind.IMAGE -> Color(0xFFC2517D)
    FileKind.AUDIO -> Color(0xFF7C5CBF)
    FileKind.VIDEO -> Color(0xFF14919B)
    FileKind.ARCHIVE -> Color(0xFF8A6D3B)
    FileKind.OTHER -> Color(0xFF8A9A90)
}

fun kindIcon(kind: FileKind): ImageVector = when (kind) {
    FileKind.PDF -> Icons.Filled.PictureAsPdf
    FileKind.WORD -> Icons.Filled.Description
    FileKind.PRESENTATION -> Icons.Filled.Slideshow
    FileKind.SPREADSHEET -> Icons.Filled.TableChart
    FileKind.TEXT -> Icons.AutoMirrored.Filled.Article
    FileKind.IMAGE -> Icons.Filled.Image
    FileKind.AUDIO -> Icons.Filled.AudioFile
    FileKind.VIDEO -> Icons.Filled.VideoFile
    FileKind.ARCHIVE -> Icons.Filled.FolderZip
    FileKind.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
fun FilesView(
    data: AppData,
    s: S,
    isPersian: Boolean,
    mutate: ((AppData) -> AppData) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCatId by remember { mutableLongStateOf(-1L) } // -1 = all, 0 = uncategorized
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(FileSort.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    var editingCategory by remember { mutableStateOf<FileCategory?>(null) }
    var showNewCategory by remember { mutableStateOf(false) }
    var deletingCategory by remember { mutableStateOf<FileCategory?>(null) }
    var renamingFile by remember { mutableStateOf<StoredFile?>(null) }
    var movingFile by remember { mutableStateOf<StoredFile?>(null) }
    var deletingFile by remember { mutableStateOf<StoredFile?>(null) }
    var viewingFile by remember { mutableStateOf<Pair<StoredFile, File>?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { cleanupOrphanedLibrary(context, data.files) }
    }

    val openFileSmart: (StoredFile) -> Unit = { f ->
        val disk = storedFileOnDisk(context, f)
        if (disk == null) {
            onMessage(s.fileMissing)
        } else if (hasBuiltInReader(f)) {
            viewingFile = f to disk
        } else {
            openStoredFileExternal(context, f, s, onMessage)
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val drafts = withContext(Dispatchers.IO) {
                uris.mapNotNull { copyIntoLibrary(context, it) }
            }
            val failed = uris.size - drafts.size
            if (drafts.isNotEmpty()) {
                val targetCat = if (selectedCatId > 0L) selectedCatId else 0L
                val now = System.currentTimeMillis()
                mutate { cur ->
                    var nextId = cur.nextId
                    val names = cur.files.map { it.name }.toMutableList()
                    val added = drafts.map { d ->
                        val uniqueName = uniqueDisplayName(d.name, names)
                        names.add(uniqueName)
                        val id = nextId++
                        StoredFile(
                            id = id,
                            name = uniqueName,
                            storedName = d.storedName,
                            mimeType = d.mimeType,
                            sizeBytes = d.sizeBytes,
                            addedAt = now,
                            categoryId = targetCat,
                        )
                    }
                    cur.copy(nextId = nextId, files = added + cur.files)
                }
                onMessage("${num(drafts.size, isPersian)} ${s.filesImported}")
            }
            if (failed > 0) onMessage(s.filesImportFailed)
            importing = false
        }
    }

    val visibleFiles = remember(data.files, selectedCatId, query, sort) {
        filterSortFiles(data.files, selectedCatId, query, sort)
    }

    val selectedCat = data.fileCategories.firstOrNull { it.id == selectedCatId }
    if (selectedCatId > 0L && selectedCat == null) {
        selectedCatId = -1L
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Action buttons row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { picker.launch(arrayOf("*/*")) },
                enabled = !importing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (importing) s.importing else s.addFiles, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { showNewCategory = true },
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.newCategory, maxLines = 1)
            }
        }

        // Category chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = selectedCatId == -1L,
                onClick = { selectedCatId = -1L },
                label = { Text("${s.allFiles} (${num(data.files.size, isPersian)})") },
            )
            val uncatCount = data.files.count { it.categoryId == 0L }
            FilterChip(
                selected = selectedCatId == 0L,
                onClick = { selectedCatId = 0L },
                label = { Text("${s.uncategorized} (${num(uncatCount, isPersian)})") },
            )
            data.fileCategories.forEach { cat ->
                val cnt = data.files.count { it.categoryId == cat.id }
                val c = Color(cat.colorArgb)
                FilterChip(
                    selected = selectedCatId == cat.id,
                    onClick = { selectedCatId = cat.id },
                    leadingIcon = {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(c))
                    },
                    label = { Text("${cat.name} (${num(cnt, isPersian)})") },
                )
            }
        }

        // Active category edit/delete bar
        if (selectedCat != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(selectedCat.colorArgb)))
                    Text(selectedCat.name, style = MaterialTheme.typography.titleSmall)
                }
                Row {
                    IconButton(onClick = { editingCategory = selectedCat }) {
                        Icon(Icons.Filled.Edit, contentDescription = s.editCategory, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { deletingCategory = selectedCat }) {
                        Icon(Icons.Filled.Delete, contentDescription = s.delete, tint = RedP, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Search + sort row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(s.searchFiles) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = auraFieldColors(),
                modifier = Modifier.weight(1f),
            )
            Box {
                FilledTonalIconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(s.sortDate) },
                        leadingIcon = { if (sort == FileSort.DATE) Icon(Icons.Filled.Check, null) },
                        onClick = { sort = FileSort.DATE; showSortMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(s.sortName) },
                        leadingIcon = { if (sort == FileSort.NAME) Icon(Icons.Filled.Check, null) },
                        onClick = { sort = FileSort.NAME; showSortMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(s.sortSize) },
                        leadingIcon = { if (sort == FileSort.SIZE) Icon(Icons.Filled.Check, null) },
                        onClick = { sort = FileSort.SIZE; showSortMenu = false },
                    )
                }
            }
        }

        if (visibleFiles.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.FolderOpen,
                text = if (data.files.isEmpty()) s.emptyFiles else s.emptyCategory,
                actionLabel = if (data.files.isEmpty()) s.addFiles else null,
                onAction = if (data.files.isEmpty()) ({ picker.launch(arrayOf("*/*")) }) else null,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleFiles, key = { it.id }) { file ->
                    val cat = data.fileCategories.firstOrNull { it.id == file.categoryId }
                    val missing = storedFileOnDisk(context, file) == null
                    val readerProgress = remember(file.id, viewingFile) {
                        if (hasBuiltInReader(file)) DocProgressStore.getSummary(context, file.id) else null
                    }
                    StoredFileRow(
                        file = file,
                        category = if (selectedCatId == -1L) cat else null,
                        missing = missing,
                        readerProgress = readerProgress,
                        s = s,
                        isPersian = isPersian,
                        onOpen = { openFileSmart(file) },
                        onOpenExternal = { openStoredFileExternal(context, file, s, onMessage) },
                        onShare = { shareStoredFile(context, file, s, onMessage) },
                        onRename = { renamingFile = file },
                        onMove = { movingFile = file },
                        onDelete = { deletingFile = file },
                    )
                }
            }
        }
    }

    // Built-in PDF / Word / PowerPoint / Text Reader
    viewingFile?.let { (sf, disk) ->
        DocumentViewerDialog(
            storedFile = sf,
            diskFile = disk,
            s = s,
            isPersian = isPersian,
            onDismiss = { viewingFile = null },
            onOpenExternal = { openStoredFileExternal(context, sf, s, onMessage) },
            onShare = { shareStoredFile(context, sf, s, onMessage) },
        )
    }

    if (showNewCategory) {
        CategoryEditorDialog(
            initial = null,
            s = s,
            onDismiss = { showNewCategory = false },
            onSave = { name, color ->
                mutate { cur ->
                    val existing = cur.fileCategories.map { it.name }
                    val unique = uniqueDisplayName(name, existing)
                    val (id, next) = cur.nextIdPair()
                    next.copy(fileCategories = next.fileCategories + FileCategory(id, unique, color))
                }
                showNewCategory = false
            },
        )
    }

    editingCategory?.let { cat ->
        CategoryEditorDialog(
            initial = cat,
            s = s,
            onDismiss = { editingCategory = null },
            onSave = { name, color ->
                mutate { cur ->
                    val others = cur.fileCategories.filter { it.id != cat.id }.map { it.name }
                    val unique = uniqueDisplayName(name, others)
                    cur.copy(fileCategories = cur.fileCategories.map {
                        if (it.id == cat.id) it.copy(name = unique, colorArgb = color) else it
                    })
                }
                editingCategory = null
            },
        )
    }

    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text(s.deleteCategoryTitle) },
            text = { Text(s.deleteCategoryWarn) },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                    Button(onClick = {
                        mutate { cur -> deleteFileCategory(cur, cat.id, deleteFilesToo = false).first }
                        selectedCatId = -1L
                        deletingCategory = null
                    }) { Text(s.deleteCategoryKeep) }
                    TextButton(
                        onClick = {
                            var removed: List<StoredFile> = emptyList()
                            mutate { cur ->
                                val (next, rm) = deleteFileCategory(cur, cat.id, deleteFilesToo = true)
                                removed = rm
                                next
                            }
                            scope.launch(Dispatchers.IO) {
                                removed.forEach {
                                    storedFileOnDisk(context, it)?.delete()
                                    DocProgressStore.clear(context, it.id)
                                }
                            }
                            selectedCatId = -1L
                            deletingCategory = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = RedP),
                    ) { Text(s.deleteCategoryWithFiles) }
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) { Text(s.cancel) }
            },
        )
    }

    renamingFile?.let { file ->
        var newName by remember(file.id) { mutableStateOf(file.name) }
        AlertDialog(
            onDismissRequest = { renamingFile = null },
            title = { Text(s.rename) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(s.fileName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotEmpty()) {
                        mutate { cur ->
                            val others = cur.files.filter { it.id != file.id }.map { it.name }
                            val unique = uniqueDisplayName(trimmed, others)
                            cur.copy(files = cur.files.map {
                                if (it.id == file.id) it.copy(name = unique) else it
                            })
                        }
                    }
                    renamingFile = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { renamingFile = null }) { Text(s.cancel) }
            },
        )
    }

    movingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { movingFile = null },
            title = { Text(s.moveToCategory) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoveCategoryRow(
                        name = s.uncategorized,
                        color = Color(0xFF8A9A90),
                        selected = file.categoryId == 0L,
                        onClick = {
                            mutate { cur ->
                                cur.copy(files = cur.files.map { if (it.id == file.id) it.copy(categoryId = 0L) else it })
                            }
                            movingFile = null
                        },
                    )
                    data.fileCategories.forEach { cat ->
                        MoveCategoryRow(
                            name = cat.name,
                            color = Color(cat.colorArgb),
                            selected = file.categoryId == cat.id,
                            onClick = {
                                mutate { cur ->
                                    cur.copy(files = cur.files.map { if (it.id == file.id) it.copy(categoryId = cat.id) else it })
                                }
                                movingFile = null
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { movingFile = null }) { Text(s.close) } },
        )
    }

    deletingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { deletingFile = null },
            title = { Text(s.deleteFileTitle) },
            text = { Text(s.deleteFileWarn) },
            confirmButton = {
                Button(
                    onClick = {
                        mutate { cur ->
                            cur.copy(
                                files = cur.files.filterNot { it.id == file.id },
                                tasks = cur.tasks.map { t ->
                                    if (file.id in t.linkedFileIds) t.copy(linkedFileIds = t.linkedFileIds - file.id) else t
                                },
                            )
                        }
                        scope.launch(Dispatchers.IO) {
                            storedFileOnDisk(context, file)?.delete()
                            DocProgressStore.clear(context, file.id)
                        }
                        onMessage(s.fileDeleted)
                        deletingFile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedP),
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFile = null }) { Text(s.cancel) }
            },
        )
    }
}

@Composable
private fun MoveCategoryRow(
    name: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StoredFileRow(
    file: StoredFile,
    category: FileCategory?,
    missing: Boolean,
    readerProgress: Pair<Int, Int>?,
    s: S,
    isPersian: Boolean,
    onOpen: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = fileKind(file.name, file.mimeType)
    val kColor = kindColor(kind)
    val builtIn = hasBuiltInReader(file) && !missing
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(kColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(kindIcon(kind), contentDescription = null, tint = kColor, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        formatFileSize(file.sizeBytes, isPersian),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (builtIn) {
                        MetaChip(
                            text = if (readerProgress != null) "${num(readerProgress.first, isPersian)}/${num(readerProgress.second, isPersian)}" else s.builtInReader,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (category != null) {
                        MetaChip(text = category.name, color = Color(category.colorArgb))
                    }
                    if (missing) {
                        Text(s.fileMissing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (builtIn) "${s.open} (${s.builtInReader})" else s.open) },
                        leadingIcon = { Icon(Icons.Filled.Visibility, null) },
                        onClick = { menuOpen = false; onOpen() },
                    )
                    if (builtIn) {
                        DropdownMenuItem(
                            text = { Text(s.openExternal) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                            onClick = { menuOpen = false; onOpenExternal() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(s.share) },
                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                        onClick = { menuOpen = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text(s.rename) },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = { menuOpen = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text(s.moveToCategory) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) },
                        onClick = { menuOpen = false; onMove() },
                    )
                    DropdownMenuItem(
                        text = { Text(s.delete, color = RedP) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = RedP) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryEditorDialog(
    initial: FileCategory?,
    s: S,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var color by remember(initial?.id) { mutableLongStateOf(initial?.colorArgb ?: AuraAccentPalette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) s.newCategory else s.editCategory) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.categoryName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(s.color, style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AuraAccentPalette.forEach { argb ->
                        val selected = argb == color
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier,
                                )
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
            Button(
                onClick = { if (name.trim().isNotEmpty()) onSave(name.trim(), color) },
                enabled = name.trim().isNotEmpty(),
            ) { Text(s.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}
