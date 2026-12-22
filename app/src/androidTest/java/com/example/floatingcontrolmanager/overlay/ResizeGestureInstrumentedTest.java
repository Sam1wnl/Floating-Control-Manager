package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ResizeGestureInstrumentedTest {
    private void main(Runnable r) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(r);
    }
    private static Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private static final class Recorder implements OverlayCallbacks.GestureListener {
        int resizeStarts, resizeMoves, resizeEnds, resizeCancels, dragStarts, dragMoves,
                dragEnds, single, doubles, longs, finished, cancel;
        float lastX;
        public void onPress(float x,float y) {}
        public void onSingleTap() { single++; }
        public void onDoubleTap() { doubles++; }
        public void onLongPress() { longs++; }
        public void onDragStart(float x,float y) { dragStarts++; }
        public void onDragMove(float x,float y) { dragMoves++; }
        public void onDragEnd(boolean cancelled) { dragEnds++; }
        public void onResizeStart(float x,float y) { resizeStarts++; }
        public void onResizeMove(float x,float y) { resizeMoves++; lastX=x; }
        public void onResizeEnd(boolean cancelled) { if(cancelled) resizeCancels++; else resizeEnds++; }
        public void onInteractionFinished() { finished++; }
        public void onCancel() { cancel++; }
    }

    private static void send(GestureController g,View view,long down,long time,int action,
                             int[] ids,float[] xs) {
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for(int i=0;i<ids.length;i++) {
            properties[i]=new MotionEvent.PointerProperties();
            properties[i].id=ids[i]; properties[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].x=xs[i]; coords[i].y=20; coords[i].pressure=1; coords[i].size=1;
        }
        MotionEvent event=MotionEvent.obtain(down,time,action,ids.length,properties,coords,
                0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try { assertTrue(g.onTouch(view,event)); } finally { event.recycle(); }
    }

    private static void one(GestureController g,View v,long down,int action,float x) {
        send(g,v,down,SystemClock.uptimeMillis(),action,new int[]{3},new float[]{x});
    }
    private static float moved() { return 20+ViewConfiguration.get(context()).getScaledTouchSlop()+50; }

    @Test public void resizeUsesDedicatedCallbacksAndFinalUp() {
        main(() -> {
            Recorder r=new Recorder(); View h=new View(context());
            GestureController g=new GestureController(context(),r);
            g.setResizeTarget(h);
            try {
                long d=SystemClock.uptimeMillis();
                one(g,h,d,MotionEvent.ACTION_DOWN,20);
                one(g,h,d,MotionEvent.ACTION_UP,moved());
                assertEquals(1,r.resizeStarts); assertEquals(1,r.resizeMoves);
                assertEquals(1,r.resizeEnds); assertEquals(1,r.finished);
                assertEquals(0,r.dragStarts); assertEquals(0,r.dragEnds);
                assertEquals(0,r.single); assertEquals(0,r.longs);
            } finally { g.release(); }
        });
    }

    @Test public void handleTapAndHoldDoNotTriggerNormalGestures() {
        main(() -> {
            Recorder r=new Recorder(); View h=new View(context());
            h.setOnClickListener(v -> r.onSingleTap());
            h.setOnLongClickListener(v -> { r.onLongPress(); return true; });
            GestureController g=new GestureController(context(),r); g.setResizeTarget(h);
            try {
                long now=SystemClock.uptimeMillis();
                long d=Math.max(0,now-ViewConfiguration.getLongPressTimeout()-10L);
                send(g,h,d,d,MotionEvent.ACTION_DOWN,new int[]{3},new float[]{20});
                send(g,h,d,now,MotionEvent.ACTION_UP,new int[]{3},new float[]{20});
                one(g,h,now,MotionEvent.ACTION_DOWN,20);
                one(g,h,now,MotionEvent.ACTION_UP,20);
                assertEquals(0,r.resizeStarts); assertEquals(0,r.single);
                assertEquals(0,r.doubles); assertEquals(0,r.longs);
                assertEquals(2,r.finished);
            } finally { g.release(); }
        });
    }

    @Test public void additionalFingerIsIgnoredAndTrackedFingerUpCancels() {
        main(() -> {
            Recorder r=new Recorder(); View h=new View(context());
            GestureController g=new GestureController(context(),r); g.setResizeTarget(h);
            try {
                long d=SystemClock.uptimeMillis(); float x=moved();
                one(g,h,d,MotionEvent.ACTION_DOWN,20);
                one(g,h,d,MotionEvent.ACTION_MOVE,x);
                send(g,h,d,d,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[]{3,7},new float[]{x,900});
                send(g,h,d,d,MotionEvent.ACTION_MOVE,new int[]{7,3},new float[]{900,x+20});
                assertEquals(x+20,r.lastX,0.01f);
                send(g,h,d,d,MotionEvent.ACTION_POINTER_UP,new int[]{3,7},new float[]{x+20,900});
                send(g,h,d,d,MotionEvent.ACTION_MOVE,new int[]{7},new float[]{990});
                assertEquals(x+20,r.lastX,0.01f);
                assertEquals(1,r.resizeCancels); assertEquals(0,r.resizeEnds);
                assertEquals(0,r.dragEnds); assertEquals(1,r.cancel);
            } finally { g.release(); }
        });
    }

    @Test public void cancelThenNormalDragUsesCorrectRoute() {
        main(() -> {
            Recorder r=new Recorder(); View h=new View(context()), header=new View(context());
            GestureController g=new GestureController(context(),r); g.setResizeTarget(h);
            try {
                long d=SystemClock.uptimeMillis();
                one(g,h,d,MotionEvent.ACTION_DOWN,20);
                one(g,h,d,MotionEvent.ACTION_MOVE,moved());
                one(g,h,d,MotionEvent.ACTION_CANCEL,moved());
                long next=SystemClock.uptimeMillis();
                one(g,header,next,MotionEvent.ACTION_DOWN,20);
                one(g,header,next,MotionEvent.ACTION_MOVE,moved());
                one(g,header,next,MotionEvent.ACTION_UP,moved());
                assertEquals(1,r.resizeCancels); assertEquals(1,r.resizeStarts);
                assertEquals(1,r.dragStarts); assertEquals(1,r.dragEnds);
                assertEquals(2,r.finished);
            } finally { g.release(); }
        });
    }

    @Test public void multiTouchBeforeSlopDoesNotResize() {
        main(() -> {
            Recorder r=new Recorder(); View h=new View(context());
            GestureController g=new GestureController(context(),r); g.setResizeTarget(h);
            try {
                long d=SystemClock.uptimeMillis();
                one(g,h,d,MotionEvent.ACTION_DOWN,20);
                send(g,h,d,d,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[]{3,7},new float[]{20,700});
                one(g,h,d,MotionEvent.ACTION_MOVE,moved());
                assertEquals(0,r.resizeStarts); assertEquals(0,r.resizeMoves);
                assertEquals(1,r.cancel);
            } finally { g.release(); }
        });
    }
}
