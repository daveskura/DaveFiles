package io.github.daveskura.davefiles

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

/** A snapshot of one file or folder, so the UI never touches the disk while drawing. */
data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
) {
    val extension: String get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val typeName: String
        get() = when {
            isDirectory -> "File folder"
            extension.isEmpty() -> "File"
            else -> extension.uppercase(Locale.ROOT) + " File"
        }

    companion object {
        fun of(file: File): FileEntry {
            val dir = file.isDirectory
            return FileEntry(file, file.name, dir, if (dir) 0 else file.length(), file.lastModified())
        }
    }
}

enum class SortKey(val label: String) { NAME("Name"), DATE("Date modified"), TYPE("Type"), SIZE("Size") }

/** What to do when the destination already has an item with the same name. */
enum class ConflictPolicy { REPLACE, SKIP, KEEP_BOTH }

class CancelledException : IOException("Cancelled")

/** Receives progress; throw [CancelledException] from [onBytes] or [onItem] to stop. */
interface OpProgress {
    fun onItem(name: String) {}
    fun onBytes(count: Long) {}

    object None : OpProgress
}

object FileOps {
    private const val TEMP_PREFIX = ".davefiles-tmp-"

    fun list(dir: File, showHidden: Boolean): List<FileEntry> {
        val children = dir.listFiles()
            ?: throw IOException(if (dir.exists()) "Android doesn't allow access to this folder" else "This folder no longer exists")
        return children.filter { showHidden || !it.name.startsWith(".") }.map(FileEntry::of)
    }

    /** Folders always come first, as in Windows Explorer. */
    fun sort(entries: List<FileEntry>, key: SortKey, ascending: Boolean): List<FileEntry> {
        val byKey: Comparator<FileEntry> = when (key) {
            SortKey.NAME -> naturalOrder
            SortKey.DATE -> compareBy<FileEntry> { it.modified }.then(naturalOrder)
            SortKey.TYPE -> compareBy<FileEntry> { it.extension }.then(naturalOrder)
            SortKey.SIZE -> compareBy<FileEntry> { it.size }.then(naturalOrder)
        }
        val directed = if (ascending) byKey else byKey.reversed()
        return entries.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.then(directed))
    }

    private val naturalOrder = Comparator<FileEntry> { a, b -> compareNatural(a.name, b.name) }

    /** Case-insensitive, with digit runs compared as numbers: "file2" sorts before "file10". */
    fun compareNatural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i] in '0'..'9' && b[j] in '0'..'9') {
                val startI = i
                val startJ = j
                while (i < a.length && a[i] in '0'..'9') i++
                while (j < b.length && b[j] in '0'..'9') j++
                val x = a.substring(startI, i).trimStart('0')
                val y = b.substring(startJ, j).trimStart('0')
                val c = if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
                if (c != 0) return c
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        val c = (a.length - i).compareTo(b.length - j)
        return if (c != 0) c else a.compareTo(b)
    }

    /** Returns an error message, or null when the name is usable. */
    fun nameError(name: String): String? = when {
        name.isBlank() -> "Enter a name"
        name == "." || name == ".." -> "That name is reserved"
        name.any { it in "\\/:*?\"<>|" || it.code < 32 } -> "A name can't contain \\ / : * ? \" < > |"
        name.toByteArray().size > 255 -> "That name is too long"
        else -> null
    }

    /** "photo.jpg" becomes "photo (2).jpg", then "photo (3).jpg", ... */
    fun uniqueTarget(target: File): File {
        if (!target.exists()) return target
        val stem: String
        val ext: String
        val dot = target.name.lastIndexOf('.')
        if (dot > 0 && !target.isDirectory) {
            stem = target.name.substring(0, dot)
            ext = target.name.substring(dot)
        } else {
            stem = target.name
            ext = ""
        }
        var n = 2
        while (true) {
            val candidate = File(target.parentFile, "$stem ($n)$ext")
            if (!candidate.exists()) return candidate
            n++
        }
    }

    fun createFolder(parent: File, name: String): File = newTarget(parent, name).also {
        if (!it.mkdir()) throw IOException("Couldn't create the folder here")
    }

    fun createFile(parent: File, name: String): File = newTarget(parent, name).also {
        if (!it.createNewFile()) throw IOException("Couldn't create the file here")
    }

    private fun newTarget(parent: File, name: String): File {
        nameError(name)?.let { throw IOException(it) }
        val target = File(parent, name)
        if (target.exists()) throw IOException("\"$name\" already exists")
        return target
    }

    fun rename(file: File, newName: String): File {
        nameError(newName)?.let { throw IOException(it) }
        if (newName == file.name) return file
        val target = File(file.parentFile, newName)
        if (target.exists()) {
            // Android's shared storage ignores case, so "a.txt" -> "A.txt" finds itself.
            if (!Files.isSameFile(file.toPath(), target.toPath())) throw IOException("\"$newName\" already exists")
            val temp = File(file.parentFile, TEMP_PREFIX + System.nanoTime())
            if (!file.renameTo(temp)) throw IOException("Couldn't rename \"${file.name}\"")
            if (!temp.renameTo(target)) {
                temp.renameTo(file)
                throw IOException("Couldn't rename \"${file.name}\"")
            }
            return target
        }
        if (!file.renameTo(target)) throw IOException("Couldn't rename \"${file.name}\"")
        return target
    }

    /** Permanently deletes. Symbolic links are removed, never followed. */
    fun delete(file: File, progress: OpProgress = OpProgress.None) {
        Files.walkFileTree(file.toPath(), object : SimpleFileVisitor<Path>() {
            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                progress.onItem(path.fileName.toString())
                Files.delete(path)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    /** Names in [sources] that already exist in [destDir], ignoring items being pasted where they already are. */
    fun conflicts(sources: List<File>, destDir: File): List<String> =
        sources.filter { !isIn(it, destDir) && File(destDir, it.name).exists() }.map { it.name }

    private fun isIn(file: File, dir: File) = file.absoluteFile.parentFile?.canonicalFile == dir.canonicalFile

    /** Copies or moves one item into [destDir]. */
    fun transfer(
        source: File,
        destDir: File,
        move: Boolean,
        policy: ConflictPolicy,
        progress: OpProgress = OpProgress.None,
    ) {
        if (!source.exists()) throw IOException("\"${source.name}\" no longer exists")
        if (!destDir.isDirectory) throw IOException("The destination folder no longer exists")
        if (source.isDirectory && destDir.canonicalFile.toPath().startsWith(source.canonicalFile.toPath())) {
            throw IOException("Can't put \"${source.name}\" inside itself")
        }
        var target = File(destDir, source.name)
        if (isIn(source, destDir)) {
            if (move) return
            target = uniqueTarget(target)
        } else if (policy == ConflictPolicy.KEEP_BOTH) {
            target = uniqueTarget(target)
        }
        transferTo(source, target, move, policy, progress)
    }

    private fun transferTo(source: File, target: File, move: Boolean, policy: ConflictPolicy, progress: OpProgress) {
        progress.onItem(source.name)
        // The quick path only works within one storage volume; otherwise fall through to copying.
        if (move && !target.exists() && source.renameTo(target)) return

        if (source.isDirectory) {
            if (target.exists() && !target.isDirectory) {
                throw IOException("A file named \"${target.name}\" is in the way")
            }
            val children = source.listFiles() ?: throw IOException("Couldn't read \"${source.name}\"")
            if (!target.isDirectory && !target.mkdir()) throw IOException("Couldn't create \"${target.name}\"")
            children.forEach { transferTo(it, File(target, it.name), move, policy, progress) }
            // Skipped files stay behind, and delete() refuses to remove a folder that isn't empty.
            if (move && source.list()?.isEmpty() == true) source.delete()
            return
        }

        if (target.exists()) {
            if (policy == ConflictPolicy.SKIP) return
            if (target.isDirectory) throw IOException("A folder named \"${target.name}\" is in the way")
        }
        copyFile(source, target, progress)
        if (move && !source.delete()) throw IOException("Copied \"${source.name}\" but couldn't remove the original")
    }

    /** Writes to a temporary file first, so a failed or cancelled copy never damages an existing [target]. */
    private fun copyFile(source: File, target: File, progress: OpProgress) {
        val temp = File(target.parentFile, TEMP_PREFIX + System.nanoTime())
        try {
            source.inputStream().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        progress.onBytes(n.toLong())
                    }
                    output.fd.sync()
                }
            }
            temp.setLastModified(source.lastModified())
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    data class Totals(val files: Int, val folders: Int, val bytes: Long)

    fun totals(roots: List<File>, checkCancelled: () -> Unit = {}): Totals {
        var files = 0
        var folders = 0
        var bytes = 0L
        roots.forEach { root ->
            root.walkTopDown().forEach {
                checkCancelled()
                if (it.isDirectory) folders++ else {
                    files++
                    bytes += it.length()
                }
            }
        }
        return Totals(files, folders, bytes)
    }

    /** Finds items under [root] whose name contains [query]. */
    fun search(root: File, query: String, showHidden: Boolean, limit: Int, checkCancelled: () -> Unit = {}): List<FileEntry> =
        root.walkTopDown()
            .onEnter { it == root || showHidden || !it.name.startsWith(".") }
            .onEach { checkCancelled() }
            .filter { it != root && it.name.contains(query, ignoreCase = true) && (showHidden || !it.name.startsWith(".")) }
            .take(limit)
            .map(FileEntry::of)
            .toList()

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        var value = bytes / 1024.0
        val units = listOf("KB", "MB", "GB", "TB")
        var i = 0
        while (value >= 1024 && i < units.lastIndex) {
            value /= 1024
            i++
        }
        return String.format(Locale.getDefault(), if (value < 10) "%.1f %s" else "%.0f %s", value, units[i])
    }
}
