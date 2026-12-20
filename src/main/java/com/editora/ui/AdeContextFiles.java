package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import com.editora.session.ContextTrail;

/**
 * What an objective's Context view says of the files it lists (C11): about how many tokens each is as it is now, and how
 * many values in it look like secrets. Only counts leave here, never a file's text. Off the FX thread.
 */
final class AdeContextFiles {

    /** Larger files are not searched for secrets. */
    static final long MAX_SEARCHED = 512 * 1024;

    /** The files agents take a project's rules from, as they are looked for in a session's folder. */
    private static final List<String> RULES = List.of(
            "AGENTS.md",
            "CLAUDE.md",
            "CLAUDE.local.md",
            ".claude/CLAUDE.md",
            "GEMINI.md",
            com.editora.agent.StandingInstructions.PROJECT_FILE);

    /** What marks a value the redactor hid. */
    private static final String HIDDEN = "[REDACTED:";

    /**
     * One file: {@code there} with {@code folder} false is a file; {@code tokens} -1 when it is not text; {@code secrets}
     * the values in it that look like secrets.
     */
    record Stat(boolean there, boolean folder, long tokens, int secrets) {
        static final Stat GONE = new Stat(false, false, -1, 0);
    }

    /** What {@link #read} found: each path asked for, and the rule files in the folder. */
    record Found(Map<String, Stat> stats, List<String> rules) {
        static final Found NONE = new Found(Map.of(), List.of());
    }

    private AdeContextFiles() {}

    /** Reads {@code paths}, under {@code folder} or absolute; {@code redact} hides what looks like a secret. */
    static Found read(Path folder, Collection<String> paths, UnaryOperator<String> redact) {
        Map<String, Stat> stats = new LinkedHashMap<>();
        for (String path : paths) {
            stats.put(path, stat(folder, path, redact));
        }
        return new Found(
                stats,
                RULES.stream()
                        .filter(r -> Files.isRegularFile(folder.resolve(r)))
                        .toList());
    }

    private static Stat stat(Path folder, String path, UnaryOperator<String> redact) {
        try {
            Path file = folder.resolve(path);
            if (Files.isDirectory(file)) {
                return new Stat(true, true, -1, 0);
            }
            if (!Files.isRegularFile(file)) {
                return Stat.GONE;
            }
            long size = Files.size(file);
            if (size > MAX_SEARCHED) {
                return new Stat(true, false, ContextTrail.tokens(size), 0);
            }
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            return text.indexOf('\0') >= 0
                    ? new Stat(true, false, -1, 0) // a picture, an archive: a size in bytes says nothing
                    : new Stat(
                            true,
                            false,
                            ContextTrail.tokens(text.length()),
                            Math.max(0, count(redact.apply(text)) - count(text)));
        } catch (IOException | InvalidPathException e) {
            return Stat.GONE;
        }
    }

    private static int count(String text) {
        int n = 0;
        for (int at = text.indexOf(HIDDEN); at >= 0; at = text.indexOf(HIDDEN, at + HIDDEN.length())) {
            n++;
        }
        return n;
    }
}
