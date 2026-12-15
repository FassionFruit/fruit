import io.github.fassionfruit.FFM;
import io.github.fassionfruit.annotation.NativeLibrary;
import io.github.fassionfruit.annotation.NativeSymbol;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefaultMethodTest {

    @NativeLibrary("../native/test")
    interface UtilityLibrary {
        @NativeSymbol("add_values")
        int add(int left, int right);

        default int addTwice(int value) {
            return add(value, value) * 2;
        }

        static String description() {
            return "utility";
        }
    }

    @Test
    void supportsDefaultAndStaticInterfaceMethods() {
        UtilityLibrary library = FFM.load(UtilityLibrary.class);

        assertEquals(40, library.addTwice(10));
        assertEquals("utility", UtilityLibrary.description());
    }
}
