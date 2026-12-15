package io.github.fassionfruit.annotation.structure;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares one method slot in a {@link JvmStructure} vtable. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface JvmMethod {
    /**
     * Returns the zero-based slot index in the exported vtable.
     *
     * @return the vtable slot index, or {@code -1} when unspecified
     */
    int order() default -1;
}
