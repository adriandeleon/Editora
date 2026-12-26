package com.editora.ui;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

import com.editora.objective.ObjectiveStores;
import org.jspecify.annotations.Nullable;

/**
 * An IDE window's side of the perspectives (C12, docs/design/ade/objectives.md): its IDE | ADE | Hybrid switch, and the
 * strip of the objective that works in its folder, shown under its toolbar in Hybrid. The strip comes from the ADE
 * window, which holds the objectives and runs their agents, as a plain node: this class names no ADE type, and with the
 * objectives switched off the window has no switch. FX thread.
 */
final class WindowPerspective {

    private final PerspectiveSwitch control;
    private final Pane top;
    private @Nullable Region strip;
    private Runnable closed = () -> {};

    /**
     * @param top what the strip goes to the end of: the column over the editor
     * @param ade shows the ADE window
     * @param hybrid asks for the strip of this window's folder
     */
    WindowPerspective(Pane top, Runnable ade, Runnable hybrid) {
        this.top = top;
        this.control = new PerspectiveSwitch(PerspectiveSwitch.View.IDE, view -> {
            switch (view) {
                case IDE -> hide();
                case ADE -> ade.run();
                case HYBRID -> hybrid.run();
            }
        });
    }

    /** Whether the windows have perspectives: the objectives are switched on. Loads no class of theirs. */
    static boolean enabled() {
        return Boolean.getBoolean(ObjectiveStores.SWITCH); // a constant, put in here when this is compiled
    }

    PerspectiveSwitch control() {
        return control;
    }

    /** Shows {@code next} over the editor; {@code onClosed} runs when it goes, whoever takes it away. */
    void show(Region next, Runnable onClosed) {
        if (next == strip) {
            return;
        }
        hide();
        strip = next;
        closed = onClosed;
        top.getChildren().add(next);
        control.show(PerspectiveSwitch.View.HYBRID);
    }

    /** Back to the IDE alone: the strip goes, and nothing else of the window changes. */
    void hide() {
        Region was = strip;
        if (was == null) {
            return;
        }
        strip = null;
        top.getChildren().remove(was);
        control.show(PerspectiveSwitch.View.IDE);
        Runnable then = closed;
        closed = () -> {};
        then.run();
    }

    /** The strip shown, or null. */
    @Nullable
    Node strip() {
        return strip;
    }
}
