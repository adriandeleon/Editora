package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link JitState} reads HotSpot's {@code Compiler.queue} and {@code Compiler.codecache} reports. */
class JitStateTest {

    private static final String CODE_CACHE = """
            CodeHeap 'non-profiled nmethods': size=119168Kb used=566Kb max_used=566Kb free=118601Kb
             bounds [0x00007f08ebfa0000, 0x00007f08ec210000, 0x00007f08f3400000]
            CodeCache: size=245764Kb, used=6833Kb, max_used=6867Kb, free=238929Kb
             total_blobs=2621, nmethods=2130, adapters=389, full_count=0
            Compilation: enabled, stopped_count=0, restarted_count=0
            """;

    @Test
    void idleCompilersHaveCaughtUp() {
        JitState s = JitState.parse("""
                Current compiles:\s
                C2 CompilerThread0  2054       4       java.lang.Class::getPackageName (81 bytes)

                C1 compile queue:
                Empty

                C2 compile queue:
                Empty

                """, CODE_CACHE);
        assertEquals(0, s.queued(), "a compile under way is not a queued one");
        assertTrue(s.optimizing());
        assertTrue(s.enabled());
        assertEquals(6833, s.codeCacheKb());
        assertTrue(s.caughtUp());
    }

    @Test
    void queuedMethodsAreWaitedFor() {
        JitState s = JitState.parse("""
                Current compiles:\s

                C1 compile queue:
                  1652       3       com.example.A::a (12 bytes)

                C2 compile queue:
                  1700       4       com.example.B::b (530 bytes)
                  1701   %   4       com.sun.glass.ui.headless.HeadlessWindow::blit @ 42 (110 bytes)

                """, CODE_CACHE);
        assertEquals(3, s.queued());
        assertFalse(s.caughtUp());
    }

    @Test
    void aJvmWithoutC2OrWithAFullCodeCacheNeverCatchesUp() {
        String c1Only = "Current compiles: \n\nC1 compile queue:\nEmpty\n\n";
        assertFalse(JitState.parse(c1Only, CODE_CACHE).optimizing());
        assertFalse(JitState.parse(c1Only, CODE_CACHE).caughtUp(), "-XX:TieredStopAtLevel=1: no escape analysis");

        String full = CODE_CACHE.replace(
                "Compilation: enabled", "Compilation: disabled (not enough contiguous free space left)");
        JitState s = JitState.parse("C1 compile queue:\nEmpty\n\nC2 compile queue:\nEmpty\n", full);
        assertFalse(s.enabled());
        assertFalse(s.caughtUp());
    }

    @Test
    void thisJvmCanBeRead() {
        JitState s = JitState.now();
        assertTrue(s.codeCacheKb() > 0, "the code cache is read: " + s);
    }
}
