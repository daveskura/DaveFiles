package io.github.daveskura.davefiles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daveskura.davefiles.ExplorerViewModel
import io.github.daveskura.davefiles.FileEntry
import io.github.daveskura.davefiles.FileOps
import io.github.daveskura.davefiles.SortKey
import io.github.daveskura.davefiles.ViewMode
import io.github.daveskura.davefiles.openFile
import io.github.daveskura.davefiles.shareFiles
import io.github.daveskura.davefiles.ui.theme.FolderYellow
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date

fun formatDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Folder, null, Modifier.size(72.dp), tint = FolderYellow)
            Text("DaveFiles needs access to your files", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                "To browse, copy, move and delete files, turn on file access for DaveFiles on the next screen, then come back here.",
                textAlign = TextAlign.Center,
            )
            Button(onRequest) { Text("Allow access") }
        }
    }
}

/** Which dialog is open; the ones driven by a running operation live in the view model instead. */
private sealed interface Dialog {
    data object NewFolder : Dialog
    data object NewFile : Dialog
    data class Rename(val file: File) : Dialog
    data class Delete(val files: List<File>) : Dialog
    data class Properties(val files: List<File>) : Dialog
}

@Composable
fun ExplorerScreen(vm: ExplorerViewModel) {
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<Dialog?>(null) }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            // Leave a newer message alone if one arrived while this was showing.
            if (vm.message == it) vm.message = null
        }
    }

    BackHandler(vm.canGoBack) { vm.back() }
    BackHandler(vm.searchQuery != null) { vm.endSearch() }
    BackHandler(vm.selection.isNotEmpty()) { vm.clearSelection() }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        if (wide) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                    NavigationPane(vm, Modifier.width(220.dp).fillMaxHeight()) {}
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MainPane(vm, wide = true, snackbar, onMenu = null) { dialog = it }
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawer,
                drawerContent = {
                    ModalDrawerSheet(Modifier.width(290.dp)) {
                        NavigationPane(vm, Modifier.fillMaxSize()) { scope.launch { drawer.close() } }
                    }
                },
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                        MainPane(vm, wide = false, snackbar, onMenu = { scope.launch { drawer.open() } }) { dialog = it }
                    }
                }
            }
        }
    }

    val close = { dialog = null }
    when (val d = dialog) {
        null -> {}
        Dialog.NewFolder -> NameDialog("New folder", "New folder", false, close) { vm.createFolder(it) }
        Dialog.NewFile -> NameDialog("New text file", "New Text Document.txt", true, close) { vm.createFile(it) }
        is Dialog.Rename -> NameDialog("Rename", d.file.name, d.file.isFile, close) { vm.rename(d.file, it) }
        is Dialog.Delete -> DeleteDialog(d.files, close) { vm.delete(d.files) }
        is Dialog.Properties -> PropertiesDialog(d.files, vm, close)
    }
    vm.pasteConflicts?.let { ConflictDialog(it, vm::resolveConflicts) }
    vm.operation?.let { ProgressDialog(it, vm::cancelOperation) }
}

// --- Left-hand navigation pane ---

@Composable
private fun NavigationPane(vm: ExplorerViewModel, modifier: Modifier, onNavigated: () -> Unit) {
    val go = { file: File? ->
        vm.navigate(file)
        onNavigated()
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
        PaneHeader("Quick access")
        vm.quickLinks.forEach { link ->
            PaneItem(link.label, Icons.Filled.Folder, FolderYellow, vm.location == link.dir) { go(link.dir) }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        PaneItem("This PC", Icons.Filled.Computer, MaterialTheme.colorScheme.primary, vm.location == null) { go(null) }
        vm.drives.forEach { drive ->
            PaneItem(
                drive.label, Icons.Filled.Storage, MaterialTheme.colorScheme.onSurfaceVariant,
                vm.location == drive.root, indent = true,
            ) { go(drive.root) }
        }
    }
}

@Composable
private fun PaneHeader(text: String) = Text(
    text, Modifier.padding(12.dp, 8.dp),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun PaneItem(
    label: String, icon: ImageVector, tint: Color, active: Boolean, indent: Boolean = false, onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = if (indent) 32.dp else 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// --- Main pane: toolbar, address bar, command bar, file list, status bar ---

@Composable
private fun MainPane(
    vm: ExplorerViewModel,
    wide: Boolean,
    snackbar: SnackbarHostState,
    onMenu: (() -> Unit)?,
    onDialog: (Dialog) -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    // Leaving the folder closes the search box.
    LaunchedEffect(vm.location) { searching = false }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) BarIcon(Icons.Filled.Menu, "Navigation pane", onClick = onMenu)
            BarIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", vm.canGoBack, onClick = vm::back)
            BarIcon(Icons.AutoMirrored.Filled.ArrowForward, "Forward", vm.canGoForward, onClick = vm::forward)
            BarIcon(Icons.Filled.ArrowUpward, "Up", vm.location != null, onClick = vm::up)
            BarIcon(Icons.Filled.Refresh, "Refresh", onClick = vm::refresh)
            if (wide) AddressBar(vm, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            if (!wide) ViewMenu(vm)
            BarIcon(Icons.Filled.Search, "Search", vm.location != null) { searching = true }
        }
        if (!wide) AddressBar(vm, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        if (searching || vm.searchQuery != null) {
            SearchBox(vm) {
                searching = false
                vm.endSearch()
            }
        }
        CommandBar(vm, wide, onDialog)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            if (vm.location == null) ThisPc(vm) else FileArea(vm, wide)
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        StatusBar(vm)
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector, label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    IconButton(onClick, modifier, enabled = enabled) { Icon(icon, label, Modifier.size(22.dp)) }
}

/** Breadcrumbs: This PC > Internal storage > Download > ... with every part tappable. */
@Composable
private fun AddressBar(vm: ExplorerViewModel, modifier: Modifier) {
    val location = vm.location
    val crumbs = buildList<Pair<String, File?>> {
        add("This PC" to null)
        if (location != null) {
            val drive = vm.driveOf(location)
            val parts = generateSequence(location) { if (it == drive?.root) null else it.parentFile }.toList().reversed()
            parts.forEach { add((if (it == drive?.root) drive.label else it.name.ifEmpty { "/" }) to it) }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(location, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
            .horizontalScroll(scroll)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { i, (label, target) ->
            if (i > 0) Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                Modifier.clip(RoundedCornerShape(4.dp)).clickable { vm.navigate(target) }.heightIn(min = 40.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, maxLines = 1, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun SearchBox(vm: ExplorerViewModel, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(vm.searchQuery.orEmpty()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (vm.searchQuery == null) focus.requestFocus() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(8.dp, 6.dp, 8.dp, 0.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
        BasicTextField(
            text, { text = it },
            Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focus),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                vm.search(text)
            }),
            decorationBox = { field ->
                if (text.isEmpty()) Text(
                    "Search ${vm.location?.let { l -> if (vm.driveOf(l)?.root == l) vm.driveOf(l)?.label else l.name }.orEmpty()}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
                field()
            },
        )
        BarIcon(Icons.Filled.Close, "Close search", onClick = onClose)
    }
}

@Composable
private fun CommandBar(vm: ExplorerViewModel, wide: Boolean, onDialog: (Dialog) -> Unit) {
    val context = LocalContext.current
    val selected = vm.selection.toList()
    val any = selected.isNotEmpty()
    val inFolder = vm.location != null && vm.searchQuery == null && vm.error == null
    val selectedEntries = vm.entries.filter { it.file in vm.selection }

    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // On phones the buttons share the width, so none are hidden off the edge.
        val slot = if (wide) Modifier else Modifier.weight(1f)
        BarMenu(Icons.Filled.AddCircleOutline, "New", inFolder, slot) { close ->
            MenuItem("Folder") { close(); onDialog(Dialog.NewFolder) }
            MenuItem("Text document") { close(); onDialog(Dialog.NewFile) }
        }
        BarIcon(Icons.Filled.ContentCut, "Cut", any, slot, onClick = vm::cut)
        BarIcon(Icons.Filled.ContentCopy, "Copy", any, slot, onClick = vm::copy)
        BarIcon(Icons.Filled.ContentPaste, "Paste", inFolder && vm.clipboard != null, slot, onClick = vm::paste)
        BarIcon(Icons.Filled.DriveFileRenameOutline, "Rename", selected.size == 1, slot) { onDialog(Dialog.Rename(selected[0])) }
        BarIcon(Icons.Filled.Share, "Share", any && selectedEntries.none { it.isDirectory }, slot) {
            shareFiles(context, selected)?.let { vm.message = it }
        }
        BarIcon(Icons.Filled.Delete, "Delete", any, slot) { onDialog(Dialog.Delete(selected)) }
        BarMenu(Icons.AutoMirrored.Filled.Sort, "Sort", vm.location != null, slot) { close ->
            SortKey.entries.forEach { key ->
                MenuItem(key.label, if (vm.sortKey != key) null else if (vm.sortAscending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward) {
                    close()
                    vm.sortBy(key)
                }
            }
        }
        if (wide) ViewMenu(vm)
        BarMenu(Icons.Filled.MoreHoriz, "More", vm.location != null, slot) { close ->
            MenuItem("Select all", enabled = vm.entries.isNotEmpty()) { close(); vm.selectAll() }
            MenuItem("Select none", enabled = any) { close(); vm.clearSelection() }
            HorizontalDivider()
            MenuItem("Open with…", enabled = selectedEntries.singleOrNull()?.isDirectory == false) {
                close()
                openFile(context, selected[0], choose = true)?.let { vm.message = it }
            }
            MenuItem("Open file location", enabled = vm.searchQuery != null && selected.size == 1) {
                close()
                val parent = selected[0].parentFile
                vm.navigate(parent)
            }
            MenuItem("Properties") {
                close()
                onDialog(Dialog.Properties(selected.ifEmpty { listOfNotNull(vm.location) }))
            }
        }
    }
}

@Composable
private fun ViewMenu(vm: ExplorerViewModel) {
    BarMenu(Icons.Filled.GridView, "View", vm.location != null) { close ->
        val check = Icons.Filled.Check
        MenuItem("Details", check.takeIf { vm.viewMode == ViewMode.DETAILS }) { close(); vm.changeViewMode(ViewMode.DETAILS) }
        MenuItem("Large icons", check.takeIf { vm.viewMode == ViewMode.TILES }) { close(); vm.changeViewMode(ViewMode.TILES) }
        HorizontalDivider()
        MenuItem("Hidden items", check.takeIf { vm.showHidden }) { close(); vm.toggleHidden() }
    }
}

@Composable
private fun BarMenu(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier = Modifier, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        BarIcon(icon, label, enabled) { open = true }
        DropdownMenu(open, { open = false }) { content { open = false } }
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        enabled = enabled,
        trailingIcon = icon?.let { { Icon(it, null, Modifier.size(18.dp)) } },
    )
}

@Composable
private fun ThisPc(vm: ExplorerViewModel) {
    LazyVerticalGrid(
        GridCells.Adaptive(260.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { PaneHeader("Devices and drives") }
        items(vm.drives) { drive ->
            val used = if (drive.total > 0) 1f - drive.free.toFloat() / drive.total else 0f
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.navigate(drive.root) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.Storage, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(drive.label)
                    LinearProgressIndicator(
                        progress = { used },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        // Windows turns the bar red when a drive is nearly full.
                        color = if (used > 0.9f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "${FileOps.formatSize(drive.free)} free of ${FileOps.formatSize(drive.total)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { PaneHeader("Folders") }
        items(vm.quickLinks) { link ->
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.navigate(link.dir) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.Folder, null, Modifier.size(40.dp), tint = FolderYellow)
                Text(link.label, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FileArea(vm: ExplorerViewModel, wide: Boolean) {
    val context = LocalContext.current
    val onClick = { entry: FileEntry ->
        when {
            vm.selection.isNotEmpty() -> vm.toggleSelected(entry.file)
            entry.isDirectory -> vm.navigate(entry.file)
            else -> openFile(context, entry.file)?.let { vm.message = it }
        }
        Unit
    }
    val cutFiles = vm.clipboard?.takeIf { it.isCut }?.files.orEmpty().toSet()

    Column {
        if (vm.viewMode == ViewMode.DETAILS) HeaderRow(vm, wide)
        val notice = vm.error ?: when {
            vm.loading || vm.entries.isNotEmpty() -> null
            vm.searchQuery != null -> "No items match your search."
            else -> "This folder is empty."
        }
        if (notice != null) {
            Text(
                notice, Modifier.fillMaxWidth().padding(32.dp),
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        // A fresh list per folder, so each one opens scrolled to the top.
        key(vm.location, vm.searchQuery) {
            if (vm.viewMode == ViewMode.DETAILS) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(vm.entries, key = { it.file.path }) { entry ->
                        val state = itemModifier(vm, entry, entry.file in cutFiles, onClick)
                        if (wide) WideRow(vm, entry, state) else CompactRow(vm, entry, state)
                    }
                }
            } else {
                LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp)) {
                    items(vm.entries, key = { it.file.path }) { entry ->
                        Column(
                            itemModifier(vm, entry, entry.file in cutFiles, onClick).padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FileIcon(entry, 72.dp)
                            Text(
                                entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun itemModifier(vm: ExplorerViewModel, entry: FileEntry, isCut: Boolean, onClick: (FileEntry) -> Unit): Modifier {
    val isSelected = entry.file in vm.selection
    return Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(4.dp))
        .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .combinedClickable(
            onClick = { onClick(entry) },
            onLongClick = { vm.toggleSelected(entry.file) },
            onLongClickLabel = "Select",
        )
        .semantics { selected = isSelected }
        .alpha(if (isCut) 0.5f else 1f)
}

@Composable
private fun HeaderRow(vm: ExplorerViewModel, wide: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell(vm, SortKey.NAME, Modifier.weight(1f))
        HeaderCell(vm, SortKey.DATE, Modifier.width(150.dp))
        if (wide) HeaderCell(vm, SortKey.TYPE, Modifier.width(110.dp))
        HeaderCell(vm, SortKey.SIZE, Modifier.width(80.dp))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun HeaderCell(vm: ExplorerViewModel, key: SortKey, modifier: Modifier) {
    Row(
        modifier.clickable { vm.sortBy(key) }.heightIn(min = 40.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key.label, maxLines = 1, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (vm.sortKey == key) Icon(
            if (vm.sortAscending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
            if (vm.sortAscending) "ascending" else "descending",
            Modifier.padding(start = 4.dp).size(14.dp),
        )
    }
}

@Composable
private fun WideRow(vm: ExplorerViewModel, entry: FileEntry, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodyMedium
    Row(modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        FileIcon(entry, 24.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            SearchLocation(vm, entry)
        }
        Text(formatDate(entry.modified), Modifier.width(150.dp).padding(horizontal = 4.dp), muted, style = small, maxLines = 1)
        Text(entry.typeName, Modifier.width(110.dp).padding(horizontal = 4.dp), muted, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (entry.isDirectory) "" else FileOps.formatSize(entry.size), Modifier.width(80.dp).padding(horizontal = 4.dp), muted, style = small, maxLines = 1)
    }
}

/** Phones are too narrow for real columns, so the details go on a second line. */
@Composable
private fun CompactRow(vm: ExplorerViewModel, entry: FileEntry, modifier: Modifier) {
    Row(modifier.heightIn(min = 56.dp).padding(12.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
        FileIcon(entry, 32.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            val size = if (entry.isDirectory) "" else "  ·  ${FileOps.formatSize(entry.size)}"
            Text(
                "${formatDate(entry.modified)}  ·  ${entry.typeName}$size",
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SearchLocation(vm, entry)
        }
    }
}

@Composable
private fun SearchLocation(vm: ExplorerViewModel, entry: FileEntry) {
    val root = vm.location
    if (vm.searchQuery == null || root == null) return
    val folder = entry.file.parentFile?.relativeToOrNull(root)?.path.orEmpty()
    if (folder.isNotEmpty()) Text(
        "in $folder", style = MaterialTheme.typography.bodySmall, maxLines = 1,
        overflow = TextOverflow.StartEllipsis, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun StatusBar(vm: ExplorerViewModel) {
    val selected = vm.entries.filter { it.file in vm.selection }
    val text = buildString {
        if (vm.location == null) append(ExplorerViewModel.countLabel(vm.drives.size + vm.quickLinks.size))
        else append(ExplorerViewModel.countLabel(vm.entries.size))
        if (selected.isNotEmpty()) {
            append("   |   ${ExplorerViewModel.countLabel(selected.size)} selected")
            if (selected.none { it.isDirectory }) append("  ${FileOps.formatSize(selected.sumOf { it.size })}")
        }
    }
    Text(text, Modifier.fillMaxWidth().padding(12.dp, 6.dp), style = MaterialTheme.typography.bodySmall)
}
