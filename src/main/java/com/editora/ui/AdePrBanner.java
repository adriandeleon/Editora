package com.editora.ui;

import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.github.ChecksParser;
import com.editora.github.PrViewParser;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The thin banner over the ADE transcript while the shown chat has a pull request (item 15 of
 * docs/ade-ux-comparison-2026-12.md; docs/ade-side-panes.md, "The banner"): its number, state and checks, with Fix
 * checks when a check failed and a button that shows the PR pane. Fix checks only drafts: the prompt goes in the
 * composer, and the user sends it. Hidden when the chat has no pull request. FX thread.
 */
final class AdePrBanner extends HBox {

    private final Label glyph = new Label();
    private final Label line = new Label();
    private final Button fix = new Button(tr("ade.pr.fix"));
    private final Button pane = new Button(tr("ade.pr.showPane"));
    private @Nullable Runnable unlisten;
    /** Whether Auto-fix is on for a chat, by id: the line then says so, and so does Fix checks' tip. */
    private final java.util.function.Predicate<String> autofixOn;

    private AdePrWatch.Snapshot shown = AdePrWatch.Snapshot.NONE;

    /** {@code fixChecks} drafts the Fix checks prompt; {@code showPane} shows the PR pane. */
    AdePrBanner(Runnable fixChecks, Runnable showPane) {
        this(fixChecks, showPane, id -> false);
    }

    /** As above; {@code autofixOn} says whether Auto-fix is on for a chat, by id. */
    AdePrBanner(Runnable fixChecks, Runnable showPane, java.util.function.Predicate<String> autofixOn) {
        this.autofixOn = autofixOn;
        getStyleClass().add("ade-pr-banner");
        setAccessibleRole(AccessibleRole.PARENT);
        glyph.getStyleClass().add("ade-pr-banner-glyph");
        glyph.setMinWidth(Label.USE_PREF_SIZE);
        line.getStyleClass().add("ade-pr-banner-line");
        line.setMinWidth(0);
        line.setFocusTraversable(true); // reachable, so a screen reader reads it
        line.setAccessibleRole(AccessibleRole.TEXT);
        HBox.setHgrow(line, Priority.ALWAYS);
        line.setMaxWidth(Double.MAX_VALUE);
        fix.getStyleClass().add("flat");
        fix.setMinWidth(Button.USE_PREF_SIZE); // the line shrinks, never the buttons
        ControlNames.tip(fix, tr("ade.pr.fix.tip"));
        fix.setAccessibleText(tr("ade.pr.fix.tip"));
        fix.setOnAction(e -> fixChecks.run());
        pane.getStyleClass().add("flat");
        pane.setMinWidth(Button.USE_PREF_SIZE);
        ControlNames.tip(pane, tr("ade.pr.showPane.tip"));
        pane.setAccessibleText(tr("ade.pr.showPane.tip"));
        pane.setOnAction(e -> showPane.run());
        getChildren().addAll(glyph, line, fix, pane);
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 8);
        UiZoom.padding(this, 4, 12, 4, 12);
        show(AdePrWatch.Snapshot.NONE);
    }

    /** Shows what {@code watch} knows, now and as it changes, until {@link #dispose}. */
    void listen(AdePrWatch watch) {
        dispose();
        unlisten = watch.listen(this::show);
    }

    void dispose() {
        Runnable stop = unlisten;
        unlisten = null;
        if (stop != null) {
            stop.run();
        }
    }

    /** The line the banner says (tests). */
    String text() {
        return line.getText();
    }

    /** Whether Fix checks is offered (tests). */
    boolean fixOffered() {
        return fix.isVisible();
    }

    Button fixButton() {
        return fix;
    }

    /** Draws the last snapshot again: Auto-fix's switch changed. */
    void refresh() {
        show(shown);
    }

    private void show(AdePrWatch.Snapshot s) {
        shown = s;
        PrViewParser.PrDetail pr = s.status().pr();
        boolean on = pr != null;
        setVisible(on);
        setManaged(on);
        getStyleClass().removeIf(c -> c.startsWith("ade-pr-banner-") && !c.equals("ade-pr-banner-glyph"));
        if (pr == null) {
            line.setText("");
            return;
        }
        ChecksParser.Overall overall = s.status().summary().overall();
        String kind = AdePr.merged(pr)
                ? "merged"
                : !AdePr.open(pr) ? "closed" : overall.name().toLowerCase(Locale.ROOT);
        getStyleClass().add("ade-pr-banner-" + kind);
        glyph.setText(glyphOf(kind));
        String text = AdePr.bannerLine(s.forge(), s.status());
        com.editora.session.SessionRecord rec = s.record();
        boolean fixing = rec != null && AdePr.open(pr) && autofixOn.test(rec.id());
        if (fixing) {
            text = tr("ade.pr.banner.checks", text, tr("ade.autofix.banner"));
        }
        line.setText(text);
        line.setAccessibleText(text);
        String fixTip = tr(fixing ? "ade.pr.fix.tipAutofix" : "ade.pr.fix.tip");
        ControlNames.tip(fix, fixTip);
        fix.setAccessibleText(fixTip);
        boolean failing = AdePr.open(pr) && !s.status().failing().isEmpty();
        fix.setVisible(failing);
        fix.setManaged(failing);
    }

    /** The banner's glyph for its kind (a style-class suffix: merged, closed, fail, pass, pending, none). */
    static String glyphOf(String kind) {
        return switch (kind) {
            case "merged" -> "⇄";
            case "closed" -> "⊘";
            case "fail" -> "✗";
            case "pass" -> "✓";
            case "pending" -> "○";
            default -> "●";
        };
    }
}
