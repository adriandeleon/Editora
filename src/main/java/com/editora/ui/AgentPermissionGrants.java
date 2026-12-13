package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import com.editora.agent.AcpJson;
import com.editora.agent.PermissionScopes;
import com.editora.config.PathKeys;
import com.editora.config.Settings;
import com.editora.io.PathContainment;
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
        // folder may be a worktree beside it). A chat whose agent works in another project altogether (one resumed
        // from "All chats") neither uses this project's rules nor adds to them (ADE review round 2, P6).
        boolean always = rule != null
                && rule.mayBeAlways()
                && projectRoot != null
                && (folder == null || belongsTo(folder, projectRoot))
                && (rule.kind() != PermissionScopes.Kind.EDIT
                        || PermissionScopes.editsStayInside(request, projectRoot, protectedDir));
        String project = always && projectRoot != null ? PathKeys.key(projectRoot) : null;
        return new Asked(request, PermissionScopes.withScopes(request, rule, always), rule, project);
    }

    /**
     * Whether an agent working in {@code folder} works on {@code projectRoot}: the project itself, a folder inside it,
     * or a Git worktree of its repository (whose {@code .git} file points into the project's {@code .git/worktrees}).
     * Reads the disk.
     */
    static boolean belongsTo(Path folder, Path projectRoot) {
        Path f = real(folder);
        Path root = real(projectRoot);
        if (f.startsWith(root)) {
            return true;
        }
        Path dotGit = f.resolve(".git");
        if (!Files.isRegularFile(dotGit, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            String line = Files.readString(dotGit).strip();
            if (!line.startsWith("gitdir:")) {
                return false;
            }
            Path gitDir = f.resolve(line.substring("gitdir:".length()).strip());
            return real(gitDir).startsWith(root.resolve(".git").resolve("worktrees"));
        } catch (IOException | RuntimeException unreadable) {
            return false;
        }
    }

    /**
     * {@code p}'s real path; for a folder not there (yet), its nearest existing folder's real path with the rest kept,
     * so it compares with a real root (macOS's /var is /private/var; Windows' RUNNER~1 is the long name). Its absolute
     * normal form when even that cannot be resolved.
     */
    private static Path real(Path p) {
        try {
            return PathContainment.realOrNearest(p);
        } catch (IOException | RuntimeException e) {
            return p.toAbsolutePath().normalize();
        }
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

    /**
     * Whether rule {@code key} was kept for this session by hand: a rule the editor asks about itself, such as {@link
     * AgentSession#START_RULE}, which no agent's request can produce ({@link PermissionScopes#ruleFor} keys never
     * look like it).
     */
    boolean keeps(String key) {
        return sessionRules.contains(key);
    }

    /** Keeps rule {@code key} for this session: an editor's own card was answered "…, and allow for this chat". */
    void keep(String key) {
        sessionRules.add(key);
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
