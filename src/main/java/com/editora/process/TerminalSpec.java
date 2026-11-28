package com.editora.process;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * A shell for the integrated terminal, on a target: where it starts and the size of the pseudo-terminal it is
 * given. Kept apart from {@link ExecSpec}, which every tool command uses and which never asks for a PTY: a PTY
 * on a language server's or debug adapter's channel would corrupt its framing (ADR 0013, ADR 0014).
 *
 * @param workingDir where the shell starts, a path on the target's file system; null for the account's home
 * @param shellIntegration the folder holding Editora's bash/zsh integration scripts, as the target names it; null
 *     for none (the setting is off, or they could not be installed there)
 * @param command a program to run instead of the login shell (Run in Terminal, a debugged program), its paths as
 *     the target names them; empty for the shell
 * @param env variables to set for {@code command}, over the login environment; a null value unsets one
 */
public record TerminalSpec(
        Path workingDir,
        int columns,
        int rows,
        @Nullable String shellIntegration,
        List<String> command,
        Map<String, String> env) {

    public TerminalSpec {
        columns = Math.max(1, columns);
        rows = Math.max(1, rows);
        command = command == null ? List.of() : List.copyOf(command);
        env = env == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(env));
    }

    public TerminalSpec(Path workingDir, int columns, int rows, @Nullable String shellIntegration) {
        this(workingDir, columns, rows, shellIntegration, List.of(), Map.of());
    }

    public TerminalSpec(Path workingDir, int columns, int rows) {
        this(workingDir, columns, rows, null);
    }

    /** A program rather than the login shell. */
    public static TerminalSpec program(
            Path workingDir, int columns, int rows, List<String> command, Map<String, String> env) {
        return new TerminalSpec(workingDir, columns, rows, null, command, env);
    }

    public boolean runsProgram() {
        return !command.isEmpty();
    }
}
