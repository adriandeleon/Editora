package com.editora.ui;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** B5: the file of a chat's folder that a console line of its page points at. */
class AdePreviewSourcesTest {

    @TempDir
    Path tmp;

    private Path folder;
    private Path app;

    @BeforeEach
    void setUp() throws Exception {
        folder = Files.createDirectories(tmp.toRealPath().resolve("site"));
        app = Files.writeString(Files.createDirectories(folder.resolve("src")).resolve("app.js"), "x\n");
    }

    @Test
    void aDevServersPathIsTheFoldersFileAtItsLine() {
        assertEquals(
                new AdePreviewSources.Source(app, 42),
                AdePreviewSources.of("http://localhost:5173/src/app.js:42:7", folder));
        assertEquals(
                new AdePreviewSources.Source(app, 3),
                AdePreviewSources.of("http://127.0.0.1:8000/src/app.js?v=12:3", folder),
                "a query is not part of the path");
        assertEquals(
                new AdePreviewSources.Source(app, 0),
                AdePreviewSources.of("http://localhost:5173/src/app.js", folder),
                "no line: the file");
    }

    @Test
    void aFileAddressAndVitesAbsolutePathAreTheFileItself() {
        assertEquals(new AdePreviewSources.Source(app, 9), AdePreviewSources.of(app.toUri() + ":9:1", folder));
        assertEquals(
                new AdePreviewSources.Source(app, 5),
                AdePreviewSources.of("http://localhost:5173/@fs" + app.toUri().getPath() + ":5", folder));
    }

    @Test
    void vitesAbsolutePathIsReadAsAnAddressNotAsThePathsText() {
        // Windows: Vite serves C:\Users\me\x.js at /@fs/C:/Users/me/x.js, and "/C:/Users/me/x.js" is no Windows
        // path (InvalidPathException on Windows CI, 2026-12-13): the address is a file: URI, made a path by
        // Path.of(URI).
        assertEquals(
                URI.create("file:/C:/Users/me/site/app.js"),
                AdePreviewSources.viteFile("/@fs/C:/Users/me/site/app.js"));
        assertEquals(
                URI.create("file:/home/me/my%20site/app.js"),
                AdePreviewSources.viteFile("/@fs/home/me/my site/app.js"),
                "the decoded path is quoted again");
        assertNull(AdePreviewSources.viteFile("/src/app.js"), "not Vite's /@fs/");
    }

    @Test
    void aFolderWithASpaceIsFoundByVitesAbsolutePath() throws Exception {
        Path spaced = Files.createDirectories(tmp.toRealPath().resolve("my site"));
        Path file = Files.writeString(spaced.resolve("main.js"), "");
        assertEquals(
                new AdePreviewSources.Source(file, 4),
                AdePreviewSources.of("http://localhost:5173/@fs" + file.toUri().getRawPath() + ":4", spaced));
    }

    @Test
    void aPathServedFromASubfolderIsFoundByItsEndWhenOneFileHasIt() throws Exception {
        Path assets = Files.createDirectories(folder.resolve("public/assets"));
        Path main = Files.writeString(assets.resolve("main.js"), "");
        assertEquals(
                new AdePreviewSources.Source(main, 2),
                AdePreviewSources.of("http://localhost:3000/assets/main.js:2", folder),
                "the server serves public/ at its root");

        Files.createDirectories(folder.resolve("node_modules/x/assets"));
        Files.writeString(folder.resolve("node_modules/x/assets/main.js"), "");
        assertEquals(
                new AdePreviewSources.Source(main, 2),
                AdePreviewSources.of("http://localhost:3000/assets/main.js:2", folder),
                "dependencies are not looked in");

        Files.createDirectories(folder.resolve("other/assets"));
        Files.writeString(folder.resolve("other/assets/main.js"), "");
        assertNull(
                AdePreviewSources.of("http://localhost:3000/assets/main.js:2", folder),
                "two files end that way: neither is guessed");
    }

    @Test
    void nothingOutsideTheFolderAndNothingThatIsNoFile() throws Exception {
        Path outside = Files.writeString(tmp.toRealPath().resolve("secret.js"), "");
        assertNull(AdePreviewSources.of(outside.toUri() + ":1", folder), "a file outside the folder");
        assertNull(AdePreviewSources.of("http://localhost:3000/../secret.js:1", folder), "climbing out");
        assertNull(AdePreviewSources.of(
                "http://localhost:5173/@fs" + outside.toUri().getPath(), folder));
        Path link = folder.resolve("link.js");
        try {
            Files.createSymbolicLink(link, outside);
            assertNull(AdePreviewSources.of("http://localhost:3000/link.js:1", folder), "a link that leads out");
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
            // no links here (Windows without the right): the rest still holds
        }
        assertNull(AdePreviewSources.of("http://localhost:3000/:1", folder), "the site's root");
        assertNull(AdePreviewSources.of("http://localhost:3000/src/:1", folder), "a folder");
        assertNull(AdePreviewSources.of("http://localhost:3000/missing.js:4", folder));
        assertNull(AdePreviewSources.of("http://localhost:3000/a%3Cb%3E.js:4", folder), "no file can be named a<b>.js");
        assertNull(AdePreviewSources.of("chrome-extension://abc/x.js:1", folder), "another scheme");
        assertNull(AdePreviewSources.of("http://exa mple/x.js:1", folder), "no address");
        assertNull(AdePreviewSources.of("", folder));
        assertNull(AdePreviewSources.of("http://localhost:5173/src/app.js:1", null), "a chat with no folder");
        assertNull(AdePreviewSources.of("http://localhost/src/app.js", folder.resolve("gone")), "no such folder");
    }

    @Test
    void theSearchStopsAtItsBound() throws Exception {
        Path many = Files.createDirectories(folder.resolve("many"));
        for (int i = 0; i < 30; i++) {
            Files.writeString(many.resolve("f" + i + ".txt"), "");
        }
        Path deep = Files.writeString(
                Files.createDirectories(folder.resolve("z/deep")).resolve("last.js"), "");
        assertEquals(deep, AdePreviewSources.byEnd(folder, "deep/last.js"));
        assertEquals(deep, AdePreviewSources.byEnd(folder, "a/b/deep/last.js"), "its last two segments");
    }
}
