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
 */
final class ReviewScopeBar extends HBox {

    private final Map<ReviewScope, ToggleButton> segments = new EnumMap<>(ReviewScope.class);

    ReviewScopeBar(@Nullable ReviewScope current, Consumer<ReviewScope> pick) {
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
                keep(current); // the new review shows its own scope; this one stays as it is
                pick.accept(scope);
            });
            segments.put(scope, b);
            getChildren().add(b);
        }
    }

    /** Selects {@code current}'s segment again (none when null), undoing what a click did to the group. */
    private void keep(@Nullable ReviewScope current) {
        segments.forEach((scope, segment) -> segment.setSelected(scope == current));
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
