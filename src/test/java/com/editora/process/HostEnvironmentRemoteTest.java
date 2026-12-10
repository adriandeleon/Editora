package com.editora.process;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.editora.run.HostEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link HostEnvironment} reads a remote host's variables there, not this machine's. */
class HostEnvironmentRemoteTest {

    @BeforeEach
    void allowRemoteExecution() {
        ExecTargets.setRemoteEnabled(() -> true);
    }

    @AfterEach
    void restoreTheDefault() {
        ExecTargets.setRemoteEnabled(null);
    }

    private static final class Host implements ExecTarget {
        final List<List<String>> started = new CopyOnWriteArrayList<>();
        final List<ExecSpec.Locale> locales = new CopyOnWriteArrayList<>();
        private final String id;
        private final FileSystem owned;
        private final Supplier<Process> reply;

        Host(String id, FileSystem owned, Supplier<Process> reply) {
            this.id = id;
            this.owned = owned;
            this.reply = reply;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public boolean isLocal() {
            return false;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public Process start(ExecSpec spec) {
            started.add(spec.argv());
            locales.add(spec.locale());
            return reply.get();
        }

        @Override
        public PortForward forwardLocal(String host, int port) throws IOException {
            throw new IOException("no");
        }

        @Override
        public String toTargetPath(Path path) {
            return path.toString();
        }

        @Override
        public Path toPath(String targetPath) {
            return owned.getPath(targetPath);
        }
    }

    @Test
    void theHostsOwnVariablesAreReadThereAndReusedForAMinute(@TempDir Path dir) throws Exception {
        try (FileSystem zip = NonDefaultPaths.open(dir)) {
            Host host = new Host(
                    "deploy@host-env-test:22",
                    zip,
                    () -> FakeRemoteProcess.finished(0, "PORT=9300\nSPRING_PROFILES_ACTIVE=prod\n", ""));
            ExecTargets.Resolver resolver = path -> path.getFileSystem() == zip ? host : null;
            ExecTargets.register(resolver);
            try {
                Path remote = zip.getPath("/srv/app");
                assertEquals(Map.of("PORT", "9300", "SPRING_PROFILES_ACTIVE", "prod"), HostEnvironment.read(remote));
                assertEquals(List.of(List.of("env")), host.started, "env, run on the host");
                assertEquals(List.of(ExecSpec.Locale.USER), host.locales, "in the locale the app runs in");

                HostEnvironment.read(remote);
                assertEquals(1, host.started.size(), "read once a minute at most");
            } finally {
                ExecTargets.unregister(resolver);
            }
        }
    }

    @Test
    void aHostThatCannotSayGivesNoVariables(@TempDir Path dir) throws Exception {
        try (FileSystem zip = NonDefaultPaths.open(dir)) {
            Host host = new Host(
                    "deploy@host-env-fails:22", zip, () -> FakeRemoteProcess.finished(127, "", "env: not found\n"));
            ExecTargets.Resolver resolver = path -> path.getFileSystem() == zip ? host : null;
            ExecTargets.register(resolver);
            try {
                assertTrue(HostEnvironment.read(zip.getPath("/srv/app")).isEmpty());
                HostEnvironment.read(zip.getPath("/srv/app"));
                assertEquals(2, host.started.size(), "a failure is not kept: the next request asks again");
            } finally {
                ExecTargets.unregister(resolver);
            }
        }
    }
}
