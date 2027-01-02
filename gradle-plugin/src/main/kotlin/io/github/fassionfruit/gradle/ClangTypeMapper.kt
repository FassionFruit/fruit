package io.github.fassionfruit.gradle

/** Maps C types reported by Clang to FassionFruit metadata types. */
internal class ClangTypeMapper(private val typedefs: Map<String, String> = emptyMap()) {

    /** Maps the `type` object of a Clang AST node, or returns `null` if the type is unsupported. */
    fun map(type: Map<*, *>): String? {
        val written = type["qualType"] as? String
        // Fixed-width names are portable, while their desugared form may be a platform-dependent C long.
        written?.let(::map)?.takeUnless { it.startsWith("struct:") }?.let { return it }
        return (type["desugaredQualType"] as? String ?: written)?.let(::map)
    }

    /** Maps the return type in a Clang function type such as `int32_t (int32_t, int32_t)`. */
    fun mapReturnType(functionType: String): String? {
        // "int (*(void))(int)" returns a function pointer rather than an int.
        if (functionType.substringAfter('(', "").trimStart().startsWith("*")) return null
        return map(functionType.substringBefore('('))
    }

    fun map(rawType: String): String? = map(rawType, emptySet())

    private fun map(rawType: String, resolving: Set<String>): String? {
        val type = rawType.replace(Regex("\\b(const|volatile|restrict|__restrict)\\b"), "")
            .replace(Regex("\\s+"), " ").trim()
        val array = Regex("^(.+)\\[(\\d+)]$").matchEntire(type)
        if (array != null) {
            val element = map(array.groupValues[1], resolving) ?: return null
            return "array<$element,${array.groupValues[2]}>"
        }
        if (type.endsWith("*")) {
            val pointee = type.removeSuffix("*").trim()
            val constPointee = Regex("\\bconst\\b").containsMatchIn(rawType.substringBeforeLast('*'))
            if (constPointee && pointee == "char") return "string"
            val mapped = map(pointee, resolving)
                ?: "struct:${pointee.removePrefix("struct ").removePrefix("union ")}"
            return "pointer<$mapped>"
        }
        if (type.startsWith("struct ") || type.startsWith("union ")) {
            return "struct:${type.substringAfter(' ')}"
        }
        return when (type) {
            "void" -> "void"
            "char", "signed char", "int8_t" -> "i8"
            "unsigned char", "uint8_t" -> "u8"
            "short", "short int", "signed short", "signed short int", "int16_t" -> "i16"
            "unsigned short", "unsigned short int", "uint16_t" -> "u16"
            "int", "signed", "signed int", "int32_t" -> "i32"
            "unsigned", "unsigned int", "uint32_t" -> "u32"
            "long long", "long long int", "signed long long", "signed long long int", "int64_t" -> "i64"
            "unsigned long long", "unsigned long long int", "uint64_t" -> "u64"
            "size_t", "uintptr_t" -> "u64"
            "ssize_t", "intptr_t", "ptrdiff_t" -> "i64"
            "float" -> "f32"
            "double" -> "f64"
            "long" -> null
            else -> {
                if (!type.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) return null
                val target = typedefs[type]?.takeIf { type !in resolving }
                    ?.let { map(it, resolving + type) }
                    ?.takeUnless { it.startsWith("struct:") }
                target ?: "struct:$type"
            }
        }
    }
}
