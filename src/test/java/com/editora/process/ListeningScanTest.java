package com.editora.process;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.base.Os;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * The scans of listening processes: Linux's {@code /proc} reader on a {@code /proc} built in a temp folder, macOS's
 * {@code lsof} and Windows' {@code netstat} on fixture output, and this OS's own scan on a real child JVM listening on a
 * port from a temp folder, which it finds and {@link ProcessRegistry#stopHandleTree} then ends.
 */
class ListeningScanTest {

    @TempDir
    Path tmp;

    private final List<Process> started = new ArrayList<>();

    @AfterEach
    void tearDown() {
        started.forEach(Process::destroyForcibly);
    }

    // --- Linux: /proc ------------------------------------------------------------------------------------------------

    /** A process directory of a fake {@code /proc}: its cwd, its fd links and its command line. */
    private static void process(Path proc, long pid, Path cwd, List<String> fds, String cmdline) throws IOException {
        Path dir = Files.createDirectories(proc.resolve(Long.toString(pid)));
        Files.createSymbolicLink(dir.resolve("cwd"), cwd);
        Path fd = Files.createDirectories(dir.resolve("fd"));
        for (int i = 0; i < fds.size(); i++) {
            Files.createSymbolicLink(fd.resolve(Integer.toString(i + 3)), Path.of(fds.get(i)));
        }
        Files.writeString(dir.resolve("cmdline"), cmdline);
    }

    @Test
    void procScanListsOnlyTheUsersListeningProcessesInTheFolder() throws Exception {
        assumeFalse(Os.isWindows(), "symbolic links and unix:uid");
        long uid = ((Number) Files.getAttribute(tmp, "unix:uid")).longValue();
        Path folder = Files.createDirectories(tmp.resolve("app"));
        Path elsewhere = Files.createDirectories(tmp.resolve("other"));
        Path proc = Files.createDirectories(tmp.resolve("proc"));
        Files.createDirectories(proc.resolve("net"));
        String row = "   %d: 00000000:%04X 00000000:0000 %s 00000000:00000000 00:00000000 00000000  %d        0 %d 1 0";
        Files.write(
                proc.resolve("net/tcp"),
                List.of(
                        "  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode",
                        row.formatted(0, 8080, "0A", uid, 424242),
                        row.formatted(1, 9000, "0A", uid, 777),
                        row.formatted(2, 5000, "01", uid, 5555),
                        row.formatted(3, 7000, "0A", uid, 8888)));
        // no tcp6 here: a kernel without IPv6
        Files.createDirectories(folder.resolve("sub"));
        process(
                proc,
                100,
                folder.resolve("sub"),
                List.of("/dev/null", "socket:[424242]", "socket:[8888]"),
                "java\0-jar\0app.jar\0");
        process(proc, 101, elsewhere, List.of("socket:[777]"), "node\0server.js\0");
        process(proc, 102, folder, List.of("pipe:[1]"), "bash\0");
        process(proc, 103, folder, List.of("socket:[777]"), "editora\0");
        process(proc, 104, folder, List.of("socket:[5555]"), "curl\0");
        Files.createDirectories(proc.resolve("self"));

        List<ListeningProcess> found = new ProcListeningScan(proc, uid, 103).scan(folder);
        assertEquals(1, found.size(), () -> "only the java app: " + found);
        ListeningProcess app = found.getFirst();
        assertEquals(100, app.pid());
        assertEquals(List.of(7000, 8080), app.ports(), "every listening socket it holds, ascending");
        assertEquals(List.of("java", "-jar", "app.jar"), app.argv());
        assertEquals(folder.resolve("sub"), app.cwd(), "a folder inside the chat's counts");

        assertTrue(new ProcListeningScan(proc, uid + 1, 103).scan(folder).isEmpty(), "another user's: none");
        assertTrue(new ProcListeningScan(proc, -2, 103).scan(folder).isEmpty(), "no uid known: none");
        Files.write(proc.resolve("net/tcp"), List.of());
        assertTrue(new ProcListeningScan(proc, uid, 103).scan(folder).isEmpty(), "no listening socket: none");
    }

    // --- macOS: lsof -------------------------------------------------------------------------------------------------

    // lsof is the macOS scan, and its fixture paths are POSIX ones: Windows reads "/Users/me/app" as relative to the
    // current drive, so the folder turns into C:\Users\me\app while lsof's cwd stays \Users\me\app\api.
    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the macOS lsof scan, on POSIX fixture paths")
    void lsofScanAsksForCwdsOnlyOfTheListeningProcesses() {
        List<List<String>> asked = new ArrayList<>();
        Map<String, String> answers = Map.of(
                "-iTCP", "p10\ncjava\nn*:8080\np11\ncnode\nn*:3000\np12\ncself\nn*:9\n",
                "cwd", "p10\nfcwd\nn/Users/me/app/api\np11\nfcwd\nn/Users/me/other\n");
        LsofListeningScan scan = new LsofListeningScan(
                argv -> {
                    asked.add(argv);
                    return argv.contains("-iTCP") ? answers.get("-iTCP") : answers.get("cwd");
                },
                pid -> List.of("java", "-jar", "app.jar"),
                "me",
                12);
        List<ListeningProcess> found = scan.scan(Path.of("/Users/me/app"));
        assertEquals(1, found.size());
        assertEquals(
                new ListeningProcess(
                        10, List.of(8080), List.of("java", "-jar", "app.jar"), Path.of("/Users/me/app/api")),
                found.getFirst());
        assertEquals(List.of("lsof", "-nP", "-a", "-u", "me", "-iTCP", "-sTCP:LISTEN", "-Fpcn"), asked.getFirst());
        assertEquals(List.of("lsof", "-a", "-p", "10,11", "-d", "cwd", "-Fpn"), asked.get(1), "not this JVM's");

        asked.clear();
        LsofListeningScan quiet = new LsofListeningScan(
                argv -> {
                    asked.add(argv);
                    return "";
                },
                pid -> List.of(),
                "me",
                1);
        assertTrue(quiet.scan(Path.of("/Users/me/app")).isEmpty());
        assertEquals(1, asked.size(), "nothing listens: no second lsof");
        assertTrue(
                new LsofListeningScan(argv -> "p1\nn*:1\n", pid -> List.of(), "", 0)
                        .scan(Path.of("/x"))
                        .isEmpty(),
                "no user name: nothing");
    }

    // --- Windows: netstat --------------------------------------------------------------------------------------------

    @Test
    void netstatScanMatchesTheFolderInTheCommandLineAndAsksPowerShellOncePerProcess() {
        List<List<String>> asked = new ArrayList<>();
        String[] start = {"t1"};
        String netstat = "  TCP    0.0.0.0:8080   0.0.0.0:0   LISTENING   40\n"
                + "  TCP    0.0.0.0:3000   0.0.0.0:0   LISTENING   41\n"
                + "  TCP    0.0.0.0:445    0.0.0.0:0   LISTENING   4\n"
                + "  TCP    0.0.0.0:9      0.0.0.0:0   LISTENING   99\n";
        NetstatListeningScan scan = new NetstatListeningScan(
                argv -> {
                    asked.add(argv);
                    if (argv.getFirst().equals("netstat")) {
                        return netstat;
                    }
                    return "40\t\"C:\\jdk\\bin\\java.exe\" -jar C:\\work\\app\\target\\app.jar\n41\tnode server.js\n";
                },
                pid -> pid != 4, // the System process is not ours
                pid -> start[0],
                99);
        Path folder = Path.of("C:\\work\\app");
        List<ListeningProcess> found = scan.scan(folder);
        assertEquals(1, found.size(), "node started with a relative path is the known miss");
        assertEquals(40, found.getFirst().pid());
        assertEquals(List.of(8080), found.getFirst().ports());
        assertEquals("C:\\jdk\\bin\\java.exe", found.getFirst().argv().getFirst());
        assertEquals(null, found.getFirst().cwd(), "Windows does not tell");
        assertEquals(2, asked.size(), "netstat, then PowerShell for the user's listening processes");
        assertEquals("powershell.exe", asked.get(1).getFirst());

        asked.clear();
        assertEquals(1, scan.scan(folder).size());
        assertEquals(1, asked.size(), "the command lines are known: PowerShell is not asked again");
        start[0] = "t2";
        asked.clear();
        scan.scan(folder);
        assertEquals(2, asked.size(), "a process id reused since is asked again");
        String script = new String(
                java.util.Base64.getDecoder()
                        .decode(NetstatListeningScan.powershell(List.of(40L, 41L))
                                .getLast()),
                StandardCharsets.UTF_16LE);
        assertTrue(script.contains("ProcessId=40 or ProcessId=41"), script);

        asked.clear();
        NetstatListeningScan none = new NetstatListeningScan(
                argv -> {
                    asked.add(argv);
                    return netstat;
                },
                pid -> false,
                pid -> "",
                99);
        assertEquals(List.of(), none.scan(folder), "none of the listening processes is the user's");
        assertEquals(1, asked.size(), "so PowerShell is not asked");
    }

    @Test
    void aProcessIsTheUsersWhenItsOwnerIsTheUsersName() {
        long self = ProcessHandle.current().pid();
        assertTrue(NetstatListeningScan.mine(self), "this JVM");
        assertTrue(ListeningScan.ownedByMe(ProcessHandle.current()));
        assertFalse(NetstatListeningScan.mine(Long.MAX_VALUE), "no such process");
        assertFalse(ListeningScan.argvOf(ProcessHandle.current()).isEmpty());
    }

    // --- this OS, a real process -------------------------------------------------------------------------------------

    @Test
    void thisOsScanFindsARealServerInTheFolderAndStopEndsIt() throws Exception {
        Path folder = Files.createDirectories(tmp.toRealPath().resolve("server"));
        Path source = folder.resolve("Listen.java");
        Files.writeString(source, """
                public class Listen {
                    public static void main(String[] args) throws Exception {
                        try (var socket = new java.net.ServerSocket(0)) {
                            System.out.println(socket.getLocalPort());
                            System.out.flush();
                            System.in.read();
                        }
                    }
                }
                """);
        // The source by its absolute path: on Windows a process is placed by the folder in its command line.
        Process child = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(), source.toString())
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .start();
        started.add(child);
        BufferedReader out = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8));
        String line = CompletableFuture.supplyAsync(() -> {
                    try {
                        return out.readLine();
                    } catch (IOException e) {
                        return null;
                    }
                })
                .get(120, TimeUnit.SECONDS);
        assertNotNull(line, "the child printed its port");
        int port = Integer.parseInt(line.strip());

        ListeningScan scan = ListeningScan.forThisOs();
        List<ListeningProcess> found = scan.scan(folder);
        ListeningProcess server = found.stream()
                .filter(p -> p.pid() == child.pid())
                .findFirst()
                .orElseThrow(() -> new AssertionError("not found in " + found));
        assertTrue(server.ports().contains(port), () -> server + " listens on " + port);
        assertFalse(server.argv().isEmpty(), "with its command line");
        assertTrue(
                scan.scan(Files.createDirectories(tmp.resolve("elsewhere"))).stream()
                        .noneMatch(p -> p.pid() == child.pid()),
                "not in another folder");
        assertTrue(ListeningScan.NONE.scan(folder).isEmpty(), "the scan of hosts with none");

        ProcessHandle handle = child.toHandle();
        assertTrue(ListeningScan.ownedByMe(handle), "the test's own child is the user's");
        ProcessRegistry.stopHandleTree(handle, 10_000);
        assertTrue(child.waitFor(60, TimeUnit.SECONDS), "it ended on the polite signal, within the grace period");
    }
}
