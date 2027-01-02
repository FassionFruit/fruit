package io.github.fassionfruit.internal;

import io.github.fassionfruit.annotation.NativeEnumValue;

import java.util.HashMap;
import java.util.Map;

/** Converts between Java enum constants and the integers declared by {@link NativeEnumValue}. */
public final class NativeEnums {

    private static final ClassValue<Mapping> MAPPINGS = new ClassValue<>() {
        @Override
        protected Mapping computeValue(Class<?> type) {
            return createMapping(type);
        }
    };

    private NativeEnums() {
    }

    /**
     * Returns the native integer declared for an enum constant.
     * @param value the enum constant to convert
     * @return the value declared by {@link NativeEnumValue}
     * @throws IllegalArgumentException if the constant is missing {@link NativeEnumValue}
     */
    public static int toNative(Enum<?> value) {
        Integer nativeValue = MAPPINGS.get(value.getDeclaringClass()).values().get(value);

        if (nativeValue == null) {
            throw new IllegalArgumentException(
                    "Missing @NativeEnumValue on " + value.name()
            );
        }

        return nativeValue;
    }

    /**
     * Returns the enum constant that declares a native integer.
     * @param <T> the enum type
     * @param type the enum class to search
     * @param value the native integer
     * @return the first constant declaring {@code value}
     * @throws IllegalArgumentException if no constant declares {@code value}
     */
    public static <T> T fromNative(Class<T> type, int value) {
        Object constant = MAPPINGS.get(type).constants().get(value);

        if (constant == null) {
            throw new IllegalArgumentException("Unknown native enum value: " + value);
        }

        return type.cast(constant);
    }

    private static Mapping createMapping(Class<?> type) {
        Map<Object, Integer> values = new HashMap<>();
        Map<Integer, Object> constants = new HashMap<>();

        for (Object constant : type.getEnumConstants()) {
            NativeEnumValue annotation;

            try {
                annotation = type.getField(((Enum<?>) constant).name())
                        .getAnnotation(NativeEnumValue.class);
            } catch (NoSuchFieldException exception) {
                throw new IllegalStateException(exception);
            }

            if (annotation != null) {
                values.put(constant, annotation.value());
                constants.putIfAbsent(annotation.value(), constant);
            }
        }

        return new Mapping(Map.copyOf(values), Map.copyOf(constants));
    }

    private record Mapping(Map<Object, Integer> values, Map<Integer, Object> constants) {
    }
}
