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

    public NativeOwnedPointer(MemorySegment segment, Consumer<MemorySegment> deallocator) {
        this.segment = Objects.requireNonNull(segment, "segment");
        if (segment.address() == 0) throw new IllegalArgumentException("Cannot own a null native pointer");
        this.deallocator = Objects.requireNonNull(deallocator, "deallocator");
    }

    /**
     * segment.
     * @return the segment result
     */
    public MemorySegment segment() {
        if (closed.get()) throw new IllegalStateException("Native pointer has already been released");
        return segment;
    }

    /**
     * isClosed.
     * @return the isClosed result
     */
    public boolean isClosed() { return closed.get(); }

    @Override
    /**
     * close.

     */
    public void close() {
        if (closed.compareAndSet(false, true)) deallocator.accept(segment);
    }
}
