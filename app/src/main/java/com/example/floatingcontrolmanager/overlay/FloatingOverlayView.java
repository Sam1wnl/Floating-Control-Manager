package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.example.floatingcontrolmanager.R;

import java.util.ArrayList;
import java.util.List;

public final class FloatingOverlayView extends FrameLayout {
    private final FrameLayout collapsedContent;
    private final TextView label;
    private final List<View> childButtons = new ArrayList<>();
    private GestureController boundGesture;

    public FloatingOverlayView(Context context) {
        super(context);
        LayoutInflater.from(context).inflate(R.layout.view_floating_overlay, this, true);
        collapsedContent = findViewById(R.id.collapsed_overlay_content);
        label = findViewById(R.id.overlay_gesture_label);
        // 最初のDOWNを受けたViewが同じタッチストリームを処理する。
        // 追加指を別の子Viewへ分割配送しない。
        setMotionEventSplittingEnabled(false);
        collapsedContent.setMotionEventSplittingEnabled(false);
    }

    public void bindListeners(OverlayCallbacks.GestureListener listener,
                              GestureController gesture) {
        boundGesture = gesture;
        collapsedContent.setOnClickListener(v -> listener.onSingleTap());
        collapsedContent.setOnLongClickListener(v -> {
            listener.onLongPress();
            return true;
        });
        collapsedContent.setOnTouchListener(gesture);
    }

    /**
     * 子ボタン専用のクリック経路。Commit10の展開UIでも利用する。
     * 子ボタンの操作から親のGestureControllerを起動しない。
     */
    public void bindChildButton(View button, View.OnClickListener action) {
        if (boundGesture == null) {
            throw new IllegalStateException("Bind gesture listener first");
        }
        if (!childButtons.contains(button)) childButtons.add(button);
        button.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && boundGesture != null) {
                // 前の親タップが確定待ちなら破棄する。
                boundGesture.cancelPending();
            }
            // Button標準のクリック処理は奪わない。
            return false;
        });
        button.setOnClickListener(v -> {
            if (boundGesture != null) boundGesture.cancelPending();
            action.onClick(v);
        });
    }

    /** Commit06の判定確認用。実際の展開UIはCommit10で追加する。 */
    public void showGestureResult(int stringId) {
        label.setText(stringId);
    }

    public void clearListeners() {
        collapsedContent.setOnTouchListener(null);
        collapsedContent.setOnClickListener(null);
        collapsedContent.setOnLongClickListener(null);
        collapsedContent.setPressed(false);
        for (View button : childButtons) {
            button.setOnTouchListener(null);
            button.setOnClickListener(null);
            button.setPressed(false);
        }
        childButtons.clear();
        boundGesture = null;
    }
}
