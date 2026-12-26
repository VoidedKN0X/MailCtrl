package android.util;

/** Android's own isn't there on a PC. Only for the unit tests, and only what the lock uses: no line breaks. */
public final class Base64 {
    public static final int NO_WRAP = 2;

    public static String encodeToString(byte[] bytes, int flags) {
        return java.util.Base64.getEncoder().encodeToString(bytes);
    }

    public static byte[] decode(String text, int flags) {
        return java.util.Base64.getDecoder().decode(text);
    }
}
