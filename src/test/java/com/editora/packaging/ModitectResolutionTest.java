package com.editora.packaging;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps the {@code -Pdist} build's moditect step off Maven Central.
 *
 * <p>For a module given as an {@code <artifact>} with a generated {@code <moduleInfo>}, moditect collects the
 * artifact's dependency tree in a resolver session of its own, without the project's dependencyManagement and
 * without {@code -o}. A version range anywhere in that tree is then resolved against Central's
 * {@code maven-metadata.xml}; once the cached copy is a day old it is fetched again, and a 404 from Central
 * deletes it and fails the build. lsp4j's JSON-RPC asks for gson {@code [2.9.1,3.0)} and did exactly that
 * once in the Packaged app smoke test (PR #2418, 2026-12-14). Those modules are now {@code <file>}s with
 * their dependencies listed, which moditect looks up by exact version.
 *
 * <p>This walks the POM tree of every remaining artifact module in the local repository and fails on a
 * range, and checks that every {@code <file>} module names a jar that is there.
 */
@Tag("guard")
class ModitectResolutionTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));
    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    /** The local Maven repository, found from a jar of this test's own classpath. */
    private static Path localRepository() throws Exception {
        Path jar = Path.of(
                Test.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        // <repo>/org/junit/jupiter/junit-jupiter-api/<version>/junit-jupiter-api-<version>.jar
        Path repo =
                jar.getParent().getParent().getParent().getParent().getParent().getParent();
        assertTrue(Files.isDirectory(repo.resolve("org/junit/jupiter")), "not a Maven repository: " + repo);
        return repo;
    }

    private static Document parse(Path file) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file.toFile());
    }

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

    private static @Nullable Element child(Node parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static @Nullable String text(Node parent, String name) {
        Element e = child(parent, name);
        return e == null ? null : e.getTextContent().trim();
    }

    /** The {@code <module>} entries of the dist build's add-module-info execution. */
    private static List<Element> moditectModules(Document pom) {
        List<Element> out = new ArrayList<>();
        NodeList plugins = pom.getElementsByTagName("plugin");
        for (int i = 0; i < plugins.getLength(); i++) {
            Element plugin = (Element) plugins.item(i);
            if (!"moditect-maven-plugin".equals(text(plugin, "artifactId"))) {
                continue;
            }
            NodeList modules = plugin.getElementsByTagName("module");
            for (int j = 0; j < modules.getLength(); j++) {
                out.add((Element) modules.item(j));
            }
        }
        assertFalse(out.isEmpty(), "no moditect <module> entries found in pom.xml");
        return out;
    }

    private static Map<String, String> projectProperties(Document pom, Path localRepository) {
        Map<String, String> props = new HashMap<>();
        Element properties = child(pom.getDocumentElement(), "properties");
        if (properties != null) {
            NodeList all = properties.getChildNodes();
            for (int i = 0; i < all.getLength(); i++) {
                if (all.item(i) instanceof Element e) {
                    props.put(e.getNodeName(), e.getTextContent().trim());
                }
            }
        }
        props.put("settings.localRepository", localRepository.toString());
        return props;
    }

    private static String interpolate(String value, Map<String, String> props) {
        String current = value;
        for (int round = 0; round < 10 && current.contains("${"); round++) {
            Matcher m = PROPERTY.matcher(current);
            StringBuilder out = new StringBuilder();
            while (m.find()) {
                String replacement = props.get(m.group(1));
                m.appendReplacement(out, Matcher.quoteReplacement(replacement == null ? m.group() : replacement));
            }
            m.appendTail(out);
            if (out.toString().equals(current)) {
                break;
            }
            current = out.toString();
        }
        return current;
    }

    private static Path pomPath(Path repo, String groupId, String artifactId, String version) {
        return repo.resolve(groupId.replace('.', '/'))
                .resolve(artifactId)
                .resolve(version)
                .resolve(artifactId + "-" + version + ".pom");
    }

    /** A POM's properties, its parents' included (the nearest wins), plus project.version. */
    private static Map<String, String> pomProperties(Path repo, Document pom) throws Exception {
        Map<String, String> props = new HashMap<>();
        Element root = pom.getDocumentElement();
        Element parent = child(root, "parent");
        if (parent != null) {
            Path parentPom =
                    pomPath(repo, text(parent, "groupId"), text(parent, "artifactId"), text(parent, "version"));
            if (Files.isRegularFile(parentPom)) {
                props.putAll(pomProperties(repo, parse(parentPom)));
            }
        }
        String version = text(root, "version");
        if (version == null && parent != null) {
            version = text(parent, "version");
        }
        if (version != null) {
            props.put("project.version", version);
        }
        Element properties = child(root, "properties");
        if (properties != null) {
            NodeList all = properties.getChildNodes();
            for (int i = 0; i < all.getLength(); i++) {
                if (all.item(i) instanceof Element e) {
                    props.put(e.getNodeName(), e.getTextContent().trim());
                }
            }
        }
        return props;
    }

    private static boolean isRange(String version) {
        return version.startsWith("[") || version.startsWith("(");
    }

    /**
     * Walks the dependencies moditect would collect for {@code groupId:artifactId:version}: compile, provided
     * and runtime ones at the first level, optional included, then compile and runtime ones that are not
     * optional. Reports every range found; a POM the local repository lacks is one Maven never needed.
     */
    private static void collectRanges(
            Path repo,
            String groupId,
            String artifactId,
            String version,
            int depth,
            String path,
            Set<String> seen,
            List<String> ranges)
            throws Exception {
        String coordinates = groupId + ":" + artifactId + ":" + version;
        Path pomFile = pomPath(repo, groupId, artifactId, version);
        if (!seen.add(coordinates) || !Files.isRegularFile(pomFile)) {
            return;
        }
        Document pom = parse(pomFile);
        Map<String, String> props = pomProperties(repo, pom);
        Element dependencies = child(pom.getDocumentElement(), "dependencies");
        if (dependencies == null) {
            return;
        }
        for (Element dependency : children(dependencies, "dependency")) {
            String scope = text(dependency, "scope");
            scope = scope == null ? "compile" : scope;
            boolean optional = "true".equals(text(dependency, "optional"));
            boolean wanted = depth == 0
                    ? Set.of("compile", "provided", "runtime").contains(scope)
                    : Set.of("compile", "runtime").contains(scope) && !optional;
            String depVersion = text(dependency, "version");
            if (!wanted || depVersion == null) {
                continue;
            }
            String depGroup = interpolate(text(dependency, "groupId"), props);
            String depArtifact = interpolate(text(dependency, "artifactId"), props);
            depVersion = interpolate(depVersion, props);
            String step = path + " -> " + depGroup + ":" + depArtifact + ":" + depVersion;
            if (isRange(depVersion)) {
                ranges.add(step);
            } else if (!depVersion.contains("${")) {
                collectRanges(repo, depGroup, depArtifact, depVersion, depth + 1, step, seen, ranges);
            }
        }
    }

    @Test
    void noGeneratedModuleHasAVersionRangeInItsDependencyTree() throws Exception {
        Path repo = localRepository();
        Document pom = parse(REPO.resolve("pom.xml"));
        Map<String, String> props = projectProperties(pom, repo);
        List<String> ranges = new ArrayList<>();
        int checked = 0;
        for (Element module : moditectModules(pom)) {
            Element artifact = child(module, "artifact");
            if (artifact == null || child(module, "moduleInfo") == null) {
                continue; // a file, or a descriptor given by hand: moditect collects nothing
            }
            String groupId = interpolate(text(artifact, "groupId"), props);
            String artifactId = interpolate(text(artifact, "artifactId"), props);
            String version = interpolate(text(artifact, "version"), props);
            assertTrue(
                    Files.isRegularFile(pomPath(repo, groupId, artifactId, version)),
                    "the POM of moditect module " + groupId + ":" + artifactId + ":" + version
                            + " is not in the local repository " + repo);
            collectRanges(
                    repo,
                    groupId,
                    artifactId,
                    version,
                    0,
                    groupId + ":" + artifactId + ":" + version,
                    new HashSet<>(),
                    ranges);
            checked++;
        }
        assertTrue(checked > 0, "no moditect module with a generated <moduleInfo> found");
        assertEquals(
                List.of(),
                ranges,
                "moditect resolves these ranges against Maven Central on every -Pdist build, without the pom's "
                        + "dependencyManagement: give the module as a <file> with <additionalDependencies> instead "
                        + "(see the lsp4j entries in pom.xml)");
    }

    @Test
    void everyFileModuleNamesAJarInTheLocalRepository() throws Exception {
        Path repo = localRepository();
        Document pom = parse(REPO.resolve("pom.xml"));
        Map<String, String> props = projectProperties(pom, repo);
        int checked = 0;
        for (Element module : moditectModules(pom)) {
            String file = text(module, "file");
            if (file == null) {
                continue;
            }
            Path jar = Path.of(interpolate(file, props));
            assertTrue(Files.isRegularFile(jar), "moditect <file> " + file + " is not there: " + jar);
            checked++;
        }
        assertTrue(checked > 0, "no moditect <file> module found (the lsp4j entries should be ones)");
    }
}
