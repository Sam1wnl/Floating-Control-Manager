package com.example.floatingcontrolmanager.overlay;

import com.example.floatingcontrolmanager.model.InteractionState;
import com.example.floatingcontrolmanager.model.OverlayState;

/** Android APIに依存しない状態遷移。UIを直接変更しない。 */
public final class OverlayStateMachine {
    private OverlayState displayState = OverlayState.HIDDEN;
    private InteractionState interactionState = InteractionState.IDLE;

    public OverlayState getDisplayState() { return displayState; }
    public InteractionState getInteractionState() { return interactionState; }

    public boolean showCollapsed() {
        if (displayState != OverlayState.HIDDEN) return false;
        displayState = OverlayState.COLLAPSED;
        return true;
    }

    public boolean toggleExpanded() {
        if (interactionState != InteractionState.IDLE) return false;
        if (displayState == OverlayState.COLLAPSED) displayState = OverlayState.EXPANDED;
        else if (displayState == OverlayState.EXPANDED) displayState = OverlayState.COLLAPSED;
        else return false;
        return true;
    }

    public boolean enterEditing() {
        // 長押し成立時はまだ指が押下中。入力の終了まではPRESSINGを維持する。
        if (interactionState != InteractionState.IDLE
                && interactionState != InteractionState.PRESSING) return false;
        if (displayState != OverlayState.COLLAPSED && displayState != OverlayState.EXPANDED) return false;
        displayState = OverlayState.EDITING;
        return true;
    }

    public boolean finishEditing() {
        if (displayState != OverlayState.EDITING || interactionState != InteractionState.IDLE) return false;
        displayState = OverlayState.EXPANDED;
        return true;
    }

    public boolean beginPress() {
        if (displayState == OverlayState.HIDDEN || interactionState != InteractionState.IDLE) return false;
        interactionState = InteractionState.PRESSING;
        return true;
    }

    public boolean beginDrag() {
        if (displayState == OverlayState.HIDDEN || interactionState != InteractionState.PRESSING) return false;
        interactionState = InteractionState.DRAGGING;
        return true;
    }

    public boolean beginResize() {
        if (displayState != OverlayState.EDITING || interactionState != InteractionState.PRESSING) return false;
        interactionState = InteractionState.RESIZING;
        return true;
    }

    public boolean beginSnap() {
        if (displayState == OverlayState.HIDDEN || interactionState != InteractionState.IDLE) return false;
        interactionState = InteractionState.SNAPPING;
        return true;
    }

    public void finishInteraction() { interactionState = InteractionState.IDLE; }

    /** 全設定初期化。表示中のみ縮小へ戻す。 */
    public boolean resetCollapsed() {
        if (displayState == OverlayState.HIDDEN) return false;
        finishInteraction();
        displayState = OverlayState.COLLAPSED;
        return true;
    }

    public void hide() {
        finishInteraction();
        displayState = OverlayState.HIDDEN;
    }
}
