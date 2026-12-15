package io.github.fassionfruit;

import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import io.github.fassionfruit.structure.NativeStructureHandler;
import io.github.fassionfruit.structure.NativeStructureLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns an explicitly allocated native memory region. */
public final class NativeAllocation implements AutoCloseable {
    private final Arena arena;
    private final MemorySegment segment;
    private final AtomicBoolean closed = new AtomicBoolean();

    NativeAllocation(long byteSize, long byteAlignment) {
        if (byteSize < 0) throw new IllegalArgumentException("Byte size cannot be negative");
        if (byteAlignment <= 0 || (byteAlignment & (byteAlignment - 1)) != 0) {
            throw new IllegalArgumentException("Alignment must be a positive power of two");
        }
        arena = Arena.ofShared();
        try {
            segment = arena.allocate(byteSize, byteAlignment);
        } catch (RuntimeException exception) {
            arena.close();
            throw exception;
        }
    }

    /**
     * Returns the memory segment owned by this allocation.
     * @return the allocated segment
     * @throws IllegalStateException if this allocation has been closed
     */
    public MemorySegment segment() {
        ensureOpen();
        return segment;
    }

    /**
     * Returns the size of the allocated memory region in bytes.
     * @return the allocation size in bytes
     */
    public long byteSize() { return segment.byteSize(); }

    /**
     * Indicates whether this allocation has been closed.
     *
     * @return {@code true} if the native memory has been released
     */
    public boolean isClosed() { return closed.get(); }

    /**
     * Creates a structure or union proxy over the beginning of this allocation.
     * @param <T> the structure or union interface type
     * @param type the interface annotated with {@link NativeStructure} or {@link NativeUnion}
     * @return a proxy backed by this allocation
     * @throws IllegalArgumentException if the type is not an annotated structure or union, or if the allocation is too small
     * @throws IllegalStateException if this allocation has been closed
     */
    public <T> T structure(Class<T> type) {
        ensureOpen();
        if (!type.isAnnotationPresent(NativeStructure.class) && !type.isAnnotationPresent(NativeUnion.class)) {
            throw new IllegalArgumentException(type.getName() + " is missing @NativeStructure or @NativeUnion");
        }
        long size = NativeStructureLayout.create(type).byteSize();
        if (size > segment.byteSize()) throw new IllegalArgumentException("Allocation is too small for " + type.getName());
        return NativeStructureHandler.create(type, segment.asSlice(0, size), arena);
    }

    private void ensureOpen() {
        if (closed.get()) throw new IllegalStateException("Native allocation has been closed");
    }

    /**
     * Closes this allocation and releases its native memory. Repeated calls have no effect.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) arena.close();
    }
}
