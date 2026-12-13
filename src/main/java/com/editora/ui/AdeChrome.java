package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import com.editora.base.Os;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.editor.ControlNames;
import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The parts of a window's chrome the ADE window ({@link AdeWindow}) takes from the IDE window's,
 * so the two follow the same Pauta 6.2.0 rules with one implementation: the menu bar ({@link MainMenuBar}: MENU-01,
 * MENU-02, MENU-15, and the macOS system menu bar of WIN-03), the header that carries it in the title bar (WIN-03),
 * and the echo area with its Message Log (WIN-16, DIAG-01). FX thread.
 */
public final class AdeChrome {

    private AdeChrome() {}

    /** The ADE's own stylesheet: every {@code .ade-} rule, built on the theme's tokens (docs/ade-ui-design.md). */
    public static final String ADE_CSS = "/com/editora/styles/ade.css";

    /**
     * The stylesheets an ADE scene is built with, at 100 %, in order: {@code app.css} (the tokens on {@code .root},
     * the cells the ADE shares with the IDE) and then {@link #ADE_CSS}, so an ADE rule wins a tie with an
     * {@code app.css} one. A scene takes each through {@code UiZoom.sheet}.
     */
    public static List<String> sheets() {
        return List.of(
                AdeChrome.class.getResource("/com/editora/styles/app.css").toExternalForm(),
                AdeChrome.class.getResource(ADE_CSS).toExternalForm());
    }

    /**
     * One menu of the bar: its title's catalog key, its rows (command ids, {@code null} for a separator, {@link
     * #submenu} for where one of {@code submenus} goes) and its submenus, each a {@code MenuDef} with none of its own.
     */
    public record MenuDef(String titleKey, List<@Nullable String> rows, List<MenuDef> submenus) {
        public MenuDef(String titleKey, List<@Nullable String> rows) {
            this(titleKey, rows, List.of());
        }
    }

    /** The row that places the submenu titled {@code titleKey} in its parent's rows. */
    public static String submenu(String titleKey) {
        return MenuBarModel.submenu(titleKey);
    }

    /** A menu bar built as the IDE window's is, over its own registry. */
    public static final class Menus {
        private final MainMenuBar bar;

        private Menus(MainMenuBar bar) {
            this.bar = bar;
        }

        /** The bar: in the window on Windows and Linux, the system's on macOS (where it draws nothing in-window). */
        public MenuBar node() {
            return bar.node();
        }

        /** Sets where a grayed row chosen says why instead of running: the ADE window's echo area (KBD-04). */
        public void sayUnavailableIn(java.util.function.Consumer<String> say) {
            bar.setOnUnavailable(say);
        }

        /** Re-reads every row's title and chord: after a keymap or locale change. */
        public void refresh() {
            bar.refresh();
        }

        /**
         * Re-reads whether each row can run: after a card shows or goes. A menu reads it as it opens too, but the
         * macOS system bar may open one without telling.
         */
        public void refreshEnablement() {
            bar.refreshEnablement();
        }

        /** Why {@code id}'s row cannot run now, the sentence it shows; null when it can (tests). */
        @Nullable
        String unavailableSentence(String id) {
            return bar.unavailableSentence(id);
        }

        /** Whether the menus are on the system's menu bar (macOS) rather than in the window. */
        public boolean onSystemMenuBar() {
            return bar.onSystemMenuBar();
        }

        /** Opens the first menu with the keyboard on it (F10 for a keymap that binds F10 elsewhere). */
        public boolean openFirstMenu() {
            return bar.openFirstMenu();
        }
    }

    /**
     * The menu bar of {@code menus}: every row a command of {@code registry}, titled as the command, showing the chord
     * {@code chords} gives for its id, and run through the registry. No ADE command is gated by an IDE feature, so
     * none is grayed by one.
     */
    public static Menus menus(CommandRegistry registry, Supplier<Map<String, String>> chords, List<MenuDef> menus) {
        return menus(registry, chords, menus, id -> null);
    }

    /**
     * As {@link #menus(CommandRegistry, Supplier, List)}, with the rows whose command {@code unavailable} gives a
     * sentence for grayed, saying it as the reason (KBD-04): the Session menu's card commands, which act only while
     * their card shows, and the session header's, which act only on a session they suit.
     */
    public static Menus menus(
            CommandRegistry registry,
            Supplier<Map<String, String>> chords,
            List<MenuDef> menus,
            Function<String, @Nullable String> unavailable) {
        List<MenuBarModel.MenuSpec> table = new ArrayList<>();
        for (MenuDef def : menus) {
            table.add(spec(def));
        }
        Chrome.PaletteGates gates = WindowGates.allOn();
        MainMenuBar bar = new MainMenuBar(
                registry,
                chords,
                () -> gates,
                Chrome.PaletteContext::all,
                id -> {
                    if (registry.get(id).isPresent()) {
                        registry.run(id);
                    }
                },
                table);
        bar.setMoreReasons(id -> reason(unavailable.apply(id)));
        bar.setOwnTitles(AdeChrome::ownTitle);
        bar.refreshEnablement();
        return new Menus(bar);
    }

    /** Where a row's ADE-only menu title lives: {@code ade.menutitle.<id>} in the catalogs. */
    static final String OWN_TITLE = "ade.menutitle.";

    /**
     * Command {@code id}'s menu title in the ADE window, when it has one of its own: "Open Session" for the Session
     * menu's "Session: Open", "Next Session" for the IDE's "Agent: Next Chat" (M6 smoke S11). Null: the command's own
     * menu title. Read at each refresh, so it follows the language. The window's Command Palette shows the same title
     * (ADE UI/UX review 2026-12-11, W1).
     */
    public static @Nullable String ownTitle(String id) {
        String key = OWN_TITLE + id;
        return Messages.keys().contains(key) ? tr(key) : null;
    }

    /** {@code title} and {@code chord} as a tooltip names a command, "Go to Next Waiting (Ctrl+Alt+W)"; alone without. */
    public static String withChord(String title, @Nullable String chord) {
        return CommandTips.withChord(title, chord);
    }

    /** {@code sentence}, why a command cannot run, as the menu bar's reason; null for none. */
    private static Chrome.@Nullable DisabledReason reason(@Nullable String sentence) {
        return sentence == null ? null : Chrome.DisabledReason.saying("ade.why", sentence);
    }

    /** {@code def} as the menu bar's model has it. */
    private static MenuBarModel.MenuSpec spec(MenuDef def) {
        List<String> entries = new ArrayList<>();
        for (String row : def.rows()) {
            entries.add(row == null ? MenuBarModel.SEPARATOR : row);
        }
        List<MenuBarModel.MenuSpec> submenus = new ArrayList<>();
        for (MenuDef sub : def.submenus()) {
            submenus.add(spec(sub));
        }
        return new MenuBarModel.MenuSpec(def.titleKey(), entries, submenus);
    }

    /**
     * Chords by command id, with {@code alias}'s commands showing the chord of the command each stands for: the ADE's
     * Show IDE Window runs on the IDE's Open ADE chord, so its row shows that chord.
     */
    public static Supplier<Map<String, String>> chordsWithAliases(
            Supplier<Map<String, String>> chords, Map<String, String> alias) {
        return () -> {
            Map<String, String> all = new HashMap<>(chords.get());
            alias.forEach((id, standsFor) -> {
                String chord = all.get(standsFor);
                if (chord != null) {
                    all.putIfAbsent(id, chord);
                }
            });
            return all;
        };
    }

    /**
     * The header's Show IDE window: an icon button (the IDE window glyph), flat, out of the Tab order ({@code
     * ade.showIde}, its menu row and the palette reach it, KBD-15), that runs {@code action}. The caller sets its tooltip
     * and accessible name with the chord (TBAR-01, TBAR-03), and sets them again on a keymap change.
     */
    public static Button showIdeButton(Runnable action) {
        Button b = Icons.button(
                Icons.ideWindow(),
                tr("ade.showIde.button"),
                action,
                "flat",
                "button-icon",
                ICON_BUTTON,
                "ade-show-ide");
        b.setFocusTraversable(false);
        return b;
    }

    /** The style class of the ADE's icon buttons (ade.css draws them square, 8 px radius, the glyph muted). */
    public static final String ICON_BUTTON = "ade-icon-button";

    /**
     * Whether a window built now draws its menu bar in its title bar: the setting is on (it starts on) and the OS is
     * Windows or Linux (WIN-03). The same answer the IDE window gets.
     */
    public static boolean extendedWindow(Settings settings) {
        return ExtendedWindow.enabled(settings.isExtendedWindow(), Os.current());
    }

    /**
     * Makes {@code stage} draw its own title bar ({@link StageStyle#EXTENDED}), as the IDE window does when {@link
     * #extendedWindow} says so. Before the stage is first shown; false, and the stage left decorated, when the
     * platform refuses.
     */
    public static boolean extend(Stage stage) {
        try {
            stage.initStyle(StageStyle.EXTENDED);
            return true;
        } catch (RuntimeException e) {
            return false; // shown already, or the platform has no extended decorations: a decorated window
        }
    }

    /**
     * The title bar of an extended window: the menu bar on the left, {@code center} (the window's own header) in the
     * middle, where a drag moves the window, and {@code noDrag} (its buttons) left to their clicks. The system's
     * window buttons keep their place on whichever side the OS puts them.
     */
    public static Region titleBar(MenuBar menuBar, Node center, Node... noDrag) {
        HeaderBar header = new HeaderBar();
        header.getStyleClass().add("window-header");
        HeaderBar.setDragType(menuBar, HeaderDragType.NONE);
        HeaderBar.setDragType(center, HeaderDragType.DRAGGABLE_SUBTREE);
        for (Node n : noDrag) {
            HeaderBar.setDragType(n, HeaderDragType.NONE);
        }
        header.setLeft(menuBar);
        header.setCenter(center);
        header.setLeftSystemPadding(true);
        header.setRightSystemPadding(true);
        return header;
    }

    /**
     * The ADE window's echo area (WIN-16): one line for the last message, red for an error and amber for a warning,
     * that opens the window's Message Log (DIAG-01) on a click, Enter or Space. Every message is kept in the log.
     */
    public static final class EchoArea {
        private final StatusSegment line;
        private final MessageLog log = new MessageLog();
        private final Supplier<@Nullable OverlayHost> host;
        private @Nullable MessageLogPopup popup;

        /** {@code openLog} is what a click runs: the window's {@code view.messageLog} command. */
        public EchoArea(Runnable openLog, Supplier<@Nullable OverlayHost> host) {
            this.host = host;
            this.line = new StatusSegment(openLog);
            line.getStyleClass().addAll("status-message", "ade-echo");
            line.setMinWidth(0);
            line.setAccessibleHelp(tr("statusbar.tip.messageLog"));
            ControlNames.tip(line, tr("statusbar.tip.messageLog"));
            line.setAccessibleText(tr("statusbar.tip.messageLog"));
        }

        /** The label at the status bar's left. */
        public Label node() {
            return line;
        }

        /** Says {@code text} (null or blank clears the line), with the severity its catalog key implies. */
        public void say(@Nullable String text) {
            say(text, StatusSeverity.of(text));
        }

        /** Says {@code text} as {@code severity}: red for an error, amber for a warning; logged either way. */
        public void say(@Nullable String text, MessageLog.Severity severity) {
            String shown = StatusBar.echoLine(text);
            line.setText(shown);
            line.setAccessibleText(shown.isBlank() ? tr("statusbar.tip.messageLog") : null);
            if (!shown.isBlank()) {
                line.announce();
            }
            line.getStyleClass().removeAll("status-echo-warn", "status-echo-error");
            if (severity == MessageLog.Severity.ERROR) {
                line.getStyleClass().add("status-echo-error");
            } else if (severity == MessageLog.Severity.WARN) {
                line.getStyleClass().add("status-echo-warn");
            }
            log.add(text, severity, System.currentTimeMillis());
        }

        /**
         * Keeps {@code text} in the Message Log only, the line left as it is: a fact the window shows elsewhere (the
         * session header's breadcrumb, P9). The Message Log still has every message (DIAG-01).
         */
        public void note(String text) {
            log.add(text, MessageLog.Severity.INFO, System.currentTimeMillis());
        }

        /** The line's text. */
        public String text() {
            String t = line.getText();
            return t == null ? "" : t;
        }

        /** The messages said so far, newest first. */
        public List<MessageLog.Entry> entries() {
            return log.entries();
        }

        /** Opens the Message Log above the line, or closes it when it is open. */
        public void toggleLog() {
            Scene scene = line.getScene();
            Window owner = scene == null ? null : scene.getWindow();
            if (owner == null) {
                return;
            }
            MessageLogPopup shown = popup;
            if (shown == null) {
                shown = new MessageLogPopup();
                OverlayHost overlay = host.get();
                if (overlay != null) {
                    shown.setOverlayHost(overlay);
                }
                popup = shown;
            }
            shown.toggle(owner, line, log);
            log.markRead();
        }

        /** Whether the Message Log is open. */
        public boolean logShown() {
            MessageLogPopup shown = popup;
            return shown != null && shown.isShown();
        }
    }
}
