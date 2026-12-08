package com.editora.lsp;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The Spring Boot server's live notes ({@code sts/highlight}), as it sent them for a running app. */
class SpringBootLensesTest {

    /** A push as the Spring Boot server sent it for the demo app it was connected to. */
    static final String PUSH = """
            {"doc": {"version": 2, "uri": "file:///work/demo/src/main/java/com/example/demo/DemoApplication.java"},
             "codeLenses": [
               {"range": {"start": {"line": 9, "character": 0}, "end": {"line": 9, "character": 22}}},
               {"range": {"start": {"line": 16, "character": 0}, "end": {"line": 16, "character": 8}},
                "command": {"title": "→ HelloController", "command": "sts.showHoverAtPosition",
                            "arguments": [{"line": 16, "character": 0}]}, "data": "→ HelloController"},
               {"range": {"start": {"line": 24, "character": 0}, "end": {"line": 24, "character": 15}},
                "command": {"title": "← GreetingService", "command": "sts.showHoverAtPosition",
                            "arguments": [{"line": 24, "character": 0}]}},
               {"range": {"start": {"line": 30, "character": 4}, "end": {"line": 30, "character": 25}},
                "command": {"title": "http://127.0.0.1:18091/hello", "command": "vscode-spring-boot.open.url",
                            "arguments": ["http://127.0.0.1:18091/hello"]}},
               {"range": {"start": {"line": 40, "character": 0}, "end": {"line": 40, "character": 1}},
                "command": {"title": "Upgrade", "command": "sts/upgrade/spring-boot-patch", "arguments": []}},
               {"range": {"start": {"line": 41, "character": 0}, "end": {"line": 41, "character": 1}},
                "command": {"title": "file", "command": "vscode-spring-boot.open.url", "arguments": ["file:///etc"]}}
             ]}""";

    @Test
    void aRunningAppsNotesAreItsWiringAndItsUrls() {
        SpringBootLenses.Highlight h =
                SpringBootLenses.parse(JsonParser.parseString(PUSH).getAsJsonObject());
        assertEquals("file:///work/demo/src/main/java/com/example/demo/DemoApplication.java", h.uri());
        assertEquals(2, h.version(), "the version of the text the notes are for");
        assertEquals(
                List.of(
                        new SpringBootLenses.Lens(16, 0, "→ HelloController", SpringBootLenses.Action.HOVER, null),
                        new SpringBootLenses.Lens(24, 0, "← GreetingService", SpringBootLenses.Action.HOVER, null),
                        new SpringBootLenses.Lens(
                                30,
                                4,
                                "http://127.0.0.1:18091/hello",
                                SpringBootLenses.Action.OPEN_URL,
                                "http://127.0.0.1:18091/hello")),
                h.lenses(),
                "a note with no command, one Editora does not carry out, and a URL that is not http(s) are left out");
    }

    @Test
    void anEmptyPushTakesTheNotesAwayAndOneWithNoDocumentIsNothing() {
        var empty = JsonParser.parseString("{\"doc\":{\"uri\":\"file:///a/A.java\"},\"codeLenses\":[]}");
        assertEquals(List.of(), SpringBootLenses.parse(empty.getAsJsonObject()).lenses());
        assertNull(SpringBootLenses.parse(new JsonObject()));
        assertNull(SpringBootLenses.parse(null));
    }
}
