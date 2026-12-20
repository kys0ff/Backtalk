package com.iremindme.app.data.share

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.domain.model.SharedContentKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ShareIntentParserTest {

    private lateinit var context: Application
    private lateinit var parser: ShareIntentParser

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        parser = ShareIntentParser(context)
    }

    @Test
    fun `parse returns null for null, unsupported actions, and empty share intents`() {
        assertNull(parser.parse(null))
        assertNull(parser.parse(Intent(Intent.ACTION_VIEW).setData(Uri.parse("https://example.com"))))
        assertNull(parser.parse(Intent(Intent.ACTION_MAIN)))
        assertNull(parser.parse(Intent(Intent.ACTION_SEND).setType("text/plain")))
        assertNull(
            parser.parse(
                Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "   ")
            )
        )
        assertNull(
            parser.parse(
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType("*/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf<Uri>())
            )
        )
    }

    @Test
    fun `parse handles ACTION_SEND plain text and URLs`() {
        val plainIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shopping")
            putExtra(Intent.EXTRA_TEXT, "Pick up coffee beans")
        }
        val plainPayload = parser.parse(plainIntent)
        assertNotNull(plainPayload)
        assertEquals(SharedContentKind.TEXT, plainPayload?.kind)
        assertEquals("Shopping", plainPayload?.title)
        assertEquals("Pick up coffee beans", plainPayload?.text)
        assertNull(plainPayload?.extractedUrl)
        assertTrue(plainPayload?.uris.orEmpty().isEmpty())

        val linkIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, "Android Docs")
            putExtra(Intent.EXTRA_TEXT, "Read this guide: https://developer.android.com/guide?tab=1")
        }
        val linkPayload = parser.parse(linkIntent)
        assertNotNull(linkPayload)
        assertEquals(SharedContentKind.LINK, linkPayload?.kind)
        assertEquals("Android Docs", linkPayload?.title)
        assertEquals("https://developer.android.com/guide?tab=1", linkPayload?.extractedUrl)
    }

    @Test
    fun `parse classifies single ACTION_SEND streams across image, audio, video, pdf, document, and arbitrary files`() {
        data class Case(
            val fileName: String,
            val intentMime: String,
            val expectedKind: SharedContentKind
        )

        val cases = listOf(
            Case("photo.jpg", "image/jpeg", SharedContentKind.IMAGE),
            Case("diagram.png", "image/*", SharedContentKind.IMAGE),
            Case("podcast.mp3", "audio/mpeg", SharedContentKind.AUDIO),
            Case("clip.mp4", "video/mp4", SharedContentKind.VIDEO),
            Case("manual.pdf", "application/pdf", SharedContentKind.PDF),
            Case(
                "proposal.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                SharedContentKind.DOCUMENT
            ),
            Case("notes.md", "text/markdown", SharedContentKind.DOCUMENT),
            Case("data.csv", "text/csv", SharedContentKind.DOCUMENT),
            Case("payload.json", "application/json", SharedContentKind.DOCUMENT),
            Case("archive.bin", "*/*", SharedContentKind.FILE)
        )

        cases.forEach { case ->
            val uri = Uri.fromFile(File(context.cacheDir, case.fileName))
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = case.intentMime
                putExtra(Intent.EXTRA_STREAM, uri)
            }
            val parsed = parser.parse(intent)
            assertNotNull("Expected payload for ${case.fileName}", parsed)
            assertEquals("Kind mismatch for ${case.fileName}", case.expectedKind, parsed?.kind)
            assertEquals(1, parsed?.uris?.size)
            assertEquals(case.fileName, parsed?.uris?.single()?.displayName)
            assertEquals(case.expectedKind, parsed?.uris?.single()?.kind)
        }
    }

    @Test
    fun `parse handles ACTION_SEND_MULTIPLE for homogeneous and mixed streams`() {
        val img1 = Uri.fromFile(File(context.cacheDir, "one.jpg"))
        val img2 = Uri.fromFile(File(context.cacheDir, "two.png"))
        val multiImages = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(img1, img2))
        }
        val imagePayload = parser.parse(multiImages)
        assertEquals(SharedContentKind.IMAGE, imagePayload?.kind)
        assertEquals(2, imagePayload?.uris?.size)

        val pdfUri = Uri.fromFile(File(context.cacheDir, "slides.pdf"))
        val audioUri = Uri.fromFile(File(context.cacheDir, "memo.m4a"))
        val unknownUri = Uri.fromFile(File(context.cacheDir, "blob.dat"))
        val mixedIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_TEXT, "Bundle caption")
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                arrayListOf(img1, pdfUri, audioUri, unknownUri)
            )
        }
        val mixedPayload = parser.parse(mixedIntent)
        assertNotNull(mixedPayload)
        assertEquals(SharedContentKind.MIXED, mixedPayload?.kind)
        assertEquals("Bundle caption", mixedPayload?.text)
        assertEquals(
            listOf(
                SharedContentKind.IMAGE,
                SharedContentKind.PDF,
                SharedContentKind.AUDIO,
                SharedContentKind.FILE
            ),
            mixedPayload?.uris?.map { it.kind }
        )
    }

    @Test
    fun `parse falls back to ClipData for URIs and text when extras are absent`() {
        val clipUri = Uri.fromFile(File(context.cacheDir, "clipped.pdf"))
        val clipUriIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            clipData = ClipData.newRawUri("pdf", clipUri)
        }
        val uriPayload = parser.parse(clipUriIntent)
        assertNotNull(uriPayload)
        assertEquals(SharedContentKind.PDF, uriPayload?.kind)
        assertEquals(listOf(clipUri), uriPayload?.uris?.map { it.uri })

        val clipTextIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            clipData = ClipData.newPlainText("url", "Check https://example.org/vault")
        }
        val textPayload = parser.parse(clipTextIntent)
        assertNotNull(textPayload)
        assertEquals(SharedContentKind.LINK, textPayload?.kind)
        assertEquals("https://example.org/vault", textPayload?.extractedUrl)
    }
}
