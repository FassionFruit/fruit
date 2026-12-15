package io.github.fassionfruit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Associates a Java method with a native symbol. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NativeSymbol {
    /**
     * Returns the exact exported symbol name to resolve in the native library.
     *
     * @return the native symbol name
     */
    String value();
}
