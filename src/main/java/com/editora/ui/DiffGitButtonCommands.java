package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

import com.editora.command.Command;
import com.editora.github.Forge;
import com.editora.i18n.Messages;

import static com.editora.i18n.Messages.tr;

/**
 * The commands behind the buttons of the diff viewer, the Git Log, the GitHub window and Local History that
 * only the mouse reached: each runs the method its button runs, on the active diff tab or the open tool
 * window, and says so on the status line when there is none.
 */
final class DiffGitButtonCommands {

    private DiffGitButtonCommands() {}

    /** Runs {@code then} on the only turn kept, or on the one picked from the turns kept (newest first). */
    static void chooseTurn(MainController mc, String titleKey, Consumer<AgentChangeSets.Turn> then) {
        List<AgentChangeSets.Turn> turns = mc.agentChanges.turns();
        if (turns.isEmpty()) {
            mc.setStatus(tr("status.agent.noChanges"));
            return;
        }
        if (turns.size() == 1) {
            then.accept(turns.get(0));
            return;
        }
        QuickOpen<AgentChangeSets.Turn> picker = new QuickOpen<>(
                tr(titleKey),
                tr("palette.agent.pickTurn"),
                () -> turns,
                AgentChangeSets::name,
                DiffGitButtonCommands::turnDetail,
                then);
        picker.setOverlayHost(mc.overlayHost);
        picker.show(mc.stage);
    }

    /** A turn's detail line in the picker: how many files, and when it started. */
    static String turnDetail(AgentChangeSets.Turn t) {
        String when = DateTimeFormatter.ofPattern("HH:mm")
                .format(Instant.ofEpochMilli(t.startedAt()).atZone(ZoneId.systemDefault()));
        return tr("agent.changes.turnDetail", t.fileCount(), when);
    }

    static void register(MainController mc) {
        // Diff toolbar: the active diff tab, as the other diff.* toolbar commands find it.
        mc.registry.register(
                Command.of("diff.undoApplied", () -> mc.diffCoordinator.withActiveDiff(DiffViewerPane::undoApplied)));
        mc.registry.register(
                Command.of("diff.saveResult", () -> mc.diffCoordinator.withActiveDiff(DiffViewerPane::saveResult)));
        mc.registry.register(
                Command.of("diff.exportPatch", () -> mc.diffCoordinator.withActiveDiff(DiffViewerPane::exportPatch)));
        mc.registry.register(Command.of("diff.reviewWalkthrough", () -> ReviewWalkthrough.ask(mc)));
        mc.registry.register(Command.of("diff.reviewWalkthroughAi", () -> ReviewWalkthrough.askAi(mc)));

        // What an agent changed, turn by turn: reviewed in one tab, or put back at once. With several turns kept,
        // a picker asks which (the newest first).
        mc.registry.register(Command.of(
                "agent.reviewChanges",
                () -> chooseTurn(mc, "command.agent.reviewChanges", mc.diffCoordinator::openAgentChanges)));
        mc.registry.register(Command.of(
                "agent.reviewSinceLastReview",
                () -> mc.diffCoordinator.openAgentChangesSinceReview(mc.agentChanges.sinceReview())));
        // The review scope switch's other two scopes, from the palette: every uncommitted change, and the branch.
        mc.registry.register(Command.of(
                "agent.reviewUncommitted",
                () -> mc.git.ifEnabled(() -> mc.diffCoordinator.openScope(ReviewScope.UNCOMMITTED))));
        mc.registry.register(Command.of(
                "agent.reviewBranch", () -> mc.git.ifEnabled(() -> mc.diffCoordinator.openScope(ReviewScope.BRANCH))));
        mc.registry.register(Command.of(
                "agent.revertTurn", () -> chooseTurn(mc, "command.agent.revertTurn", mc.diffCoordinator::revertTurn)));
        // One agent change at a time, in the editor: the gutter's amber marks (AgentReviewCoordinator).
        mc.registry.register(
                Command.of("agent.peekChange", () -> mc.agentReview().peekChange()));
        mc.registry.register(
                Command.of("agent.keepChange", () -> mc.agentReview().keepChange()));
        mc.registry.register(
                Command.of("agent.undoChange", () -> mc.agentReview().undoChange()));
        mc.registry.register(
                Command.of("agent.nextChange", () -> mc.agentReview().stepChange(true)));
        mc.registry.register(
                Command.of("agent.previousChange", () -> mc.agentReview().stepChange(false)));
        mc.registry.register(Command.of("agent.keepFile", () -> mc.agentReview().keepFile()));
        mc.registry.register(Command.of("agent.undoFile", () -> mc.agentReview().undoFile()));
        mc.registry.register(
                Command.of("agent.reviewNext", () -> mc.agentReview().reviewNext()));

        mc.registry.register(Command.of(
                "diff.addChangeToAgentPrompt",
                () -> mc.diffCoordinator.withActiveDiff(pane -> {
                    String block = pane.currentChangePrompt();
                    if (block == null) {
                        mc.setStatus(Messages.tr("status.diff.noChange"));
                    } else {
                        mc.agentCoordinator.addToPrompt(block);
                    }
                })));
        mc.registry.register(Command.of("diff.exitDiffMode", () -> exitDiffMode(mc)));
        mc.registry.register(Command.of(
                "git.log.showBranchLog",
                () -> withGitLog(mc, panel -> {
                    if (!panel.showBranchLog()) {
                        mc.setStatus(tr("status.git.log.notFileHistory"));
                    }
                })));
        mc.registry.register(Command.of(
                "git.log.endSearch",
                () -> withGitLog(mc, panel -> {
                    if (!panel.endSearch()) {
                        mc.setStatus(tr("status.git.log.notSearching"));
                    }
                })));
        mc.registry.register(Command.of("git.log.refresh", () -> withGitLog(mc, GitLogPanel::refreshLog)));
        mc.registry.register(Command.of("github.refreshList", () -> refreshForgeList(mc, Forge.GITHUB)));
        mc.registry.register(Command.of("gitlab.refreshList", () -> refreshForgeList(mc, Forge.GITLAB)));
        mc.registry.register(Command.of("history.backToFile", () -> backToFileHistory(mc)));
    }

    /** What a diff tab's full-UI button runs: the window's own way out of the diff-only mode, when it is in it. */
    private static void exitDiffMode(MainController mc) {
        if (mc.chrome.diffUiActive()) {
            mc.chrome.exitDiffUiMode();
        } else {
            mc.setStatus(tr("status.diff.notDiffOnly"));
        }
    }

    /** Runs {@code op} on the Git Log while its tool window is open (its toolbar is on screen), with Git on. */
    private static void withGitLog(MainController mc, Consumer<GitLogPanel> op) {
        mc.git.ifEnabled(() -> {
            GitLogPanel panel = mc.gitLogPanel;
            if (panel == null || !mc.toolWindows.isOpen(mc.gitLogToolWindow)) {
                mc.setStatus(tr("status.git.log.notOpen"));
            } else {
                op.accept(panel);
            }
        });
    }

    /** {@code forge}'s window's shown list, while the window is open; a closed one has no list to fetch again. */
    private static void refreshForgeList(MainController mc, Forge forge) {
        mc.forge(forge).ifEnabled(() -> {
            GitHubPanel panel = mc.forgePanelIfBuilt(forge);
            if (panel == null || !mc.toolWindows.isOpen(mc.forgeToolWindow(forge))) {
                mc.setStatus(forge.tr("status.github.notOpen"));
            } else {
                panel.refreshList();
            }
        });
    }

    /** Local History's folder view, when the open window shows one: back to the active file's history. */
    private static void backToFileHistory(MainController mc) {
        // Asked of the open window alone, so that saying there is no folder view builds no panel.
        if (mc.toolWindows.isOpen(mc.fileHistoryToolWindow)
                && mc.historyCoordinator.panel().folderShown() != null) {
            mc.historyCoordinator.panel().showFileView();
        } else {
            mc.setStatus(tr("status.history.notFolderView"));
        }
    }
}
