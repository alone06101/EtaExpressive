package io.github.mangi.eta.agent.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class CharacterBindingStoreTest {
    private fun tempFile(): File =
        File(createTempDirectory("bindings").toFile(), "bindings.json")

    @Test
    fun bindAndUnbindRoundTrip() {
        val file = tempFile()
        assertTrue(CharacterBindingStore.read(file).isEmpty())
        CharacterBindingStore.write(file, mapOf("conv-1" to "card-a"))
        assertEquals("card-a", CharacterBindingStore.read(file)["conv-1"])
        CharacterBindingStore.write(file, CharacterBindingStore.read(file) - "conv-1")
        assertTrue(CharacterBindingStore.read(file).isEmpty())
    }

    @Test
    fun explicitNoCharacterBeatsGlobalCard() {
        org.junit.Assert.assertNull(
            CharacterBindingStore.resolveCardId(CharacterBindingStore.NO_CHARACTER, "global-card"),
        )
        org.junit.Assert.assertEquals(
            "global-card", CharacterBindingStore.resolveCardId(null, "global-card"),
        )
        org.junit.Assert.assertEquals(
            "card-b", CharacterBindingStore.resolveCardId("card-b", "global-card"),
        )
        org.junit.Assert.assertNull(CharacterBindingStore.resolveCardId(null, ""))
    }

    @Test
    fun corruptFileReadsAsNoBinding() {
        val file = tempFile()
        file.writeText("{not-json", Charsets.UTF_8)
        assertTrue("坏绑定文件不该让对话发不出去", CharacterBindingStore.read(file).isEmpty())
    }

    @Test
    fun blankValuesAreIgnored() {
        val file = tempFile()
        file.writeText("""{"conv-1":"","conv-2":"card-b"}""", Charsets.UTF_8)
        assertEquals(setOf("conv-2"), CharacterBindingStore.read(file).keys)
    }
}
