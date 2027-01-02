import io.github.fassionfruit.FFM;
import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativeEnumValue;
import io.github.fassionfruit.annotation.NativeLibrary;
import io.github.fassionfruit.annotation.NativeSymbol;
import io.github.fassionfruit.annotation.structure.JvmMethod;
import io.github.fassionfruit.annotation.structure.JvmStructure;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An exception that escapes an upcall terminates the JVM, so every failure must stay on the Java side. */
class UpcallFailureTest {

    enum Mode {
        @NativeEnumValue(0) OFF,
        @NativeEnumValue(1) ON
    }

    @NativeCallback
    interface ModeCallback {
        Mode invoke(Mode mode);
    }

    @JvmStructure
    interface Table {
        @JvmMethod(order = 0)
        boolean flag();

        @JvmMethod(order = 1)
        char letter();

        @JvmMethod(order = 2)
        String text();

        @JvmMethod(order = 3)
        Mode mode();
    }

    @NativeLibrary("../native/abi")
    interface AbiLibrary {
        @NativeSymbol("call_enum")
        int call(ModeCallback callback, int value);

        @NativeSymbol("call_enum")
        int call(MemorySegment callback, int value);

        @NativeSymbol("failing_table_is_zeroed")
        boolean isZeroed(MemorySegment table);
    }

    private final AbiLibrary library = FFM.load(AbiLibrary.class);

    @Test
    void callScopedCallbackFailuresAreRethrownToTheCaller() {
        IllegalStateException failure = new IllegalStateException("callback failure");

        assertSame(failure, assertThrows(IllegalStateException.class, () -> library.call(mode -> {
            throw failure;
        }, 1)));
        assertEquals(1, library.call(mode -> mode, 1));
    }

    @Test
    void persistentCallbacksCaptureArgumentConversionFailures() {
        try (var callback = FFM.callback(ModeCallback.class, mode -> mode)) {
            assertEquals(0, library.call(callback.segment(), 99));
            assertTrue(callback.failure().orElseThrow() instanceof IllegalArgumentException);
        }
    }

    @Test
    void nullEnumResultsBecomeZero() {
        try (var callback = FFM.callback(ModeCallback.class, mode -> null)) {
            assertEquals(0, library.call(callback.segment(), 1));
        }
    }

    @Test
    void exportedMethodsReturnZeroValuesWhenTheyThrow() {
        try (Arena arena = Arena.ofConfined()) {
            assertTrue(library.isZeroed(FFM.export(Table.class, new Table() {
                @Override
                public boolean flag() {
                    throw new IllegalStateException("flag");
                }

                @Override
                public char letter() {
                    throw new IllegalStateException("letter");
                }

                @Override
                public String text() {
                    throw new IllegalStateException("text");
                }

                @Override
                public Mode mode() {
                    return null;
                }
            }, arena)));
        }
    }
}
