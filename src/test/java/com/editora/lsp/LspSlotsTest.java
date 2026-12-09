package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The machine-wide heavy-server caps ({@link LspSlots}, ADE, {@code docs/ade-lsp-memory-2026-12.md}): the caps from RAM
 * and cores, the FIFO queue, the cold-index limit and how a cold index is found to be over. A manual clock and
 * scheduler make every step deterministic.
 */
class LspSlotsTest {

    private static final long GIB = LspSlots.GIB;

    /** A clock that moves only when told, and a scheduler whose tasks run only when their time has come. */
    private static final class ManualTime {
        long now;
        final List<long[]> due = new ArrayList<>();
        final List<Runnable> tasks = new ArrayList<>();

        void schedule(Runnable task, long delay) {
            due.add(new long[] {now + delay});
            tasks.add(task);
        }

        void advance(long nanos) {
            now += nanos;
            boolean ran = true;
            while (ran) {
                ran = false;
                for (int i = 0; i < tasks.size(); i++) {
                    if (due.get(i)[0] <= now) {
                        Runnable task = tasks.remove(i);
                        due.remove(i);
                        task.run();
                        ran = true;
                        break;
                    }
                }
            }
        }
    }

    private final ManualTime time = new ManualTime();

    private LspSlots slots(int live, int index) {
        return new LspSlots(live, index, () -> time.now, time::schedule);
    }

    @Test
    void liveCapFollowsRamInTheDocsTiers() {
        assertEquals(1, LspSlots.liveCap(8 * GIB, 8));
        assertEquals(2, LspSlots.liveCap(16 * GIB, 8));
        assertEquals(5, LspSlots.liveCap(32 * GIB, 8), "G1's lower indexing peak fits a fifth server");
        assertEquals(5, LspSlots.liveCap(32 * GIB, 4), "one index at a time also fits five");
        assertEquals(6, LspSlots.liveCap(64 * GIB, 16));
        assertEquals(6, LspSlots.liveCap(125 * GIB, 24), "capped at 6 however much RAM");
        assertEquals(1, LspSlots.liveCap(4 * GIB, 4), "never below 1");
    }

    /**
     * The cap is the worst case in a quarter of RAM: 32 GB has 8 GiB for two indexing (2 × 1.6 GB), three running
     * (3 × 1.3 GB) and a Gradle daemon (0.7 GB) = 7.8 GB, and a sixth server would need 9.1 GB.
     */
    @Test
    void liveCapIsTheWorstCaseThatFitsAQuarterOfRam() {
        long quarter32 = 32 * 1024 / 4;
        assertTrue(3 * LspSlots.RUNNING_MIB + 2 * LspSlots.INDEXING_MIB + LspSlots.GRADLE_MIB <= quarter32);
        assertTrue(4 * LspSlots.RUNNING_MIB + 2 * LspSlots.INDEXING_MIB + LspSlots.GRADLE_MIB > quarter32);
        assertEquals(3, LspSlots.liveCap(20 * GIB, 8));
        assertEquals(4, LspSlots.liveCap(28 * GIB, 8));
        assertEquals(1, LspSlots.liveCap(12 * GIB, 8), "1.3 + 1.6 + 0.7 GB does not fit in 3 GB");
        assertEquals(3, LspSlots.liveCap(24 * GIB, 8));
    }

    /**
     * A large pyright is one of the same slots: on 32 GB two jdtls index and three pyright fill the five, each pyright
     * budgeted as a running server ({@link LspSlots#RUNNING_MIB}) since it never takes an index permit, and a sixth
     * heavy server of either kind waits.
     */
    @Test
    void aLargePyrightFillsASlotOfTheWorstCaseBudget() {
        LspSlots s = LspSlots.forMachine(32 * GIB, 8, () -> time.now, time::schedule);
        assertEquals(LspSlots.Wait.NONE, s.admit("j1", "java", true, () -> {}));
        assertEquals(LspSlots.Wait.NONE, s.admit("j2", "java", true, () -> {}));
        for (String py : List.of("p1", "p2", "p3")) {
            assertEquals(LspSlots.Wait.NONE, s.admit(py, "python", false, () -> {}), py);
        }
        assertEquals(5, s.live());
        assertEquals(2, s.indexing(), "the pyrights hold no index permit");
        long quarter32 = 32 * 1024 / 4;
        assertTrue(3 * LspSlots.RUNNING_MIB + 2 * LspSlots.INDEXING_MIB + LspSlots.GRADLE_MIB <= quarter32);
        assertEquals(LspSlots.Wait.SLOT, s.admit("p4", "python", false, () -> {}));
        assertEquals(LspSlots.Wait.SLOT, s.admit("j3", "java", false, () -> {}));

        List<String> resumed = new ArrayList<>();
        s.released("p4");
        s.released("j3");
        s.admit("j3", "java", false, () -> resumed.add("j3"));
        s.released("p1");
        assertEquals(List.of("j3"), resumed, "a freed pyright slot goes to the next heavy server, a jdtls too");
    }

    @Test
    void reportedRamBelowTheSoldSizeKeepsItsTier() {
        // what a 16 GB laptop with an integrated GPU reports; floor(0.25 × 15.3 / 2) would give it one slot
        assertEquals(2, LspSlots.liveCap((long) (15.3 * GIB), 8));
        assertEquals(1, LspSlots.liveCap((long) (7.6 * GIB), 8));
        assertEquals(5, LspSlots.liveCap((long) (31.2 * GIB), 8));
        assertEquals(6, LspSlots.liveCap((long) (62.7 * GIB), 16));
        assertEquals(2, LspSlots.liveCap(0, 8), "unknown RAM reads as 16 GB");
    }

    @Test
    void coldIndexCapFollowsRamAndCores() {
        assertEquals(1, LspSlots.coldIndexCap(8 * GIB, 16));
        assertEquals(1, LspSlots.coldIndexCap(16 * GIB, 16), "below 32 GB");
        assertEquals(1, LspSlots.coldIndexCap(32 * GIB, 4), "below 8 cores");
        assertEquals(2, LspSlots.coldIndexCap(32 * GIB, 8));
        assertEquals(2, LspSlots.coldIndexCap(64 * GIB, 12), "64 GB but fewer than 16 cores");
        assertEquals(3, LspSlots.coldIndexCap(64 * GIB, 16));
        assertEquals(3, LspSlots.coldIndexCap(125 * GIB, 24));
    }

    @Test
    void onlyJdtlsKotlinAndMetalsAreHeavyAndPyrightOnALargeProjectAndARaisedTsserver() {
        assertTrue(LspSlots.heavy("java"));
        assertTrue(LspSlots.heavy("kotlin"));
        assertTrue(LspSlots.heavy("scala"));
        for (String light : List.of("typescript", "python", "xml", "maven-pom", "go", "spring-boot")) {
            assertFalse(LspSlots.heavy(light), light + " is not heavy on every project");
        }
        assertTrue(LspSlots.heavyWhenLarge("python"), "pyright counts on a large project");
        assertTrue(LspSlots.mayBeHeavy("python"));
        assertTrue(LspSlots.mayBeHeavy("java"));
        for (String light : List.of("xml", "go", "html")) {
            assertFalse(LspSlots.mayBeHeavy(light), light + " stays outside the cap");
        }
        assertTrue(LspSlots.heavyWhenRaised("typescript"), "tsserver counts once its heap is raised");
        assertTrue(LspSlots.mayBeHeavy("typescript"));
        assertFalse(LspSlots.heavyWhenRaised("python"));
        assertFalse(LspSlots.heavyWhenLarge("java"));
        assertEquals("Java", LspSlots.languageName("java"));
        assertEquals("Python", LspSlots.languageName("python"));
        assertEquals("TypeScript", LspSlots.languageName("typescript"));
        assertEquals("go", LspSlots.languageName("go"));
    }

    /**
     * A raised tsserver takes its heap's share of the live budget (a quarter of RAM), rounded up, at most the whole
     * cap: VS Code's repository settles at 7.7 GB of an 8 GB heap (docs/ade-lsp-memory-2026-12.md).
     */
    @Test
    void aRaisedTsserverWeighsItsHeapInTheLiveBudget() {
        int cap64 = LspSlots.liveCap(64 * GIB, 16), cap32 = LspSlots.liveCap(32 * GIB, 8);
        int cap16 = LspSlots.liveCap(16 * GIB, 8), cap8 = LspSlots.liveCap(8 * GIB, 8);
        assertEquals(3, LspSlots.weightOf(8192, cap64, LspSlots.budgetMib(64 * GIB)), "8 of 16 GiB, 6 slots");
        assertEquals(
                5, LspSlots.weightOf(8192, cap32, LspSlots.budgetMib(32 * GIB)), "8 GiB is the whole 32 GB budget");
        assertEquals(4, LspSlots.weightOf(6144, cap32, LspSlots.budgetMib(32 * GIB)), "3.75 slots, rounded up");
        assertEquals(
                2, LspSlots.weightOf(8192, cap16, LspSlots.budgetMib(16 * GIB)), "more than the budget: all of it");
        assertEquals(1, LspSlots.weightOf(8192, cap8, LspSlots.budgetMib(8 * GIB)), "one slot is the whole cap");
        assertEquals(2, LspSlots.weightOf(5120, cap64, LspSlots.budgetMib(64 * GIB)));
        assertEquals(1, LspSlots.weightOf(0, cap64, LspSlots.budgetMib(64 * GIB)));
        assertEquals(3, LspSlots.forMachine(64 * GIB, 16, () -> 0, (t, d) -> {}).weightFor(8192));
        assertEquals(1, LspSlots.unlimited().weightFor(65536), "slots that never wait weigh nothing");
    }

    @Test
    void aWeightedServerTakesItsSlotsAndWaitsForAllOfThem() {
        LspSlots s = new LspSlots(5, 2, 5 * 1638, () -> time.now, time::schedule); // 32 GB's cap and budget
        int weight = s.weightFor(8192);
        assertEquals(5, weight);
        List<String> resumed = new ArrayList<>();
        assertEquals(LspSlots.Wait.NONE, s.admit("j", "java", false, () -> {}));
        assertEquals(
                LspSlots.Wait.SLOT,
                s.admit("ts", "typescript", false, weight, () -> resumed.add("ts")),
                "a jdtls holds one of the five slots the tsserver needs");
        assertEquals(
                LspSlots.Wait.SLOT,
                s.admit("k", "java", false, () -> resumed.add("k")),
                "a later jdtls does not pass the tsserver waiting for room");
        s.released("j");
        assertEquals(List.of("ts"), resumed, "all five free: the tsserver starts");
        assertEquals(5, s.live(), "it holds every slot");
        s.released("ts");
        assertEquals(List.of("ts", "k"), resumed);
        assertEquals(1, s.live());

        LspSlots t = new LspSlots(5, 2, 5 * 1638, () -> time.now, time::schedule);
        assertEquals(LspSlots.Wait.NONE, t.admit("ts", "typescript", false, t.weightFor(6144), () -> {}));
        assertEquals(4, t.live());
        assertEquals(LspSlots.Wait.NONE, t.admit("j", "java", true, () -> {}), "one slot left: a jdtls fits");
        assertEquals(LspSlots.Wait.SLOT, t.admit("k", "java", false, () -> {}));
        assertEquals(LspSlots.Wait.SLOT, t.waiting("k"));
    }

    @Test
    void aStartOverTheCapWaitsAndStartsInOrderAsSlotsFree() {
        LspSlots s = slots(2, 2);
        List<String> resumed = new ArrayList<>();
        assertEquals(LspSlots.Wait.NONE, s.admit("a", "java", false, () -> resumed.add("a")));
        assertEquals(LspSlots.Wait.NONE, s.admit("b", "java", false, () -> resumed.add("b")));
        assertEquals(LspSlots.Wait.SLOT, s.admit("c", "java", false, () -> resumed.add("c")));
        assertEquals(LspSlots.Wait.SLOT, s.admit("d", "kotlin", false, () -> resumed.add("d")));
        assertEquals(List.of("c", "d"), s.queued());
        assertEquals(List.of(), resumed, "nothing over the cap starts");

        s.released("b");
        assertEquals(List.of("c"), resumed, "the head of the line, not the last to ask");
        s.released("a");
        assertEquals(List.of("c", "d"), resumed);
        assertEquals(2, s.live());
        assertEquals(
                LspSlots.Wait.NONE, s.admit("c", "java", false, () -> {}), "a resumed start asks again: it may go");
    }

    @Test
    void aWaiterThatEndsLeavesTheLine() {
        LspSlots s = slots(1, 1);
        List<String> resumed = new ArrayList<>();
        s.admit("a", "java", false, () -> {});
        s.admit("b", "java", false, () -> resumed.add("b"));
        s.admit("c", "java", false, () -> resumed.add("c"));
        s.released("b"); // its window closed while it waited
        s.released("a");
        assertEquals(List.of("c"), resumed);
        s.released("a"); // idempotent
        assertEquals(1, s.live());
    }

    @Test
    void atMostTheColdIndexCapIndexAtOnce() {
        LspSlots s = slots(4, 1);
        List<String> resumed = new ArrayList<>();
        assertEquals(LspSlots.Wait.NONE, s.admit("a", "java", true, () -> {}));
        assertEquals(LspSlots.Wait.INDEX, s.admit("b", "java", true, () -> resumed.add("b")));
        assertEquals(1, s.indexing());
        assertEquals(1, s.live(), "a waiter for the index holds no slot yet");

        s.indexDone("a");
        assertEquals(List.of("b"), resumed, "the next cold start goes once the first index is done");
        assertEquals(2, s.live());
        assertEquals(1, s.indexing());
    }

    @Test
    void aWarmRestartPassesAColdStartWaitingOnlyForTheIndex() {
        LspSlots s = slots(3, 1);
        List<String> resumed = new ArrayList<>();
        s.admit("a", "java", true, () -> {});
        assertEquals(LspSlots.Wait.INDEX, s.admit("b", "java", true, () -> resumed.add("b")));
        assertEquals(LspSlots.Wait.NONE, s.admit("c", "java", false, () -> {}), "a warm one needs no index permit");
        assertEquals(LspSlots.Wait.SLOT, s.admit("d", "java", false, () -> resumed.add("d")), "b's slot is kept");

        s.indexDone("a");
        assertEquals(List.of("b"), resumed, "b gets the slot it was kept, d still waits");
        assertEquals(List.of("d"), s.queued());
    }

    @Test
    void aColdIndexIsOverAfterTheQuietOnceReady() {
        LspSlots s = slots(4, 1);
        List<String> resumed = new ArrayList<>();
        s.admit("a", "java", true, () -> {});
        s.admit("b", "java", true, () -> resumed.add("b"));

        s.activity("a", false, true); // the handshake: not counted
        time.advance(LspSlots.INDEX_STALL.toNanos() * 2);
        assertEquals(List.of(), resumed, "a server still in its handshake keeps its permit");

        s.activity("a", true, true); // importing, indexing
        time.advance(LspSlots.INDEX_QUIET.toNanos());
        s.activity("a", true, false); // the index is done: nothing open
        time.advance(LspSlots.INDEX_QUIET.toNanos() - 1);
        assertEquals(List.of(), resumed, "not before the quiet");
        s.activity("a", true, true); // a new task began: the quiet starts over
        s.activity("a", true, false);
        time.advance(LspSlots.INDEX_QUIET.toNanos() - 1);
        assertEquals(List.of(), resumed);
        time.advance(1);
        assertEquals(List.of("b"), resumed);
        assertEquals(1, s.indexing(), "b indexes now; a still runs");
        assertEquals(2, s.live());
    }

    @Test
    void aReadyServerSilentWithWorkOpenGivesItsPermitBackAfterTheStall() {
        LspSlots s = slots(4, 1);
        List<String> resumed = new ArrayList<>();
        s.admit("a", "java", true, () -> {});
        s.admit("b", "java", true, () -> resumed.add("b"));
        s.activity("a", true, true);
        time.advance(LspSlots.INDEX_STALL.toNanos() - 1);
        assertEquals(List.of(), resumed);
        time.advance(1);
        assertEquals(List.of("b"), resumed, "an End it never sent does not hold the line for good");
    }

    @Test
    void endingWhileIndexingFreesSlotAndPermit() {
        LspSlots s = slots(1, 1);
        List<String> resumed = new ArrayList<>();
        s.admit("a", "java", true, () -> {});
        s.admit("b", "java", true, () -> resumed.add("b"));
        s.released("a"); // crashed or evicted mid-index
        assertEquals(List.of("b"), resumed);
        assertEquals(1, s.indexing());
        assertEquals(1, s.live());
    }

    @Test
    void unlimitedSlotsNeverQueue() {
        LspSlots s = LspSlots.unlimited();
        for (int i = 0; i < 20; i++) {
            assertEquals(LspSlots.Wait.NONE, s.admit("s" + i, "java", true, () -> {}));
        }
        assertFalse(s.waitingForSlot());
    }
}
