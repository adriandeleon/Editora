package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The IDE switches the ADE's palette offers, so a launch with only the ADE open can reach them (adl's answer to
 * observation 3 of the 2026-12-11 re-check; docs/ade-sessions.md, "Editora's tools"). Each is the IDE's own command
 * id, never a second one beside it: Editora's tools in chats ({@code view.toggleMcp}, the MCP server, which asks the
 * IDE's security notice before it goes on), Prefer Editora's tools ({@code agent.togglePreferEditoraTools}), and the
 * theme commands ({@code theme.*}). A switch is saved and applied in every window at once: a new chat follows it, and
 * the status line says what a running chat does. FX thread.
 */
final class AdeSwitches {

    /** The IDE's MCP server switch: Editora's tools for the chats' agents. */
    static final String TOGGLE_TOOLS = "view.toggleMcp";

    /** The IDE's switch asking the Claude Code CLI to prefer Editora's tools. */
    static final String TOGGLE_PREFER_TOOLS = "agent.togglePreferEditoraTools";

    static final String SET_APP_THEME = "theme.setAppTheme";
    static final String SET_EDITOR_THEME = "theme.setEditorTheme";
    static final String RELOAD_USER_THEMES = "theme.reloadUserThemes";

    /** Every id this class registers, in the palette's order. */
    static final List<String> IDS =
            List.of(TOGGLE_TOOLS, TOGGLE_PREFER_TOOLS, SET_APP_THEME, SET_EDITOR_THEME, RELOAD_USER_THEMES);

    private final WindowManager windows;
    private final Supplier<@Nullable Window> window;
    private final Supplier<@Nullable OverlayHost> overlay;
    private final Consumer<String> say;

    /**
     * Test seam: picks a theme from the names offered instead of showing the picker; the answer is applied as a pick
     * is (null: nothing picked).
     */
    @Nullable
    Function<List<String>, @Nullable String> pickTheme;

    AdeSwitches(
            WindowManager windows,
            Supplier<@Nullable Window> window,
            Supplier<@Nullable OverlayHost> overlay,
            Consumer<String> say) {
        this.windows = windows;
        this.window = window;
        this.overlay = overlay;
        this.say = say;
    }

    /** Puts the switches in the ADE window's {@code registry}, under the IDE's ids (their titles are the IDE's). */
    void register(CommandRegistry registry) {
        registry.register(Command.of(TOGGLE_TOOLS, this::toggleTools));
        registry.register(Command.of(TOGGLE_PREFER_TOOLS, this::togglePreferTools));
        registry.register(Command.of(SET_APP_THEME, () -> pick(Themes.names(), windows::setAppThemeFromAde, true)));
        registry.register(
                Command.of(SET_EDITOR_THEME, () -> pick(EditorThemes.names(), windows::setEditorThemeFromAde, false)));
        registry.register(Command.of(
                RELOAD_USER_THEMES,
                () -> windows.reloadUserThemesFromAde(() -> say.accept(tr("status.userThemesReloaded")))));
    }

    /**
     * Editora's tools on or off. On asks the security notice first (No changes nothing) and reaches new chats at once,
     * a running chat when its agent starts again (the tools are offered as a session starts); off stops the server, so
     * running chats lose them too.
     */
    void toggleTools() {
        Boolean on = windows.toggleMcpFromAde(window.get());
        if (on != null) {
            say.accept(tr(on ? "ade.switch.tools.on" : "ade.switch.tools.off"));
        }
    }

    /** Prefer Editora's tools on or off: a Claude Code CLI chat reads it as its agent starts. */
    void togglePreferTools() {
        boolean on = windows.togglePreferEditoraToolsFromAde();
        say.accept(tr(on ? "ade.switch.prefer.on" : "ade.switch.prefer.off"));
    }

    /** Lets the user pick one of {@code names} (app themes, or editor themes), and applies it with {@code apply}. */
    private void pick(List<String> names, Consumer<String> apply, boolean app) {
        Consumer<@Nullable String> picked = name -> {
            if (name != null) {
                apply.accept(name);
                say.accept(tr(app ? "status.appTheme" : "status.editorTheme", Themes.label(name)));
            }
        };
        Function<List<String>, @Nullable String> seam = pickTheme;
        if (seam != null) {
            picked.accept(seam.apply(names));
            return;
        }
        OverlayHost layer = overlay.get();
        Window owner = window.get();
        if (layer == null || owner == null) {
            return; // not built into a window yet: nowhere to show the picker
        }
        QuickOpen<String> picker = new QuickOpen<>(
                tr(app ? "palette.theme.appTitle" : "palette.theme.editorTitle"),
                tr("palette.theme.prompt"),
                () -> names,
                Themes::label,
                name -> "",
                picked::accept);
        picker.setOverlayHost(layer);
        picker.show(owner);
    }
}
