package io.github.fassionfruit.dsl

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class NativeLibrarySpecTest {
    interface SampleBindings {
        fun calculate(left: Int, right: Int): Int
    }

    @Test
    fun resolvesSymbolsByMethodName() {
        val spec = NativeLibrarySpec().apply {
            symbols {
                "calculate" bind Int::class
            }
        }

        assertDoesNotThrow {
            spec.resolve(SampleBindings::class.java)
        }
    }

    @Test
    fun rejectsMismatchedSymbolReturnType() {
        val spec = NativeLibrarySpec().apply {
            symbols {
                "calculate" bind Long::class
            }
        }

        assertThrows(IllegalArgumentException::class.java) {
            spec.resolve(SampleBindings::class.java)
        }
    }

    @Test
    fun rejectsUnknownSymbols() {
        val spec = NativeLibrarySpec().apply {
            symbols {
                "missing_symbol" bind Int::class
            }
        }

        assertThrows(IllegalArgumentException::class.java) {
            spec.resolve(SampleBindings::class.java)
        }
    }
}
