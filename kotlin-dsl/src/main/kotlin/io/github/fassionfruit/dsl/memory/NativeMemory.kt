package io.github.fassionfruit.dsl.memory

import io.github.fassionfruit.FFM
import io.github.fassionfruit.NativeAllocation

/** Allocates native memory and returns an explicitly closeable allocation. */
@JvmOverloads
fun nativeAllocation(byteSize: Long, byteAlignment: Long = 1): NativeAllocation =
    FFM.allocate(byteSize, byteAlignment)

/** Allocates native memory for the duration of [block] and always releases it afterwards. */
inline fun <R> nativeMemory(
    byteSize: Long,
    byteAlignment: Long = 1,
    block: NativeAllocation.() -> R
): R = nativeAllocation(byteSize, byteAlignment).use(block)
