package com.example.floatingcontrolmanager.service;

import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.example.floatingcontrolmanager.service.ServiceCommandPolicy.Decision.*;

public final class ServiceCommandPolicyTest {
    private RuntimeSnapshot snapshot(ServiceStatus s, long id) {
        return new RuntimeSnapshot(s, OverlayState.HIDDEN, 0, id, null);
    }
    private ServiceCommandPolicy.Decision decide(boolean start, boolean stop, long id, long owned,
                                                  boolean terminating, ServiceStatus s, long current) {
        return ServiceCommandPolicy.decide(start, stop, id, owned, terminating, snapshot(s, current));
    }

    @Test public void onlyMatchingReservationStarts() {
        assertEquals(START, decide(true,false,2,0,false,ServiceStatus.STARTING,2));
        assertEquals(IGNORE, decide(true,false,1,0,false,ServiceStatus.STARTING,2));
        assertEquals(IGNORE, decide(false,true,1,0,false,ServiceStatus.STARTING,2));
        assertEquals(IGNORE, decide(false,false,0,0,false,ServiceStatus.STARTING,2));
    }
    @Test public void activeSessionIgnoresDuplicateAndStaleCommands() {
        assertEquals(IGNORE, decide(true,false,2,2,false,ServiceStatus.RUNNING,2));
        assertEquals(IGNORE, decide(true,false,1,2,false,ServiceStatus.RUNNING,2));
        assertEquals(IGNORE, decide(false,true,1,2,false,ServiceStatus.RUNNING,2));
        assertEquals(IGNORE, decide(false,false,0,2,false,ServiceStatus.RUNNING,2));
    }
    @Test public void matchingStopAllowedBeforeAndAfterReservation() {
        assertEquals(STOP, decide(false,true,2,2,false,ServiceStatus.RUNNING,2));
        assertEquals(STOP, decide(false,true,2,2,false,ServiceStatus.STOPPING,2));
        assertEquals(IGNORE, decide(false,true,2,2,false,ServiceStatus.RUNNING,3));
    }
    @Test public void noOwnedSessionCannotBeStartedByOldStopOrUnknownIntent() {
        assertEquals(STOP_IDLE, decide(false,true,2,0,false,ServiceStatus.STOPPED,2));
        assertEquals(STOP_IDLE, decide(false,false,0,0,false,ServiceStatus.STOPPED,0));
        assertEquals(REJECT_START, decide(true,false,2,0,false,ServiceStatus.STOPPED,2));
        assertEquals(REJECT_START, decide(true,false,0,0,false,ServiceStatus.STOPPED,0));
    }
    @Test public void terminatingInstanceNeverClaimsAnotherSession() {
        assertEquals(FINISH_TERMINATING, decide(true,false,3,2,true,ServiceStatus.STARTING,3));
        assertEquals(FINISH_TERMINATING, decide(false,true,2,2,true,ServiceStatus.STOPPING,2));
    }
}
