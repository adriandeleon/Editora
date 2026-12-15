package com.editora.ui;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Ask the Agent from the side panes (docs/ade-side-panes.md; ADE UI/UX review 2026-12-11, W24): the prompts the Run,
 * Problems and PR panes draft from the row selected, each with what the agent needs to act on it — a failing test with
 * its message and stack, a problem with its file and line, a failed check with its log. A prompt goes into the shown
 * session's composer for the user to read, change and send; nothing here sends it. Pure.
 */
final class AdeAskAgent {

    private AdeAskAgent() {}

    /** Where the panes put a drafted prompt: nowhere, until the window sets it. */
    static final Consumer<String> NOWHERE = prompt -> {};

    /**
     * The prompt for test {@code name}, which failed with {@code message} and {@code stack} (either may be blank),
     * in {@code where} ("src/AppTest.java:12", or blank when the run named no source).
     */
    static String test(String name, @Nullable String where, @Nullable String message, @Nullable String stack) {
        StringBuilder out = new StringBuilder(
                where == null || where.isBlank()
                        ? tr("ade.ask.testPrompt", name)
                        : tr("ade.ask.testAtPrompt", name, where.strip()));
        StringBuilder detail = new StringBuilder();
        if (message != null && !message.isBlank()) {
            detail.append(message.strip());
        }
        if (stack != null && !stack.isBlank()) {
            if (!detail.isEmpty()) {
                detail.append("\n\n");
            }
            detail.append(stack.strip());
        }
        fenced(out, detail.toString());
        return out.toString();
    }

    /** The prompt for a problem: {@code severity} (a word) at line {@code line} (1-based) of {@code file}. */
    static String problem(String severity, String file, int line, String message, @Nullable String source) {
        String head = tr("ade.ask.problemPrompt", severity, file + ":" + line);
        StringBuilder out = new StringBuilder(head);
        String said = message.strip();
        fenced(out, source == null || source.isBlank() ? said : said + "\n(" + source.strip() + ")");
        return out.toString();
    }

    /**
     * The prompt for a debug stop (docs/ade-debugger.md §2e): {@code described} is the stop as the agent's debug tools
     * describe it (the stack with paths relative to the folder, the selected frame's variables, the exception).
     */
    static String stop(String described) {
        StringBuilder out = new StringBuilder(tr("ade.ask.stopPrompt"));
        fenced(out, described);
        return out.toString();
    }

    /**
     * The prompt for an exception in the output of app {@code app}, which writes to {@code log}: what threw ({@code
     * exception}, its own line; blank when unknown), then {@code excerpt}, the trace with the lines before it (docs/
     * ade-ide-tools.md, T9).
     */
    static String exception(String app, String log, String exception, String excerpt) {
        StringBuilder out = new StringBuilder(
                exception.isBlank()
                        ? tr("ade.ask.exceptionPrompt", app, log)
                        : tr("ade.ask.exceptionNamedPrompt", app, log, exception.strip()));
        fenced(out, excerpt);
        return out.toString();
    }

    /** {@code text} under {@code out}, in a fence longer than any it holds; nothing for blank text. */
    static void fenced(StringBuilder out, String text) {
        if (text.isBlank()) {
            return;
        }
        String fence = "```";
        while (text.contains(fence)) {
            fence += "`";
        }
        out.append("\n\n")
                .append(fence)
                .append('\n')
                .append(text.strip())
                .append('\n')
                .append(fence);
    }
}
