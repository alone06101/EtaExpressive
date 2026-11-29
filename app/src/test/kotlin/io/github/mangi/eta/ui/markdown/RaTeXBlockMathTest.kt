package io.github.mangi.eta.ui.markdown

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 代码块里的公式识别。
 *
 * 两条入口都要覆盖：解析层把独占一段的公式转成 isMath=true 的代码块；
 * 模型自己写 latex/tex 代码块时没有这个标记，只能靠语言名。
 */
class RaTeXBlockMathTest {

    private fun code(text: String, language: String?, isMath: Boolean = false) =
        MarkdownCode(offset = 0, language = language, text = AnnotatedString(text), isMath = isMath)

    @Test
    fun parsedBlockMathIsRecognized() {
        assertEquals("x^2", codeBlockMathLatex(code("x^2", "math", isMath = true)))
    }

    @Test
    fun latexFenceIsRecognizedEvenWithoutMathFlag() {
        val formula = "\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}"
        assertEquals(formula, codeBlockMathLatex(code(formula, "latex")))
        assertEquals(formula, codeBlockMathLatex(code(formula, "TeX")))
    }

    @Test
    fun surroundingFencesAreStripped() {
        assertEquals("x^2", codeBlockMathLatex(code("\\[\nx^2\n\\]", "latex")))
        // 直接写两个美元符再接标识符会被 Kotlin 当成字符串模板，分片拼接。
        val fence = "$"
        assertEquals("x^2", codeBlockMathLatex(code(fence + fence + "x^2" + fence + fence, "latex")))
    }

    @Test
    fun ordinaryCodeAndEmptyMathStayText() {
        assertNull(codeBlockMathLatex(code("val x = 1", "kotlin")))
        assertNull(codeBlockMathLatex(code("", "latex")))
        assertNull(codeBlockMathLatex(code("x^2", null)))
    }
}
