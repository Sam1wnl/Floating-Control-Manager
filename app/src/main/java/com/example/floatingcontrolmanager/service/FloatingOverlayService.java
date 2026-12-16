package com.example.floatingcontrolmanager.service;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.example.floatingcontrolmanager.FloatingControlApplication;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;
import com.example.floatingcontrolmanager.model.StopReason;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;

public final class FloatingOverlayService extends Service {
    private static final String TAG = "FloatingOverlayService";
    public static final String ACTION_START = "com.example.floatingcontrolmanager.action.START";
    public static final String ACTION_STOP_MAIN = "com.example.floatingcontrolmanager.action.STOP_MAIN";
    public static final String ACTION_STOP_NOTIFICATION = "com.example.floatingcontrolmanager.action.STOP_NOTIFICATION";
    public static final String EXTRA_SESSION_ID = "session_id";

    private RuntimeStateStore store;
    private NotificationHelper notificationHelper;
    private OverlayPermissionManager permissionManager;
    private long sessionId;
    private boolean foregroundStarted;
    private boolean terminating;
    private StopReason stopReason = StopReason.SYSTEM_DESTROYED;

    @Override public void onCreate() {
        super.onCreate();
        store = ((FloatingControlApplication) getApplication()).getRuntimeStateStore();
        notificationHelper = new NotificationHelper(this);
        permissionManager = new OverlayPermissionManager(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        long id = intent == null ? 0 : intent.getLongExtra(EXTRA_SESSION_ID, 0);
        if (ACTION_START.equals(action)) {
            handleStart(id);
        } else if (ACTION_STOP_MAIN.equals(action) || ACTION_STOP_NOTIFICATION.equals(action)) {
            if (sessionId != 0 && id == sessionId) {
                requestStop(ACTION_STOP_MAIN.equals(action)
                        ? StopReason.USER_MAIN : StopReason.USER_NOTIFICATION);
            } else if (sessionId == 0 && store.current().status != ServiceStatus.STARTING) {
                // 古い通知から停止だけ届いた場合は表示を始めない。
                stopSelfResult(startId);
            }
        } else if (sessionId == 0 && store.current().status != ServiceStatus.STARTING) {
            stopSelfResult(startId);
        }
        // OSに自動再起動を要求しない。
        return START_NOT_STICKY;
    }

    private void handleStart(long id) {
        if (sessionId != 0) return; // 二重起動を抑止
        RuntimeSnapshot requested = store.current();
        boolean valid = id != 0 && requested.sessionId == id
                && requested.status == ServiceStatus.STARTING;
        sessionId = id;
        try {
            notificationHelper.ensureChannel();
            // startForegroundServiceの要求を受けたら、重い初期化より先にForeground化する。
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NotificationHelper.NOTIFICATION_ID,
                        notificationHelper.buildRunningNotification(id),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NotificationHelper.NOTIFICATION_ID,
                        notificationHelper.buildRunningNotification(id), 0);
            }
            foregroundStarted = true;

            if (!valid) {
                requestStop(StopReason.START_FAILED);
                return;
            }
            if (!permissionManager.isGranted()) {
                requestStop(StopReason.PERMISSION_REVOKED);
                return;
            }

            // Commit 05でOverlayController.show()を追加し、表示成功後にCOLLAPSEDを公開する。
            store.publishRunning(sessionId, OverlayState.HIDDEN, 0);
            Log.i(TAG, "Service running: " + sessionId);
        } catch (RuntimeException ex) {
            Log.e(TAG, "Foreground service start failed", ex);
            requestStop(StopReason.START_FAILED);
        }
    }

    public void requestStop(StopReason reason) {
        if (terminating) return;
        terminating = true;
        stopReason = reason;
        if (sessionId != 0) store.publishStopping(sessionId, reason);
        try {
            releaseForeground();
        } finally {
            stopSelf();
        }
    }

    private void releaseForeground() {
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregroundStarted = false;
        }
        if (notificationHelper != null && sessionId != 0) notificationHelper.cancel();
    }

    @Override public void onDestroy() {
        try {
            releaseForeground();
        } finally {
            if (sessionId != 0) {
                store.publishStopped(sessionId, stopReason);
                Log.i(TAG, "Service stopped: " + stopReason);
            }
            super.onDestroy();
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
