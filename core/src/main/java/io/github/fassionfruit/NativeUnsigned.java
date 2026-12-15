package io.github.fassionfruit;

import java.math.BigInteger;

/** Conversion helpers for unsigned C and Rust integer values. */
public final class NativeUnsigned {
    private static final BigInteger TWO_64 = BigInteger.ONE.shiftLeft(64);

    private NativeUnsigned() {}

    public static short toU8(byte value) { return (short) Byte.toUnsignedInt(value); }
    public static int toU16(short value) { return Short.toUnsignedInt(value); }
    public static long toU32(int value) { return Integer.toUnsignedLong(value); }

    public static BigInteger toU64(long value) {
        BigInteger result = BigInteger.valueOf(value);
        return value < 0 ? result.add(TWO_64) : result;
    }

    public static byte fromU8(short value) {
        requireRange(value, 0xffL, "u8");
        return (byte) value;
    }

    public static short fromU16(int value) {
        requireRange(value, 0xffffL, "u16");
        return (short) value;
    }

    public static int fromU32(long value) {
        requireRange(value, 0xffff_ffffL, "u32");
        return (int) value;
    }

    public static long fromU64(BigInteger value) {
        if (value == null || value.signum() < 0 || value.compareTo(TWO_64) >= 0) {
            throw new IllegalArgumentException("Value is outside the u64 range");
        }
        return value.longValue();
    }

    private static void requireRange(long value, long maximum, String type) {
        if (value < 0 || value > maximum) throw new IllegalArgumentException("Value is outside the " + type + " range: " + value);
    }
}
