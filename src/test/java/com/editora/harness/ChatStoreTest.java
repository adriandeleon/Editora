package com.editora.harness;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatStoreTest {

    @TempDir
    Path dir;

    private static ChatRequests.Message user(String text) {
        return new ChatRequests.Message("user", text);
    }

    private static ChatRequests.Message calls(String... ids) {
        return ChatRequests.Message.assistant(
                "",
                java.util.Arrays.stream(ids)
                        .map(id -> new ChatRequests.ToolCall(id, "read_file", "{\"path\":\"A.java\"}"))
                        .toList(),
                null);
    }

    private static ChatRequests.Message result(String id, String text) {
        return ChatRequests.Message.toolResult(id, text);
    }

    private static ChatStore.Saved chat(String id, List<ChatRequests.Message> history) {
        return new ChatStore.Saved(id, "/p", "deepseek-chat", "ask", "Fix it", 0.12, true, history);
    }

    @Test
    void aChatRoundTrips() throws Exception {
        ChatStore store = new ChatStore(dir);
        List<ChatRequests.Message> history = List.of(
                user("Fix it"),
                calls("c1"),
                result("c1", "class A {}"),
                ChatRequests.Message.assistant("Done.", List.of(), null));
        store.save(chat("abc-1", history));
        ChatStore.Saved back = store.load("abc-1");
        assertNotNull(back);
        assertEquals(chat("abc-1", history), back);
    }

    @Test
    void reasoningIsNeverKept() throws Exception {
        ChatStore store = new ChatStore(dir);
        store.save(chat("r", List.of(user("q"), ChatRequests.Message.assistant("a", List.of(), "secret thoughts"))));
        assertFalse(Files.readString(dir.resolve("r.json")).contains("secret thoughts"));
    }

    @Test
    void anIdThatIsAPathIsRefused() {
        ChatStore store = new ChatStore(dir);
        assertThrows(java.io.IOException.class, () -> store.save(chat("../evil", List.of())));
        assertNull(store.load("../evil"));
        assertNull(store.load("missing"));
    }

    @Test
    void aCallWithNoRecordedResultIsAnsweredInterruptedNotRunAgain() {
        List<ChatRequests.Message> repaired = ChatStore.repair(
                List.of(user("go"), calls("c1", "c2"), result("c1", "ok"), result("stray", "no call asked for this")));
        assertEquals(4, repaired.size(), repaired.toString());
        assertEquals("c1", repaired.get(2).toolCallId());
        assertEquals("c2", repaired.get(3).toolCallId());
        assertEquals(ChatStore.INTERRUPTED, repaired.get(3).content());
    }

    @Test
    void aWholeHistoryIsLeftAsItIs() {
        List<ChatRequests.Message> h = List.of(user("go"), calls("c1"), result("c1", "ok"), user("next"));
        assertEquals(h, ChatStore.repair(h));
    }

    @Test
    void onlyTheNewestChatsAreKept() throws Exception {
        ChatStore store = new ChatStore(dir);
        for (int i = 0; i < ChatStore.MAX_CHATS + 3; i++) {
            store.save(chat("c" + i, List.of(user("q" + i))));
            Files.setLastModifiedTime(
                    dir.resolve("c" + i + ".json"),
                    java.nio.file.attribute.FileTime.fromMillis(1_000_000L + i * 1000L));
        }
        store.save(chat("last", List.of(user("q"))));
        try (var files = Files.list(dir)) {
            assertEquals(ChatStore.MAX_CHATS, files.count());
        }
        assertNull(store.load("c0"), "the oldest went first");
        assertNotNull(store.load("last"));
    }

    @Test
    void aSavedChatIsReadableByItsOwnerAlone() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        new ChatStore(dir).save(chat("p", List.of(user("q"))));
        assertEquals(
                PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(dir.resolve("p.json")));
    }

    @Test
    void theChatsFolderIsTheOwnersAloneNewOrOld() throws Exception { // AGENT-11
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path fresh = dir.resolve("fresh").resolve(ChatStore.FOLDER);
        new ChatStore(fresh).save(chat("p", List.of(user("q"))));
        assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(fresh));

        Path old = Files.createDirectories(dir.resolve("old"));
        Files.setPosixFilePermissions(old, PosixFilePermissions.fromString("rwxr-xr-x"));
        Path leftover = Files.writeString(old.resolve("p.json.tmp"), "{}");
        Files.setPosixFilePermissions(leftover, PosixFilePermissions.fromString("rw-r--r--"));
        new ChatStore(old).save(chat("p", List.of(user("q"))));
        assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(old));
        assertEquals(
                PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(old.resolve("p.json")));
    }

    @Test
    void aDeletedChatIsNotSavedBackByItsStoppingTurn() throws Exception { // AGENT-10
        ChatStore store = new ChatStore(dir);
        store.save(chat("gone-1", List.of(user("q"))));
        new ChatStore(dir).delete("gone-1"); // the Chats list deletes through a store of its own
        store.save(chat("gone-1", List.of(user("q"), ChatRequests.Message.assistant("Stopped.", List.of(), null))));
        assertFalse(Files.exists(dir.resolve("gone-1.json")), "the deleted chat came back");
        assertNull(store.load("gone-1"));
        store.save(chat("other-1", List.of(user("q"))));
        assertNotNull(store.load("other-1"), "other chats still save");
    }

    @Test
    void aFileFromANewerEditoraIsNotRead() throws Exception {
        Files.writeString(dir.resolve("n.json"), "{\"version\":99,\"id\":\"n\",\"history\":[]}");
        assertNull(new ChatStore(dir).load("n"));
        assertTrue(ChatStore.validId("0f8fad5b-d9cb-469f-a165-70867728950e"));
    }
}
