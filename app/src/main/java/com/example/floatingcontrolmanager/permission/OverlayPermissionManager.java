package com.example.floatingcontrolmanager.permission;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/** 権限の照会と取消監視。監視の開始・停止・通知はメインスレッドに限定。 */
public final class OverlayPermissionManager {
    private static final String TAG = "OverlayPermission";
    private static final long CHECK_INTERVAL_MS = 1000L;
    private final Context appContext;
    private final BooleanSupplier permissionCheck;
    private Watch watch;

    public OverlayPermissionManager(Context context) {
        appContext = context.getApplicationContext();
        permissionCheck = () -> Settings.canDrawOverlays(appContext);
    }

    // テスト用の依存注入。実際の端末権限を書き換えない。
    OverlayPermissionManager(Context context, BooleanSupplier permissionCheck) {
        appContext = context.getApplicationContext();
        this.permissionCheck = Objects.requireNonNull(permissionCheck);
    }

    public boolean isGranted() {
        try {
            return permissionCheck.getAsBoolean();
        } catch (RuntimeException ex) {
            // 照会できない場合も表示を許可しない（fail closed）。
            Log.e(TAG, "Permission check failed", ex);
            return false;
        }
    }

    public Intent createPermissionSettingsIntent() {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
    }

    public void startWatching(Runnable onRevoked) {
        checkMainThread();
        Objects.requireNonNull(onRevoked);
        if (watch != null) return;
        Watch next = new Watch(onRevoked);
        watch = next;
        next.start();
    }

    public void stopWatching() {
        checkMainThread();
        Watch previous = watch;
        watch = null;
        if (previous != null) previous.stop();
    }

    private final class Watch {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Runnable onRevoked;
        private AppOpsManager appOps;
        private boolean active = true;
        private final Runnable eventCheck = this::check;
        private final Runnable poll = this::pollOnce;
        private final AppOpsManager.OnOpChangedListener listener = (op, pkg) -> {
            if (!AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW.equals(op)
                    || (pkg != null && !appContext.getPackageName().equals(pkg))) return;
            // Binderスレッドから呼ばれても、停止済みなら投稿しない。
            synchronized (this) {
                if (active) {
                    handler.removeCallbacks(eventCheck);
                    handler.post(eventCheck);
                }
            }
        };

        Watch(Runnable callback) { onRevoked = callback; }

        void start() {
            try {
                appOps = appContext.getSystemService(AppOpsManager.class);
                if (appOps != null) {
                    appOps.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                            appContext.getPackageName(), listener);
                }
            } catch (RuntimeException ex) {
                Log.w(TAG, "AppOps watch unavailable; polling remains active", ex);
            }
            // 登録直前・直後の取消も捕捉する。許可ありなら定期監視を開始。
            pollOnce();
        }

        private void pollOnce() {
            check();
            if (watch == this) handler.postDelayed(poll, CHECK_INTERVAL_MS);
        }

        private void check() {
            if (watch != this || isGranted()) return;
            Runnable callback = onRevoked;
            // 先に解除し、通知は監視セッションにつき一度だけ。
            stopWatching();
            Log.w(TAG, "OVERLAY_PERMISSION_REVOKED");
            callback.run();
        }

        void stop() {
            synchronized (this) {
                active = false;
                handler.removeCallbacks(eventCheck);
                handler.removeCallbacks(poll);
            }
            onRevoked = null;
            if (appOps != null) {
                try {
                    appOps.stopWatchingMode(listener);
                } catch (RuntimeException ex) {
                    Log.w(TAG, "AppOps unregistration failed", ex);
                }
                appOps = null;
            }
        }
    }

    private static void checkMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("Permission watch must run on main thread");
        }
    }
}
