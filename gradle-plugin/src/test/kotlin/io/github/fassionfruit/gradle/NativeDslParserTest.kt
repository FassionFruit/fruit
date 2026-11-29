package io.github.fassionfruit.gradle

import org.gradle.api.GradleException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.nio.file.Files

class NativeDslParserTest {
    @Test
    fun parsesMultipleDeclarationsAndComments() {
        val file = Files.createTempFile("bindings", ".native").toFile()
        try {
            file.writeText("""// examples
                NativeLibrary(name = "CExample", path = "native_example", package = "examples.c")
                /* shorthand syntax */ RustExample(
                    path = "native_example_rust",
                    package = "examples.rust",
                )
            """.trimIndent())
            assertEquals(
                listOf(
                    NativeLibraryDeclaration("CExample", "native_example", "examples.c"),
                    NativeLibraryDeclaration("RustExample", "native_example_rust", "examples.rust")
                ),
                NativeDslParser.parse(file)
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsMissingAndDuplicateProperties() {
        val file = Files.createTempFile("bindings", ".native").toFile()
        try {
            file.writeText("""NativeLibrary(name = "OnlyName")""")
            assertThrows(GradleException::class.java) { NativeDslParser.parse(file) }
            file.writeText("""NativeLibrary(name = "A", name = "B", path = "a", package = "a")""")
            assertThrows(GradleException::class.java) { NativeDslParser.parse(file) }
        } finally {
            file.delete()
        }
    }
}
