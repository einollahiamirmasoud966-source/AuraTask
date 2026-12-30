package com.auratask.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SubTask(
    val id: Long,
    val title: String,
    val done: Boolean = false,
)

data class TaskItem(
    val id: Long,
    val title: String,
    val description: String = "",
    val dueMillis: Long = 0L,
    val priority: Int = 4,          // 1 = highest, 4 = none
    val energy: Int = 2,            // 1 = low, 2 = med, 3 = high
    val recurrence: Int = 0,        // 0 = none, 1 = daily, 2 = weekly, 3 = monthly
    val tags: String = "",
    val durationMin: Int = 0,
    val projectId: Long = 0L,
    val completed: Boolean = false,
    val completedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val subtasks: List<SubTask> = emptyList(),
    val linkedFileIds: List<Long> = emptyList(), // v1.6: attach library PDFs/docs/slides to tasks
)

data class ProjectItem(
    val id: Long,
    val name: String,
    val colorArgb: Long = 0xFF0E7C6BL,
)

data class FileCategory(
    val id: Long,
    val name: String,
    val colorArgb: Long = 0xFF0E7C6BL,
)

data class StoredFile(
    val id: Long,
    val name: String,
    val storedName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAt: Long,
    val categoryId: Long = 0L,
)

data class AppData(
    val language: String = "fa",
    val darkTheme: Boolean = true,
    val soundEnabled: Boolean = true,
    val nextId: Long = 100L,
    val projects: List<ProjectItem> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val brainDump: List<String> = emptyList(),
    val fileCategories: List<FileCategory> = emptyList(),
    val files: List<StoredFile> = emptyList(),
) {
    fun nextIdPair(): Pair<Long, AppData> = nextId to copy(nextId = nextId + 1L)
}

object Store {
    private const val FILE_NAME = "auratask.json"
    private const val MAX_IMPORT_BYTES = 10L * 1024L * 1024L

    fun at(now: Long, hour: Int, minute: Int, dayOffset: Int = 0): Long {
        val base = addDays(startOfDay(now), dayOffset)
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = base
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun seed(now: Long = System.currentTimeMillis()): AppData {
        val p1 = ProjectItem(1L, "شخصی", 0xFF2FA36BL)
        val p2 = ProjectItem(2L, "مطالعه و کار", 0xFF0E7C6BL)
        val p3 = ProjectItem(3L, "سلامتی", 0xFFD97706L)
        val tasks = listOf(
            TaskItem(
                id = 10L,
                title = "مرور تمرین‌های برنامه‌نویسی امروز",
                description = "تمرین‌های کوئرا را حل کن و نکات مهم را یادداشت کن",
                dueMillis = at(now, 18, 0, 0),
                priority = 1,
                energy = 3,
                tags = "برنامه‌نویسی",
                durationMin = 45,
                projectId = p2.id,
                createdAt = now - 3600_000L,
                subtasks = listOf(
                    SubTask(11L, "حل دو تمرین", done = false),
                    SubTask(12L, "مرور راه‌حل‌ها", done = false),
                    SubTask(13L, "یادداشت نکات کلیدی", done = false),
                ),
            ),
            TaskItem(
                id = 14L,
                title = "پیاده‌روی عصرگاهی",
                description = "۳۰ دقیقه پیاده‌روی سبک برای تازه شدن ذهن",
                dueMillis = at(now, 19, 30, 0),
                priority = 2,
                energy = 1,
                recurrence = 1,
                durationMin = 30,
                projectId = p3.id,
                createdAt = now - 7200_000L,
            ),
            TaskItem(
                id = 15L,
                title = "مرتب کردن صندوق ورودی ایمیل",
                description = "ایمیل‌های مهم را جدا کن و بقیه را آرشیو کن",
                dueMillis = 0L,
                priority = 3,
                energy = 1,
                tags = "ایمیل",
                durationMin = 10,
                projectId = 0L,
                createdAt = now - 10800_000L,
            ),
            TaskItem(
                id = 16L,
                title = "برنامه‌ریزی هفته آینده",
                description = "هدف‌های هفته را بنویس و سه کار اصلی را مشخص کن",
                dueMillis = at(now, 10, 0, 1),
                priority = 2,
                energy = 2,
                durationMin = 20,
                projectId = p1.id,
                createdAt = now - 14400_000L,
                subtasks = listOf(
                    SubTask(17L, "مرور تقویم", done = false),
                    SubTask(18L, "انتخاب سه هدف اصلی", done = false),
                ),
            ),
            TaskItem(
                id = 19L,
                title = "یک دست شطرنج بازی کن",
                description = "برای استراحت ذهن، یک بازی سریع",
                dueMillis = 0L,
                priority = 4,
                energy = 1,
                tags = "شطرنج",
                durationMin = 15,
                projectId = p1.id,
                createdAt = now - 18000_000L,
            ),
        )
        return AppData(
            language = "fa",
            darkTheme = true,
            soundEnabled = true,
            nextId = 100L,
            projects = listOf(p1, p2, p3),
            tasks = tasks,
        )
    }

    fun toJson(data: AppData): JSONObject {
        val root = JSONObject()
        root.put("language", data.language)
        root.put("darkTheme", data.darkTheme)
        root.put("soundEnabled", data.soundEnabled)
        root.put("nextId", data.nextId)

        val bd = JSONArray()
        data.brainDump.forEach { bd.put(it) }
        root.put("brainDump", bd)

        val projs = JSONArray()
        data.projects.forEach { p ->
            projs.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("color", p.colorArgb),
            )
        }
        root.put("projects", projs)

        val tasks = JSONArray()
        data.tasks.forEach { t ->
            val subs = JSONArray()
            t.subtasks.forEach { s ->
                subs.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("done", s.done),
                )
            }
            val linked = JSONArray()
            t.linkedFileIds.forEach { linked.put(it) }
            tasks.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("description", t.description)
                    .put("due", t.dueMillis)
                    .put("priority", t.priority)
                    .put("energy", t.energy)
                    .put("recurrence", t.recurrence)
                    .put("tags", t.tags)
                    .put("duration", t.durationMin)
                    .put("projectId", t.projectId)
                    .put("completed", t.completed)
                    .put("completedAt", t.completedAt)
                    .put("createdAt", t.createdAt)
                    .put("subtasks", subs)
                    .put("linkedFileIds", linked),
            )
        }
        root.put("tasks", tasks)

        val cats = JSONArray()
        data.fileCategories.forEach { c ->
            cats.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("color", c.colorArgb),
            )
        }
        root.put("fileCategories", cats)

        val files = JSONArray()
        data.files.forEach { f ->
            files.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("storedName", f.storedName)
                    .put("mimeType", f.mimeType)
                    .put("sizeBytes", f.sizeBytes)
                    .put("addedAt", f.addedAt)
                    .put("categoryId", f.categoryId),
            )
        }
        root.put("files", files)
        return root
    }

    fun fromJson(obj: JSONObject): AppData {
        val lang = obj.optString("language", "fa").let { if (it == "en") "en" else "fa" }
        val dark = obj.optBoolean("darkTheme", true)
        val sound = obj.optBoolean("soundEnabled", true)
        var maxId = 0L

        val bd = mutableListOf<String>()
        val bdArr = obj.optJSONArray("brainDump")
        if (bdArr != null) {
            for (i in 0 until bdArr.length()) {
                val line = bdArr.optString(i, "").trim()
                if (line.isNotEmpty()) bd.add(line)
            }
        }

        val projects = mutableListOf<ProjectItem>()
        val projArr = obj.optJSONArray("projects")
        if (projArr != null) {
            for (i in 0 until projArr.length()) {
                val p = projArr.optJSONObject(i) ?: continue
                val id = p.optLong("id", 0L)
                val name = p.optString("name", "").trim()
                if (id <= 0L || name.isEmpty()) continue
                if (id > maxId) maxId = id
                val color = p.optLong("color", 0xFF0E7C6BL).let {
                    if ((it and 0xFF000000L) == 0L) it or 0xFF000000L else it
                }
                projects.add(ProjectItem(id, name, color))
            }
        }

        val tasks = mutableListOf<TaskItem>()
        val taskArr = obj.optJSONArray("tasks")
        if (taskArr != null) {
            for (i in 0 until taskArr.length()) {
                val t = taskArr.optJSONObject(i) ?: continue
                val id = t.optLong("id", 0L)
                val title = t.optString("title", "").trim()
                if (id <= 0L || title.isEmpty()) continue
                if (id > maxId) maxId = id
                val subs = mutableListOf<SubTask>()
                val subArr = t.optJSONArray("subtasks")
                if (subArr != null) {
                    for (j in 0 until subArr.length()) {
                        val s = subArr.optJSONObject(j) ?: continue
                        val sid = s.optLong("id", 0L)
                        val st = s.optString("title", "").trim()
                        if (sid <= 0L || st.isEmpty()) continue
                        if (sid > maxId) maxId = sid
                        subs.add(SubTask(sid, st, s.optBoolean("done", false)))
                    }
                }
                val linked = mutableListOf<Long>()
                val linkArr = t.optJSONArray("linkedFileIds")
                if (linkArr != null) {
                    for (j in 0 until linkArr.length()) {
                        val fid = linkArr.optLong(j, 0L)
                        if (fid > 0L) linked.add(fid)
                    }
                }
                tasks.add(
                    TaskItem(
                        id = id,
                        title = title,
                        description = t.optString("description", ""),
                        dueMillis = t.optLong("due", 0L).coerceAtLeast(0L),
                        priority = t.optInt("priority", 4).coerceIn(1, 4),
                        energy = t.optInt("energy", 2).coerceIn(1, 3),
                        recurrence = t.optInt("recurrence", 0).coerceIn(0, 3),
                        tags = t.optString("tags", ""),
                        durationMin = t.optInt("duration", 0).coerceAtLeast(0),
                        projectId = t.optLong("projectId", 0L).coerceAtLeast(0L),
                        completed = t.optBoolean("completed", false),
                        completedAt = t.optLong("completedAt", 0L).coerceAtLeast(0L),
                        createdAt = t.optLong("createdAt", System.currentTimeMillis()),
                        subtasks = subs,
                        linkedFileIds = linked.distinct(),
                    ),
                )
            }
        }

        val cats = mutableListOf<FileCategory>()
        val catArr = obj.optJSONArray("fileCategories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                val id = c.optLong("id", 0L)
                val name = c.optString("name", "").trim()
                if (id <= 0L || name.isEmpty()) continue
                if (id > maxId) maxId = id
                val color = c.optLong("color", 0xFF0E7C6BL).let {
                    if ((it and 0xFF000000L) == 0L) it or 0xFF000000L else it
                }
                cats.add(FileCategory(id, name, color))
            }
        }

        val files = mutableListOf<StoredFile>()
        val fileArr = obj.optJSONArray("files")
        if (fileArr != null) {
            for (i in 0 until fileArr.length()) {
                val f = fileArr.optJSONObject(i) ?: continue
                val id = f.optLong("id", 0L)
                val name = f.optString("name", "").trim()
                val stored = sanitizeStoredName(f.optString("storedName", ""))
                if (id <= 0L || name.isEmpty() || stored.isEmpty()) continue
                if (id > maxId) maxId = id
                files.add(
                    StoredFile(
                        id = id,
                        name = name,
                        storedName = stored,
                        mimeType = f.optString("mimeType", ""),
                        sizeBytes = f.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        addedAt = f.optLong("addedAt", System.currentTimeMillis()),
                        categoryId = f.optLong("categoryId", 0L).coerceAtLeast(0L),
                    ),
                )
            }
        }

        val nextId = maxOf(obj.optLong("nextId", 100L), maxId + 1L)
        return AppData(
            language = lang,
            darkTheme = dark,
            soundEnabled = sound,
            nextId = nextId,
            projects = projects,
            tasks = tasks,
            brainDump = bd,
            fileCategories = cats,
            files = files,
        )
    }

    fun exportJson(data: AppData): String = toJson(data).toString(2)

    fun importJson(text: String): AppData? {
        if (text.length > MAX_IMPORT_BYTES) return null
        return runCatching {
            val obj = JSONObject(text)
            if (!obj.has("tasks") && !obj.has("projects") && !obj.has("files")) {
                return@runCatching null
            }
            fromJson(obj)
        }.getOrNull()
    }

    fun load(context: Context): AppData {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) {
            val seeded = seed()
            save(context, seeded)
            return seeded
        }
        return runCatching {
            fromJson(JSONObject(file.readText(Charsets.UTF_8)))
        }.getOrElse {
            runCatching {
                file.copyTo(File(context.filesDir, "auratask.json.bak-${System.currentTimeMillis()}"), overwrite = true)
            }
            seed()
        }
    }

    fun save(context: Context, data: AppData) {
        runCatching {
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val target = File(context.filesDir, FILE_NAME)
            tmp.writeText(toJson(data).toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
