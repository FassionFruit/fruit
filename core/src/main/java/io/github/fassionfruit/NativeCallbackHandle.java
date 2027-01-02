package io.github.fassionfruit;

import io.github.fassionfruit.internal.NativeValueConverter;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns a shared arena and a persistent native callback stub.
 *
 * @param <T> the Java callback interface type
 */
public final class NativeCallbackHandle<T> implements AutoCloseable {
    private final Arena arena;
    private final MemorySegment segment;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    NativeCallbackHandle(Class<T> type, T implementation) {
        arena = Arena.ofShared();
        try {
            segment = NativeValueConverter.createCallbackStub(
                    type,
                    implementation,
                    arena,
                    throwable -> failure.compareAndSet(null, throwable)
            );
        } catch (RuntimeException exception) {
            arena.close();
            throw exception;
        }
    }

    /**
     * Returns the native function pointer for this callback.
     * @return the callback stub segment
     * @throws IllegalStateException if this handle has been closed
     */
    public MemorySegment segment() {
        if (closed.get()) throw new IllegalStateException("Native callback has been closed");
        return segment;
    }

    /**
     * Returns the first exception thrown by the Java callback while native code invoked it.
     * @return an optional containing the captured exception, or empty if no callback failure occurred
     */
    public Optional<Throwable> failure() {
        return Optional.ofNullable(failure.get());
    }

    /**
     * Throws an {@link IllegalStateException} if the callback has previously failed.
     * @throws IllegalStateException if a callback invocation failed; the original exception is the cause
     */
    public void throwIfFailed() {
        Throwable throwable = failure.get();
        if (throwable != null) {
            throw new IllegalStateException("Native callback failed", throwable);
        }
    }

    /**
     * Indicates whether this callback handle has been closed.
     * @return {@code true} if the callback arena has been closed
     */
    public boolean isClosed() { return closed.get(); }

    /**
     * Closes the callback arena and invalidates the native callback pointer. Repeated calls have no effect.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) arena.close();
    }
}
