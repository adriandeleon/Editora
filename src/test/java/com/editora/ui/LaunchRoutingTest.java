package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LaunchRoutingTest {

    private static final Map<String, Path> ROOTS =
            Map.of("app", Path.of("/w/app"), "lib", Path.of("/w/app/lib"), "other", Path.of("/w/other"));

    @Test
    void aFileGoesToTheInnermostOpenProjectHoldingIt() {
        assertEquals("app", LaunchRouting.projectWindowFor(List.of(Path.of("/w/app/src/A.java")), ROOTS));
        assertEquals("lib", LaunchRouting.projectWindowFor(List.of(Path.of("/w/app/lib/B.java")), ROOTS));
        assertEquals("app", LaunchRouting.projectWindowFor(List.of(Path.of("/w/app/x/../src/A.java")), ROOTS));
    }

    @Test
    void filesOutsideEveryProjectOrAcrossTwoGetNone() {
        assertNull(LaunchRouting.projectWindowFor(List.of(Path.of("/w/application/A.java")), ROOTS), "a prefix");
        assertNull(LaunchRouting.projectWindowFor(List.of(Path.of("/tmp/notes.txt")), ROOTS));
        assertNull(
                LaunchRouting.projectWindowFor(List.of(Path.of("/w/app/A.java"), Path.of("/w/other/B.java")), ROOTS));
        assertNull(LaunchRouting.projectWindowFor(List.of(), ROOTS));
        assertNull(LaunchRouting.projectWindowFor(List.of(Path.of("/w/app/A.java")), Map.of()));
    }
}
