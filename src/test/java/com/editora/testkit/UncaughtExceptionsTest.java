package com.editora.testkit;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The guard's recorder names the test an uncaught exception came from, during it or after it ended. */
class UncaughtExceptionsTest {

    @Test
    void anExceptionDuringATestIsReportedWithThatTestsName() throws Exception {
        UncaughtExceptions.Recorder recorder = new UncaughtExceptions.Recorder();
        recorder.started("FooTest.bar");
        IllegalStateException boom = new IllegalStateException("boom");
        Thread thread = Thread.ofPlatform().name("leaker").unstarted(() -> {
            throw boom;
        });
        thread.setUncaughtExceptionHandler(recorder);
        thread.start();
        assertTrue(thread.join(Duration.ofSeconds(10)));

        AssertionError error = recorder.drain();
        assertNotNull(error);
        assertSame(boom, error.getCause());
        assertTrue(error.getMessage().contains("\"leaker\" while FooTest.bar ran"), error.getMessage());
        assertNull(recorder.drain(), "drained once: the next test does not see it again");
    }

    @Test
    void anExceptionAfterATestEndedNamesThatTest() {
        UncaughtExceptions.Recorder recorder = new UncaughtExceptions.Recorder();
        recorder.started("FooTest.bar");
        recorder.ended("FooTest.bar");
        recorder.uncaughtException(Thread.currentThread(), new AssertionError("late"));
        recorder.uncaughtException(Thread.currentThread(), new AssertionError("later"));

        AssertionError error = recorder.drain();
        assertNotNull(error);
        assertTrue(error.getMessage().startsWith("2 exception(s)"), error.getMessage());
        assertTrue(error.getMessage().contains("after FooTest.bar ended"), error.getMessage());
        assertEquals(1, error.getSuppressed().length);
    }

    @Test
    void theGuardIsTheDefaultHandlerWhileATestRuns() {
        assertSame(UncaughtExceptions.RECORDER, Thread.getDefaultUncaughtExceptionHandler());
    }
}
