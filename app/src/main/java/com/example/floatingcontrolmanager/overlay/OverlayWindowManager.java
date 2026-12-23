package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;
import com.example.floatingcontrolmanager.permission.OverlayPermissionRevokedException;
import java.util.function.BooleanSupplier;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;

/** WindowManagerへの追加・更新・削除を一元管理する。 */
public final class OverlayWindowManager {
    private final Context windowContext;
    private final WindowManager manager;
    private final BooleanSupplier permissionCheck;
    private View view;
    private WindowManager.LayoutParams params;
    private boolean added;
    private Runnable placementCheck;

    public OverlayWindowManager(Context context) {
        Display display = context.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) throw new IllegalStateException("Default display unavailable");
        windowContext = context.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        manager = windowContext.getSystemService(WindowManager.class);
        permissionCheck = new OverlayPermissionManager(context)::isGranted;
    }

    // 計装試験で実Windowを追加せず、例外を注入するためのコンストラクタ。
    OverlayWindowManager(Context context, WindowManager manager, BooleanSupplier permissionCheck) {
        this.windowContext = context;
        this.manager = manager;
        this.permissionCheck = permissionCheck;
    }

    public Context getWindowContext() { return windowContext; }
    public boolean isAttached() { return added; }

    public void attach(View target, OverlayGeometry geometry, int opacityPercent,
                       AvailableBounds bounds) {
        checkMainThread();
        requirePermission();
        if (added) return;
        if (view != null) throw new IllegalStateException("Previous window not removed");
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                geometry.width, geometry.height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.setFitInsetsTypes(DisplayBoundsProvider.SAFE_INSET_TYPES);
        p.setFitInsetsIgnoringVisibility(true);
        applyGeometry(p, geometry, opacityPercent, bounds);
        view = target;
        params = p;
        try {
            manager.addView(target, p);
            added = true;
        } catch (RuntimeException ex) {
            try { detach(); } catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
    }

    public void update(OverlayGeometry geometry, int opacityPercent, AvailableBounds bounds) {
        checkMainThread();
        if (!added) return;
        requirePermission();
        WindowManager.LayoutParams next = new WindowManager.LayoutParams();
        next.copyFrom(params);
        applyGeometry(next, geometry, opacityPercent, bounds);
        if (next.x == params.x && next.y == params.y && next.width == params.width
                && next.height == params.height && next.alpha == params.alpha) return;
        // 直後のユーザー操作で座標が変わった場合、古い診断は破棄。
        if (placementCheck != null) {
            view.removeCallbacks(placementCheck);
            placementCheck = null;
        }
        manager.updateViewLayout(view, next);
        params = next;
    }

    private static void applyGeometry(WindowManager.LayoutParams p, OverlayGeometry geometry,
                                      int opacityPercent, AvailableBounds bounds) {
        // Gravity.TOP|LEFTかつfitInsets指定時、LayoutParamsは安全領域の左上が原点。
        p.x = geometry.x - bounds.left;
        p.y = geometry.y - bounds.top;
        p.width = geometry.width;
        p.height = geometry.height;
        p.alpha = Math.max(0, Math.min(100, opacityPercent)) / 100f;
    }

    /** 実測値を診断ログへ出す。OSの一時的な再配置を座標補正式に混ぜない。 */
    public void schedulePlacementCheck(OverlayGeometry expected) {
        if (view == null || !added) return;
        if (placementCheck != null) view.removeCallbacks(placementCheck);
        final View target = view;
        placementCheck = () -> {
            placementCheck = null;
            if (!added || view != target || !target.isAttachedToWindow() || !target.isLaidOut()) return;
            int[] position = new int[2];
            target.getLocationOnScreen(position);
            boolean matches = position[0] == expected.x && position[1] == expected.y
                    && target.getWidth() == expected.width && target.getHeight() == expected.height;
            Log.d("OverlayWindow", "WINDOW_PLACEMENT " + (matches ? "OK" : "DIFF")
                    + " expected=" + expected.x + "," + expected.y + " " + expected.width + "x" + expected.height
                    + " actual=" + position[0] + "," + position[1] + " " + target.getWidth() + "x" + target.getHeight());
        };
        view.postDelayed(placementCheck, 200L);
    }

    public void detach() {
        checkMainThread();
        if (view == null) return;
        if (placementCheck != null) {
            view.removeCallbacks(placementCheck);
            placementCheck = null;
        }
        try {
            manager.removeViewImmediate(view);
        } catch (IllegalArgumentException ex) {
            if (view.getParent() != null || view.isAttachedToWindow()) throw ex;
        }
        view = null;
        params = null;
        added = false;
    }

    private void requirePermission() {
        if (!permissionCheck.getAsBoolean()) throw new OverlayPermissionRevokedException();
    }

    private static void checkMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("Window operation must run on main thread");
        }
    }
}
