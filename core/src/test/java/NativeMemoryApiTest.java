import io.github.fassionfruit.FFM;
import io.github.fassionfruit.NativeAllocation;
import io.github.fassionfruit.NativeUnsigned;
import io.github.fassionfruit.structure.NativeOwnedPointer;
import io.github.fassionfruit.structure.NativePointerValue;
import io.github.fassionfruit.annotation.structure.NativeField;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.structure.NativeStructureHandler;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.ValueLayout;
import io.github.fassionfruit.annotation.NativeCallback;
import java.lang.foreign.MemorySegment;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class NativeMemoryApiTest {
    @NativeCallback
    interface IntCallback {
        int invoke(int value);
    }

    @NativeStructure
    interface Point {
        @NativeField(value = "x", order = 0)
        int x();

        @NativeField(value = "x", order = 0)
        void x(int value);
    }

    @Test
    void unsignedConversionsPreserveAllBits() {
        assertEquals(255, NativeUnsigned.toU8((byte) 0xff));
        assertEquals(65535, NativeUnsigned.toU16((short) 0xffff));
        assertEquals(4294967295L, NativeUnsigned.toU32(-1));
        assertEquals(BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE), NativeUnsigned.toU64(-1L));
        assertEquals((byte) 0xff, NativeUnsigned.fromU8((short) 255));
        assertEquals((short) 0xffff, NativeUnsigned.fromU16(65535));
        assertEquals(-1, NativeUnsigned.fromU32(0xffff_ffffL));
        assertEquals(-1L, NativeUnsigned.fromU64(BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE)));
    }

    @Test
    void unsignedConversionsRejectOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class, () -> NativeUnsigned.fromU8((short) 256));
        assertThrows(IllegalArgumentException.class, () -> NativeUnsigned.fromU16(65536));
        assertThrows(IllegalArgumentException.class, () -> NativeUnsigned.fromU32(0x1_0000_0000L));
        assertThrows(IllegalArgumentException.class, () -> NativeUnsigned.fromU64(BigInteger.ONE.shiftLeft(64)));
    }

    @Test
    void persistentCallbackCapturesExceptionsWithoutThrowingAcrossTheAbi() throws Throwable {
        try (var callback = FFM.callback(IntCallback.class, value -> {
            throw new IllegalStateException("callback failure");
        })) {
            var invoker = Linker.nativeLinker().downcallHandle(
                    callback.segment(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
            );
            int result = (int) invoker.invokeExact(7);
            assertEquals(0, result);
            assertTrue(callback.failure().isPresent());
            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    callback::throwIfFailed
            );
            assertEquals("callback failure", exception.getCause().getMessage());
        }
    }

    @Test
    void allocationOwnsAndClosesItsMemory() {
        NativeAllocation allocation = FFM.allocate(16, 8);
        assertEquals(16, allocation.byteSize());
        assertEquals(16, allocation.segment().byteSize());
        allocation.close();
        allocation.close();
        assertTrue(allocation.isClosed());
        assertThrows(IllegalStateException.class, allocation::segment);
    }

    @Test
    void pointerViewsAreNonOwningAndNullable() {
        NativePointerValue<MemorySegment> pointer = NativePointerValue.of(MemorySegment.NULL);
        assertTrue(pointer.isNull());
        assertNull(pointer.as(MemorySegment.class));
    }

    @Test
    void typedPointerViewsDereferenceNativeStructures() {
        try (Arena arena = Arena.ofConfined()) {
            Point point = FFM.allocateStructure(Point.class, arena);
            point.x(42);
            NativePointerValue<Point> pointer = NativePointerValue.of(
                    Point.class,
                    NativeStructureHandler.getSegment(point)
            );
            assertEquals(42, pointer.get().x());
        }
    }

    @Test
    void ownedPointerInvokesItsDeallocatorExactlyOnce() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment pointer = arena.allocate(8);
            AtomicInteger releases = new AtomicInteger();
            NativeOwnedPointer owned = FFM.own(pointer, ignored -> releases.incrementAndGet());
            assertSame(pointer, owned.segment());
            owned.close();
            owned.close();
            assertTrue(owned.isClosed());
            assertEquals(1, releases.get());
            assertThrows(IllegalStateException.class, owned::segment);
        }
    }
}
