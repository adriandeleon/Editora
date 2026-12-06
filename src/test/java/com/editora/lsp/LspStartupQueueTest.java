package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.FileOperationFilter;
import org.eclipse.lsp4j.FileOperationOptions;
import org.eclipse.lsp4j.FileOperationPattern;
import org.eclipse.lsp4j.FileOperationsServerCapabilities;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceServerCapabilities;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What a session queues while its server is still in its handshake: changes collapse without passing a request
 * queued after them (S10), and file events are held, not dropped (S12).
 */
class LspStartupQueueTest {

    private static final String A = "file:///p/A.java";
    private static final String B = "file:///p/B.java";

    private static LanguageServerSession session() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        return new LanguageServerSession(spec, Path.of("/p"), d -> {}, (type, message) -> {});
    }

    @Test
    void aQueuedChangeIsNotMovedPastARequestQueuedAfterIt() {
        LanguageServerSession s = session();
        var fake = new FakeLanguageServer();
        var changesWhenAsked = new AtomicInteger(-1);
        fake.executeCommandHandler = params -> {
            changesWhenAsked.set(fake.changed.size());
            return null;
        };
        s.didOpen(A, "java", "class A {}");
        s.didChange(A, "class A { int one; }");
        s.executeCommand("java.organize", List.of()); // asked about the text with `one`
        s.didChange(A, "class A { int one; int two; }");

        s.attachForTest(fake, new ServerCapabilities()); // the handshake ends: the queue goes out

        assertEquals(1, changesWhenAsked.get(), "the change the command was asked after reached the server first");
        assertEquals(2, fake.changed.size(), "the change after it is not merged into the one before");
    }

    @Test
    void changesOfOtherDocumentsStillCollapse() {
        LanguageServerSession s = session();
        var fake = new FakeLanguageServer();
        s.didOpen(A, "java", "class A {}");
        s.didOpen(B, "java", "class B {}");
        s.didChange(A, "class A { int a1; }");
        s.didChange(B, "class B { int b1; }");
        s.didChange(A, "class A { int a1; int a2; }"); // replaces A's queued change: only the latest is worth keeping

        s.attachForTest(fake, new ServerCapabilities());

        assertEquals(2, fake.changed.size(), "one change per document");
    }

    @Test
    void fileEventsHeardDuringTheHandshakeReachTheServer() {
        LanguageServerSession s = session();
        var fake = new FakeLanguageServer();
        s.didChangeWatchedFiles(List.of(new FileEvent("file:///p/pom.xml", FileChangeType.Changed)));
        s.didRenameFile(Path.of("/p/Old.java"), Path.of("/p/New.java"));
        s.didDeleteFile(Path.of("/p/Gone.java"));

        var java = new FileOperationOptions(List.of(new FileOperationFilter(new FileOperationPattern("**/*.java"))));
        var ops = new FileOperationsServerCapabilities();
        ops.setDidRename(java);
        ops.setDidDelete(java);
        var workspace = new WorkspaceServerCapabilities();
        workspace.setFileOperations(ops);
        var caps = new ServerCapabilities();
        caps.setWorkspace(workspace);
        s.attachForTest(fake, caps);

        assertEquals(1, fake.watchedFiles.size(), "held, not dropped (S12)");
        assertEquals(1, fake.renamedFiles.size());
        assertEquals(1, fake.deletedFiles.size());
    }
}
