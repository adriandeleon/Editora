package com.editora.ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The scope switch at the top of a review ({@link ReviewScope}): one segment per scope, the review's own selected
 * (none for a review of an older turn). Picking a segment asks for that scope's review, which takes this one's place.
 * The ADE's Diff pane holds one too and moves its selection itself ({@link #select}), and shows only the scopes a chat
 * has ({@link #offer}).
 */
final class ReviewScopeBar extends HBox {

    private final Map<ReviewScope, ToggleButton> segments = new EnumMap<>(ReviewScope.class);

    /** The scope shown; a click selects it again before {@code pick} decides (a review replaced, or {@link #select}). */
    private @Nullable ReviewScope current;

    ReviewScopeBar(@Nullable ReviewScope current, Consumer<ReviewScope> pick) {
        this.current = current;
        getStyleClass().addAll("diff-toolbar", "review-scope-bar");
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.padding(UiZoom.spacing(this, 2), 4, 8, 4, 8);
        setAccessibleText(tr("review.scope.bar"));
        ToggleGroup group = new ToggleGroup();
        for (ReviewScope scope : ReviewScope.values()) {
            ToggleButton b = new ToggleButton(scope.label());
            b.getStyleClass().addAll("review-scope-segment", "flat");
            b.setToggleGroup(group);
            b.setSelected(scope == current);
            b.setOnAction(e -> {
                keep(); // the new review shows its own scope; this one stays as it is
                pick.accept(scope);
            });
            segments.put(scope, b);
            getChildren().add(b);
        }
    }

    /** Selects the current scope's segment again (none when null), undoing what a click did to the group. */
    private void keep() {
        segments.forEach((scope, segment) -> segment.setSelected(scope == current));
    }

    /** Makes {@code scope} the one shown (none: null), for a pane that changes its scope in place. */
    void select(@Nullable ReviewScope scope) {
        current = scope;
        keep();
    }

    /**
     * Shows the segments of {@code shown} only, and disables those of {@code shown} that are not in {@code enabled}
     * (a scope that has nothing yet, such as a chat's last turn before its first).
     */
    void offer(java.util.Set<ReviewScope> shown, java.util.Set<ReviewScope> enabled) {
        segments.forEach((scope, segment) -> {
            segment.setVisible(shown.contains(scope));
            segment.setManaged(shown.contains(scope));
            segment.setDisable(!enabled.contains(scope));
        });
    }

    /** The segment for {@code scope}. */
    ToggleButton segment(ReviewScope scope) {
        return Objects.requireNonNull(segments.get(scope));
    }

    /** The selected scope, or null. */
    @Nullable
    ReviewScope selected() {
        for (Map.Entry<ReviewScope, ToggleButton> e : segments.entrySet()) {
            if (e.getValue().isSelected()) {
                return e.getKey();
            }
        }
        return null;
    }
}
