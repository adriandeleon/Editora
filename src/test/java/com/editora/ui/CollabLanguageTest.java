package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pieces of {@link CollabLanguage} that need no session: positions as offsets, and which libraries a guest reads. */
@Tag("fx")
class CollabLanguageTest {

    @Test
    void positionsTravelAsOffsetsAndAServersDataIsLeftAlone() throws Exception {
        FxTestSupport.bootToolkit();
        FxTestSupport.runOnFx(() -> {
            CodeArea area = new CodeArea("one\ntwo\nthree\n");
            JsonElement item = JsonParser.parseString(
                    "{\"label\":\"x\",\"textEdit\":{\"range\":{\"start\":{\"line\":1,\"character\":1},"
                            + "\"end\":{\"line\":2,\"character\":5}},\"newText\":\"y\"},"
                            + "\"data\":{\"position\":{\"line\":9,\"character\":9}}}");
            JsonElement sent = CollabLanguage.toOffsets(item, area);
            assertEquals(
                    JsonParser.parseString("{\"o\":5}"),
                    sent.getAsJsonObject()
                            .getAsJsonObject("textEdit")
                            .getAsJsonObject("range")
                            .get("start"));
            assertEquals(
                    item.getAsJsonObject().get("data"), sent.getAsJsonObject().get("data"), "data untouched");

            // The guest typed two characters at the start: every position moves past them.
            CodeArea guest = new CodeArea(">>one\ntwo\nthree\n");
            JsonElement back = CollabLanguage.toPositions(sent, (p, after) -> p + 2, guest);
            assertEquals(
                    JsonParser.parseString("{\"line\":1,\"character\":1}"),
                    back.getAsJsonObject()
                            .getAsJsonObject("textEdit")
                            .getAsJsonObject("range")
                            .get("start"));
            assertEquals(
                    item.getAsJsonObject().get("data"), back.getAsJsonObject().get("data"));
            assertNull(CollabLanguage.toPositions(sent, (p, after) -> -1, guest), "a position that does not fit");
        });
    }

    @Test
    void aGuestReadsOnlyALibrarysTextNeverASecret() {
        CollabLanguage.Libraries libs = new CollabLanguage.Libraries();
        assertTrue(libs.readable(Path.of("/work/proj/node_modules/x/index.d.ts")));
        assertTrue(libs.readable(Path.of("/home/u/.cargo/registry/src/index/serde-1.0/src/lib.rs")));
        assertTrue(libs.readable(Path.of("/usr/lib/python3/dist-packages/requests/api.py")));
        assertTrue(libs.readable(Path.of("/work/proj/.venv/lib/python3.12/site-packages/x/y.pyi")));
        assertFalse(libs.readable(Path.of("/etc/passwd")), "neither a library nor the project");
        assertFalse(libs.readable(Path.of("/home/u/.ssh/node_modules/id_rsa")));
        assertFalse(libs.readable(Path.of("/work/proj/.env")));
        assertFalse(libs.readable(Path.of("/work/proj/config/.env.local")));
        assertFalse(libs.readable(Path.of("/work/proj/node_modules/x/server.pem")), "a key by its name");
        assertFalse(libs.readable(Path.of("/work/proj/.git/config")));
        String uri = libs.uriOf(Path.of("/work/proj/node_modules/x/index.d.ts"));
        assertTrue(uri.startsWith(CollabLanguage.LIBRARY_SCHEME) && uri.endsWith("/index.d.ts"), uri);
        assertEquals(Path.of("/work/proj/node_modules/x/index.d.ts"), libs.fileOf(uri));
        assertNull(libs.fileOf(CollabLanguage.LIBRARY_SCHEME + "2/other"), "never handed out");
        assertNull(new CollabLanguage.Libraries().fileOf("jdt://contents/x"));
    }

    /**
     * COLLAB-3: a server steered at a file outside the share (a C {@code #include} of any path) does not hand it to
     * a guest: not a Git-ignored project file, not a credential store in a dependency folder, nothing in
     * {@code ~/.cache}.
     */
    @Test
    void aGuestCannotReadCredentialsOrIgnoredProjectFilesThroughALibrary() {
        CollabLanguage.Libraries libs = new CollabLanguage.Libraries();
        for (String no : List.of(
                "/work/proj/config/local.properties",
                "/work/proj/build/generated/A.java",
                "/work/proj/local_settings.py",
                "/home/u/.gradle/gradle.properties",
                "/home/u/.m2/settings.xml",
                "/home/u/.m2/settings-security.xml",
                "/home/u/.cargo/credentials.toml",
                "/home/u/.cargo/credentials",
                "/home/u/.cache/some-tool/token.py",
                "/work/proj/node_modules/.npmrc",
                "/work/proj/node_modules/x/package.json",
                "/home/u/.SSH/node_modules/x/a.js",
                "/home/u/.m2/repository/a/b/1.0/b-1.0-sources.jar")) {
            assertFalse(libs.readable(Path.of(no)), no);
        }
    }
}
