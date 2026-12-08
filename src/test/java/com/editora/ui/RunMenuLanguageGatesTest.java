package com.editora.ui;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run menu grays the rows the window's language or debugger cannot use, and names the languages of the rows that
 * serve only some; Tools ▸ Java Toolchain is lit only in the No Project window and in a Java project.
 *
 * <p>Before, every one of these rows was lit whatever was open: Debug Main Class in a Python file, Listen for Xdebug in
 * a Go project, Smart Step Into under a debugger that has no step-in targets, the Java toolchain in an npm project —
 * each answered only once chosen, with a status line.
 */
class RunMenuLanguageGatesTest {

    private static final Set<Chrome.DebugAbility> NONE = EnumSet.noneOf(Chrome.DebugAbility.class);

    /** Every feature on: what is grayed here is grayed for its language, not for a switched-off feature. */
    private static final Chrome.PaletteGates ALL_ON = new Chrome.PaletteGates(
            true, true, true, true, true, true, true, true, Set.of(), true, true, true, true, true, true, true, true,
            true, true, true, true, true, true, true, true, true, true, true, true, false);

    private static Chrome.PaletteContext with(Chrome.LanguageContext language) {
        Chrome.PaletteContext all = Chrome.PaletteContext.all();
        return new Chrome.PaletteContext(
                all.hasBuffer(),
                all.inRepo(),
                all.markdownLike(),
                all.csvFile(),
                all.httpFile(),
                all.typstFile(),
                all.hasPreview(),
                all.debugActive(),
                all.debugSuspended(),
                all.debugRestartable(),
                all.gitOperation(),
                all.exportablePreview(),
                all.printableTab(),
                all.selection(),
                all.projectMap(),
                all.terminalOpen(),
                all.debugRunning(),
                all.debugPostMortem(),
                all.debugBackward(),
                all.debugRecordable(),
                language);
    }

    /** A file of {@code language} debugged with {@code adapter} (null: no debugger), and no session. */
    private static Chrome.PaletteContext file(@Nullable String language, @Nullable String adapter) {
        return with(new Chrome.LanguageContext(true, language, adapter, null, NONE));
    }

    private static Chrome.PaletteContext session(String adapter, Set<Chrome.DebugAbility> abilities) {
        return with(new Chrome.LanguageContext(true, null, null, adapter, abilities));
    }

    private static boolean lit(String id, Chrome.PaletteContext c) {
        return Chrome.disabledReason(id, ALL_ON, c) == null;
    }

    /**
     * Each Spring Boot conversion is lit only with the file it converts from in front: the palette offered "Convert
     * YAML to .properties" over an application.properties.
     */
    @Test
    void eachSpringBootConversionNeedsTheFileItConvertsFrom() {
        assertTrue(lit("springBoot.propertiesToYaml", file("properties", null)));
        assertFalse(lit("springBoot.yamlToProperties", file("properties", null)));
        assertTrue(lit("springBoot.yamlToProperties", file("yaml", null)));
        assertFalse(lit("springBoot.propertiesToYaml", file("yaml", null)));
        assertFalse(lit("springBoot.propertiesToYaml", file(null, null)), "no file in front: nothing to convert");
        assertEquals(
                "palette.disabled.needsLanguageFile",
                Chrome.disabledReason("springBoot.yamlToProperties", ALL_ON, file("properties", null))
                        .messageKey());
    }

    @Test
    void debugMainClassNeedsAJavaFile() {
        assertTrue(lit("debug.mainClass", file("java", "java")));
        assertFalse(lit("debug.mainClass", file("python", "python")));
        assertFalse(lit("debug.mainClass", file(null, null)), "no file in front: no class to debug");
        assertEquals(
                "palette.disabled.needsLanguageFile",
                Chrome.disabledReason("debug.mainClass", ALL_ON, file("python", "python"))
                        .messageKey());
    }

    @Test
    void lambdaBreakpointsNeedJavaOrJavaScript() {
        assertTrue(lit("debug.toggleLambdaBreakpoint", file("java", "java")));
        assertTrue(lit("debug.toggleLambdaBreakpoint", file("typescript", "javascript")));
        assertFalse(lit("debug.toggleLambdaBreakpoint", file("go", "go")));
    }

    @Test
    void launchRowsOfAnotherLanguageAreGrayed() {
        Chrome.PaletteContext python = file("python", "python");
        for (String id : new String[] {
            "debug.attachRemoteGo",
            "debug.listenXdebug",
            "debug.browser",
            "debug.attachBrowser",
            "debug.attachRemote",
            "debug.openCoreDump",
            "debug.toggleMethodBreakpoint",
            "debug.toggleFieldWatchpoint"
        }) {
            assertFalse(lit(id, python), id + " is not for Python");
        }
        assertTrue(lit("debug.attachRemoteGo", file("go", "go")));
        assertTrue(lit("debug.openCoreDump", file("go", "go")));
        assertTrue(lit("debug.listenXdebug", file("php", "php")));
        assertTrue(lit("debug.browser", file("html", "javascript")));
        assertTrue(lit("debug.attachRemote", file("c", "gdb")));
        assertTrue(lit("debug.toggleMethodBreakpoint", file("java", "java")));
    }

    @Test
    void aLiveSessionOfTheRowsLanguageKeepsItLit() {
        // A Java session while a properties file is in front: Apply Code Changes and member breakpoints still serve.
        Chrome.PaletteContext javaSession = with(new Chrome.LanguageContext(true, "properties", null, "java", NONE));
        assertTrue(lit("debug.applyCodeChanges", javaSession));
        assertTrue(lit("debug.toggleMethodBreakpoint", javaSession));
        assertFalse(lit("debug.applyCodeChanges", session("python", NONE)));
    }

    @Test
    void withNothingSayingTheLanguageLaunchRowsStayLit() {
        // A README in front (no debugger) or no tab at all: nothing says this is not a Go or PHP window.
        for (Chrome.PaletteContext unknown : new Chrome.PaletteContext[] {file("markdown", null), file(null, null)}) {
            assertTrue(lit("debug.attachRemoteGo", unknown));
            assertTrue(lit("debug.listenXdebug", unknown));
            assertTrue(lit("debug.browser", unknown));
        }
    }

    @Test
    void breakpointRowsNeedAFileTheDebuggerStopsIn() {
        assertFalse(lit("debug.toggleBreakpoint", file("markdown", null)));
        assertFalse(lit("debug.addLogpoint", file("markdown", null)));
        assertTrue(lit("debug.toggleBreakpoint", file("python", "python")));
    }

    @Test
    void rowsTheSessionsDebuggerDoesNotOfferAreGrayed() {
        Chrome.PaletteContext bare = session("python", NONE);
        for (String id : new String[] {
            "debug.smartStepInto",
            "debug.stepOverInstruction",
            "debug.stepIntoInstruction",
            "debug.restartFrame",
            "debug.showDisassembly",
            "debug.showMemory",
            "debug.loadedSources",
            "debug.modules",
            "debug.addLogpoint"
        }) {
            Chrome.DisabledReason reason = Chrome.disabledReason(id, ALL_ON, bare);
            assertEquals("palette.disabled.adapterCannot", reason == null ? null : reason.messageKey(), id);
            assertEquals("Python", reason.literalArg(), "the sentence names the debugger");
        }
        Chrome.PaletteContext full = session("cpp", EnumSet.allOf(Chrome.DebugAbility.class));
        assertTrue(lit("debug.showDisassembly", full));
        assertTrue(lit("debug.smartStepInto", full));
    }

    @Test
    void javaToolchainOnlyInNoProjectOrAJavaProject() {
        Chrome.PaletteContext npmProject =
                with(new Chrome.LanguageContext(false, "javascript", "javascript", null, NONE));
        Chrome.PaletteContext javaOrNoProject = with(new Chrome.LanguageContext(true, null, null, null, NONE));
        for (String id :
                new String[] {"toolchain.setProjectJdk", "toolchain.jkit.installJdk", "toolchain.jkit.website"}) {
            assertEquals(
                    "palette.disabled.needsJavaProject",
                    Chrome.disabledReason(id, ALL_ON, npmProject).messageKey());
            assertTrue(lit(id, javaOrNoProject));
        }
    }

    @Test
    void aContextWithoutLanguagesGraysNothing() {
        // Every other caller (tests, windows without the context) passes none: nothing changes for it.
        Chrome.PaletteContext all = Chrome.PaletteContext.all();
        for (String id : Chrome.languageTaggedIds()) {
            assertTrue(lit(id, all), id);
        }
        assertTrue(lit("toolchain.setProjectJdk", all));
    }

    @Test
    void languageRowsAreTaggedAndOnTheMenuBar() {
        assertEquals("Java", Chrome.languageTag("debug.mainClass"));
        assertEquals("Go", Chrome.languageTag("debug.attachRemoteGo"));
        assertEquals("PHP", Chrome.languageTag("debug.listenXdebug"));
        assertNull(Chrome.languageTag("debug.toggleBreakpoint"));
        Set<String> onMenus = new HashSet<>();
        MenuBarModel.menus().forEach(m -> onMenus.addAll(m.allEntries()));
        for (String id : Chrome.languageTaggedIds()) {
            assertTrue(onMenus.contains(id), id + " is tagged but not on the menu bar: a stale id");
        }
    }

    @Test
    void theTagGoesBeforeAClosingEllipsis() {
        assertEquals("Debug Main Class (Java)…", MainMenuBar.withLanguage("Debug Main Class…", "Java"));
        assertEquals("Listen for Xdebug (PHP)", MainMenuBar.withLanguage("Listen for Xdebug", "PHP"));
        assertEquals("Step Over", MainMenuBar.withLanguage("Step Over", null));
    }
}
