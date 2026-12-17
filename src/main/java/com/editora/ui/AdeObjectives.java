package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.SharedConfig;
import com.editora.editor.UiZoom;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveBrief;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveReconciler;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.RunStatus;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An ADE window's side of objectives (docs/design/ade/gap-analysis.md §8, O1): the commands, the reconciling of the
 * store with what the window's chats do, the brief that goes with a chat's next prompt, and what each chat's {@link
 * AdeObjectiveCard} shows. Made only when objectives are switched on ({@link ObjectiveStores#enabled}); with them off,
 * the window has none, and no store is read or written. FX thread, but for the store's tasks.
 *
 * <p>It keeps no state of its own that a restart needs: the store holds the objectives, and the catalog the chats'
 * statuses. What it keeps in memory (which brief is due, which card is open) is rebuilt or harmless to lose.
 */
final class AdeObjectives {

    static final String MAKE = "ade.makeObjective";
    static final String EDIT = "ade.editObjective";
    static final String ACCEPT = "ade.acceptObjective";
    static final String CANCEL = "ade.cancelObjective";
    static final String GIVE_UP = "ade.giveUpObjective";

    private static final Logger LOG = Logger.getLogger(AdeObjectives.class.getName());

    /** What the window gives. */
    interface Host {
        /** Chat {@code id}'s record. */
        Optional<SessionRecord> record(String id);

        /** The chat the focused side shows, by record id; null for none. */
        @Nullable
        String shownId();

        AdeWindow.Echo echo();

        @Nullable
        Window window();

        /** The objectives changed, or what a card shows: the window shows each side's card again. */
        void changed();

        /** The redaction a chat's logged texts go through. */
        UnaryOperator<String> redact();

        /** The keymap the dialog's text fields follow (Emacs keys in Emacs). */
        @Nullable
        KeymapManager keymap();
    }

    /** What the developer typed in the Make and Edit dialogs. */
    record Draft(String outcome, List<String> criteria) {}

    /** Asks for an objective's outcome and criteria; empty when cancelled. A test replaces it. */
    BiFunction<Draft, Boolean, Optional<Draft>> ask = this::askDialog;

    /** Asks whether to accept with criteria unmet; a test replaces it. */
    Function<Objective, Boolean> confirmUnmet = this::confirmUnmetDialog;

    /** The clock (epoch ms); a test replaces it. */
    LongSupplier clock = System::currentTimeMillis;

    private final ObjectiveStores stores;
    private final Host host;

    private @Nullable ObjectiveStore store;
    private @Nullable Runnable unobserve;

    /** Every objective, as the store last said, newest first. */
    private List<Objective> all = List.of();

    /** Whether the catalog has listed its chats: the runs' statuses are known. */
    private boolean recordsListed;

    /** Whether the first look after the store and the catalog were both read has run (restart reconciliation). */
    private boolean firstLookDone;

    /** The objectives whose brief goes with their run's next prompt, by id. */
    private final Set<String> briefDue = new HashSet<>();

    /**
     * A chat that sent a prompt, with its record as it was then: until the catalog writes it anew, that record is the
     * previous turn's, and the run counts as working. Else the last turn's Done, read as the prompt goes, would send
     * the objective back to Ready for review before this turn began.
     */
    private final Map<String, SessionRecord> promptedFrom = new HashMap<>();

    /** The objectives whose card shows its details, by id. */
    private final Set<String> expanded = new HashSet<>();

    private boolean disposed;

    private AdeObjectives(ObjectiveStores stores, Host host) {
        this.stores = stores;
        this.host = host;
    }

    /** The window's objectives when they are switched on, else null: the window then has none. */
    static @Nullable AdeObjectives ifEnabled(SharedConfig shared, Host host) {
        return ObjectiveStores.enabled() ? new AdeObjectives(ObjectiveStores.of(shared), host) : null;
    }

    /** For tests: objectives on {@code stores}, switched on or not. */
    static AdeObjectives of(ObjectiveStores stores, Host host) {
        return new AdeObjectives(stores, host);
    }

    /** Opens the store off the FX thread, then follows it. */
    void open() {
        stores.open()
                .whenComplete((opened, failure) -> Platform.runLater(() -> {
                    if (disposed) {
                        return;
                    }
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The objective store could not be opened", failure);
                        return;
                    }
                    adopt(opened);
                }));
    }

    private void adopt(ObjectiveStore opened) {
        store = opened;
        unobserve = opened.observe(list -> Platform.runLater(() -> heard(list)));
        // A brief not sent yet (made or revised, then the app quit) is due: read from the logs, off the FX thread.
        stores.run(s -> {
            List<String> due = new ArrayList<>();
            for (Objective o : s.list()) {
                if (!o.state().terminal() && briefPending(s, o)) {
                    due.add(o.id());
                }
            }
            Platform.runLater(() -> briefDue.addAll(due));
        });
        heard(opened.list());
    }

    /** Whether {@code o}'s log has a creation or revision after its last brief. Off the FX thread. */
    private static boolean briefPending(ObjectiveStore s, Objective o) {
        try {
            long lastChange = 0;
            long lastBrief = 0;
            for (ObjectiveEvent e : s.events(o.id())) {
                switch (e.kind()) {
                    case CREATED, REVISED -> lastChange = e.seq();
                    case BRIEF_SENT -> lastBrief = e.seq();
                    default -> {}
                }
            }
            return lastChange > lastBrief;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** The store's objectives changed. FX thread. */
    private void heard(List<Objective> list) {
        if (disposed) {
            return;
        }
        all = list;
        reconcile();
        host.changed();
    }

    /** The catalog listed its chats anew. FX thread. */
    void listed() {
        recordsListed = true;
        reconcile();
        host.changed();
    }

    /**
     * Asks the store, for each objective that has not ended, what its runs now ask of it ({@link
     * ObjectiveReconciler}). The command goes to the store as is: the store applies it to its own copy, which may be
     * newer than this window's, and one that changes nothing writes nothing. The first look, once both the store and
     * the catalog are read, is the one after the launch: what the quit cut off is paused with its reason.
     */
    private void reconcile() {
        if (store == null || !recordsListed) {
            return;
        }
        boolean first = !firstLookDone;
        firstLookDone = true;
        long now = clock.getAsLong();
        for (Objective o : all) {
            if (o.state().terminal()) {
                continue;
            }
            List<RunStatus> runs = new ArrayList<>();
            for (String id : o.runIds()) {
                host.record(id).ifPresent(r -> runs.add(runStatus(id, r)));
            }
            ObjectiveReconciler.commandFor(o, runs, first)
                    .ifPresent(command -> stores.run(s -> s.apply(o.id(), command, now)));
        }
    }

    /** Run {@code id}'s status as {@code record} says, but working while the record is the one from before its prompt. */
    private RunStatus runStatus(String id, SessionRecord record) {
        SessionRecord before = promptedFrom.get(id);
        if (before != null) {
            if (before.status() == record.status() && before.updatedAt() == record.updatedAt()) {
                return RunStatus.WORKING;
            }
            promptedFrom.remove(id); // written since: the catalog is up to date with the turn
        }
        return runStatus(record.status());
    }

    static RunStatus runStatus(SessionRecord.Status status) {
        return switch (status) {
            case IDLE -> RunStatus.IDLE;
            case WORKING -> RunStatus.WORKING;
            case NEEDS_YOU -> RunStatus.NEEDS_YOU;
            case DONE -> RunStatus.DONE;
            case FAILED -> RunStatus.FAILED;
        };
    }

    /** The objective chat {@code chatId} works on and that has not ended, if any. */
    @Nullable
    Objective openFor(String chatId) {
        for (Objective o : all) {
            if (!o.state().terminal() && o.runIds().contains(chatId)) {
                return o;
            }
        }
        return null;
    }

    /** What chat {@code chatId}'s card shows: its open objective, else its latest ended one; null for none. */
    @Nullable
    Objective shownFor(String chatId) {
        Objective open = openFor(chatId);
        if (open != null) {
            return open;
        }
        for (Objective o : all) { // newest first
            if (o.runIds().contains(chatId)) {
                return o;
            }
        }
        return null;
    }

    /** What a chat showed, as it happens: a compaction means the agent may have lost the brief, so it goes again. */
    void heard(String chatId, TranscriptEvent event) {
        if (event instanceof TranscriptEvent.Compacted) {
            Objective o = openFor(chatId);
            if (o != null) {
                briefDue.add(o.id());
            }
        }
    }

    /**
     * Chat {@code chatId} sends a prompt: what goes with it. Its objective's brief when one is due, taken so it goes
     * once and recorded as sent; null when none is. Its objective works from here, said now, since a turn quicker
     * than the catalog's listing would never show it working.
     */
    @Nullable
    String prompting(String chatId) {
        Objective o = openFor(chatId);
        if (o == null) {
            return null;
        }
        long now = clock.getAsLong();
        host.record(chatId).ifPresent(r -> promptedFrom.put(chatId, r));
        boolean due = briefDue.remove(o.id());
        stores.run(s -> {
            if (due) {
                s.apply(o.id(), new ObjectiveCommand.BriefSent(chatId), now);
            }
            s.apply(o.id(), new ObjectiveCommand.RunWorking(), now);
        });
        return due ? ObjectiveBrief.of(o, host.redact()) : null;
    }

    /** Whether objective {@code id}'s card shows its details. */
    boolean expanded(String id) {
        return expanded.contains(id);
    }

    /** Shows or hides objective {@code id}'s details on its card. */
    void setExpanded(String id, boolean value) {
        if (value ? expanded.add(id) : expanded.remove(id)) {
            host.changed();
        }
    }

    /** Objective {@code id}'s events, oldest first, given to {@code then} on the FX thread. */
    void events(String id, Consumer<List<ObjectiveEvent>> then) {
        stores.run(s -> {
            List<ObjectiveEvent> events;
            try {
                events = s.events(id);
            } catch (java.io.IOException e) {
                events = List.of();
            }
            List<ObjectiveEvent> read = events;
            Platform.runLater(() -> then.accept(read));
        });
    }

    /** Registers the objective commands; they act on the chat the focused side shows. */
    void register(CommandRegistry registry) {
        registry.register(Command.of(MAKE, this::make));
        registry.register(Command.of(EDIT, () -> withShown(this::edit)));
        registry.register(Command.of(ACCEPT, () -> withShown(this::accept)));
        registry.register(Command.of(CANCEL, () -> withShown(o -> send(o, new ObjectiveCommand.Cancel()))));
        registry.register(Command.of(GIVE_UP, () -> withShown(o -> send(o, new ObjectiveCommand.GiveUp()))));
    }

    /** The commands, for the Session menu. */
    static List<String> menuRows() {
        return List.of(MAKE, EDIT, ACCEPT, CANCEL, GIVE_UP);
    }

    private void withShown(Consumer<Objective> action) {
        String shown = host.shownId();
        Objective o = shown == null ? null : openFor(shown);
        if (o == null) {
            host.echo().say(tr("ade.objective.none"));
            return;
        }
        action.accept(o);
    }

    /** Make Objective: the shown chat becomes an objective's first run. */
    void make() {
        String shown = host.shownId();
        SessionRecord record = shown == null ? null : host.record(shown).orElse(null);
        if (shown == null || record == null) {
            host.echo().say(tr("ade.objective.noSession"));
            return;
        }
        if (store == null) {
            host.echo().say(tr("ade.objective.notReady"));
            return;
        }
        if (openFor(shown) != null) {
            host.echo().say(tr("ade.objective.already"));
            return;
        }
        Draft draft = ask.apply(new Draft(record.title(), List.of()), true).orElse(null);
        if (draft == null || draft.outcome().isBlank()) {
            return;
        }
        long now = clock.getAsLong();
        call(s -> s.create(record.projectFolder(), draft.outcome(), draft.criteria(), shown, now), made -> {
            briefDue.add(made.id());
            expanded.add(made.id());
            host.echo().say(tr("ade.objective.made"));
            host.changed();
        });
    }

    /** Edit Objective: revises the outcome and criteria; the agent gets the new brief with the next prompt. */
    void edit(Objective o) {
        List<String> texts = o.criteria().stream().map(Criterion::text).toList();
        Draft draft = ask.apply(new Draft(o.outcome(), texts), false).orElse(null);
        if (draft == null) {
            return;
        }
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), new ObjectiveCommand.Revise(draft.outcome(), draft.criteria()), now), result -> {
            if (result instanceof ObjectiveTransitions.Changed) {
                briefDue.add(o.id());
            }
            said(result);
        });
    }

    /** Accept: with every criterion met at once; else only after the developer says so, recorded as such. */
    void accept(Objective o) {
        if (ObjectiveTransitions.busy(o)) {
            host.echo().error(tr("ade.objective.refused.busy"));
            return;
        }
        boolean override = false;
        if (!o.allMet()) {
            if (!Boolean.TRUE.equals(confirmUnmet.apply(o))) {
                return;
            }
            override = true;
        }
        send(o, new ObjectiveCommand.Accept(override));
    }

    /** Marks criterion {@code criterionId} of objective {@code o} met or not checked. */
    void setCriterion(Objective o, String criterionId, boolean met) {
        send(
                o,
                new ObjectiveCommand.SetCriterion(
                        criterionId, met ? Criterion.Status.MET : Criterion.Status.UNVERIFIED));
    }

    /** Sends the developer's {@code command}; a refusal is said in the echo area. */
    void send(Objective o, ObjectiveCommand command) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), command, now), this::said);
    }

    private void said(ObjectiveTransitions.Result result) {
        if (result instanceof ObjectiveTransitions.Refused refused) {
            host.echo().error(tr("ade.objective.refused." + refused.reason()));
        }
    }

    /** Runs {@code task} on the store's chain and gives its result to {@code then} on the FX thread. */
    private <T> void call(Function<ObjectiveStore, T> task, Consumer<T> then) {
        CompletableFuture<T> result = new CompletableFuture<>();
        stores.run(s -> {
                    try {
                        result.complete(task.apply(s));
                    } catch (RuntimeException e) {
                        result.completeExceptionally(e);
                        throw e;
                    }
                })
                .exceptionally(failure -> null);
        result.whenComplete((value, failure) -> Platform.runLater(() -> {
            if (disposed) {
                return;
            }
            if (failure != null) {
                LOG.log(Level.WARNING, "An objective change failed", failure);
                host.echo().error(tr("ade.objective.failed"));
                return;
            }
            then.accept(value);
        }));
    }

    void dispose() {
        disposed = true;
        Runnable stop = unobserve;
        unobserve = null;
        if (stop != null) {
            stop.run();
        }
    }

    private Optional<Draft> askDialog(Draft draft, boolean making) {
        Dialog<Draft> dialog = Dialogs.styled(new Dialog<>());
        Window w = host.window();
        if (w != null) {
            dialog.initOwner(w);
        }
        dialog.setTitle(tr(making ? "ade.objective.dialog.makeTitle" : "ade.objective.dialog.editTitle"));
        dialog.setHeaderText(null);
        TextField outcome = new TextField(draft.outcome());
        outcome.setPrefColumnCount(48);
        outcome.setAccessibleText(tr("ade.objective.dialog.outcome"));
        TextArea criteria = new TextArea(String.join("\n", draft.criteria()));
        criteria.setPrefRowCount(6);
        criteria.setWrapText(true);
        criteria.setAccessibleText(tr("ade.objective.dialog.criteria"));
        TextInputKeymap.install(outcome, host.keymap());
        TextInputKeymap.install(criteria, host.keymap());
        GridPane grid = UiZoom.gaps(Dialogs.labelColumn(new GridPane()), 8, 8);
        grid.add(new Label(tr("ade.objective.dialog.outcome")), 0, 0);
        grid.add(outcome, 1, 0);
        grid.add(new Label(tr("ade.objective.dialog.criteria")), 0, 1);
        grid.add(criteria, 1, 1);
        GridPane.setHgrow(outcome, Priority.ALWAYS);
        GridPane.setHgrow(criteria, Priority.ALWAYS);
        dialog.getDialogPane().setContent(grid);
        ButtonType go = Dialogs.action(tr(making ? "ade.objective.dialog.make" : "ade.objective.dialog.save"));
        dialog.getDialogPane().getButtonTypes().setAll(go, Dialogs.cancel());
        dialog.getDialogPane()
                .lookupButton(go)
                .disableProperty()
                .bind(outcome.textProperty().isEmpty());
        dialog.setResultConverter(b -> b == go
                ? new Draft(
                        outcome.getText().strip(), List.of(criteria.getText().split("\\R")))
                : null);
        dialog.setOnShown(e -> outcome.requestFocus());
        return Dialogs.showAndWait(dialog);
    }

    private Boolean confirmUnmetDialog(Objective o) {
        int unmet = o.criteria().size() - o.metCount();
        return Confirm.ask(
                host.window(),
                tr("ade.objective.acceptUnmet.title"),
                tr("ade.objective.acceptUnmet.message", unmet, o.criteria().size()),
                tr("ade.objective.acceptUnmet.action"));
    }
}
