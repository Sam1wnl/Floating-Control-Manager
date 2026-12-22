package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.InteractionState;
import com.example.floatingcontrolmanager.model.OverlayState;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ResizeStateTest {
    @Test public void resizingRequiresEditingAndPressing() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed();
        s.beginPress();
        assertFalse(s.beginResize());
        s.finishInteraction();
        s.toggleExpanded();
        s.beginPress();
        assertFalse(s.beginResize());
        s.finishInteraction();
        s.enterEditing();
        assertFalse(s.beginResize());
        s.beginPress();
        assertTrue(s.beginResize());
        assertEquals(InteractionState.RESIZING,s.getInteractionState());
    }
    @Test public void resizeBlocksCompetingOperations() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed(); s.enterEditing(); s.beginPress(); s.beginResize();
        assertFalse(s.beginDrag());
        assertFalse(s.beginSnap());
        assertFalse(s.finishEditing());
        s.finishInteraction();
        assertEquals(OverlayState.EDITING,s.getDisplayState());
        assertEquals(InteractionState.IDLE,s.getInteractionState());
        assertTrue(s.finishEditing());
    }
    @Test public void hideCancelsResizeState() {
        OverlayStateMachine s = new OverlayStateMachine();
        s.showCollapsed(); s.enterEditing(); s.beginPress(); s.beginResize();
        s.hide();
        assertEquals(OverlayState.HIDDEN,s.getDisplayState());
        assertEquals(InteractionState.IDLE,s.getInteractionState());
    }
}
