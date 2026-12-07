package com.editora.build;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringBootRunTest {

    @Test
    void liveDataNeedsJmxTheEndpointsTheAdminBeanAndTheProjectsName() {
        assertEquals(
                List.of(
                        "-Dspring.jmx.enabled=true",
                        "-Dmanagement.endpoints.jmx.exposure.include=*",
                        "-Dspring.application.admin.enabled=true",
                        "-Dspring.boot.project.name=greeting"),
                SpringBootRun.liveDataOptions("greeting", List.of("-Xmx512m")));
        assertEquals(
                List.of(
                        "-Dspring.jmx.enabled=true",
                        "-Dspring.application.admin.enabled=true",
                        "-Dspring.boot.project.name=greeting"),
                SpringBootRun.liveDataOptions(
                        "greeting", List.of("-Dmanagement.endpoints.jmx.exposure.include=health")),
                "the user's own value wins");
    }

    @Test
    void profilesBecomeOneProgramArgument() {
        assertEquals("--spring.profiles.active=dev,local", SpringBootRun.profilesArgument(" dev, local "));
        assertEquals("--spring.profiles.active=dev,local", SpringBootRun.profilesArgument("dev local dev"));
        assertNull(SpringBootRun.profilesArgument("  "));
        assertNull(SpringBootRun.profilesArgument(null));
        assertEquals(
                List.of("ok"),
                SpringBootRun.profileNames("ok, -rf, $(x), a;b"),
                "only profile names; none read as an option");
    }

    @Test
    void aProfileIsNamedByItsConfigurationFile() {
        assertEquals("dev", SpringBootRun.profileOf("application-dev.yml"));
        assertEquals("prod-eu", SpringBootRun.profileOf("application-prod-eu.properties"));
        assertEquals("test", SpringBootRun.profileOf("APPLICATION-test.YAML"));
        assertNull(SpringBootRun.profileOf("application.yml"));
        assertNull(SpringBootRun.profileOf("bootstrap-dev.yml"));
        assertNull(SpringBootRun.profileOf(null));
    }

    @Test
    void theProjectsProfilesAreItsConfigurationFiles(@TempDir Path project) throws Exception {
        assertEquals(List.of(), SpringBootRun.profiles(project));
        Path resources = Files.createDirectories(project.resolve("src/main/resources/config"));
        Files.writeString(resources.getParent().resolve("application.yml"), "");
        Files.writeString(resources.getParent().resolve("application-prod.yml"), "");
        Files.writeString(resources.getParent().resolve("application-dev.properties"), "");
        Files.writeString(resources.resolve("application-local.yaml"), "");
        assertEquals(List.of("dev", "local", "prod"), SpringBootRun.profiles(project));
        assertEquals(List.of(), SpringBootRun.profiles(null));
    }

    @Test
    void theActuatorIsFoundInTheBuildOrTheBuildAboveIt(@TempDir Path dir) throws Exception {
        Path project = Files.createDirectories(dir.resolve("api"));
        Files.writeString(project.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>");
        assertFalse(SpringBootRun.hasActuator(project));
        Files.writeString(
                dir.resolve("build.gradle"), "implementation 'org.springframework.boot:spring-boot-starter-actuator'");
        assertTrue(SpringBootRun.hasActuator(project), "the reactor's build declares it for its modules");
        assertFalse(SpringBootRun.hasActuator(null));
        assertTrue(SpringBootRun.mentionsActuator("<artifactId>spring-boot-actuator</artifactId>"));
        assertTrue(
                SpringBootRun.mentionsActuator("implementation(libs.spring.boot.starter.actuator)"),
                "a version catalog's accessor");
        assertFalse(SpringBootRun.mentionsActuator("implementation(libs.spring.boot.starter.web)"));
    }

    @Test
    void theApplicationClassIsTheAnnotatedMainInTheProjectOrAModule(@TempDir Path dir) throws Exception {
        Path project = Files.createDirectories(dir.resolve("shop"));
        assertNull(SpringBootRun.application(project));
        Path src = Files.createDirectories(project.resolve("app/src/main/java/shop"));
        Files.writeString(
                src.resolve("Tool.java"),
                "package shop;\npublic class Tool {\n    public static void main(String[] a) {}\n}\n");
        Files.writeString(src.resolve("Annotated.java"), "package shop;\n@SpringBootApplication\nclass Annotated {}\n");
        assertNull(SpringBootRun.application(project), "a main, or the annotation, alone is not one");
        Files.writeString(
                src.resolve("ShopApplication.java"),
                "package shop;\n@org.springframework.boot.autoconfigure.SpringBootApplication\n"
                        + "public class ShopApplication {\n    public static void main(String[] a) {}\n}\n");
        SpringBootRun.Application app = SpringBootRun.application(project);
        assertEquals("shop.ShopApplication", app == null ? null : app.fqn(), "found in a module");
        assertNull(SpringBootRun.application(null));
        assertFalse(SpringBootRun.isApplication("@SpringBootApplicationLike class A {}"));
    }

    @Test
    void aPickedProfileIsAddedOrTakenOut() {
        assertEquals("dev", SpringBootRun.toggleProfile("", "dev"));
        assertEquals("dev,local", SpringBootRun.toggleProfile("dev", "local"));
        assertEquals("local", SpringBootRun.toggleProfile("dev, local", "dev"));
        assertEquals("prod", SpringBootRun.toggleProfile(null, "prod"));
    }
}
