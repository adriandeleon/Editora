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
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * A process's working set on Windows through {@code kernel32}'s {@code OpenProcess},
 * {@code K32GetProcessMemoryInfo} and {@code CloseHandle}, called with the JDK's foreign-function API: no JNA,
 * no process started per sample. When the calls cannot be bound (native access refused, an unexpected
 * platform) it falls back to {@code tasklist} ({@link MemoryReaders#fromTasklist}).
 */
final class WindowsMemory {

    private static final Logger LOG = Logger.getLogger(WindowsMemory.class.getName());

    /** {@code PROCESS_QUERY_LIMITED_INFORMATION | PROCESS_VM_READ}: what the memory call needs, and no more. */
    private static final int ACCESS = 0x1000 | 0x0010;

    /** {@code sizeof(PROCESS_MEMORY_COUNTERS)} on 64-bit Windows: two DWORDs, then eight SIZE_Ts. */
    private static final int COUNTERS_SIZE = 72;

    /** Offset of {@code WorkingSetSize}: after {@code cb}, {@code PageFaultCount} and {@code PeakWorkingSetSize}. */
    private static final long WORKING_SET_OFFSET = 16;

    private final MethodHandle openProcess;
    private final MethodHandle memoryInfo;
    private final MethodHandle closeHandle;

    private WindowsMemory(MethodHandle openProcess, MethodHandle memoryInfo, MethodHandle closeHandle) {
        this.openProcess = openProcess;
        this.memoryInfo = memoryInfo;
        this.closeHandle = closeHandle;
    }

    /** The native reader when it binds, else {@code tasklist}. */
    static MemoryReader reader() {
        WindowsMemory bound = bind();
        if (bound == null) {
            return MemoryReaders::fromTasklist;
        }
        return bound::residentBytes;
    }

    private static @Nullable WindowsMemory bind() {
        try {
            Linker linker = Linker.nativeLinker();
            SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
            MethodHandle open = linker.downcallHandle(
                    kernel32.find("OpenProcess").orElseThrow(),
                    FunctionDescriptor.of(
                            ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            MethodHandle info = linker.downcallHandle(
                    kernel32.find("K32GetProcessMemoryInfo").orElseThrow(),
                    FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MethodHandle close = linker.downcallHandle(
                    kernel32.find("CloseHandle").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            return new WindowsMemory(open, info, close);
        } catch (RuntimeException | LinkageError e) {
            // IllegalCallerException when native access is denied; anything else means this is not the
            // Windows the layout above was written for.
            LOG.log(Level.INFO, "Activity: native memory reader unavailable, using tasklist", e);
            return null;
        }
    }

    private Map<Long, Long> residentBytes(Collection<Long> pids) {
        Map<Long, Long> out = new HashMap<>();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment counters = arena.allocate(COUNTERS_SIZE, 8);
            for (long pid : pids) {
                long bytes = workingSet(pid, counters);
                if (bytes >= 0) {
                    out.put(pid, bytes);
                }
            }
        }
        return out;
    }

    private long workingSet(long pid, MemorySegment counters) {
        try {
            MemorySegment handle = (MemorySegment) openProcess.invokeExact(ACCESS, 0, (int) pid);
            if (handle.address() == 0) {
                return -1; // gone, or not ours to read
            }
            try {
                counters.set(ValueLayout.JAVA_INT, 0, COUNTERS_SIZE);
                int ok = (int) memoryInfo.invokeExact(handle, counters, COUNTERS_SIZE);
                return ok != 0 ? counters.get(ValueLayout.JAVA_LONG, WORKING_SET_OFFSET) : -1;
            } finally {
                int closed = (int) closeHandle.invokeExact(handle);
                if (closed == 0) {
                    LOG.fine("CloseHandle failed for pid " + pid);
                }
            }
        } catch (Throwable t) {
            LOG.log(Level.FINE, "Activity: no working set for pid " + pid, t);
            return -1;
        }
    }
}
