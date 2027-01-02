package io.github.fassionfruit.internal;

import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;

import java.lang.foreign.AddressLayout;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.reflect.Method;

/** Maps supported Java binding types to FFM layouts and descriptors. */
public final class NativeTypeMapper {

    private NativeTypeMapper() {
    }

    /**
     * Builds the FFM function descriptor for a Java native-binding method.
     * @param method the method whose parameter and return types define the native signature
     * @return the corresponding native function descriptor
     * @throws IllegalArgumentException if a Java type cannot be represented by the supported native ABI
     */
    public static FunctionDescriptor createDescriptor(Method method) {
        Class<?> returnType = method.getReturnType();
        if (returnType == io.github.fassionfruit.NativeAllocation.class
                || returnType == io.github.fassionfruit.NativeCallbackHandle.class
                || returnType == io.github.fassionfruit.structure.NativeOwnedPointer.class) {
            throw new IllegalArgumentException(
                    "Owned native resources cannot be created implicitly from a return value: " + method);
        }

        MemoryLayout[] parameterLayouts = new MemoryLayout[
                method.getParameterCount()
                ];

        Class<?>[] parameterTypes = method.getParameterTypes();

        for (int i = 0; i < parameterTypes.length; i++) {
            parameterLayouts[i] = map(parameterTypes[i]);
        }

        if (returnType == void.class) {
            return FunctionDescriptor.ofVoid(parameterLayouts);
        }

        return FunctionDescriptor.of(
                map(returnType),
                parameterLayouts
        );
    }

    /**
     * Builds a function descriptor for a JVM vtable method, including its leading context pointer.
     * @param method the Java method exported through the vtable
     * @return the descriptor with the context pointer as its first argument
     * @throws IllegalArgumentException if a Java type cannot be represented by the supported native ABI
     */
    public static FunctionDescriptor createJvmMethodDescriptor(Method method) {
        FunctionDescriptor descriptor = createDescriptor(method);

        MemoryLayout[] arguments = new MemoryLayout[
                descriptor.argumentLayouts().size() + 1
                ];

        arguments[0] = ValueLayout.ADDRESS;

        for (int i = 0; i < descriptor.argumentLayouts().size(); i++) {
            arguments[i + 1] = descriptor.argumentLayouts().get(i);
        }

        if (descriptor.returnLayout().isEmpty()) {
            return FunctionDescriptor.ofVoid(arguments);
        }

        return FunctionDescriptor.of(
                descriptor.returnLayout().orElseThrow(),
                arguments
        );
    }

    /**
     * Returns the zero value of the FFM carrier used for a Java type.
     * @param type the Java type returned to native code
     * @return the zero carrier value, or {@code null} for {@code void}
     * @throws IllegalArgumentException if the type is not supported
     */
    public static Object zeroCarrier(Class<?> type) {
        if (type == void.class) return null;

        return switch (map(type)) {
            case ValueLayout.OfByte _ -> (byte) 0;
            case ValueLayout.OfShort _ -> (short) 0;
            case ValueLayout.OfInt _ -> 0;
            case ValueLayout.OfLong _ -> 0L;
            case ValueLayout.OfFloat _ -> 0.0f;
            case ValueLayout.OfDouble _ -> 0.0d;
            case AddressLayout _ -> MemorySegment.NULL;
            default -> throw new IllegalArgumentException(
                    "Unsupported native type: " + type.getName()
            );
        };
    }

    /**
     * Returns the native memory layout used to represent a Java type.
     * @param type the Java type to map
     * @return the corresponding FFM memory layout
     * @throws IllegalArgumentException if the type is not supported
     */
    public static MemoryLayout map(Class<?> type) {
        if (type.isAnnotationPresent(NativeCallback.class)) {
            return ValueLayout.ADDRESS;
        }

        if (type.isAnnotationPresent(NativeStructure.class)
                || type.isAnnotationPresent(NativeUnion.class)) {
            return ValueLayout.ADDRESS;
        }

        if (type == String.class || type == java.lang.foreign.MemorySegment.class
                || type == io.github.fassionfruit.NativeAllocation.class
                || type == io.github.fassionfruit.NativeCallbackHandle.class
                || type == io.github.fassionfruit.structure.NativePointerValue.class
                || type == io.github.fassionfruit.structure.NativeOwnedPointer.class) {
            return ValueLayout.ADDRESS;
        }

        if (type.isEnum()) return ValueLayout.JAVA_INT;
        if (type == byte.class || type == Byte.class) return ValueLayout.JAVA_BYTE;
        if (type == short.class || type == Short.class
                || type == char.class || type == Character.class) {
            return ValueLayout.JAVA_SHORT;
        }
        if (type == int.class || type == Integer.class
                || type == boolean.class || type == Boolean.class) {
            return ValueLayout.JAVA_INT;
        }
        if (type == long.class || type == Long.class) return ValueLayout.JAVA_LONG;
        if (type == float.class || type == Float.class) return ValueLayout.JAVA_FLOAT;
        if (type == double.class || type == Double.class) return ValueLayout.JAVA_DOUBLE;

        throw new IllegalArgumentException(
                "Unsupported native type: " + type.getName()
        );
    }
}
