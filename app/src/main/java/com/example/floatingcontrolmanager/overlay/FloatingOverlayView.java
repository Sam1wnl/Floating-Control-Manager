package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.example.floatingcontrolmanager.R;

public final class FloatingOverlayView extends FrameLayout {
    private final FrameLayout collapsedContent;
    private final TextView label;

    public FloatingOverlayView(Context context) {
        super(context);
        LayoutInflater.from(context).inflate(R.layout.view_floating_overlay, this, true);
        collapsedContent = findViewById(R.id.collapsed_overlay_content);
        label = findViewById(R.id.overlay_gesture_label);
    }

    public void bindListeners(OverlayCallbacks.GestureListener listener,
                              GestureController gesture) {
        collapsedContent.setOnClickListener(v -> listener.onSingleTap());
        collapsedContent.setOnLongClickListener(v -> {
            listener.onLongPress();
            return true;
        });
        collapsedContent.setOnTouchListener(gesture);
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
    }
}
