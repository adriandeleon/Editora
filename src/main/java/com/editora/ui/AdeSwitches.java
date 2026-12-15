package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The IDE switches the ADE's palette offers, so a launch with only the ADE open can reach them (adl's answer to
 * observation 3 of the 2026-12-11 re-check; docs/ade-sessions.md, "Editora's tools"). Each is the IDE's own command
 * id, never a second one beside it: Editora's tools in chats ({@code agent.toggleEditoraTools}; with the MCP server
 * off they are open to the ADE's chats alone, so no notice is asked: docs/ade-harness-wants.md, H1), Prefer Editora's
 * tools ({@code agent.togglePreferEditoraTools}), and the
 * theme commands ({@code theme.*}). A switch is saved and applied in every window at once: a new chat follows it, and
 * the status line says what a running chat does. The ADE's own settings are here too, under the IDE palette's id
 * ({@code ade.changeSetting}): the notifications, auto-advance and keep-awake (ADE UI/UX review 2026-12-11, W4), the
 * branch prefix of a new worktree and archive on merge (G14). FX thread.
 */
final class AdeSwitches {

    /** The IDE's Give the agent Editora's tools switch: Editora's tools for the chats' agents (H1). */
    static final String TOGGLE_TOOLS = "agent.toggleEditoraTools";

    /** The IDE's switch asking the Claude Code CLI to prefer Editora's tools. */
    static final String TOGGLE_PREFER_TOOLS = "agent.togglePreferEditoraTools";

    static final String SET_APP_THEME = "theme.setAppTheme";
    static final String SET_EDITOR_THEME = "theme.setEditorTheme";
    static final String RELOAD_USER_THEMES = "theme.reloadUserThemes";

    /** The ADE's own settings, a picker of them as the IDE's palette has it (W4). */
    static final String CHANGE_SETTING = "ade.changeSetting";

    /** The user's standing instructions for every session's agent, opened to edit (docs/ade-harness-wants.md, H2). */
    static final String EDIT_INSTRUCTIONS = "ade.editInstructions";

    /** Every id this class registers, in the palette's order. */
    static final List<String> IDS = List.of(
            TOGGLE_TOOLS,
            TOGGLE_PREFER_TOOLS,
            SET_APP_THEME,
            SET_EDITOR_THEME,
            RELOAD_USER_THEMES,
            CHANGE_SETTING,
            EDIT_INSTRUCTIONS);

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

    /**
     * Test seam: picks from the rows {@code ade.changeSetting} offers, by their names (a setting, then one of its
     * values), instead of showing the picker; null: nothing picked.
     */
    @Nullable
    Function<List<String>, @Nullable String> pickSetting;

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
        registry.register(Command.of(CHANGE_SETTING, this::changeSetting));
        registry.register(Command.of(EDIT_INSTRUCTIONS, windows::editInstructionsFromAde));
    }

    /**
     * {@code ade.changeSetting}: a picker of the ADE's settings, each named as its Settings row and showing its value.
     * A switch picked flips; a choice lists its values. Saved and applied in every window, as the row's change is.
     */
    void changeSetting() {
        Settings settings = windows.settingsForAde();
        pickFrom(
                tr("command." + CHANGE_SETTING),
                SettingCommands.ade(),
                SettingCommands.Item::name,
                item -> item.shown(settings),
                null,
                this::change);
    }

    private void change(SettingCommands.Item item) {
        Settings settings = windows.settingsForAde();
        switch (item) {
            case SettingCommands.Flag flag -> {
                flag.set().accept(settings, !flag.get().test(settings));
                written(flag.name(), flag.shown(settings));
            }
            case SettingCommands.Choice choice ->
                pickFrom(
                        choice.name(),
                        choice.values().get(),
                        choice.valueLabel(),
                        v -> "",
                        choice.get().apply(settings),
                        v -> {
                            choice.set().accept(settings, v);
                            written(choice.name(), choice.shown(settings));
                        });
            // A typed value (the branch prefix, G14): asked for, the value in force filled in; refused text says why.
            case SettingCommands.Value value ->
                askValue(value.name(), value.get().apply(settings), typed -> {
                    String why = value.refuse().apply(typed == null ? "" : typed);
                    if (why != null) {
                        say.accept(why);
                        return;
                    }
                    value.set().accept(settings, typed);
                    written(value.name(), value.shown(settings));
                });
        }
    }

    /**
     * Test seam: answers the value {@code ade.changeSetting} asks for (given the setting's name and its value now),
     * instead of the card; null: nothing typed.
     */
    @Nullable
    Function<String, @Nullable String> typeValue;

    /** Asks for a new value of setting {@code name}, {@code initial} filled in; {@code typed} gets it on OK. */
    private void askValue(String name, String initial, Consumer<String> typed) {
        Function<String, @Nullable String> seam = typeValue;
        if (seam != null) {
            String answer = seam.apply(initial);
            if (answer != null) {
                typed.accept(answer);
            }
            return;
        }
        OverlayHost layer = overlay.get();
        if (layer == null) {
            return; // not built into a window yet: nowhere to ask
        }
        javafx.scene.control.TextField field = new javafx.scene.control.TextField(initial);
        field.setPrefColumnCount(32);
        javafx.scene.layout.VBox body = com.editora.editor.UiZoom.spacing(
                new javafx.scene.layout.VBox(new javafx.scene.control.Label(tr("palette.setting.value")), field), 6);
        OverlayInput.show(
                layer, name, body, field, tr("dialog.ok"), null, () -> typed.accept(field.getText()), null, false);
    }

    /** A setting was written: saved and applied everywhere, and the status line says what it is now. */
    private void written(String name, String shown) {
        windows.settingChangedFromAde();
        say.accept(tr("status.settingChanged", name, shown));
    }

    /** Lets the user pick one of {@code rows} (titled {@code title}), the {@code current} one first; then {@code chosen}. */
    private <T> void pickFrom(
            String title,
            List<T> rows,
            Function<T, String> label,
            Function<T, String> detail,
            @Nullable T current,
            Consumer<T> chosen) {
        Function<List<String>, @Nullable String> seam = pickSetting;
        if (seam != null) {
            String picked = seam.apply(rows.stream().map(label).toList());
            rows.stream().filter(r -> label.apply(r).equals(picked)).findFirst().ifPresent(chosen);
            return;
        }
        OverlayHost layer = overlay.get();
        Window owner = window.get();
        if (layer == null || owner == null) {
            return; // not built into a window yet: nowhere to show the picker
        }
        QuickOpen<T> picker = new QuickOpen<>(title, tr("palette.setting.pick"), () -> rows, label, detail, row -> {
            if (row != null) {
                chosen.accept(row);
            }
        });
        if (current != null && rows.contains(current)) {
            picker.setCurrentItem(() -> current);
        }
        picker.setOverlayHost(layer);
        picker.show(owner);
    }

    /**
     * Editora's tools for the chats on or off ({@code agentEditoraTools}). They reach new chats at once, a running chat
     * when its agent starts again (the tools are offered as a session starts). No notice: with the MCP server off they
     * are open to the ADE's chats alone (H1).
     */
    void toggleTools() {
        boolean on = windows.toggleAgentEditoraToolsFromAde();
        say.accept(tr(on ? "ade.switch.tools.on" : "ade.switch.tools.off"));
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
