package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session's Tools popover (docs/ade-sessions.md, "Tools and MCP servers"; gap G17): the MCP servers the shown
 * session's agent reports, each with its state (connected, failed, needs sign-in, off), and whether the agent has
 * Editora's own tools. The Claude Code CLI reports its servers ({@code mcp_status}) and turns one off or on
 * ({@code mcp_toggle}), which it keeps per folder, for its later sessions there too: the popover says so. Other agents
 * report none over ACP, and the popover says that instead. Opened from the session header's menu, the Session menu or
 * the palette ({@link #COMMAND}). FX thread.
 */
final class AdeMcpServers {

    /** The Tools popover's command: {@code command.ade.session.tools}. */
    static final String COMMAND = "ade.session.tools";

    /** A server's state as the agent reports it. */
    enum State {
        CONNECTED,
        PENDING,
        FAILED,
        NEEDS_AUTH,
        DISABLED,
        UNKNOWN;

        /** The CLI's word ({@code connected}, {@code needs-auth}, …); {@link #UNKNOWN} for any other. Pure. */
        static State of(@Nullable String word) {
            if (word != null) {
                try {
                    return valueOf(word.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
                } catch (IllegalArgumentException e) {
                    return UNKNOWN;
                }
            }
            return UNKNOWN;
        }

        String words() {
            return tr("ade.tools.state." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** One server: its name, state, why it failed (empty for none) and where it is configured (empty: unknown). */
    record Server(String name, State state, String error, String scope) {}

    /** The {@code mcpServers} of an {@code mcp_status} answer, in its order; entries with no name are skipped. Pure. */
    static List<Server> parse(@Nullable JsonNode answer) {
        List<Server> out = new ArrayList<>();
        if (answer == null) {
            return out;
        }
        for (JsonNode n : answer.path("mcpServers")) {
            String name = n.path("name").asText("").strip();
            if (!name.isEmpty()) {
                out.add(new Server(
                        name,
                        State.of(n.path("status").asText(null)),
                        n.path("error").asText("").strip(),
                        n.path("scope").asText("").strip()));
            }
        }
        return out;
    }

    /** The shown session's agent: its session (null in tests), which agent it is, and whether it runs. */
    record Target(@Nullable AgentSession session, com.editora.agent.AcpAgentRegistry.AgentDef agent, boolean live) {

        static Target of(AgentSession s) {
            return new Target(s, s.agent(), s.isLive());
        }
    }

    /** What the popover reads of the shown session. */
    interface Host {
        /** The shown session's agent, or null when no session is shown. */
        @Nullable
        Target shown();

        /** Whether the session's agent was given Editora's MCP server: a sentence for the popover's first line. */
        String editoraLine(Target session);

        /** Where the popover hangs: the focused side's session header, or null when none shows. */
        @Nullable
        Node anchor();

        void say(String text);
    }

    /** How the popover reaches the agent: a seam for tests. */
    interface Agent {
        CompletableFuture<JsonNode> status(Target session);

        CompletableFuture<JsonNode> toggle(Target session, String name, boolean on);

        Agent LIVE = new Agent() {
            @Override
            public CompletableFuture<JsonNode> status(Target session) {
                AgentSession s = session.session();
                return s == null ? CompletableFuture.failedFuture(new IllegalStateException()) : s.mcpStatus();
            }

            @Override
            public CompletableFuture<JsonNode> toggle(Target session, String name, boolean on) {
                AgentSession s = session.session();
                return s == null ? CompletableFuture.failedFuture(new IllegalStateException()) : s.mcpToggle(name, on);
            }
        };
    }

    private final Host host;
    private final Agent agent;
    private final Supplier<Popup> popups;

    final VBox box = new VBox();
    private final Label heading = new Label(tr("ade.tools.heading"));
    private final Label editora = new Label();
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private @Nullable Popup popup;
    private @Nullable Target session;
    /** Bumped by every show: an answer for an earlier one is dropped. */
    private long generation;

    AdeMcpServers(Host host) {
        this(host, Agent.LIVE, Popup::new);
    }

    AdeMcpServers(Host host, Agent agent, Supplier<Popup> popups) {
        this.host = host;
        this.agent = agent;
        this.popups = popups;
        heading.getStyleClass().add("ade-running-heading");
        heading.setAccessibleRole(AccessibleRole.TEXT);
        for (Label l : List.of(editora, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // a screen reader reaches each line
            l.setAccessibleRole(AccessibleRole.TEXT);
            l.getStyleClass().add("ade-placeholder");
        }
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.tools.list"));
        UiZoom.spacing(rows, 4);
        UiZoom.spacing(box, 8);
        UiZoom.padding(box, 12, 12, 12, 12);
        UiZoom.prefWidth(box, 380);
        box.getChildren().addAll(heading, editora, rows, note);
        box.getStyleClass().addAll("ade-tools-popover", "hover-card");
        box.setAccessibleRole(AccessibleRole.PARENT);
        box.setAccessibleText(tr("ade.tools.heading"));
    }

    /** Opens the popover on the shown session (the command); says why in the echo area when none is shown. */
    void open() {
        Target s = host.shown();
        Node anchor = host.anchor();
        if (s == null || anchor == null) {
            host.say(tr("ade.session.noneOpen"));
            return;
        }
        load(s);
        Popup p = popup;
        if (p == null) {
            p = popups.get();
            p.setAutoHide(true);
            p.setHideOnEscape(true);
            p.getContent().add(box);
            popup = p;
        }
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        if (b != null && anchor.getScene() != null && anchor.getScene().getWindow() != null) {
            p.show(anchor.getScene().getWindow(), b.getMinX(), b.getMaxY() + UiZoom.px(4));
            Node first =
                    rows.getChildren().isEmpty() ? editora : rows.getChildren().getFirst();
            Platform.runLater(first::requestFocus);
        }
    }

    /** Fills the popover for {@code s}: Editora's line now, the agent's servers once it answers. */
    void load(Target s) {
        session = s;
        long gen = ++generation;
        editora.setText(host.editoraLine(s));
        rows.getChildren().clear();
        if (!s.live()) {
            showNote(tr("ade.tools.notRunning"));
            return;
        }
        showNote(tr("ade.tools.asking"));
        agent.status(s)
                .whenComplete((answer, failed) -> Platform.runLater(() -> {
                    if (gen != generation) {
                        return;
                    }
                    if (failed != null) {
                        showNote(tr("ade.tools.notReported", s.agent().displayName()));
                        return;
                    }
                    draw(s, parse(answer));
                }));
    }

    private void draw(Target s, List<Server> servers) {
        List<Node> out = new ArrayList<>();
        boolean toggles = s.agent().claudeCli();
        for (Server server : servers) {
            out.add(row(s, server, toggles));
        }
        rows.getChildren().setAll(out);
        if (servers.isEmpty()) {
            showNote(tr("ade.tools.none"));
        } else {
            showNote(toggles ? tr("ade.tools.keptPerFolder") : "");
        }
    }

    private Node row(Target s, Server server, boolean toggles) {
        Label name = new Label(server.name());
        name.getStyleClass().add("ade-running-name");
        name.setMinWidth(0);
        Label state = new Label(server.state().words());
        state.getStyleClass()
                .addAll(
                        "ade-placeholder",
                        "ade-tools-state-" + server.state().name().toLowerCase(Locale.ROOT));
        VBox text = new VBox(name, state);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        String spoken = server.error().isEmpty()
                ? tr("ade.tools.row", server.name(), server.state().words())
                : tr("ade.tools.rowError", server.name(), server.state().words(), server.error());
        if (!server.error().isEmpty()) {
            ControlNames.tip(state, server.error());
        }
        HBox row = UiZoom.spacing(new HBox(text), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-running-row");
        if (toggles) {
            CheckBox on = new CheckBox(tr("ade.tools.on"));
            on.setSelected(server.state() != State.DISABLED);
            on.setAccessibleText(spoken);
            ControlNames.tip(on, tr("ade.tools.toggleTip", server.name()));
            on.setOnAction(e -> toggle(s, server, on));
            row.getChildren().add(on);
        } else {
            name.setFocusTraversable(true);
            name.setAccessibleRole(AccessibleRole.TEXT);
            name.setAccessibleText(spoken);
        }
        return row;
    }

    /** Turns {@code server} off or on as {@code box} now says, then reads the list again. */
    private void toggle(Target s, Server server, CheckBox box) {
        boolean on = box.isSelected();
        box.setDisable(true);
        agent.toggle(s, server.name(), on)
                .whenComplete((answer, failed) -> Platform.runLater(() -> {
                    box.setDisable(false);
                    if (failed != null) {
                        box.setSelected(!on);
                        host.say(tr("ade.tools.toggleFailed", server.name(), rootMessage(failed)));
                        return;
                    }
                    host.say(tr(on ? "ade.tools.turnedOn" : "ade.tools.turnedOff", server.name()));
                    if (session == s) {
                        load(s); // its state after the change: connecting, or off
                    }
                }));
    }

    private static String rootMessage(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) {
            c = c.getCause();
        }
        return String.valueOf(c.getMessage());
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The rows: "name | state | on" (or "-" with no switch), one line each. */
    List<String> rowsText() {
        List<String> out = new ArrayList<>();
        for (Node n : rows.getChildren()) {
            HBox row = (HBox) n;
            VBox text = (VBox) row.getChildren().getFirst();
            String sw = row.getChildren().size() > 1 && row.getChildren().get(1) instanceof CheckBox c
                    ? (c.isSelected() ? "on" : "off")
                    : "-";
            out.add(((Label) text.getChildren().get(0)).getText() + " | "
                    + ((Label) text.getChildren().get(1)).getText() + " | " + sw);
        }
        return out;
    }

    /** The switch of server {@code name}, or null. */
    @Nullable
    CheckBox toggleOf(String name) {
        for (Node n : rows.getChildren()) {
            HBox row = (HBox) n;
            VBox text = (VBox) row.getChildren().getFirst();
            if (((Label) text.getChildren().getFirst()).getText().equals(name)
                    && row.getChildren().size() > 1
                    && row.getChildren().get(1) instanceof CheckBox c) {
                return c;
            }
        }
        return null;
    }

    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    String editoraText() {
        return editora.getText();
    }
}
