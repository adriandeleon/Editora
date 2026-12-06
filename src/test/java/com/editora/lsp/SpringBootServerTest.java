package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringBootServerTest {

    @Test
    void spring_boots_configuration_file_names_route_to_its_ids() {
        assertEquals(
                SpringBootServer.PROPERTIES_LANGUAGE_ID, SpringBootServer.routeLanguageId("application.properties"));
        assertEquals(
                SpringBootServer.PROPERTIES_LANGUAGE_ID,
                SpringBootServer.routeLanguageId("application-dev.properties"));
        assertEquals(SpringBootServer.YAML_LANGUAGE_ID, SpringBootServer.routeLanguageId("application.yml"));
        assertEquals(SpringBootServer.YAML_LANGUAGE_ID, SpringBootServer.routeLanguageId("application-prod.yaml"));
        assertEquals(SpringBootServer.YAML_LANGUAGE_ID, SpringBootServer.routeLanguageId("bootstrap.yml"));
        assertEquals(SpringBootServer.YAML_LANGUAGE_ID, SpringBootServer.routeLanguageId("Application.YML"));
    }

    @Test
    void other_files_of_similar_names_do_not() {
        for (String name : List.of(
                "applicationContext.xml",
                "application_old.properties",
                "application-.properties",
                "application.json",
                "application",
                "messages.properties",
                "app.yml",
                "docker-compose.yml")) {
            assertNull(SpringBootServer.routeLanguageId(name), name);
            assertFalse(SpringBootServer.isConfigFile(name), name);
        }
        assertNull(SpringBootServer.routeLanguageId(null));
    }

    @Test
    void the_route_ids_are_served_by_the_spring_boot_server() {
        assertEquals(
                SpringBootServer.SERVER_ID, LspServerRegistry.serverIdFor(SpringBootServer.PROPERTIES_LANGUAGE_ID));
        assertEquals(SpringBootServer.SERVER_ID, LspServerRegistry.serverIdFor(SpringBootServer.YAML_LANGUAGE_ID));
        // the server keys its handling on these ids: they reach it unchanged
        assertEquals(
                SpringBootServer.YAML_LANGUAGE_ID,
                LspServerRegistry.protocolLanguageId(SpringBootServer.YAML_LANGUAGE_ID));
        // a plain .properties or .yml stays where it was
        assertNull(LspServerRegistry.serverIdFor("properties"));
        assertEquals("yaml", LspServerRegistry.serverIdFor("yaml"));
        assertEquals("spring-boot-language-server", LspServerRegistry.displayNameFor(SpringBootServer.SERVER_ID));
        assertEquals("", LspServerRegistry.defaultCommandFor(SpringBootServer.SERVER_ID), "blank = not installed");
    }

    @Test
    void only_its_two_route_ids_are_its_own() {
        assertTrue(SpringBootServer.isRouteLanguage(SpringBootServer.PROPERTIES_LANGUAGE_ID));
        assertTrue(SpringBootServer.isRouteLanguage(SpringBootServer.YAML_LANGUAGE_ID));
        assertFalse(SpringBootServer.isRouteLanguage("properties"));
        assertFalse(SpringBootServer.isRouteLanguage("yaml"));
        assertFalse(SpringBootServer.isRouteLanguage(null));
    }

    @Test
    void installed_means_java_and_its_jar(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String javaExe = ProcessHandle.current().info().command().orElse("java");
        Path jar = dir.resolve("spring-boot-language-server-2.4.0.jar");
        List<String> command = List.of(javaExe, "-Xmx1024m", "-jar", jar.toString());

        assertFalse(LspManager.available(SpringBootServer.SERVER_ID, command), "a jar that is gone: not installed");
        Files.writeString(jar, "PK");
        assertTrue(LspManager.available(SpringBootServer.SERVER_ID, command));
        assertTrue(
                LspManager.available(SpringBootServer.SERVER_ID, List.of(javaExe, "-version")), "no jar to look for");
        assertFalse(LspManager.available(SpringBootServer.SERVER_ID, List.of()), "no command: not installed");
        assertFalse(LspManager.available(
                SpringBootServer.SERVER_ID, List.of(dir.resolve("no-java").toString(), "-jar", jar.toString())));
    }

    @Test
    void the_project_folder_goes_before_the_jar() {
        Path root = Path.of("/work/shop").toAbsolutePath();
        List<String> argv = List.of("java", "-Xmx1024m", "-jar", "/x/server.jar");

        List<String> out = SpringBootServer.withProjectDir(argv, root);

        assertEquals(
                List.of("java", "-Xmx1024m", "-Dspring.boot.ls.project.dir=" + root, "-jar", "/x/server.jar"), out);
        assertEquals(out, SpringBootServer.withProjectDir(out, root), "one already there is replaced, not repeated");
        Path other = Path.of("/work/other").toAbsolutePath();
        assertTrue(SpringBootServer.withProjectDir(out, other).contains("-Dspring.boot.ls.project.dir=" + other));
        assertEquals(5, SpringBootServer.withProjectDir(out, other).size());
    }

    @Test
    void a_command_without_a_jar_is_left_alone() {
        List<String> argv = List.of("spring-boot-ls", "--stdio");
        assertEquals(argv, SpringBootServer.withProjectDir(argv, Path.of("/p")));
        assertNull(SpringBootServer.jarOf(argv));
        assertEquals(Path.of("/x/s.jar"), SpringBootServer.jarOf(List.of("java", "-jar", "/x/s.jar")));
        assertNull(SpringBootServer.jarOf(List.of("java", "-jar")));
    }

    @Test
    void the_server_is_told_the_client_runs_commands_so_it_installs_them() {
        var declared = LanguageServerSession.clientCapabilities(SpringBootServer.SERVER_ID)
                .getWorkspace()
                .getExecuteCommand();
        assertTrue(declared != null, "without it every sts/... command fails as unsupported");
        assertFalse(Boolean.TRUE.equals(declared.getDynamicRegistration()), "static: listed in its capabilities");
    }
}
