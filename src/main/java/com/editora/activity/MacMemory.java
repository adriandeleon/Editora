package com.editora.activity;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * A process's resident memory on macOS through libSystem's {@code proc_pidinfo(pid, PROC_PIDTASKINFO, …)}, called
 * with the JDK's foreign-function API: no {@code ps} started every sample (which also counted as Editora starting a
 * program). When the call cannot be bound it falls back to one {@code ps} per sample ({@link MemoryReaders}).
 */
final class MacMemory {

    private static final Logger LOG = Logger.getLogger(MacMemory.class.getName());

    /** {@code PROC_PIDTASKINFO} in {@code <sys/proc_info.h>}. */
    private static final int PROC_PIDTASKINFO = 4;

    /**
     * {@code sizeof(struct proc_taskinfo)}: two {@code uint64_t} sizes, four {@code uint64_t} times, then eight
     * {@code int32_t} counters.
     */
    private static final int TASKINFO_SIZE = 96;

    /** Offset of {@code pti_resident_size}, after {@code pti_virtual_size}. */
    private static final long RESIDENT_OFFSET = 8;

    private final MethodHandle pidInfo;

    private MacMemory(MethodHandle pidInfo) {
        this.pidInfo = pidInfo;
    }

    /** The native reader when it binds, else {@code ps}. */
    static MemoryReader reader(MemoryReader fallback) {
        MacMemory bound = bind();
        return bound == null ? fallback : bound::residentBytes;
    }

    private static @Nullable MacMemory bind() {
        try {
            Linker linker = Linker.nativeLinker();
            Optional<MemorySegment> symbol = linker.defaultLookup().find("proc_pidinfo");
            if (symbol.isEmpty()) {
                symbol = SymbolLookup.libraryLookup("/usr/lib/libSystem.B.dylib", Arena.global())
                        .find("proc_pidinfo");
            }
            MethodHandle handle = linker.downcallHandle(
                    symbol.orElseThrow(),
                    FunctionDescriptor.of(
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT));
            return new MacMemory(handle);
        } catch (RuntimeException | LinkageError e) {
            // IllegalCallerException when native access is denied, or a libSystem without the call.
            LOG.log(Level.INFO, "Activity: native memory reader unavailable, using ps", e);
            return null;
        }
    }

    private Map<Long, Long> residentBytes(Collection<Long> pids) {
        Map<Long, Long> out = new HashMap<>();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment info = arena.allocate(TASKINFO_SIZE, 8);
            for (long pid : pids) {
                try {
                    int filled = (int) pidInfo.invokeExact((int) pid, PROC_PIDTASKINFO, 0L, info, TASKINFO_SIZE);
                    if (filled >= RESIDENT_OFFSET + 8) {
                        out.put(pid, info.get(ValueLayout.JAVA_LONG, RESIDENT_OFFSET));
                    }
                } catch (Throwable t) {
                    LOG.log(Level.FINE, "Activity: no resident size for pid " + pid, t);
                }
            }
        }
        return out;
    }
}
