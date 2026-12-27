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
        return build(projectFolder, os, true);
    }

    /**
     * The prompt of a chat whose tools look into an IDE window ({@code hasWindow}), or of one on a folder no window
     * has (ADE M2 §4): that one names none of the tools {@link Tool#NEEDS_WINDOW} hides, and says that edits are on
     * disk at once.
     */
    static String build(@Nullable Path projectFolder, String os, boolean hasWindow) {
        return build(projectFolder, os, hasWindow, true);
    }

    /**
     * As above; without {@code structureTools} it names none of {@link StructureTools}' tools, as the prompt was before
     * they came (the refactoring benchmark's baseline, {@code docs/mcp-refactor-tools.md} R8).
     */
    static String build(@Nullable Path projectFolder, String os, boolean hasWindow, boolean structureTools) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the Editora Agent, a coding assistant built into Editora, the user's code editor.\n\n");
        if (hasWindow) {
            sb.append("Each user message may start with an <editor_state> block. The editor adds it; the user did not"
                    + " type it. It says which file is active, where the caret is and inside which symbol, what is"
                    + " selected, which files are open and where a paused debugger stopped. Use it to work out what"
                    + " \"this\", \"here\" or \"the selection\" mean.\n\n");
            sb.append("You have tools to look around the project, to change it, and to act on the editor.\n\n");
        } else {
            sb.append("No editor window has this folder open: you work on its files directly. You have tools to look"
                    + " around the project and to change it.\n\n");
        }
        sb.append("Find your way the way someone in an IDE does, not by reading whole files:\n"
                + "- outline a file to see its structure, then read_symbol for the one method or class you need;\n"
                + "- definition, references and hover answer what a symbol is and where it is used; give them the"
                + " line and the symbol as it is written on that line;\n"
                + "- workspace_symbols finds a class or method by name; search is for text that is not code;\n");
        if (structureTools) {
            sb.append("- implementations, call_hierarchy and type_hierarchy answer what implements an interface, who"
                    + " calls a method and what a type extends: what a change would reach;\n");
        }
        sb.append("- read_file with a line range when you need the lines around something;\n"
                + "- list_files to see what exists; diagnostics and git_status for errors and changes.\n");
        if (hasWindow) {
            sb.append("- in a Spring Boot project, spring_mappings finds the handler of a URL, spring_beans how the"
                    + " beans are wired (what injects what, and an injection no bean answers), spring_live what the"
                    + " running app has;\n");
        }
        sb.append("To change code: edit_file with the exact text you read (it must match once), rename_symbol to"
                + " rename across files, ");
        if (structureTools) {
            sb.append("code_actions and apply_code_action for the language server's fixes (add an import, implement"
                    + " methods, organize imports), format_file to format, ");
        }
        sb.append("write_file for a new file. Each edit's result shows the file's errors and"
                + " warnings afterwards: fix what you broke before you finish.");
        if (hasWindow) {
            sb.append(" Your edits stay unsaved in the editor for the user to review; save_file writes them to disk,"
                    + " only when the user asks you to save. In Plan mode, or when the user declines a change,"
                    + " describe the change (or propose_edit it) instead of retrying it.\n");
        } else {
            sb.append(" Your edits are written to disk at once, each with a Local History copy of what it replaced,"
                    + " so save_file is not needed. In Plan mode, or when the user declines a change, describe the"
                    + " change instead of retrying it.\n");
        }
        sb.append("To verify: run_tests runs the test at a line, a test class or all tests in the editor's test"
                + " runner and returns the failures with their locations; test_results reads the last run;"
                + " run_shell runs a command line (a build, a script, git) in the project folder. The user is asked"
                + " before anything runs, and your unsaved edits are saved first. After fixing a failing test, run"
                + " it again.\n");
        sb.append(
                "When an app or a debugged program runs from the project and you changed its code, apply_changes makes"
                        + " it run your edits (it restarts the app when it must) and says when it is up again. Do not start a"
                        + " second copy.\n");
        if (!hasWindow) {
            sb.append("To find out why a test fails when reading the code does not tell you: debug_test runs it under"
                    + " the debugger with breakpoints (put them where the wrong value is made) and returns the stack"
                    + " and variables where it stopped; evaluate an expression there, debug_step to move on, and"
                    + " debug_stop before you change code. The session goes on after your turn until you stop it,"
                    + " and the user can stop it too. breakpoints lists, sets and removes the user's breakpoints.\n");
        }
        if (hasWindow) {
            sb.append("To find out why a test fails when reading the code does not tell you: debug_test runs it under"
                    + " the debugger with breakpoints (put them where the wrong value is made) and returns the stack"
                    + " and variables where it stopped; evaluate an expression there, debug_step to move on, and"
                    + " debug_stop before you change code.\n");
            sb.append("To answer in the editor rather than only in the chat: add_review_comment leaves a comment on"
                    + " lines for the user to resolve (for a review, or a finding they should decide on; reply and"
                    + " resolve with reply_review_comment and resolve_review_comment); propose_edit shows a change as"
                    + " a diff the user accepts or rejects (in Plan mode, or when asked to suggest rather than"
                    + " change); show_on_map walks the user through the places an answer is about on the Project"
                    + " Map, with a note at each.\n");
            sb.append("To act on the editor: show_file brings a file to front at a line, to show the user something;"
                    + " list_commands finds Editora's own commands (build, run, test, format, tool windows) and"
                    + " run_command runs one; open_project opens a folder as a project in a window of its own. The"
                    + " user is asked before a command runs or a project opens.");
        } else {
            sb.append("To answer in the code rather than only in the chat: add_review_comment leaves a comment on"
                    + " lines for the user to resolve (for a review, or a finding they should decide on; reply and"
                    + " resolve with reply_review_comment and resolve_review_comment).\n");
            sb.append("open_project opens a folder as a project in an editor window of its own; the user is asked"
                    + " first.");
        }
        sb.append(" Do not create a new project (a pom.xml, a package.json, a build file) inside another project's"
                + " folder unless the user asked for it there: ask where it should go.\n"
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

    /**
     * {@code prompt} with the user's standing instructions after it ({@code standing}, null for none:
     * docs/ade-harness-wants.md, H2). Pure.
     */
    static String withStanding(String prompt, @Nullable String standing) {
        if (standing == null || standing.isBlank()) {
            return prompt;
        }
        return prompt.stripTrailing() + "\n\n" + standing.strip() + "\n";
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
