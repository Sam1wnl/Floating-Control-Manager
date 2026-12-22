package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PanelInstrumentedTest {
    private static Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    private void main(Runnable run) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(run);
    }
    @Test public void renderSwitchesChildrenAndCount() {
        main(() -> {
            FloatingOverlayView view = new FloatingOverlayView(context());
            assertEquals(View.VISIBLE, view.findViewById(R.id.collapsed_overlay_content).getVisibility());
            assertEquals(View.GONE, view.findViewById(R.id.expanded_overlay_content).getVisibility());
            view.render(OverlayState.EXPANDED, 7);
            assertEquals(View.GONE, view.findViewById(R.id.collapsed_overlay_content).getVisibility());
            assertEquals(View.VISIBLE, view.findViewById(R.id.expanded_overlay_content).getVisibility());
            TextView count = view.findViewById(R.id.overlay_operation_count);
            assertEquals(context().getString(R.string.overlay_count_format, 7), count.getText().toString());
            view.render(OverlayState.EDITING, 7);
            assertEquals(View.VISIBLE, view.findViewById(R.id.overlay_resize_handle).getVisibility());
            assertEquals(View.VISIBLE, view.findViewById(R.id.overlay_edit_done_button).getVisibility());
            assertEquals(View.GONE, view.findViewById(R.id.overlay_collapse_button).getVisibility());
            assertFalse(view.findViewById(R.id.overlay_operation_button).isEnabled());
            view.render(OverlayState.EXPANDED, 7);
            assertEquals(View.GONE, view.findViewById(R.id.overlay_resize_handle).getVisibility());
            assertTrue(view.findViewById(R.id.overlay_operation_button).isEnabled());
        });
    }

    @Test public void buttonsAndHeaderUseSeparateCallbacks() {
        main(() -> {
            FloatingOverlayView view = new FloatingOverlayView(context());
            Recorder r = new Recorder(view);
            GestureController g = new GestureController(context(), r);
            try {
                view.bindListeners(r, r, g);
                view.render(OverlayState.EXPANDED, 0);
                assertTrue(view.findViewById(R.id.overlay_operation_button).performClick());
                assertTrue(view.findViewById(R.id.overlay_collapse_button).performClick());
                assertTrue(view.findViewById(R.id.overlay_close_button).performClick());
                assertEquals(1, r.operations);
                assertEquals(1, r.collapses);
                assertEquals(1, r.closes);
                assertEquals(0, r.single);
                assertEquals(0, r.starts);
                view.render(OverlayState.EDITING, 0);
                assertTrue(view.findViewById(R.id.overlay_edit_done_button).performClick());
                assertEquals(1,r.done);
                assertTrue(view.findViewById(R.id.overlay_panel_header).performClick());
                assertEquals(1,r.single);
            } finally { g.release(); view.clearListeners(); }
        });
    }

    @Test public void longPressOnReleaseDoesNotAlsoTap() {
        main(() -> {
            FloatingOverlayView view = new FloatingOverlayView(context());
            Recorder r = new Recorder(view);
            GestureController g = new GestureController(context(), r);
            try {
                view.bindListeners(r, r, g);
                View collapsed = view.findViewById(R.id.collapsed_overlay_content);
                long now = SystemClock.uptimeMillis();
                long down = Math.max(0, now - ViewConfiguration.getLongPressTimeout() - 10L);
                MotionEvent d = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 10,10,0);
                MotionEvent u = MotionEvent.obtain(down, now, MotionEvent.ACTION_UP, 10,10,0);
                try { g.onTouch(collapsed,d); g.onTouch(collapsed,u); }
                finally { d.recycle(); u.recycle(); }
                assertEquals(1,r.longPress);
                assertEquals(0,r.single);
                assertEquals(0,r.starts);
                assertEquals(View.VISIBLE, view.findViewById(R.id.overlay_edit_done_button).getVisibility());
            } finally { g.release(); view.clearListeners(); }
        });
    }

    @Test public void storeRejectsStaleSessionAndUpdatesRunningState() {
        main(() -> {
            RuntimeStateStore store = new RuntimeStateStore();
            long id = store.reserveStart();
            store.publishOverlay(id, OverlayState.EXPANDED, 99);
            assertEquals(ServiceStatus.STARTING, store.current().status);
            store.publishRunning(id, OverlayState.COLLAPSED, 0);
            store.publishOverlay(id + 1, OverlayState.EDITING, 10);
            assertEquals(OverlayState.COLLAPSED, store.current().overlayState);
            store.publishOverlay(id, OverlayState.EXPANDED, 3);
            assertEquals(OverlayState.EXPANDED, store.current().overlayState);
            assertEquals(3, store.current().operationCount);
            store.publishStopping(id, StopReason.USER_OVERLAY);
            store.publishOverlay(id, OverlayState.EDITING, 5);
            assertEquals(3, store.current().operationCount);
            store.publishStopped(id, StopReason.USER_OVERLAY);
            assertEquals(OverlayState.HIDDEN, store.current().overlayState);
            assertEquals(0, store.current().operationCount);
        });
    }

    private static final class Recorder implements OverlayCallbacks.GestureListener, OverlayCallbacks.ViewListener {
        final FloatingOverlayView view;
        int single, starts, longPress, operations, collapses, closes, done;
        Recorder(FloatingOverlayView view) { this.view = view; }
        public void onPress(float x, float y) {}
        public void onSingleTap() { single++; }
        public void onDoubleTap() {}
        public void onLongPress() { longPress++; view.render(OverlayState.EDITING,0); }
        public void onDragStart(float x,float y) { starts++; }
        public void onDragMove(float x,float y) {}
        public void onDragEnd(boolean cancelled) {}
        public void onInteractionFinished() {}
        public void onCancel() {}
        public void onChildPress() {}
        public void onCollapseClicked() { collapses++; }
        public void onEditDoneClicked() { done++; }
        public void onCloseClicked() { closes++; }
        public void onOperationClicked() { operations++; }
    }
}
