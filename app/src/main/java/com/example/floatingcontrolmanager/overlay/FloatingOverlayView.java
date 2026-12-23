package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.model.OverlayState;
import java.util.ArrayList;
import java.util.List;

/** 同じルートView内で縮小・展開・編集の表示を切り替える。 */
public final class FloatingOverlayView extends FrameLayout {
    private FrameLayout collapsedContent;
    private View expandedContent, resizeFooter;
    private TextView header, countLabel;
    private View operationButton, collapseButton, closeButton, doneButton, resizeHandle;
    private final List<View> childButtons = new ArrayList<>();
    private GestureController boundGesture;
    private OverlayCallbacks.ViewListener boundViewListener;

    public FloatingOverlayView(Context context) {
        super(context);
        inflateContent();
    }

    /** 密度・文字サイズ変更時のみ子UIを作り直す。Windowのルートは維持。 */
    public void reloadContent() {
        clearListeners();
        removeAllViews();
        inflateContent();
    }

    private void inflateContent() {
        LayoutInflater.from(getContext()).inflate(R.layout.view_floating_overlay, this, true);
        collapsedContent = findViewById(R.id.collapsed_overlay_content);
        expandedContent = findViewById(R.id.expanded_overlay_content);
        header = findViewById(R.id.overlay_panel_header);
        countLabel = findViewById(R.id.overlay_operation_count);
        operationButton = findViewById(R.id.overlay_operation_button);
        collapseButton = findViewById(R.id.overlay_collapse_button);
        closeButton = findViewById(R.id.overlay_close_button);
        doneButton = findViewById(R.id.overlay_edit_done_button);
        resizeHandle = findViewById(R.id.overlay_resize_handle);
        resizeFooter = findViewById(R.id.overlay_resize_footer);
        setMotionEventSplittingEnabled(false);
        ((android.view.ViewGroup) getChildAt(0)).setMotionEventSplittingEnabled(false);
        collapsedContent.setMotionEventSplittingEnabled(false);
        disableSplitting(expandedContent);
        render(OverlayState.COLLAPSED, 0);
    }

    private static void disableSplitting(View view) {
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            group.setMotionEventSplittingEnabled(false);
            for (int i = 0; i < group.getChildCount(); i++) disableSplitting(group.getChildAt(i));
        }
    }

    /** 既存Commit07計装試験との互換用。 */
    public void bindListeners(OverlayCallbacks.GestureListener listener, GestureController gesture) {
        bindListeners(listener, null, gesture);
    }

    public void bindListeners(OverlayCallbacks.GestureListener listener,
                              OverlayCallbacks.ViewListener viewListener, GestureController gesture) {
        boundGesture = gesture;
        boundViewListener = viewListener;
        bindGestureArea(collapsedContent, listener, gesture);
        bindGestureArea(header, listener, gesture);
        gesture.setResizeTarget(resizeHandle);
        resizeHandle.setOnTouchListener(gesture);
        if (viewListener != null) {
            bindChildButton(operationButton, v -> viewListener.onOperationClicked());
            bindChildButton(collapseButton, v -> viewListener.onCollapseClicked());
            bindChildButton(closeButton, v -> viewListener.onCloseClicked());
            bindChildButton(doneButton, v -> viewListener.onEditDoneClicked());
        }
    }

    private static void bindGestureArea(View area, OverlayCallbacks.GestureListener listener,
                                        GestureController gesture) {
        area.setOnClickListener(v -> listener.onSingleTap());
        area.setOnLongClickListener(v -> { listener.onLongPress(); return true; });
        area.setOnTouchListener(gesture);
    }

    private void prepareChildInput() {
        if (boundGesture != null) boundGesture.cancelPending();
        if (boundViewListener != null) boundViewListener.onChildPress();
    }

    public void bindChildButton(View button, View.OnClickListener action) {
        if (boundGesture == null) throw new IllegalStateException("Bind gesture listener first");
        if (!childButtons.contains(button)) childButtons.add(button);
        button.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) prepareChildInput();
            return false;
        });
        button.setOnClickListener(v -> {
            prepareChildInput(); // アクセシビリティ経由のクリックも同じ経路
            action.onClick(v);
        });
    }

    public void render(OverlayState state, int operationCount) {
        boolean collapsed = state == OverlayState.COLLAPSED;
        boolean editing = state == OverlayState.EDITING;
        collapsedContent.setVisibility(collapsed ? VISIBLE : GONE);
        expandedContent.setVisibility(state == OverlayState.EXPANDED || editing ? VISIBLE : GONE);
        header.setText(editing ? R.string.overlay_panel_editing : R.string.overlay_panel_title);
        header.setContentDescription(getContext().getString(editing
                ? R.string.overlay_header_editing_description : R.string.overlay_header_description));
        countLabel.setText(getContext().getString(R.string.overlay_count_format, operationCount));
        operationButton.setEnabled(state == OverlayState.EXPANDED);
        collapseButton.setVisibility(editing ? GONE : VISIBLE);
        doneButton.setVisibility(editing ? VISIBLE : GONE);
        resizeFooter.setVisibility(editing ? VISIBLE : GONE);
        resizeHandle.setVisibility(editing ? VISIBLE : GONE);
    }

    public void clearListeners() {
        clearGestureArea(collapsedContent);
        clearGestureArea(header);
        clearGestureArea(resizeHandle);
        if (boundGesture != null) boundGesture.setResizeTarget(null);
        for (View button : childButtons) {
            button.setOnTouchListener(null);
            button.setOnClickListener(null);
            button.setPressed(false);
        }
        childButtons.clear();
        boundGesture = null;
        boundViewListener = null;
    }

    private static void clearGestureArea(View area) {
        area.setOnTouchListener(null);
        area.setOnClickListener(null);
        area.setOnLongClickListener(null);
        area.setPressed(false);
    }
}
