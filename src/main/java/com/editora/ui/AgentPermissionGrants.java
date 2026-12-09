package com.editora.ui;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import com.editora.agent.AcpJson;
import com.editora.agent.PermissionScopes;
import com.editora.config.PathKeys;
import com.editora.config.Settings;
import org.jspecify.annotations.Nullable;

/**
 * One agent session's remembered answers to its permission requests: the rules answered "Allow for this session",
 * which end with the session, and the project's "Always allow" rules in {@link Settings#getAgentAllowRules}. Each
 * {@link AgentSession} has its own, so an answer in one chat never answers another chat's request. FX thread.
 */
final class AgentPermissionGrants {

    /**
     * A request as it is to be asked: the agent's request, the card's, the rule an answer to it may keep (null: none)
     * and the project key an "Always" answer is kept under (null: "Always" is not offered).
     */
    record Asked(
            AcpJson.PermissionRequest original,
            AcpJson.PermissionRequest shown,
            PermissionScopes.@Nullable Rule rule,
            @Nullable String project) {}

    private final Set<String> sessionRules = new HashSet<>();

    /**
     * The option to answer {@code request} with unasked, because a rule kept for this session or for
     * {@code projectRoot} covers it (the agent's one-time allow), or null when the user is to be asked.
     */
    @Nullable
    String allowedByRule(Asked asked, Settings settings) {
        PermissionScopes.Rule rule = asked.rule();
        AcpJson.PermissionOption once =
                PermissionScopes.optionOf(asked.original().options(), "allow_once");
        if (rule == null || once == null) {
            return null;
        }
        String project = asked.project();
        boolean kept = sessionRules.contains(rule.key())
                || (project != null && settings.agentAlwaysAllows(project, rule.key()));
        return kept ? once.optionId() : null;
    }

    /**
     * Works out how {@code request} is asked: the scope menu when an answer to it may be remembered, with what it
     * would cover. {@code folder} is the folder the agent works in, which a remembered change must stay inside;
     * {@code projectRoot} the project an "Always" rule is kept for (null: none, so none is offered);
     * {@code protectedDir} the editor's own configuration, which no remembered change covers.
     */
    static Asked ask(
            AcpJson.PermissionRequest request,
            @Nullable Path folder,
            @Nullable Path projectRoot,
            @Nullable Path protectedDir) {
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(request, folder, protectedDir);
        // "Always" is kept for the project, and a change it covers must land inside the project itself (a chat's
        // folder may be a worktree beside it).
        boolean always = rule != null
                && rule.mayBeAlways()
                && projectRoot != null
                && (rule.kind() != PermissionScopes.Kind.EDIT
                        || PermissionScopes.editsStayInside(request, projectRoot, protectedDir));
        String project = always && projectRoot != null ? PathKeys.key(projectRoot) : null;
        return new Asked(request, PermissionScopes.withScopes(request, rule, always), rule, project);
    }

    /**
     * The card answered {@code asked} with {@code chosen}: keeps the rule its scope says to (an "Always" one in
     * {@code settings}, then {@code save} runs) and returns the option to send the agent (null: none).
     */
    @Nullable
    String answered(Asked asked, @Nullable String chosen, Settings settings, Runnable save) {
        PermissionScopes.Choice choice = PermissionScopes.resolve(asked.original(), chosen);
        PermissionScopes.Rule rule = asked.rule();
        if (rule != null && choice.optionId() != null) {
            switch (choice.scope()) {
                case SESSION -> sessionRules.add(rule.key());
                case ALWAYS -> {
                    // Only where the card offered it; anything else is this one answer.
                    String project = asked.project();
                    if (project != null && settings.addAgentAllowRule(project, rule.key())) {
                        save.run();
                    }
                }
                case ONCE -> {}
            }
        }
        return choice.optionId();
    }

    /** Forgets the session's rules: the agent session ended. */
    void clear() {
        sessionRules.clear();
    }

    /** The session's rules, for tests. */
    Set<String> sessionRules() {
        return Set.copyOf(sessionRules);
    }
}
