package io.github.daveskura.davefiles

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class Drive(val root: File, val label: String, val total: Long, val free: Long)

data class QuickLink(val label: String, val dir: File)

data class Clipboard(val files: List<File>, val isCut: Boolean)

data class Operation(val title: String, val item: String = "", val done: Long = 0, val total: Long = 0)

enum class ViewMode { DETAILS, TILES }

class ExplorerViewModel(private val app: Application) : AndroidViewModel(app) {
    var hasAccess by mutableStateOf(false)
        private set
    var drives by mutableStateOf<List<Drive>>(emptyList())
        private set
    var quickLinks by mutableStateOf<List<QuickLink>>(emptyList())
        private set

    /** The open folder, or null for the "This PC" page. */
    var location by mutableStateOf<File?>(null)
        private set
    var entries by mutableStateOf<List<FileEntry>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var selection by mutableStateOf<Set<File>>(emptySet())
        private set

    /** The active search text, or null when showing a plain folder. */
    var searchQuery by mutableStateOf<String?>(null)
        private set

    var sortKey by mutableStateOf(SortKey.NAME)
        private set
    var sortAscending by mutableStateOf(true)
        private set
    var viewMode by mutableStateOf(ViewMode.DETAILS)
        private set
    var showHidden by mutableStateOf(false)
        private set

    var clipboard by mutableStateOf<Clipboard?>(null)
        private set

    /** Names that already exist where the user is pasting; non-null while the app is asking what to do. */
    var pasteConflicts by mutableStateOf<List<String>?>(null)
        private set
    var operation by mutableStateOf<Operation?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    private var backStack by mutableStateOf<List<File?>>(emptyList())
    private var forwardStack by mutableStateOf<List<File?>>(emptyList())
    val canGoBack get() = backStack.isNotEmpty()
    val canGoForward get() = forwardStack.isNotEmpty()

    private var loadJob: Job? = null

    @Volatile
    private var cancelRequested = false

    private val prefs = app.getSharedPreferences("view", Application.MODE_PRIVATE)

    init {
        sortKey = SortKey.entries.find { it.name == prefs.getString("sortKey", null) } ?: SortKey.NAME
        sortAscending = prefs.getBoolean("sortAscending", true)
        viewMode = ViewMode.entries.find { it.name == prefs.getString("viewMode", null) } ?: ViewMode.DETAILS
        showHidden = prefs.getBoolean("showHidden", false)
    }

    private fun savePrefs() = prefs.edit()
        .putString("sortKey", sortKey.name)
        .putBoolean("sortAscending", sortAscending)
        .putString("viewMode", viewMode.name)
        .putBoolean("showHidden", showHidden)
        .apply()

    /** Called whenever the app comes to the front, since files or permissions may have changed meanwhile. */
    fun onResume() {
        hasAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            app.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        if (hasAccess) refresh()
    }

    private suspend fun loadDrives() {
        val (newDrives, links) = withContext(Dispatchers.IO) { findDrives() to findQuickLinks() }
        drives = newDrives
        quickLinks = links
    }

    private fun findDrives(): List<Drive> {
        val manager = app.getSystemService(StorageManager::class.java)
        val roots = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.storageVolumes.mapNotNull { it.directory }
        } else {
            app.getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/data")) }
        }
        return roots.mapNotNull { root ->
            try {
                val stat = StatFs(root.path)
                val primary = root == Environment.getExternalStorageDirectory()
                val label = if (primary) "Internal storage"
                else manager.getStorageVolume(root)?.getDescription(app) ?: root.name
                Drive(root, label, stat.totalBytes, stat.availableBytes)
            } catch (_: IllegalArgumentException) {
                null // Removed or unreadable volume
            }
        }
    }

    private fun findQuickLinks(): List<QuickLink> = listOf(
        "Downloads" to Environment.DIRECTORY_DOWNLOADS,
        "Documents" to Environment.DIRECTORY_DOCUMENTS,
        "Pictures" to Environment.DIRECTORY_PICTURES,
        "Camera" to Environment.DIRECTORY_DCIM,
        "Music" to Environment.DIRECTORY_MUSIC,
        "Videos" to Environment.DIRECTORY_MOVIES,
    ).map { (label, type) -> QuickLink(label, Environment.getExternalStoragePublicDirectory(type)) }
        .filter { it.dir.isDirectory }

    fun driveOf(file: File): Drive? = drives.find { file == it.root || file.path.startsWith(it.root.path + "/") }

    // --- Navigation ---

    fun navigate(to: File?) {
        if (to == location) {
            if (searchQuery != null) endSearch() else refresh()
            return
        }
        backStack = backStack + location
        forwardStack = emptyList()
        show(to)
    }

    fun back() {
        val to = backStack.lastOrNull()
        if (!canGoBack) return
        backStack = backStack.dropLast(1)
        forwardStack = forwardStack + location
        show(to)
    }

    fun forward() {
        val to = forwardStack.lastOrNull()
        if (!canGoForward) return
        forwardStack = forwardStack.dropLast(1)
        backStack = backStack + location
        show(to)
    }

    /** From a drive's top folder, "up" leads to This PC. */
    fun up() {
        val here = location ?: return
        navigate(if (drives.any { it.root == here }) null else here.parentFile)
    }

    private fun show(to: File?) {
        location = to
        searchQuery = null
        selection = emptySet()
        entries = emptyList()
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        val dir = location
        val query = searchQuery
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                loadDrives()
                val result = if (dir == null) emptyList() else withContext(Dispatchers.IO) {
                    val found = if (query == null) FileOps.list(dir, showHidden)
                    else FileOps.search(dir, query, showHidden, SEARCH_LIMIT) { ensureActive() }
                    FileOps.sort(found, sortKey, sortAscending)
                }
                entries = result
                val present = result.mapTo(HashSet()) { it.file }
                selection = selection.filterTo(LinkedHashSet()) { it in present }
                if (query != null && result.size == SEARCH_LIMIT) message = "Showing the first $SEARCH_LIMIT matches"
            } catch (e: IOException) {
                entries = emptyList()
                selection = emptySet()
                error = e.message
            } finally {
                // A cancelled load has already been replaced by a newer one that owns this flag.
                if (isActive) loading = false
            }
        }
    }

    fun search(query: String) {
        if (location == null || query.isBlank()) return
        searchQuery = query.trim()
        selection = emptySet()
        entries = emptyList()
        refresh()
    }

    fun endSearch() {
        if (searchQuery == null) return
        show(location)
    }

    // --- View options ---

    fun sortBy(key: SortKey) {
        if (key == sortKey) sortAscending = !sortAscending
        else {
            sortKey = key
            sortAscending = true
        }
        entries = FileOps.sort(entries, sortKey, sortAscending)
        savePrefs()
    }

    fun changeViewMode(mode: ViewMode) {
        viewMode = mode
        savePrefs()
    }

    fun toggleHidden() {
        showHidden = !showHidden
        savePrefs()
        refresh()
    }

    // --- Selection ---

    fun toggleSelected(file: File) {
        selection = if (file in selection) selection - file else selection + file
    }

    fun selectAll() {
        selection = entries.mapTo(LinkedHashSet()) { it.file }
    }

    fun clearSelection() {
        selection = emptySet()
    }

    // --- File operations ---

    fun cut() = setClipboard(isCut = true)
    fun copy() = setClipboard(isCut = false)

    private fun setClipboard(isCut: Boolean) {
        if (selection.isEmpty()) return
        clipboard = Clipboard(selection.toList(), isCut)
        message = "${countLabel(selection.size)} ready to ${if (isCut) "move" else "copy"}. Open a folder and tap Paste."
        clearSelection()
    }

    fun paste() {
        val clip = clipboard ?: return
        val dest = location ?: return
        if (operation != null) return
        viewModelScope.launch {
            val clashes = withContext(Dispatchers.IO) {
                try {
                    FileOps.conflicts(clip.files, dest)
                } catch (_: IOException) {
                    emptyList()
                }
            }
            if (clashes.isEmpty()) startPaste(clip, dest, ConflictPolicy.SKIP)
            else {
                pendingPaste = clip to dest
                pasteConflicts = clashes
            }
        }
    }

    private var pendingPaste: Pair<Clipboard, File>? = null

    /** Null cancels the paste. */
    fun resolveConflicts(policy: ConflictPolicy?) {
        val pending = pendingPaste
        pendingPaste = null
        pasteConflicts = null
        if (policy != null && pending != null) startPaste(pending.first, pending.second, policy)
    }

    private fun startPaste(clip: Clipboard, dest: File, policy: ConflictPolicy) {
        val started = runOperation(if (clip.isCut) "Moving" else "Copying", clip.files, measure = true) { file, progress ->
            FileOps.transfer(file, dest, clip.isCut, policy, progress)
        }
        if (started && clip.isCut) clipboard = null
    }

    fun delete(files: List<File>) {
        runOperation("Deleting", files, measure = false) { file, progress -> FileOps.delete(file, progress) }
    }

    /** Runs [action] on each file in the background; one failure doesn't stop the rest. */
    private fun runOperation(
        title: String,
        files: List<File>,
        measure: Boolean,
        action: (File, OpProgress) -> Unit,
    ): Boolean {
        if (operation != null) return false
        operation = Operation(title)
        clearSelection()
        cancelRequested = false
        viewModelScope.launch {
            val failures = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                fun check() {
                    if (cancelRequested || !isActive) throw CancelledException()
                }

                val progress = object : OpProgress {
                    private var item = ""
                    private var done = 0L
                    var total = 0L
                    private var lastUpdate = 0L

                    override fun onItem(name: String) {
                        check()
                        item = name
                        publish()
                    }

                    override fun onBytes(count: Long) {
                        check()
                        done += count
                        publish()
                    }

                    private fun publish() {
                        val now = System.nanoTime()
                        if (now - lastUpdate < 100_000_000) return
                        lastUpdate = now
                        operation = Operation(title, item, done, total)
                    }
                }
                try {
                    if (measure) progress.total = FileOps.totals(files) { check() }.bytes
                    for (file in files) {
                        try {
                            check()
                            action(file, progress)
                        } catch (e: CancelledException) {
                            throw e
                        } catch (e: IOException) {
                            failures += e.message?.takeIf { it.isNotBlank() && !it.startsWith("/") }
                                ?: "Couldn't process \"${file.name}\""
                        }
                    }
                } catch (_: CancelledException) {
                    // Reported below
                }
            }
            operation = null
            message = when {
                cancelRequested -> "$title stopped partway. Items already processed were not undone."
                failures.isNotEmpty() -> describe(failures)
                else -> message
            }
            refresh()
        }
        return true
    }

    private fun describe(failures: List<String>) =
        if (failures.size == 1) failures[0] else "${failures[0]} (and ${failures.size - 1} more problems)"

    fun cancelOperation() {
        cancelRequested = true
    }

    fun createFolder(name: String) = quickChange { dir -> FileOps.createFolder(dir, name) }
    fun createFile(name: String) = quickChange { dir -> FileOps.createFile(dir, name) }
    fun rename(file: File, name: String) = quickChange { FileOps.rename(file, name) }

    private fun quickChange(change: (File) -> File) {
        val dir = location ?: return
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { change(dir) }
                selection = setOf(result)
                refresh()
            } catch (e: IOException) {
                message = e.message
            }
        }
    }

    suspend fun totals(files: List<File>): FileOps.Totals =
        withContext(Dispatchers.IO) { FileOps.totals(files) { ensureActive() } }

    companion object {
        const val SEARCH_LIMIT = 1000

        fun countLabel(n: Int) = if (n == 1) "1 item" else "$n items"
    }
}
