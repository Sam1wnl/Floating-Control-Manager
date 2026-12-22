package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.AvailableBounds;
import com.example.floatingcontrolmanager.model.OverlayGeometry;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class ResizeGeometryTest {
    private final AvailableBounds bounds = new AvailableBounds(10, 50, 1010, 1850);
    private final OverlayGeometry initial = new OverlayGeometry(100, 200, 280, 220);

    private OverlayGeometry resize(float dx, float dy) {
        return GeometryCalculator.resize(initial, dx, dy, bounds, 200, 160);
    }
    @Test public void growsFromBottomRight() { check(100,200,380,270,resize(100,50)); }
    @Test public void shrinksFromBottomRight() { check(100,200,230,200,resize(-50,-20)); }
    @Test public void zeroDeltaKeepsSize() { check(100,200,280,220,resize(0,0)); }
    @Test public void minimumWidthAndHeight() { check(100,200,200,160,resize(-500,-500)); }
    @Test public void maximumWidthAndHeight() { check(100,200,910,1650,resize(5000,5000)); }
    @Test public void horizontalOnly() { check(100,200,480,220,resize(200,0)); }
    @Test public void verticalOnly() { check(100,200,280,420,resize(0,200)); }
    @Test public void roundsOnce() { check(100,200,281,219,resize(0.6f,-0.6f)); }
    @Test public void movesOriginOnlyToFitMinimum() {
        check(810,1690,200,160,GeometryCalculator.resize(
                new OverlayGeometry(900,1800,110,50),0,0,bounds,200,160));
    }
    @Test public void smallBoundsOverrideMinimum() {
        check(10,50,100,80,GeometryCalculator.resize(initial,-20,20,
                new AvailableBounds(10,50,110,130),200,160));
    }
    @Test public void extremeFiniteDeltasClampWithoutOverflow() {
        check(100,200,910,160,resize(Float.MAX_VALUE,-Float.MAX_VALUE));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsNonfiniteDelta() {
        resize(Float.NaN,0);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsInvalidMinimum() {
        GeometryCalculator.resize(initial,0,0,bounds,0,160);
    }
    private static void check(int x,int y,int w,int h,OverlayGeometry g) {
        assertEquals(x,g.x); assertEquals(y,g.y); assertEquals(w,g.width); assertEquals(h,g.height);
    }
}
