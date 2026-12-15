package io.github.fassionfruit.dsl.library

import io.github.fassionfruit.annotation.NativeSymbol
import io.github.fassionfruit.dsl.NativeLibraryDsl

@NativeLibraryDsl
class NativeLibrarySpec {
    /** Native library name, file name, or explicit path. */
    var name: String? = null

    private val symbolConfiguration = NativeSymbolsSpec()

    /** Configures native function symbols. */
    fun symbols(configuration: NativeSymbolsSpec.() -> Unit) {
        symbolConfiguration.apply(configuration)
    }

    internal fun resolve(type: Class<*>): Map<String, String> =
        symbolConfiguration.resolve(type)
}
