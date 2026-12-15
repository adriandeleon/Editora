package com.editora.ui;

import java.util.List;
import java.util.Set;

import com.editora.command.Command;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The jump palette's sigils and ranking (P10 of docs/ade-redesign-proposals-2026-12-12.md), pure. */
class PaletteJumpTest {

    private static PaletteJump.Row session(String title, String detail, boolean archived) {
        return PaletteJump.Row.of(PaletteJump.Kind.SESSION, "jump.session." + title, title, detail, archived, () -> {});
    }

    private static PaletteJump.Row project(String name) {
        return PaletteJump.Row.of(
                PaletteJump.Kind.PROJECT, "jump.project." + name, name, "~/src/" + name, false, () -> {});
    }

    private static Command command(String id, String title) {
        return new Command() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String title() {
                return title;
            }

            @Override
            public void run() {}
        };
    }

    private final List<PaletteJump.Row> sessions = List.of(
            session("Fix the login form", "editora · agent/fix-login", false),
            session("Explain the shelf sample", "editora", false),
            session("Fix the release script", "editora", true));
    private final List<PaletteJump.Row> projects = List.of(project("editora"), project("website"));
    private final List<Command> commands =
            List.of(command("app.quit", "File: Quit"), command("ade.login", "Session: Log In to the Agent"));

    private List<String> titles(String query) {
        return PaletteJump.rank(sessions, projects, commands, PaletteJump.scopeOf(query)).stream()
                .map(Command::title)
                .toList();
    }

    @Test
    void sigilsNarrowToOneKind() {
        assertEquals(new PaletteJump.Scope(Set.of(), "fix"), PaletteJump.scopeOf("  fix "));
        assertEquals(new PaletteJump.Scope(PaletteJump.Kind.COMMAND, "quit"), PaletteJump.scopeOf("> quit"));
        assertEquals(new PaletteJump.Scope(PaletteJump.Kind.SESSION, "fix"), PaletteJump.scopeOf("#fix"));
        assertEquals(new PaletteJump.Scope(PaletteJump.Kind.PROJECT, ""), PaletteJump.scopeOf("@"));
        assertEquals(new PaletteJump.Scope(PaletteJump.Kind.TEXT, "the walrus"), PaletteJump.scopeOf("\"the walrus\""));
        assertNull(PaletteJump.scopeOf("").only());
        assertTrue(PaletteJump.scopeOf("abc").searchesText());
        assertTrue(!PaletteJump.scopeOf("ab").searchesText(), "two characters search no transcript");
        assertTrue(!PaletteJump.scopeOf("#abc").searchesText(), "a session query searches no transcript");
        assertTrue(PaletteJump.scopeOf("\"abc").searchesText());
    }

    @Test
    void theShownSessionsFilesAreSearchedOnceAQueryIsTypedAndItsCodeFromThreeCharacters() {
        assertFalse(PaletteJump.scopeOf("").searchesFiles(), "nothing typed: no walk");
        assertTrue(PaletteJump.scopeOf("a").searchesFiles());
        assertFalse(PaletteJump.scopeOf("ab").searchesCode(), "two characters search no code");
        assertTrue(PaletteJump.scopeOf("abc").searchesCode());
        assertFalse(PaletteJump.scopeOf("#abc").searchesFiles(), "a session query walks no folder");
        assertFalse(PaletteJump.scopeOf("\"abc").searchesCode(), "the transcript sigil searches the transcripts only");
        assertFalse(PaletteJump.scopeOf(">abc").searchesFiles());
    }

    @Test
    void theSlashSigilNarrowsToTheShownSessionsFilesAndCode() {
        PaletteJump.Scope folder = PaletteJump.scopeOf("/ shelf");
        assertEquals("shelf", folder.query());
        assertNull(folder.only(), "two kinds, not one");
        assertTrue(folder.searchesFiles());
        assertTrue(folder.searchesCode());
        assertFalse(folder.searchesText(), "no transcript");
        for (PaletteJump.Kind kind :
                List.of(PaletteJump.Kind.SESSION, PaletteJump.Kind.PROJECT, PaletteJump.Kind.COMMAND)) {
            assertFalse(folder.lists(kind), kind + " is not listed");
        }
        assertTrue(titles("/shelf").isEmpty(), "nothing ranked: the folder's rows come from its own searches");
        assertEquals(new PaletteJump.Scope(PaletteJump.FOLDER, "src/main"), PaletteJump.scopeOf("/src/main"));
        assertFalse(PaletteJump.scopeOf("/").searchesFiles(), "the sigil alone walks nothing");
    }

    @Test
    void noQueryListsSessionsThenProjectsThenCommands() {
        assertEquals(
                List.of(
                        "Fix the login form",
                        "Explain the shelf sample",
                        "Fix the release script",
                        "editora",
                        "website",
                        "File: Quit",
                        "Session: Log In to the Agent"),
                titles(""));
        assertEquals(List.of("File: Quit", "Session: Log In to the Agent"), titles(">"));
        assertEquals(List.of("editora", "website"), titles("@"));
    }

    @Test
    void aQueryRanksEveryKindTogether() {
        List<String> login = titles("login");
        assertEquals("Fix the login form", login.get(0), "a session whose title holds the words leads: " + login);
        assertTrue(login.contains("Session: Log In to the Agent"), "the command is listed too: " + login);
        assertEquals("File: Quit", titles("quit").get(0));
        assertEquals("editora", titles("editora").get(0), "the project before the sessions found by their detail");
        List<String> fix = titles("fix");
        assertEquals(
                List.of("Fix the login form", "Fix the release script"),
                fix.subList(0, 2),
                "the archived session after the active one that matches as well");
        List<String> branch = titles("agent/fix");
        assertEquals("Fix the login form", branch.get(0), "found by its branch: " + branch);
        assertEquals(List.of("Fix the login form", "Fix the release script"), titles("#fix"));
    }

    @Test
    void indexOfIgnoreCaseCopiesNothing() {
        assertEquals(4, PaletteJump.indexOfIgnoreCase("The Walrus", "walrus"));
        assertEquals(-1, PaletteJump.indexOfIgnoreCase("The Walrus", "walruses"));
        assertEquals(0, PaletteJump.indexOfIgnoreCase("abc", ""));
    }
}
