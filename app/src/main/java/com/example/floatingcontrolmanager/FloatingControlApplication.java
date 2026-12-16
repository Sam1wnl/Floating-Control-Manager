package com.example.floatingcontrolmanager;

import android.app.Application;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;

public final class FloatingControlApplication extends Application {
    private RuntimeStateStore runtimeStateStore;

    @Override public void onCreate() {
        super.onCreate();
        runtimeStateStore = new RuntimeStateStore();
    }

    public RuntimeStateStore getRuntimeStateStore() {
        return runtimeStateStore;
    }
}
