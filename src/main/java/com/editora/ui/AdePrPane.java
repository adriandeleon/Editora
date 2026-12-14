package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's PR pane (docs/ade-side-panes.md, "The PR pane"): the shown chat's branch and pull request, as the window's
 * {@link AdePrWatch} last read them. With no pull request it shows the branch against its base (commits ahead and
 * behind, whether it is pushed) and Open PR; with one, its title, state, checks and review comments. Enter on a comment
 * opens its file at its line in the IDE; Open in IDE opens the pull request in the IDE's review view.
 *
 * <p>A check's Enter opens its log in the browser, Open in Browser opens the pull request there, and Ask the Agent
 * drafts a prompt about a failed check, with its log, in the session's composer (ADE UI/UX review 2026-12-11, W24,
 * W27). Open in IDE shows only with a pull request to open.
 *
 * <p>With a pull request, an Auto-fix switch sits in the head beside Refresh, and a status line under the checks says
 * what Auto-fix found, why it waits, or why it stopped (docs/ade-autofix.md, "The UI"). When the switch cannot be
 * turned on, that line says why.
 *
 * <p>It listens to the watch only while it is on screen. The watch follows the shown chat whether or not the pane
 * shows, for the banner over the transcript. FX thread.
 */
final class AdePrPane implements AdePane {

    private final AdePrWatch watch;
    private final AdePrHost host;
    private final Consumer<AdePrWatch.Snapshot> openPr;
    /** Opens an address in the system browser: a check's log, the pull request (W27). */
    private final Consumer<String> openUrl;
    /** Where Ask the Agent puts the prompt it drafts (W24). */
    private Consumer<String> ask = AdeAskAgent.NOWHERE;

    private final @Nullable AdeAutofixSwitch autofix;

    private final VBox root;
    private final Label where = new Label();
    private final Button refresh = new Button();
    private final Button openInIde = new Button();
    private final Button openInBrowser = new Button();
    private final Button open = new Button();
    private final Label title = new Label();
    private final Label state = new Label();
    private final Label branchLine = new Label();
    private final Label note = new Label();
    private final SettingSwitch fixSwitch = new SettingSwitch();
    private final Label fixStatus = new Label();
    /** Held: Fix anyway (uncommitted changes only) and Turn off; stopped by itself: Turn on again (D7). */
    private final Button fixAnyway = new Button();

    private final Button fixOff = new Button();
    private final Button fixAgain = new Button();
    private final HBox fixActions = new HBox(fixAnyway, fixOff, fixAgain);
    /** The check row's Ignore for Auto-fix / Watch for Auto-fix. */
    private @Nullable MenuItem ignoreRow;
    /** Set while {@link #draw} sets the switch: that is not the user flipping it. */
    private boolean drawing;

    private final Label checksHeading = new Label(tr("ade.pr.checks"));
    private final ListView<ChecksParser.CheckRun> checks = new ListView<>();
    private final Label commentsHeading = new Label(tr("ade.pr.comments"));
    private final ListView<PrThreads.Thread> comments = new ListView<>();

    private @Nullable Runnable unlisten;
    private @Nullable Runnable unlistenFix;
    private AdePrWatch.Snapshot shown = AdePrWatch.Snapshot.NONE;

    /** {@code openPr} runs Open PR for the chat a snapshot shows; no browser, no Auto-fix switch (tests). */
    AdePrPane(AdePrWatch watch, AdePrHost host, Consumer<AdePrWatch.Snapshot> openPr) {
        this(watch, host, openPr, url -> {}, null);
    }

    /** {@code openPr} runs Open PR for the chat a snapshot shows; {@code openUrl} opens an address in the browser. */
    AdePrPane(AdePrWatch watch, AdePrHost host, Consumer<AdePrWatch.Snapshot> openPr, Consumer<String> openUrl) {
        this(watch, host, openPr, openUrl, null);
    }

    /** {@code openPr} runs Open PR for the chat a snapshot shows; {@code autofix}: the window's Auto-fix switches. */
    AdePrPane(
            AdePrWatch watch,
            AdePrHost host,
            Consumer<AdePrWatch.Snapshot> openPr,
            @Nullable AdeAutofixSwitch autofix) {
        this(watch, host, openPr, url -> {}, autofix);
    }

    /**
     * {@code openPr} runs Open PR for the chat a snapshot shows; {@code openUrl} opens an address in the browser;
     * {@code autofix}: the window's Auto-fix switches, or null for none.
     */
    AdePrPane(
            AdePrWatch watch,
            AdePrHost host,
            Consumer<AdePrWatch.Snapshot> openPr,
            Consumer<String> openUrl,
            @Nullable AdeAutofixSwitch autofix) {
        this.watch = watch;
        this.host = host;
        this.openPr = openPr;
        this.openUrl = openUrl;
        this.autofix = autofix;
        where.getStyleClass().add("ade-folder-pane-where");
        where.setMaxWidth(Double.MAX_VALUE);
        where.setMinWidth(0);
        HBox.setHgrow(where, Priority.ALWAYS);
        button(refresh, "ade.pr.refresh", "ade.pr.refresh.tip", watch::refresh);
        button(openInIde, "ade.folderPane.openInIde", "ade.pr.openInIde.tip", this::openInIde);
        button(open, "ade.pr.openPr", "ade.pr.openPr.tip", () -> openPr.accept(shown));
        button(openInBrowser, "ade.pr.openInBrowser", "ade.pr.openInBrowser.tip", this::openInBrowser);
        // The head's buttons keep their words; the folder or PR name gives up the room (M6 Windows smoke W4).
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        openInIde.setMinWidth(Region.USE_PREF_SIZE);
        openInBrowser.setMinWidth(Region.USE_PREF_SIZE);
        open.getStyleClass().add("accent");
        fixSwitch.setText(tr("ade.autofix.switch"));
        fixSwitch.setAccessibleText(tr("ade.autofix.switch"));
        fixSwitch.setMinWidth(Region.USE_PREF_SIZE);
        fixSwitch.getStyleClass().add("ade-autofix-switch");
        fixSwitch.selectedProperty().addListener((o, was, now) -> {
            if (!drawing) {
                flip();
            }
        });
        fixStatus.getStyleClass().add("ade-autofix-status");
        button(fixAnyway, "ade.autofix.fixAnyway", "ade.autofix.fixAnyway.tip", this::fixAnyway);
        button(fixOff, "ade.autofix.turnOff", "ade.autofix.turnOff.tip", this::flip);
        button(fixAgain, "ade.autofix.turnOnAgain", "ade.autofix.turnOnAgain.tip", this::flip);
        UiZoom.spacing(fixActions, 8);
        fixActions.getStyleClass().add("ade-autofix-actions");
        visible(fixActions, false);
        HBox head = UiZoom.spacing(new HBox(where, fixSwitch, refresh, openInBrowser, openInIde), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-folder-pane-head");
        title.getStyleClass().add("ade-pr-title");
        for (Label l : List.of(title, state, fixStatus, branchLine, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // reachable, so a screen reader reads it
            l.setAccessibleRole(AccessibleRole.TEXT);
        }
        state.getStyleClass().add("ade-pr-state");
        note.getStyleClass().add("ade-placeholder");
        checksHeading.getStyleClass().add("ade-pr-heading");
        commentsHeading.getStyleClass().add("ade-pr-heading");
        checks.setAccessibleText(tr("ade.pr.checks"));
        checks.setCellFactory(v -> new CheckCell());
        checks.setPrefHeight(140);
        checks.setMinHeight(72); // the comments list takes the slack, not the checks
        comments.setAccessibleText(tr("ade.pr.comments"));
        comments.setCellFactory(v -> new CommentCell());
        comments.setPlaceholder(new Label(tr("ade.pr.comments.none")));
        comments.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && comments.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        comments.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        comments.setPrefHeight(160);
        RowMenus.install(
                comments,
                () -> comments.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyComment));
        RowMenus.onCopyKey(comments, this::copyComment);
        RowMenus.install(
                checks,
                () -> checks.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openCheck),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyCheck),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent),
                ignoreRow = RowMenus.row(AdePanes.AUTOFIX_IGNORE_CHECK, Icons.hidden(), this::ignoreCheck));
        checks.getContextMenu().addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWING, e -> nameIgnoreRow());
        RowMenus.onCopyKey(checks, this::copyCheck);
        checks.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && checks.getSelectionModel().getSelectedItem() != null) {
                openCheck(); // its log, where the forge keeps it (W27)
                e.consume();
            }
        });
        checks.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openCheck();
            }
        });
        VBox.setVgrow(comments, Priority.ALWAYS);
        root = UiZoom.spacing(
                UiZoom.padding(
                        new VBox(
                                head,
                                note,
                                title,
                                state,
                                fixStatus,
                                fixActions,
                                branchLine,
                                open,
                                checksHeading,
                                checks,
                                commentsHeading,
                                comments),
                        0,
                        12,
                        12,
                        12),
                8);
        root.getStyleClass().addAll("ade-folder-pane", "ade-pr-pane");
        draw(AdePrWatch.Snapshot.NONE);
    }

    private static void button(Button b, String text, String tip, Runnable run) {
        b.setText(tr(text));
        b.getStyleClass().add("flat");
        ControlNames.tip(b, tr(tip));
        b.setAccessibleText(tr(tip));
        b.setOnAction(e -> run.run());
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void follow(@Nullable TranscriptModel model) {
        Runnable stop = unlisten;
        unlisten = null;
        if (stop != null) {
            stop.run();
        }
        Runnable stopFix = unlistenFix;
        unlistenFix = null;
        if (stopFix != null) {
            stopFix.run();
        }
        if (model == null) {
            draw(AdePrWatch.Snapshot.NONE);
            return;
        }
        AdeAutofixSwitch fix = autofix;
        if (fix != null) {
            unlistenFix = fix.listen(() -> draw(shown));
        }
        unlisten = watch.listen(this::draw);
    }

    @Override
    public void focus() {
        if (!comments.getItems().isEmpty()) {
            comments.requestFocus();
            if (comments.getSelectionModel().isEmpty()) {
                comments.getSelectionModel().selectFirst();
            }
        } else if (open.isVisible()) {
            open.requestFocus();
        } else if (!checks.getItems().isEmpty()) {
            checks.requestFocus();
        } else {
            note.requestFocus();
        }
    }

    /** Whether the pane listens to the watch now (tests). */
    boolean listening() {
        return unlisten != null;
    }

    /** Opens the pull request in the IDE's review view (Open in IDE). */
    void openInIde() {
        Forge forge = shown.forge();
        Path folder = shown.folder();
        int number = shown.number();
        if (forge != null && folder != null && number > 0) {
            host.openPrInIde(folder, forge, number);
        }
    }

    /** Sets where Ask the Agent puts its prompt (W24). */
    void setAsk(Consumer<String> draft) {
        this.ask = draft;
    }

    /** Opens the pull request in the system browser (W27). */
    void openInBrowser() {
        PrViewParser.PrDetail pr = shown.status().pr();
        if (pr != null && !pr.url().isBlank()) {
            openUrl.accept(pr.url());
        }
    }

    /** Opens the selected check's log, where the forge keeps it, in the system browser (Enter on a check, W27). */
    boolean openCheck() {
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        if (r == null || r.link().isBlank()) {
            return false;
        }
        openUrl.accept(r.link());
        return true;
    }

    /**
     * Ask the Agent (W24): the selected check when it failed, else the first that failed, with the end of its log as
     * the forge gives it, drafted in the session's composer as Fix checks drafts the banner's. False with none failed.
     */
    @Override
    public boolean askAgent() {
        AdePrWatch.Snapshot s = shown;
        PrViewParser.PrDetail pr = s.status().pr();
        Forge forge = s.forge();
        Path folder = s.folder();
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        List<ChecksParser.CheckRun> failing = s.status().failing();
        if (r == null || !failing.contains(r)) {
            r = failing.isEmpty() ? null : failing.getFirst();
        }
        if (pr == null || forge == null || folder == null || r == null) {
            return false;
        }
        List<ChecksParser.CheckRun> one = List.of(r);
        host.failedLog(folder, forge, one, log -> {
            if (java.util.Objects.equals(
                    shown.folder(), folder)) { // a log that comes back after another session showed is dropped
                ask.accept(AdePr.fixChecksPrompt(forge, pr.number(), one, log));
            }
        });
        return true;
    }

    /** Opens the selected comment's file at its line in the IDE (Enter). */
    void openSelected() {
        PrThreads.Thread t = comments.getSelectionModel().getSelectedItem();
        Path folder = shown.folder();
        AdePr.Branch b = shown.branch();
        if (t == null || folder == null || t.path().isBlank()) {
            return;
        }
        Path top = b != null && b.top() != null ? b.top() : folder;
        int line = t.line() > 0 ? t.line() : Math.max(1, t.originalLine());
        host.openInIde(folder, top.resolve(t.path()).normalize(), line);
    }

    /** Opens the selected row of the list that has the focus: a check's log, else a comment's line. */
    void openFocused() {
        if (checks.isFocused()) {
            openCheck();
        } else {
            openSelected();
        }
    }

    /** Copies the selected row of the list that has the focus, else the selected comment (Copy). */
    boolean copySelected() {
        return checks.isFocused() ? copyCheck() : copyComment();
    }

    private boolean copyComment() {
        PrThreads.Thread t = comments.getSelectionModel().getSelectedItem();
        return t != null && RowMenus.copy(commentText(t));
    }

    private boolean copyCheck() {
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        return r != null && RowMenus.copy(r.name());
    }

    private void draw(AdePrWatch.Snapshot s) {
        shown = s;
        SessionRecord record = s.record();
        PrViewParser.PrDetail pr = s.status().pr();
        Forge forge = s.forge();
        AdePr.Branch b = s.branch();
        boolean has = pr != null;
        // No session: the head is empty and the note says so; the sentence in the head pressed Refresh and Open in IDE
        // to "…" (W4), as the folder panes' head did (S15).
        where.setText(
                record == null ? "" : pr != null ? tr("ade.pr.where", AdePr.mark(forge, pr.number())) : branchName(b));
        where.setAccessibleText(record == null ? tr("ade.folderPane.noSession") : null);
        visible(openInIde, has); // nothing to open with no pull request (W27)
        visible(openInBrowser, pr != null && !pr.url().isBlank());
        refresh.setDisable(record == null || s.folder() == null);
        show(title, pr != null ? pr.title() : "");
        show(state, pr != null ? stateLine(s, pr) : "");
        AdePr.Where w = s.where();
        boolean whereMissing = w != null && !w.ready();
        boolean noRemote = w != null && w.problem() == AdePr.Problem.NO_REMOTE;
        // The note says what the folder lacks (no remote, no forge, …): the branch line does not say it again (S10).
        show(branchLine, branchText(b, noRemote));
        // Offered when the branch has commits to propose (P7: an empty pane offers its next action); a branch not read
        // yet keeps it, and Open PR says what is missing.
        boolean canOpen = record != null
                && s.folder() != null
                && !has
                && record.prNumber() == 0
                && !s.reading()
                && (b == null || b.ahead() > 0);
        open.setVisible(canOpen);
        open.setManaged(canOpen);
        open.setDisable(whereMissing); // it could only say the note's problem again (S10)
        show(note, noteText(s));
        boolean checksShown = has && !s.status().runs().isEmpty();
        checks.getItems().setAll(has ? s.status().runs() : List.of());
        visible(checksHeading, checksShown);
        visible(checks, checksShown);
        PrThreads.Thread selected = comments.getSelectionModel().getSelectedItem();
        List<PrThreads.Thread> threads = has ? unresolvedFirst(s.status().threads()) : List.of();
        comments.getItems().setAll(threads);
        if (selected != null) {
            for (PrThreads.Thread t : threads) {
                if (t.id().equals(selected.id())) {
                    comments.getSelectionModel().select(t);
                }
            }
        }
        visible(commentsHeading, has);
        visible(comments, has);
        drawAutofix(s, "");
    }

    /**
     * The Auto-fix switch and its status line: shown with a pull request; disabled while it cannot be turned on, the
     * line then saying why ({@code said}: why a flip was refused just now).
     */
    private void drawAutofix(AdePrWatch.Snapshot s, String said) {
        AdeAutofixSwitch fix = autofix;
        SessionRecord record = s.record();
        boolean shownSwitch = fix != null && record != null && s.status().pr() != null;
        visible(fixSwitch, shownSwitch);
        if (fix == null || record == null || !shownSwitch) {
            show(fixStatus, "");
            visible(fixActions, false);
            return;
        }
        boolean on = fix.on(record.id());
        String why = on ? "" : fix.whyNot(s);
        drawing = true;
        try {
            fixSwitch.setSelected(on);
        } finally {
            drawing = false;
        }
        fixSwitch.setDisable(!why.isEmpty());
        String tip = why.isEmpty() ? tr("ade.autofix.tip") : why;
        ControlNames.tip(fixSwitch, tip);
        fixSwitch.setAccessibleHelp(tip);
        String line = fix.statusLine(record);
        if (!said.isEmpty()) {
            line = said;
        } else if (line.isEmpty() && !why.isEmpty() && AdePr.open(s.status().pr())) {
            line = why; // a disabled control shows no tooltip: the line says why it is off
        }
        show(fixStatus, line);
        com.editora.session.AutofixRecord a = record.autofix();
        boolean held = on && a != null && a.state() == com.editora.session.AutofixRecord.State.HELD;
        boolean stopped = !on
                && why.isEmpty()
                && a != null
                && a.state() == com.editora.session.AutofixRecord.State.STOPPED
                && !a.reason().isEmpty();
        visible(fixAnyway, held && a != null && a.reason().equals("ade.autofix.held.dirty"));
        visible(fixOff, held);
        visible(fixAgain, stopped);
        visible(fixActions, held || stopped);
    }

    /** Fix anyway (D7): the shown chat's uncommitted changes do not hold Auto-fix's next turn. */
    boolean fixAnyway() {
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        if (fix == null || r == null || !fix.on(r.id())) {
            return false;
        }
        fix.fixAnyway(r.id());
        return true;
    }

    /** The selected check ignored by the shown chat's Auto-fix, or watched again (D12). */
    boolean ignoreCheck() {
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        ChecksParser.CheckRun c = checks.getSelectionModel().getSelectedItem();
        if (fix == null || r == null || c == null) {
            return false;
        }
        fix.ignoreCheck(r.id(), c.name(), !fix.ignores(r.id(), c.name()));
        return true;
    }

    /** The check row's menu says Ignore or Watch, as the selected check stands. */
    private void nameIgnoreRow() {
        MenuItem row = ignoreRow;
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        ChecksParser.CheckRun c = checks.getSelectionModel().getSelectedItem();
        if (row != null) {
            boolean ignored = fix != null && r != null && c != null && fix.ignores(r.id(), c.name());
            row.setText(tr(ignored ? "ade.autofix.watchCheck" : "ade.autofix.ignoreCheck"));
        }
    }

    /** The Ignore or Watch row's text as the menu last showed it (tests). */
    String ignoreRowText() {
        nameIgnoreRow();
        MenuItem row = ignoreRow;
        return row == null ? "" : row.getText();
    }

    /** Whether the held or stopped buttons show: Fix anyway, Turn off, Turn on again (tests). */
    List<Boolean> autofixActions() {
        return List.of(fixAnyway.isVisible(), fixOff.isVisible(), fixAgain.isVisible());
    }

    /** Selects check row {@code name} (tests). */
    void selectCheck(String name) {
        for (ChecksParser.CheckRun c : checks.getItems()) {
            if (c.name().equals(name)) {
                checks.getSelectionModel().select(c);
            }
        }
    }

    /** The user flipped the switch: Auto-fix on or off for the shown chat. */
    private void flip() {
        AdeAutofixSwitch fix = autofix;
        if (fix == null) {
            return;
        }
        String why = fix.toggle(shown);
        drawAutofix(shown, why);
    }

    /** The switch (tests). */
    SettingSwitch autofixSwitch() {
        return fixSwitch;
    }

    /** The Auto-fix status line's text (tests). */
    String autofixStatus() {
        return fixStatus.isVisible() ? fixStatus.getText() : "";
    }

    private static List<PrThreads.Thread> unresolvedFirst(List<PrThreads.Thread> threads) {
        List<PrThreads.Thread> out = new ArrayList<>();
        threads.stream().filter(t -> !t.resolved()).forEach(out::add);
        threads.stream().filter(PrThreads.Thread::resolved).forEach(out::add);
        return out;
    }

    private static String branchName(AdePr.@Nullable Branch b) {
        return b == null || b.name().isBlank() ? tr("ade.pr.noBranchYet") : b.name();
    }

    private static String stateLine(AdePrWatch.Snapshot s, PrViewParser.PrDetail pr) {
        String checks = AdePr.checksLine(s.status());
        String word = AdePr.stateWord(pr);
        return checks.isEmpty() ? word : tr("ade.pr.banner.checks", word, checks);
    }

    /** The branch against its base, and whether it is pushed. */
    static String branchText(AdePr.@Nullable Branch b) {
        return branchText(b, false);
    }

    /**
     * {@link #branchText(AdePr.Branch)}, leaving out "no remote to push to" when {@code noRemoteSaid}: the pane's
     * note says the repository has no remote already.
     */
    static String branchText(AdePr.@Nullable Branch b, boolean noRemoteSaid) {
        if (b == null || !b.error().isEmpty() || b.name().isBlank()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (!b.base().isBlank()) {
            parts.add(tr("ade.pr.branch.against", b.name(), b.base(), b.ahead(), b.behind()));
        }
        if (b.upstream().isBlank()) {
            if (!b.remote().isBlank()) {
                parts.add(tr("ade.pr.branch.notPushed", b.remote()));
            } else if (!noRemoteSaid) {
                parts.add(tr("ade.pr.branch.noRemote"));
            }
        } else if (b.unpushed() > 0) {
            parts.add(tr("ade.pr.branch.unpushed", b.unpushed(), b.upstream()));
        } else {
            parts.add(tr("ade.pr.branch.pushed", b.upstream()));
        }
        return String.join("\n", parts);
    }

    private static String noteText(AdePrWatch.Snapshot s) {
        if (s.record() == null) {
            return tr("ade.folderPane.noSession");
        }
        if (s.folder() == null) {
            return tr("ade.folderPane.noFolder");
        }
        if (s.reading() && s.status().pr() == null) {
            return tr("ade.pr.reading");
        }
        AdePr.Branch b = s.branch();
        if (b != null && !b.error().isEmpty()) {
            return b.error();
        }
        AdePr.Where w = s.where();
        if (w != null && !w.ready()) {
            return AdePr.problemText(w);
        }
        if (!s.status().error().isEmpty()) {
            return tr(
                    "ade.pr.statusFailed",
                    s.status().error().lines().findFirst().orElse(""));
        }
        if (s.status().pr() == null && s.record() != null && s.record().prNumber() == 0) {
            return tr("ade.pr.none");
        }
        return "";
    }

    private static void show(Label l, String text) {
        l.setText(text);
        visible(l, !text.isEmpty());
    }

    private static void visible(javafx.scene.Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }

    /** A check's glyph: its own shape per state, so colour is never the only signal (ACC-05). */
    static String glyph(@Nullable String bucket) {
        return switch (bucket == null ? "" : bucket.toLowerCase(Locale.ROOT)) {
            case "pass" -> "✓";
            case "fail", "cancel" -> "✗";
            case "pending" -> "○";
            default -> "–";
        };
    }

    static String bucketWord(@Nullable String bucket) {
        return switch (bucket == null ? "" : bucket.toLowerCase(Locale.ROOT)) {
            case "pass" -> tr("ade.pr.check.pass");
            case "fail" -> tr("ade.pr.check.fail");
            case "cancel" -> tr("ade.pr.check.cancel");
            case "pending" -> tr("ade.pr.check.pending");
            default -> tr("ade.pr.check.skipped");
        };
    }

    /** A comment thread in a line: its file and line, then its first comment's author and text. */
    static String commentText(PrThreads.Thread t) {
        PrThreads.Comment first = t.comments().isEmpty() ? null : t.comments().get(0);
        String body =
                first == null ? "" : first.body().strip().lines().findFirst().orElse("");
        String author = first == null ? "" : first.author();
        int line = t.line() > 0 ? t.line() : t.originalLine();
        String head = tr("ade.pr.comment.where", t.path(), line);
        String flags = t.resolved() ? tr("ade.pr.comment.resolved") : t.outdated() ? tr("ade.pr.comment.outdated") : "";
        return tr("ade.pr.comment", head, author, body) + (flags.isEmpty() ? "" : " " + flags);
    }

    private static final class CheckCell extends ListCell<ChecksParser.CheckRun> {
        @Override
        protected void updateItem(ChecksParser.@Nullable CheckRun r, boolean empty) {
            super.updateItem(r, empty);
            getStyleClass().removeIf(c -> c.startsWith("ade-check-"));
            if (empty || r == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            setText(glyph(r.bucket()) + "  " + r.name());
            setAccessibleText(tr("ade.pr.check.spoken", bucketWord(r.bucket()), r.name()));
            getStyleClass()
                    .add("ade-check-"
                            + (r.bucket() == null ? "none" : r.bucket().toLowerCase(Locale.ROOT)));
        }
    }

    private static final class CommentCell extends ListCell<PrThreads.Thread> {
        @Override
        protected void updateItem(PrThreads.@Nullable Thread t, boolean empty) {
            super.updateItem(t, empty);
            if (empty || t == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            setWrapText(true);
            setPrefWidth(0);
            setText(commentText(t));
            setAccessibleText(commentText(t));
        }
    }
}
