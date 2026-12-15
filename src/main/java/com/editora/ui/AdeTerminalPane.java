package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.application.Platform;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.terminal.LinkActions;
import com.editora.terminal.TerminalView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Terminal pane (docs/ade-side-panes.md): a terminal in the folder the shown chat works in, made of the IDE's
 * own Terminal tool window content ({@link TerminalPanel}): tabs, find, links, the keyboard rules. One per folder: a
 * chat's terminal is kept while a live chat works in its folder, so switching chats and back finds the shell as it was;
 * {@link #retain} ends the others' shells. Open in IDE shows the Terminal tool window of the IDE window on the folder.
 *
 * <p>A hidden pane draws nothing: its terminal is out of the scene. Its shell runs on, as a hidden IDE terminal's
 * does. FX thread.
 */
final class AdeTerminalPane extends AdeFolderPane {

    /**
     * The ADE's own commands, which pass from the shell to the window on any chord (decision 6, ADE review
     * 2026-12-10, U8): the side panes ({@code tool.ade*}), every {@code ade.*} command (Toggle Split View, Go to
     * Session, the cards), the three permission answers, and the chat commands the ADE shares with the IDE's agent
     * panel: New Session, Go to the Chat, Toggle Chats, Previous and Next Chat, and Select Mode (adl's decision on F4 of
     * the 2026-12-11 re-check). Shift+Esc still leaves the pane. A {@code -} entry in Settings → Terminal → Commands
     * that reach Editora keeps one with the shell ({@code -ade.goToSession*}, {@code -agent.newSession}).
     */
    static final List<String> PASS_THROUGH = List.of(
            "tool.ade*",
            "ade.*",
            "agent.permission.allow",
            "agent.permission.allowAlways",
            "agent.permission.reject",
            "agent.newSession",
            "agent.focusChat",
            "agent.toggleChats",
            "agent.previousChat",
            "agent.nextChat",
            "agent.selectMode");

    /**
     * Attach Selection to Prompt (gap G12): the selected terminal text, or the last command and its output, as an
     * attachment of the shown session's prompt. Its title is {@code command.ade.terminal.attachSelection}.
     */
    static final String ATTACH = "ade.terminal.attachSelection";

    /** Where an attachment goes (the shown session's composer); null: the terminal had nothing to attach. */
    private java.util.function.Consumer<@Nullable AgentMention> attach = m -> {};

    /** Each folder's terminal, by its normalized absolute path. */
    private final Map<Path, TerminalPanel> terminals = new LinkedHashMap<>();

    /**
     * Each folder's last "could not start" note: shown under that folder's terminal only, never under another chat's
     * (ADE review round 2, T1).
     */
    private final Map<Path, String> errors = new HashMap<>();

    private final Label placeholder = new Label();
    private Region body;

    /** Whether the chat shown is an unopened chat's preview (a record, no session). */
    private boolean previewing;

    AdeTerminalPane(AdePaneHost host) {
        super(host, tr("ade.terminalPane.openTip"));
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        placeholder.setFocusTraversable(true);
        placeholder.setAccessibleRole(AccessibleRole.TEXT);
        body = placeholder;
        root.getChildren().add(body);
        enter();
    }

    /**
     * An unopened chat's preview gets no terminal: no session is open. One started there would end once another chat
     * shows, as the pane keeps only the live chats' folders' terminals (M6 Windows smoke W4).
     */
    @Override
    public void followChat(@Nullable Context chat) {
        previewing = chat != null && chat.preview();
        follow(chat == null || previewing ? null : chat.transcript(), chat == null ? null : chat.folder());
        if (folder == null) {
            placeholder.setText(placeholderSentence()); // follow does nothing when it already followed nothing
        }
    }

    /**
     * Why there is no terminal: a preview's session is to be opened ("No session is open" read as untrue while the
     * chat shows, ADE review 2026-12-10, U14), else no session or no folder.
     */
    private String placeholderSentence() {
        return previewing ? tr("ade.terminalPane.preview") : emptyText();
    }

    @Override
    void leave() {
        show(placeholder); // the terminal leaves the scene and stays for the chat
    }

    @Override
    void enter() {
        Path f = folder;
        showNote(f == null ? "" : errors.getOrDefault(f, ""));
        if (f == null) {
            placeholder.setText(placeholderSentence());
            show(placeholder);
            return;
        }
        show(terminals.computeIfAbsent(f, this::open));
    }

    private void show(Region next) {
        if (body == next) {
            return;
        }
        root.getChildren().remove(body);
        body = next;
        VBox.setVgrow(next, Priority.ALWAYS);
        root.getChildren().add(next);
    }

    /** A terminal for {@code dir}: its first shell starts as it reaches the scene, without the keyboard. */
    private TerminalPanel open(Path dir) {
        TerminalPanel panel = new TerminalPanel(host.shells(), host::confirmClose, () -> dir);
        panel.getStyleClass().add("ade-terminal");
        panel.setAccessibleText(tr("ade.terminalPane.name", dir.toString()));
        panel.apply(host.terminalConfig());
        panel.setPassThrough(PASS_THROUGH);
        panel.setMenuExtras(() -> List.of(RowMenus.row(ATTACH, Icons.attach(), this::attachSelection)));
        panel.usePalette(host.terminalPalette());
        panel.setTargetLabel(TerminalCoordinator::targetLabel);
        panel.setShellPaths(TerminalCoordinator::shellPathsFor);
        panel.setRemotePrograms(TerminalCoordinator::remotePrograms);
        panel.setOnError(message -> {
            errors.put(dir, message);
            if (dir.equals(folder)) {
                showNote(message);
            }
        });
        panel.setLinkActions(new LinkActions() {
            @Override
            public void openUrl(String url) {
                host.openUrl(url);
            }

            @Override
            public void openFile(Path file, int line, int column) {
                host.openInIde(dir, file, Math.max(0, line));
            }
        });
        // As the IDE's: a terminal that reaches the scene with no shell starts one, so the pane gives a prompt.
        panel.sceneProperty().addListener((o, was, scene) -> {
            if (scene != null && !panel.hasTerminals()) {
                Platform.runLater(() -> {
                    if (!panel.hasTerminals() && terminals.get(dir) == panel && panel.getScene() != null) {
                        panel.newTerminalQuietly();
                    }
                });
            }
        });
        return panel;
    }

    /**
     * Settings were applied: every kept terminal takes the font, cursor and bell, and the colours, as the IDE's
     * terminals do (scrollback and shell from the next tab). It never followed a theme or terminal-settings change
     * (ADE review 2026-12-10, T7).
     */
    @Override
    public void settingsApplied() {
        TerminalPanel.Config config = host.terminalConfig();
        com.editora.terminal.TerminalPalette palette = host.terminalPalette();
        for (TerminalPanel panel : terminals.values()) {
            panel.apply(config);
            panel.usePalette(palette);
        }
    }

    @Override
    public void retain(Set<Path> folders) {
        Iterator<Map.Entry<Path, TerminalPanel>> it = terminals.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Path, TerminalPanel> e = it.next();
            if (!folders.contains(e.getKey()) && !e.getKey().equals(folder)) {
                it.remove();
                errors.remove(e.getKey());
                if (body == e.getValue()) {
                    show(placeholder);
                }
                e.getValue().shutdown(); // no live chat works there any more
            }
        }
    }

    @Override
    public void dispose() {
        follow(null, null);
        for (TerminalPanel panel : terminals.values()) {
            panel.shutdown();
        }
        terminals.clear();
        errors.clear();
    }

    @Override
    public void focus() {
        Path f = folder;
        TerminalPanel panel = f == null ? null : terminals.get(f);
        if (panel != null && body == panel) {
            panel.focusActive();
        } else {
            placeholder.requestFocus();
        }
    }

    @Override
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.TERMINAL);
        }
    }

    /** Sets where Attach Selection to Prompt puts what it takes: the shown session's composer. */
    void setAttach(java.util.function.Consumer<@Nullable AgentMention> attach) {
        this.attach = attach;
    }

    /**
     * Attach Selection to Prompt (G12): the shown terminal's selection, or with none its last command and output, as
     * a "Terminal: <first line>" chip on the shown session's prompt, sent as a fenced block. The text is read under
     * the terminal's lock without waiting (it may come a moment later). False when no terminal shows.
     */
    boolean attachSelection() {
        TerminalPanel panel = shownTerminal();
        Path f = folder;
        TerminalView view = panel == null ? null : panel.activeView();
        if (panel == null || view == null || f == null) {
            return false;
        }
        javafx.scene.control.Tab tab = panel.activeTab();
        String where = tr("ade.terminal.attachWhere", tab == null ? "" : tab.getText(), f.toString());
        view.promptText(text -> attach.accept(AgentMention.terminal(text, where)));
        return true;
    }

    /**
     * {@code dir}'s terminal tabs (a normalized absolute path), for {@code terminal_read}; null when the pane keeps no
     * terminal for it. FX thread.
     */
    @Nullable
    List<TerminalPanel.TabView> tabsOf(Path dir) {
        TerminalPanel panel = terminals.get(dir);
        return panel == null ? null : panel.tabViews();
    }

    /**
     * Each local shell the pane keeps, by pid, with the folder it was opened for: a session's Activity counts the
     * shells of its folder (T6 of docs/ade-ide-tools.md). A shell on another machine has no local pid and is left out.
     * FX thread.
     */
    Map<Long, Path> shellPids() {
        Map<Long, Path> out = new HashMap<>();
        terminals.forEach((dir, panel) -> {
            for (TerminalPanel.TabView tab : panel.tabViews()) {
                TerminalView view = tab.view();
                var session = view == null ? null : view.getSession();
                long pid = session == null ? -1 : session.pid();
                if (pid > 0) {
                    out.put(pid, dir);
                }
            }
        });
        return out;
    }

    /** How long a question waits for terminals on other machines to say whether they are busy. */
    private static final java.time.Duration BUSY_REMOTE_WAIT = java.time.Duration.ofSeconds(2);

    /**
     * What the terminals of the folders outside {@code keep} (every folder for null) are running, "title (program)"
     * each: what ending them would end. Empty when Settings does not ask before ending a busy terminal (ADE review
     * 2026-12 round 2, K1).
     */
    java.util.List<String> busyTabs(@Nullable Set<Path> keep) {
        if (terminals.isEmpty() || !host.terminalConfig().confirmClose()) {
            return java.util.List.of();
        }
        java.util.List<String> busy = new java.util.ArrayList<>();
        for (Map.Entry<Path, TerminalPanel> e : terminals.entrySet()) {
            if (keep == null || !keep.contains(e.getKey())) {
                busy.addAll(e.getValue().busyTabs(BUSY_REMOTE_WAIT));
            }
        }
        return busy;
    }

    /** The terminals kept, by folder (tests). */
    Map<Path, TerminalPanel> terminals() {
        return terminals;
    }

    /** The terminal on screen, or null (tests). */
    @Nullable
    TerminalPanel shownTerminal() {
        return body instanceof TerminalPanel panel ? panel : null;
    }

    String placeholderText() {
        return placeholder.getText();
    }
}
