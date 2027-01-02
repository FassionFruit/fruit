package io.github.fassionfruit.internal;

import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativeCritical;
import io.github.fassionfruit.annotation.NativeErrno;
import io.github.fassionfruit.annotation.NativeSymbol;
import io.github.fassionfruit.annotation.structure.NativeField;

import java.lang.foreign.*;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Loads native libraries and creates annotation-driven binding proxies. */
public final class NativeLoader {

    private static final Linker LINKER = Linker.nativeLinker();
    private static final Object[] EMPTY_ARGUMENTS = new Object[0];
    private static final StructLayout CAPTURE_STATE_LAYOUT =
            Linker.Option.captureStateLayout();
    private static final VarHandle ERRNO_HANDLE =
            CAPTURE_STATE_LAYOUT.varHandle(PathElement.groupElement("errno"));
    private static final ThreadLocal<Integer> LAST_ERRNO =
            ThreadLocal.withInitial(() -> 0);

    private NativeLoader() {
    }

    /**
     * Returns the errno value most recently captured on the calling thread.
     * @return the captured errno value, or {@code 0} if no call has captured errno on this thread
     */
    public static int lastErrno() {
        return LAST_ERRNO.get();
    }

    /**
     * Loads a native library and creates a proxy for the supplied binding interface.
     * @param <T> the binding interface type
     * @param type the interface whose methods map to native symbols
     * @param libraryName the native library name or path
     * @return a proxy implementing {@code type}
     * @throws IllegalArgumentException if {@code type} is not an interface or the library cannot be resolved
     * @throws IllegalStateException if the native library cannot be loaded
     * @throws UnsatisfiedLinkError if a declared native symbol cannot be found
     */
    public static <T> T load(Class<T> type, String libraryName) {
        return load(type, libraryName, Map.of());
    }

    /**
     * Loads a native library and creates a proxy using explicit method-to-symbol mappings.
     * @param <T> the binding interface type
     * @param type the interface whose methods map to native symbols
     * @param libraryName the native library name or path
     * @param symbolOverrides method names mapped to exported native symbol names
     * @return a proxy implementing {@code type}
     */
    public static <T> T load(
            Class<T> type,
            String libraryName,
            Map<String, String> symbolOverrides
    ) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        Path libraryPath = NativeLibraryResolver.resolve(
                libraryName,
                type.getClassLoader()
        );
        Arena arena = Arena.ofAuto();

        SymbolLookup lookup;

        try {
            lookup = SymbolLookup.libraryLookup(libraryPath, arena);
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to load native library: " + libraryPath,
                    exception
            );
        }

        InvocationHandler handler = new NativeInvocationHandler(type, lookup, Map.copyOf(symbolOverrides));

        Object proxy = Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[]{type},
                handler
        );

        return type.cast(proxy);
    }

    private static class NativeInvocationHandler implements InvocationHandler {

        private final SymbolLookup lookup;
        private final Map<Method, InvocationPlan> plans = new HashMap<>();
        private final Map<Method, MethodHandle> defaultMethods = new ConcurrentHashMap<>();

        private final Map<String, String> symbolOverrides;

        private NativeInvocationHandler(
                Class<?> type,
                SymbolLookup lookup,
                Map<String, String> symbolOverrides
        ) {
            this.lookup = lookup;
            this.symbolOverrides = symbolOverrides;

            for (Method method : type.getMethods()) {
                if (Modifier.isStatic(method.getModifiers())
                        || method.isDefault()
                        || method.isAnnotationPresent(NativeField.class)) {
                    continue;
                }

                plans.put(method, createPlan(method));
            }
        }

        @Override
        public Object invoke(
                Object proxy,
                Method method,
                Object[] args
        ) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" ->
                            "NativeProxy(" +
                                    proxy.getClass().getInterfaces()[0].getName() +
                                    ")";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == (args == null ? null : args[0]);
                    default -> null;
                };
            }

            if (method.isDefault()) {
                MethodHandle target = defaultMethods.get(method);

                if (target == null) {
                    target = MethodHandles.privateLookupIn(
                            method.getDeclaringClass(),
                            MethodHandles.lookup()
                    ).unreflectSpecial(
                            method,
                            method.getDeclaringClass()
                    );
                    defaultMethods.put(method, target);
                }

                return target.bindTo(proxy).invokeWithArguments(
                        args == null ? EMPTY_ARGUMENTS : args
                );
            }

            InvocationPlan plan = plans.get(method);
            if (plan == null) {
                throw new IllegalStateException(
                        method.getName() + " is missing @NativeSymbol"
                );
            }

            Class<?>[] parameterTypes = plan.parameterTypes;
            if (plan.primitiveOnly && !plan.captureErrno) {
                return plan.invoker.invokeExact(
                        args == null ? EMPTY_ARGUMENTS : args
                );
            }

            Object[] nativeArguments = parameterTypes.length == 0
                    ? EMPTY_ARGUMENTS
                    : new Object[parameterTypes.length];

            if (!plan.requiresArena) {
                convertArguments(plan.parameters, args, nativeArguments, null, null);

                return invokeNative(plan, nativeArguments, null);
            }

            AtomicReference<Throwable> callbackFailure = plan.hasCallback
                    ? new AtomicReference<>()
                    : null;

            try (Arena arena = Arena.ofConfined()) {
                convertArguments(plan.parameters, args, nativeArguments, arena, callbackFailure);

                Object result = invokeNative(plan, nativeArguments, arena);

                if (callbackFailure != null && callbackFailure.get() != null) {
                    throw callbackFailure.get();
                }

                return result;
            }
        }

        private void convertArguments(
                Parameter[] parameters,
                Object[] args,
                Object[] nativeArguments,
                Arena arena,
                AtomicReference<Throwable> callbackFailure
        ) {
            for (int i = 0; i < parameters.length; i++) {
                Class<?> type = parameters[i].getType();

                if (args[i] != null && type.isAnnotationPresent(NativeCallback.class)) {
                    nativeArguments[i] = NativeValueConverter.createCallbackStub(
                            type,
                            args[i],
                            arena,
                            throwable -> callbackFailure.compareAndSet(null, throwable)
                    );
                    continue;
                }

                nativeArguments[i] = NativeValueConverter.toNative(
                        parameters[i],
                        args[i],
                        arena
                );
            }
        }

        private Object invokeNative(
                InvocationPlan plan,
                Object[] arguments,
                Arena arena
        ) throws Throwable {
            MemorySegment capturedState = plan.captureErrno
                    ? arena.allocate(CAPTURE_STATE_LAYOUT)
                    : null;

            Object result = plan.captureErrno
                    ? plan.invoker.invokeExact(capturedState, arguments)
                    : plan.invoker.invokeExact(arguments);

            if (plan.captureErrno) {
                LAST_ERRNO.set((int) ERRNO_HANDLE.get(capturedState, 0L));
            }

            return NativeValueConverter.fromNative(
                    plan.returnType,
                    result
            );
        }

        private InvocationPlan createPlan(Method method) {
            validateCritical(method);

            NativeSymbol annotation = method.getAnnotation(NativeSymbol.class);
            String override = symbolOverrides.get(method.getName());
            final String symbolName = (override != null)
                    ? override
                    : (annotation != null ? annotation.value() : null);

            if (symbolName == null || symbolName.isBlank()) {
                throw new IllegalStateException(
                        method.getName() + " is missing @NativeSymbol or an explicit symbol mapping"
                );
            }

            var symbol = lookup.find(symbolName).orElseThrow(
                    () -> new UnsatisfiedLinkError(
                            "Native symbol not found: " + symbolName
                    )
            );

            Class<?>[] parameterTypes = method.getParameterTypes();
            boolean captureErrno = method.isAnnotationPresent(NativeErrno.class);
            boolean critical = method.isAnnotationPresent(NativeCritical.class);

            if (captureErrno && critical) {
                throw new IllegalArgumentException(
                        "@NativeCritical cannot be combined with @NativeErrno: "
                                + method.getName()
                );
            }

            Linker.Option[] options;
            if (captureErrno) {
                options = new Linker.Option[]{Linker.Option.captureCallState("errno")};
            } else if (critical) {
                options = new Linker.Option[]{Linker.Option.critical(false)};
            } else {
                options = new Linker.Option[0];
            }

            MethodHandle invoker = LINKER.downcallHandle(
                    symbol,
                    NativeTypeMapper.createDescriptor(method),
                    options
            );

            if (captureErrno) {
                invoker = invoker
                        .asSpreader(Object[].class, parameterTypes.length)
                        .asType(
                                MethodType.methodType(
                                        Object.class,
                                        MemorySegment.class,
                                        Object[].class
                                )
                        );
            } else {
                invoker = invoker
                        .asSpreader(Object[].class, parameterTypes.length)
                        .asType(
                                MethodType.methodType(
                                        Object.class,
                                        Object[].class
                                )
                        );
            }

            boolean requiresArena = captureErrno;
            boolean hasCallback = false;

            for (Class<?> parameterType : parameterTypes) {
                if (parameterType == String.class) {
                    requiresArena = true;
                } else if (parameterType.isAnnotationPresent(NativeCallback.class)) {
                    requiresArena = true;
                    hasCallback = true;
                }
            }

            boolean primitiveOnly = isConversionFreePrimitive(method.getReturnType())
                    && allParametersAreConversionFreePrimitives(parameterTypes);

            return new InvocationPlan(
                    invoker,
                    method.getParameters(),
                    parameterTypes,
                    method.getReturnType(),
                    requiresArena,
                    hasCallback,
                    primitiveOnly,
                    captureErrno
            );
        }

        private boolean allParametersAreConversionFreePrimitives(
                Class<?>[] parameterTypes
        ) {
            for (Class<?> parameterType : parameterTypes) {
                if (!isConversionFreePrimitive(parameterType)) {
                    return false;
                }
            }

            return true;
        }

        private boolean isConversionFreePrimitive(Class<?> type) {
            return type.isPrimitive()
                    && type != boolean.class
                    && type != char.class;
        }
    }

    private static void validateCritical(Method method) {
        if (!method.isAnnotationPresent(NativeCritical.class)) {
            return;
        }

        if (method.isAnnotationPresent(NativeErrno.class)) {
            throw new IllegalArgumentException(
                    "@NativeCritical cannot be combined with @NativeErrno: "
                            + method
            );
        }

        for (Class<?> parameterType : method.getParameterTypes()) {
            if (parameterType.isAnnotationPresent(NativeCallback.class)) {
                throw new IllegalArgumentException(
                        "Critical downcalls cannot accept native callbacks: "
                                + method
                );
            }
        }
    }

    private static class InvocationPlan {

        private final MethodHandle invoker;
        private final Parameter[] parameters;
        private final Class<?>[] parameterTypes;
        private final Class<?> returnType;
        private final boolean requiresArena;
        private final boolean hasCallback;
        private final boolean primitiveOnly;
        private final boolean captureErrno;

        private InvocationPlan(
                MethodHandle invoker,
                Parameter[] parameters,
                Class<?>[] parameterTypes,
                Class<?> returnType,
                boolean requiresArena,
                boolean hasCallback,
                boolean primitiveOnly,
                boolean captureErrno
        ) {
            this.invoker = invoker;
            this.parameters = parameters;
            this.parameterTypes = parameterTypes;
            this.returnType = returnType;
            this.requiresArena = requiresArena;
            this.hasCallback = hasCallback;
            this.primitiveOnly = primitiveOnly;
            this.captureErrno = captureErrno;
        }
    }
}
