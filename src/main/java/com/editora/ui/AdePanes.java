package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.project.DebugModel;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's side panes (docs/ade-side-panes.md): the column that shows one pane under its title, and the stripe
 * of pane buttons beside it. The window says which pane is on screen ({@link #show}); the sessions say which chat is
 * shown and the folder it works in ({@link #follow}). Only the pane on screen follows that chat's
 * {@link TranscriptModel} and folder: every other pane, and every pane while the column is hidden, is attached to no
 * model, watches nothing, and does no work per event.
 *
 * <p>A pane is built the first time it shows (PERF-14/15). All ten are real: Diff, Plan (with the task lists the
 * Tasks pane had, W19), Terminal, Files, Run, Problems, PR (built only once {@link #prParts} gave it its parts),
 * Preview, History (built only once {@link #setHistoryHost} gave it its host), Git and Debug (docs/ade-debugger.md
 * §2e). A pane that needs more than the transcript and folder (the Diff pane) gets the chat's whole
 * {@link AdePane.Context}.
 *
 * <p>The column's title row has a hide button, and a press of the open pane's stripe button hides the column, as the
 * IDE's tool windows do (W21). A failing test, a problem or a failed check is handed to the agent with
 * {@link #ASK_AGENT}: the pane drafts a prompt in the session's composer, which the user reads and sends (W24). FX
 * thread.
 */
final class AdePanes implements AdeWindow.Panes {

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");

    /** Command ids of the panes' own commands; the panes' row menus run them. Titles are {@code command.<id>}. */
    static final String COPY_TASK = "ade.plan.copyTask";

    static final String COPY_PLAN = "ade.plan.copyPlan";
    static final String COPY_TASK_LIST = "ade.tasks.copyList";
    /** The folder panes' commands: each acts on the pane that shows. */
    static final String OPEN_IN_IDE = "ade.pane.openInIde";

    static final String OPEN_SELECTED = "ade.pane.openSelected";
    static final String COPY_SELECTED = "ade.pane.copySelected";
    static final String REFRESH_FILES = "ade.files.refresh";
    static final String OPEN_IN_PREVIEW = "ade.files.openInPreview";
    /** Puts the Files viewer's selection in the composer, with its path and lines (T4 of docs/ade-ide-tools.md). */
    static final String QUOTE_IN_COMPOSER = "ade.files.quote";
    /** Reads the Git pane's repository again. */
    static final String REFRESH_GIT = "ade.git.refresh";
    /**
     * Copies the last reply of the chat shown, as Markdown: the transcript cards' Copy row (MENU-05) from the keyboard
     * and the palette (KBD-01). Registered with the panes' commands, which act on the same chat, until the session
     * commands leave {@code AdeSessions}.
     */
    static final String COPY_LAST_REPLY = "ade.transcript.copyLastReply";

    /**
     * Ask the Agent (W24): the row selected in the pane shown — a failing test with its stack, a problem with its file
     * and line, a failed check with its log — drafted as a prompt in the shown session's composer, never sent.
     */
    static final String ASK_AGENT = "ade.pane.askAgent";

    /** The History pane's row commands (docs/ade-history.md): they act on its selected row while it shows. */
    static final String HISTORY_SHOW = "ade.history.show";

    static final String HISTORY_OPEN = "ade.history.open";
    static final String HISTORY_DRAFT = "ade.history.useAsDraft";
    static final String HISTORY_COPY = "ade.history.copy";
    static final String HISTORY_REFRESH = "ade.history.refresh";

    /** Ignore for Auto-fix (D12): the check selected in the PR pane, or Watch for Auto-fix when it is ignored. */
    static final String AUTOFIX_IGNORE_CHECK = "ade.autofix.ignoreCheckRow";

    /** The PR pane's selected commit: the transcript scrolls to the turn that made it (T10 of docs/ade-ide-tools.md). */
    static final String SHOW_COMMIT_TURN = "ade.pr.showCommitTurn";

    /** The terminal's way out (Shift+Escape in most keymaps): it always reaches the window from a shell. */
    static final String TERMINAL_OUT = "terminal.focusEditor";

    private final KeymapManager keymap;
    private final AdePaneHost host;
    /** What the Diff pane needs from the window; null builds it as a placeholder (tests of other panes). */
    private final AdeDiffPane.@Nullable Host diffHost;

    private @Nullable CommandRegistry registry;
    private final BorderPane column = new BorderPane();
    private final Label heading = new Label();
    /** The column's hide button, at the right of its title (W21). */
    private final Button hide = new Button();

    /** What hides the column: the window's (W21); nothing until it is set (tests of the panes alone). */
    private Runnable onHide = () -> {};

    /** The rail as the window laid it out last ({@link #arrange}): its order, hidden buttons, edge. */
    private AdeRailLayout layout = AdeRailLayout.DEFAULT;

    /** Who hears a layout the rail itself changed (a drag, a menu row): the window's; nothing until it is set. */
    private Consumer<AdeRailLayout> onArrange = changed -> {};

    /** The rail, once the window asked for it ({@link #stripe}). */
    private @Nullable VBox stripe;

    /** The pane whose rail button is being dragged, or null. */
    private @Nullable String dragging;

    /** Where Attach Selection to Prompt puts terminal text: the shown session's composer (G12); null: nothing taken. */
    private Consumer<@Nullable AgentMention> attachToPrompt = mention -> {};

    /** What the History pane reads and does; null builds it as a placeholder (tests of other panes). */
    private AdeHistoryPane.@Nullable Host historyHost;

    /** Where Ask the Agent puts its prompt: the shown session's composer, as a draft (W24). */
    private Consumer<String> askAgent = prompt -> {};

    /** What the PR pane's commit rows do in the window (T10); nothing until the window sets it (tests). */
    private AdePrPane.CommitActions commitActions = AdePrPane.CommitActions.NONE;

    private final Map<String, AdePane> built = new LinkedHashMap<>();
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    /** Each stripe button's busy badge, shown while its pane has something under way (TABS-22). */
    private final Map<String, ProgressIndicator> badges = new LinkedHashMap<>();

    /** The number badges of the stripe buttons whose pane counts something ({@link AdePane#count}), once built. */
    private final Map<String, Label> counts = new LinkedHashMap<>();

    /** How wide a one-digit rail badge is at 100 %: a wider one goes under its icon ({@link #badged}). */
    private static final double RAIL_BADGE_ONE_DIGIT = 16;

    /** The rail's badges for the session shown (P7); null until the window asks for them ({@link #railBadges}). */
    private @Nullable AdePaneBadges rail;

    /** Each stripe button's rail badge (P7): a count, a short text or a dot, hidden while its pane has none. */
    private final Map<String, Label> railBadges = new LinkedHashMap<>();

    /**
     * Untested changes of the session shown (T2 of docs/ade-ide-tools.md): read once for the Run pane's section, the
     * Diff pane's gutter and the Run rail badge, only while one of them listens.
     */
    private final AdeUntestedWatch untested;

    /** Who hears that the panes follow another session (the window, P7). */
    private Consumer<String> onSession = id -> {};

    /** The session followed last, by record id; null before the first. */
    private @Nullable String sessionId;

    private @Nullable String shown;
    private AdePane.@Nullable Context chat;
    /** What the PR pane reads and does; null builds it as a placeholder (tests of other panes). */
    private @Nullable AdePrWatch prWatch;

    private @Nullable AdePrHost prHost;
    private @Nullable Consumer<AdePrWatch.Snapshot> openPr;
    private @Nullable AdeAutofixSwitch autofix;
    private boolean disposed;
    /** Where a comment written on the Plan pane goes: to the chat shown's agent, as a prompt. */
    private Consumer<String> planComments = prompt -> {};

    /** The app's Decisions, which the Plan pane shows (H9); null until the window sets them. */
    private @Nullable AdeDecisions decisions;

    /** Panes with no folder services, IDE or shells (tests of the Plan and Tasks panes). */
    AdePanes(KeymapManager keymap) {
        this(keymap, AdePaneHost.NONE, null);
    }

    /** Panes with the Diff pane's window parts and no folder services (tests of the Diff pane). */
    AdePanes(KeymapManager keymap, AdeDiffPane.@Nullable Host diffHost) {
        this(keymap, AdePaneHost.NONE, diffHost);
    }

    /** Panes with folder services, IDE and shells, and no Diff pane (tests of the folder panes). */
    AdePanes(KeymapManager keymap, AdePaneHost host) {
        this(keymap, host, null);
    }

    AdePanes(KeymapManager keymap, AdePaneHost host, AdeDiffPane.@Nullable Host diffHost) {
        this.keymap = keymap;
        this.host = host;
        this.diffHost = diffHost;
        this.untested = new AdeUntestedWatch(diffHost == null ? null : diffHost::changes, host);
        heading.getStyleClass().add("ade-column-title");
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setMinWidth(0);
        HBox.setHgrow(heading, Priority.ALWAYS);
        hide.setGraphic(Icons.closeSmall());
        hide.getStyleClass().addAll("button-icon", "flat", "ade-pane-hide");
        hide.setFocusTraversable(false); // a toolbar's button: the pane's key and the stripe reach it too (TBAR-02)
        hide.setOnAction(e -> onHide.run());
        nameHide();
        HBox title = UiZoom.spacing(new HBox(heading, hide), 6);
        title.setAlignment(Pos.CENTER_LEFT);
        column.setTop(UiZoom.padding(title, 12, 8, 4, 12));
        column.getStyleClass().add("ade-panes");
        column.setAccessibleRole(AccessibleRole.PARENT);
        // A pane taller than the column never draws past it: over the window's title bar, or under the composer.
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(column.widthProperty());
        clip.heightProperty().bind(column.heightProperty());
        column.setClip(clip);
    }

    /**
     * Gives the PR pane its parts: the window's {@link AdePrWatch} of the shown chat, the host it opens the IDE
     * through, Open PR, and the Auto-fix switches. Before it is built.
     */
    void prParts(
            AdePrWatch watch, AdePrHost host, Consumer<AdePrWatch.Snapshot> open, @Nullable AdeAutofixSwitch autofix) {
        this.prWatch = watch;
        this.prHost = host;
        this.openPr = open;
        this.autofix = autofix;
        AdePaneBadges badges = rail;
        if (badges != null) {
            badges.watch(watch);
        }
    }

    /**
     * Gives the stripe its rail badges (P7 of docs/ade-redesign-proposals-2026-12-12.md): what the Diff, Problems,
     * Run, PR and Plan panes have for the session shown, read cheaply while they are closed ({@link AdePaneBadges}).
     * The window's panes have them; tests of a pane alone do not, so the panes' transcript views are all they count.
     */
    void railBadges() {
        if (rail != null) {
            return;
        }
        AdePaneBadges badges = new AdePaneBadges(host, this::drawRail);
        rail = badges;
        untested.listen(badges::untested); // the badge lives as long as the window
        AdePrWatch watch = prWatch;
        if (watch != null) {
            badges.watch(watch);
        }
        badges.follow(chat);
    }

    /** The rail's badges, or null when the panes have none (tests). */
    @Nullable
    AdePaneBadges rail() {
        return rail;
    }

    @Override
    public Region view() {
        return column;
    }

    @Override
    public Region stripe(Consumer<String> press) {
        VBox stripe = UiZoom.spacing(new VBox(), 8);
        stripe.getStyleClass().addAll("tool-stripe", "tool-stripe-vertical", "tool-stripe-right");
        stripe.setAlignment(Pos.TOP_CENTER);
        stripe.setAccessibleRole(AccessibleRole.TOOL_BAR);
        stripe.setAccessibleText(tr("ade.panes.stripe"));
        // The rail keeps its width with every button hidden, so its right-click menu can bring one back.
        UiZoom.follow(stripe, () -> stripe.setMinWidth(UiZoom.px(RAIL_MIN_WIDTH)));
        for (String pane : AdeWindowState.PANES) {
            Button button = new Button();
            button.setGraphic(badged(pane, icon(pane)));
            button.getStyleClass().addAll("tool-stripe-button", "flat", "ade-pane-button");
            button.setFocusTraversable(false); // TBAR-02: its command and the Window menu reach it
            name(pane, button);
            button.setOnAction(e -> press(pane, press));
            button.setContextMenu(stripeMenu(pane, press));
            button.pseudoClassStateChanged(OPEN, pane.equals(shown));
            dragAlongRail(pane, button);
            buttons.put(pane, button);
        }
        // A right-click on the rail's empty space: which buttons it shows, its edge, hide it, reset it.
        ContextMenu railMenu = new ContextMenu();
        railMenu.setOnShowing(e -> railMenu.getItems().setAll(layoutRows()));
        stripe.setOnContextMenuRequested(e -> {
            if (!(e.getTarget() instanceof Node n && inButton(n))) {
                railMenu.getItems().setAll(layoutRows());
                railMenu.show(stripe, e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
        dropOnRailEnd(stripe);
        this.stripe = stripe;
        drawLayout();
        return stripe;
    }

    /** The narrowest the rail gets at 100 %, with no button on it: its width in ade.css, room for a plan's "10/12". */
    private static final double RAIL_MIN_WIDTH = 44;

    @Override
    public void arrange(AdeRailLayout next) {
        layout = next;
        drawLayout();
    }

    @Override
    public void setOnArrange(Consumer<AdeRailLayout> changed) {
        this.onArrange = changed;
    }

    /** The rail as the window laid it out last (tests). */
    AdeRailLayout layout() {
        return layout;
    }

    /** The rail's buttons in {@link #layout}'s order, without the hidden ones, drawn for its edge. */
    private void drawLayout() {
        VBox rail = stripe;
        if (rail == null) {
            return;
        }
        List<Node> next = new java.util.ArrayList<>();
        for (String pane : layout.shown()) {
            Button button = buttons.get(pane);
            if (button != null) {
                next.add(button);
            }
        }
        if (!rail.getChildren().equals(next)) {
            rail.getChildren().setAll(next);
        }
        rail.getStyleClass().removeAll("tool-stripe-left", "tool-stripe-right");
        rail.getStyleClass().add(layout.left() ? "tool-stripe-left" : "tool-stripe-right");
    }

    /** The rail's buttons top to bottom, as they show now (tests). */
    List<String> railButtons() {
        VBox rail = stripe;
        List<String> out = new java.util.ArrayList<>();
        if (rail != null) {
            for (Node n : rail.getChildren()) {
                for (Map.Entry<String, Button> e : buttons.entrySet()) {
                    if (e.getValue() == n) {
                        out.add(e.getKey());
                    }
                }
            }
        }
        return out;
    }

    /** Whether {@code n} is one of the rail's buttons, or inside one. */
    private boolean inButton(Node n) {
        for (Node at = n; at != null; at = at.getParent()) {
            if (at instanceof Button b && buttons.containsValue(b)) {
                return true;
            }
        }
        return false;
    }

    /** Lays the rail out as {@code next} and tells the window, which keeps it: a drag or a menu row. */
    private void rearrange(AdeRailLayout next) {
        if (next.equals(layout)) {
            return;
        }
        layout = next;
        drawLayout();
        onArrange.accept(next);
    }

    /**
     * Pane {@code pane}'s button dropped on {@code target}'s, before it or after ({@code after}): a drag along the
     * rail. Package-private for tests, which cannot drag.
     */
    void dropOnRail(String pane, String target, boolean after) {
        rearrange(layout.dropped(pane, target, after));
    }

    /**
     * Lets {@code button} be dragged along the rail to another place, with the IDE stripe's feedback (TABS-17): the
     * button dragged dims, and the button under the pointer shows an accent line on the side it would land.
     */
    private void dragAlongRail(String pane, Button button) {
        button.setOnDragDetected(e -> {
            javafx.scene.input.Dragboard db = button.startDragAndDrop(javafx.scene.input.TransferMode.MOVE);
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(RAIL_DRAG + pane);
            db.setContent(content);
            javafx.scene.SnapshotParameters params = new javafx.scene.SnapshotParameters();
            params.setFill(javafx.scene.paint.Color.TRANSPARENT);
            db.setDragView(button.snapshot(params, null), e.getX(), e.getY());
            button.getStyleClass().add("tool-stripe-button-dragging");
            dragging = pane;
            e.consume();
        });
        button.setOnDragOver(e -> {
            String src = dragged(e.getDragboard());
            if (src != null && !src.equals(pane)) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
                dropMarker(button, e.getY() > button.getHeight() / 2);
            }
            e.consume(); // the button offers a place: the rail's own handler (last place) never hears it
        });
        button.setOnDragExited(e -> dropMarker(button, null));
        button.setOnDragDropped(e -> {
            dropMarker(button, null);
            String src = dragged(e.getDragboard());
            boolean ok = false;
            if (src != null && !src.equals(pane)) {
                dropOnRail(src, pane, e.getY() > button.getHeight() / 2);
                ok = true;
            }
            e.setDropCompleted(ok);
            e.consume();
        });
        button.setOnDragDone(e -> {
            button.getStyleClass().remove("tool-stripe-button-dragging");
            dragging = null;
            buttons.values().forEach(b -> dropMarker(b, null));
        });
    }

    /** A drop on the rail's empty space, below its last button: the button dragged goes last. */
    private void dropOnRailEnd(VBox rail) {
        rail.setOnDragOver(e -> {
            if (dragged(e.getDragboard()) != null) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
            }
            e.consume();
        });
        rail.setOnDragDropped(e -> {
            String src = dragged(e.getDragboard());
            if (src != null) {
                rearrange(layout.droppedAtEnd(src));
            }
            e.setDropCompleted(src != null);
            e.consume();
        });
    }

    /** What a rail drag carries before the pane's id, so a drag from anywhere else is not taken for one. */
    private static final String RAIL_DRAG = "editora-ade-rail:";

    /** The pane a drag from this rail carries, or null for any other drag. */
    private @Nullable String dragged(javafx.scene.input.Dragboard db) {
        if (!db.hasString() || !db.getString().startsWith(RAIL_DRAG)) {
            return null;
        }
        String pane = db.getString().substring(RAIL_DRAG.length());
        return pane.equals(dragging) && buttons.containsKey(pane) ? pane : null;
    }

    /** The accent line on {@code button}'s bottom edge ({@code after}), its top, or none ({@code null}). */
    private static void dropMarker(Button button, @Nullable Boolean after) {
        button.getStyleClass().removeAll("tool-drop-top", "tool-drop-bottom");
        if (after != null) {
            button.getStyleClass().add(after ? "tool-drop-bottom" : "tool-drop-top");
        }
    }

    /**
     * The layout rows of the rail's right-click menus: a check per pane for its button, the rail's edge, Hide Rail and
     * Reset Layout. Each row does what its command in Window ▸ Side Panes does, and shows that command's chord.
     */
    private List<MenuItem> layoutRows() {
        javafx.scene.control.Menu each = new javafx.scene.control.Menu(tr("ade.rail.menu.buttons"));
        for (String pane : layout.order()) {
            javafx.scene.control.CheckMenuItem check = new javafx.scene.control.CheckMenuItem(paneTitle(pane));
            check.setSelected(layout.onRail(pane));
            check.setOnAction(e -> rearrange(layout.withButton(pane, check.isSelected())));
            each.getItems().add(check);
        }
        MenuItem side = MenuChords.tag(
                new MenuItem(tr(layout.left() ? "ade.rail.menu.moveRight" : "ade.rail.menu.moveLeft")),
                AdeWindow.PANES_OTHER_SIDE);
        side.setOnAction(e -> rearrange(layout.withLeft(!layout.left())));
        MenuItem hideRail = MenuChords.tag(new MenuItem(tr("ade.rail.menu.hideRail")), AdeWindow.TOGGLE_RAIL);
        hideRail.setOnAction(e -> rearrange(layout.withVisible(false)));
        MenuItem reset = MenuChords.tag(new MenuItem(tr("ade.rail.menu.reset")), AdeWindow.RESET_PANE_LAYOUT);
        RowReasons.when(reset, !layout.isDefault(), "ade.rail.isDefault");
        reset.setOnAction(e -> rearrange(AdeRailLayout.DEFAULT));
        return List.of(each, new javafx.scene.control.SeparatorMenuItem(), side, hideRail, reset);
    }

    /**
     * {@code icon} with a small spinner on its lower-right corner while pane {@code pane} has something under way
     * (TABS-22, M6 audit P11), laid over the icon so the button keeps its size, as the IDE's stripe does; and its rail
     * badge, over the icon's top-right corner, or under the icon when it is wider than one digit ("2/4", "12", "↑2").
     */
    private Node badged(String pane, Node icon) {
        StackPane box = new StackPane(icon);
        // The icon's size whatever a badge says: a wide pill in the box pushed the icon aside.
        UiZoom.minSize(box, 16, 16);
        UiZoom.prefSize(box, 16, 16);
        UiZoom.maxSize(box, 16, 16);
        Label railBadge = new Label();
        railBadge.getStyleClass().add("ade-rail-badge");
        railBadge.setMouseTransparent(true);
        railBadge.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        railBadge.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(railBadge, Pos.TOP_RIGHT);
        railBadge.setVisible(false);
        box.getChildren().add(railBadge);
        railBadges.put(pane, railBadge);
        ProgressIndicator badge = RunPanel.busySpinner();
        badge.getStyleClass().add("tool-stripe-busy");
        UiZoom.minSize(badge, 12, 12);
        UiZoom.prefSize(badge, 12, 12);
        UiZoom.maxSize(badge, 12, 12);
        badge.setMouseTransparent(true);
        UiZoom.follow(badge, () -> badge.setTranslateX(UiZoom.px(5)));
        // A pill wider than one digit's would cover the icon, or run off the rail: the icon moves up and the pill goes
        // under it, centred, both inside the button. By translation, so the button and the rail keep their layout.
        Runnable place = () -> {
            boolean under = railBadge.getWidth() > UiZoom.px(RAIL_BADGE_ONE_DIGIT);
            double lift = under ? UiZoom.px(-8) : 0;
            icon.setTranslateY(lift);
            badge.setTranslateY(UiZoom.px(5) + lift);
            railBadge.setTranslateX(under ? (railBadge.getWidth() - UiZoom.px(16)) / 2 : UiZoom.px(2));
            railBadge.setTranslateY(UiZoom.px(under ? 9 : -6));
        };
        UiZoom.follow(railBadge, place);
        railBadge.widthProperty().addListener((o, was, now) -> place.run());
        StackPane.setAlignment(badge, Pos.BOTTOM_RIGHT);
        badge.setManaged(true);
        badge.setVisible(false); // hidden, it stops animating; bound to its pane's busy once the pane is built
        box.getChildren().add(badge);
        badges.put(pane, badge);
        return box;
    }

    /**
     * Pane {@code pane}'s number on its stripe button's upper-right corner while its {@link AdePane#count} is above
     * zero, and in the button's name for a screen reader. Made when the pane is first built: a pane that counts nothing
     * adds nothing to the stripe.
     */
    private void countBadge(String pane, AdePane built, ProgressIndicator busyBadge) {
        javafx.beans.value.ObservableIntegerValue n = built.count();
        if (n == null || !(busyBadge.getParent() instanceof StackPane box)) {
            return;
        }
        Label count = new Label();
        count.getStyleClass().add("tool-stripe-problem-count");
        count.setMouseTransparent(true);
        count.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        UiZoom.follow(count, () -> {
            count.setTranslateX(UiZoom.px(6));
            count.setTranslateY(UiZoom.px(-6));
        });
        StackPane.setAlignment(count, Pos.TOP_RIGHT);
        Runnable show = () -> {
            int c = n.get();
            count.setText(c > 99 ? "99+" : String.valueOf(c));
            count.setVisible(c > 0);
            Button button = buttons.get(pane);
            if (button != null) {
                name(pane, button);
            }
        };
        n.addListener((o, was, now) -> show.run());
        box.getChildren().add(count);
        counts.put(pane, count);
        show.run();
    }

    /**
     * A stripe button's right-click menu (TBAR-12): Hide while its pane shows, else Show, with the chord of the pane's
     * {@code tool.ade*} command; then Hide from Rail, Move Up and Move Down for this button, and the rail's own rows
     * ({@link #layoutRows}). TBAR-12's Open in Split has no place here: the window shows one pane at a time.
     */
    private ContextMenu stripeMenu(String pane, Consumer<String> press) {
        MenuItem toggle = MenuChords.tag(new MenuItem(), AdeWindow.paneCommand(pane));
        toggle.setOnAction(e -> press(pane, press));
        MenuItem off = new MenuItem(tr("ade.rail.menu.hideButton"));
        off.setOnAction(e -> rearrange(layout.withButton(pane, false)));
        MenuItem up = new MenuItem(tr("ade.rail.menu.moveUp"));
        up.setOnAction(e -> rearrange(layout.moved(pane, -1)));
        MenuItem down = new MenuItem(tr("ade.rail.menu.moveDown"));
        down.setOnAction(e -> rearrange(layout.moved(pane, 1)));
        ContextMenu menu = new ContextMenu(toggle);
        menu.setOnShowing(e -> {
            boolean hide = pane.equals(shown);
            toggle.setText(tr(hide ? "toolwindow.hide" : "ade.pane.menu.show"));
            toggle.setGraphic(hide ? Icons.closeSmall() : icon(pane)); // Hide as the pane header's own button draws it
            RowReasons.set(up, layout.canMove(pane, -1) ? null : tr("ade.rail.alreadyFirst", paneTitle(pane)));
            RowReasons.set(down, layout.canMove(pane, 1) ? null : tr("ade.rail.alreadyLast", paneTitle(pane)));
            List<MenuItem> rows = new java.util.ArrayList<>(List.of(
                    toggle,
                    new javafx.scene.control.SeparatorMenuItem(),
                    off,
                    up,
                    down,
                    new javafx.scene.control.SeparatorMenuItem()));
            rows.addAll(layoutRows());
            menu.getItems().setAll(rows);
        });
        return menu;
    }

    /**
     * A press of pane {@code pane}'s stripe button, or its menu row: hides the column when the pane shows, as the IDE's
     * stripe does, else runs the pane's command ({@code press}). The command alone would focus a shown pane that does
     * not have the focus (W21), and a stripe button never has it.
     */
    private void press(String pane, Consumer<String> press) {
        if (pane.equals(shown)) {
            onHide.run();
        } else {
            press.accept(pane);
        }
    }

    @Override
    public void setOnHide(Runnable hide) {
        this.onHide = hide;
    }

    /** Hides the column, as its hide button does; nothing while it is hidden (O7: an objective's Overview). */
    void hide() {
        if (shown != null) {
            onHide.run();
        }
    }

    /** The hide button's tooltip and name: Hide, with the shown pane's key, which hides it from inside it (W21). */
    private void nameHide() {
        String pane = shown;
        String chord = pane == null ? null : keymap.displayChord(AdeWindow.paneCommand(pane));
        Icons.name(hide, CommandTips.withChord(tr("ade.pane.hide"), chord));
    }

    /** A stripe button's tooltip and accessible name: its pane's title and the chord of the command that toggles it. */
    private void name(String pane, Button button) {
        String name = CommandTips.withChord(paneTitle(pane), keymap.displayChord(AdeWindow.paneCommand(pane)));
        AdePane built = this.built.get(pane);
        javafx.beans.value.ObservableIntegerValue n = built == null ? null : built.count();
        if (n != null && n.get() > 0) {
            name = tr("ade.pane.count", name, n.get());
        }
        AdePaneBadges badges = rail;
        AdePaneBadges.Badge badge = badges == null ? null : badges.badge(pane);
        if (badge != null) {
            name = tr("ade.rail.named", name, badge.said()); // in words, not by its colour alone (ACC-05)
        }
        Icons.name(button, name);
    }

    /**
     * Draws the rail's badges as {@link #rail} counts them now: each button's pill, text or dot, coloured by its tone,
     * and its name. A static change; P11 owns any motion. FX thread.
     */
    private void drawRail() {
        AdePaneBadges badges = rail;
        for (Map.Entry<String, Label> e : railBadges.entrySet()) {
            Label label = e.getValue();
            AdePaneBadges.Badge badge = badges == null ? null : badges.badge(e.getKey());
            label.setVisible(badge != null);
            label.setText(badge == null ? "" : badge.text());
            javafx.collections.ObservableList<String> classes = label.getStyleClass();
            for (AdePaneBadges.Tone tone : AdePaneBadges.Tone.values()) {
                AdeRowIndicators.styleClass(classes, tone.styleClass(), badge != null && badge.tone() == tone);
            }
            AdeRowIndicators.styleClass(classes, "ade-rail-dot", badge != null && badge.dot());
            Button button = buttons.get(e.getKey());
            if (button != null) {
                name(e.getKey(), button);
            }
        }
    }

    /** The rail badge on pane {@code id}'s stripe button (tests). */
    @Nullable
    Label railBadge(String id) {
        return railBadges.get(id);
    }

    @Override
    public void setOnSession(Consumer<String> session) {
        this.onSession = session;
        String id = sessionId;
        if (id != null) {
            session.accept(id);
        }
    }

    /**
     * The keymap, the language, the theme or a terminal setting changed: the stripe buttons' names and chords, and the
     * shown pane's title, are read again (TBAR-03, TBAR-12; M6 audit P10, P15), and every built pane hears it (the
     * Terminal pane's terminals take the new font and colours, ADE review 2026-12-10, T7).
     */
    @Override
    public void settingsApplied() {
        for (Map.Entry<String, Button> e : buttons.entrySet()) {
            name(e.getKey(), e.getValue());
        }
        built.values().forEach(AdePane::settingsApplied);
        String pane = shown;
        if (pane != null) {
            heading.setText(paneTitle(pane));
            column.setAccessibleText(paneTitle(pane));
        }
        nameHide();
    }

    /**
     * Shows the Preview pane on the chat shown and opens {@code url} in the chat's tab, as an address the user opened
     * (docs/ade-browser.md, "Links to the rest of Editora"): Running's Open, a transcript's link to this computer.
     */
    public void preview(String url) {
        show(PREVIEW);
        if (built.get(PREVIEW) instanceof AdePreviewPane pane) {
            pane.open(url);
        }
    }

    /**
     * Shows HTML page {@code file} of {@code folder} in the Preview pane: served on this computer by the HTML preview's
     * live-reload server (off the FX thread), so it reloads as the agent writes the folder's files. A folder the server
     * refuses (a home or temporary folder) says so in the pane.
     */
    void previewHtml(Path folder, Path file) {
        host.scans().execute(() -> {
            String url = host.serveHtml(folder, file);
            javafx.application.Platform.runLater(() -> {
                if (url != null) {
                    preview(url);
                    return;
                }
                show(PREVIEW);
                if (built.get(PREVIEW) instanceof AdePreviewPane pane) {
                    pane.say(tr("ade.previewPane.htmlRefused", String.valueOf(file.getFileName())));
                }
            });
        });
    }

    /** The Preview pane's id. */
    static final String PREVIEW = "preview";

    @Override
    public void show(@Nullable String pane) {
        if (disposed || Objects.equals(pane, shown)) {
            return;
        }
        String was = shown;
        if (was != null) {
            AdePane old = built.get(was);
            if (old != null) {
                old.follow(null); // a pane off screen listens to nothing
            }
        }
        shown = pane;
        for (Map.Entry<String, Button> e : buttons.entrySet()) {
            e.getValue().pseudoClassStateChanged(OPEN, e.getKey().equals(pane));
        }
        if (pane == null) {
            return;
        }
        AdePane now = built.computeIfAbsent(pane, this::build);
        ProgressIndicator badge = badges.get(pane);
        if (badge != null && !badge.visibleProperty().isBound()) {
            badge.visibleProperty().bind(now.busy());
            countBadge(pane, now, badge);
        }
        heading.setText(paneTitle(pane));
        column.setAccessibleText(paneTitle(pane));
        nameHide();
        column.setCenter(withPart(pane, now.view()));
        now.followChat(chat);
    }

    @Override
    public void focus() {
        String pane = shown;
        AdePane now = pane == null ? null : built.get(pane);
        if (now != null) {
            // A pane shown in this same event has no skins yet (they come with the next pulse), so a control that
            // a skin puts in the scene, such as the Files tree inside its split, could not take the focus.
            column.applyCss();
            now.focus();
        }
    }

    /** Adds the panes' commands to the window's registry: each acts on its pane when that pane shows. */
    void register(CommandRegistry registry) {
        this.registry = registry;
        // While review mode shows, the Diff pane's commands act on its wide diff (P8).
        AdeDiffPane.register(
                registry,
                () -> review instanceof AdeReviewMode mode
                        ? mode.diff()
                        : shownPane() instanceof AdeDiffPane diff ? diff : null);
        AdeRunTestPane.register(registry, () -> shownPane() instanceof AdeRunTestPane run ? run : null);
        AdePreviewPane.register(registry, () -> shownPane() instanceof AdePreviewPane preview ? preview : null);
        registry.register(Command.of(COPY_TASK, () -> {
            if (shownPane() instanceof AdePlanPane plan) {
                plan.copySelected();
            }
        }));
        registry.register(Command.of(COPY_PLAN, () -> {
            if (shownPane() instanceof AdePlanPane plan) {
                plan.copyAll();
            }
        }));
        registry.register(Command.of(COPY_TASK_LIST, () -> {
            if (shownPane() instanceof AdePlanPane plan) {
                plan.earlier().copySelected();
            }
        }));
        registry.register(Command.of(AdeTerminalPane.ATTACH, () -> {
            if (shownPane() instanceof AdeTerminalPane terminal) {
                terminal.attachSelection();
            }
        }));
        registry.register(Command.of(HISTORY_SHOW, () -> {
            if (shownPane() instanceof AdeHistoryPane history) {
                history.showSelected();
            }
        }));
        registry.register(Command.of(HISTORY_OPEN, () -> {
            if (shownPane() instanceof AdeHistoryPane history) {
                history.openSelected();
            }
        }));
        registry.register(Command.of(HISTORY_DRAFT, () -> {
            if (shownPane() instanceof AdeHistoryPane history) {
                history.draftSelected();
            }
        }));
        registry.register(Command.of(HISTORY_COPY, () -> {
            if (shownPane() instanceof AdeHistoryPane history) {
                history.copySelected();
            }
        }));
        registry.register(Command.of(HISTORY_REFRESH, () -> {
            if (shownPane() instanceof AdeHistoryPane history) {
                history.refresh();
            }
        }));
        registry.register(Command.of(AUTOFIX_IGNORE_CHECK, () -> {
            if (shownPane() instanceof AdePrPane pr) {
                pr.ignoreCheck();
            }
        }));
        registry.register(Command.of(SHOW_COMMIT_TURN, () -> {
            if (shownPane() instanceof AdePrPane pr) {
                pr.showCommitTurn();
            }
        }));
        registry.register(Command.of(AdeDebugPane.REMOVE_BREAKPOINT, () -> {
            if (shownPane() instanceof AdeDebugPane debug) {
                debug.removeBreakpoint();
            }
        }));
        unwatchDebug = FolderDebugger.watchEvery(d -> debugKeys());
        registry.register(Command.of(ASK_AGENT, () -> {
            AdePane now = shownPane();
            if (now != null) {
                now.askAgent();
            }
        }));
        registry.register(Command.of(OPEN_IN_IDE, () -> {
            if (shownPane() instanceof AdeFolderPane pane) {
                pane.openInIde();
            } else if (shownPane() instanceof AdePrPane pr) {
                pr.openInIde();
            }
        }));
        registry.register(Command.of(OPEN_SELECTED, () -> {
            if (shownPane() instanceof AdeFolderPane pane) {
                pane.openSelected();
            } else if (shownPane() instanceof AdePrPane pr) {
                pr.openFocused();
            }
        }));
        registry.register(Command.of(COPY_SELECTED, () -> {
            if (shownPane() instanceof AdeFolderPane pane) {
                pane.copySelected();
            } else if (shownPane() instanceof AdePrPane pr) {
                pr.copySelected();
            }
        }));
        registry.register(Command.of(COPY_LAST_REPLY, () -> {
            AdePane.Context c = chat;
            RowMenus.copy(c == null ? null : c.transcript().lastReply());
        }));
        registry.register(Command.of(OPEN_IN_PREVIEW, () -> {
            if (shownPane() instanceof AdeFilesPane files) {
                files.openInPreview();
            }
        }));
        registry.register(Command.of(QUOTE_IN_COMPOSER, () -> {
            if (shownPane() instanceof AdeFilesPane files) {
                files.navigation().quote();
            }
        }));
        registry.register(Command.of(TOGGLE_BREAKPOINT, () -> {
            if (shownPane() instanceof AdeFilesPane files) {
                files.toggleBreakpointAtCaret(); // the viewer's caret line (docs/ade-debugger.md, phase 5)
            }
        }));
        registry.register(Command.of(REFRESH_FILES, () -> {
            if (shownPane() instanceof AdeFilesPane files) {
                files.refresh();
            }
        }));
        registry.register(Command.of(REFRESH_GIT, () -> {
            if (shownPane() instanceof AdeGitPane git) {
                git.refresh();
            }
        }));
    }

    /**
     * The IDE's Toggle Breakpoint, which in the ADE window toggles the Files viewer's caret line while the viewer has
     * the focus; its chord (F9, Ctrl+F8…) is the keyboard's way to a click in the viewer's breakpoint column.
     */
    static final String TOGGLE_BREAKPOINT = "debug.toggleBreakpoint";

    /** The IDE's debug commands, which the ADE runs while the shown chat's folder has a paused session (§2e). */
    static final List<String> DEBUG_KEYS = List.of(
            "debug.continue",
            "debug.start", // F5 in CUA: Start, which continues a paused session in an IDE window too
            "debug.stepOver",
            "debug.stepInto",
            "debug.stepIntoOrFullScreen", // F11 in CUA
            "debug.stepOut",
            "debug.stop");

    /** Stops hearing the folder debuggers; null before {@link #register} and after {@link #dispose}. */
    private @Nullable Runnable unwatchDebug;

    /** Whether {@link #DEBUG_KEYS} are in the window's registry now. */
    private boolean debugKeysOn;

    /**
     * The session the step keys act on: the Debug pane's when it shows the shown chat's folder, else the folder's
     * newest; null when the folder has none, or nothing built its debugger.
     */
    private @Nullable DebugModel debugTarget() {
        AdePane.Context c = chat;
        Path f = c == null ? null : c.folder();
        ProjectServices live = f == null ? null : host.liveServices(f);
        FolderDebugger d = live == null ? null : live.debuggerIfBuilt();
        if (d == null) {
            return null;
        }
        if (shownPane() instanceof AdeDebugPane pane) {
            DebugModel m = pane.shownSession();
            if (m != null && d.sessions().contains(m)) {
                return m;
            }
        }
        return d.focused();
    }

    /**
     * Puts the IDE's debug commands in the window's registry while the shown chat's folder has a paused session, and
     * takes them out otherwise: a chord bound to one (F8, F9, F10) then reaches the composer or the pane focused, as
     * the dispatcher passes on a command the window does not have. FX thread.
     */
    private void debugKeys() {
        CommandRegistry r = registry;
        if (r == null || disposed) {
            return;
        }
        DebugModel m = debugTarget();
        boolean on = m != null && "SUSPENDED".equals(m.state());
        if (on == debugKeysOn) {
            return;
        }
        debugKeysOn = on;
        if (!on) {
            DEBUG_KEYS.forEach(r::remove);
            return;
        }
        for (String id : DEBUG_KEYS) {
            r.register(Command.of(id, () -> debugKey(id)));
        }
    }

    /** Runs debug command {@code id} on the session the keys act on: through the Debug pane when it shows it. */
    private void debugKey(String id) {
        DebugModel m = debugTarget();
        if (m == null) {
            return;
        }
        if (shownPane() instanceof AdeDebugPane pane && pane.shownSession() == m) {
            switch (id) {
                case "debug.continue", "debug.start" -> pane.resume();
                case "debug.stepOver" -> pane.stepOver();
                case "debug.stepInto", "debug.stepIntoOrFullScreen" -> pane.stepInto();
                case "debug.stepOut" -> pane.stepOut();
                default -> pane.stopSession();
            }
            return;
        }
        m.takeOver(); // the user acted on it: it is theirs now (§3c)
        switch (id) {
            case "debug.continue", "debug.start" -> m.resume();
            case "debug.stepOver" -> m.stepOver();
            case "debug.stepInto", "debug.stepIntoOrFullScreen" -> m.stepInto();
            case "debug.stepOut" -> m.stepOut();
            default -> m.stop();
        }
    }

    /** Whether the step keys are in the window's registry now (tests). */
    boolean debugKeysOn() {
        return debugKeysOn;
    }

    private @Nullable AdePane shownPane() {
        String pane = shown;
        return pane == null ? null : built.get(pane);
    }

    /** Gives the Plan pane the session's Decisions (H9): now when it is built, else as it is built. */
    void setDecisions(AdeDecisions kept) {
        this.decisions = kept;
        if (built.get("plan") instanceof AdePlanPane plan) {
            plan.setDecisions(kept);
        }
    }

    /**
     * What a pane shows of the shown session's objective, at its top (C1, docs/design/ade/comparison-plan.md): the
     * Plan, Diff, Run and History panes' objective part, or null for a pane that has none.
     */
    interface ObjectiveParts {
        @Nullable
        Region part(String pane);
    }

    private @Nullable ObjectiveParts objectiveParts;

    /** Each pane's view under its objective part, by pane: made the first time it shows. */
    private final Map<String, BorderPane> withParts = new HashMap<>();

    /** Gives the panes their objective parts (C1); none until then. */
    void setObjectiveParts(ObjectiveParts parts) {
        this.objectiveParts = parts;
    }

    /** The file or folder selected in the Files pane; null for none, or while another pane shows (C11). */
    @Nullable
    Path selectedInFiles() {
        return shownPane() instanceof AdeFilesPane files ? files.selectedPath() : null;
    }

    /** Pane {@code pane}'s {@code view}, under its objective part when it has one. */
    private Region withPart(String pane, Region view) {
        ObjectiveParts parts = objectiveParts;
        Region part = parts == null ? null : parts.part(pane);
        if (part == null) {
            return view;
        }
        BorderPane box = withParts.computeIfAbsent(pane, p -> {
            BorderPane b = new BorderPane();
            b.getStyleClass().add("ade-pane-with-objective");
            return b;
        });
        box.setTop(part); // the part's own visibility says whether the session has an objective
        box.setCenter(view);
        return box;
    }

    /** Sets where a comment written on the Plan pane goes (the chat shown's agent, as a prompt). */
    void setPlanComments(Consumer<String> comments) {
        this.planComments = comments;
    }

    /** Sets what the PR pane's commit rows do in the window: a turn in the transcript, a diff in Review mode (T10). */
    void setCommitActions(AdePrPane.CommitActions actions) {
        this.commitActions = actions;
        if (built.get("pr") instanceof AdePrPane pr) {
            pr.setCommitActions(actions);
        }
    }

    /** Sets what the History pane reads and does (docs/ade-history.md); before it is first shown. */
    void setHistoryHost(AdeHistoryPane.Host host) {
        this.historyHost = host;
    }

    /** Sets where Ask the Agent puts the prompt it drafts: the shown session's composer, unsent (W24). */
    void setAskAgent(Consumer<String> draft) {
        this.askAgent = draft;
    }

    /** Sets where the Terminal pane's Attach Selection to Prompt puts what it takes (null: nothing to take). */
    void setAttachToPrompt(Consumer<@Nullable AgentMention> attach) {
        this.attachToPrompt = attach;
    }

    /** Attaches terminal text to the shown session's prompt (G12). */
    private void attach(@Nullable AgentMention mention) {
        if (!disposed && chat != null) {
            attachToPrompt.accept(mention);
        }
    }

    /**
     * The Terminal pane's tabs for {@code folder} (normalized absolute), for {@code terminal_read}: null when the pane
     * is not built or keeps no terminal there. FX thread.
     */
    @Nullable
    List<TerminalPanel.TabView> terminalTabs(Path folder) {
        return built.get("terminal") instanceof AdeTerminalPane terminal ? terminal.tabsOf(folder) : null;
    }

    /**
     * The Terminal pane's local shells by pid, each with its folder (T6 of docs/ade-ide-tools.md); empty while the pane
     * is not built. FX thread.
     */
    Map<Long, Path> terminalPids() {
        return built.get("terminal") instanceof AdeTerminalPane terminal ? terminal.shellPids() : Map.of();
    }

    /** Drafts {@code prompt} for the shown session's agent (W24): the panes' Ask the Agent. */
    private void ask(String prompt) {
        if (!disposed && chat != null) {
            askAgent.accept(prompt);
        }
    }

    /** The chat shown changed, with no folder (tests of the Plan and Tasks panes). */
    void follow(@Nullable TranscriptModel next) {
        AdePane.Context was = chat;
        if (next != null && was != null && was.transcript() == next) {
            return;
        }
        followChat(next == null ? null : AdePane.Context.of(next));
    }

    /** As {@link #follow(TranscriptModel)}, working in {@code folder} (tests of the folder panes). */
    void follow(@Nullable TranscriptModel next, @Nullable Path nextFolder) {
        followChat(next == null ? null : new AdePane.Context(next, nextFolder, null, null));
    }

    /**
     * The chat shown changed: the pane on screen leaves the old chat (its model and folder) and follows {@code next}
     * (null: none), with what a pane may know of it beyond its transcript. The folder is its worktree, else its
     * project. A pane that keeps something per folder lets go of what no live chat needs.
     */
    void followChat(AdePane.@Nullable Context next) {
        Path nextFolder = next == null ? null : next.folder();
        AdePane.Context key = next == null || nextFolder == null
                ? next
                : new AdePane.Context(
                        next.transcript(), nextFolder.toAbsolutePath().normalize(), next.session(), next.record());
        if (disposed || Objects.equals(key, chat)) {
            return;
        }
        chat = key;
        untested.follow(key); // before the panes: a pane that listens hears the new session's reading
        String pane = shown;
        AdePane now = pane == null ? null : built.get(pane);
        if (now != null) {
            now.followChat(key);
        }
        AdePane reviewing = review;
        if (reviewing != null) {
            reviewing.followChat(key);
        }
        for (AdePane off : built.values()) {
            if (off != now) {
                off.offScreenChat(key); // a pane that counts something counts the chat shown
            }
        }
        AdePaneBadges badges = rail;
        if (badges != null) {
            badges.follow(key);
        }
        debugKeys();
        chatsChanged();
        SessionRecord record = key == null ? null : key.record();
        String id = record == null ? null : record.id();
        if (id != null && !id.equals(sessionId)) {
            sessionId = id;
            onSession.accept(id); // the window shows this session's pane as it was left, or closes it (P7)
        }
    }

    /**
     * {@code session}'s agent changed files that no transcript event tells of (an agent write, a kept change): the pane
     * on screen hears it when it follows that chat. FX thread.
     */
    void filesChanged(AgentSession session) {
        AdePane.Context c = chat;
        AdePane now = shownPane();
        if (!disposed && c != null && c.session() == session && now != null) {
            now.filesChanged();
        }
        AdePane reviewing = review;
        if (!disposed && c != null && c.session() == session && reviewing != null) {
            reviewing.filesChanged();
        }
        AdePaneBadges badges = rail;
        if (!disposed && c != null && c.session() == session && badges != null) {
            badges.gitChanged(); // a write no event tells of may be a commit
        }
    }

    /**
     * Chat {@code id}'s branch changed with no file write of its agent: a squash, cherry-pick or merge from the session
     * header took it back to its base. The pane on screen reads again when it follows that chat, as the header does
     * (M6 S12: the Diff pane's Branch scope kept listing the squashed files until Refresh). FX thread.
     */
    void branchChanged(String id) {
        AdePane.Context c = chat;
        SessionRecord r = c == null ? null : c.record();
        AdePane now = shownPane();
        if (!disposed && r != null && r.id().equals(id) && now != null) {
            now.filesChanged();
            if (now instanceof AdePrPane pr) {
                pr.branchMoved(); // its commits and counts: the watch reads the branch again (T10)
            }
        }
        AdePane reviewing = review;
        if (!disposed && r != null && r.id().equals(id) && reviewing != null) {
            reviewing.filesChanged();
        }
        AdePaneBadges badges = rail;
        if (!disposed && r != null && r.id().equals(id) && badges != null) {
            badges.gitChanged(); // a squash or merge moved the branch
        }
        if (!disposed && r != null && r.id().equals(id)) {
            untested.branchChanged(); // T2: the change it reads is the branch's
        }
    }

    /**
     * Review mode (P8) shows {@code mode}, or closed (null): while it shows it follows the chat the panes follow and
     * hears its file changes, as the pane on screen does; once closed it follows nothing, so it reads nothing.
     */
    void setReview(@Nullable AdePane mode) {
        AdePane was = review;
        if (was == mode) {
            return;
        }
        review = mode;
        if (was != null) {
            was.followChat(null);
        }
        if (mode != null && !disposed) {
            mode.followChat(chat);
        }
    }

    /** Untested changes of the session shown (T2; tests). */
    AdeUntestedWatch untested() {
        return untested;
    }

    /** Review mode's pane while it shows (P8), or null. */
    private @Nullable AdePane review;

    /** A chat was made, archived or deleted: a terminal no live chat works in ends (docs/ade-side-panes.md). */
    void chatsChanged() {
        if (disposed || built.isEmpty()) {
            return;
        }
        Set<Path> live = new java.util.HashSet<>(host.liveFolders());
        Path current = folder();
        if (current != null) {
            live.add(current);
        }
        Set<Path> keep = Set.copyOf(live);
        for (AdePane pane : built.values()) {
            pane.retain(keep);
        }
    }

    /**
     * What the Terminal pane's terminals of the folders outside {@code keep} (null: all of them) are running: what
     * ending them would end, for the question before an archive, a delete, the window's close or a quit (K1).
     */
    List<String> busyTerminals(@Nullable Set<Path> keep) {
        return built.get("terminal") instanceof AdeTerminalPane terminal ? terminal.busyTabs(keep) : List.of();
    }

    /**
     * Shows the Diff pane on the chat's agent changes: turn {@code turn}'s, or all not kept yet (null). It shows the
     * pane through the window's own command, so the window knows which pane is on screen.
     */
    void review(@Nullable Integer turn) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.review(turn);
        }
    }

    /**
     * Selects {@code file}'s row in the Diff pane once it shows: a turn footer's file chip, after the turn's Review
     * opened the pane on that turn (P2), or review mode's diff since the turn's Review opens review mode (P8). Nothing
     * when neither shows.
     */
    void selectFile(Path file) {
        // Review mode's diff while it shows: the turn's Review opened it, not the Diff pane (P8).
        AdePane target = review instanceof AdeReviewMode mode ? mode.diff() : shownPane();
        if (target instanceof AdeDiffPane diff) {
            diff.selectFile(file);
        }
    }

    /** Opens the Diff pane on {@code file} as an objective's review sees it (O8), at {@code line}'s hunk, 0 for none. */
    void reviewObjectiveFile(Path file, int line) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.reviewObjectiveFile(file, line);
        }
    }

    /** Shows what turn {@code turn} of the chat shown changed, in the Diff pane (C5). */
    void reviewObjectiveTurn(int turn) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.reviewTurn(turn);
        }
    }

    /** Shows in the Diff pane what differs in {@code folder} between two trees, named {@code label} (C10). */
    void reviewComparison(Path folder, String from, String to, String label) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.reviewComparison(folder, from, to, label);
        }
    }

    /**
     * Shows the Diff pane on the chat's agent changes with {@code file} selected (a file link in the transcript, ADE
     * UI/UX review 2026-12-11, C4), through the window's own command, as {@link #review} does.
     */
    void reviewFile(Path file) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.reviewFile(file);
        }
    }

    /**
     * Shows {@code file} at {@code line} in the Files pane with {@code length} characters from {@code column} (1-based)
     * marked, when it is the pane on screen: a file or a line of code chosen in Jump To… (T5 of docs/ade-ide-tools.md).
     */
    void revealFile(Path file, int line, int column, int length) {
        if (shownPane() instanceof AdeFilesPane files) {
            files.reveal(file, line, column, length);
        }
    }

    /**
     * As {@link #reviewFile}, with the hunk that holds {@code line} (1-based, of the file now) selected: a Left behind
     * row of the ship track (T8 of docs/ade-ide-tools.md).
     */
    void reviewLine(Path file, int line) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.reviewLine(file, line);
        }
    }

    /**
     * Shows the Files pane with {@code file} in its viewer at {@code line} (1-based), through the window's own command,
     * as {@link #reviewFile} does: a stack frame in an app's output in the Run pane (docs/ade-ide-tools.md, T9).
     */
    void viewFile(Path file, int line) {
        CommandRegistry commands = registry;
        if (!"files".equals(shown) && commands != null) {
            commands.run(AdeWindow.paneCommand("files"));
        }
        if (!"files".equals(shown)) {
            show("files"); // no window command (tests): the pane itself
        }
        revealFile(file, line);
    }

    /** Shows {@code file} at {@code line} in the Files pane, when it is the pane on screen (the agent's show_pane). */
    void revealFile(Path file, int line) {
        if (shownPane() instanceof AdeFilesPane files) {
            files.reveal(file, line);
        }
    }

    /** The window closed: no pane listens to a chat any more, and every pane's shells end. */
    void dispose() {
        disposed = true;
        chat = null;
        untested.follow(null);
        Runnable debug = unwatchDebug;
        unwatchDebug = null;
        if (debug != null) {
            debug.run();
        }
        AdePaneBadges badges = rail;
        if (badges != null) {
            badges.follow(null);
        }
        CloseSteps steps = new CloseSteps(); // one pane that throws leaves the others' terminals running (K4)
        AdePane reviewing = review;
        review = null;
        if (reviewing != null) {
            steps.run(reviewing::dispose); // review mode lets go of its transcript too (P8)
        }
        for (AdePane pane : built.values()) {
            steps.run(pane::dispose);
        }
        steps.rethrow();
    }

    /** What the folder panes reach the app through (tests). */
    AdePaneHost host() {
        return host;
    }

    /** The folder the panes follow, or null (tests). */
    @Nullable
    Path folder() {
        AdePane.Context c = chat;
        return c == null ? null : c.folder();
    }

    /** The pane on screen, or null (tests). */
    @Nullable
    String shown() {
        return shown;
    }

    /** Pane {@code id} when it has been built (tests). */
    @Nullable
    AdePane pane(String id) {
        return built.get(id);
    }

    /** The busy badge on pane {@code id}'s stripe button (tests). */
    @Nullable
    ProgressIndicator badge(String id) {
        return badges.get(id);
    }

    /** The number badge on pane {@code id}'s stripe button, once its pane counts something (tests). */
    @Nullable
    Label countBadge(String id) {
        return counts.get(id);
    }

    /** The column's hide button (tests). */
    Button hideButton() {
        return hide;
    }

    /** The stripe button of pane {@code id} (tests). */
    @Nullable
    Button button(String id) {
        return buttons.get(id);
    }

    static String paneTitle(String pane) {
        return tr("ade.pane." + pane);
    }

    private AdePane build(String pane) {
        AdeDiffPane.Host diff = diffHost;
        AdePrWatch watch = prWatch;
        AdePrHost pr = prHost;
        Consumer<AdePrWatch.Snapshot> open = openPr;
        AdeAutofixSwitch fix = autofix;
        AdeHistoryPane.Host history = historyHost;
        return switch (pane) {
            case "pr" -> {
                if (watch == null || pr == null || open == null) {
                    yield new Later(pane);
                }
                AdePrPane prPane = new AdePrPane(watch, pr, open, host::openUrl, fix);
                prPane.setAsk(this::ask);
                prPane.setCommitActions(commitActions);
                yield prPane;
            }
            case "diff" -> {
                if (diff == null) {
                    yield new Later(pane);
                }
                AdeDiffPane diffPane = new AdeDiffPane(diff);
                diffPane.setUntested(untested); // T2: the lines no test ran, marked in the gutter
                yield diffPane;
            }
            case "plan" -> {
                AdePlanPane plan = new AdePlanPane(prompt -> planComments.accept(prompt));
                plan.setDecisions(decisions); // the session's Decisions under its comment field (H9)
                yield plan;
            }
            case "terminal" -> {
                AdeTerminalPane terminal = new AdeTerminalPane(host);
                terminal.setAttach(this::attach);
                yield terminal;
            }
            case "files" -> {
                AdeFilesPane files = new AdeFilesPane(host, objectiveParts == null ? null : registry);
                files.setPreview(this::previewHtml);
                files.setAsk(this::ask); // Quote in Composer (T4)
                yield files;
            }
            case "runTest" -> {
                AdeRunTestPane run = new AdeRunTestPane(host);
                run.setAsk(this::ask);
                run.setPreview(this::preview);
                run.setShowDebug(() -> show("debug")); // a debug session it started shows there
                run.setViewFile(this::viewFile);
                run.setUntested(untested, this::reviewLine); // T2
                yield run;
            }
            case "preview" -> new AdePreviewPane(host);
            case "git" -> new AdeGitPane(host);
            case "problems" -> {
                AdeProblemsPane problems = new AdeProblemsPane(host);
                problems.setAsk(this::ask);
                yield problems;
            }
            case "history" -> history != null ? new AdeHistoryPane(history) : new Later(pane);
            case "debug" -> {
                AdeDebugPane debug = new AdeDebugPane(host);
                debug.setAsk(this::ask);
                yield debug;
            }
            default -> new Later(pane);
        };
    }

    /** Pane {@code pane}'s glyph: its stripe button, its menu bar row (MenuBarIcons), Show in its stripe menu. */
    static Node icon(String pane) {
        return switch (pane) {
            case "diff" -> Icons.diff();
            case "plan" -> Icons.outline();
            case "terminal" -> Icons.terminal();
            case "files" -> Icons.project();
            case "runTest" -> Icons.run();
            case "preview" -> Icons.htmlPreview();
            case "problems" -> Icons.problems();
            case "history" -> Icons.history();
            case "git" -> Icons.git();
            case "debug" -> Icons.debug();
            default -> Icons.merge();
        };
    }

    /** A pane that arrives in a later build: says so, and follows nothing. */
    static final class Later implements AdePane {
        private final VBox box;
        private final Label text;

        Later(String pane) {
            text = new Label(tr("ade.pane.later", paneTitle(pane)));
            text.getStyleClass().add("ade-placeholder");
            text.setWrapText(true);
            text.setFocusTraversable(true); // reachable, so a screen reader reads why it is empty
            text.setAccessibleRole(AccessibleRole.TEXT);
            box = UiZoom.padding(new VBox(text), 4, 12, 12, 12);
            box.getStyleClass().add("ade-pane-later");
        }

        @Override
        public Region view() {
            return box;
        }

        @Override
        public void follow(@Nullable TranscriptModel model) {}

        @Override
        public void focus() {
            text.requestFocus();
        }

        String text() {
            return text.getText();
        }
    }
}
