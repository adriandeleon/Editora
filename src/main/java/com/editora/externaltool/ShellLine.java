package com.editora.externaltool;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.editops.LineEndings;

/** A command line the user typed, to run on text of the document: its argv, and its output as document text. Pure. */
public final class ShellLine {

    private ShellLine() {}

    /**
     * The argv that runs {@code command} through a shell, so pipes, quotes and {@code $VAR} work: {@code sh} on a
     * remote target, else {@code cmd} on Windows, and bash (or {@code sh}) on the others.
     */
    public static List<String> argv(String command, boolean local, boolean windows) {
        if (!local) {
            return List.of("sh", "-c", command);
        }
        if (windows) {
            return List.of("cmd.exe", "/d", "/s", "/c", command);
        }
        return List.of(Files.isExecutable(Path.of("/bin/bash")) ? "/bin/bash" : "/bin/sh", "-c", command);
    }

    /**
     * {@code output} as it goes in place of {@code input}: with {@code \n} line ends, and without the line break
     * commands end their output with when the input had none there (a word piped through {@code tr} stays a word).
     */
    public static String replacement(String input, String output) {
        String text = LineEndings.toLf(output);
        return text.endsWith("\n") && !input.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
    }
}
