package com.auratask.app

import java.util.Calendar
import java.util.Locale

enum class FileKind {
    PDF, WORD, PRESENTATION, SPREADSHEET, TEXT, IMAGE, AUDIO, VIDEO, ARCHIVE, OTHER
}

enum class FileSort { DATE, NAME, SIZE }

enum class UpcomingGroup { OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER, NO_DATE }

data class QuickAddParsed(
    val title: String,
    val dueMillis: Long,
    val priority: Int,
)

fun normalizeDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        when (ch) {
            in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
            in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun normalizeSearch(input: String): String {
    val digits = normalizeDigits(input.lowercase(Locale.ROOT))
    val sb = StringBuilder(digits.length)
    for (ch in digits) {
        when (ch) {
            'ي', 'ى', 'ئ' -> sb.append('ی')
            'ك' -> sb.append('ک')
            'ؤ' -> sb.append('و')
            'ة' -> sb.append('ه')
            'أ', 'إ', 'آ' -> sb.append('ا')
            '\u200C', '\u200B', '\u200D', '\uFEFF' -> sb.append(' ')
            '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652' -> Unit
            else -> sb.append(ch)
        }
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}

fun parseTags(tags: String): List<String> =
    tags.split(',', '،', ';', '؛')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

fun isOverdue(task: TaskItem, now: Long = System.currentTimeMillis()): Boolean =
    !task.completed && task.dueMillis > 0L && task.dueMillis < now

fun upcomingGroup(task: TaskItem, now: Long = System.currentTimeMillis()): UpcomingGroup {
    if (task.dueMillis <= 0L) return UpcomingGroup.NO_DATE
    if (task.dueMillis < now) return UpcomingGroup.OVERDUE
    if (isSameDay(task.dueMillis, now)) return UpcomingGroup.TODAY
    if (isSameDay(task.dueMillis, addDays(now, 1))) return UpcomingGroup.TOMORROW
    val weekEnd = addDays(startOfDay(now), 7)
    return if (task.dueMillis < weekEnd) UpcomingGroup.THIS_WEEK else UpcomingGroup.LATER
}

fun eisenhowerQuadrant(task: TaskItem, now: Long = System.currentTimeMillis()): Int {
    val important = task.priority <= 2
    val urgent = task.dueMillis > 0L && task.dueMillis <= addDays(startOfDay(now), 2)
    return when {
        urgent && important -> 0 // Do First
        !urgent && important -> 1 // Schedule
        urgent && !important -> 2 // Delegate
        else -> 3 // Eliminate
    }
}

fun todayProgress(tasks: List<TaskItem>, now: Long = System.currentTimeMillis()): Pair<Int, Int> {
    val todayAll = tasks.filter { t ->
        if (t.completed) t.completedAt > 0L && isSameDay(t.completedAt, now)
        else t.dueMillis > 0L && (isSameDay(t.dueMillis, now) || t.dueMillis < now)
    }
    val done = todayAll.count { it.completed }
    return done to todayAll.size
}

fun moveToTomorrowDue(currentDue: Long, now: Long = System.currentTimeMillis()): Long {
    val tomorrow = addDays(startOfDay(now), 1)
    val cal = Calendar.getInstance()
    val (hour, minute) = if (currentDue > 0L) {
        cal.timeInMillis = currentDue
        cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    } else {
        9 to 0
    }
    cal.timeInMillis = tomorrow
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

fun nextRecurrenceDue(task: TaskItem, now: Long = System.currentTimeMillis()): Long {
    if (task.recurrence == 0) return 0L
    val base = if (task.dueMillis > 0L) task.dueMillis else Store.at(now, 18, 0, 1)
    val cal = Calendar.getInstance().apply { timeInMillis = base }
    do {
        when (task.recurrence) {
            1 -> cal.add(Calendar.DAY_OF_MONTH, 1)
            2 -> cal.add(Calendar.DAY_OF_MONTH, 7)
            3 -> cal.add(Calendar.MONTH, 1)
            else -> return 0L
        }
    } while (cal.timeInMillis <= now)
    return cal.timeInMillis
}

fun findSpawnedDuplicate(tasks: List<TaskItem>, completedTask: TaskItem): TaskItem? {
    if (completedTask.recurrence == 0) return null
    return tasks.firstOrNull {
        !it.completed &&
            it.id != completedTask.id &&
            it.title == completedTask.title &&
            it.recurrence == completedTask.recurrence &&
            it.projectId == completedTask.projectId &&
            it.dueMillis > completedTask.dueMillis
    }
}

fun parseQuickAdd(raw: String, now: Long = System.currentTimeMillis()): QuickAddParsed {
    var text = raw.trim()
    if (text.isEmpty()) return QuickAddParsed("", 0L, 4)

    var priority = 4
    val pMatch = Regex("(?:^|\\s)!([1-4])(?:\\s|$)").find(text)
    if (pMatch != null) {
        priority = pMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 4) ?: 4
        text = text.removeRange(pMatch.range).trim()
    }

    val normalized = normalizeDigits(text)
    var dayOffset: Int? = null
    var cleaned = text

    val dayPatterns = listOf(
        Regex("(?:^|\\s)(پس[\\s\\u200C]?فردا)(?=\\s|$)") to 2,
        Regex("(?:^|\\s)(فردا)(?=\\s|$)") to 1,
        Regex("(?:^|\\s)(امروز)(?=\\s|$)") to 0,
        Regex("(?i)(?:^|\\s)(day after tomorrow)(?=\\s|$)") to 2,
        Regex("(?i)(?:^|\\s)(tomorrow)(?=\\s|$)") to 1,
        Regex("(?i)(?:^|\\s)(today)(?=\\s|$)") to 0,
    )
    for ((regex, offset) in dayPatterns) {
        val m = regex.find(cleaned)
        if (m != null) {
            dayOffset = offset
            cleaned = cleaned.removeRange(m.range).trim()
            break
        }
    }

    var hour: Int? = null
    var minute = 0
    // Match time directly on [0-9۰-۹٠-٩] so original Persian digits in the title are preserved!
    val timeRegex = Regex("(?i)(?:^|\\s)(?:ساعت\\s*|at\\s*)?([0-9۰-۹٠-٩]{1,2})(?::([0-9۰-۹٠-٩]{2}))?(?:\\s*(am|pm))?(?=\\s|$)")
    for (m in timeRegex.findAll(cleaned)) {
        val hRaw = normalizeDigits(m.groupValues[1]).toIntOrNull() ?: continue
        val minStr = normalizeDigits(m.groupValues[2])
        val ampm = m.groupValues[3].lowercase(Locale.ROOT)
        val hasPrefix = m.value.contains("ساعت") || m.value.contains("at", ignoreCase = true)
        if (minStr.isEmpty() && ampm.isEmpty() && !hasPrefix) continue
        var h = hRaw
        if (ampm == "pm" && h in 1..11) h += 12
        if (ampm == "am" && h == 12) h = 0
        val mn = minStr.toIntOrNull() ?: 0
        if (h !in 0..23 || mn !in 0..59) continue
        hour = h
        minute = mn
        cleaned = cleaned.removeRange(m.range).trim()
        break
    }

    val dueMillis = if (dayOffset != null || hour != null) {
        val targetOffset = dayOffset ?: 0
        val h = hour ?: 9
        var ts = Store.at(now, h, minute, targetOffset)
        if (dayOffset == null && hour != null && ts <= now) {
            ts = Store.at(now, h, minute, 1)
        }
        ts
    } else {
        0L
    }

    val finalTitle = cleaned.replace(Regex("\\s+"), " ").trim().ifEmpty { text }
    return QuickAddParsed(finalTitle, dueMillis, priority)
}

fun fileExtension(name: String): String {
    val dot = name.lastIndexOf('.')
    if (dot < 0 || dot == name.length - 1) return ""
    return name.substring(dot + 1).lowercase(Locale.ROOT).trim()
}

fun mimeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
    "pdf" -> "application/pdf"
    "doc" -> "application/msword"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "ppt" -> "application/vnd.ms-powerpoint"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "xls" -> "application/vnd.ms-excel"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "csv" -> "text/csv"
    "txt", "log", "md" -> "text/plain"
    "json" -> "application/json"
    "xml" -> "application/xml"
    "html", "htm" -> "text/html"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "m4a" -> "audio/mp4"
    "ogg" -> "audio/ogg"
    "mp4" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "zip" -> "application/zip"
    "rar" -> "application/x-rar-compressed"
    "7z" -> "application/x-7z-compressed"
    else -> "application/octet-stream"
}

fun effectiveMime(name: String, reportedMime: String): String {
    val clean = reportedMime.trim()
    if (clean.isNotEmpty() && clean != "application/octet-stream" && clean != "*/*") {
        return clean
    }
    return mimeForExtension(fileExtension(name))
}

fun fileKind(name: String, mimeType: String): FileKind {
    val ext = fileExtension(name)
    val mime = mimeType.lowercase(Locale.ROOT)
    return when {
        ext == "pdf" || mime == "application/pdf" -> FileKind.PDF
        ext in setOf("doc", "docx", "rtf", "odt") || mime.contains("wordprocessingml") || mime == "application/msword" -> FileKind.WORD
        ext in setOf("ppt", "pptx", "odp") || mime.contains("presentationml") || mime == "application/vnd.ms-powerpoint" -> FileKind.PRESENTATION
        ext in setOf("xls", "xlsx", "csv", "ods") || mime.contains("spreadsheetml") || mime == "application/vnd.ms-excel" -> FileKind.SPREADSHEET
        ext in setOf("txt", "md", "log", "json", "xml", "html", "htm", "kt", "java", "py", "js", "css") || mime.startsWith("text/") -> FileKind.TEXT
        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") || mime.startsWith("image/") -> FileKind.IMAGE
        ext in setOf("mp3", "wav", "m4a", "ogg", "flac", "aac") || mime.startsWith("audio/") -> FileKind.AUDIO
        ext in setOf("mp4", "mkv", "webm", "avi", "mov") || mime.startsWith("video/") -> FileKind.VIDEO
        ext in setOf("zip", "rar", "7z", "tar", "gz") || mime.contains("zip") || mime.contains("rar") -> FileKind.ARCHIVE
        else -> FileKind.OTHER
    }
}

fun hasBuiltInReader(file: StoredFile): Boolean {
    val kind = fileKind(file.name, file.mimeType)
    val ext = fileExtension(file.name)
    return when (kind) {
        FileKind.PDF -> true
        FileKind.WORD -> ext == "docx" || file.mimeType.contains("wordprocessingml")
        FileKind.PRESENTATION -> ext == "pptx" || file.mimeType.contains("presentationml")
        FileKind.TEXT -> true
        else -> false
    }
}

fun sanitizeStoredName(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return ""
    if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..")) return ""
    return trimmed
}

fun uniqueDisplayName(desired: String, existing: Collection<String>): String {
    val clean = desired.trim().ifEmpty { "file" }
    val existingNorm = existing.map { it.lowercase(Locale.ROOT) }.toSet()
    if (clean.lowercase(Locale.ROOT) !in existingNorm) return clean
    val dot = clean.lastIndexOf('.')
    val base = if (dot > 0) clean.substring(0, dot) else clean
    val ext = if (dot > 0) clean.substring(dot) else ""
    var n = 2
    while (n < 10_000) {
        val candidate = "$base ($n)$ext"
        if (candidate.lowercase(Locale.ROOT) !in existingNorm) return candidate
        n++
    }
    return "${base}_${System.currentTimeMillis()}$ext"
}

fun formatFileSize(bytes: Long, isPersian: Boolean): String {
    val safe = bytes.coerceAtLeast(0L)
    val text = when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
        safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
    return num(text, isPersian)
}

fun filterSortFiles(
    files: List<StoredFile>,
    selectedCategoryId: Long, // -1 = all, 0 = uncategorized, >0 = specific category
    query: String,
    sort: FileSort,
): List<StoredFile> {
    val normQ = normalizeSearch(query)
    val filtered = files.filter { f ->
        val catMatch = when (selectedCategoryId) {
            -1L -> true
            0L -> f.categoryId == 0L
            else -> f.categoryId == selectedCategoryId
        }
        val queryMatch = normQ.isEmpty() || normalizeSearch(f.name).contains(normQ)
        catMatch && queryMatch
    }
    return when (sort) {
        FileSort.DATE -> filtered.sortedByDescending { it.addedAt }
        FileSort.NAME -> filtered.sortedBy { normalizeSearch(it.name) }
        FileSort.SIZE -> filtered.sortedByDescending { it.sizeBytes }
    }
}

fun deleteFileCategory(
    data: AppData,
    categoryId: Long,
    deleteFilesToo: Boolean,
): Pair<AppData, List<StoredFile>> {
    val remainingCats = data.fileCategories.filterNot { it.id == categoryId }
    return if (deleteFilesToo) {
        val removedFiles = data.files.filter { it.categoryId == categoryId }
        val removedIds = removedFiles.map { it.id }.toSet()
        val remainingFiles = data.files.filterNot { it.categoryId == categoryId }
        val updatedTasks = data.tasks.map { t ->
            if (t.linkedFileIds.any { it in removedIds }) {
                t.copy(linkedFileIds = t.linkedFileIds.filterNot { it in removedIds })
            } else {
                t
            }
        }
        data.copy(fileCategories = remainingCats, files = remainingFiles, tasks = updatedTasks) to removedFiles
    } else {
        val updatedFiles = data.files.map { f ->
            if (f.categoryId == categoryId) f.copy(categoryId = 0L) else f
        }
        data.copy(fileCategories = remainingCats, files = updatedFiles) to emptyList()
    }
}

fun isLikelyRtl(text: String): Boolean {
    var rtl = 0
    var ltr = 0
    for (ch in text) {
        val dir = Character.getDirectionality(ch)
        when (dir) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
        }
        if (rtl + ltr >= 40) break
    }
    return rtl > ltr
}

// ==================== v1.8 Search Highlight Mapping ====================

private fun normalizeCharForMatch(ch: Char): Char? = when (ch) {
    in '۰'..'۹' -> '0' + (ch - '۰')
    in '٠'..'٩' -> '0' + (ch - '٠')
    'ي', 'ى', 'ئ' -> 'ی'
    'ك' -> 'ک'
    'ؤ' -> 'و'
    'ة' -> 'ه'
    'أ', 'إ', 'آ' -> 'ا'
    '\u200C', '\u200B', '\u200D', '\uFEFF' -> ' '
    '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652' -> null
    else -> ch.lowercaseChar()
}

fun normalizedMatchRanges(text: String, query: String): List<IntRange> {
    val normQ = normalizeSearch(query)
    if (normQ.isEmpty() || text.isEmpty()) return emptyList()
    val normChars = StringBuilder(text.length)
    val origIdx = IntArray(text.length)
    var len = 0
    var lastWasSpace = false
    for (i in text.indices) {
        val nc = normalizeCharForMatch(text[i]) ?: continue
        if (nc.isWhitespace()) {
            if (len == 0 || lastWasSpace) continue
            normChars.append(' ')
            origIdx[len++] = i
            lastWasSpace = true
        } else {
            normChars.append(nc)
            origIdx[len++] = i
            lastWasSpace = false
        }
    }
    val normText = normChars.toString()
    val ranges = mutableListOf<IntRange>()
    var from = 0
    while (true) {
        val hit = normText.indexOf(normQ, startIndex = from)
        if (hit < 0) break
        val endPos = (hit + normQ.length - 1).coerceAtMost(len - 1)
        ranges.add(origIdx[hit]..origIdx[endPos])
        from = hit + normQ.length
    }
    return ranges
}

// ==================== v1.8 Weekly Stats & Streak ====================

data class DayStat(
    val dayStartMillis: Long,
    val label: String,
    val completedCount: Int,
    val isToday: Boolean,
)

data class ProjectStat(
    val id: Long,
    val name: String,
    val colorArgb: Long,
    val doneCount: Int,
    val totalCount: Int,
)

data class StatsSnapshot(
    val streakDays: Int,
    val completedToday: Int,
    val completedThisWeek: Int,
    val completedTotal: Int,
    val openCount: Int,
    val overdueCount: Int,
    val last7Days: List<DayStat>,
    val byProject: List<ProjectStat>,
    val lowEnergyOpen: Int,
    val medEnergyOpen: Int,
    val highEnergyOpen: Int,
    val pdfCount: Int,
    val wordCount: Int,
    val pptCount: Int,
    val otherFilesCount: Int,
    val totalLibraryBytes: Long,
)

private val faShortWeekDays = arrayOf("", "ی", "د", "س", "چ", "پ", "ج", "ش")
private val enShortWeekDays = arrayOf("", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

fun computeStats(
    data: AppData,
    now: Long = System.currentTimeMillis(),
    isPersian: Boolean = data.language != "en",
): StatsSnapshot {
    val todayStart = startOfDay(now)
    val completedDays = data.tasks
        .filter { it.completed && it.completedAt > 0L }
        .map { startOfDay(it.completedAt) }
        .toSet()

    // Streak: consecutive days ending today (or yesterday if nothing done yet today)
    var streak = 0
    var cursor = if (todayStart in completedDays) todayStart else addDays(todayStart, -1)
    while (cursor in completedDays) {
        streak++
        cursor = addDays(cursor, -1)
    }

    val last7 = (6 downTo 0).map { offset ->
        val dayStart = addDays(todayStart, -offset)
        val cal = Calendar.getInstance().apply { timeInMillis = dayStart }
        val wd = cal.get(Calendar.DAY_OF_WEEK)
        val label = if (isPersian) faShortWeekDays[wd] else enShortWeekDays[wd]
        val cnt = data.tasks.count { it.completed && it.completedAt > 0L && isSameDay(it.completedAt, dayStart) }
        DayStat(dayStart, label, cnt, offset == 0)
    }

    val byProject = data.projects.map { p ->
        val pTasks = data.tasks.filter { it.projectId == p.id }
        ProjectStat(
            id = p.id,
            name = p.name,
            colorArgb = p.colorArgb,
            doneCount = pTasks.count { it.completed },
            totalCount = pTasks.size,
        )
    }.filter { it.totalCount > 0 }.sortedByDescending { it.totalCount }

    val openTasks = data.tasks.filter { !it.completed }
    var pdf = 0
    var word = 0
    var ppt = 0
    var other = 0
    var totalBytes = 0L
    data.files.forEach { f ->
        totalBytes += f.sizeBytes.coerceAtLeast(0L)
        when (fileKind(f.name, f.mimeType)) {
            FileKind.PDF -> pdf++
            FileKind.WORD -> word++
            FileKind.PRESENTATION -> ppt++
            else -> other++
        }
    }

    return StatsSnapshot(
        streakDays = streak,
        completedToday = last7.lastOrNull()?.completedCount ?: 0,
        completedThisWeek = last7.sumOf { it.completedCount },
        completedTotal = data.tasks.count { it.completed },
        openCount = openTasks.size,
        overdueCount = openTasks.count { isOverdue(it, now) },
        last7Days = last7,
        byProject = byProject,
        lowEnergyOpen = openTasks.count { it.energy == 1 },
        medEnergyOpen = openTasks.count { it.energy == 2 },
        highEnergyOpen = openTasks.count { it.energy == 3 },
        pdfCount = pdf,
        wordCount = word,
        pptCount = ppt,
        otherFilesCount = other,
        totalLibraryBytes = totalBytes,
    )
}
