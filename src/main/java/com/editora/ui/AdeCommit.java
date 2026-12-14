package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.git.GitSafety;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Commit… for an ADE session (docs/ade-worktrees.md, "Commit"; gap G3 of docs/ade-ccd-gaps-2026-12-11.md): what is
 * uncommitted in the folder the session works in (its worktree, or its project folder), the commit message drafted from
 * the session's title and its last turn, and the question that lists the files, each ticked, with the message to edit.
 * {@link AdeWaysBackFlow#commit} runs it: the plan off the FX thread with the ways back's git readings, then the
 * question, then the commit through the folder's own Git, hooks and all.
 *
 * <p>A commit here never pushes, never amends and never skips the hooks: a pre-commit hook that fails stops it, and
 * its output is shown. Only the files ticked are committed ({@code git commit --only}): a file staged in the project
 * folder and left unticked stays staged, uncommitted.
 */
final class AdeCommit {

    /** The longest first line the draft has: git's and the forges' one-line views cut there. */
    static final int SUBJECT = 72;

    /** The longest body the draft takes from the last turn. */
    static final int BODY = 600;

    /** The question's file list: its height in rows before it scrolls. */
    static final int ROWS = 10;

    /** The two letters of {@code git status --porcelain} that mean a conflict still to resolve. */
    private static final Set<String> UNMERGED = Set.of("DD", "AU", "UD", "UA", "DU", "AA", "UU");

    private static final PseudoClass WARN = PseudoClass.getPseudoClass("warn");

    private AdeCommit() {}

    /** One uncommitted file: its path from the top of the working tree and git's two status letters. */
    record Change(String path, String code) {

        /** What happened to the file, in a word, as the question lists it. */
        String what() {
            String c = code.strip();
            if (c.equals("??") || c.startsWith("A")) {
                return tr("ade.commit.added");
            }
            if (c.contains("D")) {
                return tr("ade.commit.deleted");
            }
            return tr("ade.commit.modified");
        }
    }

    /**
     * What a commit in {@code top} would take: the branch checked out and the uncommitted files, or why it cannot run
     * ({@code refusal}, nothing changed).
     */
    record Plan(
            Path top,
            String branch,
            List<Change> changes,
            @Nullable String refusal) {
        Plan {
            changes = List.copyOf(changes);
        }

        boolean refused() {
            return refusal != null;
        }

        static Plan refused(Path at, String why) {
            return new Plan(at, "", List.of(), why);
        }

        /** The paths of {@link #changes}, in order. */
        List<String> paths() {
            return changes.stream().map(Change::path).toList();
        }
    }

    /** What the question was answered with: the files ticked, in the plan's order, and the message as edited. */
    record Answer(List<String> files, String message) {
        Answer {
            files = List.copyOf(files);
        }
    }

    /**
     * The words of the question, pure data so they are tested with no dialog: the plan, the drafted message, how
     * many files under the folder have unsaved changes in an IDE window (the commit takes what is on disk), and how many
     * lines the session's change left behind ({@code leftBehind}: TODO, FIXME, XXX, HACK and NOTE comments and skipped tests, T8 of
     * docs/ade-ide-tools.md), said as a warning that never stops the commit (D6).
     */
    record Words(Plan plan, String message, int unsaved, int leftBehind) {
        /** Words with nothing left behind. */
        Words(Plan plan, String message, int unsaved) {
            this(plan, message, unsaved, 0);
        }
    }

    // --- the plan (blocking) ---------------------------------------------------------------------------------------

    /**
     * What is uncommitted in the working tree that holds {@code folder}, with the ways back's readings
     * ({@link AdeWaysBack#top}, {@link AdeWaysBack#identity}). Refuses outside a repository, on no branch, with a
     * conflict to resolve, with nothing to commit, and when git does not know who you are. Blocking.
     */
    static Plan plan(AdeWorktrees.Git git, Path folder) {
        Path top = AdeWaysBack.top(git, folder);
        if (top == null) {
            return Plan.refused(folder, tr("ade.worktree.notRepo", folder.toString()));
        }
        ProcessRunner.Result on = git.run(top, false, "symbolic-ref", "--short", "-q", "HEAD");
        String branch = on.ok() ? on.out().strip() : "";
        if (branch.isEmpty()) {
            return Plan.refused(top, tr("ade.commit.noBranch", top.toString()));
        }
        List<Change> changes = changes(git, top);
        if (changes == null) {
            return Plan.refused(top, tr("ade.back.gitFailed", "status"));
        }
        List<String> conflicted = new ArrayList<>();
        for (Change c : changes) {
            if (UNMERGED.contains(c.code())) {
                conflicted.add(c.path());
            }
        }
        if (!conflicted.isEmpty()) {
            return Plan.refused(top, tr("ade.commit.conflicts", AdeWaysBack.named(conflicted)));
        }
        if (changes.isEmpty()) {
            return Plan.refused(top, tr("ade.commit.nothing", branch));
        }
        if (AdeWaysBack.identity(git, top) == null) {
            return Plan.refused(top, tr("ade.back.noIdentity"));
        }
        return new Plan(top, branch, changes, null);
    }

    /**
     * The uncommitted files at {@code top}, staged or not, new ones included and ignored ones not, a rename as its two
     * paths ({@code --no-renames}), so committing both commits the move; null when git cannot say. Blocking.
     */
    static @Nullable List<Change> changes(AdeWorktrees.Git git, Path top) {
        ProcessRunner.Result r =
                git.run(top, false, "status", "--porcelain=v1", "-z", "--untracked-files=all", "--no-renames");
        if (!r.ok()) {
            return null;
        }
        List<Change> out = new ArrayList<>();
        for (String e : r.out().split("\u0000")) {
            if (e.length() > 3) {
                out.add(new Change(e.substring(3), e.substring(0, 2)));
            }
        }
        return out;
    }

    /**
     * Why the files {@code picked} cannot be committed as the question showed them: one is no longer uncommitted (a
     * turn or a terminal committed or undid it), or the branch changed. Null when they can. Blocking.
     */
    static @Nullable String changedSince(AdeWorktrees.Git git, Plan asked, List<String> picked) {
        Plan now = plan(git, asked.top());
        if (now.refused()) {
            return now.refusal();
        }
        if (!now.branch().equals(asked.branch()) || !now.paths().containsAll(picked)) {
            return tr("ade.commit.changedSinceAsked", asked.branch());
        }
        return null;
    }

    // --- the commit's git (pure) -----------------------------------------------------------------------------------

    /**
     * The two commands that commit {@code files} as {@code message}: {@code add -A} (new and deleted files too), then
     * {@code commit --only} on exactly those paths. Literal paths, never globs; never {@code --amend}, never
     * {@code --no-verify}. Pure.
     */
    static List<String[]> commands(List<String> files, String message) {
        List<String> add = new ArrayList<>(List.of(GitSafety.LITERAL_PATHSPECS, "add", "-A", "--"));
        add.addAll(files);
        List<String> commit =
                new ArrayList<>(List.of(GitSafety.LITERAL_PATHSPECS, "commit", "-q", "-m", message, "--only", "--"));
        commit.addAll(files);
        return List.of(add.toArray(String[]::new), commit.toArray(String[]::new));
    }

    // --- the draft (pure) ------------------------------------------------------------------------------------------

    /**
     * The message the question starts with: the session's {@code title} as its first line, at most {@link #SUBJECT}
     * characters, then a blank line and the start of {@code summary} (the last turn's reply, or the session's recap)
     * wrapped at {@link #SUBJECT}. With no title the summary's first sentence is the first line; with neither, the
     * ways back's default message. Pure.
     */
    static String draft(String title, @Nullable String summary) {
        String body = summary == null ? "" : plain(summary);
        String subject = oneLine(title);
        if (subject.isEmpty()) {
            String first = firstSentence(body);
            subject = oneLine(first);
            body = body.substring(Math.min(body.length(), first.length())).strip();
        }
        if (subject.isEmpty()) {
            subject = tr("ade.back.commitMessage");
        }
        subject = cut(subject, SUBJECT);
        if (body.length() > BODY) {
            body = cut(body, BODY);
        }
        if (body.isEmpty() || body.equalsIgnoreCase(subject)) {
            return subject;
        }
        return subject + "\n\n" + wrap(body, SUBJECT);
    }

    /** The first line of {@code message}, as git shows it. Pure. */
    static String subject(String message) {
        String s = message.strip();
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl).strip();
    }

    /**
     * {@code reply} as plain text for a commit body: the agent's {@code editora:ask} comment and other HTML comments
     * gone, code fences dropped, heading and list marks and emphasis taken off, its first paragraphs kept. Pure.
     */
    static String plain(String reply) {
        String s = reply.replaceAll("(?s)<!--.*?-->", "");
        s = s.replaceAll("(?s)```.*?(```|$)", "");
        StringBuilder out = new StringBuilder();
        for (String line : s.split("\n", -1)) {
            String l = line.strip()
                    .replaceFirst("^#{1,6}\\s+", "")
                    .replaceFirst("^[-*+]\\s+", "- ")
                    .replace("**", "")
                    .replace("__", "");
            out.append(l).append('\n');
        }
        return out.toString().replaceAll("\n{3,}", "\n\n").strip();
    }

    private static String oneLine(String s) {
        return s.replaceAll("\\s+", " ").strip();
    }

    private static String firstSentence(String body) {
        String firstPara = body.split("\n\n", 2)[0];
        int end = -1;
        for (int i = 0; i < firstPara.length() - 1; i++) {
            char c = firstPara.charAt(i);
            if ((c == '.' || c == '!' || c == '?') && Character.isWhitespace(firstPara.charAt(i + 1))) {
                end = i;
                break;
            }
        }
        return end < 0 ? firstPara : firstPara.substring(0, end + 1);
    }

    /** {@code s} cut to at most {@code max} characters, at a space when one is near the end, with "…". */
    private static String cut(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        String head = s.substring(0, max - 1);
        int space = head.lastIndexOf(' ');
        if (space > max / 2) {
            head = head.substring(0, space);
        }
        return head.stripTrailing() + "…";
    }

    /** {@code text} with each paragraph's lines wrapped at {@code width}; a list item keeps its own line. Pure. */
    static String wrap(String text, int width) {
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (out.length() > 0) {
                out.append('\n');
            }
            int col = 0;
            for (String word : line.split(" ")) {
                if (word.isEmpty()) {
                    continue;
                }
                if (col > 0 && col + 1 + word.length() > width) {
                    out.append('\n');
                    col = 0;
                } else if (col > 0) {
                    out.append(' ');
                    col++;
                }
                out.append(word);
                col += word.length();
            }
        }
        return out.toString();
    }

    // --- the question (FX) -----------------------------------------------------------------------------------------

    /**
     * Asks {@code words} over {@code owner}: the files, each ticked, and the message to edit. Commit is enabled while a
     * file is ticked and the message is not blank; Cancel holds the focus, so Enter commits nothing by itself. The
     * files ticked and the message, or empty for Cancel. Shown through {@link Dialogs#showAndWait}, so a test answers
     * it. FX thread.
     */
    static Optional<Answer> ask(@Nullable Window owner, Words words) {
        Plan plan = words.plan();
        Dialog<Answer> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.commit.title"));
        dialog.setHeaderText(tr("ade.commit.header", plan.changes().size(), plan.branch()));
        VBox body = UiZoom.spacing(new VBox(), 6);
        Label filesLabel = new Label(tr("ade.commit.files"));
        VBox rows = UiZoom.spacing(new VBox(), 2);
        List<CheckBox> boxes = new ArrayList<>();
        for (Change c : plan.changes()) {
            CheckBox box = new CheckBox(c.path() + "  ·  " + c.what());
            box.setSelected(true);
            box.setUserData(c.path());
            box.setMnemonicParsing(false);
            box.getStyleClass().add("ade-commit-file");
            boxes.add(box);
            rows.getChildren().add(box);
        }
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(UiZoom.size(22) * Math.min(ROWS, Math.max(1, boxes.size())));
        scroll.setAccessibleText(tr("ade.commit.files"));
        filesLabel.setLabelFor(scroll);
        body.getChildren().addAll(filesLabel, scroll);
        if (words.unsaved() > 0) {
            Label unsaved = new Label(tr("ade.commit.unsaved", words.unsaved()));
            unsaved.setWrapText(true);
            body.getChildren().add(unsaved);
        }
        if (words.leftBehind() > 0) { // T8: a warning only, Commit stays enabled (D6)
            Label left = new Label(tr("ade.commit.leftBehind", words.leftBehind()));
            left.setWrapText(true);
            left.getStyleClass().add("ade-commit-warn");
            body.getChildren().add(left);
        }
        TextArea message = new TextArea(words.message());
        message.setPrefRowCount(6);
        message.setWrapText(false);
        message.setAccessibleText(tr("ade.back.ask.message"));
        Label messageLabel = new Label(tr("ade.back.ask.message"));
        messageLabel.setLabelFor(message);
        Label count = new Label();
        count.getStyleClass().add("ade-commit-count");
        Runnable counted = () -> {
            int n = subject(message.getText()).length();
            count.setText(tr("ade.commit.subjectLength", n, SUBJECT));
            count.pseudoClassStateChanged(WARN, n > SUBJECT);
        };
        counted.run();
        message.textProperty().addListener((o, a, b) -> counted.run());
        ControlNames.tip(count, tr("ade.commit.subjectLength.tip", SUBJECT));
        VBox field = UiZoom.spacing(new VBox(messageLabel, message, count), 4);
        UiZoom.padding(field, 6, 0, 0, 0);
        body.getChildren().add(field);
        Label never = new Label(tr("ade.commit.never"));
        never.setWrapText(true);
        never.getStyleClass().add("ade-commit-note");
        body.getChildren().add(never);
        dialog.getDialogPane().setContent(body);
        UiZoom.minWidth(dialog.getDialogPane(), 560);
        ButtonType commit = Dialogs.action(tr("ade.commit.action"));
        ButtonType cancel = Dialogs.cancel();
        dialog.getDialogPane().getButtonTypes().setAll(commit, cancel);
        Node commitButton = dialog.getDialogPane().lookupButton(commit);
        Runnable enable = () -> commitButton.setDisable(
                message.getText().isBlank() || boxes.stream().noneMatch(CheckBox::isSelected));
        enable.run();
        message.textProperty().addListener((o, a, b) -> enable.run());
        for (CheckBox box : boxes) {
            box.selectedProperty().addListener((o, a, b) -> enable.run());
        }
        Dialogs.defaultTo(dialog, cancel); // Enter never commits by itself
        dialog.setResultConverter(b -> {
            if (b != commit) {
                return null;
            }
            List<String> picked = new ArrayList<>();
            for (CheckBox box : boxes) {
                if (box.isSelected() && box.getUserData() instanceof String path) {
                    picked.add(path);
                }
            }
            return new Answer(picked, message.getText().strip());
        });
        dialog.setOnShown(e -> message.requestFocus());
        return Dialogs.showAndWait(dialog)
                .filter(a -> !a.files().isEmpty() && !a.message().isBlank());
    }

    /**
     * What git said about a commit that failed: its errors, then what it wrote to standard output (a hook may write
     * either), or its exit code when it said nothing. Pure.
     */
    static String output(ProcessRunner.Result r) {
        String err = r.err() == null ? "" : r.err().strip();
        String out = r.out() == null ? "" : r.out().strip();
        String both = err.isEmpty() ? out : out.isEmpty() ? err : err + "\n" + out;
        return both.isEmpty() ? "git exit " + r.exit() : both;
    }

    /**
     * Shows why a commit did not go through: git's own words, a failing hook's output among them, in a box that can
     * be read, scrolled and copied. FX thread; does not wait.
     */
    static void showFailure(@Nullable Window owner, String branch, String output) {
        Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.commit.title"));
        dialog.setHeaderText(tr("ade.commit.failed", branch));
        TextArea text = new TextArea(output);
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefRowCount(12);
        text.setAccessibleText(tr("ade.commit.failed.output"));
        Label label = new Label(tr("ade.commit.failed.output"));
        label.setLabelFor(text);
        dialog.getDialogPane().setContent(UiZoom.spacing(new VBox(label, text), 4));
        UiZoom.minWidth(dialog.getDialogPane(), 560);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        Dialogs.show(dialog);
    }
}
