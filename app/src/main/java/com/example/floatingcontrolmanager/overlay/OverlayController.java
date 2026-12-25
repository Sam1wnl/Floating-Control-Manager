package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.util.Log;

import com.example.floatingcontrolmanager.data.SettingsRepository;
import com.example.floatingcontrolmanager.model.OverlaySettings;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.DisplaySnapshot;
import com.example.floatingcontrolmanager.model.InteractionState;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.util.DensityUtils;
import com.example.floatingcontrolmanager.util.CleanupTasks;
import java.util.function.Consumer;

/** 表示・位置更新・解放とジェスチャー通知の統括。 */
public final class OverlayController implements OverlayCallbacks.GestureListener, OverlayCallbacks.ViewListener {
    private static final String TAG = "OverlayGesture";
    private final OverlayWindowManager windowManager;
    private final SettingsRepository repository;
    private final SettingsRepository.Listener settingsListener = this::onSettingsChanged;
    private SettingsRepository.ChangeKind pendingReset;
    private int opacityPercent = 100;
    private boolean stopping;
    private final DisplayBoundsProvider boundsProvider;
    private Consumer<RuntimeException> onWindowFailure;
    private Runnable onClose;
    private OverlayCallbacks.RuntimeListener runtimeListener;
    private int operationCount;
    private static final float MIN_WIDTH_DP = 200f, MIN_HEIGHT_DP = 160f;
    private float expandedWidthDp = 280f, expandedHeightDp = 220f;
    private OverlayGeometry resizeStartGeometry;
    private float resizeDownX, resizeDownY, resizeDensity;
    private final OverlayStateMachine stateMachine = new OverlayStateMachine();
    private final SnapAnimator snapAnimator = new SnapAnimator();
    private FloatingOverlayView view;
    private GestureController gesture;
    private AvailableBounds bounds;
    private DisplaySnapshot display;
    private OverlayGeometry geometry, dragStartGeometry;
    private float downRawX, downRawY;
    private boolean released, displayUnavailable;
    private boolean snapEnabled = true;
    private boolean snapPending;

    public OverlayController(Context context, SettingsRepository repository, Consumer<RuntimeException> onWindowFailure,
                             Runnable onClose, OverlayCallbacks.RuntimeListener runtimeListener) {
        this.repository = repository;
        windowManager = new OverlayWindowManager(context);
        boundsProvider = new DisplayBoundsProvider(windowManager.getWindowContext());
        this.onWindowFailure = onWindowFailure;
        this.onClose = onClose;
        this.runtimeListener = runtimeListener;
    }

    public boolean show() {
        if (released) throw new IllegalStateException("OverlayController is released");
        if (windowManager.isAttached()) return true;
        display = boundsProvider.getSnapshot();
        bounds = display.bounds;
        OverlaySettings settings = repository.load();
        expandedWidthDp = settings.expandedWidthDp;
        expandedHeightDp = settings.expandedHeightDp;
        opacityPercent = settings.opacityPercent;
        snapEnabled = settings.snapEnabled;
        geometry = GeometryCalculator.restore(settings, OverlayState.COLLAPSED, bounds, density());
        view = new FloatingOverlayView(windowManager.getWindowContext());
        gesture = new GestureController(windowManager.getWindowContext(), this);
        view.bindListeners(this, this, gesture);
        stateMachine.showCollapsed();
        view.render(stateMachine.getDisplayState(), operationCount);
        windowManager.attach(view, geometry, opacityPercent, bounds);
        windowManager.schedulePlacementCheck(geometry);
        boundsProvider.startWatching(view, display, this::onDisplayChanged, this::onDisplayUnavailable, onWindowFailure);
        repository.addListener(settingsListener);
        return true;
    }

    private void saveCurrentGeometry() {
        if (released || stopping || pendingReset != null || displayUnavailable
                || geometry == null || display == null || !windowManager.isAttached()) return;
        persistGeometry();
    }

    private void persistGeometry() {
        try {
            repository.saveGeometry(geometry, bounds, density(), expandedWidthDp, expandedHeightDp);
        } catch (RuntimeException ex) { Log.e(TAG, "Geometry save failed", ex); }
    }

    private void onSettingsChanged(OverlaySettings settings, SettingsRepository.ChangeKind kind) {
        if (released || stopping || kind == SettingsRepository.ChangeKind.GEOMETRY) return;
        try {
            boolean disableSnap = snapEnabled && !settings.snapEnabled;
            opacityPercent = settings.opacityPercent;
            snapEnabled = settings.snapEnabled;
            if (kind == SettingsRepository.ChangeKind.RESET_ALL
                    || kind == SettingsRepository.ChangeKind.RESET_POSITION) {
                // resetの書込みを、キャンセルによる旧座標保存で上書きしない。
                if (pendingReset != SettingsRepository.ChangeKind.RESET_ALL) pendingReset = kind;
                cancelDisplayInteraction();
                if (pendingReset == SettingsRepository.ChangeKind.RESET_ALL) {
                    expandedWidthDp = settings.expandedWidthDp;
                    expandedHeightDp = settings.expandedHeightDp;
                }
                if (!displayUnavailable) applyPendingReset();
            } else {
                if (disableSnap) cancelSnap();
                if (!displayUnavailable && geometry != null) updateGeometry(geometry);
            }
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    private void applyPendingReset() {
        if (pendingReset == null || displayUnavailable || released) return;
        if (pendingReset == SettingsRepository.ChangeKind.RESET_ALL) {
            stateMachine.resetCollapsed();
            OverlaySettings defaults = repository.load();
            expandedWidthDp = defaults.expandedWidthDp;
            expandedHeightDp = defaults.expandedHeightDp;
            updateGeometry(GeometryCalculator.restore(defaults, OverlayState.COLLAPSED, bounds, density()));
            view.render(stateMachine.getDisplayState(), operationCount);
            runtimeListener.onChanged(stateMachine.getDisplayState(), operationCount);
        } else {
            updateGeometry(GeometryCalculator.resetPosition(geometry, bounds,
                    DensityUtils.dpToPx(16, density())));
        }
        Log.d(TAG, "SETTINGS_" + pendingReset);
        pendingReset = null;
    }

    public void refreshLayout() {
        if (released || !windowManager.isAttached()) return;
        boundsProvider.refresh();
    }

    private void cancelDisplayInteraction() {
        cancelSnap();
        // CANCELで最後のリサイズ結果を確定してから新画面へ移す。
        if (gesture != null) gesture.cancelPending();
        stateMachine.finishInteraction();
        dragStartGeometry = null;
        resizeStartGeometry = null;
    }

    private void onDisplayUnavailable() {
        if (released) return;
        displayUnavailable = true;
        cancelDisplayInteraction();
        Log.w(TAG, "DISPLAY_UNAVAILABLE");
    }

    private void onDisplayChanged(DisplaySnapshot next) {
        if (released || !windowManager.isAttached()) return;
        boolean recovered = displayUnavailable;
        displayUnavailable = false;
        if (!recovered && next.sameAs(display)) return;
        DisplaySnapshot previous = display;
        cancelDisplayInteraction();

        boolean collapsed = stateMachine.getDisplayState() == OverlayState.COLLAPSED;
        OverlayGeometry adjusted = GeometryCalculator.reflow(geometry, previous, next,
                collapsed ? 56f : expandedWidthDp, collapsed ? 56f : expandedHeightDp);
        display = next;
        bounds = next.bounds;
        updateGeometry(adjusted);
        if (next.requiresReinflate(previous)) {
            // XMLの固定dp/spとViewConfigurationのタッチしきい値も新密度に合わせる。
            gesture.release();
            view.reloadContent();
            gesture = new GestureController(windowManager.getWindowContext(), this);
            view.bindListeners(this, this, gesture);
            view.render(stateMachine.getDisplayState(), operationCount);
        }
        applyPendingReset();
        windowManager.schedulePlacementCheck(geometry);
        Log.d(TAG, "DISPLAY_CHANGED rotation=" + next.rotation
                + " density=" + next.density + " bounds=" + bounds.width() + "x" + bounds.height()
                + " geometry=" + geometry.x + "," + geometry.y + " " + geometry.width + "x" + geometry.height);
    }

    private float density() {
        return display.density;
    }

    private int sizePx() { return Math.max(1, DensityUtils.dpToPx(56, density())); }

    private OverlayGeometry geometryForDisplayState() {
        boolean collapsed = stateMachine.getDisplayState() == OverlayState.COLLAPSED;
        int width = collapsed ? sizePx() : Math.max(1, DensityUtils.dpToPx(expandedWidthDp, density()));
        int height = collapsed ? sizePx() : Math.max(1, DensityUtils.dpToPx(expandedHeightDp, density()));
        return GeometryCalculator.withSize(geometry, width, height, bounds);
    }

    private void renderDisplayChange() {
        updateGeometry(geometryForDisplayState());
        view.render(stateMachine.getDisplayState(), operationCount);
        runtimeListener.onChanged(stateMachine.getDisplayState(), operationCount);
        Log.d(TAG, "DISPLAY_STATE " + stateMachine.getDisplayState());
    }

    private void updateGeometry(OverlayGeometry next) {
        windowManager.update(next, opacityPercent, bounds);
        // WindowManager更新が成功したあとに自身の状態を更新する。
        geometry = next;
    }

    @Override public void onPress(float rawX, float rawY) {
        if (released || displayUnavailable) return;
        // ACTION_DOWNで吸着を停止。次のドラッグは最後に反映したgeometryから始める。
        cancelSnap();
        stateMachine.beginPress();
    }
    @Override public void onSingleTap() {
        if (released || displayUnavailable) return;
        cancelSnap();
        try {
            if (stateMachine.toggleExpanded()) renderDisplayChange();
            Log.d(TAG, "SINGLE_TAP");
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    @Override public void onDoubleTap() {
        if (released || displayUnavailable) return;
        cancelSnap();
        if (stateMachine.getInteractionState() != InteractionState.IDLE) return;
        try {
            repository.resetPosition();
            Log.d(TAG, "DOUBLE_TAP_RESET");
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    @Override public void onLongPress() {
        if (released || displayUnavailable) return;
        cancelSnap();
        try {
            if (stateMachine.enterEditing()) renderDisplayChange();
            Log.d(TAG, "LONG_PRESS");
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    @Override public void onChildPress() {
        if (!released) cancelSnap();
    }

    @Override public void onCollapseClicked() {
        if (released || displayUnavailable || stateMachine.getDisplayState() != OverlayState.EXPANDED) return;
        onSingleTap();
    }

    @Override public void onEditDoneClicked() {
        if (released || displayUnavailable) return;
        cancelSnap();
        try {
            if (stateMachine.finishEditing()) renderDisplayChange();
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    @Override public void onOperationClicked() {
        if (released || displayUnavailable || stateMachine.getDisplayState() != OverlayState.EXPANDED
                || stateMachine.getInteractionState() != InteractionState.IDLE) return;
        try {
            if (operationCount < Integer.MAX_VALUE) operationCount++;
            view.render(stateMachine.getDisplayState(), operationCount);
            runtimeListener.onChanged(stateMachine.getDisplayState(), operationCount);
            Log.d(TAG, "OPERATION_COUNT " + operationCount);
        } catch (RuntimeException ex) { onWindowFailure.accept(ex); }
    }

    @Override public void onCloseClicked() {
        if (!released) onClose.run();
    }

    @Override public void onDragStart(float rawX, float rawY) {
        if (released || displayUnavailable || !stateMachine.beginDrag()) return;
        try {
            updateGeometry(GeometryCalculator.clamp(geometry, bounds));
            // rawX/rawYはGestureControllerが保存したACTION_DOWN時点の値。
            downRawX = rawX;
            downRawY = rawY;
            dragStartGeometry = geometry;
            report("DRAG_START");
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onDragMove(float rawX, float rawY) {
        if (released || displayUnavailable || dragStartGeometry == null) return;
        try {
            updateGeometry(GeometryCalculator.move(dragStartGeometry,
                    rawX - downRawX, rawY - downRawY, bounds));
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onDragEnd(boolean cancelled) {
        // GestureControllerはこの後onInteractionFinishedを呼ぶ。
        // DRAGGINGのままbeginSnapしないよう、正常終了だけ予約する。
        snapPending = !released && !cancelled && snapEnabled && dragStartGeometry != null
                && stateMachine.getInteractionState() == InteractionState.DRAGGING;
        boolean hadDrag = dragStartGeometry != null;
        dragStartGeometry = null;
        if (hadDrag) saveCurrentGeometry();
        Log.d(TAG, cancelled ? "DRAG_CANCEL" : "DRAG_END");
    }

    @Override public void onResizeStart(float rawX, float rawY) {
        if (released || displayUnavailable || !stateMachine.beginResize()) return;
        try {
            updateGeometry(GeometryCalculator.clamp(geometry, bounds));
            resizeStartGeometry = geometry;
            resizeDownX = rawX;
            resizeDownY = rawY;
            resizeDensity = density();
            report("RESIZE_START");
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onResizeMove(float rawX, float rawY) {
        if (released || displayUnavailable || resizeStartGeometry == null
                || stateMachine.getInteractionState() != InteractionState.RESIZING) return;
        try {
            updateGeometry(GeometryCalculator.resize(resizeStartGeometry,
                    rawX - resizeDownX, rawY - resizeDownY, bounds,
                    Math.max(1, DensityUtils.dpToPx(MIN_WIDTH_DP, resizeDensity)),
                    Math.max(1, DensityUtils.dpToPx(MIN_HEIGHT_DP, resizeDensity))));
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    @Override public void onResizeEnd(boolean cancelled) {
        if (released || resizeStartGeometry == null) return;
        // 正常終了・CANCELとも最後の有効サイズを維持。変化した軸だけ希望dpを更新する。
        // 画面制約だけで一時的に縮んだ軸の希望サイズを失わない。
        if (geometry.width != resizeStartGeometry.width) {
            expandedWidthDp = Math.max(MIN_WIDTH_DP, DensityUtils.pxToDp(geometry.width, resizeDensity));
        }
        if (geometry.height != resizeStartGeometry.height) {
            expandedHeightDp = Math.max(MIN_HEIGHT_DP, DensityUtils.pxToDp(geometry.height, resizeDensity));
        }
        resizeStartGeometry = null;
        saveCurrentGeometry();
        Log.d(TAG, (cancelled ? "RESIZE_CANCEL" : "RESIZE_END")
                + " widthDp=" + expandedWidthDp + " heightDp=" + expandedHeightDp);
        // リサイズ終了からは吸着しない。
    }

    @Override public void onInteractionFinished() {
        dragStartGeometry = null;
        resizeStartGeometry = null;
        boolean shouldSnap = snapPending;
        snapPending = false;
        if (released) return;
        stateMachine.finishInteraction();
        if (shouldSnap) startSnap();
    }

    @Override public void onCancel() {
        cancelSnap();
        report("CANCEL");
    }

    private void startSnap() {
        if (released || displayUnavailable || !windowManager.isAttached() || !snapEnabled) return;
        try {
            OverlayGeometry from = GeometryCalculator.clamp(geometry, bounds);
            updateGeometry(from);
            OverlayGeometry to = GeometryCalculator.nearestHorizontalEdge(from, bounds);
            if (!stateMachine.beginSnap()) return;
            Log.d(TAG, "SNAP_START x=" + from.x + " -> " + to.x);
            snapAnimator.start(from, to, next -> {
                if (released || stateMachine.getInteractionState() != InteractionState.SNAPPING) return;
                try {
                    updateGeometry(next);
                } catch (RuntimeException ex) {
                    // Serviceの共通停止で吸着を解除（異常時の途中保存を抑止）。
                    onWindowFailure.accept(ex);
                }
            }, () -> {
                if (released || stateMachine.getInteractionState() != InteractionState.SNAPPING) return;
                stateMachine.finishInteraction();
                saveCurrentGeometry();
                Log.d(TAG, "SNAP_END x=" + geometry.x);
            });
        } catch (RuntimeException ex) {
            onWindowFailure.accept(ex);
        }
    }

    private void cancelSnap() {
        snapPending = false;
        boolean wasSnapping = stateMachine.getInteractionState() == InteractionState.SNAPPING;
        snapAnimator.cancel();
        if (wasSnapping) {
            stateMachine.finishInteraction();
            saveCurrentGeometry();
            Log.d(TAG, "SNAP_CANCEL");
        }
    }

    private void report(String event) {
        if (released || view == null) return;
        Log.d(TAG, event + " / " + stateMachine.getInteractionState());
        // Commit10以降は操作ラベルではなくFCとパネルを常時表示する。
    }

    public void release(boolean save) {
        boolean firstRelease = !released;
        stopping = true;
        // 正常停止なら進行中リサイズの最終成功値を保存対象にする。
        // 以降の遅延入力・再入からはWindowを更新させない。
        released = true;
        onWindowFailure = ex -> {};
        onClose = () -> {};
        runtimeListener = (state, count) -> {};
        CleanupTasks.runAll(
                () -> repository.removeListener(settingsListener),
                () -> {
                    if (!firstRelease || !save || pendingReset != null || displayUnavailable
                            || geometry == null || display == null || !windowManager.isAttached()) return;
                    if (resizeStartGeometry != null) {
                        if (geometry.width != resizeStartGeometry.width)
                            expandedWidthDp = Math.max(MIN_WIDTH_DP, DensityUtils.pxToDp(geometry.width, resizeDensity));
                        if (geometry.height != resizeStartGeometry.height)
                            expandedHeightDp = Math.max(MIN_HEIGHT_DP, DensityUtils.pxToDp(geometry.height, resizeDensity));
                    }
                    persistGeometry();
                },
                boundsProvider::stopWatching,
                snapAnimator::release,
                () -> {
                    if (gesture != null) gesture.release();
                    gesture = null;
                },
                () -> {
                    if (view != null) view.clearListeners();
                    view = null;
                },
                stateMachine::hide,
                () -> {
                    snapPending = false;
                    dragStartGeometry = null;
                    resizeStartGeometry = null;
                    geometry = null;
                    bounds = null;
                    display = null;
                    pendingReset = null;
                },
                // 失敗したWindowはWindowManager自身が保持、次回releaseで再試行する。
                windowManager::detach);
    }
}
