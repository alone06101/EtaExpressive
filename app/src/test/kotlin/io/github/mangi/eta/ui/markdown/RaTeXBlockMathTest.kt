package io.github.mangi.eta.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 块公式识别：只有「整段就是一个完整公式」才交给 RaTeX。
 *
 * 流式生成到一半时是未闭合形态（块定界符只有一个），必须继续走文本路径，
 * 否则会闪、会报错。
 */
class RaTeXBlockMathTest {
    private val fence = "$$"

    @Test
    fun standaloneFormulaIsRecognized() {
        assertEquals("x^2", blockMathLatex(fence + "x^2" + fence))
        assertEquals("\\frac{1}{2}", blockMathLatex(fence + " \\frac{1}{2} " + fence))
    }

    @Test
    fun unclosedStreamingFormulaFallsBackToText() {
        assertNull(blockMathLatex(fence + "\\frac{1}{"))
        assertNull(blockMathLatex(fence + ""))
    }

    @Test
    fun formulaMixedWithProseStaysText() {
        assertNull(blockMathLatex("前文 " + fence + "x^2" + fence))
        assertNull(blockMathLatex(fence + "x^2" + fence + " 后文"))
    }
}
