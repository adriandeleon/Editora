package com.editora.badge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.base.Os;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The app icon's badge (docs/ade-sessions.md, "The app icon's badge"): every window's waiting sessions together, sent
 * to the OS only when the total changes, bound on first use, and a failure that never reaches the caller.
 */
class AppBadgeTest {

    private final List<Integer> sent = new ArrayList<>();
    private final List<String> asked = new ArrayList<>();
    private final AtomicInteger binds = new AtomicInteger();

    private AppBadge badge() {
        return new AppBadge(
                "fake",
                () -> {
                    binds.incrementAndGet();
                    return sent::add;
                },
                Runnable::run,
                asked::add);
    }

    @Test
    void theIconShowsEveryWindowsWaitingSessionsTogether() {
        AppBadge b = badge();
        Object one = new Object();
        Object two = new Object();
        b.waiting(one, 2, true, "one");
        b.waiting(two, 1, true, "two");
        assertEquals(3, b.total());
        assertEquals(List.of(2, 3), sent);
        b.gone(one);
        assertEquals(List.of(2, 3, 1), sent, "a window that closes takes its sessions off the icon");
        b.waiting(two, 0, true, "two");
        assertEquals(List.of(2, 3, 1, 0), sent, "none waiting: the badge goes");
    }

    @Test
    void theSameTotalAgainSendsNothingAndNothingIsBoundUntilACountComes() {
        AppBadge b = badge();
        Object one = new Object();
        b.waiting(one, 0, true, "one");
        assertEquals(0, binds.get(), "nothing waits: the OS calls are not even bound");
        b.waiting(one, 2, true, "one");
        b.waiting(one, 2, true, "one");
        Object two = new Object();
        b.waiting(two, 0, true, "two");
        assertEquals(List.of(2), sent);
        assertEquals(1, binds.get());
        assertEquals(2, b.shown());
    }

    @Test
    void aWindowBehindOthersAsksForAttentionOnlyWhenItsCountGrows() {
        AppBadge b = badge();
        Object one = new Object();
        b.waiting(one, 1, false, "fix — calc — Editora ADE");
        assertEquals(List.of("fix — calc — Editora ADE"), asked);
        b.waiting(one, 1, false, "fix — calc — Editora ADE");
        b.waiting(one, 0, false, "fix — calc — Editora ADE");
        assertEquals(1, asked.size(), "the same count, or fewer: no new ask");
        b.waiting(one, 2, true, "fix — calc — Editora ADE");
        assertEquals(1, asked.size(), "in front: the user sees it already");
    }

    @Test
    void aFailureNeverReachesTheCallerAndAMissingOsCallIsTriedOnce() {
        AppBadge failing = new AppBadge(
                "fake",
                () -> {
                    binds.incrementAndGet();
                    throw new IllegalStateException("no session bus");
                },
                Runnable::run,
                title -> {
                    throw new IllegalStateException("no window");
                });
        Object one = new Object();
        failing.waiting(one, 1, false, "t");
        failing.waiting(one, 2, false, "t");
        assertEquals(1, binds.get(), "an OS without the calls is not asked again");
        assertEquals(0, failing.shown());

        AppBadge refusing = new AppBadge(
                "fake",
                () -> count -> {
                    throw new java.io.IOException("refused");
                },
                Runnable::run,
                null);
        refusing.waiting(one, 3, true, "t");
        assertEquals(0, refusing.shown(), "refused: nothing shown, nothing thrown");
    }

    @Test
    void offCallsNoOsAndTheTestsTurnItOff() throws Exception {
        AppBadge none = AppBadge.none();
        none.waiting(new Object(), 4, false, "t"); // a no-op badge, no attention: nothing to throw
        none.drain();
        assertEquals("none", none.platform());
        assertEquals("off", System.getProperty(AppBadge.PROPERTY), "pom.xml turns it off for every test");
        assertEquals("none", AppBadge.get().platform(), "so no test badges the developer's dock");
    }

    @Test
    void eachOsHasItsCall() {
        assertEquals("LauncherEntry", AppBadge.forOs(Os.Kind.LINUX).platform());
        assertEquals("NSDockTile", AppBadge.forOs(Os.Kind.MAC).platform());
        assertEquals("FlashWindowEx", AppBadge.forOs(Os.Kind.WINDOWS).platform());
    }

    @Test
    void theDockSaysAShortCount() {
        assertNull(AppBadge.label(0));
        assertNull(AppBadge.label(-1));
        assertEquals("7", AppBadge.label(7));
        assertEquals("99", AppBadge.label(99));
        assertEquals("99+", AppBadge.label(100));
    }

    @Test
    void theBadgeNamesTheInstalledDesktopEntryUnlessToldAnotherSafeName() {
        assertEquals("editora-Editora.desktop", AppBadge.desktopId(null));
        assertEquals("editora-Editora-expert.desktop", AppBadge.desktopId("editora-Editora-expert.desktop"));
        assertEquals("editora-Editora.desktop", AppBadge.desktopId("x'; rm -rf ~"), "not a file name: the default");
        assertEquals("editora-Editora.desktop", AppBadge.desktopId("editora"), "not a .desktop");
        assertEquals("application://editora-Editora.desktop", LinuxLauncherEntry.appUri("editora-Editora.desktop"));
    }

    @Test
    void theWindowsStructHasItsNativeSize() {
        assertEquals(32, WindowsTaskbarFlash.FLASHWINFO.byteSize(), "sizeof(FLASHWINFO) on 64-bit Windows");
        assertTrue(WindowsTaskbarFlash.FLASHWINFO.byteOffset(
                        java.lang.foreign.MemoryLayout.PathElement.groupElement("dwFlags"))
                == 16);
    }
}
