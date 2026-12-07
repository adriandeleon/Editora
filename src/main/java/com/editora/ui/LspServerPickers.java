package com.editora.ui;

import java.util.List;

import com.editora.lsp.CustomServers;
import com.editora.lsp.LspServerRegistry;
import com.editora.perf.OffFx;

import static com.editora.i18n.Messages.tr;

/**
 * The {@code lsp.toggleServer} and {@code lsp.setServerCommand} pickers: which language servers are on, and the
 * command each one is started with. Changing either saves the settings and re-applies language support. Moved out
 * of {@link LspCoordinator}, which opens them (as {@link DebugAdapterPickers} is out of {@code DebugCoordinator}).
 */
final class LspServerPickers {

    private final LspCoordinator lsp;
    private final CoordinatorHost host;
    private final LspCoordinator.Ops ops;

    LspServerPickers(LspCoordinator lsp, CoordinatorHost host, LspCoordinator.Ops ops) {
        this.lsp = lsp;
        this.host = host;
        this.ops = ops;
    }

    /**
     * Palette picker over the LSP servers: toggles the chosen server's per-server enable ({@code lsp.toggleServer}).
     * Each row is the server's name (its id beside it) and the user's own servers ({@code language-servers.json}) are
     * listed last: raw ids, and none of those, before (LSP/DAP review 2026-12-06, U18).
     */
    void chooseToggle() {
        QuickOpen<String> picker = new QuickOpen<>(
                tr("command.lsp.toggleServer"),
                tr("palette.setting.pick"),
                LspServerCommands::allServerIds,
                this::toggleLabel,
                this::detail,
                id -> {
                    if (id != null) {
                        toggle(id);
                    }
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.window());
    }

    /** A row of {@link #chooseToggle}: the server's name and whether it is on. */
    String toggleLabel(String id) {
        return lsp.serverLabel(id) + "  —  " + tr(lsp.serverEnabled(id) ? "common.on" : "common.off");
    }

    /** The pickers' second line for {@code id}: its id, or where one of the user's own servers is set. */
    String detail(String id) {
        return CustomServers.byId(id) != null ? tr("lsp.picker.ownServer", id, CustomServers.FILE_NAME) : id;
    }

    /**
     * One of the user's own servers picked: it is switched on and off, and its command set, in {@code
     * language-servers.json}, which is opened. True when {@code id} is one.
     */
    private boolean openOwnServerFile(String id) {
        if (CustomServers.byId(id) == null) {
            return false;
        }
        ops.executeCommand("lsp.editCustomServers");
        host.setStatus(tr("status.lsp.ownServerFile", lsp.serverLabel(id), CustomServers.FILE_NAME));
        return true;
    }

    /** What {@link #chooseToggle} does with the server picked: flips its global enable. */
    void toggle(String id) {
        if (openOwnServerFile(id)) {
            return;
        }
        boolean next = !lsp.serverEnabled(id);
        if (lsp.projectSettings().enabledFor(id, next, lsp.projectTrusted()) != next) {
            // This picker writes the global setting, which the project's own value outranks: writing it changed
            // nothing here, and the status said it had (LSP/DAP review 2026-12-06, M17).
            host.setStatus(tr("status.lsp.projectOverrides", lsp.serverLabel(id)));
            return;
        }
        lsp.setServerEnabled(id, next);
        host.requestSave();
        lsp.applySupport();
        host.syncSettingsWindow();
        host.setStatus(tr("status.settingToggled", lsp.serverLabel(id), tr(next ? "common.on" : "common.off")));
    }

    /**
     * Palette picker over the LSP servers, then prompts for the chosen server's command ({@code lsp.setServerCommand}):
     * named and listed as {@link #chooseToggle} lists them.
     */
    void chooseCommand() {
        QuickOpen<String> picker = new QuickOpen<>(
                tr("command.lsp.setServerCommand"),
                tr("palette.setting.pick"),
                LspServerCommands::allServerIds,
                lsp::serverLabel,
                this::detail,
                id -> {
                    if (id == null || openOwnServerFile(id)) {
                        return;
                    }
                    // Prefill with the GLOBAL value: this prompt writes the persistent global setting, so
                    // showing the project's override here would copy a repository's command into it.
                    host.promptText(
                            lsp.serverLabel(id),
                            tr("palette.setting.value"),
                            LspServerCommands.serverCommand(host.settings(), id),
                            v -> setCommand(id, v));
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.window());
    }

    /** What {@link #chooseCommand} does with the command typed: stores it as the global command. */
    void setCommand(String id, String typed) {
        String value = typed.trim();
        lsp.setServerCommand(id, value);
        host.requestSave();
        lsp.applySupport();
        host.syncSettingsWindow();
        boolean overridden = !lsp.projectSettings()
                .commandFor(id, value, lsp.projectTrusted())
                .equals(value);
        // A trusted project's own command keeps running here: say so, not "changed" (M17).
        host.setStatus(
                overridden
                        ? tr("status.lsp.projectOverrides", lsp.serverLabel(id))
                        : tr("status.settingChanged", lsp.serverLabel(id), value));
        if (!overridden && !value.isEmpty()) {
            warnIfCommandMissing(id, value);
        }
    }

    /**
     * Says so when the command just set for {@code id} names a program that is neither on PATH nor an executable
     * file: it was taken as typed, and the server then failed to start with nothing said at the time (LSP/DAP review
     * 2026-12-06, U18). A warning, not a refusal: a command for a remote or WSL host need not resolve here. Looked at
     * off the FX thread (PERF-01, Pauta 6.2.0).
     */
    private void warnIfCommandMissing(String id, String command) {
        List<String> argv = LspServerRegistry.tokenize(command);
        if (argv.isEmpty()) {
            return;
        }
        OffFx.then("lsp-command-look", () -> LspServerCommands.resolves(argv), found -> {
            if (!found.or(true)) {
                host.setStatus(tr("status.lsp.commandNotFound", lsp.serverLabel(id), argv.get(0)));
            }
        });
    }
}
