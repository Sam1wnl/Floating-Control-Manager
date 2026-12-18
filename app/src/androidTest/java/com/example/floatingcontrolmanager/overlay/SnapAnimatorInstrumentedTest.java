package com.example.floatingcontrolmanager.overlay;

import android.animation.ValueAnimator;
import android.app.Instrumentation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.floatingcontrolmanager.model.OverlayGeometry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public final class SnapAnimatorInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final OverlayGeometry from = new OverlayGeometry(100, 200, 56, 56);
    private final OverlayGeometry to = new OverlayGeometry(500, 200, 56, 56);

    @Test public void completesAtExactTargetOnce() throws InterruptedException {
        SnapAnimator animator = new SnapAnimator();
        AtomicReference<OverlayGeometry> last = new AtomicReference<>(from);
        AtomicInteger finishCount = new AtomicInteger();
        CountDownLatch finished = new CountDownLatch(1);
        try {
            instrumentation.runOnMainSync(() -> animator.start(from, to, last::set, () -> {
                finishCount.incrementAndGet();
                finished.countDown();
            }));
            assertTrue("Animation timeout (check animator duration scale)", finished.await(10, TimeUnit.SECONDS));
            instrumentation.runOnMainSync(() -> {
                assertFalse(animator.isRunning());
                assertEquals(1, finishCount.get());
                assertEquals(to.x, last.get().x);
                assertEquals(from.y, last.get().y);
                assertEquals(from.width, last.get().width);
                assertEquals(from.height, last.get().height);
            });
        } finally {
            instrumentation.runOnMainSync(animator::release);
        }
    }

    @Test public void cancelDoesNotSendOldFramesOrFinish() throws InterruptedException {
        assumeTrue(ValueAnimator.areAnimatorsEnabled());
        SnapAnimator animator = new SnapAnimator();
        AtomicInteger frames = new AtomicInteger();
        AtomicInteger atCancel = new AtomicInteger();
        CountDownLatch oldFinish = new CountDownLatch(1);
        try {
            instrumentation.runOnMainSync(() -> {
                animator.start(from, to, g -> frames.incrementAndGet(), oldFinish::countDown);
                animator.cancel();
                atCancel.set(frames.get());
                assertFalse(animator.isRunning());
            });
            assertFalse(oldFinish.await(800, TimeUnit.MILLISECONDS));
            instrumentation.runOnMainSync(() -> assertEquals(atCancel.get(), frames.get()));
        } finally {
            instrumentation.runOnMainSync(animator::release);
        }
    }

    @Test public void replacingAnimationInvalidatesPreviousCallbacks() throws InterruptedException {
        assumeTrue(ValueAnimator.areAnimatorsEnabled());
        SnapAnimator animator = new SnapAnimator();
        AtomicInteger oldFrames = new AtomicInteger();
        AtomicInteger beforeReplace = new AtomicInteger();
        AtomicInteger oldFinished = new AtomicInteger();
        AtomicReference<OverlayGeometry> last = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        OverlayGeometry reverse = new OverlayGeometry(10, 200, 56, 56);
        try {
            instrumentation.runOnMainSync(() -> {
                animator.start(from, to, g -> oldFrames.incrementAndGet(), oldFinished::incrementAndGet);
                beforeReplace.set(oldFrames.get());
                animator.start(from, reverse, last::set, finished::countDown);
            });
            assertTrue(finished.await(10, TimeUnit.SECONDS));
            instrumentation.runOnMainSync(() -> {
                assertEquals(0, oldFinished.get());
                assertEquals(beforeReplace.get(), oldFrames.get());
                assertEquals(reverse.x, last.get().x);
                assertFalse(animator.isRunning());
            });
        } finally {
            instrumentation.runOnMainSync(animator::release);
        }
    }

    @Test public void noDistanceFinishesSynchronouslyWithoutFrames() {
        SnapAnimator animator = new SnapAnimator();
        instrumentation.runOnMainSync(() -> {
            AtomicInteger finishes = new AtomicInteger();
            animator.start(from, from, g -> fail("No frame expected"), finishes::incrementAndGet);
            assertEquals(1, finishes.get());
            assertFalse(animator.isRunning());
            animator.release();
        });
    }

    @Test public void releasePreventsOldCompletionAndNewStart() throws InterruptedException {
        assumeTrue(ValueAnimator.areAnimatorsEnabled());
        SnapAnimator animator = new SnapAnimator();
        AtomicInteger frames = new AtomicInteger();
        AtomicInteger beforeRelease = new AtomicInteger();
        CountDownLatch finish = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> {
            animator.start(from, to, g -> frames.incrementAndGet(), finish::countDown);
            animator.release();
            beforeRelease.set(frames.get());
            assertFalse(animator.isRunning());
            try {
                animator.start(from, to, g -> {}, () -> {});
                fail("Released animator must reject start");
            } catch (IllegalStateException expected) {
                // expected
            }
        });
        assertFalse(finish.await(800, TimeUnit.MILLISECONDS));
        instrumentation.runOnMainSync(() -> assertEquals(beforeRelease.get(), frames.get()));
    }
}
