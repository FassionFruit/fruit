package io.github.fassionfruit;

import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativeLibrary;
import io.github.fassionfruit.annotation.structure.JvmStructure;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import io.github.fassionfruit.internal.NativeLoader;
import io.github.fassionfruit.internal.NativeValueConverter;
import io.github.fassionfruit.jvm.JvmStructureHandler;
import io.github.fassionfruit.structure.NativeStructureHandler;
import io.github.fassionfruit.structure.NativeOwnedPointer;
import io.github.fassionfruit.structure.NativeStructureLayout;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/** Entry point for annotation-driven Java FFM bindings. */
public final class FFM {
    private FFM() {
    }

    /**
     * Loads the native library declared by {@link NativeLibrary} and creates a proxy implementing the binding interface.
     * @param <T> the binding interface type
     * @param type the annotated native binding interface
     * @return a proxy that dispatches calls to the declared native symbols
     * @throws IllegalArgumentException if {@code type} is not an interface annotated with {@link NativeLibrary}
     */
    public static <T> T load(Class<T> type) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        NativeLibrary annotation = type.getAnnotation(NativeLibrary.class);

        if (annotation == null) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @NativeLibrary"
            );
        }

        return NativeLoader.load(type, annotation.value());
    }

    /**
     * Loads a native library with explicit method-to-symbol mappings.
     *
     * @param <T> the binding interface type
     * @param type the native binding interface
     * @param libraryName the native library name or path
     * @param symbolOverrides method names mapped to exported native symbol names
     * @return a proxy that dispatches calls to the configured native symbols
     */
    public static <T> T load(
            Class<T> type,
            String libraryName,
            java.util.Map<String, String> symbolOverrides
    ) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(type.getName() + " must be an interface");
        }
        if (libraryName == null || libraryName.isBlank()) {
            throw new IllegalArgumentException("Library name cannot be blank");
        }
        return NativeLoader.load(type, libraryName, symbolOverrides);
    }

    /**
     * Creates a native-callable callback stub whose lifetime is controlled by {@code arena}.
     * @param <T> the callback interface type
     * @param type the interface annotated with {@link NativeCallback}
     * @param implementation the Java callback implementation
     * @param arena the arena that controls the stub's lifetime
     * @return a native function pointer for the callback
     * @throws IllegalArgumentException if the callback type or implementation is invalid, or if {@code arena} is null
     */
    public static <T> MemorySegment callback(
            Class<T> type,
            T implementation,
            Arena arena
    ) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        if (!type.isAnnotationPresent(NativeCallback.class)) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @NativeCallback"
            );
        }

        if (!type.isInstance(implementation)) {
            throw new IllegalArgumentException(
                    "Implementation must implement " + type.getName()
            );
        }

        if (arena == null) {
            throw new IllegalArgumentException("Arena cannot be null");
        }

        return NativeValueConverter.createCallbackStub(
                type,
                implementation,
                arena
        );
    }

    /**
     * Creates a persistent native callback managed by a closeable handle.
     * @param <T> the callback interface type
     * @param type the interface annotated with {@link NativeCallback}
     * @param implementation the Java callback implementation
     * @return a handle that owns the callback stub until it is closed
     * @throws IllegalArgumentException if the callback type or implementation is invalid
     */
    public static <T> NativeCallbackHandle<T> callback(Class<T> type, T implementation) {
        if (!type.isInterface()) throw new IllegalArgumentException(type.getName() + " must be an interface");
        if (!type.isAnnotationPresent(NativeCallback.class)) throw new IllegalArgumentException(type.getName() + " is missing @NativeCallback");
        if (!type.isInstance(implementation)) throw new IllegalArgumentException("Implementation must implement " + type.getName());
        return new NativeCallbackHandle<>(type, implementation);
    }

    /**
     * Allocates native memory with the platform's default byte alignment.
     * @param byteSize the number of bytes to allocate
     * @return an owner for the allocated native memory
     * @throws IllegalArgumentException if {@code byteSize} is negative
     */
    public static NativeAllocation allocate(long byteSize) {
        return allocate(byteSize, 1);
    }

    /**
     * Allocates native memory with an explicit power-of-two byte alignment.
     *
     * @param byteSize the number of bytes to allocate
     * @param byteAlignment the required byte alignment
     * @return an owner for the allocated native memory
     * @throws IllegalArgumentException if the size is negative or the alignment is not a positive power of two
     */
    public static NativeAllocation allocate(long byteSize, long byteAlignment) {
        return new NativeAllocation(byteSize, byteAlignment);
    }

    /**
     * Wraps a non-null native pointer with an explicit deallocator.
     * @param pointer the native pointer whose ownership is transferred
     * @param deallocator the action that releases the pointer
     * @return an owner that invokes the deallocator at most once
     * @throws NullPointerException if {@code pointer} or {@code deallocator} is null
     * @throws IllegalArgumentException if {@code pointer} points to address zero
     */
    public static NativeOwnedPointer own(MemorySegment pointer, java.util.function.Consumer<MemorySegment> deallocator) {
        return new NativeOwnedPointer(pointer, deallocator);
    }

    /**
     * Returns the {@code errno} value captured by the most recent {@link io.github.fassionfruit.annotation.NativeErrno}-annotated call on the current thread.
     * @return the captured errno value, or {@code 0} if no value has been captured on this thread
     */
    public static int lastErrno() {
        return NativeLoader.lastErrno();
    }

    /**
     * Allocates native memory for an annotated structure or union and returns a proxy over it.
     * @param <T> the structure or union interface type
     * @param type the interface annotated with {@link NativeStructure} or {@link NativeUnion}
     * @param arena the arena that owns the allocated memory
     * @return a proxy backed by the allocated native segment
     * @throws IllegalArgumentException if {@code type} is not an annotated interface
     */
    public static <T> T allocateStructure(Class<T> type, Arena arena) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        if (!type.isAnnotationPresent(NativeStructure.class)
                && !type.isAnnotationPresent(NativeUnion.class)) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @NativeStructure or @NativeUnion"
            );
        }

        MemorySegment segment = arena.allocate(
                NativeStructureLayout.create(type)
        );

        return NativeStructureHandler.create(type, segment, arena);
    }

    /**
     * Exports a Java implementation as a native-callable vtable structure.
     * @param <T> the {@link JvmStructure}-annotated interface type
     * @param type the interface that declares the native vtable layout
     * @param implementation the Java object implementing the interface
     * @param arena the arena that owns the vtable and its upcall stubs
     * @return the native segment containing the context and method pointers
     * @throws IllegalArgumentException if the type or implementation is invalid
     */
    public static <T> MemorySegment export(
            Class<T> type,
            T implementation,
            Arena arena
    ) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        if (!type.isAnnotationPresent(JvmStructure.class)) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @JvmStructure"
            );
        }

        if (!type.isInstance(implementation)) {
            throw new IllegalArgumentException(
                    "Implementation must implement " + type.getName()
            );
        }

        return JvmStructureHandler.export(type, implementation, arena);
    }
}
