package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.editor.EditorBuffer;
import com.editora.github.GitHubService;

/** Shared plumbing of the stash / blame / patch feature tests: a window with Git on, in a real repository. */
final class GitFeatureFx {

    final FxWindowFixture fx;
    final GitCoordinator git;
    final EditorArea area;

    private GitFeatureFx(FxWindowFixture fx, GitCoordinator git, EditorArea area) {
        this.fx = fx;
        this.git = git;
        this.area = area;
    }

    /** A window with Git (and blame) enabled. */
    static GitFeatureFx create(AsyncTestScope async) throws Exception {
        FxWindowFixture fx = async.own(FxWindowFixture.create());
        fx.shared.getSettings().setGitSupport(true);
        fx.shared.getSettings().setGitBlameInline(true);
        GitCoordinator git = FxTestSupport.field(fx.controller, "git");
        EditorArea area = FxTestSupport.field(fx.controller, "editorArea");
        FxTestSupport.runOnFx(git::applySupport);
        return new GitFeatureFx(fx, git, area);
    }

    /** The same plumbing over a window the test configured and owns itself. */
    static GitFeatureFx attach(FxWindowFixture fx) {
        return new GitFeatureFx(
                fx, FxTestSupport.field(fx.controller, "git"), FxTestSupport.field(fx.controller, "editorArea"));
    }

    /** Opens {@code file} as the active tab and waits until its repository is the active one. */
    EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        await("the tab of " + file.getFileName(), () -> active() != null && file.equals(active().getPath()));
        EditorBuffer buffer = FxTestSupport.callOnFx(this::active);
        FxTestSupport.runOnFx(git::refresh);
        await("the repository of " + file.getFileName(), () -> git.repoRoot() != null);
        return buffer;
    }

    /** The active tab's buffer, or {@code null} when the active tab is not an editor. Call on the FX thread. */
    EditorBuffer active() {
        Tab tab = area.selectedTab();
        return tab != null && tab.getUserData() instanceof EditorBuffer b ? b : null;
    }

    Object activeContent() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Tab tab = area.selectedTab();
            return tab == null ? null : tab.getUserData();
        });
    }

    /** A latch released when the status bar shows a message {@code expected} accepts. */
    CountDownLatch watchStatus(Predicate<String> expected) throws Exception {
        CountDownLatch seen = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> {
            StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
            Label echo = FxTestSupport.field(statusBar, "echo");
            ChangeListener<String> listener = (observable, before, after) -> {
                if (after != null && expected.test(after)) {
                    seen.countDown();
                }
            };
            echo.textProperty().addListener(listener);
        });
        return seen;
    }

    /** The window's scene. Call on the FX thread. */
    Scene scene() {
        StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
        return FxTestSupport.<Label>field(statusBar, "echo").getScene();
    }

    /** What the status bar's echo area shows now. */
    String status() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
            return FxTestSupport.<Label>field(statusBar, "echo").getText();
        });
    }

    /** Empties the echo area, so the next message is seen even when it repeats the last one. */
    void clearStatus() throws Exception {
        FxTestSupport.runOnFx(() -> {
            StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
            FxTestSupport.<Label>field(statusBar, "echo").setText("");
        });
    }

    /** Every message the status bar has shown in this window, oldest first. */
    List<String> messages() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
            MessageLog log = FxTestSupport.field(statusBar, "messageLog");
            return log.entries().stream().map(MessageLog.Entry::text).toList();
        });
    }

    static void await(String what, Callable<Boolean> condition) throws Exception {
        FxTestSupport.awaitFxCondition(condition, what, Duration.ofSeconds(20));
    }

    /**
     * Waits until every {@code gh} call already started or queued has finished and been answered: each of the
     * service's single-thread lanes runs a no-op behind what it holds, then the FX queue drains, three times over
     * (an answer may start the next call). After it, a count of {@code gh} calls only grows by something new.
     */
    static void settleGitHub(GitHubCoordinator github) throws Exception {
        GitHubService service = github.service();
        for (int round = 0; round < 3; round++) {
            FxTestSupport.drainFx();
            for (String lane : new String[] {"exec", "reads", "probes", "lookups"}) {
                ThreadPoolExecutor executor = FxTestSupport.field(service, lane);
                executor.submit(() -> {}).get(20, TimeUnit.SECONDS);
            }
        }
        FxTestSupport.drainFx();
    }

    /** Presses {@code code} in {@code target}, as the keyboard would. Call on the FX thread. */
    static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }
}
