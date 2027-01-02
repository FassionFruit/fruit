package structure;

import io.github.fassionfruit.FFM;
import io.github.fassionfruit.annotation.NativeLibrary;
import io.github.fassionfruit.annotation.NativeSymbol;
import io.github.fassionfruit.annotation.structure.NativeField;
import io.github.fassionfruit.annotation.structure.NativeStructure;
import io.github.fassionfruit.annotation.structure.NativeUnion;
import io.github.fassionfruit.structure.NativeArray;
import io.github.fassionfruit.structure.NativeStructureHandler;
import io.github.fassionfruit.structure.NativeStructureLayout;
import org.junit.jupiter.api.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Compares Java layouts and field access with the layouts produced by the C compiler. */
class StructureAbiTest {

    @NativeStructure
    interface Inner {
        @NativeField(value = "tag", order = 0)
        byte getTag();

        @NativeField(value = "tag", order = 0)
        void setTag(byte value);

        @NativeField(value = "value", order = 1)
        int getValue();

        @NativeField(value = "value", order = 1)
        void setValue(int value);
    }

    @NativeStructure(packed = true)
    interface PackedRecord {
        @NativeField(value = "flag", order = 0)
        byte getFlag();

        @NativeField(value = "flag", order = 0)
        void setFlag(byte value);

        @NativeField(value = "number", order = 1)
        int getNumber();

        @NativeField(value = "number", order = 1)
        void setNumber(int value);

        @NativeField(value = "decimal", order = 2)
        double getDecimal();

        @NativeField(value = "decimal", order = 2)
        void setDecimal(double value);

        @NativeField(value = "values", order = 3, length = 2)
        NativeArray<Integer> getValues();

        @NativeField(value = "inner", order = 4)
        Inner getInner();
    }

    @NativeUnion
    interface PaddedUnion {
        @NativeField(value = "number", order = 0)
        int getNumber();

        @NativeField(value = "number", order = 0)
        void setNumber(int value);

        @NativeField(value = "bytes", order = 1, length = 5)
        NativeArray<Byte> getBytes();
    }

    @NativeStructure
    interface UnionPair {
        @NativeField(value = "values", order = 0, length = 2)
        NativeArray<PaddedUnion> getValues();
    }

    @NativeStructure
    interface Named {
        @NativeField(value = "name", order = 0)
        String getName();

        @NativeField(value = "name", order = 0)
        void setName(String value);
    }

    @NativeStructure
    interface NamedHolder {
        @NativeField(value = "single", order = 0)
        Named getSingle();

        @NativeField(value = "many", order = 1, length = 2)
        NativeArray<Named> getMany();
    }

    @NativeLibrary("../native/abi")
    interface AbiLibrary {
        @NativeSymbol("packed_record_size")
        long packedRecordSize();

        @NativeSymbol("packed_record_inner_offset")
        long packedRecordInnerOffset();

        @NativeSymbol("packed_record_sum")
        double packedRecordSum(PackedRecord value);

        @NativeSymbol("padded_union_size")
        long paddedUnionSize();

        @NativeSymbol("union_pair_second")
        int unionPairSecond(UnionPair value);
    }

    private final AbiLibrary library = FFM.load(AbiLibrary.class);

    @Test
    void packedStructuresSupportMisalignedFieldsArraysAndNestedValues() {
        assertEquals(library.packedRecordSize(), NativeStructureLayout.create(PackedRecord.class).byteSize());
        assertEquals(library.packedRecordInnerOffset(), NativeStructureLayout.offset(PackedRecord.class, "inner"));

        try (Arena arena = Arena.ofConfined()) {
            PackedRecord value = FFM.allocateStructure(PackedRecord.class, arena);
            value.setFlag((byte) 1);
            value.setNumber(20);
            value.setDecimal(300.5);
            value.getValues().set(0, 4000);
            value.getValues().set(1, 50000);
            value.getInner().setTag((byte) 2);
            value.getInner().setValue(600000);

            assertEquals(20, value.getNumber());
            assertEquals(50000, value.getValues().get(1));
            assertEquals(600000, value.getInner().getValue());
            assertEquals(654323.5, library.packedRecordSum(value));
        }
    }

    @Test
    void unionsIncludeTrailingPadding() {
        assertEquals(library.paddedUnionSize(), NativeStructureLayout.create(PaddedUnion.class).byteSize());

        try (Arena arena = Arena.ofConfined()) {
            UnionPair pair = FFM.allocateStructure(UnionPair.class, arena);
            pair.getValues().get(1).setNumber(77);
            assertEquals(77, library.unionPairSecond(pair));
        }
    }

    @Test
    void nestedStringsAreOwnedByTheArenaOfTheOuterStructure() {
        try (Arena arena = Arena.ofConfined()) {
            NamedHolder holder = FFM.allocateStructure(NamedHolder.class, arena);
            holder.getSingle().setName("single");
            holder.getMany().get(1).setName("element");

            assertEquals("single", holder.getSingle().getName());
            assertEquals("element", holder.getMany().get(1).getName());
            assertEquals(arena.scope(), stringScope(holder.getSingle()));
            assertEquals(arena.scope(), stringScope(holder.getMany().get(1)));
        }
    }

    @Test
    void layoutErrorsAreReportedOnEveryAttempt() {
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThrows(IllegalArgumentException.class, () -> NativeStructureLayout.create(String.class));
        }
    }

    /** Reads the arena used for string storage, which is otherwise only observable as a use-after-free. */
    private static MemorySegment.Scope stringScope(Object proxy) {
        try {
            var field = NativeStructureHandler.class.getDeclaredField("stringArena");
            field.setAccessible(true);
            return ((Arena) field.get(java.lang.reflect.Proxy.getInvocationHandler(proxy))).scope();
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
