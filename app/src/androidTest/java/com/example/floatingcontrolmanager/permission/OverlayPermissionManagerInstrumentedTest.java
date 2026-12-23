package com.example.floatingcontrolmanager.permission;

import android.content.Context;
import android.os.Looper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class OverlayPermissionManagerInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    private void main(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }

    @Test public void initialDenialNotifiesImmediately() {
        AtomicInteger calls = new AtomicInteger();
        OverlayPermissionManager manager = new OverlayPermissionManager(context(), () -> false);
        main(() -> {
            try {
                manager.startWatching(calls::incrementAndGet);
                assertEquals(1, calls.get());
            } finally { manager.stopWatching(); }
        });
    }

    @Test public void pollingDetectsRevocationOnceOnMainThread() throws Exception {
        AtomicBoolean granted = new AtomicBoolean(true);
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean mainThread = new AtomicBoolean();
        CountDownLatch revoked = new CountDownLatch(1);
        OverlayPermissionManager manager = new OverlayPermissionManager(context(), granted::get);
        try {
            main(() -> {
                manager.startWatching(() -> {
                    mainThread.set(Looper.myLooper() == Looper.getMainLooper());
                    calls.incrementAndGet();
                    revoked.countDown();
                });
                manager.startWatching(() -> calls.addAndGet(100)); // 二重監視は無効
            });
            granted.set(false);
            assertTrue(revoked.await(5, TimeUnit.SECONDS));
            Thread.sleep(1300);
            assertEquals(1, calls.get());
            assertTrue(mainThread.get());
        } finally { main(manager::stopWatching); }
    }

    @Test public void stopCancelsPollingAndAllowsNewSession() throws Exception {
        AtomicBoolean granted = new AtomicBoolean(true);
        AtomicInteger oldCalls = new AtomicInteger();
        AtomicInteger newCalls = new AtomicInteger();
        OverlayPermissionManager manager = new OverlayPermissionManager(context(), granted::get);
        try {
            main(() -> {
                manager.startWatching(oldCalls::incrementAndGet);
                manager.stopWatching();
                manager.stopWatching();
                granted.set(false);
            });
            Thread.sleep(1300);
            assertEquals(0, oldCalls.get());
            main(() -> manager.startWatching(newCalls::incrementAndGet));
            assertEquals(1, newCalls.get());
            assertEquals(0, oldCalls.get());
        } finally { main(manager::stopWatching); }
    }

    @Test public void permissionQueryExceptionFailsClosed() {
        OverlayPermissionManager manager = new OverlayPermissionManager(context(),
                () -> { throw new IllegalStateException("Injected query failure"); });
        assertFalse(manager.isGranted());
    }
}
