package com.example.floatingcontrolmanager;

import android.app.Application;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.data.SettingsRepository;

public final class FloatingControlApplication extends Application {
    private RuntimeStateStore runtimeStateStore;
    private SettingsRepository settingsRepository;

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
