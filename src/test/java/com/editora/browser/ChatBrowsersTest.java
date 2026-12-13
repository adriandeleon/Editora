package com.editora.browser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One tab per chat in the app's one browser, with a fake engine: tabs made on first use and closed with their chat, the
 * browser started lazily, ended when idle, and started again after it exited on its own.
 */
class ChatBrowsersTest {

    @Test
    void theBrowserStartsOnTheFirstTabAndEachChatGetsItsOwn() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        assertEquals(0, engine.starts.get(), "made, not started");
        assertFalse(browsers.running());

        BrowserTab a = browsers.tab("chat-a");
        BrowserTab b = browsers.tab("chat-b");
        assertEquals(1, engine.starts.get());
        assertNotSame(a, b);
        assertSame(a, browsers.tab("chat-a"), "the same tab on the chat's next use");
        assertEquals(2, engine.opened.size());
        assertTrue(browsers.hasTab("chat-a"));
        browsers.shutdown();
    }

    @Test
    void anEndedChatsTabClosesAndItsNextUseMakesANewOne() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        FakeBrowserEngine.Tab a = (FakeBrowserEngine.Tab) browsers.tab("chat-a");
        FakeBrowserEngine.Tab b = (FakeBrowserEngine.Tab) browsers.tab("chat-b");

        browsers.close("chat-a");
        Await.until(() -> a.closed, "chat-a's tab closed");
        assertFalse(b.closed, "the other chat's tab stays");
        assertFalse(browsers.hasTab("chat-a"));
        browsers.close("never-used"); // nothing to close

        b.closed = true; // the page closed itself
        assertNotSame(b, browsers.tab("chat-b"), "a closed tab is made again");
        browsers.shutdown();
    }

    @Test
    void theBrowserEndsWhenIdleAndStartsAgainOnTheNextUse() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMillis(150));
        browsers.tab("chat-a");
        Await.until(() -> engine.closes.get() == 1, "the idle end");
        assertFalse(browsers.running());
        assertFalse(browsers.hasTab("chat-a"));

        browsers.tab("chat-a");
        assertEquals(2, engine.starts.get(), "started again");
        browsers.touch();
        Await.until(() -> engine.closes.get() == 2, "the second idle end");
        browsers.shutdown();
    }

    @Test
    void aUseDuringTheIdleWaitPutsTheEndOff() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        AtomicLong now = new AtomicLong();
        long idle = Duration.ofMinutes(10).toNanos();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10), now::get);
        browsers.tab("chat-a");
        now.set(idle - 1);
        browsers.touch(); // used just before the timer runs out
        now.set(idle);
        browsers.idleCheck();
        assertEquals(0, engine.closes.get(), "used 1 ns ago: it stays");
        assertTrue(browsers.running());
        now.set(2 * idle - 2); // 1 ns short of ten minutes since that use
        browsers.idleCheck();
        assertEquals(0, engine.closes.get());
        now.set(2 * idle - 1);
        browsers.idleCheck();
        assertEquals(1, engine.closes.get(), "ten minutes with no use");
        assertFalse(browsers.running());
        browsers.shutdown();
    }

    /**
     * With a test's clock nothing ends the browser but the test's own {@link ChatBrowsers#idleCheck}: a check 1 ns
     * short of the limit set no real-time timer that, firing once the test moved the clock on, closed it a second time
     * (the cause of a close counted twice in {@link #aUseDuringTheIdleWaitPutsTheEndOff}).
     */
    @Test
    void aTestsClockSetsNoTimerOfItsOwn() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        AtomicLong now = new AtomicLong();
        long idle = Duration.ofMinutes(10).toNanos();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10), now::get);
        browsers.tab("chat-a");
        now.set(idle - 1);
        browsers.idleCheck(); // 1 ns short: before, a real timer for 1 ns was set here
        assertFalse(browsers.timerSet(), "no timer of its own");
        assertEquals(0, engine.closes.get());
        assertTrue(browsers.running());
        browsers.shutdown();
    }

    /**
     * Review of #2278: the idle end and {@link ChatBrowsers#shutdown} closed the engine after they let go of the lock,
     * so a {@link ChatBrowsers#tab} in between got a tab of the browser being ended, closed a moment later.
     */
    @Test
    void aTabAskedForWhileTheBrowserEndsIsANewBrowsers() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        AtomicLong now = new AtomicLong();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10), now::get);
        for (Runnable end : List.<Runnable>of(
                () -> {
                    now.addAndGet(Duration.ofMinutes(11).toNanos());
                    browsers.idleCheck();
                },
                browsers::shutdown)) {
            browsers.tab("chat-a");
            AtomicReference<BrowserTab> got = new AtomicReference<>();
            AtomicReference<Thread> asker = new AtomicReference<>();
            engine.onClose = () -> {
                engine.onClose = null;
                Thread t = Thread.ofPlatform().start(() -> {
                    try {
                        got.set(browsers.tab("chat-b"));
                    } catch (BrowserException e) {
                        throw new IllegalStateException(e);
                    }
                });
                asker.set(t);
                try {
                    Await.until(
                            () -> t.getState() == Thread.State.BLOCKED || t.getState() == Thread.State.TERMINATED,
                            "the asker waits, or got a tab");
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            };
            end.run();
            asker.get().join(10_000);
            assertFalse(got.get().closed(), "the tab is the next browser's, not the ended one's");
            assertTrue(browsers.hasTab("chat-b"));
            assertTrue(browsers.running());
        }
        browsers.shutdown();
    }

    @Test
    void aCrashIsReportedAndTheNextUseStartsANewBrowser() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        List<BrowserException> heard = new CopyOnWriteArrayList<>();
        browsers.onExit(heard::add);
        browsers.onExit(e -> {
            throw new IllegalStateException("a failing listener does not stop the others");
        });
        BrowserTab before = browsers.tab("chat-a");
        assertNull(browsers.lastExit());

        engine.crash();
        assertEquals(1, heard.size());
        assertEquals(BrowserException.Reason.EXITED, browsers.lastExit().reason());
        assertFalse(browsers.hasTab("chat-a"), "its tabs went with it");

        BrowserTab after = browsers.tab("chat-a");
        assertEquals(2, engine.starts.get());
        assertNotSame(before, after);
        browsers.shutdown();
    }

    /**
     * Review of #2278: a call fails because the browser crashed, and the socket thread's exit report waits for the lock
     * the failing {@link ChatBrowsers#tab} holds while it starts a new browser. The late report is the old run's: it
     * leaves the new browser's tab, its idle timer and {@link ChatBrowsers#lastExit} alone.
     */
    @Test
    void anExitHeardAfterATabStartedANewBrowserLeavesTheNewOneBe() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMillis(300));
        browsers.tab("chat-a");
        long crashed = engine.run();
        AtomicReference<Thread> socket = new AtomicReference<>();
        engine.onOpen = () -> {
            engine.onOpen = null;
            Thread t = Thread.ofPlatform().start(() -> engine.reportExit(crashed));
            socket.set(t);
            try {
                Await.until(() -> t.getState() == Thread.State.BLOCKED, "the exit report waits for the lock");
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            throw new BrowserException(BrowserException.Reason.EXITED, "the socket closed");
        };
        BrowserTab tab = browsers.tab("chat-b");
        socket.get().join(10_000);
        assertEquals(2, engine.run(), "a new browser");
        assertTrue(browsers.hasTab("chat-b"), "its tab is kept");
        assertFalse(tab.closed());
        assertNull(browsers.lastExit(), "the new browser did not exit");
        Await.until(() -> engine.closes.get() == 2, "the new browser still ends when idle");
        browsers.shutdown();
    }

    @Test
    void aListenerStoppedHearsNoMoreExits() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        List<BrowserException> heard = new CopyOnWriteArrayList<>();
        Runnable stop = browsers.onExit(heard::add);
        browsers.tab("chat-a");
        stop.run();
        engine.crash();
        assertEquals(List.of(), heard);
        assertEquals(0, browsers.exitListenerCount());
        browsers.shutdown();
    }

    @Test
    void aBrowserThatWentUnnoticedIsStartedAgainOnce() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        browsers.tab("chat-a");
        engine.failNextOpens = 1; // it still says running, but its socket is gone
        browsers.tab("chat-b");
        assertEquals(1, engine.closes.get());
        assertEquals(2, engine.starts.get());

        engine.failNextOpens = 2;
        BrowserException twice = assertThrows(BrowserException.class, () -> browsers.tab("chat-c"));
        assertEquals(BrowserException.Reason.EXITED, twice.reason(), "only once");
        browsers.shutdown();
    }

    /**
     * Review of #2278: a start whose browser exits at once (or never connects) failed with EXITED, which the retry for a
     * browser that went unnoticed caught: the program was launched twice, the wait up to twice {@code START_WAIT}.
     */
    @Test
    void aStartThatExitsIsNotTriedASecondTime() {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        engine.failStart = new BrowserException(BrowserException.Reason.EXITED, "exited with 1");
        BrowserException e = assertThrows(BrowserException.class, () -> browsers.tab("chat-a"));
        assertEquals(BrowserException.Reason.EXITED, e.reason());
        assertEquals(1, engine.startCalls.get(), "launched once");
        browsers.shutdown();
    }

    @Test
    void aStartThatFailsSaysWhyAndTriesAgainNextTime() throws Exception {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers browsers = new ChatBrowsers(engine, Duration.ofMinutes(10));
        engine.failStart = new BrowserException(BrowserException.Reason.NOT_FOUND, "none");
        BrowserException e = assertThrows(BrowserException.class, () -> browsers.tab("chat-a"));
        assertEquals(BrowserException.Reason.NOT_FOUND, e.reason());
        engine.failStart = null;
        browsers.tab("chat-a");
        assertTrue(browsers.running());
        browsers.shutdown();
        assertFalse(browsers.running());
    }

    @Test
    void theAppsBrowserIsMadeOnceAndStartsNothing(@TempDir Path config) {
        ChatBrowsers before = ChatBrowsers.ifMade();
        ChatBrowsers.setAppForTest(null);
        try {
            ChatBrowsers made = ChatBrowsers.app(config, () -> "");
            assertSame(made, ChatBrowsers.app(config, () -> "/elsewhere"));
            assertSame(made, ChatBrowsers.ifMade());
            assertFalse(made.running(), "made, not started");
            assertFalse(Files.exists(config.resolve("ade-browser")), "no profile until it starts");
            ChatBrowsers.chatEnded("chat-a"); // no tab: nothing
            ChatBrowsers.endAll();
            assertFalse(made.running());
        } finally {
            ChatBrowsers.setAppForTest(before);
        }
    }

    @Test
    void theAppHooksDoNothingBeforeAnyUse() {
        // Archive, release, delete and the ADE window's close call these: with no use, no browser is made.
        if (ChatBrowsers.ifMade() == null) {
            ChatBrowsers.chatEnded("chat-a");
            ChatBrowsers.endAll();
            assertNull(ChatBrowsers.ifMade(), "the hooks make nothing");
        }
    }
}
