package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class EdgeSnapTest {
    private final AvailableBounds safe = new AvailableBounds(10, 50, 1010, 1850);

    @Test public void snapsLeftWhenCloser() {
        assertGeometry(10, 200, 56, 56, snap(300, 200, 56, 56));
    }

    @Test public void snapsRightWhenCloser() {
        assertGeometry(954, 200, 56, 56, snap(700, 200, 56, 56));
    }

    @Test public void equalDistanceChoosesLeft() {
        assertGeometry(10, 200, 56, 56, snap(482, 200, 56, 56));
    }

    @Test public void onePixelPastMidpointChoosesRight() {
        assertGeometry(954, 200, 56, 56, snap(483, 200, 56, 56));
    }

    @Test public void leftEdgeRemainsUnchanged() {
        assertGeometry(10, 80, 56, 56, snap(10, 80, 56, 56));
    }

    @Test public void rightEdgeRemainsUnchanged() {
        assertGeometry(954, 80, 56, 56, snap(954, 80, 56, 56));
    }

    @Test public void clampsUnsafeCandidateBeforeSnap() {
        assertGeometry(954, 1794, 56, 56, snap(2000, 2000, 56, 56));
    }

    @Test public void usesActualWidthAndPreservesHeight() {
        assertGeometry(710, 200, 300, 100, snap(500, 200, 300, 100));
    }

    @Test public void shrinksOversizedIcon() {
        assertGeometry(10, 50, 1000, 1800, snap(100, 200, 2000, 2000));
    }

    private OverlayGeometry snap(int x, int y, int w, int h) {
        return GeometryCalculator.nearestHorizontalEdge(new OverlayGeometry(x, y, w, h), safe);
    }

    private static void assertGeometry(int x, int y, int w, int h, OverlayGeometry actual) {
        assertEquals(x, actual.x);
        assertEquals(y, actual.y);
        assertEquals(w, actual.width);
        assertEquals(h, actual.height);
    }
}
