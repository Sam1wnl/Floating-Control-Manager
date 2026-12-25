package com.example.floatingcontrolmanager.data;

import android.os.Looper;
import android.os.SystemClock;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.StopReason;

/** Applicationで共有。状態遷移は純Javaのクラスに委譲し、変更だけをLiveDataで配送する。 */
public final class RuntimeStateStore {
    private final RuntimeStateMachine machine = new RuntimeStateMachine(SystemClock.elapsedRealtimeNanos());
    private final MutableLiveData<RuntimeSnapshot> liveData = new MutableLiveData<>(machine.current());

    public LiveData<RuntimeSnapshot> observeState() { return liveData; }
    public RuntimeSnapshot current() { checkMainThread(); return machine.current(); }

    public long reserveStart() {
        checkMainThread();
        long id = machine.reserveStart();
        dispatch();
        return id;
    }
    public boolean reserveStop(long id) {
        checkMainThread();
        boolean result = machine.reserveStop(id);
        dispatch();
        return result;
    }
    public void publishRunning(long id, OverlayState state, int count) {
        change(() -> machine.publishRunning(id, state, count));
    }
    public void publishOverlay(long id, OverlayState state, int count) {
        change(() -> machine.publishOverlay(id, state, count));
    }
    public void publishStopping(long id, StopReason reason) { change(() -> machine.publishStopping(id, reason)); }
    public void publishStopped(long id, StopReason reason) { change(() -> machine.publishStopped(id, reason)); }
    public void rollbackStart(long id) { change(() -> machine.rollbackStart(id)); }
    public void rollbackStop(long id) { change(() -> machine.rollbackStop(id)); }

    private void change(Runnable operation) {
        checkMainThread();
        operation.run();
        dispatch();
    }
    private void dispatch() {
        if (liveData.getValue() != machine.current()) liveData.setValue(machine.current());
    }
    private static void checkMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper())
            throw new IllegalStateException("RuntimeStateStore must run on main thread");
    }
}
