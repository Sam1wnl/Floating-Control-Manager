package com.example.floatingcontrolmanager.model;

/** 現在の状態を表す不変オブジェクト。ディスクに保存しない。 */
public final class RuntimeSnapshot {
    public final ServiceStatus status;
    public final OverlayState overlayState;
    public final int operationCount;
    public final long sessionId;
    public final StopReason lastStopReason;

    public RuntimeSnapshot(ServiceStatus status, OverlayState overlayState,
                           int operationCount, long sessionId, StopReason lastStopReason) {
        this.status = status;
        this.overlayState = overlayState;
        this.operationCount = operationCount;
        this.sessionId = sessionId;
        this.lastStopReason = lastStopReason;
    }
}
