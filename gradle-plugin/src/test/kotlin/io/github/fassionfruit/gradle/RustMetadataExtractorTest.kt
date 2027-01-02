package io.github.fassionfruit.gradle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RustMetadataExtractorTest {
    private fun functions(source: String) = RustMetadataExtractor.extract(source).functions.associate { function ->
        val parameters = (function["parameters"] as List<*>).map { (it as Map<*, *>)["name"] to it["type"] }
        function["symbol"] to (parameters to function["return"])
    }

    private fun fields(source: String) = RustMetadataExtractor.extract(source).structures.associate { structure ->
        structure["name"] to (structure["fields"] as List<*>).map { (it as Map<*, *>)["name"] to it["type"] }
    }

    @Test
    fun supportsEveryExportAttributeForm() {
        val result = functions(
            """
            #[no_mangle]
            pub extern "C" fn first(mut a: i32, _: usize,) -> i32 { a }
            #[unsafe(no_mangle)]
            #[allow(clippy::missing_safety_doc)]
            pub unsafe extern "C" fn second(text: *const std::ffi::c_char) { }
            #[unsafe(export_name = "renamed")]
            pub extern "C" fn third(data: *mut u8) -> core::ffi::c_int { 0 }
            pub extern "C" fn mangled() {}
            """
        )

        assertEquals(
            mapOf(
                "first" to (listOf("a" to "i32", "arg1" to "u64") to "i32"),
                "second" to (listOf("text" to "string") to "void"),
                "renamed" to (listOf("data" to "pointer<i8>") to "i32")
            ),
            result
        )
    }

    @Test
    fun ignoresCommentedOutCodeButKeepsLiterals() {
        val result = functions(
            """
            // #[no_mangle] pub extern "C" fn line() {}
            /* /* nested */ #[no_mangle] pub extern "C" fn block() {} */
            const URL: &str = "https://example.com"; const QUOTE: char = '"';
            #[no_mangle]
            pub extern "C" fn real(value: i32 /* input, */) -> i32 { value }
            """
        )

        assertEquals(setOf("real"), result.keys)
    }

    @Test
    fun skipsUnsupportedSignatures() {
        val result = functions(
            """
            #[no_mangle]
            pub extern "C" fn apply(callback: Option<extern "C" fn(i32, i32) -> i32>, value: i32) -> i32 { 0 }
            #[no_mangle]
            pub extern "C" fn flag(value: bool) {}
            """
        )

        assertEquals(emptySet<Any>(), result.keys)
    }

    @Test
    fun keepsPrivateFieldsBecauseTheyAffectTheLayout() {
        val result = fields(
            """
            #[repr(C)]
            #[derive(Clone, Copy)]
            pub struct Record {
                /// Documented, with a comma.
                pub id: i32,
                hidden: f64,
                pub(crate) next: *mut Record,
                values: [u16; 1_0],
            }
            """
        )

        assertEquals(
            mapOf(
                "Record" to listOf(
                    "id" to "i32", "hidden" to "f64",
                    "next" to "pointer<struct:Record>", "values" to "array<i16,10>"
                )
            ),
            result
        )
    }

    @Test
    fun acceptsOnlyRepresentableLayouts() {
        val result = RustMetadataExtractor.extract(
            """
            #[repr(C, packed)] pub struct Packed { pub a: i8 }
            #[repr(C, packed(2))] pub struct PackedTwo { pub a: i8 }
            #[repr(C, align(16))] pub struct Aligned { pub a: i8 }
            pub struct RustLayout { pub a: i8 }
            #[repr(C)] pub struct Conditional { #[cfg(windows)] pub a: i8 }
            """
        ).structures

        assertEquals(mapOf("Packed" to true, "Conditional" to false), result.associate { it["name"] to it["packed"] })
        assertEquals("unsupported", ((result[1]["fields"] as List<*>)[0] as Map<*, *>)["type"])
    }
}
