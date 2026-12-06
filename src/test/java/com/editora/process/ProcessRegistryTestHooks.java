package com.editora.process;

/** {@link ProcessRegistry}'s test seams for tests in other packages. */
public final class ProcessRegistryTestHooks {

    private ProcessRegistryTestHooks() {}

    /** What the shutdown hook does first: waits for the graceful endings under way; true when all are done. */
    public static boolean awaitCleanups(long timeoutMillis) {
        return ProcessRegistry.awaitCleanups(timeoutMillis);
    }
}
