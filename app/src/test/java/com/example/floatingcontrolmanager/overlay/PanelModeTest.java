package com.example.floatingcontrolmanager.overlay;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PanelModeTest {
    @Test public void singleTapTogglesNormalStates() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        assertTrue(s.toggleExpanded());
        assertEquals(OverlayState.EXPANDED, s.getDisplayState());
        assertTrue(s.toggleExpanded());
        assertEquals(OverlayState.COLLAPSED, s.getDisplayState());
    }
    @Test public void longPressWhilePressingEntersEditing() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        assertTrue(s.beginPress());
        assertTrue(s.enterEditing());
        assertEquals(OverlayState.EDITING, s.getDisplayState());
        assertEquals(InteractionState.PRESSING, s.getInteractionState());
        s.finishInteraction();
        assertTrue(s.finishEditing());
        assertEquals(OverlayState.EXPANDED, s.getDisplayState());
    }
    @Test public void expandedHeaderLongPressEntersEditing() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.toggleExpanded();
        s.beginPress();
        assertTrue(s.enterEditing());
        s.finishInteraction();
        assertFalse(s.toggleExpanded());
        assertTrue(s.finishEditing());
        assertTrue(s.toggleExpanded());
    }
    @Test public void editingCanDragButCannotToggle() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.enterEditing();
        assertFalse(s.toggleExpanded());
        assertTrue(s.beginPress());
        assertTrue(s.beginDrag());
        assertFalse(s.finishEditing());
        s.finishInteraction();
        assertTrue(s.finishEditing());
    }
    @Test public void draggingCannotEnterEditing() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.beginPress();
        s.beginDrag();
        assertFalse(s.enterEditing());
        assertEquals(OverlayState.COLLAPSED, s.getDisplayState());
    }
    @Test public void snappingCannotEnterEditingWithoutCancellation() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.beginSnap();
        assertFalse(s.enterEditing());
        s.finishInteraction();
        assertTrue(s.enterEditing());
    }
    @Test public void hideFromEditingClearsInteraction() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.beginPress();
        s.enterEditing();
        s.hide();
        assertEquals(OverlayState.HIDDEN, s.getDisplayState());
        assertEquals(InteractionState.IDLE, s.getInteractionState());
        assertFalse(s.finishEditing());
    }
}
