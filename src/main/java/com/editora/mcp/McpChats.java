package com.editora.mcp;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

/**
 * Which ADE chat an MCP request comes from (docs/ade-side-sessions.md, "Knowing the caller"): each chat's agent is
 * given a random token through its relay's environment ({@link #TOKEN_ENV}, never its command line, which any local
 * user can read), the relay sends it on each request ({@link #TOKEN_HEADER}), and the server finds the chat's
 * {@link Chat} here: its id, for the chat's browser tools on its own tab (docs/ade-browser.md, B3), and its {@link
 * Sessions}. A request with no token, or one no chat holds, gets neither: the user's own MCP clients, connected from
 * outside, never see them, and no program can name a chat to drive its browser.
 *
 * <p>App-wide, not the server's: the server is made again when a window takes it over, and the tokens stay valid.
 * Thread-safe.
 */
public final class McpChats {

    /** The environment variable the ADE gives a chat's relay ({@code editora mcp}): the chat's token. */
    public static final String TOKEN_ENV = "EDITORA_CHAT_TOKEN";

    /** The header the relay sends the token in, on every request. */
    public static final String TOKEN_HEADER = "Editora-Chat-Token";

    /**
     * The tools only a chat's agent is offered: its side sessions' (docs/ade-side-sessions.md, part B), and the window
     * tools that act on its own chat (docs/ade-ccd-gaps-2026-12-11.md, G7 and G9).
     */
    public static final List<String> TOOLS = List.of(
            "start_session",
            "send_to_session",
            "list_sessions",
            "show_pane",
            "set_title",
            "propose_session",
            "mark_chapter",
            "coverage_of_changes",
            "objective_get",
            "request_decision",
            "objective_plan",
            "suggest_criteria",
            "objective_assign");

    /**
     * The objective tools of {@link #TOOLS} (docs/design/ade/objectives.md, O3): offered only to a chat whose window has
     * objectives switched on ({@link Sessions#objectives}).
     */
    public static final List<String> OBJECTIVE_TOOLS =
            List.of("objective_get", "request_decision", "objective_plan", "suggest_criteria", "objective_assign");

    /** The panes {@code show_pane} names, in the stripe's order. */
    public static final List<String> PANES =
            List.of("diff", "plan", "terminal", "files", "run", "problems", "pr", "preview", "git");

    private static final Map<String, Chat> BY_TOKEN = new ConcurrentHashMap<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    private McpChats() {}

    /**
     * What a chat's agent may do with side sessions, for the chat it was registered for. Called on the server's worker
     * threads; each call may wait for the user (the start card) and is ended by an interrupt when the client cancels.
     */
    public interface Sessions {
        /**
         * {@code start_session}: asks the user, then starts a side session of the caller. {@code commit} is called as
         * the user says Start, before anything starts: false means the client cancelled the call first, and nothing
         * may start; after a true, a cancel no longer stops the call.
         */
        Reply<Started> start(Start request, BooleanSupplier commit) throws InterruptedException;

        /** {@code send_to_session}: a message to one of the caller's side sessions, or to its parent. */
        Reply<String> send(String session, String message) throws InterruptedException;

        /** {@code list_sessions}: the caller's family. */
        Reply<List<Member>> list() throws InterruptedException;

        /**
         * Asks the user, on a card in the caller's transcript, whether its agent may open {@code url}, on {@code host},
         * in the chat's browser tab (docs/ade-browser.md, "Which sites the agent may open"): one of {@link #SITE_ONCE},
         * {@link #SITE_CHAT} and {@link #SITE_DENY}, or null when nobody answered. Blocks; an interrupt withdraws the
         * card. None by default: a chat with nobody to ask.
         */
        default @Nullable String askSite(String host, String url) throws InterruptedException {
            return null;
        }

        /**
         * {@code show_pane}: shows side pane {@code pane} (one of {@link #PANES}) for the caller's own chat, the Files
         * pane at {@code path} and {@code line} (1-based; 0: none) when given. Never another chat, and never the
         * keyboard out of a composer the user is typing in. What was done, or why not. None by default.
         */
        default Reply<String> showPane(String pane, @Nullable String path, int line) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /** {@code set_title}: renames the caller's chat, unless the user named it by hand. None by default. */
        default Reply<String> setTitle(String title) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code propose_session}: a card in the caller's transcript proposing a side session, which starts nothing
         * until the user presses Start. Its id, or why not. None by default.
         */
        default Reply<String> propose(Proposal proposal) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /** {@code mark_chapter}: a chapter divider in the caller's transcript. None by default. */
        default Reply<String> markChapter(String title) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code propose_edit} of the caller's agent, and its {@code edit_buffer} while every agent edit needs
         * approval: asks the user, on a card in the caller's transcript showing the diff, whether {@code path} may go
         * from {@code before} to {@code after} ({@code why}: the agent's reason, shown with it; null for none).
         * {@link #EDIT_ACCEPTED}, {@link #EDIT_REJECTED} or {@link #EDIT_UNANSWERED}, or refused when the chat has
         * nowhere to ask. Blocks; an interrupt (the client's cancel) withdraws the card. Refused by default.
         */
        default Reply<String> reviewEdit(String path, String before, String after, @Nullable String why)
                throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * An agent's planned change while its edits need approval ({@code rename_symbol}, {@code apply_code_action},
         * {@code format_buffer}; docs/mcp-refactor-tools.md): asks on one card in the caller's transcript showing each
         * file's diff, as {@link #reviewEdit} does for one file. Its answers are {@link #reviewEdit}'s. Refused by
         * default.
         */
        default Reply<String> reviewChange(McpBridge.PlannedChange change, @Nullable String why)
                throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * The caller's permission mode now (its agent's mode id), or null when unknown. While every agent edit needs
         * approval, a chat in a mode that edits without asking ({@link McpChats#editsUnasked}) has its {@code
         * edit_buffer} applied at once: the chat's mode decides for its agent's Editora edits as for its own file
         * tools (2026-12-14: a Claude Code chat on Auto got a card for each edit_buffer). Null by default: the setting
         * decides. Never blocks for long; called on the server's worker threads.
         */
        default @Nullable String mode() {
            return null;
        }

        /**
         * {@code todo_scan} with {@code added_by_session} (T8 of docs/ade-ide-tools.md): the TODO, FIXME, XXX, HACK and NOTE
         * comments and skipped tests the caller's changes added, as its ship track's Left behind lists them, in
         * todo_scan's shape (no tag or priority). Refused by default: a chat with no window.
         */
        default Reply<List<McpBridge.TodoItem>> leftBehind() throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code coverage_of_changes} (T2 of docs/ade-ide-tools.md): the lines the caller's change added that its
         * folder's coverage report has no hits for, as its Run pane's Untested changes lists them. Read-only. Refused
         * by default: a chat with no window.
         */
        default Reply<Coverage> coverageOfChanges() throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * Whether the caller's window has objectives switched on (O3): only then is it offered {@link
         * #OBJECTIVE_TOOLS}. Read on the server's worker threads; never blocks. False by default.
         */
        default boolean objectives() {
            return false;
        }

        /**
         * Why the caller's limits (C9, {@link com.editora.agent.AgentLimits}) refuse it a tool of class {@code tool}, on
         * {@code file}, the caller working in {@code folder} (null: not known); null when they do not. Read on the
         * server's worker threads; never waits for the window.
         */
        default @Nullable String limited(
                com.editora.agent.AgentLimits.Tool tool,
                java.nio.file.@Nullable Path folder,
                java.nio.file.@Nullable Path file) {
            return null;
        }

        /**
         * Why the caller may not read {@code file}, working in {@code folder} (C11: left out of its objective); null when
         * it may. As {@link #limited} otherwise.
         */
        default @Nullable String leftOut(java.nio.file.@Nullable Path folder, java.nio.file.@Nullable Path file) {
            return null;
        }

        /** {@code objective_get}: the caller's open objective, or why there is none. Refused by default. */
        default Reply<ObjectiveView> objective() throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code request_decision}: puts {@code ask} to the developer on the caller's objective and returns at once
         * with the decision's id; the answer comes later, as the caller's next prompt. Never answered by silence.
         * Refused by default.
         */
        default Reply<String> requestDecision(DecisionAsk ask) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code objective_plan}: sets the caller's objective's plan to {@code steps}, whole and in order (O6), and
         * returns the plan as kept, with the steps' ids. Refused by default.
         */
        default Reply<ObjectiveView> setPlan(List<PlanStepAsk> steps) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code suggest_criteria}: suggests {@code criteria} for the caller's objective, its lead's only (C3); each
         * waits on the card for the developer to add or drop it. Returns how many were new. Refused by default.
         */
        default Reply<Integer> suggestCriteria(List<String> criteria) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /**
         * {@code objective_assign}: gives steps of the caller's objective's plan to its runs, the coordinator's only
         * (C8): all of them, or none. Returns the objective as kept. Refused by default.
         */
        default Reply<ObjectiveView> assign(List<AssignAsk> steps) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }

        /** {@code objective_get} with {@code report}: the whole text of one of its roles' reports (C8). */
        default Reply<String> report(String id) throws InterruptedException {
            return Reply.refused(NO_WINDOW);
        }
    }

    /**
     * One step {@code objective_assign} gives (C8): its id, who does it ({@code lead} or a role's name), and the files
     * it is to change (null: those it has).
     */
    public record AssignAsk(
            String step, String owner, @Nullable List<String> files) {
        public AssignAsk {
            files = files == null ? null : List.copyOf(files);
        }
    }

    /**
     * One step {@code objective_plan} sends (O6): the id it had ({@code ""} for a new step), its text, status ({@code
     * pending}, {@code in_progress}, {@code completed}), priority ({@code ""} for none), the 1-based places in the same
     * list of the steps it waits for, the criterion that checks it ({@code ""} for none), and who does it ({@code
     * lead}, a role's name, {@code ""} when not given: C5), what it is for and why it is done this way ({@code ""} when
     * not given: C7), and the files it is to change (null when not given: C8), and its recipe's stage, from 1
     * (null when not given: C9). Texts already cut.
     */
    public record PlanStepAsk(
            String id,
            String text,
            String status,
            String priority,
            List<Integer> dependsOn,
            String criterion,
            String owner,
            String intent,
            String why,
            @Nullable List<String> files,
            @Nullable Integer stage) {
        public PlanStepAsk {
            dependsOn = List.copyOf(dependsOn);
            files = files == null ? null : List.copyOf(files);
        }

        /** A step whose stage is not given. */
        public PlanStepAsk(
                String id,
                String text,
                String status,
                String priority,
                List<Integer> dependsOn,
                String criterion,
                String owner,
                String intent,
                String why,
                @Nullable List<String> files) {
            this(id, text, status, priority, dependsOn, criterion, owner, intent, why, files, null);
        }

        /** A step whose files are not given. */
        public PlanStepAsk(
                String id,
                String text,
                String status,
                String priority,
                List<Integer> dependsOn,
                String criterion,
                String owner,
                String intent,
                String why) {
            this(id, text, status, priority, dependsOn, criterion, owner, intent, why, null);
        }

        /** A step whose intent and reason are not given. */
        public PlanStepAsk(
                String id,
                String text,
                String status,
                String priority,
                List<Integer> dependsOn,
                String criterion,
                String owner) {
            this(id, text, status, priority, dependsOn, criterion, owner, "", "");
        }

        /** A step whose owner is not given. */
        public PlanStepAsk(
                String id, String text, String status, String priority, List<Integer> dependsOn, String criterion) {
            this(id, text, status, priority, dependsOn, criterion, "");
        }
    }

    /**
     * A step of an {@link ObjectiveView}'s plan: its id, text and status as its agent gave it, whether it is done
     * ({@code done}: {@code yes}, {@code no}, {@code claimed} when its criterion is not met, or {@code
     * fails_as_expected} when its test failed on the code before the change, as it should, and work is left: C5), the
     * steps it waits for, the criterion that checks it ({@code ""} for none), who does it ({@code lead} or a role), and
     * its intent and reason ({@code ""} for none: C7), and the files it is to change (empty when not said: C8),
     * and its recipe's stage (0 when not said: C9).
     */
    public record PlanStepView(
            String id,
            String text,
            String status,
            String done,
            List<String> dependsOn,
            String criterion,
            String owner,
            String intent,
            String why,
            List<String> files,
            int stage) {
        public PlanStepView {
            dependsOn = List.copyOf(dependsOn);
            files = List.copyOf(files);
        }

        /** A step of no stage. */
        public PlanStepView(
                String id,
                String text,
                String status,
                String done,
                List<String> dependsOn,
                String criterion,
                String owner,
                String intent,
                String why,
                List<String> files) {
            this(id, text, status, done, dependsOn, criterion, owner, intent, why, files, 0);
        }

        /** A step that names no files. */
        public PlanStepView(
                String id,
                String text,
                String status,
                String done,
                List<String> dependsOn,
                String criterion,
                String owner,
                String intent,
                String why) {
            this(id, text, status, done, dependsOn, criterion, owner, intent, why, List.of());
        }

        /** A step with no intent and no reason. */
        public PlanStepView(
                String id,
                String text,
                String status,
                String done,
                List<String> dependsOn,
                String criterion,
                String owner) {
            this(id, text, status, done, dependsOn, criterion, owner, "", "");
        }

        /** A step of the lead's. */
        public PlanStepView(
                String id, String text, String status, String done, List<String> dependsOn, String criterion) {
            this(id, text, status, done, dependsOn, criterion, "lead");
        }
    }

    /**
     * {@code request_decision}'s question (O3): what is to be decided, what the agent knows, the alternatives, the index
     * of the one it recommends (-1: none) and the risk; the components it touches, the ids of the plan's steps that
     * wait for it (none: the whole objective) and how many minutes the developer has (0: no limit), C6. Texts already
     * cut to their limits.
     */
    public record DecisionAsk(
            String question,
            String context,
            List<DecisionOption> options,
            int recommended,
            String risk,
            List<String> affects,
            List<String> blocks,
            int limitMinutes) {
        public DecisionAsk {
            options = List.copyOf(options);
            affects = List.copyOf(affects);
            blocks = List.copyOf(blocks);
        }

        /** One the whole objective waits for, with no time limit. */
        public DecisionAsk(
                String question, String context, List<DecisionOption> options, int recommended, String risk) {
            this(question, context, options, recommended, risk, List.of(), List.of(), 0);
        }
    }

    /** One alternative of a {@link DecisionAsk}: a short label and its trade-offs. */
    public record DecisionOption(String label, String tradeoffs) {}

    /**
     * A stage of an {@link ObjectiveView}'s recipe (C9): its number from 1, its title, whether it is {@code passed},
     * {@code now} or {@code later}, its criteria's ids, and the tools it permits besides reading (null: no limit).
     */
    public record StageView(
            int number,
            String title,
            String state,
            List<String> criteria,
            @Nullable List<String> tools) {
        public StageView {
            criteria = List.copyOf(criteria);
            tools = tools == null ? null : List.copyOf(tools);
        }
    }

    /**
     * {@code objective_get}'s answer (O3): the caller's open objective as its brief has it, its state, its
     * decisions with their answers, and its plan (O6: its revision, where it came from, its live steps). Texts already
     * through the window's redaction. {@code stages}: its recipe's, when it is held to their order, and {@code stageNow}
     * what is said of the one it is in (C9).
     */
    public record ObjectiveView(
            String id,
            String outcome,
            String constraints,
            String autonomy,
            String state,
            @Nullable String reason,
            int revision,
            List<CriterionView> criteria,
            List<DecisionView> decisions,
            int planRevision,
            String planSource,
            List<PlanStepView> plan,
            List<RoleView> roles,
            List<ReportView> reports,
            List<StageView> stages,
            String stageNow) {
        public ObjectiveView {
            stages = List.copyOf(stages);
            criteria = List.copyOf(criteria);
            decisions = List.copyOf(decisions);
            plan = List.copyOf(plan);
            roles = List.copyOf(roles);
            reports = List.copyOf(reports);
        }

        /** One with no roles. */
        public ObjectiveView(
                String id,
                String outcome,
                String constraints,
                String autonomy,
                String state,
                @Nullable String reason,
                int revision,
                List<CriterionView> criteria,
                List<DecisionView> decisions,
                int planRevision,
                String planSource,
                List<PlanStepView> plan) {
            this(
                    id,
                    outcome,
                    constraints,
                    autonomy,
                    state,
                    reason,
                    revision,
                    criteria,
                    decisions,
                    planRevision,
                    planSource,
                    plan,
                    List.of(),
                    List.of(),
                    List.of(),
                    "");
        }

        /** An objective with no plan. */
        public ObjectiveView(
                String id,
                String outcome,
                String constraints,
                String autonomy,
                String state,
                @Nullable String reason,
                int revision,
                List<CriterionView> criteria,
                List<DecisionView> decisions) {
            this(
                    id,
                    outcome,
                    constraints,
                    autonomy,
                    state,
                    reason,
                    revision,
                    criteria,
                    decisions,
                    0,
                    "NONE",
                    List.of());
        }
    }

    /**
     * A role of an {@link ObjectiveView} (C8): its name, as a step's {@code owner} takes it, its kind, and whether it
     * works in a worktree of its own.
     */
    public record RoleView(String name, String kind, boolean ownWorktree) {}

    /** A role's report (C8): its id, the role's name and its first line; {@code objective_get} gives the rest. */
    public record ReportView(String id, String role, String title) {}

    /**
     * A criterion of an {@link ObjectiveView}: its id, text and status, and who marks it ({@code checkedBy}: {@code
     * developer}, or {@code tests} with the test class it names, O4).
     */
    public record CriterionView(String id, String text, String status, String checkedBy) {
        /** A criterion the developer marks. */
        public CriterionView(String id, String text, String status) {
            this(id, text, status, "developer");
        }
    }

    /**
     * A decision of an {@link ObjectiveView}: its id, question, status and the developer's answer ("" for none), and
     * the ids of the plan's steps that wait for it (C6; none: the whole objective does).
     */
    public record DecisionView(String id, String question, String status, String answer, List<String> blocks) {
        public DecisionView {
            blocks = List.copyOf(blocks);
        }

        /** One the whole objective waits for. */
        public DecisionView(String id, String question, String status, String answer) {
            this(id, question, status, answer, List.of());
        }
    }

    /**
     * {@code coverage_of_changes}'s answer (T2): the reports read (absolute paths; none: {@code hint} says where one
     * would come from), when the newest was written (epoch milliseconds; 0 for none), and each changed file with lines
     * no test ran, or that the report does not know.
     */
    public record Coverage(
            List<String> reports,
            long writtenMillis,
            List<CoverageFile> files,
            @Nullable String hint) {
        public Coverage {
            reports = List.copyOf(reports);
            files = List.copyOf(files);
        }
    }

    /**
     * A changed file of {@link Coverage}: its path relative to the session's folder, its added lines the report says
     * no test ran (1-based, ascending), whether the report is older than its last change ({@code stale}: run the tests
     * with coverage again before trusting it), and whether the report speaks of it at all.
     */
    public record CoverageFile(String path, List<Integer> untested, boolean stale, boolean inReport) {
        public CoverageFile {
            untested = List.copyOf(untested);
        }
    }

    /** {@link Sessions#reviewEdit}'s answers: Accept, Reject, or none in time (the card is withdrawn). */
    public static final String EDIT_ACCEPTED = "accepted";

    public static final String EDIT_REJECTED = "rejected";
    public static final String EDIT_UNANSWERED = "unanswered";

    /**
     * Whether permission mode {@code id} lets the agent edit files without asking: accept edits (the Claude Code CLI's
     * Edit, Claude Code's {@code acceptEdits}, Gemini's {@code autoEdit}), Auto (Claude Code's, Codex's) and the modes
     * that ask about nothing (bypass, YOLO, full access). Ask, Plan, read-only, Claude Code's {@code dontAsk} (it
     * refuses what was not allowed beforehand) and an unknown or missing mode are not. Pure.
     */
    public static boolean editsUnasked(@Nullable String id) {
        if (id == null) {
            return false;
        }
        String s = id.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        return s.equals("edit")
                || s.equals("acceptedits")
                || s.equals("autoedit")
                || s.equals("auto")
                || s.contains("bypass")
                || s.contains("yolo")
                || s.contains("fullaccess")
                || s.contains("danger");
    }

    /**
     * Whether permission mode {@code id} asks about nothing at all (bypass, YOLO, full access): the only modes in which a
     * planned change that moves, creates or deletes files applies without a card (docs/mcp-refactor-tools.md, D3).
     * Pure.
     */
    public static boolean asksNothing(@Nullable String id) {
        if (id == null) {
            return false;
        }
        String s = id.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        return s.contains("bypass") || s.contains("yolo") || s.contains("fullaccess") || s.contains("danger");
    }

    /**
     * Whether Editora shows its own card for an agent's call of its tool {@code tool} ({@code edit_buffer}, without the
     * {@code mcp__editora__} prefix), so the agent's permission card for the same call would ask twice: {@code
     * propose_edit} always, {@code edit_buffer} while every agent edit needs approval ({@code editsNeedApproval})
     * unless the caller is an ADE chat ({@code adeChat}) whose {@code mode} edits without asking, and the planned
     * changes ({@code rename_symbol}, {@code apply_code_action}, {@code format_buffer}) as {@code edit_buffer}, but
     * never for a {@code dryRun}, which only describes the change. As {@link McpTools} decides, except that a planned
     * change that moves files also asks in a mode that edits without asking: that is known only once it is planned, so
     * the agent's own card stays there. Pure.
     */
    public static boolean asksItself(
            String tool, boolean dryRun, boolean editsNeedApproval, boolean adeChat, @Nullable String mode) {
        return switch (tool) {
            case "propose_edit" -> true;
            case "edit_buffer" -> editsNeedApproval && !(adeChat && editsUnasked(mode));
            case "rename_symbol", "apply_code_action", "format_buffer" ->
                !dryRun && editsNeedApproval && !(adeChat && editsUnasked(mode));
            default -> false;
        };
    }

    /** The window tools' refusal for a chat with no ADE window to act on. */
    static final String NO_WINDOW = "This session has no ADE window to act on.";

    /** What {@code propose_session} asks for: a title, the brief (its first prompt), and whether in a new worktree. */
    public record Proposal(String title, String brief, boolean worktree) {}

    /** {@link Sessions#askSite}'s answers: this page, the host for the chat, or not the host. */
    public static final String SITE_ONCE = "once";

    public static final String SITE_CHAT = "chat";
    public static final String SITE_DENY = "deny";

    /**
     * What {@code start_session} asks for: a title, the brief ({@code prompt}), {@code fresh} or {@code fork} context,
     * whether in a new worktree, its base (null: the parent's) and a mode (null: the parent's).
     */
    public record Start(
            String title,
            String prompt,
            String context,
            boolean worktree,
            @Nullable String base,
            @Nullable String mode) {}

    /** A side session started: its id, title, branch and folder (null: none yet), and the mode it runs in. */
    public record Started(
            String id,
            String title,
            @Nullable String branch,
            @Nullable String folder,
            @Nullable String mode) {}

    /**
     * A chat of the caller's family, as {@code list_sessions} lists it: {@code relation} is {@code self},
     * {@code parent}, {@code child} or {@code relative}; its status, branch, lines added and removed (-1: unknown),
     * pull request (0: none), and the start of its last message.
     */
    public record Member(
            String id,
            String title,
            String relation,
            String status,
            @Nullable String branch,
            int added,
            int removed,
            int pr,
            String lastMessage) {}

    /**
     * The chat a token stands for: its record {@code id}, whose browser tab its agent's browser tools drive, its
     * side-session tools ({@code sessions}; null where it has none), and the folder its agent works in ({@code folder},
     * absolute; null for none known). A request with the chat's token is answered about that folder, whatever folder
     * the request names (docs/ade-harness-wants.md, H1).
     */
    public record Chat(
            String id,
            @Nullable Sessions sessions,
            @Nullable Path folder) {
        /** A chat with no folder known. */
        public Chat(String id, @Nullable Sessions sessions) {
            this(id, sessions, null);
        }
    }

    /** A tool's answer: its value, or why it was refused (in words for the agent). */
    public record Reply<T>(@Nullable T value, @Nullable String refusal) {
        public static <T> Reply<T> ok(T value) {
            return new Reply<>(value, null);
        }

        public static <T> Reply<T> refused(String why) {
            return new Reply<>(null, why);
        }
    }

    /**
     * A new token for ADE chat {@code chatId}, whose side-session calls {@code sessions} answers (null: it has none);
     * {@link #unregister} ends it.
     */
    public static String register(String chatId, @Nullable Sessions sessions) {
        return register(chatId, sessions, null);
    }

    /**
     * A new token for ADE chat {@code chatId} working in {@code folder} (null: none known): its requests are answered
     * about that folder only ({@link Chat#folder}). {@link #unregister} ends it.
     */
    public static String register(String chatId, @Nullable Sessions sessions, @Nullable Path folder) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Path f = folder == null || !folder.isAbsolute() ? null : folder.normalize();
        BY_TOKEN.put(token, new Chat(chatId, sessions, f));
        return token;
    }

    /** Whether any chat holds a token: the ADE has live chats whose agents may call the server. */
    public static boolean anyHeld() {
        return !BY_TOKEN.isEmpty();
    }

    /** Ends {@code token} (null: nothing): its calls get no session tools from now on. */
    public static void unregister(@Nullable String token) {
        if (token != null) {
            BY_TOKEN.remove(token);
        }
    }

    /** The chat {@code token} stands for, or null for none (no token, an ended one, or one never given). */
    static @Nullable Chat chatFor(@Nullable String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return BY_TOKEN.get(token.strip());
    }

    /** The side-session tools of the chat {@code token} stands for, or null for none. */
    static @Nullable Sessions sessionsFor(@Nullable String token) {
        Chat chat = chatFor(token);
        return chat == null ? null : chat.sessions();
    }

    /** How many tokens are held (tests). */
    static int heldForTest() {
        return BY_TOKEN.size();
    }
}
