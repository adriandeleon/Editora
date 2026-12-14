package com.editora.ui;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a chat's agent is told of the run configurations the Run pane started (docs/ade-side-panes.md, "Run"): each run
 * of the chat's folder once per change of state, nothing for another folder or when nothing changed, each chat told on
 * its own, and an IDE window's run followed from its build to its program and its end.
 */
class AdeRunNotesTest {

    private static final Path APP = Path.of("/w/app");

    private static AdeRunNotes.Entry entry(String name, Path folder, AtomicReference<AdeRunNotes.State> state) {
        return new AdeRunNotes.Entry(name, "Spring Boot", folder, "in the IDE window on " + folder, state::get);
    }

    @Test
    void eachChatInTheFolderIsToldOncePerChange() {
        AdeRunNotes notes = new AdeRunNotes();
        assertNull(notes.noteFor("a", APP), "nothing started: no note");
        AtomicReference<AdeRunNotes.State> demo = new AtomicReference<>(AdeRunNotes.State.running(42));
        AtomicReference<AdeRunNotes.State> other = new AtomicReference<>(AdeRunNotes.State.running(7));
        notes.started(entry("demo", APP, demo));
        notes.started(entry("elsewhere", Path.of("/w/other"), other));

        AdeRunNotes.Entry e = notes.entries().getFirst();
        String running = tr("ade.runNotes.running", "demo", "Spring Boot", e.where(), 42L);
        assertEquals(tr("ade.runNotes.heading") + "\n" + running, notes.noteFor("a", APP));
        assertTrue(running.contains("42") && running.contains(APP.toString()), running); // \w\app on Windows
        assertNull(notes.noteFor("a", APP), "said once");
        assertEquals(tr("ade.runNotes.heading") + "\n" + running, notes.noteFor("b", APP), "each chat on its own");
        assertNull(notes.noteFor("a", null), "a private chat has no folder");

        demo.set(AdeRunNotes.State.ended(143));
        assertEquals(
                tr("ade.runNotes.heading") + "\n" + tr("ade.runNotes.endedCode", "demo", "Spring Boot", 143),
                notes.noteFor("a", APP),
                "its end is a change: said with its exit code");
        assertNull(notes.noteFor("a", APP));
        assertEquals(
                tr("ade.runNotes.ended", "x", "Spring Boot"),
                AdeRunNotes.line(entry("x", APP, demo), AdeRunNotes.State.ended(null)),
                "no exit code known: just that it stopped");
    }

    @Test
    void theOldestEndedRunsGoPastTheLimit() {
        AdeRunNotes notes = new AdeRunNotes();
        AtomicReference<AdeRunNotes.State> alive = new AtomicReference<>(AdeRunNotes.State.running(1));
        AtomicReference<AdeRunNotes.State> ended = new AtomicReference<>(AdeRunNotes.State.ended(0));
        notes.started(entry("keep", APP, alive));
        for (int i = 0; i < AdeRunNotes.KEEP; i++) {
            notes.started(entry("old" + i, APP, ended));
        }
        assertEquals(AdeRunNotes.KEEP, notes.entries().size());
        assertEquals("keep", notes.entries().getFirst().name(), "a running one stays; the oldest ended went");
    }

    @Test
    void anIdeRunIsFollowedFromItsBuildToItsProgramAndItsEnd() {
        AtomicReference<@Nullable Process> program = new AtomicReference<>();
        AtomicBoolean busy = new AtomicBoolean();
        AtomicBoolean gone = new AtomicBoolean();
        AtomicLong now = new AtomicLong(1_000);
        var state = AdeRunNotes.ofIdeRun(program::get, () -> false, busy::get, gone::get, now::get, 500);

        assertEquals(AdeRunNotes.Phase.STARTING, state.get().phase(), "just asked: the save runs first");
        now.set(2_000);
        assertEquals(AdeRunNotes.Phase.ENDED, state.get().phase(), "never busy past the grace: it did not start");
        busy.set(true);
        assertEquals(AdeRunNotes.Phase.STARTING, state.get().phase(), "its build runs");

        FakeProcess p = new FakeProcess(99);
        program.set(p);
        assertEquals(AdeRunNotes.State.running(99), state.get(), "its program runs");
        busy.set(false);
        assertEquals(AdeRunNotes.State.running(99), state.get(), "still the same program");
        p.exit = 1;
        program.set(null);
        assertEquals(AdeRunNotes.State.ended(1), state.get(), "its program ended, with its exit code");
        program.set(new FakeProcess(100));
        assertEquals(AdeRunNotes.Phase.ENDED, state.get().phase(), "another program is another run");

        FakeProcess own = new FakeProcess(5);
        var ade = AdeRunNotes.ofProcess(own);
        assertEquals(AdeRunNotes.State.running(5), ade.get());
        own.exit = 0;
        assertEquals(AdeRunNotes.State.ended(0), ade.get(), "a run the ADE started: its process");

        var closed = AdeRunNotes.ofIdeRun(program::get, () -> false, () -> true, () -> true, now::get, 500);
        assertEquals(AdeRunNotes.Phase.ENDED, closed.get().phase(), "its window closed");

        // A configuration that runs in a Terminal tab: running while the tab runs it, with no process id to name.
        AtomicBoolean inTerminal = new AtomicBoolean();
        var tab = AdeRunNotes.ofIdeRun(() -> null, inTerminal::get, () -> true, () -> false, now::get, 500);
        assertEquals(AdeRunNotes.Phase.STARTING, tab.get().phase());
        inTerminal.set(true);
        assertEquals(AdeRunNotes.State.running(0), tab.get());
        AtomicReference<AdeRunNotes.State> s = new AtomicReference<>(tab.get());
        String line = AdeRunNotes.line(entry("t", APP, s), s.get());
        assertEquals(tr("ade.runNotes.runningNoPid", "t", "Spring Boot", "in the IDE window on " + APP), line);
        inTerminal.set(false);
        assertEquals(AdeRunNotes.State.ended(null), tab.get(), "the tab's program ended");
    }

    /** A process that runs until its exit code is set. */
    private static final class FakeProcess extends Process {
        private final long pid;

        @Nullable
        Integer exit;

        FakeProcess(long pid) {
            this.pid = pid;
        }

        @Override
        public long pid() {
            return pid;
        }

        @Override
        public boolean isAlive() {
            return exit == null;
        }

        @Override
        public int exitValue() {
            Integer e = exit;
            if (e == null) {
                throw new IllegalThreadStateException("running");
            }
            return e;
        }

        @Override
        public int waitFor() {
            return exitValue();
        }

        @Override
        public void destroy() {
            exit = 143;
        }

        @Override
        public java.io.OutputStream getOutputStream() {
            return java.io.OutputStream.nullOutputStream();
        }

        @Override
        public java.io.InputStream getInputStream() {
            return java.io.InputStream.nullInputStream();
        }

        @Override
        public java.io.InputStream getErrorStream() {
            return java.io.InputStream.nullInputStream();
        }
    }
}
