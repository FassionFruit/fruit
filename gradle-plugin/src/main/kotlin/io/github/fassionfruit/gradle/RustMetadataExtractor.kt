package io.github.fassionfruit.gradle

/** Extracts exported C ABI functions and `#[repr(C)]` aggregates from Rust source text. */
internal object RustMetadataExtractor {
    data class Metadata(
        val functions: List<Map<String, Any>>,
        val structures: List<Map<String, Any>>
    )

    private const val ATTRIBUTES = """((?:#\[(?:[^\[\]]|\[[^\[\]]*])*]\s*)+)"""
    private const val VISIBILITY = """pub(?:\s*\([^)]*\))?\s+"""

    private val aggregatePattern = Regex("""$ATTRIBUTES$VISIBILITY(struct|union)\s+(\w+)\s*\{""")
    private val functionPattern = Regex(
        """$ATTRIBUTES$VISIBILITY(?:unsafe\s+)?extern\s+(?:"C"\s+)?fn\s+(\w+)\s*\("""
    )
    private val noManglePattern = Regex("""#\[\s*(?:unsafe\s*\(\s*)?no_mangle\b""")
    private val exportNamePattern = Regex("""#\[\s*(?:unsafe\s*\(\s*)?export_name\s*=\s*"([^"]+)"""")
    private val reprPattern = Regex("""#\[\s*repr\s*\(((?:[^()]|\([^()]*\))*)\)\s*]""")
    private val fieldPattern = Regex("""(?s)^(?:$VISIBILITY)?(?:r#)?(\w+)\s*:\s*(.+)$""")
    private val leadingAttributes = Regex("""^\s*$ATTRIBUTES""")

    fun extract(source: String): Metadata {
        val code = stripComments(source)

        val aggregates = aggregatePattern.findAll(code).mapNotNull { match ->
            val packed = cLayout(match.groupValues[1]) ?: return@mapNotNull null
            val body = enclosed(code, match.range.last) ?: return@mapNotNull null
            Aggregate(match.groupValues[3], match.groupValues[2], packed, body)
        }.distinctBy { it.name }.toList()
        val names = aggregates.mapTo(mutableSetOf()) { it.name }

        val structures = aggregates.mapNotNull { aggregate ->
            // Every field is kept, private ones included, because dropping one would shift the layout.
            val fields = splitTopLevel(aggregate.body).mapIndexed { index, raw ->
                val attributes = leadingAttributes.find(raw)?.value.orEmpty()
                val field = fieldPattern.find(raw.removePrefix(attributes).trim())
                val type = field?.takeUnless { "cfg" in attributes }
                    ?.let { mapType(it.groupValues[2], names) }
                mapOf(
                    "name" to (field?.groupValues?.get(1) ?: "_$index"),
                    "type" to (type ?: "unsupported")
                )
            }
            if (fields.isEmpty()) return@mapNotNull null
            mapOf(
                "name" to aggregate.name,
                "kind" to aggregate.kind,
                "representation" to "C",
                "packed" to aggregate.packed,
                "fields" to fields
            )
        }

        val functions = functionPattern.findAll(code).mapNotNull { match ->
            val attributes = match.groupValues[1]
            val name = match.groupValues[2]
            val symbol = exportNamePattern.find(attributes)?.groupValues?.get(1)
                ?: name.takeIf { noManglePattern.containsMatchIn(attributes) }
                ?: return@mapNotNull null
            val open = match.range.last
            val rawParameters = enclosed(code, open) ?: return@mapNotNull null

            val parameters = splitTopLevel(rawParameters).mapIndexed { index, raw ->
                val parameter = raw.replace(leadingAttributes, "").trim()
                val separator = parameter.indexOf(':')
                if (separator < 1) return@mapNotNull null
                val parameterName = parameter.substring(0, separator).trim()
                    .removePrefix("mut ").trim().removePrefix("r#")
                mapOf(
                    "name" to if (parameterName == "_") "arg$index" else parameterName,
                    "type" to (mapType(parameter.substring(separator + 1), names) ?: return@mapNotNull null)
                )
            }

            val signatureEnd = code.indexOf('{', open + rawParameters.length)
            if (signatureEnd < 0) return@mapNotNull null
            val returnType = code.substring(open + rawParameters.length + 2, signatureEnd)
                .substringAfter("->", "()")
                .split(Regex("""\bwhere\b""")).first()
            mapOf(
                "name" to name,
                "symbol" to symbol,
                "abi" to "C",
                "return" to (mapType(returnType, names) ?: return@mapNotNull null),
                "parameters" to parameters
            )
        }.distinctBy { it["symbol"] }.toList()

        return Metadata(functions, structures)
    }

    /** Returns whether a `repr(C)` aggregate is packed, or `null` if its layout cannot be represented. */
    private fun cLayout(attributes: String): Boolean? {
        val options = reprPattern.findAll(attributes)
            .flatMap { splitTopLevel(it.groupValues[1]) }
            .map { it.replace(Regex("\\s"), "") }
            .toSet()
        if ("C" !in options) return null
        val modifiers = options - "C"
        return when {
            modifiers.isEmpty() -> false
            modifiers.all { it == "packed" || it == "packed(1)" } -> true
            else -> null
        }
    }

    private fun mapType(raw: String, structures: Set<String>): String? {
        val type = raw.trim()
        for (qualifier in listOf("const", "mut")) {
            val pointee = Regex("""(?s)^\*\s*$qualifier\s+(.+)$""").find(type)?.groupValues?.get(1)?.trim()
                ?: continue
            if (qualifier == "const" && pointee.substringAfterLast("::").trim() == "c_char") return "string"
            return "pointer<${mapType(pointee, structures) ?: "opaque"}>"
        }
        if (type.startsWith("[") && type.endsWith("]")) {
            val element = type.substring(1, type.length - 1).substringBeforeLast(';', "")
            val length = type.substring(1, type.length - 1).substringAfterLast(';')
                .trim().replace("_", "").removeSuffix("usize").toIntOrNull() ?: return null
            return mapType(element, structures)?.let { "array<$it,$length>" }
        }
        return when (type) {
            "()" -> "void"
            "i8", "u8" -> "i8"
            "i16", "u16" -> "i16"
            "i32", "u32" -> "i32"
            "i64", "u64" -> "i64"
            "f32" -> "f32"
            "f64" -> "f64"
            "usize" -> "u64"
            "isize" -> "i64"
            in structures -> "struct:$type"
            else -> when (type.substringAfterLast("::")) {
                "c_char", "c_schar", "c_uchar" -> "i8"
                "c_short", "c_ushort" -> "i16"
                "c_int", "c_uint" -> "i32"
                "c_longlong", "c_ulonglong" -> "i64"
                "c_float" -> "f32"
                "c_double" -> "f64"
                "c_void" -> "opaque"
                else -> null
            }
        }
    }

    /** Returns the text between the bracket at [open] and its match. */
    private fun enclosed(code: String, open: Int): String? {
        var depth = 0
        for (index in open until code.length) {
            when (code[index]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (--depth == 0) return code.substring(open + 1, index)
            }
        }
        return null
    }

    private fun splitTopLevel(text: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        text.forEachIndexed { index, ch ->
            when (ch) {
                '(', '[', '{', '<' -> depth++
                ')', ']', '}' -> depth--
                '>' -> if (text.getOrNull(index - 1) != '-') depth--
                ',' -> if (depth == 0) {
                    parts += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += text.substring(start)
        return parts.filter { it.isNotBlank() }
    }

    private val rawString = Regex("""b?r(#*)"""")
    private val charLiteral = Regex("""'(?:\\[^\n]?[^'\n]*|[^'\\\n])'""")

    /** Replaces comments with spaces while leaving string and character literals intact. */
    private fun stripComments(source: String): String {
        val result = StringBuilder(source.length)
        var index = 0
        fun copyUntil(end: Int) {
            result.append(source, index, end)
            index = end
        }
        while (index < source.length) {
            val previous = source.getOrNull(index - 1)
            val raw = if (source[index] in "br" && previous?.let { it.isLetterOrDigit() || it == '_' } != true) {
                rawString.matchAt(source, index)
            } else null
            when {
                raw != null -> {
                    val terminator = "\"" + raw.groupValues[1]
                    val end = source.indexOf(terminator, raw.range.last + 1)
                    copyUntil(if (end < 0) source.length else end + terminator.length)
                }
                source[index] == '"' -> {
                    var end = index + 1
                    while (end < source.length && source[end] != '"') end += if (source[end] == '\\') 2 else 1
                    copyUntil(minOf(end + 1, source.length))
                }
                source[index] == '\'' -> copyUntil(
                    charLiteral.matchAt(source, index)?.range?.last?.plus(1) ?: (index + 1)
                )
                source.startsWith("//", index) -> {
                    index = source.indexOf('\n', index).let { if (it < 0) source.length else it }
                }
                source.startsWith("/*", index) -> {
                    var depth = 0
                    do {
                        when {
                            source.startsWith("/*", index) -> { depth++; index += 2 }
                            source.startsWith("*/", index) -> { depth--; index += 2 }
                            else -> index++
                        }
                    } while (depth > 0 && index < source.length)
                    result.append(' ')
                }
                else -> copyUntil(index + 1)
            }
        }
        return result.toString()
    }

    private data class Aggregate(val name: String, val kind: String, val packed: Boolean, val body: String)
}
