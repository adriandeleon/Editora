package com.editora.vim;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import com.editora.testkit.PropertyRuns;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * Randomized model-based test of a subset of Vim's normal mode on the engine ({@link VimEngine} over a string): random
 * documents and random sequences of {@code x}, {@code dd}, {@code yy}, {@code p}, {@code P}, {@code 0}, {@code $},
 * {@code h}, {@code l}, {@code j0}, {@code k0} and {@code gg}, each checked against a model of lines, a cursor and
 * the unnamed register, with the semantics of Vim 9 with {@code -u NONE} ({@code 'startofline'} on).
 *
 * <p>Each case prints its seed when it fails; replay it with {@code -Deditora.propertySeed=<seed>}, and run more
 * cases with {@code -Deditora.propertyCases=<n>} ({@link PropertyRuns}).
 */
class VimEditsPropertyTest {

    private static final int CASES = 300;
    private static final int OPS = 25;
    private static final String[] KEYS = {"x", "dd", "yy", "p", "P", "0", "$", "h", "l", "j0", "k0", "gg"};
    private static final String[] PIECES = {"a", "b", "cd", " ", "  ", "\t"};

    /** What the unnamed register holds: a deleted character, or a whole line. */
    private record Register(String text, boolean linewise) {}

    @Test
    void normalModeEditsMatchALineModel() {
        PropertyRuns.check("vim edits", CASES, r -> {
            String text = randomText(r);
            List<String> keys = new ArrayList<>();
            for (int i = 0; i < OPS; i++) {
                keys.add(KEYS[r.nextInt(KEYS.length)]);
            }
            return new PropertyRuns.Case<>(quote(text), keys, list -> run(text, list));
        });
    }

    private static @Nullable String run(String text, List<String> keys) {
        VimEngineTest.Run vim = VimEngineTest.run("|" + text, "");
        List<String> lines = new ArrayList<>(List.of(text.split("\n", -1)));
        int line = 0;
        int col = 0;
        Register register = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            String before = vim.host().marked();
            VimEngineTest.type(vim.engine(), vim.host(), key);
            String current = lines.get(line);
            switch (key) {
                case "x" -> {
                    if (!current.isEmpty()) {
                        register = new Register(current.substring(col, col + 1), false);
                        String rest = current.substring(0, col) + current.substring(col + 1);
                        lines.set(line, rest);
                        col = Math.min(col, Math.max(0, rest.length() - 1));
                    }
                }
                case "dd" -> {
                    register = new Register(current, true);
                    if (lines.size() == 1) {
                        lines.set(0, "");
                        col = 0;
                    } else {
                        lines.remove(line);
                        line = Math.min(line, lines.size() - 1);
                        col = firstNonBlank(lines.get(line));
                    }
                }
                case "yy" -> register = new Register(current, true);
                case "p", "P" -> {
                    if (register != null && register.linewise) {
                        line = key.equals("p") ? line + 1 : line;
                        lines.add(line, register.text);
                        col = firstNonBlank(register.text);
                    } else if (register != null) {
                        int at = key.equals("p") && !current.isEmpty() ? col + 1 : col;
                        lines.set(line, current.substring(0, at) + register.text + current.substring(at));
                        col = at + register.text.length() - 1;
                    }
                }
                case "0" -> col = 0;
                case "$" -> col = Math.max(0, current.length() - 1);
                case "h" -> col = Math.max(0, col - 1);
                case "l" -> col = Math.min(col + 1, Math.max(0, current.length() - 1));
                case "j0" -> {
                    line = Math.min(line + 1, lines.size() - 1);
                    col = 0;
                }
                case "k0" -> {
                    line = Math.max(line - 1, 0);
                    col = 0;
                }
                default -> { // gg
                    line = 0;
                    col = firstNonBlank(lines.get(0));
                }
            }
            String expected = marked(lines, line, col);
            String actual = vim.host().marked();
            if (!expected.equals(actual)) {
                return "op #" + i + " " + key + " on " + quote(before) + ": expected " + quote(expected) + ", got "
                        + quote(actual);
            }
        }
        return null;
    }

    /** Where {@code ^} puts the cursor: the first character that is not a blank, else the line's last character. */
    private static int firstNonBlank(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) != ' ' && line.charAt(i) != '\t') {
                return i;
            }
        }
        return Math.max(0, line.length() - 1);
    }

    private static String marked(List<String> lines, int line, int col) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < lines.size(); k++) {
            if (k > 0) {
                sb.append('\n');
            }
            String l = lines.get(k);
            sb.append(k == line ? l.substring(0, col) + "|" + l.substring(col) : l);
        }
        return sb.toString();
    }

    private static String randomText(SplittableRandom r) {
        int lines = 1 + r.nextInt(6);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            int pieces = r.nextInt(4);
            for (int k = 0; k < pieces; k++) {
                sb.append(PIECES[r.nextInt(PIECES.length)]);
            }
        }
        return sb.toString();
    }

    private static String quote(String s) {
        return '"' + s.replace("\n", "\\n").replace("\t", "\\t") + '"';
    }
}
