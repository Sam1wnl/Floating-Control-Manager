package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.ui.MainActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class GestureControllerInstrumentedTest {
    private static final class Recorder implements OverlayCallbacks.GestureListener {
        int press, single, doubleTap, longPress, starts, ends, cancelledEnds, cancels, finished;
        float lastX;
        @Override public void onPress(float x, float y) { press++; }
        @Override public void onSingleTap() { single++; }
        @Override public void onDoubleTap() { doubleTap++; }
        @Override public void onLongPress() { longPress++; }
        @Override public void onDragStart(float x, float y) { starts++; }
        @Override public void onDragMove(float x, float y) { lastX = x; }
        @Override public void onDragEnd(boolean cancelled) {
            if (cancelled) cancelledEnds++; else ends++;
        }
        @Override public void onInteractionFinished() { finished++; }
        @Override public void onCancel() { cancels++; }
    }

    private static MotionEvent event(long down, int action, int[] ids, float[] xs) {
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = ids[i];
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = xs[i];
            coords[i].y = 10;
            coords[i].pressure = 1;
            coords[i].size = 1;
        }
        return MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, ids.length,
                properties, coords, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
    }

    private static int pointerAction(int action, int index) {
        return action | (index << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
    }

    private static void send(GestureController g, View view, long down, int action,
                             int[] ids, float[] xs) {
        MotionEvent e = event(down, action, ids, xs);
        try { assertTrue(g.onTouch(view, e)); }
        finally { e.recycle(); }
    }

    private static void dispatch(View root, long down, int action, float x) {
        MotionEvent e = event(down, action, new int[]{3}, new float[]{x});
        try { assertTrue(root.dispatchTouchEvent(e)); }
        finally { e.recycle(); }
    }

    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test public void additionalFingerDoesNotChangeDragCoordinates() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Recorder rec = new Recorder();
            View v = new View(context());
            GestureController g = new GestureController(context(), rec);
            float x = 20 + ViewConfiguration.get(context()).getScaledTouchSlop() + 50;
            long d = SystemClock.uptimeMillis();
            try {
                send(g,v,d,MotionEvent.ACTION_DOWN,new int[]{3},new float[]{20});
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{3},new float[]{x});
                send(g,v,d,pointerAction(MotionEvent.ACTION_POINTER_DOWN,1),
                        new int[]{3,7},new float[]{x,900});
                // インデックスの並びを変え、元のID=3だけを追跡できるか確認。
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{7,3},new float[]{800,x+30});
                assertEquals(x+30, rec.lastX, 0.01f);
                send(g,v,d,pointerAction(MotionEvent.ACTION_POINTER_UP,0),
                        new int[]{7,3},new float[]{800,x+30});
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{3},new float[]{x+60});
                assertEquals(x+60, rec.lastX, 0.01f);
                send(g,v,d,MotionEvent.ACTION_UP,new int[]{3},new float[]{x+60});
                assertEquals(1,rec.starts);
                assertEquals(1,rec.ends);
                assertEquals(0,rec.cancelledEnds);
                assertEquals(0,rec.cancels);
                assertEquals(1,rec.finished);
            } finally { g.release(); }
        });
    }

    @Test public void activeFingerUpCancelsAndDoesNotTransferDrag() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Recorder rec = new Recorder();
            View v = new View(context());
            GestureController g = new GestureController(context(), rec);
            float x = 20 + ViewConfiguration.get(context()).getScaledTouchSlop() + 50;
            long d = SystemClock.uptimeMillis();
            try {
                send(g,v,d,MotionEvent.ACTION_DOWN,new int[]{3},new float[]{20});
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{3},new float[]{x});
                send(g,v,d,pointerAction(MotionEvent.ACTION_POINTER_DOWN,1),
                        new int[]{3,7},new float[]{x,900});
                send(g,v,d,pointerAction(MotionEvent.ACTION_POINTER_UP,0),
                        new int[]{3,7},new float[]{x,900});
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{7},new float[]{950});
                send(g,v,d,MotionEvent.ACTION_UP,new int[]{7},new float[]{950});
                assertEquals(x,rec.lastX,0.01f);
                assertEquals(0,rec.ends);
                assertEquals(1,rec.cancelledEnds);
                assertEquals(1,rec.cancels);
                assertEquals(1,rec.finished);
                long next = SystemClock.uptimeMillis();
                send(g,v,next,MotionEvent.ACTION_DOWN,new int[]{9},new float[]{20});
                send(g,v,next,MotionEvent.ACTION_MOVE,new int[]{9},new float[]{x});
                send(g,v,next,MotionEvent.ACTION_UP,new int[]{9},new float[]{x});
                assertEquals(2,rec.starts);
                assertEquals(1,rec.ends);
            } finally { g.release(); }
        });
    }

    @Test public void cancelDuringDragEndsOnceAndClearsPressed() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Recorder rec = new Recorder();
            View v = new View(context());
            GestureController g = new GestureController(context(), rec);
            float x = 20 + ViewConfiguration.get(context()).getScaledTouchSlop() + 50;
            long d = SystemClock.uptimeMillis();
            try {
                send(g,v,d,MotionEvent.ACTION_DOWN,new int[]{3},new float[]{20});
                send(g,v,d,MotionEvent.ACTION_MOVE,new int[]{3},new float[]{x});
                send(g,v,d,MotionEvent.ACTION_CANCEL,new int[]{3},new float[]{x});
                send(g,v,d,MotionEvent.ACTION_CANCEL,new int[]{3},new float[]{x});
                assertEquals(1, rec.cancelledEnds);
                assertEquals(1, rec.finished);
                assertEquals(1, rec.cancels);
                assertFalse(v.isPressed());
            } finally { g.release(); }
        });
    }

    @Test public void multiTouchDuringPressCancelsLongPressTimer() {
        Recorder rec = new Recorder();
        GestureController[] g = new GestureController[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            View v = new View(context());
            v.setOnLongClickListener(w -> { rec.onLongPress(); return true; });
            g[0] = new GestureController(context(), rec);
            long d = SystemClock.uptimeMillis();
            send(g[0],v,d,MotionEvent.ACTION_DOWN,new int[]{3},new float[]{20});
            send(g[0],v,d,pointerAction(MotionEvent.ACTION_POINTER_DOWN,1),
                    new int[]{3,7},new float[]{20,100});
            send(g[0],v,d,pointerAction(MotionEvent.ACTION_POINTER_UP,1),
                    new int[]{3,7},new float[]{20,100});
            send(g[0],v,d,MotionEvent.ACTION_UP,new int[]{3},new float[]{20});
            assertFalse(v.isPressed());
        });
        try {
            SystemClock.sleep(ViewConfiguration.getLongPressTimeout()
                    + ViewConfiguration.getDoubleTapTimeout() + 100L);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                assertEquals(1,rec.cancels);
                assertEquals(0,rec.longPress);
                assertEquals(0,rec.single);
                assertEquals(0,rec.doubleTap);
                assertEquals(0,rec.starts);
            });
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> g[0].release());
        }
    }

    @Test public void childButtonReceivesClickWithoutParentGesture() {
        Recorder rec = new Recorder();
        AtomicInteger childClicks = new AtomicInteger();
        FloatingOverlayView[] root = new FloatingOverlayView[1];
        GestureController[] g = new GestureController[1];
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                root[0] = new FloatingOverlayView(activity);
                g[0] = new GestureController(activity, rec);
                root[0].bindListeners(rec, g[0]);
                FrameLayout parent = root[0].findViewById(R.id.collapsed_overlay_content);
                Button child = new Button(activity);
                child.setText("Test child");
                parent.addView(child, new FrameLayout.LayoutParams(200, 120));
                root[0].bindChildButton(child, v -> childClicks.incrementAndGet());
                activity.setContentView(root[0]);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            try {
                scenario.onActivity(activity -> {
                    long d = SystemClock.uptimeMillis();
                    dispatch(root[0],d,MotionEvent.ACTION_DOWN,10);
                    dispatch(root[0],d,MotionEvent.ACTION_UP,10);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(ViewConfiguration.getDoubleTapTimeout()+100L);
                scenario.onActivity(activity -> {
                    assertEquals(1,childClicks.get());
                    assertEquals(0,rec.press);
                    assertEquals(0,rec.single);
                    assertEquals(0,rec.starts);
                });
                scenario.onActivity(activity -> {
                    assertTrue(root[0].getWidth() > 220);
                    long d = SystemClock.uptimeMillis();
                    dispatch(root[0],d,MotionEvent.ACTION_DOWN,220);
                    dispatch(root[0],d,MotionEvent.ACTION_UP,220);
                    long childDown = SystemClock.uptimeMillis();
                    dispatch(root[0],childDown,MotionEvent.ACTION_DOWN,10);
                    dispatch(root[0],childDown,MotionEvent.ACTION_UP,10);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(ViewConfiguration.getDoubleTapTimeout()+100L);
                scenario.onActivity(activity -> {
                    assertEquals(2,childClicks.get());
                    assertEquals(1,rec.press);
                    assertEquals(1,rec.cancels);
                    assertEquals(0,rec.single);
                    assertEquals(0,rec.starts);
                });
            } finally {
                scenario.onActivity(activity -> {
                    g[0].release();
                    root[0].clearListeners();
                });
            }
        }
    }
}
