package com.editora.harness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The Editora Agent's system prompt. It is built once per chat and never changes during it, so the provider's
 * prompt cache serves it on every turn: nothing that changes (time, editor state) goes in here.
 */
final class SystemPrompt {

    /** The project instruction files read into the prompt, in this order. */
    static final List<String> INSTRUCTION_FILES = List.of("AGENTS.md", "CLAUDE.md");

    /** At most this much of the instruction files goes into the prompt. */
    static final int MAX_INSTRUCTIONS_CHARS = 20_000;

    private SystemPrompt() {}

    static String build(@Nullable Path projectFolder, String os) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the Editora Agent, a coding assistant built into Editora, the user's code editor.\n\n");
        sb.append("Each user message may start with an <editor_state> block. The editor adds it; the user did not"
                + " type it. It says which file is active, where the caret is and inside which symbol, what is"
                + " selected, which files are open and where a paused debugger stopped. Use it to work out what"
                + " \"this\", \"here\" or \"the selection\" mean.\n\n");
        sb.append("You have tools to look around the project and to change it. You cannot run commands yet.\n\n");
        sb.append("Find your way the way someone in an IDE does, not by reading whole files:\n"
                + "- outline a file to see its structure, then read_symbol for the one method or class you need;\n"
                + "- definition, references and hover answer what a symbol is and where it is used; give them the"
                + " line and the symbol as it is written on that line;\n"
                + "- workspace_symbols finds a class or method by name; search is for text that is not code;\n"
                + "- read_file with a line range when you need the lines around something;\n"
                + "- list_files to see what exists; diagnostics and git_status for errors and changes.\n"
                + "To change code: edit_file with the exact text you read (it must match once), rename_symbol to"
                + " rename across files, write_file for a new file. Each edit's result shows the file's errors and"
                + " warnings afterwards: fix what you broke before you finish. Your edits stay unsaved in the editor"
                + " for the user to review; save_file writes them to disk, only when the user asks you to save."
                + " In Plan mode, or when the user declines a change, describe the change"
                + " instead of retrying it.\n"
                + "Paths are relative to the project folder. Read only what you need: every tool result is paid"
                + " for. Once you can answer, answer.\n\n");
        sb.append("Be direct and concise. Use Markdown, and put code in fenced blocks with its language.\n");
        sb.append("\nOperating system: ").append(os).append('\n');
        if (projectFolder != null) {
            sb.append("Project folder: ").append(projectFolder).append('\n');
            String instructions = instructions(projectFolder);
            if (!instructions.isEmpty()) {
                sb.append("\nThe project's own instructions for coding agents follow. Follow them where they apply"
                                + " to what you can do.\n\n")
                        .append(instructions)
                        .append('\n');
            }
        }
        return sb.toString();
    }

    /** The instruction files found in {@code folder}, each under its name, cut at {@link #MAX_INSTRUCTIONS_CHARS}. */
    static String instructions(Path folder) {
        StringBuilder sb = new StringBuilder();
        for (String name : INSTRUCTION_FILES) {
            Path file = folder.resolve(name);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            String text;
            try {
                text = Files.readString(file, StandardCharsets.UTF_8).strip();
            } catch (IOException | RuntimeException e) {
                continue; // unreadable or not UTF-8: leave it out
            }
            if (text.isEmpty()) {
                continue;
            }
            int room = MAX_INSTRUCTIONS_CHARS - sb.length();
            if (room <= 0) {
                break;
            }
            String block = "<file name=\"" + name + "\">\n" + text + "\n</file>\n";
            sb.append(block.length() > room ? block.substring(0, room) + "\n…(cut)\n" : block);
        }
        return sb.toString().strip();
    }
}
