package com.example.floatingcontrolmanager.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import android.util.Log;
import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import com.example.floatingcontrolmanager.model.OverlaySettings;
import com.example.floatingcontrolmanager.util.DensityUtils;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Applicationで共有する唯一の設定書き込み窓口。全操作はメインスレッド。 */
public final class SettingsRepository {
    public enum ChangeKind { GEOMETRY, PREFERENCES, RESET_POSITION, RESET_ALL }
    public interface Listener { void onChanged(OverlaySettings settings, ChangeKind kind); }
    private final SharedPreferences prefs;
    private final Set<Listener> listeners = new LinkedHashSet<>();

    public SettingsRepository(Context context) {
        this(context.getApplicationContext().getSharedPreferences("floating_control_settings", Context.MODE_PRIVATE));
    }

    // テスト時に本番と別のPreferenceファイルを使用できる。
    public SettingsRepository(SharedPreferences prefs) { this.prefs=prefs; }

    public OverlaySettings load() {
        checkMain();
        return OverlaySettings.fromMap(prefs.getAll());
    }

    /** 実際の位置と、制約で縮む前の希望展開サイズを別々に保存する。 */
    public void saveGeometry(OverlayGeometry geometry, AvailableBounds bounds, float density,
                             float desiredWidthDp, float desiredHeightDp) {
        OverlaySettings next=load().withGeometry(
                DensityUtils.pxToDp(geometry.x-bounds.left,density),
                DensityUtils.pxToDp(geometry.y-bounds.top,density),
                desiredWidthDp,desiredHeightDp);
        write(next,ChangeKind.GEOMETRY,false);
    }
    public void setOpacity(int percent) { write(load().withOpacity(percent),ChangeKind.PREFERENCES,false); }
    public void setSnapEnabled(boolean enabled) { write(load().withSnap(enabled),ChangeKind.PREFERENCES,false); }
    public void resetPosition() { write(load().withoutPosition(),ChangeKind.RESET_POSITION,true); }
    public void resetAll() { write(OverlaySettings.defaults(),ChangeKind.RESET_ALL,true); }
    public void addListener(Listener listener) { checkMain(); listeners.add(listener); }
    public void removeListener(Listener listener) { checkMain(); listeners.remove(listener); }

    private void write(OverlaySettings s,ChangeKind kind,boolean force) {
        checkMain();
        if (!force && s.sameAs(load())) return;
        // 一つのEditorで全設定を原子的に更新。applyはメモリを即時反映、ディスクは非同期。
        prefs.edit().putInt("schema_version",OverlaySettings.SCHEMA)
                .putBoolean("has_position",s.hasPosition)
                .putFloat("position_x_dp",s.positionXDp).putFloat("position_y_dp",s.positionYDp)
                .putFloat("expanded_width_dp",s.expandedWidthDp).putFloat("expanded_height_dp",s.expandedHeightDp)
                .putInt("opacity_percent",s.opacityPercent).putBoolean("snap_enabled",s.snapEnabled).apply();
        for (Listener listener:new ArrayList<>(listeners)) {
            if (!listeners.contains(listener)) continue;
            try { listener.onChanged(s,kind); }
            catch (RuntimeException ex) { Log.e("OverlaySettings","Settings listener failed",ex); }
        }
    }
    private static void checkMain() {
        if(Looper.myLooper()!=Looper.getMainLooper()) throw new IllegalStateException("Settings must run on main thread");
    }
}
