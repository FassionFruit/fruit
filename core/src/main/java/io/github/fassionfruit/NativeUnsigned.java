package io.github.fassionfruit;

import java.math.BigInteger;

/** Conversion helpers for unsigned C and Rust integer values. */
public final class NativeUnsigned {
    private static final BigInteger TWO_64 = BigInteger.ONE.shiftLeft(64);

    private NativeUnsigned() {}

    /**
     * Converts the bit pattern of a signed Java byte to its unsigned 8-bit value.
     * @param value the byte containing the unsigned bit pattern
     * @return a value in the range {@code 0} through {@code 255}
     */
    public static short toU8(byte value) { return (short) Byte.toUnsignedInt(value); }
    /**
     * Converts the bit pattern of a signed Java short to its unsigned 16-bit value.
     * @param value the short containing the unsigned bit pattern
     * @return a value in the range {@code 0} through {@code 65535}
     */
    public static int toU16(short value) { return Short.toUnsignedInt(value); }
    /**
     * Converts the bit pattern of a signed Java int to its unsigned 32-bit value.
     * @param value the int containing the unsigned bit pattern
     * @return a value in the range {@code 0} through {@code 4294967295}
     */
    public static long toU32(int value) { return Integer.toUnsignedLong(value); }

    /**
     * Converts the bit pattern of a signed Java long to an unsigned 64-bit integer.
     * @param value the long containing the unsigned bit pattern
     * @return the unsigned value represented as a non-negative {@link BigInteger}
     */
    public static BigInteger toU64(long value) {
        BigInteger result = BigInteger.valueOf(value);
        return value < 0 ? result.add(TWO_64) : result;
    }

    /**
     * Converts an unsigned 8-bit value to its Java byte bit pattern.
     * @param value the unsigned value to convert
     * @return the corresponding byte bit pattern
     * @throws IllegalArgumentException if {@code value} is outside the unsigned 8-bit range
     */
    public static byte fromU8(short value) {
        requireRange(value, 0xffL, "u8");
        return (byte) value;
    }

    /**
     * Converts an unsigned 16-bit value to its Java short bit pattern.
     * @param value the unsigned value to convert
     * @return the corresponding short bit pattern
     * @throws IllegalArgumentException if {@code value} is outside the unsigned 16-bit range
     */
    public static short fromU16(int value) {
        requireRange(value, 0xffffL, "u16");
        return (short) value;
    }

    /**
     * Converts an unsigned 32-bit value to its Java int bit pattern.
     * @param value the unsigned value to convert
     * @return the corresponding int bit pattern
     * @throws IllegalArgumentException if {@code value} is outside the unsigned 32-bit range
     */
    public static int fromU32(long value) {
        requireRange(value, 0xffff_ffffL, "u32");
        return (int) value;
    }

    /**
     * Converts an unsigned 64-bit integer to its Java long bit pattern.
     * @param value the unsigned value to convert
     * @return the corresponding long bit pattern
     * @throws IllegalArgumentException if {@code value} is null or outside the unsigned 64-bit range
     */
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
