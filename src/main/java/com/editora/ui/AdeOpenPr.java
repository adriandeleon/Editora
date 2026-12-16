package com.editora.ui;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrDraft;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Open PR for an ADE chat (item 4 of docs/ade-ux-comparison-2026-12.md; docs/ade-side-panes.md, "Open PR"): finds the
 * forge and the branch, asks with the title and description drafted from the chat (both editable) and says whether
 * the branch is pushed first, then pushes it and opens the pull request against the chat's base through the Forge
 * layer. The number and the forge go on the chat's catalog record. Nothing is pushed or created before the user says
 * so, and with no forge, no sign-in or no remote it says what is missing. FX thread.
 */
final class AdeOpenPr {

    /**
     * An AI review's findings still open on the branch (docs/ade-side-panes.md, "AI review"): Open PR warns of them
     * and offers Review First, which shows them instead of opening the pull request.
     */
    interface Findings {
        /** Hands {@code done}, on the FX thread, how many agent findings are open in {@code folder}'s repository. */
        void open(Path folder, IntConsumer done);

        /** Shows the findings: the Diff pane, where each has Fix and Dismiss. */
        void show();
    }

    /** No findings source: Open PR warns of nothing. */
    static final Findings NO_FINDINGS = new Findings() {
        @Override
        public void open(Path folder, IntConsumer done) {
            done.accept(0);
        }

        @Override
        public void show() {}
    };

    /**
     * What the question shows: the draft, the branch and its base, the forge, whether it pushes first, and how many
     * AI review findings are still open ({@code findings}).
     */
    record Ask(
            PrDraft.Draft draft, String branch, String base, String remote, Forge forge, boolean push, int findings) {}

    private final AdePrHost host;
    private final Supplier<AdeWindow.Echo> echo;
    private final Supplier<@Nullable Window> owner;
    private final KeymapManager keymap;
    private final BiConsumer<String, UnaryOperator<SessionRecord>> write;
    private final Runnable opened;
    private boolean running;

    /** Where the open AI review findings are counted and shown; set by the window. */
    Findings findings = NO_FINDINGS;

    /** Whether the question was answered with Review First: the findings are shown and nothing is opened. */
    boolean reviewFirst;

    /** Whether the question's Draft box was ticked: the pull request opens as a draft (ADE UI/UX review, W27). */
    boolean asDraft;

    /** Test seam: answers the question instead of showing it. */
    @Nullable
    Function<Ask, Optional<PrDraft.Draft>> askForTest;

    /**
     * @param write changes a chat's catalog record (through the ordered catalog chain)
     * @param opened a pull request was opened whose number could not be read: the watch reads again (one whose number
     *     was read changes the record, which the watch hears)
     */
    AdeOpenPr(
            AdePrHost host,
            Supplier<AdeWindow.Echo> echo,
            Supplier<@Nullable Window> owner,
            KeymapManager keymap,
            BiConsumer<String, UnaryOperator<SessionRecord>> write,
            Runnable opened) {
        this.host = host;
        this.echo = echo;
        this.owner = owner;
        this.keymap = keymap;
        this.write = write;
        this.opened = opened;
    }

    /** Whether an Open PR is under way (its question, push or create). */
    boolean running() {
        return running;
    }

    /** Opens a pull request for {@code record}, which works in {@code folder}. */
    void open(@Nullable SessionRecord record, @Nullable Path folder) {
        AdeWindow.Echo out = echo.get();
        if (record == null || folder == null) {
            out.say(tr("ade.pr.open.noSession"));
            return;
        }
        if (record.prNumber() > 0) {
            out.say(tr("ade.pr.open.exists", AdePr.mark(forgeOf(record), record.prNumber())));
            return;
        }
        if (running) {
            return;
        }
        running = true;
        out.say(tr("ade.pr.open.checking"));
        host.where(folder, where -> {
            Forge forge = where.forge();
            if (!where.ready() || forge == null) {
                failed(AdePr.problemText(where));
                return;
            }
            host.branch(folder, record.branch(), record.baseBranch(), b -> asked(record, folder, forge, b));
        });
    }

    private void asked(SessionRecord record, Path folder, Forge forge, AdePr.Branch b) {
        String why = !b.error().isEmpty()
                ? b.error()
                : !b.named()
                        ? tr("ade.pr.open.noBranch")
                        : b.remote().isEmpty()
                                ? tr("ade.pr.problem.noRemote")
                                : b.base().isBlank()
                                        ? tr("ade.pr.open.noBase", b.name())
                                        : b.ahead() == 0 ? tr("ade.pr.open.nothing", b.name(), b.base()) : "";
        if (!why.isEmpty()) {
            failed(why);
            return;
        }
        findings.open(folder, open -> question(record, folder, forge, b, open));
    }

    private void question(SessionRecord record, Path folder, Forge forge, AdePr.Branch b, int open) {
        Ask ask = new Ask(AdePr.draft(record, b), b.name(), b.base(), b.remote(), forge, !b.pushed(), open);
        echo.get().say(null);
        asDraft = false;
        reviewFirst = false;
        Function<Ask, Optional<PrDraft.Draft>> seam = askForTest;
        Optional<PrDraft.Draft> answer = seam != null ? seam.apply(ask) : show(ask);
        if (reviewFirst) {
            running = false;
            echo.get().say(tr("ade.aiReview.prReviewFirst"));
            findings.show();
            return;
        }
        if (answer.isEmpty() || answer.get().title().isBlank()) {
            running = false;
            return;
        }
        PrDraft.Draft draft = answer.get();
        if (ask.push()) {
            echo.get().say(tr("ade.pr.open.pushing", b.name()));
            host.push(folder, b.name(), r -> {
                if (r.ok()) {
                    create(record, folder, forge, ask, draft);
                } else {
                    failed(withDetail(tr("ade.pr.open.pushFailed", b.name()), r));
                }
            });
        } else {
            create(record, folder, forge, ask, draft);
        }
    }

    private void create(SessionRecord record, Path folder, Forge forge, Ask ask, PrDraft.Draft draft) {
        echo.get().say(tr("ade.pr.open.creating"));
        PrCreateArgs.Request request =
                new PrCreateArgs.Request(draft.title(), draft.body(), ask.base(), asDraft, "", "", "");
        host.create(folder, forge, request, r -> {
            if (!r.ok()) {
                failed(withDetail(forge.tr("status.github.createFailed"), r));
                return;
            }
            running = false;
            int number = AdePr.numberFrom(r.out());
            if (number > 0) {
                write.accept(record.id(), rec -> rec.withPullRequest(number, forge.id()));
                echo.get().say(tr("ade.pr.open.created", AdePr.mark(forge, number)));
            } else {
                echo.get().say(tr("ade.pr.open.createdNoNumber"));
                opened.run(); // nothing changes on the record: the watch reads the branch's pull request again
            }
        });
    }

    private void failed(String text) {
        running = false;
        echo.get().error(text);
    }

    private static String withDetail(String summary, ProcessRunner.Result r) {
        String detail = r.message() == null ? "" : r.message().strip();
        String first = detail.lines().findFirst().orElse("");
        return first.isEmpty() ? summary : tr("ade.pr.open.withDetail", summary, first);
    }

    private static @Nullable Forge forgeOf(SessionRecord record) {
        for (Forge f : Forge.values()) {
            if (f.id().equals(record.forge())) {
                return f;
            }
        }
        return null;
    }

    /** The question: the title and description, editable; where it goes; whether it pushes first. */
    private Optional<PrDraft.Draft> show(Ask ask) {
        Dialog<PrDraft.Draft> dialog = Dialogs.styled(new Dialog<>());
        Window w = owner.get();
        if (w != null) {
            dialog.initOwner(w);
        }
        dialog.setTitle(tr("ade.pr.open.title"));
        dialog.setHeaderText(null);
        TextField title = new TextField(ask.draft().title());
        title.setPrefColumnCount(40);
        title.setAccessibleText(tr("dialog.createPr.titleLabel"));
        TextInputKeymap.install(title, keymap);
        TextArea body = new TextArea(ask.draft().body());
        body.setPrefRowCount(8);
        body.setWrapText(true);
        body.setAccessibleText(tr("dialog.createPr.bodyLabel"));
        TextInputKeymap.install(body, keymap);
        Label where = new Label(
                tr("ade.pr.open.where", ask.branch(), ask.base(), ask.forge().displayName()));
        where.setWrapText(true);
        GridPane grid = Dialogs.labelColumn(new GridPane());
        grid.add(new Label(tr("dialog.createPr.titleLabel")), 0, 0);
        grid.add(title, 1, 0);
        grid.add(new Label(tr("dialog.createPr.bodyLabel")), 0, 1);
        grid.add(body, 1, 1);
        grid.add(where, 1, 2);
        if (ask.push()) {
            Label push = new Label(tr("ade.pr.open.willPush", ask.branch(), ask.remote()));
            push.setWrapText(true);
            grid.add(push, 1, 3);
        }
        CheckBox draftBox = new CheckBox(tr("ade.pr.open.draft")); // W27: it always opened ready for review
        grid.add(draftBox, 1, 4);
        if (ask.findings() > 0) {
            Label open = new Label(tr("ade.aiReview.prOpenFindings", ask.findings()));
            open.setWrapText(true);
            grid.add(open, 1, 5);
        }
        GridPane.setHgrow(title, Priority.ALWAYS);
        GridPane.setHgrow(body, Priority.ALWAYS);
        dialog.getDialogPane().setContent(grid);
        ButtonType go = Dialogs.action(tr(ask.push() ? "ade.pr.open.pushAndOpen" : "ade.pr.open.button"));
        ButtonType first = new ButtonType(tr("ade.aiReview.prReviewFirstButton"), ButtonBar.ButtonData.OTHER);
        if (ask.findings() > 0) {
            dialog.getDialogPane().getButtonTypes().setAll(go, first, Dialogs.cancel());
        } else {
            dialog.getDialogPane().getButtonTypes().setAll(go, Dialogs.cancel());
        }
        Node goButton = dialog.getDialogPane().lookupButton(go);
        goButton.disableProperty().bind(title.textProperty().isEmpty());
        dialog.setResultConverter(b -> {
            asDraft = b == go && draftBox.isSelected();
            reviewFirst = b == first;
            return b == go ? new PrDraft.Draft(title.getText().strip(), body.getText()) : null;
        });
        dialog.setOnShown(e -> title.requestFocus());
        return Dialogs.showAndWait(dialog);
    }
}
