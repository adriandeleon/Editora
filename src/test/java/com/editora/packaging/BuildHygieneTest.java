package com.editora.packaging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards build rules that live in {@code pom.xml} and contributor docs, where nothing compiles them.
 *
 * <ul>
 *   <li>"{@code clean} is mandatory for {@code -Pdist}" was documentation only, and a release once shipped a
 *       dead keyboard from a stale {@code target/classes}. The packaging profiles now run the clean
 *       themselves; this pins that they keep doing so — and that the fat-jar one never grows into a full
 *       clean, which would delete the installers the release workflow has just built.
 *   <li>The fat jar's licence handling (shade transformers).
 *   <li>The vendored RichTextFX and JediTerm jars against their recorded checksums.
 *   <li>The nightly mutation run's JVMs, which must start without what only surefire's need.
 *   <li>The coverage floors quoted in {@code docs/testing.md} against the ones the build enforces.
 *   <li>The native profile's JavaFX and its static libraries, which must be one release.
 * </ul>
 */
@Tag("guard")
class BuildHygieneTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));
    private static Document pom;

    @BeforeAll
    static void parsePom() throws Exception {
        pom = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(REPO.resolve("pom.xml").toFile());
    }

    // ---- small DOM helpers ------------------------------------------------------------------------------

    private static List<Element> children(Node parent, String name) {
        List<Element> out = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element e && name.equals(e.getNodeName())) {
                out.add(e);
            }
        }
        return out;
    }

    private static Element child(Node parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static String text(Node parent, String name) {
        Element e = child(parent, name);
        return e == null ? null : e.getTextContent().trim();
    }

    private static Element profile(String id) {
        for (Element p : children(child(pom.getDocumentElement(), "profiles"), "profile")) {
            if (id.equals(text(p, "id"))) {
                return p;
            }
        }
        throw new AssertionError("no <profile> with id " + id);
    }

    private static Element plugin(Element profile, String artifactId) {
        for (Element p : children(child(child(profile, "build"), "plugins"), "plugin")) {
            if (artifactId.equals(text(p, "artifactId"))) {
                return p;
            }
        }
        return null;
    }

    /** The one execution of maven-clean-plugin's {@code clean} goal bound to {@code initialize}. */
    private static Element cleanAtInitialize(String profileId) {
        Element plugin = plugin(profile(profileId), "maven-clean-plugin");
        assertNotNull(
                plugin,
                "the " + profileId + " profile no longer runs maven-clean-plugin: a build without an explicit "
                        + "`clean` would package stale classes again");
        for (Element execution : children(child(plugin, "executions"), "execution")) {
            boolean cleans = children(child(execution, "goals"), "goal").stream()
                    .anyMatch(g -> "clean".equals(g.getTextContent().trim()));
            if (cleans && "initialize".equals(text(execution, "phase"))) {
                return execution;
            }
        }
        throw new AssertionError(profileId + ": maven-clean-plugin has no `clean` execution bound to `initialize`");
    }

    // ---- no version range resolved at build time ------------------------------------------------------

    /**
     * lsp4j's JSON-RPC asks for gson as a range: unmanaged, every build looked up gson's versions in each repository,
     * and one moment when Maven Central did not answer failed CI ("No versions available for
     * com.google.code.gson:gson:jar:[2.9.1,3.0)", PR #2028). Managed, the range is never resolved.
     */
    @Test
    void gsonIsManagedSoLsp4jsRangeIsNeverLookedUp() {
        Element management = child(pom.getDocumentElement(), "dependencyManagement");
        assertNotNull(management, "no <dependencyManagement>: lsp4j's gson range is resolved against the network");
        boolean gson = children(child(management, "dependencies"), "dependency").stream()
                .anyMatch(d -> "com.google.code.gson".equals(text(d, "groupId"))
                        && "gson".equals(text(d, "artifactId"))
                        && "${gson.version}".equals(text(d, "version")));
        assertTrue(gson, "gson must be managed at ${gson.version}, the version the project depends on");
    }

    // ---- the clean rule ---------------------------------------------------------------------------------

    @Test
    void theDistProfileCleansTheWholeBuildDirectoryBeforeItBuilds() {
        Element execution = cleanAtInitialize("dist");
        assertTrue(
                child(execution, "configuration") == null,
                "dist must do a FULL clean (no filesets/excludes): jlink and jpackage both read from target/");
    }

    @Test
    void theFatJarProfileCleansOnlyTheCompiledClasses() {
        Element configuration = child(cleanAtInitialize("fatjar"), "configuration");
        assertNotNull(configuration, "fatjar's clean must be restricted to filesets");
        assertEquals(
                "true",
                text(configuration, "excludeDefaultDirectories"),
                "fatjar must NOT wipe target/: release.yml runs it right after -Pdist and then stages "
                        + "target/dist and target/aot-image");
        List<String> directories = new ArrayList<>();
        for (Element fileset : children(child(configuration, "filesets"), "fileset")) {
            directories.add(text(fileset, "directory"));
        }
        assertTrue(
                directories.contains("${project.build.outputDirectory}"),
                "fatjar must delete the compiled classes it shades: " + directories);
        for (String directory : directories) {
            assertFalse(
                    directory.equals("${project.build.directory}")
                            || directory.endsWith("/dist")
                            || directory.endsWith("/aot-image"),
                    "fatjar's clean would delete the installers the release has just built: " + directory);
        }
    }

    // ---- the mutation profile ---------------------------------------------------------------------------

    /**
     * PIT adds surefire's {@code argLine} to its own JVMs unless told not to. That line got a {@code -javaagent} jar
     * built at {@code process-test-classes}; the nightly run stops at {@code test-compile}, so every JVM died at
     * start (MINION_DIED) and the run failed for two weeks.
     */
    @Test
    void theMutationRunDoesNotTakeSurefiresArgLine() {
        Element pit = plugin(profile("mutation"), "pitest-maven");
        assertNotNull(pit, "the mutation profile no longer configures pitest-maven");
        Element configuration = child(pit, "configuration");
        assertEquals(
                "false",
                text(configuration, "parseSurefireArgLine"),
                "PIT must not inherit surefire's argLine: its -javaagent jar does not exist at test-compile");
        for (Element value : children(child(configuration, "jvmArgs"), "value")) {
            assertFalse(
                    value.getTextContent().contains("${project.build"),
                    "a PIT JVM must not need a file a later phase builds: " + value.getTextContent());
        }
    }

    // ---- the fat jar's licences -------------------------------------------------------------------------

    @Test
    void theFatJarMergesNoticesAndKeepsEditorasOwnLicence() {
        Element shade = plugin(profile("fatjar"), "maven-shade-plugin");
        assertNotNull(shade);
        List<String> transformers = new ArrayList<>();
        NodeList nodes = shade.getElementsByTagName("transformer");
        for (int i = 0; i < nodes.getLength(); i++) {
            transformers.add(((Element) nodes.item(i)).getAttribute("implementation"));
        }
        String prefix = "org.apache.maven.plugins.shade.resource.";
        for (String needed : List.of(
                "ApacheLicenseResourceTransformer", "ApacheNoticeResourceTransformer", "IncludeResourceTransformer")) {
            assertTrue(transformers.contains(prefix + needed), "the fat jar lost its " + needed + ": " + transformers);
        }
    }

    @Test
    void licenseAndNoticeArePackagedFromTheRepositoryRootIntoAPathShadeDoesNotRewrite() {
        boolean found = false;
        for (Element resource : children(child(child(pom.getDocumentElement(), "build"), "resources"), "resource")) {
            if ("META-INF/editora".equals(text(resource, "targetPath"))) {
                List<String> includes = children(child(resource, "includes"), "include").stream()
                        .map(e -> e.getTextContent().trim())
                        .toList();
                assertEquals(List.of("LICENSE", "NOTICE"), includes);
                found = true;
            }
        }
        assertTrue(found, "pom.xml no longer packages LICENSE and NOTICE into META-INF/editora/");
    }

    // ---- vendored artifacts (m2-repo) ------------------------------------------------------------------

    @Test
    void theVendoredRichTextFxJarMatchesItsRecordedChecksumAndIsTheOnlyVersion() throws Exception {
        assertVendored(Path.of("io", "github", "adriandeleon", "richtextfx"), "richtextfx.version", "RichTextFX");
    }

    @Test
    void theVendoredHttpEngineJarMatchesItsRecordedChecksumAndIsTheOnlyVersion() throws Exception {
        assertVendored(Path.of("io", "github", "adriandeleon", "editora-http"), "editora-http.version", "editora-http");
    }

    @Test
    void theVendoredJediTermJarMatchesItsRecordedChecksumAndIsTheOnlyVersion() throws Exception {
        assertVendored(Path.of("org", "jetbrains", "jediterm", "jediterm-core"), "jediterm.version", "JediTerm");
    }

    /** The jar and pom the pom.xml version names are there, match their recorded SHA-256, and stand alone. */
    private static void assertVendored(Path coordinates, String versionProperty, String name) throws Exception {
        String version = text(child(pom.getDocumentElement(), "properties"), versionProperty);
        String artifactId = coordinates.getFileName().toString();
        Path artifact = REPO.resolve("m2-repo").resolve(coordinates);
        Path dir = artifact.resolve(version);
        assertTrue(
                Files.isDirectory(dir),
                "pom.xml asks for " + artifactId + " " + version + " but " + dir + " is missing");
        for (String extension : List.of("jar", "pom")) {
            Path file = dir.resolve(artifactId + "-" + version + "." + extension);
            Path recorded = dir.resolve(file.getFileName() + ".sha256");
            assertTrue(Files.isRegularFile(recorded), "no recorded checksum for the vendored " + file.getFileName());
            String actual = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
            assertEquals(
                    Files.readString(recorded).trim(),
                    actual,
                    file.getFileName() + " is not the file whose checksum was recorded — if it was replaced on "
                            + "purpose, update the .sha256 beside it");
        }
        try (var versions = Files.list(artifact)) {
            assertEquals(
                    List.of(version),
                    versions.filter(Files::isDirectory)
                            .map(p -> p.getFileName().toString())
                            .toList(),
                    "m2-repo carries " + name + " versions the pom does not use");
        }
    }

    // ---- docs that quote the build ----------------------------------------------------------------------

    /**
     * StaticFX's feature aborts the image build when its static libraries and the JavaFX jars are not the same release
     * (up to a {@code -patch} suffix), and publishes no libraries for some JavaFX hotfixes. The profile followed the
     * app's own version to 27.0.1.1, for which there are none, so {@code -Pnative} could not resolve.
     */
    @Test
    void theNativeProfilePinsJavaFxToTheReleaseItsStaticLibrariesWereBuiltFrom() {
        Element profile = profile("native");
        String libs = null;
        for (Element dependency : children(child(profile, "dependencies"), "dependency")) {
            if ("jfx-static-libs".equals(text(dependency, "artifactId"))) {
                libs = text(dependency, "version");
            }
        }
        assertEquals("${jfx-static-libs.version}", libs, "the static libraries have a version of their own");
        Element properties = child(profile, "properties");
        String libsVersion = text(properties, "jfx-static-libs.version");
        assertNotNull(libsVersion, "the native profile sets jfx-static-libs.version");
        assertEquals(
                libsVersion.replaceFirst("-.*", ""),
                text(properties, "javafx.version"),
                "the native profile's javafx.version must be the release jfx-static-libs " + libsVersion
                        + " was built from: move both together");
    }

    /** {@code short package or class name -> minimum line coverage}, straight from the jacoco-check rules. */
    private static Map<String, String> enforcedCoverageFloors() {
        Map<String, String> floors = new LinkedHashMap<>();
        NodeList rules = pom.getElementsByTagName("rule");
        for (int i = 0; i < rules.getLength(); i++) {
            Element rule = (Element) rules.item(i);
            if (child(rule, "element") == null || child(rule, "limits") == null) {
                continue; // an enforcer rule, not a JaCoCo one
            }
            if (child(rule, "includes") == null) {
                continue; // the whole-build rule: it names no package, and the guide states it in prose
            }
            String minimum = text(child(child(rule, "limits"), "limit"), "minimum");
            for (Element include : children(child(rule, "includes"), "include")) {
                floors.put(include.getTextContent().trim().replaceFirst("^com\\.editora\\.", ""), minimum);
            }
        }
        return floors;
    }

    @Test
    void theCoverageFloorsQuotedInTheTestingGuideAreTheOnesTheBuildEnforces() throws IOException {
        String guide = Files.readString(REPO.resolve(Path.of("docs", "testing.md")));
        String section = guide.substring(guide.indexOf("## Coverage"));
        Map<String, String> floors = enforcedCoverageFloors();
        assertTrue(floors.size() >= 9, "expected the JaCoCo rules, found " + floors);
        Pattern number = Pattern.compile("\\d\\.\\d\\d");
        List<String> wrong = new ArrayList<>();
        floors.forEach((name, minimum) -> {
            int at = section.indexOf("`" + name + "`");
            Matcher m = number.matcher(at < 0 ? "" : section.substring(at));
            if (!m.find() || !m.group().equals(minimum)) {
                wrong.add(name + " (pom.xml enforces " + minimum + ")");
            }
        });
        assertTrue(
                wrong.isEmpty(),
                "docs/testing.md → Coverage quotes a floor that pom.xml does not enforce, or omits one: " + wrong);
    }

    /**
     * JaCoCo leaves out only code Linux cannot run: Windows-only native calls (FFM). Excluding WindowsPipeNative was the
     * fix when #2317's kernel32 launcher put {@code com.editora.browser} under its floor on every PR (CI measures on
     * Linux); an exclusion of anything else would hide coverage the floors are there to keep.
     */
    @Test
    void jacocoLeavesOutOnlyWindowsNativeCode() throws IOException {
        List<String> excluded = new ArrayList<>();
        NodeList plugins = pom.getElementsByTagName("plugin");
        for (int i = 0; i < plugins.getLength(); i++) {
            Element plugin = (Element) plugins.item(i);
            if (!"jacoco-maven-plugin".equals(text(plugin, "artifactId"))) { // a direct child: the plugin's own
                continue;
            }
            NodeList ex = plugin.getElementsByTagName("exclude");
            for (int j = 0; j < ex.getLength(); j++) {
                excluded.add(ex.item(j).getTextContent().strip());
            }
        }
        assertEquals(List.of("com/editora/browser/WindowsPipeNative*"), excluded, "a new exclusion needs a reason");
        for (String pattern : excluded) {
            Path source = REPO.resolve("src/main/java").resolve(pattern.replace("*", "") + ".java");
            String code = Files.readString(source);
            assertTrue(code.contains("Linker.nativeLinker()"), pattern + " calls native code");
            assertTrue(code.contains("SymbolLookup.libraryLookup(\"kernel32\""), pattern + " is Windows-only");
        }
    }
}
