package com.example.floatingcontrolmanager.overlay;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;

import com.example.floatingcontrolmanager.model.OverlayGeometry;
import java.util.function.Consumer;

/** X座標だけを補間する。WindowManagerには依存しない。全操作はメインスレッド。 */
public final class SnapAnimator {
    private static final long DURATION_MS = 200L;
    private ValueAnimator animator;
    private long generation;
    private boolean released;

    public void start(OverlayGeometry from, OverlayGeometry to,
                      Consumer<OverlayGeometry> onFrame, Runnable onFinished) {
        if (released) throw new IllegalStateException("SnapAnimator is released");
        if (from.y != to.y || from.width != to.width || from.height != to.height) {
            throw new IllegalArgumentException("Snap must change only X");
        }
        cancel();
        final long token = generation;
        if (from.x == to.x) {
            onFinished.run();
            return;
        }

        ValueAnimator next = ValueAnimator.ofFloat(0f, 1f);
        next.setDuration(DURATION_MS);
        next.setInterpolator(new DecelerateInterpolator());
        final int[] lastX = {from.x};
        next.addUpdateListener(value -> {
            if (!isCurrent(next, token)) return;
            float fraction = (Float) value.getAnimatedValue();
            int x = (int) Math.round(from.x + ((double) to.x - from.x) * fraction);
            if (x == lastX[0]) return;
            lastX[0] = x;
            onFrame.accept(new OverlayGeometry(x, from.y, from.width, from.height));
        });
        next.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (!isCurrent(next, token)) return;
                // 終端の丸め誤差や最終フレーム省略に備えて、正確な目標位置を確定する。
                if (lastX[0] != to.x) {
                    lastX[0] = to.x;
                    onFrame.accept(to);
                }
                // onFrameからcancel/releaseされた場合は終了処理を発火しない。
                if (!isCurrent(next, token)) return;
                animator = null;
                next.removeAllUpdateListeners();
                next.removeAllListeners();
                onFinished.run();
            }
        });
        animator = next;
        next.start();
    }

    private boolean isCurrent(ValueAnimator expected, long token) {
        return !released && animator == expected && generation == token;
    }

    public boolean isRunning() { return animator != null; }

    public void cancel() {
        ++generation;
        ValueAnimator old = animator;
        animator = null;
        if (old == null) return;
        // cancel()はonAnimationEndも通知するため、先に世代とリスナーを無効にする。
        old.removeAllUpdateListeners();
        old.removeAllListeners();
        old.cancel();
    }

    public void release() {
        released = true;
        cancel();
    }
}
