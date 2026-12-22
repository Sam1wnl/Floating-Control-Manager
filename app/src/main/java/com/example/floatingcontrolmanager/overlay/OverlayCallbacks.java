package com.example.floatingcontrolmanager.overlay;

/** ジェスチャー判定と実際の画面操作を切り離す。 */
public final class OverlayCallbacks {
    private OverlayCallbacks() {}

    public interface ViewListener {
        void onChildPress();
        void onCollapseClicked();
        void onEditDoneClicked();
        void onCloseClicked();
        void onOperationClicked();
    }

    public interface RuntimeListener {
        void onChanged(com.example.floatingcontrolmanager.model.OverlayState state, int operationCount);
    }

    public interface GestureListener {
        void onPress(float rawX, float rawY);
        void onSingleTap();
        void onDoubleTap();
        void onLongPress();
        void onDragStart(float downRawX, float downRawY);
        void onDragMove(float rawX, float rawY);
        void onDragEnd(boolean cancelled);
        // 既存のジェスチャー試験用Recorderとの互換を維持する。
        default void onResizeStart(float downRawX, float downRawY) {}
        default void onResizeMove(float rawX, float rawY) {}
        default void onResizeEnd(boolean cancelled) {}
        void onInteractionFinished();
        void onCancel();
    }
}
