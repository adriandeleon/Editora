package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.agent.AcpJson;
import com.editora.agent.AgentOutward;
import com.editora.agent.PermissionScopes;
import com.editora.config.Settings;
import com.editora.io.PathKeys;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One chat's side of the outward gate (H5 of docs/ade-harness-wants.md, D4; docs/ade-sessions.md, "Outward
 * actions"), for a chat whose place watches it ({@link AgentSession.Place#outwardGate}, the ADE's). A permission
 * request for an outward command is asked on an outward card, whatever the chat's mode and whatever rule it kept: it
 * offers this once, or "Always allow" that class in the project, never "for this chat". A class the project allows is
 * answered unasked. An outward command the agent ran without asking (an ACP agent in a mode that asks nothing) is
 * flagged in the turn once it ran. The agents inside Editora ask before such a command themselves, through
 * {@link AgentOutward#watch}. FX thread, but {@link #start} and {@link #gate}.
 */
final class AgentOutwardCards {

    /** The option id of "Always allow this class in this project"; never sent to the agent. */
    static final String ALWAYS_OPTION = "editora.outward.always";

    /** How a permission request is answered: unasked with {@code allowWith}, or on {@code card}. */
    record Outcome(
            @Nullable String allowWith,
            AcpJson.@Nullable PermissionRequest card,
            AgentOutward.@Nullable Hit hit,
            @Nullable String projectKey,
            AcpJson.@Nullable PermissionOption once) {}

    private volatile AgentOutward.@Nullable Gate gate;

    /** Commands asked about on an outward card (or answered by a project rule) whose run has not been seen yet. */
    private final Set<String> asked = new HashSet<>();

    /** Each tool call's command, by call id, until it ends: a call's later updates may leave the command out. */
    private final Map<String, String> commands = new HashMap<>();

    /** The calls flagged already: a call ends once. */
    private final Set<String> flagged = new HashSet<>();

    /** The chat's agent session {@code sessionId} started under {@code gate} (null: not watched). Any thread. */
    void start(String sessionId, AgentOutward.@Nullable Gate gate) {
        this.gate = gate;
        if (gate != null) {
            AgentOutward.watch(sessionId, gate);
        }
    }

    /** Agent session {@code sessionId} ended (null: none had started): its gate goes. */
    void end(@Nullable String sessionId) {
        if (sessionId != null) {
            AgentOutward.watch(sessionId, null);
        }
        gate = null;
        asked.clear();
        commands.clear();
    }

    /** The chat's gate, or null when it is not watched. Any thread. */
    AgentOutward.@Nullable Gate gate() {
        return gate;
    }

    /** What a class is, as cards and Settings name it ("pushes to other branches"). */
    static String label(AgentOutward.Kind kind) {
        return AgentOutward.label(kind);
    }

    /** The classes allowed in the project keyed {@code projectKey} (null: none of its own): the default and its rules. */
    static Set<AgentOutward.Kind> allowed(Settings settings, @Nullable String projectKey) {
        EnumSet<AgentOutward.Kind> out = EnumSet.copyOf(AgentOutward.DEFAULT_ALLOWED);
        if (projectKey != null) {
            for (AgentOutward.Kind k : AgentOutward.Kind.values()) {
                if (settings.agentAlwaysAllows(projectKey, k.ruleKey())) {
                    out.add(k);
                }
            }
        }
        return out;
    }

    /**
     * How {@code request} is answered when it runs an outward command: unasked when every outward part of it is of a
     * class the project allows, else on an outward card. Null when the chat is not watched, or the request runs no
     * outward command but the session's own push (its mode's ordinary card asks for that).
     */
    @Nullable
    Outcome check(AcpJson.PermissionRequest request, Settings settings, @Nullable Path project) {
        AgentOutward.Gate g = gate;
        String command = PermissionScopes.commandOf(request);
        if (g == null || request.isQuestion() || command == null) {
            return null;
        }
        List<AgentOutward.Hit> hits = AgentOutward.classify(command, g.ownBranch());
        if (hits.stream().allMatch(h -> h.kind() == AgentOutward.Kind.OWN_PUSH)) {
            return null;
        }
        String projectKey = project == null ? null : PathKeys.key(project);
        Set<AgentOutward.Kind> allowed = allowed(settings, projectKey);
        AgentOutward.Hit hit = null;
        for (AgentOutward.Hit h : hits) {
            if (!allowed.contains(h.kind())) {
                hit = h;
                break;
            }
        }
        AcpJson.PermissionOption once = PermissionScopes.optionOf(request.options(), "allow_once");
        asked.add(command);
        if (hit == null) {
            // The project allows each class this command is of: answered as a kept rule is, unasked.
            return once == null ? null : new Outcome(once.optionId(), null, null, projectKey, once);
        }
        List<AcpJson.PermissionOption> options = new ArrayList<>();
        for (AcpJson.PermissionOption o : request.options()) {
            if (o.kind().equals("allow_always")) {
                continue; // the agent's own standing allow would let the next one through unasked
            }
            options.add(o);
            if (o == once && projectKey != null) {
                options.add(new AcpJson.PermissionOption(
                        ALWAYS_OPTION, tr("agent.outward.allowProject", label(hit.kind())), "allow_project"));
            }
        }
        AcpJson.PermissionRequest card = new AcpJson.PermissionRequest(
                AgentOutward.MARK + " " + tr("agent.outward.title", label(hit.kind())),
                List.copyOf(options),
                request.toolCall(),
                request.sessionId());
        return new Outcome(null, card, hit, projectKey, once);
    }

    /**
     * The card {@code outcome} asked was answered {@code chosen}: "Always allow" keeps the class's rule for the project
     * (then {@code save} runs) and answers with the agent's one-time allow. Returns the option to send the agent.
     */
    static @Nullable String answered(Outcome outcome, @Nullable String chosen, Settings settings, Runnable save) {
        if (!ALWAYS_OPTION.equals(chosen)) {
            return chosen;
        }
        AgentOutward.Hit hit = outcome.hit();
        String project = outcome.projectKey();
        if (hit != null
                && project != null
                && settings.addAgentAllowRule(project, hit.kind().ruleKey())) {
            save.run();
        }
        AcpJson.PermissionOption once = outcome.once();
        return once == null ? null : once.optionId();
    }

    /**
     * A tool call of the chat's agent, new or updated: once one with an outward command has ended, and no outward card
     * asked about that command, a line in the turn says it ran unasked ({@code add} gets it). Not while a chat is
     * replayed.
     */
    void observe(
            AcpJson.ToolCall call,
            boolean replaying,
            Settings settings,
            @Nullable Path project,
            Consumer<TranscriptEvent> add) {
        AgentOutward.Gate g = gate;
        if (g == null) {
            return;
        }
        String command = call.command();
        if (command != null && !command.isBlank()) {
            commands.put(call.id(), command.strip());
        }
        String status = call.status();
        if (!"completed".equals(status) && !"failed".equals(status)) {
            return;
        }
        String ran = commands.remove(call.id());
        if (ran == null || replaying || asked.remove(ran) || flagged.contains(call.id())) {
            return;
        }
        AgentOutward.Hit hit = AgentOutward.firstAsked(
                ran, g.ownBranch(), allowed(settings, project == null ? null : PathKeys.key(project)));
        if (hit == null) {
            return;
        }
        flagged.add(call.id());
        add.accept(new TranscriptEvent.Line(
                AgentOutward.MARK + " " + tr("agent.outward.unasked", label(hit.kind()), hit.part())));
    }
}
