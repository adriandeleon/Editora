package com.editora.dap.jvm;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.tools.ToolProvider;

import com.editora.test.TestDebug;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.debug.ContinueArguments;
import org.eclipse.lsp4j.debug.ExitedEventArguments;
import org.eclipse.lsp4j.debug.InitializeRequestArguments;
import org.eclipse.lsp4j.debug.NextArguments;
import org.eclipse.lsp4j.debug.OutputEventArguments;
import org.eclipse.lsp4j.debug.PauseArguments;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.Source;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.eclipse.lsp4j.debug.StackFrame;
import org.eclipse.lsp4j.debug.StackTraceArguments;
import org.eclipse.lsp4j.debug.StoppedEventArguments;
import org.eclipse.lsp4j.debug.TerminatedEventArguments;
import org.eclipse.lsp4j.debug.launch.DSPLauncher;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.debug.services.IDebugProtocolServer;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The JVM adapter's event loop and session end: every stop's suspension is
 * undone by one Continue (several threads at one breakpoint, a pause while stopped), any stop ends a step under
 * way, a step onto a breakpoint's line is one stop, and a connection that closes leaves an attached JVM running.
 */
class JvmDebugAdapterEventLoopTest {

    private static final long WAIT = 60;

    private static final class Client implements IDebugProtocolClient {
        final BlockingQueue<StoppedEventArguments> stops = new LinkedBlockingQueue<>();
        final CompletableFuture<Void> initialized = new CompletableFuture<>();
        final CompletableFuture<Void> terminated = new CompletableFuture<>();
        final CompletableFuture<Integer> exited = new CompletableFuture<>();
        final StringBuffer output = new StringBuffer();

        @Override
        public void initialized() {
            initialized.complete(null);
        }

        @Override
        public void stopped(StoppedEventArguments args) {
            stops.add(args);
        }

        @Override
        public void output(OutputEventArguments args) {
            output.append(args.getOutput());
        }

        @Override
        public void exited(ExitedEventArguments args) {
            exited.complete(args.getExitCode());
        }

        @Override
        public void terminated(TerminatedEventArguments args) {
            terminated.complete(null);
        }
    }

    private record Session(Client client, IDebugProtocolServer server, Socket socket) {}

    private static Session open() throws Exception {
        int port = JvmDebugServer.start(new JvmDebugAdapter());
        Socket socket = new Socket(InetAddress.getLoopbackAddress(), port);
        Client client = new Client();
        Launcher<IDebugProtocolServer> launcher =
                DSPLauncher.createClientLauncher(client, socket.getInputStream(), socket.getOutputStream());
        launcher.startListening();
        IDebugProtocolServer server = launcher.getRemoteProxy();
        InitializeRequestArguments init = new InitializeRequestArguments();
        init.setAdapterID("editora-jvm");
        init.setLinesStartAt1(true);
        init.setPathFormat("path");
        init.setSupportsRunInTerminalRequest(false);
        server.initialize(init).get(WAIT, TimeUnit.SECONDS);
        return new Session(client, server, socket);
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    /** {@code p/<name>.java} under {@code dir}, compiled with debug information to {@code dir/out}. */
    private static Path compile(Path dir, String name, String program) throws Exception {
        Path source = Files.createDirectories(dir.resolve("p")).resolve(name + ".java");
        Files.writeString(source, program);
        var javac = ToolProvider.getSystemJavaCompiler();
        assertNotNull(javac, "tests run on a JDK");
        assertEquals(
                0, javac.run(null, null, null, "-g", "-d", dir.resolve("out").toString(), source.toString()));
        return source;
    }

    /** Launches {@code p.<name>} with breakpoints at {@code lines} of {@code source}. */
    private static void launch(Session s, Path dir, Path source, String name, int... lines) throws Exception {
        Map<String, Object> launch = Map.of(
                "argv",
                List.of(java(), "-cp", dir.resolve("out").toString(), "p." + name),
                "cwd",
                dir.toString(),
                "language",
                "java",
                "sourceRoots",
                List.of(dir.toString()),
                "connectTimeoutMs",
                30_000);
        CompletableFuture<Void> launched = s.server().launch(launch);
        s.client().initialized.get(WAIT, TimeUnit.SECONDS);
        breakAt(s.server(), source, lines);
        s.server().configurationDone(null);
        launched.get(WAIT, TimeUnit.SECONDS);
    }

    private static void breakAt(IDebugProtocolServer server, Path file, int... lines) throws Exception {
        SetBreakpointsArguments bps = new SetBreakpointsArguments();
        Source source = new Source();
        source.setPath(file.toString());
        bps.setSource(source);
        SourceBreakpoint[] wanted = new SourceBreakpoint[lines.length];
        for (int i = 0; i < lines.length; i++) {
            wanted[i] = new SourceBreakpoint();
            wanted[i].setLine(lines[i]);
        }
        bps.setBreakpoints(wanted);
        server.setBreakpoints(bps).get(WAIT, TimeUnit.SECONDS);
    }

    private static StoppedEventArguments nextStop(Session s) throws InterruptedException {
        StoppedEventArguments stop = s.client().stops.poll(WAIT, TimeUnit.SECONDS);
        assertNotNull(stop, () -> "a stop arrives: " + s.client().output);
        return stop;
    }

    /** Waits for {@code text} in the program's output, which its pump forwards after the exit may be told. */
    private static void awaitOutput(Session s, String text) throws InterruptedException {
        Await.until(() -> s.client().output.toString().contains(text), "output " + text);
    }

    private static int line(Session s, int threadId) throws Exception {
        StackTraceArguments st = new StackTraceArguments();
        st.setThreadId(threadId);
        StackFrame[] frames =
                s.server().stackTrace(st).get(WAIT, TimeUnit.SECONDS).getStackFrames();
        assertTrue(frames.length > 0);
        return frames[0].getLine();
    }

    private static void resume(Session s, int threadId) throws Exception {
        ContinueArguments cont = new ContinueArguments();
        cont.setThreadId(threadId);
        s.server().continue_(cont).get(WAIT, TimeUnit.SECONDS);
    }

    /**
     * Four threads, started once, hit {@code hit()} together in each of 12 rounds; none ends until every hit is in.
     * With a thread per hit, the debugged JVM itself once crashed on a loaded machine: SIGSEGV in
     * {@code JvmtiEnvThreadState::set_agent_thread_local_storage_data}, exit 134. Most likely a thread that ends while
     * another thread's breakpoint suspends the whole VM: the JDWP agent meets it in the suspend-all after it left the
     * agent's list of running threads, and sets its thread-local storage while HotSpot tears its JVMTI state down.
     * Nothing the adapter does can prevent that, and thread ends are not what this program is for.
     */
    private static final String RACE = """
            package p;
            import java.util.concurrent.CyclicBarrier;
            public class Race {
                static final java.util.concurrent.atomic.AtomicInteger hits =
                        new java.util.concurrent.atomic.AtomicInteger();
                static volatile int go = -1;
                public static void main(String[] args) throws Exception {
                    CyclicBarrier ready = new CyclicBarrier(5);
                    CyclicBarrier hit = new CyclicBarrier(5);
                    Thread[] ts = new Thread[4];
                    for (int i = 0; i < ts.length; i++) {
                        ts[i] = new Thread(() -> {
                            try {
                                for (int round = 0; round < 12; round++) {
                                    ready.await();
                                    while (go != round) {
                                        Thread.onSpinWait(); // all on a core at once: they reach hit() together
                                    }
                                    hit();
                                    hit.await(); // the last round's included: no thread ends before every hit
                                }
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        });
                        ts[i].start();
                    }
                    for (int round = 0; round < 12; round++) {
                        ready.await();
                        go = round;
                        hit.await();
                    }
                    for (Thread t : ts) {
                        t.join();
                    }
                    System.out.println("done " + hits);
                }
                static void hit() {
                    hits.incrementAndGet();
                }
            }
            """;

    /** The 1-based line of {@code program} that holds {@code text}. */
    private static int lineOf(String program, String text) {
        List<String> lines = program.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(text)) {
                return i + 1;
            }
        }
        throw new AssertionError("no line holds " + text);
    }

    /**
     * Threads released at once hit one breakpoint together: their stops' event sets each suspend the whole VM. A
     * client continues once per time it shows the program stopped (stops that arrive together are one), and the
     * program still runs to its end — one resume used to undo only one of the suspensions, leaving it frozen.
     */
    @Test
    void stopsThatArriveTogetherAreAllUndoneByOneContinue(@TempDir Path dir) throws Exception {
        Path source = compile(dir, "Race", RACE);
        Session s = open();
        try {
            launch(s, dir, source, "Race", lineOf(RACE, "hits.incrementAndGet()"));
            int continues = 0;
            long quietSince = System.nanoTime();
            while (!s.client().exited.isDone()) {
                StoppedEventArguments stop = s.client().stops.poll(100, TimeUnit.MILLISECONDS);
                if (stop == null) {
                    if (System.nanoTime() - quietSince > TimeUnit.SECONDS.toNanos(20)) {
                        break; // neither a stop nor the end: frozen
                    }
                    continue;
                }
                quietSince = System.nanoTime();
                // The stops that came with it are the same stopped program, shown once.
                while (s.client().stops.poll(50, TimeUnit.MILLISECONDS) != null) {
                    // drained
                }
                resume(s, stop.getThreadId());
                continues++;
            }
            assertEquals(
                    0,
                    s.client().exited.get(WAIT, TimeUnit.SECONDS),
                    () -> "the program ran to its end: " + s.client().output);
            s.client().terminated.get(WAIT, TimeUnit.SECONDS);
            awaitOutput(s, "done 48");
            assertTrue(continues > 0);
        } finally {
            s.socket().close();
        }
    }

    private static final String CUT = """
            package p;
            public class Cut {
                public static void main(String[] args) {
                    int a = foo();
                    int b = a + 1;
                    System.out.println("b=" + b);
                    int c = b + 1;
                    System.out.println("c=" + c);
                }
                static int foo() {
                    return 41;
                }
            }
            """;

    /**
     * Step Over a call into a method with a breakpoint stops at that breakpoint; the next Continue runs to the next
     * breakpoint (the step is over), not to the line after the call. A step onto a line with a breakpoint is one
     * stop, not one for the step and one for the breakpoint.
     */
    @Test
    void aStopEndsTheStepUnderWayAndAStepOntoABreakpointIsOneStop(@TempDir Path dir) throws Exception {
        Path source = compile(dir, "Cut", CUT);
        Session s = open();
        try {
            launch(s, dir, source, "Cut", 4, 11, 7, 8);
            StoppedEventArguments first = nextStop(s);
            assertEquals("breakpoint", first.getReason());
            assertEquals(4, line(s, first.getThreadId()));

            NextArguments over = new NextArguments();
            over.setThreadId(first.getThreadId());
            s.server().next(over).get(WAIT, TimeUnit.SECONDS);
            StoppedEventArguments inFoo = nextStop(s);
            assertEquals("breakpoint", inFoo.getReason());
            assertEquals(11, line(s, inFoo.getThreadId()));

            resume(s, inFoo.getThreadId());
            StoppedEventArguments atC = nextStop(s);
            assertEquals("breakpoint", atC.getReason(), "the cut-short step is no longer under way");
            assertEquals(7, line(s, atC.getThreadId()));

            over.setThreadId(atC.getThreadId());
            s.server().next(over).get(WAIT, TimeUnit.SECONDS);
            StoppedEventArguments onto = nextStop(s);
            assertEquals("breakpoint", onto.getReason(), "the breakpoint is the stop shown");
            assertEquals(8, line(s, onto.getThreadId()));
            assertNull(s.client().stops.poll(1, TimeUnit.SECONDS), "one stop for the step and the breakpoint");

            resume(s, onto.getThreadId());
            assertEquals(0, s.client().exited.get(WAIT, TimeUnit.SECONDS));
            awaitOutput(s, "c=43");
            assertTrue(s.client().stops.isEmpty(), () -> "no stop left over: " + s.client().stops);
        } finally {
            s.socket().close();
        }
    }

    /** A Pause while stopped at a breakpoint, then one Continue: the program runs on to its end. */
    @Test
    void aPauseWhileStoppedIsUndoneByTheSameContinue(@TempDir Path dir) throws Exception {
        Path source = compile(dir, "Cut", CUT);
        Session s = open();
        try {
            launch(s, dir, source, "Cut", 5);
            StoppedEventArguments hit = nextStop(s);
            PauseArguments pause = new PauseArguments();
            pause.setThreadId(hit.getThreadId());
            s.server().pause(pause).get(WAIT, TimeUnit.SECONDS);
            assertEquals("pause", nextStop(s).getReason());
            resume(s, hit.getThreadId());
            assertEquals(0, s.client().exited.get(WAIT, TimeUnit.SECONDS));
        } finally {
            s.socket().close();
        }
    }

    /**
     * The client's connection closes without a disconnect (the window closed, Editora quit): the JVM it attached
     * to is someone else's and runs on, never exited.
     */
    @Test
    void aClosedConnectionLeavesAnAttachedJvmRunning(@TempDir Path dir) throws Exception {
        compile(dir, "Wait", """
                package p;
                public class Wait {
                    public static void main(String[] args) throws Exception {
                        System.in.read(); // runs on until the test says so, after the connection closed
                        System.out.println("x=7");
                    }
                }
                """);
        Process program = new ProcessBuilder(
                        java(),
                        "-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:0",
                        "-cp",
                        dir.resolve("out").toString(),
                        "p.Wait")
                .redirectErrorStream(true)
                .start();
        try {
            BufferedReader out =
                    new BufferedReader(new InputStreamReader(program.getInputStream(), StandardCharsets.UTF_8));
            int port = TestDebug.jdwpPort(out.readLine());
            assertTrue(port > 0, "the JVM says where it listens");
            Session s = open();
            CompletableFuture<Void> attached = s.server()
                    .attach(Map.of("hostName", "127.0.0.1", "port", port, "cwd", dir.toString(), "language", "java"));
            s.client().initialized.get(WAIT, TimeUnit.SECONDS);
            s.server().configurationDone(null).get(WAIT, TimeUnit.SECONDS);
            attached.get(WAIT, TimeUnit.SECONDS);
            s.socket().close(); // no disconnect: the adapter is disposed as its connection ends
            // The adapter is disposed once its server sees the connection end; an exit would end the program within
            // this wait. Then the program is let go.
            // No witness that the disposal is over: this can only false-pass (an exit later than the wait).
            assertFalse(
                    Await.holdsWithin(() -> !program.isAlive(), java.time.Duration.ofSeconds(2)),
                    "the program ended with the debugger's connection");
            try {
                program.getOutputStream().write('\n');
                program.getOutputStream().flush();
            } catch (java.io.IOException e) {
                // ended already: the assertions below say so
            }

            String line;
            do {
                line = out.readLine(); // (the agent's own lines come first)
            } while (line != null && !line.startsWith("x="));
            assertEquals("x=7", line, "the attached program carries on");
            assertTrue(program.waitFor(WAIT, TimeUnit.SECONDS));
            assertEquals(0, program.exitValue(), "never exited by the debugger");
        } finally {
            program.destroyForcibly();
        }
    }
}
