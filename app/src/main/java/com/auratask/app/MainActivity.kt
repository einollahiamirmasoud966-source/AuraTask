package com.auratask.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class View { TODAY, INBOX, UPCOMING, PROJECTS, MORE, FILES, MATRIX, COMPLETED, STATS }
enum class Filter { ALL, LOW_ENERGY, P1, TWO_MIN }

val Emerald = Color(0xFF2FA36B)
val Amber = Color(0xFFD97706)
val RedP = Color(0xFFD64545)
val BlueP = Color(0xFF2E7FC2)

fun priorityColor(priority: Int): Color = when (priority) {
    1 -> RedP
    2 -> Amber
    3 -> BlueP
    else -> Color(0xFF8A9A90)
}

@Composable
fun auraFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AuraApp()
        }
    }
}

@Composable
fun AuraApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf(Store.load(context)) }
    val isPersian = data.language != "en"
    val s = if (isPersian) StringsFa else StringsEn

    // Keep system status/nav icons readable in both light & dark themes
    SideEffect {
        val activity = context as? ComponentActivity ?: return@SideEffect
        activity.enableEdgeToEdge(
            statusBarStyle = if (data.darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (data.darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
        )
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !data.darkTheme
            isAppearanceLightNavigationBars = !data.darkTheme
        }
    }

    val mutate: ((AppData) -> AppData) -> Unit = { transform ->
        val next = transform(data)
        data = next
        scope.launch(Dispatchers.IO) {
            Store.save(context, next)
            Reminders.scheduleAll(context, next)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val hasFuture = data.tasks.any { !it.completed && it.dueMillis > System.currentTimeMillis() }
        if (hasFuture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        withContext(Dispatchers.IO) { Reminders.scheduleAll(context, data) }
    }

    AuraTheme(darkTheme = data.darkTheme, isPersian = isPersian) {
        AppShell(data = data, s = s, isPersian = isPersian, mutate = mutate)
    }
}

@Composable
private fun AppShell(
    data: AppData,
    s: S,
    isPersian: Boolean,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }

    var view by remember { mutableStateOf(View.TODAY) }
    var selectedProjectId by remember { mutableLongStateOf(0L) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterOpen by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(Filter.ALL) }

    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showNewTask by remember { mutableStateOf(false) }
    var focusTask by remember { mutableStateOf<TaskItem?>(null) }
    var showBrainDump by remember { mutableStateOf(false) }
    var showWindDown by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNewProject by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var deletingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var viewingFileFromTask by remember { mutableStateOf<Pair<StoredFile, File>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(Store.exportJson(data).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHost.showSnackbar(s.done) }
            }.onFailure {
                scope.launch { snackbarHost.showSnackbar(s.importFail) }
            }
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHost.showSnackbar(msg) }
    }

    // Proper Back button handling inside sub-views
    BackHandler(enabled = view in setOf(View.FILES, View.MATRIX, View.COMPLETED, View.STATS) || (view == View.PROJECTS && selectedProjectId != 0L)) {
        when {
            view == View.PROJECTS && selectedProjectId != 0L -> selectedProjectId = 0L
            view in setOf(View.FILES, View.MATRIX, View.COMPLETED, View.STATS) -> view = View.MORE
        }
    }

    // Refresh current day/time whenever app resumes so overnight sessions stay accurate
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                now = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val normQ = remember(searchQuery) { normalizeSearch(searchQuery) }

    val matchesSearchFilter: (TaskItem) -> Boolean = { t ->
        val qOk = normQ.isEmpty() ||
            normalizeSearch(t.title).contains(normQ) ||
            normalizeSearch(t.description).contains(normQ) ||
            normalizeSearch(t.tags).contains(normQ)
        val fOk = when (filter) {
            Filter.ALL -> true
            Filter.LOW_ENERGY -> t.energy == 1
            Filter.P1 -> t.priority == 1
            Filter.TWO_MIN -> t.durationMin in 1..2
        }
        qOk && fOk
    }

    val toggleComplete: (TaskItem) -> Unit = { task ->
        val nowTs = System.currentTimeMillis()
        if (!task.completed) {
            Feedback.complete(context, data.soundEnabled)
            mutate { cur ->
                val updated = cur.tasks.map {
                    if (it.id == task.id) it.copy(completed = true, completedAt = nowTs) else it
                }
                if (task.recurrence > 0) {
                    val nextDue = nextRecurrenceDue(task, nowTs)
                    val (newId, nextData) = cur.nextIdPair()
                    val spawned = task.copy(
                        id = newId,
                        dueMillis = nextDue,
                        completed = false,
                        completedAt = 0L,
                        createdAt = nowTs,
                        subtasks = task.subtasks.mapIndexed { idx, st -> st.copy(id = newId + idx + 1, done = false) },
                    )
                    nextData.copy(nextId = newId + task.subtasks.size + 1, tasks = updated + spawned)
                } else {
                    cur.copy(tasks = updated)
                }
            }
            scope.launch {
                val res = snackbarHost.showSnackbar(s.done, actionLabel = s.undo, duration = SnackbarDuration.Short)
                if (res == SnackbarResult.ActionPerformed) {
                    mutate { cur ->
                        val dup = findSpawnedDuplicate(cur.tasks, task)
                        cur.copy(
                            tasks = cur.tasks
                                .filterNot { dup != null && it.id == dup.id }
                                .map { if (it.id == task.id) it.copy(completed = false, completedAt = 0L) else it },
                        )
                    }
                }
            }
        } else {
            mutate { cur ->
                val dup = findSpawnedDuplicate(cur.tasks, task)
                cur.copy(
                    tasks = cur.tasks
                        .filterNot { dup != null && it.id == dup.id }
                        .map { if (it.id == task.id) it.copy(completed = false, completedAt = 0L) else it },
                )
            }
        }
    }

    val deleteTask: (TaskItem) -> Unit = { task ->
        mutate { cur -> cur.copy(tasks = cur.tasks.filterNot { it.id == task.id }) }
        scope.launch {
            val res = snackbarHost.showSnackbar(s.taskDeleted, actionLabel = s.undo, duration = SnackbarDuration.Short)
            if (res == SnackbarResult.ActionPerformed) {
                mutate { cur -> cur.copy(tasks = listOf(task) + cur.tasks) }
            }
        }
    }

    val openTaskFile: (StoredFile) -> Unit = { sf ->
        val disk = storedFileOnDisk(context, sf)
        if (disk == null) showMessage(s.fileMissing)
        else if (hasBuiltInReader(sf)) viewingFileFromTask = sf to disk
        else openStoredFileExternal(context, sf, s, showMessage)
    }

    val todayCount = remember(data.tasks) {
        data.tasks.count { !it.completed && it.dueMillis > 0L && (isSameDay(it.dueMillis, now) || it.dueMillis < now) }
    }
    val inboxCount = remember(data.tasks) {
        data.tasks.count { !it.completed && it.projectId == 0L && it.dueMillis == 0L }
    }

    val screenTitle = when (view) {
        View.TODAY -> s.today
        View.INBOX -> s.inbox
        View.UPCOMING -> s.upcoming
        View.PROJECTS -> if (selectedProjectId != 0L) {
            data.projects.firstOrNull { it.id == selectedProjectId }?.name ?: s.projects
        } else s.projects
        View.MORE -> s.more
        View.FILES -> s.files
        View.MATRIX -> s.matrix
        View.COMPLETED -> s.completed
        View.STATS -> s.stats
    }

    val isSubView = view in setOf(View.FILES, View.MATRIX, View.COMPLETED, View.STATS)
    val navHighlightView = if (isSubView) View.MORE else view

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(auraBackgroundBrush()),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHost) },
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (isSubView || (view == View.PROJECTS && selectedProjectId != 0L)) {
                            IconButton(
                                onClick = {
                                    if (view == View.PROJECTS) selectedProjectId = 0L else view = View.MORE
                                },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            }
                        }
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (view != View.FILES && view != View.MORE && view != View.STATS) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeaderIconButton(Icons.Filled.Search, s.search) { searchOpen = !searchOpen }
                            Box {
                                HeaderIconButton(
                                    Icons.Filled.Tune,
                                    s.filters,
                                    active = filter != Filter.ALL,
                                ) { filterOpen = true }
                                DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
                                    listOf(
                                        Filter.ALL to s.all,
                                        Filter.LOW_ENERGY to s.energyLow,
                                        Filter.P1 to "P1",
                                        Filter.TWO_MIN to s.twoMinute,
                                    ).forEach { (f, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            leadingIcon = { if (filter == f) Icon(Icons.Filled.Check, null) },
                                            onClick = { filter = f; filterOpen = false },
                                        )
                                    }
                                }
                            }
                            HeaderIconButton(Icons.Filled.Lightbulb, s.brainDump) { showBrainDump = true }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavItem(navHighlightView == View.TODAY, Icons.Outlined.Today, Icons.Filled.Today, s.today, todayCount) {
                            view = View.TODAY
                        }
                        NavItem(navHighlightView == View.INBOX, Icons.Outlined.Inbox, Icons.Filled.Inbox, s.inboxShort, inboxCount) {
                            view = View.INBOX
                        }
                        NavItem(navHighlightView == View.UPCOMING, Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth, s.upcoming, 0) {
                            view = View.UPCOMING
                        }
                        NavItem(navHighlightView == View.PROJECTS, Icons.Outlined.Folder, Icons.Filled.Folder, s.projects, 0) {
                            selectedProjectId = 0L
                            view = View.PROJECTS
                        }
                        NavItem(navHighlightView == View.MORE, Icons.Outlined.Dashboard, Icons.Filled.Dashboard, s.more, 0) {
                            view = View.MORE
                        }
                    }
                }
            },
            floatingActionButton = {
                when {
                    view == View.PROJECTS && selectedProjectId == 0L -> {
                        ExtendedFloatingActionButton(
                            onClick = { showNewProject = true },
                            icon = { Icon(Icons.Filled.Add, null) },
                            text = { Text(s.newProject) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    view in setOf(View.TODAY, View.INBOX, View.UPCOMING) || (view == View.PROJECTS && selectedProjectId != 0L) -> {
                        ExtendedFloatingActionButton(
                            onClick = { showNewTask = true },
                            icon = { Icon(Icons.Filled.Add, null) },
                            text = { Text(s.newTask) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                AnimatedVisibility(visible = searchOpen && view != View.FILES && view != View.MORE && view != View.STATS) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(s.search) },
                        leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; searchOpen = false }) {
                                Icon(Icons.Filled.Close, null, modifier = Modifier.size(18.dp))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = auraFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }

                when (view) {
                    View.TODAY -> {
                        val todayTasks = data.tasks
                            .filter { !it.completed && it.dueMillis > 0L && (isSameDay(it.dueMillis, now) || it.dueMillis < now) }
                            .filter(matchesSearchFilter)
                            .sortedWith(compareBy<TaskItem> { it.priority }.thenBy { it.dueMillis })

                        val todayCompleted = data.tasks
                            .filter { it.completed && it.completedAt > 0L && isSameDay(it.completedAt, now) }
                            .filter(matchesSearchFilter)
                            .sortedByDescending { it.completedAt }

                        val (doneToday, totalToday) = todayProgress(data.tasks, now)

                        TaskListView(
                            headerContent = {
                                TodayHero(
                                    done = doneToday,
                                    total = totalToday,
                                    s = s,
                                    isPersian = isPersian,
                                    onWindDown = { showWindDown = true },
                                    onStats = { view = View.STATS },
                                )
                                Spacer(Modifier.height(10.dp))
                                QuickAdd(s = s) { raw ->
                                    val parsed = parseQuickAdd(raw)
                                    if (parsed.title.isNotEmpty()) {
                                        val due = if (parsed.dueMillis > 0L) parsed.dueMillis else Store.at(System.currentTimeMillis(), 18, 0, 0)
                                        mutate { cur ->
                                            val (id, next) = cur.nextIdPair()
                                            next.copy(
                                                tasks = listOf(
                                                    TaskItem(id = id, title = parsed.title, dueMillis = due, priority = parsed.priority),
                                                ) + next.tasks,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    EnergyChip(filter == Filter.ALL, s.all, null) { filter = Filter.ALL }
                                    EnergyChip(filter == Filter.LOW_ENERGY, s.energyLow, Icons.Outlined.Battery2Bar) {
                                        filter = if (filter == Filter.LOW_ENERGY) Filter.ALL else Filter.LOW_ENERGY
                                    }
                                    EnergyChip(filter == Filter.P1, "P1", Icons.Filled.Whatshot) {
                                        filter = if (filter == Filter.P1) Filter.ALL else Filter.P1
                                    }
                                    EnergyChip(filter == Filter.TWO_MIN, s.twoMinute, Icons.Filled.Bolt) {
                                        filter = if (filter == Filter.TWO_MIN) Filter.ALL else Filter.TWO_MIN
                                    }
                                }
                            },
                            tasks = todayTasks,
                            completedTasks = todayCompleted,
                            emptyText = s.emptyToday,
                            data = data,
                            s = s,
                            isPersian = isPersian,
                            onToggle = toggleComplete,
                            onDelete = deleteTask,
                            onEdit = { editingTask = it },
                            onFocus = { focusTask = it },
                            onOpenFile = openTaskFile,
                            mutate = mutate,
                        )
                    }

                    View.INBOX -> {
                        val inboxTasks = data.tasks
                            .filter { !it.completed && it.projectId == 0L && it.dueMillis == 0L }
                            .filter(matchesSearchFilter)
                            .sortedByDescending { it.createdAt }
                        val inboxCompleted = data.tasks
                            .filter { it.completed && it.projectId == 0L && it.dueMillis == 0L }
                            .filter(matchesSearchFilter)
                            .sortedByDescending { it.completedAt }
                        TaskListView(
                            headerContent = {
                                QuickAdd(s = s) { raw ->
                                    val parsed = parseQuickAdd(raw)
                                    if (parsed.title.isNotEmpty()) {
                                        mutate { cur ->
                                            val (id, next) = cur.nextIdPair()
                                            next.copy(
                                                tasks = listOf(
                                                    TaskItem(id = id, title = parsed.title, dueMillis = parsed.dueMillis, priority = parsed.priority),
                                                ) + next.tasks,
                                            )
                                        }
                                    }
                                }
                            },
                            tasks = inboxTasks,
                            completedTasks = inboxCompleted,
                            emptyText = s.emptyInbox,
                            data = data,
                            s = s,
                            isPersian = isPersian,
                            onToggle = toggleComplete,
                            onDelete = deleteTask,
                            onEdit = { editingTask = it },
                            onFocus = { focusTask = it },
                            onOpenFile = openTaskFile,
                            mutate = mutate,
                        )
                    }

                    View.UPCOMING -> {
                        UpcomingView(
                            tasks = data.tasks.filter { !it.completed }.filter(matchesSearchFilter),
                            data = data,
                            s = s,
                            isPersian = isPersian,
                            onToggle = toggleComplete,
                            onDelete = deleteTask,
                            onEdit = { editingTask = it },
                            onFocus = { focusTask = it },
                            onOpenFile = openTaskFile,
                            mutate = mutate,
                        )
                    }

                    View.PROJECTS -> {
                        ProjectsView(
                            selectedProjectId = selectedProjectId,
                            data = data,
                            query = normQ,
                            filterFn = matchesSearchFilter,
                            s = s,
                            isPersian = isPersian,
                            onSelectProject = { selectedProjectId = it },
                            onEditProject = { editingProject = it },
                            onToggle = toggleComplete,
                            onDelete = deleteTask,
                            onEditTask = { editingTask = it },
                            onFocus = { focusTask = it },
                            onOpenFile = openTaskFile,
                            mutate = mutate,
                        )
                    }

                    View.MORE -> MoreView(
                        s = s,
                        onFiles = { view = View.FILES },
                        onStats = { view = View.STATS },
                        onMatrix = { view = View.MATRIX },
                        onCompleted = { view = View.COMPLETED },
                        onBrainDump = { showBrainDump = true },
                        onSettings = { showSettings = true },
                    )

                    View.STATS -> StatsView(
                        data = data,
                        now = now,
                        s = s,
                        isPersian = isPersian,
                    )

                    View.FILES -> FilesView(
                        data = data,
                        s = s,
                        isPersian = isPersian,
                        mutate = mutate,
                        onMessage = showMessage,
                    )

                    View.MATRIX -> MatrixView(
                        tasks = data.tasks.filter { !it.completed }.filter(matchesSearchFilter),
                        s = s,
                        isPersian = isPersian,
                        onToggle = toggleComplete,
                        onEdit = { editingTask = it },
                    )

                    View.COMPLETED -> {
                        val visibleCompleted = data.tasks.filter { it.completed }.filter(matchesSearchFilter)
                        CompletedView(
                            tasks = visibleCompleted,
                            data = data,
                            s = s,
                            isPersian = isPersian,
                            onRestore = toggleComplete,
                            onDelete = deleteTask,
                            onClearVisible = {
                                val idsToRemove = visibleCompleted.map { it.id }.toSet()
                                val backup = visibleCompleted
                                mutate { cur -> cur.copy(tasks = cur.tasks.filterNot { it.id in idsToRemove }) }
                                scope.launch {
                                    val res = snackbarHost.showSnackbar(s.completedCleared, actionLabel = s.undo)
                                    if (res == SnackbarResult.ActionPerformed) {
                                        mutate { cur -> cur.copy(tasks = cur.tasks + backup) }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // ---- Dialogs ----
    if (showNewTask) {
        TaskEditorDialog(
            initial = null,
            defaultProjectId = if (view == View.PROJECTS) selectedProjectId else 0L,
            data = data,
            s = s,
            isPersian = isPersian,
            onDismiss = { showNewTask = false },
            onSave = { task ->
                mutate { cur ->
                    val (id, next) = cur.nextIdPair()
                    next.copy(tasks = listOf(task.copy(id = id, createdAt = System.currentTimeMillis())) + next.tasks)
                }
                showNewTask = false
            },
            onDelete = null,
        )
    }

    editingTask?.let { task ->
        TaskEditorDialog(
            initial = task,
            defaultProjectId = task.projectId,
            data = data,
            s = s,
            isPersian = isPersian,
            onDismiss = { editingTask = null },
            onSave = { updated ->
                mutate { cur -> cur.copy(tasks = cur.tasks.map { if (it.id == task.id) updated else it }) }
                editingTask = null
            },
            onDelete = {
                editingTask = null
                deleteTask(task)
            },
        )
    }

    focusTask?.let { ft ->
        val live = data.tasks.firstOrNull { it.id == ft.id } ?: ft
        val liveAttached = live.linkedFileIds.mapNotNull { fid -> data.files.firstOrNull { it.id == fid } }
        FocusDialog(
            task = live,
            attachedFiles = liveAttached,
            s = s,
            isPersian = isPersian,
            soundEnabled = data.soundEnabled,
            onDismiss = { focusTask = null },
            onToggleSubtask = { subId ->
                mutate { cur ->
                    cur.copy(tasks = cur.tasks.map { t ->
                        if (t.id == live.id) {
                            t.copy(subtasks = t.subtasks.map { st -> if (st.id == subId) st.copy(done = !st.done) else st })
                        } else t
                    })
                }
            },
            onOpenFile = openTaskFile,
            onComplete = { toggleComplete(live) },
        )
    }

    if (showBrainDump) {
        BrainDumpDialog(
            items = data.brainDump,
            s = s,
            onDismiss = { showBrainDump = false },
            onAddLines = { lines -> mutate { cur -> cur.copy(brainDump = lines + cur.brainDump) } },
            onConvert = { idx ->
                val text = data.brainDump.getOrNull(idx) ?: return@BrainDumpDialog
                mutate { cur ->
                    val (id, next) = cur.nextIdPair()
                    next.copy(
                        brainDump = next.brainDump.filterIndexed { i, _ -> i != idx },
                        tasks = listOf(TaskItem(id = id, title = text)) + next.tasks,
                    )
                }
            },
            onDelete = { idx ->
                mutate { cur -> cur.copy(brainDump = cur.brainDump.filterIndexed { i, _ -> i != idx }) }
            },
        )
    }

    if (showWindDown) {
        val rem = data.tasks.filter { !it.completed && it.dueMillis > 0L && (isSameDay(it.dueMillis, now) || it.dueMillis < now) }
        WindDownDialog(
            remaining = rem,
            s = s,
            onDismiss = { showWindDown = false },
            onComplete = toggleComplete,
            onMoveTomorrow = { t ->
                mutate { cur ->
                    cur.copy(tasks = cur.tasks.map { if (it.id == t.id) it.copy(dueMillis = moveToTomorrowDue(it.dueMillis)) else it })
                }
            },
            onMoveAllTomorrow = {
                val ids = rem.map { it.id }.toSet()
                mutate { cur ->
                    cur.copy(tasks = cur.tasks.map { if (it.id in ids) it.copy(dueMillis = moveToTomorrowDue(it.dueMillis)) else it })
                }
                showWindDown = false
            },
            onDelete = deleteTask,
        )
    }

    if (showSettings) {
        SettingsDialog(
            data = data,
            s = s,
            onDismiss = { showSettings = false },
            onUpdatePrefs = { lang, dark, sound ->
                mutate { cur -> cur.copy(language = lang, darkTheme = dark, soundEnabled = sound) }
            },
            onExportJson = {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Calendar.getInstance().time)
                exportLauncher.launch("auratask-backup-$stamp.json")
            },
            onImportJson = { raw ->
                val imported = Store.importJson(raw)
                if (imported != null) {
                    mutate { imported }
                    showMessage(s.importOk)
                } else {
                    showMessage(s.importFail)
                }
            },
        )
    }

    if (showNewProject) {
        ProjectEditorDialog(
            initial = null,
            s = s,
            onDismiss = { showNewProject = false },
            onSave = { name, color ->
                mutate { cur ->
                    val (id, next) = cur.nextIdPair()
                    next.copy(projects = next.projects + ProjectItem(id, name, color))
                }
                showNewProject = false
            },
        )
    }

    editingProject?.let { p ->
        ProjectEditorDialog(
            initial = p,
            s = s,
            onDismiss = { editingProject = null },
            onSave = { name, color ->
                mutate { cur -> cur.copy(projects = cur.projects.map { if (it.id == p.id) it.copy(name = name, colorArgb = color) else it }) }
                editingProject = null
            },
            onDelete = {
                editingProject = null
                deletingProject = p
            },
        )
    }

    deletingProject?.let { p ->
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            title = { Text(s.deleteProjectTitle) },
            text = { Text(s.deleteProjectWarn) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RedP),
                    onClick = {
                        mutate { cur ->
                            cur.copy(
                                projects = cur.projects.filterNot { it.id == p.id },
                                tasks = cur.tasks.map { if (it.projectId == p.id) it.copy(projectId = 0L) else it },
                            )
                        }
                        if (selectedProjectId == p.id) selectedProjectId = 0L
                        deletingProject = null
                    },
                ) { Text(s.delete) }
            },
            dismissButton = { TextButton(onClick = { deletingProject = null }) { Text(s.cancel) } },
        )
    }

    viewingFileFromTask?.let { (sf, disk) ->
        DocumentViewerDialog(
            storedFile = sf,
            diskFile = disk,
            s = s,
            isPersian = isPersian,
            onDismiss = { viewingFileFromTask = null },
            onOpenExternal = { openStoredFileExternal(context, sf, s, showMessage) },
            onShare = { shareStoredFile(context, sf, s, showMessage) },
        )
    }
}

// ==================== Components ====================

@Composable
private fun HeaderIconButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RowScope.NavItem(
    selected: Boolean,
    outlinedIcon: ImageVector,
    filledIcon: ImageVector,
    label: String,
    badge: Int,
    onClick: () -> Unit,
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Icon(if (selected) filledIcon else outlinedIcon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
            if (badge > 0) {
                Surface(
                    shape = CircleShape,
                    color = Aura.Amber,
                    modifier = Modifier.offset(x = (-2).dp, y = (-2).dp),
                ) {
                    Text(
                        badge.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TodayHero(
    done: Int,
    total: Int,
    s: S,
    isPersian: Boolean,
    onWindDown: () -> Unit,
    onStats: () -> Unit = {},
) {
    val cal = Calendar.getInstance()
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 5 -> if (isPersian) "شب بخیر" else "Good night"
        hour < 12 -> if (isPersian) "صبح بخیر" else "Good morning"
        hour < 18 -> if (isPersian) "روز بخیر" else "Good afternoon"
        else -> if (isPersian) "عصر بخیر" else "Good evening"
    }
    val dateLabel = if (isPersian) {
        Jalali.formatFullFa(cal.timeInMillis)
    } else {
        SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(cal.time)
    }
    val ratio = if (total > 0) done.toFloat() / total.toFloat() else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(auraHeaderBrush())
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(greeting, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(dateLabel, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onStats)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.progressToday, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f))
                    Text("${num(done, isPersian)} / ${num(total, isPersian)}", style = MaterialTheme.typography.labelMedium, color = Aura.AmberSoft)
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    color = Aura.AmberSoft,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                )
            }

            // Evening Wind-Down row (v1.4 fix: weight + single line so text never squeezes letter-by-letter)
            Surface(
                onClick = onWindDown,
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.14f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Nightlight, null, tint = Aura.AmberSoft, modifier = Modifier.size(18.dp))
                    Text(
                        text = s.windDown,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickAdd(s: S, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(s.quickAdd, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = auraFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
            if (text.isNotBlank()) { onAdd(text); text = "" }
        }),
        trailingIcon = {
            FilledIconButton(
                onClick = { if (text.isNotBlank()) { onAdd(text); text = "" } },
                enabled = text.isNotBlank(),
                modifier = Modifier.size(34.dp),
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = s.add, modifier = Modifier.size(18.dp))
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EnergyChip(selected: Boolean, label: String, icon: ImageVector?, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = if (icon != null) ({ Icon(icon, null, modifier = Modifier.size(16.dp)) }) else null,
        label = { Text(label, maxLines = 1) },
    )
}

@Composable
fun MetaChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector = Icons.Filled.Spa,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, shape = RoundedCornerShape(16.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
private fun TaskListView(
    headerContent: @Composable ColumnScope.() -> Unit,
    tasks: List<TaskItem>,
    completedTasks: List<TaskItem> = emptyList(),
    emptyText: String,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onFocus: (TaskItem) -> Unit,
    onOpenFile: (StoredFile) -> Unit,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Column { headerContent() } }
        if (tasks.isEmpty()) {
            item { EmptyState(text = emptyText) }
        } else {
            items(tasks, key = { it.id }) { task ->
                SwipeTaskRow(
                    task = task,
                    data = data,
                    s = s,
                    isPersian = isPersian,
                    onToggle = { onToggle(task) },
                    onDelete = { onDelete(task) },
                    onEdit = { onEdit(task) },
                    onFocus = { onFocus(task) },
                    onOpenFile = onOpenFile,
                    mutate = mutate,
                )
            }
        }
        if (completedTasks.isNotEmpty()) {
            item(key = "completed_header") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    SectionHeader(s.completed, completedTasks.size, Emerald, isPersian)
                }
            }
            items(completedTasks, key = { "done_${it.id}" }) { task ->
                SwipeTaskRow(
                    task = task,
                    data = data,
                    s = s,
                    isPersian = isPersian,
                    onToggle = { onToggle(task) },
                    onDelete = { onDelete(task) },
                    onEdit = { onEdit(task) },
                    onFocus = { onFocus(task) },
                    onOpenFile = onOpenFile,
                    mutate = mutate,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTaskRow(
    task: TaskItem,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onFocus: () -> Unit,
    onOpenFile: (StoredFile) -> Unit,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { onToggle(); false }
                SwipeToDismissBoxValue.EndToStart -> { onDelete(); false }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val target = state.targetValue
            // v1.4 fix: keep background completely transparent when card is settled so icons never bleed through!
            if (target == SwipeToDismissBoxValue.Settled) {
                Spacer(Modifier.fillMaxSize())
            } else {
                val isComplete = target == SwipeToDismissBoxValue.StartToEnd
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isComplete) Emerald.copy(alpha = 0.22f) else RedP.copy(alpha = 0.22f))
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (isComplete) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Icon(
                        when {
                            !isComplete -> Icons.Filled.Delete
                            task.completed -> Icons.Filled.Restore
                            else -> Icons.Filled.Check
                        },
                        contentDescription = null,
                        tint = if (isComplete) Emerald else RedP,
                    )
                }
            }
        },
    ) {
        TaskRow(task, data, s, isPersian, onToggle, onDelete, onEdit, onFocus, onOpenFile, mutate)
    }
}

@Composable
private fun TaskRow(
    task: TaskItem,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onFocus: () -> Unit,
    onOpenFile: (StoredFile) -> Unit,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    var expanded by remember(task.id) { mutableStateOf(false) }
    var visualDone by remember(task.id, task.completed) { mutableStateOf(task.completed) }
    var pendingToggle by remember(task.id, task.completed) { mutableStateOf(false) }
    val checkScale by animateFloatAsState(if (visualDone) 1.08f else 1f, tween(180), label = "check")
    val scope = rememberCoroutineScope()

    val overdue = isOverdue(task)
    val pColor = priorityColor(task.priority)
    val proj = data.projects.firstOrNull { it.id == task.projectId }
    val attachedFiles = task.linkedFileIds.mapNotNull { fid -> data.files.firstOrNull { it.id == fid } }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                visualDone -> Emerald.copy(alpha = 0.35f)
                overdue -> RedP.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.70f)
            },
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .scale(checkScale)
                        .clip(CircleShape)
                        .background(if (visualDone) Emerald else Color.Transparent)
                        .border(2.dp, if (visualDone) Emerald else pColor, CircleShape)
                        .clickable {
                            if (pendingToggle) return@clickable
                            if (!visualDone && !task.completed) {
                                pendingToggle = true
                                visualDone = true
                                scope.launch {
                                    delay(220L)
                                    onToggle()
                                    pendingToggle = false
                                }
                            } else {
                                onToggle()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (visualDone) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        textDecoration = if (visualDone) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (task.dueMillis > 0L) {
                            Text(
                                formatDue(task.dueMillis, isPersian),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (overdue) RedP else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (task.recurrence > 0) {
                            Icon(Icons.Filled.Repeat, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        }
                        if (task.subtasks.isNotEmpty()) {
                            val d = task.subtasks.count { it.done }
                            Text("${num(d, isPersian)}/${num(task.subtasks.size, isPersian)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (task.durationMin > 0) {
                            Text("${num(task.durationMin, isPersian)} ${s.minutes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (proj != null) {
                            MetaChip(proj.name, Color(proj.colorArgb))
                        }
                        if (attachedFiles.isNotEmpty()) {
                            MetaChip("${num(attachedFiles.size, isPersian)} ${s.filesCount}", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = s.details,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp, start = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (task.description.isNotBlank()) {
                        Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    task.subtasks.forEach { sub ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                mutate { cur ->
                                    cur.copy(tasks = cur.tasks.map { t ->
                                        if (t.id == task.id) t.copy(subtasks = t.subtasks.map { if (it.id == sub.id) it.copy(done = !it.done) else it }) else t
                                    })
                                }
                            },
                        ) {
                            Checkbox(
                                checked = sub.done,
                                onCheckedChange = {
                                    mutate { cur ->
                                        cur.copy(tasks = cur.tasks.map { t ->
                                            if (t.id == task.id) t.copy(subtasks = t.subtasks.map { if (it.id == sub.id) it.copy(done = !it.done) else it }) else t
                                        })
                                    }
                                },
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(sub.title, style = MaterialTheme.typography.bodySmall, textDecoration = if (sub.done) TextDecoration.LineThrough else null)
                        }
                    }
                    if (attachedFiles.isNotEmpty()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            attachedFiles.forEach { sf ->
                                AssistChip(
                                    onClick = { onOpenFile(sf) },
                                    leadingIcon = { Icon(kindIcon(fileKind(sf.name, sf.mimeType)), null, tint = kindColor(fileKind(sf.name, sf.mimeType)), modifier = Modifier.size(16.dp)) },
                                    label = { Text(sf.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = onFocus, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Icon(Icons.Filled.Timer, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.focus)
                        }
                        OutlinedButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Icon(Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.edit)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = s.delete, tint = RedP)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, color: Color, isPersian: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = color)
        MetaChip(num(count, isPersian), color)
    }
}

@Composable
private fun UpcomingView(
    tasks: List<TaskItem>,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onFocus: (TaskItem) -> Unit,
    onOpenFile: (StoredFile) -> Unit,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    val grouped = remember(tasks) { tasks.groupBy { upcomingGroup(it) } }
    val order = listOf(
        UpcomingGroup.OVERDUE to (s.overdue to RedP),
        UpcomingGroup.TODAY to (s.today to MaterialTheme.colorScheme.primary),
        UpcomingGroup.TOMORROW to (s.tomorrow to Amber),
        UpcomingGroup.THIS_WEEK to (s.thisWeek to BlueP),
        UpcomingGroup.LATER to (s.later to Aura.Sage),
        UpcomingGroup.NO_DATE to (s.noDate to Color(0xFF8A9A90)),
    )
    if (tasks.isEmpty()) {
        EmptyState(text = s.emptyUpcoming)
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            order.forEach { (g, meta) ->
                val list = grouped[g].orEmpty().sortedBy { if (it.dueMillis > 0L) it.dueMillis else Long.MAX_VALUE }
                if (list.isNotEmpty()) {
                    item { SectionHeader(meta.first, list.size, meta.second, isPersian) }
                    items(list, key = { it.id }) { t ->
                        SwipeTaskRow(t, data, s, isPersian, { onToggle(t) }, { onDelete(t) }, { onEdit(t) }, { onFocus(t) }, onOpenFile, mutate)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsView(
    selectedProjectId: Long,
    data: AppData,
    query: String,
    filterFn: (TaskItem) -> Boolean,
    s: S,
    isPersian: Boolean,
    onSelectProject: (Long) -> Unit,
    onEditProject: (ProjectItem) -> Unit,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onFocus: (TaskItem) -> Unit,
    onOpenFile: (StoredFile) -> Unit,
    mutate: ((AppData) -> AppData) -> Unit,
) {
    if (selectedProjectId == 0L) {
        val visibleProjects = data.projects.filter { query.isEmpty() || normalizeSearch(it.name).contains(query) }
        if (visibleProjects.isEmpty()) {
            EmptyState(icon = Icons.Filled.Folder, text = s.emptyGeneric)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleProjects, key = { it.id }) { proj ->
                    val openCount = data.tasks.count { !it.completed && it.projectId == proj.id }
                    Card(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { onSelectProject(proj.id) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color(proj.colorArgb).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Folder, null, tint = Color(proj.colorArgb))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, style = MaterialTheme.typography.titleSmall)
                                Text("${num(openCount, isPersian)} ${s.tasksCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onEditProject(proj) }) {
                                Icon(Icons.Filled.Edit, contentDescription = s.editProject, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    } else {
        val projTasks = data.tasks
            .filter { !it.completed && it.projectId == selectedProjectId }
            .filter(filterFn)
            .sortedWith(compareBy<TaskItem> { it.priority }.thenBy { if (it.dueMillis > 0L) it.dueMillis else Long.MAX_VALUE })
        val projCompleted = data.tasks
            .filter { it.completed && it.projectId == selectedProjectId }
            .filter(filterFn)
            .sortedByDescending { it.completedAt }
        TaskListView(
            headerContent = {},
            tasks = projTasks,
            completedTasks = projCompleted,
            emptyText = s.emptyGeneric,
            data = data,
            s = s,
            isPersian = isPersian,
            onToggle = onToggle,
            onDelete = onDelete,
            onEdit = onEditTask,
            onFocus = onFocus,
            onOpenFile = onOpenFile,
            mutate = mutate,
        )
    }
}

@Composable
private fun MoreView(
    s: S,
    onFiles: () -> Unit,
    onStats: () -> Unit,
    onMatrix: () -> Unit,
    onCompleted: () -> Unit,
    onBrainDump: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MoreRow(Icons.Filled.FolderOpen, s.files, "PDF • Word • PowerPoint", Aura.Teal, onFiles)
        MoreRow(Icons.Filled.BarChart, s.stats, s.statsSubtitle, Aura.Amber, onStats)
        MoreRow(Icons.Filled.GridView, s.matrix, "${s.urgent} / ${s.important}", Amber, onMatrix)
        MoreRow(Icons.Filled.CheckCircle, s.completed, "", Emerald, onCompleted)
        MoreRow(Icons.Filled.Lightbulb, s.brainDump, "", BlueP, onBrainDump)
        MoreRow(Icons.Filled.Settings, s.settings, "", Color(0xFF8A9A90), onSettings)
    }
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, subtitle: String, color: Color, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = color) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MatrixView(
    tasks: List<TaskItem>,
    s: S,
    isPersian: Boolean,
    onToggle: (TaskItem) -> Unit,
    onEdit: (TaskItem) -> Unit,
) {
    val quads = remember(tasks) { tasks.groupBy { eisenhowerQuadrant(it) } }
    val defs = listOf(
        Triple(0, s.doFirst, RedP),
        Triple(1, s.schedule, BlueP),
        Triple(2, s.delegate, Amber),
        Triple(3, s.eliminate, Color(0xFF8A9A90)),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(defs, key = { it.first }) { (q, title, color) ->
            val list = quads[q].orEmpty().sortedBy { it.priority }
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                        Text(title, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f))
                        MetaChip(num(list.size, isPersian), color)
                    }
                    if (list.isEmpty()) {
                        Text(s.emptyGeneric, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        list.forEach { t ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onEdit(t) }.padding(vertical = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, color, CircleShape)
                                        .clickable { onToggle(t) },
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedView(
    tasks: List<TaskItem>,
    data: AppData,
    s: S,
    isPersian: Boolean,
    onRestore: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onClearVisible: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val groups = remember(tasks) {
        tasks.sortedByDescending { it.completedAt }.groupBy { t ->
            when {
                isSameDay(t.completedAt, now) -> s.today
                isSameDay(t.completedAt, addDays(now, -1)) -> s.yesterday
                else -> s.earlier
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (tasks.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onClearVisible, colors = ButtonDefaults.textButtonColors(contentColor = RedP)) {
                    Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.clearCompleted)
                }
            }
        }
        if (tasks.isEmpty()) {
            EmptyState(text = s.emptyCompleted)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { (label, list) ->
                    item { SectionHeader(label, list.size, Emerald, isPersian) }
                    items(list, key = { it.id }) { t ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, Emerald.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Emerald)
                                        .clickable { onRestore(t) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = s.restore, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall, textDecoration = TextDecoration.LineThrough, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val proj = data.projects.firstOrNull { it.id == t.projectId }
                                    if (proj != null) Text(proj.name, style = MaterialTheme.typography.bodySmall, color = Color(proj.colorArgb))
                                }
                                IconButton(onClick = { onDelete(t) }) {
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
