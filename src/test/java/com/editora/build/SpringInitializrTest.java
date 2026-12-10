package com.editora.build;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringInitializrTest {

    /** start.spring.io's answer of 2026-12-06, cut to seven starters. */
    static String metadataJson() throws IOException {
        try (InputStream in = SpringInitializrTest.class.getResourceAsStream("spring-initializr-metadata.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theMetadataOffersWholeProjectsTheVersionsAndTheStarters() throws Exception {
        SpringInitializr.Metadata m = SpringInitializr.parse(metadataJson());
        assertEquals(
                List.of("gradle-project", "gradle-project-kotlin", "maven-project"),
                m.types().values().stream().map(SpringInitializr.Option::id).toList(),
                "a lone build file (maven-build, gradle-build) is not a project");
        assertEquals("Maven", m.types().values().get(2).name());
        assertEquals("4.2.0", m.bootVersions().initial().id());
        assertEquals("4.2.1 (SNAPSHOT)", m.bootVersions().values().get(0).name());
        assertEquals("17", m.javaVersions().initial().id());
        assertEquals("properties", m.configFormats().initial().id());
        assertEquals("com.example", m.groupId());
        assertEquals("demo", m.artifactId());
        assertEquals(7, m.starters().size());
        SpringInitializr.Starter htmx = m.starters().stream()
                .filter(s -> s.id().equals("htmx"))
                .findFirst()
                .orElseThrow();
        assertEquals("[4.0.0,4.1.0-M1)", htmx.versionRange());
        assertFalse(htmx.worksWith("4.2.0"));
        assertTrue(htmx.worksWith("4.0.10"));
        assertFalse(htmx.group().isBlank());
    }

    @Test
    void aSearchPutsTheStarterNamedLikeTheQueryFirst() {
        // start.spring.io's order (December 2026): Security before SQL before AI.
        List<SpringInitializr.Starter> starters = List.of(
                starter("oauth2-client", "OAuth2 Client", "Security", "Spring Boot integration for OAuth2/OpenID."),
                starter("okta", "Okta", "Security", "Okta specific configuration for Spring Security/OAuth2."),
                starter("h2", "H2 Database", "SQL", "Provides a fast in-memory database."),
                starter("data-jpa", "Spring Data JPA", "SQL", "Persist data in SQL stores with Hibernate."),
                starter("web", "Spring Web", "Web", "Build web, including RESTful, applications."),
                starter("mcp-security", "Model Context Protocol Security", "AI", "Secures MCP servers with OAuth2."));
        assertEquals(
                List.of("h2", "oauth2-client", "okta", "mcp-security"),
                ids(SpringInitializr.search(starters, " H2 ")),
                "the name first, inside a word next, the description last");
        assertEquals(List.of("data-jpa"), ids(SpringInitializr.search(starters, "jpa")), "a word of the name");
        assertEquals(
                List.of("h2", "data-jpa"),
                ids(SpringInitializr.search(starters, "sql")),
                "a group or description match keeps Initializr's order");
        assertEquals(6, SpringInitializr.search(starters, "").size(), "nothing typed: all, in Initializr's order");
        assertEquals(List.of(), SpringInitializr.search(starters, "kafka"));
    }

    private static SpringInitializr.Starter starter(String id, String name, String group, String description) {
        return new SpringInitializr.Starter(id, name, description, group, "");
    }

    private static List<String> ids(List<SpringInitializr.Starter> starters) {
        return starters.stream().map(SpringInitializr.Starter::id).toList();
    }

    @Test
    void anAnswerThatIsNotMetadataIsRefused() {
        assertThrows(IOException.class, () -> SpringInitializr.parse("[]"));
        assertThrows(IOException.class, () -> SpringInitializr.parse("{\"type\":{\"values\":[]}}"));
        assertThrows(IOException.class, () -> SpringInitializr.parse("<html>"));
    }

    @Test
    void aChoiceStartsOnItsDefaultOrItsFirstValue() {
        SpringInitializr.Option a = new SpringInitializr.Option("a", "A");
        SpringInitializr.Option b = new SpringInitializr.Option("b", "B");
        assertEquals(b, new SpringInitializr.Choice(List.of(a, b), "b").initial());
        assertEquals(a, new SpringInitializr.Choice(List.of(a, b), "gone").initial());
        assertNull(new SpringInitializr.Choice(List.of(), "a").initial());
    }

    @Test
    void bootVersionsOrderMilestonesBeforeCandidatesBeforeSnapshotsBeforeTheRelease() {
        assertTrue(SpringInitializr.compare("4.3.0-M1", "4.3.0-RC1") < 0);
        assertTrue(SpringInitializr.compare("4.3.0-RC1", "4.3.0-SNAPSHOT") < 0);
        assertTrue(SpringInitializr.compare("4.3.0-SNAPSHOT", "4.3.0") < 0);
        assertTrue(SpringInitializr.compare("4.3.0-M2", "4.3.0-M10") < 0);
        assertTrue(SpringInitializr.compare("4.2.10", "4.10.0") < 0);
        assertEquals(0, SpringInitializr.compare("4.2.0", "4.2.0.RELEASE"));
        assertTrue(SpringInitializr.compare("4.2.1-SNAPSHOT", "4.2.0") > 0);
    }

    @Test
    void aRangeHoldsTheVersionsBetweenItsBrackets() {
        assertTrue(SpringInitializr.compatible("[4.0.0,4.3.0-M1)", "4.0.0"));
        assertTrue(SpringInitializr.compatible("[4.0.0,4.3.0-M1)", "4.2.1-SNAPSHOT"));
        assertFalse(SpringInitializr.compatible("[4.0.0,4.3.0-M1)", "4.3.0-M1"));
        assertFalse(SpringInitializr.compatible("[4.0.0,4.3.0-M1)", "3.5.8"));
        assertFalse(SpringInitializr.compatible("(4.0.0,4.3.0]", "4.0.0"));
        assertTrue(SpringInitializr.compatible("(4.0.0,4.3.0]", "4.3.0"));
        assertTrue(SpringInitializr.compatible("4.0.0", "4.2.0"), "a bare version: it or later");
        assertFalse(SpringInitializr.compatible("4.0.0", "3.5.0"));
        assertTrue(SpringInitializr.compatible("[4.1.0,)", "9.0.0"));
        assertTrue(SpringInitializr.compatible("", "1.0.0"));
        assertTrue(SpringInitializr.compatible(null, "1.0.0"));
        assertTrue(SpringInitializr.compatible("[4.0.0", "1.0.0"), "unreadable: allowed");
    }

    @Test
    void thePackageComesFromTheGroupAndTheArtifact() {
        assertEquals("com.example.orderservice", SpringInitializr.defaultPackage("com.example", "order-service"));
        assertEquals("com.acme._2fa", SpringInitializr.defaultPackage("com.Acme", "2fa"));
        assertEquals("demo", SpringInitializr.defaultPackage("", "demo"));
    }

    @Test
    void aRequestNamesItsFirstProblem() {
        assertNull(request("com.acme", "shop", "com.acme.shop").firstProblem());
        assertEquals("groupId", request("com..acme", "shop", "com.acme.shop").firstProblem());
        assertEquals("groupId", request("", "shop", "com.acme.shop").firstProblem());
        assertEquals(
                "artifactId", request("com.acme", "my shop", "com.acme.shop").firstProblem());
        assertEquals(
                "artifactId", request("com.acme", "shop.api", "com.acme.shop").firstProblem());
        assertEquals("package", request("com.acme", "shop", "com.acme.1shop").firstProblem());
        assertEquals("package", request("com.acme", "shop", "").firstProblem());
    }

    @Test
    void theStarterZipCarriesEveryChoiceAndUnpacksIntoAFolderNamedAfterTheProject() {
        SpringInitializr.Request r = new SpringInitializr.Request(
                "maven-project",
                "4.2.0",
                "21",
                "java",
                "jar",
                "yaml",
                "com.acme",
                "shop",
                "com.acme.shop",
                List.of("web", "actuator"));
        assertEquals(
                "https://start.spring.io/starter.zip?type=maven-project&bootVersion=4.2.0&javaVersion=21&language=java"
                        + "&packaging=jar&configurationFileFormat=yaml&groupId=com.acme&artifactId=shop&name=shop"
                        + "&packageName=com.acme.shop&baseDir=shop&dependencies=web%2Cactuator",
                SpringInitializr.starterZip(SpringInitializr.DEFAULT_URL, r).toString());
        SpringInitializr.Request none =
                new SpringInitializr.Request("gradle-project", "", "", "", "", "", "g", "a", "g.a", List.of());
        assertEquals(
                "https://start.spring.io/starter.zip?type=gradle-project&groupId=g&artifactId=a&name=a&packageName=g.a"
                        + "&baseDir=a",
                SpringInitializr.starterZip("https://start.spring.io/", none).toString(),
                "blank choices are left to Initializr");
        assertEquals(
                "https://start.spring.io/metadata/client",
                SpringInitializr.metadata(" ").toString());
    }

    @Test
    void anErrorAnswerSaysWhy() {
        assertEquals(
                "Unknown dependency 'nope' check project metadata",
                SpringInitializr.errorMessage("{\"status\":400,\"error\":\"Bad Request\","
                        + "\"message\":\"Unknown dependency 'nope' check project metadata\"}"));
        assertNull(SpringInitializr.errorMessage("<html>oops</html>"));
        assertNull(SpringInitializr.errorMessage("{}"));
        assertNull(SpringInitializr.errorMessage(null));
    }

    @Test
    void theBuildToolComesFromTheProjectType() {
        assertEquals(BuildTool.MAVEN, SpringInitializr.buildOf("maven-project"));
        assertEquals(BuildTool.GRADLE, SpringInitializr.buildOf("gradle-project-kotlin"));
        assertNull(SpringInitializr.buildOf("sbt-project"));
    }

    private static SpringInitializr.Request request(String group, String artifact, String pkg) {
        return new SpringInitializr.Request(
                "maven-project", "4.2.0", "21", "java", "jar", "properties", group, artifact, pkg, List.of());
    }
}
