package io.github.fassionfruit.structure;

import java.lang.foreign.MemorySegment;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Owns a native pointer and invokes its deallocator exactly once. */
public final class NativeOwnedPointer implements AutoCloseable {
    private final MemorySegment segment;
    private final Consumer<MemorySegment> deallocator;
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * Creates an owner for a non-null native pointer.
     * @param segment the native pointer whose ownership is transferred
     * @param deallocator the operation that releases the pointer when this owner is closed
     * @throws NullPointerException if {@code segment} or {@code deallocator} is null
     * @throws IllegalArgumentException if {@code segment} points to address zero
     */
    public NativeOwnedPointer(MemorySegment segment, Consumer<MemorySegment> deallocator) {
        this.segment = Objects.requireNonNull(segment, "segment");
        if (segment.address() == 0) throw new IllegalArgumentException("Cannot own a null native pointer");
        this.deallocator = Objects.requireNonNull(deallocator, "deallocator");
    }

    /**
     * Returns the owned pointer while it is still valid.
     * @return the owned native pointer
     * @throws IllegalStateException if this owner has been closed
     */
    public MemorySegment segment() {
        if (closed.get()) throw new IllegalStateException("Native pointer has already been released");
        return segment;
    }

    /**
     * Indicates whether the pointer has already been released.
     * @return {@code true} if the deallocator has been invoked
     */
    public boolean isClosed() { return closed.get(); }

    /**
     * Invokes the deallocator at most once and marks this owner as closed.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) deallocator.accept(segment);
    }
}
