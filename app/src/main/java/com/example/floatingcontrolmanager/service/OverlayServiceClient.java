package com.example.floatingcontrolmanager.service;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;

import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.StopReason;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;

/** Activityからの明示的な開始・停止要求を送る。 */
public final class OverlayServiceClient {
    private final Context appContext;
    private final RuntimeStateStore store;
    private final OverlayPermissionManager permissionManager;

    public OverlayServiceClient(Context context, RuntimeStateStore store) {
        this.appContext = context.getApplicationContext();
        this.store = store;
        permissionManager = new OverlayPermissionManager(appContext);
    }

    public boolean startFromForeground(AppCompatActivity activity) {
        if (!activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                || !permissionManager.isGranted()) return false;
        long id = store.reserveStart();
        if (id == 0) return false;
        Intent intent = new Intent(appContext, FloatingOverlayService.class)
                .setAction(FloatingOverlayService.ACTION_START)
                .putExtra(FloatingOverlayService.EXTRA_SESSION_ID, id);
        try {
            if (activity.startForegroundService(intent) == null) {
                store.publishStopped(id, StopReason.START_FAILED);
                return false;
            }
            return true;
        } catch (IllegalStateException | SecurityException ex) {
            Log.e("OverlayServiceClient", "start rejected", ex);
            store.publishStopped(id, StopReason.START_FAILED);
            return false;
        }
    }

    public boolean requestStop(AppCompatActivity activity) {
        if (!activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return false;
        RuntimeSnapshot current = store.current();
        if (!store.reserveStop(current.sessionId)) return false;
        Intent intent = new Intent(appContext, FloatingOverlayService.class)
                .setAction(FloatingOverlayService.ACTION_STOP_MAIN)
                .putExtra(FloatingOverlayService.EXTRA_SESSION_ID, current.sessionId);
        try {
            if (activity.startService(intent) == null) {
                store.rollbackStop(current.sessionId);
                return false;
            }
            return true;
        } catch (IllegalStateException | SecurityException ex) {
            Log.e("OverlayServiceClient", "stop rejected", ex);
            store.rollbackStop(current.sessionId);
            return false;
        }
    }
}
