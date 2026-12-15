package io.github.fassionfruit.dsl.library

import io.github.fassionfruit.annotation.NativeSymbol
import io.github.fassionfruit.dsl.NativeLibraryDsl
import kotlin.reflect.KClass

@NativeLibraryDsl
class NativeSymbolsSpec {
    private val declarations = linkedMapOf<String, FunctionDeclaration>()

    /**
     * Declares a symbol whose Java method has the same name as the native symbol,
     * or is annotated with @NativeSymbol using that symbol.
     */
    infix fun String.bind(returnType: KClass<*>) {
        add(this, this, returnType)
    }

    /**
     * Declares an explicit method-to-native-symbol mapping.
     *
     * Example:
     * `function("sum") { symbol = "native_sum"; returns = Int::class }`
     */
    fun function(methodName: String, configuration: NativeFunctionSpec.() -> Unit) {
        require(methodName.isNotBlank()) { "Method name cannot be blank" }
        val spec = NativeFunctionSpec().apply {
            symbol = methodName
            configuration()
        }
        val returnType = requireNotNull(spec.returns) {
            "Return type must be configured for method '$methodName'"
        }
        add(methodName, requireNotNull(spec.symbol) {
            "Native symbol must not be null for method '$methodName'"
        }, returnType)
    }

    internal fun resolve(type: Class<*>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val usedMethods = mutableSetOf<String>()

        declarations.forEach { (methodName, declaration) ->
            val candidates = if (declaration.methodName == declaration.symbol) {
                type.methods.filter { method ->
                    method.name == methodName ||
                        method.getAnnotation(NativeSymbol::class.java)?.value == declaration.symbol
                }
            } else {
                type.methods.filter { it.name == methodName }
            }.filter { it.returnType == declaration.returnType.java }

            require(candidates.size == 1) {
                "Expected exactly one binding method for '$methodName' (native symbol '${declaration.symbol}') with return type ${declaration.returnType.qualifiedName} in ${type.name}, found ${candidates.size}"
            }

            val method = candidates.single()
            require(usedMethods.add(method.name)) {
                "Method '${method.name}' has more than one native symbol mapping"
            }
            result[method.name] = declaration.symbol
        }

        return result
    }

    private fun add(methodName: String, symbol: String, returnType: KClass<*>) {
        require(methodName.isNotBlank()) { "Method name cannot be blank" }
        require(symbol.isNotBlank()) { "Native symbol name cannot be blank" }
        require(declarations.putIfAbsent(
            methodName,
            FunctionDeclaration(methodName, symbol, returnType)
        ) == null) {
            "Method '$methodName' is configured more than once"
        }
    }
}

@NativeLibraryDsl
class NativeFunctionSpec {
    /** Native symbol exported by the library. Defaults to the binding method name. */
    var symbol: String? = null

    /** JVM return type expected from the binding method. */
    var returns: KClass<*>? = null
}

private data class FunctionDeclaration(
    val methodName: String,
    val symbol: String,
    val returnType: KClass<*>
)
