package com.auratask.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// ==================== Reading Progress Persistence ====================

object DocProgressStore {
    private const val PREFS = "auratask_doc_progress"

    fun getPosition(context: Context, fileId: Long): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("pos_$fileId", 0)

    fun savePosition(context: Context, fileId: Long, pageIndex: Int, totalPages: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("pos_$fileId", pageIndex)
            .putInt("total_$fileId", totalPages)
            .apply()
    }

    fun getSummary(context: Context, fileId: Long): Pair<Int, Int>? {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val total = sp.getInt("total_$fileId", 0)
        if (total <= 0) return null
        val pos = sp.getInt("pos_$fileId", 0).coerceIn(0, total - 1)
        return (pos + 1) to total
    }

    fun clear(context: Context, fileId: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("pos_$fileId")
            .remove("total_$fileId")
            .apply()
    }
}

private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int = 1400): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()

// ==================== Unified Entry Dialog ====================

@Composable
fun DocumentViewerDialog(
    storedFile: StoredFile,
    diskFile: File,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    val kind = fileKind(storedFile.name, storedFile.mimeType)
    val ext = fileExtension(storedFile.name)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        when {
            kind == FileKind.PDF -> PdfViewerScreen(
                storedFile = storedFile,
                diskFile = diskFile,
                s = s,
                isPersian = isPersian,
                onDismiss = onDismiss,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
            )
            kind == FileKind.WORD && (ext == "docx" || storedFile.mimeType.contains("wordprocessingml")) -> WordViewerScreen(
                storedFile = storedFile,
                diskFile = diskFile,
                s = s,
                isPersian = isPersian,
                onDismiss = onDismiss,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
            )
            kind == FileKind.PRESENTATION && (ext == "pptx" || storedFile.mimeType.contains("presentationml")) -> PptxViewerScreen(
                storedFile = storedFile,
                diskFile = diskFile,
                s = s,
                isPersian = isPersian,
                onDismiss = onDismiss,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
            )
            kind == FileKind.TEXT -> TextViewerScreen(
                storedFile = storedFile,
                diskFile = diskFile,
                s = s,
                isPersian = isPersian,
                onDismiss = onDismiss,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
            )
            else -> ViewerFallbackScreen(
                title = storedFile.name,
                message = s.legacyFormatWarn,
                s = s,
                onDismiss = onDismiss,
                onOpenExternal = onOpenExternal,
                onShare = onShare,
            )
        }
    }
}

// ==================== Shared Viewer Chrome ====================

@Composable
private fun ViewerTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    extraActions: @Composable RowScope.() -> Unit = {},
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            extraActions()
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = null)
            }
            IconButton(onClick = onOpenExternal) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            }
        }
    }
}

@Composable
private fun ViewerLoadingState(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ViewerFallbackScreen(
    title: String,
    message: String,
    s: S,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ViewerTopBar(
            title = title,
            subtitle = "",
            onBack = onDismiss,
            onShare = onShare,
            onOpenExternal = onOpenExternal,
        )
        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(34.dp))
                }
                Text(s.readerErrorTitle, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Button(onClick = onOpenExternal, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.openExternal)
                }
            }
        }
    }
}

@Composable
private fun FullscreenImageDialog(bitmap: Bitmap, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (event.changes.size >= 2 || scale > 1.01f) {
                                val next = (scale * zoomChange).coerceIn(1f, 4f)
                                scale = next
                                offset = if (next > 1f) offset + panChange else Offset.Zero
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) { scale = 1f; offset = Offset.Zero }
                            else scale = 2.5f
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White)
            }
        }
    }
}

// ==================== 1. BUILT-IN PDF VIEWER ====================

@Composable
private fun PdfViewerScreen(
    storedFile: StoredFile,
    diskFile: File,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val darkDefault = LocalAuraDark.current

    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    val renderMutex = remember { Mutex() }

    val cache = remember {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(16_384)
        val cacheKb = (maxKb / 6).coerceIn(8_192, 48_000)
        object : LruCache<Int, Bitmap>(cacheKb) {
            override fun sizeOf(key: Int, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    var nightMode by remember { mutableStateOf(darkDefault) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val initialPage = remember { DocProgressStore.getPosition(context, storedFile.id) }
    var restored by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Open PDF safely off main thread
    LaunchedEffect(diskFile.absolutePath) {
        withContext(Dispatchers.IO) {
            try {
                val fd = ParcelFileDescriptor.open(diskFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                if (r.pageCount <= 0) {
                    r.close()
                    fd.close()
                    errorMsg = s.passwordProtectedWarn
                } else {
                    pfd = fd
                    renderer = r
                    pageCount = r.pageCount
                }
            } catch (_: SecurityException) {
                errorMsg = s.passwordProtectedWarn
            } catch (t: Throwable) {
                errorMsg = t.message?.takeIf { it.isNotBlank() } ?: s.passwordProtectedWarn
            } finally {
                loading = false
            }
        }
    }

    // Restore last read page once loaded
    LaunchedEffect(pageCount) {
        if (pageCount > 0 && !restored) {
            if (initialPage in 1 until pageCount) {
                listState.scrollToItem(initialPage)
            }
            restored = true
        }
    }

    // Save reading progress on scroll (only after restoring previous position)
    val currentPageIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) }
    }
    LaunchedEffect(currentPageIndex, pageCount, restored) {
        if (pageCount > 0 && restored) {
            DocProgressStore.savePosition(context, storedFile.id, currentPageIndex, pageCount)
        }
    }

    // Clean up native resources deterministically
    DisposableEffect(Unit) {
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            cache.evictAll()
        }
    }

    // Gentle night-mode inversion matrix for reading white PDFs comfortably
    val nightFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.88f, 0f, 0f, 0f, 224f,
                    0f, -0.88f, 0f, 0f, 228f,
                    0f, 0f, -0.86f, 0f, 222f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }

    if (errorMsg != null) {
        ViewerFallbackScreen(
            title = storedFile.name,
            message = errorMsg!!,
            s = s,
            onDismiss = onDismiss,
            onOpenExternal = onOpenExternal,
            onShare = onShare,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ViewerTopBar(
            title = storedFile.name,
            subtitle = if (pageCount > 0) "${s.pageLabel} ${num(currentPageIndex + 1, isPersian)} / ${num(pageCount, isPersian)}" else s.builtInReader,
            onBack = onDismiss,
            onShare = onShare,
            onOpenExternal = onOpenExternal,
            extraActions = {
                IconButton(onClick = { nightMode = !nightMode }) {
                    Icon(
                        if (nightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = s.nightReading,
                        tint = if (nightMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )

        if (loading) {
            ViewerLoadingState(s.loadingDoc)
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (nightMode) Color(0xFF0A1210) else Color(0xFFE4E1D7)),
            ) {
                val targetWidthPx = (constraints.maxWidth * 1.6f).toInt().coerceIn(720, 1600)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (zoom > 1.2f) {
                                        zoom = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        zoom = 2.1f
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        val gestureZoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val newZoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                                        zoom = newZoom
                                        panOffset = if (newZoom > 1.01f) {
                                            val maxX = (constraints.maxWidth * (newZoom - 1f)) / 2f
                                            Offset(x = (panOffset.x + pan.x).coerceIn(-maxX, maxX), y = 0f)
                                        } else {
                                            Offset.Zero
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (zoom > 1.01f) {
                                        val pan = event.calculatePan()
                                        if (kotlin.math.abs(pan.x) > kotlin.math.abs(pan.y) * 1.15f) {
                                            val maxX = (constraints.maxWidth * (zoom - 1f)) / 2f
                                            panOffset = Offset(x = (panOffset.x + pan.x).coerceIn(-maxX, maxX), y = 0f)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = panOffset.x
                        },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = true,
                ) {
                    items(count = pageCount, key = { it }) { pageIdx ->
                        PdfPageCard(
                            pageIndex = pageIdx,
                            totalPages = pageCount,
                            renderer = renderer,
                            renderMutex = renderMutex,
                            cache = cache,
                            targetWidthPx = targetWidthPx,
                            nightMode = nightMode,
                            nightFilter = nightFilter,
                            isPersian = isPersian,
                        )
                    }
                }
            }

            // Bottom navigation + zoom bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (currentPageIndex > 0) {
                                    scope.launch { listState.animateScrollToItem(currentPageIndex - 1) }
                                }
                            },
                            enabled = currentPageIndex > 0,
                        ) {
                            Icon(if (isPersian) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft, contentDescription = null)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable { showJumpDialog = true },
                        ) {
                            Text(
                                text = "${num(currentPageIndex + 1, isPersian)} / ${num(pageCount, isPersian)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (currentPageIndex < pageCount - 1) {
                                    scope.launch { listState.animateScrollToItem(currentPageIndex + 1) }
                                }
                            },
                            enabled = currentPageIndex < pageCount - 1,
                        ) {
                            Icon(if (isPersian) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight, contentDescription = null)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                zoom = (zoom - 0.35f).coerceAtLeast(1f)
                                if (zoom <= 1.01f) panOffset = Offset.Zero
                            },
                            enabled = zoom > 1.01f,
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = "${num((zoom * 100).toInt(), isPersian)}%",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clickable { zoom = 1f; panOffset = Offset.Zero }
                                .padding(horizontal = 4.dp),
                        )
                        IconButton(
                            onClick = { zoom = (zoom + 0.35f).coerceAtMost(3.5f) },
                            enabled = zoom < 3.49f,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        JumpToPageDialog(
            title = s.goToPage,
            maxPage = pageCount,
            current = currentPageIndex + 1,
            s = s,
            isPersian = isPersian,
            onDismiss = { showJumpDialog = false },
            onJump = { pageNum ->
                showJumpDialog = false
                scope.launch { listState.scrollToItem((pageNum - 1).coerceIn(0, pageCount - 1)) }
            },
        )
    }
}

@Composable
private fun PdfPageCard(
    pageIndex: Int,
    totalPages: Int,
    renderer: PdfRenderer?,
    renderMutex: Mutex,
    cache: LruCache<Int, Bitmap>,
    targetWidthPx: Int,
    nightMode: Boolean,
    nightFilter: ColorFilter,
    isPersian: Boolean,
) {
    var bitmap by remember(pageIndex) { mutableStateOf(cache.get(pageIndex)) }

    LaunchedEffect(pageIndex, renderer, targetWidthPx) {
        if (bitmap != null || renderer == null) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            cache.get(pageIndex)?.let { return@withContext it }
            renderMutex.withLock {
                cache.get(pageIndex)?.let { return@withLock it }
                runCatching {
                    val page = renderer.openPage(pageIndex)
                    try {
                        val scale = targetWidthPx.toFloat() / page.width.coerceAtLeast(1)
                        val w = targetWidthPx
                        val h = (page.height * scale).toInt().coerceIn(200, 3200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(pageIndex, bmp)
                        bmp
                    } finally {
                        page.close()
                    }
                }.getOrNull()
            }
        }
        if (rendered != null) bitmap = rendered
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = if (nightMode) Color(0xFF1A2220) else Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val bmp = bitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    colorFilter = if (nightMode) nightFilter else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.71f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.55f),
            ) {
                Text(
                    text = "${num(pageIndex + 1, isPersian)}/${num(totalPages, isPersian)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun JumpToPageDialog(
    title: String,
    maxPage: Int,
    current: Int,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
) {
    var input by remember { mutableStateOf(current.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() || ch in '۰'..'۹' } },
                label = { Text("1 – ${num(maxPage, isPersian)}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = {
                val n = normalizeDigits(input).toIntOrNull()?.coerceIn(1, maxPage) ?: current
                onJump(n)
            }) { Text(s.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}

// ==================== 2. BUILT-IN WORD (.DOCX) VIEWER ====================

@Composable
private fun WordViewerScreen(
    storedFile: StoredFile,
    diskFile: File,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var doc by remember { mutableStateOf<ParsedDocument?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var fontScale by remember { mutableFloatStateOf(1f) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var previewImage by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(diskFile.absolutePath) {
        withContext(Dispatchers.IO) {
            try {
                doc = DocumentParsers.parseDocx(diskFile)
            } catch (t: Throwable) {
                errorMsg = t.message?.takeIf { it.isNotBlank() } ?: s.legacyFormatWarn
            } finally {
                loading = false
            }
        }
    }

    if (errorMsg != null) {
        ViewerFallbackScreen(storedFile.name, errorMsg!!, s, onDismiss, onOpenExternal, onShare)
        return
    }

    val normQuery = remember(searchQuery) { normalizeSearch(searchQuery) }
    val matchCount = remember(doc, normQuery) {
        if (normQuery.isEmpty()) 0
        else doc?.blocks?.sumOf { b ->
            when (b) {
                is DocBlock.Paragraph -> if (normalizeSearch(b.plainText).contains(normQuery)) 1 else 0
                is DocBlock.Table -> b.rows.sumOf { r -> r.count { normalizeSearch(it).contains(normQuery) } }
                else -> 0
            }
        } ?: 0
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ViewerTopBar(
            title = storedFile.name,
            subtitle = if (normQuery.isNotEmpty()) "${num(matchCount, isPersian)} ${s.matchesFound}" else s.builtInReader,
            onBack = onDismiss,
            onShare = onShare,
            onOpenExternal = onOpenExternal,
            extraActions = {
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Filled.Search, contentDescription = s.searchInDoc)
                }
                IconButton(onClick = {
                    val allText = doc?.blocks?.joinToString("\n\n") {
                        when (it) {
                            is DocBlock.Paragraph -> it.plainText
                            is DocBlock.Table -> it.rows.joinToString("\n") { r -> r.joinToString(" | ") }
                            else -> ""
                        }
                    }.orEmpty().trim()
                    if (allText.isNotEmpty()) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(storedFile.name, allText))
                        Toast.makeText(context, s.textCopied, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = s.copyText)
                }
            },
        )

        AnimatedVisibility(visible = showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(s.searchInDoc) },
                singleLine = true,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(14.dp),
            )
        }

        if (loading) {
            ViewerLoadingState(s.loadingDoc)
        } else {
            val blocks = doc?.blocks.orEmpty()
            if (blocks.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(s.emptyDoc, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(blocks) { _, block ->
                        when (block) {
                            is DocBlock.Paragraph -> DocParagraphView(
                                paragraph = block,
                                fontScale = fontScale,
                                highlightQuery = searchQuery,
                            )
                            is DocBlock.Table -> DocTableView(block, fontScale)
                            is DocBlock.Image -> {
                                val bmp = remember(block.name, block.bytes.size) { decodeSampledBitmap(block.bytes) }
                                if (bmp != null) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { previewImage = bmp },
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = block.name,
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                            DocBlock.PageBreak -> {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    thickness = 1.dp,
                                )
                            }
                        }
                    }
                }
            }

            // Font size bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(onClick = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.75f) }) {
                        Text("A−", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "${num((fontScale * 100).toInt(), isPersian)}%",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    TextButton(onClick = { fontScale = (fontScale + 0.1f).coerceAtMost(1.8f) }) {
                        Text("A+", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    previewImage?.let { FullscreenImageDialog(it) { previewImage = null } }
}

@Composable
private fun DocParagraphView(
    paragraph: DocBlock.Paragraph,
    fontScale: Float,
    highlightQuery: String,
    defaultTextColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val dir = if (paragraph.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val baseSize = when (paragraph.headingLevel) {
        1 -> 22f
        2 -> 19f
        3 -> 17f
        4 -> 16f
        else -> 15f
    } * fontScale
    val isHeading = paragraph.headingLevel in 1..4
    val highlightBg = MaterialTheme.colorScheme.secondaryContainer
    val dark = LocalAuraDark.current

    val annotated: AnnotatedString = remember(paragraph, fontScale, highlightQuery, defaultTextColor, dark) {
        buildAnnotatedString {
            paragraph.runs.forEach { run ->
                val start = length
                append(run.text)
                val end = length
                val color = run.colorHex?.let { raw ->
                    val c = Color(raw)
                    // Avoid unreadable dark-on-dark text in dark mode
                    if (dark && (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f) < 0.25f) defaultTextColor
                    else if (!dark && (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f) > 0.85f) defaultTextColor
                    else c
                } ?: defaultTextColor

                val decor = when {
                    run.underline && run.strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                    run.underline -> TextDecoration.Underline
                    run.strike -> TextDecoration.LineThrough
                    else -> null
                }
                addStyle(
                    SpanStyle(
                        color = color,
                        fontWeight = if (run.bold || isHeading) FontWeight.Bold else null,
                        fontStyle = if (run.italic) FontStyle.Italic else null,
                        textDecoration = decor,
                        fontSize = (run.sizeSp?.times(fontScale)?.coerceIn(11f, 34f) ?: baseSize).sp,
                    ),
                    start,
                    end,
                )
            }
            // Highlight Persian/Arabic-normalized search query matches
            if (highlightQuery.isNotBlank()) {
                val full = toString()
                normalizedMatchRanges(full, highlightQuery).forEach { range ->
                    if (range.first >= 0 && range.last < full.length) {
                        addStyle(SpanStyle(background = highlightBg), range.first, range.last + 1)
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        val align = when {
            paragraph.centered -> TextAlign.Center
            paragraph.isRtl -> TextAlign.Right
            else -> TextAlign.Left
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (paragraph.isBullet) (12 + paragraph.listLevel * 12).dp else 0.dp,
                    top = if (isHeading) 8.dp else 0.dp,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            if (paragraph.isBullet) {
                Text(
                    text = "•",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = (baseSize + 2f).sp,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = baseSize.sp,
                    lineHeight = (baseSize * if (paragraph.isRtl) 1.62f else 1.45f).sp,
                    color = defaultTextColor,
                ),
                textAlign = align,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DocTableView(table: DocBlock.Table, fontScale: Float) {
    val scroll = rememberScrollState()
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.horizontalScroll(scroll)) {
            table.rows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier.background(
                        if (rIdx == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else if (rIdx % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow
                        else Color.Transparent,
                    ),
                ) {
                    row.forEach { cell ->
                        Text(
                            text = cell,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = (13f * fontScale).sp,
                                fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                            ),
                            modifier = Modifier
                                .widthIn(min = 90.dp, max = 220.dp)
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

// ==================== 3. BUILT-IN POWERPOINT (.PPTX) VIEWER ====================

@Composable
private fun PptxViewerScreen(
    storedFile: StoredFile,
    diskFile: File,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var presentation by remember { mutableStateOf<ParsedPresentation?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var overviewMode by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(diskFile.absolutePath) {
        withContext(Dispatchers.IO) {
            try {
                presentation = DocumentParsers.parsePptx(diskFile)
            } catch (t: Throwable) {
                errorMsg = t.message?.takeIf { it.isNotBlank() } ?: s.legacyFormatWarn
            } finally {
                loading = false
            }
        }
    }

    if (errorMsg != null) {
        ViewerFallbackScreen(storedFile.name, errorMsg!!, s, onDismiss, onOpenExternal, onShare)
        return
    }

    val slides = presentation?.slides.orEmpty()
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { slides.size.coerceAtLeast(1) },
    )
    val savedIndex = remember { DocProgressStore.getPosition(context, storedFile.id) }
    var restored by remember { mutableStateOf(false) }

    LaunchedEffect(slides.size) {
        if (slides.isNotEmpty() && !restored) {
            if (savedIndex in 1 until slides.size) {
                pagerState.scrollToPage(savedIndex)
            }
            restored = true
        }
    }

    LaunchedEffect(pagerState.currentPage, slides.size, restored) {
        if (slides.isNotEmpty() && restored) {
            DocProgressStore.savePosition(context, storedFile.id, pagerState.currentPage, slides.size)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ViewerTopBar(
            title = storedFile.name,
            subtitle = if (slides.isNotEmpty()) "${s.slideLabel} ${num(pagerState.currentPage + 1, isPersian)} / ${num(slides.size, isPersian)}" else s.builtInReader,
            onBack = onDismiss,
            onShare = onShare,
            onOpenExternal = onOpenExternal,
            extraActions = {
                if (slides.isNotEmpty()) {
                    IconButton(onClick = { overviewMode = !overviewMode }) {
                        Icon(
                            if (overviewMode) Icons.Filled.Slideshow else Icons.Filled.GridView,
                            contentDescription = if (overviewMode) s.slideView else s.deckOverview,
                        )
                    }
                    IconButton(onClick = { showNotes = !showNotes }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Notes,
                            contentDescription = s.speakerNotes,
                            tint = if (showNotes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
        )

        if (loading) {
            ViewerLoadingState(s.loadingDoc)
        } else if (slides.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(s.emptyDoc, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (overviewMode) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(slides) { idx, slide ->
                    SlideCardView(
                        slide = slide,
                        totalSlides = slides.size,
                        isPersian = isPersian,
                        scrollable = false,
                        onImageClick = { previewImage = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                overviewMode = false
                                scope.launch { pagerState.scrollToPage(idx) }
                            },
                    )
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    pageSpacing = 12.dp,
                ) { pageIdx ->
                    SlideCardView(
                        slide = slides[pageIdx],
                        totalSlides = slides.size,
                        isPersian = isPersian,
                        scrollable = true,
                        onImageClick = { previewImage = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                AnimatedVisibility(visible = showNotes) {
                    val curNotes = slides.getOrNull(pagerState.currentPage)?.notes.orEmpty()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(modifier = Modifier.padding(14.dp).heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                            Text(
                                s.speakerNotes,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                curNotes.ifEmpty { s.noNotes },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (curNotes.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Bottom slide controls
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                        enabled = pagerState.currentPage > 0,
                    ) { Icon(if (isPersian) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft, contentDescription = null) }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            "${s.slideLabel} ${num(pagerState.currentPage + 1, isPersian)} / ${num(slides.size, isPersian)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }

                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(slides.lastIndex)) } },
                        enabled = pagerState.currentPage < slides.lastIndex,
                    ) { Icon(if (isPersian) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight, contentDescription = null) }
                }
            }
        }
    }

    previewImage?.let { FullscreenImageDialog(it) { previewImage = null } }
}

@Composable
private fun SlideCardView(
    slide: ParsedSlide,
    totalSlides: Int,
    isPersian: Boolean,
    scrollable: Boolean,
    onImageClick: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = slide.backgroundArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.surface
    val luminance = bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f
    val fgColor = if (luminance < 0.45f) Color(0xFFF5F7F5) else Color(0xFF1C2A26)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle accent top strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Aura.Teal),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = fgColor.copy(alpha = 0.10f),
                    ) {
                        Text(
                            "${num(slide.index, isPersian)} / ${num(totalSlides, isPersian)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = fgColor.copy(alpha = 0.75f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                    if (slide.notes.isNotBlank()) {
                        Icon(
                            Icons.AutoMirrored.Filled.Notes,
                            contentDescription = null,
                            tint = fgColor.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (slide.elements.isEmpty()) {
                    Text(
                        "—",
                        color = fgColor.copy(alpha = 0.4f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    slide.elements.forEach { el ->
                        if (el.imageBytes != null) {
                            val bmp = remember(el.imageName, el.imageBytes.size) { decodeSampledBitmap(el.imageBytes) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = el.imageName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 100.dp, max = if (scrollable) 280.dp else 180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onImageClick(bmp) },
                                )
                            }
                        }
                        if (el.table != null) {
                            DocTableView(el.table, fontScale = 0.9f)
                        }
                        el.paragraphs.forEach { p ->
                            DocParagraphView(
                                paragraph = if (el.isTitle) p.copy(headingLevel = 1) else p,
                                fontScale = 1f,
                                highlightQuery = "",
                                defaultTextColor = fgColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==================== 4. BUILT-IN TEXT / MARKDOWN VIEWER ====================

@Composable
private fun TextViewerScreen(
    storedFile: StoredFile,
    diskFile: File,
    s: S,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var monospace by remember { mutableStateOf(fileExtension(storedFile.name) in setOf("json", "xml", "kt", "java", "py", "js", "css", "csv", "log")) }
    var fontScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(diskFile.absolutePath) {
        withContext(Dispatchers.IO) {
            runCatching { DocumentParsers.readTextFile(diskFile) }
                .onSuccess { (content, _) -> text = content }
                .onFailure { errorMsg = it.message ?: s.readerErrorTitle }
            loading = false
        }
    }

    if (errorMsg != null) {
        ViewerFallbackScreen(storedFile.name, errorMsg!!, s, onDismiss, onOpenExternal, onShare)
        return
    }

    val rtl = remember(text) { isLikelyRtl(text) && !monospace }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ViewerTopBar(
            title = storedFile.name,
            subtitle = s.builtInReader,
            onBack = onDismiss,
            onShare = onShare,
            onOpenExternal = onOpenExternal,
            extraActions = {
                IconButton(onClick = { monospace = !monospace }) {
                    Icon(
                        Icons.Filled.Code,
                        contentDescription = s.monospaceFont,
                        tint = if (monospace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(storedFile.name, text))
                    Toast.makeText(context, s.textCopied, Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = s.copyText)
                }
            },
        )
        if (loading) {
            ViewerLoadingState(s.loadingDoc)
        } else {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .then(if (monospace) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                        .padding(16.dp),
                ) {
                    Text(
                        text = text.ifEmpty { s.emptyDoc },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (monospace) FontFamily.Monospace else MaterialTheme.typography.bodyMedium.fontFamily,
                            fontSize = (14f * fontScale).sp,
                            lineHeight = (22f * fontScale).sp,
                        ),
                    )
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(onClick = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.75f) }) {
                        Text("A−", fontWeight = FontWeight.Bold)
                    }
                    Text("${num((fontScale * 100).toInt(), isPersian)}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp))
                    TextButton(onClick = { fontScale = (fontScale + 0.1f).coerceAtMost(1.8f) }) {
                        Text("A+", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
