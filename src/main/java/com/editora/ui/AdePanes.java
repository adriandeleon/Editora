package com.editora.ui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.ade.AdeController;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's side panes (docs/ade-side-panes.md): the column that shows one pane under its title, and the stripe
 * of pane buttons beside it. The window says which pane is on screen ({@link #show}); the sessions say which chat is
 * shown ({@link #follow}). Only the pane on screen follows that chat's {@link TranscriptModel}: every other pane, and
 * every pane while the column is hidden, is attached to no model and does no work per transcript event.
 *
 * <p>A pane is built the first time it shows (PERF-14/15). Diff, Plan and Tasks are real; the others say they arrive
 * in a later build. A pane that needs more than the transcript (the Diff pane) gets the chat's {@link AdePane.Context}.
 * FX thread.
 */
final class AdePanes implements AdeController.Panes {

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");

    /** Command ids of the panes' own commands; the panes' row menus run them. Titles are {@code command.<id>}. */
    static final String COPY_TASK = "ade.plan.copyTask";

    static final String COPY_PLAN = "ade.plan.copyPlan";
    static final String COPY_TASK_LIST = "ade.tasks.copyList";

    private final KeymapManager keymap;
    /** What the Diff pane needs from the window; null builds it as a placeholder (tests of other panes). */
    private final AdeDiffPane.@Nullable Host diffHost;

    private @Nullable CommandRegistry registry;
    private final BorderPane column = new BorderPane();
    private final Label heading = new Label();
    private final Map<String, AdePane> built = new LinkedHashMap<>();
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    private @Nullable String shown;
    private AdePane.@Nullable Context chat;
    private boolean disposed;

    AdePanes(KeymapManager keymap) {
        this(keymap, null);
    }

    AdePanes(KeymapManager keymap, AdeDiffPane.@Nullable Host diffHost) {
        this.keymap = keymap;
        this.diffHost = diffHost;
        heading.getStyleClass().add("ade-column-title");
        column.setTop(UiZoom.padding(new VBox(heading), 12, 12, 4, 12));
        column.getStyleClass().add("ade-panes");
        column.setAccessibleRole(AccessibleRole.PARENT);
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
        for (String pane : AdeWindowState.PANES) {
            Button button = new Button();
            button.setGraphic(icon(pane));
            button.getStyleClass().addAll("tool-stripe-button", "flat", "ade-pane-button");
            button.setFocusTraversable(false); // TBAR-02: its command and the Window menu reach it
            Icons.name(
                    button,
                    CommandTips.withChord(paneTitle(pane), keymap.displayChord(AdeController.paneCommand(pane))));
            button.setOnAction(e -> press.accept(pane));
            button.pseudoClassStateChanged(OPEN, pane.equals(shown));
            buttons.put(pane, button);
            stripe.getChildren().add(button);
        }
        return stripe;
    }

    @Override
    public void show(@Nullable String pane) {
        if (disposed || java.util.Objects.equals(pane, shown)) {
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
        heading.setText(paneTitle(pane));
        column.setAccessibleText(paneTitle(pane));
        column.setCenter(now.view());
        now.followChat(chat);
    }

    @Override
    public void focus() {
        String pane = shown;
        AdePane now = pane == null ? null : built.get(pane);
        if (now != null) {
            now.focus();
        }
    }

    /** Adds the panes' commands to the window's registry: each acts on its pane when that pane shows. */
    void register(CommandRegistry registry) {
        this.registry = registry;
        AdeDiffPane.register(registry, () -> shownPane() instanceof AdeDiffPane diff ? diff : null);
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
            if (shownPane() instanceof AdeTasksPane tasks) {
                tasks.copySelected();
            }
        }));
    }

    private @Nullable AdePane shownPane() {
        String pane = shown;
        return pane == null ? null : built.get(pane);
    }

    /** The chat shown changed: the pane on screen leaves the old chat's model and follows {@code next} (null: none). */
    void follow(@Nullable TranscriptModel next) {
        AdePane.Context was = chat;
        if (next != null && was != null && was.transcript() == next) {
            return;
        }
        followChat(next == null ? null : AdePane.Context.of(next));
    }

    /** As {@link #follow(TranscriptModel)}, with what a pane may know of the chat beyond its transcript. */
    void followChat(AdePane.@Nullable Context next) {
        if (disposed || java.util.Objects.equals(next, chat)) {
            return;
        }
        chat = next;
        String pane = shown;
        AdePane now = pane == null ? null : built.get(pane);
        if (now != null) {
            now.followChat(next);
        }
    }

    /**
     * Shows the Diff pane on the chat's agent changes: turn {@code turn}'s, or all not kept yet (null). It shows the
     * pane through the window's own command, so the window knows which pane is on screen.
     */
    void review(@Nullable Integer turn) {
        CommandRegistry commands = registry;
        if (!"diff".equals(shown) && commands != null) {
            commands.run(AdeController.paneCommand("diff"));
        }
        if (shownPane() instanceof AdeDiffPane diff) {
            diff.review(turn);
        }
    }

    /** The window closed: no pane listens to a chat any more. */
    void dispose() {
        disposed = true;
        chat = null;
        for (AdePane pane : built.values()) {
            pane.follow(null);
        }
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

    /** The stripe button of pane {@code id} (tests). */
    @Nullable
    Button button(String id) {
        return buttons.get(id);
    }

    static String paneTitle(String pane) {
        return tr("ade.pane." + pane);
    }

    private AdePane build(String pane) {
        AdeDiffPane.Host host = diffHost;
        return switch (pane) {
            case "diff" -> host != null ? new AdeDiffPane(host) : new Later(pane);
            case "plan" -> new AdePlanPane();
            case "tasks" -> new AdeTasksPane();
            default -> new Later(pane);
        };
    }

    private static Node icon(String pane) {
        return switch (pane) {
            case "diff" -> Icons.diff();
            case "plan" -> Icons.outline();
            case "tasks" -> Icons.todo();
            case "terminal" -> Icons.terminal();
            case "files" -> Icons.project();
            case "runTest" -> Icons.run();
            case "problems" -> Icons.problems();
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
