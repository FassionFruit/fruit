package io.github.fassionfruit.dsl.structure

import io.github.fassionfruit.FFM
import io.github.fassionfruit.NativeAllocation
import java.lang.foreign.Arena
import kotlin.reflect.KClass

/** Allocates an annotated native structure or union in [arena]. */
inline fun <reified T : Any> nativeStructure(arena: Arena): T =
    nativeStructure(T::class, arena)

/** Allocates an annotated native structure or union in [arena]. */
fun <T : Any> nativeStructure(type: KClass<T>, arena: Arena): T =
    FFM.allocateStructure(type.java, arena)

/** Creates a typed structure view over this allocation. */
inline fun <reified T : Any> NativeAllocation.asStructure(): T =
    structure(T::class.java)
