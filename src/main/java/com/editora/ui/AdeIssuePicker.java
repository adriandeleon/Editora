package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.github.Forge;
import com.editora.github.GitHubListQuery;
import com.editora.github.GitHubService;
import com.editora.github.IssueListParser;
import com.editora.github.IssueViewParser;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Start from an issue's picker (round-2 idea 10, docs/ade-sessions.md, "Start from an issue"): the open issues of a
 * project's repository on its forge, newest first, narrowed as the filter is typed (by number, title or label). Enter
 * picks the row chosen; with none listed it asks the forge: for issue {@code #N} when a number is typed (a closed one
 * too), else a search of all its open issues. The issue picked is read with its text and handed on as a chip
 * ({@link AdeIssues#chip}). Nothing is asked of the forge before the picker opens. With no forge, its client missing or
 * signed out, or no network, the status line says so, as the PR pane does. FX thread.
 */
final class AdeIssuePicker {

    /** Most issues the picker lists before a search: a picker has no "load more" row. */
    static final int LIMIT = 100;

    private final Path folder;
    private final AdePrHost host;
    private final Consumer<AgentMention> picked;

    /** Narrows the list; Enter picks, or asks the forge when nothing is listed. */
    final TextField filter = new TextField();
    /** The issues listed. */
    final ListView<IssueListParser.Issue> list = new ListView<>();
    /** What the picker is doing, or why it has nothing: reading, no forge, signed out, no network, none open. */
    final Label status = new Label();

    private final VBox content;
    /** The forge the folder's repository is on, once {@link #load} found it ready; null before, or when it is not. */
    private @Nullable Forge forge;
    /** What the forge listed (or found, for {@link #searched}). */
    private List<IssueListParser.Issue> all = List.of();
    /** The search the forge last answered ({@code ""}: the open issues): its rows are shown as it found them. */
    private String searched = "";
    /** Counts the forge's calls, so a late answer to an earlier one is dropped. */
    private int asked;

    /**
     * A picker for {@code folder}'s repository, through {@code host}; {@code picked} gets the issue chosen, read with
     * its text.
     */
    AdeIssuePicker(Path folder, AdePrHost host, Consumer<AgentMention> picked) {
        this.folder = folder;
        this.host = host;
        this.picked = picked;
        filter.setPromptText(tr("ade.issue.filter"));
        filter.setAccessibleText(tr("ade.issue.filter"));
        ControlNames.tip(filter, tr("ade.issue.filter.tip"));
        filter.setAccessibleHelp(tr("ade.issue.filter.tip"));
        filter.textProperty().addListener((o, was, now) -> show());
        filter.addEventFilter(KeyEvent.KEY_PRESSED, this::onFilterKey);
        list.setAccessibleText(tr("ade.issue.list"));
        list.setPrefHeight(UiZoom.px(280));
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(IssueListParser.@Nullable Issue issue, boolean empty) {
                super.updateItem(issue, empty);
                setText(empty || issue == null ? null : rowText(issue));
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                pickChosen();
            }
        });
        list.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                pickChosen();
            }
        });
        status.setWrapText(true);
        status.getStyleClass().add("ade-placeholder");
        status.managedProperty().bind(status.visibleProperty());
        content = UiZoom.spacing(new VBox(filter, status, list), 8);
        VBox.setVgrow(list, Priority.ALWAYS);
        UiZoom.prefWidth(content, 520);
    }

    /** A row: "#12 Fix the cart total", then its labels in brackets. Pure. */
    static String rowText(IssueListParser.Issue issue) {
        String row = tr("ade.start.issue.row", String.valueOf(issue.number()), issue.title());
        return issue.labels().isEmpty() ? row : row + "  [" + String.join(", ", issue.labels()) + "]";
    }

    /** The picker's fields: the filter, the status line and the list. */
    VBox content() {
        return content;
    }

    /** Lists the open issues: which forge the repository is on first, then its open issues there, newest first. */
    void load() {
        int call = ++asked;
        say(tr("ade.issue.reading"));
        host.where(folder, where -> {
            if (call != asked) {
                return;
            }
            Forge on = where.forge();
            if (on == null || !where.ready()) {
                forge = null;
                say(AdePr.problemText(where));
                return;
            }
            forge = on;
            host.issues(folder, on, GitHubListQuery.open(LIMIT), r -> listed(call, on, "", r));
        });
    }

    private void listed(int call, Forge on, String search, GitHubService.IssueListResult r) {
        if (call != asked) {
            return;
        }
        if (!r.ok()) {
            say(tr("ade.issue.listFailed", firstLine(r.error())));
            return;
        }
        all = List.copyOf(r.issues());
        searched = search;
        show();
        if (all.isEmpty()) {
            say(
                    search.isEmpty()
                            ? tr("ade.start.issue.none", on.displayName())
                            : tr("ade.issue.searchNone", search, on.displayName()));
        }
    }

    /** Lists what the filter matches; a search's rows as the forge found them while its words are in the filter. */
    private void show() {
        String q = filter.getText() == null ? "" : filter.getText().strip();
        List<IssueListParser.Issue> rows = new ArrayList<>();
        for (IssueListParser.Issue i : all) {
            if ((!searched.isEmpty() && q.equals(searched)) || AdeIssues.matches(i, q)) {
                rows.add(i);
            }
        }
        list.getItems().setAll(rows);
        if (!rows.isEmpty()) {
            list.getSelectionModel().selectFirst();
            say(null);
        } else if (forge != null && !q.isEmpty()) {
            say(
                    GitHubListQuery.itemNumber(q) > 0
                            ? tr("ade.issue.enterReads", "#" + GitHubListQuery.itemNumber(q), forge.displayName())
                            : tr("ade.issue.enterSearches", forge.displayName()));
        }
    }

    private void onFilterKey(KeyEvent e) {
        if (e.getCode() == KeyCode.DOWN && !list.getItems().isEmpty()) {
            e.consume();
            list.requestFocus();
        } else if (e.getCode() == KeyCode.ENTER) {
            e.consume();
            enter();
        }
    }

    /**
     * Enter in the filter: the row chosen when one is listed; else issue {@code #N} for a number, or a search of the
     * forge's open issues for words.
     */
    void enter() {
        if (!list.getItems().isEmpty()) {
            pickChosen();
            return;
        }
        Forge on = forge;
        String q = filter.getText() == null ? "" : filter.getText().strip();
        if (on == null || q.isEmpty()) {
            return;
        }
        int number = GitHubListQuery.itemNumber(q);
        if (number > 0) {
            read(number, null);
            return;
        }
        int call = ++asked;
        say(tr("ade.issue.searching", on.displayName()));
        host.issues(folder, on, GitHubListQuery.open(LIMIT).searching(q), r -> listed(call, on, q, r));
    }

    /** Picks the row chosen in the list (the first when none is). */
    void pickChosen() {
        IssueListParser.Issue row = list.getSelectionModel().getSelectedItem();
        if (row == null && !list.getItems().isEmpty()) {
            row = list.getItems().getFirst();
        }
        if (row != null) {
            pick(row);
        }
    }

    /** Picks {@code row}: the issue is read with its text, then handed on. */
    void pick(IssueListParser.Issue row) {
        read(row.number(), row);
    }

    /**
     * Reads issue {@code number} with its text and hands its chip on. When it cannot be read and the list had it
     * ({@code row}), the chip carries what the row knew and says the text could not be read; else the status line says
     * why and nothing is picked.
     */
    private void read(int number, IssueListParser.@Nullable Issue row) {
        Forge on = forge;
        if (on == null) {
            return;
        }
        int call = ++asked;
        say(tr("ade.issue.readingOne", "#" + number));
        host.issue(folder, on, number, r -> {
            if (call != asked) {
                return;
            }
            IssueViewParser.IssueDetail issue = r.issue();
            if (issue != null) {
                say(null);
                picked.accept(AdeIssues.chip(issue));
            } else if (row != null) {
                say(null);
                IssueViewParser.IssueDetail known = IssueViewParser.IssueDetail.of(row);
                picked.accept(AdeIssues.chip(new IssueViewParser.IssueDetail(
                        known.number(),
                        known.title(),
                        tr("ade.issue.text.unread"),
                        known.authorLogin(),
                        known.state(),
                        known.labels(),
                        known.url())));
            } else {
                say(tr("ade.issue.readFailed", "#" + number, firstLine(r.error())));
            }
        });
    }

    private void say(@Nullable String text) {
        status.setText(text == null ? "" : text);
        status.setVisible(text != null && !text.isEmpty());
    }

    private static String firstLine(@Nullable String text) {
        String t = text == null ? "" : text.strip();
        String first = t.lines().findFirst().orElse("").strip();
        return first.isEmpty() ? tr("ade.issue.noAnswer") : first;
    }

    /** Test seam: answers in place of the dialog, given the picker (load it and pick); null shows the dialog. */
    static volatile java.util.function.@Nullable Consumer<AdeIssuePicker> shownForTest;

    /**
     * Shows the picker over {@code owner} for {@code folder}'s repository; {@code picked} gets the issue chosen, read
     * with its text, and the picker closes. Esc or Cancel closes it with nothing picked.
     */
    static void show(@Nullable Window owner, Path folder, AdePrHost host, Consumer<AgentMention> picked) {
        Consumer<AdeIssuePicker> seam = shownForTest;
        if (seam != null) {
            seam.accept(new AdeIssuePicker(folder, host, picked));
            return;
        }
        Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.issue.title"));
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().add(Dialogs.cancel());
        AdeIssuePicker picker = new AdeIssuePicker(folder, host, chip -> {
            picked.accept(chip);
            dialog.setResult(ButtonType.OK);
            dialog.close();
        });
        dialog.getDialogPane().setContent(picker.content());
        dialog.setResizable(true);
        dialog.setOnShown(e -> javafx.application.Platform.runLater(picker.filter::requestFocus));
        picker.load();
        Dialogs.showAndWait(dialog);
    }
}
