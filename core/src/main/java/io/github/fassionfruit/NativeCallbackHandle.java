package io.github.fassionfruit;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Owns a shared arena and a persistent native callback stub. */
public final class NativeCallbackHandle<T> implements AutoCloseable {
    private final Arena arena;
    private final MemorySegment segment;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    NativeCallbackHandle(Class<T> type, T implementation) {
        arena = Arena.ofShared();
        try {
            segment = FFM.callback(type, guarded(type, implementation), arena);
        } catch (RuntimeException exception) {
            arena.close();
            throw exception;
        }
    }

    private T guarded(Class<T> type, T implementation) {
        Method callbackMethod = null;
        for (Method method : type.getMethods()) {
            int modifiers = method.getModifiers();
            if (!Modifier.isAbstract(modifiers) || Modifier.isStatic(modifiers)
                    || method.isBridge() || method.isSynthetic()
                    || method.getDeclaringClass() == Object.class) {
                continue;
            }
            if (callbackMethod != null) {
                throw new IllegalArgumentException("Native callback must have exactly one abstract method: " + type.getName());
            }
            callbackMethod = method;
        }
        if (callbackMethod == null) {
            throw new IllegalArgumentException("Native callback must declare an abstract method: " + type.getName());
        }
        final Method callback = callbackMethod;

        final MethodHandle invoker;
        try {
            invoker = MethodHandles.privateLookupIn(
                    callbackMethod.getDeclaringClass(),
                    MethodHandles.lookup()
            ).unreflect(callbackMethod).bindTo(implementation);
        } catch (IllegalAccessException exception) {
            throw new IllegalArgumentException("Cannot access native callback method: " + callbackMethod, exception);
        }

        InvocationHandler handler = (proxy, method, arguments) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "NativeCallback[" + type.getName() + "]";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                };
            }

            try {
                return invoker.invokeWithArguments(
                        arguments == null ? List.of() : Arrays.asList(arguments)
                );
            } catch (Throwable throwable) {
                failure.compareAndSet(null, throwable);
                return defaultValue(callback.getReturnType());
            }
        };

        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[]{type},
                handler
        ));
    }

    private Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return (char) 0;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0.0f;
        if (type == double.class) return 0.0d;
        throw new IllegalArgumentException("Unsupported callback return type: " + type.getName());
    }

    /**
     * segment.
     * @return the segment result
     */
    public MemorySegment segment() {
        if (closed.get()) throw new IllegalStateException("Native callback has been closed");
        return segment;
    }

    /** Returns the first exception thrown by the callback, if any. 
     * @return the failure result
     */
    public Optional<Throwable> failure() {
        return Optional.ofNullable(failure.get());
    }

    /** Rethrows a callback failure on the Java caller thread. */
    public void throwIfFailed() {
        Throwable throwable = failure.get();
        if (throwable != null) {
            throw new IllegalStateException("Native callback failed", throwable);
        }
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
        if (closed.compareAndSet(false, true)) arena.close();
    }
}
