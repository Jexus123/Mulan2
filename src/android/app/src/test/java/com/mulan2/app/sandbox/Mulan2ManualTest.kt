package com.mulan2.app.sandbox

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** [FEAT-261103-02] Installing the bundled manual at /var/mulan2/docs. */
class Mulan2ManualTest {
    private lateinit var tmp: File
    private lateinit var target: File

    @Before fun setUp() {
        tmp = Files.createTempDirectory("mulan2-manual").toFile()
        target = File(tmp, "mulan2-global/docs")
    }

    @After fun tearDown() {
        Mulan2Manual.removeTree(tmp)
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            for ((name, text) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun sync(version: String?, zip: ByteArray) =
        Mulan2Manual.sync(version, { ByteArrayInputStream(zip) }, target)

    @Test
    fun `first launch installs the manual with its stamp, read-only`() {
        val z = zip("README.md" to "# Mulan2 manual", "errors/tool-errors.md" to "# Tool errors")
        assertEquals(Mulan2Manual.Outcome.INSTALLED, sync("v1", z))
        assertEquals("# Mulan2 manual", File(target, "README.md").readText())
        assertEquals("v1", Mulan2Manual.installedVersion(target))
        val page = File(target, "errors/tool-errors.md")
        assertTrue(page.canRead())
        assertFalse("pages are read-only", page.canWrite())
        assertFalse("directories are read-only", File(target, "errors").canWrite())
        assertFalse("no staging dir is left behind", File(target.parentFile, ".docs.staging").exists())
    }

    @Test
    fun `the same stamp is not reinstalled`() {
        val z = zip("README.md" to "a")
        sync("v1", z)
        assertEquals(Mulan2Manual.Outcome.UP_TO_DATE, sync("v1", z))
    }

    /** What the shell can do as PRoot's fake root: write through the read-only bits. */
    private fun asShell(f: File, block: (File) -> Unit) {
        f.parentFile.setWritable(true, true)
        f.setWritable(true, true)
        block(f)
    }

    @Test
    fun `a page changed from the shell is put back at the next launch`() {
        val z = zip("README.md" to "# Mulan2 manual", "errors/tool-errors.md" to "# Tool errors")
        sync("v1", z)
        asShell(File(target, "README.md")) { it.appendText("x\n") }
        assertEquals(Mulan2Manual.Outcome.REPAIRED, sync("v1", z))
        assertEquals("# Mulan2 manual", File(target, "README.md").readText())
        assertFalse(File(target, "README.md").canWrite())
        assertEquals("v1", Mulan2Manual.installedVersion(target))
    }

    @Test
    fun `a file added or removed from the shell is undone at the next launch`() {
        val z = zip("README.md" to "a", "errors/tool-errors.md" to "b")
        sync("v1", z)
        asShell(File(target, "probe.txt")) { it.writeText("x") }
        assertEquals(Mulan2Manual.Outcome.REPAIRED, sync("v1", z))
        assertFalse(File(target, "probe.txt").exists())

        asShell(File(target, "errors/tool-errors.md")) { it.delete() }
        assertEquals(Mulan2Manual.Outcome.REPAIRED, sync("v1", z))
        assertEquals("b", File(target, "errors/tool-errors.md").readText())
    }

    @Test
    fun `an intact manual with a write bit added is relocked, not reinstalled`() {
        val z = zip("README.md" to "a")
        sync("v1", z)
        File(target, "README.md").setWritable(true, true)
        assertEquals(Mulan2Manual.Outcome.UP_TO_DATE, sync("v1", z))
        assertFalse(File(target, "README.md").canWrite())
    }

    @Test
    fun `a new stamp replaces the whole directory, dropping removed pages`() {
        sync("v1", zip("README.md" to "old", "faq/gone.md" to "removed in v2"))
        assertEquals(Mulan2Manual.Outcome.INSTALLED, sync("v2", zip("README.md" to "new")))
        assertEquals("new", File(target, "README.md").readText())
        assertFalse(File(target, "faq/gone.md").exists())
        assertFalse(File(target, "faq").exists())
        assertEquals("v2", Mulan2Manual.installedVersion(target))
    }

    @Test
    fun `a build without a manual leaves the installed one alone`() {
        sync("v1", zip("README.md" to "kept"))
        assertEquals(Mulan2Manual.Outcome.NOT_BUNDLED, sync(null, ByteArray(0)))
        assertEquals("kept", File(target, "README.md").readText())
    }

    @Test
    fun `a zip entry escaping the manual fails and keeps the old manual`() {
        sync("v1", zip("README.md" to "kept"))
        assertEquals(Mulan2Manual.Outcome.FAILED, sync("v2", zip("../../evil.md" to "x")))
        assertFalse(File(tmp, "evil.md").exists())
        assertEquals("kept", File(target, "README.md").readText())
        assertEquals("v1", Mulan2Manual.installedVersion(target))
    }

    @Test
    fun `manual paths are recognised after folding dot segments`() {
        assertTrue(Mulan2Manual.isManualPath("/var/mulan2/docs"))
        assertTrue(Mulan2Manual.isManualPath("/var/mulan2/docs/README.md"))
        assertTrue(Mulan2Manual.isManualPath("/var/mulan2//docs/./cli/x.md"))
        assertTrue(Mulan2Manual.isManualPath("/var/mulan2/workspace/../docs/x.md"))
        assertFalse(Mulan2Manual.isManualPath("/var/mulan2/docs/../workspace/x.md"))
        assertFalse(Mulan2Manual.isManualPath("/var/mulan2/docsx/a.md"))
        assertFalse(Mulan2Manual.isManualPath("/var/mulan2/workspace/docs/a.md"))
        assertFalse(Mulan2Manual.isManualPath("docs/a.md"))
    }

    @Test
    fun `the manual is a global mount and its write error names it`() {
        assertTrue(Mulan2Manual.GLOBAL_SUBDIR in SessionMounts.GLOBAL_SUBDIRS)
        assertEquals("/var/mulan2/" + Mulan2Manual.GLOBAL_SUBDIR, Mulan2Manual.LINUX_PATH)
        assertNull(Mulan2Manual.installedVersion(target))
        val err = Mulan2Manual.readOnlyError("/var/mulan2/docs/README.md")
        assertTrue(err.startsWith("Error: /var/mulan2/docs/README.md is inside the read-only Mulan2 manual"))
    }
}
