package io.github.fassionfruit.dsl.pointer

import io.github.fassionfruit.structure.NativePointerValue
import java.lang.foreign.MemorySegment
import kotlin.reflect.KClass

/** Creates a non-owning typed view over a native pointer. */
inline fun <reified T : Any> MemorySegment.asNativePointer(): NativePointerValue<T> =
    NativePointerValue.of(T::class.java, this)

/** Creates a non-owning typed view over a native pointer. */
fun <T : Any> MemorySegment.asNativePointer(type: KClass<T>): NativePointerValue<T> =
    NativePointerValue.of(type.java, this)
