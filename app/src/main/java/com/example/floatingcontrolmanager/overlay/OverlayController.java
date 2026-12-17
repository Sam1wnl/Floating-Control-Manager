package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.util.Log;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import com.example.floatingcontrolmanager.util.DensityUtils;
import java.util.function.Consumer;

/** 表示・位置更新・解放とジェスチャー通知の統括。 */
public final class OverlayController implements OverlayCallbacks.GestureListener {
    private static final String TAG = "OverlayGesture";
    private final OverlayWindowManager windowManager;
    private final DisplayBoundsProvider boundsProvider;
    private final Consumer<RuntimeException> onWindowFailure;
    private final OverlayStateMachine stateMachine = new OverlayStateMachine();
    private FloatingOverlayView view;
    private GestureController gesture;
    private AvailableBounds bounds;
    private OverlayGeometry geometry, dragStartGeometry;
    private float downRawX, downRawY;
    private boolean released;

    public OverlayController(Context context, Consumer<RuntimeException> onWindowFailure) {
        windowManager = new OverlayWindowManager(context);
        boundsProvider = new DisplayBoundsProvider(windowManager.getWindowContext());
        this.onWindowFailure = onWindowFailure;
    }

    public boolean show() {
        if (released) throw new IllegalStateException("OverlayController is released");
        if (windowManager.isAttached()) return true;
        bounds = boundsProvider.getAvailableBounds();
        geometry = GeometryCalculator.defaultGeometry(bounds, sizePx(), DensityUtils.dpToPx(16, density()));
        view = new FloatingOverlayView(windowManager.getWindowContext());
        gesture = new GestureController(windowManager.getWindowContext(), this);
        view.bindListeners(this, gesture);
        windowManager.attach(view, geometry, 100, bounds);
        stateMachine.showCollapsed();
        return true;
    }

    public void refreshLayout() {
        if (released || !windowManager.isAttached()) return;
        if (gesture != null) gesture.cancelPending();
        stateMachine.finishInteraction();
        dragStartGeometry = null;
        bounds = boundsProvider.getAvailableBounds();
        int size = sizePx();
        updateGeometry(GeometryCalculator.clamp(
                new OverlayGeometry(geometry.x, geometry.y, size, size), bounds));
    }

    private float density() {
        return windowManager.getWindowContext().getResources().getDisplayMetrics().density;
    }

    private int sizePx() { return Math.max(1, DensityUtils.dpToPx(56, density())); }

    private void updateGeometry(OverlayGeometry next) {
        windowManager.update(next, 100, bounds);
        // WindowManager更新が成功したあとに自身の状態を更新する。
        geometry = next;
    }

    @Override public void onPress(float rawX, float rawY) { stateMachine.beginPress(); }
    @Override public void onSingleTap() { report("SINGLE_TAP", R.string.gesture_single); }
    @Override public void onDoubleTap() { report("DOUBLE_TAP", R.string.gesture_double); }
    @Override public void onLongPress() { report("LONG_PRESS", R.string.gesture_long); }

    @Override public void onDragStart(float rawX, float rawY) {
        if (released || !stateMachine.beginDrag()) return;
        try {
            bounds = boundsProvider.getAvailableBounds();
            updateGeometry(GeometryCalculator.clamp(geometry, bounds));
            // rawX/rawYはGestureControllerが保存したACTION_DOWN時点の値。
            downRawX = rawX;
            downRawY = rawY;
            dragStartGeometry = geometry;
            report("DRAG_START", R.string.gesture_drag);
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onDragMove(float rawX, float rawY) {
        if (released || dragStartGeometry == null) return;
        try {
            updateGeometry(GeometryCalculator.move(dragStartGeometry,
                    rawX - downRawX, rawY - downRawY, bounds));
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onDragEnd(boolean cancelled) {
        dragStartGeometry = null;
        Log.d(TAG, cancelled ? "DRAG_CANCEL" : "DRAG_END");
    }

    @Override public void onInteractionFinished() {
        dragStartGeometry = null;
        stateMachine.finishInteraction();
    }
    @Override public void onCancel() { report("CANCEL", R.string.gesture_cancel); }

    private void report(String event, int stringId) {
        if (released || view == null) return;
        Log.d(TAG, event + " / " + stateMachine.getInteractionState());
        view.showGestureResult(stringId);
    }

    public void release() {
        released = true;
        dragStartGeometry = null;
        if (gesture != null) gesture.release();
        if (view != null) view.clearListeners();
        stateMachine.hide();
        // 削除失敗時は参照を保持し、Service.onDestroyから再試行する。
        windowManager.detach();
        gesture = null;
        view = null;
        geometry = null;
        bounds = null;
    }
}
