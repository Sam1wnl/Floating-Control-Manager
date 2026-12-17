package com.example.floatingcontrolmanager.model;

/** 利用可能な画面領域（px）。right/bottomは排他的。 */
public final class AvailableBounds {
    public final int left, top, right, bottom;

    public AvailableBounds(int left, int top, int right, int bottom) {
        if ((long) right - left <= 0 || (long) right - left > Integer.MAX_VALUE
                || (long) bottom - top <= 0 || (long) bottom - top > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid available bounds");
        }
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    public int width() { return right - left; }
    public int height() { return bottom - top; }
}
