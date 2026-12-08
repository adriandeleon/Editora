package com.editora.build;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringBootTest {

    @Test
    void detectsPluginsDslId() {
        String g = "plugins {\n  id 'org.springframework.boot' version '3.2.0'\n  id 'java'\n}\n";
        assertTrue(SpringBoot.isSpringBootGradle(g));
        assertEquals("bootRun", SpringBoot.gradleRunTask(g));
    }

    @Test
    void detectsLegacyPluginArtifact() {
        assertTrue(
                SpringBoot.isSpringBootGradle("classpath 'org.springframework.boot:spring-boot-gradle-plugin:2.7.0'"));
    }

    @Test
    void plainApplicationProjectRunsRun() {
        String g = "plugins {\n  id 'application'\n}\napplication {\n  mainClass = 'com.app.Main'\n}\n";
        assertFalse(SpringBoot.isSpringBootGradle(g));
        assertEquals("run", SpringBoot.gradleRunTask(g));
    }

    @Test
    void nullSafe() {
        assertFalse(SpringBoot.isSpringBootGradle(null));
        assertEquals("run", SpringBoot.gradleRunTask(null));
    }

    @org.junit.jupiter.api.Test
    void readsTheGroovyScriptFirstThenTheKotlinOneAndEmptyForNeither(@org.junit.jupiter.api.io.TempDir Path dir)
            throws Exception {
        Assertions.assertEquals("", SpringBoot.readGradleBuildFile(null));
        Assertions.assertEquals("", SpringBoot.readGradleBuildFile(dir));
        Files.writeString(dir.resolve("build.gradle.kts"), "plugins { application }\n");
        Assertions.assertEquals("plugins { application }\n", SpringBoot.readGradleBuildFile(dir));
        Files.writeString(dir.resolve("build.gradle"), "apply plugin: 'java'\n");
        Assertions.assertEquals("apply plugin: 'java'\n", SpringBoot.readGradleBuildFile(dir));
    }

    @Test
    void aGradleBuildWithAVersionCatalogUsesSpringBootThroughItsAccessors() {
        String kts =
                "plugins {\n  alias(libs.plugins.spring.boot)\n  alias(libs.plugins.spring.dependency.management)\n}\n"
                        + "dependencies {\n  implementation(libs.spring.boot.starter.web)\n}\n";
        assertTrue(SpringBoot.usesSpringBoot(kts));
        assertTrue(SpringBoot.isSpringBootGradle(kts), "bootRun, not run");
        assertTrue(SpringBoot.usesSpringBoot("alias(libs.plugins.springboot)"), "alias springboot");
        assertTrue(SpringBoot.usesSpringBoot("alias(libs.plugins.springBoot)"), "alias springBoot");
        assertTrue(SpringBoot.usesSpringBoot("implementation(libs.spring.boot.starter.data.jpa)"), "a starter alone");
        assertFalse(SpringBoot.usesSpringBoot("implementation(libs.spring.context)"), "Spring without Boot");
        assertFalse(SpringBoot.isSpringBootGradle("implementation(libs.spring.boot.starter.web)"), "no plugin applied");
    }

    @Test
    void anAggregatorIsASpringBootProjectWhenAModuleIs(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        Files.writeString(root.resolve("pom.xml"), "<packaging>pom</packaging><modules><module>services/api</module>");
        assertFalse(SpringBoot.inSpringBootProject(root.resolve("pom.xml")), "its own pom says nothing of Boot");
        assertFalse(SpringBoot.modulesUseSpringBoot(root));

        Path api = Files.createDirectories(root.resolve("services/api"));
        Files.writeString(api.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>");
        assertTrue(SpringBoot.modulesUseSpringBoot(root), "a module two levels down");

        Path deep = Files.createDirectories(root.resolve("a/b/c"));
        Files.writeString(deep.resolve("build.gradle"), "id 'org.springframework.boot'");
        Files.delete(api.resolve("pom.xml"));
        assertFalse(SpringBoot.modulesUseSpringBoot(root), "deeper than a module is looked for");
        Path output = Files.createDirectories(root.resolve("target/x"));
        Files.writeString(output.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>");
        assertFalse(SpringBoot.modulesUseSpringBoot(root), "build output is no module");
        assertFalse(SpringBoot.modulesUseSpringBoot(null));
    }

    @Test
    void buildFilesThatUseSpringBoot() {
        assertTrue(
                SpringBoot.usesSpringBoot(
                        "<parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId>"));
        assertTrue(SpringBoot.usesSpringBoot("implementation 'org.springframework.boot:spring-boot-starter-web'"));
        assertTrue(SpringBoot.usesSpringBoot("<artifactId>spring-boot-dependencies</artifactId>"));
        assertFalse(SpringBoot.usesSpringBoot("<artifactId>quarkus-bom</artifactId>"));
        assertFalse(SpringBoot.usesSpringBoot("<artifactId>spring-context</artifactId>"), "Spring without Boot");
        assertFalse(SpringBoot.usesSpringBoot(null));
        assertFalse(SpringBoot.usesSpringBoot(""));
        assertTrue(SpringBoot.usesSpringBoot("classpath 'spring-boot-gradle-plugin'"), "the legacy plugin artifact");
        assertFalse(SpringBoot.isSpringBootGradle(null));
    }

    @Test
    void aConfigurationFileIsInASpringBootProjectThroughItsNearestBuild(@TempDir Path dir) throws Exception {
        Path project = Files.createDirectories(dir.resolve("shop"));
        Files.writeString(project.resolve("pom.xml"), "<artifactId>spring-boot-starter-parent</artifactId>");
        Path props =
                Files.createDirectories(project.resolve("src/main/resources")).resolve("application.properties");

        assertTrue(SpringBoot.inSpringBootProject(props));
    }

    @Test
    void aModuleIsInOneThroughItsReactorsBuild(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("settings.gradle"), "include 'api'");
        Files.writeString(dir.resolve("build.gradle"), "plugins { id 'org.springframework.boot' version '3.5.3' }");
        Path module = Files.createDirectories(dir.resolve("api"));
        Files.writeString(module.resolve("build.gradle"), "dependencies { implementation project(':core') }");
        Path yml = Files.createDirectories(module.resolve("src/main/resources")).resolve("application.yml");

        assertTrue(SpringBoot.inSpringBootProject(yml));
    }

    @Test
    void notAboveTheRepositoryNorInAnotherFramework(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<artifactId>spring-boot-starter-parent</artifactId>");
        Path repo = Files.createDirectories(dir.resolve("quarkus-app"));
        Files.createDirectories(repo.resolve(".git"));
        Files.writeString(repo.resolve("pom.xml"), "<artifactId>quarkus-bom</artifactId>");
        Path props = Files.createDirectories(repo.resolve("src/main/resources")).resolve("application.properties");

        assertFalse(SpringBoot.inSpringBootProject(props), "a Spring Boot build above the repository is not its own");
        assertFalse(SpringBoot.inSpringBootProject(null));
    }

    @Test
    void theAppsPortComesFromItsConfiguration(@TempDir Path project) throws Exception {
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        assertEquals(SpringBoot.DEFAULT_PORT, SpringBoot.serverPort(project), "none set");
        assertEquals(SpringBoot.DEFAULT_PORT, SpringBoot.serverPort(null));

        Files.writeString(
                resources.resolve("application.yml"),
                "spring:\n  application:\n    name: x\nserver:\n  address: 0.0.0.0\n  port: 9090\n");
        assertEquals(9090, SpringBoot.serverPort(project), "YAML, under server:");

        Files.writeString(
                resources.resolve("application.properties"), "spring.application.name=x\nserver.port = 8181\n");
        assertEquals(8181, SpringBoot.serverPort(project), ".properties first");

        Files.writeString(resources.resolve("application.properties"), "server.port=${PORT:8081}\n");
        assertEquals(8081, SpringBoot.serverPort(project), "a placeholder's default");
        Files.writeString(resources.resolve("application.properties"), "server.port=${PORT}\n");
        assertEquals(9090, SpringBoot.serverPort(project), "a placeholder with no value and no default: the YAML's");
        Files.writeString(resources.resolve("application.properties"), "server.port=0\n");
        Files.delete(resources.resolve("application.yml"));
        assertEquals(SpringBoot.DEFAULT_PORT, SpringBoot.serverPort(project), "0 is a random port");
    }

    @Test
    void aFilesProjectIsTheNearestFolderWithABuild(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<project/>");
        Path module = Files.createDirectories(dir.resolve("api"));
        Files.writeString(module.resolve("build.gradle"), "");
        Path file = Files.createDirectories(module.resolve("src/main/java")).resolve("A.java");
        Files.writeString(file, "class A {}");

        assertEquals(module.toAbsolutePath().normalize(), SpringBoot.projectRoot(file));
        assertEquals(dir.toAbsolutePath().normalize(), SpringBoot.projectRoot(dir));
        assertNull(SpringBoot.projectRoot(null));
    }

    @Test
    void aProfilesFileSetsThePortWhenThatProfileIsActive(@TempDir Path project) throws Exception {
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.properties"), "server.port=9000\n");
        Files.writeString(resources.resolve("application-dev.yml"), "server:\n  port: 9100\n");
        Files.writeString(resources.resolve("application-prod.properties"), "server.port=9200\n");

        assertEquals(9000, SpringBoot.serverPort(project), "no profile active: the main file's");
        assertEquals(9100, SpringBoot.serverPort(project, List.of("dev")), "the dev profile's file beats the main one");
        assertEquals(9200, SpringBoot.serverPort(project, List.of("dev", "prod")), "the last profile wins");
        assertEquals(9100, SpringBoot.serverPort(project, List.of("prod", "dev")));
        assertEquals(9000, SpringBoot.serverPort(project, List.of("test")), "a profile with no file: the main one's");

        Files.writeString(
                resources.resolve("application.properties"), "spring.profiles.active=dev\nserver.port=9000\n");
        assertEquals(9100, SpringBoot.serverPort(project), "the profile the main file activates");
        assertEquals(9200, SpringBoot.serverPort(project, List.of("prod")), "one named at launch beats the file's");

        Path config = Files.createDirectories(resources.resolve("config"));
        Files.writeString(config.resolve("application-dev.properties"), "server.port=9300\n");
        assertEquals(9300, SpringBoot.serverPort(project), "a config/ folder's file beats its parent's");
    }

    @Test
    void aMultiDocumentFileSetsThePortOnlyInTheDocumentsForTheActiveProfiles(@TempDir Path project) throws Exception {
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.yml"), """
                server:
                  port: 9000
                ---
                spring:
                  config:
                    activate:
                      on-profile: "dev | local"
                server:
                  port: 9100
                ---
                spring.config.activate.on-profile: "!dev"
                management:
                  server:
                    port: 9999
                """);
        assertEquals(9000, SpringBoot.serverPort(project), "the dev document is for dev only");
        assertEquals(9100, SpringBoot.serverPort(project, List.of("dev")));
        assertEquals(9100, SpringBoot.serverPort(project, List.of("local")), "either of dev | local");

        Files.writeString(
                resources.resolve("application.properties"),
                "server.port=8181\n#---\nspring.config.activate.on-profile=prod\nserver.port=8282\n");
        assertEquals(8181, SpringBoot.serverPort(project));
        assertEquals(8282, SpringBoot.serverPort(project, List.of("prod")), "a .properties file's #--- documents");

        Files.delete(resources.resolve("application.properties"));
        Files.writeString(
                resources.resolve("application.yml"),
                "server:\n  port: 9000\n---\nspring:\n  profiles: dev\nserver:\n  port: 9100\n");
        assertEquals(9100, SpringBoot.serverPort(project, List.of("dev")), "Boot 2.3's spring.profiles");
        assertEquals(9000, SpringBoot.serverPort(project));
    }

    @Test
    void includedProfilesAndGroupsCountAsSpringBootWorksThemOut(@TempDir Path project) throws Exception {
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.yml"), """
                spring:
                  profiles:
                    include:
                      - common
                    active: prod
                    group:
                      prod:
                      - proddb
                      - prodweb
                      prodweb: [edge, "prod"]
                server:
                  port: 9000
                """);
        assertEquals(
                List.of("common", "prod", "proddb", "prodweb", "edge"),
                SpringBoot.profiles(project, List.of(), List.of()),
                "included first, then active, each followed by its group's members; a cycle ends");
        assertEquals(
                List.of("local"),
                SpringBoot.profiles(project, List.of("local"), List.of("x")).subList(1, 2));

        Files.writeString(resources.resolve("application-common.properties"), "server.port=9100\n");
        assertEquals(9100, SpringBoot.serverPort(project), "an included profile's file");
        Files.writeString(resources.resolve("application-edge.properties"), "server.port=9200\n");
        assertEquals(9200, SpringBoot.serverPort(project), "a group member's file, after the active profile");
        Files.writeString(resources.resolve("application-prod.properties"), "server.port=9300\n");
        assertEquals(9200, SpringBoot.serverPort(project), "a member beats the profile whose group it is in");
        assertEquals(9000, SpringBoot.serverPort(project, List.of("local"), List.of("none")), "named at launch");
        assertEquals(9100, SpringBoot.serverPort(project, List.of("local"), List.of()), "the files' include stays");

        Files.delete(resources.resolve("application.yml"));
        Files.writeString(
                resources.resolve("application.properties"),
                "spring.profiles.group.local[0]=common\nspring.profiles.group.local[1]=edge\n");
        assertEquals(List.of("local", "common", "edge"), SpringBoot.profiles(project, List.of("local"), List.of()));
        assertEquals(List.of("default"), SpringBoot.profiles(project, List.of(), List.of()), "none active: default");
        Files.writeString(resources.resolve("application-default.properties"), "server.port=9400\n");
        assertEquals(9400, SpringBoot.serverPort(project), "the default profile's file");
    }

    @Test
    void aPlaceholderIsResolvedFromTheLaunchThenTheFilesThenItsDefault(@TempDir Path project) throws Exception {
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(
                resources.resolve("application.properties"),
                "server.port=${PORT:${app.port:8081}}\napp.port=${APP_PORT:8282}\n");
        assertEquals(8282, SpringBoot.serverPort(project), "the files' own app.port, its default");
        assertEquals(
                9000,
                SpringBoot.serverPort(project, List.of(), List.of(), Map.of("APP_PORT", "9000")::get),
                "a nested one, from the launch");
        assertEquals(
                9100,
                SpringBoot.serverPort(project, List.of(), List.of(), Map.of("PORT", "9100", "APP_PORT", "1")::get),
                "the outer name first");

        Files.writeString(resources.resolve("application.properties"), "server.port=${a:1}\na=${b}\nb=${a}\n");
        assertEquals(SpringBoot.DEFAULT_PORT, SpringBoot.serverPort(project), "a cycle ends, with no port");
        assertEquals("8081", SpringBoot.resolve("${X:8081}", n -> null, 0));
        assertEquals("plain", SpringBoot.resolve("plain", n -> null, 0));
    }

    @Test
    void portsAreReadLineByLineSoNoTextIsSlow() {
        assertEquals(9000, SpringBoot.yamlPort("server:\n  # the app's\n  address: 0.0.0.0\n\n  port: 9000\n"));
        assertNull(SpringBoot.yamlPort("server:\n  port: ${PORT:8081}\n"));
        assertNull(SpringBoot.yamlPort("management:\n  server:\n    port: 9001\n"), "the management server's port");
        assertNull(SpringBoot.yamlPort("server:\nport: 9000\n"), "not under server:");
        assertEquals(8081, SpringBoot.propertiesPort("# x\r\nserver.port : 8081\r\n"));
        assertNull(SpringBoot.propertiesPort("server.port.extra=1\nserver.portable=2"));
        assertNull(SpringBoot.propertiesPort("server.port=70000"));
        // CodeQL's case for the old pattern: many tab-only lines under server: are read in linear time.
        assertNull(SpringBoot.yamlPort("server:\n" + "\t\t\n".repeat(50_000) + "x"));
    }

    @Test
    void theRunningAppsPortIsReadFromItsWebServersStartedLine() {
        assertEquals(
                8081,
                SpringBoot.startedPort("2026-12-07T10:00:00.000Z  INFO 4242 --- [demo] [main] "
                        + "o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat started on port 8081 (http) with context "
                        + "path '/'"));
        assertEquals(9000, SpringBoot.startedPort("Tomcat started on port(s): 9000 (http) with context path ''"));
        assertEquals(43117, SpringBoot.startedPort("Jetty started on port 43117 (http/1.1) with context path '/'"));
        assertEquals(
                8080, SpringBoot.startedPort("o.s.b.web.embedded.netty.NettyWebServer : Netty started on port 8080"));
        assertEquals(8443, SpringBoot.startedPort("Undertow started on port(s) 8443 (https)"));
        assertNull(SpringBoot.startedPort("Tomcat initialized with port 8080 (http)"), "not up yet");
        assertNull(SpringBoot.startedPort("Started DemoApplication in 1.9 seconds"));
        assertNull(SpringBoot.startedPort("Tomcat started on port 0 (http)"));
    }
}
