package com.editora.ui;

import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.editor.markdown.MathImages;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A long text in the ADE transcript, folded to its start with a link that shows the rest and one that folds it again
 * (ADE UI/UX review 2026-12-11, C1, C3, C13 and C26): a prompt, a plan, a subagent's report or its messages. Folded,
 * only the start is put in a node, so a 200,000-character prompt costs a screenful. Markdown is parsed off the FX
 * thread ({@link #PARSE_SITE}) and shown as plain text until its render lands; a Markdown fold is cut where a block
 * ends, never inside a code fence or a list item's line. FX thread.
 */
final class AdeFoldedText extends VBox {

    /** Name the Markdown parses are heard by, off the FX thread (PERF-01, Pauta 6.2.0). */
    static final String PARSE_SITE = "AdeFoldedText.parse";

    /** The words of one kind of folded text: what its links say. */
    record Words(String showKey, String foldKey) {
        /** A prompt (C1). */
        static final Words PROMPT = new Words("ade.fold.prompt.show", "ade.fold.prompt.fold");
        /** A plan (C26). */
        static final Words PLAN = new Words("ade.planCard.showWhole", "ade.fold.plan.fold");
        /** A subagent's report (C3). */
        static final Words REPORT = new Words("ade.fold.report.show", "ade.fold.report.fold");
        /** A subagent's messages (C13). */
        static final Words MESSAGES = new Words("ade.fold.messages.show", "ade.fold.messages.fold");
    }

    private final String text;
    private final boolean markdown;
    private final int maxLines;
    private final int maxChars;
    private final Words words;
    private final @Nullable Consumer<String> onLink;
    private final String plainStyle;
    private final StackPane holder = new StackPane();
    private final int lines;
    private final boolean folds;
    private boolean whole;
    /** Renders landed (tests). */
    private int renders;

    /**
     * {@code text}, folded past {@code maxLines} lines or {@code maxChars} characters; Markdown when {@code markdown}
     * (its links open with {@code onLink}), else plain text in a label styled {@code plainStyle}. {@code holderStyles}
     * style the box the text is shown in.
     */
    AdeFoldedText(
            String text,
            boolean markdown,
            int maxLines,
            int maxChars,
            Words words,
            @Nullable Consumer<String> onLink,
            String plainStyle,
            String... holderStyles) {
        this.text = text;
        this.markdown = markdown;
        this.maxLines = maxLines;
        this.maxChars = maxChars;
        this.words = words;
        this.onLink = onLink;
        this.plainStyle = plainStyle;
        this.lines = lines(text);
        this.folds = folds(text, maxLines, maxChars);
        getStyleClass().add("ade-folded-text");
        UiZoom.spacing(this, 4);
        holder.getStyleClass().addAll(holderStyles);
        setMinWidth(0);
        holder.setMinWidth(0);
        show();
    }

    /** Whether the whole text shows: it is short, or its fold was opened. */
    boolean wholeShown() {
        return whole || !folds;
    }

    /** Whether the text is long enough to fold. */
    boolean folds() {
        return folds;
    }

    /** Shows the whole text, as its link does. */
    void showWhole() {
        if (folds && !whole) {
            whole = true;
            show();
            onToggle.accept(true);
        }
    }

    /** Folds the text again, as its link does. */
    void fold() {
        if (folds && whole) {
            whole = false;
            show();
            onToggle.accept(false);
        }
    }

    /**
     * Shows it whole from the start ({@code whole}), as it was when its node was let go, and tells {@code onToggle}
     * each time it is opened (true) or folded (false) from now on. Returns this.
     */
    AdeFoldedText remembered(boolean whole, Consumer<Boolean> onToggle) {
        this.onToggle = onToggle;
        if (whole && folds && !this.whole) {
            this.whole = true;
            show();
        }
        return this;
    }

    private Consumer<Boolean> onToggle = open -> {};

    /** The text the node shows now: the start while folded, else all of it (tests). */
    String shownText() {
        return wholeShown() ? text : cut(text, maxLines, maxChars, markdown);
    }

    /** The link that opens or folds the text, or null for a short one (tests). */
    @Nullable
    PressableLabel toggle() {
        return getChildren().size() > 1 && getChildren().get(1) instanceof PressableLabel l ? l : null;
    }

    /** Markdown renders landed (tests). */
    int renders() {
        return renders;
    }

    private void show() {
        String shown = shownText();
        Label plain = new Label(shown);
        plain.setWrapText(true);
        plain.setMinWidth(0);
        plain.getStyleClass().add(plainStyle);
        holder.getChildren().setAll(plain);
        StackPane.setAlignment(plain, Pos.TOP_LEFT);
        getChildren().setAll(holder);
        if (folds) {
            PressableLabel link = new PressableLabel(whole ? this::fold : this::showWhole);
            link.setText(whole ? tr(words.foldKey()) : tr(words.showKey(), lines));
            link.setAccessibleText(link.getText());
            link.getStyleClass().addAll("agent-tool-location", "ade-fold-link");
            getChildren().add(link);
        }
        if (!markdown || shown.isBlank()) {
            return;
        }
        boolean math = MathImages.isEnabled();
        Consumer<String> links = onLink;
        OffFx.then(PARSE_SITE, () -> parsed(shown, math), answer -> {
            org.commonmark.node.Node doc = answer.value();
            if (doc == null
                    || holder.getChildren().isEmpty()
                    || holder.getChildren().getFirst() != plain) {
                return; // could not parse: the text stays; or folded or opened meanwhile
            }
            try {
                Node rendered = MarkdownRenderer.renderDocument(
                        doc, null, links, MarkdownRenderer.ImagePolicy.DATA_ONLY, null, false);
                holder.getChildren().setAll(rendered);
                StackPane.setAlignment(rendered, Pos.TOP_LEFT);
                renders++;
            } catch (RuntimeException ex) {
                // the plain text stays
            }
        });
    }

    private static org.commonmark.node.@Nullable Node parsed(String md, boolean math) {
        BlockingSites.enter(PARSE_SITE);
        try {
            return MarkdownRenderer.parseForRender(md, math);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // --- pure ---------------------------------------------------------------------------------------

    /** Lines in {@code s}: 0 for an empty one. Pure. */
    static int lines(String s) {
        if (s.isEmpty()) {
            return 0;
        }
        int n = 1;
        for (int i = s.indexOf('\n'); i >= 0; i = s.indexOf('\n', i + 1)) {
            n++;
        }
        return n;
    }

    /** Whether {@code s} is past {@code maxLines} lines or {@code maxChars} characters. Pure. */
    static boolean folds(String s, int maxLines, int maxChars) {
        if (s.length() > maxChars) {
            return true;
        }
        int n = 1;
        for (int i = s.indexOf('\n'); i >= 0; i = s.indexOf('\n', i + 1)) {
            if (++n > maxLines) {
                return true;
            }
        }
        return false;
    }

    /**
     * The start of {@code s} a fold shows: its first {@code maxLines} lines and at most {@code maxChars} characters.
     * Plain text is cut at a line break, else a space, when one is in the second half. Markdown is cut where a block
     * ends (a blank line, or before a heading, a list item, a quote or a fence) outside a code fence, when one is in the
     * second half; else at the limit, and a fence left open is closed. Pure.
     */
    static String cut(String s, int maxLines, int maxChars, boolean markdown) {
        int end = s.length();
        int at = -1;
        for (int n = 0; n < maxLines; n++) {
            at = s.indexOf('\n', at + 1);
            if (at < 0) {
                break;
            }
        }
        if (at >= 0) {
            end = at;
        }
        end = Math.min(end, maxChars);
        if (end >= s.length()) {
            return s;
        }
        if (!markdown) {
            int nl = s.lastIndexOf('\n', end);
            int sp = s.lastIndexOf(' ', end);
            int cutAt = nl > end / 2 ? nl : sp > end / 2 ? sp : end;
            return s.substring(0, cutAt).stripTrailing();
        }
        String fence = null; // the open fence's marker, or null outside one
        int best = -1;
        boolean prevBlank = false;
        boolean afterFence = false;
        int lineStart = 0;
        while (lineStart < end) {
            int nl = s.indexOf('\n', lineStart);
            int lineEnd = nl < 0 ? s.length() : nl;
            String line = s.substring(lineStart, lineEnd);
            String t = line.strip();
            if (lineStart > 0 && fence == null && (t.isEmpty() || prevBlank || afterFence || startsBlock(t))) {
                best = lineStart - 1; // the line break before this line
            }
            String marker = t.startsWith("```") ? "```" : t.startsWith("~~~") ? "~~~" : null;
            afterFence = false;
            if (marker != null) {
                if (fence == null) {
                    fence = marker;
                } else if (marker.equals(fence)) {
                    fence = null;
                    afterFence = true;
                }
            }
            prevBlank = t.isEmpty();
            if (nl < 0) {
                break;
            }
            lineStart = nl + 1;
        }
        if (best > end / 2) {
            return s.substring(0, best).stripTrailing();
        }
        // No block ends in the second half: cut at the limit, on a line break, and close a fence it leaves open.
        int nl = s.lastIndexOf('\n', end);
        int cutAt = nl > 0 ? nl : end;
        String head = s.substring(0, cutAt).stripTrailing();
        return openFence(head) != null ? head + "\n" + openFence(head) : head;
    }

    /** Whether a line (stripped) starts a block of its own: a heading, a list item, a quote, a fence or a rule. */
    private static boolean startsBlock(String t) {
        if (t.startsWith("#") || t.startsWith(">") || t.startsWith("```") || t.startsWith("~~~")) {
            return true;
        }
        if (t.length() > 1 && (t.charAt(0) == '-' || t.charAt(0) == '*' || t.charAt(0) == '+') && t.charAt(1) == ' ') {
            return true;
        }
        int i = 0;
        while (i < t.length() && Character.isDigit(t.charAt(i))) {
            i++;
        }
        return i > 0 && i + 1 < t.length() && (t.charAt(i) == '.' || t.charAt(i) == ')') && t.charAt(i + 1) == ' ';
    }

    /** The marker of a code fence {@code md} leaves open, or null when it closes every one. */
    private static @Nullable String openFence(String md) {
        String fence = null;
        for (String line : md.split("\n", -1)) {
            String t = line.strip();
            String marker = t.startsWith("```") ? "```" : t.startsWith("~~~") ? "~~~" : null;
            if (marker != null) {
                fence = fence == null ? marker : marker.equals(fence) ? null : fence;
            }
        }
        return fence;
    }
}
