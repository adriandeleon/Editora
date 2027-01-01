package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

/**
 * The menu bar's contents, as data: which commands appear under which menu, in what order (#763).
 *
 * <p>Editora is command-driven, and the command palette has always been the complete index of what it can
 * do — but only for someone who already knows what to search for. A menu bar is the browsable map: it is how
 * a newcomer discovers that "Refactor" or "Git" exist as categories at all, and it is the loudest single
 * signal that separates an IDE from an editor with tool windows.
 *
 * <p>It is a table rather than construction code because everything a menu item needs already exists on the
 * {@link com.editora.command.Command} it names: the localized title ({@code command.<id>}), the description,
 * the live keybinding via {@link com.editora.command.KeymapManager#invertBindings()}, and whether it is
 * currently applicable via {@link Chrome#paletteEnabled}. So adding a command to a menu is one line here, and
 * nothing else has to change.
 *
 * <p>Deliberately <b>not</b> exhaustive: there are ~470 registered commands and a menu listing all of them
 * would be worse than no menu. This is the curated set a user would look for by browsing; the palette remains
 * the complete index.
 */
final class MenuBarModel {

    /** Placeholder entry rendering a separator line rather than a command. */
    static final String SEPARATOR = "---";

    private static final String SUBMENU = "submenu:";

    /**
     * Placeholder entry that shows the menu's submenu titled {@code titleKey} at this position, rather than
     * below the entries with the others.
     */
    static String submenu(String titleKey) {
        return SUBMENU + titleKey;
    }

    /** The submenu title key an entry places inline, or null when it is a command id or a separator. */
    static @Nullable String inlineSubmenu(String entry) {
        return entry.startsWith(SUBMENU) ? entry.substring(SUBMENU.length()) : null;
    }

    /**
     * One menu: an i18n key for its title, its ordered entries (command ids / separators), and — after
     * those, below a separator — its submenus. A submenu is a {@code MenuSpec} too (it has none of its own).
     * A submenu named by a {@link #submenu} entry is shown at that entry instead.
     *
     * <p>Submenus exist for menus that outgrew a flat list: Git had some sixty entries. The daily actions
     * stay in {@link #entries}; everything else is one level down, grouped by what it acts on. File keeps its
     * export formats in one: the menu is as tall as a small screen allows (MenuPopupBoundsFxTest).
     */
    record MenuSpec(String titleKey, List<String> entries, List<MenuSpec> submenus) {
        MenuSpec(String titleKey, List<String> entries) {
            this(titleKey, entries, List.of());
        }

        /** Every entry of the menu and of its submenus, top level first, without the inline-submenu places. */
        List<String> allEntries() {
            List<String> all = new ArrayList<>();
            for (String entry : entries) {
                if (inlineSubmenu(entry) == null) {
                    all.add(entry);
                }
            }
            for (MenuSpec submenu : submenus) {
                all.addAll(submenu.allEntries());
            }
            return all;
        }
    }

    private MenuBarModel() {}

    /**
     * The menu bar's destructive commands: the ones that delete, discard, revert or reset something the user
     * made, or overwrite a remote's history. Their rows are drawn in the danger colour (style class
     * {@code danger}, see {@link MainMenuBar}), as a destructive row is in every right-click menu. Kept here,
     * beside the table, so a command added to a menu is checked against one short list: closing, hiding,
     * stopping and plain text edits (Delete Line) are not destructive in this sense.
     */
    private static final Set<String> DESTRUCTIVE = Set.of(
            "file.revert", // discards the unsaved changes
            "file.clearRecent",
            "git.abortOperation", // discards the merge / rebase in progress
            "git.discardAll",
            "git.undoLastCommit", // git reset --soft HEAD~1
            "git.revertHunk",
            "git.deleteBranch",
            "git.tag.delete",
            "git.stashDrop",
            "macro.deleteSaved",
            "agent.revertTurn"); // puts back every file the agent's last turn changed

    /** Whether {@code commandId}'s menu row is a destructive one, drawn in the danger colour. */
    static boolean isDestructive(String commandId) {
        return DESTRUCTIVE.contains(commandId);
    }

    /** The destructive command ids, for the test that checks each is still on the menu bar. */
    static Set<String> destructiveCommandIds() {
        return DESTRUCTIVE;
    }

    /**
     * The menu bar, left to right. Menu names follow the convention shared by IntelliJ, Eclipse, NetBeans and
     * Visual Studio, so someone arriving from any of them finds things where they expect.
     */
    static List<MenuSpec> menus() {
        return menus(false, false);
    }

    /**
     * The menu bar for the current UI mode. Simple UI mode gets the {@link #simpleMenus() reduced} table
     * rather than losing the menu bar altogether: the menu is the browsable map of what the editor can do,
     * and a beginner-facing mode is exactly where that map matters most. What Simple mode strips is the
     * <em>content</em> — its whole point is a minimal surface, and it also switches off LSP, debugging, Git,
     * HTTP, plugins, external tools and the test runner, so the Code/Run/Git/Tools menus would otherwise
     * stand there fully grayed out, which is worse than not offering them.
     */
    static List<MenuSpec> menus(boolean simple) {
        return menus(simple, false);
    }

    /**
     * The menu bar for the current UI mode, with the AI menu while {@code ai} is true: AI's master switch is on
     * ({@code Settings.isAiEnabled}). With the switch off — the default — there is no AI menu at all rather than
     * a menu of grayed rows: someone who never turned AI on is not shown it on every window. Simple UI mode turns
     * AI off, so its reduced table never has one.
     */
    static List<MenuSpec> menus(boolean simple, boolean ai) {
        return simple ? simpleMenus() : fullMenus(ai);
    }

    private static List<MenuSpec> fullMenus(boolean ai) {
        List<MenuSpec> menus = new ArrayList<>(fullMenus());
        if (ai) {
            // After Tools, before Window: where an IDE's AI menu sits once it has one.
            menus.add(menus.size() - 2, aiMenu());
        }
        return List.copyOf(menus);
    }

    /**
     * The AI menu: the AI Agent's daily rows first, then the AI Actions on the code at the caret, then what an
     * agent changed, then AI's master switch. It grew to some fifty rows, taller than a laptop screen, so all
     * but the daily rows are one level down, grouped by what they act on: the agent's chats, the AI Actions
     * that edit the selection or write something elsewhere, the agent reviews and the agent's changes in the
     * file. The settings of each half — the agent, the AI Actions' provider, and the MCP server agents connect
     * through — are submenus at the bottom, each with its half's switch on top. A row whose half is off (AI
     * Actions or the AI Agent) is grayed with the switch that turns it on, as in the palette
     * ({@link Chrome#paletteEnabled}).
     */
    private static MenuSpec aiMenu() {
        return new MenuSpec(
                "menubar.ai",
                List.of(
                        "tool.agent",
                        "agent.newSession",
                        "agent.focusChat",
                        "agent.addSelection",
                        "agent.fixProblemAtCaret",
                        "agent.stop",
                        submenu("menubar.ai.chats"),
                        SEPARATOR,
                        "ai.explainSelection",
                        "ai.reviewSelection",
                        "ai.fixSelection",
                        "ai.explainError",
                        "ai.suggestName",
                        submenu("menubar.ai.edit"),
                        submenu("menubar.ai.generate"),
                        "ai.cancel",
                        SEPARATOR,
                        submenu("menubar.ai.review"),
                        submenu("menubar.ai.changes"),
                        "agent.revertTurn",
                        SEPARATOR,
                        "view.toggleAiEnabled"),
                List.of(
                        // The agent's chats: which one is open, where it runs, and how it is laid out.
                        new MenuSpec(
                                "menubar.ai.chats",
                                List.of(
                                        "agent.resumeSession",
                                        "agent.toggleChats",
                                        "agent.nextChat",
                                        "agent.previousChat",
                                        SEPARATOR,
                                        "agent.newChatInWorktree",
                                        "agent.moveChatToWorktree",
                                        SEPARATOR,
                                        "agent.copyLastAnswer",
                                        "agent.toggleStepDetail",
                                        "view.agentLayout")),
                        // The AI Actions that rewrite the selection, or write new code from it.
                        new MenuSpec(
                                "menubar.ai.edit",
                                List.of(
                                        "ai.rewriteSelection",
                                        "ai.simplifySelection",
                                        "ai.convertSelection",
                                        "ai.addTypes",
                                        SEPARATOR,
                                        "ai.addDocs",
                                        "ai.generateTests")),
                        // The AI Actions that write something for you outside the editor's text.
                        new MenuSpec(
                                "menubar.ai.generate",
                                List.of(
                                        "ai.generateCommitMessage",
                                        "ai.generatePrDescription",
                                        SEPARATOR,
                                        "ai.regexFromDescription",
                                        "ai.shellCommandFromDescription")),
                        // The agent reviewing what changed, and the review comments sent back to it.
                        new MenuSpec(
                                "menubar.ai.review",
                                List.of(
                                        "agent.reviewChanges",
                                        "agent.reviewSinceLastReview",
                                        "agent.reviewUncommitted",
                                        "agent.reviewBranch",
                                        SEPARATOR,
                                        "review.sendWaitingToAgent")),
                        // One agent change at a time, in the editor: the gutter's amber marks.
                        new MenuSpec(
                                "menubar.ai.changes",
                                List.of(
                                        "agent.reviewNext",
                                        "agent.peekChange",
                                        "agent.keepChange",
                                        "agent.undoChange",
                                        SEPARATOR,
                                        "agent.nextChange",
                                        "agent.previousChange",
                                        SEPARATOR,
                                        "agent.keepFile",
                                        "agent.undoFile")),
                        new MenuSpec(
                                "menubar.ai.agent",
                                List.of(
                                        "view.toggleAgent",
                                        SEPARATOR,
                                        "agent.selectClient",
                                        "agent.selectModel",
                                        "agent.selectMode",
                                        "agent.toggleEditoraTools",
                                        "agent.togglePreferEditoraTools",
                                        "agent.toggleNotify",
                                        "view.toggleAgentContext",
                                        "agent.toggleDetached",
                                        SEPARATOR,
                                        "agent.setCommand",
                                        "agent.setClientCommand",
                                        "agent.setLmstudioCommand",
                                        SEPARATOR,
                                        "agent.setEditoraProvider",
                                        "agent.setEditoraEndpoint",
                                        "agent.setEditoraModel",
                                        "agent.setEditoraCostCap")),
                        new MenuSpec(
                                "menubar.ai.actions",
                                List.of(
                                        "view.toggleAi",
                                        "view.toggleAiCompletion",
                                        SEPARATOR,
                                        "ai.setProvider",
                                        "ai.setEndpoint",
                                        "ai.setApiKey",
                                        "ai.setModel",
                                        "ai.setCompletionModel",
                                        SEPARATOR,
                                        "ai.testConnection")),
                        // How an outside agent (Claude Code and others) reaches this window.
                        new MenuSpec(
                                "menubar.ai.mcp",
                                List.of(
                                        "view.toggleMcp",
                                        "mcp.copyEndpoint",
                                        "mcp.copyHttpEndpoint",
                                        SEPARATOR,
                                        "mcp.toggleEditApproval",
                                        "mcp.toggleCommandApproval",
                                        "mcp.forgetAllowedCommands",
                                        SEPARATOR,
                                        "claudeIde.toggleTrial",
                                        "claudeIde.sendSelection"))));
    }

    private static List<MenuSpec> fullMenus() {
        return List.of(
                new MenuSpec(
                        "menubar.file",
                        List.of(
                                "file.new",
                                "file.newFileOfType",
                                "template.new",
                                // The ways to start a project, together: the File menu is as tall as a 1024-pixel
                                // screen
                                // allows (MenuPopupBoundsFxTest).
                                submenu("menubar.file.newProject"),
                                "file.open",
                                "project.open",
                                "buffer.reopenClosed",
                                SEPARATOR,
                                "file.save",
                                "file.saveAs",
                                "file.saveAll",
                                "file.saveAsAdmin",
                                "file.revert",
                                SEPARATOR,
                                "file.openTerminal",
                                SEPARATOR,
                                "buffer.close",
                                "buffer.closeOthers",
                                "buffer.closeAll",
                                SEPARATOR,
                                // The file as text first — these work for every file — then its rendered
                                // preview, which only some files have.
                                "editor.print",
                                "preview.print",
                                submenu("menubar.file.export"),
                                SEPARATOR,
                                "file.clearRecent",
                                "config.export",
                                SEPARATOR,
                                "app.quit"),
                        List.of(
                                new MenuSpec(
                                        "menubar.file.newProject",
                                        List.of(
                                                "project.newFromTemplate",
                                                "maven.newProject",
                                                "springBoot.newProject")),
                                new MenuSpec(
                                        "menubar.file.export",
                                        List.of(
                                                "editor.exportPdf",
                                                SEPARATOR,
                                                "preview.exportPdf",
                                                "preview.exportDocx",
                                                "preview.exportOdt",
                                                "preview.exportHtml")))),
                new MenuSpec(
                        "menubar.edit",
                        List.of(
                                "edit.undo",
                                "edit.redo",
                                "edit.undoRemoval",
                                SEPARATOR,
                                "edit.cut",
                                "edit.copy",
                                "edit.paste",
                                "edit.copyWithHighlighting",
                                SEPARATOR,
                                "edit.selectAll",
                                "edit.expandSelection",
                                "edit.shrinkSelection",
                                "edit.selectAllOccurrences",
                                "edit.splitSelectionIntoLines",
                                SEPARATOR,
                                "edit.toggleComment",
                                "edit.duplicateLine",
                                "edit.moveLineUp",
                                "edit.moveLineDown",
                                "edit.deleteLine",
                                SEPARATOR,
                                "edit.stringOps",
                                "shell.filter",
                                "edit.completion",
                                "lsp.smartTypeCompletion")),
                new MenuSpec(
                        "menubar.find",
                        List.of(
                                "find.show",
                                "find.next",
                                "find.previous",
                                "find.replace",
                                SEPARATOR,
                                "search.inFiles",
                                "search.inFilesPopup",
                                SEPARATOR,
                                "edit.queryReplace",
                                "edit.occur")),
                new MenuSpec(
                        "menubar.view",
                        List.of(
                                "view.togglePreview",
                                "view.toggleSplitPreview",
                                "view.markdownPreviewToSide",
                                SEPARATOR,
                                "view.splitEditorRight",
                                "view.splitEditorDown",
                                "view.unsplitEditorGroups",
                                SEPARATOR,
                                "view.splitVertical",
                                "view.splitHorizontal",
                                "view.unsplit",
                                SEPARATOR,
                                "view.toggleFold",
                                "view.foldAll",
                                "view.unfoldAll",
                                SEPARATOR,
                                "view.toggleToolbar",
                                "view.toggleStatusBar",
                                "view.toggleTabBar",
                                "view.toggleToolStripe",
                                "view.toggleMinimap",
                                "view.toggleLineNumbers",
                                "view.toggleWhitespace",
                                SEPARATOR,
                                submenu("menubar.view.zoom"),
                                SEPARATOR,
                                "view.toggleSimpleMode",
                                "view.toggleZen"),
                        List.of(new MenuSpec(
                                "menubar.view.zoom",
                                // The text zoom is the editor's; the three below it scale the whole interface.
                                List.of(
                                        "view.textZoomIn",
                                        "view.textZoomOut",
                                        "view.textZoomReset",
                                        SEPARATOR,
                                        "view.uiZoomIn",
                                        "view.uiZoomOut",
                                        "view.uiZoomReset")))),
                new MenuSpec(
                        "menubar.navigate",
                        List.of(
                                "nav.gotoFile",
                                "file.find",
                                "buffer.jump",
                                "lsp.gotoSymbol",
                                "project.gotoMarkdownHeading",
                                SEPARATOR,
                                "nav.goToLine",
                                "nav.back",
                                "nav.forward",
                                SEPARATOR,
                                "lsp.gotoDefinition",
                                "lsp.gotoDeclaration",
                                "lsp.peekDefinition",
                                "lsp.gotoImplementation",
                                "lsp.gotoSuperMethod",
                                "lsp.gotoTypeDefinition",
                                "lsp.findReferences",
                                "lsp.copyQualifiedName",
                                "nav.relatedFile", // test ⇄ subject, palette-only before
                                SEPARATOR,
                                "nav.aceJump",
                                "bookmarks.jump")),
                new MenuSpec(
                        "menubar.code",
                        // Generate and every refactoring had no menu entry: the caret's code-action list was the
                        // only way in.
                        List.of(
                                "lsp.codeActions",
                                "lsp.generate",
                                "lsp.overrideMethods", // a generator, as IntelliJ's Code menu has it (BN6)
                                submenu("menubar.code.refactor"),
                                "lsp.formatDocument",
                                "lsp.organizeImports",
                                "lsp.cleanUp",
                                "edit.completeStatement",
                                SEPARATOR,
                                "lsp.nextProblem",
                                "lsp.previousProblem",
                                "lsp.problemAtCaret",
                                SEPARATOR,
                                "lsp.hover",
                                "lsp.signatureHelp",
                                "lsp.pickColor",
                                "lsp.callHierarchy",
                                "lsp.typeHierarchy",
                                SEPARATOR,
                                "snippets.insert",
                                "snippets.surround",
                                "edit.expandAbbrev"),
                        List.of(new MenuSpec(
                                "menubar.code.refactor",
                                List.of(
                                        "lsp.refactorThis",
                                        SEPARATOR,
                                        "lsp.rename",
                                        "lsp.changeSignature",
                                        "lsp.move",
                                        SEPARATOR,
                                        "lsp.extractVariable",
                                        "lsp.extractConstant",
                                        "lsp.extractField",
                                        "lsp.extractMethod",
                                        "lsp.introduceParameter",
                                        "lsp.inline",
                                        SEPARATOR,
                                        "lsp.undoRefactoring")))),
                new MenuSpec(
                        "menubar.run",
                        // Every debugger action has a place here: Pause, Restart, Run to Cursor,
                        // Evaluate and the breakpoint list were reachable only from the palette. The session-level
                        // ones stay at the top; the rest is in four submenus by what it is for — flat, the menu
                        // was taller than a 1080p screen, and as one Debugger submenu it grew to
                        // fifty rows and scrolled. Run itself is at the 20 rows a laptop screen allows, which is
                        // why Toggle Breakpoint, Attach to Process and Reattach are one level down.
                        List.of(
                                "file.run",
                                "file.runWithArgs",
                                "run.context",
                                "run.trace",
                                "run.rerun",
                                "run.stop",
                                SEPARATOR,
                                "debug.start",
                                "debug.mainClass",
                                "debug.attach",
                                "debug.stop",
                                "debug.stopAll",
                                "debug.restart",
                                submenu("menubar.run.launch"),
                                submenu("menubar.run.stepping"),
                                submenu("menubar.run.breakpoints"),
                                submenu("menubar.run.debugger"),
                                SEPARATOR,
                                "test.run",
                                "test.rerunFailed",
                                SEPARATOR,
                                submenu("menubar.run.build"),
                                submenu("menubar.run.deploy")),
                        List.of(
                                // The Maven commands and the two build tool windows had no menu-bar entry
                                // at all: the stripe icon and the palette were the only ways in.
                                new MenuSpec(
                                        "menubar.run.build",
                                        List.of(
                                                // a test run through the build tool, measured (Run is at its 20)
                                                "test.runWithCoverage",
                                                SEPARATOR,
                                                "maven.showActions",
                                                "maven.runCustom",
                                                "maven.rerunLast",
                                                "maven.stop",
                                                "maven.refresh",
                                                SEPARATOR,
                                                "tool.maven",
                                                "tool.buildOutput")),
                                // The other ways to start a session: the toolbar's Run and Debug buttons beside
                                // the configuration box, a configuration or a compound by name, a process, a
                                // browser.
                                new MenuSpec(
                                        "menubar.run.launch",
                                        List.of(
                                                "run.selectedConfig",
                                                "debug.selectedConfig",
                                                "debug.startConfiguration",
                                                "debug.startCompound",
                                                "debug.editCompounds",
                                                SEPARATOR,
                                                "debug.attachToProcess",
                                                "debug.attachRemote",
                                                "debug.attachRemoteGo",
                                                "debug.reattach",
                                                "debug.openCoreDump",
                                                "debug.listenXdebug",
                                                SEPARATOR,
                                                "debug.browser",
                                                "debug.attachBrowser")),
                                // No "Debug: Continue": Start / Continue above does it, and its prefixed
                                // title read unevenly among the bare rows (choice 5).
                                new MenuSpec(
                                        "menubar.run.stepping",
                                        List.of(
                                                "debug.pause",
                                                "debug.stepOver",
                                                "debug.stepInto",
                                                "debug.smartStepInto",
                                                "debug.stepOut",
                                                SEPARATOR,
                                                "debug.stepOverInstruction",
                                                "debug.stepIntoInstruction",
                                                SEPARATOR,
                                                "debug.runToCursor",
                                                "debug.forceRunToCursor",
                                                "debug.restartFrame",
                                                "debug.dontStepIntoFrame",
                                                SEPARATOR,
                                                "debug.toggleRecording",
                                                "debug.stepBack",
                                                "debug.reverseContinue")),
                                // One breakpoint's kinds and settings, then the list and its groups, then the
                                // exception breakpoints.
                                new MenuSpec(
                                        "menubar.run.breakpoints",
                                        List.of(
                                                "debug.toggleBreakpoint",
                                                "debug.toggleBreakpointEnabled",
                                                "debug.toggleTemporaryBreakpoint",
                                                "debug.toggleRecordingBreakpoint",
                                                "debug.addTriggeredBreakpoint",
                                                "debug.toggleLambdaBreakpoint",
                                                "debug.toggleMethodBreakpoint",
                                                "debug.toggleFieldWatchpoint",
                                                "debug.addLogpoint",
                                                "debug.editBreakpoint",
                                                SEPARATOR,
                                                "debug.breakpoints",
                                                "debug.moveBreakpointToGroup",
                                                "debug.toggleBreakpointGroup",
                                                "debug.exportBreakpoints",
                                                "debug.importBreakpoints",
                                                "debug.muteBreakpoints",
                                                SEPARATOR,
                                                "debug.exceptions.caught",
                                                "debug.exceptions.uncaught",
                                                "debug.toggleExceptionBreakpoints",
                                                "debug.addExceptionBreakpoint")),
                                // What is left is the stopped program itself: its values, the stops before
                                // this one, and the views onto its threads, code and memory.
                                new MenuSpec(
                                        "menubar.run.debugger",
                                        List.of(
                                                "debug.applyCodeChanges",
                                                "debug.evaluate",
                                                "debug.showValue",
                                                "debug.showException",
                                                "debug.addWatch",
                                                "debug.toggleHex",
                                                "debug.muteRenderers",
                                                "debug.pinValue",
                                                "debug.unpinLine",
                                                SEPARATOR,
                                                "debug.historyBack",
                                                "debug.historyForward",
                                                "debug.showHistory",
                                                SEPARATOR,
                                                "debug.threads",
                                                "debug.threadDump",
                                                "debug.parallelStacks",
                                                "debug.loadedSources",
                                                "debug.modules",
                                                "debug.showDisassembly",
                                                "debug.showMemory",
                                                SEPARATOR,
                                                "debug.editCustomAdapters")),
                                // A local project run on another machine (Run on in a configuration).
                                new MenuSpec(
                                        "menubar.run.deploy",
                                        List.of(
                                                "deploy.now",
                                                "deploy.compare",
                                                "deploy.terminal",
                                                SEPARATOR,
                                                "deploy.edit")))),
                new MenuSpec(
                        "menubar.git",
                        // What is used every day stays at the top level; the rest is grouped below.
                        List.of(
                                "git.commit",
                                "git.commitAndPush",
                                "git.push",
                                "git.pull",
                                "git.fetch",
                                SEPARATOR,
                                "git.switchBranch",
                                "tool.gitLog",
                                SEPARATOR,
                                // Lit only while a merge, rebase, cherry-pick or revert waits to be finished.
                                "git.continueOperation",
                                "git.skipOperation",
                                "git.abortOperation",
                                SEPARATOR,
                                "git.init",
                                "git.clone"),
                        List.of(
                                new MenuSpec(
                                        "menubar.git.changes",
                                        List.of(
                                                "git.stageAll",
                                                "git.unstageAll",
                                                "git.discardAll",
                                                SEPARATOR,
                                                "git.commitAmend",
                                                "git.undoLastCommit",
                                                "git.commitMessageHistory",
                                                SEPARATOR,
                                                "git.nextChange",
                                                "git.previousChange",
                                                "git.peekChange",
                                                "git.revertHunk",
                                                "git.stageHunk",
                                                SEPARATOR,
                                                "diff.reviewUnstaged",
                                                "diff.reviewStaged",
                                                "merge.resolve",
                                                SEPARATOR,
                                                "git.addToGitignore")),
                                new MenuSpec(
                                        "menubar.git.branches",
                                        // The branch dropdown's per-row actions, for whoever looks in the menu.
                                        List.of(
                                                "git.newBranch",
                                                "git.newBranchFrom",
                                                "git.checkoutRevision",
                                                SEPARATOR,
                                                "git.mergeBranch",
                                                "git.rebaseOnto",
                                                "git.interactiveRebase",
                                                "git.compareBranch",
                                                SEPARATOR,
                                                "git.setUpstream",
                                                "git.unsetUpstream",
                                                SEPARATOR,
                                                "git.renameBranch",
                                                "git.deleteBranch",
                                                "git.deleteRemoteBranch")),
                                new MenuSpec(
                                        "menubar.git.remotes",
                                        List.of(
                                                "git.pullRebase",
                                                "git.pullMerge",
                                                SEPARATOR,
                                                "git.pushTo",
                                                "git.pushTags",
                                                "git.fetchRemote",
                                                "git.toggleAutoFetch",
                                                SEPARATOR,
                                                "git.remotes",
                                                "git.worktrees")),
                                new MenuSpec(
                                        "menubar.git.tags",
                                        List.of("git.tag.create", "git.tag.push", "git.tag.delete")),
                                new MenuSpec(
                                        "menubar.git.stash",
                                        List.of(
                                                "git.stashes",
                                                "git.stash",
                                                "git.stashPop",
                                                // The picker, beside pop-latest: both are listed in the branch
                                                // dropdown.
                                                "git.unstash",
                                                "git.stashDrop")),
                                new MenuSpec("menubar.git.patches", List.of("git.applyPatch", "git.createPatch")),
                                new MenuSpec(
                                        "menubar.git.history",
                                        List.of(
                                                "git.log.search",
                                                "git.log.toggleAllBranches",
                                                "git.fileHistory",
                                                "git.copyPermalink",
                                                SEPARATOR,
                                                "git.toggleBlame",
                                                "git.blamePreviousRevision")),
                                // Editora's own record of every save, beside Git's: the one that still has
                                // an answer for a file that was never committed.
                                new MenuSpec(
                                        "menubar.git.localHistory",
                                        List.of("tool.fileHistory", "history.putLabel", "history.recentChanges")),
                                new MenuSpec(
                                        "menubar.git.compare",
                                        List.of(
                                                "diff.vsHead",
                                                // The Project tree's "Compare with Branch / Tag / Revision",
                                                // for the active file.
                                                "diff.vsBranch",
                                                "diff.vsTag",
                                                "diff.vsCommit",
                                                SEPARATOR,
                                                "diff.compareWith",
                                                "diff.compareClipboard",
                                                "diff.compareBlank",
                                                "diff.compareDirectories")),
                                new MenuSpec(
                                        "menubar.git.github",
                                        List.of(
                                                "tool.github",
                                                "github.showPrs",
                                                "github.showIssues",
                                                "github.showRuns",
                                                "github.showNotifications",
                                                SEPARATOR,
                                                "github.createPr",
                                                "github.viewPrDiff",
                                                "github.checkoutPr",
                                                "github.submitReview",
                                                SEPARATOR,
                                                "github.showChecks",
                                                "github.viewRunLog",
                                                "github.rerunRun",
                                                "github.rerunFailedJobs",
                                                "github.cancelRun",
                                                SEPARATOR,
                                                "github.openOnGitHub",
                                                "github.copyUrl",
                                                "github.refresh")),
                                // GitLab (glab, an alpha): the same rows, greyed until it is switched on.
                                new MenuSpec(
                                        "menubar.git.gitlab",
                                        List.of(
                                                "tool.gitlab",
                                                "gitlab.showPrs",
                                                "gitlab.showIssues",
                                                "gitlab.showRuns",
                                                "gitlab.showNotifications",
                                                SEPARATOR,
                                                "gitlab.createPr",
                                                "gitlab.viewPrDiff",
                                                "gitlab.checkoutPr",
                                                "gitlab.submitReview",
                                                SEPARATOR,
                                                "gitlab.showChecks",
                                                "gitlab.viewRunLog",
                                                "gitlab.rerunRun",
                                                "gitlab.rerunFailedJobs",
                                                "gitlab.cancelRun",
                                                SEPARATOR,
                                                "gitlab.openOnGitLab",
                                                "gitlab.copyUrl",
                                                "gitlab.refresh")))),
                new MenuSpec(
                        "menubar.tools",
                        List.of(
                                "externalTool.run",
                                "macro.startRecording",
                                "macro.stopRecording",
                                "macro.replayLast",
                                SEPARATOR,
                                "template.manage",
                                "snippets.manage",
                                "snippets.editUser",
                                "snippets.reload",
                                "plugins.browse",
                                SEPARATOR,
                                // In Tools, not File: the File menu is at the height the screen allows
                                // (MenuPopupBoundsFxTest).
                                submenu("menubar.tools.encryption"),
                                SEPARATOR,
                                "install.languageServer",
                                "languages.editUserLanguages",
                                "lsp.editCustomServers",
                                submenu("menubar.tools.javaToolchain"),
                                submenu("menubar.tools.springBoot"),
                                "view.doctor",
                                "view.activity",
                                SEPARATOR,
                                // Here, not in File: the File menu is at the height the screen allows.
                                "view.settings"),
                        List.of(
                                // The rest of the macro commands: reachable without knowing the palette has them.
                                new MenuSpec(
                                        "menubar.tools.macros",
                                        List.of(
                                                "macro.cancelRecording",
                                                "macro.replayLastN",
                                                SEPARATOR,
                                                "macro.insertCounter",
                                                "macro.setCounter",
                                                SEPARATOR,
                                                "macro.nameAndSave",
                                                "macro.runSaved",
                                                "macro.deleteSaved")),
                                // An encrypted file's own actions first, then the ones on part of a text, then
                                // signatures, then the keyring.
                                new MenuSpec(
                                        "menubar.tools.encryption",
                                        List.of(
                                                EncryptionCoordinator.ENCRYPT_FILE,
                                                EncryptionCoordinator.CHANGE_RECIPIENTS,
                                                EncryptionCoordinator.REMOVE_ENCRYPTION,
                                                EncryptionCoordinator.LOCK_FILE,
                                                EncryptionCoordinator.SHOW_INFO,
                                                SEPARATOR,
                                                EncryptionCoordinator.ENCRYPT_SELECTION,
                                                EncryptionCoordinator.DECRYPT_BLOCK,
                                                EncryptionCoordinator.DECRYPT_TO_FILE,
                                                SEPARATOR,
                                                EncryptionCoordinator.CLEAR_SIGN,
                                                EncryptionCoordinator.SIGN_DETACHED,
                                                EncryptionCoordinator.VERIFY,
                                                SEPARATOR,
                                                EncryptionCoordinator.IMPORT_KEY)),
                                // The project's JDK, Maven and Gradle, then jkit's own installs.
                                new MenuSpec(
                                        "menubar.tools.javaToolchain",
                                        List.of(
                                                "toolchain.setProjectJdk",
                                                "toolchain.setProjectMaven",
                                                "toolchain.setProjectGradle",
                                                "toolchain.setProjectSbt",
                                                "toolchain.setProjectGraalvm",
                                                "toolchain.installProjectTools",
                                                "toolchain.jkit.status",
                                                SEPARATOR,
                                                "toolchain.jkit.installJdk",
                                                "toolchain.jkit.installGraalvm",
                                                "toolchain.jkit.installMaven",
                                                "toolchain.jkit.installGradle",
                                                "toolchain.jkit.installSbt",
                                                "toolchain.jkit.upgrade",
                                                SEPARATOR,
                                                "toolchain.jkit.installs",
                                                "toolchain.jkit.setDefault",
                                                "toolchain.jkit.remove",
                                                "toolchain.jkit.prune",
                                                SEPARATOR,
                                                "toolchain.jkit.settings",
                                                "toolchain.jkit.doctor",
                                                "toolchain.jkit.installHook",
                                                "toolchain.jkit.selfUpdate",
                                                "toolchain.jkit.website")),
                                // A Spring Boot project's own actions: they were in the palette only.
                                new MenuSpec(
                                        "menubar.tools.springBoot",
                                        List.of(
                                                "springBoot.addStarters",
                                                SEPARATOR,
                                                "springBoot.propertiesToYaml",
                                                "springBoot.yamlToProperties",
                                                SEPARATOR,
                                                "springBoot.refresh",
                                                "springBoot.setInitializrUrl")))),
                new MenuSpec(
                        "menubar.window",
                        List.of(
                                "window.new",
                                "window.openAde",
                                "window.other",
                                "window.otherReverse",
                                SEPARATOR,
                                "buffer.next",
                                "buffer.previous",
                                "buffer.togglePin",
                                SEPARATOR,
                                "window.maximize",
                                "window.fullScreen",
                                SEPARATOR,
                                "tool.project",
                                "tool.structure",
                                "tool.search",
                                "tool.problems",
                                "tool.todo",
                                "tool.bookmarks",
                                "tool.collaboration",
                                "tool.springBoot", // lit without a Spring Boot project, as Maven's is without a pom
                                SEPARATOR,
                                "tool.terminal",
                                "terminal.new",
                                "terminal.moveToEditor")),
                new MenuSpec(
                        "menubar.help",
                        List.of(
                                // Pauta's order for a Help menu: the palette, the docs, the keys, the Welcome
                                // page, then updates, the two logs, the problem report, conformance and About.
                                "palette.show",
                                SEPARATOR,
                                "help.documentation",
                                "help.onlineDocumentation", // the website's copy of the same pages
                                "help.keyboardShortcuts",
                                "view.welcome",
                                "help.checkForUpdates",
                                "help.updateEditora",
                                "view.messageLog",
                                "view.debugLog",
                                "help.reportProblem",
                                SEPARATOR,
                                "help.pauta",
                                "help.about")));
    }

    /**
     * The Simple UI mode menu: the handful of actions that still do something in a mode with no language
     * servers, no VCS, no tool windows and no gutter. Every entry is either a plain editing action or a way
     * back out — {@code view.toggleSimpleMode} is deliberately present, so the mode is never a one-way door
     * reachable only from the toolbar.
     *
     * <p>"Plain" is the test: Toggle Comment (a programmer's action, in the full Edit menu) and Encrypt File
     * (in the full Tools ▸ Encryption) are left out, and stay reachable from the palette.
     */
    private static List<MenuSpec> simpleMenus() {
        return List.of(
                new MenuSpec(
                        "menubar.file",
                        List.of(
                                "file.new",
                                "file.open",
                                SEPARATOR,
                                "file.save",
                                "file.saveAs",
                                SEPARATOR,
                                "buffer.close",
                                SEPARATOR,
                                "editor.print",
                                "editor.exportPdf",
                                SEPARATOR,
                                "app.quit")),
                new MenuSpec(
                        "menubar.edit",
                        List.of(
                                "edit.undo",
                                "edit.redo",
                                SEPARATOR,
                                "edit.cut",
                                "edit.copy",
                                "edit.paste",
                                SEPARATOR,
                                "edit.selectAll")),
                new MenuSpec("menubar.find", List.of("find.show", "find.next", "find.previous", "find.replace")),
                new MenuSpec(
                        "menubar.view",
                        List.of(
                                "view.toggleWordWrap",
                                "view.toggleStatusBar",
                                SEPARATOR,
                                "view.settings",
                                SEPARATOR,
                                "view.toggleSimpleMode")),
                new MenuSpec(
                        "menubar.help",
                        List.of("palette.show", "help.documentation", "view.welcome", SEPARATOR, "help.about")));
    }

    /**
     * Every command id either menu bar references (the full one with its AI menu), separators excluded — the union, so the tests that check
     * each id exists, is localized and has an icon cover the Simple mode table too.
     */
    static List<String> allCommandIds() {
        return Stream.concat(fullMenus(true).stream(), simpleMenus().stream())
                .flatMap(m -> m.allEntries().stream())
                .filter(e -> !SEPARATOR.equals(e))
                .distinct()
                .toList();
    }
}
