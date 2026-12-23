package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DisplayReflowTest {
    private final DisplaySnapshot portrait = screen(10,50,1010,1850,2,0);
    private final DisplaySnapshot landscape = screen(50,10,1850,1010,2,1);

    private static DisplaySnapshot screen(int l,int t,int r,int b,float d,int rotation) {
        return new DisplaySnapshot(new AvailableBounds(l,t,r,b),d,1f,rotation);
    }
    @Test public void rotationPreservesRelativePositionWhenPossible() {
        check(150,160,112,112,GeometryCalculator.reflow(
                new OverlayGeometry(110,200,112,112),portrait,landscape,56,56));
    }
    @Test public void rotationClampsBottomRight() {
        check(490,570,560,440,GeometryCalculator.reflow(
                new OverlayGeometry(1010-560,1850-440,560,440),portrait,landscape,280,220));
        // x remains old relative position (440+50=490), not snapped right.
    }
    @Test public void densityScalesPositionAndSize() {
        DisplaySnapshot denser=screen(20,80,1520,2780,3,0);
        check(170,305,168,168,GeometryCalculator.reflow(
                new OverlayGeometry(110,200,112,112),portrait,denser,56,56));
    }
    @Test public void densityDecreaseScalesPositionAndSize() {
        DisplaySnapshot smaller=screen(0,20,500,920,1,0);
        check(50,95,280,220,GeometryCalculator.reflow(
                new OverlayGeometry(110,200,560,440),portrait,smaller,280,220));
    }
    @Test public void changedInsetsMoveOriginWithoutDoubleInset() {
        DisplaySnapshot next=screen(30,90,1010,1850,2,0);
        check(130,240,112,112,GeometryCalculator.reflow(
                new OverlayGeometry(110,200,112,112),portrait,next,56,56));
    }
    @Test public void tinyAreaClampsAndRestoresDesiredSize() {
        DisplaySnapshot tiny=screen(0,0,100,80,2,1);
        OverlayGeometry clipped=GeometryCalculator.reflow(
                new OverlayGeometry(110,200,800,600),portrait,tiny,400,300);
        check(0,0,100,80,clipped);
        check(10,50,800,600,GeometryCalculator.reflow(clipped,tiny,portrait,400,300));
    }
    @Test public void fractionalDensityRoundsOnce() {
        DisplaySnapshot next=screen(10,50,1500,2200,2.625f,0);
        check(23,63,147,147,GeometryCalculator.reflow(
                new OverlayGeometry(20,60,112,112),portrait,next,56,56));
    }
    @Test public void identityKeepsGeometry() {
        check(110,200,112,112,GeometryCalculator.reflow(
                new OverlayGeometry(110,200,112,112),portrait,portrait,56,56));
    }
    @Test(expected=IllegalArgumentException.class) public void invalidDesiredSizeRejected() {
        GeometryCalculator.reflow(new OverlayGeometry(10,50,112,112),portrait,landscape,0,56);
    }
    @Test public void sameSnapshotIgnoresObjectIdentity() {
        assertTrue(portrait.sameAs(screen(10,50,1010,1850,2,0)));
    }
    @Test public void detectsRotationEvenWhenBoundsSame() {
        assertFalse(portrait.sameAs(screen(10,50,1010,1850,2,2)));
        assertFalse(portrait.requiresReinflate(screen(10,50,1010,1850,2,2)));
    }
    @Test public void detectsInsetsAndDensity() {
        assertFalse(portrait.sameAs(screen(10,60,1010,1850,2,0)));
        assertFalse(portrait.sameAs(screen(10,50,1010,1850,3,0)));
        assertTrue(portrait.requiresReinflate(screen(10,50,1010,1850,3,0)));
    }
    @Test public void fontScaleRequiresReinflate() {
        DisplaySnapshot other=new DisplaySnapshot(portrait.bounds,2,1.2f,0);
        assertFalse(portrait.sameAs(other));
        assertTrue(other.requiresReinflate(portrait));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsInvalidDensity() {
        screen(0,0,100,200,0,0);
    }
    private static void check(int x,int y,int w,int h,OverlayGeometry g) {
        assertEquals(x,g.x); assertEquals(y,g.y); assertEquals(w,g.width); assertEquals(h,g.height);
    }
}
