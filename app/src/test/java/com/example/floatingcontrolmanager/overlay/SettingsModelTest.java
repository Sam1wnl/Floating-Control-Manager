package com.example.floatingcontrolmanager.overlay;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashMap;
import java.util.Map;

public final class SettingsModelTest {
    private Map<String,Object> values() {
        Map<String,Object> map=new HashMap<>();
        map.put("schema_version",1); map.put("has_position",true);
        map.put("position_x_dp",35f); map.put("position_y_dp",45f);
        map.put("expanded_width_dp",340f); map.put("expanded_height_dp",260f);
        map.put("opacity_percent",75); map.put("snap_enabled",false);
        return map;
    }
    @Test public void defaultsAreDefined() {
        OverlaySettings s=OverlaySettings.defaults();
        assertFalse(s.hasPosition); assertTrue(s.snapEnabled); assertEquals(100,s.opacityPercent);
        assertEquals(16f,s.positionXDp,0); assertEquals(280f,s.expandedWidthDp,0);
        assertEquals(220f,s.expandedHeightDp,0);
    }
    @Test public void readsValidMap() {
        OverlaySettings s=OverlaySettings.fromMap(values());
        assertTrue(s.hasPosition); assertFalse(s.snapEnabled); assertEquals(75,s.opacityPercent);
        assertEquals(35f,s.positionXDp,0); assertEquals(45f,s.positionYDp,0);
        assertEquals(340f,s.expandedWidthDp,0); assertEquals(260f,s.expandedHeightDp,0);
    }
    @Test public void wrongSchemaUsesDefaults() {
        Map<String,Object> m=values(); m.put("schema_version",99);
        assertTrue(OverlaySettings.defaults().sameAs(OverlaySettings.fromMap(m)));
    }
    @Test public void wrongTypesUseDefaults() {
        Map<String,Object> m=values(); m.put("opacity_percent","75"); m.put("expanded_width_dp",500);
        m.put("snap_enabled","false"); m.put("position_y_dp",true);
        OverlaySettings s=OverlaySettings.fromMap(m);
        assertEquals(100,s.opacityPercent); assertEquals(280f,s.expandedWidthDp,0);
        assertTrue(s.snapEnabled); assertFalse(s.hasPosition);
    }
    @Test public void invalidSizesAndPositionAreRejected() {
        OverlaySettings s=new OverlaySettings(true,Float.NaN,20,100,Float.POSITIVE_INFINITY,49,true);
        assertFalse(s.hasPosition); assertEquals(280f,s.expandedWidthDp,0);
        assertEquals(220f,s.expandedHeightDp,0); assertEquals(100,s.opacityPercent);
    }
    @Test public void excessiveValuesFallback() {
        OverlaySettings s=new OverlaySettings(true,Float.MAX_VALUE,0,Float.MAX_VALUE,200,101,true);
        assertFalse(s.hasPosition); assertEquals(280f,s.expandedWidthDp,0); assertEquals(100,s.opacityPercent);
    }
    @Test public void settingChangesPreserveGeometry() {
        OverlaySettings s=OverlaySettings.fromMap(values()).withOpacity(62).withSnap(true);
        assertEquals(62,s.opacityPercent); assertTrue(s.snapEnabled);
        assertEquals(340f,s.expandedWidthDp,0); assertEquals(35f,s.positionXDp,0);
    }
    @Test public void opacityClamps() {
        assertEquals(50,OverlaySettings.defaults().withOpacity(0).opacityPercent);
        assertEquals(100,OverlaySettings.defaults().withOpacity(150).opacityPercent);
    }
    @Test public void positionOnlyResetPreservesOtherSettings() {
        OverlaySettings s=OverlaySettings.fromMap(values()).withoutPosition();
        assertFalse(s.hasPosition); assertEquals(16f,s.positionXDp,0);
        assertEquals(340f,s.expandedWidthDp,0); assertEquals(75,s.opacityPercent); assertFalse(s.snapEnabled);
    }
    @Test public void geometryChangesPreservePreferences() {
        OverlaySettings s=OverlaySettings.fromMap(values()).withGeometry(80,90,380,290);
        assertEquals(75,s.opacityPercent); assertFalse(s.snapEnabled); assertEquals(380f,s.expandedWidthDp,0);
    }
    @Test public void restoreCollapsedUsesSavedPositionNotExpandedSize() {
        OverlayGeometry g=GeometryCalculator.restore(OverlaySettings.fromMap(values()),OverlayState.COLLAPSED,
                new AvailableBounds(10,50,1010,1850),2);
        assertEquals(80,g.x); assertEquals(140,g.y); assertEquals(112,g.width); assertEquals(112,g.height);
    }
    @Test public void restoreExpandedUsesDesiredSize() {
        OverlayGeometry g=GeometryCalculator.restore(OverlaySettings.fromMap(values()),OverlayState.EXPANDED,
                new AvailableBounds(10,50,1010,1850),2);
        assertEquals(680,g.width); assertEquals(520,g.height);
    }
    @Test public void restoreClampsPositionAndSize() {
        OverlaySettings s=OverlaySettings.defaults().withGeometry(999,999,400,300);
        OverlayGeometry g=GeometryCalculator.restore(s,OverlayState.EXPANDED,new AvailableBounds(10,50,110,130),2);
        assertEquals(10,g.x); assertEquals(50,g.y); assertEquals(100,g.width); assertEquals(80,g.height);
    }
    @Test public void resetCollapsedFromEditingAndNotHidden() {
        OverlayStateMachine s=new OverlayStateMachine();
        assertFalse(s.resetCollapsed()); s.showCollapsed(); s.enterEditing(); s.beginPress(); s.beginResize();
        assertTrue(s.resetCollapsed()); assertEquals(OverlayState.COLLAPSED,s.getDisplayState());
        assertEquals(InteractionState.IDLE,s.getInteractionState());
    }
}
