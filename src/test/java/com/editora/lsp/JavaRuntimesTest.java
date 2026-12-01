package com.editora.lsp;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaRuntimesTest {

    @Test
    void readsTheModernVersionScheme() {
        assertEquals(21, JavaRuntimes.majorFromRelease("JAVA_VERSION=\"21.0.11\"\nOS_NAME=\"Linux\"\n"));
        assertEquals(25, JavaRuntimes.majorFromRelease("MODULES=\"x\"\nJAVA_VERSION=\"25\"\n"));
    }

    @Test
    void readsTheLegacyOneDotEightScheme() {
        assertEquals(8, JavaRuntimes.majorFromRelease("JAVA_VERSION=\"1.8.0_402\""));
    }

    @Test
    void anUnreadableReleaseFileIsZeroNotAnException() {
        assertEquals(0, JavaRuntimes.majorFromRelease(null));
        assertEquals(0, JavaRuntimes.majorFromRelease(""));
        assertEquals(0, JavaRuntimes.majorFromRelease("OS_NAME=\"Linux\""));
        assertEquals(0, JavaRuntimes.majorFromRelease("JAVA_VERSION=\"unknown\""));
        assertEquals(0, JavaRuntimes.majorFromRelease("JAVA_VERSION"));
    }

    @Test
    void executionEnvironmentNamesMatchWhatJdtlsExpects() {
        assertEquals("JavaSE-1.8", JavaRuntimes.executionEnvironment(8));
        assertEquals("JavaSE-11", JavaRuntimes.executionEnvironment(11));
        assertEquals("JavaSE-25", JavaRuntimes.executionEnvironment(25));
    }

    @Test
    void newestFirstAndOnlyItIsDefault() {
        List<Map<String, Object>> out = JavaRuntimes.runtimes(List.of(
                new JavaRuntimes.Jdk(17, "/jdk17"),
                new JavaRuntimes.Jdk(25, "/jdk25"),
                new JavaRuntimes.Jdk(21, "/jdk21")));
        assertEquals(
                List.of("JavaSE-25", "JavaSE-21", "JavaSE-17"),
                out.stream().map(m -> (String) m.get("name")).toList());
        assertEquals(Boolean.TRUE, out.get(0).get("default"));
        assertEquals(
                1, out.stream().filter(m -> m.containsKey("default")).count(), "jdtls accepts at most one default");
    }

    /**
     * The user's JDK is jdtls's default: Gradle runs on it and a folder without a build file
     * compiles for it. Marking the newest handed Gradle 9.7 a JDK 27 it cannot run on.
     */
    @Test
    void thePreferredJdkIsTheDefaultAndHoldsItsMajorsSlot() {
        var jdks = List.of(
                new JavaRuntimes.Jdk(27, "/jdk27"),
                new JavaRuntimes.Jdk(25, "/jdk25.0.4"),
                new JavaRuntimes.Jdk(25, "/jdk25.0.1"),
                new JavaRuntimes.Jdk(21, "/jdk21"));
        List<Map<String, Object>> out = JavaRuntimes.runtimes(jdks, "/jdk25.0.1");
        assertEquals(
                List.of("/jdk27", "/jdk25.0.1", "/jdk21"),
                out.stream().map(m -> m.get("path")).toList());
        assertEquals("/jdk25.0.1", JavaRuntimes.defaultPath(out));
        assertEquals(1, out.stream().filter(m -> m.containsKey("default")).count());

        assertEquals(
                "/jdk27", JavaRuntimes.defaultPath(JavaRuntimes.runtimes(jdks, "/not/installed")), "else the newest");
        assertEquals("/jdk27", JavaRuntimes.defaultPath(JavaRuntimes.runtimes(jdks, null)));
        assertNull(JavaRuntimes.defaultPath(List.of()));
    }

    @Test
    void theDefaultJdkSettingComesBeforeJavaHome() {
        assertEquals("/chosen", JavaRuntimes.preferredHome(" /chosen ", "/env"));
        assertEquals("/env", JavaRuntimes.preferredHome("", "/env"));
        assertNull(JavaRuntimes.preferredHome(null, " "));
    }

    /** jdtls's launcher needs Java 21; with JAVA_HOME on 17 it could not start. */
    @Test
    void jdtlsIsGivenAJavaNewEnoughToRunOn() {
        var jdks = List.of(
                new JavaRuntimes.Jdk(17, "/jdk17"),
                new JavaRuntimes.Jdk(21, "/jdk21"),
                new JavaRuntimes.Jdk(25, "/jdk25"));
        String exe = File.separatorChar == '\\' ? "java.exe" : "java";
        // As the code builds it: on Windows Path.of turns "/jdk25" into "\jdk25".
        Function<String, String> javaIn = home -> Path.of(home, "bin", exe).toString();

        assertEquals(new JavaRuntimes.ServerJava(null, false), JavaRuntimes.serverJava(21, jdks, null), "fine as is");
        assertEquals(new JavaRuntimes.ServerJava(null, false), JavaRuntimes.serverJava(0, jdks, null), "unknown: left");
        assertEquals(
                new JavaRuntimes.ServerJava(javaIn.apply("/jdk25"), false),
                JavaRuntimes.serverJava(17, jdks, null),
                "the newest that qualifies");
        assertEquals(
                new JavaRuntimes.ServerJava(javaIn.apply("/jdk21"), false),
                JavaRuntimes.serverJava(17, jdks, "/jdk21"),
                "the user's choice when it qualifies");
        assertEquals(
                new JavaRuntimes.ServerJava(javaIn.apply("/jdk25"), false),
                JavaRuntimes.serverJava(17, jdks, "/jdk17"),
                "not when it is too old itself");
        assertEquals(
                new JavaRuntimes.ServerJava(null, true),
                JavaRuntimes.serverJava(17, List.of(new JavaRuntimes.Jdk(17, "/jdk17")), null),
                "nothing new enough: say so");
    }

    /**
     * jdtls is started on {@link com.editora.process.ProcessRunner#augmentedPath()}, the login shell's PATH first, so
     * its launcher and the Java it would pick are looked up there, not on Editora's own PATH. Started from a shell
     * whose JDK 25 led while the login shell led with a JDK 21, Editora judged the launcher's Java new enough, passed
     * no {@code --java-executable}, and jdtls ran on 21: it exited at once, and each start waited out a minute's
     * initialize timeout.
     */
    @Test
    void theLauncherAndItsJavaAreFoundOnThePathJdtlsIsStartedWith(@TempDir Path dir) throws Exception {
        Path plugins = Files.createDirectories(dir.resolve("jdtls/plugins"));
        Path bin = Files.createDirectories(dir.resolve("jdtls/bin"));
        Path launcher = Files.writeString(bin.resolve("jdtls"), "#!/bin/sh\n");
        launcher.toFile().setExecutable(true);
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Bundle-RequiredExecutionEnvironment", "JavaSE-27");
        try (var out = new JarOutputStream(
                Files.newOutputStream(plugins.resolve("org.eclipse.jdt.core_3.48.0.jar")), manifest)) {
            out.putNextEntry(new JarEntry("a.txt"));
            out.closeEntry();
        }
        Path jdkBin = Files.createDirectories(dir.resolve("jdk27/bin"));
        Path java = Files.writeString(jdkBin.resolve(File.separatorChar == '\\' ? "java.exe" : "java"), "");
        java.toFile().setExecutable(true);
        Files.writeString(dir.resolve("jdk27/release"), "JAVA_VERSION=\"27\"\n");
        com.editora.process.ProcessRunner.useAugmentedPathForTest(bin + File.pathSeparator + jdkBin);
        try {
            assertEquals(27, JavaRuntimes.serverMinMajor("jdtls"), "the jdtls on the launch PATH");
            String javaHome = System.getenv("JAVA_HOME");
            if (javaHome == null || !Files.isDirectory(Path.of(javaHome))) {
                assertEquals(27, JavaRuntimes.launcherJavaMajor(), "the java on the launch PATH");
            }
        } finally {
            com.editora.process.ProcessRunner.useAugmentedPathForTest(null);
        }
    }

    /**
     * jdtls 1.63's bundles need Java 25 though its launcher checks for 21: the floor is read from the install, so a
     * launcher on 21 is given the 25 Editora found.
     */
    @Test
    void theFloorIsReadFromTheInstalledJdtlsBundles(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path plugins = Files.createDirectories(dir.resolve("jdtls/plugins"));
        Path bin = Files.createDirectories(dir.resolve("jdtls/bin"));
        Path launcher = Files.writeString(bin.resolve("jdtls"), "#!/bin/sh\n");
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Bundle-RequiredExecutionEnvironment", "JavaSE-25");
        try (var out = new JarOutputStream(
                Files.newOutputStream(plugins.resolve("org.eclipse.jdt.core_3.48.0.jar")), manifest)) {
            out.putNextEntry(new JarEntry("a.txt"));
            out.closeEntry();
        }
        assertEquals(25, JavaRuntimes.serverMinMajor(launcher.toString()));
        // an Update in place: read again, not kept from before
        manifest.getMainAttributes().putValue("Bundle-RequiredExecutionEnvironment", "JavaSE-27");
        try (var out = new JarOutputStream(
                Files.newOutputStream(plugins.resolve("org.eclipse.jdt.core_3.48.0.jar")), manifest)) {
            out.putNextEntry(new JarEntry("a.txt"));
            out.closeEntry();
        }
        assertEquals(27, JavaRuntimes.serverMinMajor(launcher.toString()), "the updated bundles' floor");
        assertEquals(
                21, JavaRuntimes.serverMinMajor(dir.resolve("none/bin/jdtls").toString()), "unknown: 21");

        List<JavaRuntimes.Jdk> jdks = List.of(new JavaRuntimes.Jdk(21, "/jdk21"), new JavaRuntimes.Jdk(25, "/jdk25"));
        String exe = File.separatorChar == '\\' ? "java.exe" : "java";
        assertEquals(
                new JavaRuntimes.ServerJava(Path.of("/jdk25", "bin", exe).toString(), false),
                JavaRuntimes.serverJava(21, jdks, "/jdk21", 25),
                "a launcher on 21 runs jdtls on the 25");
        assertEquals(
                new JavaRuntimes.ServerJava(null, true),
                JavaRuntimes.serverJava(21, List.of(new JavaRuntimes.Jdk(21, "/jdk21")), null, 25),
                "none new enough: said, not a crash loop");
    }

    @Test
    void oneEntryPerExecutionEnvironment() {
        // sdkman's "current" symlink and its target are the same JDK reached two ways; two entries naming
        // JavaSE-25 would make jdtls reject the whole setting.
        List<Map<String, Object>> out = JavaRuntimes.runtimes(
                List.of(new JavaRuntimes.Jdk(25, "/jdk25"), new JavaRuntimes.Jdk(25, "/other25")));
        assertEquals(1, out.size());
        assertEquals("JavaSE-25", out.get(0).get("name"));
    }

    @Test
    void junkEntriesAreDropped() {
        assertTrue(JavaRuntimes.runtimes(null).isEmpty());
        assertTrue(JavaRuntimes.runtimes(List.of()).isEmpty());
        assertTrue(
                JavaRuntimes.runtimes(List.of(new JavaRuntimes.Jdk(0, "/nope"))).isEmpty());
        assertTrue(JavaRuntimes.runtimes(List.of(new JavaRuntimes.Jdk(21, " "))).isEmpty());
    }

    @Test
    void discoveryFindsTheRunningJdkAtLeast() {
        // Editora always runs on a JDK, so this can never legitimately be empty — and an empty setting is
        // exactly the state that leaves a project's JRE container unresolved.
        List<Map<String, Object>> out = JavaRuntimes.runtimes(JavaRuntimes.discover());
        assertFalse(out.isEmpty(), "the JVM running the tests must be discovered");
        assertTrue(out.stream().allMatch(m -> ((String) m.get("name")).startsWith("JavaSE-")));
    }

    @Test
    void majorsAreDistinctAndNewestFirst() {
        // Several installs commonly share a major — a 25 and a 25.0.4 side by side.
        List<JavaRuntimes.Jdk> jdks = List.of(
                new JavaRuntimes.Jdk(17, "/a"),
                new JavaRuntimes.Jdk(25, "/b"),
                new JavaRuntimes.Jdk(25, "/c"),
                new JavaRuntimes.Jdk(21, "/d"));
        Assertions.assertEquals(List.of(25, 21, 17), JavaRuntimes.majorsDescending(jdks));
    }

    /** A JDK whose release file could not be parsed has major 0 — not a version to offer. */
    @Test
    void majorsSkipsUnparsedRuntimesAndNull() {
        Assertions.assertEquals(
                List.of(21),
                JavaRuntimes.majorsDescending(List.of(new JavaRuntimes.Jdk(0, "/x"), new JavaRuntimes.Jdk(21, "/y"))));
        Assertions.assertTrue(JavaRuntimes.majorsDescending(null).isEmpty());
    }

    /**
     * A jlinked runtime image is not a JDK, however convincing its {@code release} file is.
     *
     * <p>This is Editora's own packaged runtime ({@code <app>/lib/runtime}): a real {@code release} saying
     * {@code JAVA_VERSION="25.0.4"} and no compiler — on Linux no {@code bin/} at all, since
     * {@code scripts/aot_build.java} deletes it. Accepting it made {@code java.home} claim the JavaSE-25
     * slot in every packaged build and jdtls reject it ("does not point to a JDK").
     */
    @Test
    void aRuntimeImageWithAReleaseFileButNoCompilerIsNotAJdk(@TempDir Path tmp) throws Exception {
        Path runtime = Files.createDirectory(tmp.resolve("runtime"));
        Files.writeString(runtime.resolve("release"), "JAVA_VERSION=\"25.0.4\"\n");
        assertFalse(JavaRuntimes.hasCompiler(runtime), "no bin/ at all — the Linux app-image layout");

        // Windows keeps bin/ (the JVM lives there) but still ships no compiler.
        Files.createDirectory(runtime.resolve("bin"));
        Files.writeString(runtime.resolve("bin").resolve("java"), "");
        assertFalse(JavaRuntimes.hasCompiler(runtime), "bin/java is a runtime; only javac makes it a JDK");
    }

    @Test
    void aRealJdkIsAccepted(@TempDir Path tmp) throws Exception {
        Path jdk = Files.createDirectory(tmp.resolve("jdk"));
        Files.createDirectory(jdk.resolve("bin"));
        Files.writeString(jdk.resolve("bin").resolve("javac"), "");
        assertTrue(JavaRuntimes.hasCompiler(jdk));

        Path win = Files.createDirectory(tmp.resolve("win"));
        Files.createDirectory(win.resolve("bin"));
        Files.writeString(win.resolve("bin").resolve("javac.exe"), "");
        assertTrue(JavaRuntimes.hasCompiler(win), "Windows JDK");
    }

    @Test
    void aMissingDirectoryIsNotAJdk(@TempDir Path tmp) {
        assertFalse(JavaRuntimes.hasCompiler(null));
        assertFalse(JavaRuntimes.hasCompiler(tmp.resolve("nope")));
    }

    /**
     * Within a major a JDK with its sources is preferred, and one without gets the online API docs: a distro
     * JDK whose {@code src.zip} links to a package not installed gave jdtls JDK parameters as {@code arg0} and no
     * signature-help docs.
     */
    @Test
    void aJdkWithItsSourcesIsPreferredEvenOverThePreferredJdkOfTheSameVersion(
            @org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path distro = Files.createDirectories(dir.resolve("distro21/lib"));
        Files.createSymbolicLink(distro.resolve("src.zip"), dir.resolve("not-installed/src.zip"));
        Path sdk = Files.createDirectories(dir.resolve("sdk21/lib"));
        Files.writeString(sdk.resolve("src.zip"), "zip");
        Path newer = Files.createDirectories(dir.resolve("sdk25/lib"));
        String distroHome = distro.getParent().toString();
        String sdkHome = sdk.getParent().toString();
        String newerHome = newer.getParent().toString();

        List<Map<String, Object>> out = JavaRuntimes.runtimes(
                List.of(
                        new JavaRuntimes.Jdk(21, distroHome),
                        new JavaRuntimes.Jdk(21, sdkHome),
                        new JavaRuntimes.Jdk(25, newerHome)),
                distroHome);

        assertEquals(newerHome, out.get(0).get("path"));
        assertEquals(sdkHome, out.get(1).get("path"), "the twin with sources stands in for the preferred JDK");
        assertEquals(true, out.get(1).get("default"), "and is the default in its place (fifth review DF1)");
        assertNull(out.get(0).get("default"));
        assertNull(out.get(1).get("javadoc"), "no javadoc url: JDT already has the release's docs");
    }

    /**
     * The preferred JDK is recognised through a symlink or an alias: on macOS a temp folder is {@code /var/…}
     * while its real path is {@code /private/var/…}, and on Windows an 8.3 short name differs from the long one.
     * Comparing the resolved preferred home with each JDK's unresolved path lost the default on both.
     */
    @Test
    void thePreferredJdkIsFoundThroughASymlink(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path real = Files.createDirectories(dir.resolve("jdk21/lib"));
        Files.writeString(real.resolve("src.zip"), "zip");
        Path newer = Files.createDirectories(dir.resolve("jdk25/lib"));
        Files.writeString(newer.resolve("src.zip"), "zip");
        Path link;
        try {
            link = Files.createSymbolicLink(dir.resolve("linked21"), real.getParent());
        } catch (UnsupportedOperationException | IOException e) {
            Assumptions.abort("no symlinks here: " + e);
            return;
        }
        List<JavaRuntimes.Jdk> jdks = List.of(
                new JavaRuntimes.Jdk(21, link.toString()),
                new JavaRuntimes.Jdk(25, newer.getParent().toString()));

        List<Map<String, Object>> out =
                JavaRuntimes.runtimes(jdks, real.getParent().toString());

        assertEquals(link.toString(), out.get(1).get("path"));
        assertEquals(true, out.get(1).get("default"), "the JDK listed through the link is the preferred one");
        assertNull(out.get(0).get("default"));
    }

    /** Doctor's hint: the default JDK has no sources and no JDK of its version has them. */
    @Test
    void aDefaultJdkWithNoSourcesAnywhereIsNamed(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path distro = Files.createDirectories(dir.resolve("distro21/lib"));
        Path sdk = Files.createDirectories(dir.resolve("sdk21/lib"));
        Files.writeString(sdk.resolve("src.zip"), "zip");
        String distroHome = distro.getParent().toString();
        var bare = new JavaRuntimes.Jdk(21, distroHome);
        assertEquals(bare, JavaRuntimes.withoutSources(List.of(bare), distroHome));
        assertNull(
                JavaRuntimes.withoutSources(
                        List.of(bare, new JavaRuntimes.Jdk(21, sdk.getParent().toString())), distroHome),
                "a twin with sources stands in");
    }

    /** Every JDK a project may get is checked for sources, not only the default. */
    @Test
    void aProjectJdkWithoutSourcesIsNamedThoughTheDefaultHasThem(@org.junit.jupiter.api.io.TempDir Path dir)
            throws Exception {
        Path distro = Files.createDirectories(dir.resolve("distro21/lib"));
        Path sdk25 = Files.createDirectories(dir.resolve("sdk25/lib"));
        Files.writeString(sdk25.resolve("src.zip"), "zip");
        var jdk21 = new JavaRuntimes.Jdk(21, distro.getParent().toString());
        var jdk25 = new JavaRuntimes.Jdk(25, sdk25.getParent().toString());
        assertEquals(List.of(jdk21), JavaRuntimes.allWithoutSources(List.of(jdk21, jdk25), jdk25.path()));
        assertEquals(jdk21, JavaRuntimes.withoutSources(List.of(jdk21, jdk25), jdk25.path()));
    }

    /**
     * Doctor names the bare JDKs the project gets, not every bare JDK on the machine: a distro JDK 21 warned in a
     * release-25 project.
     */
    @Test
    void onlyTheProjectsJdkIsChecked(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path distro = Files.createDirectories(dir.resolve("distro21/lib"));
        Path sdk25 = Files.createDirectories(dir.resolve("sdk25/lib"));
        Files.writeString(sdk25.resolve("src.zip"), "zip");
        var jdk21 = new JavaRuntimes.Jdk(21, distro.getParent().toString());
        var jdk25 = new JavaRuntimes.Jdk(25, sdk25.getParent().toString());
        Path p25 = Files.createDirectories(dir.resolve("p25"));
        Files.writeString(
                p25.resolve("pom.xml"), "<properties><maven.compiler.release>25</maven.compiler.release></properties>");
        Path p21 = Files.createDirectories(dir.resolve("p21"));
        Files.writeString(
                p21.resolve("build.gradle.kts"), "java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }");
        List<JavaRuntimes.Jdk> jdks = List.of(jdk21, jdk25);
        assertEquals(List.of(), JavaRuntimes.withoutSourcesFor(jdks, jdk25.path(), p25), "release 25: it has sources");
        assertEquals(
                List.of(jdk21), JavaRuntimes.withoutSourcesFor(jdks, jdk25.path(), p21), "release 21: it has none");
        assertEquals(List.of(), JavaRuntimes.withoutSourcesFor(jdks, jdk25.path(), null), "no project: the default's");
    }

    @Test
    void theStatedReleaseIsRead(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("build.gradle"), "sourceCompatibility = JavaVersion.VERSION_17\n");
        assertEquals(17, JavaRuntimes.statedRelease(dir));
        Files.writeString(
                dir.resolve("pom.xml"), "<plugin><configuration><release>11</release></configuration></plugin>");
        assertEquals(11, JavaRuntimes.statedRelease(dir), "the pom first");
        Files.writeString(dir.resolve("pom.xml"), "<maven.compiler.source>1.8</maven.compiler.source>");
        assertEquals(8, JavaRuntimes.statedRelease(dir));
        assertEquals(0, JavaRuntimes.statedRelease(dir.resolve("none")));
    }

    /** Spring Boot's java.version, a ${property}, comments, release before source, Kotlin and a reactor (CP2). */
    @Test
    void theStatedReleaseReadsCommonBuildFiles(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path boot = Files.createDirectories(dir.resolve("boot"));
        Files.writeString(boot.resolve("pom.xml"), "<properties><java.version>17</java.version></properties>");
        assertEquals(17, JavaRuntimes.statedRelease(boot));
        Path prop = Files.createDirectories(dir.resolve("prop"));
        Files.writeString(
                prop.resolve("pom.xml"),
                "<properties><jdk>21</jdk>" + "<maven.compiler.release>${jdk}</maven.compiler.release></properties>");
        assertEquals(21, JavaRuntimes.statedRelease(prop));
        Path order = Files.createDirectories(dir.resolve("order"));
        Files.writeString(
                order.resolve("pom.xml"),
                "<!-- <maven.compiler.release>8</maven.compiler.release> -->"
                        + "<maven.compiler.source>1.8</maven.compiler.source><maven.compiler.release>17</maven.compiler.release>");
        assertEquals(17, JavaRuntimes.statedRelease(order), "release before source; the comment left out");
        Path kotlin = Files.createDirectories(dir.resolve("kotlin"));
        Files.writeString(kotlin.resolve("build.gradle.kts"), "kotlin {\n    jvmToolchain(17)\n}\n");
        assertEquals(17, JavaRuntimes.statedRelease(kotlin));
        Path reactor = Files.createDirectories(dir.resolve("reactor/app"));
        Files.writeString(reactor.getParent().resolve("pom.xml"), "<modules><module>app</module></modules>");
        Files.writeString(reactor.resolve("pom.xml"), "<maven.compiler.release>11</maven.compiler.release>");
        assertEquals(11, JavaRuntimes.statedRelease(reactor.getParent()));
    }

    /**
     * Maven's precedence: the compiler plugin's release over a property, no profile's property, a parent's property;
     * Spring Boot's default; a Gradle {@code prerelease} is no release, and a sub-project's build counts (tenth review
     * CO3, DP4).
     */
    @Test
    void theStatedReleaseFollowsTheBuildsPrecedence(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path plugin = Files.createDirectories(dir.resolve("plugin"));
        Files.writeString(
                plugin.resolve("pom.xml"),
                "<properties><maven.compiler.release>21</maven.compiler.release></properties><build><plugins><plugin>"
                        + "<artifactId>maven-compiler-plugin</artifactId><configuration><release>17</release>"
                        + "</configuration></plugin></plugins></build>");
        assertEquals(17, JavaRuntimes.statedRelease(plugin), "the plugin's own release");
        Path profile = Files.createDirectories(dir.resolve("profile"));
        Files.writeString(
                profile.resolve("pom.xml"),
                "<profiles><profile><properties><maven.compiler.release>8</maven.compiler.release></properties>"
                        + "</profile></profiles><properties><maven.compiler.release>21</maven.compiler.release>"
                        + "</properties>");
        assertEquals(21, JavaRuntimes.statedRelease(profile), "a profile may not be active");
        Path child = Files.createDirectories(dir.resolve("parent/child"));
        Files.writeString(child.getParent().resolve("pom.xml"), "<properties><jdk.level>21</jdk.level></properties>");
        Files.writeString(
                child.resolve("pom.xml"),
                "<parent><artifactId>parent</artifactId></parent>"
                        + "<properties><maven.compiler.release>${jdk.level}</maven.compiler.release></properties>");
        assertEquals(21, JavaRuntimes.statedRelease(child), "the parent's property");
        Path boot = Files.createDirectories(dir.resolve("boot3"));
        Files.writeString(
                boot.resolve("pom.xml"),
                "<parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId>"
                        + "<version>3.4.1</version><relativePath/></parent>");
        assertEquals(17, JavaRuntimes.statedRelease(boot), "Spring Boot 3's default");
        Path pre = Files.createDirectories(dir.resolve("pre"));
        Files.writeString(pre.resolve("build.gradle.kts"), "val prerelease = 1\n");
        assertEquals(0, JavaRuntimes.statedRelease(pre), "no release");
        Path app = Files.createDirectories(dir.resolve("multi/app"));
        Files.writeString(app.getParent().resolve("settings.gradle.kts"), "include(\"app\")\n");
        Files.writeString(app.getParent().resolve("build.gradle.kts"), "plugins { base }\n");
        Files.writeString(
                app.resolve("build.gradle.kts"), "java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }");
        assertEquals(21, JavaRuntimes.statedRelease(app.getParent()), "the included project's");
    }

    /**
     * The layouts the tenth review's reading still misread: a module inheriting its parent's release or managed
     * plugin, a Boot parent's version first, an MR-jar execution, every include, a variable named release, a version
     * catalog and a convention plugin.
     */
    @Test
    void theStatedReleaseFollowsInheritanceAndConventions(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path implicit = Files.createDirectories(dir.resolve("implicit/child"));
        Files.writeString(
                implicit.getParent().resolve("pom.xml"),
                "<properties><maven.compiler.release>17</maven.compiler.release></properties>");
        Files.writeString(implicit.resolve("pom.xml"), "<parent><artifactId>p</artifactId></parent>");
        assertEquals(17, JavaRuntimes.statedRelease(implicit), "inherited, not named");
        Path managed = Files.createDirectories(dir.resolve("managed/child"));
        Files.writeString(
                managed.getParent().resolve("pom.xml"),
                "<build><pluginManagement><plugins><plugin><artifactId>maven-compiler-plugin</artifactId>"
                        + "<configuration><release>17</release></configuration></plugin></plugins></pluginManagement></build>");
        Files.writeString(managed.resolve("pom.xml"), "<parent><artifactId>p</artifactId></parent>");
        assertEquals(17, JavaRuntimes.statedRelease(managed), "the parent's pluginManagement");
        Path override = Files.createDirectories(dir.resolve("override"));
        Files.writeString(
                override.resolve("pom.xml"),
                "<build><pluginManagement><plugins><plugin><artifactId>maven-compiler-plugin</artifactId>"
                        + "<configuration><release>11</release></configuration></plugin></plugins></pluginManagement>"
                        + "<plugins><plugin><artifactId>maven-compiler-plugin</artifactId><configuration><release>17"
                        + "</release></configuration></plugin></plugins></build>");
        assertEquals(17, JavaRuntimes.statedRelease(override), "<plugins> before <pluginManagement>");
        Path mrjar = Files.createDirectories(dir.resolve("mrjar"));
        Files.writeString(
                mrjar.resolve("pom.xml"),
                "<plugin><artifactId>maven-compiler-plugin</artifactId><executions><execution><configuration>"
                        + "<release>9</release></configuration></execution></executions><configuration><release>17"
                        + "</release></configuration></plugin>");
        assertEquals(17, JavaRuntimes.statedRelease(mrjar), "an execution's release is not the project's");
        Path boot = Files.createDirectories(dir.resolve("bootorder"));
        Files.writeString(
                boot.resolve("pom.xml"),
                "<parent><groupId>org.springframework.boot</groupId><version>3.3.4</version>"
                        + "<artifactId>spring-boot-starter-parent</artifactId></parent><version>1.0.0</version>");
        assertEquals(17, JavaRuntimes.statedRelease(boot), "the parent's version, not the project's");
        Path two = Files.createDirectories(dir.resolve("two/lib"));
        Files.createDirectories(dir.resolve("two/app"));
        Files.writeString(two.getParent().resolve("settings.gradle.kts"), "include(\"app\", \"lib\")\n");
        Files.writeString(two.getParent().resolve("app/build.gradle.kts"), "plugins { java }\n");
        Files.writeString(
                two.resolve("build.gradle.kts"),
                "java { toolchain { languageVersion = " + "JavaLanguageVersion.of(17) } }\n");
        assertEquals(17, JavaRuntimes.statedRelease(two.getParent()), "every include");
        Path def = Files.createDirectories(dir.resolve("def"));
        Files.writeString(
                def.resolve("build.gradle"),
                "def release = 3\njava { toolchain { " + "languageVersion = JavaLanguageVersion.of(21) } }\n");
        assertEquals(21, JavaRuntimes.statedRelease(def), "a variable named release is none");
        Path catalog = Files.createDirectories(dir.resolve("catalog/gradle"));
        Files.writeString(catalog.resolve("libs.versions.toml"), "[versions]\njdk = \"21\"\n");
        Files.writeString(catalog.getParent().resolve("settings.gradle.kts"), "\n");
        Files.writeString(
                catalog.getParent().resolve("build.gradle.kts"),
                "java { toolchain { languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt())) } }\n");
        assertEquals(21, JavaRuntimes.statedRelease(catalog.getParent()), "a version catalog's");
        Path conv = Files.createDirectories(dir.resolve("conv/buildSrc/src/main/kotlin"));
        Files.writeString(
                conv.resolve("java-conventions.gradle.kts"),
                "java { toolchain { " + "languageVersion = JavaLanguageVersion.of(21) } }\n");
        Files.writeString(dir.resolve("conv/build.gradle.kts"), "plugins { id(\"java-conventions\") }\n");
        assertEquals(21, JavaRuntimes.statedRelease(dir.resolve("conv")), "a convention plugin's");
    }

    /**
     * A multi-line include, a convention plugin beside buildSrc's own build file, a Gradle property, and a Boot module
     * whose folder above is an aggregator, not its parent.
     */
    @Test
    void theStatedReleaseReadsTheTwelfthReviewsLayouts(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path multi = Files.createDirectories(dir.resolve("gincml/lib"));
        Files.createDirectories(dir.resolve("gincml/app"));
        Files.writeString(
                multi.getParent().resolve("settings.gradle.kts"), "include(\n    \"app\",\n    \"lib\",\n)\n");
        Files.writeString(
                multi.resolve("build.gradle.kts"),
                "java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }");
        assertEquals(17, JavaRuntimes.statedRelease(multi.getParent()), "an include over several lines");
        Path bsrc = Files.createDirectories(dir.resolve("gbsrc/buildSrc/src/main/kotlin"));
        Path gbsrc = dir.resolve("gbsrc");
        Files.writeString(gbsrc.resolve("settings.gradle.kts"), "\n");
        Files.writeString(gbsrc.resolve("build.gradle.kts"), "plugins { id(\"java-conventions\") }\n");
        Files.writeString(
                gbsrc.resolve("buildSrc/build.gradle.kts"), "plugins { `kotlin-dsl` }\nkotlin { jvmToolchain(17) }\n");
        Files.writeString(
                bsrc.resolve("java-conventions.gradle.kts"),
                "plugins { java }\njava { toolchain { languageVersion = JavaLanguageVersion.of(21) } }\n");
        assertEquals(21, JavaRuntimes.statedRelease(gbsrc), "the convention plugin's, not buildSrc's own");
        Path props = Files.createDirectories(dir.resolve("gprops"));
        Files.writeString(props.resolve("settings.gradle"), "\n");
        Files.writeString(props.resolve("gradle.properties"), "org.gradle.caching=true\njavaVersion=21\n");
        Files.writeString(
                props.resolve("build.gradle"),
                "java { toolchain { languageVersion = JavaLanguageVersion.of(providers.gradleProperty('javaVersion')"
                        + ".get()) } }\n");
        assertEquals(21, JavaRuntimes.statedRelease(props), "a Gradle property");
        Path app = Files.createDirectories(dir.resolve("aggnotparent/app"));
        Files.writeString(
                app.getParent().resolve("pom.xml"),
                "<groupId>demo</groupId><artifactId>aggregator</artifactId><modules><module>app</module></modules>"
                        + "<properties><maven.compiler.release>11</maven.compiler.release></properties>");
        Files.writeString(
                app.resolve("pom.xml"),
                "<parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId>"
                        + "<version>3.3.4</version></parent><artifactId>app</artifactId>");
        assertEquals(17, JavaRuntimes.statedRelease(app), "Boot 3's, not the aggregator's");
    }

    /** A Groovy include list over several lines, and a bare Gradle property in a toolchain. */
    @Test
    void theStatedReleaseReadsTheThirteenthReviewsLayouts(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path lib = Files.createDirectories(dir.resolve("gincml2/lib"));
        Files.createDirectories(dir.resolve("gincml2/app"));
        Files.writeString(
                lib.getParent().resolve("settings.gradle"), "include 'app',\n        'lib'\nrootProject.name = 'x'\n");
        Files.writeString(
                lib.resolve("build.gradle"), "java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }");
        assertEquals(17, JavaRuntimes.statedRelease(lib.getParent()), "the list's second line");
        Path props = Files.createDirectories(dir.resolve("gprops2"));
        Files.writeString(props.resolve("settings.gradle"), "\n");
        Files.writeString(props.resolve("gradle.properties"), "javaVersion=17\n");
        Files.writeString(
                props.resolve("build.gradle"),
                "java { toolchain { languageVersion = JavaLanguageVersion.of(javaVersion) } }\n");
        assertEquals(17, JavaRuntimes.statedRelease(props), "a bare property");
        Files.writeString(
                props.resolve("build.gradle"),
                "java { toolchain { languageVersion = JavaLanguageVersion.of(jdk) } }\n");
        assertEquals(0, JavaRuntimes.statedRelease(props), "a name no property has");
    }

    // --- Java debug review 2, B102: one JDK for the program and jdtls's build -------------------------------

    @Test
    void theSettingsJdkThenPathsJavaThenJavaHomeIsTheDefault() {
        assertEquals("/chosen", JavaRuntimes.preferredHome("/chosen", "/path-jdk", "/env"));
        assertEquals("/path-jdk", JavaRuntimes.preferredHome("", "/path-jdk", "/env"), "what Run starts a file with");
        assertEquals("/env", JavaRuntimes.preferredHome("", null, "/env"));
        assertNull(JavaRuntimes.preferredHome(null, " ", ""));
    }

    @Test
    void aLaunchersHomeIsTheFolderAboveItsBin() {
        assertEquals(Path.of("/opt/jdk-25").toString(), JavaRuntimes.homeOfPath(Path.of("/opt/jdk-25/bin/java")));
        assertNull(JavaRuntimes.homeOfPath(Path.of("/usr/local/java")));
        assertNull(JavaRuntimes.homeOfPath(Path.of("/opt/jdk/bin/javac")));
        assertNull(JavaRuntimes.homeOf("java"), "a bare name is not a JDK");
    }

    @Test
    void theDefaultRuntimesMajorIsReadFromItsName() {
        assertEquals(
                25,
                JavaRuntimes.defaultMajor(List.of(
                        Map.of("name", "JavaSE-27", "path", "/j27"),
                        Map.of("name", "JavaSE-25", "path", "/j25", "default", true))));
        assertEquals(
                8, JavaRuntimes.defaultMajor(List.of(Map.of("name", "JavaSE-1.8", "path", "/j8", "default", true))));
        assertNull(JavaRuntimes.defaultMajor(List.of(Map.of("name", "JavaSE-25", "path", "/j25"))));
    }

    @Test
    void theRuntimesSettingsCarryTheGradleJdkAndAShortDaemonIdleTime() {
        List<Map<String, Object>> runtimes = List.of(Map.of("name", "JavaSE-25", "path", "/j25", "default", true));
        Map<String, Object> java = ServerInitOptions.withRuntimes(
                Map.of("configuration", Map.of("updateBuildConfiguration", "automatic")), runtimes);
        assertEquals(
                Map.of("updateBuildConfiguration", "automatic", "runtimes", runtimes),
                java.get("configuration"),
                "a push keeps the other configuration keys");
        assertEquals(
                Map.of(
                        "gradle",
                        Map.of("java", Map.of("home", "/j25"), "arguments", ServerInitOptions.GRADLE_DAEMON_ARGUMENTS)),
                java.get("import"));
        assertEquals(
                Map.of("a", 1), ServerInitOptions.withRuntimes(Map.of("a", 1), List.of()), "no JDKs known: unchanged");
    }

    // --- Java debug review 3, A204 / C201: only a real JDK counts, and one discover() missed is still given ----

    private static Path fakeJdk(Path dir, int major) throws Exception {
        Files.createDirectories(dir.resolve("bin"));
        Files.writeString(dir.resolve("bin").resolve("java"), "");
        Files.writeString(dir.resolve("bin").resolve("javac"), "");
        Files.writeString(dir.resolve("release"), "JAVA_VERSION=\"" + major + ".0.2\"\n");
        return dir;
    }

    @Test
    void aJavaLauncherOutsideAJdkHasNoHome(@TempDir Path tmp) throws Exception {
        // macOS's /usr/bin/java is a stub binary, not a link: its folder above bin/ is no JDK (C201)
        Path usr = Files.createDirectories(tmp.resolve("usr/bin"));
        Files.writeString(usr.resolve("java"), "");
        assertNull(JavaRuntimes.homeOf(usr.resolve("java").toString()));
        assertFalse(JavaRuntimes.isJdkHome(tmp.resolve("usr").toString()));

        Path jdk = fakeJdk(tmp.resolve("jdk-21"), 21);
        assertEquals(
                jdk.toRealPath().toString(),
                JavaRuntimes.homeOf(jdk.resolve("bin/java").toString()));
        assertTrue(JavaRuntimes.isJdkHome(jdk.toString()));

        Path modulesOnly = Files.createDirectories(tmp.resolve("img/lib"));
        Files.writeString(modulesOnly.resolve("modules"), "");
        assertTrue(JavaRuntimes.isJdkHome(tmp.resolve("img").toString()), "a lib/modules image is a Java install");
        assertFalse(JavaRuntimes.isJdkHome(null));
        assertFalse(JavaRuntimes.isJdkHome(" "));
    }

    @Test
    void thePreferredJdkIsGivenToJdtlsEvenWhenNoSearchedFolderHoldsIt(@TempDir Path tmp) throws Exception {
        // PATH's java from a tarball in /opt: discover() never looks there (A204)
        Path opt = fakeJdk(tmp.resolve("opt/jdk-21-custom"), 21);
        List<JavaRuntimes.Jdk> found =
                List.of(new JavaRuntimes.Jdk(27, "/sdk/27"), new JavaRuntimes.Jdk(25, "/sdk/25"));

        List<Map<String, Object>> runtimes = JavaRuntimes.runtimes(found, opt.toString(), true);

        assertEquals(opt.toRealPath().toString(), JavaRuntimes.defaultPath(runtimes), "not the newest, 27");
        assertEquals(21, JavaRuntimes.defaultMajor(runtimes));
        assertEquals(3, runtimes.size());
        // a remote host's JDKs are not looked for on this machine's disk
        assertEquals("/sdk/27", JavaRuntimes.defaultPath(JavaRuntimes.runtimes(found, opt.toString(), false)));
        // nothing to add when it is no JDK, or already known
        assertEquals(
                found, JavaRuntimes.withPreferred(found, tmp.resolve("gone").toString()));
        assertEquals(found, JavaRuntimes.withPreferred(found, null));
        List<JavaRuntimes.Jdk> withIt = JavaRuntimes.withPreferred(found, opt.toString());
        assertEquals(withIt, JavaRuntimes.withPreferred(withIt, opt.toString()));
    }
}
