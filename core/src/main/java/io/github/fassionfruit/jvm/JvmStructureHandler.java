package io.github.fassionfruit.jvm;

import io.github.fassionfruit.internal.NativeTypeMapper;
import io.github.fassionfruit.internal.NativeValueConverter;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;

/** Exports Java implementations as native-callable vtable structures. */
public final class JvmStructureHandler {

    private static final System.Logger LOGGER =
            System.getLogger(JvmStructureHandler.class.getName());
    private static final Linker LINKER = Linker.nativeLinker();
    private static final MethodHandle INVOKE_JVM_METHOD =
            createInvokeJvmMethodHandle();

    private JvmStructureHandler() {
    }

    /**
     * Allocates a native vtable and creates an upcall stub for each declared JVM method.
     * @param <T> the {@link io.github.fassionfruit.annotation.structure.JvmStructure}-annotated interface type
     * @param type the interface that declares the vtable methods
     * @param implementation the Java object invoked by native callers
     * @param arena the arena that owns the vtable and all generated stubs
     * @return the native segment containing the vtable
     * @throws IllegalArgumentException if the implementation is null or the interface layout is invalid
     */
    public static <T> MemorySegment export(
            Class<T> type,
            T implementation,
            Arena arena
    ) {
        if (implementation == null) {
            throw new IllegalArgumentException(
                    "Implementation must not be null"
            );
        }

        MemoryLayout layout = JvmStructureLayout.create(type);
        List<Method> methods = JvmStructureLayout.getMethods(type);

        MemorySegment segment = arena.allocate(layout);

        segment.set(
                ValueLayout.ADDRESS,
                layout.byteOffset(MemoryLayout.PathElement.groupElement("context")),
                MemorySegment.NULL
        );

        for (Method method : methods) {
            FunctionDescriptor descriptor =
                    NativeTypeMapper.createJvmMethodDescriptor(method);

            MethodHandle target = createTarget(
                    implementation,
                    method,
                    descriptor,
                    arena
            );

            MemorySegment stub = LINKER.upcallStub(
                    target,
                    descriptor,
                    arena
            );

            long offset = layout.byteOffset(
                    MemoryLayout.PathElement.groupElement(method.getName())
            );

            segment.set(ValueLayout.ADDRESS, offset, stub);
        }

        return segment;
    }

    private static MethodHandle createTarget(
            Object implementation,
            Method method,
            FunctionDescriptor descriptor,
            Arena arena
    ) {
        MethodHandle target = INVOKE_JVM_METHOD;

        target = MethodHandles.insertArguments(
                target,
                0,
                createInvoker(implementation, method),
                arena
        );

        target = MethodHandles.dropArguments(
                target,
                0,
                MemorySegment.class
        );

        target = target.asCollector(
                Object[].class,
                method.getParameterCount()
        );

        return target.asType(toMethodType(descriptor));
    }

    private static MethodHandle createInvokeJvmMethodHandle() {
        try {
            return MethodHandles.lookup().findStatic(
                    JvmStructureHandler.class,
                    "invokeJvmMethod",
                    MethodType.methodType(
                            Object.class,
                            MethodHandle.class,
                            Arena.class,
                            Object[].class
                    )
            );
        } catch (NoSuchMethodException | IllegalAccessException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static Object invokeJvmMethod(
            MethodHandle invoker,
            Arena arena,
            Object[] nativeArguments
    ) {
        Class<?> returnType = invoker.type().returnType();

        try {
            Object[] arguments = new Object[nativeArguments.length];

            for (int i = 0; i < nativeArguments.length; i++) {
                arguments[i] = NativeValueConverter.fromNative(
                        invoker.type().parameterType(i),
                        nativeArguments[i]
                );
            }

            return NativeValueConverter.toNativeResult(
                    returnType,
                    invoker.invokeWithArguments(arguments),
                    arena
            );
        } catch (Throwable throwable) {
            // Letting the exception reach native code would terminate the JVM.
            LOGGER.log(
                    System.Logger.Level.WARNING,
                    "Exported JVM method failed; returning zero to native code",
                    throwable
            );
            return NativeTypeMapper.zeroCarrier(returnType);
        }
    }

    private static MethodHandle createInvoker(Object implementation, Method method) {
        try {
            return MethodHandles.privateLookupIn(
                    method.getDeclaringClass(),
                    MethodHandles.lookup()
            ).unreflect(method).bindTo(implementation);
        } catch (IllegalAccessException exception) {
            throw new IllegalArgumentException(
                    "Cannot access exported JVM method: " + method,
                    exception
            );
        }
    }

    private static MethodType toMethodType(FunctionDescriptor descriptor) {
        Class<?>[] parameterTypes = descriptor.argumentLayouts()
                .stream()
                .map(JvmStructureHandler::getCarrier)
                .toArray(Class<?>[]::new);

        Class<?> returnType = descriptor.returnLayout()
                .<Class<?>>map(JvmStructureHandler::getCarrier)
                .orElse(void.class);

        return MethodType.methodType(returnType, parameterTypes);
    }

    private static Class<?> getCarrier(MemoryLayout layout) {
        if (layout instanceof ValueLayout valueLayout) {
            return valueLayout.carrier();
        }

        throw new IllegalArgumentException(
                "Unsupported JVM structure layout: " + layout
        );
    }
}
