package com.example.floatingcontrolmanager.data;

import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;
import com.example.floatingcontrolmanager.model.StopReason;
import java.util.Objects;

/** Android非依存の状態遷移。変更なしの場合は同一snapshotを返す。 */
final class RuntimeStateMachine {
    private long nextId;
    private RuntimeSnapshot state = new RuntimeSnapshot(ServiceStatus.STOPPED,
            OverlayState.HIDDEN, 0, 0, null);

    RuntimeStateMachine(long initialId) { nextId = initialId; }
    RuntimeSnapshot current() { return state; }

    long reserveStart() {
        if (state.status != ServiceStatus.STOPPED) return 0;
        long id = ++nextId;
        if (id == 0) id = ++nextId;
        state = new RuntimeSnapshot(ServiceStatus.STARTING, OverlayState.HIDDEN, 0, id, null);
        return id;
    }

    boolean reserveStop(long id) {
        if (!matches(id) || state.status != ServiceStatus.RUNNING) return false;
        state = new RuntimeSnapshot(ServiceStatus.STOPPING, state.overlayState,
                state.operationCount, id, null);
        return true;
    }

    void publishRunning(long id, OverlayState overlay, int count) {
        if (!matches(id) || state.status != ServiceStatus.STARTING
                || !validOverlay(overlay, count)) return;
        state = new RuntimeSnapshot(ServiceStatus.RUNNING, overlay, count, id, null);
    }

    void publishOverlay(long id, OverlayState overlay, int count) {
        // STOPPING予約中もServiceが停止を受理する前の最後の実状態を保持する。
        boolean pendingStop = state.status == ServiceStatus.STOPPING && state.lastStopReason == null;
        if (!matches(id) || (state.status != ServiceStatus.RUNNING && !pendingStop)
                || !validOverlay(overlay, count) || count < state.operationCount
                || (state.overlayState == overlay && state.operationCount == count)) return;
        state = new RuntimeSnapshot(state.status, overlay, count, id, null);
    }

    void publishStopping(long id, StopReason reason) {
        Objects.requireNonNull(reason);
        if (!matches(id) || state.status == ServiceStatus.STOPPED) return;
        if (state.status == ServiceStatus.STOPPING && state.lastStopReason == reason) return;
        // 最初の停止理由を保持。後から解放失敗が判明した場合のみ更新可能。
        if (state.status == ServiceStatus.STOPPING && state.lastStopReason != null
                && (reason != StopReason.WINDOW_FAILED
                    || state.lastStopReason == StopReason.PERMISSION_REVOKED)) return;
        state = new RuntimeSnapshot(ServiceStatus.STOPPING, state.overlayState,
                state.operationCount, id, reason);
    }

    void publishStopped(long id, StopReason reason) {
        Objects.requireNonNull(reason);
        if (!matches(id) || state.status == ServiceStatus.STOPPED) return;
        state = new RuntimeSnapshot(ServiceStatus.STOPPED, OverlayState.HIDDEN, 0, id, reason);
    }

    void rollbackStart(long id) {
        if (matches(id) && state.status == ServiceStatus.STARTING)
            publishStopped(id, StopReason.START_FAILED);
    }

    void rollbackStop(long id) {
        if (!matches(id) || state.status != ServiceStatus.STOPPING
                || state.lastStopReason != null) return;
        state = new RuntimeSnapshot(ServiceStatus.RUNNING, state.overlayState,
                state.operationCount, id, null);
    }

    private boolean matches(long id) { return id != 0 && state.sessionId == id; }
    private static boolean validOverlay(OverlayState overlay, int count) {
        return overlay != null && overlay != OverlayState.HIDDEN && count >= 0;
    }
}
