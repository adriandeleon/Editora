package com.editora.build;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Release review RUN-1: Add Starters reads the Spring Boot version a build inherits — a Maven module's reactor parent
 * (and its properties), a Gradle subproject's root build, {@code settings.gradle}'s {@code pluginManagement}, the
 * version catalog and {@code gradle.properties} — and says null rather than guess when nothing names it.
 */
class SpringBootVersionTest {

    @TempDir
    Path dir;

    private Path write(String rel, String text) throws Exception {
        Path f = dir.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
        return f;
    }

    private static final String MODULE_POM = """
            <project>
              <parent><groupId>com.example</groupId><artifactId>reactor</artifactId><version>1.0</version></parent>
              <artifactId>app</artifactId>
            </project>
            """;

    @Test
    void aReactorModuleGetsItsParentsBootVersion() throws Exception {
        Path root = write("pom.xml", """
                <project>
                  <parent>
                    <groupId>org.springframework.boot</groupId>
                    <artifactId>spring-boot-starter-parent</artifactId>
                    <version>3.5.3</version>
                  </parent>
                  <groupId>com.example</groupId><artifactId>reactor</artifactId><packaging>pom</packaging>
                </project>
                """);
        Path module = write("app/pom.xml", MODULE_POM);
        assertEquals(new SpringBootVersion.Found("3.5.3", root), SpringBootVersion.of(module, MODULE_POM));
    }

    @Test
    void aModuleBomImportReadsThePropertyItsParentSets() throws Exception {
        write("pom.xml", """
                <project><artifactId>reactor</artifactId>
                  <properties><spring-boot.version>3.4.7</spring-boot.version></properties>
                </project>
                """);
        String module = """
                <project>
                  <parent><artifactId>reactor</artifactId></parent>
                  <artifactId>app</artifactId>
                  <dependencyManagement><dependencies><dependency>
                    <groupId>org.springframework.boot</groupId><artifactId>spring-boot-dependencies</artifactId>
                    <version>${spring-boot.version}</version><type>pom</type><scope>import</scope>
                  </dependency></dependencies></dependencyManagement>
                </project>
                """;
        Path pom = write("app/pom.xml", module);
        assertEquals(new SpringBootVersion.Found("3.4.7", pom), SpringBootVersion.of(pom, module));
    }

    @Test
    void anUnrelatedPomAboveIsNotTheParent() throws Exception {
        write("pom.xml", """
                <project><artifactId>aggregator</artifactId>
                  <parent><artifactId>spring-boot-starter-parent</artifactId><version>3.5.3</version></parent>
                </project>
                """);
        Path pom = write("app/pom.xml", MODULE_POM);
        assertNull(
                SpringBootVersion.of(pom, MODULE_POM), "parent is 'reactor', the pom above is not it: never guessed");
    }

    @Test
    void aGradleSubprojectGetsTheRootsPluginVersion() throws Exception {
        write("settings.gradle", "include 'app'\n");
        Path rootBuild =
                write("build.gradle", "plugins {\n  id 'org.springframework.boot' version '3.5.3' apply false\n}\n");
        String text = "plugins {\n  id 'java'\n  id 'org.springframework.boot'\n}\n";
        Path build = write("app/build.gradle", text);
        assertEquals(new SpringBootVersion.Found("3.5.3", rootBuild), SpringBootVersion.of(build, text));
    }

    @Test
    void settingsPluginManagementNamesIt() throws Exception {
        Path settings = write("settings.gradle.kts", """
                pluginManagement {
                  plugins { id("org.springframework.boot") version "3.3.13" }
                }
                include("app")
                """);
        String text = "plugins { id(\"org.springframework.boot\") }\n";
        Path build = write("app/build.gradle.kts", text);
        assertEquals(new SpringBootVersion.Found("3.3.13", settings), SpringBootVersion.of(build, text));
    }

    @Test
    void aCatalogAliasReadsTheCatalog() throws Exception {
        write("settings.gradle.kts", "include(\"app\")\n");
        Path toml = write("gradle/libs.versions.toml", """
                [versions]
                springBoot = "3.5.4" # the Boot line
                [plugins]
                spring-boot = { id = "org.springframework.boot", version.ref = "springBoot" }
                """);
        String text = "plugins { alias(libs.plugins.spring.boot) }\n";
        Path build = write("app/build.gradle.kts", text);
        assertEquals(new SpringBootVersion.Found("3.5.4", toml), SpringBootVersion.of(build, text));
        assertEquals("3.2.1", SpringBootVersion.catalog("[plugins]\nboot = \"org.springframework.boot:3.2.1\"\n"));
        assertEquals(
                "3.1.0",
                SpringBootVersion.catalog("[libraries]\nboot-bom = { module ="
                        + " \"org.springframework.boot:spring-boot-dependencies\", version = \"3.1.0\" }\n"));
    }

    @Test
    void aPropertyInGradlePropertiesFillsThePluginVersion() throws Exception {
        write("settings.gradle", "");
        Path props = write("gradle.properties", "springBootVersion=3.5.1\n");
        String text = "plugins { id 'org.springframework.boot' version \"${springBootVersion}\" }\n";
        Path build = write("build.gradle", text);
        assertEquals(new SpringBootVersion.Found("3.5.1", build), SpringBootVersion.of(build, text));
        String bare = "plugins { id 'org.springframework.boot' }\n";
        assertEquals(new SpringBootVersion.Found("3.5.1", props), SpringBootVersion.of(build, bare));
    }

    @Test
    void nothingNamesItSoItIsNull() throws Exception {
        write("settings.gradle", "include 'app'\n");
        String text = "plugins { id 'org.springframework.boot' }\n";
        Path build = write("app/build.gradle", text);
        assertNull(SpringBootVersion.of(build, text));
        Path pom = write("solo/pom.xml", "<project><artifactId>solo</artifactId></project>");
        assertNull(SpringBootVersion.of(pom, Files.readString(pom)));
    }
}
