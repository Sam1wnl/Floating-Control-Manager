package com.example.floatingcontrolmanager.overlay;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PanelGeometryTest {
    private final AvailableBounds safe = new AvailableBounds(10, 50, 1010, 1850);
    @Test public void expansionPreservesPositionWhenFits() {
        check(100,200,280,220, GeometryCalculator.withSize(
                new OverlayGeometry(100,200,56,56),280,220,safe));
    }
    @Test public void expansionClampsBottomRight() {
        check(730,1630,280,220, GeometryCalculator.withSize(
                new OverlayGeometry(954,1794,56,56),280,220,safe));
    }
    @Test public void collapseKeepsTopLeft() {
        check(730,1630,56,56, GeometryCalculator.withSize(
                new OverlayGeometry(730,1630,280,220),56,56,safe));
    }
    @Test public void narrowRegionWinsOverDesiredSize() {
        check(10,50,100,80, GeometryCalculator.withSize(
                new OverlayGeometry(20,60,56,56),280,220,new AvailableBounds(10,50,110,130)));
    }
    @Test public void resetKeepsPanelSize() {
        check(26,66,280,220, GeometryCalculator.resetPosition(
                new OverlayGeometry(500,800,280,220),safe,16));
    }
    @Test public void resetKeepsCollapsedSize() {
        check(26,66,56,56, GeometryCalculator.resetPosition(
                new OverlayGeometry(500,800,56,56),safe,16));
    }
    @Test public void resetClampsMarginsInSmallRegion() {
        check(12,52,100,80, GeometryCalculator.resetPosition(
                new OverlayGeometry(10,50,100,80),new AvailableBounds(10,50,112,132),16));
    }
    private static void check(int x,int y,int w,int h,OverlayGeometry g) {
        assertEquals(x,g.x); assertEquals(y,g.y); assertEquals(w,g.width); assertEquals(h,g.height);
    }
}
