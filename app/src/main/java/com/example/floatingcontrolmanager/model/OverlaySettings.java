package com.example.floatingcontrolmanager.model;

import java.util.Map;

/** 保存する設定だけを保持する不変モデル。実行状態・回数は含めない。 */
public final class OverlaySettings {
    public static final int SCHEMA = 1;
    public static final float DEFAULT_POSITION_DP = 16f;
    public static final float DEFAULT_WIDTH_DP = 280f, DEFAULT_HEIGHT_DP = 220f;
    // 通常の画面をはるかに超える破損値による計算オーバーフローを防ぐ。
    private static final float MAX_STORED_DP = 100_000f;
    public final boolean hasPosition, snapEnabled;
    public final float positionXDp, positionYDp, expandedWidthDp, expandedHeightDp;
    public final int opacityPercent;

    public OverlaySettings(boolean hasPosition, float x, float y, float width, float height,
                           int opacity, boolean snap) {
        this.hasPosition = hasPosition && valid(x,0) && valid(y,0);
        positionXDp = this.hasPosition ? x : DEFAULT_POSITION_DP;
        positionYDp = this.hasPosition ? y : DEFAULT_POSITION_DP;
        expandedWidthDp = valid(width,200) ? width : DEFAULT_WIDTH_DP;
        expandedHeightDp = valid(height,160) ? height : DEFAULT_HEIGHT_DP;
        opacityPercent = opacity >= 50 && opacity <= 100 ? opacity : 100;
        snapEnabled = snap;
    }

    public static OverlaySettings defaults() {
        return new OverlaySettings(false,16,16,280,220,100,true);
    }

    /** SharedPreferencesの型違い・欠損・非有限値を安全に扱う。 */
    public static OverlaySettings fromMap(Map<String,?> values) {
        if (!Integer.valueOf(SCHEMA).equals(values.get("schema_version"))) return defaults();
        return new OverlaySettings(Boolean.TRUE.equals(values.get("has_position")),
                number(values,"position_x_dp"), number(values,"position_y_dp"),
                number(values,"expanded_width_dp"), number(values,"expanded_height_dp"),
                values.get("opacity_percent") instanceof Integer ? (Integer)values.get("opacity_percent") : 100,
                !Boolean.FALSE.equals(values.get("snap_enabled")));
    }

    public OverlaySettings withGeometry(float x,float y,float w,float h) {
        return new OverlaySettings(true,x,y,w,h,opacityPercent,snapEnabled);
    }
    public OverlaySettings withOpacity(int percent) {
        return new OverlaySettings(hasPosition,positionXDp,positionYDp,expandedWidthDp,
                expandedHeightDp,Math.max(50,Math.min(100,percent)),snapEnabled);
    }
    public OverlaySettings withSnap(boolean enabled) {
        return new OverlaySettings(hasPosition,positionXDp,positionYDp,expandedWidthDp,
                expandedHeightDp,opacityPercent,enabled);
    }
    public OverlaySettings withoutPosition() {
        return new OverlaySettings(false,16,16,expandedWidthDp,expandedHeightDp,opacityPercent,snapEnabled);
    }
    public boolean sameAs(OverlaySettings s) {
        return hasPosition==s.hasPosition && positionXDp==s.positionXDp && positionYDp==s.positionYDp
                && expandedWidthDp==s.expandedWidthDp && expandedHeightDp==s.expandedHeightDp
                && opacityPercent==s.opacityPercent && snapEnabled==s.snapEnabled;
    }
    private static float number(Map<String,?> values,String key) {
        Object v=values.get(key);
        return v instanceof Float ? (Float)v : Float.NaN;
    }
    private static boolean valid(float v,float minimum) {
        return Float.isFinite(v) && v>=minimum && v<=MAX_STORED_DP;
    }
}
