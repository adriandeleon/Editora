package com.editora.browser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.editora.testkit.Await;
import com.editora.web.Browsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Decision D7 against a real Chromium-family browser: on the pipe ({@code --remote-debugging-pipe}) it listens on no
 * TCP port, so no other program or account can reach it, and it ends on its own when Editora's end of the pipe closes,
 * as the system closes it when Editora ends in any way. Skipped, with the reason, where no such browser is installed
 * (CI's Linux runners have Chrome).
 */
class CdpPipeChromeTest {

    private static final Duration START = Duration.ofSeconds(20);

    @TempDir
    Path dir;

    private String program;

    @BeforeEach
    void setUp() throws BrowserException {
        assumeFalse(Browsers.chromiumPrograms().isEmpty(), "no Chrome, Edge, Chromium, Brave or Vivaldi installed");
        program = ChromiumProcess.program("", Browsers::chromiumPrograms, Files::isExecutable);
    }

    /**
     * No process of the piped browser's tree holds a listening TCP socket; on the port, the same look finds the
     * browser's, so the look itself works.
     */
    @Test
    @EnabledOnOs(value = OS.LINUX, disabledReason = "reads /proc")
    void onThePipeTheBrowserListensOnNoPort() throws Exception {
        ChromiumProcess piped =
                ChromiumProcess.start(program, dir.resolve("piped"), START, ChromiumProcess.Transport.PIPE);
        try {
            CdpConnection cdp = piped.connect(CdpEngine.CALL_TIMEOUT);
            String product = CdpEngine.await(cdp.call(null, "Browser.getVersion", null), "Browser.getVersion", START)
                    .path("product")
                    .asText();
            assertFalse(product.isEmpty(), "it answers on the pipe");
            assertEquals(Set.of(), listening(piped.process()), "no listening socket in the piped browser's tree");
        } finally {
            end(piped);
        }

        ChromiumProcess onPort =
                ChromiumProcess.start(program, dir.resolve("port"), START, ChromiumProcess.Transport.PORT);
        try {
            assertFalse(listening(onPort.process()).isEmpty(), "the look finds the port's listening socket");
        } finally {
            end(onPort);
        }
    }

    /** Closing Editora's end of the pipe, and nothing else, ends the browser and its whole tree. */
    @Test
    void theBrowserEndsWhenEditorasEndOfThePipeCloses() throws Exception {
        ChromiumProcess piped =
                ChromiumProcess.start(program, dir.resolve("piped"), START, ChromiumProcess.Transport.PIPE);
        Process process = piped.process();
        List<ProcessHandle> tree = Stream.concat(
                        Stream.of(process.toHandle()), process.toHandle().descendants())
                .toList();
        assertTrue(tree.size() > 1, "the browser and its helpers: " + tree.size());

        piped.connect(CdpEngine.CALL_TIMEOUT).close(); // what the system does when Editora's JVM ends

        assertTrue(process.waitFor(15, TimeUnit.SECONDS), "the browser ended with its pipe");
        Await.until(
                () -> tree.stream().noneMatch(ProcessHandle::isAlive),
                "no process of the browser's tree left (" + tree.size() + " at the start)",
                Duration.ofSeconds(30));
        assertEquals(0, process.exitValue(), "it ended on its own: a kill gives another code");
    }

    /**
     * Found on Windows while checking D7: a browser ended a moment ago was often still ending when the next one started
     * on the same profile, and Edge refused that one ({@code ProcessSingleton}, exit 21), so the idle end's next use
     * failed. A start now waits for every process of the last run to be gone.
     */
    @Test
    void aStartWaitsForEveryProcessOfTheLastRunToBeGone() throws Exception {
        CdpEngine engine = new CdpEngine(() -> program, dir.resolve("again"), CdpEngine.CALL_TIMEOUT);
        try {
            engine.start();
            engine.openTab().navigate("about:blank#first", START);
            long pid = engine.pid().orElseThrow();
            List<ProcessHandle> first = ProcessHandle.of(pid).stream()
                    .flatMap(h -> Stream.concat(Stream.of(h), h.descendants()))
                    .toList();
            assertTrue(first.size() > 1, "the browser and its helpers: " + first.size());

            engine.close();
            engine.start(); // at once, on the same profile

            assertEquals(
                    List.of(),
                    first.stream().filter(ProcessHandle::isAlive).toList(),
                    "the last run is gone before the next starts");
            engine.openTab().navigate("about:blank#second", START);
        } finally {
            engine.close();
        }
    }

    /**
     * The developers' port ({@value ChromiumProcess#PORT_PROPERTY}) still drives a real browser end to end: its
     * WebSocket ({@link CdpSocket}), a tab and a page, then nothing of it left.
     */
    @Test
    void theDevelopersPortStillDrivesABrowser() throws Exception {
        String before = System.getProperty(ChromiumProcess.PORT_PROPERTY);
        System.setProperty(ChromiumProcess.PORT_PROPERTY, "true");
        CdpEngine engine = new CdpEngine(() -> program, dir.resolve("port"), CdpEngine.CALL_TIMEOUT);
        try {
            engine.start();
            BrowserTab tab = engine.openTab();
            tab.navigate("about:blank#port", START);
            assertEquals("about:blank#port", tab.url());
            long pid = engine.pid().orElseThrow();
            List<ProcessHandle> tree = ProcessHandle.of(pid).stream()
                    .flatMap(h -> Stream.concat(Stream.of(h), h.descendants()))
                    .toList();
            engine.close();
            Await.until(
                    () -> tree.stream().noneMatch(ProcessHandle::isAlive), "the tree ended", Duration.ofSeconds(30));
        } finally {
            engine.close();
            if (before == null) {
                System.clearProperty(ChromiumProcess.PORT_PROPERTY);
            } else {
                System.setProperty(ChromiumProcess.PORT_PROPERTY, before);
            }
        }
    }

    private static void end(ChromiumProcess browser) throws InterruptedException {
        List<ProcessHandle> tree = browser.process().toHandle().descendants().toList();
        browser.kill();
        browser.process().waitFor(15, TimeUnit.SECONDS);
        Await.until(() -> tree.stream().noneMatch(ProcessHandle::isAlive), "the tree ended", Duration.ofSeconds(30));
    }

    /** The listening TCP sockets (IPv4 and IPv6) held by {@code process} or any of its descendants, by inode. */
    private static Set<String> listening(Process process) throws IOException {
        Set<String> held = new HashSet<>();
        List<ProcessHandle> tree = Stream.concat(
                        Stream.of(process.toHandle()), process.toHandle().descendants())
                .toList();
        for (ProcessHandle p : tree) {
            Path fds = Path.of("/proc", Long.toString(p.pid()), "fd");
            try (Stream<Path> each = Files.list(fds)) {
                for (Path fd : each.toList()) {
                    try {
                        String target = Files.readSymbolicLink(fd).toString();
                        if (target.startsWith("socket:[")) {
                            held.add(target.substring("socket:[".length(), target.length() - 1));
                        }
                    } catch (IOException gone) {
                        // closed while we looked
                    }
                }
            } catch (IOException gone) {
                // the process ended while we looked
            }
        }
        Set<String> listeningInodes = new HashSet<>();
        for (String table : List.of("/proc/net/tcp", "/proc/net/tcp6")) {
            Path file = Path.of(table);
            if (!Files.isReadable(file)) {
                continue;
            }
            List<String> rows = Files.readAllLines(file); // once: the table changes between two reads
            for (String line : rows.subList(Math.min(1, rows.size()), rows.size())) { // after the header
                String[] cols = line.strip().split("\\s+");
                if (cols.length > 9 && "0A".equals(cols[3])) { // TCP_LISTEN
                    listeningInodes.add(cols[9]);
                }
            }
        }
        held.retainAll(listeningInodes);
        return held;
    }
}
