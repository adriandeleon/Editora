package com.editora.vim;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which Control chords Vim mode takes and which it leaves to Editora's keymap: IdeaVim's {@code sethandler}. Each
 * chord Vim knows has a default per mode group (normal, insert); the user's overrides win. Keys are Editora chord
 * tokens ({@code C-d}); an override's key is the group's letter and the token, {@code "n:C-d"} or {@code "i:C-w"}.
 * Pure.
 */
public final class VimCtrlKeys {

    /** A mode group a chord is settled for. */
    public enum Group {
        /** Normal, visual and operator-pending. */
        NORMAL('n'),
        /** Insert and replace. */
        INSERT('i');

        final char letter;

        Group(char letter) {
            this.letter = letter;
        }

        public String key(String token) {
            return letter + ":" + token;
        }
    }

    /** A chord Vim knows in a group, and whether Vim has it unless the user says otherwise. */
    public record Chord(Group group, String token, boolean vimByDefault) {}

    /**
     * The chords Vim mode can take, in the order Settings lists them. The defaults give Vim what its users reach for
     * without thinking (scrolling, redo, jumps, increment, block visual, and insert mode's word and line deletes),
     * and leave Editora the chords its keymaps rely on: the palette ({@code C-p}), copy ({@code C-c}), go to line and
     * Emacs's cancel ({@code C-g}), next match ({@code C-n}), replace ({@code C-h}), and window commands
     * ({@code C-w}: give it to Vim for its window commands).
     */
    public static final List<Chord> CHORDS = List.of(
            new Chord(Group.NORMAL, "C-r", true),
            new Chord(Group.NORMAL, "C-o", true),
            new Chord(Group.NORMAL, "C-i", true),
            new Chord(Group.NORMAL, "C-d", true),
            new Chord(Group.NORMAL, "C-u", true),
            new Chord(Group.NORMAL, "C-f", true),
            new Chord(Group.NORMAL, "C-b", true),
            new Chord(Group.NORMAL, "C-e", true),
            new Chord(Group.NORMAL, "C-y", true),
            new Chord(Group.NORMAL, "C-a", true),
            new Chord(Group.NORMAL, "C-x", true),
            new Chord(Group.NORMAL, "C-v", true),
            new Chord(Group.NORMAL, "C-[", true),
            new Chord(Group.NORMAL, "C-c", false),
            new Chord(Group.NORMAL, "C-g", false),
            new Chord(Group.NORMAL, "C-n", false),
            new Chord(Group.NORMAL, "C-p", false),
            new Chord(Group.NORMAL, "C-h", false),
            new Chord(Group.NORMAL, "C-j", false),
            new Chord(Group.NORMAL, "C-w", false),
            new Chord(Group.INSERT, "C-o", true),
            new Chord(Group.INSERT, "C-r", true),
            new Chord(Group.INSERT, "C-w", true),
            new Chord(Group.INSERT, "C-u", true),
            new Chord(Group.INSERT, "C-t", true),
            new Chord(Group.INSERT, "C-d", true),
            new Chord(Group.INSERT, "C-[", true),
            new Chord(Group.INSERT, "C-h", false),
            new Chord(Group.INSERT, "C-j", false));

    /** The keys the command line always reads (it is modal; nothing else is typed while it is open). */
    static final Set<String> COMMAND_LINE =
            Set.of("C-u", "C-w", "C-r", "C-h", "C-c", "C-[", "C-j", "C-m", "C-b", "C-e", "C-n", "C-p");

    private final Map<String, Boolean> owned = new LinkedHashMap<>();

    /** The table with {@code overrides} ({@code "n:C-d" → "vim" | "editora"}) applied; unknown entries are ignored. */
    public VimCtrlKeys(Map<String, String> overrides) {
        for (Chord c : CHORDS) {
            String value = overrides.get(c.group().key(c.token()));
            boolean vim = value == null ? c.vimByDefault() : "vim".equals(value);
            owned.put(c.group().key(c.token()), vim);
        }
    }

    /** Whether Vim takes {@code token} in {@code group}. A chord Vim does not know stays Editora's. */
    public boolean vimOwns(Group group, String token) {
        return owned.getOrDefault(group.key(token), Boolean.FALSE);
    }

    /** Whether the command line takes {@code token}. */
    public static boolean commandLineOwns(String token) {
        return COMMAND_LINE.contains(token);
    }

    /** The default for one chord, or null when Vim does not know it. */
    public static Boolean defaultFor(Group group, String token) {
        for (Chord c : CHORDS) {
            if (c.group() == group && c.token().equals(token)) {
                return c.vimByDefault();
            }
        }
        return Boolean.FALSE;
    }
}
