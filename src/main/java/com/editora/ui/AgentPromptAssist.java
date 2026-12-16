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
import javafx.scene.input.DataFormat;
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
    /**
     * Saves a dropped picture's own bytes (a web browser's) to a file of its own, off the FX thread, and answers it
     * (null: not saved).
     */
    private BiConsumer<DroppedPicture, Consumer<@Nullable Path>> saveDropped = AgentCoordinator::saveDroppedPicture;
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

    /** Sets how a dropped picture's bytes are saved to a file to attach (tests). */
    void setDroppedPictureSaver(BiConsumer<DroppedPicture, Consumer<@Nullable Path>> saver) {
        this.saveDropped = saver;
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

    /** Puts {@code next} where {@code old} is among the attachments (an issue's text edited); nothing when it is not. */
    void replaceMention(AgentMention old, AgentMention next) {
        int at = mentions.indexOf(old);
        if (at >= 0) {
            mentions.set(at, next);
            mentionsChanged.run();
        }
    }

    /** Edit on an issue's chip: its text in a box over the field's window; the edited chip takes its place. */
    void editMention(AgentMention m) {
        javafx.scene.Scene scene = input.getScene();
        AdeIssues.edit(scene == null ? null : scene.getWindow(), m).ifPresent(next -> replaceMention(m, next));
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

    /** A picture dropped as its own bytes, with the extension its header says ({@code png}, {@code jpg}, …). */
    record DroppedPicture(byte[] bytes, String extension) {}

    /**
     * The type a web browser gives a dragged picture's own bytes on Linux: Chrome offers no {@code image/*} type, so
     * JavaFX sees no image, only these bytes (and the picture's address as text, never fetched).
     */
    static final String BYTES_TYPE = "application/octet-stream";

    /**
     * {@link #BYTES_TYPE} as a data format, made once: a lookup finds none until something made it, and a drag's own
     * types are only made when asked for.
     */
    static final DataFormat BYTES = bytesFormat();

    private static DataFormat bytesFormat() {
        DataFormat known = DataFormat.lookupMimeType(BYTES_TYPE);
        return known != null ? known : new DataFormat(BYTES_TYPE);
    }

    /**
     * What dropped on the composer attaches: its files; else a picture with no file, saved as a file of its own as a
     * pasted one is: one JavaFX reads as an image, or a web browser's dragged picture, given as its own bytes
     * ({@link #BYTES_TYPE}) whose header says it is a PNG, JPEG, GIF or WebP. A picture's address is never fetched.
     * True when it attached something. A {@link javafx.scene.input.Dragboard} is a {@link Clipboard}.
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
        DroppedPicture dropped = droppedPicture(board);
        if (dropped != null) {
            saveDropped.accept(dropped, saved -> {
                if (saved != null) {
                    addMention(AgentMention.upload(saved));
                }
            });
            return true;
        }
        return false;
    }

    /**
     * Whether {@code board} may hold something {@link #dropAttachments} attaches: files, an image, or bytes that may be
     * a picture. Reads only its types, so a drag over the composer moves no data; the drop reads the bytes.
     */
    static boolean dropsAttachments(Clipboard board) {
        return board.hasFiles() || board.hasImage() || board.hasContent(BYTES);
    }

    /** The picture {@code board} holds as its own bytes ({@link #BYTES_TYPE}), or null when it holds none. */
    static @Nullable DroppedPicture droppedPicture(Clipboard board) {
        if (!board.hasContent(BYTES)) {
            return null;
        }
        byte[] bytes = switch (board.getContent(BYTES)) {
            case java.nio.ByteBuffer b -> {
                byte[] copy = new byte[b.remaining()];
                b.duplicate().get(copy);
                yield copy;
            }
            case byte[] b -> b;
            case null, default -> null;
        };
        String extension = bytes == null ? null : pictureExtension(bytes);
        return bytes == null || extension == null ? null : new DroppedPicture(bytes, extension);
    }

    /**
     * The extension of the picture {@code b} holds, by its header: {@code png}, {@code jpg}, {@code gif} or
     * {@code webp} (the types an agent is sent, {@link AgentMention#IMAGE_EXTENSIONS}); null for anything else. Pure.
     */
    static @Nullable String pictureExtension(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') {
            return "gif";
        }
        if (b.length >= 12
                && b[0] == 'R'
                && b[1] == 'I'
                && b[2] == 'F'
                && b[3] == 'F'
                && b[8] == 'W'
                && b[9] == 'E'
                && b[10] == 'B'
                && b[11] == 'P') {
            return "webp";
        }
        return null;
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

    /**
     * Puts {@code kept}, the prompts recalled when the chat was last open (oldest first; H9), before those Up walks now:
     * one already here is not added again. Ends a walk.
     */
    void recallKept(List<String> kept) {
        java.util.Set<String> have = new java.util.HashSet<>(history);
        List<String> next = new ArrayList<>();
        for (String text : kept) {
            if (!text.isEmpty() && have.add(text)) {
                next.add(text);
            }
        }
        if (!next.isEmpty()) {
            history.addAll(0, next);
            while (history.size() > MAX_HISTORY) {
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
        return mentionChips(attached, remove, null);
    }

    /**
     * {@link #mentionChips(List, Consumer)}, an issue's chip with an Edit button too that hands it to {@code edit}
     * (null: none), so its text can be changed before it is sent (Start from an issue, {@link AdeIssues}).
     */
    static List<Node> mentionChips(
            List<AgentMention> attached, Consumer<AgentMention> remove, @Nullable Consumer<AgentMention> edit) {
        List<Node> out = new ArrayList<>();
        for (AgentMention m : attached) {
            if (isPicture(m)) {
                continue;
            }
            if (m.kind() == AgentMention.Kind.ISSUE) {
                out.add(issueChip(m, remove, edit));
            } else {
                out.add(chip(m.label(), "mention", m.detail(), () -> remove.accept(m), true));
            }
        }
        return out;
    }

    /** An issue's chip: its number and title, Edit (when {@code edit} is set), then ×; its address as the tooltip. */
    private static Node issueChip(
            AgentMention m, Consumer<AgentMention> remove, @Nullable Consumer<AgentMention> edit) {
        Node chip = chip(m.label(), "mention", m.detail(), () -> remove.accept(m), true);
        chip.getStyleClass().add("agent-chip-issue");
        if (edit != null && chip instanceof HBox box) {
            Button change = new Button("✎");
            change.getStyleClass().addAll("flat", "agent-chip-edit");
            Icons.name(change, tr("ade.issue.editChip", m.label()));
            change.setOnAction(e -> edit.accept(m));
            box.getChildren().add(box.getChildren().size() - 1, change); // before ×
        }
        return chip;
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
