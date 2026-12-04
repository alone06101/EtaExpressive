package io.github.mangi.eta.agent.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageIntentTest {
    @Test
    fun countQuantifiersAreRecognized() {
        listOf(
            "来几张Miku的高质量作品",
            "来两张猫的图",
            "画几张风景",
            "帮我画一只橘猫",
            "生成图片：赛博朋克街道",
        ).forEach { assertTrue(it, ImageIntent.wantsImage(it)) }
    }

    @Test
    fun diagramRequestsStayText() {
        listOf(
            "画个流程图说明这个流程",
            "这张图里的字是什么",
            "怎么画二次元头像",
        ).forEach { assertFalse(it, ImageIntent.wantsImage(it)) }
    }
}
