package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.graphics.Insets;
import android.graphics.Rect;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

import com.example.floatingcontrolmanager.model.AvailableBounds;

/** オーバーレイと同じWindowContextから画面の安全領域を取得する。 */
public final class DisplayBoundsProvider {
    static final int SAFE_INSET_TYPES = WindowInsets.Type.systemBars()
            | WindowInsets.Type.displayCutout();
    private final WindowManager windowManager;

    public DisplayBoundsProvider(Context windowContext) {
        windowManager = windowContext.getSystemService(WindowManager.class);
    }

    public AvailableBounds getAvailableBounds() {
        WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
        Rect screen = metrics.getBounds();
        Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(SAFE_INSET_TYPES);
        return new AvailableBounds(screen.left + insets.left, screen.top + insets.top,
                screen.right - insets.right, screen.bottom - insets.bottom);
    }
}
