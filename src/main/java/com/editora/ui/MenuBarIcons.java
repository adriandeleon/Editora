package com.editora.ui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javafx.scene.Node;

import com.editora.config.AdeWindowState;
import org.jspecify.annotations.Nullable;

/**
 * The glyph shown beside a main-menu item, by command id.
 *
 * <p>Every right-click menu in Editora already carries an icon on every item — a convention with
 * {@link Icons}, {@link com.editora.editor.MenuIcons} and {@link FileIcons} behind it — while the menu bar
 * carried none. This closes that, reusing the glyphs those surfaces already use so an action looks the same
 * wherever it is reached from: Save is the same floppy on the toolbar, in the File menu and in a context
 * menu.
 *
 * <p><b>Deliberately partial.</b> Around half the ~135 menu entries map to something; the rest return
 * {@code null} and render with an empty icon column. An invented glyph is worse than none — a picture that
 * does not mean the thing it sits beside has to be read *and then* discounted — so an entry gets one only
 * where an existing icon genuinely depicts it. The column is reserved either way, so a menu with a mix stays
 * aligned (see {@code MainMenuBar.newRow}).
 *
 * <p>Not used on macOS, where the system menu bar owns rendering and does not show item graphics — which is
 * also the platform convention there.
 */
final class MenuBarIcons {

    private MenuBarIcons() {}

    /**
     * Command id → glyph factory. A {@link Supplier} rather than a {@link Node}: every menu row needs its
     * own instance, since a node belongs to one scene.
     *
     * <p>A table rather than a switch so a test can walk every entry — a mapping whose id is a typo is
     * otherwise invisible, rendering as the empty icon column that half the entries legitimately have.
     */
    private static final Map<String, Supplier<Node>> ICONS = new LinkedHashMap<>();

    /** The ADE window's command ids this table maps (declared before the static block that fills it), for the test that keeps them out of the IDE's menus. */
    private static final Set<String> ADE = new java.util.HashSet<>();

    private static void add(String commandId, Supplier<Node> glyph) {
        ICONS.put(commandId, glyph);
    }

    static {
        add("file.new", Icons::newFile);
        add("file.newFileOfType", Icons::fileSheet);
        add("template.new", Icons::template);
        add("project.newFromTemplate", Icons::template);
        add("template.manage", Icons::template);
        add("maven.newProject", Icons::maven);
        add("springBoot.newProject", Icons::springBoot);
        add("file.open", Icons::open);
        add("file.find", Icons::open);
        add("project.open", Icons::openFolder);
        add("file.save", Icons::save);
        add("file.saveAs", Icons::saveAs);
        add("file.saveAsAdmin", Icons::saveAs);
        add(EncryptionCoordinator.ENCRYPT_FILE, Icons::lock);
        add(EncryptionCoordinator.LOCK_FILE, Icons::lock);
        add("config.export", Icons::saveAs);
        add("editor.print", Icons::print);
        add("preview.print", Icons::print);
        add("editor.exportPdf", Icons::saveAs);
        add("preview.exportPdf", Icons::saveAs);
        add("buffer.close", Icons::closeTab);
        add("buffer.closeOthers", Icons::closeOtherTabs);
        add("buffer.closeAll", Icons::closeAllTabs);
        add("buffer.togglePin", Icons::pin);
        add("file.clearRecent", Icons::trash);
        add("app.quit", Icons::quit);
        add("edit.undo", Icons::undo);
        add("edit.redo", Icons::redo);
        add("edit.cut", Icons::cut);
        add("edit.copy", Icons::copy);
        add("edit.copyWithHighlighting", Icons::copy);
        add("edit.paste", Icons::paste);
        add("edit.selectAll", Icons::selectAll);
        add("edit.selectAllOccurrences", Icons::selectAll);
        add("edit.moveLineUp", Icons::arrowUp);
        add("edit.moveLineDown", Icons::arrowDown);
        add("find.show", Icons::find);
        add("find.replace", Icons::find);
        add("edit.queryReplace", Icons::find);
        add("edit.occur", Icons::find);
        add("find.next", Icons::chevronRight);
        add("find.previous", Icons::chevronLeft);
        add("search.inFiles", Icons::findInFiles);
        add("search.inFilesPopup", Icons::findInFiles);
        add("lsp.findReferences", Icons::findInFiles);
        add("view.splitVertical", Icons::splitVertical);
        add("view.splitEditorRight", Icons::splitVertical);
        add("view.splitHorizontal", Icons::splitHorizontal);
        add("view.splitEditorDown", Icons::splitHorizontal);
        add("view.togglePreview", Icons::previewOnly);
        add("view.toggleSplitPreview", Icons::previewOnly);
        add("view.toggleSimpleMode", Icons::simpleMode);
        add("view.textZoomIn", Icons::zoomIn);
        add("view.textZoomOut", Icons::zoomOut);
        add("view.uiZoomIn", Icons::zoomIn);
        add("view.uiZoomOut", Icons::zoomOut);
        add("view.doctor", Icons::doctor);
        add("view.activity", Icons::metrics);
        add("window.fullScreen", Icons::maximize);
        add("window.maximize", Icons::maximize);
        add("nav.back", Icons::chevronLeft);
        add("nav.forward", Icons::chevronRight);
        add("bookmarks.jump", Icons::bookmark);
        add("tool.project", Icons::project);
        add("tool.structure", Icons::structure);
        add("lsp.gotoSymbol", Icons::structure);
        add("tool.search", Icons::findInFiles);
        add("tool.problems", Icons::problems);
        add("lsp.rename", Icons::edit);
        add("lsp.callHierarchy", Icons::outline);
        add("lsp.typeHierarchy", Icons::outline);
        add("snippets.insert", Icons::fileSheet);
        add("snippets.manage", Icons::settings);
        add("snippets.editUser", Icons::edit);
        add("snippets.reload", Icons::refresh);
        add("file.run", Icons::run);
        add("file.runWithArgs", Icons::run);
        add("run.trace", Icons::run);
        add("run.context", Icons::run);
        add("run.rerun", Icons::refresh);
        add("help.checkForUpdates", Icons::refresh);
        add("help.documentation", Icons::about);
        add("help.onlineDocumentation", Icons::about);
        add("help.reportProblem", Icons::github); // it opens a GitHub issue
        add("help.pauta", Icons::check); // what the app meets, and what it does not yet
        add("git.fetch", Icons::refresh);
        add("run.stop", Icons::stopSquare);
        add("debug.start", Icons::debug);
        add("debug.stepOver", Icons::debugStepOver);
        add("debug.stepInto", Icons::debugStepInto);
        add("debug.stepOut", Icons::debugStepOut);
        add("debug.stop", Icons::debugStop);
        add("debug.stopAll", Icons::debugStop);
        add("test.run", Icons::testResults);
        add("test.rerunFailed", Icons::refresh);
        add("git.commit", Icons::git);
        add("git.switchBranch", Icons::git);
        add("git.newBranch", Icons::plus);
        add("git.tag.create", Icons::bookmark);
        add("git.tag.push", Icons::gitPush);
        add("git.tag.delete", Icons::trash);
        add("git.clone", Icons::git);
        add("git.push", Icons::gitPush);
        add("git.pull", Icons::arrowDown);
        add("git.stashes", Icons::stash);
        add("git.stash", Icons::stash);
        add("git.stashPop", Icons::stash);
        add("git.unstash", Icons::stash);
        add("git.stashDrop", Icons::trash);
        add("git.stageAll", Icons::stageAll);
        add("git.toggleBlame", Icons::blame);
        add("git.blamePreviousRevision", Icons::history);
        add("git.applyPatch", Icons::diff);
        add("git.createPatch", Icons::diff);
        add("merge.resolve", Icons::merge);
        add("tool.gitLog", Icons::gitLog);
        add("git.log.search", Icons::find);
        add("git.log.toggleAllBranches", Icons::git);
        // The Git Log glyph, as in the tab and Project-tree menus: the clock is Local History's.
        add("git.fileHistory", Icons::gitLog);
        add("tool.fileHistory", Icons::history);
        add("history.recentChanges", Icons::recent);
        add("diff.vsHead", Icons::diff);
        add("diff.vsBranch", Icons::diff);
        add("diff.vsTag", Icons::diff);
        add("diff.vsCommit", Icons::diff);
        add("diff.compareWith", Icons::diff);
        add("externalTool.run", Icons::tools);
        add("plugins.browse", Icons::plugin);
        add("install.languageServer", Icons::plugin);
        add("palette.show", Icons::palette);
        add("tool.terminal", Icons::terminal);
        // The AI menu: the AI Agent tool window's robot, and the sparkle the Commit window's AI button carries.
        add("tool.agent", Icons::agent);
        add("agent.newSession", Icons::plus); // the ADE's Session menu and sidebar too
        add("agent.stop", Icons::stopSquare);
        add("ai.generateCommitMessage", Icons::aiGenerate);
        add("ai.generatePrDescription", Icons::aiGenerate);
        add("terminal.new", Icons::plus);
        add("terminal.moveToEditor", Icons::openInTab);
        add("file.openTerminal", Icons::terminal);
        add("view.debugLog", Icons::fileSheet); // not the Terminal tool window's own glyph
        add("help.about", Icons::about);

        // The ADE window's own commands (its menu bar shares this table, and so do the session header's menus). Only
        // ids the IDE's menus do not have, so nothing here changes the IDE's menu bar; MenuBarIconsTest checks both.
        ade("ade.closeWindow", Icons::closeSmall);
        ade("ade.showIde", Icons::ideWindow);
        ade("ade.showIdeProject", Icons::ideWindow);
        ade("ade.help.guide", Icons::about); // as the IDE's Help ▸ Documentation
        for (String pane : AdeWindowState.PANES) {
            ade(AdeWindow.paneCommand(pane), () -> AdePanes.icon(pane)); // the stripe button's own glyph
        }
        ade(AdeSessions.NEW_SIDE_SESSION, Icons::sideSession);
        ade(AdeSessions.OPEN_SESSION, Icons::open);
        ade(AdeSessions.RENAME_SESSION, Icons::edit);
        ade(AdeSessions.TOGGLE_PIN, Icons::pin);
        ade(AdeSessions.TOGGLE_UNREAD, Icons::markUnread);
        ade(AdeSessions.TOGGLE_DONE, Icons::markDone);
        ade(AdeSessions.ARCHIVE_SESSION, Icons::archive);
        ade(AdeSessions.DELETE_SESSION, Icons::trash);
        ade(AdeSessions.SEARCH_SESSIONS, Icons::find);
        ade(AdeSessions.OPEN_BESIDE, Icons::splitVertical);
        ade(AdeSessions.SESSION_REVIEW, Icons::review);
        ade(AdeSessions.COPY_BRANCH, Icons::copy);
        ade(AdeSessions.COMMIT, Icons::git); // as the IDE's Commit
        ade(AdeSessions.MERGE, Icons::merge);
        ade(AdeSessions.PUSH, Icons::gitPush);
        ade(AdeSessions.SESSION_OPEN_IN_IDE, Icons::ideWindow);
        ade(AdeSessions.OPEN_PR, Icons::github);
        ade(AdeSessions.REFRESH_PR, Icons::refresh);
        ade(AdeSessions.IMPLEMENT_PLAN, Icons::run);
        ade(AdeSessions.APPROVE_PLAN, Icons::check);
        ade(AdeSessions.REJECT_PLAN, Icons::closeSmall);
        ade(AdeSessions.OPEN_PLAN, Icons::outline); // the Plan pane's glyph
        ade(AdeSessions.REVIEW_TURN, Icons::diff);
        ade(AdeSessions.UNDO_TURN, Icons::undo);
        ade(AdeSessions.RETRY_TURN, Icons::refresh);
        ade(AdeSessions.REWIND, Icons::history); // back in the chat's time; Undo Turn has the undo arrow
        ade(AdeSessions.FIND_IN_TRANSCRIPT, Icons::find);
        ade(AdeSessions.EXPORT_TRANSCRIPT, Icons::exportDocument);
        ade(AdeSessions.COPY_TRANSCRIPT_MARKDOWN, Icons::copy);
        ade(AdeMcpServers.COMMAND, Icons::tools);
        ade(AdeSessionCosts.SESSION, Icons::metrics);
        ade(AdeSessionCosts.ALL, Icons::metrics);
        ade(AdeSessionFolders.ADD, Icons::newFolder);
        ade(AdeSessionFolders.REMOVE, Icons::remove);
    }

    private static void ade(String commandId, Supplier<Node> glyph) {
        ADE.add(commandId);
        add(commandId, glyph);
    }

    /** The glyph for {@code commandId}, or {@code null} when nothing existing depicts it. */
    static @Nullable Node forCommand(String commandId) {
        Supplier<Node> glyph = commandId == null ? null : ICONS.get(commandId);
        return glyph == null ? null : glyph.get();
    }

    /** Every mapped command id, for the test that keeps this table and the menu model in step. */
    static Set<String> mappedCommandIds() {
        return Set.copyOf(ICONS.keySet());
    }

    /** The mapped ids that are the ADE window's commands (its menu bar and the session header's menus). */
    static Set<String> adeCommandIds() {
        return Set.copyOf(ADE);
    }
}
