package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;

import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Project Map's Documentation card (Map gaps round 4, item 3): Quick Documentation kept on the map — the server's
 * hover text for a name, rendered as the popup renders it — so it stays in sight beside the code while the keyboard
 * and the mouse move on. It moves, resizes and zooms as the other cards do, scrolls with the keyboard, and closes on
 * Escape or its button. One is open at a time: keeping another's documentation fills it.
 */
final class ProjectMapDocCard extends MapFloatingCard {

    static final double DEFAULT_WIDTH = 460;
    static final double DEFAULT_HEIGHT = 300;
    static final double MIN_WIDTH = 240;
    static final double MIN_HEIGHT = 120;

    private final ScrollPane scroll = new ScrollPane();

    private @Nullable Path file;
    private int line = -1;
    private @Nullable String name;
    private String markdown = "";
    /** Whether it shows an AI explanation (Map gaps round 3, item 7) rather than Quick Documentation. */
    private boolean explanation;

    private Consumer<String> linkOpener = url -> {};

    ProjectMapDocCard() {
        super("project-map-doc-card", Icons.documentation(), MIN_WIDTH, MIN_HEIGHT);
        scroll.getStyleClass().addAll("project-map-doc-scroll", "lsp-hover-scroll");
        scroll.setFitToWidth(true); // prose wraps at the card's width; code blocks scroll sideways themselves
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        StackPane body = new StackPane(scroll);
        body.getStyleClass().add("project-map-doc-body");
        UiZoom.padding(body, 8, 12, 8, 12);
        frame.setCenter(body);
    }

    /**
     * Shows {@code markdown}, the documentation of {@code name} (null: unnamed) asked at the file's 0-based {@code
     * line} of {@code file}, from its first line; links open through {@code openUrl}.
     */
    void show(Path file, int line, @Nullable String name, String markdown, Consumer<String> openUrl) {
        explanation = false;
        fill(file, line, name, markdown, openUrl);
    }

    /**
     * Shows the AI's explanation of {@code name} — a file, a declaration or a folder of {@code file} — as it starts:
     * {@code markdown}, the answer so far; {@link #updateExplanation} follows it as it streams.
     */
    void showExplanation(Path file, String name, String markdown, Consumer<String> openUrl) {
        explanation = true;
        fill(file, -1, name, markdown, openUrl);
    }

    /** The explanation streamed on: {@code markdown}, all of it so far; the card stays where it was scrolled. */
    void updateExplanation(String markdown) {
        if (!explanation) {
            return;
        }
        double scrolled = scroll.getVvalue();
        this.markdown = markdown;
        Consumer<String> openUrl = linkOpener;
        scroll.setContent(MarkdownRenderer.renderedLater(markdown, ast -> MarkdownRenderer.renderPopup(ast, openUrl)));
        scroll.setVvalue(scrolled);
    }

    /** Whether it shows an AI explanation. */
    boolean explanation() {
        return explanation;
    }

    private void fill(Path file, int line, @Nullable String name, String markdown, Consumer<String> openUrl) {
        linkOpener = openUrl;
        this.file = file;
        this.line = line;
        this.name = name == null || name.isBlank() ? null : name;
        this.markdown = markdown;
        title.setText(title());
        scroll.setContent(MarkdownRenderer.renderedLater(markdown, ast -> MarkdownRenderer.renderPopup(ast, openUrl)));
        scroll.setAccessibleText(title());
        scroll.setVvalue(0);
    }

    /** The card's title: whose documentation it shows. */
    @Override
    String title() {
        String shown = name;
        if (explanation) {
            return tr("project.map.explain.title", shown == null ? "" : shown);
        }
        return shown == null ? tr("project.map.doc.titleUnnamed") : tr("project.map.doc.title", shown);
    }

    /** The file the documentation was asked in, or null before any is shown. */
    @Nullable
    Path file() {
        return file;
    }

    /** The file's 0-based line the documentation was asked at, or -1. */
    int line() {
        return line;
    }

    /** The documentation shown, as the server gave it (Markdown). */
    String markdown() {
        return markdown;
    }

    @Override
    void focusContent() {
        scroll.requestFocus();
    }
}
