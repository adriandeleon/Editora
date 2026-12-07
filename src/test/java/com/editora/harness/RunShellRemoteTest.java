package com.editora.harness;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.process.ExecSpec;
import com.editora.process.ExecTarget;
import com.editora.process.PortForward;
import com.editora.process.RemoteProcess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** run_shell in a remote project: on the folder's own target (SSH, WSL, container), stopped there, said as such. */
class RunShellRemoteTest {

    private final Path folder = Path.of("/srv/shop").toAbsolutePath();

    /** A remote program: its output, and whether it ends by itself or only when signalled. */
    static final class FakeRemote extends RemoteProcess {
        final List<Boolean> signals = new CopyOnWriteArrayList<>();
        private final CountDownLatch done = new CountDownLatch(1);
        private final InputStream out;
        private final boolean lost;
        private volatile int exit;

        FakeRemote(String output, int exitCode, boolean runsUntilSignalled, boolean lost) {
            this.out = new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8));
            this.lost = lost;
            this.exit = exitCode;
            if (!runsUntilSignalled) {
                done.countDown();
            }
        }

        @Override
        public String targetId() {
            return "dev@build-box:22";
        }

        @Override
        public long remotePid() {
            return 4242;
        }

        @Override
        public void signalTree(boolean force) {
            signals.add(force);
            exit = force ? 137 : 143;
            done.countDown();
        }

        @Override
        public boolean connectionLost() {
            return lost;
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return out;
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            done.await();
            return exit;
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            return done.await(timeout, unit);
        }

        @Override
        public int exitValue() {
            if (done.getCount() > 0) {
                throw new IllegalThreadStateException("running");
            }
            return exit;
        }
    }

    /** A remote target that hands out {@code process} and keeps what it was asked to start. */
    static final class FakeTarget implements ExecTarget {
        final List<ExecSpec> started = new CopyOnWriteArrayList<>();
        final boolean available;
        final RemoteProcess process;

        FakeTarget(boolean available, RemoteProcess process) {
            this.available = available;
            this.process = process;
        }

        @Override
        public String id() {
            return "dev@build-box:22";
        }

        @Override
        public boolean isLocal() {
            return false;
        }

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public Process start(ExecSpec spec) {
            started.add(spec);
            return process;
        }

        @Override
        public String toTargetPath(Path path) {
            return path == null ? "" : path.toString();
        }

        @Override
        public Path toPath(String targetPath) {
            return Path.of(targetPath);
        }

        @Override
        public PortForward forwardLocal(String host, int port) {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    void aCommandRunsOnTheFoldersHostWithStderrJoinedAndPlainOutput() throws Exception {
        FakeTarget target =
                new FakeTarget(true, new FakeRemote("built 3 modules\nwarning: deprecated\n", 0, false, false));
        String result = RunTools.run("mvn -q package", folder, 30, () -> false, target);
        assertTrue(result.startsWith("Exit code 0 on dev@build-box:22 ("), result);
        assertTrue(result.contains("built 3 modules\nwarning: deprecated"), result);
        ExecSpec spec = target.started.get(0);
        assertEquals(List.of("sh", "-c", "exec 2>&1\nmvn -q package"), spec.argv());
        assertEquals(folder, spec.workingDir());
        assertEquals("dumb", spec.env().get("TERM"));
        assertEquals("cat", spec.env().get("GIT_PAGER"));
        assertEquals(ExecSpec.Locale.USER, spec.locale());
    }

    @Test
    void stopEndsTheWholeTreeOnTheTarget() throws Exception {
        FakeRemote running = new FakeRemote("", 0, true, false);
        String result = RunTools.run("sleep 600", folder, 30, () -> true, new FakeTarget(true, running));
        assertTrue(result.startsWith("Stopped by the user. on dev@build-box:22"), result);
        assertEquals(List.of(true, true), running.signals, "signalTree(true), then destroyForcibly's");
    }

    @Test
    void aLostConnectionIsSaidNotTakenForAnExitCode() throws Exception {
        String result = RunTools.run(
                "make", folder, 30, () -> false, new FakeTarget(true, new FakeRemote("partial\n", -1, false, true)));
        assertTrue(result.startsWith("The connection to dev@build-box:22 was lost"), result);
        assertTrue(result.contains("partial"), result);
    }

    @Test
    void aTargetThatCannotRunSaysWhy() {
        Tool.Failure f = assertThrows(
                Tool.Failure.class, () -> RunTools.run("ls", folder, 30, () -> false, new FakeTarget(false, null)));
        assertEquals("Could not start the command on dev@build-box:22: not connected", f.getMessage());
    }
}
