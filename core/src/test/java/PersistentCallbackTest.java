import io.github.fassionfruit.FFM;
import io.github.fassionfruit.annotation.NativeCallback;
import io.github.fassionfruit.annotation.NativeLibrary;
import io.github.fassionfruit.annotation.NativeSymbol;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PersistentCallbackTest {

    @NativeCallback
    interface PersistentCallback {
        int invoke(int value);
    }

    @NativeLibrary("../native/test")
    interface CallbackLibrary {
        @NativeSymbol("execute_callback")
        int execute(MemorySegment callback, int value);
    }

    @Test
    void keepsCallbackAliveForTheSuppliedArenaLifetime() {
        CallbackLibrary library = FFM.load(CallbackLibrary.class);

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment callback = FFM.callback(
                    PersistentCallback.class,
                    value -> value * 3,
                    arena
            );

            assertEquals(42, library.execute(callback, 14));
        }
    }
}
