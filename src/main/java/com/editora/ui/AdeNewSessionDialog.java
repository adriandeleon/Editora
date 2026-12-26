package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.editora.agent.AcpAgentRegistry;
import com.editora.base.PathDisplay;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's New session dialog (docs/ade-ui-design.md, screen 5): the project the chat works in, whether it gets a
 * worktree of its own, the agent it talks to, the model and mode it starts in, and an optional first prompt, sent as
 * the chat starts. Enter
 * starts, in First prompt too (Ctrl+Enter as well; Shift+Enter adds a line there, as in the composer), Esc cancels,
 * Space flips the worktree switch when it has the focus (KBD-18).
 *
 * <p>The Project combo lists the IDE's projects by name in the sessions sidebar's order, then the other folders the
 * catalog knows, then no project; Other folder… picks one more (docs/ade-projects.md, section 3). It shows the name;
 * its tooltip and accessible text say the path. Started from a sidebar heading, the dialog opens on that heading's
 * project with the focus in First prompt; with nothing selected, on the window's project, else the IDE's active one,
 * else the one used last ({@link Places#fallback}).
 *
 * <p>The worktree row ({@link AdeWorktreeChoice}) shows only for a folder in a Git repository, set as the project's
 * last session chose, on for a project with none (decision 3 of docs/ade-plan.md): the chat then works on a branch
 * {@code agent/<name>} of its own, cut from the base (docs/ade-worktrees.md). The name comes from the first prompt
 * unless one is typed, and the row says it before Start; the base is the branch the project has checked out unless
 * another is picked or typed.
 *
 * <p>The Model and Mode rows offer what the agent offered when it last ran in the ADE (an agent's lists are known only
 * after {@code session/new}; the Claude Code CLI's modes before it ever ran), after the agent's own default; each is
 * set as the agent's last choice here was ({@link AdeAgentChoices#offer}). The chat's agent is put in them right after
 * its session opens, before the first prompt (docs/ade-sessions.md, "Mode and model"). FX thread.
 */
final class AdeNewSessionDialog {

    /**
     * What the user asked for: {@code folder} null for a chat with no project (it gets a private folder);
     * {@code worktree} whether the chat gets a worktree of its own, on {@code agent/<branchName>} ({@code branchName}
     * blank: named from the prompt), cut from {@code baseBranch} (blank: the branch the project has checked out);
     * {@code attachments} what the first prompt attaches (a pasted screenshot, a dropped file: the start screen's);
     * {@code objective} the objective the chat starts for, its outcome the first prompt (the start screen's composer,
     * docs/design/ade/gap-analysis.md §9, O2), null for none.
     */
    record Request(
            @Nullable Path folder,
            AcpAgentRegistry.AgentDef agent,
            String prompt,
            boolean worktree,
            String branchName,
            String baseBranch,
            @Nullable String model,
            @Nullable String mode,
            List<Path> extraFolders,
            @Nullable String forkFrom,
            List<AgentMention> attachments,
            AdeObjectives.@Nullable Draft objective) {

        Request {
            extraFolders = List.copyOf(extraFolders);
            attachments = List.copyOf(attachments);
        }

        /** A chat for no objective. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch,
                @Nullable String model,
                @Nullable String mode,
                List<Path> extraFolders,
                @Nullable String forkFrom,
                List<AgentMention> attachments) {
            this(
                    folder,
                    agent,
                    prompt,
                    worktree,
                    branchName,
                    baseBranch,
                    model,
                    mode,
                    extraFolders,
                    forkFrom,
                    attachments,
                    null);
        }

        /** This request, the chat starting for {@code draft} (null: for none). */
        Request withObjective(AdeObjectives.@Nullable Draft draft) {
            return new Request(
                    folder,
                    agent,
                    prompt,
                    worktree,
                    branchName,
                    baseBranch,
                    model,
                    mode,
                    extraFolders,
                    forkFrom,
                    attachments,
                    draft);
        }

        /** A chat whose first prompt attaches nothing. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch,
                @Nullable String model,
                @Nullable String mode,
                List<Path> extraFolders,
                @Nullable String forkFrom) {
            this(
                    folder,
                    agent,
                    prompt,
                    worktree,
                    branchName,
                    baseBranch,
                    model,
                    mode,
                    extraFolders,
                    forkFrom,
                    List.of());
        }

        /** This request, its first prompt attaching {@code more}. */
        Request withAttachments(List<AgentMention> more) {
            return new Request(
                    folder,
                    agent,
                    prompt,
                    worktree,
                    branchName,
                    baseBranch,
                    model,
                    mode,
                    extraFolders,
                    forkFrom,
                    more,
                    objective);
        }

        /** Whether the first prompt has anything to send: words, or something attached. */
        boolean hasFirstPrompt() {
            return !prompt.isBlank() || !attachments.isEmpty();
        }

        /** A chat with {@code extraFolders} (G16) that starts fresh, its agent's conversation empty. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch,
                @Nullable String model,
                @Nullable String mode,
                List<Path> extraFolders) {
            this(folder, agent, prompt, worktree, branchName, baseBranch, model, mode, extraFolders, null);
        }

        /**
         * A chat with no extra folders; {@code forkFrom}, when set, is the agent session whose conversation a side
         * session starts with (G6, the Claude Code CLI only).
         */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch,
                @Nullable String model,
                @Nullable String mode,
                @Nullable String forkFrom) {
            this(folder, agent, prompt, worktree, branchName, baseBranch, model, mode, List.of(), forkFrom);
        }

        /** A chat with no extra folders that starts fresh. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch,
                @Nullable String model,
                @Nullable String mode) {
            this(folder, agent, prompt, worktree, branchName, baseBranch, model, mode, List.of(), null);
        }

        /** A chat that starts in the agent's own model and mode. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch) {
            this(folder, agent, prompt, worktree, branchName, baseBranch, null, null);
        }

        /** A chat in {@code folder} itself, with no worktree of its own. */
        Request(@Nullable Path folder, AcpAgentRegistry.AgentDef agent, String prompt) {
            this(folder, agent, prompt, false, "", "");
        }

        /** A chat with a worktree (or not) cut from the branch the project has checked out. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName) {
            this(folder, agent, prompt, worktree, branchName, "");
        }
    }

    /**
     * One entry of the Project combo: an IDE project ({@code project}), another folder the catalog knows, or no project
     * ({@code folder} null: the chat gets a private folder).
     */
    record Choice(String name, @Nullable Path folder, boolean project) {

        /** No project: a private, empty folder. */
        static Choice none() {
            return new Choice(tr("ade.newSession.noProject"), null, false);
        }

        /** A folder that is no IDE project, named by its path. */
        static Choice folder(Path folder) {
            return new Choice(AdeSessionList.folderLabel(folder.toString()), folder, false);
        }

        /** Whether this is {@code folder}'s entry. */
        boolean is(@Nullable Path other) {
            Path f = folder;
            return f == null
                    ? other == null
                    : other != null && AdeProjects.key(f).equals(AdeProjects.key(other));
        }
    }

    /**
     * What the Project combo offers: {@code choices} in order, {@code chosen} preselected (one of them), and whether the
     * focus starts in First prompt ({@code toPrompt}: the dialog was opened from a project's heading).
     */
    record Places(List<Choice> choices, Choice chosen, boolean toPrompt) {

        Places {
            List<Choice> all = new ArrayList<>(choices);
            if (all.stream().noneMatch(c -> c.folder() == null)) {
                all.add(Choice.none());
            }
            if (!all.contains(chosen)) {
                all.add(all.size() - 1, chosen);
            }
            choices = List.copyOf(all);
        }

        /** {@code folders} as plain folders, the first preselected (none: no project). */
        static Places of(List<Path> folders) {
            List<Choice> choices = new ArrayList<>();
            for (Path f : folders) {
                choices.add(Choice.folder(f));
            }
            Choice none = Choice.none();
            choices.add(none);
            return new Places(choices, choices.getFirst(), false);
        }

        /**
         * The entry to preselect when neither a sidebar row nor a shown session names one: the first of
         * {@code preferred} the combo lists (the window's project, the IDE's active project, the project used last),
         * else the first IDE project, else the first entry. The first project of the list was chosen when the IDE's
         * active one was another (ADE UI/UX review 2026-12-11, V6). Pure.
         */
        static Choice fallback(List<Choice> choices, List<@Nullable Path> preferred) {
            for (Path p : preferred) {
                if (p == null) {
                    continue;
                }
                for (Choice c : choices) {
                    if (c.folder() != null && c.is(p)) {
                        return c;
                    }
                }
            }
            return choices.stream().filter(Choice::project).findFirst().orElse(choices.getFirst());
        }

        /** The folders offered, the chosen one first: what the dialog's test seam is given. */
        List<Path> folders() {
            List<Path> out = new ArrayList<>();
            Path first = chosen.folder();
            if (first != null) {
                out.add(first);
            }
            for (Choice c : choices) {
                Path f = c.folder();
                if (f != null && !out.contains(f)) {
                    out.add(f);
                }
            }
            return out;
        }
    }

    /**
     * What the dialog offers for one agent: the models and modes it last offered, and the ones its last new session
     * started in (null: the agent's default).
     */
    record Offer(
            List<AdeAgentChoices.Option> models,
            @Nullable String model,
            List<AdeAgentChoices.Option> modes,
            @Nullable String mode) {

        /** Nothing known: only the agent's own default. */
        static final Offer NONE = new Offer(List.of(), null, List.of(), null);
    }

    /**
     * New Side Session's parent (docs/ade-side-sessions.md, "Starting a side session"): its title, said over the
     * fields, and its worktree (null: none), whose uncommitted work stays there: the dialog says so when it has any.
     */
    record Side(
            String parentTitle,
            @Nullable Path parentTree,
            @Nullable String forkFrom) {

        /** A parent whose conversation a side session cannot start with. */
        Side(String parentTitle, @Nullable Path parentTree) {
            this(parentTitle, parentTree, null);
        }
    }

    /** How many files are uncommitted in a parent's worktree, read off the FX thread (-1: not known). */
    static volatile java.util.function.Function<Path, Integer> uncommitted =
            dir -> AdeWorktrees.changedFiles(AdeWorktrees.SYSTEM, dir);

    private AdeNewSessionDialog() {}

    /**
     * Asks, over {@code owner}, for a new chat: {@code places} are offered in the Project combo, {@code agent} is
     * preselected; {@code remembered} gives the worktree row of a project as its sessions left it; {@code offers} the
     * models and modes each agent offers; {@code ai}, while AI is off, puts its Turn on AI card over the fields and
     * keeps Start disabled until AI is on (ADE review 2026-12-10, U1). Empty when cancelled.
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            Places places,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
            AdeFirstRun ai) {
        return ask(owner, places, agent, remembered, offers, ai, null);
    }

    /**
     * {@link #ask(Window, Places, AcpAgentRegistry.AgentDef, java.util.function.Function, java.util.function.Function,
     * AdeFirstRun)} as New Side Session when {@code side} is set: its title, the parent named over the fields, and the
     * project fixed as the parent's.
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            Places places,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
            AdeFirstRun ai,
            @Nullable Side side) {
        return ask(owner, places, agent, remembered, offers, ai, side, "");
    }

    /**
     * {@link #ask(Window, Places, AcpAgentRegistry.AgentDef, java.util.function.Function, java.util.function.Function,
     * AdeFirstRun, Side)} with First prompt holding {@code draft}: the start screen's More options… carries what was
     * typed there into the dialog (P5).
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            Places places,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
            AdeFirstRun ai,
            @Nullable Side side,
            String draft) {
        return ask(owner, places, agent, remembered, offers, ai, side, draft, List.of());
    }

    /**
     * {@link #ask(Window, Places, AcpAgentRegistry.AgentDef, java.util.function.Function, java.util.function.Function,
     * AdeFirstRun, Side, String)} with {@code attachments} under First prompt: the start screen's More options…
     * carries what was attached there (a pasted screenshot) too, and Start sends it with the first prompt.
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            Places places,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
            AdeFirstRun ai,
            @Nullable Side side,
            String draft,
            List<AgentMention> attachments) {
        return ask(owner, places, agent, remembered, offers, ai, side, draft, attachments, null);
    }

    /**
     * {@link #ask(Window, Places, AcpAgentRegistry.AgentDef, java.util.function.Function, java.util.function.Function,
     * AdeFirstRun, Side, String, List)} with From issue… under First prompt when {@code pickIssue} is set: it opens the
     * picker of a folder's issues ({@link AdeIssuePicker}) and hands the one chosen back as a chip (round-2 idea 10).
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            Places places,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
            AdeFirstRun ai,
            @Nullable Side side,
            String draft,
            List<AgentMention> attachments,
            java.util.function.@Nullable BiConsumer<Path, java.util.function.Consumer<AgentMention>> pickIssue) {
        Dialog<Request> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr(side == null ? "ade.newSession.title" : "ade.newSideSession.title"));
        dialog.setHeaderText(null);
        ButtonType start = new ButtonType(tr("ade.newSession.start"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = Dialogs.cancel();
        dialog.getDialogPane().getButtonTypes().addAll(start, cancel);
        Form form = new Form(
                places,
                agent,
                remembered,
                offers,
                () -> dialog.getDialogPane().getScene().getWindow());
        if (side != null) {
            form.side(side);
        }
        if (!draft.isBlank()) {
            form.prompt.setText(draft);
        }
        // The setup check (T7): what a session in the folder lacks, one line under it; Open Doctor closes the dialog
        // first, as it is modal over the IDE's windows too. It never stops Start (D8).
        form.setupCheck(ai.setupLine(true, () -> {
            if (dialog.getDialogPane().lookupButton(cancel) instanceof Button b) {
                b.fire();
            }
        }));
        form.attach(attachments);
        if (pickIssue != null) {
            form.issues(pickIssue);
        }
        dialog.getDialogPane().setContent(withAiCard(form.content(), ai));
        // DIALOG_SHOWN comes before the window is on screen, and the show then gives the keyboard to Start: ask once
        // it is there (re-check 2026-12-11, F6).
        dialog.setOnShown(e ->
                javafx.application.Platform.runLater(() -> form.firstFocus().requestFocus()));
        // AI on: the agent's row is asked too. The first run outlives the dialog, so its listener goes with it.
        javafx.beans.value.ChangeListener<Boolean> aiTurnedOn = (o, was, now) -> form.checkSetup();
        ai.onProperty().addListener(aiTurnedOn);
        dialog.addEventHandler(
                javafx.scene.control.DialogEvent.DIALOG_HIDDEN,
                e -> ai.onProperty().removeListener(aiTurnedOn));
        Node startButton = dialog.getDialogPane().lookupButton(start);
        startButton
                .disableProperty()
                .bind(form.notAFolder.visibleProperty().or(ai.onProperty().not()));
        form.onStart = () -> {
            if (startButton instanceof Button b && !b.isDisabled()) {
                b.fire();
            }
        };
        dialog.setResultConverter(button -> {
            if (button != start || form.notAFolder.isVisible() || !ai.isOn()) {
                return null; // cancelled, or Start pressed past its disabled state: nothing starts
            }
            return form.request();
        });
        return Dialogs.showAndWait(dialog);
    }

    /**
     * The dialog's content: {@code fields}, under {@code ai}'s Turn on AI card while AI is off. The card goes once AI is
     * on, and Start (bound to {@link AdeFirstRun#onProperty}) comes on with it; the window then fits the fields, so no
     * empty band stays where the card was.
     */
    static Node withAiCard(Node fields, AdeFirstRun ai) {
        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(fields);
        javafx.scene.layout.Region card = ai.card(false, toolsOn -> {
            box.getChildren().removeIf(n -> n != fields);
            javafx.scene.@Nullable Scene scene = box.getScene();
            if (scene != null && scene.getWindow() != null) {
                scene.getWindow().sizeToScene();
            }
        });
        if (card != null) {
            box.getChildren().addFirst(card);
            com.editora.editor.UiZoom.spacing(box, 12);
        }
        return box;
    }

    /** The dialog's fields, and the request they make: built apart from the dialog, so a test can fill them. */
    static final class Form {
        final GridPane grid = Dialogs.labelColumn(new GridPane());
        /** The Project combo: an IDE project, another folder, or none. */
        final ComboBox<Choice> folder = new ComboBox<>();
        /** Other folder…: picks a folder the combo does not list. */
        final Button browse = new Button(tr("ade.newSession.otherFolder"));

        final ComboBox<AcpAgentRegistry.AgentDef> agents = new ComboBox<>();
        /** The model the chat starts with: the agent's default first, then what the agent last offered. */
        final ComboBox<AdeAgentChoices.Option> models = new ComboBox<>();
        /** The mode the chat starts in, as {@link #models}; a mode that skips approval prompts says so. */
        final ComboBox<AdeAgentChoices.Option> modes = new ComboBox<>();

        final TextArea prompt = new TextArea();
        /** What the first prompt attaches (the start screen's, through More options…), in the order attached. */
        final List<AgentMention> attachments = new ArrayList<>();
        /** The pictures attached, as tiles under First prompt (a thumbnail with a ×). */
        final javafx.scene.layout.FlowPane attachedTiles = new javafx.scene.layout.FlowPane();
        /** The files attached that are not pictures, as chips under the tiles. */
        final javafx.scene.layout.FlowPane attachedChips = new javafx.scene.layout.FlowPane();
        /** The tiles and the chips; hidden while nothing is attached. */
        final javafx.scene.layout.VBox attached = new javafx.scene.layout.VBox(attachedTiles, attachedChips);
        /**
         * From issue… (round-2 idea 10): the picker of the project's issues, the one picked attached as an editable
         * chip that names the branch. Shown for a folder in a Git repository, when the window can ask a forge.
         */
        final Button fromIssue = new Button(tr("ade.newSession.fromIssue"));
        /** Whether the window gave {@link #issues} a picker: From issue… shows only then. */
        private final javafx.beans.property.BooleanProperty canPickIssue =
                new javafx.beans.property.SimpleBooleanProperty(false);
        /** Opens the picker of a folder's issues, handing the one chosen back; null until {@link #issues}. */
        private java.util.function.@Nullable BiConsumer<Path, java.util.function.Consumer<AgentMention>> pickIssue;
        /**
         * Says the agent's models and modes come once it has started; shown while it has offered none, so Model and
         * Mode hold only its default (Windows smoke 2026-12-11, L4).
         */
        final Label choicesHint = new Label(tr("ade.newSession.choicesLater"));
        /** Says the folder chosen is not there any more; shown, it disables Start (ADE review 2026-12, L5). */
        final Label notAFolder = new Label();
        /** The lines under the project: {@link #notAFolder}, then the setup check's when there is one. */
        final javafx.scene.layout.VBox underFolder = new javafx.scene.layout.VBox();
        /** The setup check's line (T7); null until {@link #setupCheck} gives one (a form a test fills has none). */
        AdeSetupCheck.@Nullable Line setup;
        /** Where the chat runs: the worktree switch, its name and base; hidden for a folder with no Git. */
        final AdeWorktreeChoice tree;

        /** More folders the agent works in (G16): Claude Code CLI only, each passed as {@code --add-dir}. */
        final List<Path> extraFolders = new ArrayList<>();
        /** The extra folders, named; or why the agent takes none. */
        final Label extraText = new Label();
        /** Adds an extra folder: a directory chooser. */
        final Button addExtra = new Button(tr("ade.newSession.addFolder"));
        /** Takes the extra folders away. */
        final Button clearExtra = new Button(tr("ade.newSession.clearFolders"));

        /** New Side Session: whose side session it is, over the fields; hidden in New session. */
        final Label sideOf = new Label();
        /** New Side Session: the parent's uncommitted work stays in its worktree, said when it has any. */
        final Label sideUncommitted = new Label();
        /**
         * New Side Session (G6): Start with this session's conversation, off by default; shown for a Claude Code parent
         * only, and off while another agent is picked.
         */
        final CheckBox fork = new CheckBox(tr("ade.newSideSession.fork"));
        /** The parent's agent session the fork copies, or null when it cannot be forked. */
        private @Nullable String forkFrom;

        /** Start, as Enter in First prompt runs it: the dialog's Start button. */
        Runnable onStart = () -> {};

        /** Asks for a folder over a window, as Other folder… does: a directory chooser (a test answers itself). */
        java.util.function.Function<Window, @Nullable File> chooseFolder = w -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(tr("ade.newSession.project"));
            return chooser.showDialog(w);
        };

        private final boolean toPrompt;

        private final AcpAgentRegistry.AgentDef agent;
        private final java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers;

        /**
         * How much taller the window is than its scene, read at the first {@link #refit}: a scene follows its window's
         * new height a pulse later, so a second flip within that pulse would read it wrong.
         */
        private double frame = Double.NaN;

        /**
         * A form offering {@code folders} as plain folders, the first preselected, and only each agent's default model
         * and mode.
         */
        Form(
                List<Path> folders,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Supplier<Window> owner) {
            this(Places.of(folders), agent, remembered, a -> Offer.NONE, owner);
        }

        /** A form offering {@code folders} as plain folders, the first preselected. */
        Form(
                List<Path> folders,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
                java.util.function.Supplier<Window> owner) {
            this(Places.of(folders), agent, remembered, offers, owner);
        }

        /** A form offering {@code places}, with only each agent's default model and mode. */
        Form(
                Places places,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Supplier<Window> owner) {
            this(places, agent, remembered, a -> Offer.NONE, owner);
        }

        Form(
                Places places,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
                java.util.function.Supplier<Window> owner) {
            this.tree = new AdeWorktreeChoice(remembered);
            this.agent = agent;
            this.offers = offers;
            this.toPrompt = places.toPrompt();
            folder.getItems().setAll(places.choices());
            folder.setValue(places.chosen());
            folder.setConverter(new StringConverter<>() {
                @Override
                public String toString(@Nullable Choice c) {
                    return c == null ? "" : c.name();
                }

                @Override
                public @Nullable Choice fromString(String text) {
                    return null;
                }
            });
            folder.setMaxWidth(Double.MAX_VALUE);
            browse.setOnAction(e -> {
                File picked = chooseFolder.apply(owner.get());
                if (picked != null) {
                    pick(picked.toPath().toAbsolutePath().normalize());
                }
            });
            browse.setMinWidth(Region.USE_PREF_SIZE); // the folder box gives up the room, not "B…" (W2)
            HBox folderRow = UiZoom.spacing(new HBox(folder, browse), 6);
            HBox.setHgrow(folder, Priority.ALWAYS);

            agents.getItems().setAll(AcpAgentRegistry.all());
            agents.setValue(agent);
            agents.setConverter(new StringConverter<>() {
                @Override
                public String toString(AcpAgentRegistry.@Nullable AgentDef def) {
                    return def == null ? "" : def.displayName();
                }

                @Override
                public AcpAgentRegistry.@Nullable AgentDef fromString(String text) {
                    return null;
                }
            });
            agents.setMaxWidth(Double.MAX_VALUE);
            agents.setAccessibleText(tr("ade.newSession.agent"));

            models.setConverter(choiceNames(false));
            models.setMaxWidth(Double.MAX_VALUE);
            models.setAccessibleText(tr("ade.newSession.model"));
            modes.setConverter(choiceNames(true));
            modes.setMaxWidth(Double.MAX_VALUE);
            modes.setAccessibleText(tr("ade.newSession.mode"));
            offer(agent);
            agents.valueProperty().addListener((o, was, now) -> offer(now == null ? agent : now));

            extraText.setWrapText(true);
            extraText.setMinWidth(0);
            extraText.setMaxWidth(Double.MAX_VALUE);
            extraText.getStyleClass().add("ade-placeholder");
            extraText.setFocusTraversable(true);
            extraText.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
            addExtra.setMinWidth(Region.USE_PREF_SIZE);
            clearExtra.setMinWidth(Region.USE_PREF_SIZE);
            addExtra.setAccessibleText(tr("ade.newSession.addFolderTip"));
            ControlNames.tip(addExtra, tr("ade.newSession.addFolderTip"));
            addExtra.setOnAction(e -> {
                javafx.scene.Scene scene = grid.getScene();
                Window w = scene == null ? null : scene.getWindow();
                File f = w == null ? null : chooseFolder.apply(w);
                if (f != null) {
                    addExtraFolder(f.toPath());
                }
            });
            clearExtra.setOnAction(e -> {
                extraFolders.clear();
                showExtra();
            });
            agents.valueProperty().addListener((o, was, now) -> showExtra());
            showExtra();

            // Says what Enter does: a multi-line prompt started at its first line (ADE UI/UX review 2026-12-11, W18).
            prompt.setPromptText(tr("ade.newSession.promptHint"));
            prompt.setAccessibleHelp(tr("ade.newSession.promptHint"));
            // The branch's name follows it (W11), or the issue attached when there is one (round-2 idea 10).
            prompt.textProperty().addListener((o, was, now) -> tree.task(AdeIssues.branchTask(now, attachments)));
            prompt.setPrefRowCount(4);
            prompt.setWrapText(true);
            prompt.setAccessibleText(tr("ade.newSession.prompt"));
            // A TextArea takes Enter for a new line, so the dialog's default button never saw it (M6 smoke S5).
            prompt.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() != KeyCode.ENTER || e.isAltDown()) {
                    return;
                }
                e.consume();
                if (e.isShiftDown() && !e.isShortcutDown()) {
                    prompt.replaceSelection("\n");
                } else {
                    onStart.run();
                }
            });

            Label treeLabel = label(tr("ade.newSession.worktree"), tree.worktree);
            treeLabel.visibleProperty().bind(tree.row.visibleProperty());
            treeLabel.managedProperty().bind(tree.row.managedProperty());
            // A project whose folder is gone is said at once and Start waits: it never becomes a private folder
            // without a word (ADE review 2026-12, L5).
            choicesHint.getStyleClass().add("ade-placeholder");
            choicesHint.setWrapText(true);
            choicesHint.managedProperty().bind(choicesHint.visibleProperty());
            notAFolder.getStyleClass().add("ade-new-session-error");
            notAFolder.setWrapText(true);
            notAFolder.managedProperty().bind(notAFolder.visibleProperty());
            Runnable gitOnly = () -> {
                Choice c = folder.getValue();
                Path f = c == null ? null : c.folder();
                String name = c == null ? "" : c.name();
                String where = f == null ? name : PathDisplay.collapseHome(f.toString());
                // The disk is read off the FX thread: a slow mount never stalls the dialog for more than a moment,
                // and a late answer is shown when it comes (ADE full review 2026-12-10, L9).
                int asked = ++checks;
                FolderCheck quick = f == null
                        ? new FolderCheck(false, false)
                        : checkSoon(f, late -> {
                            if (asked == checks) {
                                showCheck(f, where, late);
                            }
                        });
                showCheck(f, where, quick);
                folder.setAccessibleText(
                        f == null
                                ? tr("ade.newSession.projectNone", name)
                                : tr("ade.newSession.projectNamed", name, where));
                ControlNames.tip(folder, where);
            };
            folder.valueProperty().addListener((o, was, now) -> gitOnly.run());
            gitOnly.run();

            grid.addRow(0, label(tr("ade.newSession.project"), folder), folderRow);
            underFolder.getChildren().add(notAFolder);
            UiZoom.spacing(underFolder, 4);
            underFolder.managedProperty().bind(notAFolder.visibleProperty()); // no gap while it says nothing
            grid.add(underFolder, 1, 1);
            grid.addRow(2, treeLabel, tree.row);
            grid.add(tree.hint, 1, 3);
            grid.addRow(4, label(tr("ade.newSession.agent"), agents), agents);
            grid.addRow(5, label(tr("ade.newSession.model"), models), models);
            grid.addRow(6, label(tr("ade.newSession.mode"), modes), modes);
            grid.add(choicesHint, 1, 7);
            HBox extraRow = UiZoom.spacing(new HBox(extraText, addExtra, clearExtra), 6);
            extraRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            HBox.setHgrow(extraText, Priority.ALWAYS);
            grid.addRow(8, label(tr("ade.newSession.extraFolders"), addExtra), extraRow);
            GridPane.setHgrow(extraRow, Priority.ALWAYS);
            grid.addRow(9, label(tr("ade.newSession.prompt"), prompt), prompt);
            attached.getStyleClass().add("ade-new-session-attached");
            attachedTiles.getStyleClass().add("agent-image-tiles");
            attachedChips.getStyleClass().add("ade-composer-chips");
            for (javafx.scene.layout.FlowPane row : List.of(attachedTiles, attachedChips)) {
                row.setHgap(UiZoom.px(row == attachedTiles ? 6 : 4));
                row.setVgap(UiZoom.px(row == attachedTiles ? 6 : 4));
                row.managedProperty().bind(row.visibleProperty());
            }
            UiZoom.spacing(attached, 4);
            attached.managedProperty().bind(attached.visibleProperty());
            attached.setVisible(false);
            grid.add(attached, 1, 10);
            fromIssue.getStyleClass().addAll("flat", "ade-start-issue");
            fromIssue.setMinWidth(Region.USE_PREF_SIZE);
            ControlNames.tip(fromIssue, tr("ade.start.issue.tip"));
            fromIssue.setAccessibleHelp(tr("ade.start.issue.tip"));
            fromIssue.visibleProperty().bind(canPickIssue.and(tree.row.visibleProperty()));
            fromIssue.managedProperty().bind(fromIssue.visibleProperty());
            fromIssue.setOnAction(e -> pickIssue());
            grid.add(fromIssue, 1, 11);
            GridPane.setHgrow(folderRow, Priority.ALWAYS);
            GridPane.setHgrow(agents, Priority.ALWAYS);
            GridPane.setHgrow(models, Priority.ALWAYS);
            GridPane.setHgrow(modes, Priority.ALWAYS);
            GridPane.setHgrow(prompt, Priority.ALWAYS);
            UiZoom.gaps(grid, 10, 8);
            UiZoom.prefWidth(grid, 520);
            UiZoom.padding(grid, 4, 12, 0, 12); // the labels sat on the dialog's left edge on Windows (W2)
            // The worktree row, its hint and the not-a-folder line come and go: the window fits them each time. It
            // kept the size it opened at, so the hint was cut to one line when the switch went on and left an empty
            // band when it went off (Linux re-check 2026-12-10, N2).
            javafx.beans.value.ChangeListener<Boolean> refit = (o, was, now) -> refit();
            tree.row.visibleProperty().addListener(refit);
            tree.hint.visibleProperty().addListener(refit);
            notAFolder.visibleProperty().addListener(refit);
            choicesHint.visibleProperty().addListener(refit);
            attached.visibleProperty().addListener(refit);
            fromIssue.visibleProperty().addListener(refit);
        }

        /** Offers From issue…: {@code picker} opens the picker of a folder's issues and hands the one chosen back. */
        void issues(java.util.function.BiConsumer<Path, java.util.function.Consumer<AgentMention>> picker) {
            pickIssue = picker;
            canPickIssue.set(true);
        }

        /** From issue…: the picker of the chosen folder's issues; the one picked is attached ({@link #useIssue}). */
        void pickIssue() {
            var picker = pickIssue;
            Path f = pickedFolder(folder.getValue());
            if (picker != null && f != null) {
                picker.accept(f, chip -> {
                    if (f.equals(pickedFolder(folder.getValue()))) {
                        useIssue(chip);
                    }
                });
            }
        }

        /**
         * Attaches {@code issue} in place of any issue attached before, turns the worktree on (its branch is named after
         * the issue) and, when First prompt is empty, puts "Work on issue #12." there, selected so typing replaces it.
         */
        void useIssue(AgentMention issue) {
            AgentMention before = AdeIssues.issueOf(attachments);
            if (before != null) {
                attachments.remove(before);
            }
            String typed = prompt.getText() == null ? "" : prompt.getText().strip();
            boolean empty = typed.isEmpty() || (before != null && typed.equals(AdeIssues.prompt(before)));
            attachments.add(issue);
            if (empty) {
                prompt.setText(AdeIssues.prompt(issue));
            }
            tree.worktree.setSelected(true);
            showAttached();
            prompt.requestFocus();
            if (empty) {
                prompt.selectAll();
            }
        }

        /** Edit on an issue's chip: its text in a box over the dialog; the edited chip takes its place. */
        private void editAttached(AgentMention m) {
            javafx.scene.Scene scene = grid.getScene();
            AdeIssues.edit(scene == null ? null : scene.getWindow(), m).ifPresent(next -> {
                int at = attachments.indexOf(m);
                if (at >= 0) {
                    attachments.set(at, next);
                    showAttached();
                }
            });
        }

        /** Attaches {@code more} to the first prompt, shown under First prompt; × takes one off. */
        void attach(List<AgentMention> more) {
            for (AgentMention m : more) {
                if (!attachments.contains(m)) {
                    attachments.add(m);
                }
            }
            showAttached();
        }

        private void detach(AgentMention m) {
            if (attachments.remove(m)) {
                showAttached();
            }
        }

        private void showAttached() {
            attachedTiles.getChildren().setAll(AgentPromptAssist.mentionTiles(attachments, this::detach));
            attachedTiles.setVisible(!attachedTiles.getChildren().isEmpty());
            attachedChips
                    .getChildren()
                    .setAll(AgentPromptAssist.mentionChips(attachments, this::detach, this::editAttached));
            attachedChips.setVisible(!attachedChips.getChildren().isEmpty());
            attached.setVisible(!attachments.isEmpty());
            tree.task(AdeIssues.branchTask(prompt.getText(), attachments)); // an issue names the branch while attached
            refit();
        }

        /**
         * Puts the setup check's {@code line} under the project (T7 of docs/ade-ide-tools.md) and has it check the
         * project and agent chosen: now, and each time either changes. The window fits it as it comes and goes.
         */
        void setupCheck(AdeSetupCheck.Line line) {
            setup = line;
            underFolder.getChildren().add(line);
            underFolder.managedProperty().unbind();
            underFolder.managedProperty().bind(notAFolder.visibleProperty().or(line.visibleProperty()));
            folder.valueProperty().addListener((o, was, now) -> checkSetup());
            agents.valueProperty().addListener((o, was, now) -> checkSetup());
            line.visibleProperty().addListener((o, was, now) -> refit());
            checkSetup();
        }

        /** Has the setup line check the project and agent chosen (again only when they, or its settings, changed). */
        void checkSetup() {
            AdeSetupCheck.Line line = setup;
            if (line != null) {
                Choice c = folder.getValue();
                line.check(c == null ? null : c.folder(), agents.getValue() == null ? agent : agents.getValue());
            }
        }

        /**
         * Makes the dialog's window as tall as its content at the width it has, when it shows. Not
         * {@code sizeToScene()}: that asks the content's height for no width in particular, and the wrapped hint then
         * got two lines of the three it needs at the dialog's width, so it stayed cut.
         */
        private void refit() {
            javafx.scene.Scene scene = grid.getScene();
            Window w = scene == null ? null : scene.getWindow();
            if (w == null || !w.isShowing()) {
                return;
            }
            if (Double.isNaN(frame)) {
                frame = w.getHeight() - scene.getHeight(); // the window's own decorations, read while it is settled
            }
            w.setHeight(Math.ceil(scene.getRoot().prefHeight(scene.getWidth()) + frame));
        }

        /**
         * Makes this New Side Session for {@code side}: the parent named over the fields, the project fixed as the
         * parent's (a side session stays in its parent's project), and a word on the parent's uncommitted work, read
         * off the FX thread, when it has any.
         */
        void side(Side side) {
            folder.setDisable(true);
            browse.setDisable(true);
            sideOf.setText(tr("ade.newSideSession.of", side.parentTitle()));
            sideOf.getStyleClass().add("ade-new-side-of");
            sideOf.setWrapText(true);
            sideUncommitted.getStyleClass().add("ade-placeholder");
            sideUncommitted.setWrapText(true);
            sideUncommitted.setVisible(false);
            sideUncommitted.managedProperty().bind(sideUncommitted.visibleProperty());
            sideUncommitted.visibleProperty().addListener((o, was, now) -> refit());
            forkFrom = side.forkFrom();
            fork.setId("ade-new-side-fork");
            fork.setSelected(false); // the brief alone, as before, unless asked (G6)
            fork.setWrapText(true);
            fork.setVisible(forkFrom != null);
            fork.managedProperty().bind(fork.visibleProperty());
            ControlNames.tip(fork, tr("ade.newSideSession.fork.tip"));
            fork.setAccessibleHelp(tr("ade.newSideSession.fork.tip"));
            Runnable forkable = () -> {
                AcpAgentRegistry.AgentDef picked = agents.getValue() == null ? agent : agents.getValue();
                boolean can = picked.claudeCli();
                fork.setDisable(!can); // the fork copies the Claude Code CLI's own conversation
                if (!can) {
                    fork.setSelected(false);
                }
            };
            agents.valueProperty().addListener((o, was, now) -> forkable.run());
            forkable.run();
            Path tree = side.parentTree();
            if (tree != null) {
                java.util.function.Function<Path, Integer> count = uncommitted;
                java.util.concurrent.CompletableFuture.supplyAsync(
                                () -> count.apply(tree), com.editora.process.BlockingTasks.named("ade-side-dirty"))
                        .exceptionally(failure -> -1)
                        .thenAccept(n -> javafx.application.Platform.runLater(() -> {
                            if (n != null && n > 0) {
                                sideUncommitted.setText(tr("ade.newSideSession.uncommitted", n));
                                sideUncommitted.setVisible(true);
                            }
                        }));
            }
            sided = true;
        }

        private boolean sided;

        /** What the dialog shows: the fields, under the parent's name in New Side Session. */
        Node content() {
            if (!sided) {
                return grid;
            }
            javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(sideOf, sideUncommitted, grid, fork);
            UiZoom.spacing(box, 6);
            UiZoom.padding(box, 4, 0, 0, 0);
            return box;
        }

        /** Where the focus starts: First prompt when the dialog was opened from a project's heading, else Project. */
        javafx.scene.control.Control firstFocus() {
            return toPrompt ? prompt : folder;
        }

        /** The folder checks asked so far; a late answer for an earlier one is dropped. FX thread. */
        private int checks;

        /** The folder the last check that answered was for, and what it found; null before any answered. */
        private @Nullable Path checked;

        private FolderCheck checkedAs = new FolderCheck(false, false);

        /**
         * Shows what the check of {@code f} found: the "gone" line when it is not a folder, and the worktree switch for
         * a folder in a Git repository. {@code found} null: not known yet, so neither shows until it is.
         */
        private void showCheck(@Nullable Path f, String where, @Nullable FolderCheck found) {
            if (found != null && f != null) {
                checked = f;
                checkedAs = found;
            }
            boolean bad = f != null && found != null && !found.folder();
            notAFolder.setText(bad ? tr("ade.newSession.folderGone", where) : "");
            notAFolder.setVisible(bad);
            boolean git = found != null && found.git();
            tree.folder(f == null || found == null || bad ? null : f, git);
        }

        /** {@code c}'s folder, when it is one; the last check's answer for it when there is one, not the disk again. */
        private @Nullable Path pickedFolder(@Nullable Choice c) {
            Path f = c == null ? null : c.folder();
            if (f == null) {
                return null;
            }
            return f.equals(checked) ? (checkedAs.folder() ? f : null) : folderOf(f.toString());
        }

        /** Chooses {@code picked}: the project or folder the combo lists for it, else a new folder entry. */
        void pick(Path picked) {
            for (Choice c : folder.getItems()) {
                if (c.is(picked)) {
                    folder.setValue(c);
                    return;
                }
            }
            Choice added = Choice.folder(picked);
            folder.getItems().add(Math.max(0, folder.getItems().size() - 1), added); // before No project
            folder.setValue(added);
        }

        /**
         * Fills the Model and Mode rows with what {@code def} offers, each set as its last new session started; a
         * remembered choice the agent no longer lists is kept, by its id, so the session's start can say it is gone.
         */
        private void offer(AcpAgentRegistry.AgentDef def) {
            Offer o = offers.apply(def);
            fill(models, o.models(), o.model());
            fill(modes, o.modes(), o.mode());
            choicesHint.setVisible(o.models().isEmpty() && o.modes().isEmpty());
        }

        private static void fill(
                ComboBox<AdeAgentChoices.Option> box, List<AdeAgentChoices.Option> known, @Nullable String chosen) {
            List<AdeAgentChoices.Option> items = AdeAgentChoices.withDefault(known);
            if (chosen != null && items.stream().noneMatch(i -> i.id().equals(chosen))) {
                items.add(new AdeAgentChoices.Option(chosen, chosen, ""));
            }
            box.getItems().setAll(items);
            String id = chosen == null ? "" : chosen;
            box.setValue(
                    items.stream().filter(i -> i.id().equals(id)).findFirst().orElse(items.getFirst()));
        }

        /** A choice's name in the box; a mode that skips approval prompts is marked so (ACC-05: not by colour). */
        private static StringConverter<AdeAgentChoices.Option> choiceNames(boolean mode) {
            return new StringConverter<>() {
                @Override
                public String toString(AdeAgentChoices.@Nullable Option o) {
                    if (o == null) {
                        return "";
                    }
                    return mode && AdeAgentChoices.risky(o.id()) ? tr("ade.choice.riskyItem", o.name()) : o.name();
                }

                @Override
                public AdeAgentChoices.@Nullable Option fromString(String text) {
                    return null;
                }
            };
        }

        /**
         * Adds {@code folder} to the extra folders (once, absolute); not the session's own. Trust is asked as the agent
         * starts, as for its own folder.
         */
        void addExtraFolder(Path folder) {
            Path f = folder.toAbsolutePath().normalize();
            if (!extraFolders.contains(f)) {
                extraFolders.add(f);
            }
            showExtra();
        }

        /** Names the extra folders, or says why the chosen agent takes none (greyed then). */
        private void showExtra() {
            AcpAgentRegistry.AgentDef def = agents.getValue() == null ? agent : agents.getValue();
            String why = AdeSessionFolders.whyNot(def);
            addExtra.setDisable(why != null);
            clearExtra.setDisable(why != null || extraFolders.isEmpty());
            String text = why != null
                    ? why
                    : extraFolders.isEmpty()
                            ? tr("ade.newSession.noExtraFolders")
                            : String.join(
                                    ", ",
                                    extraFolders.stream()
                                            .map(p -> PathDisplay.collapseHome(p.toString()))
                                            .toList());
            extraText.setText(text);
            extraText.setAccessibleText(tr("ade.newSession.extraFoldersNamed", text));
            ControlNames.tip(extraText, text);
        }

        /** What the fields ask for: a worktree only for a folder in a Git repository, with the switch on. */
        Request request() {
            AcpAgentRegistry.AgentDef def = agents.getValue() == null ? agent : agents.getValue();
            Choice c = folder.getValue();
            Path picked = pickedFolder(c);
            boolean git = picked != null && (picked.equals(checked) ? checkedAs.git() : AdeWorktrees.inGitRepo(picked));
            return requestFor(
                            picked,
                            git,
                            def,
                            prompt.getText(),
                            tree.worktree.isSelected(),
                            tree.branchName(),
                            tree.baseBranch(),
                            chosen(models),
                            chosen(modes),
                            extraFolders,
                            fork.isVisible() && fork.isSelected() && !fork.isDisabled() ? forkFrom : null)
                    .withAttachments(attachments);
        }

        /** The box's choice, or null for the agent's default. */
        private static @Nullable String chosen(ComboBox<AdeAgentChoices.Option> box) {
            AdeAgentChoices.Option o = box.getValue();
            return o == null || o.id().isEmpty() ? null : o.id();
        }
    }

    /**
     * The request a start makes, whoever asks: the dialog's {@link Form} and the start screen's {@link StartModel}
     * (P5) both make theirs here. {@code folder} null: no project (a private folder). A worktree only for a folder in
     * a Git repository ({@code git}) with the switch on ({@code worktreeOn}); the extra folders only for an agent that
     * takes them. Pure.
     */
    static Request requestFor(
            @Nullable Path folder,
            boolean git,
            AcpAgentRegistry.AgentDef agent,
            String prompt,
            boolean worktreeOn,
            String branchName,
            String baseBranch,
            @Nullable String model,
            @Nullable String mode,
            List<Path> extraFolders,
            @Nullable String forkFrom) {
        return new Request(
                folder,
                agent,
                prompt.strip(),
                folder != null && git && worktreeOn,
                branchName.strip(),
                baseBranch.strip(),
                model,
                mode,
                AdeSessionFolders.whyNot(agent) == null ? extraFolders : List.of(),
                forkFrom);
    }

    /**
     * What a new session will be, apart from any control that shows it (P5 of docs/ade-redesign-proposals-2026-12-12.md):
     * the project chosen of the {@link Places} offered and what its check found (there, in a Git repository), whether
     * it gets a worktree and the base it is cut from (as the project's sessions left them, {@link
     * AdeWorktreeChoice#remembered}), the branch name (blank: from the first prompt), the agent and the model and mode
     * it starts in (as {@link Offer} has them). The start screen's chips show one and set it; {@link #request} makes the
     * same {@link Request} the dialog's Start makes ({@link #requestFor}), so a start goes the one way whichever asked.
     * The folder is checked and the branches read off the FX thread, as in the dialog; {@link #onChange} hears each
     * change, the late answers too. FX thread.
     */
    static final class StartModel {
        private final java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered;
        private final java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers;
        private Places places;
        private Choice chosen;
        /** What the check of {@link #chosen}'s folder found; null while not known (or no folder). */
        private @Nullable FolderCheck checked;
        /** The folder checks asked so far; a late answer for an earlier one is dropped. */
        private int checks;

        private boolean worktree = true;
        private String base = "";
        private String branchName = "";
        private AcpAgentRegistry.AgentDef agent;
        private Offer offer = Offer.NONE;
        private @Nullable String model;
        private @Nullable String mode;
        private AdeWorktreeChoice.Branches branches = AdeWorktreeChoice.Branches.NONE;
        private int reads;
        private Runnable changed = () -> {};

        StartModel(
                Places places,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers) {
            this.remembered = remembered;
            this.offers = offers;
            this.places = places;
            this.chosen = places.chosen();
            this.agent = agent;
            offerFor(agent);
            check();
        }

        /** {@code then} runs after each change, a late check or branch read included. */
        void onChange(Runnable then) {
            this.changed = then;
        }

        /** Offers {@code next} instead, its chosen entry chosen. */
        void places(Places next) {
            this.places = next;
            choose(next.chosen());
        }

        /** Offers {@code next}, keeping the entry chosen when it lists it (a new listing, not a new start). */
        void refresh(Places next) {
            Choice keep = next.choices().stream()
                    .filter(c -> c.equals(chosen) || (c.folder() != null && c.is(chosen.folder())))
                    .findFirst()
                    .orElse(null);
            this.places = keep == null ? next : new Places(next.choices(), keep, next.toPrompt());
            if (keep == null) {
                choose(next.chosen());
            } else {
                chosen = keep;
                changed.run();
            }
        }

        /** Chooses {@code c}: its folder is checked, and the worktree set as its sessions left it. */
        void choose(Choice c) {
            boolean same = c.equals(chosen) && (checked != null || c.folder() == null);
            chosen = c;
            if (!same) {
                check();
            }
            changed.run();
        }

        /** Chooses {@code folder}: the entry listing it, else a new folder entry before No project. */
        void pick(Path folder) {
            for (Choice c : places.choices()) {
                if (c.is(folder)) {
                    choose(c);
                    return;
                }
            }
            Choice added = Choice.folder(folder);
            List<Choice> all = new ArrayList<>(places.choices());
            all.add(Math.max(0, all.size() - 1), added);
            places = new Places(all, added, places.toPrompt());
            choose(added);
        }

        /** Checks the chosen folder: at once when the disk answers within {@link #QUICK_CHECK_MILLIS}, else later. */
        private void check() {
            Path f = chosen.folder();
            int asked = ++checks;
            checked = null;
            branches = AdeWorktreeChoice.Branches.NONE;
            if (f == null) {
                return;
            }
            Choice c = chosen;
            FolderCheck quick = checkSoon(f, late -> {
                if (asked == checks && c.equals(chosen)) {
                    checked(f, late);
                    changed.run();
                }
            });
            if (quick != null) {
                checked(f, quick);
            }
        }

        private void checked(Path f, FolderCheck found) {
            checked = found;
            if (found.git()) {
                AdeWorktreeChoice.Remembered last = remembered.apply(f);
                worktree = last.worktree();
                base = last.base() == null ? "" : last.base();
                readBranches(f);
            }
        }

        /** Reads {@code at}'s branches off the FX thread; a read for a folder no longer chosen is dropped. */
        private void readBranches(Path at) {
            int asked = ++reads;
            java.util.function.Function<Path, AdeWorktreeChoice.Branches> how = AdeWorktreeChoice.readBranches;
            java.util.concurrent.CompletableFuture.supplyAsync(
                            () -> how.apply(at), com.editora.process.BlockingTasks.named("ade-start-branches"))
                    .exceptionally(failure -> AdeWorktreeChoice.Branches.NONE)
                    .thenAccept(found -> javafx.application.Platform.runLater(() -> {
                        if (asked == reads && chosen.is(at)) {
                            branches = found == null ? AdeWorktreeChoice.Branches.NONE : found;
                            changed.run();
                        }
                    }));
        }

        /** The agent the session talks to: its models and modes as it last offered them, as it last started. */
        void agent(AcpAgentRegistry.AgentDef next) {
            agent = next;
            offerFor(next);
            changed.run();
        }

        private void offerFor(AcpAgentRegistry.AgentDef def) {
            offer = offers.apply(def);
            // As the dialog's rows: the agent's last start choice, kept by its id even when no longer listed, so the
            // session's start can say it is gone.
            String m = offer.model();
            String d = offer.mode();
            model = m == null || m.isEmpty() ? null : m;
            mode = d == null || d.isEmpty() ? null : d;
        }

        void worktree(boolean on) {
            worktree = on;
            changed.run();
        }

        /** The base the worktree is cut from ("": the branch checked out). */
        void base(String next) {
            base = next.strip();
            changed.run();
        }

        /** The branch name after the prefix ("": from the first prompt). */
        void branchName(String next) {
            branchName = next.strip();
            changed.run();
        }

        /** The model the session starts with; null or "" for the agent's default. */
        void model(@Nullable String next) {
            model = next == null || next.isEmpty() ? null : next;
            changed.run();
        }

        /** The mode the session starts in; null or "" for the agent's default. */
        void mode(@Nullable String next) {
            mode = next == null || next.isEmpty() ? null : next;
            changed.run();
        }

        Places places() {
            return places;
        }

        Choice chosen() {
            return chosen;
        }

        AcpAgentRegistry.AgentDef agent() {
            return agent;
        }

        Offer offer() {
            return offer;
        }

        @Nullable
        String model() {
            return model;
        }

        @Nullable
        String mode() {
            return mode;
        }

        boolean worktree() {
            return worktree;
        }

        String base() {
            return base;
        }

        String branchName() {
            return branchName;
        }

        AdeWorktreeChoice.Branches branches() {
            return branches;
        }

        /** Whether the chosen folder is in a Git repository, as its check found (false while not known). */
        boolean git() {
            FolderCheck c = checked;
            return c != null && c.folder() && c.git();
        }

        /**
         * The chosen folder is a Git repository with no commit yet, as its branch read found: no worktree can be cut
         * from it, so the session works in the folder whatever the worktree chip was left at.
         */
        boolean noCommit() {
            return git() && !branches.commits();
        }

        /** The chosen folder's check has answered (or it has none: no project). */
        boolean checked() {
            return checked != null || chosen.folder() == null;
        }

        /** Why nothing can start in the chosen folder now (it is not there any more, L5); null when it can. */
        @Nullable
        String blocked() {
            FolderCheck c = checked;
            Path f = chosen.folder();
            return f != null && c != null && !c.folder()
                    ? tr("ade.newSession.folderGone", PathDisplay.collapseHome(f.toString()))
                    : null;
        }

        /**
         * The request for a session sent {@code prompt}: the same the dialog's Start makes. A folder whose check has
         * not answered is read now, as the dialog's Start reads it.
         */
        Request request(String prompt) {
            Path f = chosen.folder();
            FolderCheck c = checked;
            Path picked = f == null ? null : c != null ? (c.folder() ? f : null) : folderOf(f.toString());
            boolean git = picked != null && (c != null ? c.git() : AdeWorktrees.inGitRepo(picked));
            boolean tree = worktree && !noCommit();
            return requestFor(picked, git, agent, prompt, tree, branchName, base, model, mode, List.of(), null);
        }
    }

    /**
     * The project folder of the session used last: the newest by its last activity, archived or not, with a project
     * folder; null when there is none. What the dialog falls back to after the IDE's active project (V6). Pure.
     */
    static @Nullable Path recentFolder(List<com.editora.session.SessionRecord> records) {
        com.editora.session.SessionRecord newest = null;
        for (com.editora.session.SessionRecord r : records) {
            if (!r.projectFolder().isBlank() && (newest == null || r.updatedAt() > newest.updatedAt())) {
                newest = r;
            }
        }
        if (newest == null) {
            return null;
        }
        try {
            return Path.of(newest.projectFolder());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** What a folder check found: whether it is a folder, and whether that folder is in a Git repository. */
    record FolderCheck(boolean folder, boolean git) {}

    /** How long the dialog waits for a folder check before it goes on without the answer (L9). */
    static final long QUICK_CHECK_MILLIS = 50;

    /** The folder check (tests: one that is slow). Any thread. */
    static volatile java.util.function.Function<Path, FolderCheck> check = f -> {
        boolean dir = folderOf(f.toString()) != null;
        return new FolderCheck(dir, dir && AdeWorktrees.inGitRepo(f));
    };

    /**
     * Checks {@code f} off the FX thread: its answer when that comes within {@link #QUICK_CHECK_MILLIS}, else null,
     * and {@code late} gets it on the FX thread when it comes. A check that fails finds no folder.
     */
    static @Nullable FolderCheck checkSoon(Path f, java.util.function.Consumer<FolderCheck> late) {
        java.util.function.Function<Path, FolderCheck> how = check;
        java.util.concurrent.CompletableFuture<FolderCheck> answer = java.util.concurrent.CompletableFuture.supplyAsync(
                () -> how.apply(f), com.editora.process.BlockingTasks.named("ade-new-session-folder"));
        try {
            return answer.get(QUICK_CHECK_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            answer.whenComplete((found, failed) -> javafx.application.Platform.runLater(
                    () -> late.accept(found != null ? found : new FolderCheck(false, false))));
            return null;
        } catch (java.util.concurrent.ExecutionException e) {
            return new FolderCheck(false, false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** The folder typed or picked, or {@code null} for none (blank, or not a folder). Pure but for the disk check. */
    static @Nullable Path folderOf(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            Path p = Path.of(text.strip()).toAbsolutePath().normalize();
            return Files.isDirectory(p) ? p : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Label label(String text, javafx.scene.Node field) {
        Label l = new Label(text);
        l.setLabelFor(field);
        return l;
    }
}
