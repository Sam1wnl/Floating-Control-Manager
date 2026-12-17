package com.example.floatingcontrolmanager.model;

/** FCの画面上の位置とサイズ（px）。 */
public final class OverlayGeometry {
    public final int x, y, width, height;

    public OverlayGeometry(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid size");
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }
}
