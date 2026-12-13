package com.editora.power;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * kernel32's {@code SetThreadExecutionState(ES_CONTINUOUS | ES_SYSTEM_REQUIRED)}, and {@code ES_CONTINUOUS} alone to
 * let go, called with the JDK's foreign-function API. Windows keeps the state per thread and drops it when the
 * thread ends, so both calls must come from one thread that outlives the hold: the inhibitor's own. The display may
 * still turn off; {@code powercfg /requests} lists the hold under SYSTEM.
 */
final class WindowsSleepLock implements SleepInhibitor.Lock {

    /** {@code ES_CONTINUOUS}: the state set stays until changed. */
    static final int ES_CONTINUOUS = 0x80000000;

    /** {@code ES_SYSTEM_REQUIRED}: the system does not idle-sleep. */
    static final int ES_SYSTEM_REQUIRED = 0x00000001;

    private final MethodHandle setState;

    private WindowsSleepLock(MethodHandle setState) {
        this.setState = setState;
    }

    /** Binds kernel32's call; throws when it is missing (not Windows). */
    static WindowsSleepLock bind() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
        return new WindowsSleepLock(linker.downcallHandle(
                kernel32.findOrThrow("SetThreadExecutionState"),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)));
    }

    @Override
    public void acquire() throws IOException {
        set(ES_CONTINUOUS | ES_SYSTEM_REQUIRED);
    }

    @Override
    public void release() throws IOException {
        set(ES_CONTINUOUS);
    }

    private void set(int state) throws IOException {
        int previous;
        try {
            previous = (int) setState.invokeExact(state);
        } catch (Throwable t) {
            throw new IOException("SetThreadExecutionState failed", t);
        }
        if (previous == 0) { // NULL: the call failed
            throw new IOException("SetThreadExecutionState(0x" + Integer.toHexString(state) + ") failed");
        }
    }
}
