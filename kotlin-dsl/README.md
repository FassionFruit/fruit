# FassionFruit Kotlin DSL

The kotlin-dsl module adds Kotlin-first helpers on top of the FassionFruit core API.
It does not introduce a second native binding engine.

## Native library bindings

    interface MathLibrary {
        fun add(left: Int, right: Int): Int
    }

    val math = nativeLibrary<MathLibrary> {
        name = "math"

        symbols {
            "add" bind Int::class
        }
    }

Use function when the Kotlin/JVM method name differs from the exported native symbol:

    val math = nativeLibrary<MathLibrary> {
        name = "math"

        symbols {
            function("add") {
                symbol = "math_add"
                returns = Int::class
            }
        }
    }

If the interface uses @NativeLibrary and @NativeSymbol, those annotations remain supported.
The DSL name overrides the library annotation, and explicit symbol declarations override the
symbol declared on the matching method.

## Native memory

    nativeMemory(128, byteAlignment = 8) {
        val segment = segment()
        // Use the segment while the allocation is alive.
    }

    nativeAllocation(128).use { allocation ->
        // The allocation is closed automatically.
    }

## Structures and unions

    Arena.ofConfined().use { arena ->
        val value = nativeStructure<MyNativeStruct>(arena)
    }

An existing allocation can also expose an annotated structure or union:

    nativeAllocation(64).use { allocation ->
        val value = allocation.asStructure<MyNativeStruct>()
    }

## Native callbacks

    nativeCallback<MyCallback>(callbackImplementation).use { callback ->
        val functionPointer = callback.pointer()
        // Pass the pointer to native code while the handle is alive.
        callback.checkFailure()
    }

Callback interfaces must still use @NativeCallback. The callback handle owns the upcall stub
and must remain open for as long as native code may call it.

## Packages

- io.github.fassionfruit.dsl: native library entry point and DSL marker
- io.github.fassionfruit.dsl.library: library and symbol configuration
- io.github.fassionfruit.dsl.memory: native allocation helpers
- io.github.fassionfruit.dsl.structure: structure and union helpers
- io.github.fassionfruit.dsl.callback: callback helpers
- io.github.fassionfruit.dsl.pointer: typed pointer helpers
