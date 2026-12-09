package com.editora.activity;

import java.util.Collection;
import java.util.Map;

/**
 * Resident memory of processes, which {@link ProcessHandle} does not report. One reader per OS
 * ({@link MemoryReaders#forThisOs()}); each answers off the FX thread and leaves out a pid it could not read
 * rather than failing the whole sample.
 */
public interface MemoryReader {

    /** Resident bytes by pid, for the pids it could read. */
    Map<Long, Long> residentBytes(Collection<Long> pids);
}
