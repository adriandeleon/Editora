package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.i18n.Messages;
import com.editora.lsp.NodeTypesHint;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The "no Node.js types" hint takes the place of the server's ready line, where it can be read: posted while the
 * file opened, "Opened …" and "Loaded and ready" replaced it at once.
 */
class NodeTypesNoticeTest {

    @BeforeAll
    static void english() {
        Messages.init("en");
    }

    @Test
    void theHintWaitsForTheServersReadyLineOncePerFolder(@TempDir Path dir) throws Exception {
        Path a = Files.writeString(dir.resolve("a.js"), "const fs = require('fs');\n");
        Path b = Files.writeString(dir.resolve("b.js"), "const os = require('os');\n");
        NodeTypesNotice notice = new NodeTypesNotice();
        List<Path> looked = new ArrayList<>();
        notice.typesLook = (file, then) -> {
            looked.add(file);
            then.accept(NodeTypesHint.hasNodeTypes(file));
        };
        List<String> said = new ArrayList<>();
        notice.opened("javascript", Files.readString(a), a, dir, false, () -> false, said::add);
        notice.opened("javascript", Files.readString(b), b, dir, false, () -> false, said::add);
        assertEquals(List.of(a), looked, "looked at once per folder");
        assertTrue(said.isEmpty(), "nothing said while the file opens");
        String atReady = notice.atReady(dir, "typescript-language-server: Loaded and ready");
        assertTrue(atReady.startsWith("No types for Node.js APIs"), atReady);
        assertEquals("ready", notice.atReady(dir, "ready"), "said once");
    }

    @Test
    void typesFoundByTheLookSayNothing(@TempDir Path dir) throws Exception {
        Path a = Files.writeString(dir.resolve("a.js"), "const fs = require('fs');\n");
        NodeTypesNotice notice = new NodeTypesNotice();
        notice.typesLook = (file, then) -> then.accept(true); // installed, as a failed look answers too
        List<String> said = new ArrayList<>();
        notice.opened("javascript", Files.readString(a), a, dir, false, () -> true, said::add);
        assertTrue(said.isEmpty());
        assertEquals("ready", notice.atReady(dir, "ready"), "nothing waits for the ready line");
    }

    @Test
    void onlyJavascriptThatUsesNodeWithoutTypesAndWithoutTypeAcquisition(@TempDir Path dir) throws Exception {
        Path a = Files.writeString(dir.resolve("a.js"), "console.log(process.argv);\n");
        assertTrue(NodeTypesNotice.wanted("javascript", Files.readString(a), a, false));
        assertFalse(NodeTypesNotice.wanted("javascript", Files.readString(a), a, true), "acquisition on");
        assertFalse(NodeTypesNotice.wanted("typescript", Files.readString(a), a, false), "TS says it itself");
        assertFalse(NodeTypesNotice.wanted("javascript", "console.log(1);\n", a, false), "no Node.js use");
        Files.createDirectories(dir.resolve("node_modules/@types/node"));
        Files.writeString(dir.resolve("node_modules/@types/node/package.json"), "{}");
        assertFalse(NodeTypesNotice.wanted("javascript", Files.readString(a), a, false), "types installed");
    }

    @Test
    void anIgnoredFolderTypescriptIsSaidOnceAtReady(@TempDir Path dir) {
        NodeTypesNotice notice = new NodeTypesNotice();
        notice.folderTypeScriptIgnored(dir, "4.9.5", "5.9.3");
        notice.folderTypeScriptIgnored(dir, "4.9.5", "5.9.3");
        String said = notice.atReady(dir, "ready");
        assertTrue(said.contains("4.9.5") && said.contains("5.9.3") && said.contains("Trust"), said);
        assertEquals("ready", notice.atReady(dir, "ready"));
    }
}
