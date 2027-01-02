package io.github.fassionfruit.gradle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ClangTypeMapperTest {
    private val types = ClangTypeMapper(
        mapOf("status" to "int", "handle" to "void *", "wide" to "long", "Point" to "struct Point", "loop" to "loop")
    )

    @Test
    fun mapsFixedWidthTypesIndependentlyOfTheirPlatformDefinition() {
        assertEquals("u64", types.map(mapOf("qualType" to "size_t", "desugaredQualType" to "unsigned long")))
        assertEquals("i64", types.map(mapOf("qualType" to "const int64_t", "desugaredQualType" to "const long")))
        assertEquals("array<u8,16>", types.map("uint8_t[16]"))
        assertEquals("pointer<i32>", types.map("const int32_t *"))
    }

    @Test
    fun mapsReturnTypes() {
        assertEquals("i32", types.mapReturnType("int32_t (int32_t, size_t)"))
        assertEquals("i32", types.mapReturnType("status (void)"))
        assertEquals("pointer<void>", types.mapReturnType("handle (void)"))
        assertEquals("pointer<struct:Point>", types.mapReturnType("Point *(int)"))
        assertNull(types.mapReturnType("int (*(void))(int)"))
    }

    @Test
    fun onlyPointersToConstCharactersAreStrings() {
        assertEquals("string", types.map("const char *"))
        assertEquals("string", types.map("const char *const"))
        assertEquals("pointer<i8>", types.map("char *const"))
    }

    @Test
    fun doesNotGuessPlatformDependentTypes() {
        assertNull(types.map("long"))
        assertNull(types.map("unsigned long"))
        assertEquals("struct:wide", types.map("wide"))
        assertEquals("struct:loop", types.map("loop"))
    }
}
