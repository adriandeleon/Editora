package com.editora.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ProjectManager#addListener}: the ADE's sidebar and the IDE's project menus hear of every change to the
 * project list, and of nothing else (docs/ade-projects.md, step 1).
 */
class ProjectManagerListenerTest {

    @Test
    void anAddedProjectIsHeardOnceAndAKnownRootNotAtAll(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(heard::incrementAndGet);
        pm.createOrGet("alpha", dir.resolve("alpha"));
        assertEquals(1, heard.get(), "a new project");
        pm.createOrGet("alpha again", dir.resolve("alpha"));
        assertEquals(1, heard.get(), "the same root is no change");
    }

    @Test
    void aRemovedProjectIsHeardAndAnUnknownIdIsNot(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        Project p = pm.createOrGet("alpha", dir.resolve("alpha"));
        List<List<String>> seen = new ArrayList<>();
        pm.addListener(() -> seen.add(pm.list().stream().map(Project::name).toList()));
        assertTrue(pm.delete(p.id()));
        assertEquals(List.of(List.of()), seen, "heard after the change: the list is already without it");
        assertFalse(pm.delete("no-such-project"));
        assertEquals(1, seen.size());
    }

    @Test
    void aRenameKeepsTheIdAndRootAndIsHeard(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        Project p = pm.createOrGet("alpha", dir.resolve("alpha"));
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(heard::incrementAndGet);
        assertTrue(pm.rename(p.id(), "  Alpha Prime "));
        assertEquals(1, heard.get());
        Project renamed = pm.list().getFirst();
        assertEquals("Alpha Prime", renamed.name());
        assertEquals(p.id(), renamed.id());
        assertEquals(p.root(), renamed.root());
        assertFalse(pm.rename(p.id(), "Alpha Prime"), "the same name is no change");
        assertFalse(pm.rename(p.id(), "  "), "a blank name is refused");
        assertFalse(pm.rename("no-such-project", "x"));
        assertEquals(1, heard.get());

        pm.save();
        assertEquals("Alpha Prime", new ProjectManager(dir).list().getFirst().name(), "and saved");
    }

    @Test
    void theActiveProjectAndTheOpenWindowsAreNotListChanges(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        Project p = pm.createOrGet("alpha", dir.resolve("alpha"));
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(heard::incrementAndGet);
        pm.setActive(p.id());
        pm.markOpen(p.id());
        pm.markClosed(p.id());
        pm.setOpenWindows(List.of(p.id()));
        pm.save();
        assertEquals(0, heard.get());
    }

    @Test
    void aListenerThatStopsHearsNoMoreAndOneThatThrowsStopsNoOther(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(() -> {
            throw new IllegalStateException("a broken listener");
        });
        Runnable stop = pm.addListener(heard::incrementAndGet);
        pm.createOrGet("alpha", dir.resolve("alpha"));
        assertEquals(1, heard.get(), "the broken listener did not stop this one");
        stop.run();
        pm.createOrGet("beta", dir.resolve("beta"));
        assertEquals(1, heard.get(), "stopped");
    }
}
