package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginMessage
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.referencedIcons
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The import path run against a package this app did not write.
 *
 * Nothing is committed here, because the app ships no view modes: the only honest package is one this
 * machine already has, so the path is handed over from outside and everything is skipped without it. The
 * gate is worth having because a grammar this wide is only proven by something authored without the host's
 * source in front of the author — a fixture written to match the coercion would prove the coercion twice
 * over and the real world once, which is the part that keeps going missing.
 */
class RealPackageImportTest {

    private class HandedOver(
        val files: Map<String, ByteArray>,
        val manifest: PluginManifest,
        val runtime: PluginRuntime,
        val snapshot: JournalSnapshot
    )

    /** Unpacks, opens and runs the archive `BACKTALK_REAL_PACKAGE` names, exactly as an import would. */
    private fun handedOver(): HandedOver {
        val path = System.getenv(ENV_PATH).orEmpty()
        assumeTrue("no package was handed over, so there is nothing real to check", path.isNotBlank())
        val archive = File(path)
        assumeTrue("no package at $path", archive.isFile)

        val bytes = archive.readBytes()
        // The picker refuses a file this big before reading it, so an archive that reaches here could never
        // be filed and read back either.
        assertTrue(
            "an archive of ${bytes.size} bytes could never be read back",
            bytes.size.toLong() <= PackageLimits.MAX_ZIP_BYTES
        )

        val name = archive.name
        val files = when (val unpacked = PluginPackageZip.unpack(name, bytes)) {
            is PluginResult.Failure -> error("the archive did not unpack: ${unpacked.error}")
            is PluginResult.Success -> unpacked.value
        }
        val limits = ApiLimits()
        val factory = LuaRuntimeFactory(MemoryPluginSourceReader(files), limits)
        val manifest = when (val inspected = factory.inspectPackage(name, files)) {
            is PluginResult.Failure -> error("the package did not open: ${inspected.error}")
            is PluginResult.Success -> inspected.value
        }
        // Opened again through the path an installed package takes, where the id a manifest declares has to
        // agree with the one it is filed under — which is the promise an import keeps, not the package's.
        val runtime = when (val created = factory.create(PluginSource.Candidate(manifest.id))) {
            is PluginResult.Failure -> error("the installed package did not open: ${created.error}")
            is PluginResult.Success -> created.value
        }
        return HandedOver(files, manifest, runtime, snapshot(limits))
    }

    @Test
    fun `the real package imports and runs both of its entries`() {
        val handed = handedOver()
        val settings = PluginSettings.of(handed.manifest)

        val feed = handed.runtime.buildFeed(handed.snapshot, settings)
        val detail = handed.runtime.buildDetail(handed.snapshot, FOCUS_ID, settings)

        assertTrue("the feed failed: $feed", feed is PluginResult.Success)
        assertTrue("the detail failed: $detail", detail is PluginResult.Success)
        assertTrue("a journal this varied drew no rows at all", (feed as PluginResult.Success).value.rows.isNotEmpty())
    }

    @Test
    fun `the real package ships every glyph its documents name`() {
        val handed = handedOver()
        val defaults = PluginSettings.of(handed.manifest)
        // Answers a person who opened the options would have given, so the drawing code behind each choice
        // is walked as well and not only the one the package defaults to.
        val chosen = PluginSettings.of(
            handed.manifest,
            mapOf(
                "feed_lines" to OptionValue.Number(40.0),
                "feed_style" to OptionValue.Text("caption"),
                "show_media" to OptionValue.Flag(false)
            )
        )

        val documents = listOf(
            handed.runtime.buildFeed(handed.snapshot, defaults),
            handed.runtime.buildFeed(handed.snapshot, chosen),
            handed.runtime.buildDetail(handed.snapshot, FOCUS_ID, defaults)
        ).map { outcome ->
            assertTrue("a document failed: $outcome", outcome is PluginResult.Success)
            (outcome as PluginResult.Success).value
        }

        val names = documents.flatMap { it.referencedIcons() }.toSet() + handed.manifest.icon?.name.orEmpty()
        // An empty set would only mean the package drew no art anywhere, which proves nothing about the art.
        val shipped = names.filter(String::isNotEmpty)
        assertTrue("the package named no glyph at all, so this checked nothing", shipped.isNotEmpty())
        shipped.forEach { glyph ->
            val relative = "${PackageLimits.ASSET_DIR}/$glyph"
            assertTrue("the package wears $relative, which it does not ship", relative in handed.files)
        }
    }

    /** Rows that reach every branch a view mode can take: replies, an edit, media, a voice, a pin, a reminder. */
    private fun snapshot(limits: ApiLimits): JournalSnapshot {
        val day = 24L * 60L * 60L * 1000L
        val start = 1_730_000_000_000L
        val messages = (1..10).map { index ->
            PluginMessage(
                id = index.toString(),
                seq = index,
                timestamp = start + day * index,
                text = "Message number $index, written long enough to be wrapped over more than one line.",
                repliedToId = when {
                    index in 3..5 -> "1"
                    index == 8 -> "6"
                    else -> null
                },
                editedText = "Number $index, rewritten once.".takeIf { index == 4 },
                voicePath = "/voices/$index.ogg".takeIf { index == 2 },
                voiceDuration = 4_000L.takeIf { index == 2 },
                mediaPath = "/media/$index.jpg".takeIf { index == 7 },
                mediaType = "image".takeIf { index == 7 },
                isReminder = index == 9,
                isPinned = index == 10
            )
        }
        return JournalSnapshot(messages, revision = 1L, maxRows = limits.maxRows)
    }

    private companion object {
        const val ENV_PATH = "BACKTALK_REAL_PACKAGE"
        const val FOCUS_ID = "3"
    }
}
