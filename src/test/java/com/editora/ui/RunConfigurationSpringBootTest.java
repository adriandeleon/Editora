package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Save as Run Configuration on a Spring Boot application's main class makes a Spring Boot configuration. */
class RunConfigurationSpringBootTest {

    @Test
    void aSpringBootApplicationsMainClassIsKnownByItsAnnotation() {
        assertTrue(
                RunConfigurationCoordinator.springBootMain(
                        "package shop;\n\n@SpringBootApplication\npublic class Shop {\n  public static void main(String[] a) {}\n}"));
        assertTrue(RunConfigurationCoordinator.springBootMain(
                "@org.springframework.boot.autoconfigure.SpringBootApplication(scanBasePackages = \"x\") class A {}"));
        assertFalse(RunConfigurationCoordinator.springBootMain(
                "public class App { public static void main(String[] a) {} }"));
        assertFalse(RunConfigurationCoordinator.springBootMain("@SpringBootApplicationLike class A {}"));
        assertFalse(RunConfigurationCoordinator.springBootMain(null));
    }
}
