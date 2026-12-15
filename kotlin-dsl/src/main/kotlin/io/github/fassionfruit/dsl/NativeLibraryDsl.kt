package io.github.fassionfruit.dsl

import io.github.fassionfruit.FFM
import io.github.fassionfruit.annotation.NativeLibrary as NativeLibraryAnnotation
import io.github.fassionfruit.annotation.NativeSymbol
import kotlin.reflect.KClass

@DslMarker
annotation class NativeLibraryDsl

/**
 * Loads a binding interface using Kotlin-friendly configuration.
 *
 * The interface declares method signatures; native symbols can be declared in this DSL
 * without requiring Java annotations.
 */
inline fun <reified T : Any> nativeLibrary(
    noinline configuration: NativeLibrarySpec.() -> Unit = {}
): T = nativeLibrary(T::class, configuration)

/** Loads [type] using the configured library name and method-to-symbol mappings. */
fun <T : Any> nativeLibrary(
    type: KClass<T>,
    configuration: NativeLibrarySpec.() -> Unit = {}
): T {
    require(type.java.isInterface) {
        "${type.qualifiedName} must be an interface"
    }

    val spec = NativeLibrarySpec().apply(configuration)
    val annotatedLibrary = type.java.getAnnotation(NativeLibraryAnnotation::class.java)
    val libraryName = spec.name ?: annotatedLibrary?.value
        ?: throw IllegalArgumentException(
            "${type.qualifiedName} must declare @NativeLibrary or set name in the DSL"
        )

    val symbolOverrides = spec.resolve(type.java)
    return FFM.load(type.java, libraryName, symbolOverrides)
}

@NativeLibraryDsl
class NativeLibrarySpec {
    var name: String? = null

    private val declaredSymbols = linkedMapOf<String, KClass<*>>()

    fun symbols(configuration: NativeSymbolsSpec.() -> Unit) {
        val symbols = NativeSymbolsSpec().apply(configuration)
        symbols.entries().forEach { (symbol, returnType) ->
            require(declaredSymbols.putIfAbsent(symbol, returnType) == null) {
                "Native symbol '$symbol' is configured more than once"
            }
        }
    }

    internal fun resolve(type: Class<*>): Map<String, String> {
        val result = linkedMapOf<String, String>()

        declaredSymbols.forEach { (symbol, returnType) ->
            val matchingMethods = type.methods.filter { method ->
                method.name == symbol ||
                    method.getAnnotation(NativeSymbol::class.java)?.value == symbol
            }

            require(matchingMethods.size == 1) {
                "Expected exactly one method named '$symbol' or annotated with @NativeSymbol(\"$symbol\") in ${type.name}, found ${matchingMethods.size}"
            }

            val method = matchingMethods.single()
            require(method.returnType == returnType.java) {
                "Return type mismatch for native symbol '$symbol': expected ${returnType.qualifiedName}, found ${method.returnType.typeName}"
            }
            result[method.name] = symbol
        }

        return result
    }
}

@NativeLibraryDsl
class NativeSymbolsSpec {
    private val declarations = linkedMapOf<String, KClass<*>>()

    infix fun String.bind(returnType: KClass<*>) {
        require(isNotBlank()) { "Native symbol name cannot be blank" }
        require(declarations.putIfAbsent(this, returnType) == null) {
            "Native symbol '$this' is configured more than once"
        }
    }

    internal fun entries(): Map<String, KClass<*>> = declarations.toMap()
}
