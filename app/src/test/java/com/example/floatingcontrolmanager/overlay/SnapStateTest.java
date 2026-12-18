package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.InteractionState;
import com.example.floatingcontrolmanager.model.OverlayState;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SnapStateTest {
    @Test public void dragMustFinishBeforeSnap() {
        OverlayStateMachine state = new OverlayStateMachine();
        state.showCollapsed();
        assertTrue(state.beginPress());
        assertTrue(state.beginDrag());
        assertFalse(state.beginSnap());
        state.finishInteraction();
        assertTrue(state.beginSnap());
        assertEquals(InteractionState.SNAPPING, state.getInteractionState());
        state.finishInteraction();
        assertEquals(InteractionState.IDLE, state.getInteractionState());
    }

    @Test public void newPressAfterSnapCancellationCanDrag() {
        OverlayStateMachine state = new OverlayStateMachine();
        state.showCollapsed();
        assertTrue(state.beginSnap());
        assertFalse(state.beginPress());
        state.finishInteraction();
        assertTrue(state.beginPress());
        assertTrue(state.beginDrag());
        assertEquals(InteractionState.DRAGGING, state.getInteractionState());
        assertEquals(OverlayState.COLLAPSED, state.getDisplayState());
    }

    @Test public void hiddenStateCannotSnap() {
        OverlayStateMachine state = new OverlayStateMachine();
        assertFalse(state.beginSnap());
        state.showCollapsed();
        state.beginSnap();
        state.hide();
        assertFalse(state.beginSnap());
        assertEquals(InteractionState.IDLE, state.getInteractionState());
    }
}
