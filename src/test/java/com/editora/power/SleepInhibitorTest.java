package com.editora.power;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import com.editora.base.Os;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The inhibitor's choice of OS call and how it falls back, over a fake native layer. */
class SleepInhibitorTest {

    private final List<LogRecord> logged = new ArrayList<>();
    private final Logger logger = Logger.getLogger(SleepInhibitor.class.getName());
    private final Handler handler = new Handler() {
        @Override
        public void publish(LogRecord r) {
            synchronized (logged) {
                logged.add(r);
            }
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    };
    private Level oldLevel = Level.INFO;

    @BeforeEach
    void listen() {
        oldLevel = logger.getLevel();
        logger.setLevel(Level.ALL);
        logger.addHandler(handler);
    }

    @AfterEach
    void stopListening() {
        logger.removeHandler(handler);
        logger.setLevel(oldLevel);
    }

    /** A native layer that records its calls, and fails them when told to. */
    private static final class FakeLock implements SleepInhibitor.Lock {
        final List<String> calls = new ArrayList<>();
        final Set<String> threads = ConcurrentHashMap.newKeySet();
        boolean failAcquire;
        boolean failRelease;
        boolean throwError;

        @Override
        public void acquire() throws IOException {
            threads.add(Thread.currentThread().getName());
            calls.add("acquire");
            if (throwError) {
                throw new IllegalStateException("unexpected");
            }
            if (failAcquire) {
                throw new IOException("org.freedesktop.DBus.Error.ServiceUnknown");
            }
        }

        @Override
        public void release() throws IOException {
            threads.add(Thread.currentThread().getName());
            calls.add("release");
            if (failRelease) {
                throw new IOException("close failed");
            }
        }
    }

    @Test
    void eachOsGetsItsOwnCall() {
        assertEquals("logind", SleepInhibitor.forOs(Os.Kind.LINUX).platform());
        assertEquals("IOKit", SleepInhibitor.forOs(Os.Kind.MAC).platform());
        assertEquals("kernel32", SleepInhibitor.forOs(Os.Kind.WINDOWS).platform());
    }

    @Test
    void theCurrentOsIsAsked() {
        String old = System.getProperty(SleepInhibitor.PROPERTY);
        Os.override(Os.Kind.WINDOWS);
        try {
            System.clearProperty(SleepInhibitor.PROPERTY);
            assertEquals("kernel32", SleepInhibitor.forCurrentOs().platform());
            System.setProperty(SleepInhibitor.PROPERTY, "off");
            assertEquals("none", SleepInhibitor.forCurrentOs().platform(), "the tests' switch holds nothing");
        } finally {
            Os.override(null);
            if (old == null) {
                System.clearProperty(SleepInhibitor.PROPERTY);
            } else {
                System.setProperty(SleepInhibitor.PROPERTY, old);
            }
        }
    }

    @Test
    void theOffInhibitorDoesNothing() throws Exception {
        String old = System.getProperty(SleepInhibitor.PROPERTY);
        System.setProperty(SleepInhibitor.PROPERTY, "off");
        try {
            SleepInhibitor none = SleepInhibitor.forCurrentOs();
            none.hold(true);
            none.drain();
            assertTrue(none.held(), "it says held, and holds nothing");
            none.hold(false);
            none.drain();
            assertFalse(none.held());
        } finally {
            if (old == null) {
                System.clearProperty(SleepInhibitor.PROPERTY);
            } else {
                System.setProperty(SleepInhibitor.PROPERTY, old);
            }
        }
    }

    @Test
    void holdsOnceAndLetsGoOnce() throws Exception {
        FakeLock lock = new FakeLock();
        AtomicInteger binds = new AtomicInteger();
        SleepInhibitor inhibitor = new SleepInhibitor(
                "fake",
                () -> {
                    binds.incrementAndGet();
                    return lock;
                },
                Runnable::run);
        assertEquals(0, binds.get(), "nothing is bound before the first hold");
        inhibitor.hold(true);
        inhibitor.hold(true);
        assertTrue(inhibitor.held());
        inhibitor.hold(false);
        inhibitor.hold(false);
        assertFalse(inhibitor.held());
        inhibitor.hold(true);
        assertEquals(List.of("acquire", "release", "acquire"), lock.calls);
        assertEquals(1, binds.get(), "bound once");
        assertTrue(logged.isEmpty());
    }

    @Test
    void callsThatCannotBindHoldNothingAndLogOnce() throws Exception {
        AtomicInteger binds = new AtomicInteger();
        SleepInhibitor inhibitor = new SleepInhibitor(
                "fake",
                () -> {
                    binds.incrementAndGet();
                    throw new IllegalArgumentException("Cannot open library: libsystemd.so.0");
                },
                Runnable::run);
        inhibitor.hold(true); // must not throw
        assertFalse(inhibitor.held());
        inhibitor.hold(false);
        inhibitor.hold(true);
        inhibitor.hold(false);
        assertEquals(1, binds.get(), "a missing library is not looked for again");
        assertEquals(1, logged.size(), "logged once");
        assertEquals(Level.INFO, logged.get(0).getLevel());
    }

    @Test
    void aRefusedHoldIsNotReleasedAndIsAskedAgainNextTime() throws Exception {
        FakeLock lock = new FakeLock();
        lock.failAcquire = true;
        SleepInhibitor inhibitor = new SleepInhibitor("fake", () -> lock, Runnable::run);
        inhibitor.hold(true);
        assertFalse(inhibitor.held());
        inhibitor.hold(false);
        lock.failAcquire = false;
        inhibitor.hold(true);
        assertTrue(inhibitor.held(), "logind came back");
        assertEquals(List.of("acquire", "acquire"), lock.calls, "nothing to release after a refusal");
        assertEquals(1, logged.size());
        assertEquals(Level.INFO, logged.get(0).getLevel());

        lock.failRelease = true;
        inhibitor.hold(false); // must not throw
        assertFalse(inhibitor.held(), "a failed release still counts as let go");
        inhibitor.hold(true);
        assertEquals(2, logged.size());
        assertEquals(Level.FINE, logged.get(1).getLevel(), "only the first failure is at INFO");
    }

    @Test
    void everyCallRunsOnOneThreadThatOutlivesAFailure() throws Exception {
        FakeLock lock = new FakeLock();
        lock.throwError = true;
        SleepInhibitor inhibitor = SleepInhibitor.onItsThread("fake", () -> lock);
        inhibitor.hold(true); // a RuntimeException from the native layer must not kill the thread
        inhibitor.drain();
        assertFalse(inhibitor.held());
        inhibitor.hold(false);
        lock.throwError = false;
        inhibitor.hold(true);
        inhibitor.hold(false);
        inhibitor.drain();
        assertEquals(List.of("acquire", "acquire", "release"), lock.calls);
        assertEquals(Set.of(SleepInhibitor.THREAD), lock.threads, "Windows keeps the state per thread");
    }

    @Test
    void anotherOsCallsFallBackToNothing() throws Exception {
        // On any one OS the other two's libraries are missing: binding fails, and holding is harmless.
        for (Os.Kind kind : Os.Kind.values()) {
            if (kind == Os.current()) {
                continue;
            }
            SleepInhibitor inhibitor = SleepInhibitor.forOs(kind);
            inhibitor.hold(true);
            inhibitor.hold(false);
            inhibitor.hold(true);
            inhibitor.drain();
            assertFalse(inhibitor.held(), kind + " calls bind nowhere else");
        }
    }
}
