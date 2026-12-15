package io.github.fassionfruit.jvm;

import io.github.fassionfruit.annotation.structure.JvmMethod;
import io.github.fassionfruit.annotation.structure.JvmStructure;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.ValueLayout;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Builds the native vtable layout for a {@code @JvmStructure}. */
public final class JvmStructureLayout {

    private static final ConcurrentHashMap<Class<?>, MemoryLayout> CACHE =
            new ConcurrentHashMap<>();

    private JvmStructureLayout() {
    }

    /**
     * Creates or retrieves the native vtable layout for a {@code @JvmStructure} interface.
     * @param type the annotated interface type
     * @return a structure layout containing the context pointer and ordered method pointers
     * @throws IllegalArgumentException if the type is not an annotated interface or its method declarations are invalid
     */
    public static MemoryLayout create(Class<?> type) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException(
                    type.getName() + " must be an interface"
            );
        }

        if (!type.isAnnotationPresent(JvmStructure.class)) {
            throw new IllegalArgumentException(
                    type.getName() + " is missing @JvmStructure"
            );
        }

        return CACHE.computeIfAbsent(type, JvmStructureLayout::createLayout);
    }

    private static MemoryLayout createLayout(Class<?> type) {
        List<Method> methods = getMethods(type);

        MemoryLayout[] layouts = new MemoryLayout[methods.size() + 1];

        layouts[0] = ValueLayout.ADDRESS.withName("context");

        for (int i = 0; i < methods.size(); i++) {
            layouts[i + 1] = ValueLayout.ADDRESS.withName(
                    methods.get(i).getName()
            );
        }

        return MemoryLayout.structLayout(layouts);
    }

    /**
     * Returns the abstract methods of a JVM structure in their declared native slot order.
     * @param type the {@code @JvmStructure}-annotated interface type
     * @return an immutable list of methods ordered by {@link JvmMethod#order()}
     * @throws IllegalArgumentException if a method lacks {@link JvmMethod}, has an invalid or duplicate order, is overloaded, or if the order sequence is not contiguous
     */
    public static List<Method> getMethods(Class<?> type) {
        Method[] declaredMethods = type.getMethods();

        Set<Integer> orders = new HashSet<>();
        Set<String> names = new HashSet<>();

        List<Method> methods = Arrays.stream(declaredMethods)
                .filter(method -> {
                    int modifiers = method.getModifiers();

                    return Modifier.isAbstract(modifiers)
                            && !Modifier.isStatic(modifiers)
                            && !method.isBridge()
                            && !method.isSynthetic();
                })
                .peek(method -> {
                    JvmMethod annotation = method.getAnnotation(JvmMethod.class);

                    if (annotation == null) {
                        throw new IllegalArgumentException(
                                method.getName() + " is missing @JvmMethod"
                        );
                    }

                    if (annotation.order() < 0) {
                        throw new IllegalArgumentException(
                                method.getName() + " must declare a non-negative order"
                        );
                    }

                    if (!orders.add(annotation.order())) {
                        throw new IllegalArgumentException(
                                "Duplicate @JvmMethod order: " + annotation.order()
                        );
                    }

                    if (!names.add(method.getName())) {
                        throw new IllegalArgumentException(
                                "Overloaded @JvmMethod is not supported: "
                                        + method.getName()
                        );
                    }
                })
                .sorted(Comparator.comparingInt(
                        method -> method.getAnnotation(JvmMethod.class).order()
                ))
                .toList();

        if (methods.isEmpty()) {
            throw new IllegalArgumentException(
                    type.getName() + " must declare at least one @JvmMethod"
            );
        }

        for (int i = 0; i < methods.size(); i++) {
            int order = methods.get(i).getAnnotation(JvmMethod.class).order();

            if (order != i) {
                throw new IllegalArgumentException(
                        "@JvmMethod order must be continuous from 0"
                );
            }
        }

        return methods;
    }
}
