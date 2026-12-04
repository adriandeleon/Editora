package com.editora.vfs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * One remote path read from several threads at once, as the editor does: a file's load reads its attributes while
 * the tab's own looks (writable? needs the administrator?) read them too, on other threads, through the same
 * {@link Path}. Apache MINA's SFTP path counts its attribute-cache scopes in a plain field, so two threads reading
 * one path's attributes together could lose a count; the next read then threw {@code IllegalStateException:
 * SftpPathImpl.cacheAttributes(boolean) not properly nested}, and the file failed to open ("Failed to open:
 * SftpPathImpl.cacheAttributes(boolean) not properly nested", the GitRemoteWindowFxTest flake).
 */
@Tag("fx")
class SftpPathSharedAcrossThreadsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage(); // the fixture's connection hands its result back on the FX thread
    }

    private static final int THREADS = 8;
    private static final int READS = 400;

    @Test
    void attributesOfOnePathReadOnManyThreadsAtOnceAllArrive(@TempDir Path dir) throws Exception {
        try (EmbeddedSftpFixture sftp = EmbeddedSftpFixture.start(dir)) {
            Files.writeString(sftp.serverPath("a.txt"), "one\n");
            Path shared = sftp.remotePath("a.txt");
            ExecutorService pool = Executors.newFixedThreadPool(THREADS);
            try {
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Long>> reads = new ArrayList<>();
                for (int t = 0; t < THREADS; t++) {
                    reads.add(pool.submit(() -> {
                        go.await();
                        long size = 0;
                        for (int i = 0; i < READS; i++) {
                            size = Files.readAttributes(shared, BasicFileAttributes.class)
                                    .size();
                        }
                        return size;
                    }));
                }
                go.countDown();
                for (Future<Long> read : reads) {
                    assertEquals(4L, read.get(2, TimeUnit.MINUTES), "every read sees the file");
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
