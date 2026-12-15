package io.github.fassionfruit.structure;

import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import java.lang.foreign.MemorySegment;

/** A non-owning view of a native pointer. */
public final class NativePointerValue<T> {
    private final MemorySegment segment;

    private NativePointerValue(MemorySegment segment) {
        this.segment = segment == null ? MemorySegment.NULL : segment;
    }

    public static NativePointerValue<MemorySegment> of(MemorySegment segment) {
        return new NativePointerValue<>(segment);
    }

    public MemorySegment segment() { return segment; }
    public boolean isNull() { return segment.address() == 0; }

    public NativePointerValue<T> reinterpret(long byteSize) {
        if (byteSize < 0) throw new IllegalArgumentException("Byte size cannot be negative");
        return new NativePointerValue<>(isNull() ? MemorySegment.NULL : segment.reinterpret(byteSize));
    }

    public <R> R as(Class<R> type) {
        if (isNull()) return null;
        if (type == MemorySegment.class) return type.cast(segment);
        if (type.isAnnotationPresent(NativeStructure.class) || type.isAnnotationPresent(NativeUnion.class)) {
            long size = NativeStructureLayout.create(type).byteSize();
            return NativeStructureHandler.create(type, segment.reinterpret(size));
        }
        throw new IllegalArgumentException("Pointer target must be a native structure, union, or MemorySegment: " + type.getName());
    }
}
