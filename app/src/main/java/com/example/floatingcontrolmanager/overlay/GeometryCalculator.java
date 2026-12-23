package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.DisplaySnapshot;
import com.example.floatingcontrolmanager.model.OverlaySettings;
import com.example.floatingcontrolmanager.model.OverlayState;
import com.example.floatingcontrolmanager.util.DensityUtils;
import com.example.floatingcontrolmanager.model.OverlayGeometry;

/** Android APIに依存しない画面座標の計算。 */
public final class GeometryCalculator {
    private GeometryCalculator() {}

    public static OverlayGeometry defaultGeometry(AvailableBounds bounds, int sizePx, int marginPx) {
        if (sizePx <= 0 || marginPx < 0) throw new IllegalArgumentException("Invalid size or margin");
        return bounded((long) bounds.left + marginPx, (long) bounds.top + marginPx,
                sizePx, sizePx, bounds);
    }

    public static OverlayGeometry move(OverlayGeometry initial, float deltaX, float deltaY,
                                       AvailableBounds bounds) {
        if (!Float.isFinite(deltaX) || !Float.isFinite(deltaY)) {
            throw new IllegalArgumentException("Invalid drag delta");
        }
        // DOWN時点の位置から計算し、途中で丸め誤差を積み重ねない。
        return bounded(Math.round(initial.x + (double) deltaX),
                Math.round(initial.y + (double) deltaY), initial.width, initial.height, bounds);
    }

    public static OverlayGeometry clamp(OverlayGeometry candidate, AvailableBounds bounds) {
        return bounded(candidate.x, candidate.y, candidate.width, candidate.height, bounds);
    }

    /** アイコンの左端・右端から安全領域の端までの距離を比較する。同距離は左。 */
    public static OverlayGeometry nearestHorizontalEdge(OverlayGeometry current,
                                                        AvailableBounds bounds) {
        OverlayGeometry safe = clamp(current, bounds);
        long leftDistance = (long) safe.x - bounds.left;
        int rightX = bounds.right - safe.width;
        long rightDistance = (long) rightX - safe.x;
        int x = leftDistance <= rightDistance ? bounds.left : rightX;
        return new OverlayGeometry(x, safe.y, safe.width, safe.height);
    }

    public static OverlayGeometry withSize(OverlayGeometry current, int width, int height,
                                           AvailableBounds bounds) {
        return clamp(new OverlayGeometry(current.x, current.y, width, height), bounds);
    }

    /** 表示サイズを維持して、安全領域左上の余白位置へ戻す。 */
    public static OverlayGeometry resetPosition(OverlayGeometry current, AvailableBounds bounds,
                                                int marginPx) {
        if (marginPx < 0) throw new IllegalArgumentException("Invalid margin");
        return bounded((long) bounds.left + marginPx, (long) bounds.top + marginPx,
                current.width, current.height, bounds);
    }

    /** 右下ハンドルからのサイズ変更。原則左上固定、最小サイズのため必要な場合のみ位置補正。 */
    public static OverlayGeometry resize(OverlayGeometry initial, float deltaX, float deltaY,
                                         AvailableBounds bounds, int minWidthPx, int minHeightPx) {
        if (!Float.isFinite(deltaX) || !Float.isFinite(deltaY)
                || minWidthPx <= 0 || minHeightPx <= 0) {
            throw new IllegalArgumentException("Invalid resize input");
        }
        int minW = Math.min(minWidthPx, bounds.width());
        int minH = Math.min(minHeightPx, bounds.height());
        // 最小サイズだけは確保できるように左上を制限する。
        int x = Math.max(bounds.left, Math.min(initial.x, bounds.right - minW));
        int y = Math.max(bounds.top, Math.min(initial.y, bounds.bottom - minH));
        long wantedW = Math.round(initial.width + (double) deltaX);
        long wantedH = Math.round(initial.height + (double) deltaY);
        int width = (int) Math.max(minW, Math.min(wantedW, (long) bounds.right - x));
        int height = (int) Math.max(minH, Math.min(wantedH, (long) bounds.bottom - y));
        return new OverlayGeometry(x, y, width, height);
    }

    /** 安全領域相対dpを新画面へ移し、希望サイズを新密度で復元する。 */
    public static OverlayGeometry reflow(OverlayGeometry current, DisplaySnapshot oldDisplay,
                                         DisplaySnapshot newDisplay, float widthDp, float heightDp) {
        if (!Float.isFinite(widthDp) || !Float.isFinite(heightDp) || widthDp <= 0 || heightDp <= 0) {
            throw new IllegalArgumentException("Invalid desired size");
        }
        AvailableBounds old = oldDisplay.bounds, next = newDisplay.bounds;
        double scale = (double) newDisplay.density / oldDisplay.density;
        double x = next.left + ((long) current.x - old.left) * scale;
        double y = next.top + ((long) current.y - old.top) * scale;
        int width = Math.max(1, DensityUtils.dpToPx(widthDp, newDisplay.density));
        int height = Math.max(1, DensityUtils.dpToPx(heightDp, newDisplay.density));
        return bounded(Math.round(x), Math.round(y), width, height, next);
    }

    /** 保存値を現在の領域と密度で復元する。 */
    public static OverlayGeometry restore(OverlaySettings settings, OverlayState state,
                                           AvailableBounds bounds,float density) {
        boolean collapsed=state==OverlayState.COLLAPSED;
        int w=Math.max(1,DensityUtils.dpToPx(collapsed?56f:settings.expandedWidthDp,density));
        int h=Math.max(1,DensityUtils.dpToPx(collapsed?56f:settings.expandedHeightDp,density));
        long x=(long)bounds.left+DensityUtils.dpToPx(settings.positionXDp,density);
        long y=(long)bounds.top+DensityUtils.dpToPx(settings.positionYDp,density);
        return bounded(x,y,w,h,bounds);
    }

    private static OverlayGeometry bounded(long x, long y, int width, int height,
                                            AvailableBounds bounds) {
        int w = Math.min(width, bounds.width());
        int h = Math.min(height, bounds.height());
        int clampedX = (int) Math.max(bounds.left, Math.min(x, (long) bounds.right - w));
        int clampedY = (int) Math.max(bounds.top, Math.min(y, (long) bounds.bottom - h));
        return new OverlayGeometry(clampedX, clampedY, w, h);
    }
}
