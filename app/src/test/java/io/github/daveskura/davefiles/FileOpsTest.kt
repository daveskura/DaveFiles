package io.github.daveskura.davefiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class FileOpsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var a: File
    private lateinit var b: File

    @Before
    fun setUp() {
        a = tmp.newFolder("a")
        b = tmp.newFolder("b")
    }

    private fun File.put(path: String, text: String) = File(this, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    @Test
    fun copiesFolderTree() {
        a.put("docs/sub/x.txt", "hello")
        FileOps.transfer(File(a, "docs"), b, move = false, policy = ConflictPolicy.SKIP)
        assertEquals("hello", File(b, "docs/sub/x.txt").readText())
        assertTrue(File(a, "docs/sub/x.txt").exists())
    }

    @Test
    fun moveRemovesOriginal() {
        val f = a.put("x.txt", "1")
        FileOps.transfer(f, b, move = true, policy = ConflictPolicy.SKIP)
        assertFalse(f.exists())
        assertEquals("1", File(b, "x.txt").readText())
    }

    @Test
    fun conflictPolicies() {
        val f = a.put("x.txt", "new")
        val old = b.put("x.txt", "old")
        assertEquals(listOf("x.txt"), FileOps.conflicts(listOf(f), b))

        FileOps.transfer(f, b, move = true, policy = ConflictPolicy.SKIP)
        assertEquals("old", old.readText())
        assertTrue("a skipped move must keep the original", f.exists())

        FileOps.transfer(f, b, move = false, policy = ConflictPolicy.KEEP_BOTH)
        assertEquals("old", old.readText())
        assertEquals("new", File(b, "x (2).txt").readText())

        FileOps.transfer(f, b, move = true, policy = ConflictPolicy.REPLACE)
        assertEquals("new", old.readText())
        assertFalse(f.exists())
    }

    @Test
    fun movingOntoExistingFolderMergesAndKeepsSkippedFiles() {
        a.put("d/same.txt", "new")
        a.put("d/only.txt", "only")
        b.put("d/same.txt", "old")
        b.put("d/other.txt", "other")
        FileOps.transfer(File(a, "d"), b, move = true, policy = ConflictPolicy.SKIP)
        assertEquals("old", File(b, "d/same.txt").readText())
        assertEquals("only", File(b, "d/only.txt").readText())
        assertEquals("other", File(b, "d/other.txt").readText())
        assertEquals("new", File(a, "d/same.txt").readText())
    }

    @Test
    fun pastingInSameFolder() {
        val f = a.put("x.txt", "1")
        FileOps.transfer(f, a, move = true, policy = ConflictPolicy.REPLACE)
        assertEquals("1", f.readText())
        FileOps.transfer(f, a, move = false, policy = ConflictPolicy.REPLACE)
        assertEquals("1", f.readText())
        assertEquals("1", File(a, "x (2).txt").readText())
    }

    @Test
    fun refusesToPutFolderInsideItself() {
        a.put("d/sub/x.txt", "1")
        for (dest in listOf(File(a, "d"), File(a, "d/sub"))) for (move in listOf(true, false)) {
            assertThrows(IOException::class.java) {
                FileOps.transfer(File(a, "d"), dest, move, ConflictPolicy.REPLACE)
            }
        }
        assertEquals("1", File(a, "d/sub/x.txt").readText())
    }

    @Test
    fun cancelledReplaceLeavesTargetIntactAndNoTempFiles() {
        val f = a.put("x.txt", "new")
        val old = b.put("x.txt", "old")
        assertThrows(CancelledException::class.java) {
            FileOps.transfer(f, b, true, ConflictPolicy.REPLACE, object : OpProgress {
                override fun onBytes(count: Long) = throw CancelledException()
            })
        }
        assertEquals("old", old.readText())
        assertTrue(f.exists())
        assertEquals(listOf("x.txt"), b.list()!!.toList())
    }

    @Test
    fun renameAndCaseOnlyRename() {
        val f = a.put("x.txt", "1")
        a.put("y.txt", "2")
        assertThrows(IOException::class.java) { FileOps.rename(f, "y.txt") }
        FileOps.rename(f, "X.txt")
        assertEquals(setOf("X.txt", "y.txt"), a.list()!!.toSet())
        assertEquals("2", File(a, "y.txt").readText())
    }

    @Test
    fun deletesTree() {
        a.put("d/sub/x.txt", "1")
        a.put("keep.txt", "2")
        FileOps.delete(File(a, "d"))
        assertEquals(listOf("keep.txt"), a.list()!!.toList())
    }

    @Test
    fun sortsFoldersFirstAndNumbersNaturally() {
        listOf("file10.txt", "File2.txt", "file1.txt").forEach { a.put(it, "") }
        File(a, "zfolder").mkdir()
        val list = FileOps.list(a, false)
        assertEquals(
            listOf("zfolder", "file1.txt", "File2.txt", "file10.txt"),
            FileOps.sort(list, SortKey.NAME, true).map { it.name },
        )
        assertEquals("zfolder", FileOps.sort(list, SortKey.NAME, false).first().name)
    }

    @Test
    fun searchSkipsHidden() {
        a.put("one/Report.pdf", "")
        a.put(".secret/report.txt", "")
        assertEquals(listOf("Report.pdf"), FileOps.search(a, "report", false, 100).map { it.name })
        assertEquals(2, FileOps.search(a, "report", true, 100).size)
    }

    @Test
    fun validatesNames() {
        assertNull(FileOps.nameError("ok.txt"))
        listOf("", " ", "..", "a/b", "a:b").forEach { assertNotNull(it, FileOps.nameError(it)) }
    }
}
