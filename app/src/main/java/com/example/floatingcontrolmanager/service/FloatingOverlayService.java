package com.example.floatingcontrolmanager.service;

import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.example.floatingcontrolmanager.FloatingControlApplication;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.data.SettingsRepository;
import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;
import com.example.floatingcontrolmanager.model.StopReason;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;
import com.example.floatingcontrolmanager.permission.OverlayPermissionRevokedException;
import com.example.floatingcontrolmanager.overlay.OverlayController;

public final class FloatingOverlayService extends Service {
    private static final String TAG = "FloatingOverlayService";
    public static final String ACTION_START = "com.example.floatingcontrolmanager.action.START";
    public static final String ACTION_STOP_MAIN = "com.example.floatingcontrolmanager.action.STOP_MAIN";
    public static final String ACTION_STOP_NOTIFICATION = "com.example.floatingcontrolmanager.action.STOP_NOTIFICATION";
    public static final String EXTRA_SESSION_ID = "session_id";

    private RuntimeStateStore store;
    private SettingsRepository repository;
    private NotificationHelper notificationHelper;
    private OverlayPermissionManager permissionManager;
    private OverlayController overlayController;
    private long sessionId;
    private boolean foregroundStarted;
    private boolean terminating;
    private StopReason stopReason = StopReason.SYSTEM_DESTROYED;

    @Override public void onCreate() {
        super.onCreate();
        store = ((FloatingControlApplication) getApplication()).getRuntimeStateStore();
        repository = ((FloatingControlApplication) getApplication()).getSettingsRepository();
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

            try {
                overlayController = new OverlayController(this, repository, this::handleOverlayFailure,
                        () -> requestStop(StopReason.USER_OVERLAY),
                        (state, count) -> store.publishOverlay(sessionId, state, count));
                if (!overlayController.show()) {
                    requestStop(permissionManager.isGranted()
                            ? StopReason.WINDOW_FAILED : StopReason.PERMISSION_REVOKED);
                    return;
                }
            } catch (RuntimeException ex) {
                handleOverlayFailure(ex);
                return;
            }
            // show()と監視開始の間の取消も再確認する。
            permissionManager.startWatching(() -> requestStop(StopReason.PERMISSION_REVOKED));
            if (terminating) return;
            store.publishRunning(sessionId, OverlayState.COLLAPSED, 0);
            Log.i(TAG, "Service running: " + sessionId);
        } catch (RuntimeException ex) {
            Log.e(TAG, "Foreground service start failed", ex);
            requestStop(StopReason.START_FAILED);
        }
    }

    public void requestStop(StopReason reason) {
        if (terminating) return;
        terminating = true;
        // 取消とユーザー停止が同時に届いた場合も、許可を失った状態を優先。
        stopReason = (reason == StopReason.USER_MAIN || reason == StopReason.USER_NOTIFICATION
                || reason == StopReason.USER_OVERLAY) && !permissionManager.isGranted()
                ? StopReason.PERMISSION_REVOKED : reason;
        if (sessionId != 0) store.publishStopping(sessionId, stopReason);
        try {
            stopPermissionWatch();
            try {
                releaseOverlay();
            } finally {
                releaseForeground();
            }
        } finally {
            stopSelf();
        }
    }

    private void handleOverlayFailure(RuntimeException ex) {
        Log.e(TAG, "Overlay operation failed", ex);
        requestStop(ex instanceof OverlayPermissionRevokedException || !permissionManager.isGranted()
                ? StopReason.PERMISSION_REVOKED : StopReason.WINDOW_FAILED);
    }

    private void releaseOverlay() {
        if (overlayController == null) return;
        try {
            overlayController.release(stopReason == StopReason.USER_MAIN
                    || stopReason == StopReason.USER_NOTIFICATION || stopReason == StopReason.USER_OVERLAY
                    || stopReason == StopReason.SYSTEM_DESTROYED);
            overlayController = null;
        } catch (RuntimeException ex) {
            Log.e(TAG, "Overlay release failed", ex);
            if (stopReason != StopReason.PERMISSION_REVOKED) stopReason = StopReason.WINDOW_FAILED;
            // onDestroyで再試行するため参照を保持する。
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (terminating || overlayController == null) return;
        if (!permissionManager.isGranted()) {
            requestStop(StopReason.PERMISSION_REVOKED);
            return;
        }
        try {
            overlayController.refreshLayout();
        } catch (RuntimeException ex) {
            handleOverlayFailure(ex);
        }
    }

    private void stopPermissionWatch() {
        if (permissionManager != null) permissionManager.stopWatching();
    }

    private void releaseForeground() {
        try {
            if (foregroundStarted) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                foregroundStarted = false;
            }
        } catch (RuntimeException ex) {
            Log.e(TAG, "Foreground release failed", ex);
        } finally {
            try {
                if (notificationHelper != null && sessionId != 0) notificationHelper.cancel();
            } catch (RuntimeException ex) {
                Log.e(TAG, "Notification cancellation failed", ex);
            }
        }
    }

    @Override public void onDestroy() {
        terminating = true;
        try {
            stopPermissionWatch();
            try {
                releaseOverlay();
            } finally {
                releaseForeground();
            }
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
