package com.example.floatingcontrolmanager.data;

import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RuntimeStateMachineTest {
    private final RuntimeStateMachine machine = new RuntimeStateMachine(100);
    private long run() {
        long id = machine.reserveStart();
        machine.publishRunning(id, OverlayState.COLLAPSED, 0);
        return id;
    }

    @Test public void initialState() {
        RuntimeSnapshot s = machine.current();
        assertEquals(ServiceStatus.STOPPED, s.status);
        assertEquals(OverlayState.HIDDEN, s.overlayState);
        assertEquals(0, s.sessionId);
        assertEquals(0, s.operationCount);
    }

    @Test public void duplicateStartAndStopReservationsRejected() {
        long id = machine.reserveStart();
        assertTrue(id != 0);
        assertEquals(0, machine.reserveStart());
        assertFalse(machine.reserveStop(id));
        machine.publishRunning(id, OverlayState.COLLAPSED, 0);
        assertTrue(machine.reserveStop(id));
        assertFalse(machine.reserveStop(id));
        assertEquals(0, machine.reserveStart());
        machine.publishStopping(id, StopReason.USER_MAIN);
        machine.publishStopped(id, StopReason.USER_MAIN);
        assertTrue(machine.reserveStart() != id);
    }

    @Test public void oldCallbacksAreIgnoredAcrossSessions() {
        long old = run();
        machine.publishStopping(old, StopReason.USER_OVERLAY);
        machine.publishStopped(old, StopReason.USER_OVERLAY);
        long id = run();
        RuntimeSnapshot actual = machine.current();
        machine.publishRunning(old, OverlayState.EXPANDED, 99);
        machine.publishOverlay(old, OverlayState.EDITING, 100);
        machine.publishStopping(old, StopReason.USER_NOTIFICATION);
        machine.publishStopped(old, StopReason.WINDOW_FAILED);
        machine.rollbackStart(old);
        machine.rollbackStop(old);
        assertFalse(machine.reserveStop(old));
        assertTrue(actual == machine.current());
        assertEquals(id, actual.sessionId);
    }

    @Test public void rejectedStartOnlyRollsBackStarting() {
        long id = machine.reserveStart();
        machine.rollbackStart(id);
        assertEquals(ServiceStatus.STOPPED, machine.current().status);
        assertEquals(StopReason.START_FAILED, machine.current().lastStopReason);
        long current = run();
        machine.rollbackStart(current);
        assertEquals(ServiceStatus.RUNNING, machine.current().status);
    }

    @Test public void rejectedStopRestoresLatestRealOverlay() {
        long id = run();
        assertTrue(machine.reserveStop(id));
        machine.publishOverlay(id, OverlayState.EXPANDED, 3);
        assertEquals(ServiceStatus.STOPPING, machine.current().status);
        machine.rollbackStop(id);
        assertEquals(ServiceStatus.RUNNING, machine.current().status);
        assertEquals(OverlayState.EXPANDED, machine.current().overlayState);
        assertEquals(3, machine.current().operationCount);
    }

    @Test public void acceptedStopCannotBeRolledBackOrUpdated() {
        long id = run();
        machine.reserveStop(id);
        machine.publishStopping(id, StopReason.USER_MAIN);
        RuntimeSnapshot s = machine.current();
        machine.rollbackStop(id);
        machine.publishOverlay(id, OverlayState.EXPANDED, 10);
        machine.publishRunning(id, OverlayState.EXPANDED, 4);
        machine.publishStopping(id, StopReason.USER_OVERLAY);
        assertTrue(s == machine.current());
    }

    @Test public void teardownFailureUpdatesReasonButPermissionLossWins() {
        long id = run();
        machine.publishStopping(id, StopReason.USER_MAIN);
        machine.publishStopping(id, StopReason.WINDOW_FAILED);
        assertEquals(StopReason.WINDOW_FAILED, machine.current().lastStopReason);
        machine.publishStopped(id, StopReason.WINDOW_FAILED);
        long next = run();
        machine.publishStopping(next, StopReason.PERMISSION_REVOKED);
        machine.publishStopping(next, StopReason.WINDOW_FAILED);
        assertEquals(StopReason.PERMISSION_REVOKED, machine.current().lastStopReason);
    }

    @Test public void invalidOverlayAndRepeatedStateDoNotPublish() {
        long id = machine.reserveStart();
        machine.publishRunning(id, OverlayState.HIDDEN, 0);
        machine.publishRunning(id, OverlayState.COLLAPSED, -1);
        assertEquals(ServiceStatus.STARTING, machine.current().status);
        machine.publishRunning(id, OverlayState.EXPANDED, 2);
        RuntimeSnapshot s = machine.current();
        machine.publishOverlay(id, OverlayState.HIDDEN, 3);
        machine.publishOverlay(id, OverlayState.EXPANDED, 1);
        machine.publishOverlay(id, OverlayState.EXPANDED, 2);
        assertTrue(s == machine.current());
    }

    @Test public void oneHundredStartStopCyclesResetRuntimeState() {
        long previous = 0;
        for (int n=0; n<100; n++) {
            long id = run();
            assertTrue(id > previous);
            machine.publishOverlay(id, OverlayState.EXPANDED, 4);
            assertTrue(machine.reserveStop(id));
            machine.publishStopping(id, StopReason.USER_MAIN);
            machine.publishStopped(id, StopReason.USER_MAIN);
            RuntimeSnapshot s = machine.current();
            assertEquals(ServiceStatus.STOPPED, s.status);
            assertEquals(OverlayState.HIDDEN, s.overlayState);
            assertEquals(0, s.operationCount);
            previous = id;
        }
    }
}
