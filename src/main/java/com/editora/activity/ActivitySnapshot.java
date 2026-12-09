package com.editora.activity;

import java.time.Instant;
import java.util.List;

import com.editora.process.ProcessLabel;

/**
 * One sample of everything the Activity view shows that is not FX-thread state (background tasks are read on
 * the FX thread when the sample lands).
 *
 * @param self Editora's own process: its CPU and resident memory
 * @param gcMillisLastMinute garbage-collection time over the last minute (or since sampling began, if shorter)
 * @param remote tracked processes on another machine (SSH, a container, WSL): no local pid, no numbers
 */
public record ActivitySnapshot(
        Instant at,
        JvmStats jvm,
        ProcessNode self,
        long gcMillisLastMinute,
        ProcessTree processes,
        List<ProcessLabel> remote) {}
