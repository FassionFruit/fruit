package io.github.fassionfruit.gradle

import org.gradle.api.GradleException
import java.io.File

internal data class NativeLibraryDeclaration(
    val name: String,
    val path: String,
    val packageName: String
) {
    val qualifiedName: String get() = "$packageName.$name"
}

internal object NativeDslParser {
    fun parse(file: File): List<NativeLibraryDeclaration> {
        val parser = Parser(file, file.readText())
        return parser.parse()
    }

    private class Parser(private val file: File, private val source: String) {
        private var index = 0

        fun parse(): List<NativeLibraryDeclaration> {
            val declarations = mutableListOf<NativeLibraryDeclaration>()
            skipTrivia()
            while (!atEnd()) {
                val declarationName = readIdentifier()
                val explicitName = declarationName == "NativeLibrary"
                skipTrivia()
                expect('(')
                val values = linkedMapOf<String, String>()
                skipTrivia()
                while (peek() != ')') {
                    val key = readIdentifier()
                    val allowedProperties = if (explicitName) setOf("name", "path", "package") else setOf("path", "package")
                    if (key !in allowedProperties) fail("Unknown ${if (explicitName) "NativeLibrary" else declarationName} property '$key'")
                    if (values.containsKey(key)) fail("Duplicate NativeLibrary property '$key'")
                    skipTrivia()
                    expect('=')
                    skipTrivia()
                    values[key] = readString()
                    skipTrivia()
                    if (peek() == ',') {
                        index++
                        skipTrivia()
                    } else if (peek() != ')') {
                        fail("Expected ',' or ')' after '$key'")
                    }
                }
                expect(')')
                val name = if (explicitName) {
                    values["name"] ?: fail("Missing required property 'name'")
                } else {
                    declarationName
                }
                val path = values["path"] ?: fail("Missing required property 'path'")
                val packageName = values["package"] ?: fail("Missing required property 'package'")
                if (!name.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) fail("Invalid Java class name '$name'")
                if (path.isBlank()) fail("Native library path must not be blank")
                if (!packageName.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*"))) {
                    fail("Invalid Java package '$packageName'")
                }
                declarations += NativeLibraryDeclaration(name, path, packageName)
                skipTrivia()
            }
            return declarations
        }

        private fun readIdentifier(): String {
            val start = index
            if (peek()?.let { it == '_' || it == '$' || it.isLetter() } != true) fail("Expected property name")
            index++
            while (peek()?.let { it == '_' || it == '$' || it.isLetterOrDigit() } == true) index++
            return source.substring(start, index)
        }

        private fun readString(): String {
            expect('"')
            val value = StringBuilder()
            while (true) {
                val ch = peek() ?: fail("Unterminated string")
                index++
                when (ch) {
                    '"' -> return value.toString()
                    '\\' -> {
                        val escaped = peek() ?: fail("Unterminated escape sequence")
                        index++
                        value.append(when (escaped) {
                            '"' -> '"'
                            '\\' -> '\\'
                            'n' -> '\n'
                            'r' -> '\r'
                            't' -> '\t'
                            else -> fail("Unsupported escape sequence \\$escaped")
                        })
                    }
                    '\n', '\r' -> fail("String literals cannot span lines")
                    else -> value.append(ch)
                }
            }
        }

        private fun skipTrivia() {
            while (!atEnd()) {
                if (peek()?.isWhitespace() == true) {
                    index++
                } else if (source.startsWith("//", index)) {
                    index = source.indexOf('\n', index).let { if (it < 0) source.length else it + 1 }
                } else if (source.startsWith("/*", index)) {
                    val end = source.indexOf("*/", index + 2)
                    if (end < 0) fail("Unterminated block comment")
                    index = end + 2
                } else break
            }
        }

        private fun expectWord(word: String) {
            if (!source.startsWith(word, index) || source.getOrNull(index + word.length)?.let { it == '_' || it == '$' || it.isLetterOrDigit() } == true) {
                fail("Expected '$word'")
            }
            index += word.length
        }

        private fun expect(ch: Char) {
            if (peek() != ch) fail("Expected '$ch'")
            index++
        }

        private fun peek(): Char? = source.getOrNull(index)
        private fun atEnd(): Boolean = index >= source.length
        private fun fail(message: String): Nothing = throw GradleException("${file.path}:${index + 1}: $message")
    }
}
