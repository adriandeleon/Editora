package com.editora.browser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.web.Browsers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE browser's process choices: which program, its flags, Editora's own profile, the {@code DevToolsActivePort}
 * file, the policy message; and each way a start fails, with a fake program in place of Chrome.
 */
class ChromiumProcessTest {

    @TempDir
    Path dir;

    @Test
    void theProfileIsEditorasOwnUnderTheConfigFolder() {
        Path config = Path.of("/home/me/.editora");
        assertEquals(Path.of("/home/me/.editora/ade-browser/profile"), ChromiumProcess.profileDir(config));
    }

    @Test
    void theCommandLineIsHeadlessOnAPortTheBrowserPicksAndShowsNoFirstRunUi() {
        Path profile = Path.of("/cfg/ade-browser/profile");
        List<String> argv = ChromiumProcess.argv("/usr/bin/google-chrome", profile);
        assertEquals("/usr/bin/google-chrome", argv.get(0));
        assertTrue(argv.contains("--headless=new"));
        assertTrue(argv.contains("--remote-debugging-port=0"), "the browser picks a free port");
        assertTrue(argv.contains("--user-data-dir=" + profile), "never the user's own profile");
        assertTrue(argv.contains("--no-first-run"));
        assertTrue(argv.contains("--no-default-browser-check"));
        assertTrue(argv.contains("--password-store=basic"), "no keyring prompt on Linux");
        assertTrue(argv.contains("--disable-background-networking"));
        assertTrue(argv.contains("--disable-sync"));
        assertEquals("about:blank", argv.get(argv.size() - 1));
        assertFalse(argv.stream().anyMatch(a -> a.startsWith("--remote-debugging-address")), "loopback, the default");
        assertFalse(argv.contains("--no-sandbox"), "the sandbox stays on");
    }

    @Test
    void thePortFileIsReadOnlyWhenWhole() {
        ChromiumProcess.PortFile port =
                ChromiumProcess.parsePortFile("40915\n/devtools/browser/4f0c7a6e-1d2b-4c3d-9e8f-0a1b2c3d4e5f\n");
        assertEquals(40915, port.port());
        assertEquals(
                "ws://127.0.0.1:40915/devtools/browser/4f0c7a6e-1d2b-4c3d-9e8f-0a1b2c3d4e5f",
                port.browserSocket().toString());
        assertEquals(
                ChromiumProcess.parsePortFile("9222\r\n/devtools/browser/x\r\n"),
                new ChromiumProcess.PortFile(9222, "/devtools/browser/x"),
                "Windows line ends");
        assertNull(ChromiumProcess.parsePortFile(""), "not written yet");
        assertNull(ChromiumProcess.parsePortFile("40915"), "half written");
        assertNull(ChromiumProcess.parsePortFile("40915\n"), "half written");
        assertNull(ChromiumProcess.parsePortFile("port\n/devtools/browser/x"));
        assertNull(ChromiumProcess.parsePortFile("0\n/devtools/browser/x"));
        assertNull(ChromiumProcess.parsePortFile("70000\n/devtools/browser/x"));
        assertNull(ChromiumProcess.parsePortFile("9222\n/devtools/page/x"), "the browser's socket, not a page's");
    }

    @Test
    void thePolicyMessageIsRecognised() {
        assertTrue(ChromiumProcess.blockedByPolicy(
                "[1210/101010.123:ERROR:devtools_http_handler.cc(123)] DevTools remote debugging is disallowed by the "
                        + "system admin."));
        assertFalse(
                ChromiumProcess.blockedByPolicy("DevTools listening on ws://127.0.0.1:40915/devtools/browser/4f0c"));
    }

    @Test
    void theProgramNamedInSettingsWinsAndMustBeThere() throws Exception {
        Path chrome = dir.resolve("my-chrome");
        Files.writeString(chrome, "");
        List<Browsers.Program> found =
                List.of(new Browsers.Program("edge", "Microsoft Edge", "/usr/bin/microsoft-edge"));
        assertEquals(chrome.toString(), ChromiumProcess.program(" " + chrome + " ", () -> found, Files::exists));
        assertEquals("/usr/bin/microsoft-edge", ChromiumProcess.program("", () -> found, Files::exists));

        BrowserException missing = assertThrows(
                BrowserException.class,
                () -> ChromiumProcess.program(dir.resolve("gone").toString(), () -> found, Files::exists));
        assertEquals(BrowserException.Reason.NOT_FOUND, missing.reason());
        assertEquals(dir.resolve("gone").toString(), missing.detail(), "the empty state names what was tried");

        BrowserException none =
                assertThrows(BrowserException.class, () -> ChromiumProcess.program("", List::of, Files::exists));
        assertEquals(BrowserException.Reason.NOT_FOUND, none.reason());
        BrowserException bad =
                assertThrows(BrowserException.class, () -> ChromiumProcess.program("\0", List::of, Files::exists));
        assertEquals(BrowserException.Reason.NOT_FOUND, bad.reason());
    }

    @Test
    void aProgramThatDoesNotStartIsNotFound() {
        BrowserException e = assertThrows(
                BrowserException.class,
                () -> ChromiumProcess.start(
                        dir.resolve("no-such-browser").toString(), dir.resolve("profile"), Duration.ofSeconds(5)));
        assertEquals(BrowserException.Reason.NOT_FOUND, e.reason());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the fake browsers are shell scripts")
    void aBrowserThatExitsAtStartSaysSoWithItsLastWords() throws Exception {
        Path fake = script(
                "exits",
                "i=0; while [ $i -lt 30 ]; do echo \"noise $i\"; i=$((i+1)); done\n"
                        + "echo 'cannot open display'\necho 'second line'\nexit 3\n");
        BrowserException e = assertThrows(
                BrowserException.class,
                () -> ChromiumProcess.start(fake.toString(), dir.resolve("profile"), Duration.ofSeconds(30)));
        assertEquals(BrowserException.Reason.EXITED, e.reason());
        assertTrue(e.detail().contains("exited with 3"), e.detail());
        assertTrue(e.detail().contains("cannot open display\nsecond line"), e.detail());
        assertFalse(e.detail().contains("noise 9\n"), "only its last lines are kept");
        assertTrue(e.detail().contains("noise 29"), e.detail());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the fake browsers are shell scripts")
    void aBrowserWhoseDebuggingIsOffByPolicySaysSo() throws Exception {
        Path fake = script(
                "policy",
                "echo '[ERROR:devtools_http_handler.cc] DevTools remote debugging is disallowed by the system admin.'\n"
                        + "exec sleep 30\n");
        BrowserException e = assertThrows(
                BrowserException.class,
                () -> ChromiumProcess.start(fake.toString(), dir.resolve("profile"), Duration.ofSeconds(30)));
        assertEquals(BrowserException.Reason.BLOCKED_BY_POLICY, e.reason());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the fake browsers are shell scripts")
    void aBrowserThatNeverWritesItsPortFileIsEnded() throws Exception {
        Path pidFile = dir.resolve("pid");
        Path fake = script("silent", "echo $$ > '" + pidFile + "'\nexec sleep 30\n");
        BrowserException e = assertThrows(
                BrowserException.class,
                () -> ChromiumProcess.start(fake.toString(), dir.resolve("profile"), Duration.ofMillis(300)));
        assertEquals(BrowserException.Reason.NO_PORT_FILE, e.reason());
        assertTrue(e.detail().contains(ChromiumProcess.PORT_FILE), e.detail());
        long pid = Long.parseLong(Files.readString(pidFile).strip());
        ProcessHandle.of(pid).ifPresent(h -> h.onExit().join()); // ended, not left running
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the fake browsers are shell scripts")
    void aStartReadsThePortFromTheProfileAndAStaleFileIsNotBelieved() throws Exception {
        Path profile = dir.resolve("profile");
        Files.createDirectories(profile);
        Files.writeString(profile.resolve(ChromiumProcess.PORT_FILE), "1111\n/devtools/browser/stale\n");
        Path fake = script(
                "writes-port",
                "for a in \"$@\"; do case $a in --user-data-dir=*) d=${a#--user-data-dir=};; esac; done\n"
                        + "printf '40915\\n/devtools/browser/fresh\\n' > \"$d/DevToolsActivePort\"\n"
                        + "exec sleep 30\n");
        ChromiumProcess started = ChromiumProcess.start(fake.toString(), profile, Duration.ofSeconds(30));
        try {
            assertEquals(
                    "ws://127.0.0.1:40915/devtools/browser/fresh",
                    started.browserSocket().toString());
            assertTrue(started.process().isAlive());
        } finally {
            started.kill();
            started.process().onExit().join();
        }
    }

    /**
     * Review of #2278: the profile holds the debugging port's file and the pages' cookies, and the port has no password;
     * it was made with the umask's permissions (0755 here), so another account could read them. It is the user's alone
     * now, a folder made before included.
     */
    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX permissions; the fake browsers are shell scripts")
    void theProfileIsTheUsersAlone() throws Exception {
        Path fake = script("exits-at-once", "exit 3\n");
        Path fresh = dir.resolve("fresh");
        Path older = Files.createDirectories(dir.resolve("older"));
        Files.setPosixFilePermissions(older, PosixFilePermissions.fromString("rwxr-xr-x"));
        for (Path profile : List.of(fresh, older)) {
            assertThrows(
                    BrowserException.class,
                    () -> ChromiumProcess.start(fake.toString(), profile, Duration.ofSeconds(30)));
            assertEquals(
                    "rwx------",
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(profile)),
                    profile.toString());
        }
    }

    /**
     * Review of #2278: a browser outlived an Editora that crashed or was killed, its unauthenticated port open, until the
     * next start reaped it. The watchdog ends it when Editora's end closes its stdin (closed here by hand, as the OS
     * does), and a normal end stops the watchdog first.
     */
    @Test
    @DisabledOnOs(
            value = OS.WINDOWS,
            disabledReason = "the watchdog is a POSIX shell; the fake browsers are shell scripts")
    void theWatchdogEndsTheBrowserWhenEditoraEnds() throws Exception {
        Path fake = script(
                "writes-port-and-waits",
                "for a in \"$@\"; do case $a in --user-data-dir=*) d=${a#--user-data-dir=};; esac; done\n"
                        + "printf '40915\\n/devtools/browser/x\\n' > \"$d/DevToolsActivePort\"\n"
                        + "while :; do sleep 1; done\n");
        ChromiumProcess left = ChromiumProcess.start(fake.toString(), dir.resolve("p1"), Duration.ofSeconds(30));
        Process watchdog = left.watchdog();
        assertTrue(watchdog != null && watchdog.isAlive(), "a watchdog per browser");
        watchdog.getOutputStream().close(); // Editora's JVM ended: the OS closes the pipe's writing end
        assertTrue(left.process().waitFor(10, TimeUnit.SECONDS), "the browser ended with Editora");
        assertTrue(watchdog.waitFor(10, TimeUnit.SECONDS), "and the watchdog with it");

        ChromiumProcess ended = ChromiumProcess.start(fake.toString(), dir.resolve("p2"), Duration.ofSeconds(30));
        Process second = ended.watchdog();
        assertTrue(second != null);
        ended.kill();
        assertTrue(second.waitFor(10, TimeUnit.SECONDS), "a normal end stops the watchdog");
        assertTrue(ended.process().waitFor(10, TimeUnit.SECONDS));
    }

    /** The watchdog leaves alone a pid whose command line is not the browser's on this profile (a pid used again). */
    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the watchdog is a POSIX shell")
    void theWatchdogNeverSignalsAnotherProgram() throws Exception {
        Process other = new ProcessBuilder("sleep", "30").start();
        try {
            Process watchdog = ChromiumProcess.watchdog(other.pid(), dir.resolve("profile"));
            assertTrue(watchdog != null);
            watchdog.getOutputStream().close();
            assertTrue(watchdog.waitFor(10, TimeUnit.SECONDS));
            assertTrue(other.isAlive(), "not the browser: left alone");
        } finally {
            other.destroyForcibly();
        }
    }

    private Path script(String name, String body) throws IOException {
        Path p = dir.resolve(name);
        Files.writeString(p, "#!/bin/sh\n" + body);
        Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rwx------"));
        return p;
    }
}
