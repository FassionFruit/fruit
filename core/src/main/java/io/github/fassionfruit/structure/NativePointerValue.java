package io.github.fassionfruit.structure;

import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import java.lang.foreign.MemorySegment;
import java.util.Objects;

/**
 * A non-owning, optionally typed view of a native pointer.
 *
 * @param <T> the Java type used when dereferencing the pointer
 */
public final class NativePointerValue<T> {
    private final Class<T> targetType;
    private final MemorySegment segment;

    private NativePointerValue(Class<T> targetType, MemorySegment segment) {
        this.targetType = Objects.requireNonNull(targetType, "targetType");
        this.segment = segment == null ? MemorySegment.NULL : segment;
    }

    /**
     * Creates a non-owning view of an untyped native pointer.
     * @param segment the native pointer; {@code null} is treated as {@link MemorySegment#NULL}
     * @return a pointer view whose target type is {@link MemorySegment}
     */
    public static NativePointerValue<MemorySegment> of(MemorySegment segment) {
        return new NativePointerValue<>(MemorySegment.class, segment);
    }

    /**
     * Creates a non-owning view of a pointer with a declared Java target type.
     * @param <T> the declared pointer target type
     * @param targetType the target type used by {@link #get()}
     * @param segment the native pointer; {@code null} is treated as {@link MemorySegment#NULL}
     * @return a typed pointer view
     * @throws NullPointerException if {@code targetType} is null
     */
    public static <T> NativePointerValue<T> of(Class<T> targetType, MemorySegment segment) {
        return new NativePointerValue<>(targetType, segment);
    }

    /**
     * Returns the underlying non-owning memory segment.
     * @return the pointer segment, which may be {@link MemorySegment#NULL}
     */
    public MemorySegment segment() { return segment; }
    /**
     * Indicates whether this pointer has address zero.
     * @return {@code true} if the pointer is null
     */
    public boolean isNull() { return segment.address() == 0; }

    /**
     * Views the pointer as a {@link MemorySegment}, annotated structure, or annotated union.
     * @param <R> the requested Java view type
     * @param type the requested target type
     * @return the pointer as the requested type, or {@code null} if the pointer is null
     * @throws IllegalArgumentException if {@code type} is not {@link MemorySegment}, {@link NativeStructure}, or {@link NativeUnion}
     */
    public T get() { return as(targetType); }

    /**
     * Creates another non-owning view with the requested accessible byte size.
     * @param byteSize the number of bytes exposed by the returned segment
     * @return a pointer view with the same target type and the requested bounds
     * @throws IllegalArgumentException if {@code byteSize} is negative
     */
    public NativePointerValue<T> reinterpret(long byteSize) {
        if (byteSize < 0) throw new IllegalArgumentException("Byte size cannot be negative");
        return new NativePointerValue<>(targetType,
                isNull() ? MemorySegment.NULL : segment.reinterpret(byteSize));
    }

    /**
     * Views the pointer as a {@link MemorySegment}, annotated structure, or annotated union.
     * @param <R> the requested Java view type
     * @param type the requested target type
     * @return the pointer as the requested type, or {@code null} if the pointer is null
     * @throws IllegalArgumentException if {@code type} is not {@link MemorySegment}, {@link NativeStructure}, or {@link NativeUnion}
     */
    public <R> R as(Class<R> type) {
        if (isNull()) return null;
        if (type == MemorySegment.class) return type.cast(segment);
        if (type.isAnnotationPresent(NativeStructure.class) || type.isAnnotationPresent(NativeUnion.class)) {
            long size = NativeStructureLayout.create(type).byteSize();
            return NativeStructureHandler.create(type, segment.reinterpret(size));
        }
        throw new IllegalArgumentException(
                "Pointer target must be a native structure, union, or MemorySegment: " + type.getName());
    }
}
