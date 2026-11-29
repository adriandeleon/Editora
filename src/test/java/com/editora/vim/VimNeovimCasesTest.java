package com.editora.vim;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Holds the engine to Neovim. {@code neovim-cases.json} lists text, keys and what Neovim 0.10 did with them, recorded
 * by {@code scripts/vim-cases/record.lua} (see that file). Neovim is not needed to run this: the answers are in the
 * file. A case Editora means to do differently carries {@code "differs"} (why) and {@code "editora"} (what it does).
 */
class VimNeovimCasesTest {

    static List<Map<String, String>> cases() throws IOException {
        try (InputStream in = VimNeovimCasesTest.class.getResourceAsStream("neovim-cases.json")) {
            assertNotNull(in, "neovim-cases.json is on the test class path");
            return new ObjectMapper().readValue(in, new TypeReference<>() {});
        }
    }

    @TestFactory
    Stream<DynamicTest> engineDoesWhatNeovimDoes() throws IOException {
        return cases().stream()
                .map(c -> DynamicTest.dynamicTest(
                        c.get("name") + "  [" + c.get("text").replace("\n", "⏎") + "]", () -> {
                            String expect = c.get("differs") != null ? c.get("editora") : c.get("expect");
                            assertNotNull(expect, "case recorded: run scripts/vim-cases/record.lua");
                            VimEngineTest.Run r = VimEngineTest.run(c.get("text"), c.get("keys"));
                            assertEquals(expect, r.host().marked(), c.get("keys"));
                            assertEquals(
                                    c.get("differs") != null && c.containsKey("editoraMode")
                                            ? c.get("editoraMode")
                                            : c.get("mode"),
                                    modeLetter(r.engine()),
                                    "mode after " + c.get("keys"));
                        }));
    }

    /** The engine's mode as {@code nvim_get_mode()} writes it. */
    static String modeLetter(VimEngine engine) {
        return switch (engine.mode()) {
            case NORMAL -> "n"; // Neovim drops a half-typed command when the keys run out; the engine waits for more
            case INSERT -> "i";
            case REPLACE -> "R";
            case VISUAL -> "v";
            case VISUAL_LINE -> "V";
            case VISUAL_BLOCK -> "\u0016";
            case COMMAND_LINE -> "c";
        };
    }
}
