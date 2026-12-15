package io.github.fassionfruit.dsl

import io.github.fassionfruit.annotation.NativeLibrary as NativeLibraryAnnotation
import io.github.fassionfruit.FFM
import io.github.fassionfruit.dsl.library.NativeLibrarySpec
import kotlin.reflect.KClass

/**
 * Loads a native binding interface with Kotlin DSL configuration.
 *
 * The library name can be supplied here or inherited from [NativeLibraryAnnotation].
 * Native symbols can be declared without Java annotations.
 */
inline fun <reified T : Any> nativeLibrary(
    noinline configuration: NativeLibrarySpec.() -> Unit = {}
): T = nativeLibrary(T::class, configuration)

/** Loads [type] with the configured native library and symbol mappings. */
fun <T : Any> nativeLibrary(
    type: KClass<T>,
    configuration: NativeLibrarySpec.() -> Unit = {}
): T {
    require(type.java.isInterface) {
        "${type.qualifiedName} must be an interface"
    }

    val spec = NativeLibrarySpec().apply(configuration)
    val annotation = type.java.getAnnotation(NativeLibraryAnnotation::class.java)
    val libraryName = spec.name ?: annotation?.value
        ?: throw IllegalArgumentException(
            "${type.qualifiedName} must declare @NativeLibrary or set name in the DSL"
        )

    return FFM.load(type.java, libraryName, spec.resolve(type.java))
}
