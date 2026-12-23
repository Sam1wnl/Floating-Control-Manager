package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.view.View;
import android.view.WindowManager;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import com.example.floatingcontrolmanager.permission.OverlayPermissionRevokedException;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class OverlayWindowFailureInstrumentedTest {
    private static final AvailableBounds BOUNDS = new AvailableBounds(0, 0, 600, 800);
    private static final OverlayGeometry FIRST = new OverlayGeometry(10, 10, 56, 56);
    private static final OverlayGeometry NEXT = new OverlayGeometry(20, 10, 56, 56);

    // 実Windowや実権限を変更せず、Android WindowManager呼出し境界で障害を注入。
    private static final class Fake {
        int adds, updates, removes;
        boolean failAdd, failUpdate, failRemove;
        WindowManager backend() {
            return (WindowManager) Proxy.newProxyInstance(WindowManager.class.getClassLoader(),
                    new Class<?>[]{WindowManager.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "addView":
                        adds++;
                        if (failAdd) throw new IllegalStateException("Injected add failure");
                        return null;
                    case "updateViewLayout":
                        updates++;
                        if (failUpdate) throw new IllegalStateException("Injected update failure");
                        return null;
                    case "removeViewImmediate":
                        removes++;
                        if (failRemove) throw new IllegalStateException("Injected remove failure");
                        return null;
                    default: throw new UnsupportedOperationException(method.getName());
                }
            });
        }
    }

    private static void expect(Class<? extends RuntimeException> type, Runnable action) {
        try {
            action.run();
            fail("Expected " + type.getSimpleName());
        } catch (RuntimeException ex) {
            assertTrue(ex.toString(), type.isInstance(ex));
        }
    }

    private interface Scenario { void run(Context context); }
    private void main(Scenario scenario) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                scenario.run(InstrumentationRegistry.getInstrumentation().getTargetContext()));
    }

    @Test public void deniedAttachDoesNotCallWindowManager() {
        main(c -> {
            Fake fake = new Fake();
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), () -> false);
            expect(OverlayPermissionRevokedException.class,
                    () -> window.attach(new View(c), FIRST, 100, BOUNDS));
            assertEquals(0, fake.adds);
            assertFalse(window.isAttached());
            window.detach();
            assertEquals(0, fake.removes);
        });
    }

    @Test public void revokedUpdateDoesNotCallBackendButDetachStillWorks() {
        main(c -> {
            Fake fake = new Fake();
            AtomicBoolean allowed = new AtomicBoolean(true);
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), allowed::get);
            window.attach(new View(c), FIRST, 100, BOUNDS);
            allowed.set(false);
            expect(OverlayPermissionRevokedException.class,
                    () -> window.update(NEXT, 100, BOUNDS));
            expect(OverlayPermissionRevokedException.class,
                    () -> window.update(FIRST, 100, BOUNDS));
            assertEquals(0, fake.updates);
            window.detach();
            window.detach();
            assertEquals(1, fake.removes);
            assertFalse(window.isAttached());
        });
    }

    @Test public void failedAddCleansUpAndAllowsNewAttach() {
        main(c -> {
            Fake fake = new Fake();
            fake.failAdd = true;
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), () -> true);
            expect(IllegalStateException.class, () -> window.attach(new View(c), FIRST, 100, BOUNDS));
            assertEquals(1, fake.removes);
            assertFalse(window.isAttached());
            fake.failAdd = false;
            window.attach(new View(c), FIRST, 100, BOUNDS);
            assertTrue(window.isAttached());
            window.detach();
            assertEquals(2, fake.adds);
        });
    }

    @Test public void failedUpdateDoesNotCommitLayoutParams() {
        main(c -> {
            Fake fake = new Fake();
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), () -> true);
            window.attach(new View(c), FIRST, 100, BOUNDS);
            fake.failUpdate = true;
            expect(IllegalStateException.class, () -> window.update(NEXT, 100, BOUNDS));
            fake.failUpdate = false;
            window.update(NEXT, 100, BOUNDS);
            window.update(NEXT, 100, BOUNDS);
            assertEquals(2, fake.updates); // 再試行は必要、成功後の同値更新は不要
            window.detach();
        });
    }

    @Test public void failedRemoveRetainsReferenceForRetry() {
        main(c -> {
            Fake fake = new Fake();
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), () -> true);
            window.attach(new View(c), FIRST, 100, BOUNDS);
            fake.failRemove = true;
            expect(IllegalStateException.class, window::detach);
            assertTrue(window.isAttached());
            fake.failRemove = false;
            window.detach();
            assertFalse(window.isAttached());
            assertEquals(2, fake.removes);
        });
    }

    @Test public void partialAddCleanupFailureBlocksDuplicateWindowUntilRetry() {
        main(c -> {
            Fake fake = new Fake();
            fake.failAdd = true;
            fake.failRemove = true;
            OverlayWindowManager window = new OverlayWindowManager(c, fake.backend(), () -> true);
            expect(IllegalStateException.class, () -> window.attach(new View(c), FIRST, 100, BOUNDS));
            assertFalse(window.isAttached());
            expect(IllegalStateException.class, () -> window.attach(new View(c), FIRST, 100, BOUNDS));
            assertEquals(1, fake.adds);
            fake.failRemove = false;
            window.detach();
            fake.failAdd = false;
            window.attach(new View(c), FIRST, 100, BOUNDS);
            assertEquals(2, fake.adds);
            window.detach();
        });
    }
}
