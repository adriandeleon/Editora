package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** B5: what the agent writes reloads a page the HTML preview serves, while the Preview pane follows the chat. */
class AdeHtmlReloadsTest {

    private static TranscriptEvent.ToolCall call(String kind, String status, String path) {
        return new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                "c" + path, "Edit " + path, kind, status, List.of(new AcpJson.Location(path, null)), "", null));
    }

    @Test
    void finishedWritesAreToldAndWhatCameBeforeIsNot() {
        Path folder = Path.of("/work/site").toAbsolutePath();
        TranscriptModel chat = new TranscriptModel();
        chat.add(call("edit", "completed", "old.html")); // before the pane followed: not told again
        List<Path> told = new ArrayList<>();
        AdeHtmlReloads reloads = new AdeHtmlReloads(told::add);
        reloads.follow(chat, folder);
        assertEquals(List.of(), told, "the replay tells nothing");

        chat.add(call("edit", "in_progress", "index.html"));
        chat.add(call("read", "completed", "index.html"));
        assertEquals(List.of(), told, "a write not finished, and a read, change nothing");
        chat.add(call("edit", "completed", "index.html"));
        chat.add(call("delete", "completed", folder.resolve("css/a.css").toString()));
        assertEquals(List.of(folder.resolve("index.html"), folder.resolve("css/a.css")), told);

        reloads.follow(null, null);
        chat.add(call("move", "completed", "b.html"));
        assertEquals(2, told.size(), "followed no more: told nothing");
    }
}
