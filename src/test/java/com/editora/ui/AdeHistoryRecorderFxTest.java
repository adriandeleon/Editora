package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Local History for an agent's write to a file no window has open (docs/ade-sessions.md, "A chat with no IDE
 * window"): the copy is filed and saved before the write may go ahead, once for the same text, and never for an
 * encrypted file, with Local History off, or with nothing on disk yet.
 */
@Tag("fx")
class AdeHistoryRecorderFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private final AtomicInteger changed = new AtomicInteger();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private AdeHistoryRecorder recorder() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {});
        return new AdeHistoryRecorder(fx.shared, changed::incrementAndGet);
    }

    /** Records {@code content} for {@code file} on the FX thread; whether the write may go ahead. */
    private static boolean record(AdeHistoryRecorder recorder, Path file, @Nullable String content) throws Exception {
        CompletableFuture<Boolean> done = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> recorder.recordDurably(file, content, null, done::complete));
        return done.get(30, TimeUnit.SECONDS);
    }

    private List<HistoryRevision> kept(Path file) throws Exception {
        return FxTestSupport.callOnFx(
                () -> List.copyOf(fx.shared.historyBucket("").getOrDefault(PathKeys.normalizedKey(file), List.of())));
    }

    @Test
    void aCopyIsKeptOnceForTheSameText() throws Exception {
        AdeHistoryRecorder recorder = recorder();
        Path file = Files.writeString(dir.resolve("a.txt"), "old text\n");
        assertTrue(record(recorder, file, "old text\n"));
        assertEquals(1, kept(file).size());
        assertEquals(HistoryRevision.REASON_AGENT, kept(file).getFirst().reason());
        assertEquals(1, changed.get(), "the IDE windows hear of it");
        assertTrue(record(recorder, file, "old text\n"), "the same text again: nothing new to keep");
        assertEquals(1, kept(file).size());
        assertEquals("", recorder.bucketKey(null));
        assertEquals("", recorder.bucketKey(dir), "a folder that is no project files under the global bucket");
    }

    /**
     * The IDE windows hear of a copy before the write goes ahead: {@code done} ran first, so a caller woken by it (the
     * agent's write, or this test's thread) could still find them unaware (CI shard 4, "expected: <1> but was: <0>").
     */
    @Test
    void theIdeWindowsHearOfACopyBeforeTheWriteGoesAhead() throws Exception {
        AdeHistoryRecorder recorder = recorder();
        Path file = Files.writeString(dir.resolve("b.txt"), "before\n");
        CompletableFuture<Integer> heardWhenDone = new CompletableFuture<>();
        FxTestSupport.runOnFx(
                () -> recorder.recordDurably(file, "before\n", null, ok -> heardWhenDone.complete(changed.get())));
        assertEquals(1, heardWhenDone.get(30, TimeUnit.SECONDS), "told before done ran");
    }

    @Test
    void nothingIsKeptWhenThereIsNothingToKeepOrItMustNotBe() throws Exception {
        AdeHistoryRecorder recorder = recorder();
        Path fresh = dir.resolve("new.txt");
        assertTrue(record(recorder, fresh, null), "a new file: nothing to keep, the write goes ahead");

        Path armored = dir.resolve("secret.txt.gpg");
        assertTrue(record(recorder, armored, "-----BEGIN PGP MESSAGE-----\nhQEMA...\n-----END PGP MESSAGE-----\n"));
        Path binary = dir.resolve("secret.gpg");
        assertTrue(record(recorder, binary, "\u0001\u0002binary\u0000"));
        assertTrue(kept(armored).isEmpty() && kept(binary).isEmpty(), "an encrypted file's text never goes in");

        Path plain = Files.writeString(dir.resolve("notes.asc"), "plain words\n");
        assertTrue(record(recorder, plain, "plain words\n"));
        assertEquals(1, kept(plain).size(), "a .asc file that is plain text is kept like any other");

        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setLocalHistory(false));
        Path off = Files.writeString(dir.resolve("off.txt"), "x\n");
        assertTrue(record(recorder, off, "x\n"));
        assertTrue(kept(off).isEmpty(), "Local History off: nothing kept, the write goes ahead");
    }
}
