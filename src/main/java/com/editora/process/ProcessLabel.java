package com.editora.process;

import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * What the Activity view says about a tracked process: its kind, a name the user recognises ("jdtls",
 * "Terminal: zsh", "mvn compile"), the folder it works in, and the id its owning feature knows it by (an LSP
 * server id, so Restart can find the server again). Given to {@link ProcessRegistry#track(Process, ProcessLabel)}.
 *
 * @param root the project or working folder, or null when there is none
 * @param featureId what the owning feature calls it (a language-server id), or null
 */
public record ProcessLabel(
        ProcessKind kind,
        String name,
        @Nullable Path root,
        @Nullable String featureId) {

    /** The label of a process tracked without one. */
    public static final ProcessLabel UNLABELLED = new ProcessLabel(ProcessKind.OTHER, "", null, null);

    public ProcessLabel {
        name = name == null ? "" : name;
    }

    public static ProcessLabel of(ProcessKind kind, String name, @Nullable Path root) {
        return new ProcessLabel(kind, name, root, null);
    }

    /**
     * A short name for a command line: the program's file name and its first argument that is not an option,
     * so {@code /usr/bin/mvn -q compile} reads "mvn compile". Empty for an empty command.
     */
    public static String commandName(@Nullable List<String> command) {
        if (command == null || command.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(fileName(command.get(0)));
        for (int i = 1; i < command.size(); i++) {
            String arg = command.get(i);
            if (arg != null && !arg.isBlank() && !arg.startsWith("-")) {
                out.append(' ').append(arg.length() > 40 ? fileName(arg) : arg);
                break;
            }
        }
        return out.toString();
    }

    private static String fileName(String program) {
        if (program == null) {
            return "";
        }
        int slash = Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\'));
        return slash >= 0 ? program.substring(slash + 1) : program;
    }
}
