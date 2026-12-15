package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.git.GitService;
import com.editora.project.ProjectServices;
import com.editora.project.TestRunTracker;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

/**
 * Untested changes for the session the panes show (T2 of docs/ade-ide-tools.md), read once for the Run pane's section,
 * the Diff pane's gutter and the Run rail badge, which each listen while they are live. With no listener it is attached
 * to no transcript, watches no test run and reads nothing. With one, it reads the session's change ({@link
 * AdeUntestedChanges}) when it starts listening, when the session shown changes, when a turn ends, when the folder's
 * test run ends and when the branch moved: one reading at a time, a request during one making one more after it, and a
 * reading of a session no longer shown dropped. Git is asked on the FX thread; the reports are read on {@code io}. FX
 * thread.
 */
final class AdeUntestedWatch implements TranscriptView {

    private final AdeLeftBehind.@Nullable Reader reader;
    private final AdePaneHost host;
    private final Executor io;
    private final List<Consumer<AdeUntestedChanges.@Nullable Result>> listeners = new CopyOnWriteArrayList<>();

    private AdePane.@Nullable Context chat;
    private @Nullable TranscriptModel attached;
    private AdeUntestedChanges.@Nullable Result result;

    /** The reading waited for: a result of an older one (another session) is dropped. */
    private long generation;

    private boolean reading;
    /** A reading was asked for while one ran: it follows that one. */
    private boolean again;

    private boolean replaying;
    private @Nullable ProjectServices services;
    private @Nullable Runnable unwatchTests;
    /** Whether the folder's tests ran when last heard: their end reads again. */
    private boolean testsRunning;

    private final AtomicBoolean testsQueued = new AtomicBoolean();

    /** How many readings started (tests). */
    private int reads;

    /**
     * A watch reading the folders' changes through {@code reader} (the window's Git; null: never reads, a host with
     * none, so it follows no transcript and no test run either) and their reports on {@code host}'s
     * {@link AdePaneHost#io}.
     */
    AdeUntestedWatch(AdeLeftBehind.@Nullable Reader reader, AdePaneHost host) {
        this.reader = reader;
        this.host = host;
        this.io = host.io();
    }

    /**
     * Hears each reading of the session shown ({@code null}: none, or another session that has none yet), at once with
     * the one in hand, and reads again. The returned runnable stops listening; the last listener gone, the watch lets
     * go of the transcript and the folder's test runs.
     */
    Runnable listen(Consumer<AdeUntestedChanges.@Nullable Result> listener) {
        listeners.add(listener);
        if (listeners.size() == 1) {
            attach();
        }
        listener.accept(result);
        read();
        return () -> {
            if (listeners.remove(listener) && listeners.isEmpty()) {
                detach();
            }
        };
    }

    /** The last reading of the session shown, or null (tests, and a pane that starts listening). */
    AdeUntestedChanges.@Nullable Result result() {
        return result;
    }

    /** Follows {@code next} (null: none): the old session's reading goes, and the new one is read when listened to. */
    void follow(AdePane.@Nullable Context next) {
        AdePane.Context was = chat;
        if (Objects.equals(next, was)) {
            return;
        }
        if (was != null
                && next != null
                && was.transcript() == next.transcript()
                && Objects.equals(was.folder(), next.folder())
                && was.preview() == next.preview()) {
            // The same session with its record changed (a title, a mark): its reading stands, unless what it is
            // read against moved (its branch got a base).
            boolean moved = !Objects.equals(base(was), base(next));
            chat = next;
            if (moved) {
                read();
            }
            return;
        }
        boolean live = !listeners.isEmpty();
        if (live) {
            detach();
        }
        chat = next;
        generation++;
        reading = false;
        again = false;
        if (result != null) {
            result = null;
            tell();
        }
        if (live) {
            attach();
            read();
        }
    }

    /** The session's branch moved with no turn (a squash from its header): read again when listened to. */
    void branchChanged() {
        read();
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (!replaying && event instanceof TranscriptEvent.Busy busy && !busy.busy()) {
            watchTests(); // the agent's tools may have started the folder's services in the turn
            read();
        }
    }

    private void attach() {
        AdePane.Context c = chat;
        // No Git to read with: nothing would ever be read, so nothing needs following.
        TranscriptModel model = c == null || reader == null ? null : c.transcript();
        attached = model;
        if (model != null) {
            replaying = true;
            try {
                model.attach(this);
            } finally {
                replaying = false;
            }
        }
        watchTests();
    }

    private void detach() {
        TranscriptModel model = attached;
        attached = null;
        if (model != null) {
            model.detach(this);
        }
        unwatchTests();
    }

    /** Watches the folder's test runs when its services are live already (an agent's run_tests, the Run pane). */
    private void watchTests() {
        AdePane.Context c = chat;
        Path folder = c == null || reader == null ? null : c.folder();
        ProjectServices live = folder == null || listeners.isEmpty() ? null : host.liveServices(folder);
        if (live == null || live == services) {
            return;
        }
        unwatchTests();
        services = live;
        testsRunning = running(live);
        unwatchTests = live.watchTests(this::testsChanged);
    }

    private void unwatchTests() {
        Runnable stop = unwatchTests;
        unwatchTests = null;
        services = null;
        if (stop != null) {
            stop.run();
        }
    }

    /** The folder's test runs changed (any thread): a run that ended reads again, once per pulse. */
    private void testsChanged() {
        if (!testsQueued.compareAndSet(false, true)) {
            return;
        }
        Platform.runLater(() -> {
            testsQueued.set(false);
            ProjectServices s = services;
            if (s == null) {
                return;
            }
            boolean now = running(s);
            boolean ended = testsRunning && !now;
            testsRunning = now;
            if (ended) {
                read(); // a run with coverage may have written a new report
            }
        });
    }

    private static boolean running(ProjectServices s) {
        TestRunTracker runs = s.testsIfBuilt();
        Boolean running = runs == null ? null : runs.read(r -> r.isRunning());
        return running != null && running;
    }

    /** Starts a reading of the session shown, or has one follow the one under way; nothing with no listener. */
    private void read() {
        AdePane.Context c = chat;
        Path folder = c == null ? null : c.folder();
        AdeLeftBehind.Reader r = reader;
        if (listeners.isEmpty() || folder == null || r == null || (c != null && c.preview())) {
            return;
        }
        if (reading) {
            again = true;
            return;
        }
        GitService.ChangesBase base = base(c);
        long gen = ++generation;
        reading = true;
        reads++;
        r.changes(folder, base, diff -> handOff(gen, folder, diff));
    }

    /** Reads the reports for {@code diff} on {@code io}; a window whose executor is shut down reads nothing. */
    private void handOff(long gen, Path folder, com.editora.git.GitChanges.Result diff) {
        try {
            io.execute(() -> {
                AdeUntestedChanges.Result read;
                try {
                    read = AdeUntestedChanges.read(folder, diff);
                } catch (RuntimeException e) {
                    read = AdeUntestedChanges.Result.none(folder);
                }
                AdeUntestedChanges.Result done = read;
                Platform.runLater(() -> landed(gen, done));
            });
        } catch (RejectedExecutionException closed) {
            // The window is closing and its executor is shut down: Git answered late, and nothing more is read.
            if (gen == generation) {
                reading = false;
                again = false;
            }
        }
    }

    /** What {@code c}'s change is read against: Left behind's ({@link AdeLeftBehind#baseOf}); HEAD with no record. */
    private static GitService.ChangesBase base(AdePane.@Nullable Context c) {
        SessionRecord record = c == null ? null : c.record();
        return record == null ? GitService.ChangesBase.HEAD : AdeLeftBehind.baseOf(record);
    }

    private void landed(long gen, AdeUntestedChanges.Result read) {
        if (gen != generation) {
            return; // the session shown changed since: its own reading follows
        }
        reading = false;
        if (!read.equals(result)) {
            result = read;
            tell();
        }
        if (again) {
            again = false;
            read();
        }
    }

    private void tell() {
        AdeUntestedChanges.Result now = result;
        for (Consumer<AdeUntestedChanges.@Nullable Result> l : listeners) {
            l.accept(now);
        }
    }

    /** How many readings started (tests). */
    int reads() {
        return reads;
    }

    /** Whether anything listens (tests: a hidden pane does not). */
    boolean live() {
        return !listeners.isEmpty();
    }
}
