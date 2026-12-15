package io.github.fassionfruit.dsl.callback

import io.github.fassionfruit.FFM
import io.github.fassionfruit.NativeCallbackHandle
import java.lang.foreign.MemorySegment
import kotlin.reflect.KClass

/** Creates a closeable native callback handle for an @NativeCallback interface. */
inline fun <reified T : Any> nativeCallback(implementation: T): NativeCallbackHandle<T> =
    nativeCallback(T::class, implementation)

/** Creates a closeable native callback handle for an @NativeCallback interface. */
fun <T : Any> nativeCallback(
    type: KClass<T>,
    implementation: T
): NativeCallbackHandle<T> = FFM.callback(type.java, implementation)

/** Returns the native function pointer owned by this callback handle. */
fun NativeCallbackHandle<*>.pointer(): MemorySegment = segment()

/** Throws if the callback implementation previously failed while invoked by native code. */
fun NativeCallbackHandle<*>.checkFailure() = throwIfFailed()
