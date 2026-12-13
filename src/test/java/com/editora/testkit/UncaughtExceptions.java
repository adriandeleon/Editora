package com.editora.testkit;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Fails the test that let an exception reach the default uncaught-exception handler, instead of an unrelated test
 * later in the same JVM. Registered for every test class through {@code META-INF/services} and
 * {@code junit-platform.properties}.
 *
 * <p>Without it, TestFX's handler ({@code WaitForAsyncUtils}, set once it loads) kept every such exception and threw
 * it from the next class that waited through TestFX ({@code FxToolkit.setupFixture}, {@code registerPrimaryStage}).
 * CI shard 5, 2026-12-11: {@code MarkdownStreamCodeFxTest} failed on every try on an {@code AssertionError} that
 * {@code McpTasksTest} threw on a virtual thread, and on "Not on FX application thread" from four ToolWindow tests
 * that built their scenes on the main thread. Neither named the test it came from.
 *
 * <p>The handler is put back before each class and each test, since TestFX replaces it when it loads. An exception is
 * reported at the end of the test it was thrown in. One thrown after a test ended (a thread the test left running)
 * is reported at the end of the next test or class to finish, with a message that names the test that left it. A
 * test that throws to the handler on purpose sets its own handler and puts the previous one back, as
 * {@code McpTasksTest.aTaskWhoseWorkThrowsAnErrorFails} does.
 */
public final class UncaughtExceptions
        implements BeforeAllCallback, BeforeEachCallback, AfterEachCallback, AfterAllCallback {

    /** One exception and where it was seen. */
    record Seen(String thread, Throwable failure, String during) {}

    /** The one handler: records, and never passes on, so nothing reaches TestFX's queue. */
    static final class Recorder implements Thread.UncaughtExceptionHandler {
        private final List<Seen> seen = new ArrayList<>();
        private @Nullable String running;
        private @Nullable String last;

        @Override
        public synchronized void uncaughtException(Thread thread, Throwable failure) {
            String during = running != null
                    ? "while " + running + " ran"
                    : last != null ? "after " + last + " ended" : "before the first test";
            seen.add(new Seen(thread.getName(), failure, during));
        }

        synchronized void started(String test) {
            running = test;
        }

        synchronized void ended(String test) {
            running = null;
            last = test;
        }

        /** What was recorded since the last call, as one failure; null when nothing was. */
        synchronized @Nullable AssertionError drain() {
            if (seen.isEmpty()) {
                return null;
            }
            Seen first = seen.getFirst();
            AssertionError error = new AssertionError(
                    seen.size()
                            + " exception(s) reached the default uncaught-exception handler. The first, on thread \""
                            + first.thread() + "\" " + first.during() + ": " + first.failure(),
                    first.failure());
            for (Seen s : seen.subList(1, seen.size())) {
                AssertionError more = new AssertionError(
                        "on thread \"" + s.thread() + "\" " + s.during() + ": " + s.failure(), s.failure());
                error.addSuppressed(more);
            }
            seen.clear();
            return error;
        }
    }

    static final Recorder RECORDER = new Recorder();

    @Override
    public void beforeAll(ExtensionContext context) {
        install();
        RECORDER.started(name(context));
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        install();
        RECORDER.started(name(context));
    }

    @Override
    public void afterEach(ExtensionContext context) {
        report(context);
    }

    @Override
    public void afterAll(ExtensionContext context) {
        report(context);
    }

    private static void install() {
        if (Thread.getDefaultUncaughtExceptionHandler() != RECORDER) {
            Thread.setDefaultUncaughtExceptionHandler(RECORDER);
        }
    }

    private static void report(ExtensionContext context) {
        String name = name(context);
        AssertionError error = RECORDER.drain();
        RECORDER.ended(name);
        if (error != null) {
            throw error;
        }
    }

    private static String name(ExtensionContext context) {
        return context.getTestClass().map(Class::getSimpleName).orElse("?")
                + context.getTestMethod().map(m -> "." + m.getName()).orElse("");
    }
}
