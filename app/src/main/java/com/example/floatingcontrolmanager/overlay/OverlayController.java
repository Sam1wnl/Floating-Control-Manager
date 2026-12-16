package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.graphics.Rect;

import com.example.floatingcontrolmanager.model.OverlayGeometry;

/** 一つのOverlayの表示・位置更新・解放を統括する。 */
public final class OverlayController {
    private final OverlayWindowManager windowManager;
    private FloatingOverlayView view;
    private boolean released;

    public OverlayController(Context context) {
        windowManager = new OverlayWindowManager(context);
    }

    public boolean show() {
        if (released) throw new IllegalStateException("OverlayController is released");
        if (windowManager.isAttached()) return true;
        view = new FloatingOverlayView(windowManager.getWindowContext());
        windowManager.attach(view, initialGeometry(), 100);
        return true;
    }

    /** 回転などの構成変更時は、一旦左上の初期位置に補正する。 */
    public void refreshLayout() {
        if (!released && windowManager.isAttached()) {
            windowManager.update(initialGeometry(), 100);
        }
    }

    private OverlayGeometry initialGeometry() {
        Rect safe = windowManager.getAvailableBounds();
        float density = windowManager.getWindowContext().getResources()
                .getDisplayMetrics().density;
        int size = Math.max(1, Math.round(56 * density));
        int margin = Math.round(16 * density);
        int width = Math.min(size, safe.width());
        int height = Math.min(size, safe.height());
        return new OverlayGeometry(
                safe.left + Math.min(margin, safe.width() - width),
                safe.top + Math.min(margin, safe.height() - height),
                width, height);
    }

    public void release() {
        // 削除失敗時は参照を保持し、Service.onDestroyから再試行可能にする。
        windowManager.detach();
        view = null;
        released = true;
    }
}
