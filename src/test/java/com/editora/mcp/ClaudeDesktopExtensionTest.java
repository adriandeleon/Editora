package com.editora.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Claude Desktop Extension in {@code integrations/claude-desktop}: its manifest has what the MCPB spec requires
 * and runs the bundled wrapper with the configured Editora command, and the wrapper relays standard input and output
 * to {@code <command> mcp} and explains a command it cannot find.
 */
class ClaudeDesktopExtensionTest {

    private static final Path EXT = Path.of("integrations/claude-desktop");

    private final ObjectMapper m = new ObjectMapper();

    @Test
    void theManifestHasWhatTheSpecRequiresAndStartsTheWrapper() throws Exception {
        JsonNode man = m.readTree(EXT.resolve("manifest.json").toFile());
        for (String field : List.of("manifest_version", "name", "version", "description", "author", "server")) {
            assertTrue(man.has(field), "required: " + field);
        }
        assertEquals("0.3", man.get("manifest_version").asText());
        assertTrue(man.get("version").asText().matches("\\d+\\.\\d+\\.\\d+"), "semver");
        assertTrue(man.at("/author/name").isTextual());
        JsonNode server = man.get("server");
        assertEquals("node", server.get("type").asText());
        assertTrue(Files.isRegularFile(EXT.resolve(server.get("entry_point").asText())), "the entry point is there");
        assertEquals("node", server.at("/mcp_config/command").asText());
        assertEquals(
                "${__dirname}/server/index.js", server.at("/mcp_config/args/0").asText());
        assertEquals(
                "${user_config.editora_command}",
                server.at("/mcp_config/env/EDITORA_COMMAND").asText());
        assertEquals("editora", man.at("/user_config/editora_command/default").asText());
        // Finding 34: a development or custom-config Editora is a setting, not a hand-written set-up.
        assertEquals(
                "${user_config.editora_config_dir}",
                server.at("/mcp_config/env/EDITORA_CONFIG_DIR").asText());
        assertEquals(
                "${user_config.editora_dev}",
                server.at("/mcp_config/env/EDITORA_DEV").asText());
        assertEquals("", man.at("/user_config/editora_config_dir/default").asText());
        assertEquals("boolean", man.at("/user_config/editora_dev/type").asText());
        assertTrue(!man.at("/user_config/editora_dev/default").asBoolean());
        assertTrue(Files.isRegularFile(EXT.resolve(man.get("icon").asText())), "the icon is there");
    }

    private static boolean nodeAvailable() {
        try {
            return new ProcessBuilder("node", "--version").start().waitFor(10, TimeUnit.SECONDS);
        } catch (IOException | InterruptedException e) {
            return false;
        }
    }

    private static Process wrapper(String command) throws IOException {
        return wrapper(command, "", "");
    }

    /** The wrapper as Claude Desktop starts it, with the extension's settings in its environment. */
    private static Process wrapper(String command, String configDir, String dev) throws IOException {
        ProcessBuilder pb =
                new ProcessBuilder("node", EXT.resolve("server/index.js").toString());
        pb.environment().put("EDITORA_COMMAND", command);
        pb.environment().put("EDITORA_CONFIG_DIR", configDir);
        pb.environment().put("EDITORA_DEV", dev);
        return pb.start();
    }

    private static String run(Process p) throws Exception {
        p.getOutputStream().close();
        assertTrue(p.waitFor(20, TimeUnit.SECONDS));
        return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    /**
     * MCP review 2026-11-29, finding 34: the extension's Config folder and Development instance settings reach
     * {@code editora mcp} as its own arguments; an empty setting, or one the host left as a placeholder, adds none.
     */
    @Test
    void theWrappersSettingsBecomeTheRelaysArguments(@TempDir Path dir) throws Exception {
        Assumptions.assumeTrue(nodeAvailable(), "node is not installed");
        Assumptions.assumeTrue(!System.getProperty("os.name").startsWith("Windows"), "a shell script stands in");
        Path fake = dir.resolve("editora");
        Files.writeString(fake, "#!/bin/sh\necho \"args: $*\"\necho \"env: ${EDITORA_CONFIG_DIR-}${EDITORA_DEV-}\"\n");
        Files.setPosixFilePermissions(fake, PosixFilePermissions.fromString("rwx------"));
        assertEquals("args: mcp --config-dir /x y --dev\nenv: \n", run(wrapper(fake.toString(), " /x y ", "true")));
        assertEquals("args: mcp --dev\nenv: \n", run(wrapper(fake.toString(), "", "1")));
        assertEquals(
                "args: mcp\nenv: \n",
                run(wrapper(fake.toString(), "${user_config.editora_config_dir}", "false")),
                "a placeholder is not a folder");
    }

    /**
     * MCP review 2026-11-29, finding 38: the wrapper had no {@code 'error'} handler on the relay's standard input, so
     * what Claude Desktop sent after the relay stopped reading was an uncaught EPIPE with a stack trace. It is dropped
     * quietly, and the wrapper ends with the relay.
     */
    @Test
    void whatComesAfterTheRelayStoppedReadingIsDroppedQuietly(@TempDir Path dir) throws Exception {
        Assumptions.assumeTrue(nodeAvailable(), "node is not installed");
        Assumptions.assumeTrue(!System.getProperty("os.name").startsWith("Windows"), "a shell script stands in");
        Path fifo = dir.resolve("go");
        assertEquals(0, new ProcessBuilder("mkfifo", fifo.toString()).start().waitFor());
        // A relay that closes its standard input, then waits for the test before it exits.
        Path fake = dir.resolve("editora");
        Files.writeString(fake, "#!/bin/sh\nexec 0<&-\necho ready\nread x < '" + fifo + "'\n");
        Files.setPosixFilePermissions(fake, PosixFilePermissions.fromString("rwx------"));
        Process p = wrapper(fake.toString());
        var out = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
        assertEquals("ready", out.readLine());
        try {
            // More than a pipe holds: once this write returns, the wrapper has read most of it, and written to the
            // relay's closed input.
            p.getOutputStream().write(new byte[256 * 1024]);
            p.getOutputStream().close();
        } catch (IOException e) {
            // the wrapper died of it: said below
        }
        Files.writeString(fifo, "go\n"); // the relay exits
        assertTrue(p.waitFor(20, TimeUnit.SECONDS));
        String err = new String(p.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals("", err, "quiet");
        assertEquals(0, p.exitValue(), "the relay's own exit status");
    }

    @Test
    void theWrapperRelaysToEditoraMcpAndSaysWhenItCannotFindIt(@TempDir Path dir) throws Exception {
        Assumptions.assumeTrue(nodeAvailable(), "node is not installed");
        Assumptions.assumeTrue(!System.getProperty("os.name").startsWith("Windows"), "a shell script stands in");
        // A stand-in for `editora`: answers `mcp` by echoing standard input, with its arguments on the first line.
        Path fake = dir.resolve("editora");
        Files.writeString(fake, "#!/bin/sh\necho \"args: $*\"\ncat\n");
        Files.setPosixFilePermissions(fake, PosixFilePermissions.fromString("rwx------"));

        Process p = wrapper(fake.toString());
        p.getOutputStream()
                .write("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}\n".getBytes(StandardCharsets.UTF_8));
        p.getOutputStream().close();
        assertTrue(p.waitFor(20, TimeUnit.SECONDS));
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals("args: mcp\n{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}\n", out);
        assertEquals(0, p.exitValue());

        Process missing = wrapper(dir.resolve("nope").toString());
        assertEquals("", run(missing), "stdout stays JSON");
        assertEquals(1, missing.exitValue());
        String err = new String(missing.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(err.contains("was not found") && err.contains("Copy Connect Command"), err);
    }
}
