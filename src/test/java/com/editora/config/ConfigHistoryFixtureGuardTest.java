package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A release cannot go by without a config-history fixture ({@link ConfigHistoryMigrationTest}).
 *
 * <p>The rule would be "the newest fixture is the newest release tag", but the tags are not there to read: CI
 * checks out a shallow clone. So the guard works from {@code pom.xml}'s version, which the release process sets: the
 * release is cut at {@code X.Y.Z}, and the bump that follows moves {@code master} to the next {@code -SNAPSHOT}. The
 * release a version follows from therefore needs a fixture, and the newest fixture must be at least:
 *
 * <ul>
 *   <li>{@code X.Y.(Z-1)} for {@code X.Y.Z} with {@code Z > 0} ({@code 0.29.1-SNAPSHOT} follows {@code 0.29.0});
 *   <li>{@code X.(Y-1).0} for {@code X.Y.0} ({@code 0.30.0-SNAPSHOT} follows some {@code 0.29.z}; which patch is not
 *       known from here, so any fixture of that minor counts);
 *   <li>{@code (X-1).0.0} for {@code X.0.0}, for the same reason.
 * </ul>
 *
 * <p>The same holds on the release commit itself ({@code X.Y.Z} without {@code -SNAPSHOT}): that release cannot have
 * a fixture before it is tagged, and the one before it must. So the bump after a release fails here until that
 * release's fixture is generated ({@code java scripts/ConfigHistoryFixtures.java X.Y.Z}, see docs/release.md), which
 * is the point.
 */
@Tag("guard")
class ConfigHistoryFixtureGuardTest {

    private static final Pattern PROJECT_VERSION = Pattern.compile(
            "<artifactId>editora</artifactId>\\s*<version>(\\d+)\\.(\\d+)\\.(\\d+)(-SNAPSHOT)?</version>");

    private static final Path FIXTURES = Path.of("src/test/resources/com/editora/config/history");

    @Test
    void theReleaseThisVersionFollowsHasAFixture() throws Exception {
        int[] pom = pomVersion();
        String floor = requiredFixture(pom[0], pom[1], pom[2]);
        List<String> versions = ConfigHistoryMigrationTest.versionsIn(FIXTURES);
        assertTrue(!versions.isEmpty(), "no config-history fixtures at all");
        String newest = versions.getLast();
        assertTrue(
                ConfigHistoryMigrationTest.compareVersions(newest, floor) >= 0,
                "pom.xml is at " + pom[0] + "." + pom[1] + "." + pom[2] + ", so release " + floor
                        + " (or a later one) needs a config-history fixture; the newest is " + newest
                        + ". Generate it: nice java scripts/ConfigHistoryFixtures.java <that release>");
    }

    @Test
    void everyFixtureIsComplete() throws Exception {
        ObjectMapper json = new ObjectMapper();
        for (String version : ConfigHistoryMigrationTest.versionsIn(FIXTURES)) {
            Path dir = FIXTURES.resolve(version);
            assertTrue(Files.isRegularFile(dir.resolve("config/settings.json")), version + " has no settings.json");
            JsonNode choices = json.readTree(dir.resolve("choices.json").toFile());
            assertEquals(version, choices.path("version").asText(), dir + "/choices.json names another version");
        }
    }

    @Test
    void theRequiredFixtureFollowsTheVersion() {
        assertEquals("0.29.0", requiredFixture(0, 29, 1));
        assertEquals("0.29.0", requiredFixture(0, 30, 0));
        assertEquals("1.4.2", requiredFixture(1, 4, 3));
        assertEquals("1.0.0", requiredFixture(2, 0, 0));
    }

    /** The lowest version the newest fixture may have when {@code pom.xml} is at {@code major.minor.patch}. */
    static String requiredFixture(int major, int minor, int patch) {
        if (patch > 0) {
            return major + "." + minor + "." + (patch - 1);
        }
        if (minor > 0) {
            return major + "." + (minor - 1) + ".0";
        }
        return (major - 1) + ".0.0";
    }

    private static int[] pomVersion() throws Exception {
        Matcher m = PROJECT_VERSION.matcher(Files.readString(Path.of("pom.xml")));
        assertTrue(m.find(), "pom.xml has no editora <version>");
        return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }
}
