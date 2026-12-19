package com.editora.build;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a build tool's run says of the project (C4): that it builds, what an analyser says, or nothing. */
class BuildTaskKindTest {

    private static BuildTaskKind of(BuildTool tool, String args) {
        return BuildTaskKind.of(tool, List.of(args.split(" ")));
    }

    @Test
    void buildsAreToldFromAnalysesAndFromTheRest() {
        for (String b : List.of("package", "clean install", "-q -DskipTests package", "test-compile")) {
            assertEquals(BuildTaskKind.BUILD, of(BuildTool.MAVEN, b), b);
        }
        for (String b : List.of("build", ":app:assembleDebug", "classes", "testClasses", "bootJar", "compileJava")) {
            assertEquals(BuildTaskKind.BUILD, of(BuildTool.GRADLE, b), b);
        }
        assertEquals(BuildTaskKind.BUILD, of(BuildTool.NPM, "run build:prod"));
        assertEquals(BuildTaskKind.BUILD, of(BuildTool.CARGO, "check"));
        assertEquals(BuildTaskKind.BUILD, of(BuildTool.GO, "build ./..."));
        for (String a :
                List.of("spotbugs:check", "compile com.github.spotbugs:spotbugs-maven-plugin:check", "pmd:cpd")) {
            assertEquals(BuildTaskKind.ANALYSIS, of(BuildTool.MAVEN, a), a);
        }
        assertEquals(BuildTaskKind.ANALYSIS, of(BuildTool.GRADLE, "spotbugsMain"));
        assertEquals(BuildTaskKind.ANALYSIS, of(BuildTool.NPM, "run lint"));
        assertEquals(BuildTaskKind.ANALYSIS, of(BuildTool.CARGO, "clippy"));
        assertEquals(BuildTaskKind.ANALYSIS, of(BuildTool.GO, "vet ./..."));
        for (String n : List.of("clean", "dependency:tree", "spotless:apply", "exec:java")) {
            assertNull(of(BuildTool.MAVEN, n), n);
        }
        assertNull(of(BuildTool.NPM, "install"));
        assertNull(of(BuildTool.NPM, "run dev"));
        assertNull(of(BuildTool.GRADLE, "tasks"));
    }

    /** Evidence rests on the exit code, so a run told to end well whatever it finds is none. */
    @Test
    void aRunThatCannotFailSaysNothing() {
        for (String n : List.of("-fn package", "--fail-never spotbugs:check", "package -Dspotbugs.skip=true")) {
            assertNull(of(BuildTool.MAVEN, n), n);
        }
        assertNull(of(BuildTool.MAVEN, "pmd:check -Dpmd.failOnViolation=false"));
        assertNull(of(BuildTool.GRADLE, "build -m"));
        assertNull(of(BuildTool.GRADLE, "build --dry-run"));
        assertTrue(BuildTaskKind.noVerdict(BuildTool.NPM, List.of("run", "lint", "--if-present")));
    }

    @Test
    void aReportedCommandSaysItsKind() {
        assertEquals(BuildTaskKind.BUILD, BuildTaskKind.ofCommand("mvn -q package"));
        assertEquals(BuildTaskKind.BUILD, BuildTaskKind.ofCommand("npm run build"));
        assertEquals(BuildTaskKind.ANALYSIS, BuildTaskKind.ofCommand("eslint src"));
        assertNull(BuildTaskKind.ofCommand("pytest"));
        assertNull(BuildTaskKind.ofCommand(""));
    }

    @Test
    void aScriptIsRunByName() {
        assertEquals(List.of("run", "lint"), BuildTaskKind.args(BuildTool.NPM, " lint "));
        assertEquals(List.of("run", "lint"), BuildTaskKind.args(BuildTool.NPM, "run lint"));
        assertEquals(List.of("-q", "package"), BuildTaskKind.args(BuildTool.MAVEN, "-q  package"));
    }

    @Test
    void theTailKeepsTheEndWithinItsBounds() {
        OutputTail tail = new OutputTail();
        assertEquals("", tail.text());
        for (int i = 0; i < 10_000; i++) {
            tail.add("line " + i);
        }
        tail.add("y".repeat(5_000));
        String text = tail.text();
        assertTrue(text.length() <= OutputTail.MAX_CHARS + OutputTail.MAX_LINE);
        assertTrue(text.lines().count() <= OutputTail.MAX_LINES);
        assertTrue(text.contains("line 9999\ny") && text.endsWith("y…"), text.substring(text.length() - 20));
    }
}
