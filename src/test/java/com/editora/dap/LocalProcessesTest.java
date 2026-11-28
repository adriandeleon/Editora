package com.editora.dap;

import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which running programs Attach to Process lists, and where each listens for a debugger. */
class LocalProcessesTest {

    private static LocalProcesses.Target of(String command, String... args) {
        return LocalProcesses.classify(42, command, List.of(args));
    }

    @Test
    void aJvmListensWhereItsJdwpAgentSays() {
        var t = of(
                "/usr/lib/jvm/jdk-25/bin/java",
                "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005",
                "-cp",
                "app.jar:lib/*",
                "com.example.Main",
                "arg");
        assertEquals(LocalProcesses.Kind.JAVA, t.kind());
        assertEquals("com.example.Main", t.name(), "the classpath is an option's value, not the main class");
        assertEquals("localhost:5005", t.address(), "a wildcard host is this machine");

        assertEquals(
                "127.0.0.1:8000",
                of(
                                "C:\\Java\\bin\\java.exe",
                                "-Xrunjdwp:transport=dt_socket,server=y,address=127.0.0.1:8000",
                                "-jar",
                                "build\\app.jar")
                        .address());
        assertEquals("app.jar", of("javaw", "-jar", "/opt/app.jar").name());
        assertEquals("demo.App", of("java", "-p", "mods", "-m", "demo/demo.App").name());
        assertEquals(
                "localhost:9",
                of("java", "-agentlib:jdwp=server=y,address=[::]:9", "M").address());
    }

    @Test
    void aJvmThatConnectsOutOrChoseItsPortIsNotAttachable() {
        assertFalse(of("java", "-agentlib:jdwp=transport=dt_socket,server=n,address=localhost:5005", "M")
                .attachable());
        assertFalse(of("java", "-agentlib:jdwp=transport=dt_socket,server=y,address=0", "M")
                .attachable());
        assertFalse(of("java", "-agentlib:jdwp=transport=dt_socket,server=y,address=127.0.0.1:0", "M")
                .attachable());
        var plain = of("java", "-Xmx1g", "com.example.Main");
        assertFalse(plain.attachable());
        assertEquals("", plain.address());
        assertEquals("com.example.Main", plain.name());
    }

    @Test
    void nodeListensWhenItsInspectorIsOn() {
        assertEquals(
                "localhost:9229", of("/usr/bin/node", "--inspect", "server.js").address());
        assertEquals("server.js", of("node", "--inspect", "/srv/server.js").name());
        assertEquals(
                "127.0.0.1:9333",
                of("node.exe", "--inspect-brk=127.0.0.1:9333", "a.js").address());
        assertEquals("localhost:9230", of("node", "--inspect-wait=9230", "a.js").address());
        assertEquals(
                "localhost:9444",
                of("node", "--inspect-port=9444", "--inspect", "a.js").address());
        assertFalse(of("node", "--inspect-port=9444", "a.js").attachable(), "a port alone does not listen");
        assertFalse(of("node", "--inspect=0", "a.js").attachable(), "a port chosen when it starts is unknown");
        assertFalse(of("node", "--inspect-brk=127.0.0.1:0", "a.js").attachable());
        assertEquals("", of("node", "--inspect=0", "a.js").address());
        assertFalse(of("node", "a.js").attachable());
    }

    @Test
    void pythonListensWhenDebugpyDoes() {
        var t = of("/usr/bin/python3.13", "-m", "debugpy", "--listen", "0.0.0.0:5678", "--wait-for-client", "app.py");
        assertEquals(LocalProcesses.Kind.PYTHON, t.kind());
        assertEquals("localhost:5678", t.address());
        assertEquals("app.py", t.name());
        assertEquals(
                "web",
                of("python", "-m", "debugpy", "--listen", "5678", "-m", "web").name());
        assertEquals(
                "localhost:5678",
                of("pythonw.exe", "-m", "debugpy", "--listen", "5678", "x.py").address());
        assertFalse(of("python3", "-m", "debugpy", "--connect", "5678", "x.py").attachable(), "it connects out");
        var plain = of("python3", "-X", "frozen_modules=off", "tool.py");
        assertFalse(plain.attachable());
        assertEquals("tool.py", plain.name(), "-X takes a value");
        assertEquals("pytest", of("python3", "-m", "pytest", "-q").name());
    }

    @Test
    void debugpysOwnHelpersAreNotListed() {
        // `debugpy --listen` runs its adapter beside the program: not a program to attach to (seen as a
        // "Python · not started for debugging" row named "adapter").
        assertNull(of(
                "/usr/bin/python3",
                "/home/ada/.local/lib/python3.13/site-packages/debugpy/adapter",
                "--for-server",
                "40141",
                "--host",
                "127.0.0.1",
                "--port",
                "5678",
                "--server-access-token",
                "55b2"));
        assertNull(of("python3", "C:\\py\\Lib\\site-packages\\debugpy\\adapter\\__main__.py", "--port", "5678"));
        assertNull(of("python3", "-m", "debugpy.adapter", "--port", "5678"), "an editor's own adapter");
        assertNull(of("python3", "/x/site-packages/debugpy/launcher", "53000", "--", "app.py"));
        assertNull(of("python3", "-m", "debugpy.launcher", "53000", "--", "app.py"));
        var program = of("/usr/bin/python3", "-m", "debugpy", "--listen", "5678", "worker.py");
        assertEquals("localhost:5678", program.address(), "the program itself is still listed");
    }

    @Test
    void debugpyRunByItsFolderListensToo() {
        var t = of("python3", "/x/site-packages/debugpy", "--listen", "127.0.0.1:5679", "app.py");
        assertEquals("127.0.0.1:5679", t.address());
        assertEquals("app.py", t.name());
        var main = of("python3", "/x/site-packages/debugpy/__main__.py", "--listen", "5680", "app.py");
        assertEquals("localhost:5680", main.address());
        var connected = of("python3", "/x/site-packages/debugpy", "--connect", "127.0.0.1:5678", "app.py");
        assertFalse(connected.attachable(), "it connects out");
        assertEquals("app.py", connected.name());
    }

    @Test
    void debugpyPartReadsScriptPaths() {
        assertEquals("", LocalProcesses.debugpyPart("/x/debugpy"));
        assertEquals("", LocalProcesses.debugpyPart("/x/debugpy/"));
        assertEquals("", LocalProcesses.debugpyPart("/x/debugpy/__main__.py"));
        assertEquals("adapter", LocalProcesses.debugpyPart("/x/debugpy/adapter"));
        assertEquals("launcher", LocalProcesses.debugpyPart("C:\\x\\debugpy\\launcher\\__main__.py"));
        assertNull(LocalProcesses.debugpyPart("app.py"));
        assertNull(LocalProcesses.debugpyPart("/x/debugpy/adapter.py"));
        assertNull(LocalProcesses.debugpyPart("/x/adapter"));
        assertNull(LocalProcesses.debugpyPart("__main__.py"));
    }

    @Test
    void otherProgramsAreNotListed() {
        assertNull(of("/bin/bash", "-c", "java -version"));
        assertNull(of("/usr/bin/javac", "A.java"));
        assertNull(of("", ""));
    }

    @Test
    void addressesAndWindowsCommandLines() {
        assertArrayEquals(new String[] {"localhost", "5005"}, LocalProcesses.hostPort("5005"));
        assertArrayEquals(new String[] {"::1", "5005"}, LocalProcesses.hostPort("[::1]:5005"));
        assertArrayEquals(new String[] {"build.test", "8000"}, LocalProcesses.hostPort("build.test:8000"));
        assertNull(LocalProcesses.hostPort("[::1]5005"));
        assertEquals(
                List.of("C:\\Program Files\\Java\\bin\\java.exe", "-cp", "a b.jar", "Main"),
                LocalProcesses.splitWindows("\"C:\\Program Files\\Java\\bin\\java.exe\" -cp \"a b.jar\"  Main"));
        assertEquals(
                Map.of(12L, "java -jar a.jar", 30L, "node --inspect x.js"),
                LocalProcesses.parseWindowsList("12\tjava -jar a.jar\r\nWARNING: x\n30\tnode --inspect x.js\n"));
    }

    @Test
    void theWindowsListGoesToPowerShellEncodedSoItsQuotesSurvive() {
        String encoded = LocalProcesses.encoded(LocalProcesses.WINDOWS_LIST);
        assertTrue(encoded.matches("[A-Za-z0-9+/=]+"), "nothing for the Windows launcher to quote");
        assertEquals(
                LocalProcesses.WINDOWS_LIST,
                new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_16LE));
    }

    @Test
    void listeningProgramsComeFirst() {
        var idle = new LocalProcesses.Target(1, LocalProcesses.Kind.JAVA, "B", "localhost", 0);
        var node = new LocalProcesses.Target(2, LocalProcesses.Kind.NODE, "a.js", "localhost", 9229);
        var java = new LocalProcesses.Target(3, LocalProcesses.Kind.JAVA, "Z", "localhost", 5005);
        assertEquals(List.of(java, node, idle), LocalProcesses.sorted(List.of(idle, node, java)));
    }

    /** A real JVM listening for a debugger is found by its command line — on Windows through Win32_Process. */
    @Test
    void aRunningJvmListeningForADebuggerIsFound(@TempDir Path dir) throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Path source = dir.resolve("Sleeper.java");
        Files.writeString(
                source,
                "class Sleeper { public static void main(String[] a) throws Exception {"
                        + " synchronized (Sleeper.class) { Sleeper.class.wait(60_000); } } }"); // a minute, idle
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(
                        java,
                        "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:" + port,
                        source.toString())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            // Another process starting up: nothing in this JVM says when it is listening, so the scan is repeated.
            LocalProcesses.Target[] seen = new LocalProcesses.Target[1];
            Await.holdsWithin(
                    () -> {
                        for (LocalProcesses.Target t : LocalProcesses.scan()) {
                            if (t.pid() == p.pid()) {
                                seen[0] = t;
                            }
                        }
                        return seen[0] != null;
                    },
                    Duration.ofSeconds(20));
            LocalProcesses.Target found = seen[0];
            assertTrue(found != null, "the JVM is listed");
            assertEquals(LocalProcesses.Kind.JAVA, found.kind());
            assertEquals("127.0.0.1:" + port, found.address());
            long self = ProcessHandle.current().pid();
            assertTrue(LocalProcesses.scan().stream().noneMatch(t -> t.pid() == self), "never this program");
        } finally {
            p.destroyForcibly();
            p.waitFor(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void aGoProgramIsAttachableByItsProcessIdWithNoAddress() {
        var go = new LocalProcesses.Target(4, LocalProcesses.Kind.GO, "server", "", 0);
        assertTrue(go.attachable());
        assertEquals("", go.address());
        var idle = new LocalProcesses.Target(1, LocalProcesses.Kind.JAVA, "B", "localhost", 0);
        assertEquals(List.of(go, idle), LocalProcesses.sorted(List.of(idle, go)), "attachable first");
        assertNull(LocalProcesses.classify(5, "/usr/local/bin/server", List.of()), "not told by its command line");
    }

    @Test
    void rustAndNativeProgramsAreAttachedByProcessId() {
        for (LocalProcesses.Kind kind : List.of(LocalProcesses.Kind.RUST, LocalProcesses.Kind.NATIVE)) {
            var t = new LocalProcesses.Target(7, kind, "app", "", 0);
            assertTrue(t.attachable(), kind.toString());
            assertTrue(kind.byPid());
        }
        assertFalse(LocalProcesses.Kind.JAVA.byPid());
        assertEquals(LocalProcesses.Kind.GO, LocalProcesses.programKind(ProgramFiles.Kind.GO));
        assertEquals(LocalProcesses.Kind.RUST, LocalProcesses.programKind(ProgramFiles.Kind.RUST));
        assertEquals(LocalProcesses.Kind.NATIVE, LocalProcesses.programKind(ProgramFiles.Kind.NATIVE));
    }

    @Test
    void aJavaProcessIsNamedByItsJarModuleOrMainClassPastTheOptionsValues() {
        assertEquals("app.jar", of("/jdk/bin/java", "-jar", "/opt/app.jar").name());
        assertEquals("java", of("java", "-jar").name(), "-jar without its file");
        assertEquals("com.shop.Main", of("java", "-m", "shop/com.shop.Main").name());
        assertEquals("shop", of("java", "--module", "shop").name());
        assertEquals("java", of("java", "-m").name());
        assertEquals(
                "p.Main",
                of("javaw.exe", "-cp", "a.jar", "--add-opens", "x/y=z", "p.Main")
                        .name());
        LocalProcesses.Target old = of("java", "-Xrunjdwp:transport=dt_socket,server=y,address=4000", "p.M");
        assertEquals(4000, old.port());
        LocalProcesses.Target out = of("java", "-agentlib:jdwp=transport=dt_socket,server=n,address=4000", "p.M");
        assertEquals(0, out.port(), "connects out: nothing to attach to");
        assertEquals("localhost", out.host());
    }

    @Test
    void jdwpOptionsWithoutAServerAddressOrWithABadPortOfferNothing() {
        int[] port = new int[1];
        assertNull(LocalProcesses.jdwp("server=y", port));
        assertNull(LocalProcesses.jdwp("server=y,address=", port));
        assertNull(LocalProcesses.jdwp("server=y,address=[::1", port));
        assertNull(LocalProcesses.jdwp("server=y,address=host:0", port));
        assertNull(LocalProcesses.jdwp("server=y,address=host:70000", port));
        assertNull(LocalProcesses.jdwp("server=y,address=host:http", port));
        assertEquals("box", LocalProcesses.jdwp("odd, server = Y ,address=box:5005", port));
        assertEquals(5005, port[0]);
    }

    @Test
    void aNodeProcessListensOnlyWithAnInspectFlag() {
        LocalProcesses.Target plain = of("/usr/bin/nodejs", "--inspect-port=9300", "server.js");
        assertEquals("server.js", plain.name());
        assertEquals(0, plain.port(), "--inspect-port alone does not listen");
        LocalProcesses.Target brk = of("node", "--inspect-brk=0.0.0.0:9301", "a.js", "b.js");
        assertEquals("a.js", brk.name(), "the first script names it");
        assertEquals(9301, brk.port());
        assertEquals("localhost", brk.host());
        assertEquals(0, of("node", "--inspect=0", "a.js").port(), "a port chosen at start");
        assertEquals(9229, of("node", "--inspect=", "a.js").port(), "no value: the default port");
        assertEquals(9229, of("node", "--inspect-wait=nope", "a.js").port(), "a bad value: the default port");
        assertEquals("node", of("node", "--inspect").name());
        assertEquals(9229, of("node", "--inspect").port());
    }

    @Test
    void aPythonProcessIsNamedByItsModuleOrScriptAndDebugpysHelpersAreNoProgram() {
        assertEquals("http.server", of("python3.12", "-m", "http.server").name());
        assertEquals("python", of("python", "-m").name());
        assertNull(of("python", "-m", "debugpy.adapter"));
        LocalProcesses.Target listening = of("pythonw", "-m", "debugpy", "--listen", "[::1]:5678", "-m", "app");
        assertEquals("app", listening.name());
        assertEquals(5678, listening.port());
        assertEquals("::1", listening.host());
        assertEquals(0, of("python", "-m", "debugpy", "--listen", "0", "a.py").port());
        assertEquals(
                0, of("python", "-m", "debugpy", "--connect", "5678", "a.py").port());
        assertEquals(
                "a.py",
                of("python", "-m", "debugpy", "--configure-subProcess", "x", "a.py")
                        .name());
        assertEquals(
                "a.py",
                of("python", "-X", "dev", "-W", "ignore", "--log-to", "/l", "a.py")
                        .name());
        assertEquals("-c", of("python", "-c", "print(1)").name());
        assertEquals(
                "a.py",
                of("python", "/x/debugpy/__main__.py", "--listen", "5678", "a.py")
                        .name());
        assertNull(of("python", "/x/debugpy/launcher/__main__.py"));
        assertEquals("5", of("python", "--listen", "5", "a.py").name(), "--listen is debugpy's only after debugpy");
        assertNull(of("ruby", "a.rb"));
    }

    @Test
    void debugpysPartsAreTheirFoldersOrMainFiles() {
        assertEquals("", LocalProcesses.debugpyPart("C:\\py\\debugpy"));
        assertEquals("adapter", LocalProcesses.debugpyPart("/x/debugpy/adapter"));
        assertNull(LocalProcesses.debugpyPart("/x/other/adapter"));
        assertNull(LocalProcesses.debugpyPart("adapter"));
        assertNull(LocalProcesses.debugpyPart("/"));
        assertNull(LocalProcesses.debugpyPart("__main__.py"));
        assertNull(LocalProcesses.debugpyPart("/x/debugpy/server"));
    }

    @Test
    void hostsAndPortsInEveryFormAProgramWrites() {
        assertNull(LocalProcesses.hostPort("  "));
        assertNull(LocalProcesses.hostPort("[::1]"));
        assertNull(LocalProcesses.hostPort("[::1]x5"));
        assertArrayEquals(new String[] {"localhost", "5"}, LocalProcesses.hostPort("[::]:5"));
        assertArrayEquals(new String[] {"localhost", "5"}, LocalProcesses.hostPort(":5"));
        assertArrayEquals(new String[] {"localhost", "5"}, LocalProcesses.hostPort("*:5"));
        assertArrayEquals(new String[] {"h", "5"}, LocalProcesses.hostPort("h:5"));
        assertArrayEquals(new String[] {"localhost", "5"}, LocalProcesses.hostPort("5"));
    }

    @Test
    void aWindowsListAndCommandLineReadAsWindowsWritesThem() {
        Map<Long, String> list = LocalProcesses.parseWindowsList("12\tjava -jar a.jar\r\nwarning\n\tx\nabc\tdef\n");
        assertEquals(Map.of(12L, "java -jar a.jar"), list);
        assertEquals(List.of("java", "", "-cp", "a b", "x"), LocalProcesses.splitWindows("java \"\" -cp \"a b\"  x "));
        assertEquals(List.of(), LocalProcesses.splitWindows("   "));
        assertEquals("python3", LocalProcesses.program(" C:\\Py\\python3.EXE "));
        assertEquals("", LocalProcesses.program(null));
    }
}
