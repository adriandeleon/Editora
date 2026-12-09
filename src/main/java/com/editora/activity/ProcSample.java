package com.editora.activity;

/**
 * One process as one sample saw it. A number nobody could read is {@code -1}.
 *
 * @param parentPid the parent's pid, or -1 when the process has none (or it is not known)
 * @param command the command line as the OS reports it; may be empty
 * @param cpuNanos CPU time used since it started
 * @param startMillis when it started (epoch millis), which tells a reused pid from the old process
 * @param rssBytes resident memory
 */
public record ProcSample(long pid, long parentPid, String command, long cpuNanos, long startMillis, long rssBytes) {

    /** The same sample with its resident memory filled in. */
    public ProcSample withRss(long bytes) {
        return new ProcSample(pid, parentPid, command, cpuNanos, startMillis, bytes);
    }
}
