package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonParser;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.Unregistration;
import org.eclipse.lsp4j.UnregistrationParams;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Watched-file events go to a server by the globs and kinds it registered, and once for a server two windows share
 * (LSP/DAP review 2026-12-06, S11).
 */
class WatchedFileFilterTest {

    private static FileEvent changed(String uri) {
        return new FileEvent(uri, FileChangeType.Changed);
    }

    private static Registration watching(String id, String watchersJson) {
        return new Registration(
                id, WatchedFileFilter.METHOD, JsonParser.parseString("{\"watchers\":" + watchersJson + "}"));
    }

    private static boolean matches(String glob, String path) {
        var p = WatchedFileFilter.compile(glob);
        return p != null && p.matcher(path).matches();
    }

    @Test
    void lspGlobsMatchAsTheProtocolSays() {
        assertTrue(matches("**/*.rs", "/w/src/main.rs"));
        assertTrue(matches("**/*.rs", "main.rs"), "**/ is any folders, or none");
        assertFalse(matches("*.rs", "src/main.rs"), "* stays within one name");
        assertTrue(matches("src/?.java", "src/A.java"));
        assertFalse(matches("src/?.java", "src/AB.java"));
        assertTrue(matches("**/*.{ts,tsx}", "/w/a/b.tsx"));
        assertTrue(matches("**/{pom.xml,build.{gradle,gradle.kts}}", "/w/m/build.gradle.kts"), "nested braces");
        assertFalse(matches("**/*.{ts,tsx}", "/w/a/b.js"));
        assertTrue(matches("**/[ab].txt", "/w/a.txt"));
        assertFalse(matches("**/[!ab].txt", "/w/a.txt"));
        assertTrue(matches("**/[!ab].txt", "/w/c.txt"));
        assertTrue(matches("**/a+b(1).txt", "/w/a+b(1).txt"), "regex characters are literal");
        assertTrue(matches("/w/**", "/w/x/y"));
        assertNull(WatchedFileFilter.compile("**/*.{ts"), "an unclosed brace is no glob");
    }

    @Test
    void aServerThatRegisteredNoWatchersHearsEverything() {
        var filter = new WatchedFileFilter();
        List<FileEvent> events = List.of(changed("file:///w/a.txt"), changed("file:///w/b.rs"));
        assertEquals(events, filter.wanted(events, List.of()));
        assertEquals(events, filter.wanted(events, List.of(new Registration("x", "textDocument/hover"))));
    }

    @Test
    void registeredGlobsKindsAndRelativePatternsChooseTheEvents() {
        List<Registration> registrations = List.of(
                watching("1", "[{\"globPattern\":\"**/*.rs\"},{\"globPattern\":\"**/Cargo.toml\",\"kind\":1}]"),
                watching("2", "[{\"globPattern\":{\"baseUri\":\"file:///w/conf/\",\"pattern\":\"*.json\"}}]"));
        List<WatchedFileFilter.Watcher> watchers = WatchedFileFilter.watchers(registrations);
        assertEquals(3, watchers.size(), watchers.toString());

        assertTrue(WatchedFileFilter.wanted(watchers, changed("file:///w/src/lib.rs")));
        assertFalse(WatchedFileFilter.wanted(watchers, changed("file:///w/README.md")), "no glob takes it");
        assertFalse(WatchedFileFilter.wanted(watchers, changed("file:///w/Cargo.toml")), "creates only");
        assertTrue(WatchedFileFilter.wanted(watchers, new FileEvent("file:///w/Cargo.toml", FileChangeType.Created)));
        assertTrue(WatchedFileFilter.wanted(watchers, changed("file:///w/conf/app.json")), "below its base");
        assertFalse(WatchedFileFilter.wanted(watchers, changed("file:///w/other/app.json")), "not below its base");
        assertFalse(WatchedFileFilter.wanted(watchers, changed("file:///w/conf/deep/app.json")), "* is one level");
    }

    @Test
    void windowsDrivesAndBackslashesAgree() {
        List<WatchedFileFilter.Watcher> watchers =
                WatchedFileFilter.watchers(List.of(watching("1", "[{\"globPattern\":\"C:\\\\work\\\\**\\\\*.py\"}]")));
        assertTrue(WatchedFileFilter.wanted(watchers, changed("file:///c%3A/work/pkg/a.py")));
        assertFalse(WatchedFileFilter.wanted(watchers, changed("file:///d:/work/pkg/a.py")));
    }

    @Test
    void aChangeAnotherWindowJustSentIsNotSentAgainButAWindowsOwnRepeatIs() {
        var filter = new WatchedFileFilter();
        Object windowA = new Object();
        Object windowB = new Object();
        List<FileEvent> batch = List.of(changed("file:///w/pom.xml"));

        assertEquals(batch, filter.firstHearing(batch, windowA, 0));
        assertEquals(List.of(), filter.firstHearing(batch, windowB, 300_000_000L), "the same change, from window B");
        assertEquals(batch, filter.firstHearing(batch, windowA, 600_000_000L), "written again: A heard it again");
        assertEquals(
                List.of(new FileEvent("file:///w/pom.xml", FileChangeType.Deleted)),
                filter.firstHearing(
                        List.of(new FileEvent("file:///w/pom.xml", FileChangeType.Deleted)), windowB, 700_000_000L),
                "another kind of change is news");
        assertEquals(
                batch,
                filter.firstHearing(batch, windowA, 700_000_000L + WatchedFileFilter.REPEAT_NANOS + 1),
                "long after: a change of its own");
    }

    @Test
    void theSessionFiltersOnWhatTheServerRegistersAndWithdraws() {
        FakeLanguageServer fake = new FakeLanguageServer();
        var spec = new LspServerRegistry.ServerSpec("rust", List.of("rust-server"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/w"), d -> {}, (type, message) -> {});
        s.attachForTest(fake, new ServerCapabilities());
        FileEvent source = changed("file:///w/src/lib.rs");
        FileEvent readme = changed("file:///w/README.md");

        s.registerCapability(new RegistrationParams(List.of(watching("w1", "[{\"globPattern\":\"**/*.rs\"}]"))));
        s.didChangeWatchedFiles(List.of(source, readme));
        assertEquals(List.of(source), fake.watchedFiles.get(0).getChanges(), "only what it asked for");
        s.didChangeWatchedFiles(List.of(readme));
        assertEquals(1, fake.watchedFiles.size(), "nothing it asked for: nothing sent");

        s.unregisterCapability(new UnregistrationParams(List.of(new Unregistration("w1", WatchedFileFilter.METHOD))));
        s.didChangeWatchedFiles(List.of(readme));
        assertEquals(List.of(readme), fake.watchedFiles.get(1).getChanges(), "no watchers left: everything again");
    }
}
