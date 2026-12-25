package com.example.floatingcontrolmanager.overlay;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.DisplaySnapshot;
import java.util.function.Consumer;
import com.example.floatingcontrolmanager.util.CleanupTasks;

/** 同じWindowContextの画面領域を取得し、変化をメインスレッドでまとめて通知する。 */
public final class DisplayBoundsProvider {
    static final int SAFE_INSET_TYPES = WindowInsets.Type.systemBars()
            | WindowInsets.Type.displayCutout();
    private final Context context;
    private final WindowManager windowManager;
    private final DisplayManager displayManager;
    private final int displayId;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int MAX_RETRIES = 3;
    private static final long RETRY_MS = 100L;
    private DisplaySnapshot last;
    private Consumer<DisplaySnapshot> listener;
    private Consumer<RuntimeException> onFailure;
    private Runnable onUnavailable;
    private boolean unavailable;
    private View watchedView;
    private boolean watching, displayRegistered, configurationRegistered;
    private int retries;
    private final Runnable refreshTask = this::refreshInternal;

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { if (id == displayId) refresh(); }
        @Override public void onDisplayChanged(int id) { if (id == displayId) refresh(); }
        @Override public void onDisplayRemoved(int id) { if (id == displayId) refresh(); }
    };
    private final ComponentCallbacks configurationListener = new ComponentCallbacks() {
        @Override public void onConfigurationChanged(Configuration config) { refresh(); }
        @Override public void onLowMemory() {}
    };

    public DisplayBoundsProvider(Context windowContext) {
        context = windowContext;
        windowManager = context.getSystemService(WindowManager.class);
        displayManager = context.getSystemService(DisplayManager.class);
        displayId = context.getDisplay().getDisplayId();
    }

    public DisplaySnapshot getSnapshot() {
        Display display = displayManager.getDisplay(displayId);
        if (display == null || !display.isValid()) throw new UnavailableBoundsException();
        WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
        Rect screen = metrics.getBounds();
        Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(SAFE_INSET_TYPES);
        int l = screen.left + insets.left, t = screen.top + insets.top;
        int r = screen.right - insets.right, b = screen.bottom - insets.bottom;
        if (r <= l || b <= t) throw new UnavailableBoundsException();
        return new DisplaySnapshot(new AvailableBounds(l,t,r,b),
                context.getResources().getDisplayMetrics().density,
                context.getResources().getConfiguration().fontScale,
                display.getRotation());
    }

    public AvailableBounds getAvailableBounds() { return getSnapshot().bounds; }

    public void startWatching(View view, DisplaySnapshot initial,
                              Consumer<DisplaySnapshot> onChanged,
                              Runnable unavailableCallback, Consumer<RuntimeException> failure) {
        if (watching) return;
        watching = true;
        watchedView = view;
        last = initial;
        listener = onChanged;
        onFailure = failure;
        onUnavailable = unavailableCallback;
        try {
            displayManager.registerDisplayListener(displayListener, handler);
            displayRegistered = true;
            context.registerComponentCallbacks(configurationListener);
            configurationRegistered = true;
            view.setOnApplyWindowInsetsListener((v, insets) -> {
                refresh();
                return insets; // 子Viewへの通常のInsets配送を妨げない
            });
            view.requestApplyInsets();
            refresh();
        } catch (RuntimeException ex) {
            try { stopWatching(); }
            catch (RuntimeException cleanup) { if (cleanup != ex) ex.addSuppressed(cleanup); }
            throw ex;
        }
    }

    /** 同一メインループ内の複数通知をまとめ、描画中の再入を避ける。 */
    public void refresh() {
        if (!watching || handler.hasCallbacks(refreshTask)) return;
        handler.post(refreshTask);
    }

    private void refreshInternal() {
        if (!watching) return;
        DisplaySnapshot next;
        try {
            next = getSnapshot();
        } catch (UnavailableBoundsException ex) {
            if (!unavailable) {
                unavailable = true;
                try { onUnavailable.run(); }
                catch (RuntimeException failure) {
                    if (watching) onFailure.accept(failure);
                    return;
                }
            }
            if (!watching) return;
            if (retries++ < MAX_RETRIES) {
                handler.postDelayed(refreshTask, RETRY_MS);
                return;
            }
            onFailure.accept(ex);
            return;
        } catch (RuntimeException ex) {
            onFailure.accept(ex);
            return;
        }
        retries = 0;
        boolean recovered = unavailable;
        unavailable = false;
        if (!recovered && next.sameAs(last)) return;
        last = next;
        try {
            listener.accept(next);
        } catch (RuntimeException ex) {
            if (watching) onFailure.accept(ex);
        }
    }

    public void stopWatching() {
        watching = false;
        handler.removeCallbacks(refreshTask);
        // 先に通知先を切り離す。登録解除失敗時も古いControllerには通知しない。
        last = null;
        listener = null;
        onFailure = null;
        onUnavailable = null;
        unavailable = false;
        retries = 0;
        CleanupTasks.runAll(
                () -> {
                    if (watchedView != null) watchedView.setOnApplyWindowInsetsListener(null);
                    watchedView = null;
                },
                () -> {
                    if (displayRegistered) {
                        displayManager.unregisterDisplayListener(displayListener);
                        displayRegistered = false;
                    }
                },
                () -> {
                    if (configurationRegistered) {
                        context.unregisterComponentCallbacks(configurationListener);
                        configurationRegistered = false;
                    }
                });
    }

    private static final class UnavailableBoundsException extends IllegalStateException {
        UnavailableBoundsException() { super("Display safe bounds unavailable"); }
    }
}
