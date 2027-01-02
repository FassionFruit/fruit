package io.github.fassionfruit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a single-abstract-method interface as a native callback type.
 *
 * <p>An exception thrown by a callback passed directly to a binding method is rethrown to the Java
 * caller once the native function returns. {@link io.github.fassionfruit.NativeCallbackHandle}
 * records the exception instead. In both cases native code receives zero as the result.</p>
 *
 * <p>Callbacks created with an explicit {@link java.lang.foreign.Arena} must not throw, because an
 * exception that reaches native code terminates the JVM.</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface NativeCallback {
}
