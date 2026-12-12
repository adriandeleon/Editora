package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.harness.SecretRedactor;
import com.editora.mcp.McpChats;
import com.editora.mcp.McpTerminals;
import com.editora.terminal.TerminalView;
import org.jspecify.annotations.Nullable;

/**
 * The ADE window's answer to {@code terminal_read} (docs/ade-side-panes.md, "Terminal"; gap G12): the calling chat's
 * folder (its worktree, else its project), that folder's terminal in the Terminal pane, the tab named or shown, and its
 * last lines with secrets hidden ({@link SecretRedactor}: well-known token formats, values of secret-named environment
 * variables, {@code password=…}). Refused while the pane has no terminal for the folder: the user has not opened one,
 * so the agent sees nothing the user did not start.
 *
 * <p>Called on the MCP server's worker threads: the tabs are listed on the FX thread, the text is read off it (under
 * the terminal's buffer lock).
 */
final class AdeTerminalReads implements McpTerminals.Reader {

    /** How long a read waits for the FX thread. */
    static final long FX_WAIT_MILLIS = 10_000;

    private final Function<String, @Nullable Path> folderOf;
    private final Function<Path, @Nullable List<TerminalPanel.TabView>> tabsOf;
    private final SecretRedactor redactor;

    /**
     * Reads for chats whose folder {@code folderOf} gives (null: no such chat), from the tabs {@code tabsOf} lists for a
     * folder on the FX thread (null: no terminal there).
     */
    AdeTerminalReads(
            Function<String, @Nullable Path> folderOf,
            Function<Path, @Nullable List<TerminalPanel.TabView>> tabsOf,
            Map<String, String> env) {
        this.folderOf = folderOf;
        this.tabsOf = tabsOf;
        this.redactor = SecretRedactor.of(List.of(), env);
    }

    @Override
    public McpChats.Reply<McpTerminals.Read> read(String chatId, int lines, @Nullable String tab)
            throws InterruptedException {
        CompletableFuture<McpChats.Reply<Found>> listed = new CompletableFuture<>();
        Runnable list = () -> {
            try {
                listed.complete(list(chatId, tab));
            } catch (RuntimeException e) {
                listed.completeExceptionally(e);
            }
        };
        if (Platform.isFxApplicationThread()) {
            list.run();
        } else {
            Platform.runLater(list);
        }
        McpChats.Reply<Found> reply;
        try {
            reply = listed.get(FX_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            return McpChats.Reply.refused("terminal_read: the ADE window did not answer.");
        }
        Found found = reply.value();
        if (found == null) {
            return McpChats.Reply.refused(String.valueOf(reply.refusal()));
        }
        TerminalView view = found.view();
        String raw = view == null ? "" : view.tailText(lines);
        SecretRedactor.Result hidden = redactor.redact(raw);
        return McpChats.Reply.ok(
                new McpTerminals.Read(found.folder(), found.tabs(), found.title(), hidden.text(), hidden.hidden()));
    }

    /** A tab found on the FX thread: the folder, every tab, the tab to read and its terminal. */
    private record Found(
            String folder,
            List<McpTerminals.Tab> tabs,
            String title,
            @Nullable TerminalView view) {}

    /** The chat's folder's tabs and the one to read, or why not. FX thread. */
    private McpChats.Reply<Found> list(String chatId, @Nullable String tab) {
        Path folder = folderOf.apply(chatId);
        if (folder == null) {
            return McpChats.Reply.refused(
                    "terminal_read: this session does not run in the ADE window, or works in no" + " folder.");
        }
        List<TerminalPanel.TabView> tabs = tabsOf.apply(folder.toAbsolutePath().normalize());
        if (tabs == null || tabs.isEmpty()) {
            return McpChats.Reply.refused("terminal_read: the user has no terminal open for this session's folder in"
                    + " the ADE's Terminal pane, so there is nothing to read. Use your own shell to run commands.");
        }
        List<McpTerminals.Tab> listed = new ArrayList<>();
        TerminalPanel.TabView pick = null;
        for (TerminalPanel.TabView t : tabs) {
            listed.add(new McpTerminals.Tab(t.title(), t.active()));
            if (tab == null ? t.active() : t.title().equalsIgnoreCase(tab)) {
                pick = pick == null ? t : pick;
            }
        }
        if (pick == null && tab == null) {
            pick = tabs.getFirst();
        }
        if (pick == null) {
            return McpChats.Reply.refused("terminal_read: no tab titled \"" + tab + "\". The tabs are: "
                    + String.join(
                            ", ", listed.stream().map(McpTerminals.Tab::title).toList()) + ".");
        }
        return McpChats.Reply.ok(new Found(folder.toString(), listed, pick.title(), pick.view()));
    }
}
