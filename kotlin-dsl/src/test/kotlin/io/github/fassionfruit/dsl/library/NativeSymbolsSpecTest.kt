package io.github.fassionfruit.dsl.library

import io.github.fassionfruit.annotation.NativeSymbol
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class NativeSymbolsSpecTest {
    interface SampleBindings {
        fun calculate(left: Int, right: Int): Int

        @NativeSymbol("native_sum")
        fun sum(left: Int, right: Int): Int
    }

    @Test
    fun resolvesSymbolByMethodName() {
        val spec = NativeSymbolsSpec().apply {
            "calculate" bind Int::class
        }

        assertEquals(
            mapOf("calculate" to "calculate"),
            spec.resolve(SampleBindings::class.java)
        )
    }

    @Test
    fun resolvesExplicitMethodToSymbolMapping() {
        val spec = NativeSymbolsSpec().apply {
            function("sum") {
                symbol = "native_sum"
                returns = Int::class
            }
        }

        assertEquals(
            mapOf("sum" to "native_sum"),
            spec.resolve(SampleBindings::class.java)
        )
    }

    @Test
    fun resolvesAnnotatedSymbolWithShorthand() {
        val spec = NativeSymbolsSpec().apply {
            "native_sum" bind Int::class
        }

        assertEquals(
            mapOf("sum" to "native_sum"),
            spec.resolve(SampleBindings::class.java)
        )
    }

    @Test
    fun rejectsMismatchedReturnType() {
        val spec = NativeSymbolsSpec().apply {
            "calculate" bind Long::class
        }

        assertThrows(IllegalArgumentException::class.java) {
            spec.resolve(SampleBindings::class.java)
        }
    }

    @Test
    fun rejectsUnknownSymbols() {
        val spec = NativeSymbolsSpec().apply {
            "missing_symbol" bind Int::class
        }

        assertThrows(IllegalArgumentException::class.java) {
            spec.resolve(SampleBindings::class.java)
        }
    }
}
