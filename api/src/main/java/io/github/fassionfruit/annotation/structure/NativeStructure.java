package io.github.fassionfruit.annotation.structure;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks an interface whose fields are laid out as a native C structure. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface NativeStructure {
    /**
     * Indicates whether the structure uses byte packing without field padding.
     *
     * @return {@code true} for a packed structure; {@code false} for the platform ABI alignment
     */
    boolean packed() default false;
}
