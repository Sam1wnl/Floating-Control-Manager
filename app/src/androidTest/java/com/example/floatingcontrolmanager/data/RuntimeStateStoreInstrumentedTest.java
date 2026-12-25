package com.example.floatingcontrolmanager.data;

import androidx.lifecycle.Observer;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class RuntimeStateStoreInstrumentedTest {
    @Test public void liveDataReplaysLatestStateAndIgnoresOldSession() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            RuntimeStateStore store = new RuntimeStateStore();
            List<RuntimeSnapshot> first = new ArrayList<>();
            List<RuntimeSnapshot> second = new ArrayList<>();
            Observer<RuntimeSnapshot> a = first::add, b = second::add;
            try {
                store.observeState().observeForever(a);
                long id = store.reserveStart();
                store.publishRunning(id, OverlayState.COLLAPSED, 0);
                store.publishOverlay(id, OverlayState.EXPANDED, 2);
                assertEquals(4, first.size());
                store.observeState().removeObserver(a);
                store.publishOverlay(id, OverlayState.EDITING, 2);
                store.observeState().observeForever(b);
                assertEquals(1, second.size());
                assertEquals(OverlayState.EDITING, second.get(0).overlayState);
                store.publishStopping(id, StopReason.USER_MAIN);
                store.publishStopped(id, StopReason.USER_MAIN);
                long next = store.reserveStart();
                store.publishRunning(next, OverlayState.COLLAPSED, 0);
                int before = second.size();
                store.publishStopped(id, StopReason.WINDOW_FAILED);
                store.publishOverlay(next, OverlayState.COLLAPSED, 0);
                assertEquals(before, second.size());
                assertEquals(next, store.current().sessionId);
                assertEquals(4, first.size());
            } finally {
                store.observeState().removeObserver(a);
                store.observeState().removeObserver(b);
            }
        });
    }

    @Test public void stopRollbackDeliversLatestOverlayWithoutOldStatus() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            RuntimeStateStore store = new RuntimeStateStore();
            List<RuntimeSnapshot> values = new ArrayList<>();
            Observer<RuntimeSnapshot> observer = values::add;
            try {
                store.observeState().observeForever(observer);
                long id = store.reserveStart();
                store.publishRunning(id, OverlayState.COLLAPSED, 0);
                assertTrue(store.reserveStop(id));
                store.publishOverlay(id, OverlayState.EXPANDED, 1);
                store.rollbackStop(id);
                RuntimeSnapshot latest = values.get(values.size()-1);
                assertEquals(ServiceStatus.RUNNING, latest.status);
                assertEquals(OverlayState.EXPANDED, latest.overlayState);
                assertEquals(1, latest.operationCount);
            } finally { store.observeState().removeObserver(observer); }
        });
    }
}
