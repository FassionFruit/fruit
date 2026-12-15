package io.github.fassionfruit;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns a shared arena and a persistent native callback stub. */
public final class NativeCallbackHandle<T> implements AutoCloseable {
    private final Arena arena;
    private final MemorySegment segment;
    private final AtomicBoolean closed = new AtomicBoolean();

    NativeCallbackHandle(Class<T> type, T implementation) {
        arena = Arena.ofShared();
        try {
            segment = FFM.callback(type, implementation, arena);
        } catch (RuntimeException exception) {
            arena.close();
            throw exception;
        }
    }

    public MemorySegment segment() {
        if (closed.get()) throw new IllegalStateException("Native callback has been closed");
        return segment;
    }

    public boolean isClosed() { return closed.get(); }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) arena.close();
    }
}
