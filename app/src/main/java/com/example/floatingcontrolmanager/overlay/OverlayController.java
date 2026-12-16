package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.graphics.Rect;
import android.util.Log;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.model.OverlayGeometry;

/** 表示・位置更新・解放とジェスチャー通知の統括。 */
public final class OverlayController implements OverlayCallbacks.GestureListener {
    private static final String TAG = "OverlayGesture";
    private final OverlayWindowManager windowManager;
    private final OverlayStateMachine stateMachine = new OverlayStateMachine();
    private FloatingOverlayView view;
    private GestureController gesture;
    private boolean released;

    public OverlayController(Context context) {
        windowManager = new OverlayWindowManager(context);
    }

    public boolean show() {
        if (released) throw new IllegalStateException("OverlayController is released");
        if (windowManager.isAttached()) return true;
        view = new FloatingOverlayView(windowManager.getWindowContext());
        gesture = new GestureController(windowManager.getWindowContext(), this);
        view.bindListeners(this, gesture);
        windowManager.attach(view, initialGeometry(), 100);
        stateMachine.showCollapsed();
        return true;
    }

    public void refreshLayout() {
        if (!released && windowManager.isAttached()) {
            if (gesture != null) gesture.cancelPending();
            stateMachine.finishInteraction();
            windowManager.update(initialGeometry(), 100);
        }
    }

    private OverlayGeometry initialGeometry() {
        Rect safe = windowManager.getAvailableBounds();
        float density = windowManager.getWindowContext().getResources().getDisplayMetrics().density;
        int size = Math.max(1, Math.round(56 * density));
        int margin = Math.round(16 * density);
        int width = Math.min(size, safe.width());
        int height = Math.min(size, safe.height());
        return new OverlayGeometry(
                safe.left + Math.min(margin, safe.width() - width),
                safe.top + Math.min(margin, safe.height() - height),
                width, height);
    }

    @Override public void onPress(float rawX, float rawY) { stateMachine.beginPress(); }
    @Override public void onSingleTap() { report("SINGLE_TAP", R.string.gesture_single); }
    @Override public void onDoubleTap() { report("DOUBLE_TAP", R.string.gesture_double); }
    @Override public void onLongPress() { report("LONG_PRESS", R.string.gesture_long); }

    @Override public void onDragStart(float rawX, float rawY) {
        if (stateMachine.beginDrag()) report("DRAG_START", R.string.gesture_drag);
    }
    @Override public void onDragMove(float rawX, float rawY) {
        // Commit08でWindowManager.updateへ接続する。現時点ではFCは移動しない。
    }
    @Override public void onDragEnd(boolean cancelled) {
        Log.d(TAG, cancelled ? "DRAG_CANCEL" : "DRAG_END");
    }
    @Override public void onInteractionFinished() { stateMachine.finishInteraction(); }
    @Override public void onCancel() { report("CANCEL", R.string.gesture_cancel); }

    private void report(String event, int stringId) {
        if (released || view == null) return;
        Log.d(TAG, event + " / " + stateMachine.getInteractionState());
        view.showGestureResult(stringId);
    }

    public void release() {
        if (gesture != null) gesture.release();
        if (view != null) view.clearListeners();
        stateMachine.hide();
        // 削除失敗時は参照を保持し、Service.onDestroyから再試行する。
        windowManager.detach();
        gesture = null;
        view = null;
        released = true;
    }
}
