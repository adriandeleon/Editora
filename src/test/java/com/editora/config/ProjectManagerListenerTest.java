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
        pm.save();
        assertEquals(1, heard.get(), "a new project");
        pm.createOrGet("alpha again", dir.resolve("alpha"));
        pm.save();
        assertEquals(1, heard.get(), "the same root is no change");
    }

    @Test
    void aRemovedProjectIsHeardAndAnUnknownIdIsNot(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        Project p = pm.createOrGet("alpha", dir.resolve("alpha"));
        List<List<String>> seen = new ArrayList<>();
        pm.addListener(() -> seen.add(pm.list().stream().map(Project::name).toList()));
        assertTrue(pm.delete(p.id()));
        pm.save();
        assertEquals(List.of(List.of()), seen, "heard after the change: the list is already without it");
        assertFalse(pm.delete("no-such-project"));
        pm.save();
        assertEquals(1, seen.size());
    }

    @Test
    void aRenameKeepsTheIdAndRootAndIsHeard(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        Project p = pm.createOrGet("alpha", dir.resolve("alpha"));
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(heard::incrementAndGet);
        assertTrue(pm.rename(p.id(), "  Alpha Prime "));
        pm.save();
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
        pm.save();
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
        pm.save();
        assertEquals(1, heard.get(), "the broken listener did not stop this one");
        stop.run();
        pm.createOrGet("beta", dir.resolve("beta"));
        pm.save();
        assertEquals(1, heard.get(), "stopped");
    }

    /**
     * #2255 review, P4: a listener hears of a change once it is saved, never before. One that reads projects.json, as
     * another window's might, finds the new project there; and two changes made before one save are heard once.
     */
    @Test
    void aChangeIsHeardOnceSavedAndTwoBeforeOneSaveAreHeardOnce(@TempDir Path dir) {
        ProjectManager pm = new ProjectManager(dir);
        List<List<String>> onDisk = new ArrayList<>();
        pm.addListener(() -> onDisk.add(
                new ProjectManager(dir).list().stream().map(Project::name).toList()));
        pm.createOrGet("alpha", dir.resolve("alpha"));
        assertEquals(List.of(), onDisk, "not heard before the save");
        pm.save();
        assertEquals(List.of(List.of("alpha")), onDisk, "heard after the save: the file has it");

        pm.createOrGet("beta", dir.resolve("beta"));
        pm.createOrGet("gamma", dir.resolve("gamma"));
        pm.save();
        assertEquals(2, onDisk.size(), "two changes, one save: heard once");
        assertEquals(List.of("alpha", "beta", "gamma"), onDisk.getLast());
        pm.save();
        assertEquals(2, onDisk.size(), "a save with no change is not heard");
    }

    /** #2255 review, P4: a queued save is heard once queued; the write itself comes later, on the writer. */
    @Test
    void aQueuedSaveIsHeardWhenQueued(@TempDir Path dir) throws Exception {
        ProjectManager pm = new ProjectManager(dir);
        AtomicInteger heard = new AtomicInteger();
        pm.addListener(heard::incrementAndGet);
        ConfigWriter writer = new ConfigWriter();
        try {
            pm.createOrGet("alpha", dir.resolve("alpha"));
            assertEquals(0, heard.get());
            pm.saveQueued(writer);
            assertEquals(1, heard.get());
        } finally {
            writer.shutdown();
        }
    }
}
