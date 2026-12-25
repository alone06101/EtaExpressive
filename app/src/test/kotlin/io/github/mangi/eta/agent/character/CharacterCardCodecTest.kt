package io.github.mangi.eta.agent.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32

class CharacterCardCodecTest {

    @Test
    fun parsesV2JsonWithNestedData() {
        val json = """
            {"spec":"chara_card_v2","spec_version":"2.0","data":{
              "name":"Rin","description":"冷静的图书管理员","personality":"克制",
              "first_mes":"你来了。","mes_example":"<START>","tags":["cool"],
              "extensions":{"world":"library"}
            }}
        """.trimIndent()
        val card = CharacterCardCodec.parseJson(json)
        assertNotNull(card)
        assertEquals("Rin", card!!.name)
        assertEquals("冷静的图书管理员", card.description)
        assertEquals("你来了。", card.firstMessage)
    }

    @Test
    fun parsesPngWithCharaTextChunk() {
        val payload = """{"name":"Kai","description":"灯塔守望者","first_mes":"风大了。"}"""
        val encoded = Base64.getEncoder().encodeToString(payload.toByteArray())
        val png = pngWithTextChunk("chara", encoded)
        val card = CharacterCardCodec.parsePng(png)
        assertNotNull(card)
        assertEquals("Kai", card!!.name)
        assertEquals("风大了。", card.firstMessage)
    }

    @Test
    fun injectorOnlyAddsLoreEntriesMentionedInQuestion() {
        val card = CharacterCard(
            id = "c1",
            name = "Kai",
            description = "灯塔守望者",
            lorebook = mapOf("灯塔" to "只在夜里点亮", "海雾" to "会吞掉声音"),
        )
        val hit = CharacterCardInjector.blockFor(card, "灯塔今天亮了吗")
        assertTrue(hit.contains("灯塔：只在夜里点亮"))
        assertTrue(!hit.contains("海雾：会吞掉声音"))

        val miss = CharacterCardInjector.blockFor(card, "今天天气不错")
        assertTrue(!miss.contains("世界书："))
    }

    @Test
    fun prefersCcv3WhenBothBlocksExist() {
        val charaEncoded = Base64.getEncoder().encodeToString(
            """{"name":"FromChara","description":"旧块"}""".toByteArray(),
        )
        val ccv3Encoded = Base64.getEncoder().encodeToString(
            """{"spec":"chara_card_v3","spec_version":"3.0","data":{"name":"FromCcv3","description":"新块"}}""".toByteArray(),
        )
        // 文件里 chara 在前、ccv3 在后：应优先读 ccv3
        val png = pngWithTextChunks(listOf("chara" to charaEncoded, "ccv3" to ccv3Encoded))
        val card = CharacterCardCodec.parsePng(png)
        assertNotNull(card)
        assertEquals("FromCcv3", card!!.name)
    }

    @Test
    fun corruptCcv3FailsInsteadOfFallingBackToChara() {
        val charaEncoded = Base64.getEncoder().encodeToString("""{"name":"FromChara"}""".toByteArray())
        val badCcv3 = Base64.getEncoder().encodeToString("{not-json".toByteArray())
        val png = pngWithTextChunks(listOf("chara" to charaEncoded, "ccv3" to badCcv3))
        val result = CharacterCardCodec.parsePngDetailed(png)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("ccv3"))
    }

    private fun pngWithTextChunks(chunks: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        chunks.forEach { (keyword, value) ->
            val data = (keyword + "\u0000" + value).toByteArray(Charsets.UTF_8)
            out.write(intBytes(data.size))
            out.write("tEXt".toByteArray(Charsets.US_ASCII))
            out.write(data)
            val crc = CRC32()
            crc.update("tEXt".toByteArray(Charsets.US_ASCII))
            crc.update(data)
            out.write(intBytes(crc.value.toInt()))
        }
        out.write(intBytes(0))
        out.write("IEND".toByteArray(Charsets.US_ASCII))
        val iendCrc = CRC32()
        iendCrc.update("IEND".toByteArray(Charsets.US_ASCII))
        out.write(intBytes(iendCrc.value.toInt()))
        return out.toByteArray()
    }

    private fun pngWithTextChunk(keyword: String, value: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val data = (keyword + "\u0000" + value).toByteArray(Charsets.UTF_8)
        out.write(intBytes(data.size))
        out.write("tEXt".toByteArray(Charsets.US_ASCII))
        out.write(data)
        val crc = CRC32()
        crc.update("tEXt".toByteArray(Charsets.US_ASCII))
        crc.update(data)
        out.write(intBytes(crc.value.toInt()))
        // IEND
        out.write(intBytes(0))
        out.write("IEND".toByteArray(Charsets.US_ASCII))
        val iendCrc = CRC32()
        iendCrc.update("IEND".toByteArray(Charsets.US_ASCII))
        out.write(intBytes(iendCrc.value.toInt()))
        return out.toByteArray()
    }

    private fun intBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )
}
