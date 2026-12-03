package com.editora.ui;

import java.nio.file.Path;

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
        Path root = Path.of("/work/proj");
        CollabLanguage.Libraries libs = new CollabLanguage.Libraries(root);
        assertTrue(libs.readable(Path.of("/work/proj/node_modules/x/index.d.ts")));
        assertTrue(libs.readable(Path.of("/work/proj/build/generated/A.java")), "ignored under the project");
        assertTrue(libs.readable(Path.of("/home/u/.m2/repository/a/b/1.0/b-1.0-sources.jar")));
        assertTrue(libs.readable(Path.of("/usr/lib/python3/dist-packages/requests/api.py")));
        assertTrue(libs.readable(Path.of(System.getProperty("java.home"), "lib", "src.zip")));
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
        assertNull(new CollabLanguage.Libraries(null).fileOf("jdt://contents/x"));
    }
}
