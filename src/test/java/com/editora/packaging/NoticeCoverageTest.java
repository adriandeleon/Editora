package com.editora.packaging;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the licence material Editora has to ship with every build.
 *
 * <p>Two things went unnoticed for a long time because nothing checks them: no artifact carried the MIT
 * licence or the {@code NOTICE} file at all, and {@code NOTICE} itself had stopped tracking the pom — eight
 * bundled libraries (commonmark, LSP4J, JLaTeXMath, SnakeYAML, …) were missing from it. A dependency is added
 * in one file and attributed in another, with no compiler between them, so this test is the link.
 */
@Tag("guard")
class NoticeCoverageTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));

    /**
     * Every dependency declared in {@code pom.xml} that ships — main build and profiles (the {@code native}
     * profile adds the static JavaFX libraries), anything but {@code test} or {@code provided} scope — as
     * {@code groupId:artifactId}. A {@code provided} dependency is on the compile path only: {@code -Pdist}
     * copies {@code runtime} scope and the fat jar's shade leaves it out (JSpecify's annotations, for NullAway).
     * A {@code ${property}} in the coordinates is read from the project's own {@code <properties>}: the default
     * build's value, which is what ships (the JavaFX group is {@code ${javafx.groupId}}, {@code org.openjfx}).
     */
    private static List<String> shippedDependencies() throws Exception {
        Document pom = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(REPO.resolve("pom.xml").toFile());
        Map<String, String> properties = projectProperties(pom);
        List<String> out = new ArrayList<>();
        NodeList all = pom.getElementsByTagName("dependency");
        for (int i = 0; i < all.getLength(); i++) {
            Element dependency = (Element) all.item(i);
            Node owner = dependency.getParentNode().getParentNode();
            // <project><dependencies> or <profile><dependencies>; a plugin's own <dependencies> does not ship.
            if (!"project".equals(owner.getNodeName()) && !"profile".equals(owner.getNodeName())) {
                continue;
            }
            String scope = child(dependency, "scope");
            if ("test".equals(scope) || "provided".equals(scope)) {

                continue;
            }
            out.add(resolve(child(dependency, "groupId"), properties) + ":"
                    + resolve(child(dependency, "artifactId"), properties));
        }
        return out;
    }

    /** The {@code <project><properties>} of {@code pom}, by name (profiles' overrides left out). */
    private static Map<String, String> projectProperties(Document pom) {
        Map<String, String> out = new HashMap<>();
        Node properties = null;
        NodeList top = pom.getDocumentElement().getChildNodes();
        for (int i = 0; i < top.getLength(); i++) {
            if ("properties".equals(top.item(i).getNodeName())) {
                properties = top.item(i);
            }
        }
        assertNotNull(properties, "pom.xml has a <properties> block");
        NodeList entries = properties.getChildNodes();
        for (int i = 0; i < entries.getLength(); i++) {
            if (entries.item(i) instanceof Element entry) {
                out.put(entry.getNodeName(), entry.getTextContent().trim());
            }
        }
        return out;
    }

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    /** {@code value} with every {@code ${name}} replaced from {@code properties}; an unknown name fails the test. */
    private static String resolve(String value, Map<String, String> properties) {
        Matcher m = PROPERTY.matcher(value);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String replacement = properties.get(m.group(1));
            assertNotNull(replacement, "pom.xml uses ${" + m.group(1) + "} but does not define it in <properties>");
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        return m.appendTail(out).toString();
    }

    private static String child(Element parent, String name) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (name.equals(children.item(i).getNodeName())) {
                return children.item(i).getTextContent().trim();
            }
        }
        return null;
    }

    @Test
    void everyShippedDependencyIsNamedInNotice() throws Exception {
        String notice = Files.readString(REPO.resolve("NOTICE"));
        List<String> dependencies = shippedDependencies();
        assertTrue(dependencies.size() > 20, "the pom parse found suspiciously few dependencies: " + dependencies);
        List<String> missing = new ArrayList<>();
        for (String coordinates : dependencies) {
            if (!notice.contains(coordinates)) {
                missing.add(coordinates);
            }
        }
        assertTrue(
                missing.isEmpty(),
                "these runtime dependencies are declared in pom.xml but NOTICE does not mention them by their "
                        + "groupId:artifactId — add an entry (name, licence, URL) for each: " + missing);
    }

    /** The pom declares the licence LICENSE grants, so tools reading Maven metadata (SBOMs, scanners) see it. */
    @Test
    void thePomDeclaresTheMitLicence() throws Exception {
        Document pom = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(REPO.resolve("pom.xml").toFile());
        NodeList licences = pom.getElementsByTagName("license");
        assertTrue(licences.getLength() == 1, "one <license> in pom.xml");
        assertTrue("MIT".equals(child((Element) licences.item(0), "name")), "<license><name>MIT</name>");
        assertTrue(Files.readString(REPO.resolve("LICENSE")).startsWith("MIT License"), "LICENSE is MIT");
    }

    /**
     * Nothing Editora ships may carry a licence an MIT program cannot bundle: a strong copyleft without an
     * exception or an alternative (plain GPL, AGPL), source-available or non-commercial terms. Compatibility was
     * checked by hand only (the r/java review, 2026-11-28); this makes a new entry state how it is compatible.
     * A NOTICE paragraph that names the GPL must also name its exception, its alternative ("OR", "dual") or the
     * library's linking permission.
     */
    @Test
    void noShippedLicenceIsIncompatibleWithMit() throws IOException {
        String notice = Files.readString(REPO.resolve("NOTICE"));
        List<String> problems = new ArrayList<>();
        for (String paragraph : notice.split("\\n\\s*\\n")) {
            String flat = paragraph.replaceAll("\\s+", " ");
            for (String banned : List.of(
                    "AGPL",
                    "Affero",
                    "SSPL",
                    "Server Side Public",
                    "Commons Clause",
                    "BUSL",
                    "Business Source",
                    "NonCommercial",
                    "Non-Commercial",
                    "CC BY-NC",
                    "CC BY-SA")) {
                if (flat.contains(banned)) {
                    problems.add(banned + " in: " + flat);
                }
            }
            boolean gpl =
                    flat.replace("LGPL", "").matches(".*\\bGPL\\b.*") || flat.contains("GNU General Public License");
            if (gpl
                    && !flat.toLowerCase(Locale.ROOT).contains("exception")
                    && !flat.contains(" OR ")
                    && !flat.toLowerCase(Locale.ROOT).contains("dual")) {
                problems.add("GPL without an exception or alternative in: " + flat);
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theApplicationJarCarriesLicenseAndNoticeFromTheRepositoryRoot() throws IOException {
        // The same resources jlink puts into the installers' runtime image and shade into the fat jar.
        assertArrayEquals(
                Files.readAllBytes(REPO.resolve("LICENSE")),
                resource("/META-INF/editora/LICENSE"),
                "the packaged LICENSE is not the repository's");
        assertArrayEquals(
                Files.readAllBytes(REPO.resolve("NOTICE")),
                resource("/META-INF/editora/NOTICE"),
                "the packaged NOTICE is not the repository's");
        String apache = new String(resource("/META-INF/editora/licenses/Apache-2.0.txt"), StandardCharsets.US_ASCII);
        assertTrue(apache.contains("Apache License") && apache.contains("Version 2.0, January 2004"));
    }

    @Test
    void everyBundledFontFamilyShipsItsOpenFontLicence() throws IOException {
        Path fonts = REPO.resolve(Path.of("src", "main", "resources", "com", "editora", "fonts"));
        List<String> families = new ArrayList<>();
        try (var dirs = Files.list(fonts)) {
            dirs.filter(Files::isDirectory)
                    .forEach(d -> families.add(d.getFileName().toString()));
        }
        assertFalse(families.isEmpty(), "no font families found under " + fonts);
        String notice = Files.readString(REPO.resolve("NOTICE"));
        assertTrue(notice.contains("OFL.txt"), "NOTICE should say where each family's licence file is");
        for (String family : families) {
            String text = new String(resource("/com/editora/fonts/" + family + "/OFL.txt"), StandardCharsets.UTF_8);
            // OFL-1.1 condition 2: every copy carries the copyright notice AND the licence.
            assertTrue(
                    text.contains("SIL OPEN FONT LICENSE Version 1.1"),
                    family + "/OFL.txt is not the SIL Open Font License 1.1");
            assertTrue(text.contains("Copyright") || text.contains("©"), family + "/OFL.txt has no copyright notice");
        }
    }

    @Test
    void theNerdFontSymbolsShipTheirOtherLicencesAndNoticeNamesTheGlyphSets() throws IOException {
        // The font files are OFL (checked above); the Nerd Fonts patcher is MIT, and each glyph set keeps its own
        // licence, two of which (CC BY 4.0) ask for attribution.
        String mit = new String(resource("/com/editora/fonts/symbols-nerd-font/LICENSE.txt"), StandardCharsets.UTF_8);
        assertTrue(mit.contains("The MIT License") && mit.contains("Ryan L McIntyre"), "the Nerd Fonts MIT text");
        String sets = new String(resource("/com/editora/fonts/symbols-nerd-font/README.md"), StandardCharsets.UTF_8);
        assertTrue(sets.contains("Codicons") && sets.contains("CC BY 4.0"), "the README listing each glyph set");
        String notice = Files.readString(REPO.resolve("NOTICE"));
        for (String named :
                List.of("Symbols Nerd Font Mono", "symbols-nerd-font", "Codicons", "Font Awesome", "CC BY")) {
            assertTrue(notice.contains(named), "NOTICE does not name " + named);
        }
    }

    @Test
    void theDeliveriesBuiltOutsideTheJarAreHandedTheLicenceToo() throws IOException {
        String aot = Files.readString(REPO.resolve(Path.of("scripts", "aot_build.java")));
        assertTrue(aot.contains("\"--license-file\""), "the jpackage installer wrap no longer passes --license-file");
        for (String script : List.of("build-tarball.sh", "build-appimage.sh")) {
            String text = Files.readString(REPO.resolve(Path.of("scripts", script)));
            assertTrue(
                    text.contains("for doc in LICENSE NOTICE"),
                    "scripts/" + script + " no longer copies LICENSE and NOTICE into its bundle");
        }
        String nativeArchive = Files.readString(REPO.resolve(Path.of("scripts", "nativeimage", "PackageRelease.java")));
        assertTrue(
                nativeArchive.contains("List.of(\"LICENSE\", \"NOTICE\")"),
                "scripts/nativeimage/PackageRelease.java no longer adds LICENSE and NOTICE to the archive");
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = NoticeCoverageTest.class.getResourceAsStream(name)) {
            assertNotNull(in, name + " is not on the classpath — it would be missing from every artifact");
            return in.readAllBytes();
        }
    }
}
