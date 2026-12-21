package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every row of every right-click or drop-down menu the app builds is a command's (MENU-05 and KBD-01, Pauta 6.2.0),
 * or is one of the rows left untagged here, counted per file with the reason. Read from the source: a
 * {@code new MenuItem(…)} (or {@code CheckMenuItem}, {@code RadioMenuItem}) passes when it is handed straight to
 * {@code MenuChords.tag}, {@code FocusCommands.row} / {@code also} (or the Map's), or when the variable it is assigned
 * to is passed to one of those (or to a row tagger) somewhere in its file. A row made by {@code RowMenus.row} or
 * {@code ListRowCommands} is a command's by construction and is not counted.
 *
 * <p>What it cannot see: a helper that builds a row and returns it (its callers tag it, which this does not follow),
 * and whether the command a row is tagged with really does the row's work (the tests of each panel say that). A new
 * untagged row fails it, and so does a file that has fewer untagged rows than it allows: lower the count.
 */
@Tag("guard")
class MenuRowCommandCoverageTest {

    /** {@code File}: how many untagged rows it may build, and why each is outside the rule or reached otherwise. */
    private static final Map<String, Allowed> ALLOWED = Map.ofEntries(
            allow(
                    "AdeSessionHeader",
                    4,
                    "a row per side session (in its menu and in ⋯), the parent's row and a row per chapter (⋯) name a"
                            + " chat or a chapter, as the sidebar's rows do: a chat is no command"),
            allow(
                    "AdeSessionList",
                    3,
                    "Show or Hide Side Sessions folds the selected family, as Left and Right on its row and its chevron do."
                            + " Start and Dismiss on a Proposed row act on that one proposal, as its card's buttons do: a"
                            + " proposal is no command (G7)"),
            allow(
                    "AdeShipTrack",
                    6,
                    "Outside the task's Undo File and Keep act on the one file their submenu names, and its count row"
                            + " is a label: a file the session changed is no command, as a chat or a chapter is not"
                            + " (H8 of docs/ade-harness-wants.md). Left behind's rows each name one line the session's"
                            + " change left behind and open the Diff pane at its hunk, its count row is a label, and Ask"
                            + " the Agent drafts a prompt about that list: a line is no command either (T8 of"
                            + " docs/ade-ide-tools.md)"),
            allow(
                    "AdePanes",
                    4,
                    "a rail button's Hide from Rail, Move Up and Move Down act on the button right-clicked, which need"
                            + " not be the pane on screen that ade.panes.toggleRailButton and moveButtonUp/Down act on;"
                            + " the Rail Buttons checks each name one pane, a value as the checks of a list are"
                            + " (docs/ade-side-panes.md, \"Moving and hiding\")"),
            allow(
                    "AdeFilesNavigation",
                    1,
                    "the Files viewer's outline rows each name a symbol of the file shown and go to its line, as the"
                            + " Structure tool window's rows do: a symbol is no command (T4 of docs/ade-ide-tools.md)"),
            allow(
                    "AdeChaptersButton",
                    1,
                    "a row per chapter names that chapter, as the session rows name a chat: a chapter is no command (G9)"),
            allow(
                    "AdePreviewPane",
                    2,
                    "the size list's rows pick a size (Fit, Phone, Tablet, Desktop), a value as in the combo box the"
                            + " menu replaced; its Colour scheme heading is a disabled label. The scheme rows are"
                            + " tagged (ade.preview.scheme*)"),
            allow(
                    "AgentPermissionCard",
                    1,
                    "the decision dock's Allow… rows are the request's other answers (Allow for this session, Always"
                            + " allow in this project, the agent's own options), as the panel card's buttons are: an"
                            + " answer to one request is no command; the chords answer the docked request (P3)"),
            allow(
                    "AdeComposer",
                    3,
                    "the composer's + menu (P4) acts on the prompt being written: Attach files… and Attach image… open a"
                            + " file chooser for it, as the IDE panel's Attach button does (no command), and Mention a"
                            + " file types @ in the field, which the key itself does; the + button is in the Tab order"),
            allow("HttpVariableFixes", 1, "a row per fix names the fix; lsp.codeActions offers the same fixes"),
            allow(
                    "ReviewScopeBar",
                    1,
                    "a row per scope of a narrow review switch, as the segments it stands in for: a scope is no command"),
            allow(
                    "AdeTranscriptEntry",
                    5,
                    "Rewind to Here on a prompt card rewinds that prompt; ade.rewind (Session menu) asks which prompt in a"
                            + " picker, so it is no exact equivalent to tag (MENU-15). Copy on a card copies that card"
                            + " (ade.transcript.copyLastReply copies the latest reply from the keys). Pin to Decisions"
                            + " (H9) pins that prompt's text, and Edit and Rerun and Fork from Here act on that card's"
                            + " prompt and turn (H10): no command picks a prompt for them"),
            allow(
                    "AdeTurnCards",
                    1,
                    "the plan card's More lists the agent's own answers to its plan request, a row per option it sent,"
                            + " in its words: an option is no command (ade.plan.implement, approveOnly and reject cover the"
                            + " usual answers)"),
            allow(
                    "AgentPanel",
                    1,
                    "Copy on a reply or prompt copies that one (agent.copyLastAnswer copies the latest from the keys)"),
            allow(
                    "AgentSessionsSidebar",
                    5,
                    "a chat's Open, Rename and Delete act on that row (Enter, F2 and Delete on the selected row do the"
                            + " same); a worktree chat's Merge and Remove Worktree act on its branch and folder"),
            allow(
                    "AdeObjectiveCard",
                    8,
                    "Add Role's model rows (one menu a role) pick the model of a role of that objective, a row per"
                            + " agent file of the project what it works by (C9), and In Its Own"
                            + " Worktree where it works; a role's Merge, Update and Show act on that one role's"
                            + " worktree (C8): a role is no command, as a chat is not; Hand Off To's and Another"
                            + " Attempt With's rows each pick an agent and model (C13): their commands open the"
                            + " same rows"),
            allow(
                    "AdeObjectiveSection",
                    2,
                    "the stage the work is in, a row per stage of that objective's recipe (C9): a value, moved by hand"
                            + " as its Plan part shows it; and what checks one criterion of one objective, in the Run pane's objective part (you, tests, a build,"
                            + " static analysis, diagnostics, a file): a picker; Check it fails before runs that criterion's own class on that"
                            + " objective's base"),
            allow(
                    "AdeObjectivePlan",
                    3,
                    "a step's menu in the Plan pane's objective part (C5): add one after it, move it, do it again,"
                            + " cancel it, give it to a run, show the changes of the turn that completed it; each acts"
                            + " on that step of that objective's plan"),
            allow("BufferSpell", 3, "two disabled placeholders; a suggestion names a word (spell.correctWord)"),
            allow("SnippetSession", 1, "the choice list of a snippet placeholder: a picker"),
            allow(
                    "AdeChoiceChip",
                    1,
                    "a row per mode or model the agent offers: a value, not a command; agent.selectMode and"
                            + " agent.selectModel pick from the same list in a picker"),
            allow(
                    "AdePlaceChip",
                    4,
                    "where a session runs, before its first prompt: the project folder, a new worktree or a base"
                            + " branch, values of one choice as the mode and model chips' rows are, and the bases'"
                            + " heading (a placeholder); ade.session.choosePlace opens the same menu from the keys"),
            allow(
                    "AdeStartScreen",
                    5,
                    "the start screen's chips (P5) pick values of the session about to start, as the New session"
                            + " dialog's combo boxes they stand in for: a project row per folder and Other folder…, a"
                            + " base branch per row, an agent, a model and a mode per row (Start from an issue opens"
                            + " a picker, AdeIssuePicker, no menu). ade.newSessionDialog opens all of them from the"
                            + " keys"),
            allow(
                    "AdeObjectiveComposer",
                    7,
                    "the project's policies, its agent files for the lead and No agent file (C9), rows of the Recipe"
                            + " chip as the recipes are; the objective composer's autonomy and recipe chips (O2, O9, switched on by"
                            + " -Deditora.adeObjectives only): a row per autonomy, No recipe, and a row per recipe file"
                            + " of the project, values of the objective about to start as the mode chip's rows are;"
                            + " and No recipes: create one (C3), which writes a starter file into the project shown"
                            + " in that chip, not a command of the window"),
            allow("TerminalView", 1, "the menu's row helper: the window ties each row (setRowTagger)"),
            allow(
                    "DebugEvaluateWindow",
                    3,
                    "the history's placeholders; a past expression names it (debug.evaluateHistory opens them)"),
            allow(
                    "CollabPanel",
                    2,
                    "a joined project's tree: Open is Enter on the row, Refresh asks the host to list the folder again"),
            allow("DebugPanel", 1, "a placeholder, replaced as the menu shows"),
            allow(
                    "DeploymentsWindow",
                    2,
                    "a site fills the form's fields (a value in an editing window); a placeholder"),
            allow(
                    "FileBreadcrumb",
                    5,
                    "a crumb's Reveal and Open Terminal name its folder (file.revealFolderInFileManager, "
                            + "file.openTerminalInFolder); a page placeholder; the listing navigates or names a file"),
            allow("FileHistoryPanel", 1, "the row helper: its callers tag the rows"),
            allow("GitHubPanel", 1, "the row helper: its callers tag the rows"),
            allow("GitLogPanel", 1, "the row helper: Reset names a mode (git.log.reset), a tag row a tag (git.tag.*)"),
            allow("GitPanel", 3, "two placeholders; a recent message names it (git.commitMessageHistory)"),
            allow(
                    "InteractiveRebaseDialog",
                    3,
                    "a row's action and moves in an editing form (a value, not a command); the keys p r s f d and"
                            + " Alt+Up/Down the form's hint names do the same"),
            allow("GitStashPopup", 1, "a stash's rows name it: git.stashShow and the others pick a stash"),
            allow("HtmlPreviewToggle", 2, "a placeholder; a browser names it (htmlPreview.openIn picks one)"),
            allow(
                    "HttpClientCoordinator",
                    3,
                    "the environment menu http.selectEnvironment opens: an environment, a hint, a file to open"),
            allow("LambdaBreakpoints", 1, "a lambda's row names it (debug.toggleLambdaBreakpoint acts at the caret)"),
            allow("LazyContextMenu", 2, "a placeholder; the row helper, whose callers tag the rows"),
            allow(
                    "MainMenuBar",
                    2,
                    "the menu bar's own rows, each built for its command; a placeholder, replaced as the menu first shows"),
            allow("MavenProjectCoordinator", 1, "the row helper: mavenMenu tags each row"),
            allow("PrintPreview", 1, "a zoom choice, in the drop-down print.zoom opens"),
            allow("ProjectMapChangesCard", 1, "the card's row helper: MapMenuCommands marks the rows"),
            allow("ProjectMapTrails", 3, "a trail's rows name it: projectMap commands pick a trail"),
            allow(
                    "ProjectMapView",
                    9,
                    "rows marked by MapMenuCommands; the options are marked where the menu is built"),
            allow(
                    "ProjectMapWorkingSets",
                    4,
                    "a working set's rows name it: projectMap commands pick a set (show, add to the map, delete)"),
            allow("MapCards", 1, "a card group's Colour ▸ rows name a colour: projectMap.groupColour picks one"),
            allow("RemoteCoordinator", 1, "an ssh-config host fills the Connect form's field (a value in a dialog)"),
            allow(
                    "RunConfigurationsWindow",
                    4,
                    "an npm script or a Spring Boot profile fills a field of the editing window; a placeholder for each"),
            allow("StructurePanel", 1, "a symbol kind, in the drop-down structure.filterKinds opens"),
            allow(
                    "ToolWindowManager",
                    2,
                    "a stripe icon's rows name its tool window (view.hideToolWindowIcon, view.splitToolWindow)"),
            allow("WindowWelcome", 1, "the menu bar's empty Open Recent placeholder"));

    private record Allowed(int count, String reason) {}

    private static Map.Entry<String, Allowed> allow(String file, int count, String reason) {
        return Map.entry(file, new Allowed(count, reason));
    }

    private static final Pattern NEW_ROW =
            Pattern.compile("new\\s+(?:javafx\\.scene\\.control\\.)?(?:Check|Radio)?MenuItem\\s*\\(");

    /** A row handed straight to what ties it: {@code tag(}, {@code row(}, {@code also(} just before {@code new}. */
    private static final Pattern WRAPPED = Pattern.compile("\\b(?:tag|row|also)\\(\\s*$");

    private static final Pattern ASSIGNED = Pattern.compile("(\\w+)\\s*=\\s*$");

    @Test
    void everyMenuRowIsACommandsOrIsCountedHereWithAReason() throws IOException {
        Map<String, Integer> found = new TreeMap<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file :
                    files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String source = Files.readString(file);
                int untagged = untaggedRows(source);
                if (untagged > 0) {
                    found.put(file.getFileName().toString().replace(".java", ""), untagged);
                }
            }
        }
        List<String> problems = new ArrayList<>();
        found.forEach((file, count) -> {
            Allowed allowed = ALLOWED.get(file);
            if (allowed == null || count > allowed.count()) {
                problems.add(file + ": " + count + " right-click or drop-down rows tied to no command (allowed "
                        + (allowed == null ? 0 : allowed.count())
                        + "). Tag each with the command that does its work (MenuChords.tag, FocusCommands.row), "
                        + "or, if it is outside MENU-05, count it in ALLOWED with the reason.");
            }
        });
        ALLOWED.forEach((file, allowed) -> {
            int count = found.getOrDefault(file, 0);
            if (count < allowed.count()) {
                problems.add(file + ": allowed " + allowed.count() + " untagged rows, now " + count + ": lower it");
            }
        });
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theScanTellsATaggedRowFromAnUntaggedOne() {
        assertTrue(untaggedRows("MenuItem a = new MenuItem(\"x\");") == 1);
        assertTrue(untaggedRows("MenuItem a = new MenuItem(\"x\");\nMenuChords.tag(a, \"edit.copy\");") == 0);
        assertTrue(untaggedRows("items.add(MenuChords.tag(new MenuItem(\"x\"), \"edit.copy\"));") == 0);
        assertTrue(untaggedRows("var c = FocusCommands.row(\n        new CheckMenuItem(\"x\"), \"id\");") == 0);
        assertTrue(untaggedRows("items.add(new RadioMenuItem(\"x\"));") == 1);
    }

    /** How many rows {@code source} builds that nothing in it ties to a command. */
    static int untaggedRows(String source) {
        int untagged = 0;
        Matcher m = NEW_ROW.matcher(source);
        while (m.find()) {
            String before = source.substring(Math.max(0, m.start() - 200), m.start());
            if (WRAPPED.matcher(before).find()) {
                continue;
            }
            Matcher assigned = ASSIGNED.matcher(before);
            if (assigned.find()) {
                Pattern tied =
                        Pattern.compile("\\b(?:tag|row|also|accept)\\(\\s*" + Pattern.quote(assigned.group(1)) + "\\b");
                if (tied.matcher(source).find()) {
                    continue;
                }
            }
            untagged++;
        }
        return untagged;
    }
}
