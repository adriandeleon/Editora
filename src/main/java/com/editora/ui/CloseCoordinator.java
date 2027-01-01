package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Tab;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Owns tab/window close prompts and exact-state revalidation across nested JavaFX event loops. */
final class CloseCoordinator {

    private record BufferToken(@Nullable Path path, long version, boolean dirty) {}

    static final class ApprovalState {
        private final IdentityHashMap<EditorBuffer, BufferToken> discardedBuffers = new IdentityHashMap<>();
        private final IdentityHashMap<TabContent, Object> discardedContent = new IdentityHashMap<>();
    }

    record Sweep(boolean allowed, boolean prompted) {}

    /** What the close question for an edited buffer came to. */
    enum Answer {
        /** Discarded, or saved where waiting is allowed: close now. */
        CLOSE,
        /** Cancelled: keep it open. */
        CANCEL,
        /** Save picked: the write runs off the FX thread, and the close is asked for again once it has landed. */
        SAVING
    }

    private final Stage stage;
    private final EditorArea editorArea;
    private final Set<Tab> pinned;
    private final Function<Tab, @Nullable EditorBuffer> bufferOf;
    private final FileWorkflowCoordinator files;
    private final Runnable persistSession;

    CloseCoordinator(
            Stage stage,
            EditorArea editorArea,
            Set<Tab> pinned,
            Function<Tab, @Nullable EditorBuffer> bufferOf,
            FileWorkflowCoordinator files,
            Runnable persistSession) {
        this.stage = stage;
        this.editorArea = editorArea;
        this.pinned = pinned;
        this.bufferOf = bufferOf;
        this.files = files;
        this.persistSession = persistSession;
    }

    /** {@link #confirmClose(Tab, Runnable)} where waiting for a save is allowed: tests. */
    boolean confirmClose(Tab tab) {
        return confirmClose(tab, null);
    }

    /**
     * Whether {@code tab} may close now. A Save picked in the question writes off the FX thread (PERF-01, Pauta 6.2.0):
     * the tab stays for now, and {@code afterSave} asks for the close again once the write has landed.
     */
    boolean confirmClose(Tab tab, @Nullable Runnable afterSave) {
        EditorBuffer buffer = bufferOf.apply(tab);
        if (buffer != null && pinned.contains(tab) && !confirmPinned(buffer)) {
            return false;
        }
        if (buffer != null) {
            return askCloseIfDirty(buffer, afterSave) == Answer.CLOSE;
        }
        return tab != null && tab.getUserData() instanceof TabContent content
                ? confirmCloseIfDirty(content, afterSave)
                : true;
    }

    private boolean confirmPinned(EditorBuffer buffer) {
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION));
        alert.initOwner(stage);
        alert.setTitle(tr("dialog.pinnedTab.title"));
        alert.setHeaderText(tr("dialog.pinnedTab.header", buffer.getTitle()));
        alert.setContentText(null);
        ButtonType close = new ButtonType(tr("dialog.close"));
        ButtonType cancel = Dialogs.cancel();
        alert.getButtonTypes().setAll(close, cancel);
        Optional<ButtonType> result = Dialogs.showAndWait(alert);
        return result.isPresent() && result.get() == close;
    }

    /**
     * The close question for {@code buffer} where waiting for the write is allowed: the quit, and tests. Everything
     * else asks with {@link #askCloseIfDirty}.
     */
    boolean confirmCloseIfDirty(EditorBuffer buffer) {
        return askCloseIfDirty(buffer, null) == Answer.CLOSE;
    }

    /**
     * Asks whether to save {@code buffer}'s unsaved changes before it closes. Save writes off the FX thread (PERF-01,
     * Pauta 6.2.0) and answers {@link Answer#SAVING}: {@code afterSave} runs once the write has landed, and asks for
     * the close again. With no {@code afterSave} (the quit, which may wait) it waits for the write instead.
     */
    Answer askCloseIfDirty(EditorBuffer buffer, @Nullable Runnable afterSave) {
        return askCloseIfDirty(buffer, afterSave, () -> {});
    }

    /** As above; {@code saveFailed} runs when the Save picked could not write the file. */
    Answer askCloseIfDirty(EditorBuffer buffer, @Nullable Runnable afterSave, Runnable saveFailed) {
        if (!buffer.isDirty() && !files.hasPendingSave(buffer)) {
            return Answer.CLOSE;
        }
        Alert alert = unsavedAlert(buffer.getTitle(), "dialog.save");
        ButtonType save = alert.getButtonTypes().get(0);
        ButtonType discard = alert.getButtonTypes().get(1);
        ButtonType cancel = alert.getButtonTypes().get(2);
        Optional<ButtonType> result = Dialogs.showAndWait(alert);
        if (result.isEmpty() || result.get() == cancel) {
            return Answer.CANCEL;
        }
        if (result.get() == save) {
            if (afterSave == null) {
                return files.saveSynchronously(buffer) && !buffer.isDirty() && !files.hasPendingSave(buffer)
                        ? Answer.CLOSE
                        : Answer.CANCEL;
            }
            files.saveThen(buffer, saved -> {
                if (saved) {
                    afterSave.run(); // asks again: a buffer edited meanwhile is asked about again
                } else {
                    saveFailed.run();
                }
            });
            return Answer.SAVING;
        }
        files.invalidatePendingWrites(buffer);
        return result.get() == discard ? Answer.CLOSE : Answer.CANCEL;
    }

    private boolean confirmCloseIfDirty(TabContent content, @Nullable Runnable afterSave) {
        if (!content.hasUnsavedChanges()) {
            return true;
        }
        Alert alert = unsavedAlert(content.title(), content.closeSaveActionKey());
        ButtonType save = alert.getButtonTypes().get(0);
        ButtonType discard = alert.getButtonTypes().get(1);
        ButtonType cancel = alert.getButtonTypes().get(2);
        Optional<ButtonType> result = Dialogs.showAndWait(alert);
        if (result.isEmpty() || result.get() == cancel) {
            return false;
        }
        return result.get() == discard
                || result.get() == save && content.saveBeforeClose(afterSave) && !content.hasUnsavedChanges();
    }

    /**
     * The words of the unsaved-changes question about the tab titled {@code title}. Its answers: Save (0), worded by
     * {@code saveKey}, and Discard (1).
     */
    static Confirm.Choice unsavedQuestion(String title, String saveKey) {
        return Confirm.choice(
                tr("dialog.unsaved.title"),
                tr("dialog.unsaved.header", title),
                null,
                tr(saveKey),
                tr("dialog.discard"));
    }

    /**
     * The words of "Quit?", naming the terminals ({@code busy}, "title (program)") that quitting ends. Its answer:
     * Quit (0).
     */
    static Confirm.Choice quitQuestion(List<String> busy) {
        return quitQuestion(busy, 0);
    }

    /**
     * The words of "Quit?", saying how many agents ({@code agents}, a turn running in an IDE window or the ADE) and
     * which terminals ({@code busy}) quitting stops (ADE full review 2026-12-10, L7). Its answer: Quit (0).
     */
    static Confirm.Choice quitQuestion(List<String> busy, int agents) {
        List<String> stops = new ArrayList<>();
        if (agents > 0) {
            stops.add(tr(agents == 1 ? "dialog.quit.agents.one" : "dialog.quit.agents.many", agents));
        }
        if (!busy.isEmpty()) {
            stops.add(tr("terminal.closeWindow.running", "• " + String.join("\n• ", busy)));
        }
        return Confirm.choice(
                tr("dialog.quit.title"),
                tr("dialog.quit.header"),
                stops.isEmpty() ? null : String.join("\n\n", stops),
                tr("dialog.quit.button"));
    }

    private Alert unsavedAlert(String title, String saveKey) {
        Confirm.Choice words = unsavedQuestion(title, saveKey);
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION));
        alert.initOwner(stage);
        alert.setTitle(words.title());
        alert.setHeaderText(words.header());
        alert.setContentText(words.message());
        ButtonType save = new ButtonType(words.answer(0));
        ButtonType discard = new ButtonType(words.answer(1));
        ButtonType cancel = Dialogs.cancel();
        alert.getButtonTypes().setAll(save, discard, cancel);
        MainController.styleUnsavedChangesButtons(alert, save, discard);
        // Saving is an option, so Save is the one default button: Enter keeps the work, and the red Discard
        // runs only from its own button.
        Dialogs.defaultTo(alert, save);
        return alert;
    }

    boolean confirmQuit() {
        return confirmQuit(List.of());
    }

    /** "Quit?", saying which terminals ({@code busy}, "title (program)") quitting ends. */
    boolean confirmQuit(List<String> busy) {
        return confirmQuit(busy, 0);
    }

    /** "Quit?", saying how many agents and which terminals ({@code busy}, "title (program)") quitting ends. */
    boolean confirmQuit(List<String> busy, int agents) {
        return confirmQuit(busy, agents, null);
    }

    /**
     * {@link #confirmQuit(List, int)} asked from {@code askFrom}: the ADE window, when the quit came from there
     * (re-check 2026-12-11, F2); this window when null.
     */
    boolean confirmQuit(List<String> busy, int agents, @Nullable Window askFrom) {
        Confirm.Choice words = quitQuestion(busy, agents);
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION));
        alert.initOwner(askFrom != null ? askFrom : stage);
        alert.setTitle(words.title());
        alert.setHeaderText(words.header());
        alert.setContentText(words.message());
        ButtonType quit = new ButtonType(words.answer(0));
        ButtonType cancel = Dialogs.cancel();
        alert.getButtonTypes().setAll(quit, cancel);
        MainController.styleQuitButtonAsDanger(alert, quit);
        Dialogs.destructive(alert, quit); // red, never the default: Cancel is the default button
        Optional<ButtonType> result = Dialogs.showAndWait(alert);
        return result.isPresent() && result.get() == quit;
    }

    /** {@link #confirmSweep(ApprovalState, Runnable)} where waiting for a save is allowed: tests. */
    Sweep confirmSweep(ApprovalState approvals) {
        return confirmSweep(approvals, null);
    }

    /**
     * One validation pass over the window's tabs, asking about each unsaved one; discard approvals remain valid only
     * for the exact state the user saw. {@code afterSave}: where a Save picked goes on
     * once its write has landed (the pass stops, as at a Cancel); null only at the quit, which may wait for the write.
     */
    Sweep confirmSweep(ApprovalState approvals, @Nullable Runnable afterSave) {
        boolean prompted = false;
        for (Tab tab : new ArrayList<>(editorArea.tabs())) {
            EditorBuffer buffer = bufferOf.apply(tab);
            if (buffer == null) {
                if (tab.getUserData() instanceof TabContent content && content.hasUnsavedChanges()) {
                    Object token = content.unsavedStateToken();
                    if (Objects.equals(approvals.discardedContent.get(content), token)) {
                        continue;
                    }
                    editorArea.select(tab);
                    prompted = true;
                    if (!confirmCloseIfDirty(content, afterSave)) {
                        return new Sweep(false, true);
                    }
                    if (content.hasUnsavedChanges()) {
                        approvals.discardedContent.put(content, content.unsavedStateToken());
                    } else {
                        approvals.discardedContent.remove(content);
                    }
                }
                continue;
            }
            if (!buffer.isDirty() && !files.hasPendingSave(buffer)) {
                approvals.discardedBuffers.remove(buffer);
                continue;
            }
            BufferToken token = token(buffer);
            if (Objects.equals(approvals.discardedBuffers.get(buffer), token)) {
                continue;
            }
            editorArea.select(tab);
            prompted = true;
            if (askCloseIfDirty(buffer, afterSave) != Answer.CLOSE) {
                return new Sweep(false, true);
            }
            if (buffer.isDirty() || files.hasPendingSave(buffer)) {
                approvals.discardedBuffers.put(buffer, token(buffer));
            } else {
                approvals.discardedBuffers.remove(buffer);
            }
        }
        return new Sweep(true, prompted);
    }

    /** {@link #confirmCloseAll(Runnable)} where waiting for a save is allowed: tests. */
    boolean confirmCloseAll() {
        return confirmCloseAll(null);
    }

    /** Asks about every unsaved tab of the window, then saves its session; {@code afterSave} as {@link #confirmSweep}. */
    boolean confirmCloseAll(@Nullable Runnable afterSave) {
        ApprovalState approvals = new ApprovalState();
        List<Tab> unsaved = unsavedTabs();
        All all = askAboutAll(stage, titles(unsaved));
        if (all == All.CANCEL || (all == All.SAVE && !saveAll(unsaved, afterSave))) {
            return false;
        }
        if (all == All.DISCARD) {
            discardAll(unsaved, approvals);
        }
        while (true) {
            Sweep sweep = confirmSweep(approvals, afterSave);
            if (!sweep.allowed()) {
                return false;
            }
            if (!sweep.prompted()) {
                persistSession.run();
                return true;
            }
        }
    }

    /** What the one question about several unsaved tabs came to. */
    enum All {
        SAVE,
        DISCARD,
        /** Ask about each, one after the other; also where there are not several. */
        EACH,
        CANCEL
    }

    /** How many unsaved tabs the question names; it says how many more there are. */
    private static final int NAMED = 12;

    /** The words of the question about several unsaved tabs. Its answers: Save All (0), Discard All (1), Each (2). */
    static Confirm.Choice unsavedAllQuestion(List<String> titles) {
        List<String> lines = new ArrayList<>();
        titles.stream().limit(NAMED).forEach(title -> lines.add("• " + title));
        if (titles.size() > NAMED) {
            lines.add(tr("dialog.unsavedAll.more", titles.size() - NAMED));
        }
        return Confirm.choice(
                tr("dialog.unsaved.title"),
                tr("dialog.unsavedAll.header", titles.size()),
                String.join("\n", lines),
                tr("dialog.saveAll"),
                tr("dialog.discardAll"),
                tr("dialog.unsavedAll.each"));
    }

    /** Asks once about all the unsaved tabs called {@code titles}; with fewer than two there is nothing to ask here. */
    static All askAboutAll(Window owner, List<String> titles) {
        if (titles.size() < 2) {
            return All.EACH;
        }
        Confirm.Choice words = unsavedAllQuestion(titles);
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION));
        alert.initOwner(owner);
        alert.setTitle(words.title());
        alert.setHeaderText(words.header());
        alert.setContentText(words.message());
        ButtonType save = new ButtonType(words.answer(0));
        ButtonType discard = new ButtonType(words.answer(1));
        ButtonType each = new ButtonType(words.answer(2));
        ButtonType cancel = Dialogs.cancel();
        alert.getButtonTypes().setAll(save, discard, each, cancel);
        MainController.styleUnsavedChangesButtons(alert, save, discard);
        Dialogs.defaultTo(alert, save); // Enter keeps the work, as in the question about one
        ButtonType picked = Dialogs.showAndWait(alert).orElse(cancel);
        if (picked == save) {
            return All.SAVE;
        }
        if (picked == discard) {
            return All.DISCARD;
        }
        return picked == each ? All.EACH : All.CANCEL;
    }

    /** Those of {@code tabs} with changes that are not on disk. */
    List<Tab> unsavedTabs(List<Tab> tabs) {
        return tabs.stream().filter(this::isUnsaved).toList();
    }

    private boolean isUnsaved(Tab tab) {
        EditorBuffer buffer = bufferOf.apply(tab);
        return buffer != null
                ? buffer.isDirty() || files.hasPendingSave(buffer)
                : tab.getUserData() instanceof TabContent content && content.hasUnsavedChanges();
    }

    /** What the question calls each of {@code tabs}. */
    List<String> titles(List<Tab> tabs) {
        List<String> titles = new ArrayList<>();
        for (Tab tab : tabs) {
            EditorBuffer buffer = bufferOf.apply(tab);
            if (buffer != null) {
                titles.add(buffer.getTitle());
            } else if (tab.getUserData() instanceof TabContent content) {
                titles.add(content.title());
            }
        }
        return titles;
    }

    /**
     * Saves each of {@code tabs}; true once all are on disk. It stops at the first that cannot be saved, with that tab
     * in front. With {@code afterSave} nothing is waited for (PERF-01, Pauta 6.2.0): false, and {@code afterSave} runs
     * once the last write has landed.
     */
    boolean saveAll(List<Tab> tabs, @Nullable Runnable afterSave) {
        if (afterSave != null) {
            saveNext(tabs, 0, afterSave);
            return false;
        }
        for (Tab tab : tabs) {
            EditorBuffer buffer = bufferOf.apply(tab);
            if (buffer == null || buffer.getPath() == null) {
                editorArea.select(tab); // Save As asks where: show what for
            }
            boolean saved = buffer != null
                    ? files.saveSynchronously(buffer)
                    : tab.getUserData() instanceof TabContent content && content.saveBeforeClose(null);
            if (!saved || isUnsaved(tab)) {
                editorArea.select(tab);
                return false;
            }
        }
        return true;
    }

    private void saveNext(List<Tab> tabs, int index, Runnable afterSave) {
        if (index >= tabs.size()) {
            afterSave.run(); // asks again: a tab edited meanwhile is asked about again
            return;
        }
        Tab tab = tabs.get(index);
        Runnable next = () -> saveNext(tabs, index + 1, afterSave);
        if (!isUnsaved(tab)) {
            next.run();
            return;
        }
        EditorBuffer buffer = bufferOf.apply(tab);
        if (buffer == null || buffer.getPath() == null) {
            editorArea.select(tab);
        }
        if (buffer != null) {
            files.saveThen(buffer, saved -> {
                if (saved) {
                    next.run();
                } else {
                    editorArea.select(tab);
                }
            });
        } else if (tab.getUserData() instanceof TabContent content
                && content.saveBeforeClose(next)
                && !content.hasUnsavedChanges()) {
            next.run(); // saved at once; otherwise it runs `next` itself when it has saved
        }
    }

    /** Lets each of {@code tabs} close without saving, as long as it stays exactly as it is now. */
    void discardAll(List<Tab> tabs, ApprovalState approvals) {
        for (Tab tab : tabs) {
            EditorBuffer buffer = bufferOf.apply(tab);
            if (buffer != null) {
                files.invalidatePendingWrites(buffer);
                approvals.discardedBuffers.put(buffer, token(buffer));
            } else if (tab.getUserData() instanceof TabContent content) {
                approvals.discardedContent.put(content, content.unsavedStateToken());
            }
        }
    }

    /** {@link #unsavedTabs} of this window's tabs. */
    List<Tab> unsavedTabs() {
        return unsavedTabs(editorArea.tabs());
    }

    private static BufferToken token(EditorBuffer buffer) {
        return new BufferToken(buffer.getPath(), buffer.docVersion(), buffer.isDirty());
    }
}
