package com.editora.editor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import com.editora.editops.LineEndings;
import com.editora.editops.TextFingerprint;
import com.editora.recovery.UndoSteps;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.ReadOnlyStyledDocument;
import org.fxmisc.richtext.model.ReadOnlyStyledDocumentBuilder;
import org.fxmisc.richtext.model.StyledSegment;
import org.jspecify.annotations.Nullable;

/**
 * A loaded file's text made ready for the one RichTextFX insertion a load needs: the LF-normalised text, the
 * line ending the file used, and — when prepared ahead — the immutable styled document itself.
 *
 * <p>Splitting a large text into paragraphs is most of what {@code replaceText} costs (two thirds of the
 * FX-thread time of a 49 MB open), and it touches no scene-graph state: the result is an immutable value
 * built from the text, the area's segment operations and its initial styles, all of which are final. So
 * {@link #prepare} may run on the thread that read the file, leaving only the document swap for the FX thread.
 *
 * @param text the document text, never holding a {@code \r}
 * @param lineEnding the {@link LineEndings} label of the file's dominant line ending
 * @param mixedLineEndings whether the file used more than one kind of line ending
 * @param document the prepared paragraphs, or null to let the area split {@link #text} itself
 * @param textFingerprint the {@link TextFingerprint} of {@link #text}, or null when not computed ahead; the
 *     saved baseline keeps it once the buffer is edited, and computes it then if it was not supplied
 * @param undo the undo steps kept for exactly this text, or null
 */
public record InitialDocument(
        String text,
        String lineEnding,
        boolean mixedLineEndings,
        @Nullable ReadOnlyStyledDocument<Collection<String>, String, Collection<String>> document,
        @Nullable String textFingerprint,
        @Nullable UndoSteps undo) {

    /** A paragraph wider than this is installed as several style segments (see {@link #segmented}). */
    static final int LONG_LINE_SEGMENT_CHARS = 4 * 1024;

    /** Whether {@code node} is one piece of a long line laid out in pieces (see {@link LongLineCulling}). */
    static boolean isLongLineSegment(javafx.scene.Node node) {
        var classes = node.getStyleClass();
        return classes.contains("long-line-segment-a") || classes.contains("long-line-segment-b");
    }

    private static final Collection<String> LONG_LINE_SEGMENT_A = List.of("long-line-segment-a");
    private static final Collection<String> LONG_LINE_SEGMENT_B = List.of("long-line-segment-b");

    /** A load without its fingerprint computed ahead. */
    public InitialDocument(
            String text,
            String lineEnding,
            boolean mixedLineEndings,
            @Nullable ReadOnlyStyledDocument<Collection<String>, String, Collection<String>> document) {
        this(text, lineEnding, mixedLineEndings, document, null, null);
    }

    /** This load with its text's fingerprint computed — on the read worker, where this is meant to be called. */
    public InitialDocument fingerprinted() {
        return textFingerprint != null
                ? this
                : new InitialDocument(text, lineEnding, mixedLineEndings, document, TextFingerprint.of(text), undo);
    }

    /** This load with the undo steps that were kept for its text. */
    public InitialDocument withUndo(UndoSteps steps) {
        return new InitialDocument(text, lineEnding, mixedLineEndings, document, textFingerprint, steps);
    }

    /**
     * Normalises {@code content} only — the line-ending scans, off the FX thread when called from a read
     * worker; the area splits it into paragraphs when it is installed, or a reload rewrites just what differs.
     */
    public static InitialDocument ofText(String content) {
        return new InitialDocument(
                LineEndings.toLf(content), LineEndings.dominant(content), LineEndings.mixed(content), null);
    }

    /**
     * Normalises {@code content} and builds its paragraphs for {@code area}. Safe away from the FX thread:
     * only the area's immutable segment operations and initial styles are read.
     *
     * @param segmentLongLines split giant paragraphs into visually identical style segments
     */
    static InitialDocument prepare(CodeArea area, String content, boolean segmentLongLines) {
        String text = LineEndings.toLf(content);
        ReadOnlyStyledDocument<Collection<String>, String, Collection<String>> document = segmentLongLines
                ? segmented(area, text)
                : ReadOnlyStyledDocument.fromString(
                        text, area.getInitialParagraphStyle(), area.getInitialTextStyle(), area.getSegOps());
        // RichTextFX asks the inserted document for its text while it publishes the change (the plain-text
        // identity filter), which joins every paragraph — a quarter of a 49 MB insertion. The document caches
        // the answer, so ask here, on the reading thread, and the FX thread finds it ready.
        document.getText();
        return new InitialDocument(text, LineEndings.dominant(content), LineEndings.mixed(content), document);
    }

    /**
     * JavaFX Text lays out one RichTextFX segment as one text node; a minified 300 KiB source in a single node
     * can monopolize the FX thread for many seconds. Alternating two no-op style classes keeps the document
     * text and paragraph model exact while bounding each node's glyph run.
     */
    static ReadOnlyStyledDocument<Collection<String>, String, Collection<String>> segmented(
            CodeArea area, String text) {
        var builder = new ReadOnlyStyledDocumentBuilder<Collection<String>, String, Collection<String>>(
                area.getSegOps(), area.getInitialParagraphStyle());
        int paragraphStart = 0;
        while (true) {
            int newline = text.indexOf('\n', paragraphStart);
            int paragraphEnd = newline < 0 ? text.length() : newline;
            int length = paragraphEnd - paragraphStart;
            if (length == 0) {
                builder.addParagraph("", Collections.emptyList());
            } else if (length <= LONG_LINE_SEGMENT_CHARS) {
                builder.addParagraph(text.substring(paragraphStart, paragraphEnd), Collections.emptyList());
            } else {
                List<StyledSegment<String, Collection<String>>> segments =
                        new ArrayList<>((length + LONG_LINE_SEGMENT_CHARS - 1) / LONG_LINE_SEGMENT_CHARS);
                int chunk = 0;
                for (int start = paragraphStart; start < paragraphEnd; start += LONG_LINE_SEGMENT_CHARS) {
                    int end = Math.min(paragraphEnd, start + LONG_LINE_SEGMENT_CHARS);
                    Collection<String> style = (chunk++ & 1) == 0 ? LONG_LINE_SEGMENT_A : LONG_LINE_SEGMENT_B;
                    segments.add(new StyledSegment<>(text.substring(start, end), style));
                }
                builder.addParagraph(segments);
            }
            if (newline < 0) {
                return builder.build();
            }
            paragraphStart = newline + 1;
        }
    }
}
