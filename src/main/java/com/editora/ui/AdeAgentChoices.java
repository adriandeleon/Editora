package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.claudecli.ClaudeCli;
import com.editora.config.Settings;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A chat's mode and model in the ADE (docs/ade-sessions.md, "Mode and model"): what the composer's two chips show and
 * offer ({@link #state}), a pick from them or from {@code agent.selectMode} / {@code agent.selectModel} ({@link #pick},
 * {@link #choose}), and {@code ade.cycleMode} ({@link #cycle}). The lists are the agent's own, as its session reports
 * them; nothing is hard-coded but the Claude Code CLI's modes, offered before it ever ran.
 *
 * <p>A chat whose agent does not run now (released while idle, ended, or not started yet) still offers what its agent
 * last offered: the pick is kept as the chat's start choice ({@link AgentSession#startWith}) and applies as the agent
 * starts, before the next prompt goes. Simpler than disabling the chip: the same start choice already carries the New
 * session dialog's pick and a relaunch's. FX thread unless said.
 */
final class AdeAgentChoices {

    /** Which list: the mode, the model, or the effort or reasoning level (where the agent offers one). */
    enum Kind {
        MODE,
        MODEL,
        /** The agent's {@code thought_level} config option: shown only while a live agent offers it. */
        EFFORT
    }

    /** One choice: its id (what the agent is sent), its name, and what the agent says of it. */
    record Option(String id, String name, String description) {}

    /**
     * What a chip shows: the choices, the one in force ({@code current}, null for the agent's default) under its name
     * ({@code name}); {@code why} the reason it is disabled (null: enabled); {@code later} the pick waits for the agent
     * to start; {@code risky} the mode skips approval prompts (Auto, bypass).
     */
    record State(
            Kind kind,
            List<Option> options,
            @Nullable String current,
            String name,
            @Nullable String why,
            boolean later,
            boolean risky) {

        boolean enabled() {
            return why == null;
        }
    }

    /** What the choices need of the window. */
    interface Host {
        Settings settings();

        /** Says {@code text} in the echo area. */
        void say(String text);

        /** The window's overlay layer for the picker, or null before it is built. */
        @Nullable
        OverlayHost overlay();

        @Nullable
        Window window();

        /** {@code chat}'s start choices changed while its agent does not run: its record and chips follow. */
        void startChoicesChanged(AdeChat chat);
    }

    private final Host host;

    /** Test seam: answers the picker instead of showing it (given the choices, returns the one picked or null). */
    @Nullable
    BiFunction<Kind, List<Option>, @Nullable Option> answerPicker;

    AdeAgentChoices(Host host) {
        this.host = host;
    }

    // --- what a chip shows -----------------------------------------------------------------------------------------

    /** What {@code chat}'s {@code kind} chip shows now. */
    State state(Kind kind, AdeChat chat) {
        AgentSession session = chat.agentSession();
        boolean live = session.isLive();
        List<Option> offered = kind == Kind.MODE
                ? session.modes().stream().map(AdeAgentChoices::option).toList()
                : session.models().stream().map(AdeAgentChoices::option).toList();
        String current = kind == Kind.MODE ? session.modeId() : session.modelId();
        String wanted = kind == Kind.MODE ? session.startModeId() : session.startModelId();
        return state(
                kind,
                session.agent().displayName(),
                live,
                offered,
                current,
                chat.session != null,
                known(host.settings(), session.agent(), kind),
                wanted);
    }

    /**
     * What {@code record}'s {@code kind} chip shows while the chat is shown read-only from its log (U17): no agent runs
     * for it here, so its record's start choice among what its agent last offered. A pick is kept in the record and
     * applies as Open, or a prompt, resumes the chat.
     */
    State state(Kind kind, SessionRecord record) {
        AcpAgentRegistry.AgentDef agent = AcpAgentRegistry.from(record.agentId());
        return state(
                kind,
                agent.displayName(),
                false,
                List.of(),
                null,
                true,
                known(host.settings(), agent, kind),
                kind == Kind.MODE ? record.mode() : record.model());
    }

    /** {@code record} with choice {@code id} of {@code kind} (empty: the agent's default) as its start choice. */
    static SessionRecord withChoice(SessionRecord record, Kind kind, String id) {
        String picked = id.isEmpty() ? null : id;
        return kind == Kind.MODE
                ? record.withModelAndMode(record.model(), picked)
                : record.withModelAndMode(picked, record.mode());
    }

    /**
     * What a chip shows. Pure: {@code live} whether the agent runs, {@code offered} and {@code current} its list and
     * choice then; {@code canWait} whether a pick may wait for the agent to start (a chat run here, not by an IDE
     * window), {@code known} what the agent last offered and {@code wanted} the start choice.
     */
    static State state(
            Kind kind,
            String agentName,
            boolean live,
            List<Option> offered,
            @Nullable String current,
            boolean canWait,
            List<Option> known,
            @Nullable String wanted) {
        if (live) {
            if (offered.isEmpty()) {
                String why = tr(kind == Kind.MODE ? "ade.choice.noModes" : "ade.choice.noModels", agentName);
                return new State(kind, List.of(), null, tr("ade.choice.default"), why, false, false);
            }
            return new State(
                    kind,
                    offered,
                    current,
                    nameOf(kind, offered, current),
                    null,
                    false,
                    kind == Kind.MODE && risky(current));
        }
        if (!canWait || known.isEmpty()) {
            return new State(
                    kind,
                    List.of(),
                    wanted,
                    wanted == null ? tr("ade.choice.default") : nameOf(kind, known, wanted),
                    tr(kind == Kind.MODE ? "ade.choice.noAgentModes" : "ade.choice.noAgentModels", agentName),
                    false,
                    kind == Kind.MODE && risky(wanted));
        }
        List<Option> options = withDefault(known);
        if (wanted != null && options.stream().noneMatch(o -> o.id().equals(wanted))) {
            options.add(new Option(wanted, unlisted(kind, wanted), ""));
        }
        return new State(
                kind, options, wanted, nameOf(kind, options, wanted), null, true, kind == Kind.MODE && risky(wanted));
    }

    /** {@code known} after the agent's default (an option with an empty id): a start choice may leave the agent's own. */
    static List<Option> withDefault(List<Option> known) {
        List<Option> out = new ArrayList<>();
        out.add(new Option("", tr("ade.choice.default"), ""));
        out.addAll(known);
        return out;
    }

    /**
     * {@code id}'s name among {@code options}; the agent's default for none; and, for an id the agent did not list (it
     * switched to it itself, as after a plan's Implement), "Agent mode (id)" rather than the bare id (ADE review
     * 2026-12-10, U13).
     */
    static String nameOf(Kind kind, List<Option> options, @Nullable String id) {
        if (id == null || id.isEmpty()) {
            return tr("ade.choice.default");
        }
        for (Option o : options) {
            if (o.id().equals(id)) {
                return o.name();
            }
        }
        return unlisted(kind, id);
    }

    /** What an id the agent did not list is called: "Agent mode (default)". Pure. */
    static String unlisted(Kind kind, String id) {
        return tr(
                switch (kind) {
                    case MODE -> "ade.choice.unlistedMode";
                    case MODEL -> "ade.choice.unlistedModel";
                    case EFFORT -> "ade.choice.unlistedEffort";
                },
                id);
    }

    /**
     * What {@code chat}'s effort chip shows: the levels its live agent offers in its {@code thought_level} config
     * option, the one in force named; null (the chip hides) when the agent does not run or offers none.
     */
    @Nullable
    State effortState(AdeChat chat) {
        AgentSession session = chat.agentSession();
        return effortState(
                session.isLive(),
                session.efforts().stream().map(AdeAgentChoices::option).toList(),
                session.effortId());
    }

    /** What the effort chip shows: null unless {@code live} and {@code offered} has levels. Pure. */
    static @Nullable State effortState(boolean live, List<Option> offered, @Nullable String current) {
        if (!live || offered.isEmpty()) {
            return null;
        }
        return new State(Kind.EFFORT, offered, current, nameOf(Kind.EFFORT, offered, current), null, false, false);
    }

    /**
     * Whether mode {@code id} lets the agent act without asking: Claude Code's Auto and bypass, Gemini's YOLO,
     * Codex's full access. Edit (accept edits) still asks before commands, and Claude Code's {@code dontAsk} refuses
     * what was not allowed beforehand, so neither is. Pure.
     */
    static boolean risky(@Nullable String id) {
        if (id == null) {
            return false;
        }
        String s = id.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        return s.equals("auto")
                || s.contains("bypass")
                || s.contains("yolo")
                || s.contains("fullaccess")
                || s.contains("danger");
    }

    /** The choice after {@code state}'s current one, wrapping; null when there is none to move to. Pure. */
    static @Nullable Option next(State state) {
        List<Option> options = state.options();
        if (!state.enabled() || options.size() < 2) {
            return null;
        }
        String current = state.current() == null ? "" : state.current();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).id().equals(current)) {
                return options.get((i + 1) % options.size());
            }
        }
        return options.getFirst();
    }

    // --- what an agent offered, kept per agent ---------------------------------------------------------------------

    /**
     * What {@code agent} last offered in the ADE ({@link Settings#getAdeKnownModes}); for the Claude Code CLI before it
     * ever ran, its own four modes. Empty when nothing is known.
     */
    static List<Option> known(Settings settings, AcpAgentRegistry.AgentDef agent, Kind kind) {
        Map<String, String> kept =
                (kind == Kind.MODE ? settings.getAdeKnownModes() : settings.getAdeKnownModels()).get(agent.id());
        List<Option> out = new ArrayList<>();
        if (kept != null) {
            kept.forEach((id, name) -> out.add(new Option(id, name == null || name.isBlank() ? id : name, "")));
        }
        if (out.isEmpty() && kind == Kind.MODE && agent == AcpAgentRegistry.AgentDef.CLAUDE_CLI) {
            for (ClaudeCli.Mode mode : ClaudeCli.Mode.values()) {
                out.add(new Option(mode.id, mode.title(), mode.description()));
            }
        }
        return out;
    }

    /**
     * Keeps what {@code session}'s agent offers now as what it last offered; true when that changed what is kept (the
     * settings are then to be saved). Empty lists are not kept: an agent between sessions offers nothing.
     */
    static boolean learn(Settings settings, AgentSession session) {
        String agent = session.agent().id();
        boolean changed = keep(
                settings.getAdeKnownModes(),
                agent,
                session.modes().stream().map(AdeAgentChoices::option).toList());
        return keep(
                        settings.getAdeKnownModels(),
                        agent,
                        session.models().stream().map(AdeAgentChoices::option).toList())
                || changed;
    }

    private static boolean keep(Map<String, Map<String, String>> store, String agent, List<Option> offered) {
        if (offered.isEmpty()) {
            return false;
        }
        Map<String, String> now = new LinkedHashMap<>();
        offered.forEach(o -> now.put(o.id(), o.name()));
        Map<String, String> was = store.get(agent);
        if (was != null && List.copyOf(was.entrySet()).equals(List.copyOf(now.entrySet()))) {
            return false;
        }
        store.put(agent, now);
        return true;
    }

    /** What the New session dialog offers for {@code agent}: what it last offered, and its last new session's choice. */
    static AdeNewSessionDialog.Offer offer(Settings settings, AcpAgentRegistry.AgentDef agent) {
        return new AdeNewSessionDialog.Offer(
                known(settings, agent, Kind.MODEL),
                settings.getAdeStartModels().get(agent.id()),
                known(settings, agent, Kind.MODE),
                settings.getAdeStartModes().get(agent.id()));
    }

    static Option option(AcpJson.ModeInfo mode) {
        return new Option(mode.id(), mode.name(), mode.description());
    }

    static Option option(AcpJson.ModelInfo model) {
        return new Option(model.modelId(), model.name(), model.description());
    }

    // --- picking -----------------------------------------------------------------------------------------------------

    /**
     * Puts {@code chat} in choice {@code id} of {@code kind} (empty: the agent's default). A live agent is switched
     * ({@link AgentSession#setMode}, {@link AgentSession#setModel}); otherwise the pick is the chat's start choice and
     * applies as its agent starts.
     */
    void pick(AdeChat chat, Kind kind, String id) {
        AgentSession session = chat.agentSession();
        if (kind == Kind.EFFORT) {
            // Offered only while the agent runs: a level is never kept as a start choice.
            session.efforts().stream()
                    .filter(e -> e.id().equals(id))
                    .findFirst()
                    .ifPresentOrElse(session::setEffort, () -> host.say(tr("ade.choice.noEffort")));
            return;
        }
        if (session.isLive()) {
            if (kind == Kind.MODE) {
                session.modes().stream()
                        .filter(m -> m.id().equals(id))
                        .findFirst()
                        .ifPresent(session::setMode);
            } else {
                session.models().stream()
                        .filter(m -> m.modelId().equals(id))
                        .findFirst()
                        .ifPresent(session::setModel);
            }
            return;
        }
        if (chat.session == null) {
            host.say(state(kind, chat).why() instanceof String why ? why : tr("ade.session.noneOpen"));
            return;
        }
        String picked = id.isEmpty() ? null : id;
        if (kind == Kind.MODE) {
            session.startWith(session.startModelId(), picked);
        } else {
            session.startWith(picked, session.startModeId());
        }
        host.startChoicesChanged(chat);
        State now = state(kind, chat);
        host.say(tr(
                kind == Kind.MODE ? "ade.choice.mode.later" : "ade.choice.model.later",
                nameOf(kind, now.options(), picked)));
    }

    /** {@code ade.cycleMode}: {@code chat}'s next mode, as Shift+Tab does in Claude Code; says the mode it is in. */
    void cycle(AdeChat chat) {
        State state = state(Kind.MODE, chat);
        Option next = next(state);
        if (next == null) {
            host.say(state.why() != null ? Objects.requireNonNull(state.why()) : tr("ade.choice.oneMode"));
            return;
        }
        pick(chat, Kind.MODE, next.id());
        if (!state.later()) {
            host.say(tr(risky(next.id()) ? "ade.choice.modeNowRisky" : "ade.choice.modeNow", next.name()));
        }
    }

    /**
     * {@code agent.selectMode} / {@code agent.selectModel} on {@code chat}: the IDE's picker over the same choices the
     * chip offers, the one in force marked; or, when there is nothing to pick, why.
     */
    void choose(AdeChat chat, Kind kind) {
        State state = state(kind, chat);
        if (!state.enabled()) {
            host.say(Objects.requireNonNull(state.why()));
            return;
        }
        Consumer<@Nullable Option> picked = o -> {
            if (o != null) {
                pick(chat, kind, o.id());
            }
        };
        BiFunction<Kind, List<Option>, @Nullable Option> answer = answerPicker;
        if (answer != null) {
            picked.accept(answer.apply(kind, state.options()));
            return;
        }
        String current = state.current() == null ? "" : state.current();
        Supplier<List<Option>> items = state::options;
        QuickOpen<Option> picker = new QuickOpen<>(
                tr(kind == Kind.MODE ? "command.agent.selectMode" : "command.agent.selectModel"),
                tr(kind == Kind.MODE ? "palette.agent.selectModePrompt" : "palette.agent.selectModelPrompt"),
                items,
                o -> o.id().equals(current) ? tr("ade.choice.current", o.name()) : o.name(),
                Option::description,
                picked::accept);
        OverlayHost layer = host.overlay();
        Window owner = host.window();
        if (layer == null || owner == null) {
            return; // not built into a window yet: there is nowhere to show the picker
        }
        picker.setOverlayHost(layer);
        picker.show(owner);
    }
}
