package com.editora.run;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunConfigFieldsTest {

    @Test
    void javaUsesTheJavaFieldsAndNoTarget() {
        assertTrue(RunConfigFields.usesJavaFields("java"));
        assertFalse(RunConfigFields.usesTarget("java"));
    }

    @Test
    void scriptTypesUseTheTargetAndNoJavaFields() {
        for (String type : new String[] {"python", "shell", "make", "npm", "groovy", "kotlin"}) {
            assertTrue(RunConfigFields.usesTarget(type), type);
            assertFalse(RunConfigFields.usesJavaFields(type), type);
        }
    }

    @Test
    void groovyKeepsTheJdkAndVmArgumentsAndBrowsesForItsScript() {
        assertTrue(RunConfigFields.usesJvmFields("groovy"));
        assertTrue(RunConfigFields.usesJvmFields("kotlin"));
        assertTrue(RunConfigFields.usesScriptFile("kotlin"));
        assertTrue(RunConfigFields.usesJvmFields("java"));
        assertFalse(RunConfigFields.usesJvmFields("python"));
        assertTrue(RunConfigFields.usesScriptFile("groovy"));
        assertFalse(RunConfigFields.usesInterpreter("groovy"), "its tool is found, not configured per entry");
    }

    /** A C, C++, Go or Rust configuration is a source file, arguments, a folder and variables: nothing of a JVM's. */
    @Test
    void aCompiledTypeTakesASourceFileAndNoInterpreterOrJvmRows() {
        for (String type : new String[] {"c", "cpp", "go", "rust"}) {
            assertTrue(RunConfigFields.usesTarget(type), type);
            assertTrue(RunConfigFields.usesScriptFile(type), type + ": Browse picks the file");
            assertTrue(RunConfigPrompts.browses(type), type);
            assertFalse(RunConfigFields.usesInterpreter(type), type);
            assertFalse(RunConfigFields.usesJavaFields(type), type);
            assertFalse(RunConfigFields.usesJvmFields(type), type);
        }
    }

    @Test
    void anUnknownTypeLocksNothingAway() {
        assertTrue(RunConfigFields.usesTarget("gradle"));
        assertTrue(RunConfigFields.usesJavaFields("gradle"));
        assertTrue(RunConfigFields.usesTarget(null));
        assertTrue(RunConfigFields.usesJavaFields(null));
    }

    @Test
    void aNodeConfigurationTakesAScriptFileAnInterpreterAndNodeArguments() {
        assertTrue(RunConfigFields.usesTarget("node"));
        assertTrue(RunConfigFields.usesScriptFile("node"));
        assertTrue(RunConfigFields.usesInterpreter("node"));
        assertTrue(!RunConfigFields.usesJavaFields("node"));
        assertEquals("settings.runConfig.targetPromptNode", RunConfigPrompts.target("node"));
        assertEquals("settings.runConfig.targetPromptNpm", RunConfigPrompts.target("npm"));
        assertEquals("settings.runConfig.targetPrompt", RunConfigPrompts.target("make"));
        assertEquals("settings.runConfig.interpreterPromptNode", RunConfigPrompts.interpreter("node"));
        assertEquals("settings.runConfig.interpreterOptionsPromptNode", RunConfigPrompts.interpreterOptions("node"));
        assertEquals("settings.runConfig.workingDirPromptNode", RunConfigPrompts.workingDir("node"));
        assertTrue(RunConfigPrompts.browses("npm"));
        assertTrue(!RunConfigPrompts.browses("make"));
    }

    @Test
    void aSpringBootAppUsesTheJavaFieldsAndItsTargetForProfiles() {
        assertTrue(RunConfigFields.usesJavaFields(ScriptRunCommand.SPRING_BOOT));
        assertTrue(RunConfigFields.usesJvmFields(ScriptRunCommand.SPRING_BOOT));
        assertTrue(RunConfigFields.usesTarget(ScriptRunCommand.SPRING_BOOT), "its profiles");
        assertFalse(RunConfigFields.usesScriptFile(ScriptRunCommand.SPRING_BOOT), "no file to browse for");
        assertFalse(RunConfigFields.usesInterpreter(ScriptRunCommand.SPRING_BOOT));
        assertEquals("settings.runConfig.targetPromptProfiles", RunConfigPrompts.target(ScriptRunCommand.SPRING_BOOT));
        assertEquals(
                "settings.runConfig.targetProfiles",
                RunConfigPrompts.labels(ScriptRunCommand.SPRING_BOOT).get(0));
        assertTrue(RunConfigPrompts.browses(ScriptRunCommand.SPRING_BOOT), "its profiles, from the project's files");
    }
}
