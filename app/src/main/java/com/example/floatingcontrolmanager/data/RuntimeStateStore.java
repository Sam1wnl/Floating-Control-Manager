package com.example.floatingcontrolmanager.data;

import android.os.Looper;
import android.os.SystemClock;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;
import com.example.floatingcontrolmanager.model.StopReason;

/**
 * 同一プロセスのメインスレッドからのみ変更する。
 * 予約状態とServiceの実際の状態を区別する。
 */
public final class RuntimeStateStore {
    private long nextId = SystemClock.elapsedRealtimeNanos();
    private RuntimeSnapshot snapshot = new RuntimeSnapshot(
            ServiceStatus.STOPPED, OverlayState.HIDDEN, 0, 0, null);
    private final MutableLiveData<RuntimeSnapshot> liveData = new MutableLiveData<>(snapshot);

    public LiveData<RuntimeSnapshot> observeState() { return liveData; }

    public RuntimeSnapshot current() {
        checkMainThread();
        return snapshot;
    }

    public long reserveStart() {
        checkMainThread();
        if (snapshot.status != ServiceStatus.STOPPED) return 0;
        long id = ++nextId;
        set(new RuntimeSnapshot(ServiceStatus.STARTING, OverlayState.HIDDEN, 0, id, null));
        return id;
    }

    public boolean reserveStop(long id) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status != ServiceStatus.RUNNING) return false;
        set(new RuntimeSnapshot(ServiceStatus.STOPPING, snapshot.overlayState,
                snapshot.operationCount, id, null));
        return true;
    }

    public void publishRunning(long id, OverlayState state, int count) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status != ServiceStatus.STARTING) return;
        set(new RuntimeSnapshot(ServiceStatus.RUNNING, state, count, id, null));
    }

    public void publishOverlay(long id, OverlayState state, int count) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status != ServiceStatus.RUNNING
                || state == OverlayState.HIDDEN || count < 0) return;
        if (snapshot.overlayState == state && snapshot.operationCount == count) return;
        set(new RuntimeSnapshot(ServiceStatus.RUNNING, state, count, id, null));
    }

    public void publishStopping(long id, StopReason reason) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status == ServiceStatus.STOPPED) return;
        set(new RuntimeSnapshot(ServiceStatus.STOPPING, snapshot.overlayState,
                snapshot.operationCount, id, reason));
    }

    public void publishStopped(long id, StopReason reason) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status == ServiceStatus.STOPPED) return;
        set(new RuntimeSnapshot(ServiceStatus.STOPPED, OverlayState.HIDDEN, 0, id, reason));
    }

    public void rollbackStop(long id) {
        checkMainThread();
        if (snapshot.sessionId != id || snapshot.status != ServiceStatus.STOPPING
                || snapshot.lastStopReason != null) return;
        set(new RuntimeSnapshot(ServiceStatus.RUNNING, snapshot.overlayState,
                snapshot.operationCount, id, null));
    }

    private void set(RuntimeSnapshot value) {
        snapshot = value;
        liveData.setValue(value);
    }

    private void checkMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("RuntimeStateStore must run on main thread");
        }
    }
}
