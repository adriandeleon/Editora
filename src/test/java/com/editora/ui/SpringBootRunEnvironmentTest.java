package com.editora.ui;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.config.RunConfiguration;
import com.editora.process.ExecSpec;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.PortForward;
import com.editora.run.ScriptRunCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the environment a Spring Boot app's placeholders read comes from: where the app runs. */
class SpringBootRunEnvironmentTest {

    private final List<String> asked = new CopyOnWriteArrayList<>();
    private FileSystem remoteFs;
    private ExecTargets.Resolver resolver;

    @BeforeEach
    void aRemoteHost(@TempDir Path dir) throws IOException {
        ExecTargets.setRemoteEnabled(() -> true);
        Path zip = dir.resolve("host.zip");
        remoteFs = FileSystems.newFileSystem(URI.create("jar:" + zip.toUri()), Map.of("create", "true"));
        Files.createDirectories(remoteFs.getPath("/srv/app"));
        ExecTarget host = new ExecTarget() {
            @Override
            public String id() {
                return "deploy@ops-host-test:22";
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
            public Process start(ExecSpec spec) throws IOException {
                asked.add(String.join(" ", spec.argv()));
                throw new IOException("the test's host runs nothing");
            }

            @Override
            public PortForward forwardLocal(String h, int port) throws IOException {
                throw new IOException("no");
            }

            @Override
            public String toTargetPath(Path path) {
                return path.toString();
            }

            @Override
            public Path toPath(String targetPath) {
                return remoteFs.getPath(targetPath);
            }
        };
        resolver = path -> path.getFileSystem() == remoteFs ? host : null;
        ExecTargets.register(resolver);
    }

    @AfterEach
    void close() throws IOException {
        ExecTargets.unregister(resolver);
        ExecTargets.setRemoteEnabled(null);
        remoteFs.close();
    }

    private static RunConfiguration boot(String deployment) {
        RunConfiguration c =
                new RunConfiguration("App", ScriptRunCommand.SPRING_BOOT, "", "a.App", "", "", "", "", "", "");
        return deployment.isEmpty() ? c : c.withDeployment(deployment);
    }

    @Test
    void aDeployedAppsVariablesAreItsHostsOnAnOpenConnectionAndNeverThisMachines(@TempDir Path local) {
        Path host = remoteFs.getPath("/");
        SpringBootOpsHost.environmentFor(boot("staging"), local, name -> name.equals("staging") ? host : null)
                .get();
        assertEquals(List.of("env"), asked, "read on the deployment's host");

        assertTrue(
                SpringBootOpsHost.environmentFor(boot("staging"), local, name -> null)
                        .get()
                        .isEmpty(),
                "no connection open: no variables, rather than this machine's (and no login)");
        assertEquals(1, asked.size());
    }

    @Test
    void aRemoteProjectsAppRunsOnItsHost() {
        SpringBootOpsHost.environmentFor(boot(""), remoteFs.getPath("/srv/app"), name -> null)
                .get();
        assertEquals(List.of("env"), asked);
        SpringBootOpsHost.environmentFor(null, remoteFs.getPath("/srv/app"), name -> null)
                .get();
        assertEquals(2, asked.size(), "with no configuration yet too");
    }

    @Test
    void aLocalProjectsAppGetsThisMachinesEnvironment(@TempDir Path local) {
        assertEquals(
                System.getenv(),
                SpringBootOpsHost.environmentFor(boot(""), local, name -> null).get());
        assertTrue(asked.isEmpty());
    }
}
