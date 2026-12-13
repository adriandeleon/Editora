package com.editora.ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;

import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The scope switch at the top of a review ({@link ReviewScope}): one segment per scope, the review's own selected
 * (none for a review of an older turn). Picking a segment asks for that scope's review, which takes this one's place.
 * The ADE's Diff pane holds one too and moves its selection itself ({@link #select}), and shows only the scopes a chat
 * has ({@link #offer}).
 *
 * <p>When the segments do not fit its width (the ADE's Diff pane at its 280 px minimum in the split view), the bar
 * shows one menu button instead: the scope shown, with the offered scopes in its menu (Linux re-check 2026-12-10, N3).
 * The segments keep their state meanwhile, so {@link #segment} and {@link #selected} read the same either way.
 */
final class ReviewScopeBar extends HBox {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final Map<ReviewScope, ToggleButton> segments = new EnumMap<>(ReviewScope.class);

    /** The segments, in one row: shown while they fit the bar's width. */
    private final HBox row = new HBox();

    /** What the bar shows when the segments do not fit: the scope shown, the others in its menu. */
    private final MenuButton narrow = new MenuButton();

    private final Consumer<ReviewScope> pick;

    /** The scope shown; a click selects it again before {@code pick} decides (a review replaced, or {@link #select}). */
    private @Nullable ReviewScope current;

    /** Whether {@link #narrow} shows in place of the segments. */
    private boolean compact;

    ReviewScopeBar(@Nullable ReviewScope current, Consumer<ReviewScope> pick) {
        this.current = current;
        this.pick = pick;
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
            b.setOnAction(e -> picked(scope));
            segments.put(scope, b);
            row.getChildren().add(b);
        }
        UiZoom.spacing(row, 2);
        row.setAlignment(Pos.CENTER_LEFT);
        narrow.getStyleClass().addAll("review-scope-segment", "review-scope-menu", "flat");
        narrow.setAccessibleHelp(tr("review.scope.bar"));
        narrow.setVisible(false);
        narrow.setManaged(false);
        getChildren().addAll(row, narrow);
        showCurrent();
    }

    private void picked(ReviewScope scope) {
        keep(); // the new review shows its own scope; this one stays as it is
        pick.accept(scope);
    }

    /** Selects the current scope's segment again (none when null), undoing what a click did to the group. */
    private void keep() {
        segments.forEach((scope, segment) -> segment.setSelected(scope == current));
        showCurrent();
    }

    /** The narrow button says the scope shown (the bar's name when none is). */
    private void showCurrent() {
        ReviewScope now = current;
        narrow.setText(now == null ? tr("review.scope.bar") : now.label());
        narrow.pseudoClassStateChanged(SELECTED, now != null);
        fillMenu();
    }

    /** The narrow button's menu: the scopes offered, the shown one checked, those with nothing yet grayed with why. */
    private void fillMenu() {
        ToggleGroup group = new ToggleGroup();
        narrow.getItems().clear();
        segments.forEach((scope, segment) -> {
            if (!segment.isVisible()) {
                return; // not offered
            }
            RadioMenuItem item = new RadioMenuItem(scope.label());
            item.setToggleGroup(group);
            item.setSelected(scope == current);
            // Only the ADE's Diff pane grays a segment: Last turn and Since review before the chat keeps a change.
            RowReasons.when(item, !segment.isDisable(), "ade.diff.noChanges");
            item.setOnAction(e -> picked(scope));
            narrow.getItems().add(item);
        });
    }

    /**
     * The segments show while they fit the bar's width, else the narrow button does. Decided as the bar is laid out,
     * against the segments' own width, so it goes back to the segments once the bar is wide enough again.
     */
    @Override
    protected void layoutChildren() {
        double width = getWidth();
        boolean tight = width > 0 && width + 0.5 < snappedLeftInset() + snappedRightInset() + row.prefWidth(-1);
        if (tight != compact) {
            compact = tight;
            row.setVisible(!tight);
            row.setManaged(!tight);
            narrow.setVisible(tight);
            narrow.setManaged(tight);
        }
        super.layoutChildren();
    }

    /** Whether the bar shows the narrow button in place of its segments (tests). */
    boolean compact() {
        return compact;
    }

    /** The button shown in place of the segments when they do not fit (tests). */
    MenuButton narrowButton() {
        return narrow;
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
        fillMenu();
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
