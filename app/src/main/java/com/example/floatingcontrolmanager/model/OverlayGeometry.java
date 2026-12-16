package com.example.floatingcontrolmanager.model;

/** 画面座標とサイズ（px）を保持する不変オブジェクト。 */
public final class OverlayGeometry {
    public final int x;
    public final int y;
    public final int width;
    public final int height;

    public OverlayGeometry(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Overlay dimensions must be positive");
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }
}
