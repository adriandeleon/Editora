package com.editora.build;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Add Starters on the builds start.spring.io writes (Spring Boot 4.2.0 with Spring Web, December 2026) and its
 * {@code /dependencies} answer for 4.2.0: each build gets the starters chosen the way Initializr writes them, with
 * the BOM a starter needs, and keeps the rest of the file as it was.
 */
class SpringStartersTest {

    static String fixture(String name) throws IOException {
        try (InputStream in = SpringStartersTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static SpringStarters.Dependencies deps() throws IOException {
        return SpringStarters.parse(fixture("spring-initializr-dependencies.json"));
    }

    static List<SpringStarters.Coordinates> chosen(String... ids) throws IOException {
        SpringStarters.Dependencies d = deps();
        return java.util.Arrays.stream(ids).map(d.starters()::get).toList();
    }

    @Test
    void initializrsAnswerIsRead() throws Exception {
        SpringStarters.Dependencies d = deps();
        assertEquals("4.2.0", d.bootVersion());
        assertEquals(
                new SpringStarters.Coordinates(
                        "org.springframework.ai",
                        "spring-ai-starter-model-transformers",
                        "compile",
                        null,
                        "spring-ai",
                        null),
                d.starters().get("spring-ai-transformers"));
        assertEquals("3.2.1", d.starters().get("springdoc-openapi").version());
        assertEquals("2.1.0", d.boms().get("spring-ai").version());
        assertEquals(
                "https://build.shibboleth.net/maven/releases",
                d.repositories().get("shibboleth-releases").url());
        assertThrows(IOException.class, () -> SpringStarters.parse("{\"status\":400}"));
        assertEquals(
                URI.create("https://start.acme.example/dependencies?bootVersion=4.2.0"),
                SpringInitializr.dependencies("https://start.acme.example/", "4.2.0"));
        assertEquals(URI.create("https://start.spring.io/dependencies"), SpringInitializr.dependencies("", null));
    }

    @Test
    void theKindAndBootVersionAreReadFromTheBuild() throws Exception {
        assertEquals(SpringStarters.Kind.MAVEN, SpringStarters.Kind.of(Path.of("/p/pom.xml")));
        assertEquals(SpringStarters.Kind.GRADLE_KOTLIN, SpringStarters.Kind.of(Path.of("build.gradle.kts")));
        assertNull(SpringStarters.Kind.of(Path.of("settings.gradle")));
        for (String f : List.of("pom.xml", "build.gradle", "build.gradle.kts")) {
            assertEquals(
                    "4.2.0",
                    SpringStarters.bootVersion(
                            SpringStarters.Kind.of(Path.of(f)), fixture("spring-starters-" + f + ".txt")),
                    f);
        }
        String bom = """
                <project>
                  <properties><spring-boot.version>4.1.3</spring-boot.version></properties>
                  <dependencyManagement><dependencies><dependency>
                    <groupId>org.springframework.boot</groupId>
                    <artifactId>spring-boot-dependencies</artifactId>
                    <version>${spring-boot.version}</version>
                    <type>pom</type><scope>import</scope>
                  </dependency></dependencies></dependencyManagement>
                </project>
                """;
        assertEquals("4.1.3", SpringStarters.bootVersion(SpringStarters.Kind.MAVEN, bom), "the BOM's property");
        assertNull(
                SpringStarters.bootVersion(
                        SpringStarters.Kind.MAVEN,
                        "<project><parent><artifactId>acme-parent</artifactId><version>7</version></parent></project>"),
                "a company parent does not say");
    }

    @Test
    void aPomGetsTheStartersItsBomAndKeepsTheRest() throws Exception {
        String pom = fixture("spring-starters-pom.xml.txt");
        String after = SpringStarters.add(
                SpringStarters.Kind.MAVEN,
                pom,
                chosen("web", "lombok", "postgresql", "testcontainers", "spring-ai-transformers", "springdoc-openapi"),
                deps());
        String expectedDependencies = """
                		<dependency>
                			<groupId>org.springframework.boot</groupId>
                			<artifactId>spring-boot-starter-webmvc-test</artifactId>
                			<scope>test</scope>
                		</dependency>
                		<dependency>
                			<groupId>org.projectlombok</groupId>
                			<artifactId>lombok</artifactId>
                			<optional>true</optional>
                		</dependency>
                		<dependency>
                			<groupId>org.postgresql</groupId>
                			<artifactId>postgresql</artifactId>
                			<scope>runtime</scope>
                		</dependency>
                		<dependency>
                			<groupId>org.testcontainers</groupId>
                			<artifactId>testcontainers-junit-jupiter</artifactId>
                			<scope>test</scope>
                		</dependency>
                		<dependency>
                			<groupId>org.springframework.ai</groupId>
                			<artifactId>spring-ai-starter-model-transformers</artifactId>
                		</dependency>
                		<dependency>
                			<groupId>org.springdoc</groupId>
                			<artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
                			<version>3.2.1</version>
                		</dependency>
                	</dependencies>

                	<dependencyManagement>
                		<dependencies>
                			<dependency>
                				<groupId>org.springframework.ai</groupId>
                				<artifactId>spring-ai-bom</artifactId>
                				<version>2.1.0</version>
                				<type>pom</type>
                				<scope>import</scope>
                			</dependency>
                		</dependencies>
                	</dependencyManagement>

                	<build>
                """;
        assertTrue(after.contains(expectedDependencies), after);
        assertEquals(1, count(after, "spring-boot-starter-webmvc</artifactId>"), "Spring Web was there already");
        assertTrue(after.startsWith(pom.substring(0, pom.indexOf("\t<dependencies>"))), "the head is untouched");
        assertTrue(
                after.endsWith(lines(
                        "\t<build>",
                        "\t\t<plugins>",
                        "\t\t\t<plugin>",
                        "\t\t\t\t<groupId>org.springframework.boot</groupId>",
                        "\t\t\t\t<artifactId>spring-boot-maven-plugin</artifactId>",
                        "\t\t\t</plugin>",
                        "\t\t\t<plugin>",
                        "\t\t\t\t<groupId>org.apache.maven.plugins</groupId>",
                        "\t\t\t\t<artifactId>maven-compiler-plugin</artifactId>",
                        "\t\t\t\t<executions>",
                        "\t\t\t\t\t<execution>",
                        "\t\t\t\t\t\t<id>default-compile</id>",
                        "\t\t\t\t\t\t<phase>compile</phase>",
                        "\t\t\t\t\t\t<goals>",
                        "\t\t\t\t\t\t\t<goal>compile</goal>",
                        "\t\t\t\t\t\t</goals>",
                        "\t\t\t\t\t\t<configuration>",
                        "\t\t\t\t\t\t\t<annotationProcessorPaths>",
                        "\t\t\t\t\t\t\t\t<path>",
                        "\t\t\t\t\t\t\t\t\t<groupId>org.projectlombok</groupId>",
                        "\t\t\t\t\t\t\t\t\t<artifactId>lombok</artifactId>",
                        "\t\t\t\t\t\t\t\t</path>",
                        "\t\t\t\t\t\t\t</annotationProcessorPaths>",
                        "\t\t\t\t\t\t</configuration>",
                        "\t\t\t\t\t</execution>",
                        "\t\t\t\t\t<execution>",
                        "\t\t\t\t\t\t<id>default-testCompile</id>",
                        "\t\t\t\t\t\t<phase>test-compile</phase>",
                        "\t\t\t\t\t\t<goals>",
                        "\t\t\t\t\t\t\t<goal>testCompile</goal>",
                        "\t\t\t\t\t\t</goals>",
                        "\t\t\t\t\t\t<configuration>",
                        "\t\t\t\t\t\t\t<annotationProcessorPaths>",
                        "\t\t\t\t\t\t\t\t<path>",
                        "\t\t\t\t\t\t\t\t\t<groupId>org.projectlombok</groupId>",
                        "\t\t\t\t\t\t\t\t\t<artifactId>lombok</artifactId>",
                        "\t\t\t\t\t\t\t\t</path>",
                        "\t\t\t\t\t\t\t</annotationProcessorPaths>",
                        "\t\t\t\t\t\t</configuration>",
                        "\t\t\t\t\t</execution>",
                        "\t\t\t\t</executions>",
                        "\t\t\t</plugin>",
                        "\t\t</plugins>",
                        "\t</build>",
                        "",
                        "</project>")),
                "Lombok runs as Initializr's own pom runs it (start.spring.io, 4.1.3, December 2026): " + after);
        assertEquals(
                after,
                SpringStarters.add(
                        SpringStarters.Kind.MAVEN, after, chosen("lombok", "spring-ai-transformers"), deps()),
                "added twice: nothing more");
    }

    @Test
    void aPomWithoutDependenciesOrWithProcessorPathsIsWrittenAsInitializrWould() throws Exception {
        String bare = """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <build>
                        <plugins>
                            <plugin>
                                <artifactId>maven-compiler-plugin</artifactId>
                                <configuration>
                                    <annotationProcessorPaths>
                                        <path>
                                            <groupId>org.mapstruct</groupId>
                                            <artifactId>mapstruct-processor</artifactId>
                                        </path>
                                    </annotationProcessorPaths>
                                </configuration>
                            </plugin>
                        </plugins>
                    </build>
                </project>
                """;
        String after = SpringStarters.add(SpringStarters.Kind.MAVEN, bare, chosen("actuator", "lombok"), deps());
        assertTrue(
                after.contains(lines(
                        "    <modelVersion>4.0.0</modelVersion>",
                        "    <dependencies>",
                        "        <dependency>",
                        "            <groupId>org.springframework.boot</groupId>",
                        "            <artifactId>spring-boot-starter-actuator</artifactId>",
                        "        </dependency>",
                        "        <dependency>",
                        "            <groupId>org.projectlombok</groupId>",
                        "            <artifactId>lombok</artifactId>",
                        "            <optional>true</optional>",
                        "        </dependency>",
                        "    </dependencies>",
                        "",
                        "    <build>")),
                "before <build>, four spaces as the file: " + after);
        assertTrue(
                after.contains(lines(
                        "                            <artifactId>mapstruct-processor</artifactId>",
                        "                        </path>",
                        "                        <path>",
                        "                            <groupId>org.projectlombok</groupId>",
                        "                            <artifactId>lombok</artifactId>",
                        "                        </path>",
                        "                    </annotationProcessorPaths>")),
                "with paths, the compiler runs only those named: " + after);

        String compiler = lines(
                "<project>",
                "  <dependencies>",
                "    <dependency>",
                "      <groupId>org.projectlombok</groupId>",
                "      <artifactId>lombok</artifactId>",
                "      <optional>true</optional>",
                "    </dependency>",
                "  </dependencies>",
                "  <build>",
                "    <plugins>",
                "      <plugin>",
                "        <artifactId>maven-compiler-plugin</artifactId>",
                "        <configuration>",
                "          <release>25</release>",
                "        </configuration>",
                "      </plugin>",
                "    </plugins>",
                "  </build>",
                "</project>");
        String withProcessor =
                SpringStarters.add(SpringStarters.Kind.MAVEN, compiler, chosen("configuration-processor"), deps());
        assertTrue(
                withProcessor.contains(lines(
                        "          <release>25</release>",
                        "          <annotationProcessorPaths>",
                        "            <path>",
                        "              <groupId>org.projectlombok</groupId>",
                        "              <artifactId>lombok</artifactId>",
                        "            </path>",
                        "            <path>",
                        "              <groupId>org.springframework.boot</groupId>",
                        "              <artifactId>spring-boot-configuration-processor</artifactId>",
                        "            </path>",
                        "          </annotationProcessorPaths>",
                        "        </configuration>")),
                "the plugin's own configuration gets the paths, with Lombok kept running: " + withProcessor);
        assertEquals(1, count(withProcessor, "maven-compiler-plugin"), withProcessor);

        String empty = "<project>\n  <dependencies/>\n</project>\n";
        assertEquals("""
                <project>
                  <dependencies>
                    <dependency>
                      <groupId>org.postgresql</groupId>
                      <artifactId>postgresql</artifactId>
                      <scope>runtime</scope>
                    </dependency>
                  </dependencies>
                </project>
                """, SpringStarters.add(SpringStarters.Kind.MAVEN, empty, chosen("postgresql"), deps()));
    }

    @Test
    void aStarterInAnotherRepositoryBringsItsRepository() throws Exception {
        SpringStarters.Dependencies d = SpringStarters.parse("""
                {"bootVersion":"4.2.0",
                 "dependencies":{"idp":{"groupId":"net.shibboleth","artifactId":"idp-starter","scope":"compile",
                                        "repository":"shibboleth-releases"}},
                 "repositories":{"shibboleth-releases":{"name":"Shibboleth Releases Repository",
                                 "url":"https://build.shibboleth.net/maven/releases","snapshotEnabled":false}}}
                """);
        List<SpringStarters.Coordinates> idp = List.of(d.starters().get("idp"));
        String pom = SpringStarters.add(SpringStarters.Kind.MAVEN, "<project>\n</project>\n", idp, d);
        assertTrue(pom.contains("""
                    <repositories>
                        <repository>
                            <id>shibboleth-releases-repository</id>
                            <name>Shibboleth Releases Repository</name>
                            <url>https://build.shibboleth.net/maven/releases</url>
                            <snapshots>
                                <enabled>false</enabled>
                            </snapshots>
                        </repository>
                    </repositories>
                """), pom);
        String gradle = SpringStarters.add(
                SpringStarters.Kind.GRADLE_KOTLIN, fixture("spring-starters-build.gradle.kts.txt"), idp, d);
        assertTrue(
                gradle.contains(
                        "\tmavenCentral()\n\tmaven { url = uri(\"https://build.shibboleth.net/maven/releases\") }\n}"),
                gradle);
    }

    @Test
    void aGradleBuildGetsTheStartersInItsOwnDsl() throws Exception {
        String groovy = fixture("spring-starters-build.gradle.txt");
        String after = SpringStarters.add(
                SpringStarters.Kind.GRADLE_GROOVY,
                groovy,
                chosen("web", "lombok", "postgresql", "spring-ai-transformers", "springdoc-openapi"),
                deps());
        assertTrue(after.contains("""
                dependencies {
                	implementation 'org.springframework.boot:spring-boot-starter-webmvc'
                	testImplementation 'org.springframework.boot:spring-boot-starter-webmvc-test'
                	testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
                	compileOnly 'org.projectlombok:lombok'
                	annotationProcessor 'org.projectlombok:lombok'
                	runtimeOnly 'org.postgresql:postgresql'
                	implementation 'org.springframework.ai:spring-ai-starter-model-transformers'
                	implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1'
                }

                dependencyManagement {
                	imports {
                		mavenBom 'org.springframework.ai:spring-ai-bom:2.1.0'
                	}
                }

                tasks.named('test') {
                """), after);

        String kotlin = fixture("spring-starters-build.gradle.kts.txt");
        String kts = SpringStarters.add(
                SpringStarters.Kind.GRADLE_KOTLIN, kotlin, chosen("spring-ai-transformers", "testcontainers"), deps());
        assertTrue(kts.contains("""
                	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
                	implementation("org.springframework.ai:spring-ai-starter-model-transformers")
                	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
                }

                dependencyManagement {
                	imports {
                		mavenBom("org.springframework.ai:spring-ai-bom:2.1.0")
                	}
                }
                """), kts);
        assertEquals(kts, SpringStarters.add(SpringStarters.Kind.GRADLE_KOTLIN, kts, chosen("testcontainers"), deps()));
    }

    @Test
    void withoutTheDependencyManagementPluginTheBomIsAPlatform() throws Exception {
        String build = """
                plugins {
                    id("org.springframework.boot") version "4.2.0" // a { in a comment: } skipped
                }

                val note = "dependencies { not a block }"

                dependencyManagement {
                    imports {
                        mavenBom("org.example:other-bom:1")
                    }
                }

                dependencies {
                    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
                }
                """;
        String after =
                SpringStarters.add(SpringStarters.Kind.GRADLE_KOTLIN, build, chosen("spring-ai-transformers"), deps());
        assertTrue(after.contains("""
                    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
                    implementation(platform("org.springframework.ai:spring-ai-bom:2.1.0"))
                    implementation("org.springframework.ai:spring-ai-starter-model-transformers")
                }
                """), after);
        assertFalse(
                after.contains("spring-ai-bom:2.1.0\")\n        }"), "not in a block the plugin is not there to read");
        assertTrue(after.contains("val note = \"dependencies { not a block }\""));
    }

    @Test
    void aBuildWithNoDependenciesBlockGetsOne() throws Exception {
        assertEquals(
                "plugins {\n    id 'java'\n}\n\ndependencies {\n    runtimeOnly 'org.postgresql:postgresql'\n}\n",
                SpringStarters.add(
                        SpringStarters.Kind.GRADLE_GROOVY,
                        "plugins {\n    id 'java'\n}\n",
                        chosen("postgresql"),
                        deps()));
    }

    private static String lines(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) {
            n++;
        }
        return n;
    }

    /**
     * Release review RUN-9: a starter a Gradle build takes through its version catalog was offered again unticked,
     * and ticking it added it a second time as raw coordinates.
     */
    @Test
    void aStarterNamedThroughTheVersionCatalogIsInTheBuild() {
        SpringStarters.Coordinates web = new SpringStarters.Coordinates(
                "org.springframework.boot", "spring-boot-starter-web", "compile", null, null, null);
        SpringStarters.Coordinates jpa = new SpringStarters.Coordinates(
                "org.springframework.boot", "spring-boot-starter-data-jpa", "compile", null, null, null);
        SpringStarters.Coordinates lombok =
                new SpringStarters.Coordinates("org.projectlombok", "lombok", "compile", null, null, null);
        String build = "plugins {\n    id 'io.freefair.lombok' version '8.10'\n}\n"
                + "dependencies {\n    implementation(libs.spring.boot.starter.web)\n"
                + "    implementation libs.boot.jpa\n"
                + "    implementation(libs.spring.boot.starter.web.services)\n}\n";
        String toml = "[versions]\nboot = \"4.0.1\"\n\n[libraries]\n"
                + "boot-jpa = { module = \"org.springframework.boot:spring-boot-starter-data-jpa\" } # by alias\n"
                + "web-services = { group = \"org.springframework.boot\", name = \"spring-boot-starter-web-services\" }\n"
                + "lombok = \"org.projectlombok:lombok:1.18.36\"\n"
                + "\n[plugins]\nboot = { id = \"org.springframework.boot\", version.ref = \"boot\" }\n";
        java.util.Map<String, String> catalog = SpringStarters.catalogLibraries(toml);
        assertEquals(
                java.util.Map.of(
                        "boot-jpa", "org.springframework.boot:spring-boot-starter-data-jpa",
                        "web-services", "org.springframework.boot:spring-boot-starter-web-services",
                        "lombok", "org.projectlombok:lombok"),
                catalog);

        assertTrue(SpringStarters.present(SpringStarters.Kind.GRADLE_GROOVY, build, web, catalog), "by its own name");
        assertTrue(SpringStarters.present(SpringStarters.Kind.GRADLE_GROOVY, build, jpa, catalog), "by its alias");
        assertFalse(
                SpringStarters.present(SpringStarters.Kind.GRADLE_GROOVY, build, jpa, java.util.Map.of()),
                "an alias of its own needs the catalog");
        assertFalse(
                SpringStarters.present(SpringStarters.Kind.GRADLE_GROOVY, build, lombok, catalog),
                "a plugin id is no catalog accessor");
    }
}
