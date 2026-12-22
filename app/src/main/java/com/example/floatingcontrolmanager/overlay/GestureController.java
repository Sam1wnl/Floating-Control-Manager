package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * 単指ジェスチャーの識別と、ドラッグ中の追跡指の維持。
 * 画面の移動・展開は行わない。
 * 全メソッドをメインスレッドで呼び出す。
 */
public final class GestureController implements View.OnTouchListener {
    private static final String TAG = "OverlayGesture";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final int touchSlopPx;
    private final int doubleTapSlopPx;
    private final OverlayCallbacks.GestureListener listener;

    private int activePointerId = -1;
    private float downRawX, downRawY;
    private long downTime;
    private View activeView;
    private View resizeTarget;
    private boolean resizeInput;

    /** ハンドルだけリサイズ入力へ振り分ける。bind/clear時に設定する。 */
    public void setResizeTarget(View target) {
        if (resizeTarget != target && activeView != null && resizeInput) cancelPending();
        resizeTarget = target;
    }
    private boolean dragging, longDelivered, secondTap, released;

    private View pendingTapView;
    private float firstTapX, firstTapY;
    private long firstUpTime;
    private Runnable pendingSingleTap;
    private Runnable pendingLongPress;
    private long inputGeneration;

    public GestureController(Context context, OverlayCallbacks.GestureListener listener) {
        ViewConfiguration config = ViewConfiguration.get(context);
        touchSlopPx = config.getScaledTouchSlop();
        doubleTapSlopPx = config.getScaledDoubleTapSlop();
        this.listener = listener;
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        if (released) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                handleDown(view, event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (activePointerId != -1) handleMove(event);
                break;
            case MotionEvent.ACTION_UP:
                if (activePointerId != -1) {
                    if (Build.VERSION.SDK_INT >= 33
                            && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                        cancelPending();
                    } else {
                        handleUp(event);
                    }
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelPending();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                handlePointerDown(event);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                handlePointerUp(event);
                break;
            default:
                break;
        }
        // DOWNから終端までイベントを消費し、標準タップの重複発火を防ぐ。
        return true;
    }

    private void handleDown(View view, MotionEvent event) {
        if (activePointerId != -1) cancelPending();

        boolean forResize = view == resizeTarget;
        boolean wasAttached = view.isAttachedToWindow();
        // 前回のタップが近い位置かつ制限時間内なら、2回目として予約する。
        long elapsed = event.getEventTime() - firstUpTime;
        boolean doubleCandidate = !forResize && pendingTapView == view
                && elapsed >= 0 && elapsed < ViewConfiguration.getDoubleTapTimeout()
                && within(event.getRawX(), event.getRawY(),
                          firstTapX, firstTapY, doubleTapSlopPx);
        if (forResize || doubleCandidate) {
            clearSingleTap();
        } else if (pendingTapView != null) {
            confirmSingleTap(); // 別の単発タップ
        }
        // 前の確定タップで現在の入力先が非表示になった場合は、新しいDOWNまで待つ。
        if (released || (wasAttached && (!view.isAttachedToWindow() || !view.isShown()))) return;

        ++inputGeneration;
        activeView = view;
        resizeInput = forResize;
        activePointerId = event.getPointerId(0);
        downRawX = event.getRawX();
        downRawY = event.getRawY();
        downTime = event.getEventTime();
        dragging = false;
        longDelivered = false;
        secondTap = doubleCandidate;
        view.setPressed(true);
        listener.onPress(downRawX, downRawY);
        // ハンドルはtap/longPressなし。touch slop後にリサイズだけ開始する。
        if (released || activeView == null || resizeInput) return;

        final long generation = inputGeneration;
        pendingLongPress = () -> {
            pendingLongPress = null;
            if (!released && generation == inputGeneration && activeView != null
                    && !dragging && !longDelivered) deliverLongPress();
        };
        mainHandler.postAtTime(pendingLongPress, downTime + ViewConfiguration.getLongPressTimeout());
    }

    private void handlePointerDown(MotionEvent event) {
        if (activePointerId == -1) return;
        if (event.findPointerIndex(activePointerId) < 0) {
            cancelPending();
            return;
        }

        // 複数指の入力を単発・ダブルタップ・長押しと認識しない。
        clearSingleTap();
        clearLongPress();
        secondTap = false;
        if (!dragging) {
            // DRAGGINGでない場合は操作そのものを中止し、新しいDOWNまで待つ。
            cancelPending();
            Log.d(TAG, "MULTI_TOUCH_CANCEL");
            return;
        }
        // 既にドラッグ中なら、追加指の座標は一切使用しない。
        Log.d(TAG, "EXTRA_POINTER_IGNORED id=" + event.getPointerId(event.getActionIndex()));
    }

    private void handlePointerUp(MotionEvent event) {
        if (activePointerId == -1) return;
        int liftedId = event.getPointerId(event.getActionIndex());
        if (liftedId == activePointerId || event.findPointerIndex(activePointerId) < 0) {
            Log.d(TAG, "ACTIVE_POINTER_UP id=" + activePointerId);
            // 残った指に操作を引き継がない。後続MOVE/UPは消費のみ。
            cancelPending();
        } else {
            Log.d(TAG, "EXTRA_POINTER_UP id=" + liftedId);
        }
    }

    private void handleMove(MotionEvent event) {
        int index = event.findPointerIndex(activePointerId);
        if (index < 0) {
            cancelPending();
            return;
        }
        if (event.getPointerCount() > 1 && !dragging) {
            cancelPending();
            return;
        }
        if (longDelivered) return;
        float x = event.getRawX(index);
        float y = event.getRawY(index);
        if (!dragging && !within(x, y, downRawX, downRawY, touchSlopPx)) {
            clearLongPress();
            clearSingleTap();
            secondTap = false;
            dragging = true;
            activeView.setPressed(false);
            if (resizeInput) listener.onResizeStart(downRawX, downRawY);
            else listener.onDragStart(downRawX, downRawY);
        }
        if (dragging) {
            if (resizeInput) listener.onResizeMove(x, y);
            else listener.onDragMove(x, y);
        }
    }

    private void handleUp(MotionEvent event) {
        int index = event.findPointerIndex(activePointerId);
        if (index < 0) {
            cancelPending();
            return;
        }
        // 最終位置も検査し、MOVEが省略された場合の誤タップを防ぐ。
        handleMove(event);
        if (activeView == null) return;
        if (!resizeInput && !dragging && !longDelivered
                && event.getEventTime() - downTime >= ViewConfiguration.getLongPressTimeout()) {
            deliverLongPress();
            // 長押しで画面切替・Service停止が起きると、CANCELが再入する場合がある。
            if (activeView == null || released) return;
        }
        final View completedView = activeView;
        final boolean wasDrag = dragging;
        final boolean wasResize = resizeInput;
        final boolean wasLong = longDelivered;
        final boolean wasSecond = secondTap;
        final float x = downRawX;
        final float y = downRawY;
        resetPress();

        if (wasDrag) {
            if (wasResize) listener.onResizeEnd(false);
            else listener.onDragEnd(false);
        }
        listener.onInteractionFinished();
        if (wasResize || wasDrag || wasLong || released) return;
        if (wasSecond) {
            listener.onDoubleTap();
            return;
        }

        pendingTapView = completedView;
        firstTapX = x;
        firstTapY = y;
        firstUpTime = event.getEventTime();
        final long generation = inputGeneration;
        pendingSingleTap = () -> {
            if (!released && generation == inputGeneration) confirmSingleTap();
        };
        mainHandler.postAtTime(pendingSingleTap,
                firstUpTime + ViewConfiguration.getDoubleTapTimeout());
    }

    private void deliverLongPress() {
        clearLongPress();
        clearSingleTap();
        secondTap = false;
        longDelivered = true;
        activeView.setPressed(false);
        // 標準の長押しアクセシビリティ経路も同じコールバックに接続する。
        activeView.performLongClick();
    }

    private void confirmSingleTap() {
        View view = pendingTapView;
        clearSingleTap();
        if (view != null && !released && view.isAttachedToWindow()) {
            // OnClickListenerを通す。onSingleTapと二重に呼ばない。
            view.performClick();
        }
    }

    private static boolean within(float x, float y, float baseX, float baseY, int slop) {
        float dx = x - baseX;
        float dy = y - baseY;
        return dx * dx + dy * dy <= (float) slop * slop;
    }

    private void clearSingleTap() {
        if (pendingSingleTap != null) mainHandler.removeCallbacks(pendingSingleTap);
        pendingSingleTap = null;
        pendingTapView = null;
    }

    private void clearLongPress() {
        if (pendingLongPress != null) mainHandler.removeCallbacks(pendingLongPress);
        pendingLongPress = null;
    }

    private void resetPress() {
        clearLongPress();
        if (activeView != null) activeView.setPressed(false);
        activeView = null;
        activePointerId = -1;
        resizeInput = false;
        dragging = false;
        longDelivered = false;
        secondTap = false;
    }

    public void cancelPending() {
        boolean hadInput = activeView != null || pendingTapView != null;
        boolean wasDrag = dragging;
        boolean wasResize = resizeInput;
        ++inputGeneration;
        clearSingleTap();
        resetPress();
        if (wasDrag) {
            if (wasResize) listener.onResizeEnd(true);
            else listener.onDragEnd(true);
        }
        if (hadInput) {
            listener.onInteractionFinished();
            listener.onCancel();
        }
    }

    public void release() {
        if (released) return;
        released = true;
        resizeTarget = null;
        // 停止時は遅延処理を全解除してからViewを外す。
        ++inputGeneration;
        clearSingleTap();
        resetPress();
    }
}
