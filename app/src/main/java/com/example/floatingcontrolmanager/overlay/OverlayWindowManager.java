package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

import com.example.floatingcontrolmanager.model.OverlayGeometry;

/**
 * WindowManagerを直接操作する唯一のクラス。
 * 表示するViewは最大1個とし、メインスレッドからのみ操作する。
 */
public final class OverlayWindowManager {
    private static final int SAFE_INSET_TYPES =
            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();

    private final Context windowContext;
    private final WindowManager manager;
    private View attachedView;
    private WindowManager.LayoutParams params;
    private boolean added;

    public OverlayWindowManager(Context context) {
        checkMainThread();
        DisplayManager displays = context.getSystemService(DisplayManager.class);
        Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) throw new IllegalStateException("Primary display unavailable");
        windowContext = context.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        manager = windowContext.getSystemService(WindowManager.class);
    }

    public Context getWindowContext() {
        return windowContext;
    }

    /** Commit 08/12でDisplayBoundsProviderに抽出・拡張する予定。 */
    public Rect getAvailableBounds() {
        checkMainThread();
        WindowMetrics metrics = manager.getCurrentWindowMetrics();
        Rect bounds = new Rect(metrics.getBounds());
        Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(SAFE_INSET_TYPES);
        bounds.inset(insets.left, insets.top, insets.right, insets.bottom);
        if (bounds.isEmpty()) throw new IllegalStateException("Overlay bounds unavailable");
        return bounds;
    }

    public void attach(View view, OverlayGeometry geometry, int opacityPercent) {
        checkMainThread();
        if (attachedView != null) throw new IllegalStateException("Overlay already managed");
        WindowManager.LayoutParams candidate = new WindowManager.LayoutParams(
                geometry.width, geometry.height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        candidate.gravity = Gravity.TOP | Gravity.LEFT;
        candidate.setFitInsetsTypes(SAFE_INSET_TYPES);
        candidate.setFitInsetsIgnoringVisibility(true);
        writeGeometry(candidate, geometry, opacityPercent);
        attachedView = view;
        params = candidate;
        try {
            manager.addView(view, candidate);
            added = true;
        } catch (RuntimeException exception) {
            // addViewが途中まで成功していた場合も同じViewを解放する。
            try {
                detach();
            } catch (RuntimeException cleanupError) {
                exception.addSuppressed(cleanupError);
            }
            throw exception;
        }
    }

    public void update(OverlayGeometry geometry, int opacityPercent) {
        checkMainThread();
        if (!isAttached()) throw new IllegalStateException("Overlay is not added");
        writeGeometry(params, geometry, opacityPercent);
        manager.updateViewLayout(attachedView, params);
    }

    private void writeGeometry(WindowManager.LayoutParams target,
                               OverlayGeometry geometry, int opacityPercent) {
        Rect safe = getAvailableBounds();
        // LayoutParamsのx/yは安全領域の左上からの相対位置。
        target.width = Math.min(geometry.width, safe.width());
        target.height = Math.min(geometry.height, safe.height());
        target.x = Math.max(0, Math.min(geometry.x - safe.left, safe.width() - target.width));
        target.y = Math.max(0, Math.min(geometry.y - safe.top, safe.height() - target.height));
        target.alpha = Math.max(50, Math.min(100, opacityPercent)) / 100f;
    }

    public boolean isAttached() {
        checkMainThread();
        // addView成功直後はisAttachedToWindowがまだfalseの場合がある。
        return added && attachedView != null;
    }

    public void detach() {
        checkMainThread();
        View view = attachedView;
        if (view == null) return;
        try {
            manager.removeViewImmediate(view);
        } catch (IllegalArgumentException exception) {
            // 既にWindowManagerから削除された場合だけ成功扱いにする。
            if (view.getParent() != null || view.isAttachedToWindow()) throw exception;
        }
        attachedView = null;
        params = null;
        added = false;
    }

    private static void checkMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("Window operations must run on main thread");
        }
    }
}
