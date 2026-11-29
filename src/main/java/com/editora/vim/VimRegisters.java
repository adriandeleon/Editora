package com.editora.vim;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

/**
 * Vim's registers, shared by every window of a session as they are by every window of one Vim: the unnamed register
 * {@code "}, yank {@code 0}, deletes {@code 1}–{@code 9} and the small delete {@code -}, named {@code a}–{@code z}
 * ({@code A}–{@code Z} append), the black hole {@code _}, the read-only {@code .} {@code :} {@code /}, and the
 * clipboard {@code +} / {@code *}. With {@link #unnamedPlus}, the unnamed register is the clipboard.
 */
public final class VimRegisters {

    /** A register's contents: text and how it was taken (characters, whole lines, or a block). */
    public record Entry(String text, VimRange.Kind kind) {
        boolean linewise() {
            return kind == VimRange.Kind.LINE;
        }
    }

    private final Map<Character, Entry> registers = new HashMap<>();
    private Supplier<String> clipboardIn = () -> "";
    private Consumer<String> clipboardOut = text -> {};
    /** The kind of the text last put on the clipboard by a yank, so a linewise yank pastes back as lines. */
    private @Nullable Entry lastClipboard;

    private boolean unnamedPlus;

    /** Connects {@code +} and {@code *} to the system clipboard. */
    public void setClipboard(Supplier<String> in, Consumer<String> out) {
        this.clipboardIn = in;
        this.clipboardOut = out;
    }

    /** {@code set clipboard=unnamedplus}: yanks, deletes and puts use the system clipboard. */
    public void setUnnamedPlus(boolean on) {
        this.unnamedPlus = on;
    }

    public boolean unnamedPlus() {
        return unnamedPlus;
    }

    /** Whether {@code c} names a register at all. */
    static boolean valid(char c) {
        return Character.isLetterOrDigit(c) && c < 128 || "\"-_.:/+*".indexOf(c) >= 0;
    }

    /** Whether {@code c} is a register a yank or delete may write. */
    static boolean writable(char c) {
        return Character.isLetter(c) && c < 128 || "\"-_+*".indexOf(c) >= 0 || (c >= '0' && c <= '9');
    }

    /** The contents of register {@code c}, or null when it is empty. */
    public @Nullable Entry get(char c) {
        if (c == '"' && unnamedPlus) {
            c = '+';
        }
        if (c == '+' || c == '*') {
            String text = clipboardIn.get();
            if (text.isEmpty()) {
                return null;
            }
            Entry last = lastClipboard;
            if (last != null && last.text().equals(text)) {
                return last;
            }
            return new Entry(text, text.endsWith("\n") ? VimRange.Kind.LINE : VimRange.Kind.CHAR);
        }
        return registers.get(Character.toLowerCase(c));
    }

    /**
     * Stores a yank into register {@code reg} ({@code '"'} when none was named): the named register (or {@code 0})
     * and the unnamed one.
     */
    public void yank(char reg, String text, VimRange.Kind kind) {
        store(reg, new Entry(text, kind), true);
    }

    /**
     * Stores a delete: into the named register when there is one; otherwise a delete of whole lines (or spanning
     * lines) shifts {@code 1}–{@code 9}, and a smaller one goes to {@code -}. The unnamed register follows.
     */
    public void delete(char reg, String text, VimRange.Kind kind) {
        store(reg, new Entry(text, kind), false);
    }

    private void store(char reg, Entry entry, boolean yank) {
        if (reg == '_') {
            return;
        }
        if (reg == '+' || reg == '*' || (reg == '"' && unnamedPlus)) {
            lastClipboard = entry;
            clipboardOut.accept(entry.text());
            registers.put('"', entry);
            if (yank) {
                registers.put('0', entry);
            }
            return;
        }
        if (Character.isUpperCase(reg)) {
            char lower = Character.toLowerCase(reg);
            Entry old = registers.get(lower);
            if (old != null) {
                String joined = old.linewise() || entry.linewise()
                        ? withNewline(old.text()) + entry.text()
                        : old.text() + entry.text();
                entry = new Entry(joined, old.linewise() || entry.linewise() ? VimRange.Kind.LINE : entry.kind());
            }
            registers.put(lower, entry);
        } else if (reg != '"') {
            registers.put(reg, entry);
        } else if (yank) {
            registers.put('0', entry);
        } else if (entry.linewise() || entry.text().indexOf('\n') >= 0) {
            for (char c = '9'; c > '1'; c--) {
                Entry prev = registers.get((char) (c - 1));
                if (prev != null) {
                    registers.put(c, prev);
                }
            }
            registers.put('1', entry);
        } else {
            registers.put('-', entry);
        }
        registers.put('"', entry);
    }

    private static String withNewline(String text) {
        return text.endsWith("\n") ? text : text + "\n";
    }

    /** The registers that hold something, in the order {@code :registers} lists them. */
    public java.util.List<Map.Entry<Character, Entry>> list() {
        java.util.List<Map.Entry<Character, Entry>> out = new java.util.ArrayList<>();
        for (char c : "\"0123456789abcdefghijklmnopqrstuvwxyz-.:/".toCharArray()) {
            Entry e = registers.get(c);
            if (e != null && !e.text().isEmpty()) {
                out.add(Map.entry(c, e));
            }
        }
        Entry clip = get('+');
        if (clip != null) {
            out.add(Map.entry('+', clip));
        }
        return out;
    }

    /** Sets a read-only register the engine keeps: {@code .} (last insert), {@code :} (last command), {@code /}. */
    void setSpecial(char reg, String text) {
        registers.put(reg, new Entry(text, VimRange.Kind.CHAR));
    }

    /** Stores keys recorded by {@code q} into a named register. */
    void setMacro(char reg, String keys) {
        if (Character.isUpperCase(reg)) {
            Entry old = registers.get(Character.toLowerCase(reg));
            keys = (old == null ? "" : old.text()) + keys;
        }
        registers.put(Character.toLowerCase(reg), new Entry(keys, VimRange.Kind.CHAR));
    }
}
