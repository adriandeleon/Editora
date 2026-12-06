package com.editora.editor;

import javafx.animation.PauseTransition;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

/**
 * Language-server touches on a buffer's surface outside completion: the diagnostic tooltip over a squiggle, the
 * caret-idle document-highlight request, and the auto-import request after a paste.
 */
final class BufferLspAssists {

    private final EditorBuffer b;

    BufferLspAssists(EditorBuffer b) {
        this.b = b;
    }

    private javafx.scene.control.@Nullable Tooltip lspTooltip;
    /** Message currently shown by {@link #lspTooltip} — skips a re-{@code show()} (flicker) on each move. */
    private @Nullable String lspTooltipText;

    /** Injects the document-highlight request (the coordinator asks the server and pushes spans back);
     *  null disables the caret-idle trigger entirely. */
    void setOccurrenceRequester(Runnable requester) {
        this.occurrenceRequester = requester;
    }

    /** Fired ~300 ms after the caret comes to rest while LSP-active; null = feature off. */
    private @Nullable Runnable occurrenceRequester;

    /** Debounces the caret-rest trigger for document highlight (#675) — one per buffer, both views. */
    private final PauseTransition occurrenceIdle = new PauseTransition(Duration.millis(300));

    /**
     * Caret-idle trigger for document highlight: any caret move clears the wash at once (the old spans
     * are for the old symbol — leaving them paints the wrong word) and re-arms the 300 ms idle timer;
     * on rest, the injected requester asks the server. Three field checks per caret move when off.
     */
    void installOccurrenceTrigger(CodeArea a) {
        a.caretPositionProperty().addListener((o, ov, nv) -> {
            if (occurrenceRequester == null || !b.lspActive || b.largeFile) {
                return;
            }
            b.clearOccurrenceSpans();
            occurrenceIdle.setOnFinished(ev -> {
                if (occurrenceRequester != null && b.lspActive && a.isFocused()) {
                    occurrenceRequester.run();
                }
            });
            occurrenceIdle.playFromStart();
        });
    }

    private EditorBuffer.@Nullable LspPasteImportsRequester lspPasteImportsRequester;
    /** Master gate for paste auto-import ({@code Settings.lspPasteImports}), pushed from the controller. */
    private boolean lspPasteImportsEnabled = true;

    void setLspPasteImportsRequester(EditorBuffer.LspPasteImportsRequester requester) {
        this.lspPasteImportsRequester = requester;
    }

    void setLspPasteImportsEnabled(boolean enabled) {
        this.lspPasteImportsEnabled = enabled;
    }

    /**
     * After a paste inserted {@code [start..end)} (absolute offsets), asks the language server for the
     * imports the pasted code needs (#742). No-op unless the feature is on, a requester is wired, the
     * buffer is an editable, non-narrowed LSP buffer (a narrowed buffer's coordinates are region-relative
     * — the same reason LSP sync is suspended there), and the span is non-empty.
     *
     * <p>The pending didChange is flushed FIRST ({@link EditorBuffer#sendLspChange}) so the server computes against
     * the post-paste document — JSON-RPC preserves order, the {@code requestLspCompletion} idiom. The
     * {@code stillValid} supplier the requester must consult before applying: an edit before or inside the pasted
     * text since drops the answer, never applied to text it wasn't computed for, while typing after it does not,
     * so a paste followed by Enter keeps its imports. The answer's edit then lands above the
     * paste, in text that has not changed.
     */
    void requestLspPasteImports(int start, int end) {
        if (!lspPasteImportsEnabled
                || lspPasteImportsRequester == null
                || !b.lspActive
                || b.isNarrowed()
                || !b.isEditable()
                || end <= start
                || end > b.area.getLength()) {
            return;
        }
        b.sendLspChange();
        long version = b.docVersion;
        String pasted = b.area.getText(start, end);
        boolean[] touched = {false};
        var watch = b.area.plainTextChanges().subscribe(c -> {
            if (c.getPosition() < end) {
                touched[0] = true; // before or inside the pasted text: its lines moved, or it changed
            }
        });
        var stop = new PauseTransition(Duration.seconds(30));
        stop.setOnFinished(e -> {
            watch.unsubscribe();
            touched[0] = true; // no longer watched: only an unchanged document still takes the answer
        });
        stop.play();
        var s = b.area.offsetToPosition(start, TwoDimensional.Bias.Forward);
        var e = b.area.offsetToPosition(end, TwoDimensional.Bias.Backward);
        lspPasteImportsRequester.request(
                s.getMajor(),
                s.getMinor(),
                e.getMajor(),
                e.getMinor(),
                pasted,
                () -> b.docVersion == version || !touched[0]);
    }

    /** How long the problem tooltip stays after the pointer leaves the squiggle, so it can reach the tooltip's links. */
    static final double TOOLTIP_LINGER_MILLIS = 350;

    private final PauseTransition tooltipLinger = new PauseTransition(Duration.millis(TOOLTIP_LINGER_MILLIS));
    /** Where the problem under the pointer is: the tooltip's AI links put the caret there first. */
    private int tooltipOffset = -1;

    /**
     * Shows the LSP diagnostic message(s) in a tooltip when hovering a squiggled span. While AI actions are available
     * it also has Fix with AI and Explain links; it then lingers briefly when the pointer leaves the squiggle, and
     * stays while the pointer is on it, so the links can be clicked.
     */
    void installLspHover(CodeArea a) {
        tooltipLinger.setOnFinished(e -> {
            if (lspTooltip != null && !tooltipHovered()) {
                hideTooltip();
            }
        });
        a.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            if (!b.diagnosticsShown() // a server's problems, or a plugin's (plugin API level 2)
                    || b.lspOverlay == null
                    || b.lspOverlay.diagnostics().isEmpty()) {
                hideTooltip();
                return;
            }
            try {
                var hit = a.hit(e.getX(), e.getY());
                var pos = a.offsetToPosition(hit.getInsertionIndex(), TwoDimensional.Bias.Forward);
                var hits = b.lspOverlay.at(pos.getMajor(), pos.getMinor());
                if (hits.isEmpty()) {
                    hideTooltipSoon();
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (var d : hits) {
                    if (sb.length() > 0) {
                        sb.append('\n');
                    }
                    String origin = d.origin();
                    sb.append(d.message());
                    if (!origin.isEmpty()) {
                        sb.append("  (").append(origin).append(')');
                    }
                }
                String text = sb.toString();
                boolean ai = aiLinksWanted();
                String key = ai + text;
                tooltipLinger.stop();
                // Already showing this exact message → don't re-show; re-showing on every MOUSE_MOVED
                // re-positions the popup to the cursor each pixel, which reads as flicker.
                if (lspTooltip != null && lspTooltip.isShowing() && key.equals(lspTooltipText)) {
                    return;
                }
                if (lspTooltip == null) {
                    lspTooltip = ControlNames.tooltip();
                    lspTooltip.getStyleClass().add("lsp-diagnostic-tooltip");
                    lspTooltip.setWrapText(true);
                    lspTooltip.setMaxWidth(UiZoom.px(480));
                    lspTooltip.setContentDisplay(javafx.scene.control.ContentDisplay.BOTTOM);
                    lspTooltip.setOnShown(shown -> {
                        var scene = lspTooltip == null ? null : lspTooltip.getScene();
                        if (scene != null) {
                            scene.getRoot().setOnMouseExited(left -> hideTooltipSoon());
                        }
                    });
                }
                tooltipOffset = hit.getInsertionIndex();
                lspTooltip.setText(text);
                lspTooltip.setGraphic(ai ? aiLinks(a) : null);
                lspTooltipText = key;
                lspTooltip.show(a, e.getScreenX() + 12, e.getScreenY() + 16);
            } catch (RuntimeException ignored) {
                // viewport mid-layout / hit miss — ignore
            }
        });
        a.addEventHandler(MouseEvent.MOUSE_EXITED, e -> hideTooltipSoon());
    }

    /** Whether the problem tooltip offers its AI links: AI actions on and reachable (the selection bar's gate). */
    private boolean aiLinksWanted() {
        return b.selectionBars.aiActionsEnabled;
    }

    /** Fix with AI (in an editable buffer) and Explain: each puts the caret on the problem, then runs its command. */
    private javafx.scene.Node aiLinks(CodeArea a) {
        javafx.scene.layout.HBox links = new javafx.scene.layout.HBox();
        UiZoom.spacing(links, 10);
        links.getStyleClass().add("lsp-diagnostic-ai-links");
        if (b.isEditable()) {
            links.getChildren().add(aiLink(a, "lsp.hover.fixWithAi", "ai.fixSelection"));
        }
        links.getChildren().add(aiLink(a, "lsp.hover.explainWithAi", "ai.explainError"));
        return links;
    }

    private javafx.scene.control.Hyperlink aiLink(CodeArea a, String labelKey, String commandId) {
        javafx.scene.control.Hyperlink link =
                new javafx.scene.control.Hyperlink(com.editora.i18n.Messages.tr(labelKey), MenuIcons.ai());
        link.setFocusTraversable(false);
        link.setOnAction(e -> {
            int at = tooltipOffset;
            hideTooltip();
            if (at >= 0 && at <= a.getLength()) {
                a.moveTo(at); // no selection: the action takes the problem under the caret
            }
            b.requestAiCommand(commandId);
        });
        return link;
    }

    private boolean tooltipHovered() {
        var scene = lspTooltip == null ? null : lspTooltip.getScene();
        return scene != null && scene.getRoot().isHover();
    }

    /** Hides the tooltip now when it has no links to reach, else after {@link #TOOLTIP_LINGER_MILLIS}. */
    private void hideTooltipSoon() {
        if (lspTooltip == null || !lspTooltip.isShowing()) {
            lspTooltipText = null;
            return;
        }
        if (lspTooltip.getGraphic() == null) {
            hideTooltip();
        } else {
            tooltipLinger.playFromStart();
        }
    }

    private void hideTooltip() {
        tooltipLinger.stop();
        if (lspTooltip != null) {
            lspTooltip.hide();
        }
        lspTooltipText = null;
    }

    // --- Debugger editor surfaces: inline values + hover value tooltip --------------------------
}
