package com.editora.ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import com.editora.editor.ControlNames;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The IDE | ADE | Hybrid switch in a window's title bar (C12, docs/design/ade/objectives.md): the side on is the view
 * the window shows, a press goes to another. It only shows windows: nothing is restarted, closed or discarded. Names
 * no ADE type, since an IDE window shows it too (AdeClassesNotLoadedTest).
 */
public final class PerspectiveSwitch extends HBox {

    /** The three views: an IDE window, the ADE window, an IDE window with its objective's strip. */
    public enum View {
        IDE,
        ADE,
        HYBRID;

        private String key() {
            return "perspective." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final Map<View, ToggleButton> sides = new EnumMap<>(View.class);
    private View shown;

    /** The switch of a window that shows {@code shown}; {@code go} hears a press of another side. */
    public PerspectiveSwitch(View shown, Consumer<View> go) {
        this.shown = shown;
        getStyleClass().add("perspective-switch");
        setAlignment(Pos.CENTER);
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("perspective.accessible"));
        setMinWidth(Region.USE_PREF_SIZE);
        setMaxHeight(Region.USE_PREF_SIZE);
        for (View v : View.values()) {
            ToggleButton side = new ToggleButton(tr(v.key()));
            side.getStyleClass().addAll("flat", "perspective-side");
            side.setMinWidth(Region.USE_PREF_SIZE);
            side.setFocusTraversable(false); // its commands, their menu rows and the palette reach it (KBD-15)
            side.setAccessibleText(tr(v.key() + ".tip"));
            ControlNames.tip(side, tr(v.key() + ".tip"));
            side.setOnAction(e -> {
                View was = this.shown;
                show(was); // what the window shows says which side is on, not the press
                if (v != was) {
                    go.accept(v);
                }
            });
            sides.put(v, side);
            getChildren().add(side);
        }
        show(shown);
    }

    /** Turns side {@code view} on. */
    public void show(View view) {
        shown = view;
        sides.forEach((v, side) -> side.setSelected(v == view));
    }

    /** The side that is on. */
    public View shown() {
        return shown;
    }

    /** Says why there is nothing to show in Hybrid now, in its tooltip; null when there is. */
    public void hybridUnavailable(@Nullable String why) {
        ToggleButton side = side(View.HYBRID);
        String tip = why == null ? tr("perspective.hybrid.tip") : tr("perspective.hybrid.tip") + "\n" + why;
        side.getStyleClass().remove("unavailable");
        if (why != null) {
            side.getStyleClass().add("unavailable");
        }
        if (!tip.equals(side.getAccessibleText())) {
            side.setAccessibleText(tip);
            ControlNames.tip(side, tip);
        }
    }

    /** Side {@code view}'s button (tests press it). */
    public ToggleButton side(View view) {
        return java.util.Objects.requireNonNull(sides.get(view));
    }
}
