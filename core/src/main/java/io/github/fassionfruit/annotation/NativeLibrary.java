package io.github.fassionfruit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Associates a Java binding interface with a native library name or path. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface NativeLibrary {
    /**
     * Returns the native library name or path resolved by FassionFruit.
     *
     * @return the library name or path
     */
    String value();
}
