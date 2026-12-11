package com.editora.editor;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.editops.LineEndings;
import com.editora.editops.TextFingerprint;
import com.editora.logviewer.LogLevel;
import com.editora.logviewer.LogQuery;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The saved baseline keeps a length and a fingerprint, not a second copy of the document — and the buffer's
 * modified flag behaves exactly as it did when it held the text: an edit back to the saved text is clean. The
 * hashes run off the FX thread (PERF-01, Pauta 6.2.0); these tests run that work in place ({@link OffFx}'s seam),
 * except {@link #anUndoBackToTheSavedTextOfALargeDocumentIsHashedOffTheFxThread}, which runs it as the app does.
 */
@Tag("fx")
class EditorBufferBaselineFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @BeforeEach
    void hashInPlace() {
        OffFx.runnerForTest((name, task) -> task.run());
    }

    @AfterEach
    void restore() {
        OffFx.runnerForTest(null);
        BlockingSites.listenForTest(null);
    }

    /**
     * A few MiB, edited and settled (so the baseline is sealed), then undone back to the saved text: the FX thread
     * hashes nothing — the tab stays modified until the hash made off it lands, then is clean — and a different
     * text of the same length is never shown clean.
     */
    @Test
    void anUndoBackToTheSavedTextOfALargeDocumentIsHashedOffTheFxThread() throws Exception {
        OffFx.runnerForTest(null); // as the app runs it
        List<String> onFx = new CopyOnWriteArrayList<>();
        List<String> offFx = new CopyOnWriteArrayList<>();
        // The hash only: a window or buffer an earlier test left behind may enter sites of its own meanwhile.
        BlockingSites.listenForTest((site, thread) -> {
            if (site.equals(EditorBuffer.DIRTY_HASH_SITE)) {
                (Platform.isFxApplicationThread() ? onFx : offFx).add(site);
            }
        });
        String loaded = "0123456789abcdef\n".repeat(200_000); // 3.4 MB
        EditorBuffer[] holder = new EditorBuffer[1];
        runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            holder[0] = buffer;
            buffer.setInitialContent(loaded);
            buffer.getArea().insertText(0, "x");
            settle(buffer); // the fingerprint of the held text is worked out off FX, then the text let go
        });
        EditorBuffer buffer = holder[0];
        try {
            waitFor(() -> !buffer.baselineHoldsText());
            runOnFx(() -> {
                buffer.getArea().deleteText(0, 1); // back to the saved text: same length, sealed baseline
                assertTrue(buffer.isDirty(), "unknown until the hash lands: the cheap check's dirty, never clean");
            });
            waitFor(() -> !buffer.isDirty());
            long hashesBefore = hashes(offFx);
            runOnFx(() -> {
                buffer.getArea().replaceText(0, 1, "Z"); // same length, different text
                assertTrue(buffer.isDirty());
            });
            // the hash of the changed text has been made and has landed
            waitFor(() -> hashes(offFx) > hashesBefore && EditorFx.<Long>field(buffer, "hashingVersion") == -1L);
            runOnFx(() -> assertTrue(buffer.isDirty(), "a different text of the same length stays modified"));
            assertEquals(List.of(), onFx, "nothing hashed on the FX thread");
            assertTrue(offFx.contains(EditorBuffer.DIRTY_HASH_SITE), "hashed off it: " + offFx);
        } finally {
            runOnFx(buffer::dispose);
        }
    }

    private static void waitFor(BooleanSupplier onFxCondition) throws Exception {
        Await.until(
                EditorFx.check(() -> {
                    boolean[] met = {false};
                    runOnFx(() -> met[0] = onFxCondition.getAsBoolean());
                    return met[0];
                }),
                "the condition on the FX thread",
                Duration.ofSeconds(20));
    }

    private static long hashes(List<String> sites) {
        return sites.stream().filter(EditorBuffer.DIRTY_HASH_SITE::equals).count();
    }

    @Test
    void aDirtyBufferEditedBackToItsSavedTextIsCleanAgain() throws Exception {
        runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            try {
                buffer.setInitialContent("alpha\nbeta\n");
                assertFalse(buffer.isDirty());

                buffer.getArea().appendText("gamma");
                assertTrue(buffer.isDirty());
                buffer.getArea()
                        .deleteText(
                                buffer.getArea().getLength() - 5,
                                buffer.getArea().getLength());
                assertFalse(buffer.isDirty(), "a different-length edit undone by hand is clean");

                buffer.getArea().replaceText(0, 1, "A"); // same length: a clean buffer compares at once
                assertTrue(buffer.isDirty());
                buffer.getArea().replaceText(0, 1, "a"); // same length while dirty: compared when asked
                assertFalse(buffer.isDirty(), "a same-length edit back to the saved text is clean");
            } finally {
                buffer.dispose();
            }
        });
    }

    @Test
    void aCrlfFileComparesEqualToItsBaselineAfterAnEditAndItsUndo() throws Exception {
        runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            try {
                buffer.setInitialContent("one\r\ntwo\r\n");
                assertEquals(LineEndings.CRLF, buffer.getLineEnding());
                assertFalse(buffer.isDirty());

                buffer.getArea().insertText(0, "x");
                assertTrue(buffer.isDirty());
                buffer.getArea().getUndoManager().undo();
                assertFalse(buffer.isDirty(), "the baseline is kept in the area's own LF form");
                assertEquals(LineEndings.CRLF, buffer.getLineEnding());

                buffer.convertLineEndings(false);
                assertTrue(buffer.isDirty(), "a different line ending is an unsaved change");
                buffer.convertLineEndings(true);
                assertFalse(buffer.isDirty());
            } finally {
                buffer.dispose();
            }
        });
    }

    @Test
    void onceSettledDirtyTheBaselineHoldsAFingerprintNotTheText() throws Exception {
        runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            try {
                String loaded = "line\n".repeat(2000);
                buffer.setInitialContent(loaded);
                assertTrue(buffer.baselineHoldsText(), "while clean the baseline is the shared snapshot");

                buffer.getArea().appendText("tail");
                assertTrue(buffer.isDirty());
                settle(buffer); // what the 150 ms settled-edit milestone does
                assertFalse(buffer.baselineHoldsText(), "a dirty tab holds no second copy of its document");

                buffer.getArea().deleteText(loaded.length(), loaded.length() + 4);
                assertFalse(buffer.isDirty(), "compared by hash against the fingerprint");
                settle(buffer);
                assertFalse(buffer.baselineHoldsText(), "nothing brings the text back but a save or a load");

                buffer.getArea().appendText("more");
                buffer.markClean(); // a save
                assertTrue(buffer.baselineHoldsText(), "a save shares the snapshot again");
                assertFalse(buffer.isDirty());
            } finally {
                buffer.dispose();
            }
        });
    }

    @Test
    void aSaveAcknowledgedByVersionLengthAndFingerprintSharesTheSnapshotOnlyWhenUnchanged() throws Exception {
        runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            try {
                buffer.setInitialContent("saved text\n");
                buffer.getArea().appendText("edit");
                String content = buffer.getContent();
                long version = buffer.docVersion();
                String fingerprint = TextFingerprint.of(content);

                // Acknowledged with the document untouched since the capture: clean, snapshot shared.
                buffer.acknowledgeSavedContent(version, content.length(), fingerprint, buffer.getLineEnding());
                assertFalse(buffer.isDirty());
                assertTrue(buffer.baselineHoldsText());

                // Edited while the write was in flight: still dirty, and the baseline starts sealed.
                buffer.getArea().appendText("!");
                buffer.acknowledgeSavedContent(version, content.length(), fingerprint, buffer.getLineEnding());
                assertTrue(buffer.isDirty());
                assertFalse(buffer.baselineHoldsText());
                buffer.getArea().deleteText(content.length(), content.length() + 1);
                assertFalse(buffer.isDirty(), "back at what was saved: compared by hash");

                // A line-ending conversion chosen while the write was in flight is not on disk.
                buffer.acknowledgeSavedContent(version, content.length(), fingerprint, LineEndings.CRLF);
                assertTrue(buffer.isDirty());
                buffer.convertLineEndings(true);
                assertFalse(buffer.isDirty());
            } finally {
                buffer.dispose();
            }
        });
    }

    /**
     * A filtered log saves the whole log. Its save was acknowledged against a sealed baseline, so the tab showed
     * modified until a hash made off the FX thread landed, and a followed line appended before that dropped the
     * hash's answer (the document version had moved): the tab stayed modified for good. On a loaded CI runner
     * {@code FileRoundTripFxTest.savingAFilteredLogWritesTheWholeLog} failed that way. Here the off-thread work is
     * held, never run, so nothing but the acknowledgment itself can make the buffer clean.
     *
     * <p>Only this buffer's hashes are held. The runner is the whole JVM's: work another thread starts meanwhile (a
     * window or a server an earlier test class left behind) comes here too, and counting it failed the test with
     * "no hash was needed: 1" (or 2, or 3) on CI. So did a dirty hash asked for on the FX thread itself: a buffer an
     * earlier class never disposed ({@code AbbrevGhostFxTest}'s, typed into just before) reached its 150 ms
     * settled-edit milestone after the hold was set from the test thread and before this body ran, and sealing its
     * baseline asked for a hash. The hold is now set on the FX thread, inside the body, and lifted before the body
     * returns: no other FX work can run in between, and dirty hashes are only ever asked for on the FX thread.
     * That stray buffer's milestone is queued here on purpose, just ahead of the body; it runs as the app runs it.
     */
    @Test
    void aSavedFilteredLogIsCleanAtOnceAndAFollowedLineKeepsItClean() throws Exception {
        List<String> held = new CopyOnWriteArrayList<>();
        BiConsumer<String, Runnable> holdDirtyHashes = (name, task) -> {
            if (name.equals(EditorBuffer.DIRTY_HASH_SITE)) {
                held.add(name + " from " + Thread.currentThread().getName());
            } else {
                Thread.ofVirtual().name(name).start(task);
            }
        };
        EditorBuffer[] stray = new EditorBuffer[1];
        runOnFx(() -> {
            stray[0] = new EditorBuffer();
            stray[0].setInitialContent("left behind\n");
            stray[0].getArea().appendText("typed"); // dirty, its baseline still the loaded text
        });
        try {
            Platform.runLater(() -> settle(stray[0])); // its settled-edit milestone, due just as this test starts
            runOnFx(() -> {
                OffFx.runnerForTest(holdDirtyHashes);
                EditorBuffer buffer = new EditorBuffer();
                try {
                    String log = "2026-01-01 INFO started\n2026-01-01 ERROR failed\n2026-01-01 INFO stopped\n";
                    buffer.setInitialContent(log);
                    buffer.applyLogFilter(LogLevel.ERROR, LogQuery.NONE);
                    assertTrue(buffer.isLogFiltered());
                    String content = buffer.getContent();
                    assertEquals(log, content);

                    buffer.acknowledgeSavedContent(
                            buffer.docVersion(), content.length(), TextFingerprint.of(content), buffer.getLineEnding());
                    assertFalse(buffer.isDirty(), "the saved log is the buffer's text: clean without a hash");
                    assertTrue(buffer.baselineHoldsText());

                    buffer.appendLogText("2026-01-01 DEBUG ignored\n");
                    assertFalse(buffer.isDirty(), "followed text comes from the file itself");
                    // What a window an earlier test left behind does meanwhile, from a thread of its own: not
                    // this buffer's.
                    CountDownLatch elsewhere = new CountDownLatch(1);
                    try {
                        Thread.ofPlatform()
                                .start(() -> OffFx.start("another window's work", elsewhere::countDown))
                                .join();
                        assertTrue(elsewhere.await(30, TimeUnit.SECONDS), "other work runs as the app runs it");
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                    assertTrue(held.isEmpty(), "no hash was needed: " + held);
                } finally {
                    OffFx.runnerForTest((name, task) -> task.run());
                    buffer.dispose();
                }
            });
            runOnFx(() -> assertFalse(
                    stray[0].baselineHoldsText(), "the stray buffer's hash ran as the app runs it, not held"));
        } finally {
            runOnFx(() -> stray[0].dispose());
        }
    }

    private static void settle(EditorBuffer buffer) {
        try {
            Method seal = EditorBuffer.class.getDeclaredMethod("sealBaselineIfDirty");
            seal.setAccessible(true);
            seal.invoke(buffer);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void runOnFx(Runnable body) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS), "FX work did not finish");
        Throwable t = failure.get();
        if (t instanceof Error e) {
            throw e;
        }
        if (t != null) {
            throw new AssertionError(t);
        }
    }
}
