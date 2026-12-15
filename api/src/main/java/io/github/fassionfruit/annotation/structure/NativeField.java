package io.github.fassionfruit.annotation.structure;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares one native field getter or setter. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NativeField {
    /**
     * Returns the name of the corresponding native field.
     *
     * @return the native field name
     */
    String value();

    /**
     * Returns the zero-based position of this field in the native layout.
     *
     * @return the field position
     */
    int order();

    /**
     * Returns the fixed number of elements for a {@code NativeArray} field.
     *
     * @return the array element count, or {@code 0} when this is not an array field
     */
    int length() default 0;
}
