package com.editora.ui;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.editor.UiZoom;
import com.editora.github.IssueListParser;
import com.editora.github.IssueViewParser;
import com.editora.session.SessionExtras;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Start from an issue (round-2 idea 10, docs/ade-sessions.md, "Start from an issue"): what an issue picked for a new
 * session becomes. Its text is an editable chip ({@link AgentMention.Kind#ISSUE}) sent with the first prompt, marked as
 * the issue's text and not the user's instructions ({@link #sent}); the session's worktree branch is named after it
 * ({@link #branchTask}: {@code <prefix>12-fix-the-cart-total}, the next free {@code -2}, {@code -3} when taken); the
 * session is titled after it, and the pull request it opens closes it ({@link #closes}). Pure but for {@link #edit}.
 */
final class AdeIssues {

    private AdeIssues() {}

    /**
     * Most characters of an issue's description the chip carries: a long issue is cut at a line's end within this,
     * and the chip says how much was left out and that the address has it all.
     */
    static final int MAX_BODY_CHARS = 8_000;

    /** The tag the issue's text is sent between, so the agent can tell where it ends. */
    static final String TAG = "issue";

    /** Matches an issue with its title, labels or number ({@code 12}, {@code #12}); a blank query matches all. */
    static boolean matches(IssueListParser.Issue issue, @Nullable String query) {
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return true;
        }
        String digits = q.startsWith("#") ? q.substring(1) : q;
        if (!digits.isEmpty()
                && digits.chars().allMatch(Character::isDigit)
                && String.valueOf(issue.number()).startsWith(digits)) {
            return true;
        }
        if (issue.title().toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        for (String label : issue.labels()) {
            if (label.toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }

    /** The chip of {@code issue}: "#12 Fix the cart total", its address as the detail, its {@link #text} to send. */
    static AgentMention chip(IssueViewParser.IssueDetail issue) {
        return new AgentMention(
                AgentMention.Kind.ISSUE,
                "#" + issue.number() + " " + issue.title().strip(),
                issue.url(),
                null,
                issue.number(),
                text(issue));
    }

    /**
     * What the chip carries of {@code issue}, for the user to read and edit before it is sent: its number and title,
     * its address, its labels and author, then its description, cut at {@link #MAX_BODY_CHARS}. Pure.
     */
    static String text(IssueViewParser.IssueDetail issue) {
        StringBuilder out = new StringBuilder("#")
                .append(issue.number())
                .append(' ')
                .append(issue.title().strip());
        if (!issue.url().isBlank()) {
            out.append('\n').append(issue.url().strip());
        }
        List<String> about = new java.util.ArrayList<>();
        if (!issue.labels().isEmpty()) {
            about.add(tr("ade.issue.text.labels", String.join(", ", issue.labels())));
        }
        if (!issue.authorLogin().isBlank()) {
            about.add(tr("ade.issue.text.author", issue.authorLogin()));
        }
        if (!about.isEmpty()) {
            out.append('\n').append(String.join(" · ", about));
        }
        out.append("\n\n").append(body(issue.body()));
        return out.toString();
    }

    /** The description, cut at a line's end within {@link #MAX_BODY_CHARS}, or a word that there is none. Pure. */
    static String body(@Nullable String body) {
        String text = body == null ? "" : body.strip().replace("\r\n", "\n");
        if (text.isEmpty()) {
            return tr("ade.issue.text.noBody");
        }
        if (text.length() <= MAX_BODY_CHARS) {
            return text;
        }
        int cut = text.lastIndexOf('\n', MAX_BODY_CHARS);
        if (cut < MAX_BODY_CHARS / 2) {
            cut = MAX_BODY_CHARS; // one long paragraph: cut where the cap is
        }
        return text.substring(0, cut).stripTrailing() + "\n\n" + tr("ade.issue.text.cut", text.length() - cut);
    }

    /**
     * What chip {@code m} sends: a line that says the text is the issue's, as its authors wrote it, and not the
     * user's instructions; then the text between {@code <issue>} tags, any closing tag in it defused so the text
     * cannot end the block early. Pure.
     */
    static String sent(AgentMention m) {
        String text = m.text() == null ? "" : m.text();
        String close = "</" + TAG + ">";
        String safe = text.replace(close, "<\\/" + TAG + ">");
        return tr("ade.issue.sent", "#" + m.line(), m.detail().isBlank() ? "-" : m.detail())
                + "\n<" + TAG + " number=\"" + m.line() + "\">\n"
                + safe.strip()
                + "\n" + close;
    }

    /** The issue among {@code attached} (the first, there is one), or null. */
    static @Nullable AgentMention issueOf(List<AgentMention> attached) {
        for (AgentMention m : attached) {
            if (m.kind() == AgentMention.Kind.ISSUE && m.line() > 0) {
                return m;
            }
        }
        return null;
    }

    /** The issue's title as its chip names it (after "#12 "). Pure. */
    static String titleOf(AgentMention issue) {
        String prefix = "#" + issue.line() + " ";
        String label = issue.label();
        return label.startsWith(prefix) ? label.substring(prefix.length()).strip() : label.strip();
    }

    /**
     * What a session's worktree branch is named from: the issue attached when there is one ({@link #branchTask(int,
     * String)}), else the first prompt, as before. A name made from it is not one the user typed, so a taken one
     * becomes {@code -2}, {@code -3} instead of refusing the start. Pure.
     */
    static String branchTask(String prompt, List<AgentMention> attached) {
        AgentMention issue = issueOf(attached);
        return issue == null ? prompt : branchTask(issue.line(), titleOf(issue));
    }

    /**
     * The words an issue's branch is named from: its number then its title ({@code 12 Fix the cart total} →
     * {@code 12-fix-the-cart-total} through {@link AgentWorktrees#name}); {@code issue 12} for a title with no ASCII
     * letter or digit, which the number alone would name too thinly. Pure.
     */
    static String branchTask(int number, String title) {
        String task = number + " " + (title == null ? "" : title.strip());
        return AgentWorktrees.name(task).equals(String.valueOf(number)) ? "issue " + number : task;
    }

    /** The branch name an issue gives (after the prefix): {@code 12-fix-the-cart-total}. Pure. */
    static String branchName(int number, String title) {
        return AgentWorktrees.name(branchTask(number, title));
    }

    /** The prompt put in an empty field when an issue is picked, for the user to keep or type over. */
    static String prompt(AgentMention issue) {
        return tr("ade.issue.prompt", "#" + issue.line());
    }

    /** What the catalog keeps of the issue a session starts from; null when none is attached. */
    static SessionExtras.@Nullable IssueLink link(List<AgentMention> attached) {
        AgentMention issue = issueOf(attached);
        return issue == null ? null : new SessionExtras.IssueLink(issue.line(), titleOf(issue), issue.detail());
    }

    /**
     * The line a pull request's description gets so that merging it closes {@code number}: {@code Closes #12}, which
     * GitHub and GitLab both read. Never translated: the forges read the English keyword. Pure.
     */
    static String closes(int number) {
        return "Closes #" + number;
    }

    /**
     * {@code body} with {@link #closes} on a line of its own after it, unless it says so already (the user kept it in
     * an edit, or the recap had it). Pure.
     */
    static String withCloses(String body, int number) {
        String line = closes(number);
        String text = body == null ? "" : body.strip();
        if (text.toLowerCase(Locale.ROOT).contains(line.toLowerCase(Locale.ROOT))) {
            return text;
        }
        return text.isEmpty() ? line : text + "\n\n" + line;
    }

    /** {@code m} carrying {@code text} instead. */
    static AgentMention withText(AgentMention m, String text) {
        return new AgentMention(m.kind(), m.label(), m.detail(), m.path(), m.line(), text);
    }

    /**
     * Edit issue text: the chip's text in a box over {@code owner}, for the user to cut or add to before it is sent.
     * Empty when cancelled or left as it was.
     */
    static Optional<AgentMention> edit(@Nullable Window owner, AgentMention m) {
        Dialog<String> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.issue.edit.title", "#" + m.line()));
        dialog.setHeaderText(null);
        ButtonType save = new ButtonType(tr("ade.issue.edit.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, Dialogs.cancel());
        Label note = new Label(tr("ade.issue.edit.note"));
        note.setWrapText(true);
        note.getStyleClass().add("ade-placeholder");
        TextArea box = new TextArea(m.text() == null ? "" : m.text());
        box.setWrapText(true);
        box.setPrefRowCount(16);
        box.setAccessibleText(tr("ade.issue.edit.title", "#" + m.line()));
        com.editora.command.TextInputKeymap.installShared(box);
        VBox content = UiZoom.spacing(new VBox(note, box), 8);
        UiZoom.prefWidth(content, 560);
        dialog.getDialogPane().setContent(content);
        dialog.setOnShown(e -> javafx.application.Platform.runLater(box::requestFocus));
        dialog.setResultConverter(b -> b == save ? box.getText() : null);
        return Dialogs.showAndWait(dialog)
                .filter(text -> !text.equals(m.text()))
                .map(text -> withText(m, text));
    }
}
