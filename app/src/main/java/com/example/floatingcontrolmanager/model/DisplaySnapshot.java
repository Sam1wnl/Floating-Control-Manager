package com.example.floatingcontrolmanager.model;

/** 画面情報を一つのスナップショットとして保持する。Android API非依存。 */
public final class DisplaySnapshot {
    public final AvailableBounds bounds;
    public final float density, fontScale;
    public final int rotation;

    public DisplaySnapshot(AvailableBounds bounds, float density, float fontScale, int rotation) {
        if (bounds == null || !Float.isFinite(density) || density <= 0
                || !Float.isFinite(fontScale) || fontScale <= 0 || rotation < 0 || rotation > 3) {
            throw new IllegalArgumentException("Invalid display snapshot");
        }
        this.bounds = bounds;
        this.density = density;
        this.fontScale = fontScale;
        this.rotation = rotation;
    }

    public boolean sameAs(DisplaySnapshot other) {
        return other != null && bounds.left == other.bounds.left && bounds.top == other.bounds.top
                && bounds.right == other.bounds.right && bounds.bottom == other.bounds.bottom
                && density == other.density && fontScale == other.fontScale && rotation == other.rotation;
    }

    public boolean requiresReinflate(DisplaySnapshot other) {
        return other == null || density != other.density || fontScale != other.fontScale;
    }
}
