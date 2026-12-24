package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.config.AdeWindowState;
import org.jspecify.annotations.Nullable;

/**
 * An open ADE window (docs/ade-plan.md, docs/subsystems/ade.md), as {@code ui} sees it, and the contracts between the
 * window and what fills it. The window itself is {@code com.editora.ade.AdeController}; {@code ui} never names it.
 * The window depends on {@code ui}'s chrome ({@link AdeChrome}, {@link CommandPalette}, {@link MessageLog}, …), so a
 * {@code ui} class that named it would close a package cycle (ArchitectureTest). Instead {@code ui} holds the window
 * as this interface, the {@code ui.Ade*} classes that fill it implement or call {@link Content}, {@link Panes} and
 * {@link Echo}, and {@link AdeWindows} gets a window from the {@link AdeWindowOpener} that {@code com.editora.ade}
 * provides (a {@link java.util.ServiceLoader} service, looked up when the first ADE window is asked for).
 *
 * <p>Nothing an IDE-only launch runs loads this type or the ones nested in it: only {@link AdeWindows} and the
 * {@code ui.Ade*} classes it makes name them (AdeClassesNotLoadedTest).
 */
public interface AdeWindow {

    /** What the ADE window asks of the app around it: the IDE, the quit, and its own lifecycle. */
    interface Host {
        /** Shows an IDE window: the one on {@code project} when given, else the one used last (or a new one). */
        void showIde(@Nullable Path project);

        /**
         * Zooms the whole interface, in every window: {@code >0} in, {@code <0} out, {@code 0} back to the default
         * (WIN-12). Saved with the settings. Answers what the echo area says.
         */
        String uiZoom(int direction);

        /** Quits the app, asking about every IDE window's unsaved files as the IDE's own Quit does. */
        void quit();

        /** The window is on screen (its first frame is queued). */
        void shown(AdeWindow window);

        /** The window was closed by the user; it has saved its state already. */
        void closed(AdeWindow window);

        /**
         * The user is closing the window: hides it in the tray instead and returns true when "Closing the ADE window
         * keeps it in the tray" is on and the tray icon is shown (docs/ade-tray.md); false, doing nothing, when the
         * window should close.
         */
        default boolean hideToTray(AdeWindow window) {
            return false;
        }

        /** What fills {@code window}'s sessions sidebar and middle column; asked once, as the window is built. */
        Content content(AdeWindow window);

        /** Opens {@code url} as a window's links do: a page of the user guide in this build's own copy, when it has one. */
        default void openUrl(String url) {}

        /** Opens Report a Problem over {@code owner} (ADE UI/UX review 2026-12-11, W7). */
        default void reportProblem(javafx.stage.Window owner) {}

        /**
         * Opens an IDE window's Settings on AI Agent ▸ ADE sessions over {@code owner} and returns true; false, opening
         * nothing, when no IDE window is open (W4).
         */
        default boolean showAdeSettings(javafx.stage.Window owner) {
            return false;
        }

        /** Shows an IDE window, opening one when none is, and its Settings on AI Agent ▸ ADE sessions (W4). */
        default void showAdeSettingsInIde() {}

        /**
         * The window changed a setting in the shared settings (its View ▸ Toggle Compact Density, P12): saved and
         * applied in every window, an open Settings window included, as a Settings row's change is.
         */
        default void settingChanged() {}
    }

    /**
     * What fills the window's sessions sidebar and its middle column: the agent chats (docs/ade-sessions.md). It lives
     * where the agent sessions are; the window only places it, runs its commands and lists them in its menu.
     */
    interface Content {
        /** The sessions sidebar. */
        Region sidebar();

        /** The middle column: the open chat's transcript and composer, or the empty state. */
        Region center();

        /** The title of the chat shown, for the header and the title bar; empty for none. */
        ReadOnlyStringProperty title();

        /**
         * Where the chat shown works, for the title bar, the header and Show IDE window; null for no chat. Set before
         * {@link #title} changes, so a title change reads the new place (ADE review 2026-12-10, U12).
         */
        default javafx.beans.property.ReadOnlyObjectProperty<@Nullable Place> place() {
            return new javafx.beans.property.SimpleObjectProperty<>();
        }

        /**
         * The IDE | ADE | Hybrid switch for the title bar, in place of the Show IDE window button; {@code showIde} is
         * what its IDE side runs. Null: the window has none, and shows the button.
         */
        default @Nullable Region perspectives(Runnable showIde) {
            return null;
        }

        /** Adds the content's commands to the window's registry; {@code echo} is the window's echo area. */
        void register(CommandRegistry registry, Echo echo);

        /**
         * The rows of the window's Session menu, by command id; {@code null} is a separator, {@link AdeChrome#submenu}
         * places one of {@link #menuSubmenus}.
         */
        List<@Nullable String> menuRows();

        /** The Session menu's submenus, placed by its {@link #menuRows}. */
        default List<AdeChrome.MenuDef> menuSubmenus() {
            return List.of();
        }

        /** The side panes, which follow the chat shown; asked once, as the window is built. */
        Panes panes();

        /**
         * The task list pinned over the chat shown, a region of its own in the region cycle between the transcript and
         * the side pane (ACC-06); null while none shows.
         */
        default @Nullable Region taskCard() {
            return null;
        }

        /**
         * The middle column's regions in the region cycle, in order (ACC-06): the transcript column and the task list
         * pinned over it, or, with the split view open, each side followed by its own task list. Hidden or null ones are
         * skipped.
         */
        default List<@Nullable Region> centerRegions() {
            List<@Nullable Region> out = new ArrayList<>();
            out.add(center());
            out.add(taskCard());
            return out;
        }

        /** The part of the middle column the keyboard goes back to: with the split view open, the focused side. */
        default Region focusedCenter() {
            return center();
        }

        /**
         * How many sessions wait on you (a permission or a question): the header's "⚠ 2 waiting" pill and the title
         * bar say it (ADE UI/UX review 2026-12-11, W5). FX thread.
         */
        default javafx.beans.value.ObservableIntegerValue waiting() {
            return new javafx.beans.property.SimpleIntegerProperty();
        }

        /** Puts what the content keeps in {@code ade-state.json} (the split view) into {@code state}. */
        default void saveState(AdeWindowState state) {}

        /** Shows what {@code state} kept of the content (the split view), as the window is built. */
        default void restoreState(AdeWindowState state) {}

        /**
         * Shows {@code project} in the sessions sidebar, as an IDE window's Open ADE or {@code editora --ade --project}
         * asks: its heading unfolded and its newest chat selected, or the heading when it has none.
         */
        default void openOnProject(Path project) {}

        /**
         * Where in region {@code target} of {@link #centerRegions} the region cycle enters: a side's transcript, past
         * the session header over it; null for the region's first control.
         */
        default @Nullable Region centerEntry(Region target) {
            return null;
        }

        /**
         * Why command {@code id} cannot run now, as the sentence to show, or null when it can or is not the content's.
         * The Session menu grays its row and the palette its line, each saying why (KBD-04): the commands of the
         * transcript's cards, which act only while their card shows (KBD-01), and the session header's, which act only
         * on a session they suit.
         */
        default @Nullable String unavailable(String id) {
            return null;
        }

        /** Sets what runs when an answer of {@link #unavailable} may have changed: the menu bar reads them again. */
        default void setOnAvailabilityChanged(Runnable changed) {}

        /**
         * Sets who hears review mode open (true) and close (false) over the middle column (P8): the window hides the
         * side pane column while it shows and brings it back as it was after.
         */
        default void setOnReviewMode(java.util.function.Consumer<Boolean> changed) {}

        /** Closes review mode when it shows (a side pane asked for, P8); nothing otherwise. */
        default void closeReviewMode() {}

        /** Whether the window may close now: {@code false} keeps it open (the user kept chats that work). */
        boolean mayClose();

        /** The window closed or the app quits: every chat the content runs ends. */
        void dispose();

        /** The settings or the keymap changed: what the content shows from them follows. */
        default void settingsApplied() {}

        /**
         * What the window's jump palette lists besides its commands (Ctrl+K; P10 of
         * docs/ade-redesign-proposals-2026-12-12.md): the sessions, the projects and the transcripts' text. Null: the
         * jump lists the commands only.
         */
        default PaletteJump.@Nullable Source jumpSource() {
            return null;
        }
    }

    /**
     * The side panes (docs/ade-side-panes.md): the column showing one pane, and the stripe of pane buttons. The window
     * says which pane is on screen; only that one does any work.
     */
    interface Panes {
        /** The side pane column: the pane shown under its title, named for a screen reader. */
        Region view();

        /**
         * The stripe of pane buttons, one per pane of {@link AdeWindowState#PANES}; {@code press} is given the pane a
         * button names (the window runs that pane's {@code tool.ade*} command).
         */
        Region stripe(Consumer<String> press);

        /** {@code pane} is on screen now; {@code null}: the column is hidden. Only the pane shown follows the chat. */
        void show(@Nullable String pane);

        /** Moves the keyboard focus into the pane shown. */
        void focus();

        /**
         * Sets what hides the column: the column's hide button and a press of the open pane's stripe button run it, as
         * the IDE's tool window header and stripe do (ADE UI/UX review 2026-12-11, W21).
         */
        default void setOnHide(Runnable hide) {}

        /** The keymap or the language changed: the stripe's names and chords follow (TBAR-03, TBAR-12). */
        default void settingsApplied() {}

        /**
         * Lays out the stripe as {@code layout} says: its buttons in its order, the hidden ones out, and drawn for the
         * window's left or right edge (docs/ade-side-panes.md, "Moving and hiding"). The window places the stripe and
         * the column; this is the stripe's part.
         */
        default void arrange(AdeRailLayout layout) {}

        /**
         * Who hears a layout the stripe itself changed: a button dragged along it, or a row of its right-click menus
         * (Hide from Rail, Move Up, a pane's check). The window keeps it and gives it back through {@link #arrange}.
         */
        default void setOnArrange(Consumer<AdeRailLayout> changed) {}

        /**
         * Sets who hears that the panes follow another session: its catalog record id, each time it changes to another
         * session (never for none). The window shows that session's pane as it was left, or closes it for a session
         * it has no memory of (P7 of docs/ade-redesign-proposals-2026-12-12.md). Told at once of the session followed
         * now, when there is one.
         */
        default void setOnSession(Consumer<String> session) {}
    }

    /** The window's echo area, at the left of its status bar (WIN-16). */
    interface Echo {
        /** Says {@code text} (null clears it). */
        void say(@Nullable String text);

        /** Says {@code text} with a link labelled {@code action} that runs {@code run} once (Undo, CONF-07). */
        void sayWithAction(String text, String action, Runnable run);

        /**
         * Clears the line if it still says {@code text}: a chat's line once that chat is no longer shown (ADE re-check
         * 2026-12-11, observation 1). A line said since stays.
         */
        default void unsay(String text) {}

        /** Says {@code text} as an error: in red, and counted in the Message Log (WIN-16). */
        default void error(String text) {
            say(text);
        }

        /** Says {@code text} as a warning: in amber (WIN-16). */
        default void warn(String text) {
            say(text);
        }

        /**
         * Keeps {@code text} in the Message Log without showing it on the line: a fact the session header shows already
         * ("Worktree on agent/x, cut from main." is the breadcrumb's tooltip; P9). Said on the line where there is no
         * header to show it.
         */
        default void note(String text) {
            say(text);
        }
    }

    /**
     * Where a chat works: {@code folder}, its worktree when it has one, else its project; {@code project}, its project
     * folder. Either is null for a chat with none.
     */
    record Place(@Nullable Path folder, @Nullable Path project) {}

    /**
     * Moves the side pane column and its rail to the window's other edge; the sessions sidebar takes the edge they
     * leave (docs/ade-side-panes.md, "Moving and hiding").
     */
    String PANES_OTHER_SIDE = "ade.panes.moveToOtherSide";

    /** Shows or hides the rail of side pane buttons (TBAR-18's toggle, for the rail). */
    String TOGGLE_RAIL = "ade.panes.toggleRail";

    /** Puts every rail button back, in the default order, with the rail shown at the right edge. */
    String RESET_PANE_LAYOUT = "ade.panes.resetLayout";

    /** Shows or hides the rail button of the side pane on screen. */
    String TOGGLE_RAIL_BUTTON = "ade.panes.toggleRailButton";

    /** Moves the rail button of the side pane on screen one place up. */
    String RAIL_BUTTON_UP = "ade.panes.moveButtonUp";

    /** Moves the rail button of the side pane on screen one place down. */
    String RAIL_BUTTON_DOWN = "ade.panes.moveButtonDown";

    /** The command that shows or hides side pane {@code pane} ({@code tool.adePlan} for {@code plan}; TABS-13). */
    static String paneCommand(String pane) {
        return "tool.ade" + Character.toUpperCase(pane.charAt(0)) + pane.substring(1);
    }

    /** The window's stage. */
    Stage stage();

    /** The folder the window was opened on, or {@code null}. */
    @Nullable
    Path project();

    /** Whether the window was closed (by the user, its Close command, or a quit). */
    boolean isClosed();

    /**
     * Brings the window to the front, on {@code project} when one is given (an IDE's Open ADE, a second {@code
     * editora --ade --project X}). Before it is built, the project is kept for the build.
     */
    void focus(@Nullable Path project);

    /** What fills the sidebar and the middle column; {@code null} until the window is built. */
    @Nullable
    Content content();

    /** The overlay layer cards are shown in: pickers a content's commands open go there too. */
    OverlayHost overlay();

    /** Settings were applied (a keymap, locale or theme change): the window reads them again. */
    void settingsApplied();

    /** At a quit: the window's state is queued for the config writer, which the exit waits for. */
    void saveForQuit();
}
