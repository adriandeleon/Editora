package com.editora.vim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.editops.Indenter;
import com.editora.editops.NumberAtCaret;
import org.jspecify.annotations.Nullable;

/**
 * Vim's modal state machine. Each key goes to {@link #key}; the engine parses {@code ["x][count]operator[count]motion}
 * as it grows, runs it on a {@link VimHost}, and reports back through the host. One engine serves one window; the
 * registers are shared. FX thread only (it is not thread-safe), but nothing in it touches JavaFX.
 *
 * <p>Insert mode is the editor's own typing: the engine does not see printable keys there (the host reports them
 * through {@link #typed} so {@code .}, counts and {@code q} can repeat them), except while it replays keys itself.
 */
public final class VimEngine {

    /** Counts are clamped to this, so {@code 99999999dd} cannot hang the window. */
    static final int MAX_COUNT = 100_000;

    private final VimRegisters registers;
    private final VimOptions options;

    private VimMode mode = VimMode.NORMAL;
    private final List<String> pending = new ArrayList<>();

    /** Wanted screen column for {@code j} / {@code k}; {@link Integer#MAX_VALUE} after {@code $}. */
    private int curswant;
    /** Where the caret was when {@link #curswant} was set; a caret moved elsewhere (a click, a command) resets it. */
    private int wantAt = -1;

    // Visual mode.
    private int visualAnchor;
    private int visualCaret;
    private boolean blockToEol;

    // f / t memory for ; and ,
    private int lastFindChar = -1;
    private boolean lastFindForward;
    private boolean lastFindTill;

    // Search.
    private @Nullable String lastSearch;
    private boolean lastSearchForward = true;
    /** The offset after a search's pattern ({@code /foo/e+1}): {@code e}, {@code s}, {@code b} or a line count. */
    private String lastSearchOffset = "";
    /** The end of the match the last search found, for an {@code e} offset. */
    private int lastMatchEnd;

    private @Nullable String lastSubstitutePattern;
    private @Nullable String lastSubstituteReplacement;
    private String lastSubstituteFlags = "";

    // Insert session.
    private int insertCount = 1;
    private InsertKind insertKind = InsertKind.PLAIN;
    private final List<String> insertKeys = new ArrayList<>();
    private boolean insertAwaitingRegister;
    private boolean oneShotNormal; // Ctrl-O in insert mode
    // replace mode: {offset, original code point or -1, length typed over it}
    private final List<int[]> replaced = new ArrayList<>();
    private int blockInsertLines; // > 0 while typing on the lines of a visual block
    private int blockInsertStart; // the block's top-left, where the caret goes after a block insert
    private int insertStart; // where typing began: Ctrl-W and Ctrl-U stop there once

    // Undo span open across an insert session (or a whole replay).
    private @Nullable Runnable openChange;

    // Dot repeat.
    private @Nullable List<String> changeKeys; // the change being recorded
    private List<String> lastChange = List.of();
    private int lastChangeCount;
    private boolean replaying;

    // Macros.
    private char recordingRegister;
    private final List<String> macroKeys = new ArrayList<>();
    private char lastMacroRegister;
    private int macroDepth;

    // Command line.
    private char cmdKind;
    private final StringBuilder cmdText = new StringBuilder();
    /** How many characters of the command line are after its caret (0: the caret is at the end). */
    private int cmdTail;

    private VimMode cmdReturnMode = VimMode.NORMAL;
    private @Nullable List<String> cmdPendingOperator; // d/foo<CR>
    private boolean cmdAwaitingRegister;
    private final Map<Character, List<String>> history = new HashMap<>();
    private int historyIndex = -1;

    // Per-buffer state: marks and the last visual selection.
    private final Map<Object, BufferState> buffers = new WeakHashMap<>();
    private BufferState state = new BufferState();

    /** Why insert mode was entered, so a count can repeat it: {@code 3ix}, {@code 3ox}, {@code 3Ax}. */
    enum InsertKind {
        PLAIN,
        OPEN_BELOW,
        OPEN_ABOVE
    }

    static final class BufferState {
        /** Marks as {line, col}, as Vim keeps them; {@link #edited} moves them when lines come and go. */
        final Map<Character, int[]> marks = new HashMap<>();

        @Nullable
        VimMode lastVisualMode;

        int lastVisualAnchor;
        int lastVisualCaret;
        boolean lastVisualToEol;
    }

    public VimEngine(VimRegisters registers, VimOptions options) {
        this.registers = registers;
        this.options = options;
    }

    // --- what the host shows ---------------------------------------------------------------------------------------

    public VimMode mode() {
        return mode;
    }

    /** The keys of the half-typed command ({@code "2d"}), as Vim's {@code showcmd} shows them. */
    public String pendingKeys() {
        if (mapPending.isEmpty()) {
            return VimKeys.render(pending);
        }
        List<String> all = new ArrayList<>(pending);
        all.addAll(mapPending);
        return VimKeys.render(all);
    }

    /** The command line being typed ({@code ":%s/a/b"} or {@code "/foo"}), or empty. */
    public String commandLine() {
        return mode == VimMode.COMMAND_LINE ? cmdKind + cmdText.toString() : "";
    }

    /** Where the caret is in {@link #commandLine()} (after the {@code :} or {@code /}); its length at the end. */
    public int commandLineCaret() {
        return mode == VimMode.COMMAND_LINE ? 1 + cmdText.length() - cmdTail : 0;
    }

    /** The register a {@code q} recording goes to, or 0. */
    public char recordingRegister() {
        return recordingRegister;
    }

    /** Whether Ctrl-O made this a one-command trip out of insert mode ({@code -- (insert) --}). */
    public boolean oneShotNormal() {
        return oneShotNormal;
    }

    /**
     * Whether the engine wants printable keys now. In insert mode it does not (the editor types them), except for the
     * register name after {@code Ctrl-R}; in replace mode it does, since it overwrites.
     */
    public boolean wantsTyping() {
        return mode != VimMode.INSERT || insertAwaitingRegister;
    }

    /** Whether a normal-mode caret should be drawn as a block (normal, operator-pending and visual modes). */
    public boolean blockCaret() {
        return mode == VimMode.NORMAL || mode.visual();
    }

    public VimOptions options() {
        return options;
    }

    public VimRegisters registers() {
        return registers;
    }

    // --- lifecycle -----------------------------------------------------------------------------------------------

    /**
     * Another document has the keyboard: back to normal mode, half-typed command dropped. {@code key} identifies the
     * document for its marks.
     */
    public void attach(Object key) {
        state = buffers.computeIfAbsent(key, k -> new BufferState());
        pending.clear();
        confirm = null; // a :s///c question belongs to the document it was asked in
        mapPending.clear();
        mapWait++; // and a mapping's wait to the keys typed there
        insertMapPending.clear();
        insertAwaitingRegister = false;
        oneShotNormal = false;
        closeChange();
        mode = VimMode.NORMAL;
        cmdText.setLength(0);
    }

    /** Leaves whatever mode the engine is in without editing (Vim mode turned off, the window losing a document). */
    public void reset(VimHost host) {
        if (mode.visual()) {
            exitVisual(host, false);
        }
        pending.clear();
        confirm = null;
        // A half-typed mapping and its timeout go too: Vim off within `timeoutlen` of a leader key ran the mapping
        // against the buffer when the wait ran out.
        mapPending.clear();
        insertMapPending.clear();
        mapWait++;
        closeChange();
        mode = VimMode.NORMAL;
        host.stateChanged();
    }

    /**
     * Vim's {@code :startinsert}: insert mode at the caret, as a text field starts (it is for typing in first; Escape
     * then gives normal mode).
     */
    public void startInsert(VimHost host) {
        if (mode.visual()) {
            exitVisual(host, false);
        }
        pending.clear();
        mode = VimMode.NORMAL;
        enterInsert(host, host.caret(), 1, InsertKind.PLAIN);
        host.stateChanged();
    }

    // --- input -----------------------------------------------------------------------------------------------------

    /** Feeds one key; true when the engine used it (the host then keeps it from the editor). */
    public boolean key(VimHost host, String key) {
        if (recordingRegister != 0 && !replaying) {
            macroKeys.add(key);
        }
        if (mapDepth == 0) {
            mapExpansions = 0; // a key typed: a fresh budget for what its mappings expand to
            mapAborted = false;
        }
        SubstituteConfirm asking = confirm;
        if (asking != null) {
            asking.key(host, key); // :s///c's question takes every key, unmapped, as Vim's does
            if (asking.done()) {
                confirm = null;
            }
            host.stateChanged();
            return true;
        }
        boolean used = mapped(host, key);
        host.stateChanged();
        return used;
    }

    /** The key, after the mode's mappings had their say. */
    private boolean dispatch(VimHost host, String key) {
        return switch (mode) {
            case INSERT, REPLACE -> insertKey(host, key);
            case COMMAND_LINE -> commandLineKey(host, key);
            default -> normalKey(host, key);
        };
    }

    // --- mappings ------------------------------------------------------------------------------------------------

    private VimMappings mappings = new VimMappings();
    /** Keys typed that may yet be (the start of) a mapping's left-hand side. */
    private final List<String> mapPending = new ArrayList<>();
    /** Above 0 while a {@code noremap} right-hand side is being fed: its keys are not mapped again. */
    private int mappingsOff;
    /** How deep recursive mappings have gone; a mapping that maps to itself stops at {@link #MAX_MAP_DEPTH}. */
    private int mapDepth;

    static final int MAX_MAP_DEPTH = 100;

    /** How many mappings one typed key may expand into, all told (Vim's {@code maxmapdepth} is 1000). */
    private static final int MAX_MAP_EXPANSIONS = 1000;

    private int mapExpansions;
    /** Set when a key's mappings ran out of budget: nothing more of them runs. */
    private boolean mapAborted;
    /** Bumped for each key a timeout waits after, so only the latest wait fires. */
    private long mapWait;
    /** Characters typed in insert mode that may yet be an insert-mode mapping ({@code jk}). */
    private final List<String> insertMapPending = new ArrayList<>();

    /** The mappings this engine applies (shared by every window). */
    public void setMappings(VimMappings mappings) {
        this.mappings = mappings;
        mapPending.clear();
    }

    public VimMappings mappings() {
        return mappings;
    }

    /** {@link #mapMode()}, or normal mode's when none apply. */
    private VimMappings.MapMode mapModeOrNormal() {
        VimMappings.MapMode m = mapMode();
        return m == null ? VimMappings.MapMode.NORMAL : m;
    }

    /** The mode whose mappings apply to the next key, or null when none do (insert, command line, a character). */
    private VimMappings.@Nullable MapMode mapMode() {
        if (mode == VimMode.COMMAND_LINE) {
            return cmdAwaitingRegister ? null : VimMappings.MapMode.COMMAND_LINE; // Ctrl-R's register: as typed
        }
        if (mode == VimMode.INSERT || mode == VimMode.REPLACE) {
            return null;
        }
        if (awaitingCharacter()) {
            return null; // f, t, r, m, q, @, " read the next key as it is
        }
        if (operatorPending()) {
            return VimMappings.MapMode.OPERATOR;
        }
        if (!atCommandStart()) {
            return null; // the second key of g, z, [ … is read as it is, as in Vim
        }
        return mode.visual() ? VimMappings.MapMode.VISUAL : VimMappings.MapMode.NORMAL;
    }

    /** Whether no command has begun: nothing typed, or only a count and a register name. */
    private boolean atCommandStart() {
        int i = 0;
        boolean started = false;
        while (i < pending.size()) {
            String k = pending.get(i);
            if (k.equals("\"") && i + 1 < pending.size()) {
                i += 2;
            } else if (k.length() == 1 && Character.isDigit(k.charAt(0)) && (started || k.charAt(0) != '0')) {
                started = true;
                i++;
            } else {
                return false;
            }
        }
        return true;
    }

    private boolean awaitingCharacter() {
        if (pending.isEmpty()) {
            return false;
        }
        String last = pending.getLast();
        if (last.equals("\"")
                && (pending.size() == 1 || !pending.get(pending.size() - 2).equals("\""))) {
            return true;
        }
        if (CHAR_MOTIONS.contains(last) || last.equals("r")) {
            return true;
        }
        return !mode.visual() && (last.equals("m") || last.equals("@") || (last.equals("q") && recordingRegister == 0));
    }

    /** Whether an operator waits for its motion ({@code d}, {@code 2gU}, {@code "ay}). */
    private boolean operatorPending() {
        if (pending.isEmpty()) {
            return false;
        }
        StringBuilder rest = new StringBuilder();
        int i = 0;
        if (pending.getFirst().equals("\"")) {
            i = 2;
        }
        for (; i < pending.size(); i++) {
            String k = pending.get(i);
            if (rest.isEmpty() && k.length() == 1 && Character.isDigit(k.charAt(0))) {
                continue;
            }
            rest.append(k);
        }
        for (String op : OPERATORS) {
            if (rest.toString().startsWith(op)) {
                return true;
            }
        }
        return false;
    }

    private boolean mapped(VimHost host, String key) {
        VimMappings.MapMode mm = mapMode();
        if (mm == null || mappingsOff > 0 || !mappings.any(mm)) {
            if (mapPending.isEmpty()) {
                return dispatch(host, key);
            }
            if (mm == null || mappingsOff > 0) {
                mapPending.add(key);
                flushMapPending(host, false);
                return true;
            }
        }
        mapPending.add(key);
        switch (mappings.match(mm, mapPending)) {
            case EXACT -> {
                VimMappings.Mapping m = mappings.get(mm, mapPending);
                mapPending.clear();
                if (m != null) {
                    expand(host, m);
                }
            }
            case AMBIGUOUS, PREFIX -> {
                long wait = ++mapWait;
                host.later(options.timeoutLen, () -> mapTimeout(host, wait));
            }
            case NONE -> flushMapPending(host, false);
        }
        return true;
    }

    /** The wait for a longer mapping ran out: the keys typed are the shorter mapping, or no mapping at all. */
    public void mapTimeout(VimHost host, long wait) {
        if (wait != mapWait || mapPending.isEmpty()) {
            return;
        }
        mapExpansions = 0;
        mapAborted = false;
        flushMapPending(host, true);
        host.stateChanged();
    }

    /**
     * The keys waiting for a mapping did not become a longer one. The longest start of them that is a mapping runs;
     * keys before any mapping are taken as they are, and what is left is looked at again.
     */
    private void flushMapPending(VimHost host, boolean timedOut) {
        List<String> keys = new ArrayList<>(mapPending);
        mapPending.clear();
        VimMappings.MapMode mm = mapMode();
        for (int len = keys.size() - (timedOut ? 0 : 1); len > 0 && mm != null && mappingsOff == 0; len--) {
            VimMappings.Mapping m = mappings.get(mm, keys.subList(0, len));
            if (m != null) {
                expand(host, m);
                for (String k : keys.subList(len, keys.size())) {
                    mapped(host, k);
                }
                return;
            }
        }
        dispatch(host, keys.getFirst());
        for (String k : keys.subList(1, keys.size())) {
            mapped(host, k);
        }
    }

    /** Runs a mapping's right-hand side: an Editora command, an ex command, or keys (mapped again unless noremap). */
    private void expand(VimHost host, VimMappings.Mapping m) {
        String action = m.action();
        if (action != null) {
            if (String.join("", m.rhs()).startsWith("<Action>")) {
                if (!host.run(action)) {
                    host.message("error.noSuchCommand", true, action);
                }
            } else {
                ExCommands.execute(this, host, action);
            }
            return;
        }
        if (mapAborted) {
            return;
        }
        if (mapDepth >= MAX_MAP_DEPTH || ++mapExpansions > MAX_MAP_EXPANSIONS) {
            // Too deep, or too many: a mapping that feeds itself (nmap a bb / nmap b aa doubles each time) would
            // otherwise run for ever. Everything this key started stops, as Vim's E223 does.
            mapAborted = true;
            host.message("error.recursiveMapping", true);
            return;
        }
        List<String> rhs = m.rhs();
        if (m.expr()) {
            try {
                rhs = VimKeys.parse(VimExpr.keys(m.rhs().getFirst(), exprEnv(host)));
            } catch (VimExpr.ExprException | ClassCastException e) {
                host.message("error.badExpression", true, String.valueOf(e.getMessage()));
                return;
            }
        }
        if ((rhs.contains("<Plug>") || rhs.contains("<SID>"))
                && mappings.match(mapModeOrNormal(), rhs) == VimMappings.Match.NONE) {
            return; // a plugin's own mapping that nothing here defines: nothing happens, as in Vim
        }
        mapDepth++;
        if (m.noremap()) {
            mappingsOff++;
        }
        try {
            List<String> keys = rhs;
            int own = 0;
            if (!m.noremap()
                    && keys.size() >= m.lhs().size()
                    && keys.subList(0, m.lhs().size()).equals(m.lhs())) {
                own = m.lhs().size(); // nmap n nzz: Vim does not map the rhs's own lhs again
            }
            for (int i = 0; i < keys.size() && !mapAborted; i++) {
                if (i < own) {
                    mappingsOff++;
                    try {
                        mapped(host, keys.get(i));
                    } finally {
                        mappingsOff--;
                    }
                } else {
                    mapped(host, keys.get(i));
                }
            }
        } finally {
            mapDepth--;
            if (m.noremap()) {
                mappingsOff--;
            }
        }
    }

    /**
     * A character about to be typed in insert mode, before the editor types it: true when it completes an
     * insert-mode mapping ({@code inoremap jk <Esc>}), which then runs, the characters of it already typed taken back
     * out. Otherwise the editor types it, as without mappings.
     */
    public boolean insertTyped(VimHost host, String ch) {
        if (!mappings.any(VimMappings.MapMode.INSERT) || mode != VimMode.INSERT) {
            typed(ch);
            return false;
        }
        insertMapPending.add(ch);
        VimMappings.Match match = mappings.match(VimMappings.MapMode.INSERT, insertMapPending);
        while (match == VimMappings.Match.NONE && !insertMapPending.isEmpty()) {
            insertMapPending.removeFirst(); // "jj" with jk mapped: the second j may start it again
            match = insertMapPending.isEmpty()
                    ? VimMappings.Match.NONE
                    : mappings.match(VimMappings.MapMode.INSERT, insertMapPending);
        }
        if (match != VimMappings.Match.EXACT) {
            typed(ch);
            return false;
        }
        VimMappings.Mapping m = mappings.get(VimMappings.MapMode.INSERT, insertMapPending);
        List<String> before = insertMapPending.subList(0, insertMapPending.size() - 1);
        String typedBefore = String.join("", before);
        VimBuffer b = host.buffer();
        int caret = host.caret();
        int start = caret - typedBefore.length();
        if (m == null || start < 0 || !b.text(start, caret).equals(typedBefore)) {
            insertMapPending.clear(); // the text moved under us (a click, an assist): leave it typed
            typed(ch);
            return false;
        }
        b.replace(start, caret, "");
        host.setCaret(start);
        for (int i = 0; i < before.size(); i++) {
            dropLastTyped();
        }
        insertMapPending.clear();
        expand(host, m);
        host.stateChanged();
        return true;
    }

    private void dropLastTyped() {
        if (!insertKeys.isEmpty()) {
            insertKeys.removeLast();
        }
        List<String> change = changeKeys;
        if (change != null && !change.isEmpty()) {
            change.removeLast();
        }
    }

    /** Collects the errors of a vimrc line instead of showing them, while non-null. */
    private @Nullable List<String> quiet;

    /** Tells the user something (see {@link VimHost#message}), unless a vimrc is being read: then errors are kept. */
    void say(VimHost host, String key, boolean error, Object... args) {
        if (error) {
            beeped = true;
        }
        List<String> q = quiet;
        if (q != null) {
            if (error) {
                q.add(key);
            }
            return;
        }
        host.message(key, error, args);
    }

    /** Runs {@code action} with messages held back; the first error it met, or null. */
    @Nullable
    String quietly(VimHost host, Runnable action) {
        List<String> was = quiet;
        List<String> mine = new ArrayList<>();
        quiet = mine;
        try {
            action.run();
        } finally {
            quiet = was;
        }
        return mine.isEmpty() ? null : mine.getFirst();
    }

    /** The keys waiting for a mapping, for a which-key hint; empty when none are. */
    public List<String> mapPendingKeys() {
        return List.copyOf(mapPending);
    }

    /** The mappings that could still follow the waiting keys. */
    public List<VimMappings.Mapping> mapContinuations() {
        VimMappings.MapMode mm = mapMode();
        return mm == null || mapPending.isEmpty() ? List.of() : mappings.continuations(mm, mapPending);
    }

    /**
     * Text the editor typed in insert mode (the engine did not see the keys); recorded for {@code .} and counts. On the
     * typing path: one list add per character, the event's own string when it is one character.
     */
    public void typed(String text) {
        if (text.length() == 1 || (text.length() == 2 && Character.isSurrogatePair(text.charAt(0), text.charAt(1)))) {
            typedKey(text);
            return;
        }
        text.codePoints().forEach(cp -> typedKey(new String(Character.toChars(cp))));
    }

    /**
     * Keys an insert session remembers for {@code .} and a count. An insert left open for hours would otherwise keep
     * every key; past this, {@code .} repeats the first so many.
     */
    static final int MAX_INSERT_KEYS = 20_000;

    /** A non-printable key the editor handled in insert mode ({@code <BS>}, {@code <CR>}, {@code <Tab>}, …). */
    public void typedKey(String key) {
        if (!VimKeys.printable(key)) {
            insertMapPending.clear(); // Backspace, Enter, an arrow: a mapping's keys are typed together or not at all
        }
        if (insertKeys.size() < MAX_INSERT_KEYS) {
            insertKeys.add(key);
            List<String> change = changeKeys;
            if (change != null) {
                change.add(key);
            }
        }
        if (recordingRegister != 0 && !replaying && macroKeys.size() < MAX_INSERT_KEYS * 5) {
            macroKeys.add(key);
        }
    }

    /** Feeds keys as if typed, inside the engine (mappings, {@code .}, {@code @a}, tests). */
    public void feed(VimHost host, List<String> keys) {
        feed(host, keys, true);
    }

    /**
     * Runs {@code keys} as typed. {@code stopOnFailure}: a failing command ends them, as it ends a macro and
     * {@code :normal} in Vim; a {@code .} repeat goes on (its recorded {@code Vj} on the last line still deletes).
     */
    private void feed(VimHost host, List<String> keys, boolean stopOnFailure) {
        boolean was = replaying;
        replaying = true;
        beeped = false;
        try {
            for (String k : keys) {
                key(host, k);
                if (beeped && stopOnFailure) {
                    break; // a command failed: Vim stops a macro (and :normal's keys) there
                }
            }
        } finally {
            replaying = was;
        }
    }

    // --- normal and visual mode ------------------------------------------------------------------------------------

    private static final Set<String> OPERATORS = Set.of("d", "c", "y", ">", "<", "g~", "gu", "gU", "gc", "gq", "=");

    private static final Set<String> MOTIONS = Set.of(
            "h",
            "l",
            "j",
            "k",
            VimKeys.LEFT,
            VimKeys.RIGHT,
            VimKeys.UP,
            VimKeys.DOWN,
            VimKeys.BS,
            " ",
            "0",
            "^",
            "$",
            "g_",
            "|",
            "w",
            "W",
            "b",
            "B",
            "e",
            "E",
            "ge",
            "gE",
            "gg",
            "G",
            "{",
            "}",
            "(",
            ")",
            "%",
            "H",
            "M",
            "L",
            "+",
            "-",
            "_",
            VimKeys.CR,
            "n",
            "N",
            "*",
            "#",
            "g*",
            "g#",
            "gj",
            "gk",
            VimKeys.HOME,
            VimKeys.END,
            ";",
            ",",
            "g0",
            "g$",
            "gm",
            VimKeys.ctrl('n'),
            VimKeys.ctrl('p'),
            VimKeys.ctrl('j'),
            VimKeys.ctrl('h'));

    private static final Set<String> CHAR_MOTIONS = Set.of("f", "F", "t", "T", "`", "'");

    private static final Set<String> NORMAL_ACTIONS = Set.of(
            "x",
            "X",
            VimKeys.DEL,
            "s",
            "S",
            "C",
            "D",
            "Y",
            "p",
            "P",
            "gp",
            "gP",
            "J",
            "gJ",
            "R",
            "~",
            "u",
            VimKeys.ctrl('r'),
            ".",
            "i",
            "a",
            "I",
            "A",
            "gi",
            "gI",
            "o",
            "O",
            "v",
            "V",
            VimKeys.ctrl('v'),
            "q",
            ":",
            "/",
            "?",
            "zz",
            "zt",
            "zb",
            "z" + VimKeys.CR,
            "z.",
            "z-",
            "zo",
            "zO",
            "zc",
            "zC",
            "za",
            "zA",
            "zR",
            "zM",
            VimKeys.ctrl('d'),
            VimKeys.ctrl('u'),
            VimKeys.ctrl('f'),
            VimKeys.ctrl('b'),
            VimKeys.ctrl('e'),
            VimKeys.ctrl('y'),
            VimKeys.ctrl('a'),
            VimKeys.ctrl('x'),
            VimKeys.ctrl('o'),
            VimKeys.ctrl('i'),
            VimKeys.TAB,
            "gd",
            "gD",
            "K",
            "gf",
            "[d",
            "]d",
            "gt",
            "gT",
            "ZZ",
            "ZQ",
            "gv",
            "&",
            "g&",
            VimKeys.ESC,
            VimKeys.ctrl('c'),
            VimKeys.ctrl('g'),
            "gh",
            "gr",
            "gR",
            "ds",
            "cs",
            "<C-w>s",
            "<C-w>S",
            "<C-w><C-s>",
            "<C-w>v",
            "<C-w><C-v>",
            "<C-w>w",
            "<C-w><C-w>",
            "<C-w>W",
            "<C-w>p",
            "<C-w>h",
            "<C-w>j",
            "<C-w>k",
            "<C-w>l",
            "<C-w><C-h>",
            "<C-w><C-j>",
            "<C-w><C-k>",
            "<C-w><C-l>",
            "<C-w>q",
            "<C-w>c",
            "<C-w>o",
            "<C-w><C-o>",
            "<C-w>n");

    private static final Set<String> CHAR_ACTIONS = Set.of("r", "m", "@", "q");

    private static final Set<String> VISUAL_ACTIONS = Set.of(
            "o",
            "O",
            "I",
            "A",
            "c",
            "s",
            "C",
            "S",
            "R",
            "x",
            "X",
            VimKeys.DEL,
            "d",
            "D",
            "y",
            "Y",
            "J",
            "gJ",
            "~",
            "u",
            "U",
            "p",
            "P",
            ">",
            "<",
            "=",
            "gc",
            "gq",
            ":",
            VimKeys.ESC,
            VimKeys.ctrl('c'),
            "v",
            "V",
            VimKeys.ctrl('v'),
            "gv",
            "g~",
            "gu",
            "gU",
            VimKeys.ctrl('a'),
            VimKeys.ctrl('x'),
            "g" + VimKeys.ctrl('a'),
            "g" + VimKeys.ctrl('x'),
            "/",
            "?",
            "zf",
            "zo",
            "zc",
            "za",
            "gd",
            "K");

    private static final Set<String> TEXT_OBJECTS =
            Set.of("w", "W", "s", "p", "(", ")", "b", "[", "]", "{", "}", "B", "<", ">", "\"", "'", "`", "t");

    /** One parsed command: what {@link #parse} hands {@link #run}. */
    private record Command(
            char register,
            int count,
            boolean hasCount,
            @Nullable String operator,
            String name,
            int charArg,
            Kind kind) {

        enum Kind {
            MOTION,
            ACTION,
            OBJECT,
            LINE // a doubled operator: dd, >>, gUU
        }

        int count1() {
            return Math.max(count, 1);
        }
    }

    /** What a run of normal-mode keys is, to a host that runs each command once per caret ({@link #classify}). */
    public enum Typed {
        /** Not a whole command yet. */
        MORE,
        /** No command: Vim would beep. */
        INVALID,
        /** One whole command, to run at every caret. */
        EACH_CARET,
        /** One whole command that is about the window, not a caret (visual mode, :, /, undo, q): run once. */
        ONCE
    }

    /** The commands {@link Typed#ONCE} names: their first key, after a count and a register. */
    private static final Set<String> ONCE_KEYS = Set.of(
            "v",
            "V",
            VimKeys.ctrl('v'),
            ":",
            "/",
            "?",
            "q",
            "u",
            VimKeys.ctrl('r'),
            VimKeys.ctrl('o'),
            VimKeys.ctrl('i'),
            VimKeys.TAB,
            VimKeys.ctrl('w'),
            "Q",
            "U",
            "g&",
            "ZZ",
            "ZQ",
            "gt",
            "gT",
            "gv",
            "gd",
            "gD",
            "K",
            "gh",
            "gr",
            "gR",
            "gf",
            "[d",
            "]d",
            VimKeys.ctrl('d'),
            VimKeys.ctrl('u'),
            VimKeys.ctrl('f'),
            VimKeys.ctrl('b'),
            VimKeys.ctrl('e'),
            VimKeys.ctrl('y'),
            "zz",
            "zt",
            "zb",
            "z.",
            "z-",
            "z" + VimKeys.CR);

    /**
     * What {@code keys}, typed in normal mode from the start of a command, are. Reads the grammar and the mappings
     * only; nothing runs. A key that a mapping starts with waits for the rest, as Vim does.
     */
    public Typed classify(List<String> keys) {
        return classify(keys, 0);
    }

    private Typed classify(List<String> keys, int depth) {
        if (keys.isEmpty()) {
            return Typed.MORE;
        }
        VimMappings.Match m = mappings.match(VimMappings.MapMode.NORMAL, keys);
        if (m == VimMappings.Match.PREFIX || m == VimMappings.Match.AMBIGUOUS) {
            return Typed.MORE;
        }
        if (m == VimMappings.Match.EXACT) {
            VimMappings.Mapping map = mappings.get(VimMappings.MapMode.NORMAL, keys);
            if (map == null
                    || map.action() != null
                    || map.rhs().isEmpty()
                    || map.rhs().getFirst().equals(":")) {
                return Typed.ONCE; // an Editora command or an ex command: once, not at every caret (:w five times)
            }
            // Otherwise what its keys are (a mapping to dd runs at each caret, one to gt once).
            Typed rhs = depth < 10 ? classify(map.rhs(), depth + 1) : Typed.ONCE;
            return rhs == Typed.MORE || rhs == Typed.INVALID ? Typed.ONCE : rhs;
        }
        int start = commandStart(keys);
        if (start < keys.size() && ONCE_KEYS.contains(keys.get(start))) {
            return Typed.ONCE;
        }
        if (start + 1 < keys.size() && ONCE_KEYS.contains(keys.get(start) + keys.get(start + 1))) {
            return Typed.ONCE; // gt, gd, zz, ZZ, g& …
        }
        List<String> savedSpec = surroundSpec;
        String savedTarget = surroundTarget;
        String savedSneak = sneakText;
        try {
            Object parsed = parse(keys, false);
            return parsed == NEED_MORE ? Typed.MORE : parsed == INVALID ? Typed.INVALID : Typed.EACH_CARET;
        } finally {
            surroundSpec = savedSpec;
            surroundTarget = savedTarget;
            sneakText = savedSneak;
        }
    }

    /** Commands that act on whole lines: at several carets, once per line, not per caret ({@code dd} twice is two lines). */
    private static final Set<String> LINEWISE_MOTIONS =
            Set.of("j", "k", "G", "gg", "+", "-", "_", VimKeys.CR, "<Up>", "<Down>", "ip", "ap", "}", "{");

    /** Whether the whole command {@code keys} works on lines ({@code dd}, {@code >j}, {@code J}, {@code gcc}). */
    public boolean linewise(List<String> keys) {
        List<String> savedSpec = surroundSpec;
        String savedTarget = surroundTarget;
        try {
            if (!(parse(keys, false) instanceof Command c)) {
                return false;
            }
            if (c.kind() == Command.Kind.LINE) {
                return true; // dd, yy, >>, ==, gcc …
            }
            if (c.operator() != null) {
                return LINEWISE_MOTIONS.contains(c.name());
            }
            return Set.of("S", "J", "gJ", "Y", "cc").contains(c.name());
        } finally {
            surroundSpec = savedSpec;
            surroundTarget = savedTarget;
        }
    }

    private static final Object NEED_MORE = new Object();
    private static final Object INVALID = new Object();

    private boolean normalKey(VimHost host, String key) {
        if (pending.isEmpty() && (key.equals(VimKeys.ESC) || key.equals(VimKeys.ctrl('c'))) && !mode.visual()) {
            if (oneShotNormal) {
                oneShotNormal = false;
                mode = VimMode.INSERT;
                return true;
            }
            host.run("edit.cancel");
            return true;
        }
        pending.add(key);
        Object parsed = parse(pending, mode.visual());
        if (parsed == NEED_MORE) {
            return true;
        }
        List<String> keys = List.copyOf(pending);
        pending.clear();
        if (parsed == INVALID) {
            if (keys.size() > 1
                    && (keys.getLast().equals(VimKeys.ESC) || keys.getLast().equals(VimKeys.ctrl('c')))) {
                return true; // a half-typed command cancelled
            }
            beeped = true;
            return true; // Vim beeps; the key is still Vim's
        }
        Command cmd = (Command) parsed;
        boolean wasOneShot = oneShotNormal;
        run(host, cmd, keys);
        afterCommand();
        if (wasOneShot && oneShotNormal && mode == VimMode.NORMAL && pending.isEmpty()) {
            oneShotNormal = false;
            mode = VimMode.INSERT;
        }
        return true;
    }

    /** What a surround command read after its motion or target: the keys naming the surrounding ({@code ")"}). */
    private List<String> surroundSpec = List.of();
    /** What {@code ds} / {@code cs} take away: the target key. */
    private String surroundTarget = "";

    /** What a sneak reads after {@code s}: its two characters, or empty for {@code s<CR>} (the last sneak again). */
    private String sneakText = "";

    private @Nullable String lastSneak;
    private boolean lastSneakForward = true;
    /** Whether {@code ;} and {@code ,} repeat a sneak (the last of f, t and sneak was a sneak), as vim-sneak's do. */
    private boolean sneakRepeats;

    /**
     * vim-sneak, ahead of the grammar ({@link VimOptions#sneak}): {@code s} / {@code S} and two characters (or
     * {@code <CR>}, the last sneak) in normal mode, {@code s} / {@code Z} in visual mode, {@code z} / {@code Z} after
     * an operator. Null when the keys are no sneak.
     */
    private @Nullable Object parseSneak(List<String> keys, boolean visual) {
        int start = commandStart(keys);
        if (start >= keys.size()) {
            return null;
        }
        int at = -1;
        boolean forward = true;
        String k0 = keys.get(start);
        if (visual ? k0.equals("s") || k0.equals("Z") : k0.equals("s") || k0.equals("S")) {
            at = start;
            forward = k0.equals("s");
        } else if (!visual && start + 1 < keys.size()) {
            int opLength = k0.equals("g") && start + 1 < keys.size() ? 2 : 1;
            String op = opLength == 2 ? "g" + keys.get(start + 1) : k0;
            if (OPERATORS.contains(op)) {
                int k = start + opLength;
                while (k < keys.size()
                        && keys.get(k).length() == 1
                        && Character.isDigit(keys.get(k).charAt(0))) {
                    k++;
                }
                if (k < keys.size() && (keys.get(k).equals("z") || keys.get(k).equals("Z"))) {
                    at = k;
                    forward = keys.get(k).equals("z");
                }
            }
        }
        if (at < 0) {
            return null;
        }
        List<String> rest = keys.subList(at + 1, keys.size());
        if (rest.isEmpty()) {
            return NEED_MORE;
        }
        String first = rest.getFirst();
        if (first.equals(VimKeys.CR) && rest.size() == 1) {
            sneakText = ""; // the last sneak again
        } else if (!VimKeys.printable(first) || rest.size() > 2) {
            return INVALID;
        } else if (rest.size() == 1) {
            return NEED_MORE;
        } else if (!VimKeys.printable(rest.get(1))) {
            return INVALID;
        } else {
            sneakText = first + rest.get(1);
        }
        List<String> stand = new ArrayList<>(keys.subList(0, at));
        stand.add("l"); // the register, the count and the operator, as for any motion
        if (!(parseCore(stand, visual) instanceof Command c)) {
            return INVALID;
        }
        return new Command(
                c.register(), c.count(), c.hasCount(), c.operator(), forward ? "sneak" : "sneakBack", -1, c.kind());
    }

    /** The {@code count}th place {@code text} starts, after the caret ({@code forward}) or before it; -1 for none. */
    private static int sneakFind(VimBuffer b, int caret, String text, boolean forward, int count) {
        int line = b.lineOf(caret);
        int found = -1;
        int left = count;
        if (forward) {
            int from = caret - b.lineStart(line) + 1;
            for (int l = line; l < b.lineCount() && left > 0; l++, from = 0) {
                String t = b.line(l);
                for (int i = t.indexOf(text, from); i >= 0 && left > 0; i = t.indexOf(text, i + 1)) {
                    found = b.lineStart(l) + i;
                    left--;
                }
            }
        } else {
            int before = caret - b.lineStart(line) - 1;
            for (int l = line; l >= 0 && left > 0; l--) {
                String t = b.line(l);
                int i = l == line ? (before < 0 ? -1 : t.lastIndexOf(text, before)) : t.lastIndexOf(text);
                for (; i >= 0 && left > 0; i = i == 0 ? -1 : t.lastIndexOf(text, i - 1)) {
                    found = b.lineStart(l) + i;
                    left--;
                }
            }
        }
        return left == 0 ? found : -1;
    }

    /** {@code :set easymotion}: its {@code <leader><leader>} jumps go in (with the leader set now), or come out. */
    void setEasymotion(boolean on) {
        options.easymotion = on;
        mappings.removeSource("easymotion");
        if (!on) {
            return;
        }
        java.util.Set<VimMappings.MapMode> n = java.util.EnumSet.of(VimMappings.MapMode.NORMAL);
        for (String k : List.of("w", "b", "e", "ge", "W", "B", "E", "gE")) {
            mappings.map(n, "<leader><leader>" + k, "<Action>(nav.aceJumpWord)", true, "easymotion");
        }
        for (String k : List.of("j", "k")) {
            mappings.map(n, "<leader><leader>" + k, "<Action>(nav.aceJumpLine)", true, "easymotion");
        }
        for (String k : List.of("f", "F", "t", "T", "s")) {
            mappings.map(n, "<leader><leader>" + k, "<Action>(nav.aceJump)", true, "easymotion");
        }
    }

    /** The index after a register name and a count at the front of {@code keys}. */
    private static int commandStart(List<String> keys) {
        int i = 0;
        for (int part = 0; part < 2; part++) {
            boolean started = false;
            while (i < keys.size() && digit(keys.get(i), started)) {
                started = true;
                i++;
            }
            if (part == 0 && i + 1 < keys.size() && keys.get(i).equals("\"")) {
                i += 2;
            }
        }
        return i;
    }

    /** Whether the keys name a whole surrounding: one key, or a tag ({@code <em>}, {@code tem>}) up to its {@code >}. */
    private static boolean surroundComplete(List<String> spec) {
        if (spec.isEmpty()) {
            return false;
        }
        String first = spec.getFirst();
        if (first.equals("<") || first.equals("t")) {
            return spec.size() >= 2 && spec.getLast().equals(">");
        }
        return true;
    }

    /** NEED_MORE while a surrounding is still being typed (a tag before its {@code >}), else INVALID. */
    private static Object surroundIncomplete(List<String> spec) {
        return spec.isEmpty() || spec.getFirst().equals("<") || spec.getFirst().equals("t") ? NEED_MORE : INVALID;
    }

    /**
     * vim-surround's commands, ahead of the grammar: {@code ys{motion}{c}}, {@code yss{c}}, {@code ds{c}},
     * {@code cs{old}{new}}, and {@code S{c}} in visual mode. Everything else is {@link #parseCore}.
     */
    private Object parse(List<String> keys, boolean visual) {
        if (options.sneak) {
            Object sneak = parseSneak(keys, visual);
            if (sneak != null) {
                return sneak;
            }
        }
        int start = commandStart(keys);
        if (!options.surround || start + 1 > keys.size()) {
            return parseCore(keys, visual);
        }
        String k0 = keys.get(start);
        if (visual) {
            if (!k0.equals("S")) {
                return parseCore(keys, true);
            }
            List<String> spec = keys.subList(start + 1, keys.size());
            if (!surroundComplete(spec)) {
                return surroundIncomplete(spec);
            }
            surroundSpec = List.copyOf(spec);
            return surroundCommand(keys, start, "vS");
        }
        if (start + 2 > keys.size()) {
            return parseCore(keys, false);
        }
        String k1 = keys.get(start + 1);
        if ((k0.equals("d") || k0.equals("c")) && k1.equals("s")) {
            List<String> rest = keys.subList(start + 2, keys.size());
            if (rest.isEmpty()) {
                return NEED_MORE;
            }
            surroundTarget = rest.getFirst();
            if (k0.equals("d")) {
                return rest.size() == 1 ? surroundCommand(keys, start, "ds") : INVALID;
            }
            List<String> spec = rest.subList(1, rest.size());
            if (!surroundComplete(spec)) {
                return surroundIncomplete(spec);
            }
            surroundSpec = List.copyOf(spec);
            return surroundCommand(keys, start, "cs");
        }
        if (k0.equals("y") && k1.equals("s")) {
            // ys + a motion is y + that motion with the surrounding after it; yss is yy.
            for (int k = start + 3; k <= keys.size(); k++) {
                List<String> alt = new ArrayList<>(keys.subList(0, start));
                alt.add("y");
                List<String> motion = new ArrayList<>(keys.subList(start + 2, k));
                if (motion.getFirst().equals("s")) {
                    motion.set(0, "y");
                }
                alt.addAll(motion);
                Object r = parseCore(alt, false);
                if (r == INVALID) {
                    return INVALID;
                }
                if (r instanceof Command c) {
                    List<String> spec = keys.subList(k, keys.size());
                    if (!surroundComplete(spec)) {
                        return surroundIncomplete(spec);
                    }
                    surroundSpec = List.copyOf(spec);
                    return new Command(c.register(), c.count(), c.hasCount(), "ys", c.name(), c.charArg(), c.kind());
                }
            }
            return NEED_MORE;
        }
        return parseCore(keys, false);
    }

    private Command surroundCommand(List<String> keys, int start, String name) {
        char register = '"';
        int count = 0;
        for (int i = 0; i < start; i++) {
            String k = keys.get(i);
            if (k.equals("\"") && i + 1 < start) {
                register = keys.get(++i).charAt(0);
            } else if (k.length() == 1 && Character.isDigit(k.charAt(0))) {
                count = Math.min(count * 10 + (k.charAt(0) - '0'), MAX_COUNT);
            }
        }
        return new Command(register, count, count > 0, null, name, -1, Command.Kind.ACTION);
    }

    /** Parses the keys typed so far: a {@link Command}, {@link #NEED_MORE} or {@link #INVALID}. */
    private Object parseCore(List<String> keys, boolean visual) {
        int i = 0;
        char register = '"';
        int count = 0;
        // [count]["x][count]: Vim takes a count on either side of the register name, and multiplies them.
        for (int part = 0; part < 2; part++) {
            int n = 0;
            while (i < keys.size() && digit(keys.get(i), n > 0)) {
                n = Math.min(n * 10 + (keys.get(i).charAt(0) - '0'), MAX_COUNT);
                i++;
            }
            if (n > 0) {
                count = count == 0 ? n : Math.min(count * n, MAX_COUNT);
            }
            if (part == 0 && i < keys.size() && keys.get(i).equals("\"")) {
                if (i + 1 >= keys.size()) {
                    return NEED_MORE;
                }
                int c = VimKeys.charOf(keys.get(i + 1));
                if (c < 0 || !VimRegisters.valid((char) c)) {
                    return INVALID;
                }
                register = (char) c;
                i += 2;
            } else {
                break;
            }
        }
        if (i >= keys.size()) {
            return NEED_MORE;
        }
        Object name = name(keys, i, visual);
        if (name == NEED_MORE || name == INVALID) {
            return name;
        }
        String n = (String) name;
        i += tokens(keys, i, n);
        boolean hasCount = count > 0;
        if (!visual && OPERATORS.contains(n)) {
            int count2 = 0;
            while (i < keys.size() && digit(keys.get(i), count2 > 0)) {
                count2 = Math.min(count2 * 10 + (keys.get(i).charAt(0) - '0'), MAX_COUNT);
                i++;
            }
            if (count2 > 0) {
                count = Math.min(Math.max(count, 1) * count2, MAX_COUNT);
                hasCount = true;
            }
            if (i >= keys.size()) {
                return NEED_MORE;
            }
            String next = keys.get(i);
            String doubled = n.substring(n.length() - 1);
            if (next.equals(doubled) && i == keys.size() - 1) {
                return new Command(register, count, hasCount, n, n, -1, Command.Kind.LINE);
            }
            if (n.length() == 2
                    && next.equals("g")
                    && i + 1 < keys.size()
                    && keys.get(i + 1).equals(doubled)) {
                return new Command(register, count, hasCount, n, n, -1, Command.Kind.LINE); // gugu
            }
            if (next.equals("i") || next.equals("a")) {
                if (i + 1 >= keys.size()) {
                    return NEED_MORE;
                }
                String obj = keys.get(i + 1);
                if (!TEXT_OBJECTS.contains(obj) || i + 2 != keys.size()) {
                    return INVALID;
                }
                return new Command(register, count, hasCount, n, next + obj, -1, Command.Kind.OBJECT);
            }
            if (next.equals(VimKeys.ESC)) {
                return INVALID;
            }
            Object motion = name(keys, i, false);
            if (motion == NEED_MORE || motion == INVALID) {
                return motion;
            }
            String m = (String) motion;
            if (!MOTIONS.contains(m) && !CHAR_MOTIONS.contains(m) && !m.equals("/") && !m.equals("?")) {
                return INVALID;
            }
            i += tokens(keys, i, m);
            int charArg = -1;
            if (CHAR_MOTIONS.contains(m)) {
                if (i >= keys.size()) {
                    return NEED_MORE;
                }
                charArg = charArgOf(keys.get(i));
                if (charArg < 0) {
                    return INVALID;
                }
                i++;
            }
            return i == keys.size()
                    ? new Command(register, count, hasCount, n, m, charArg, Command.Kind.MOTION)
                    : INVALID;
        }
        if (visual && (n.equals("i") || n.equals("a"))) {
            if (i >= keys.size()) {
                return NEED_MORE;
            }
            String obj = keys.get(i);
            if (!TEXT_OBJECTS.contains(obj)) {
                return INVALID;
            }
            return new Command(register, count, hasCount, null, n + obj, -1, Command.Kind.OBJECT);
        }
        int charArg = -1;
        boolean needsChar =
                CHAR_MOTIONS.contains(n) || (!visual && CHAR_ACTIONS.contains(n)) || (visual && n.equals("r"));
        if (n.equals("q") && recordingRegister != 0) {
            needsChar = false; // q stops a recording
        }
        if (needsChar) {
            if (i >= keys.size()) {
                return NEED_MORE;
            }
            charArg = n.equals("r") && keys.get(i).equals(VimKeys.CR) ? '\n' : charArgOf(keys.get(i));
            if (charArg < 0) {
                return INVALID;
            }
            i++;
        }
        if (i != keys.size()) {
            return INVALID;
        }
        Command.Kind kind = MOTIONS.contains(n) || CHAR_MOTIONS.contains(n) ? Command.Kind.MOTION : Command.Kind.ACTION;
        return new Command(register, count, hasCount, null, n, charArg, kind);
    }

    private static boolean digit(String key, boolean started) {
        if (key.length() != 1) {
            return false;
        }
        char c = key.charAt(0);
        return c >= '1' && c <= '9' || started && c == '0';
    }

    private static int charArgOf(String key) {
        if (key.equals(VimKeys.ESC)) {
            return -1;
        }
        if (key.equals(VimKeys.TAB)) {
            return '\t';
        }
        return VimKeys.charOf(key);
    }

    /** The command name starting at {@code keys[i]}: one, two or three keys long. */
    private Object name(List<String> keys, int i, boolean visual) {
        StringBuilder s = new StringBuilder();
        for (int len = 1; len <= 3 && i + len <= keys.size(); len++) {
            s.append(keys.get(i + len - 1));
            String n = s.toString();
            if (known(n, visual)) {
                return n;
            }
            if (!prefix(n, visual)) {
                return INVALID;
            }
        }
        return NEED_MORE;
    }

    private boolean known(String n, boolean visual) {
        if (MOTIONS.contains(n) || CHAR_MOTIONS.contains(n)) {
            return true;
        }
        if (visual) {
            return VISUAL_ACTIONS.contains(n) || n.equals("i") || n.equals("a") || n.equals("r");
        }
        return OPERATORS.contains(n) || NORMAL_ACTIONS.contains(n) || CHAR_ACTIONS.contains(n);
    }

    private boolean prefix(String n, boolean visual) {
        for (Set<String> set : visual
                ? List.of(MOTIONS, CHAR_MOTIONS, VISUAL_ACTIONS)
                : List.of(MOTIONS, CHAR_MOTIONS, OPERATORS, NORMAL_ACTIONS, CHAR_ACTIONS)) {
            for (String s : set) {
                if (s.length() > n.length() && s.startsWith(n)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** How many keys the name {@code n} took, starting at {@code keys[i]}. */
    private static int tokens(List<String> keys, int i, String n) {
        int len = 0;
        int used = 0;
        while (used < n.length()) {
            used += keys.get(i + len).length();
            len++;
        }
        return len;
    }

    /** Runs a parsed command. */
    private void run(VimHost host, Command cmd, List<String> keys) {
        if (cmd.operator() == null && (cmd.name().equals("/") || cmd.name().equals("?"))) {
            startCommandLine(host, cmd.name().charAt(0), null);
            return;
        }
        if (mode.visual()) {
            runVisual(host, cmd, keys);
            return;
        }
        if (cmd.operator() != null) {
            runOperator(host, cmd, keys);
            return;
        }
        if (cmd.kind() == Command.Kind.MOTION) {
            Target t = motion(host, cmd, false);
            if (t == null) {
                beeped = true;
                return;
            }
            moveTo(host, t);
            return;
        }
        runAction(host, cmd, keys);
    }

    // --- motions ---------------------------------------------------------------------------------------------------

    /** Where a motion lands and how an operator takes it. */
    private record Target(int offset, Type type, boolean jump, boolean keepWant) {
        enum Type {
            EXCLUSIVE,
            INCLUSIVE,
            LINE
        }
    }

    private @Nullable Target motion(VimHost host, Command cmd, boolean operator) {
        VimBuffer b = host.buffer();
        int caret = caretOf(host);
        int count = cmd.count1();
        int line = b.lineOf(caret);
        int col = caret - b.lineStart(line);
        String text = b.line(line);
        String n = cmd.name();
        return switch (n) {
            case "h", "<Left>", "<BS>", "<C-h>" ->
                col == 0 ? null : excl(b.lineStart(line) + Scan.back(text, col, count));
            case "l", "<Right>", " " -> {
                int limit = operator || mode.visual() ? text.length() : Scan.back(text, text.length(), 1);
                if (col >= limit) {
                    yield operator && col < text.length() ? excl(b.lineStart(line) + text.length()) : null;
                }
                yield excl(b.lineStart(line) + Math.min(Scan.forward(text, col, count), limit));
            }
            case "0", "<Home>", "g0" -> excl(b.lineStart(line));
            case "^" -> excl(Motions.firstNonBlank(b, line));
            case "$", "<End>", "g$" -> {
                int target = Math.min(line + count - 1, b.lineCount() - 1);
                curswant = Integer.MAX_VALUE;
                int end = b.lineEnd(target);
                if (oneShotNormal) {
                    yield new Target(end, Target.Type.EXCLUSIVE, false, true); // Ctrl-O $: past the end, to type there
                }
                yield new Target(
                        mode.visual() || operator
                                ? end - (b.line(target).isEmpty() ? 0 : 1)
                                : Motions.lastChar(b, target),
                        Target.Type.INCLUSIVE,
                        false,
                        true);
            }
            case "g_" ->
                new Target(
                        Motions.lastNonBlank(b, Math.min(line + count - 1, b.lineCount() - 1)),
                        Target.Type.INCLUSIVE,
                        false,
                        false);
            case "|" -> excl(b.lineStart(line) + Math.min(count - 1, Math.max(text.length() - (operator ? 0 : 1), 0)));
            case "gm" -> excl(b.lineStart(line) + Math.min(text.length() / 2, Math.max(text.length() - 1, 0)));
            case "j", "<Down>", "<C-n>", "<C-j>", "gj" ->
                vertical(host, line, n.equals("gj") ? count : count, true, n.equals("gj"));
            case "k", "<Up>", "<C-p>", "gk" -> vertical(host, line, count, false, n.equals("gk"));
            case "+", "<CR>" ->
                line + count >= b.lineCount() && line == b.lineCount() - 1
                        ? null
                        : lineTarget(b, Math.min(line + count, b.lineCount() - 1), false);
            case "-" -> line == 0 ? null : lineTarget(b, Math.max(line - count, 0), false);
            case "_" -> lineTarget(b, Math.min(line + count - 1, b.lineCount() - 1), false);
            case "gg" -> lineTarget(b, cmd.hasCount() ? Math.min(cmd.count() - 1, b.lineCount() - 1) : 0, true);
            case "G" ->
                lineTarget(b, cmd.hasCount() ? Math.min(cmd.count() - 1, b.lineCount() - 1) : b.lineCount() - 1, true);
            case "w", "W" -> {
                int target = Motions.wordForward(b, caret, count, n.equals("W"), operator);
                yield target == caret && !operator ? null : excl(target);
            }
            case "b", "B" -> {
                int target = Motions.wordBackward(b, caret, count, n.equals("B"));
                yield target < 0 ? null : excl(target);
            }
            case "e", "E" -> {
                int target = Motions.wordEnd(b, caret, count, n.equals("E"), false);
                yield target < 0 ? null : incl(target);
            }
            case "ge", "gE" -> {
                int target = Motions.wordEndBackward(b, caret, count, n.equals("gE"));
                yield target < 0 ? null : incl(target);
            }
            case "}" -> jumpExcl(Motions.paragraph(b, caret, count, true));
            case "{" -> jumpExcl(Motions.paragraph(b, caret, count, false));
            case ")" -> {
                int t = Motions.sentence(b, caret, count, true);
                yield t < 0 ? null : jumpExcl(t);
            }
            case "(" -> {
                int t = Motions.sentence(b, caret, count, false);
                yield t < 0 ? null : jumpExcl(t);
            }
            case "%" -> {
                if (cmd.hasCount()) {
                    int target = Math.min((cmd.count() * b.lineCount() + 99) / 100, b.lineCount()) - 1;
                    yield lineTarget(b, Math.max(target, 0), true);
                }
                int t = Motions.matchPair(b, caret);
                yield t < 0 ? null : new Target(t, Target.Type.INCLUSIVE, true, false);
            }
            case "H", "M", "L" -> {
                int top = host.firstVisibleLine();
                int bottom = Math.min(host.lastVisibleLine(), b.lineCount() - 1);
                int target = switch (n) {
                    case "H" -> Math.min(top + count - 1, bottom);
                    case "L" -> Math.max(bottom - count + 1, top);
                    default -> (top + bottom) / 2;
                };
                yield lineTarget(b, target, true);
            }
            case "sneak", "sneakBack" -> {
                String find = sneakText.isEmpty() ? lastSneak : sneakText;
                if (find == null) {
                    yield null;
                }
                boolean forward = sneakText.isEmpty() ? n.equals("sneak") == lastSneakForward : n.equals("sneak");
                if (!sneakText.isEmpty()) {
                    lastSneak = find;
                    lastSneakForward = forward;
                }
                sneakRepeats = true;
                int t = sneakFind(b, caret, find, forward, count);
                yield t < 0 ? null : jumpExcl(t);
            }
            case "f", "F", "t", "T" -> {
                sneakRepeats = false;
                boolean forward = n.equals("f") || n.equals("t");
                boolean till = n.equals("t") || n.equals("T");
                lastFindChar = cmd.charArg();
                lastFindForward = forward;
                lastFindTill = till;
                int t = Motions.findChar(b, caret, count, cmd.charArg(), forward, till, false);
                yield t < 0 ? null : forward ? incl(t) : excl(t);
            }
            case ";", "," -> {
                String sneak = lastSneak;
                if (sneakRepeats && sneak != null) {
                    int t = sneakFind(b, caret, sneak, n.equals(";") == lastSneakForward, count);
                    yield t < 0 ? null : excl(t);
                }
                if (lastFindChar < 0) {
                    yield null;
                }
                boolean forward = n.equals(";") == lastFindForward;
                int t = Motions.findChar(b, caret, count, lastFindChar, forward, lastFindTill, true);
                yield t < 0 ? null : forward ? incl(t) : excl(t);
            }
            case "`", "'" -> markTarget(host, (char) cmd.charArg(), n.equals("'"));
            case "n", "N" -> {
                Target t = searchTarget(host, lastSearch, n.equals("n") == lastSearchForward, count, false);
                yield t == null ? null : withOffset(b, t, lastSearchOffset);
            }
            case "*", "#", "g*", "g#" -> {
                String word = wordUnderCaret(b, caret);
                if (word == null) {
                    host.message("error.noIdentifier", true);
                    yield null;
                }
                String quoted = quoteForVim(word);
                lastSearch = n.startsWith("g") || !Scan.wordChar(word.charAt(0)) ? quoted : "\\<" + quoted + "\\>";
                lastSearchForward = n.endsWith("*");
                lastSearchOffset = "";
                registers.setSpecial('/', lastSearch);
                int start = b.lineStart(line) + wordStart(text, col);
                yield searchTarget(host, lastSearch, lastSearchForward, count, true, start);
            }
            default -> null;
        };
    }

    private static Target excl(int offset) {
        return new Target(offset, Target.Type.EXCLUSIVE, false, false);
    }

    private static Target incl(int offset) {
        return new Target(offset, Target.Type.INCLUSIVE, false, false);
    }

    private static Target jumpExcl(int offset) {
        return new Target(offset, Target.Type.EXCLUSIVE, true, false);
    }

    private static Target lineTarget(VimBuffer b, int line, boolean jump) {
        return new Target(Motions.firstNonBlank(b, line), Target.Type.LINE, jump, false);
    }

    private @Nullable Target vertical(VimHost host, int line, int count, boolean down, boolean display) {
        VimBuffer b = host.buffer();
        if (caretOf(host) != wantAt) {
            curswant = displayColAt(host, caretOf(host));
        }
        if (display) {
            int moved = host.displayRowMove(caretOf(host), down ? count : -count);
            if (moved >= 0) {
                return excl(moved);
            }
        }
        int target = down ? line + count : line - count;
        if (down ? line >= b.lineCount() - 1 : line <= 0) {
            return null;
        }
        target = Math.clamp(target, 0, b.lineCount() - 1);
        String text = b.line(target);
        int col;
        if (curswant == Integer.MAX_VALUE) {
            col = Math.max(text.length() - (mode.visual() ? 0 : 1), 0);
        } else {
            col = Motions.colForDisplay(text, curswant, host.tabWidth());
            if (!mode.visual() && col >= text.length()) {
                col = Math.max(text.length() - 1, 0);
            }
        }
        return new Target(b.lineStart(target) + col, Target.Type.LINE, false, true);
    }

    private @Nullable Target markTarget(VimHost host, char mark, boolean linewise) {
        int[] pos = markPosition(host, mark);
        if (pos == null) {
            host.message("error.markNotSet", true);
            return null;
        }
        VimBuffer b = host.buffer();
        int line = Math.min(pos[0], b.lineCount() - 1);
        if (linewise) {
            return lineTarget(b, line, true);
        }
        int col = Math.min(pos[1], Math.max(b.line(line).length() - 1, 0));
        return new Target(b.lineStart(line) + col, Target.Type.EXCLUSIVE, true, false);
    }

    private int @Nullable [] markPosition(VimHost host, char mark) {
        VimBuffer b = host.buffer();
        return switch (mark) {
            case '<', '>' -> {
                if (state.lastVisualMode == null) {
                    yield null;
                }
                int a = Math.min(state.lastVisualAnchor, state.lastVisualCaret);
                int z = Math.max(state.lastVisualAnchor, state.lastVisualCaret);
                int off = Math.min(mark == '<' ? a : z, b.length());
                int line = b.lineOf(off);
                yield new int[] {line, off - b.lineStart(line)};
            }
            default -> {
                int[] at = state.marks.get(mark == '\'' ? '`' : mark);
                if (at == null || at[0] >= b.lineCount()) {
                    yield null;
                }
                yield at.clone();
            }
        };
    }

    private void setMark(VimHost host, char mark, int offset) {
        VimBuffer b = host.buffer();
        int off = Math.clamp(offset, 0, b.length());
        int line = b.lineOf(off);
        state.marks.put(mark, new int[] {line, off - b.lineStart(line)});
    }

    /** Whether anything needs to hear about edits ({@link #edited}): a mark, or a visual selection to reselect. */
    public boolean watchesEdits() {
        return !state.marks.isEmpty() || state.lastVisualMode != null || !globalLines.isEmpty();
    }

    /** The lines {@code :g} marked and has not reached yet, each {@code {line, col}}, moved by edits as marks are. */
    private final List<int[]> globalLines = new ArrayList<>();

    /** {@code :g}: marks {@code lines}, which then follow the edits its command makes (Vim's line marks). */
    void markGlobalLines(List<Integer> lines) {
        globalLines.clear();
        for (int l : lines) {
            globalLines.add(new int[] {l, 0});
        }
    }

    /** The next line {@code :g} marked that is still there (deleted ones lost their mark), or -1 when done. */
    int nextGlobalLine() {
        return globalLines.isEmpty() ? -1 : globalLines.removeFirst()[0];
    }

    void clearGlobalLines() {
        globalLines.clear();
    }

    /**
     * The document changed: {@code removed} characters at {@code position} became {@code inserted} others. Marks after
     * the change move with their text; a mark in removed text moves to where it was. FX thread, on every edit: a few
     * map entries.
     */
    public void edited(int position, int line, int col, String removed, String inserted) {
        if (!watchesEdits()) {
            return;
        }
        int delta = inserted.length() - removed.length();
        state.lastVisualAnchor = shifted(state.lastVisualAnchor, position, removed.length(), delta);
        state.lastVisualCaret = shifted(state.lastVisualCaret, position, removed.length(), delta);
        int removedLines = lineBreaks(removed);
        int insertedLines = lineBreaks(inserted);
        if (removedLines == 0 && insertedLines == 0) {
            return; // within a line: Vim's marks keep their column
        }
        int endCol = removedLines == 0 ? col + removed.length() : removed.length() - removed.lastIndexOf('\n') - 1;
        int lastLen = insertedLines == 0 ? col + inserted.length() : inserted.length() - inserted.lastIndexOf('\n') - 1;
        state.marks
                .entrySet()
                .removeIf(e -> follow(e.getValue(), line, col, endCol, lastLen, removedLines, insertedLines));
        globalLines.removeIf(m -> follow(m, line, col, endCol, lastLen, removedLines, insertedLines));
    }

    /** Moves a mark {@code {line, col}} with an edit that broke or joined lines; true when it went with its line. */
    private static boolean follow(
            int[] m, int line, int col, int endCol, int lastLen, int removedLines, int insertedLines) {
        int endLine = line + removedLines;
        if (m[0] < line || (m[0] == line && m[1] < col)) {
            return false; // before the change
        }
        if (m[0] > endLine) {
            m[0] += insertedLines - removedLines; // after it: lines came or went above
            return false;
        }
        if (m[0] == endLine && m[1] >= endCol) {
            m[1] = lastLen + (m[1] - endCol); // on the change's last line, after it: the line was split or joined
            m[0] = line + insertedLines;
            return false;
        }
        // In removed text: gone with whole lines (dd), else where the text was.
        if (col == 0 && endCol == 0 && removedLines > 0 && m[0] < endLine) {
            return true;
        }
        m[0] = line;
        m[1] = col;
        return false;
    }

    private static int lineBreaks(String text) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    private static int shifted(int at, int position, int removed, int delta) {
        if (at >= position + removed) {
            return at + delta;
        }
        return at > position ? position : at;
    }

    /** Moves the caret to a motion's target, as normal mode does. */
    private void moveTo(VimHost host, Target t) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        if (t.jump()) {
            setMark(host, '`', caret);
            host.recordJump(caret);
        }
        int target = oneShotNormal ? Math.clamp(t.offset(), 0, b.length()) : clampNormal(b, t.offset());
        host.setCaret(target);
        if (!t.keepWant()) {
            curswant = displayColAt(host, target);
        }
        wantAt = target;
    }

    /** Remembers the screen column at {@code offset} as the one {@code j} and {@code k} keep. */
    private void want(VimHost host, int offset) {
        curswant = displayColAt(host, offset);
        wantAt = offset;
    }

    private int displayColAt(VimHost host, int offset) {
        VimBuffer b = host.buffer();
        int line = b.lineOf(offset);
        return Motions.displayCol(b.line(line), offset - b.lineStart(line), host.tabWidth());
    }

    /**
     * Vim's {@code op_delete} rule: a characterwise delete over several lines that starts in the indent and leaves
     * only blanks after its end deletes the lines whole ({@code d%} on a block, {@code d}} on the last paragraph).
     */
    private static VimRange linewiseIfWholeLines(VimBuffer b, VimRange r) {
        if (r.kind() != VimRange.Kind.CHAR || r.end() <= r.start()) {
            return r;
        }
        int first = b.lineOf(r.start());
        int last = b.lineOf(r.end());
        if (first == last) {
            return r;
        }
        String head = b.line(first).substring(0, r.start() - b.lineStart(first));
        String tail = b.line(last)
                .substring(Math.min(r.end() - b.lineStart(last), b.line(last).length()));
        if (!head.isBlank() || !tail.isBlank()) {
            return r;
        }
        return VimRange.lines(first, last);
    }

    /** In normal mode the caret rests on a character: never past a line's last one. */
    static int clampNormal(VimBuffer b, int offset) {
        int o = Math.clamp(offset, 0, b.length());
        int line = b.lineOf(o);
        String text = b.line(line);
        int start = b.lineStart(line);
        int col = Math.min(o - start, Scan.back(text, text.length(), 1)); // on the last character, not past it
        return start + Scan.back(text, Scan.forward(text, col, 1), 1); // never between an emoji's two halves
    }

    /** The caret as the engine sees it: in visual mode, the visual end that moves. */
    private int caretOf(VimHost host) {
        return mode.visual() ? visualCaret : host.caret();
    }

    // --- search ----------------------------------------------------------------------------------------------------

    private @Nullable Target searchTarget(
            VimHost host, @Nullable String pattern, boolean forward, int count, boolean star) {
        return searchTarget(host, pattern, forward, count, star, caretOf(host));
    }

    private @Nullable Target searchTarget(
            VimHost host, @Nullable String pattern, boolean forward, int count, boolean star, int from) {
        if (pattern == null) {
            host.message("error.noPreviousPattern", true);
            return null;
        }
        Pattern p = VimPattern.compile(pattern, options.ignoreCase, options.smartCase && !star);
        if (p == null) {
            host.message("error.badPattern", true, pattern);
            return null;
        }
        if (options.hlsearch) {
            host.highlight(p);
        }
        VimBuffer b = host.buffer();
        String all = b.text(0, b.length());
        int at = from;
        boolean wrapped = false;
        // With an e offset, a match counts as after the caret when its end is (Vim's SEARCH_END).
        boolean byEnd = !star && lastSearchOffset.startsWith("e");
        for (int n = 0; n < count; n++) {
            int found = byEnd
                    ? matchByEnd(p, all, at, forward)
                    : forward ? nextMatch(p, all, at) : previousMatch(p, all, at);
            if (found < 0) {
                if (!options.wrapscan) {
                    host.message(forward ? "error.searchHitBottom" : "error.searchHitTop", true, pattern);
                    return null;
                }
                found = forward ? nextMatch(p, all, -1) : previousMatch(p, all, all.length() + 1);
                wrapped = true;
            }
            if (found < 0) {
                beeped = true;
                host.message("error.patternNotFound", true, pattern);
                return null;
            }
            at = found;
        }
        Matcher end = p.matcher(all);
        lastMatchEnd = end.find(at) ? end.end() : at;
        if (wrapped) {
            host.message(forward ? "info.wrappedBottom" : "info.wrappedTop", false);
        } else {
            host.message("info.search", false, (forward ? "/" : "?") + pattern);
        }
        return new Target(at, Target.Type.EXCLUSIVE, true, false);
    }

    /** A search's target moved by its offset: {@code e[+-n]} to the match's end, {@code s} / {@code b}, or lines. */
    private @Nullable Target withOffset(VimBuffer b, Target t, String offset) {
        if (offset.isEmpty()) {
            return t;
        }
        char kind = offset.charAt(0);
        String number = kind == 'e' || kind == 's' || kind == 'b' ? offset.substring(1) : offset;
        int n;
        try {
            n = number.isEmpty()
                    ? 0
                    : number.equals("+") ? 1 : number.equals("-") ? -1 : Integer.parseInt(number.replace("+", ""));
        } catch (NumberFormatException e) {
            return t;
        }
        return switch (kind) {
            case 'e' ->
                new Target(
                        Math.clamp(lastMatchEnd - 1 + n, 0, Math.max(b.length() - 1, 0)),
                        Target.Type.INCLUSIVE,
                        true,
                        false);
            case 's', 'b' -> new Target(Math.clamp(t.offset() + n, 0, b.length()), Target.Type.EXCLUSIVE, true, false);
            default -> {
                int line = Math.clamp(b.lineOf(t.offset()) + (number.isEmpty() ? 0 : n), 0, b.lineCount() - 1);
                yield new Target(Motions.firstNonBlank(b, line), Target.Type.LINE, true, false);
            }
        };
    }

    /** Splits a typed search into its pattern and offset: {@code foo/e} → {@code foo}, {@code e}. */
    static String[] splitSearch(String text, char kind) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == kind) {
                return new String[] {text.substring(0, i), text.substring(i + 1)};
            }
        }
        return new String[] {text, ""};
    }

    /** The first match whose last character is after {@code caret} (or the last one before it, going back). */
    private static int matchByEnd(Pattern p, String all, int caret, boolean forward) {
        Matcher m = p.matcher(all);
        int from = 0;
        int last = -1;
        while (from <= all.length() && m.find(from)) {
            int end = Math.max(m.end() - 1, m.start());
            if (forward && end > caret) {
                return m.start();
            }
            if (!forward && end < caret) {
                last = m.start();
            }
            from = m.start() + 1;
        }
        return last;
    }

    private static int nextMatch(Pattern p, String all, int after) {
        Matcher m = p.matcher(all);
        int from = after + 1;
        // Vim's cpo-c: a match at the cursor is skipped whole, and the search goes on from its end.
        if (after >= 0 && after < all.length() && m.find(after) && m.start() == after && m.end() > after + 1) {
            from = m.end();
        }
        while (from <= all.length() && m.find(from)) {
            if (m.start() > after) {
                return m.start();
            }
            from = m.start() + 1;
        }
        return -1;
    }

    private static int previousMatch(Pattern p, String all, int before) {
        Matcher m = p.matcher(all);
        int last = -1;
        int from = 0;
        while (from <= all.length() && m.find(from)) {
            if (m.start() >= before) {
                break;
            }
            last = m.start();
            from = m.start() + 1;
        }
        return last;
    }

    private static @Nullable String wordUnderCaret(VimBuffer b, int caret) {
        int line = b.lineOf(caret);
        String text = b.line(line);
        int col = caret - b.lineStart(line);
        // The keyword under or after the caret on its line, else any non-blank run.
        int at = col;
        while (at < text.length() && !Scan.wordChar(text.charAt(at))) {
            at++;
        }
        if (at < text.length()) {
            int start = at;
            while (start > 0 && Scan.wordChar(text.charAt(start - 1)) && start > col - 1000) {
                start--;
            }
            if (at > col) {
                start = at;
            }
            int end = at;
            while (end < text.length() && Scan.wordChar(text.charAt(end))) {
                end++;
            }
            return text.substring(start, end);
        }
        at = col;
        while (at < text.length() && Scan.cls(text.charAt(at), true) == 0) {
            at++;
        }
        if (at >= text.length()) {
            return null;
        }
        int end = at;
        while (end < text.length() && Scan.cls(text.charAt(end), true) != 0) {
            end++;
        }
        return text.substring(at, end);
    }

    private static int wordStart(String text, int col) {
        int at = Math.min(col, Math.max(text.length() - 1, 0));
        while (at < text.length() && !Scan.wordChar(text.charAt(at))) {
            at++;
        }
        if (at > col) {
            return at;
        }
        while (at > 0 && Scan.wordChar(text.charAt(at - 1))) {
            at--;
        }
        return at;
    }

    /** The file name under the caret for {@code gf}: the run of path characters around it, or null. */
    static @Nullable String pathUnderCaret(String text, int col) {
        java.util.function.IntPredicate pathChar = c -> Character.isLetterOrDigit(c) || "/\\._-~+:@".indexOf(c) >= 0;
        int start = Math.min(col, text.length());
        while (start > 0 && pathChar.test(text.charAt(start - 1))) {
            start--;
        }
        int end = Math.min(col, text.length());
        while (end < text.length() && pathChar.test(text.charAt(end))) {
            end++;
        }
        if (end <= start) {
            return null;
        }
        String path = text.substring(start, end);
        while (path.endsWith(":") || path.endsWith(".")) {
            path = path.substring(0, path.length() - 1); // "see src/A.java:" and the end of a sentence
        }
        return path.isEmpty() ? null : path;
    }

    /** {@code text} as a Vim pattern matching it literally. */
    static String quoteForVim(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if ("\\/.*$^~[]".indexOf(c) >= 0) {
                out.append('\\');
            }
            out.append(c);
        }
        return out.toString();
    }

    // --- operators -------------------------------------------------------------------------------------------------

    private void runOperator(VimHost host, Command cmd, List<String> keys) {
        String op = cmd.operator();
        if (op == null) {
            return;
        }
        VimBuffer b = host.buffer();
        int caret = host.caret();
        VimRange range;
        yankFrom = -1;
        if (cmd.kind() == Command.Kind.LINE) {
            yankFrom = caret; // yy: the cursor stays
            int line = b.lineOf(caret);
            if (line + cmd.count1() - 1 > b.lineCount() - 1 && cmd.count1() > 1 && line == b.lineCount() - 1) {
                return;
            }
            range = VimRange.lines(line, Math.min(line + cmd.count1() - 1, b.lineCount() - 1));
        } else if (cmd.kind() == Command.Kind.OBJECT) {
            range = textObject(host, cmd.name(), cmd.count1(), caret);
            if (range == null) {
                return;
            }
        } else {
            if (cmd.name().equals("/") || cmd.name().equals("?")) {
                startCommandLine(host, cmd.name().charAt(0), keys.subList(0, keys.size() - 1));
                return;
            }
            Target t;
            if (op.equals("c")
                    && (cmd.name().equals("w") || cmd.name().equals("W"))
                    && Scan.cls(b.charAt(caret), false) != 0) {
                // cw is ce: the word, not the blanks after it.
                int end = Motions.wordEnd(b, caret, cmd.count1(), cmd.name().equals("W"), true);
                t = end < 0 ? null : incl(end);
            } else {
                t = motion(host, cmd, true);
            }
            if (t == null) {
                beeped = true;
                return;
            }
            if (t.jump()) {
                setMark(host, '`', caret);
            }
            range = rangeOf(b, caret, t);
            yankFrom = Math.min(caret, t.offset()); // a yank ends at the start: yk keeps its column, ygg goes to its
            if (op.equals("d")) {
                range = linewiseIfWholeLines(b, range);
            }
        }
        if (range.kind() == VimRange.Kind.CHAR && range.start() == range.end() && !op.equals("c")) {
            return; // nothing to act on: Vim leaves the registers (and the text) alone
        }
        boolean change = !op.equals("y");
        if (change && !host.editable()) {
            host.message("error.readOnly", true);
            return;
        }
        if (change) {
            startChange(keys, cmd);
        }
        Runnable close = change ? beginChange(host) : null;
        try {
            applyOperator(host, op, range, cmd.register(), cmd.count1(), cmd.kind() == Command.Kind.LINE);
        } finally {
            if (close != null && mode != VimMode.INSERT) {
                endChangeIfNotInserting(close);
            }
        }
    }

    /** The range from {@code caret} to a motion's target, with Vim's rules for exclusive motions that end a line. */
    private static VimRange rangeOf(VimBuffer b, int caret, Target t) {
        int s = Math.min(caret, t.offset());
        int e = Math.max(caret, t.offset());
        if (t.type() == Target.Type.LINE) {
            return VimRange.lines(b.lineOf(s), b.lineOf(e));
        }
        if (t.type() == Target.Type.INCLUSIVE) {
            int line = b.lineOf(e);
            if (e < b.lineEnd(line)) {
                e++;
            }
            return VimRange.chars(s, e);
        }
        int sLine = b.lineOf(s);
        int eLine = b.lineOf(e);
        if (eLine > sLine && e == b.lineStart(eLine)) {
            // An exclusive motion that ends at a line's start stops at the end of the line before it, and from
            // within the indentation it is linewise (d} from a line's start deletes whole lines).
            int endLine = eLine - 1;
            if (b.text(b.lineStart(sLine), s).isBlank()) {
                return VimRange.lines(sLine, endLine);
            }
            return VimRange.chars(s, b.lineEnd(endLine));
        }
        return VimRange.chars(s, e);
    }

    private @Nullable VimRange textObject(VimHost host, String name, int count, int caret) {
        VimBuffer b = host.buffer();
        boolean around = name.charAt(0) == 'a';
        String obj = name.substring(1);
        return switch (obj) {
            case "w" -> TextObjects.word(b, caret, count, false, around);
            case "W" -> TextObjects.word(b, caret, count, true, around);
            case "s" -> TextObjects.sentence(b, caret, count, around);
            case "p" -> TextObjects.paragraph(b, caret, count, around);
            case "(", ")", "b" -> TextObjects.block(b, caret, count, '(', ')', around);
            case "[", "]" -> TextObjects.block(b, caret, count, '[', ']', around);
            case "{", "}", "B" -> TextObjects.block(b, caret, count, '{', '}', around);
            case "<", ">" -> TextObjects.block(b, caret, count, '<', '>', around);
            case "\"", "'", "`" -> TextObjects.quote(b, caret, obj.charAt(0), around);
            case "t" -> TextObjects.tag(b, caret, count, around);
            default -> null;
        };
    }

    /** Text an operator acts on, as a register stores it. */
    private static String textOf(VimBuffer b, VimRange r, int tabWidth) {
        return switch (r.kind()) {
            case CHAR -> b.text(r.start(), r.end());
            case LINE -> {
                StringBuilder out = new StringBuilder();
                for (int l = r.firstLine(); l <= r.lastLine(); l++) {
                    out.append(b.line(l)).append('\n');
                }
                yield out.toString();
            }
            case BLOCK -> {
                StringBuilder out = new StringBuilder();
                for (int l = r.firstLine(); l <= r.lastLine(); l++) {
                    int[] cols = blockCols(b, r, l, tabWidth);
                    if (l > r.firstLine()) {
                        out.append('\n');
                    }
                    out.append(b.line(l), cols[0], cols[1]);
                }
                yield out.toString();
            }
        };
    }

    /** The character columns {@code [from, to)} a block covers on {@code line}. */
    private static int[] blockCols(VimBuffer b, VimRange r, int line, int tabWidth) {
        String text = b.line(line);
        int from = Motions.colForDisplay(text, r.startCol(), tabWidth);
        int to = r.toEol() ? text.length() : Motions.colForDisplay(text, r.endCol() - 1, tabWidth) + 1;
        from = Math.min(from, text.length());
        to = Math.clamp(to, from, text.length());
        return new int[] {from, to};
    }

    /** The offsets {@code [start, end)} that delete whole lines {@code first}–{@code last}. */
    private static int[] lineSpan(VimBuffer b, int first, int last) {
        if (last < b.lineCount() - 1) {
            return new int[] {b.lineStart(first), b.lineStart(last + 1)};
        }
        if (first > 0) {
            return new int[] {b.lineEnd(first - 1), b.length()};
        }
        return new int[] {0, b.length()};
    }

    private void applyOperator(VimHost host, String op, VimRange r, char reg, int count, boolean doubled) {
        VimBuffer b = host.buffer();
        int tw = host.tabWidth();
        switch (op) {
            case "ys" -> surround(host, r, surroundSpec, false);
            case "y" -> {
                String text = textOf(b, r, tw);
                registers.yank(reg, text, r.kind());
                markChanged(host, r);
                int target = switch (r.kind()) {
                    case CHAR -> r.start();
                    case LINE -> {
                        // Vim's cursor goes to where the yank starts: the motion's target when it is on the first
                        // line (yk, ygg), the cursor when that is (yj, yy), else the first line's start (V…y, yip).
                        int from = yankFrom;
                        yankFrom = -1;
                        yield from >= 0 && b.lineOf(from) == r.firstLine() ? from : b.lineStart(r.firstLine());
                    }
                    case BLOCK -> b.lineStart(r.firstLine()) + blockCols(b, r, r.firstLine(), tw)[0];
                };
                host.setCaret(clampNormal(b, target));
                if (linesIn(text, r.kind()) >= 3) {
                    host.message("info.yanked", false, linesIn(text, r.kind()));
                }
            }
            case "d" -> {
                delete(host, r, reg);
                int target = switch (r.kind()) {
                    case CHAR -> r.start();
                    case LINE -> Motions.firstNonBlank(b, Math.min(r.firstLine(), b.lineCount() - 1));
                    case BLOCK ->
                        b.lineStart(r.firstLine())
                                + Math.min(
                                        Motions.colForDisplay(b.line(r.firstLine()), r.startCol(), tw),
                                        b.line(r.firstLine()).length());
                };
                host.setCaret(clampNormal(b, target));
                want(host, host.caret());
            }
            case "c" -> change(host, r, reg);
            case ">", "<" -> {
                int levels = (op.equals(">") ? 1 : -1) * (mode.visual() ? count : 1);
                int first = r.kind() == VimRange.Kind.CHAR ? b.lineOf(r.start()) : r.firstLine();
                int last = r.kind() == VimRange.Kind.CHAR ? b.lineOf(Math.max(r.start(), r.end() - 1)) : r.lastLine();
                replaceLines(b, first, last, line -> VimEdits.shift(line, levels, host.indentUnit(), tw));
                host.setCaret(clampNormal(b, Motions.firstNonBlank(b, first)));
                int shifted = last - first + 1;
                if (shifted >= 3) {
                    host.message("info.shifted", false, shifted);
                }
            }
            case "g~", "gu", "gU" -> {
                VimEdits.CaseOp caseOp = op.equals("gu")
                        ? VimEdits.CaseOp.LOWER
                        : op.equals("gU") ? VimEdits.CaseOp.UPPER : VimEdits.CaseOp.TOGGLE;
                changeCase(host, r, caseOp);
            }
            case "gc", "gq", "=" -> {
                int first = r.kind() == VimRange.Kind.CHAR ? b.lineOf(r.start()) : r.firstLine();
                int last = r.kind() == VimRange.Kind.CHAR ? b.lineOf(Math.max(r.start(), r.end() - 1)) : r.lastLine();
                String command = switch (op) {
                    case "gc" -> "edit.toggleComment";
                    case "gq" -> "edit.fillRegion";
                    default -> "edit.reindentLines"; // =: as typing the lines would indent them
                };
                host.setSelection(b.lineStart(first), b.lineEnd(last), b.lineEnd(last));
                if (!host.run(command)) {
                    host.message("error.notSupported", true, op);
                }
                host.setCaret(clampNormal(
                        b, Motions.firstNonBlank(b, Math.min(op.equals("gq") ? last : first, b.lineCount() - 1))));
            }
            default -> {}
        }
    }

    private static int linesIn(String text, VimRange.Kind kind) {
        if (kind == VimRange.Kind.CHAR) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                n++;
            }
        }
        return kind == VimRange.Kind.LINE ? n : n + 1;
    }

    private void markChanged(VimHost host, VimRange r) {
        VimBuffer b = host.buffer();
        if (r.kind() == VimRange.Kind.CHAR) {
            setMark(host, '[', r.start());
            setMark(host, ']', Math.max(r.start(), r.end() - 1));
        } else {
            setMark(host, '[', b.lineStart(r.firstLine()));
            setMark(host, ']', b.lineStart(r.lastLine()));
        }
    }

    private void delete(VimHost host, VimRange r, char reg) {
        VimBuffer b = host.buffer();
        int tw = host.tabWidth();
        String text = textOf(b, r, tw);
        registers.delete(reg, text, r.kind());
        switch (r.kind()) {
            case CHAR -> b.replace(r.start(), r.end(), "");
            case LINE -> {
                int[] span = lineSpan(b, r.firstLine(), r.lastLine());
                b.replace(span[0], span[1], "");
                int removed = r.lastLine() - r.firstLine() + 1;
                if (removed >= 3) {
                    host.message("info.fewerLines", false, removed);
                }
            }
            case BLOCK -> {
                for (int l = r.lastLine(); l >= r.firstLine(); l--) {
                    int[] cols = blockCols(b, r, l, tw);
                    int start = b.lineStart(l);
                    b.replace(start + cols[0], start + cols[1], "");
                }
            }
        }
        setMark(
                host,
                '.',
                r.kind() == VimRange.Kind.CHAR ? r.start() : b.lineStart(Math.min(r.firstLine(), b.lineCount() - 1)));
    }

    private void change(VimHost host, VimRange r, char reg) {
        VimBuffer b = host.buffer();
        int tw = host.tabWidth();
        switch (r.kind()) {
            case CHAR -> {
                delete(host, r, reg);
                enterInsert(host, r.start(), 1, InsertKind.PLAIN);
            }
            case LINE -> {
                registers.delete(reg, textOf(b, r, tw), VimRange.Kind.LINE);
                String indent = VimEdits.indentOf(b.line(r.firstLine()));
                int start = b.lineStart(r.firstLine());
                int end = b.lineEnd(r.lastLine());
                b.replace(start, end, indent);
                enterInsert(host, start + indent.length(), 1, InsertKind.PLAIN);
            }
            case BLOCK -> {
                delete(host, r, reg);
                enterBlockInsert(host, r, false);
            }
        }
    }

    private void changeCase(VimHost host, VimRange r, VimEdits.CaseOp op) {
        VimBuffer b = host.buffer();
        int tw = host.tabWidth();
        switch (r.kind()) {
            case CHAR -> {
                b.replace(r.start(), r.end(), VimEdits.changeCase(b.text(r.start(), r.end()), op));
                host.setCaret(clampNormal(b, r.start()));
            }
            case LINE -> {
                replaceLines(b, r.firstLine(), r.lastLine(), line -> VimEdits.changeCase(line, op));
                host.setCaret(b.lineStart(r.firstLine()));
            }
            case BLOCK -> {
                for (int l = r.firstLine(); l <= r.lastLine(); l++) {
                    int[] cols = blockCols(b, r, l, tw);
                    int start = b.lineStart(l);
                    b.replace(
                            start + cols[0],
                            start + cols[1],
                            VimEdits.changeCase(b.line(l).substring(cols[0], cols[1]), op));
                }
                host.setCaret(clampNormal(b, b.lineStart(r.firstLine()) + blockCols(b, r, r.firstLine(), tw)[0]));
            }
        }
    }

    /** Rewrites lines {@code first}–{@code last} in one replacement. */
    private static void replaceLines(VimBuffer b, int first, int last, java.util.function.UnaryOperator<String> f) {
        StringBuilder out = new StringBuilder();
        for (int l = first; l <= last; l++) {
            if (l > first) {
                out.append('\n');
            }
            out.append(f.apply(b.line(l)));
        }
        String replacement = out.toString();
        int start = b.lineStart(first);
        int end = b.lineEnd(last);
        if (!b.text(start, end).equals(replacement)) {
            b.replace(start, end, replacement);
        }
    }

    // --- actions ---------------------------------------------------------------------------------------------------

    private void runAction(VimHost host, Command cmd, List<String> keys) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        int count = cmd.count1();
        int line = b.lineOf(caret);
        String text = b.line(line);
        int col = caret - b.lineStart(line);
        String n = cmd.name();
        if (n.startsWith("<C-w>")) {
            String what = n.substring("<C-w>".length());
            if (what.startsWith("<C-") && what.length() == 5) {
                what = what.substring(3, 4); // <C-w><C-v> is <C-w>v
            }
            if (!host.window(what)) {
                host.message("error.notSupported", true, n);
            }
            return;
        }
        if (n.equals("ds") || n.equals("cs")) {
            if (editGuard(host)) {
                startChange(keys, cmd);
                List<String> spec = n.equals("cs") ? surroundSpec : null;
                String target = surroundTarget;
                withChange(host, () -> changeSurround(host, target, spec));
            }
            return;
        }
        switch (n) {
            case "x", "<Del>" -> {
                if (text.isEmpty()) {
                    return;
                }
                operate(
                        host,
                        cmd,
                        keys,
                        "d",
                        VimRange.chars(caret, b.lineStart(line) + Scan.forward(text, col, count)));
            }
            case "X" -> {
                if (col == 0) {
                    return;
                }
                operate(host, cmd, keys, "d", VimRange.chars(b.lineStart(line) + Scan.back(text, col, count), caret));
            }
            case "s" ->
                operate(
                        host,
                        cmd,
                        keys,
                        "c",
                        VimRange.chars(caret, b.lineStart(line) + Scan.forward(text, col, count)));
            case "S" ->
                operate(host, cmd, keys, "c", VimRange.lines(line, Math.min(line + count - 1, b.lineCount() - 1)));
            case "C", "D" -> {
                int last = Math.min(line + count - 1, b.lineCount() - 1);
                operate(host, cmd, keys, n.equals("C") ? "c" : "d", VimRange.chars(caret, b.lineEnd(last)));
            }
            case "Y" ->
                operate(host, cmd, keys, "y", VimRange.lines(line, Math.min(line + count - 1, b.lineCount() - 1)));
            case "p", "P", "gp", "gP" -> {
                if (editGuard(host)) {
                    startChange(keys, cmd);
                    withChange(host, () -> put(host, cmd.register(), count, n.endsWith("p"), n.startsWith("g")));
                }
            }
            case "J", "gJ" -> {
                if (line >= b.lineCount() - 1 || !editGuard(host)) {
                    return;
                }
                startChange(keys, cmd);
                withChange(host, () -> join(host, line, Math.max(count, 2), n.equals("J")));
            }
            case "r" -> {
                if (text.codePointCount(Math.min(col, text.length()), text.length()) < count
                        || text.isEmpty()
                        || !editGuard(host)) {
                    return;
                }
                startChange(keys, cmd);
                withChange(host, () -> {
                    int start = b.lineStart(line) + col;
                    int end = b.lineStart(line) + Scan.forward(text, col, count); // whole characters, an emoji too
                    if (cmd.charArg() == '\n') {
                        b.replace(start, end, "\n");
                        host.setCaret(b.lineStart(line + 1));
                    } else {
                        String c = new String(Character.toChars(cmd.charArg()));
                        b.replace(start, end, c.repeat(count));
                        host.setCaret(start + (count - 1) * c.length());
                    }
                });
            }
            case "R" -> {
                if (editGuard(host)) {
                    startChange(keys, cmd);
                    replaced.clear();
                    enterInsert(host, caret, count, InsertKind.PLAIN);
                    mode = VimMode.REPLACE;
                }
            }
            case "~" -> {
                if (text.isEmpty() || !editGuard(host)) {
                    return;
                }
                startChange(keys, cmd);
                withChange(host, () -> {
                    int start = b.lineStart(line) + col;
                    int end = b.lineStart(line) + Scan.forward(text, col, count);
                    b.replace(start, end, VimEdits.changeCase(b.text(start, end), VimEdits.CaseOp.TOGGLE));
                    host.setCaret(clampNormal(b, end));
                });
            }
            case "u" -> {
                for (int i = 0; i < count; i++) {
                    host.run("edit.undo");
                }
                host.setCaret(clampNormal(b, host.caret()));
            }
            case "<C-r>" -> {
                for (int i = 0; i < count; i++) {
                    host.run("edit.redo");
                }
                host.setCaret(clampNormal(b, host.caret()));
            }
            case "." -> repeatLastChange(host, cmd);
            case "i", "a", "I", "A", "gi", "gI" -> {
                if (!editGuard(host)) {
                    return;
                }
                int at = switch (n) {
                    case "a" -> text.isEmpty() ? caret : caret + 1;
                    case "I" -> Motions.firstNonBlank(b, line);
                    case "gI" -> b.lineStart(line);
                    case "A" -> b.lineEnd(line);
                    case "gi" -> {
                        int[] pos = state.marks.get('^');
                        if (pos == null || pos[0] >= b.lineCount()) {
                            yield caret;
                        }
                        yield b.lineStart(pos[0])
                                + Math.min(pos[1], b.line(pos[0]).length());
                    }
                    default -> caret;
                };
                startChange(keys, cmd);
                enterInsert(host, at, count, InsertKind.PLAIN);
            }
            case "o", "O" -> {
                if (!editGuard(host)) {
                    return;
                }
                startChange(keys, cmd);
                openChange = host.beginChange();
                host.openLine(n.equals("o"));
                enterInsert(host, host.caret(), count, n.equals("o") ? InsertKind.OPEN_BELOW : InsertKind.OPEN_ABOVE);
            }
            case "v", "V", "<C-v>" -> enterVisual(host, n, caret);
            case "gv" -> reselectVisual(host);
            case "q" -> {
                if (recordingRegister != 0) {
                    stopRecording();
                } else if (Character.isLetterOrDigit(cmd.charArg()) || cmd.charArg() == '"') {
                    recordingRegister = (char) cmd.charArg();
                    macroKeys.clear();
                }
            }
            case "@" -> playMacro(host, (char) cmd.charArg(), count);
            case "m" -> {
                char c = (char) cmd.charArg();
                if (Character.isLetter(c) || c == '`' || c == '\'' || c == '[' || c == ']' || c == '<' || c == '>') {
                    setMark(host, c == '\'' ? '`' : c, caret);
                }
            }
            case ":" -> {
                startCommandLine(host, ':', null);
                if (cmd.hasCount()) {
                    cmdText.append(count == 1 ? "." : ".,.+" + (count - 1));
                }
            }
            case "zz", "z.", "zt", "z<CR>", "zb", "z-" -> {
                VimHost.Scroll where = switch (n) {
                    case "zt", "z<CR>" -> VimHost.Scroll.TOP;
                    case "zb", "z-" -> VimHost.Scroll.BOTTOM;
                    default -> VimHost.Scroll.CENTER;
                };
                int target = cmd.hasCount() ? Math.min(cmd.count() - 1, b.lineCount() - 1) : line;
                host.scrollTo(target, where);
                if (n.length() == 2 && n.charAt(1) != 'z' && n.charAt(1) != 't' && n.charAt(1) != 'b'
                        || cmd.hasCount()) {
                    host.setCaret(clampNormal(b, Motions.firstNonBlank(b, target)));
                }
            }
            case "zo", "zO" -> host.run("view.unfold");
            case "zc", "zC" -> host.run("view.fold");
            case "za", "zA" -> host.run("view.toggleFold");
            case "zR" -> host.run("view.unfoldAll");
            case "zM" -> host.run("view.foldAll");
            case "<C-d>", "<C-u>" -> {
                int half = Math.max(1, (host.lastVisibleLine() - host.firstVisibleLine()) / 2);
                int lines = cmd.hasCount() ? count : half;
                boolean down = n.equals("<C-d>");
                if (down ? line >= b.lineCount() - 1 : line == 0) {
                    return;
                }
                host.scrollBy(down ? lines : -lines);
                int target = Math.clamp(down ? line + lines : line - lines, 0, b.lineCount() - 1);
                host.setCaret(clampNormal(b, Motions.firstNonBlank(b, target)));
            }
            case "<C-f>", "<C-b>" -> {
                int page = Math.max(1, host.lastVisibleLine() - host.firstVisibleLine() - 1) * count;
                boolean down = n.equals("<C-f>");
                host.scrollBy(down ? page : -page);
                int target = Math.clamp(down ? line + page : line - page, 0, b.lineCount() - 1);
                host.setCaret(clampNormal(b, Motions.firstNonBlank(b, target)));
            }
            case "<C-e>", "<C-y>" -> host.scrollBy(n.equals("<C-e>") ? count : -count);
            case "<C-a>", "<C-x>" -> {
                if (!editGuard(host)) {
                    return;
                }
                Indenter.TabEdit edit = NumberAtCaret.change(text, col, col, n.equals("<C-a>") ? count : -count);
                if (edit == null) {
                    return;
                }
                startChange(keys, cmd);
                withChange(host, () -> {
                    int start = b.lineStart(line);
                    b.replace(start + edit.from(), start + edit.to(), edit.replacement());
                    host.setCaret(start + Math.max(edit.selEnd() - 1, edit.from()));
                });
            }
            case "<C-o>" -> {
                for (int i = 0; i < count; i++) {
                    host.run("nav.back");
                }
            }
            case "<C-i>", "<Tab>" -> {
                for (int i = 0; i < count; i++) {
                    host.run("nav.forward");
                }
            }
            case "gd", "gD" -> host.run("lsp.gotoDefinition");
            case "K", "gh" -> host.run("lsp.hover");
            case "gr" -> host.run("lsp.findReferences");
            case "gR" -> host.run("lsp.rename");
            case "gf" -> {
                String path = pathUnderCaret(text, col);
                if (path == null || !host.open(path)) {
                    host.message("error.noFileName", true);
                }
            }
            case "[d" -> host.run("lsp.previousProblem");
            case "]d" -> host.run("lsp.nextProblem");
            case "gt" -> host.run("buffer.next");
            case "gT" -> host.run("buffer.previous");
            case "ZZ" -> ExCommands.execute(this, host, "x");
            case "ZQ" -> ExCommands.execute(this, host, "q!");
            case "&" -> ExCommands.execute(this, host, "s");
            case "g&" -> ExCommands.execute(this, host, "%s//~/&");
            case "<C-g>" -> host.message("info.position", false, line + 1, b.lineCount(), col + 1);
            default -> {}
        }
    }

    /** An action that is an operator on a fixed range ({@code x} is {@code dl}). */
    private void operate(VimHost host, Command cmd, List<String> keys, String op, VimRange range) {
        if (!op.equals("y") && !editGuard(host)) {
            return;
        }
        if (!op.equals("y")) {
            startChange(keys, cmd);
        }
        Runnable close = op.equals("y") ? null : beginChange(host);
        try {
            applyOperator(host, op, range, cmd.register(), cmd.count1(), false);
        } finally {
            if (close != null) {
                endChangeIfNotInserting(close);
            }
        }
    }

    private boolean editGuard(VimHost host) {
        if (host.editable()) {
            return true;
        }
        host.message("error.readOnly", true);
        return false;
    }

    private void withChange(VimHost host, Runnable edit) {
        Runnable close = beginChange(host);
        try {
            edit.run();
        } finally {
            close.run();
        }
    }

    /** {@code g:} variables, as {@code :let} sets them. */
    private final Map<String, Object> variables = new HashMap<>();

    void setVariable(String name, Object value) {
        variables.put(name, value);
    }

    /** The count typed before the keys of a mapping ({@code v:count}): 0 without one. */
    private long typedCount() {
        long n = 0;
        for (String k : pending) {
            if (k.length() == 1 && Character.isDigit(k.charAt(0))) {
                n = Math.min(n * 10 + (k.charAt(0) - '0'), MAX_COUNT);
            } else if (!k.equals("\"") && n > 0) {
                break;
            }
        }
        return n;
    }

    /** What an {@code <expr>} mapping's expression reads here: the engine's state and {@code host}'s document. */
    VimExpr.Env exprEnv(VimHost host) {
        return new VimExpr.Env() {
            @Override
            public @Nullable Object variable(String name) {
                return switch (name) {
                    case "v:count" -> typedCount();
                    case "v:count1" -> Math.max(1, typedCount());
                    case "v:searchforward" -> lastSearchForward ? 1L : 0L;
                    case "v:register" -> {
                        int q = pending.indexOf("\"");
                        yield q >= 0 && q + 1 < pending.size() ? pending.get(q + 1) : "\"";
                    }
                    case "v:version" -> null;
                    default -> variables.get(name);
                };
            }

            @Override
            public @Nullable Object option(String name) {
                return switch (name) {
                    case "ignorecase", "ic" -> options.ignoreCase ? 1L : 0L;
                    case "smartcase", "scs" -> options.smartCase ? 1L : 0L;
                    case "hlsearch", "hls" -> options.hlsearch ? 1L : 0L;
                    case "incsearch", "is" -> options.incsearch ? 1L : 0L;
                    case "wrapscan", "ws" -> options.wrapscan ? 1L : 0L;
                    case "timeoutlen", "tm" -> (long) options.timeoutLen;
                    case "tabstop", "ts", "shiftwidth", "sw" -> (long) host.tabWidth();
                    default -> {
                        Boolean b = host.option(name);
                        yield b == null ? null : b ? 1L : 0L;
                    }
                };
            }

            @Override
            public @Nullable Object call(String name, List<Object> args) {
                VimBuffer b = host.buffer();
                int caret = Math.min(host.caret(), b.length());
                int line = b.lineOf(caret);
                String a = args.isEmpty() ? "" : VimExpr.asString(args.getFirst());
                return switch (name) {
                    case "mode" ->
                        switch (mode) {
                            case INSERT -> "i";
                            case REPLACE -> "R";
                            case VISUAL -> "v";
                            case VISUAL_LINE -> "V";
                            case VISUAL_BLOCK -> "\u0016";
                            case COMMAND_LINE -> "c";
                            default -> operatorPending() ? "no" : "n";
                        };
                    case "line" -> a.equals("$") ? (long) b.lineCount() : (long) line + 1;
                    case "col" ->
                        a.equals("$") ? (long) b.line(line).length() + 1 : (long) (caret - b.lineStart(line)) + 1;
                    case "getline" -> {
                        long n = a.equals(".") ? line + 1 : a.equals("$") ? b.lineCount() : VimExpr.asNumber(a);
                        yield n >= 1 && n <= b.lineCount() ? b.line((int) n - 1) : "";
                    }
                    case "getcmdtype" -> mode == VimMode.COMMAND_LINE ? String.valueOf(cmdKind) : "";
                    case "getcmdline" -> mode == VimMode.COMMAND_LINE ? cmdText.toString() : "";
                    case "getcmdpos" -> (long) (cmdText.length() - cmdTail) + 1;
                    case "pumvisible" -> 0L;
                    case "has" -> VimConfig.condition("has('" + a + "')") ? 1L : 0L;
                    case "exists" ->
                        a.startsWith("&")
                                ? (option(a.substring(1)) != null ? 1L : 0L)
                                : variables.containsKey(a.contains(":") ? a : "g:" + a) ? 1L : 0L;
                    case "expand" -> expand(host, a);
                    default -> VimExpr.builtin(name, args);
                };
            }
        };
    }

    /** {@code expand('%')}, {@code '%:p'}, {@code '%:t'}, {@code '%:h'}, {@code '%:e'}, {@code '%:r'}, {@code '<cword>'}. */
    private static String expand(VimHost host, String what) {
        if (what.equals("<cword>") || what.equals("<cWORD>")) {
            VimBuffer b = host.buffer();
            int line = b.lineOf(host.caret());
            String text = b.line(line);
            int col = Math.min(host.caret() - b.lineStart(line), Math.max(0, text.length() - 1));
            boolean big = what.equals("<cWORD>");
            int s0 = col;
            while (s0 > 0 && Scan.cls(text.charAt(s0 - 1), big) == 2 - (big ? 1 : 0)) {
                s0--;
            }
            int e0 = col;
            while (e0 < text.length() && Scan.cls(text.charAt(e0), big) == 2 - (big ? 1 : 0)) {
                e0++;
            }
            return text.substring(s0, e0);
        }
        if (!what.startsWith("%")) {
            return what;
        }
        String file = host.fileName();
        if (file == null) {
            return "";
        }
        java.nio.file.Path path = java.nio.file.Path.of(file);
        String out = file;
        for (String mod : what.substring(1).split(":")) {
            out = switch (mod) {
                case "p" -> path.toAbsolutePath().toString();
                case "t" ->
                    path.getFileName() == null ? out : path.getFileName().toString();
                case "h" -> path.getParent() == null ? "." : path.getParent().toString();
                case "e" -> {
                    int dot = out.lastIndexOf('.');
                    yield dot < 0 ? "" : out.substring(dot + 1);
                }
                case "r" -> {
                    int dot = out.lastIndexOf('.');
                    yield dot < 0 ? out : out.substring(0, dot);
                }
                default -> out;
            };
            path = java.nio.file.Path.of(out.isEmpty() ? "." : out);
        }
        return out;
    }

    /** Set when a command failed (no motion target, no match, an error): a macro being played stops. */
    private boolean beeped;

    /** Where a linewise yank leaves the cursor, as the operator found it (-1: the first line's start). */
    private int yankFrom = -1;

    /** {@code :s///c} asking about a match, or null. */
    private @Nullable SubstituteConfirm confirm;

    /** Non-zero while {@code :g} runs its command at each line: no question can be asked there. */
    int globalDepth;

    /** The replacement {@code :s///c} asks about ({@code replace with … ?}), or null when it asks nothing. */
    public @Nullable String confirmPrompt() {
        SubstituteConfirm c = confirm;
        return c == null ? null : c.replacement();
    }

    /** Starts {@code :s///c}'s questions; false when there is no match to ask about. */
    boolean startConfirm(VimHost host, SubstituteConfirm session) {
        if (!session.start(host)) {
            return false;
        }
        confirm = session;
        return true;
    }

    /** Opens an undo span, unless one is already open (a replay, an insert session). */
    private Runnable beginChange(VimHost host) {
        if (openChange != null) {
            return () -> {};
        }
        Runnable close = host.beginChange();
        openChange = close;
        return () -> {
            if (openChange == close) {
                openChange = null;
            }
            close.run();
        };
    }

    /** After an operator: an insert that it started keeps the span open until Escape. */
    private void endChangeIfNotInserting(Runnable close) {
        if (mode != VimMode.INSERT && mode != VimMode.REPLACE) {
            close.run();
        }
    }

    private void closeChange() {
        Runnable close = openChange;
        openChange = null;
        if (close != null) {
            close.run();
        }
    }

    // --- surround (vim-surround) ----------------------------------------------------------------------------------

    /**
     * The opening and closing text a surrounding key stands for: {@code (}, {@code [} and {@code {} pad with a
     * space, {@code ) b ] r } B > a} do not, a tag ({@code <em>} or {@code tem>}) closes with its name, and any other
     * punctuation surrounds with itself. Null for a key that names no surrounding.
     */
    static String @Nullable [] surroundPair(List<String> spec) {
        String c = spec.getFirst();
        if (c.equals("<") || c.equals("t")) {
            String tag = String.join("", spec.subList(1, spec.size() - 1)).strip();
            if (tag.isEmpty()) {
                return null;
            }
            String name = tag.split("\\s+")[0];
            return new String[] {"<" + tag + ">", "</" + name + ">"};
        }
        return switch (c) {
            case "(" -> new String[] {"( ", " )"};
            case ")", "b" -> new String[] {"(", ")"};
            case "[" -> new String[] {"[ ", " ]"};
            case "]", "r" -> new String[] {"[", "]"};
            case "{" -> new String[] {"{ ", " }"};
            case "}", "B" -> new String[] {"{", "}"};
            case ">", "a" -> new String[] {"<", ">"};
            default ->
                c.length() == 1 && !Character.isLetterOrDigit(c.charAt(0)) && !c.isBlank() ? new String[] {c, c} : null;
        };
    }

    /** {@code ys} and visual {@code S}: puts the surrounding around a range (around lines of their own for V). */
    private void surround(VimHost host, VimRange r, List<String> spec, boolean ownLines) {
        String[] pair = surroundPair(spec);
        if (pair == null) {
            host.message("error.badArgument", true, VimKeys.render(spec));
            return;
        }
        VimBuffer b = host.buffer();
        switch (r.kind()) {
            case CHAR -> {
                String inner = b.text(r.start(), r.end());
                b.replace(r.start(), r.end(), pair[0] + inner + pair[1]);
                host.setCaret(clampNormal(b, r.start()));
            }
            case LINE -> {
                int first = r.firstLine();
                int last = r.lastLine();
                if (ownLines) {
                    String indent = VimEdits.indentOf(b.line(first));
                    int start = b.lineStart(first);
                    int end = b.lineEnd(last);
                    String body = b.text(start, end);
                    b.replace(start, end, indent + pair[0].strip() + "\n" + body + "\n" + indent + pair[1].strip());
                    host.setCaret(clampNormal(b, start + indent.length()));
                } else {
                    int start = Motions.firstNonBlank(b, first);
                    int end = b.lineEnd(last);
                    while (end > start && (b.charAt(end - 1) == ' ' || b.charAt(end - 1) == '\t')) {
                        end--;
                    }
                    String inner = b.text(start, end);
                    b.replace(start, end, pair[0] + inner + pair[1]);
                    host.setCaret(clampNormal(b, start));
                }
            }
            case BLOCK -> {
                int tw = host.tabWidth();
                for (int l = r.lastLine(); l >= r.firstLine(); l--) {
                    int[] cols = blockCols(b, r, l, tw);
                    int start = b.lineStart(l);
                    String inner = b.line(l).substring(cols[0], cols[1]);
                    b.replace(start + cols[0], start + cols[1], pair[0] + inner + pair[1]);
                }
                host.setCaret(clampNormal(b, b.lineStart(r.firstLine()) + blockCols(b, r, r.firstLine(), tw)[0]));
            }
        }
    }

    /**
     * {@code ds} ({@code spec} null) and {@code cs}: finds the surrounding {@code target} names around the caret and
     * takes it away or puts {@code spec}'s in its place. An opening bracket as the target also takes the blanks just
     * inside it ({@code ds(} on {@code ( a )} leaves {@code a}).
     */
    private void changeSurround(VimHost host, String target, @Nullable List<String> spec) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        String[] pair = spec == null ? new String[] {"", ""} : surroundPair(spec);
        if (pair == null) {
            host.message("error.badArgument", true, spec == null ? "" : VimKeys.render(spec));
            return;
        }
        int outerStart;
        int outerEnd;
        int innerStart;
        int innerEnd;
        boolean trim = false;
        switch (target) {
            case "(", ")", "b", "[", "]", "r", "{", "}", "B", "<", ">", "a" -> {
                char open = switch (target) {
                    case "(", ")", "b" -> '(';
                    case "[", "]", "r" -> '[';
                    case "{", "}", "B" -> '{';
                    default -> '<';
                };
                char close = open == '(' ? ')' : open == '[' ? ']' : open == '{' ? '}' : '>';
                VimRange around = TextObjects.block(b, caret, 1, open, close, true);
                if (around == null) {
                    return;
                }
                outerStart = around.start();
                outerEnd = around.end();
                innerStart = outerStart + 1;
                innerEnd = outerEnd - 1;
                trim = target.equals("(") || target.equals("[") || target.equals("{");
            }
            case "t" -> {
                VimRange around = TextObjects.tag(b, caret, 1, true);
                VimRange inside = TextObjects.tag(b, caret, 1, false);
                if (around == null || inside == null) {
                    return;
                }
                outerStart = around.start();
                outerEnd = around.end();
                innerStart = inside.start();
                innerEnd = inside.end();
            }
            default -> {
                if (target.length() != 1 || Character.isLetterOrDigit(target.charAt(0))) {
                    return;
                }
                char q = target.charAt(0);
                VimRange inside =
                        "\"'`".indexOf(q) >= 0 ? TextObjects.quote(b, caret, q, false) : sameCharPair(b, caret, q);
                if (inside == null) {
                    return;
                }
                innerStart = inside.start();
                innerEnd = inside.end();
                outerStart = innerStart - 1;
                outerEnd = innerEnd + 1;
            }
        }
        String inner = b.text(innerStart, innerEnd);
        if (trim) {
            inner = inner.strip();
        }
        b.replace(outerStart, outerEnd, pair[0] + inner + pair[1]);
        host.setCaret(clampNormal(b, outerStart));
    }

    /** The text between the nearest {@code q} at or before the caret and the next one after it, on its line. */
    private static @Nullable VimRange sameCharPair(VimBuffer b, int caret, char q) {
        int line = b.lineOf(caret);
        String text = b.line(line);
        int col = caret - b.lineStart(line);
        int open = text.lastIndexOf(q, col);
        if (open < 0) {
            return null;
        }
        int close = text.indexOf(q, open + 1);
        if (close < 0) {
            return null;
        }
        return VimRange.chars(b.lineStart(line) + open + 1, b.lineStart(line) + close);
    }

    // --- put and join ----------------------------------------------------------------------------------------------

    private void put(VimHost host, char reg, int count, boolean after, boolean cursorAfter) {
        VimRegisters.Entry entry = registers.get(reg);
        if (entry == null) {
            host.message("error.registerEmpty", true, reg);
            return;
        }
        VimBuffer b = host.buffer();
        int caret = host.caret();
        int line = b.lineOf(caret);
        switch (entry.kind()) {
            case LINE -> {
                String text = entry.text().endsWith("\n") ? entry.text() : entry.text() + "\n";
                String all = text.repeat(count);
                int target;
                if (after && line == b.lineCount() - 1) {
                    int end = b.length();
                    b.replace(end, end, "\n" + all.substring(0, all.length() - 1));
                    target = line + 1;
                } else {
                    int at = after ? b.lineStart(line + 1) : b.lineStart(line);
                    b.replace(at, at, all);
                    target = after ? line + 1 : line;
                }
                int lines = linesIn(all, VimRange.Kind.LINE);
                setMark(host, '[', b.lineStart(target));
                setMark(host, ']', b.lineStart(Math.min(target + lines - 1, b.lineCount() - 1)));
                int caretLine = cursorAfter ? Math.min(target + lines, b.lineCount() - 1) : target;
                host.setCaret(
                        clampNormal(b, cursorAfter ? b.lineStart(caretLine) : Motions.firstNonBlank(b, caretLine)));
                if (lines >= 3) {
                    host.message("info.moreLines", false, lines);
                }
            }
            case CHAR -> {
                String all = entry.text().repeat(count);
                int at = after && !b.line(line).isEmpty()
                        ? b.lineStart(line) + Scan.forward(b.line(line), caret - b.lineStart(line), 1)
                        : caret;
                b.replace(at, at, all);
                setMark(host, '[', at);
                setMark(host, ']', at + all.length() - 1);
                // Text over lines puts the cursor on its first character, as Vim's p; within a line, on its last.
                host.setCaret(
                        cursorAfter
                                ? at + all.length()
                                : all.indexOf('\n') >= 0 ? at : clampNormal(b, at + all.length() - 1));
            }
            case BLOCK -> {
                String[] rows = entry.text().split("\n", -1);
                int tw = host.tabWidth();
                String first = b.line(line);
                int col = caret - b.lineStart(line);
                int display = Motions.displayCol(first, after && !first.isEmpty() ? col + 1 : col, tw);
                for (int i = 0; i < rows.length; i++) {
                    int l = line + i;
                    if (l >= b.lineCount()) {
                        b.replace(b.length(), b.length(), "\n");
                    }
                    String text = VimEdits.padTo(b.line(l), display, tw);
                    int c = Motions.colForDisplay(text, display, tw);
                    String row = rows[i].repeat(count);
                    String updated = text.substring(0, c) + row + text.substring(c);
                    b.replace(b.lineStart(l), b.lineEnd(l), updated);
                }
                int c = Motions.colForDisplay(b.line(line), display, tw);
                host.setCaret(b.lineStart(line) + c);
            }
        }
    }

    private void join(VimHost host, int line, int count, boolean spaces) {
        VimBuffer b = host.buffer();
        int joins = Math.min(count - 1, b.lineCount() - 1 - line);
        int caretCol = 0;
        String joined = b.line(line);
        for (int i = 1; i <= joins; i++) {
            String[] r = VimEdits.join(joined, b.line(line + i), spaces);
            joined = r[0];
            caretCol = Integer.parseInt(r[1]);
        }
        int start = b.lineStart(line);
        b.replace(start, b.lineEnd(line + joins), joined);
        host.setCaret(clampNormal(b, start + caretCol));
    }

    // --- insert mode -----------------------------------------------------------------------------------------------

    private void enterInsert(VimHost host, int offset, int count, InsertKind kind) {
        if (openChange == null) {
            openChange = host.beginChange();
        }
        host.setCaret(offset);
        mode = VimMode.INSERT;
        insertCount = count;
        insertKind = kind;
        insertKeys.clear();
        oneShotNormal = false;
        blockInsertLines = 0;
        insertStart = offset;
    }

    /** Visual block {@code I}, {@code A} and {@code c}: a caret on every line of the block, typing on them all. */
    private void enterBlockInsert(VimHost host, VimRange r, boolean append) {
        VimBuffer b = host.buffer();
        int tw = host.tabWidth();
        int display = append ? (r.toEol() ? Integer.MAX_VALUE : r.endCol()) : r.startCol();
        List<Integer> offsets = new ArrayList<>();
        for (int l = r.firstLine(); l <= r.lastLine(); l++) {
            String text = b.line(l);
            if (display == Integer.MAX_VALUE) {
                offsets.add(b.lineEnd(l));
                continue;
            }
            if (Motions.displayCol(text, text.length(), tw) < display) {
                if (!append) {
                    continue; // I skips lines too short to reach the block, as Vim does
                }
                b.replace(
                        b.lineEnd(l), b.lineEnd(l), " ".repeat(display - Motions.displayCol(text, text.length(), tw)));
                text = b.line(l);
            }
            offsets.add(b.lineStart(l) + Motions.colForDisplay(text, display, tw));
        }
        if (offsets.isEmpty()) {
            return;
        }
        enterInsert(host, offsets.getFirst(), 1, InsertKind.PLAIN);
        blockInsertLines = offsets.size();
        blockInsertStart = b.lineStart(r.firstLine())
                + Math.min(
                        Motions.colForDisplay(b.line(r.firstLine()), r.startCol(), tw),
                        b.line(r.firstLine()).length());
        if (offsets.size() > 1) {
            host.setCarets(offsets.stream().mapToInt(Integer::intValue).toArray());
        }
    }

    private boolean insertKey(VimHost host, String key) {
        VimBuffer b = host.buffer();
        if (insertAwaitingRegister) {
            insertAwaitingRegister = false;
            int c = VimKeys.charOf(key);
            if (c > 0) {
                VimRegisters.Entry entry = registers.get((char) c);
                if (entry != null) {
                    insertText(host, entry.text());
                }
            }
            return true;
        }
        switch (key) {
            case VimKeys.ESC -> {
                leaveInsert(host);
                return true;
            }
            case "<C-o>" -> {
                if (mode == VimMode.REPLACE) {
                    return true;
                }
                oneShotNormal = true;
                mode = VimMode.NORMAL;
                return true;
            }
            case "<C-r>" -> {
                insertAwaitingRegister = true;
                return true;
            }
            case "<C-w>", "<C-u>" -> {
                int caret = host.caret();
                int line = b.lineOf(caret);
                int start = b.lineStart(line);
                if (caret == start) {
                    if (line == 0) {
                        return true;
                    }
                    b.replace(caret - 1, caret, "");
                    host.setCaret(caret - 1);
                    recordKey(key);
                    return true;
                }
                int to;
                if (key.equals("<C-u>")) {
                    int nonBlank = Motions.firstNonBlank(b, line);
                    to = caret > nonBlank ? nonBlank : start;
                } else {
                    Scan s = new Scan(b, caret);
                    s.dec();
                    while (s.col > 0 && s.cls(false) == 0) {
                        s.dec();
                    }
                    int cls = s.cls(false);
                    while (s.col > 0 && Scan.cls(s.text.charAt(s.col - 1), false) == cls && cls != 0) {
                        s.dec();
                    }
                    to = s.offset();
                }
                if (caret > insertStart && to < insertStart && insertStart >= start) {
                    to = insertStart; // stop once where typing began, as with backspace=start
                }
                b.replace(to, caret, "");
                host.setCaret(to);
                recordKey(key);
                return true;
            }
            case "<C-t>", "<C-d>" -> {
                int caret = host.caret();
                int line = b.lineOf(caret);
                String before = b.line(line);
                String after = VimEdits.shift(
                        before.isBlank() && key.equals("<C-t>") ? before + "x" : before,
                        key.equals("<C-t>") ? 1 : -1,
                        host.indentUnit(),
                        host.tabWidth());
                if (before.isBlank() && key.equals("<C-t>")) {
                    after = after.substring(0, after.length() - 1);
                }
                b.replace(b.lineStart(line), b.lineEnd(line), after);
                host.setCaret(Math.max(b.lineStart(line), caret + after.length() - before.length()));
                recordKey(key);
                return true;
            }
            default -> {}
        }
        if (mode == VimMode.REPLACE && (VimKeys.printable(key) || key.equals(VimKeys.BS))) {
            replaceKey(host, key);
            recordKey(key);
            return true;
        }
        if (!replaying && mapDepth == 0) {
            return false; // the editor types it
        }
        // Replaying: the engine types.
        recordKey(key);
        typeKey(host, key);
        return true;
    }

    private void recordKey(String key) {
        if (insertKeys.size() < MAX_INSERT_KEYS) {
            insertKeys.add(key);
            List<String> change = changeKeys;
            if (change != null) {
                change.add(key);
            }
        }
    }

    private void replaceKey(VimHost host, String key) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        if (key.equals(VimKeys.BS)) {
            if (replaced.isEmpty()) {
                if (caret > 0) {
                    host.setCaret(caret - 1);
                }
                return;
            }
            int[] last = replaced.removeLast();
            if (last[1] < 0) {
                b.replace(last[0], last[0] + last[2], "");
            } else {
                b.replace(last[0], last[0] + last[2], new String(Character.toChars(last[1])));
            }
            host.setCaret(last[0]);
            return;
        }
        int line = b.lineOf(caret);
        if (caret < b.lineEnd(line)) {
            String text = b.line(line);
            int col = caret - b.lineStart(line);
            int cp = text.codePointAt(col); // a whole character goes, an emoji's two halves together
            replaced.add(new int[] {caret, cp, key.length()});
            b.replace(caret, caret + Character.charCount(cp), key);
        } else {
            replaced.add(new int[] {caret, -1, key.length()});
            b.replace(caret, caret, key);
        }
        host.setCaret(caret + key.length());
    }

    /** Types one key the way insert mode would, for a replay. */
    private void typeKey(VimHost host, String key) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        switch (key) {
            case VimKeys.CR, "<C-j>", "<C-m>" -> {
                String indent = VimEdits.indentOf(b.line(b.lineOf(caret)));
                b.replace(caret, caret, "\n" + indent);
                host.setCaret(caret + 1 + indent.length());
            }
            case VimKeys.BS, "<C-h>" -> {
                if (caret > 0) {
                    b.replace(caret - 1, caret, "");
                    host.setCaret(caret - 1);
                }
            }
            case VimKeys.DEL -> {
                if (caret < b.length()) {
                    b.replace(caret, caret + 1, "");
                }
            }
            case VimKeys.TAB -> insertText(host, host.indentUnit());
            case VimKeys.LEFT -> host.setCaret(Math.max(0, caret - 1));
            case VimKeys.RIGHT -> host.setCaret(Math.min(b.length(), caret + 1));
            default -> {
                if (VimKeys.printable(key)) {
                    insertText(host, key);
                }
            }
        }
    }

    private void insertText(VimHost host, String text) {
        VimBuffer b = host.buffer();
        int caret = host.caret();
        b.replace(caret, caret, text);
        host.setCaret(caret + text.length());
    }

    private void leaveInsert(VimHost host) {
        insertMapPending.clear();
        VimBuffer b = host.buffer();
        List<String> typed = List.copyOf(insertKeys);
        boolean wasReplaying = replaying;
        replaying = true;
        try {
            for (int n = 1; n < insertCount; n++) {
                if (insertKind != InsertKind.PLAIN) {
                    host.openLine(insertKind == InsertKind.OPEN_BELOW);
                }
                for (String k : typed) {
                    if (mode == VimMode.REPLACE) {
                        replaceKey(host, k);
                    } else {
                        typeKey(host, k);
                    }
                }
            }
        } finally {
            replaying = wasReplaying;
        }
        StringBuilder text = new StringBuilder();
        for (String k : typed) {
            if (VimKeys.printable(k)) {
                text.append(k);
            } else if (k.equals(VimKeys.CR)) {
                text.append('\n');
            }
        }
        registers.setSpecial('.', text.toString());
        mode = VimMode.NORMAL;
        int caret = host.caret();
        setMark(host, '^', caret);
        setMark(host, '.', caret);
        boolean block = blockInsertLines > 0;
        if (blockInsertLines > 1) {
            host.run("edit.collapseCarets");
            caret = host.caret();
        }
        blockInsertLines = 0;
        int line = b.lineOf(caret);
        int lineStart = b.lineStart(line);
        int target = block ? blockInsertStart : lineStart + Scan.back(b.line(line), caret - lineStart, 1);
        host.setCaret(clampNormal(b, target));
        want(host, host.caret());
        closeChange();
        if (changeKeys != null) {
            changeKeys.add(VimKeys.ESC);
            finishChange();
        }
        insertKeys.clear();
        replaced.clear();
    }

    // --- dot repeat ------------------------------------------------------------------------------------------------

    /** Starts recording a change for {@code .}: its keys without the leading count, which is kept apart. */
    private void startChange(List<String> keys, Command cmd) {
        if (replaying && macroDepth == 0) {
            return; // a . replay does not record itself
        }
        // The keys without any count (before the register, after it, after the operator), and the whole count apart:
        // a count on . replaces it, as in Vim (d3w then 2. deletes two words, not six).
        List<String> rest = new ArrayList<>();
        int i = skipDigits(keys, 0);
        if (i + 1 < keys.size() && keys.get(i).equals("\"")) {
            rest.add(keys.get(i));
            rest.add(keys.get(i + 1));
            i += 2;
        }
        i = skipDigits(keys, i);
        int opLength = i < keys.size() && keys.get(i).equals("g") && i + 1 < keys.size() ? 2 : 1;
        String op = i < keys.size() ? String.join("", keys.subList(i, Math.min(keys.size(), i + opLength))) : "";
        if (OPERATORS.contains(op) && cmd.operator() != null) {
            rest.addAll(keys.subList(i, i + opLength));
            i = skipDigits(keys, i + opLength);
        }
        rest.addAll(keys.subList(i, keys.size()));
        changeKeys = rest;
        lastChangeCount = cmd.hasCount() ? cmd.count() : 0;
        finishPendingSoon = true; // finished after the command, or at Escape when it entered insert mode
    }

    /** The index after a count starting at {@code i} (none: {@code i}). */
    private static int skipDigits(List<String> keys, int i) {
        boolean started = false;
        while (i < keys.size() && digit(keys.get(i), started)) {
            started = true;
            i++;
        }
        return i;
    }

    private boolean finishPendingSoon;

    private void finishChange() {
        List<String> keys = changeKeys;
        if (keys != null) {
            lastChange = List.copyOf(keys);
        }
        changeKeys = null;
        finishPendingSoon = false;
    }

    private void repeatLastChange(VimHost host, Command cmd) {
        if (lastChange.isEmpty() || !editGuard(host)) {
            return;
        }
        List<String> keys = new ArrayList<>();
        int count = cmd.hasCount() ? cmd.count() : lastChangeCount;
        int i = 0;
        if (lastChange.getFirst().equals("\"")) {
            keys.add(lastChange.get(0));
            keys.add(lastChange.get(1));
            i = 2;
        }
        if (count > 0) {
            keys.addAll(VimKeys.parse(Integer.toString(count)));
        }
        keys.addAll(lastChange.subList(i, lastChange.size()));
        List<String> saved = lastChange;
        int savedCount = lastChangeCount;
        Runnable close = beginChange(host);
        try {
            feed(host, keys, false);
            if (mode == VimMode.INSERT || mode == VimMode.REPLACE) {
                leaveInsert(host);
            }
        } finally {
            close.run();
        }
        lastChange = saved;
        lastChangeCount = cmd.hasCount() ? cmd.count() : savedCount;
    }

    /** Called after each complete normal command: a change that did not enter insert mode is finished. */
    private void afterCommand() {
        if (finishPendingSoon && mode != VimMode.INSERT && mode != VimMode.REPLACE) {
            finishChange();
        }
    }

    // --- macros ----------------------------------------------------------------------------------------------------

    private void stopRecording() {
        char reg = recordingRegister;
        recordingRegister = 0;
        List<String> keys = new ArrayList<>(macroKeys);
        if (!keys.isEmpty() && keys.getLast().equals("q")) {
            keys.removeLast(); // the q that stopped it
        }
        registers.setMacro(reg, VimKeys.render(keys));
        macroKeys.clear();
    }

    private void playMacro(VimHost host, char reg, int count) {
        if (reg == '@') {
            reg = lastMacroRegister;
        }
        if (reg == ':') {
            List<String> commands = history.getOrDefault(':', List.of());
            String last = commands.isEmpty() ? null : commands.getLast();
            if (last != null) {
                for (int i = 0; i < count; i++) {
                    ExCommands.execute(this, host, last);
                }
            }
            return;
        }
        VimRegisters.Entry entry = registers.get(reg);
        if (entry == null || macroDepth > 20) {
            return;
        }
        lastMacroRegister = reg;
        List<String> keys = VimKeys.parse(entry.text());
        macroDepth++;
        Runnable close = beginChange(host);
        try {
            beeped = false;
            for (int i = 0; i < count && !beeped; i++) {
                feed(host, keys);
            }
        } finally {
            macroDepth--;
            if (mode != VimMode.INSERT && mode != VimMode.REPLACE) {
                close.run();
            }
        }
    }

    // --- visual mode -----------------------------------------------------------------------------------------------

    private void enterVisual(VimHost host, String how, int caret) {
        mode = switch (how) {
            case "V" -> VimMode.VISUAL_LINE;
            case "<C-v>" -> VimMode.VISUAL_BLOCK;
            default -> VimMode.VISUAL;
        };
        visualAnchor = caret;
        visualCaret = caret;
        blockToEol = false;
        showVisual(host);
    }

    private void reselectVisual(VimHost host) {
        VimMode last = state.lastVisualMode;
        if (last == null) {
            return;
        }
        VimBuffer b = host.buffer();
        int anchor = Math.min(state.lastVisualAnchor, b.length());
        int caret = Math.min(state.lastVisualCaret, b.length());
        if (mode.visual()) {
            VimMode m = mode;
            int a = visualAnchor;
            int c = visualCaret;
            mode = last;
            visualAnchor = anchor;
            visualCaret = caret;
            blockToEol = state.lastVisualToEol;
            rememberVisual(m, a, c);
        } else {
            mode = last;
            visualAnchor = anchor;
            visualCaret = caret;
            blockToEol = state.lastVisualToEol;
        }
        showVisual(host);
    }

    private void rememberVisual(VimMode m, int anchor, int caret) {
        state.lastVisualMode = m;
        state.lastVisualAnchor = anchor;
        state.lastVisualCaret = caret;
        state.lastVisualToEol = blockToEol;
    }

    private void showVisual(VimHost host) {
        VimBuffer b = host.buffer();
        int a = Math.min(visualAnchor, visualCaret);
        int z = Math.max(visualAnchor, visualCaret);
        switch (mode) {
            case VISUAL -> {
                int end = Math.min(z + 1, b.length());
                host.setSelection(a, end, visualCaret);
            }
            case VISUAL_LINE -> {
                int first = b.lineOf(a);
                int last = b.lineOf(z);
                int end = last + 1 < b.lineCount() ? b.lineStart(last + 1) : b.length();
                host.setSelection(b.lineStart(first), end, visualCaret);
            }
            case VISUAL_BLOCK -> {
                VimRange r = visualRange(host);
                List<int[]> ranges = new ArrayList<>();
                for (int l = r.firstLine(); l <= r.lastLine(); l++) {
                    int[] cols = blockCols(b, r, l, host.tabWidth());
                    int start = b.lineStart(l);
                    ranges.add(new int[] {start + cols[0], start + cols[1]});
                }
                host.setBlockSelection(ranges, visualCaret);
            }
            default -> {}
        }
    }

    /** The visual selection as an operator's range. */
    private VimRange visualRange(VimHost host) {
        VimBuffer b = host.buffer();
        int a = Math.min(visualAnchor, visualCaret);
        int z = Math.max(visualAnchor, visualCaret);
        return switch (mode) {
            case VISUAL_LINE -> VimRange.lines(b.lineOf(a), b.lineOf(z));
            case VISUAL_BLOCK -> {
                int tw = host.tabWidth();
                int ac = displayColAt(host, visualAnchor);
                int cc = displayColAt(host, visualCaret);
                yield VimRange.block(
                        b.lineOf(visualAnchor),
                        b.lineOf(visualCaret),
                        Math.min(ac, cc),
                        Math.max(ac, cc) + 1,
                        blockToEol);
            }
            default -> {
                int end = z + 1;
                if (end > b.length()) {
                    end = b.length();
                }
                yield VimRange.chars(a, end);
            }
        };
    }

    private void exitVisual(VimHost host, boolean keepCaret) {
        rememberVisual(mode, visualAnchor, visualCaret);
        mode = VimMode.NORMAL;
        if (!keepCaret) {
            host.setCaret(clampNormal(host.buffer(), visualCaret));
        }
    }

    private void runVisual(VimHost host, Command cmd, List<String> keys) {
        VimBuffer b = host.buffer();
        String n = cmd.name();
        if (cmd.kind() == Command.Kind.MOTION) {
            Target t = motion(host, cmd, false);
            if (t == null) {
                beeped = true;
                return;
            }
            if (t.jump()) {
                setMark(host, '`', visualCaret);
            }
            visualCaret = Math.min(t.offset(), b.length());
            if (mode == VimMode.VISUAL_BLOCK) {
                blockToEol = n.equals("$");
            }
            if (!t.keepWant()) {
                want(host, visualCaret);
            }
            wantAt = visualCaret;
            showVisual(host);
            return;
        }
        if (cmd.kind() == Command.Kind.OBJECT) {
            VimRange r = textObject(host, n, cmd.count1(), visualCaret);
            if (r == null) {
                return;
            }
            if (r.linewise()) {
                mode = VimMode.VISUAL_LINE;
                if (visualAnchor == visualCaret) {
                    visualAnchor = b.lineStart(r.firstLine());
                }
                visualCaret = b.lineStart(r.lastLine());
            } else if (r.end() > r.start()) {
                if (visualAnchor == visualCaret || visualAnchor > r.start()) {
                    visualAnchor = Math.min(visualAnchor, r.start());
                }
                visualCaret = r.end() - 1;
            }
            showVisual(host);
            return;
        }
        VimRange range = visualRange(host);
        char reg = cmd.register();
        int count = cmd.count1();
        VimMode was = mode;
        if (n.equals("vS")) {
            List<String> spec = surroundSpec;
            boolean lines = was == VimMode.VISUAL_LINE;
            visualChange(host, keys, cmd, () -> surround(host, range, spec, lines));
            return;
        }
        switch (n) {
            case "<Esc>", "<C-c>" -> exitVisual(host, false);
            case "v", "V", "<C-v>" -> {
                VimMode wanted =
                        n.equals("v") ? VimMode.VISUAL : n.equals("V") ? VimMode.VISUAL_LINE : VimMode.VISUAL_BLOCK;
                if (wanted == mode) {
                    exitVisual(host, false);
                } else {
                    mode = wanted;
                    showVisual(host);
                }
            }
            case "o", "O" -> {
                int t = visualAnchor;
                visualAnchor = visualCaret;
                visualCaret = t;
                showVisual(host);
            }
            case "gv" -> reselectVisual(host);
            case "y", "Y" -> {
                yankFrom = visualCaret; // the cursor stays when it is on the first line (Vk), as Vim's
                exitVisual(host, true);
                VimRange r = n.equals("Y") && was != VimMode.VISUAL_BLOCK ? asLines(b, range) : range;
                applyOperator(host, "y", r, reg, count, false);
            }
            case "d", "x", "<Del>", "D", "X" ->
                visualChange(host, keys, cmd, () -> {
                    VimRange r =
                            (n.equals("D") || n.equals("X")) && was != VimMode.VISUAL_BLOCK ? asLines(b, range) : range;
                    if (n.equals("D") && was == VimMode.VISUAL_BLOCK) {
                        r = VimRange.block(range.firstLine(), range.lastLine(), range.startCol(), range.endCol(), true);
                    }
                    applyOperator(host, "d", r, reg, count, false);
                });
            case "c", "s" -> visualChange(host, keys, cmd, () -> applyOperator(host, "c", range, reg, count, false));
            case "C", "S", "R" ->
                visualChange(host, keys, cmd, () -> {
                    VimRange r = n.equals("C") && was == VimMode.VISUAL_BLOCK
                            ? VimRange.block(
                                    range.firstLine(), range.lastLine(), range.startCol(), range.endCol(), true)
                            : asLines(b, range);
                    applyOperator(host, "c", r, reg, count, false);
                });
            case "I", "A" -> {
                if (!editGuard(host)) {
                    return;
                }
                exitVisual(host, true);
                startChange(keys, cmd);
                if (was == VimMode.VISUAL_BLOCK) {
                    enterBlockInsert(host, range, n.equals("A"));
                } else if (n.equals("I")) {
                    enterInsert(
                            host,
                            was == VimMode.VISUAL_LINE
                                    ? Motions.firstNonBlank(
                                            b,
                                            b.lineOf(
                                                    range.start() < 0 ? b.lineStart(range.firstLine()) : range.start()))
                                    : range.start(),
                            1,
                            InsertKind.PLAIN);
                } else {
                    int end = was == VimMode.VISUAL_LINE ? b.lineEnd(range.lastLine()) : range.end();
                    enterInsert(host, end, 1, InsertKind.PLAIN);
                }
            }
            case ">", "<", "=", "gc", "gq", "g~", "gu", "gU" ->
                visualChange(host, keys, cmd, () -> applyOperator(host, n, range, reg, count, false));
            case "~", "u", "U" ->
                visualChange(
                        host,
                        keys,
                        cmd,
                        () -> changeCase(
                                host,
                                range,
                                n.equals("u")
                                        ? VimEdits.CaseOp.LOWER
                                        : n.equals("U") ? VimEdits.CaseOp.UPPER : VimEdits.CaseOp.TOGGLE));
            case "J", "gJ" ->
                visualChange(host, keys, cmd, () -> {
                    int first = range.kind() == VimRange.Kind.CHAR ? b.lineOf(range.start()) : range.firstLine();
                    int last = range.kind() == VimRange.Kind.CHAR
                            ? b.lineOf(Math.max(range.start(), range.end() - 1))
                            : range.lastLine();
                    join(host, first, Math.max(2, last - first + 1), n.equals("J"));
                });
            case "r" ->
                visualChange(host, keys, cmd, () -> {
                    String c = new String(Character.toChars(cmd.charArg()));
                    switch (range.kind()) {
                        case CHAR -> {
                            StringBuilder out = new StringBuilder();
                            String t = b.text(range.start(), range.end());
                            for (int i = 0; i < t.length(); i++) {
                                out.append(t.charAt(i) == '\n' ? "\n" : c);
                            }
                            b.replace(range.start(), range.end(), out.toString());
                            host.setCaret(clampNormal(b, range.start()));
                        }
                        case LINE -> {
                            replaceLines(b, range.firstLine(), range.lastLine(), line -> c.repeat(line.length()));
                            host.setCaret(b.lineStart(range.firstLine()));
                        }
                        case BLOCK -> {
                            for (int l = range.firstLine(); l <= range.lastLine(); l++) {
                                int[] cols = blockCols(b, range, l, host.tabWidth());
                                int start = b.lineStart(l);
                                b.replace(start + cols[0], start + cols[1], c.repeat(cols[1] - cols[0]));
                            }
                            host.setCaret(b.lineStart(range.firstLine())
                                    + blockCols(b, range, range.firstLine(), host.tabWidth())[0]);
                        }
                    }
                });
            case "p", "P" ->
                visualChange(host, keys, cmd, () -> {
                    VimRegisters.Entry entry = registers.get(reg);
                    if (entry == null) {
                        host.message("error.registerEmpty", true, reg);
                        return;
                    }
                    String text = textOf(b, range, host.tabWidth());
                    switch (range.kind()) {
                        case CHAR -> {
                            b.replace(range.start(), range.end(), "");
                            host.setCaret(range.start());
                            if (entry.linewise()) {
                                String t = entry.text();
                                b.replace(range.start(), range.start(), "\n" + t);
                                host.setCaret(range.start() + 1);
                            } else {
                                b.replace(
                                        range.start(),
                                        range.start(),
                                        entry.text().repeat(count));
                                host.setCaret(clampNormal(
                                        b, range.start() + entry.text().length() * count - 1));
                            }
                        }
                        case LINE -> {
                            int[] span = lineSpan(b, range.firstLine(), range.lastLine());
                            String t = entry.text().endsWith("\n") ? entry.text() : entry.text() + "\n";
                            boolean lastLine = range.lastLine() == b.lineCount() - 1;
                            if (lastLine && range.firstLine() > 0) {
                                b.replace(span[0], span[1], "\n" + t.substring(0, t.length() - 1));
                            } else if (lastLine) {
                                b.replace(span[0], span[1], t.substring(0, t.length() - 1));
                            } else {
                                b.replace(span[0], span[1], t);
                            }
                            host.setCaret(clampNormal(
                                    b, Motions.firstNonBlank(b, Math.min(range.firstLine(), b.lineCount() - 1))));
                        }
                        case BLOCK -> {
                            delete(host, range, '_');
                            put(host, reg, count, false, false);
                        }
                    }
                    if (n.equals("p")) {
                        registers.delete('"', text, range.kind());
                    }
                });
            case ":" -> {
                exitVisual(host, true);
                startCommandLine(host, ':', null);
                cmdText.append("'<,'>");
            }
            case "<C-a>", "<C-x>", "g<C-a>", "g<C-x>" ->
                visualChange(host, keys, cmd, () -> {
                    int first = range.kind() == VimRange.Kind.CHAR ? b.lineOf(range.start()) : range.firstLine();
                    int last = range.kind() == VimRange.Kind.CHAR
                            ? b.lineOf(Math.max(range.start(), range.end() - 1))
                            : range.lastLine();
                    long step = n.endsWith("<C-a>") ? count : -count;
                    boolean progressive = n.startsWith("g");
                    for (int l = first, k = 1; l <= last; l++) {
                        String text = b.line(l);
                        Indenter.TabEdit edit =
                                NumberAtCaret.change(text, 0, text.length(), progressive ? step * k : step);
                        if (edit != null) {
                            int start = b.lineStart(l);
                            b.replace(start + edit.from(), start + edit.to(), edit.replacement());
                            k++;
                        }
                    }
                    host.setCaret(clampNormal(b, b.lineStart(first)));
                });
            case "zf" -> {
                exitVisual(host, true);
                host.setSelection(
                        Math.min(range.start() < 0 ? b.lineStart(range.firstLine()) : range.start(), b.length()),
                        range.end() < 0 ? b.lineEnd(range.lastLine()) : range.end(),
                        visualCaret);
                host.run("view.createFoldFromSelection");
                host.setCaret(clampNormal(b, host.caret()));
            }
            case "zo", "zc", "za" ->
                host.run(n.equals("zo") ? "view.unfold" : n.equals("zc") ? "view.fold" : "view.toggleFold");
            case "gd" -> {
                exitVisual(host, false);
                host.run("lsp.gotoDefinition");
            }
            case "K" -> host.run("lsp.hover");
            default -> {}
        }
    }

    private static VimRange asLines(VimBuffer b, VimRange r) {
        if (r.kind() == VimRange.Kind.LINE) {
            return r;
        }
        if (r.kind() == VimRange.Kind.BLOCK) {
            return VimRange.lines(r.firstLine(), r.lastLine());
        }
        return VimRange.lines(b.lineOf(r.start()), b.lineOf(Math.max(r.start(), r.end() - 1)));
    }

    /** A visual-mode edit: leaves visual mode, then edits as one undo step that {@code .} can repeat on as many lines. */
    private void visualChange(VimHost host, List<String> keys, Command cmd, Runnable edit) {
        if (!editGuard(host)) {
            return;
        }
        VimBuffer b = host.buffer();
        VimRange range = visualRange(host);
        exitVisual(host, true);
        if (!replaying || macroDepth > 0) {
            // Repeating a visual change acts on as many lines (or characters) from the caret.
            List<String> repeat = new ArrayList<>();
            int lines = range.kind() == VimRange.Kind.CHAR
                    ? b.lineOf(Math.max(range.start(), range.end() - 1)) - b.lineOf(range.start()) + 1
                    : range.lastLine() - range.firstLine() + 1;
            if (range.kind() == VimRange.Kind.LINE) {
                repeat.add("V");
            } else if (range.kind() == VimRange.Kind.BLOCK) {
                repeat.add("<C-v>");
            } else {
                repeat.add("v");
            }
            if (lines > 1) {
                repeat.addAll(VimKeys.parse((lines - 1) + "j"));
            }
            if (range.kind() == VimRange.Kind.CHAR && lines == 1 && range.end() - range.start() > 1) {
                repeat.addAll(VimKeys.parse((range.end() - range.start() - 1) + "l"));
            }
            repeat.addAll(keys);
            changeKeys = repeat;
            lastChangeCount = 0;
            finishPendingSoon = true;
        }
        Runnable close = beginChange(host);
        try {
            edit.run();
        } finally {
            endChangeIfNotInserting(close);
        }
    }

    // --- command line ----------------------------------------------------------------------------------------------

    private void startCommandLine(VimHost host, char kind, @Nullable List<String> pendingOperator) {
        cmdReturnMode = mode.visual() ? mode : VimMode.NORMAL;
        cmdKind = kind;
        cmdText.setLength(0);
        cmdTail = 0;
        cmdPendingOperator = pendingOperator == null ? null : List.copyOf(pendingOperator);
        historyIndex = -1;
        mode = VimMode.COMMAND_LINE;
    }

    private boolean commandLineKey(VimHost host, String key) {
        int at = cmdText.length() - cmdTail; // the caret
        if (cmdAwaitingRegister) {
            cmdAwaitingRegister = false;
            if (key.equals("<C-w>") || key.equals("<C-a>")) {
                // Ctrl-R Ctrl-W: the word under the cursor (Ctrl-A: the WORD), the :%s/<C-r><C-w>/… idiom
                String word = wordAt(host, key.equals("<C-a>"));
                cmdText.insert(at, word);
                incrementalSearch(host);
                return true;
            }
            int c = VimKeys.charOf(key);
            VimRegisters.Entry entry = c > 0 ? registers.get((char) c) : null;
            if (entry != null) {
                cmdText.insert(at, entry.text().replace("\n", "\r"));
            }
            return true;
        }
        switch (key) {
            case VimKeys.ESC, "<C-c>" -> cancelCommandLine(host);
            case VimKeys.CR, "<C-j>", "<C-m>" -> executeCommandLine(host);
            case VimKeys.BS, "<C-h>" -> {
                if (cmdText.isEmpty()) {
                    cancelCommandLine(host);
                } else if (at > 0) {
                    cmdText.deleteCharAt(at - 1);
                    incrementalSearch(host);
                }
            }
            case VimKeys.DEL -> {
                if (cmdTail > 0) {
                    cmdText.deleteCharAt(at); // the character under the caret
                    cmdTail--;
                } else if (at > 0) {
                    cmdText.deleteCharAt(at - 1); // at the end, the one before it, as Vim's
                }
                incrementalSearch(host);
            }
            case "<C-u>" -> cmdText.delete(0, at);
            case "<C-w>" -> {
                int from = at;
                while (from > 0 && cmdText.charAt(from - 1) == ' ') {
                    from--;
                }
                while (from > 0 && Scan.wordChar(cmdText.charAt(from - 1))) {
                    from--;
                }
                if (from == at && from > 0) {
                    from--;
                }
                cmdText.delete(from, at);
            }
            case "<C-r>" -> cmdAwaitingRegister = true;
            case VimKeys.LEFT -> cmdTail = Math.min(cmdText.length(), cmdTail + 1);
            case VimKeys.RIGHT -> cmdTail = Math.max(0, cmdTail - 1);
            case VimKeys.HOME, "<C-b>" -> cmdTail = cmdText.length();
            case VimKeys.END, "<C-e>" -> cmdTail = 0;
            case VimKeys.UP, VimKeys.DOWN, "<C-p>", "<C-n>" -> {
                List<String> h = history.getOrDefault(cmdKind == ':' ? ':' : '/', List.of());
                if (h.isEmpty()) {
                    return true;
                }
                boolean back = key.equals(VimKeys.UP) || key.equals("<C-p>");
                historyIndex = back
                        ? (historyIndex < 0 ? h.size() - 1 : Math.max(0, historyIndex - 1))
                        : (historyIndex < 0 ? -1 : historyIndex + 1);
                cmdText.setLength(0);
                cmdTail = 0;
                if (historyIndex >= 0 && historyIndex < h.size()) {
                    cmdText.append(h.get(historyIndex));
                } else {
                    historyIndex = -1;
                }
            }
            case VimKeys.TAB -> {
                if (cmdKind == ':') {
                    String done = ExCommands.complete(cmdText.toString());
                    if (done != null) {
                        cmdText.setLength(0);
                        cmdText.append(done);
                        cmdTail = 0;
                    }
                }
            }
            default -> {
                if (VimKeys.printable(key)) {
                    cmdText.insert(at, key);
                    incrementalSearch(host);
                }
            }
        }
        return true;
    }

    /** The word (or WORD) under the caret or after it on its line, as Vim's {@code <cword>}; empty when none. */
    private static String wordAt(VimHost host, boolean big) {
        VimBuffer b = host.buffer();
        int line = b.lineOf(host.caret());
        String text = b.line(line);
        int col = Math.min(host.caret() - b.lineStart(line), text.length());
        int want = big ? 1 : 2;
        int s0 = col;
        while (s0 < text.length() && Scan.cls(text.charAt(s0), big) != want) {
            s0++; // on blanks or another class: the next word on the line
        }
        if (s0 == col) {
            while (s0 > 0 && Scan.cls(text.charAt(s0 - 1), big) == want) {
                s0--;
            }
        }
        int e0 = s0;
        while (e0 < text.length() && Scan.cls(text.charAt(e0), big) == want) {
            e0++;
        }
        return text.substring(s0, e0);
    }

    private void incrementalSearch(VimHost host) {
        if (cmdKind == ':' || !options.incsearch) {
            return;
        }
        Pattern p = cmdText.isEmpty()
                ? null
                : VimPattern.compile(cmdText.toString(), options.ignoreCase, options.smartCase);
        host.highlight(p);
    }

    private void cancelCommandLine(VimHost host) {
        mode = VimMode.NORMAL;
        cmdText.setLength(0);
        cmdPendingOperator = null;
        if (cmdKind != ':') {
            host.highlight(
                    options.hlsearch && lastSearch != null && hlsearchOn
                            ? VimPattern.compile(lastSearch, options.ignoreCase, options.smartCase)
                            : null);
        }
        if (cmdReturnMode.visual()) {
            mode = cmdReturnMode;
            showVisual(host);
        }
    }

    /** False after {@code :noh} until the next search. */
    boolean hlsearchOn = true;

    private void executeCommandLine(VimHost host) {
        String text = cmdText.toString();
        char kind = cmdKind;
        List<String> pendingOp = cmdPendingOperator;
        VimMode returnTo = cmdReturnMode;
        cmdText.setLength(0);
        cmdPendingOperator = null;
        mode = returnTo.visual() && kind != ':' ? returnTo : VimMode.NORMAL;
        if (!text.isEmpty()) {
            List<String> h = history.computeIfAbsent(kind == ':' ? ':' : '/', k -> new ArrayList<>());
            h.remove(text);
            h.add(text);
            if (h.size() > 100) {
                h.removeFirst();
            }
        }
        if (kind == ':') {
            registers.setSpecial(':', text);
            ExCommands.execute(this, host, text);
            return;
        }
        // A search: an empty pattern repeats the last one. An offset follows a second / (or ?).
        String[] split = splitSearch(text, kind);
        String pattern = split[0].isEmpty() ? lastSearch : split[0];
        lastSearchOffset = split[1];
        if (pattern == null) {
            host.message("error.noPreviousPattern", true);
            return;
        }
        lastSearch = pattern;
        lastSearchForward = kind == '/';
        hlsearchOn = true;
        registers.setSpecial('/', pattern);
        if (pendingOp != null) {
            List<String> keys = new ArrayList<>(pendingOp);
            keys.add("n");
            boolean was = lastSearchForward;
            Object parsed = parse(keys, false);
            if (parsed instanceof Command cmd) {
                runOperator(host, cmd, keys);
            }
            lastSearchForward = was;
            return;
        }
        Target found = searchTarget(host, pattern, lastSearchForward, 1, false);
        Target t = found == null ? null : withOffset(host.buffer(), found, lastSearchOffset);
        if (t == null) {
            if (mode.visual()) {
                showVisual(host);
            }
            return;
        }
        if (mode.visual()) {
            visualCaret = t.offset();
            showVisual(host);
        } else {
            moveTo(host, t);
        }
    }

    // --- used by ExCommands ----------------------------------------------------------------------------------------

    int[] visualMarks(VimHost host) {
        int[] a = markPosition(host, '<');
        int[] z = markPosition(host, '>');
        return a == null || z == null ? new int[0] : new int[] {a[0], z[0]};
    }

    int @Nullable [] mark(VimHost host, char mark) {
        return markPosition(host, mark);
    }

    /** The marks set in this document, in order ({@code :marks}). */
    List<Character> markNames() {
        List<Character> names = new ArrayList<>(state.marks.keySet());
        names.sort(null);
        return names;
    }

    void markLine(VimHost host, char mark, int line) {
        setMark(host, mark, host.buffer().lineStart(line));
    }

    void markJump(VimHost host) {
        setMark(host, '`', host.caret());
    }

    /** A pattern {@code :g} or an address searched for becomes the last search, as in Vim. */
    void searched(String pattern) {
        lastSearch = pattern;
        hlsearchOn = true;
        registers.setSpecial('/', pattern);
    }

    void noHighlight(VimHost host) {
        hlsearchOn = false;
        host.highlight(null);
    }

    @Nullable
    String lastSearch() {
        return lastSearch;
    }

    void substituteMemory(String pattern, String replacement, String flags) {
        lastSubstitutePattern = pattern;
        lastSubstituteReplacement = replacement;
        lastSubstituteFlags = flags;
        lastSearch = pattern;
        hlsearchOn = true;
    }

    @Nullable
    String lastSubstitutePattern() {
        return lastSubstitutePattern;
    }

    @Nullable
    String lastSubstituteReplacement() {
        return lastSubstituteReplacement;
    }

    String lastSubstituteFlags() {
        return lastSubstituteFlags;
    }

    /** Runs an ex command's edit as one undo step. */
    void change(VimHost host, Runnable edit) {
        withChange(host, edit);
    }

    /** Sets the caret as normal mode does after an ex command. */
    void caretTo(VimHost host, int offset) {
        VimBuffer b = host.buffer();
        host.setCaret(clampNormal(b, offset));
        want(host, host.caret());
    }

    /** Runs keys as normal-mode commands ({@code :normal}), from normal mode. */
    void normal(VimHost host, List<String> keys) {
        feed(host, keys);
        if (mode == VimMode.INSERT || mode == VimMode.REPLACE) {
            leaveInsert(host);
        } else if (mode.visual()) {
            exitVisual(host, false);
        } else if (mode == VimMode.COMMAND_LINE) {
            cancelCommandLine(host);
        }
        pending.clear();
    }
}
