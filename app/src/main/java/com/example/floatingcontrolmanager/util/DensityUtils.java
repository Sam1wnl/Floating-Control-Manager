package com.example.floatingcontrolmanager.util;

public final class DensityUtils {
    private DensityUtils() {}

    public static int dpToPx(float dp, float density) {
        validateDensity(density);
        double result = (double) dp * density;
        if (!Double.isFinite(result) || result > Integer.MAX_VALUE || result < Integer.MIN_VALUE) {
            throw new IllegalArgumentException("Invalid dp");
        }
        return (int) Math.round(result);
    }

    public static float pxToDp(int px, float density) {
        validateDensity(density);
        float result = px / density;
        if (!Float.isFinite(result)) throw new IllegalArgumentException("Invalid px");
        return result;
    }

    private static void validateDensity(float density) {
        if (!Float.isFinite(density) || density <= 0f) {
            throw new IllegalArgumentException("Invalid density");
        }
    }
}
