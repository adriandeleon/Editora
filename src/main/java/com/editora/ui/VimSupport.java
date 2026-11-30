package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.command.ChordFormat;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.ModalKeys;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.text.SearchMatches;
import com.editora.vim.VimBuffer;
import com.editora.vim.VimCtrlKeys;
import com.editora.vim.VimEngine;
import com.editora.vim.VimHost;
import com.editora.vim.VimKeys;
import com.editora.vim.VimMappings;
import com.editora.vim.VimMode;
import com.editora.vim.VimOptions;
import com.editora.vim.VimRegisters;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Vim mode in one window: the {@link ModalKeys} layer {@link KeyDispatcher} asks first, and the {@link VimHost} that
 * lets the engine drive the active editor. Keys reach the engine only while Vim mode is on and the keyboard is in the
 * active buffer's text; the terminal, text fields, tool windows and other editors keep their keys.
 *
 * <p>Printable keys are read as characters ({@code KEY_TYPED}), so {@code $ % { }} work wherever the layout puts
 * them; Escape, Enter, Backspace, the arrows and the Control chords Vim owns ({@link VimCtrlKeys}) as presses. In
 * insert mode the engine stands aside: the editor types (with its auto-indent, auto-close, snippets and completion)
 * and the engine is only told what was typed, so {@code .} and counts can repeat it.
 */
final class VimSupport implements ModalKeys {

    /** Registers are shared by every window, as in one Vim. */
    private static final VimRegisters REGISTERS = new VimRegisters();
    /** So are {@code :set} options. */
    private static final VimOptions OPTIONS = new VimOptions();
    /** And mappings, read from the vimrc. */
    private static final VimMappings MAPPINGS = new VimMappings();
    /** Vim in Editora's own text fields, one for the app (one field has the keyboard at a time). */
    static final VimTextFields FIELDS = new VimTextFields(REGISTERS, OPTIONS, MAPPINGS);
    /** The vimrc's modification time when it was last read (-1: not read; 0: there is none). */
    private static long vimrcStamp = -1;

    /** A vimrc larger than this is not read (it is not a vimrc). */
    static final long VIMRC_MAX_BYTES = 1024 * 1024;

    /** Above this many characters, {@code hlsearch} highlights nothing (finding every match would stall typing). */
    static final int HIGHLIGHT_LIMIT_CHARS = 8 * 1024 * 1024;
    /** At most this many matches are highlighted. */
    static final int HIGHLIGHT_LIMIT_MATCHES = 20_000;

    private final MainController mc;
    private final VimEngine engine = new VimEngine(REGISTERS, OPTIONS);
    /** Vim's motions in this window's tool-window lists, trees and tables. */
    private final VimToolWindows tools = new VimToolWindows();

    private @Nullable EditorBuffer attached;
    private @Nullable CodeArea attachedArea;
    private @Nullable Host host;
    private VimCtrlKeys ctrl = new VimCtrlKeys(Map.of());
    private Map<String, String> ctrlSource = Map.of();
    private @Nullable String caretStyle;
    /** The area whose caret {@link #caretStyle} was put on. */
    private @Nullable CodeArea styledArea;

    private NavigationHistory.@Nullable Location jumpOrigin;
    /** The pattern {@code hlsearch} shows, or null; its matches are found again when the text changes. */
    private @Nullable Pattern highlighted;

    private boolean highlightStale;
    private boolean highlightHidden;
    /** The matches last handed to the search overlay (tests). */
    List<int[]> painted = List.of();
    /** Watches the highlighted area's text while there is a highlight (and only then). */
    private org.reactfx.@Nullable Subscription editWatch;

    /** Starts watching {@code h}'s text for edits under the highlight, or stops (null). */
    private void watchEdits(@Nullable Host h) {
        org.reactfx.Subscription old = editWatch;
        if (old != null) {
            old.unsubscribe();
            editWatch = null;
        }
        if (h != null) {
            editWatch = h.area.plainTextChanges().subscribe(change -> h.edited(change));
        }
    }

    VimSupport(MainController mc) {
        this.mc = mc;
        REGISTERS.setClipboard(VimSupport::readClipboard, VimSupport::writeClipboard);
        engine.setMappings(MAPPINGS);
        if (mc.editorArea != null) {
            mc.editorArea.activeTabProperty().addListener((obs, was, now) -> activeBufferChanged());
        }
        if (mc.stage != null) {
            watchScene(mc.stage.getScene());
            mc.stage.sceneProperty().addListener((obs, was, now) -> watchScene(now));
        }
        connectFields();
        FIELDS.installOnWindows();
        settingsChanged();
    }

    /** This window's scene: its dispatcher hands text fields' keys here, and its focus shows their mode. */
    private void watchScene(javafx.scene.@Nullable Scene scene) {
        if (scene == null || scene.getProperties().containsKey(VimSupport.class)) {
            return;
        }
        scene.getProperties().put(VimSupport.class, Boolean.TRUE);
        scene.getProperties().put(VimTextFields.DISPATCHED, Boolean.TRUE); // our dispatcher hands fields to FIELDS
        scene.focusOwnerProperty().addListener((obs, was, now) -> focusMoved(now));
    }

    /** The text fields' messages and mode go to this window. */
    private void connectFields() {
        FIELDS.connect(this);
    }

    /** Who has each Control key (the text fields read it too). */
    VimCtrlKeys ctrlKeys() {
        refreshCtrlKeys();
        return ctrl;
    }

    /** A text field's Vim message, on this window's status line. */
    void fieldMessage(String text, boolean error) {
        if (error) {
            mc.setError(text);
        } else {
            mc.setStatus(text);
        }
    }

    /** A text field's mode changed: the status bar follows. */
    void fieldStateChanged() {
        refreshIndicators();
    }

    /** The focus moved in this window: into a text field, its mode shows; back in the editor, the editor's. */
    private void focusMoved(@Nullable Node now) {
        if (!enabled()) {
            return;
        }
        if (VimTextFields.fieldOf(now) != null) {
            connectFields();
            FIELDS.focusMoved(now);
        } else if (VimToolWindows.listOf(now) == null) {
            tools.clear(); // left the list: its half-typed count goes
            if (now != null) {
                hostFor(now); // into the other half of a split: the mode and the block caret go with the keyboard
            }
        }
        refreshIndicators();
    }

    /** Whether this window's keyboard is in a text area Vim's modes are in. */
    private boolean inModalField() {
        javafx.scene.Scene scene = mc.stage == null ? null : mc.stage.getScene();
        Node focus = scene == null ? null : scene.getFocusOwner();
        javafx.scene.control.TextInputControl field = VimTextFields.fieldOf(focus);
        return field != null && field == FIELDS.attached();
    }

    private Settings settings() {
        return mc.config.getSettings();
    }

    boolean enabled() {
        return settings().isVimMode();
    }

    /** The engine (tests). */
    VimEngine engine() {
        return engine;
    }

    // --- keys --------------------------------------------------------------------------------------------------

    @Override
    public boolean pressed(KeyEvent event) {
        if (!enabled()) {
            return false;
        }
        Host h = hostFor(event.getTarget());
        if (h == null) {
            javafx.scene.control.TextInputControl field = VimTextFields.fieldOf(event.getTarget());
            if (field != null) {
                connectFields();
                return FIELDS.pressed(field, event);
            }
            javafx.scene.control.Control list = VimToolWindows.listOf(event.getTarget());
            if (list != null) {
                boolean took = tools.pressed(list, keyOf(event), KeyDispatcher.chord(event), ctrlKeys());
                refreshIndicators();
                return took;
            }
            return false;
        }
        if (overlayOwnsKeys(h.area)) {
            return false; // AceJump's labels, typed while it is up
        }
        String key = keyOf(event);
        if (key == null) {
            return false;
        }
        VimMode mode = engine.mode();
        String token = KeyDispatcher.chord(event);
        if (token != null && popupOwns(h.area, token)) {
            return false; // a list over the editor (quick fixes, completion) takes its Down, Enter, Escape in any mode
        }
        // A Control chord: the Control key held (Page Up is read as <C-b>, but it is no Control chord to give away).
        boolean ctrlChord = event.isControlDown() && (key.startsWith("<C-") || key.equals(VimKeys.ESC));
        boolean take;
        if (mode == VimMode.INSERT || mode == VimMode.REPLACE) {
            if (key.equals(VimKeys.ESC) && !event.isControlDown()) {
                take = !popupOwnsEscape(h.area);
            } else if (ctrlChord) {
                take = token != null && ctrl.vimOwns(VimCtrlKeys.Group.INSERT, token);
            } else if (mode == VimMode.REPLACE && key.equals(VimKeys.BS)) {
                take = true;
            } else {
                // Left to the editor (Backspace, Enter, Tab, arrows…); told to the engine so . can repeat it.
                engine.typedKey(key);
                return false;
            }
        } else if (mode == VimMode.COMMAND_LINE) {
            take = !ctrlChord
                    || (token != null && VimCtrlKeys.commandLineOwns(token))
                    || engine.mappings().match(VimMappings.MapMode.COMMAND_LINE, List.of(key))
                            != VimMappings.Match.NONE; // a cmap's own chord (cnoremap <C-a> <Home>)
        } else {
            take = !ctrlChord || (token != null && ctrl.vimOwns(VimCtrlKeys.Group.NORMAL, token));
        }
        if (!take) {
            return false;
        }
        run(h, key);
        return true;
    }

    @Override
    public boolean typed(KeyEvent event) {
        if (!enabled()) {
            return false;
        }
        String ch = event.getCharacter();
        if (ch == null || ch.isEmpty() || ch.charAt(0) < 0x20 || ch.charAt(0) == 0x7f) {
            return false; // a control character: its key press was the key
        }
        if (event.isMetaDown() || (event.isControlDown() && !event.isAltDown())) {
            return false; // a shortcut's by-product, not typing (Ctrl+Alt is AltGr)
        }
        Host h = hostFor(event.getTarget());
        if (h == null) {
            javafx.scene.control.TextInputControl field = VimTextFields.fieldOf(event.getTarget());
            if (field != null) {
                return FIELDS.typed(field, event);
            }
            javafx.scene.control.Control list = VimToolWindows.listOf(event.getTarget());
            if (list != null) {
                boolean took = tools.typed(list, ch);
                refreshIndicators();
                return took;
            }
            return false;
        }
        if (overlayOwnsKeys(h.area)) {
            return false;
        }
        if (!engine.wantsTyping()) {
            // Insert mode: the editor types it, unless it completes an insert mapping (inoremap jk <Esc>).
            if (!engine.insertTyped(h, ch)) {
                return false;
            }
            afterKey(h);
            return true;
        }
        ch.codePoints().forEach(cp -> run(h, new String(Character.toChars(cp))));
        return true;
    }

    private void run(Host h, String key) {
        jumpOrigin = null;
        if (atCarets(h, key)) {
            refreshIndicators(); // the engine, which would have, may not have run
        } else {
            engine.key(h, key);
        }
        afterKey(h);
    }

    // --- several carets ------------------------------------------------------------------------------------------

    /** The keys of a normal-mode command being typed while there are several carets, run once it is whole. */
    private final List<String> caretKeys = new ArrayList<>();
    /** The undo step a command at several carets is, kept open through the insert mode it may start. */
    private @Nullable Runnable caretsSpan;

    /**
     * Several carets in normal mode: the keys of a command are gathered until it is whole, then it runs at each
     * caret, from the last to the first, as one undo step ({@link VimEngine#classify}). Visual mode, {@code :},
     * search and undo are about the window: they run once, at the primary caret, and the other carets go. Escape
     * out of insert mode moves every caret back one, as Vim's does. False when the key is not this one's.
     */
    private boolean atCarets(Host h, String key) {
        VimMode mode = engine.mode();
        boolean several = h.buffer.hasMultipleCarets();
        if (mode == VimMode.INSERT && key.equals(VimKeys.ESC) && several && caretsSpan != null) {
            // An insert begun at several carets (not visual block's I, whose Escape leaves one caret, as Vim's)
            leaveInsertAtCarets(h);
            return true;
        }
        if (mode != VimMode.NORMAL
                || (caretKeys.isEmpty() && (!several || !engine.pendingKeys().isEmpty()))) {
            return false;
        }
        if (caretKeys.isEmpty() && key.equals(VimKeys.ESC)) {
            return false; // Vim's own Escape: the editor's cancel, which leaves one caret
        }
        caretKeys.add(key);
        VimEngine.Typed typed = engine.classify(caretKeys);
        if (typed == VimEngine.Typed.MORE) {
            return true;
        }
        List<String> keys = List.copyOf(caretKeys);
        caretKeys.clear();
        switch (typed) {
            case ONCE -> {
                h.buffer.collapseCarets();
                keys.forEach(k -> engine.key(h, k));
            }
            case EACH_CARET -> runAtEachCaret(h, keys);
            default -> {
                if (keys.size() > 1) {
                    // Gathered keys that make no command together (a mapping's prefix and then something else):
                    // they are still the user's, so they run as typed, once.
                    h.buffer.collapseCarets();
                    keys.forEach(k -> engine.key(h, k));
                }
            }
        }
        return true;
    }

    private void runAtEachCaret(Host h, List<String> keys) {
        boolean byLine = engine.linewise(keys); // dd at two carets on one line deletes that line once
        List<Integer> carets = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int[] sel : h.buffer.caretSelections()) {
            int key = byLine ? h.buffer().lineOf(sel[1]) : sel[1];
            if (seen.add(key)) {
                carets.add(sel[1]);
            }
        }
        carets.sort(java.util.Comparator.reverseOrder()); // from the last: an edit leaves the carets before it be
        List<int[]> after = new ArrayList<>();
        closeCaretsSpan();
        caretsSpan = h.buffer.beginUndoSpan();
        org.reactfx.Subscription shift = h.area.plainTextChanges().subscribe(c -> shiftCarets(after, c));
        try {
            for (int i = 0; i < carets.size(); i++) {
                h.setCaret(carets.get(i));
                for (String k : keys) {
                    engine.key(h, k);
                }
                VimMode now = engine.mode();
                if (now != VimMode.NORMAL && now != VimMode.INSERT) {
                    break; // a mapping went to visual mode or the command line: the rest stays as it is
                }
                after.add(new int[] {h.area.getCaretPosition()});
                if (now == VimMode.INSERT && i < carets.size() - 1) {
                    engine.reset(h); // only the last caret keeps the insert session; the editor types at all
                }
            }
        } finally {
            shift.unsubscribe();
        }
        List<int[]> ranges = new ArrayList<>();
        for (int[] a : after) {
            if (ranges.stream().noneMatch(r -> r[0] == a[0])) {
                ranges.add(new int[] {a[0], a[0]});
            }
        }
        if (ranges.size() > 1) {
            h.buffer.placeOccurrenceCarets(ranges, h.area.getCaretPosition());
        }
        if (engine.mode() != VimMode.INSERT) {
            closeCaretsSpan();
        }
    }

    /** Carets already placed move with an edit made before them, as RichTextFX's own do. */
    static void shiftCarets(List<int[]> carets, org.fxmisc.richtext.model.PlainTextChange change) {
        int pos = change.getPosition();
        int removedEnd = pos + change.getRemoved().length();
        int delta = change.getInserted().length() - change.getRemoved().length();
        for (int[] c : carets) {
            if (c[0] >= removedEnd) {
                c[0] += delta;
            } else if (c[0] > pos) {
                c[0] = pos;
            }
        }
    }

    /** Escape out of insert mode at several carets: each steps back one character, and they all stay. */
    private void leaveInsertAtCarets(Host h) {
        List<int[]> sels = h.buffer.caretSelections();
        engine.key(h, VimKeys.ESC); // the engine's caret (the primary) steps back, and the others are let go
        List<int[]> ranges = new ArrayList<>();
        int primary = h.area.getCaretPosition();
        ranges.add(new int[] {primary, primary});
        for (int i = 1; i < sels.size(); i++) {
            int o = sels.get(i)[1];
            int line = h.buffer().lineOf(o);
            int back = o > h.buffer().lineStart(line) ? o - 1 : o;
            if (back > 0
                    && Character.isLowSurrogate(h.area.getText(back, back + 1).charAt(0))
                    && back > h.buffer().lineStart(line)) {
                back--;
            }
            int b = back;
            if (ranges.stream().noneMatch(r -> r[0] == b)) {
                ranges.add(new int[] {b, b});
            }
        }
        if (ranges.size() > 1) {
            h.buffer.placeOccurrenceCarets(ranges, primary);
        }
        closeCaretsSpan();
    }

    private void closeCaretsSpan() {
        Runnable span = caretsSpan;
        caretsSpan = null;
        if (span != null) {
            span.run();
        }
    }

    /** What follows every key the engine took: the jump list, the caret in view, the highlight, the hint. */
    private void afterKey(Host h) {
        if (caretsSpan != null && !engine.mode().typing()) {
            closeCaretsSpan(); // insert mode left some other way (Ctrl-C, a command)
        }
        if (highlightStale && highlighted != null && !engine.mode().typing()) {
            highlightStale = false;
            h.paintHighlight(); // after a change (or leaving insert mode): the matches where they are now
        }
        NavigationHistory.Location origin = jumpOrigin;
        if (origin != null) {
            jumpOrigin = null;
            NavigationHistory.Location dest = mc.navigation.captureCurrent();
            if (dest != null) {
                mc.navigation.recordJump(origin, dest);
            }
        }
        h.area.requestFollowCaret();
    }

    /** Lists, after the usual delay, the mappings that can follow the keys typed so far (the leader's, say). */
    private void showMappingHint() {
        PrefixKeyHint hint = mc.prefixHint;
        if (hint == null) {
            return;
        }
        List<String> typed = engine.mapPendingKeys();
        List<VimMappings.Mapping> next = engine.mapContinuations();
        if (typed.isEmpty() || next.isEmpty()) {
            hint.customPrefix(null, List.of());
            return;
        }
        hint.customPrefix(keysText(typed), mappingRows(typed.size(), next));
    }

    /** One row per next key: what its mapping does, or how many mappings lie further on. */
    List<PrefixKeyHint.Row> mappingRows(int typed, List<VimMappings.Mapping> next) {
        Map<String, List<VimMappings.Mapping>> byKey = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (VimMappings.Mapping m : next) {
            byKey.computeIfAbsent(m.lhs().get(typed), k -> new ArrayList<>()).add(m);
        }
        List<PrefixKeyHint.Row> rows = new ArrayList<>();
        byKey.forEach((key, ms) -> {
            VimMappings.Mapping only = ms.size() == 1 && ms.getFirst().lhs().size() == typed + 1 ? ms.getFirst() : null;
            String what = only != null ? describe(only) : tr("keyhint.further", ms.size());
            rows.add(new PrefixKeyHint.Row(keysText(List.of(key)), what, only == null));
        });
        return rows;
    }

    /** What a mapping does, for the hint: its command's title, or its keys. */
    private String describe(VimMappings.Mapping m) {
        String id = m.action();
        if (id != null) {
            return mc.registry.get(id).map(c -> c.title()).orElse(id);
        }
        return VimKeys.render(m.rhs());
    }

    /** Keys as the hint writes them: a space as {@code <Space>}. */
    static String keysText(List<String> keys) {
        StringBuilder out = new StringBuilder();
        for (String k : keys) {
            out.append(" ".equals(k) ? "<Space>" : "<".equals(k) ? "<lt>" : k);
        }
        return out.toString();
    }

    // --- the vimrc -----------------------------------------------------------------------------------------------

    /** Vim mode's vimrc: {@code vimrc} in the config folder. */
    Path vimrcPath() {
        return mc.config.getConfigDir().resolve("vimrc");
    }

    /** Reads the vimrc again if it changed since it was read (or was never read). */
    void loadVimrcIfChanged(Host h, boolean force) {
        Path path = vimrcPath();
        long known = vimrcStamp;
        long ask = ++vimrcAsk;
        Path own = h.buffer.getPath();
        Path root = mc.windowProjectRoot();
        // Its stamp, its text and the files it sources are read off the FX thread (PERF-01): this ran on the first
        // key after every tab switch.
        com.editora.perf.OffFx.then(VIMRC_SITE, () -> VimrcRead.read(path, known, force, own, root), answer -> {
            VimrcRead read = answer.value();
            if (ask != vimrcAsk || read == null || read.unchanged()) {
                return; // a newer read is on its way, or nothing changed
            }
            applyVimrc(h, path, read, force);
            vimrcLoads++;
            refreshIndicators();
        });
    }

    /** {@link com.editora.perf.BlockingSites} name of the vimrc's read. */
    static final String VIMRC_SITE = "VimSupport.vimrc";

    /** The newest vimrc read asked for: an older answer that lands after it is dropped. */
    private long vimrcAsk;

    /** How many vimrc reads were applied (tests wait on it). */
    long vimrcLoads;

    private void applyVimrc(Host h, Path path, VimrcRead read, boolean force) {
        vimrcStamp = read.stamp();
        MAPPINGS.reset();
        if (read.stamp() == 0) {
            return;
        }
        String text = read.text();
        if (text == null) {
            h.message("error.cannotOpen", true, path.toString());
            return;
        }
        h.prefetched = read.sourced(); // a `source` line reads what was read off the FX thread
        List<String> skipped;
        try {
            skipped = com.editora.vim.VimConfig.load(engine, h, text, path.toString(), 0);
        } finally {
            h.prefetched = null;
        }
        if (!skipped.isEmpty()) {
            h.message("info.vimrcSkipped", false, skipped.size(), skipped.getFirst());
        } else if (force) {
            h.message("info.vimrcRead", false, path.getFileName().toString());
        }
    }

    /**
     * The vimrc as read off the FX thread: its modification stamp (0 when there is none), whether that is the stamp
     * already loaded, its text, and the text of each file a {@code source} line in it (or in those) names, by the
     * path as written.
     */
    record VimrcRead(
            long stamp, boolean unchanged, @Nullable String text, Map<String, String> sourced) {

        private static final Pattern SOURCE = Pattern.compile("(?i)^\\s*(?:source|so)\\s+(\\S.*?)\\s*$");

        static VimrcRead read(Path path, long known, boolean force, @Nullable Path own, @Nullable Path root) {
            long stamp;
            try {
                stamp = Files.exists(path) ? Files.getLastModifiedTime(path).toMillis() : 0;
            } catch (java.io.IOException | RuntimeException e) {
                stamp = 0;
            }
            if (!force && stamp == known) {
                return new VimrcRead(stamp, true, null, Map.of());
            }
            if (stamp == 0) {
                return new VimrcRead(0, false, null, Map.of());
            }
            String text = readText(path);
            Map<String, String> sourced = new java.util.HashMap<>();
            if (text != null) {
                prefetch(text, 0, path, own, root, sourced);
            }
            return new VimrcRead(stamp, false, text, Map.copyOf(sourced));
        }

        private static void prefetch(
                String text, int depth, Path vimrc, @Nullable Path own, @Nullable Path root, Map<String, String> out) {
            if (depth >= com.editora.vim.VimConfig.MAX_DEPTH) {
                return;
            }
            for (String line : text.split("\\R")) {
                Matcher m = SOURCE.matcher(line);
                if (!m.matches() || out.containsKey(m.group(1))) {
                    continue;
                }
                String given = m.group(1);
                Path file = switch (given) {
                    case "%" -> own;
                    case "$MYVIMRC" -> vimrc;
                    default -> resolvePath(given, own, root);
                };
                String content = file == null || !Files.isRegularFile(file) ? null : readText(file);
                if (content != null) {
                    out.put(given, content);
                    prefetch(content, depth + 1, vimrc, own, root, out);
                }
            }
        }
    }

    /** Opens the vimrc, writing a starting one first when there is none. */
    void editVimrc() {
        Path path = vimrcPath();
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, VIMRC_TEMPLATE);
            }
        } catch (java.io.IOException e) {
            mc.setError(tr("vim.error.cannotOpen", path.toString()));
            return;
        }
        mc.fileWorkflows.openPath(path);
    }

    /** Reads the vimrc now ({@code vim.reloadVimrc}). */
    void reloadVimrc() {
        EditorBuffer b = mc.activeBuffer();
        Host h = b == null ? null : hostFor(b.getFocusedArea());
        if (h == null) {
            vimrcStamp = -1; // read with the next key in an editor
            return;
        }
        loadVimrcIfChanged(h, true);
        refreshIndicators();
    }

    /** A new vimrc: what Vim mode reads, and commented-out examples. */
    static final String VIMRC_TEMPLATE = """
            " Vim mode's vimrc. Editora reads set, let mapleader, the map commands (nnoremap, inoremap, …),
            " source, and if has('editora') blocks; it lists the lines it skips once, in the message log.
            " A mapping can run any Editora command: <Action>(id) or <Cmd>id<CR>.
            " To read your Vim vimrc too:  source ~/.vimrc

            " let mapleader = "\\<Space>"
            " nnoremap <leader>w :w<CR>
            " nnoremap <leader>p <Action>(palette.show)
            " nnoremap <leader>f <Action>(nav.gotoFile)
            " inoremap jk <Esc>
            """;

    private static @Nullable String readText(Path path) {
        try {
            if (Files.size(path) > VIMRC_MAX_BYTES) {
                return null;
            }
            return Files.readString(path);
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** The key a press is to Vim, in its notation; null for a key Vim reads as a character or not at all. */
    static @Nullable String keyOf(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == null || code.isModifierKey()) {
            return null;
        }
        boolean ctrl = event.isControlDown();
        if (event.isAltDown() || event.isMetaDown()) {
            return null; // Alt and Cmd chords stay Editora's (and Ctrl+Alt is AltGr typing)
        }
        if (ctrl) {
            if (code.isLetterKey()) {
                return VimKeys.ctrl(Character.toLowerCase(code.getName().charAt(0)));
            }
            if (code == KeyCode.OPEN_BRACKET) {
                return VimKeys.ESC;
            }
            return null;
        }
        return switch (code) {
            case ESCAPE -> VimKeys.ESC;
            case ENTER -> VimKeys.CR;
            case BACK_SPACE -> VimKeys.BS;
            case TAB -> event.isShiftDown() ? "<S-Tab>" : VimKeys.TAB; // normal mode takes it, so it does not outdent
            case DELETE -> VimKeys.DEL;
            case LEFT -> VimKeys.LEFT;
            case RIGHT -> VimKeys.RIGHT;
            case UP -> VimKeys.UP;
            case DOWN -> VimKeys.DOWN;
            case HOME -> VimKeys.HOME;
            case END -> VimKeys.END;
            case PAGE_UP -> VimKeys.ctrl('b');
            case PAGE_DOWN -> VimKeys.ctrl('f');
            default -> null;
        };
    }

    /** Whether something over the editor (AceJump's labels) takes every key while it is up. */
    private static boolean overlayOwnsKeys(CodeArea area) {
        return area.hasProperties() && Boolean.TRUE.equals(area.getProperties().get("editora.ownsKeys"));
    }

    /** Whether a list floating over the editor (completion, quick fixes) takes {@code token} itself. */
    private static boolean popupOwns(CodeArea area, String token) {
        Object chords = area.getProperties().get(KeyDispatcher.OWNED_CHORDS);
        return chords instanceof Map<?, ?> map && map.containsKey(token);
    }

    /** Whether a list floating over the editor (completion, quick fixes) takes Escape itself. */
    private static boolean popupOwnsEscape(CodeArea area) {
        Object chords = area.getProperties().get(KeyDispatcher.OWNED_CHORDS);
        return chords instanceof Map<?, ?> map && map.containsKey("escape");
    }

    // --- which editor --------------------------------------------------------------------------------------------

    /** The host for the active buffer, when {@code target} is in one of its text views; else null. */
    private @Nullable Host hostFor(@Nullable EventTarget target) {
        EditorBuffer buffer = mc.activeBuffer();
        if (buffer == null || !(target instanceof Node node)) {
            return null;
        }
        CodeArea area = null;
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == buffer.getArea() || n == buffer.getSplitView()) {
                area = (CodeArea) n;
                break;
            }
        }
        if (area == null) {
            return null;
        }
        Host h = host;
        if (h == null || attached != buffer || attachedArea != area) {
            boolean sameBuffer = h != null && attached == buffer; // the other half of a split: one document
            if (attachedArea != null && attachedArea != area) {
                setCaretStyle(attachedArea, null);
                watchEdits(null);
                if (!sameBuffer) {
                    highlighted = null;
                }
            }
            attached = buffer;
            attachedArea = area;
            h = new Host(buffer, area);
            host = h;
            if (!sameBuffer) {
                engine.attach(buffer); // another document: normal mode, as Vim's on a buffer switch
                loadVimrcIfChanged(h, false); // on a tab switch: a vimrc saved since is read again
            }
            watchEdits(h); // marks follow edits, and so does the search highlight
        }
        return h;
    }

    private void refreshCtrlKeys() {
        Map<String, String> overrides = settings().getVimCtrlKeys();
        if (!overrides.equals(ctrlSource)) {
            ctrlSource = overrides;
            ctrl = new VimCtrlKeys(overrides);
        }
    }

    // --- what shows the mode -------------------------------------------------------------------------------------

    /** Settings changed (Vim mode on or off, a chord's owner): the status bar and the caret follow. */
    void settingsChanged() {
        refreshCtrlKeys();
        if (!enabled()) {
            // An insert at several carets keeps its undo span open until Escape: off mid-insert, every later edit
            // joined it, so one Ctrl+Z took back everything typed since.
            closeCaretsSpan();
            caretKeys.clear();
            Host h = host;
            if (h != null) {
                engine.reset(h);
                setCaretStyle(h.area, null);
            }
            CodeArea styled = styledArea; // styled with no host attached when Vim came on and no key followed
            if (styled != null) {
                setCaretStyle(styled, null);
            }
            watchEdits(null);
            highlighted = null;
            host = null;
            attached = null;
            attachedArea = null;
            mc.statusBar.setVim(null);
            PrefixKeyHint hint = mc.prefixHint;
            if (hint != null) {
                hint.customPrefix(null, List.of()); // a leader mapping's card, if one was up
            }
            FIELDS.detach();
            return;
        }
        refreshIndicators();
    }

    /** The active tab changed: drop the old buffer, show the mode for the new one. */
    void activeBufferChanged() {
        if (!enabled()) {
            return;
        }
        CodeArea old = attachedArea;
        if (old != null) {
            setCaretStyle(old, null);
        }
        closeCaretsSpan(); // the span belongs to the buffer left behind
        caretKeys.clear();
        watchEdits(null);
        highlighted = null;
        host = null;
        attached = null;
        attachedArea = null;
        EditorBuffer b = mc.activeBuffer();
        if (b != null) {
            hostFor(b.getFocusedArea());
        }
        refreshIndicators();
    }

    private void refreshIndicators() {
        if (!enabled()) {
            return;
        }
        if (inModalField()) {
            mc.statusBar.setVim(statusText(FIELDS.engine()));
            return;
        }
        String toolKeys = caretKeys.isEmpty() ? tools.pending() : VimKeys.render(caretKeys);
        mc.statusBar.setVim(
                toolKeys.isEmpty() ? statusText(engine) : tr("vim.mode.normal") + "  " + toolKeys); // 5g in a list
        showMappingHint(); // also after a mapping's wait timed out
        CodeArea area = attachedArea;
        if (area == null) {
            EditorBuffer b = mc.activeBuffer();
            area = b == null ? null : b.getFocusedArea();
        }
        if (area != null) {
            EditorBuffer b = attached != null ? attached : mc.activeBuffer();
            setCaretStyle(area, engine.mode() == VimMode.NORMAL && b != null ? blockCaretStyle(b) : null);
        }
    }

    /** What the status bar's Vim segment says: the mode, the half-typed command, a recording; or the command line. */
    static String statusText(VimEngine engine) {
        String replacing = engine.confirmPrompt();
        if (replacing != null) {
            return tr("vim.prompt.substitute", replacing); // :s///c asks about the selected match
        }
        VimMode mode = engine.mode();
        if (mode == VimMode.COMMAND_LINE) {
            String line = engine.commandLine();
            int caret = engine.commandLineCaret();
            // The caret shows where it is once it has moved off the end (Left, Home, a cmap's <Home>).
            return caret < line.length() ? line.substring(0, caret) + "\u258F" + line.substring(caret) : line;
        }
        String label = switch (mode) {
            case INSERT -> tr("vim.mode.insert");
            case REPLACE -> tr("vim.mode.replace");
            case VISUAL -> tr("vim.mode.visual");
            case VISUAL_LINE -> tr("vim.mode.visualLine");
            case VISUAL_BLOCK -> tr("vim.mode.visualBlock");
            default -> engine.oneShotNormal() ? tr("vim.mode.insertNormal") : tr("vim.mode.normal");
        };
        StringBuilder out = new StringBuilder(label);
        String pending = engine.pendingKeys();
        if (!pending.isEmpty()) {
            out.append("  ").append(pending.replace(" ", "<Space>")); // a Space leader, readable
        }
        if (engine.recordingRegister() != 0) {
            out.append("  ").append(tr("vim.recording", String.valueOf(engine.recordingRegister())));
        }
        return out.toString();
    }

    /** The caret drawn as a block one character wide over the character it is on. */
    private static String blockCaretStyle(EditorBuffer buffer) {
        double w = Math.max(2, buffer.columnAdvance());
        return String.format(
                java.util.Locale.ROOT,
                "-fx-stroke-width: %.2f; -fx-translate-x: %.2f; -fx-stroke-line-cap: butt; -fx-opacity: 0.6;",
                w,
                w / 2);
    }

    /** Puts the block caret on {@code area} ({@code style}), or takes it off (null). One area wears it at a time. */
    private void setCaretStyle(CodeArea area, @Nullable String style) {
        if (style == null) {
            styleCaret(area, "");
            if (area == styledArea) {
                styledArea = null;
                caretStyle = null;
            }
            return;
        }
        if (area == styledArea && style.equals(caretStyle)) {
            return; // per key in normal mode: nothing to restyle
        }
        CodeArea previous = styledArea;
        if (previous != null && previous != area) {
            styleCaret(previous, "");
        }
        styleCaret(area, style);
        styledArea = area;
        caretStyle = style;
    }

    private static void styleCaret(CodeArea area, String style) {
        Node caret = area.getCaretSelectionBind().getUnderlyingCaret();
        if (!style.equals(caret.getStyle())) {
            caret.setStyle(style);
        }
        area.pseudoClassStateChanged(BLOCK_CARET, !style.isEmpty());
    }

    private static final javafx.css.PseudoClass BLOCK_CARET = javafx.css.PseudoClass.getPseudoClass("vim-normal");

    // --- who gets a Control key ---------------------------------------------------------------------------------

    /**
     * {@code vim.setControlKey}: a picker of the Control keys Vim knows, each with who has it now; picking one gives
     * it to the other side. The palette's way to the table on Settings ▸ Keymaps ▸ Vim.
     */
    void chooseControlKey() {
        ChordFormat.Style style =
                ChordFormat.styleFor(KeymapManager.resolveName(settings().getKeymap()), KeymapManager.isMac());
        QuickOpen<VimCtrlKeys.Chord> picker = new QuickOpen<>(
                tr("command.vim.setControlKey"),
                tr("palette.vim.controlKey.prompt"),
                () -> new ArrayList<>(VimCtrlKeys.CHORDS),
                c -> tr("palette.vim.controlKey.row", ChordFormat.format(c.token(), style), groupName(c.group())),
                c -> tr(ownerOf(c) ? "settings.vim.owner.vim" : "settings.vim.owner.editora"),
                this::flipControlKey);
        picker.setOverlayHost(mc.overlayHost);
        picker.show(mc.stage);
    }

    private static String groupName(VimCtrlKeys.Group group) {
        return tr(group == VimCtrlKeys.Group.NORMAL ? "settings.vim.ctrl.normal" : "settings.vim.ctrl.insert");
    }

    /** Whether Vim has {@code chord} now. */
    private boolean ownerOf(VimCtrlKeys.Chord chord) {
        String key = chord.group().key(chord.token());
        String stored = settings().getVimCtrlKeys().get(key);
        return stored != null ? stored.equals("vim") : chord.vimByDefault();
    }

    /** Gives {@code chord} to the side that does not have it; a choice equal to the default is not stored. */
    void flipControlKey(VimCtrlKeys.@Nullable Chord chord) {
        if (chord == null) {
            return;
        }
        boolean vim = !ownerOf(chord);
        String key = chord.group().key(chord.token());
        Map<String, String> owners = new java.util.LinkedHashMap<>(settings().getVimCtrlKeys());
        if (vim == chord.vimByDefault()) {
            owners.remove(key);
        } else {
            owners.put(key, vim ? "vim" : "editora");
        }
        settings().setVimCtrlKeys(owners);
        mc.config.save();
        mc.onSettingsApplied(settings());
        if (mc.settingsWindow != null) {
            mc.settingsWindow.syncAll();
        }
        ChordFormat.Style style =
                ChordFormat.styleFor(KeymapManager.resolveName(settings().getKeymap()), KeymapManager.isMac());
        mc.setStatus(tr(
                "status.vim.controlKey",
                ChordFormat.format(chord.token(), style),
                groupName(chord.group()),
                tr(vim ? "settings.vim.owner.vim" : "settings.vim.owner.editora")));
    }

    // --- the clipboard -------------------------------------------------------------------------------------------

    static String readClipboard() {
        String s = Clipboard.getSystemClipboard().getString();
        return s == null ? "" : s;
    }

    static void writeClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    // --- the editor, as the engine drives it ---------------------------------------------------------------------

    /** The document of one text view: the engine's {@link VimBuffer}. */
    static final class AreaBuffer implements VimBuffer {
        private final CodeArea area;

        AreaBuffer(CodeArea area) {
            this.area = area;
        }

        @Override
        public int length() {
            return area.getLength();
        }

        @Override
        public int lineCount() {
            return area.getParagraphs().size();
        }

        @Override
        public String line(int line) {
            return area.getParagraph(line).getText();
        }

        @Override
        public int lineStart(int line) {
            return area.getAbsolutePosition(line, 0);
        }

        @Override
        public int lineOf(int offset) {
            return area.offsetToPosition(Math.clamp(offset, 0, area.getLength()), TwoDimensional.Bias.Forward)
                    .getMajor();
        }

        @Override
        public String text(int start, int end) {
            return area.getText(start, end);
        }

        @Override
        public void replace(int start, int end, String text) {
            area.replaceText(start, end, text);
        }
    }

    final class Host implements VimHost {
        final EditorBuffer buffer;
        final CodeArea area;
        private final AreaBuffer text;

        Host(EditorBuffer buffer, CodeArea area) {
            this.buffer = buffer;
            this.area = area;
            this.text = new AreaBuffer(area);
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
            if (buffer.hasMultipleCarets()) {
                buffer.collapseCarets();
            }
            area.moveTo(Math.clamp(offset, 0, area.getLength()));
        }

        @Override
        public void setSelection(int start, int end, int caret) {
            if (buffer.hasMultipleCarets()) {
                buffer.collapseCarets();
            }
            boolean backward = caret <= start && end > start;
            area.selectRange(backward ? end : start, backward ? start : end);
        }

        @Override
        public void setBlockSelection(List<int[]> ranges, int caret) {
            int primary = ranges.getFirst()[0];
            for (int[] r : ranges) {
                if (caret >= r[0] && caret <= r[1]) {
                    primary = r[0];
                }
            }
            buffer.placeOccurrenceCarets(ranges, primary);
        }

        @Override
        public void setCarets(int[] offsets) {
            List<int[]> ranges = new ArrayList<>(offsets.length);
            for (int o : offsets) {
                ranges.add(new int[] {o, o});
            }
            buffer.placeOccurrenceCarets(ranges, offsets[0]);
        }

        @Override
        public boolean editable() {
            return buffer.isEditable() && area.isEditable();
        }

        @Override
        public boolean run(String commandId) {
            if (mc.registry.get(commandId).isEmpty()) {
                return false;
            }
            mc.registry.run(commandId);
            return true;
        }

        @Override
        public Runnable beginChange() {
            return buffer.beginUndoSpan();
        }

        @Override
        public String clipboard() {
            return readClipboard();
        }

        @Override
        public void setClipboard(String value) {
            writeClipboard(value);
        }

        @Override
        public int firstVisibleLine() {
            try {
                return area.firstVisibleParToAllParIndex();
            } catch (RuntimeException e) {
                return area.getCurrentParagraph(); // before the first layout
            }
        }

        @Override
        public int lastVisibleLine() {
            try {
                return area.lastVisibleParToAllParIndex();
            } catch (RuntimeException e) {
                return area.getCurrentParagraph();
            }
        }

        @Override
        public void scrollTo(int line, Scroll where) {
            int l = Math.clamp(line, 0, Math.max(area.getParagraphs().size() - 1, 0));
            switch (where) {
                case TOP -> area.showParagraphAtTop(l);
                case BOTTOM -> area.showParagraphAtBottom(l);
                case CENTER -> {
                    int visible = Math.max(1, lastVisibleLine() - firstVisibleLine());
                    area.showParagraphAtTop(Math.max(0, l - visible / 2));
                }
            }
        }

        @Override
        public void scrollBy(int lines) {
            int first = firstVisibleLine();
            int last = lastVisibleLine();
            int count = area.getParagraphs().size();
            int top = Math.clamp(first + lines, 0, Math.max(count - 1, 0));
            area.showParagraphAtTop(top);
            // Like Vim, keep the caret on screen: Ctrl-E past it takes it along.
            int caretLine = area.getCurrentParagraph();
            int bottom = Math.min(count - 1, top + (last - first));
            if (caretLine < top || caretLine > bottom) {
                int target = caretLine < top ? top : bottom;
                area.moveTo(area.getAbsolutePosition(target, 0));
            }
        }

        @Override
        public int tabWidth() {
            return Math.max(1, buffer.getTabSize());
        }

        @Override
        public String indentUnit() {
            return buffer.indentUnit();
        }

        @Override
        public void openLine(boolean below) {
            buffer.lineCommand(below ? EditorBuffer.LineCommand.INSERT_BELOW : EditorBuffer.LineCommand.INSERT_ABOVE);
        }

        @Override
        public void message(String key, boolean error, Object... args) {
            String text = tr("vim." + key, args);
            if (error) {
                mc.setError(text);
            } else {
                mc.setStatus(text);
            }
        }

        @Override
        public void highlight(@Nullable Pattern pattern) {
            highlighted = pattern;
            highlightStale = false;
            paintHighlight();
        }

        /** Finds every match of the highlighted pattern and hands them to the search overlay. */
        void paintHighlight() {
            Pattern pattern = highlighted;
            highlightHidden = false;
            if (pattern == null || area.getLength() > HIGHLIGHT_LIMIT_CHARS) {
                painted = List.of();
                buffer.clearSearchMatches();
                return;
            }
            String all = area.getText();
            Matcher m = pattern.matcher(all);
            List<int[]> pairs = new ArrayList<>();
            int caret = area.getCaretPosition();
            int active = 0;
            while (m.find() && pairs.size() < HIGHLIGHT_LIMIT_MATCHES) {
                if (m.end() == m.start()) {
                    if (m.end() >= all.length()) {
                        break;
                    }
                    continue; // an empty match (^, $) highlights nothing
                }
                if (m.start() <= caret) {
                    active = pairs.size();
                }
                pairs.add(new int[] {m.start(), m.end()});
            }
            painted = pairs;
            if (pairs.isEmpty()) {
                buffer.clearSearchMatches();
            } else {
                buffer.setSearchMatches(SearchMatches.ofPairs(pairs), active);
            }
        }

        /** The document changed: marks move with their lines; the highlight hides while typing, is found again after. */
        void edited(org.fxmisc.richtext.model.PlainTextChange change) {
            if (engine.watchesEdits()) {
                int pos = change.getPosition();
                var at = area.offsetToPosition(pos, TwoDimensional.Bias.Forward);
                engine.edited(pos, at.getMajor(), at.getMinor(), change.getRemoved(), change.getInserted());
            }
            if (highlighted == null) {
                return;
            }
            highlightStale = true;
            if (engine.mode() == VimMode.INSERT || engine.mode() == VimMode.REPLACE) {
                if (!highlightHidden) {
                    highlightHidden = true;
                    buffer.clearSearchMatches();
                }
            }
        }

        @Override
        public void recordJump(int offset) {
            if (jumpOrigin == null) {
                jumpOrigin = mc.navigation.captureCurrent();
            }
        }

        @Override
        public void stateChanged() {
            refreshIndicators();
        }

        @Override
        public boolean setOption(String name, boolean value) {
            Boolean current = option(name);
            if (current == null) {
                return false;
            }
            if (current != value) {
                run(name.equals("number") ? "view.toggleLineNumbers" : "view.toggleWordWrap");
            }
            return true;
        }

        @Override
        public @Nullable Boolean option(String name) {
            return switch (name) {
                case "number" -> settings().isShowLineNumbers();
                case "wrap" -> area.isWrapText();
                default -> null;
            };
        }

        @Override
        public boolean window(String key) {
            CodeArea split = buffer.getSplitView();
            return switch (key) {
                case "s", "S" -> run("view.splitHorizontal");
                case "v" -> run("view.splitVertical");
                case "w", "W", "p", "h", "j", "k", "l" -> {
                    if (split != null) {
                        (area == split ? buffer.getArea() : split).requestFocus();
                        yield true;
                    }
                    yield run("view.focusNextGroup");
                }
                case "q", "c" -> run(split != null ? "view.unsplit" : "buffer.close");
                case "o" -> {
                    if (split != null) {
                        run("view.unsplit");
                    }
                    yield run("view.unsplitEditorGroups");
                }
                default -> false;
            };
        }

        @Override
        public void pick(String titleKey, List<String[]> rows, java.util.function.IntConsumer chosen) {
            List<Integer> indices = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                indices.add(i);
            }
            QuickOpen<Integer> picker = new QuickOpen<>(
                    tr("vim." + titleKey),
                    tr("vim." + titleKey + ".prompt"),
                    () -> indices,
                    i -> rows.get(i)[0],
                    i -> rows.get(i)[1],
                    i -> {
                        if (i != null) {
                            Host h = hostFor(area);
                            chosen.accept(i);
                            if (h != null) {
                                afterKey(h);
                            }
                            refreshIndicators();
                        }
                    });
            picker.setOverlayHost(mc.overlayHost);
            picker.show(mc.stage);
        }

        @Override
        public void later(int millis, Runnable action) {
            javafx.animation.PauseTransition pause =
                    new javafx.animation.PauseTransition(javafx.util.Duration.millis(millis));
            pause.setOnFinished(e -> action.run());
            pause.play();
        }

        /** While the vimrc is applied: the files its {@code source} lines name, read off the FX thread. */
        @Nullable
        Map<String, String> prefetched;

        @Override
        public @Nullable String fileName() {
            Path p = buffer.getPath();
            return p == null ? null : p.toString();
        }

        @Override
        public @Nullable String readFile(String path) {
            Map<String, String> read = prefetched;
            if (read != null) {
                return read.get(path);
            }
            Path file = switch (path) {
                case "%" -> buffer.getPath();
                case "$MYVIMRC" -> vimrcPath();
                default -> resolve(path);
            };
            return file == null || !Files.isRegularFile(file) ? null : readText(file);
        }

        @Override
        public boolean open(String path) {
            Path file = resolve(path);
            if (file == null) {
                return false;
            }
            mc.fileWorkflows.openPath(file);
            return true;
        }

        /** A typed path: absolute, from the home folder, or relative to this file's folder or the project. */
        private @Nullable Path resolve(String path) {
            return resolvePath(path, buffer.getPath(), mc.windowProjectRoot());
        }
    }

    /**
     * A typed path: absolute, from the home folder, or relative to the folder of {@code own} (the buffer's file) or to
     * {@code root} (the project), whichever holds it.
     */
    static @Nullable Path resolvePath(String path, @Nullable Path own, @Nullable Path root) {
        try {
            String p = path.startsWith("~/") ? System.getProperty("user.home") + path.substring(1) : path;
            Path given = Path.of(p);
            if (given.isAbsolute()) {
                return given;
            }
            if (own != null
                    && own.getParent() != null
                    && Files.exists(own.getParent().resolve(given))) {
                return own.getParent().resolve(given);
            }
            if (root != null && Files.exists(root.resolve(given))) {
                return root.resolve(given);
            }
            return own != null && own.getParent() != null ? own.getParent().resolve(given) : given.toAbsolutePath();
        } catch (InvalidPathException e) {
            return null;
        }
    }
}
