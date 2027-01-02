package io.github.fassionfruit.structure;

import io.github.fassionfruit.annotation.structure.NativeField;
import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativePointer;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import io.github.fassionfruit.internal.NativeTypeMapper;

import java.lang.foreign.GroupLayout;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.SequenceLayout;
import java.lang.foreign.StructLayout;
import java.lang.foreign.UnionLayout;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds and queries layouts for annotated native structures and unions. */
public final class NativeStructureLayout {

    private static final ClassValue<GroupLayout> LAYOUTS = new ClassValue<>() {
        @Override
        protected GroupLayout computeValue(Class<?> type) {
            return createLayout(type);
        }
    };

    private NativeStructureLayout() {
    }

    /**
     * Builds the platform ABI layout for an annotated native structure or union interface.
     * @param type the interface annotated with {@link NativeStructure} or {@link NativeUnion}
     * @return the group layout describing the native fields, padding, and alignment
     * @throws IllegalArgumentException if the type or any field declaration is invalid
     */
    public static GroupLayout create(Class<?> type) {
        return LAYOUTS.get(type);
    }

    private static GroupLayout createLayout(Class<?> type) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        boolean structure = type.isAnnotationPresent(NativeStructure.class);
        boolean union = type.isAnnotationPresent(NativeUnion.class);
        boolean packed = structure && type.getAnnotation(NativeStructure.class).packed();

        if (!structure && !union) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @NativeStructure or @NativeUnion"
            );
        }

        Map<String, FieldInfo> fields = new LinkedHashMap<>();

        for (Method method : type.getMethods()) {
            NativeField annotation = method.getAnnotation(NativeField.class);

            if (annotation == null) {
                continue;
            }

            validateMethod(method);

            String name = annotation.value();

            if (name.isBlank()) {
                throw new IllegalArgumentException(
                        "Structure field name cannot be blank"
                );
            }

            Class<?> fieldType = getFieldType(method);
            Class<?> elementType = getElementType(method);
            int length = annotation.length();

            if (fieldType == NativeOwnedPointer.class) {
                throw new IllegalArgumentException("NativeOwnedPointer cannot be stored as a structure field: " + name);
            }

            if (method.isAnnotationPresent(NativePointer.class)
                    && fieldType != MemorySegment.class
                    && fieldType != NativePointerValue.class
                    && fieldType != NativeOwnedPointer.class) {
                throw new IllegalArgumentException(
                        "@NativePointer requires MemorySegment: " + name
                );
            }

            if (fieldType == NativeArray.class && length <= 0) {
                throw new IllegalArgumentException(
                        "NativeArray length must be greater than zero: " + name
                );
            }

            if (fieldType == NativeArray.class
                    && (elementType == String.class
                    || elementType.isAnnotationPresent(NativeCallback.class))) {
                throw new IllegalArgumentException(
                        "Unsupported NativeArray component type: " + name
                );
            }

            if (fieldType != NativeArray.class && length != 0) {
                throw new IllegalArgumentException(
                        "Length can only be specified for NativeArray: " + name
                );
            }

            FieldInfo info = new FieldInfo(
                    name,
                    annotation.order(),
                    fieldType,
                    elementType,
                    length
            );

            FieldInfo existing = fields.putIfAbsent(name, info);

            if (existing != null && !existing.equals(info)) {
                throw new IllegalArgumentException(
                        "Inconsistent field declaration: " + name
                );
            }
        }

        if (fields.isEmpty()) {
            throw new IllegalArgumentException(
                    "Structure must declare at least one @NativeField"
            );
        }

        List<FieldInfo> orderedFields = new ArrayList<>(fields.values());
        orderedFields.sort(Comparator.comparingInt(FieldInfo::order));

        for (int i = 1; i < orderedFields.size(); i++) {
            if (orderedFields.get(i - 1).order() == orderedFields.get(i).order()) {
                throw new IllegalArgumentException(
                        "Duplicate structure field order: "
                                + orderedFields.get(i).order()
                );
            }
        }

        List<MemoryLayout> layouts = new ArrayList<>();

        if (union) {
            MemoryLayout[] unionLayouts = orderedFields.stream()
                    .map(field -> field.type() == NativeArray.class
                            ? MemoryLayout.sequenceLayout(
                                    field.length(),
                                    map(field.elementType())
                            ).withName(field.name())
                            : map(field.type()).withName(field.name()))
                    .toArray(MemoryLayout[]::new);

            UnionLayout layout = MemoryLayout.unionLayout(unionLayouts);
            long alignment = layout.byteAlignment();
            long paddedSize = (layout.byteSize() + alignment - 1) / alignment * alignment;

            if (paddedSize == layout.byteSize()) {
                return layout;
            }

            // C rounds the size of a union up to its alignment; FFM leaves that to the caller.
            MemoryLayout[] paddedLayouts = Arrays.copyOf(unionLayouts, unionLayouts.length + 1);
            paddedLayouts[unionLayouts.length] = MemoryLayout.paddingLayout(paddedSize);

            return MemoryLayout.unionLayout(paddedLayouts);
        }

        long offset = 0;
        long maxAlignment = 1;

        for (FieldInfo field : orderedFields) {
            MemoryLayout layout;

            if (field.type() == NativeArray.class) {
                layout = MemoryLayout.sequenceLayout(
                        field.length(),
                        map(field.elementType())
                );
            } else {
                layout = map(field.type());
            }

            if (packed) {
                layout = withoutAlignment(layout);
            }

            long alignment = layout.byteAlignment();

            long padding = (alignment - offset % alignment) % alignment;

            if (padding > 0) {
                layouts.add(MemoryLayout.paddingLayout(padding));
                offset += padding;
            }

            layouts.add(layout.withName(field.name()));
            offset += layout.byteSize();

            maxAlignment = Math.max(maxAlignment, alignment);
        }

        long finalPadding = (maxAlignment - offset % maxAlignment) % maxAlignment;

        if (finalPadding > 0) {
            layouts.add(MemoryLayout.paddingLayout(finalPadding));
        }

        return MemoryLayout.structLayout(
                layouts.toArray(MemoryLayout[]::new)
        ).withByteAlignment(maxAlignment);
    }

    /**
     * Returns the byte offset of a named member in a native structure or union.
     * @param type the annotated structure or union interface
     * @param fieldName the native member name declared by {@link NativeField#value()}
     * @return the member's byte offset from the start of the aggregate
     * @throws IllegalArgumentException if the aggregate declaration is invalid
     */
    public static long offset(Class<?> type, String fieldName) {
        return create(type).byteOffset(
                PathElement.groupElement(fieldName)
        );
    }

    /**
     * Returns the memory layout of a named member in a native structure or union.
     * @param type the annotated structure or union interface
     * @param fieldName the native member name declared by {@link NativeField#value()}
     * @return the member's memory layout
     * @throws IllegalArgumentException if the aggregate declaration is invalid
     */
    public static MemoryLayout fieldLayout(Class<?> type, String fieldName) {
        return create(type).select(
                PathElement.groupElement(fieldName)
        );
    }

    /**
     * Maps a supported Java field type to its inline native memory layout.
     * @param type the Java field type
     * @return the corresponding memory layout
     * @throws IllegalArgumentException if the field type is unsupported or represents a callback
     */
    public static MemoryLayout map(Class<?> type) {
        if (type.isAnnotationPresent(NativeCallback.class)) {
            throw new IllegalArgumentException(
                    "Native callbacks are only supported as function values: "
                            + type.getName()
            );
        }

        if (type.isAnnotationPresent(NativeStructure.class)
                || type.isAnnotationPresent(NativeUnion.class)) {
            return create(type);
        }

        return NativeTypeMapper.map(type);
    }

    private static void validateMethod(Method method) {
        if (method.getParameterCount() > 1) {
            throw new IllegalArgumentException(
                    "Structure field method must have zero or one parameter: "
                            + method.getName()
            );
        }

        if (method.getParameterCount() == 0 && method.getReturnType() == void.class) {
            throw new IllegalArgumentException(
                    "Structure getter cannot return void: " + method.getName()
            );
        }

        if (method.getParameterCount() == 1 && method.getReturnType() != void.class) {
            throw new IllegalArgumentException(
                    "Structure setter must return void: " + method.getName()
            );
        }

        if (method.getReturnType() == NativeArray.class
                && method.getParameterCount() != 0) {
            throw new IllegalArgumentException(
                    "NativeArray must be declared as a getter: " + method.getName()
            );
        }
    }

    private static Class<?> getFieldType(Method method) {
        return method.getParameterCount() == 0
                ? method.getReturnType()
                : method.getParameterTypes()[0];
    }

    private static Class<?> getElementType(Method method) {
        if (method.getReturnType() != NativeArray.class) {
            return null;
        }

        if (!(method.getGenericReturnType() instanceof ParameterizedType parameterized)) {
            throw new IllegalArgumentException(
                    "NativeArray must declare its component type: " + method.getName()
            );
        }

        if (!(parameterized.getActualTypeArguments()[0] instanceof Class<?> elementType)) {
            throw new IllegalArgumentException(
                    "Unsupported NativeArray component type: " + method.getName()
            );
        }

        return elementType;
    }

    /** Keeps the internal offsets of a layout while allowing it to start at any address. */
    private static MemoryLayout withoutAlignment(MemoryLayout layout) {
        MemoryLayout result = switch (layout) {
            case SequenceLayout sequence -> MemoryLayout.sequenceLayout(
                    sequence.elementCount(),
                    withoutAlignment(sequence.elementLayout())
            );
            case StructLayout structure -> MemoryLayout.structLayout(memberLayoutsWithoutAlignment(structure));
            case UnionLayout union -> MemoryLayout.unionLayout(memberLayoutsWithoutAlignment(union));
            default -> layout.withByteAlignment(1);
        };

        return layout.name().map(result::withName).orElse(result);
    }

    private static MemoryLayout[] memberLayoutsWithoutAlignment(GroupLayout layout) {
        return layout.memberLayouts().stream()
                .map(NativeStructureLayout::withoutAlignment)
                .toArray(MemoryLayout[]::new);
    }

    private record FieldInfo(
            String name,
            int order,
            Class<?> type,
            Class<?> elementType,
            int length
    ) {
    }
}
