package com.editora.ui;

import java.lang.management.ManagementFactory;
import javax.management.ObjectName;

/**
 * What HotSpot's JIT compilers are doing in this JVM, read through the {@code DiagnosticCommand} MBean (the same
 * report as {@code jcmd <pid> Compiler.queue} and {@code Compiler.codecache}). {@link PerfBudgetFxTest} measures
 * allocation, which only means something once the hot paths are compiled by C2: interpreted or C1 code has no
 * escape analysis, and allocates what C2 would have kept in registers.
 *
 * @param queued methods waiting in the C1 and C2 compile queues
 * @param optimizing whether this JVM has the optimizing compiler, C2 ({@code -XX:TieredStopAtLevel=1} has not)
 * @param enabled whether compilation is on: a full code cache turns it off ({@code Compilation: disabled})
 * @param codeCacheKb the code cache in use
 */
record JitState(int queued, boolean optimizing, boolean enabled, long codeCacheKb) {

    /** Reads it now; a JVM without the MBean (not HotSpot) reads as caught up, so nothing waits on it. */
    static JitState now() {
        try {
            return parse(command("compilerQueue"), command("compilerCodecache"));
        } catch (Exception | LinkageError e) {
            return new JitState(0, true, true, -1);
        }
    }

    /** From the two reports' text. */
    static JitState parse(String queue, String codeCache) {
        int queued = 0;
        boolean inQueue = false;
        for (String line : queue.split("\n")) {
            String t = line.strip();
            if (t.endsWith("compile queue:")) {
                inQueue = true;
            } else if (t.isEmpty() || t.endsWith(":")) {
                inQueue = false;
            } else if (inQueue && !t.equals("Empty")) {
                queued++;
            }
        }
        long used = -1;
        boolean enabled = true;
        for (String line : codeCache.split("\n")) {
            String t = line.strip();
            if (t.startsWith("CodeCache:")) {
                java.util.regex.Matcher m =
                        java.util.regex.Pattern.compile("used=(\\d+)Kb").matcher(t);
                if (m.find()) {
                    used = Long.parseLong(m.group(1));
                }
            } else if (t.startsWith("Compilation:")) {
                enabled = t.startsWith("Compilation: enabled");
            }
        }
        return new JitState(queued, queue.contains("C2 compile queue:"), enabled, used);
    }

    /** Whether nothing is waiting to be compiled and C2 can compile what becomes hot. */
    boolean caughtUp() {
        return queued == 0 && optimizing && enabled;
    }

    @Override
    public String toString() {
        return "queued=" + queued + " c2=" + optimizing + " compilation=" + (enabled ? "enabled" : "DISABLED")
                + " code_cache_kb=" + codeCacheKb;
    }

    private static String command(String name) throws Exception {
        return (String) ManagementFactory.getPlatformMBeanServer()
                .invoke(
                        new ObjectName("com.sun.management:type=DiagnosticCommand"),
                        name,
                        new Object[] {null},
                        new String[] {String[].class.getName()});
    }
}
