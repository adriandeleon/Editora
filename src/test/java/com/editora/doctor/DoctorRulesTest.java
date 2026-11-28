package com.editora.doctor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoctorRulesTest {

    @Test
    void singleTokenPresenceCountsAnyCleanLaunch() {
        assertTrue(DoctorRules.presentFrom(0, false));
        // A tool that launches but rejects --version is still installed.
        assertTrue(DoctorRules.presentFrom(2, false));
        // -1 is the runner's failed-to-start sentinel: not installed.
        assertFalse(DoctorRules.presentFrom(-1, false));
    }

    @Test
    void wrapperPresenceRequiresSuccess() {
        // npx always launches, so only exit 0 proves the wrapped package (the maid rule).
        assertTrue(DoctorRules.presentFrom(0, true));
        assertFalse(DoctorRules.presentFrom(2, true));
        assertFalse(DoctorRules.presentFrom(-1, true));
    }

    @Test
    void ghStatusDistinguishesMissingUnauthenticatedAndReady() {
        assertEquals(DoctorStatus.MISSING, DoctorRules.ghStatus(false, false));
        assertEquals(DoctorStatus.MISSING, DoctorRules.ghStatus(false, true));
        assertEquals(DoctorStatus.WARN, DoctorRules.ghStatus(true, false));
        assertEquals(DoctorStatus.OK, DoctorRules.ghStatus(true, true));
    }

    @Test
    void javaRunStatusTiers() {
        assertEquals(DoctorStatus.OK, DoctorRules.javaRunStatus(25));
        assertEquals(DoctorStatus.OK, DoctorRules.javaRunStatus(26));
        assertEquals(DoctorStatus.WARN, DoctorRules.javaRunStatus(24));
        assertEquals(DoctorStatus.WARN, DoctorRules.javaRunStatus(8));
        assertEquals(DoctorStatus.WARN, DoctorRules.javaRunStatus(1));
        assertEquals(DoctorStatus.MISSING, DoctorRules.javaRunStatus(0));
        assertEquals(DoctorStatus.MISSING, DoctorRules.javaRunStatus(-1));
    }

    @Test
    void debugpyHealthIsTheInterpreterImportingIt() {
        assertEquals("", DoctorRules.debugpyBlocker(true, true, "python3"));
        // A located debugpy bundle is no proof: a broken interpreter is what the debugger trips over.
        assertEquals("python3", DoctorRules.debugpyBlocker(false, false, "python3"));
        assertEquals("/opt/py/bin/python", DoctorRules.debugpyBlocker(false, false, "/opt/py/bin/python"));
        assertEquals("debugpy", DoctorRules.debugpyBlocker(false, true, "python3"));
    }

    @Test
    void firstLinePrefersStdoutSkipsBlanksAndStrips() {
        assertEquals("git version 2.54.0", DoctorRules.firstLine("git version 2.54.0\nmore", "err"));
        assertEquals("from stderr", DoctorRules.firstLine("", "\n  from stderr  \n"));
        assertEquals("second", DoctorRules.firstLine("\n\n  second \n", ""));
        assertEquals("", DoctorRules.firstLine("", ""));
        assertEquals("", DoctorRules.firstLine(null, null));
    }

    /**
     * pyright-langserver answers --version with an error, so Doctor showed only a path:
     * the version comes from the npm package the launcher is linked into.
     */
    @org.junit.jupiter.api.Test
    void anNpmLaunchersVersionComesFromItsPackage(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path pkg = Files.createDirectories(dir.resolve("lib/node_modules/pyright"));
        Files.writeString(pkg.resolve("package.json"), "{\n  \"name\": \"pyright\",\n  \"version\": \"1.1.411\"\n}\n");
        Path js = Files.writeString(pkg.resolve("langserver.index.js"), "");
        Path bin = Files.createDirectories(dir.resolve("bin"));
        Path launcher = bin.resolve("pyright-langserver");
        try {
            Files.createSymbolicLink(launcher, js);
        } catch (UnsupportedOperationException | IOException e) {
            launcher = js; // no symlinks here: the package file itself
        }
        Assertions.assertEquals("pyright 1.1.411", DoctorRules.npmPackageVersion(launcher));
        Assertions.assertEquals("", DoctorRules.npmPackageVersion(dir.resolve("missing")));
        Assertions.assertEquals("2.0", DoctorRules.packageJsonVersion("{\"version\": \"2.0\"}"));
    }

    /** Bash review A3: an npm launcher is a Node.js script, which cannot start where its {@code node} is not found. */
    @org.junit.jupiter.api.Test
    void aLauncherRunByNodeIsTold(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Assertions.assertEquals("node", DoctorRules.shebangNode("#!/usr/bin/env node"));
        Assertions.assertEquals("node", DoctorRules.shebangNode("#!/usr/bin/env -S node --max-old-space-size=4096"));
        Assertions.assertEquals("/opt/node/bin/node", DoctorRules.shebangNode("#!/opt/node/bin/node"));
        Assertions.assertNull(DoctorRules.shebangNode("#!/bin/sh"));
        Assertions.assertNull(DoctorRules.shebangNode("#!/usr/bin/env python3"));
        Assertions.assertNull(DoctorRules.shebangNode("ELF"));
        Assertions.assertNull(DoctorRules.shebangNode(null));

        Path js = Files.writeString(dir.resolve("cli.js"), "#!/usr/bin/env node\n'use strict'\n");
        Assertions.assertEquals("node", DoctorRules.launcherNode(js));
        Path sh = Files.writeString(dir.resolve("tool"), "#!/bin/sh\necho hi\n");
        Assertions.assertNull(DoctorRules.launcherNode(sh));
        Assertions.assertNull(DoctorRules.launcherNode(dir.resolve("missing")));
    }

    /** Bash review A12: the version in what {@link DoctorRules#npmPackageVersion} said, for the package asked. */
    @org.junit.jupiter.api.Test
    void theVersionOfANamedPackage() {
        Assertions.assertEquals("5.8.1", DoctorRules.versionOf("bash-language-server 5.8.1", "bash-language-server"));
        Assertions.assertNull(DoctorRules.versionOf("pyright 1.1.411", "bash-language-server"));
        Assertions.assertNull(DoctorRules.versionOf("", "bash-language-server"));
        Assertions.assertNull(DoctorRules.versionOf("bash-language-server 5.8.1", null));
    }
}
