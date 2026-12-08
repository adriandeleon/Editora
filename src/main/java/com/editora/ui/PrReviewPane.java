package com.editora.ui;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.diff.PatchParser.FilePatch;
import com.editora.editor.LazyTooltip;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.github.Forge;
import com.editora.github.PrReviewSummary;
import com.editora.github.PrReviewSummary.FileRow;
import com.editora.github.PrViewParser.PrDetail;
import com.editora.github.PrViewed;
import org.jspecify.annotations.Nullable;

/**
 * A GitHub "Files changed"-style review tab for a pull request — a {@link TabContent} built like
 * {@link WelcomePane} (a centered, scrolling column). It shows the PR meta (number/title/author, {@code head
 * → base}, state, {@code +adds −dels} roll-up), a collapsible PR description (the {@code gh pr view} body — a
 * few lines with a Show more/less toggle when long), Open-on-GitHub / Open-all / Submit-review / Refresh
 * links, and a list of clickable file rows (status letter + {@link FileIcons} glyph colored via the shared
 * {@code .git-status-*} classes + path + per-file {@code +a −d}). Clicking a file opens its read-only diff.
 * Every pull request with changes opens here, a one-file one included — the description and the actions are
 * not reachable from a bare file diff.
 *
 * <p>Kept decoupled from the coordinator: all actions are injected callbacks and {@link #update} feeds it the
 * already-fetched {@link PrDetail} (nullable — a degraded header renders from just the number) + parsed
 * {@link FilePatch}es. A binary-only file yields no {@code FilePatch}, so it simply doesn't appear (a
 * binary-only PR shows the empty state).
 */
public final class PrReviewPane extends Region implements TabContent {

    /** Above this many rows the list is capped (Open-on-GitHub is the escape hatch) so a pathological PR
     *  can't build tens of thousands of nodes on the FX thread. */
    private static final int MAX_REVIEW_ROWS = 500;

    /** The PR description is collapsed to this many lines / characters, with a "Show more" toggle past it. */
    private static final int DESC_COLLAPSED_LINES = 6;

    private static final int DESC_COLLAPSED_CHARS = 500;

    private static final double MARGIN = 48;
    private static final double CONTENT_WIDTH = 640;

    private final int prNumber;
    private final Consumer<FilePatch> onOpenFile;
    private final Runnable onOpenAll;
    private final Consumer<String> onOpenUrl;
    private final Runnable onRefresh;
    private final Runnable onSubmitReview;

    private @Nullable PrDetail detail;
    private List<FilePatch> files = List.of();
    /** Shown under the header when non-blank — e.g. that the files come from the fallback listing. */
    private String notice = "";
    /** Whether the (long) PR description is expanded; sticky across a Refresh of the same tab. */
    private boolean bodyExpanded;

    /** How many line comments are drafted and not sent; the inline review's summary line (blank for none). */
    private IntSupplier draftCount = () -> 0;

    private Supplier<String> reviewSummary = () -> "";

    /** The threads GitHub no longer places on a line of the diff (outdated), each as a card to read and answer. */
    private Supplier<List<Node>> unplacedThreads = List::of;

    /** Which files you marked viewed on GitHub, and your last reviewed commit; {@code NONE} until read. */
    private PrViewed.State viewed = PrViewed.State.NONE;

    /** Marks a file (by its pull-request path) viewed or not, on GitHub; null: no Viewed boxes. */
    private java.util.function.@Nullable BiConsumer<String, Boolean> onViewed;

    /** Opens what changed since your last review. */
    private Runnable onSinceReview = () -> {};

    private final VBox content = new VBox();
    private final StackPane centerHost = new StackPane(content);
    private final ScrollPane scroll = new ScrollPane(centerHost);

    /** The forge the pull request is on: its words, and the ids of the tab's commands. */
    private final Forge forge;

    PrReviewPane(
            int prNumber,
            Consumer<FilePatch> onOpenFile,
            Runnable onOpenAll,
            Consumer<String> onOpenUrl,
            Runnable onRefresh,
            Runnable onSubmitReview) {
        this(Forge.GITHUB, prNumber, onOpenFile, onOpenAll, onOpenUrl, onRefresh, onSubmitReview);
    }

    PrReviewPane(
            Forge forge,
            int prNumber,
            Consumer<FilePatch> onOpenFile,
            Runnable onOpenAll,
            Consumer<String> onOpenUrl,
            Runnable onRefresh,
            Runnable onSubmitReview) {
        this.forge = forge;
        this.prNumber = prNumber;
        this.onOpenFile = onOpenFile;
        this.onOpenAll = onOpenAll;
        this.onOpenUrl = onOpenUrl;
        this.onRefresh = onRefresh;
        this.onSubmitReview = onSubmitReview;

        getStyleClass().add("pr-review-pane");
        content.getStyleClass().add("pr-review-content");
        UiZoom.spacing(content, 10);
        content.setAlignment(Pos.TOP_LEFT);
        content.setFillWidth(true);
        UiZoom.prefWidth(content, CONTENT_WIDTH);
        UiZoom.maxWidth(content, CONTENT_WIDTH);

        centerHost.setAlignment(Pos.TOP_CENTER);
        UiZoom.padding(centerHost, MARGIN);
        UiZoom.minWidth(centerHost, CONTENT_WIDTH + 2 * MARGIN);

        scroll.getStyleClass().add("welcome-scroll");
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(false);
        getChildren().add(scroll);
    }

    /** Wires the inline review: its drafts (which make closing the tab ask first) and its summary line. */
    void setReviewState(IntSupplier drafts, Supplier<String> summary) {
        setReviewState(drafts, summary, List::of);
    }

    /** As above, with the outdated threads' cards, listed under the summary (no line of a diff can show them). */
    void setReviewState(IntSupplier drafts, Supplier<String> summary, Supplier<List<Node>> unplaced) {
        this.draftCount = drafts;
        this.reviewSummary = summary;
        this.unplacedThreads = unplaced;
        rebuild();
    }

    /** Wires the Viewed boxes ({@code onViewed}: path, now viewed) and the "changes since your last review" link. */
    void setViewedActions(BiConsumer<String, Boolean> onViewed, Runnable onSinceReview) {
        this.onViewed = onViewed;
        this.onSinceReview = onSinceReview;
    }

    /** What GitHub says you viewed (read again after every mark and Refresh). */
    void setViewed(PrViewed.State state) {
        this.viewed = state == null ? PrViewed.State.NONE : state;
        rebuild();
    }

    PrViewed.State viewed() {
        return viewed;
    }

    /** The drafts or threads changed: the summary line is written again. */
    void reviewChanged() {
        rebuild();
    }

    /** Drafted line comments are lost with the tab: closing it asks first (they live only here until submitted). */
    @Override
    public boolean hasUnsavedChanges() {
        return draftCount.getAsInt() > 0;
    }

    /** "Keep Drafts" keeps the tab open: the drafts go nowhere else. */
    @Override
    public boolean saveBeforeClose() {
        return false;
    }

    @Override
    public String closeSaveActionKey() {
        return forge.key("github.review.keepDrafts");
    }

    /** The current file list (so the injected "Open all" action reads fresh data after a Refresh). */
    List<FilePatch> files() {
        return files;
    }

    /** Feeds fresh data (first build + Refresh-in-place); {@code detail} may be null (degraded header). */
    void update(@Nullable PrDetail detail, List<FilePatch> files) {
        update(detail, files, "");
    }

    /** As {@link #update(PrDetail, List)}, with a {@code notice} line (blank for none) under the header. */
    void update(@Nullable PrDetail detail, List<FilePatch> files, String notice) {
        this.detail = detail;
        this.files = files == null ? List.of() : files;
        this.notice = notice == null ? "" : notice.strip();
        rebuild();
    }

    /** The pull request's detail on screen ({@code null} while it could not be read) — its head commit pins a review. */
    @Nullable
    PrDetail detail() {
        return detail;
    }

    /** The notice line on screen ({@code ""} when there is none). For tests. */
    String notice() {
        return notice;
    }

    private void rebuild() {
        // A rebuild replaces every node: the Viewed box that had the keyboard gets it back (a tick rebuilt the tab
        // and the keyboard lost its place).
        String focusedViewed = getScene() != null
                        && getScene().getFocusOwner() instanceof CheckBox box
                        && box.getUserData() instanceof String path
                ? path
                : null;
        rebuildContent();
        if (focusedViewed != null) {
            content.lookupAll(".pr-review-viewed").stream()
                    .filter(n -> focusedViewed.equals(n.getUserData()))
                    .findFirst()
                    .ifPresent(Node::requestFocus);
        }
    }

    private void rebuildContent() {
        List<FileRow> rows = PrReviewSummary.rows(files);
        content.getChildren().setAll(header(rows));
        if (!notice.isEmpty()) {
            Label note = new Label(notice);
            note.getStyleClass().add("pr-review-notice");
            note.setWrapText(true);
            content.getChildren().add(note);
        }
        String summary = reviewSummary.get();
        if (!summary.isBlank()) {
            Label line = new Label(summary);
            line.getStyleClass().add("pr-review-notice");
            line.setWrapText(true);
            content.getChildren().add(line);
        }
        List<Node> unplaced = unplacedThreads.get();
        if (!unplaced.isEmpty()) {
            VBox outdated =
                    UiZoom.spacing(new VBox(caption(forge.tr("github.review.outdatedThreads", unplaced.size()))), 6);
            outdated.getStyleClass().add("pr-review-outdated");
            outdated.getChildren().addAll(unplaced);
            content.getChildren().add(outdated);
        }
        Node description = descriptionBlock();
        if (description != null) {
            content.getChildren().add(description);
        }
        if (files.isEmpty()) {
            content.getChildren().add(caption(forge.tr("github.review.noFiles")));
            return;
        }
        content.getChildren().add(fileList(rows));
    }

    /** The PR description (from {@code gh pr view}), rendered as Markdown, collapsed to a few lines with a Show
     *  more/less toggle when long. {@code null} when there's no description. */
    private @Nullable Node descriptionBlock() {
        if (detail == null) {
            return null;
        }
        String body = detail.body() == null ? "" : detail.body().strip();
        if (body.isEmpty()) {
            return null;
        }
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("pr-review-description");
        StackPane rendered = new StackPane();
        rendered.setAlignment(Pos.TOP_LEFT);
        box.getChildren().add(rendered);

        if (PrReviewSummary.isLongDescription(body, DESC_COLLAPSED_LINES, DESC_COLLAPSED_CHARS)) {
            Hyperlink toggle = new Hyperlink();
            toggle.getStyleClass().add("pr-review-action");
            Runnable sync = () -> {
                String shown = bodyExpanded
                        ? body
                        : PrReviewSummary.collapseDescription(body, DESC_COLLAPSED_LINES, DESC_COLLAPSED_CHARS);
                rendered.getChildren().setAll(renderMarkdown(shown, onOpenUrl));
                toggle.setText(forge.tr(bodyExpanded ? "github.review.showLess" : "github.review.showMore"));
                toggle.setGraphic(bodyExpanded ? Icons.arrowUp() : Icons.arrowDown());
            };
            sync.run();
            toggle.setOnAction(e -> {
                bodyExpanded = !bodyExpanded;
                sync.run();
            });
            box.getChildren().add(toggle);
        } else {
            rendered.getChildren().setAll(renderMarkdown(body, onOpenUrl));
        }
        return box;
    }

    /** Renders a Markdown string to a native JavaFX node (the shared preview renderer); a plain-text label is
     *  the fallback if rendering fails, so a malformed body never breaks the tab. */
    private static Node renderMarkdown(String markdown) {
        return renderMarkdown(markdown, null);
    }

    private static Node renderMarkdown(String markdown, @Nullable Consumer<String> onOpenUrl) {
        // Links in a description or a comment open through the pane's own opener (the window's link choke
        // point): rendered without one they looked like links and did nothing. The text shows plain at once and
        // rendered when the parse made off the FX thread lands (PERF-01, Pauta 6.2.0).
        Node node = MarkdownRenderer.renderedLater(
                markdown,
                ast -> MarkdownRenderer.renderDocument(ast, null, onOpenUrl, MarkdownRenderer.ImagePolicy.DATA_ONLY));
        node.getStyleClass().add("pr-review-md");
        return node;
    }

    private Node header(List<FileRow> rows) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("pr-review-header");

        Label num = new Label(forge.numberMark() + prNumber);
        num.getStyleClass().add("pr-review-number");
        String titleText = detail != null && !detail.title().isBlank()
                ? detail.title()
                : forge.tr("github.review.title", prNumber);
        Label title = new Label(titleText);
        title.getStyleClass().add("pr-review-title");
        title.setWrapText(true);
        HBox titleLine = UiZoom.spacing(new HBox(num, title), 8);
        titleLine.setAlignment(Pos.BASELINE_LEFT);
        box.getChildren().add(titleLine);

        if (detail != null) {
            HBox meta = UiZoom.spacing(new HBox(), 10);
            meta.setAlignment(Pos.BASELINE_LEFT);
            if (!detail.authorLogin().isBlank()) {
                meta.getChildren().add(metaLabel(detail.authorLogin(), "pr-review-meta"));
            }
            if (!detail.headRefName().isBlank() || !detail.baseRefName().isBlank()) {
                meta.getChildren()
                        .add(metaLabel(detail.headRefName() + " → " + detail.baseRefName(), "pr-review-branch"));
            }
            if (!detail.state().isBlank()) {
                meta.getChildren().add(metaLabel(detail.state(), "pr-review-state"));
            }
            if (!meta.getChildren().isEmpty()) {
                box.getChildren().add(meta);
            }
        }

        box.getChildren().add(statsLine(rows));
        box.getChildren().add(actions());
        return box;
    }

    private Node statsLine(List<FileRow> rows) {
        // GitLab counts no added and removed lines for a merge request: the files' own counts are the totals then.
        boolean counted = detail != null && (detail.additions() > 0 || detail.deletions() > 0 || forge == Forge.GITHUB);
        int adds = counted && detail != null ? detail.additions() : PrReviewSummary.totalAdditions(rows);
        int dels = counted && detail != null ? detail.deletions() : PrReviewSummary.totalDeletions(rows);
        Label filesLabel = new Label(forge.tr("github.review.filesChanged", files.size()));
        filesLabel.getStyleClass().add("pr-review-stats");
        HBox line = UiZoom.spacing(new HBox(filesLabel, adds(adds), dels(dels)), 10);
        if (!viewed.prId().isBlank()) {
            List<String> paths = rows.stream().map(FileRow::path).toList();
            Label progress =
                    new Label(forge.tr("github.review.viewedProgress", viewed.viewedCount(paths), paths.size()));
            progress.getStyleClass().add("pr-review-stats");
            line.getChildren().add(progress);
        }
        line.setAlignment(Pos.BASELINE_LEFT);
        return line;
    }

    private Node actions() {
        HBox row = UiZoom.spacing(new HBox(), 14);
        row.getStyleClass().add("pr-review-actions");
        row.setAlignment(Pos.CENTER_LEFT);
        PrDetail shown = detail; // every update rebuilds this row
        // Each link's command acts on the pull request this tab reviews (KBD-01 in Pauta 6.2.0).
        if (shown != null && !shown.url().isBlank()) {
            row.getChildren()
                    .add(FocusCommands.press(
                            link(forge.tr("github.review.openOnGitHub"), () -> onOpenUrl.accept(shown.url())),
                            forge.cmd("openReviewedPr")));
        }
        if (files.size() > 1) {
            row.getChildren()
                    .add(FocusCommands.press(
                            link(forge.tr("github.review.openAll", files.size()), onOpenAll),
                            forge.cmd("openReviewedFiles")));
        }
        if (shown != null && viewed.changedSinceReview(shown.headRefOid())) {
            row.getChildren().add(link(forge.tr("github.review.sinceReview"), onSinceReview));
        }
        row.getChildren()
                .add(FocusCommands.press(
                        link(forge.tr("github.review.submit"), onSubmitReview), forge.cmd("submitReviewedPr")));
        row.getChildren()
                .add(FocusCommands.press(
                        link(forge.tr("github.review.refresh"), onRefresh), forge.cmd("refreshReviewedPr")));
        return row;
    }

    private Node fileList(List<FileRow> rows) {
        VBox box = new VBox();
        box.getStyleClass().add("pr-review-files");
        int shown = Math.min(rows.size(), MAX_REVIEW_ROWS);
        for (int i = 0; i < shown; i++) {
            box.getChildren().add(fileRow(rows.get(i)));
        }
        if (rows.size() > MAX_REVIEW_ROWS) {
            box.getChildren().add(caption(forge.tr("github.review.truncated", rows.size() - MAX_REVIEW_ROWS)));
        }
        return box;
    }

    private Node fileRow(FileRow r) {
        Label status = new Label(r.status().letter());
        status.getStyleClass().add("pr-review-file-status");

        StackPane iconHolder = new StackPane(FileIcons.forFileName(r.path()));
        UiZoom.minWidth(iconHolder, 24);
        UiZoom.prefWidth(iconHolder, 24);
        UiZoom.maxWidth(iconHolder, 24);
        iconHolder.setAlignment(Pos.CENTER_LEFT);

        Hyperlink link = new Hyperlink(r.displayPath());
        link.getStyleClass().add("pr-review-file-link");
        link.setOnAction(e -> onOpenFile.accept(r.patch()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox row =
                UiZoom.spacing(new HBox(status, iconHolder, link, spacer, adds(r.additions()), dels(r.deletions())), 6);
        BiConsumer<String, Boolean> mark = onViewed;
        if (mark != null && !viewed.prId().isBlank()) {
            CheckBox box = new CheckBox(forge.tr("github.review.viewed"));
            box.getStyleClass().add("pr-review-viewed");
            box.setUserData(r.path()); // found again after a rebuild, to keep the keyboard on it
            box.setSelected(viewed.viewed(r.path()));
            box.setAccessibleText(forge.tr("github.review.viewedFile", r.displayPath()));
            box.setOnAction(e -> mark.accept(r.path(), box.isSelected()));
            box.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume); // not the row's open
            row.getChildren().add(box);
            if (box.isSelected()) {
                row.getStyleClass().add("pr-review-file-viewed");
            }
        }
        // The status class colors the letter + icon (the .pr-review-file-row.git-status-* CSS).
        row.getStyleClass().addAll("pr-review-file-row", r.status().cssClass());
        row.setAlignment(Pos.CENTER_LEFT);
        LazyTooltip.install(row, () -> r.displayPath());
        row.setOnMouseClicked(e -> link.fire());
        return row;
    }

    private static Label adds(int n) {
        Label l = new Label("+" + n);
        l.getStyleClass().add("pr-review-adds");
        return l;
    }

    private static Label dels(int n) {
        Label l = new Label("−" + n);
        l.getStyleClass().add("pr-review-dels");
        return l;
    }

    private static Label metaLabel(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    private static Hyperlink link(String text, Runnable action) {
        Hyperlink h = new Hyperlink(text);
        h.getStyleClass().add("pr-review-action");
        h.setOnAction(e -> action.run());
        return h;
    }

    private static Label caption(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("welcome-caption");
        return l;
    }

    // --- TabContent ---

    @Override
    public Node node() {
        return this;
    }

    @Override
    public String title() {
        return forge.tr("github.review.tab", prNumber);
    }

    @Override
    public Node icon() {
        return forge == Forge.GITLAB ? Icons.gitlab() : Icons.github();
    }

    /** Scales the tab's text to the editor text-zoom factor (em-relative CSS), like {@link WelcomePane}. */
    public void setFontScale(double zoom) {
        setStyle("-fx-font-size: " + Math.max(0.5, zoom) + "em;");
    }

    @Override
    protected void layoutChildren() {
        scroll.resizeRelocate(0, 0, getWidth(), getHeight());
    }
}
