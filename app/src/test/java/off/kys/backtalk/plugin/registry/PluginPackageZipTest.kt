package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.testing.zipOf
import off.kys.backtalk.plugin.testing.zipOfRaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An archive is somebody else's file, so nothing about it is taken on trust: not the names it gives its
 * entries, not the sizes it declares for them, and not the number of files it says it holds.
 */
class PluginPackageZipTest {

    private fun reason(entries: List<Pair<String, String>>): String =
        reason(zipOf(*entries.toTypedArray()))

    private fun reason(archive: ByteArray): String {
        val outcome = PluginPackageZip.unpack("tester", archive)
        val error = (outcome as? PluginResult.Failure)?.error
            ?: throw AssertionError("accepted the archive")
        assertTrue("expected a package error, got $error", error is PluginError.InvalidPackage)
        return (error as PluginError.InvalidPackage).reason
    }

    private fun filler(bytes: Int) = "a".repeat(bytes)

    @Test
    fun `a package keeps the manifest, its modules and its vectors`() {
        val outcome = PluginPackageZip.unpack(
            "tester",
            zipOf(
                "manifest.lua" to MANIFEST,
                "feed.lua" to "return {}",
                "grouping.lua" to "return {}",
                "assets/thread.svg" to "<svg/>"
            )
        )

        val files = (outcome as PluginResult.Success).value
        assertEquals(
            setOf("manifest.lua", "feed.lua", "grouping.lua", "assets/thread.svg"),
            files.keys
        )
        assertEquals("<svg/>", files["assets/thread.svg"]?.decodeToString())
        assertEquals(MANIFEST, files["manifest.lua"]?.decodeToString())
    }

    @Test
    fun `a directory entry is bookkeeping and not a file`() {
        val outcome = PluginPackageZip.unpack(
            "tester",
            zipOf("manifest.lua" to MANIFEST, "assets/" to "", "assets/thread.svg" to "<svg/>")
        )

        // An empty directory costs nothing, so it is not the empty file the package is refused for.
        assertEquals(
            setOf("manifest.lua", "assets/thread.svg"),
            (outcome as PluginResult.Success).value.keys
        )
    }

    @Test
    fun `a name that is not one of the three a package may hold is refused`() {
        val names = listOf(
            "../evil.lua",
            "/etc/passwd.lua",
            "C:/evil.lua",
            "sub\\evil.lua",
            "notes.md",
            "thread.svg",
            "assets/sub/thread.svg",
            "assets/thread.png",
            "assets/manifest.lua",
            "Feed.lua",
            "feed.txt.lua"
        )

        names.forEach { name ->
            val reason = reason(listOf("manifest.lua" to MANIFEST, name to "x"))
            assertTrue("$name -> $reason", reason.contains("not a package file") && reason.contains(name))
        }
    }

    @Test
    fun `an archive with no manifest, or with the same file twice, is refused`() {
        assertTrue(reason(listOf("feed.lua" to "return {}")).contains("manifest.lua"))
        // Written by hand, because an archive somebody else sent can repeat a name and a real writer
        // would not: the last copy does not win and the first is not quietly overwritten.
        assertTrue(
            reason(zipOfRaw("manifest.lua" to MANIFEST, "manifest.lua" to "return {}"))
                .contains("more than once")
        )
    }

    @Test
    fun `an empty archive and an empty file are refused`() {
        assertTrue(reason(emptyList()).contains("no files"))
        assertTrue(
            reason(listOf("manifest.lua" to MANIFEST, "feed.lua" to "")).contains("is empty")
        )
    }

    @Test
    fun `a file bigger than its own kind is refused`() {
        // Sizes are counted as the bytes inflate, so a header that lies about a compressed size buys
        // nothing: each of these packs down to almost nothing and is still refused for what it grows to.
        val kinds = listOf(
            "manifest.lua" to PackageLimits.MAX_MANIFEST_BYTES,
            "feed.lua" to PackageLimits.MAX_MODULE_BYTES,
            "assets/thread.svg" to PackageLimits.MAX_ASSET_BYTES
        )

        kinds.forEach { (name, limit) ->
            val entries = listOf(
                "manifest.lua" to if (name == "manifest.lua") filler(limit.toInt() + 1) else MANIFEST,
                "feed.lua" to if (name == "feed.lua") filler(limit.toInt() + 1) else "return {}",
                "assets/thread.svg" to
                    if (name == "assets/thread.svg") filler(limit.toInt() + 1) else "<svg/>"
            )
            val reason = reason(entries)
            assertTrue("$name -> $reason", reason.contains("bigger than a package file may be"))
        }
    }

    @Test
    fun `a package bigger than its total is refused`() {
        val entries = mutableListOf("manifest.lua" to MANIFEST)
        // Each module stays under its own ceiling; it is the package that is too big.
        (1..20).forEach { index -> entries += "module$index.lua" to filler(120_000) }

        assertTrue(reason(entries).contains("unpacks to more than"))
    }

    @Test
    fun `more entries than a package may hold is refused`() {
        val entries = mutableListOf("manifest.lua" to MANIFEST)
        (1..PackageLimits.MAX_ZIP_ENTRIES + 1).forEach { index ->
            entries += "module$index.lua" to "return {}"
        }

        assertTrue(reason(entries).contains("at most ${PackageLimits.MAX_ZIP_ENTRIES}"))
    }

    @Test
    fun `more vectors than a package may ship is refused`() {
        val entries = mutableListOf("manifest.lua" to MANIFEST)
        (1..PackageLimits.MAX_ASSETS + 1).forEach { index ->
            entries += "assets/icon$index.svg" to "<svg/>"
        }

        assertTrue(reason(entries).contains("at most ${PackageLimits.MAX_ASSETS}"))
    }

    @Test
    fun `a vector that declares more than a drawing is refused`() {
        listOf(
            "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///dev/zero\">]><svg/>",
            "<svg><!DOCTYPE svg><path/></svg>",
            "<svg><!entity x \"y\"/></svg>"
        ).forEach { vector ->
            val reason = reason(listOf("manifest.lua" to MANIFEST, "assets/thread.svg" to vector))
            assertTrue(reason, reason.contains("plain vector drawing"))
        }

        // The rule is about declarations, not about the markup a glyph is actually drawn from.
        val files = PluginPackageZip.unpack(
            "tester",
            zipOf(
                "manifest.lua" to MANIFEST,
                "assets/thread.svg" to "<svg viewBox=\"0 0 24 24\"><path d=\"M4 4h16v16z\"/></svg>"
            )
        )

        assertTrue("expected success, got $files", files is PluginResult.Success)
    }

    @Test
    fun `bytes that are not an archive are refused`() {
        val notAnArchive = ByteArray(4096) { index -> (index * 31 % 251).toByte() }

        val outcome = PluginPackageZip.unpack("tester", notAnArchive)

        assertTrue(
            "expected a package error, got $outcome",
            (outcome as PluginResult.Failure).error is PluginError.InvalidPackage
        )
    }

    @Test
    fun `an archive cut short is refused`() {
        val whole = zipOf("manifest.lua" to MANIFEST, "feed.lua" to filler(20_000))
        val half = whole.copyOf(whole.size / 2)

        val outcome = PluginPackageZip.unpack("tester", half)

        assertTrue(
            "expected a truncated archive to be refused, got $outcome",
            (outcome as PluginResult.Failure).error is PluginError.InvalidPackage
        )
    }

    private companion object {
        val MANIFEST = """
            return { id = "tester", title = "T",
                     entries = { feed = { module = "feed", handler = "build" },
                                 detail = { module = "feed", handler = "build" } } }
        """.trimIndent()
    }
}
