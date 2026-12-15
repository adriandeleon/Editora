package com.editora.install;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaDebugJarTest {

    private static final String J0 = "com.microsoft.java.debug.plugin-0.53.0.jar";
    private static final String J1 = "com.microsoft.java.debug.plugin-0.53.1.jar";
    private static final String J2 = "com.microsoft.java.debug.plugin-0.100.0.jar";

    @Test
    void matchesOnlyPluginJars() {
        assertTrue(JavaDebugJar.matches(J0));
        assertTrue(JavaDebugJar.matches(J2));
        assertFalse(JavaDebugJar.matches("org.eclipse.jdt.ls.core-1.0.jar"));
        assertFalse(JavaDebugJar.matches("com.microsoft.java.debug.plugin-.jar")); // no version
        assertFalse(JavaDebugJar.matches("com.microsoft.java.debug.plugin-0.53.0.zip"));
        assertFalse(JavaDebugJar.matches(null));
    }

    @Test
    void versionOfExtractsVersion() {
        assertEquals("0.53.1", JavaDebugJar.versionOf(J1));
        assertEquals("", JavaDebugJar.versionOf("not-a-plugin.jar"));
    }
}
