package io.github.fassionfruit.internal;

import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativePointer;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import io.github.fassionfruit.structure.NativeStructureHandler;
import io.github.fassionfruit.structure.NativeStructureLayout;
import io.github.fassionfruit.structure.NativePointerValue;
import io.github.fassionfruit.structure.NativeOwnedPointer;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Converts Java binding values to and from FFM carrier values. */
public final class NativeValueConverter {

    private static final long MAX_STRING_BYTES = 1024 * 1024;

    private static final Linker LINKER = Linker.nativeLinker();
    private static final MethodHandle INVOKE_CALLBACK = createCallbackInvoker();
    private static final ConcurrentHashMap<Class<?>, CallbackPlan> CALLBACK_PLANS =
            new ConcurrentHashMap<>();

    private NativeValueConverter() {
    }

    /**
     * Converts a Java value to the FFM carrier expected by a native function.
     * @param type the declared Java parameter type
     * @param value the Java value to convert
     * @param arena the arena used for temporary strings and callback stubs
     * @return the value in the carrier representation expected by the linker
     * @throws IllegalArgumentException if the value is incompatible with the declared type
     */
    public static Object toNative(Class<?> type, Object value, Arena arena) {
        if (value == null) {
            if (type == String.class
                    || type == MemorySegment.class
                    || type == NativePointerValue.class
                    || type == NativeOwnedPointer.class
                    || type.isAnnotationPresent(NativeStructure.class)
                    || type.isAnnotationPresent(NativeUnion.class)
                    || type.isAnnotationPresent(NativeCallback.class)) {
                return MemorySegment.NULL;
            }

            return null;
        }

        if (type.isAnnotationPresent(NativeCallback.class)) {
            if (!type.isInstance(value)) {
                throw new IllegalArgumentException(
                        "Expected native callback: " + type.getName()
                );
            }

            return createCallbackStub(type, value, arena);
        }

        if (type.isAnnotationPresent(NativeStructure.class)) {
            if (!type.isInstance(value)) {
                throw new IllegalArgumentException(
                        "Expected native structure: " + type.getName()
                );
            }

            return NativeStructureHandler.getSegment(value);
        }

        if (type.isAnnotationPresent(NativeUnion.class)) {
            if (!type.isInstance(value)) {
                throw new IllegalArgumentException(
                        "Expected native union: " + type.getName()
                );
            }

            return NativeStructureHandler.getSegment(value);
        }

        if (type == String.class) {
            return arena.allocateFrom((String) value);
        }

        if (type == MemorySegment.class) {
            return value;
        }

        if (type == NativePointerValue.class) {
            return ((NativePointerValue<?>) value).segment();
        }

        if (type == NativeOwnedPointer.class) {
            return ((NativeOwnedPointer) value).segment();
        }

        if (type == char.class || type == Character.class) {
            return (short) ((Character) value).charValue();
        }

        if (type == boolean.class || type == Boolean.class) {
            return (boolean) value ? 1 : 0;
        }

        if (type.isEnum()) {
            return NativeEnums.toNative((Enum<?>) value);
        }

        return value;
    }

    /**
     * Converts a Java method parameter value to its native carrier, enforcing {@link NativePointer} nullability.
     * @param parameter the reflected parameter declaration
     * @param value the argument supplied by the caller
     * @param arena the arena used for temporary native allocations
     * @return the converted native carrier value
     * @throws IllegalArgumentException if a non-nullable pointer parameter receives {@code null}, or if conversion fails
     */
    public static Object toNative(
            Parameter parameter,
            Object value,
            Arena arena
    ) {
        NativePointer pointer = parameter.getAnnotation(
                NativePointer.class
        );

        if (pointer != null
                && !pointer.nullable()
                && value == null) {
            throw new IllegalArgumentException(
                    "Native pointer cannot be null: "
                            + parameter.getName()
            );
        }

        return toNative(
                parameter.getType(),
                value,
                arena
        );
    }

    /**
     * Converts a native FFM carrier value to the declared Java return or parameter type.
     * @param type the declared Java type
     * @param value the value returned by the native linker
     * @return the converted Java value
     * @throws IllegalArgumentException if the native value cannot be represented by the declared Java type
     */
    public static Object fromNative(Class<?> type, Object value) {
        if (type == void.class) return null;

        if (type.isAnnotationPresent(NativeStructure.class)) {
            MemorySegment segment = (MemorySegment) value;

            if (segment.address() == 0) {
                return null;
            }

            long size = NativeStructureLayout.create(type).byteSize();

            MemorySegment structureSegment = segment.reinterpret(size);

            return NativeStructureHandler.create(type, structureSegment);
        }

        if (type.isAnnotationPresent(NativeUnion.class)) {
            MemorySegment segment = (MemorySegment) value;

            if (segment.address() == 0) {
                return null;
            }

            long size = NativeStructureLayout.create(type).byteSize();
            return NativeStructureHandler.create(
                    type,
                    segment.reinterpret(size)
            );
        }

        if (type == String.class) {
            MemorySegment segment = (MemorySegment) value;

            if (segment.address() == 0) return null;

            return segment.reinterpret(MAX_STRING_BYTES).getString(0);
        }

        if (type == MemorySegment.class) return value;

        if (type == NativePointerValue.class) return NativePointerValue.of((MemorySegment) value);

        if (type == NativeOwnedPointer.class) {
            throw new IllegalArgumentException("Native resource return values require an explicit ownership policy; declare MemorySegment or NativePointerValue and wrap native-owned pointers with FFM.own");
        }

        if (type == char.class || type == Character.class) {
            return (char) (short) value;
        }

        if (type == boolean.class || type == Boolean.class) {
            return ((int) value) != 0;
        }

        if (type.isEnum()) {
            return NativeEnums.fromNative(type, (int) value);
        }

        return value;
    }

    /**
     * Creates an upcall stub that adapts a Java callback to the native function-pointer ABI.
     * @param type the callback interface annotated with {@link NativeCallback}
     * @param callback the Java object implementing the callback interface
     * @param arena the arena that owns the upcall stub
     * @return the native function pointer for the callback
     * @throws IllegalArgumentException if the callback interface is invalid or its method signature is unsupported
     */
    public static MemorySegment createCallbackStub(
            Class<?> type,
            Object callback,
            Arena arena
    ) {
        return createCallbackStub(type, callback, arena, null);
    }

    /**
     * Creates an upcall stub that reports failures instead of letting them terminate the JVM.
     * @param type the callback interface annotated with {@link NativeCallback}
     * @param callback the Java object implementing the callback interface
     * @param arena the arena that owns the upcall stub
     * @param failureHandler receives exceptions thrown while the callback runs, after which native code receives zero;
     *                       {@code null} lets exceptions escape, which terminates the JVM
     * @return the native function pointer for the callback
     * @throws IllegalArgumentException if the callback interface is invalid or its method signature is unsupported
     */
    public static MemorySegment createCallbackStub(
            Class<?> type,
            Object callback,
            Arena arena,
            Consumer<Throwable> failureHandler
    ) {
        CallbackPlan plan = CALLBACK_PLANS.computeIfAbsent(
                type,
                NativeValueConverter::createCallbackPlan
        );

        MethodHandle target = MethodHandles.insertArguments(
                INVOKE_CALLBACK,
                0,
                callback,
                plan.invoker(),
                arena,
                failureHandler
        );

        target = target.asCollector(
                Object[].class,
                plan.method().getParameterCount()
        );

        target = target.asType(plan.methodType());

        return LINKER.upcallStub(target, plan.descriptor(), arena);
    }

    private static CallbackPlan createCallbackPlan(Class<?> type) {
        Method method = findCallbackMethod(type);
        FunctionDescriptor descriptor = NativeTypeMapper.createDescriptor(method);

        try {
            MethodHandle invoker = MethodHandles.privateLookupIn(
                    method.getDeclaringClass(),
                    MethodHandles.lookup()
            ).unreflect(method);

            return new CallbackPlan(
                    method,
                    invoker,
                    descriptor,
                    toMethodType(descriptor)
            );
        } catch (IllegalAccessException exception) {
            throw new IllegalArgumentException(
                    "Cannot access native callback method: " + method,
                    exception
            );
        }
    }

    private static MethodHandle createCallbackInvoker() {
        try {
            return MethodHandles.lookup().findStatic(
                    NativeValueConverter.class,
                    "invokeCallback",
                    MethodType.methodType(
                            Object.class,
                            Object.class,
                            MethodHandle.class,
                            Arena.class,
                            Consumer.class,
                            Object[].class
                    )
            );
        } catch (NoSuchMethodException | IllegalAccessException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static Method findCallbackMethod(Class<?> type) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        Method[] methods = type.getMethods();

        Method callbackMethod = null;

        for (Method method : methods) {
            int modifiers = method.getModifiers();

            if (!Modifier.isAbstract(modifiers)
                    || Modifier.isStatic(modifiers)
                    || method.isBridge()
                    || method.isSynthetic()
                    || method.getDeclaringClass() == Object.class) {
                continue;
            }

            if (callbackMethod != null) {
                throw new IllegalArgumentException(
                        "Native callback must have exactly one abstract method: "
                                + type.getName()
                );
            }

            callbackMethod = method;
        }

        if (callbackMethod == null) {
            throw new IllegalArgumentException(
                    "Native callback must declare an abstract method: "
                            + type.getName()
            );
        }

        return callbackMethod;
    }

    private static MethodType toMethodType(FunctionDescriptor descriptor) {
        Class<?>[] parameterTypes = descriptor.argumentLayouts()
                .stream()
                .map(NativeValueConverter::getCarrier)
                .toArray(Class<?>[]::new);

        Class<?> returnType = descriptor.returnLayout()
                .<Class<?>>map(NativeValueConverter::getCarrier)
                .orElse(void.class);

        return MethodType.methodType(returnType, parameterTypes);
    }

    private static Class<?> getCarrier(MemoryLayout layout) {
        if (layout instanceof ValueLayout valueLayout) {
            return valueLayout.carrier();
        }

        throw new IllegalArgumentException(
                "Unsupported callback layout: " + layout
        );
    }

    private static Object invokeCallback(
            Object callback,
            MethodHandle callbackInvoker,
            Arena arena,
            Consumer<Throwable> failureHandler,
            Object[] nativeArguments
    ) throws Throwable {
        Class<?> returnType = callbackInvoker.type().returnType();

        try {
            Object[] arguments = new Object[nativeArguments.length];

            for (int i = 0; i < arguments.length; i++) {
                arguments[i] = fromNative(
                        callbackInvoker.type().parameterType(i + 1),
                        nativeArguments[i]
                );
            }

            Object result = callbackInvoker
                    .bindTo(callback)
                    .invokeWithArguments(arguments);

            return toNativeResult(returnType, result, arena);
        } catch (Throwable throwable) {
            if (failureHandler == null) {
                throw throwable;
            }

            failureHandler.accept(throwable);
            return NativeTypeMapper.zeroCarrier(returnType);
        }
    }

    /**
     * Converts the result of an upcall, mapping {@code null} to the zero value of the native carrier.
     * @param type the declared Java return type
     * @param value the value returned by the Java method
     * @param arena the arena that owns returned strings
     * @return the native carrier value, or {@code null} for {@code void}
     */
    public static Object toNativeResult(Class<?> type, Object value, Arena arena) {
        return value == null
                ? NativeTypeMapper.zeroCarrier(type)
                : toNative(type, value, arena);
    }

    private record CallbackPlan(
            Method method,
            MethodHandle invoker,
            FunctionDescriptor descriptor,
            MethodType methodType
    ) {
    }
}
