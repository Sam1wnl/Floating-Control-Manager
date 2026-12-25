package com.example.floatingcontrolmanager;

import android.app.Application;
import com.example.floatingcontrolmanager.overlay.OverlayController;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.data.SettingsRepository;

public final class FloatingControlApplication extends Application {
    private RuntimeStateStore runtimeStateStore;
    private SettingsRepository settingsRepository;
    // 解放に失敗したWindowの参照を同一プロセスで保持。次回開始前に再試行する。
    private OverlayController pendingCleanup;

    public void retainFailedOverlay(OverlayController controller) {
        pendingCleanup = controller;
    }

    public void retryFailedOverlayCleanup() {
        if (pendingCleanup == null) return;
        pendingCleanup.release(false);
        pendingCleanup = null;
    }

    @Override public void onCreate() {
        super.onCreate();
        runtimeStateStore = new RuntimeStateStore();
        settingsRepository = new SettingsRepository(this);
    }

    public SettingsRepository getSettingsRepository() { return settingsRepository; }

    public RuntimeStateStore getRuntimeStateStore() {
        return runtimeStateStore;
    }
}
