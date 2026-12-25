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
import com.example.floatingcontrolmanager.model.StopReason;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;
import com.example.floatingcontrolmanager.permission.OverlayPermissionRevokedException;
import com.example.floatingcontrolmanager.overlay.OverlayController;
import com.example.floatingcontrolmanager.util.CleanupTasks;

public final class FloatingOverlayService extends Service {
    private static final String TAG = "FloatingOverlayService";
    public static final String ACTION_START = "com.example.floatingcontrolmanager.action.START";
    public static final String ACTION_STOP_MAIN = "com.example.floatingcontrolmanager.action.STOP_MAIN";
    public static final String ACTION_STOP_NOTIFICATION = "com.example.floatingcontrolmanager.action.STOP_NOTIFICATION";
    public static final String EXTRA_SESSION_ID = "session_id";

    private FloatingControlApplication application;
    private RuntimeStateStore store;
    private SettingsRepository repository;
    private NotificationHelper notificationHelper;
    private OverlayPermissionManager permissionManager;
    private OverlayController overlayController;
    private long sessionId;
    private boolean foregroundStarted, notificationAttempted, terminating;
    private int latestStartId;
    private StopReason stopReason = StopReason.SYSTEM_DESTROYED;

    @Override public void onCreate() {
        super.onCreate();
        application = (FloatingControlApplication) getApplication();
        store = application.getRuntimeStateStore();
        repository = application.getSettingsRepository();
        notificationHelper = new NotificationHelper(this);
        permissionManager = new OverlayPermissionManager(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        latestStartId = startId;
        String action = intent == null ? null : intent.getAction();
        long id = intent == null ? 0 : intent.getLongExtra(EXTRA_SESSION_ID, 0);
        boolean start = ACTION_START.equals(action);
        boolean stop = ACTION_STOP_MAIN.equals(action) || ACTION_STOP_NOTIFICATION.equals(action);
        ServiceCommandPolicy.Decision decision = ServiceCommandPolicy.decide(
                start, stop, id, sessionId, terminating, store.current());
        switch (decision) {
            case START:
                handleStart(id);
                break;
            case STOP:
                requestStop(ACTION_STOP_MAIN.equals(action)
                        ? StopReason.USER_MAIN : StopReason.USER_NOTIFICATION);
                break;
            case REJECT_START:
                // 不正な開始もFGSとして配送され得るので先にForeground化を試み、
                // 現在のセッションを取得せず直ちに停止する。
                try { enterForeground(id); }
                catch (RuntimeException ex) { Log.w(TAG, "Rejected foreground start", ex); }
                requestStop(StopReason.START_FAILED);
                break;
            case STOP_IDLE:
                if (stopSelfResult(startId)) terminating = true;
                break;
            case FINISH_TERMINATING:
                stopSelfResult(startId);
                break;
            case IGNORE:
                Log.d(TAG, "IGNORED_COMMAND session=" + id + " owned=" + sessionId);
                break;
        }
        return START_NOT_STICKY;
    }

    private void enterForeground(long id) {
        if (foregroundStarted) return;
        notificationAttempted = true;
        notificationHelper.ensureChannel();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NotificationHelper.NOTIFICATION_ID,
                    notificationHelper.buildRunningNotification(id),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID,
                    notificationHelper.buildRunningNotification(id), 0);
        }
        foregroundStarted = true;
    }

    private void handleStart(long id) {
        // policyでSTARTING予約とIDを検証済み。ここだけで所有権を取得。
        sessionId = id;
        try {
            enterForeground(id);
        } catch (RuntimeException ex) {
            Log.e(TAG, "Foreground service start failed", ex);
            requestStop(StopReason.START_FAILED);
            return;
        }
        if (!permissionManager.isGranted()) {
            requestStop(StopReason.PERMISSION_REVOKED);
            return;
        }
        try {
            // 前回の解放が失敗しWindowが残っている可能性があれば、新Windowを作らない。
            application.retryFailedOverlayCleanup();
            overlayController = new OverlayController(getApplicationContext(), repository,
                    ex -> { if (isActive(id)) handleOverlayFailure(ex); },
                    () -> { if (isActive(id)) requestStop(StopReason.USER_OVERLAY); },
                    (state, count) -> { if (isActive(id)) store.publishOverlay(id, state, count); });
            if (!overlayController.show()) {
                requestStop(permissionManager.isGranted()
                        ? StopReason.WINDOW_FAILED : StopReason.PERMISSION_REVOKED);
                return;
            }
            if (!isActive(id)) return;
            permissionManager.startWatching(() -> {
                if (isActive(id)) requestStop(StopReason.PERMISSION_REVOKED);
            });
            if (!isActive(id)) return;
            store.publishRunning(id, OverlayState.COLLAPSED, 0);
            Log.i(TAG, "Service running: " + id);
        } catch (RuntimeException ex) {
            if (isActive(id)) handleOverlayFailure(ex);
        }
    }

    private boolean isActive(long id) {
        return !terminating && id != 0 && sessionId == id && store.current().sessionId == id;
    }

    public void requestStop(StopReason reason) {
        if (terminating) return;
        terminating = true;
        stopReason = isUserStop(reason) && !permissionManager.isGranted()
                ? StopReason.PERMISSION_REVOKED : reason;
        try {
            publishStopping();
        } finally {
            try { cleanup(); }
            finally {
                // 新しい未配送のstartIdがあれば、それが届いた時に停止を再要求する。
                if (latestStartId != 0) stopSelfResult(latestStartId);
                else stopSelf();
            }
        }
    }

    private void publishStopping() {
        if (sessionId != 0) store.publishStopping(sessionId, stopReason);
    }

    private static boolean isUserStop(StopReason reason) {
        return reason == StopReason.USER_MAIN || reason == StopReason.USER_NOTIFICATION
                || reason == StopReason.USER_OVERLAY;
    }

    private void handleOverlayFailure(RuntimeException ex) {
        Log.e(TAG, "Overlay operation failed", ex);
        requestStop(ex instanceof OverlayPermissionRevokedException || !permissionManager.isGranted()
                ? StopReason.PERMISSION_REVOKED : StopReason.WINDOW_FAILED);
    }

    private void cleanup() {
        try {
            CleanupTasks.runAll(permissionManager::stopWatching, this::releaseOverlay,
                    this::releaseForeground, this::releaseNotification);
        } catch (RuntimeException ex) {
            Log.e(TAG, "Service cleanup failed; will retry", ex);
            if (stopReason != StopReason.PERMISSION_REVOKED) stopReason = StopReason.WINDOW_FAILED;
            publishStopping();
        }
    }

    private void releaseOverlay() {
        if (overlayController == null) return;
        overlayController.release(isUserStop(stopReason) || stopReason == StopReason.SYSTEM_DESTROYED);
        overlayController = null; // 失敗の場合は保持しonDestroyで再試行。
    }

    private void releaseForeground() {
        if (!foregroundStarted) return;
        stopForeground(STOP_FOREGROUND_REMOVE);
        foregroundStarted = false;
    }

    private void releaseNotification() {
        if (!notificationAttempted) return;
        notificationHelper.cancel();
        notificationAttempted = false;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!isActive(sessionId) || overlayController == null) return;
        if (!permissionManager.isGranted()) {
            requestStop(StopReason.PERMISSION_REVOKED);
            return;
        }
        try { overlayController.refreshLayout(); }
        catch (RuntimeException ex) { handleOverlayFailure(ex); }
    }

    @Override public void onDestroy() {
        terminating = true;
        try {
            publishStopping();
        } finally {
            try {
                cleanup();
                // OS側で削除が完了していない場合は参照をApplicationに残す。
                // 次の起動でも削除不可ならFCを追加せずWINDOW_FAILED。
                if (overlayController != null) {
                    application.retainFailedOverlay(overlayController);
                    overlayController = null;
                }
            } finally {
                try {
                    if (sessionId != 0) {
                        store.publishStopped(sessionId, stopReason);
                        Log.i(TAG, "Service stopped: " + stopReason);
                    }
                } finally { super.onDestroy(); }
            }
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
