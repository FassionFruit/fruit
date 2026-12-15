package io.github.fassionfruit.dsl.memory

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class NativeMemoryDslTest {
    @Test
    fun allocatesMemoryForTheDurationOfBlock() {
        val result = nativeMemory(16) {
            assertEquals(16L, byteSize())
            42
        }

        assertEquals(42, result)
    }

    @Test
    fun createsExplicitAllocation() {
        nativeAllocation(32, 8).use { allocation ->
            assertEquals(32L, allocation.byteSize())
            assertFalse(allocation.isClosed)
        }
    }
}
