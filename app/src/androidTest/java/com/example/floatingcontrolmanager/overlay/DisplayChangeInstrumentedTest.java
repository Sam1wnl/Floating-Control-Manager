package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class DisplayChangeInstrumentedTest {
    @Test public void reloadKeepsRootAndRebuildsChildren() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            FloatingOverlayView root=new FloatingOverlayView(c);
            View previous=root.findViewById(R.id.overlay_panel_header);
            root.render(OverlayState.EDITING,3);
            root.reloadContent();
            root.render(OverlayState.EDITING,3);
            assertEquals(1,root.getChildCount());
            assertNotSame(previous,root.findViewById(R.id.overlay_panel_header));
            assertEquals(View.VISIBLE,root.findViewById(R.id.overlay_resize_handle).getVisibility());
            TextView count=root.findViewById(R.id.overlay_operation_count);
            assertEquals(c.getString(R.string.overlay_count_format,3),count.getText().toString());
            root.clearListeners();
        });
    }

    @Test public void watcherDeduplicatesAndStopCancelsQueuedRefresh() throws InterruptedException {
        AtomicReference<DisplayBoundsProvider> ref=new AtomicReference<>();
        AtomicReference<RuntimeException> error=new AtomicReference<>();
        AtomicInteger changes=new AtomicInteger();
        CountDownLatch first=new CountDownLatch(1);
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
                Display d=c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                Context wc=c.createDisplayContext(d)
                        .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
                DisplayBoundsProvider provider=new DisplayBoundsProvider(wc);
                ref.set(provider);
                DisplaySnapshot actual=provider.getSnapshot();
                // 意図的に異なる前回値を1つ与える。端末設定は変更しない。
                DisplaySnapshot previous=new DisplaySnapshot(actual.bounds,actual.density,
                        actual.fontScale,(actual.rotation+1)%4);
                provider.startWatching(new View(wc),previous,next->{
                    changes.incrementAndGet(); first.countDown();
                },()->{},ex->{error.set(ex); first.countDown();});
                provider.refresh(); provider.refresh();
            });
            assertTrue(first.await(5,TimeUnit.SECONDS));
            assertNull(error.get());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                ref.get().refresh(); ref.get().refresh();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                assertEquals(1,changes.get());
                ref.get().refresh();
                ref.get().stopWatching();
                ref.get().refresh();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(1,changes.get());
            assertNull(error.get());
        } finally {
            if (ref.get()!=null) InstrumentationRegistry.getInstrumentation().runOnMainSync(ref.get()::stopWatching);
        }
    }
}
