package com.editora.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.LazyTooltip;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What a prompt field does beyond plain text, shared by the IDE's AI Agent panel ({@link AgentPanel}) and the ADE's
 * composer ({@link AdeComposer}): the {@code @} list (files, symbols and the rest of a mention source) and the
 * {@code /} list (local commands and the agent's own), the files attached to the prompt being written (a pick, a
 * paste, a drop), and the prompts sent, walked with Up and Down. The field and the chips are the caller's; this
 * keeps the lists and the books, and handles the keys that mean something here ({@link #handleKey}). FX thread.
 */
final class AgentPromptAssist {

    /** The {@code @word} or {@code /word} being typed at the caret, or null. Pure. */
    record Trigger(char sigil, int start, String query) {}

    /** Most prompts Up and Down walk. */
    static final int MAX_HISTORY = 100;

    private final TextArea input;
    private final Runnable mentionsChanged;
    private final AgentSuggestions suggestions = new AgentSuggestions();
    private final List<AgentMention> mentions = new ArrayList<>();

    /** Prompts sent, oldest first, for Up and Down. */
    private final List<String> history = new ArrayList<>();
    /** Where Up and Down are in {@link #history}: its size when not walking it. */
    private int historyAt;
    /** The prompt being written when the walk started, put back past the newest. */
    private String historyDraft = "";

    private BiConsumer<String, Consumer<List<AgentMention>>> mentionSource = (q, then) -> {};
    private Supplier<List<AgentPanel.SlashCommand>> slashSource = List::of;
    /** A muted last row of the {@code /} list (the ADE's, while its agent has offered no commands); null: none. */
    private Supplier<@Nullable String> slashNote = () -> null;
    /** A last row of the {@code @} list (the ADE's, while a folder is first read); null: none. */
    private Supplier<@Nullable String> mentionNote = () -> null;
    /** Saves a pasted picture to a file of its own, off the FX thread, and answers it (null: not saved). */
    private BiConsumer<Image, Consumer<@Nullable Path>> savePicture = (image, then) -> then.accept(null);
    /** Counts @ queries, so a late answer to an old one is dropped. */
    private long mentionQuery;

    /**
     * Assists {@code input}: the lists follow its text and caret, and lose the field's focus with it.
     * {@code mentionsChanged} runs whenever the attached files change (the caller redraws its chips).
     */
    AgentPromptAssist(TextArea input, Runnable mentionsChanged) {
        this.input = input;
        this.mentionsChanged = mentionsChanged;
        input.textProperty().addListener((obs, was, now) -> updateSuggestions());
        input.caretPositionProperty().addListener((obs, was, now) -> updateSuggestions());
    }

    AgentSuggestions suggestions() {
        return suggestions;
    }

    /** Sets what the {@code @} list offers for a query (answered on the FX thread, maybe later). */
    void setMentionSource(BiConsumer<String, Consumer<List<AgentMention>>> source) {
        this.mentionSource = source;
    }

    /** Sets what the {@code /} list offers. */
    void setSlashSource(Supplier<List<AgentPanel.SlashCommand>> source) {
        this.slashSource = source;
    }

    /**
     * Sets the row said under the {@code /} list's commands, asked each time the list shows (null: no row). Choosing
     * it closes the list. The IDE panel sets none.
     */
    void setSlashNote(Supplier<@Nullable String> note) {
        this.slashNote = note;
    }

    /**
     * Sets the row said under the {@code @} list's rows, asked each time the source answers (null: no row), so a list
     * with nothing to offer yet can say why. Choosing it closes the list. The IDE panel sets none.
     */
    void setMentionNote(Supplier<@Nullable String> note) {
        this.mentionNote = note;
    }

    /** Sets how a pasted picture is saved to a file to attach. */
    void setPictureSaver(BiConsumer<Image, Consumer<@Nullable Path>> saver) {
        this.savePicture = saver;
    }

    // --- what is attached ----------------------------------------------------------------------------------------

    /** What is attached to the prompt being written, in the order attached. */
    List<AgentMention> mentions() {
        return List.copyOf(mentions);
    }

    /** Attaches {@code mention} to the prompt being written (once). */
    void addMention(AgentMention mention) {
        if (!mentions.contains(mention)) {
            mentions.add(mention);
            mentionsChanged.run();
        }
    }

    /** Takes {@code mention} off the prompt being written. */
    void removeMention(AgentMention mention) {
        if (mentions.remove(mention)) {
            mentionsChanged.run();
        }
    }

    /** Attaches {@code more} after what is attached already (a prompt given back to the field). */
    void addMentions(List<AgentMention> more) {
        boolean changed = false;
        for (AgentMention m : more) {
            if (!mentions.contains(m)) {
                mentions.add(m);
                changed = true;
            }
        }
        if (changed) {
            mentionsChanged.run();
        }
    }

    /** Takes everything off (the prompt was sent with it). */
    void clearMentions() {
        if (!mentions.isEmpty()) {
            mentions.clear();
            mentionsChanged.run();
        }
    }

    /** A file chooser over {@code owner}, several files at once, any folder; each is attached. */
    void chooseFiles(@Nullable Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(tr("agent.attachFilesTitle"));
        List<File> files = chooser.showOpenMultipleDialog(owner);
        if (files != null) {
            files.forEach(f -> addMention(AgentMention.upload(f.toPath())));
        }
    }

    /** Attaches each of {@code files} (dropped on the composer). */
    void attachFiles(List<File> files) {
        files.forEach(f -> addMention(AgentMention.upload(f.toPath())));
    }

    /**
     * A paste into the prompt that carries files (copied in a file manager) or a picture (a screenshot) and no text
     * attaches them instead. True when it did.
     */
    boolean pasteAttachments(Clipboard clipboard) {
        if (clipboard.hasString() && !clipboard.hasFiles()) {
            return false; // text: the prompt's own paste
        }
        if (clipboard.hasFiles()) {
            attachFiles(clipboard.getFiles());
            return true;
        }
        if (clipboard.hasImage()) {
            attachPicture(clipboard.getImage());
            return true;
        }
        return false;
    }

    /**
     * What dropped on the composer attaches: its files, else a picture with no file (an image dragged out of a web
     * browser), saved as a PNG of its own as a pasted one is. True when it attached something. A {@link javafx.scene.input.Dragboard}
     * is a {@link Clipboard}: tests hand it the system clipboard.
     */
    boolean dropAttachments(Clipboard board) {
        if (board.hasFiles()) {
            attachFiles(board.getFiles());
            return true;
        }
        if (board.hasImage()) {
            attachPicture(board.getImage());
            return true;
        }
        return false;
    }

    /** Whether {@code board} holds something {@link #dropAttachments} attaches. */
    static boolean dropsAttachments(Clipboard board) {
        return board.hasFiles() || board.hasImage();
    }

    /** Saves {@code image} (pasted, or dropped with no file) as a PNG of its own and attaches it once saved. */
    private void attachPicture(@Nullable Image image) {
        if (image == null) {
            return;
        }
        savePicture.accept(image, saved -> {
            if (saved != null) {
                addMention(AgentMention.upload(saved));
            }
        });
    }

    // --- the keys ------------------------------------------------------------------------------------------------

    /** Whether {@code e} is a paste: Shortcut+V, or the keymap's paste (Emacs C-y). */
    static boolean isPaste(KeyEvent e) {
        return (e.isShortcutDown() && e.getCode() == KeyCode.V && !e.isShiftDown() && !e.isAltDown())
                || "edit.paste".equals(keymapCommand(e));
    }

    /** The command the configured keymap binds {@code e}'s chord to ({@code nav.lineDown} for Emacs C-n), or null. */
    static @Nullable String keymapCommand(KeyEvent e) {
        KeymapManager keymap = TextInputKeymap.sharedKeymap();
        if (keymap == null) {
            return null;
        }
        String chord = KeyDispatcher.chord(e);
        return chord == null ? null : keymap.commandFor(chord);
    }

    /**
     * The keys that mean something before the caller's own (Enter, Esc): a paste of files or a picture, the open
     * list's Up, Down, Enter, Tab and Esc, and Backspace in an empty prompt (takes the last attachment off). True,
     * with the event consumed, when it was one of them.
     */
    boolean handleKey(KeyEvent e) {
        String command = keymapCommand(e);
        if (isPaste(e) && pasteAttachments(Clipboard.getSystemClipboard())) {
            e.consume();
            return true;
        }
        // The keymap's line up/down (Emacs C-p/C-n) and cancel (C-g) do here what the arrows and Esc do.
        boolean down = e.getCode() == KeyCode.DOWN || "nav.lineDown".equals(command);
        boolean up = e.getCode() == KeyCode.UP || "nav.lineUp".equals(command);
        boolean cancel = e.getCode() == KeyCode.ESCAPE || "edit.cancel".equals(command);
        if (suggestions.showing()) {
            if (down) {
                suggestions.move(1);
            } else if (up) {
                suggestions.move(-1);
            } else if (cancel) {
                suggestions.hide();
            } else if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.TAB) {
                if (e.isShiftDown() && e.getCode() == KeyCode.ENTER) {
                    return false;
                }
                suggestions.choose();
            } else {
                return false;
            }
            e.consume();
            return true;
        }
        String text = input.getText() == null ? "" : input.getText();
        if (e.getCode() == KeyCode.BACK_SPACE && text.isEmpty() && !mentions.isEmpty()) {
            e.consume(); // an empty prompt: Backspace takes the last attachment off, as in a chat app (AGENTUI-7)
            mentions.remove(mentions.size() - 1);
            mentionsChanged.run();
            return true;
        }
        return false;
    }

    /**
     * Up at the start of the prompt walks back through the prompts sent, Down at its end forward again, the prompt
     * being written kept past the newest. True, with the event consumed, when it moved.
     */
    boolean handleHistoryKey(KeyEvent e) {
        String command = keymapCommand(e);
        boolean down = e.getCode() == KeyCode.DOWN || "nav.lineDown".equals(command);
        boolean up = e.getCode() == KeyCode.UP || "nav.lineUp".equals(command);
        String text = input.getText() == null ? "" : input.getText();
        if (up && input.getCaretPosition() == 0 && historyAt > 0) {
            e.consume();
            if (historyAt == history.size()) {
                historyDraft = text;
            }
            historyAt--;
            input.setText(history.get(historyAt));
            input.positionCaret(0);
            return true;
        }
        if (down && input.getCaretPosition() == text.length() && historyAt < history.size()) {
            e.consume();
            historyAt++;
            input.setText(historyAt == history.size() ? historyDraft : history.get(historyAt));
            input.positionCaret(input.getLength());
            return true;
        }
        return false;
    }

    // --- the prompts sent ----------------------------------------------------------------------------------------

    /** Adds {@code text} to the prompts Up walks (not twice in a row), and ends a walk. */
    void remember(String text) {
        if (!text.isEmpty()
                && (history.isEmpty() || !history.get(history.size() - 1).equals(text))) {
            history.add(text);
            if (history.size() > MAX_HISTORY) {
                history.remove(0);
            }
        }
        historyAt = history.size();
        historyDraft = "";
    }

    /** The prompts Up walks, oldest first. */
    List<String> history() {
        return List.copyOf(history);
    }

    /** Forgets the prompts sent (another chat is shown). */
    void clearHistory() {
        history.clear();
        historyAt = 0;
        historyDraft = "";
    }

    // --- the @ and / lists ---------------------------------------------------------------------------------------

    /**
     * What the caret is completing in {@code text}: {@code /name} at the very start of the prompt, or {@code @word}
     * after the start or a space. Null for neither. Pure.
     */
    static @Nullable Trigger trigger(String text, int caret) {
        if (caret < 0 || caret > text.length()) {
            return null;
        }
        int start = caret;
        while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
            start--;
        }
        if (start == caret || start >= text.length()) {
            return null;
        }
        char sigil = text.charAt(start);
        if (sigil == '/' && start == 0) {
            return new Trigger('/', 0, text.substring(1, caret));
        }
        if (sigil == '@') {
            return new Trigger('@', start, text.substring(start + 1, caret));
        }
        return null;
    }

    /** The list follows what is typed at the caret: hidden, the {@code /} commands, or the {@code @} source's rows. */
    void updateSuggestions() {
        String text = input.getText() == null ? "" : input.getText();
        Trigger t = trigger(text, input.getCaretPosition());
        long query = ++mentionQuery;
        if (t == null) {
            suggestions.hide();
            return;
        }
        if (t.sigil() == '/') {
            String q = t.query().toLowerCase(Locale.ROOT);
            List<AgentSuggestions.Suggestion> rows = new ArrayList<>();
            for (AgentPanel.SlashCommand c : slashSource.get()) {
                if (c.name().toLowerCase(Locale.ROOT).startsWith(q)) {
                    rows.add(new AgentSuggestions.Suggestion("/" + c.name(), c.description(), () -> runSlash(c)));
                }
            }
            addNote(rows, slashNote.get());
            suggestions.show(rows);
            return;
        }
        mentionSource.accept(t.query(), found -> {
            if (query != mentionQuery) {
                return; // the user typed on: a newer query is out
            }
            List<AgentSuggestions.Suggestion> rows = new ArrayList<>();
            for (AgentMention m : found) {
                rows.add(new AgentSuggestions.Suggestion(m.label(), m.detail(), () -> chooseMention(t, m)));
            }
            addNote(rows, mentionNote.get());
            suggestions.show(rows);
        });
    }

    /** Adds {@code note}, when there is one, as the list's last row: it says something, and choosing it closes. */
    private void addNote(List<AgentSuggestions.Suggestion> rows, @Nullable String note) {
        if (note != null) {
            rows.add(new AgentSuggestions.Suggestion(note, "", suggestions::hide));
        }
    }

    private void chooseMention(Trigger t, AgentMention m) {
        String text = input.getText() == null ? "" : input.getText();
        int end = Math.min(text.length(), t.start() + 1 + t.query().length());
        input.setText(text.substring(0, t.start()) + text.substring(end));
        input.positionCaret(t.start());
        suggestions.hide();
        addMention(m);
    }

    private void runSlash(AgentPanel.SlashCommand c) {
        suggestions.hide();
        Runnable run = c.run();
        if (run != null) {
            input.clear();
            run.run();
        } else {
            input.setText("/" + c.name() + " ");
            input.positionCaret(input.getLength());
        }
    }

    // --- chips ---------------------------------------------------------------------------------------------------

    /**
     * A chip: its text, and a × (when {@code removable}) or a + (when not) that runs {@code action}. The × is a
     * button named for what it removes.
     */
    static Node chip(String text, String style, String tip, Runnable action, boolean removable) {
        Label label = new Label(text);
        label.getStyleClass().add("agent-chip-label");
        label.setMinWidth(0);
        label.setMaxWidth(260);
        HBox chip = UiZoom.spacing(new HBox(label), 2);
        chip.getStyleClass().addAll("agent-chip", style);
        chip.setAlignment(Pos.CENTER_LEFT);
        LazyTooltip.install(chip, () -> tip);
        // × takes it off; on a chip that is off, + puts it back. A button either way: a click, or a screen reader.
        Button act = new Button(removable ? "×" : "+");
        act.getStyleClass().addAll("flat", "agent-chip-remove");
        Icons.name(act, removable ? tr("agent.removeChip", text) : tr("agent.restoreChip", text));
        act.setOnAction(e -> action.run());
        chip.getChildren().add(act);
        return chip;
    }

    /**
     * The chips of {@code attached}: each with a × that takes it off through {@code remove}. A picture is not among
     * them: it is a tile of {@link #mentionTiles}.
     */
    static List<Node> mentionChips(List<AgentMention> attached, Consumer<AgentMention> remove) {
        List<Node> out = new ArrayList<>();
        for (AgentMention m : attached) {
            if (!isPicture(m)) {
                out.add(chip(m.label(), "mention", m.detail(), () -> remove.accept(m), true));
            }
        }
        return out;
    }

    /**
     * The pictures among {@code attached}, as tiles above the prompt (a thumbnail with a × that takes it off through
     * {@code remove}), as Claude Code shows a pasted screenshot. Reads nothing here: each is decoded off the FX thread.
     */
    static List<Node> mentionTiles(List<AgentMention> attached, Consumer<AgentMention> remove) {
        List<Node> out = new ArrayList<>();
        List<com.editora.agent.TranscriptImage> pictures = AgentCoordinator.attachedImages(attached);
        int i = 0;
        for (AgentMention m : attached) {
            if (isPicture(m)) {
                com.editora.agent.TranscriptImage picture = pictures.get(i++);
                out.add(AgentImages.tile(picture, picture.name(), () -> remove.accept(m)));
            }
        }
        return out;
    }

    /** Whether {@code m} is a picture the user attached (shown as a tile, not a chip). */
    static boolean isPicture(AgentMention m) {
        Path file = m.path();
        return m.kind() == AgentMention.Kind.UPLOAD && file != null && AgentMention.isImage(file);
    }
}
