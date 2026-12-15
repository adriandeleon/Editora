package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.agent.AcpJson;
import com.editora.agent.LoopWatch;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Looks stuck (H7 of docs/ade-harness-wants.md; docs/ade-sessions.md, "Attention"): a {@link LoopWatch} for each chat
 * of an ADE window whose turn runs, fed from its agent's tool call updates (the Claude Code CLI and ACP agents; the
 * Editora Agent keeps its own guard, {@code harness/Endurance}). When a turn trips a rule the chat looks stuck: its row
 * waits on you, and its decision dock offers Stop, Nudge and Let it run. The ADE never stops a turn by itself.
 *
 * <p>Cost: one small ring of recent calls per running chat, and the calls not ended yet (at most {@link #MAX_OPEN});
 * the work is per tool call update, never per streamed chunk. A turn's start or end drops the watch. FX thread.
 */
final class AdeLooksStuck {

    /** What Looks stuck asks of the window. */
    interface Host {
        /** Chat {@code id} began or stopped looking stuck: its row, the waiting count and its dock follow. */
        void changed(String id);

        /** Stops {@code chat}'s turn, as Stop does. */
        void stop(AdeChat chat);

        /**
         * Gives {@code chat}'s agent {@code note}: into the running turn where its agent takes a message during one (the
         * Claude Code CLI), else queued as the next prompt. True when it went into the turn.
         */
        boolean nudge(AdeChat chat, String note);

        /**
         * {@code chat}'s turn began looking stuck by {@code rule}: once per time it does, for its notification and the
         * Attention counts (H12). Nothing by default.
         */
        default void began(AdeChat chat, LoopWatch.Rule rule) {}
    }

    /** The most calls kept open (started, not ended) per chat; past it the oldest is forgotten. */
    static final int MAX_OPEN = 64;

    private final Host host;
    private final Map<String, Watch> watches = new HashMap<>();

    AdeLooksStuck(Host host) {
        this.host = host;
    }

    /** One running chat's watch: its rule, the calls not ended yet, and the rule it tripped. */
    private static final class Watch {
        final LoopWatch loop = new LoopWatch();
        final Map<String, Open> open = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Open> eldest) {
                return size() > MAX_OPEN;
            }
        };

        LoopWatch.@Nullable Rule stuck;
    }

    /**
     * What is known of a call that has not ended, from its updates: an agent may send its title and arguments only
     * after it opened the call, so each update fills in what it carries.
     */
    private static final class Open {
        @Nullable
        String title;

        @Nullable
        String kind;

        @Nullable
        String command;

        @Nullable
        String input;

        List<String> paths = List.of();
        boolean diffs;

        void merge(AcpJson.ToolCall c, @Nullable String in) {
            if (c.title() != null && !c.title().isBlank()) {
                title = c.title();
            }
            if (c.kind() != null && !c.kind().isBlank()) {
                kind = c.kind();
            }
            if (c.command() != null) {
                command = c.command();
            }
            if (in != null) {
                input = in;
            }
            if (!c.locations().isEmpty()) {
                List<String> p = new ArrayList<>(c.locations().size());
                for (AcpJson.Location l : c.locations()) {
                    p.add(l.path());
                }
                paths = p;
            }
            diffs |= !c.diffs().isEmpty();
        }

        String key() {
            return LoopWatch.callKey(
                    text(kind) + " " + text(title), text(command) + " " + String.join(" ", paths) + " " + text(input));
        }

        boolean changes() {
            return diffs || "edit".equals(kind) || "delete".equals(kind) || "move".equals(kind);
        }

        private static String text(@Nullable String s) {
            return s == null ? "" : s;
        }
    }

    /** A live tool call update of {@code chat}'s running turn: a call that ended is read against the rules. */
    void toolCall(AdeChat chat, AcpJson.Update update) {
        AcpJson.ToolCall c = update.toolCall();
        if (c == null) {
            return;
        }
        Watch w = watches.computeIfAbsent(chat.id, k -> new Watch());
        Open o = w.open.get(c.id());
        if (o == null) {
            o = new Open();
            w.open.put(c.id(), o);
        }
        o.merge(c, update.input());
        boolean ok = "completed".equals(c.status());
        if (!ok && !"failed".equals(c.status())) {
            return; // still running
        }
        w.open.remove(c.id());
        LoopWatch.Rule rule = w.loop.ended(o.key(), ok, o.changes(), ok && "read".equals(o.kind) ? o.paths : List.of());
        if (rule != null && w.stuck == null) {
            w.stuck = rule;
            host.changed(chat.id);
            host.began(chat, rule);
        }
    }

    /** {@code chat}'s turn started or ended: its watch starts again from nothing, and it no longer looks stuck. */
    void turnChanged(AdeChat chat) {
        Watch w = watches.remove(chat.id);
        if (w != null && w.stuck != null) {
            host.changed(chat.id);
        }
    }

    /** The rule chat {@code id}'s turn tripped, or null when it does not look stuck. */
    LoopWatch.@Nullable Rule stuck(String id) {
        Watch w = watches.get(id);
        return w == null ? null : w.stuck;
    }

    /** The chats that look stuck now, by id. */
    Set<String> stuckIds() {
        Set<String> out = new java.util.HashSet<>();
        watches.forEach((id, w) -> {
            if (w.stuck != null) {
                out.add(id);
            }
        });
        return Set.copyOf(out);
    }

    /** Stop on the card: the turn stops, and its end clears the card. */
    void stop(AdeChat chat) {
        if (stuck(chat.id) != null) {
            host.stop(chat);
        }
    }

    /**
     * Nudge on the card: the agent is told what the watch saw ({@link LoopWatch#note}), into the turn or as the next
     * prompt, and the watch starts again.
     */
    void nudge(AdeChat chat) {
        LoopWatch.Rule rule = stuck(chat.id);
        if (rule == null) {
            return;
        }
        host.nudge(chat, LoopWatch.note(rule));
        letRun(chat);
    }

    /** Let it run on the card: the card goes, and the watch starts again from nothing. */
    void letRun(AdeChat chat) {
        Watch w = watches.get(chat.id);
        if (w == null || w.stuck == null) {
            return;
        }
        w.stuck = null;
        w.loop.reset();
        host.changed(chat.id);
    }

    /**
     * The dock's card for {@code chat}, or null when it does not look stuck. {@code steers}: whether its agent takes a
     * message during the turn, which is what Nudge does then (else it queues the note).
     */
    AdeDecisionDock.@Nullable Stuck card(AdeChat chat, boolean steers) {
        LoopWatch.Rule rule = stuck(chat.id);
        if (rule == null) {
            return null;
        }
        return new AdeDecisionDock.Stuck(
                title(rule),
                tr("ade.stuck.detail"),
                tr(steers ? "ade.stuck.nudge.tipSteer" : "ade.stuck.nudge.tipQueue"),
                () -> stop(chat),
                () -> nudge(chat),
                () -> letRun(chat));
    }

    /** What the card's head says for {@code rule}. Pure. */
    static String title(LoopWatch.Rule rule) {
        return switch (rule) {
            case SAME_CALL -> tr("ade.stuck.sameCall", LoopWatch.SAME_CALLS);
            case SAME_FAILURE -> tr("ade.stuck.sameFailure", LoopWatch.SAME_FAILURES);
            case NO_PROGRESS -> tr("ade.stuck.noProgress", LoopWatch.NO_PROGRESS);
        };
    }
}
