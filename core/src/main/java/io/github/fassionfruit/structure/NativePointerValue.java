package io.github.fassionfruit.structure;

import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import java.lang.foreign.MemorySegment;
import java.util.Objects;

/** A non-owning, optionally typed view of a native pointer. */
public final class NativePointerValue<T> {
    private final Class<T> targetType;
    private final MemorySegment segment;

    private NativePointerValue(Class<T> targetType, MemorySegment segment) {
        this.targetType = Objects.requireNonNull(targetType, "targetType");
        this.segment = segment == null ? MemorySegment.NULL : segment;
    }

    public static NativePointerValue<MemorySegment> of(MemorySegment segment) {
        return new NativePointerValue<>(MemorySegment.class, segment);
    }

    public static <T> NativePointerValue<T> of(Class<T> targetType, MemorySegment segment) {
        return new NativePointerValue<>(targetType, segment);
    }

    public MemorySegment segment() { return segment; }
    public boolean isNull() { return segment.address() == 0; }

    /** Dereferences this pointer as its declared target type. */
    public T get() { return as(targetType); }

    /** Creates a bounded view of this pointer without taking ownership. */
    public NativePointerValue<T> reinterpret(long byteSize) {
        if (byteSize < 0) throw new IllegalArgumentException("Byte size cannot be negative");
        return new NativePointerValue<>(targetType,
                isNull() ? MemorySegment.NULL : segment.reinterpret(byteSize));
    }

    /** Views this pointer as an annotated native structure or union. */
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
