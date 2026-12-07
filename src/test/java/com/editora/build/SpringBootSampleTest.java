package com.editora.build;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code samples/spring-boot} runs: its main configuration file is valid (a {@code server.port} that is not a number
 * made the app exit at startup, so it could not show live data), and the lines that show the server's checks are in
 * a profile that is never active.
 */
class SpringBootSampleTest {

    private static final Path RESOURCES = Path.of("samples/spring-boot/src/main/resources");

    @Test
    void theSamplesMainConfigurationLetsTheAppStart() throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(RESOURCES), "runs from the repository root");
        String text = Files.readString(RESOURCES.resolve("application.properties"));
        for (String line : text.lines().toList()) {
            if (line.startsWith("server.port=")) {
                assertDoesNotThrow(
                        () -> Integer.parseInt(
                                line.substring("server.port=".length()).strip()),
                        line);
            }
        }
        assertFalse(text.contains("greeting-banner"), "the unknown key is in the broken profile");
        Properties main = new Properties();
        main.load(new java.io.StringReader(text));
        assertEquals("8080", main.getProperty("server.port"));
    }

    @Test
    void theChecksAreShownInAProfileThatIsNeverActive() throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(RESOURCES), "runs from the repository root");
        String broken = Files.readString(RESOURCES.resolve("application-broken.properties"));
        assertTrue(broken.contains("server.port=eighty"));
        assertTrue(broken.contains("server.greeting-banner=on"));
        assertEquals(List.of("broken", "dev"), SpringBootRun.profiles(Path.of("samples/spring-boot")));
        String dev = Files.readString(RESOURCES.resolve("application-dev.yml"));
        assertFalse(dev.contains("spring.profiles.include") || dev.contains("include: broken"));
    }
}
