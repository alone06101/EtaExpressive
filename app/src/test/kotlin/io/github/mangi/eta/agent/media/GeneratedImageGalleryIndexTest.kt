package io.github.mangi.eta.agent.media

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratedImageGalleryIndexTest {
    @Test
    fun onlyGeneratedImagesAreListedNewestFirst() {
        val root = createTempDirectory("gallery").toFile()
        val convA = File(root, "conv-a").apply { mkdirs() }
        val convB = File(root, "conv-b").apply { mkdirs() }
        val older = File(convA, "uuid-generated-1.png").apply {
            writeBytes(ByteArray(4)); setLastModified(1_000)
        }
        val newer = File(convB, "uuid-generated-2.webp").apply {
            writeBytes(ByteArray(8)); setLastModified(2_000)
        }
        File(convA, "uuid-photo.png").apply { writeBytes(ByteArray(4)) }
        File(convA, "notes.txt").apply { writeText("x") }

        val items = GeneratedImageGalleryIndex.scan(root)

        assertEquals(2, items.size)
        assertEquals(listOf(newer.absolutePath, older.absolutePath), items.map { it.file.absolutePath })
        assertEquals("conv-b", items.first().conversationId)
        assertEquals(2_000L, items.first().modifiedAt)
        assertEquals(8L, items.first().sizeBytes)
    }

    @Test
    fun missingRootYieldsEmptyList() {
        assertTrue(GeneratedImageGalleryIndex.scan(File("/nonexistent/gallery")).isEmpty())
    }
}
