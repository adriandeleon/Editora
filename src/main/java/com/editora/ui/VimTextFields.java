package com.editora.ui;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.regex.Pattern;

import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;

import com.editora.command.KeyDispatcher;
import com.editora.vim.VimBuffer;
import com.editora.vim.VimCtrlKeys;
import com.editora.vim.VimEngine;
import com.editora.vim.VimHost;
import com.editora.vim.VimKeys;
import com.editora.vim.VimLineEdits;
import com.editora.vim.VimMappings;
import com.editora.vim.VimMode;
import com.editora.vim.VimOptions;
import com.editora.vim.VimRegisters;
import org.jspecify.annotations.Nullable;

/**
 * Vim mode in Editora's own text fields. An editable {@link TextArea} (a commit message, a pull request's body, a
 * note, the agent's prompt) gets the modes, as in the editor, starting in insert mode so it is typed in at once;
 * Escape gives normal mode, and a second Escape is the dialog's again. A one-line field (Find, the palette, a
 * prompt) gets the editing keys of Vim's command line: {@code Ctrl-W}, {@code Ctrl-U}, {@code Ctrl-H} and {@code
 * Ctrl-R} with a register, each only while the Control-key table gives it to Vim.
 *
 * <p>One for the app: one field has the keyboard at a time. Registers, options and mappings are the editor's. The
 * main window reaches it through its {@link VimSupport} (its key dispatcher asks first); every other window, a
 * dialog or a popup, through filters on its scene, which {@link #installOnWindows} adds.
 */
final class VimTextFields {

    /** Marks a scene whose key dispatcher already hands text fields here, so its windows' filters stand aside. */
    static final String DISPATCHED = "editora.vimFieldsDispatched";

    private static final PseudoClass NORMAL = PseudoClass.getPseudoClass("vim-normal");

    private final VimEngine engine;
    private final VimRegisters registers;
    /**
     * The window that has the settings and shows the messages: the one a field last had the keyboard in. Held
     * weakly, as is the field, so that a closed window is not kept by this app-wide object.
     */
    private WeakReference<VimSupport> owner = new WeakReference<>(null);

    private WeakReference<TextArea> attached = new WeakReference<>(null);
    /** The one-line field waiting for the register name after {@code Ctrl-R}, or none. */
    private WeakReference<TextInputControl> awaitingRegister = new WeakReference<>(null);

    private boolean windowsWatched;

    VimTextFields(VimRegisters registers, VimOptions options, VimMappings mappings) {
        this.registers = registers;
        this.engine = new VimEngine(registers, options);
        engine.setMappings(mappings);
    }

    /** Where the settings and the messages are: {@code window}, the window a field last had the keyboard in. */
    void connect(VimSupport window) {
        this.owner = new WeakReference<>(window);
    }

    private boolean enabled() {
        VimSupport o = owner.get();
        return o != null && o.enabled();
    }

    private VimCtrlKeys ctrl() {
        VimSupport o = owner.get();
        return o == null ? new VimCtrlKeys(java.util.Map.of()) : o.ctrlKeys();
    }

    VimEngine engine() {
        return engine;
    }

    /** The text area Vim's modes are in now, or null. */
    @Nullable
    TextArea attached() {
        return attached.get();
    }

    // --- which field ---------------------------------------------------------------------------------------------

    /** The text control {@code target} is in, or null. */
    static @Nullable TextInputControl fieldOf(@Nullable EventTarget target) {
        for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
            if (n instanceof TextInputControl c) {
                return c;
            }
        }
        return null;
    }

    /** Whether Vim's modes apply to {@code c}: an editable, enabled text area. */
    static boolean modal(TextInputControl c) {
        return c instanceof TextArea && c.isEditable() && !c.isDisabled();
    }

    /**
     * {@code c} has the keyboard (or is typed in): a text area new to Vim starts in insert mode. A text area that
     * was in Vim's hands before keeps its mode.
     */
    @Nullable
    FieldHost attach(TextInputControl c) {
        if (!(c instanceof TextArea area) || !modal(c)) {
            return null;
        }
        FieldHost h = new FieldHost(area); // a light wrapper: the mode is the engine's, kept by the area
        TextArea old = attached.get();
        if (old == area) {
            return h;
        }
        if (old != null) {
            old.pseudoClassStateChanged(NORMAL, false);
        }
        attached = new WeakReference<>(area);
        engine.attach(area);
        engine.startInsert(h);
        return h;
    }

    /** Vim mode was turned off: the field shows no mode, and the next one starts afresh. */
    void detach() {
        TextArea old = attached.get();
        if (old != null) {
            engine.reset(new FieldHost(old));
            old.pseudoClassStateChanged(NORMAL, false);
        }
        attached = new WeakReference<>(null);
        awaitingRegister = new WeakReference<>(null);
    }

    // --- keys ----------------------------------------------------------------------------------------------------

    /** A key press aimed at {@code c}; true when Vim took it (the caller consumes the event). */
    boolean pressed(TextInputControl c, KeyEvent event) {
        if (!enabled() || !c.isEditable() || c.isDisabled()) {
            return false;
        }
        String key = VimSupport.keyOf(event);
        if (key == null) {
            return false;
        }
        String token = KeyDispatcher.chord(event);
        VimCtrlKeys owners = ctrl();
        if (!modal(c)) {
            return lineKey(c, key, token, owners);
        }
        FieldHost h = attach(c);
        if (h == null) {
            return false;
        }
        VimMode mode = engine.mode();
        boolean ctrlChord = key.startsWith("<C-") || (key.equals(VimKeys.ESC) && event.isControlDown());
        boolean take;
        if (mode == VimMode.INSERT || mode == VimMode.REPLACE) {
            if (key.equals(VimKeys.ESC) && !event.isControlDown()) {
                take = true;
            } else if (ctrlChord) {
                take = token != null && owners.vimOwns(VimCtrlKeys.Group.INSERT, token);
            } else if (mode == VimMode.REPLACE && key.equals(VimKeys.BS)) {
                take = true;
            } else {
                engine.typedKey(key); // the field types it; told to the engine so . can repeat it
                return false;
            }
        } else if (mode == VimMode.COMMAND_LINE) {
            take = !ctrlChord || (token != null && VimCtrlKeys.commandLineOwns(token));
        } else if (mode == VimMode.NORMAL && engine.pendingKeys().isEmpty() && leftToTheDialog(key)) {
            take = false; // nothing half-typed: Escape closes the dialog, Tab moves on, as without Vim
        } else {
            take = !ctrlChord || (token != null && owners.vimOwns(VimCtrlKeys.Group.NORMAL, token));
        }
        if (!take) {
            return false;
        }
        engine.key(h, key);
        return true;
    }

    /** In normal mode with nothing pending, the keys that stay the dialog's: Escape and Tab. */
    static boolean leftToTheDialog(String key) {
        return key.equals(VimKeys.ESC) || key.equals(VimKeys.TAB) || key.equals("<S-Tab>");
    }

    /** A character typed into {@code c}; true when Vim took it. */
    boolean typed(TextInputControl c, KeyEvent event) {
        if (!enabled()) {
            return false;
        }
        String ch = event.getCharacter();
        if (ch == null || ch.isEmpty() || ch.charAt(0) < 0x20 || ch.charAt(0) == 0x7f) {
            return false;
        }
        if (event.isMetaDown() || (event.isControlDown() && !event.isAltDown())) {
            return false;
        }
        if (awaitingRegister.get() == c) {
            awaitingRegister = new WeakReference<>(null);
            VimRegisters.Entry entry = registers.get(ch.charAt(0));
            if (entry != null) {
                c.replaceSelection(VimLineEdits.oneLine(entry.text()));
            }
            return true;
        }
        if (!modal(c)) {
            return false;
        }
        FieldHost h = attach(c);
        if (h == null) {
            return false;
        }
        if (!engine.wantsTyping()) {
            return engine.insertTyped(h, ch);
        }
        ch.codePoints().forEach(cp -> engine.key(h, new String(Character.toChars(cp))));
        return true;
    }

    /** The command-line keys in a one-line field. */
    private boolean lineKey(TextInputControl c, String key, @Nullable String token, VimCtrlKeys owners) {
        awaitingRegister = new WeakReference<>(null);
        if (token == null || !key.startsWith("<C-") || !owners.vimOwns(VimCtrlKeys.Group.INSERT, token)) {
            return false;
        }
        String text = c.getText() == null ? "" : c.getText();
        int caret = c.getCaretPosition();
        int[] range;
        switch (key) {
            case "<C-w>" -> range = VimLineEdits.deleteWord(text, caret);
            case "<C-u>" -> range = VimLineEdits.deleteToStart(text, caret);
            case "<C-h>" -> range = VimLineEdits.deleteChar(text, caret);
            case "<C-r>" -> {
                awaitingRegister = new WeakReference<>(c);
                return true;
            }
            default -> {
                return false;
            }
        }
        if (c.getSelection().getLength() > 0) {
            c.replaceSelection(""); // as Backspace does: a selection goes first
        } else if (range[1] > range[0]) {
            c.deleteText(range[0], range[1]);
        }
        return true;
    }

    // --- other windows -------------------------------------------------------------------------------------------

    /**
     * Adds the key filters to every window's scene, now and to come, except a scene whose dispatcher already hands
     * keys here ({@link #DISPATCHED}). Once.
     */
    void installOnWindows() {
        if (windowsWatched) {
            return;
        }
        windowsWatched = true;
        Window.getWindows().forEach(this::watch);
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(this::watch);
            }
        });
    }

    private void watch(Window window) {
        install(window.getScene());
        if (firstWatch(window)) {
            window.sceneProperty().addListener((obs, was, now) -> install(now));
        }
    }

    /**
     * True the first time {@code window} is seen, then false. A window joins {@code Window.getWindows()} again each
     * time it is shown, so a popup shown 500 times had gained 500 scene listeners, whatever the Vim setting.
     */
    static boolean firstWatch(Window window) {
        return window.getProperties().putIfAbsent(VimTextFields.class, Boolean.TRUE) == null;
    }

    private void install(@Nullable Scene scene) {
        if (scene == null
                || scene.getProperties().containsKey(DISPATCHED)
                || scene.getProperties().containsKey(VimTextFields.class)) {
            return;
        }
        scene.getProperties().put(VimTextFields.class, Boolean.TRUE);
        boolean[] tookPress = {false};
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            tookPress[0] = false;
            if (!enabled()) {
                return; // Vim mode off: one check per key, nothing more
            }
            TextInputControl c = fieldOf(e.getTarget());
            if (c != null && !e.isConsumed() && pressed(c, e)) {
                tookPress[0] = true;
                e.consume();
            }
        });
        scene.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            if (!enabled()) {
                tookPress[0] = false;
                return;
            }
            TextInputControl c = fieldOf(e.getTarget());
            if (tookPress[0]) {
                tookPress[0] = false;
                if (c != null
                        && e.getCharacter() != null
                        && !e.getCharacter().isEmpty()
                        && e.getCharacter().charAt(0) >= 0x20) {
                    e.consume(); // the press's own character (a Ctrl chord's is a control character)
                }
                return;
            }
            if (c != null && !e.isConsumed() && typed(c, e)) {
                e.consume();
            }
        });
        scene.focusOwnerProperty().addListener((obs, was, now) -> focusMoved(now));
    }

    /** A field took the focus: its mode shows (insert, for a text area new to Vim). */
    void focusMoved(@Nullable Node now) {
        if (!enabled()) {
            return;
        }
        TextInputControl c = fieldOf(now);
        if (c != null && modal(c)) {
            attach(c);
        }
    }

    // --- the field, as the engine drives it ----------------------------------------------------------------------

    /** The text of a text area as the engine reads it; line starts found again only when the text changed. */
    static final class FieldBuffer implements VimBuffer {
        private final TextInputControl control;
        private String text = "";
        private int[] starts = {0};

        FieldBuffer(TextInputControl control) {
            this.control = control;
        }

        private String text() {
            String now = control.getText() == null ? "" : control.getText();
            if (now != text && !now.equals(text)) {
                int count = 1;
                for (int i = 0; i < now.length(); i++) {
                    if (now.charAt(i) == '\n') {
                        count++;
                    }
                }
                int[] s = new int[count];
                int k = 1;
                for (int i = 0; i < now.length(); i++) {
                    if (now.charAt(i) == '\n') {
                        s[k++] = i + 1;
                    }
                }
                starts = s;
            }
            text = now;
            return text;
        }

        @Override
        public int length() {
            return text().length();
        }

        @Override
        public int lineCount() {
            text();
            return starts.length;
        }

        @Override
        public String line(int line) {
            String t = text();
            int start = starts[line];
            int end = line + 1 < starts.length ? starts[line + 1] - 1 : t.length();
            return t.substring(start, end);
        }

        @Override
        public int lineStart(int line) {
            text();
            return starts[line];
        }

        @Override
        public int lineOf(int offset) {
            text();
            int i = java.util.Arrays.binarySearch(starts, offset);
            return i >= 0 ? i : -i - 2;
        }

        @Override
        public String text(int start, int end) {
            return text().substring(start, end);
        }

        @Override
        public void replace(int start, int end, String with) {
            control.replaceText(start, end, with);
        }
    }

    /** One text area, as the engine drives it. */
    final class FieldHost implements VimHost {
        final TextArea area;
        private final FieldBuffer text;

        FieldHost(TextArea area) {
            this.area = area;
            this.text = new FieldBuffer(area);
        }

        @Override
        public VimBuffer buffer() {
            return text;
        }

        @Override
        public int caret() {
            return area.getCaretPosition();
        }

        @Override
        public void setCaret(int offset) {
            area.positionCaret(Math.clamp(offset, 0, area.getLength()));
        }

        @Override
        public void setSelection(int start, int end, int caret) {
            boolean backward = caret <= start && end > start;
            area.selectRange(backward ? end : start, backward ? start : end);
        }

        @Override
        public void setBlockSelection(List<int[]> ranges, int caret) {
            // A text area has one selection: the block's first line to its last.
            area.selectRange(ranges.getFirst()[0], ranges.getLast()[1]);
        }

        @Override
        public void setCarets(int[] offsets) {
            setCaret(offsets[0]);
        }

        @Override
        public boolean editable() {
            return area.isEditable() && !area.isDisabled();
        }

        @Override
        public boolean run(String commandId) {
            switch (commandId) {
                case "edit.undo" -> {
                    if (area.isUndoable()) {
                        area.undo();
                    }
                }
                case "edit.redo" -> {
                    if (area.isRedoable()) {
                        area.redo();
                    }
                }
                case "edit.selectAll" -> area.selectAll();
                default -> {
                    return false; // the editor's commands are for the editor, not this field
                }
            }
            return true;
        }

        @Override
        public Runnable beginChange() {
            return () -> {}; // the field keeps its own undo
        }

        @Override
        public String clipboard() {
            return VimSupport.readClipboard();
        }

        @Override
        public void setClipboard(String value) {
            VimSupport.writeClipboard(value);
        }

        @Override
        public int firstVisibleLine() {
            return 0;
        }

        @Override
        public int lastVisibleLine() {
            return Math.max(0, text.lineCount() - 1);
        }

        @Override
        public void scrollTo(int line, Scroll where) {
            // The field keeps its caret in view.
        }

        @Override
        public void scrollBy(int lines) {}

        @Override
        public int tabWidth() {
            return 8;
        }

        @Override
        public String indentUnit() {
            return "    ";
        }

        @Override
        public void openLine(boolean below) {
            int line = text.lineOf(area.getCaretPosition());
            if (below) {
                int at = text.lineEnd(line);
                area.replaceText(at, at, "\n");
                area.positionCaret(at + 1);
            } else {
                int at = text.lineStart(line);
                area.replaceText(at, at, "\n");
                area.positionCaret(at);
            }
        }

        @Override
        public void message(String key, boolean isError, Object... args) {
            VimSupport o = owner.get();
            if (o != null) {
                o.fieldMessage(com.editora.i18n.Messages.tr("vim." + key, args), isError);
            }
        }

        @Override
        public void highlight(@Nullable Pattern pattern) {}

        @Override
        public void recordJump(int offset) {}

        @Override
        public void stateChanged() {
            area.pseudoClassStateChanged(NORMAL, engine.mode() != VimMode.INSERT && engine.mode() != VimMode.REPLACE);
            VimSupport o = owner.get();
            if (o != null) {
                o.fieldStateChanged();
            }
        }

        @Override
        public void later(int millis, Runnable action) {
            javafx.animation.PauseTransition pause =
                    new javafx.animation.PauseTransition(javafx.util.Duration.millis(millis));
            pause.setOnFinished(e -> action.run());
            pause.play();
        }
    }
}
