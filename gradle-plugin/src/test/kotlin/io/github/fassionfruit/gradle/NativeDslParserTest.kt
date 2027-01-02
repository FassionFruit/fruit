package io.github.fassionfruit.gradle

import org.gradle.api.GradleException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class NativeDslParserTest {
    @TempDir
    lateinit var directory: File

    private fun parse(text: String) =
        NativeDslParser.parse(directory.resolve("Libraries.native").apply { writeText(text) })

    @Test
    fun parsesBothDeclarationForms() {
        assertEquals(
            listOf(
                NativeLibraryDeclaration("First", "one", "a.b"),
                NativeLibraryDeclaration("Second", "two", "c")
            ),
            parse(
                """
                // comment
                NativeLibrary(name = "First", path = "one", package = "a.b")
                Second(path = "two", /* inline */ package = "c",)
                """
            )
        )
    }

    @Test
    fun reportsLineAndColumn() {
        val exception = assertThrows(GradleException::class.java) {
            parse("First(path = \"one\", package = \"a\")\nSecond(unknown = \"x\")")
        }

        assertTrue(exception.message!!.contains("Libraries.native:2:15: Unknown Second property 'unknown'"), exception.message)
    }
}
