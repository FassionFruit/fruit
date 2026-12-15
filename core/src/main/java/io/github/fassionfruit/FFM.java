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

public final class FFM {
    private FFM() {
    }

    /** Loads the native library declared by {@link NativeLibrary}. 
     * @param type the type argument
     * @return the load result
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
     * Creates a native-callable callback whose lifetime is controlled by the supplied arena.
     *
     * <p>Use the returned segment with a {@link MemorySegment} binding parameter when
     * native code retains the callback after the current downcall returns. Keep the
     * arena alive until native code no longer uses the callback.</p>
     
     * @param type the type argument
     * @param implementation the implementation argument
     * @param arena the arena argument
     * @return the callback result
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

    /** Creates a persistent callback backed by a shared arena. 
     * @param type the type argument
     * @param implementation the implementation argument
     * @return the callback result
     */
    public static <T> NativeCallbackHandle<T> callback(Class<T> type, T implementation) {
        if (!type.isInterface()) throw new IllegalArgumentException(type.getName() + " must be an interface");
        if (!type.isAnnotationPresent(NativeCallback.class)) throw new IllegalArgumentException(type.getName() + " is missing @NativeCallback");
        if (!type.isInstance(implementation)) throw new IllegalArgumentException("Implementation must implement " + type.getName());
        return new NativeCallbackHandle<>(type, implementation);
    }

    /** Allocates native memory owned by a closeable shared arena. 
     * @param byteSize the byteSize argument
     * @return the allocate result
     */
    public static NativeAllocation allocate(long byteSize) {
        return allocate(byteSize, 1);
    }

    /** Allocates aligned native memory owned by a closeable shared arena. 
     * @param byteSize the byteSize argument
     * @param byteAlignment the byteAlignment argument
     * @return the allocate result
     */
    public static NativeAllocation allocate(long byteSize, long byteAlignment) {
        return new NativeAllocation(byteSize, byteAlignment);
    }

    /** Takes ownership of a native pointer and releases it with the supplied deallocator. 
     * @param pointer the pointer argument
     * @param deallocator the deallocator argument
     * @return the own result
     */
    public static NativeOwnedPointer own(MemorySegment pointer, java.util.function.Consumer<MemorySegment> deallocator) {
        return new NativeOwnedPointer(pointer, deallocator);
    }

    /** Returns the errno captured by the most recent native call on this thread. 
     * @return the lastErrno result
     */
    public static int lastErrno() {
        return NativeLoader.lastErrno();
    }

    /** Allocates a native structure or union in the supplied arena. 
     * @param type the type argument
     * @param arena the arena argument
     * @return the allocateStructure result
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

    /** Exports an implementation as a native-callable JVM structure. 
     * @param type the type argument
     * @param implementation the implementation argument
     * @param arena the arena argument
     * @return the export result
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
