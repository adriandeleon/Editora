package com.editora.activity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CpuMeterTest {

    private static ProcSample at(long cpuMillis, long start) {
        return new ProcSample(7, 1, "x", cpuMillis * 1_000_000, start, -1);
    }

    @Test
    void theFirstSampleHasNothingToCompareWith() {
        assertEquals(-1, new CpuMeter().percent(at(100, 1), 0));
    }

    @Test
    void percentIsOfOneCoreBetweenSamples() {
        CpuMeter meter = new CpuMeter();
        meter.percent(at(100, 1), 0);
        meter.endSample();
        // 1.5 s of CPU in 1 s of wall time: busy on more than one core.
        assertEquals(150.0, meter.percent(at(1600, 1), 1_000_000_000L), 1e-9);
    }

    @Test
    void aReusedPidIsANewProcess() {
        CpuMeter meter = new CpuMeter();
        meter.percent(at(5000, 1), 0);
        meter.endSample();
        assertEquals(-1, meter.percent(at(10, 2), 1_000_000_000L), "a different start time is another process");
    }

    @Test
    void unknownCpuStaysUnknown() {
        CpuMeter meter = new CpuMeter();
        assertEquals(-1, meter.percent(new ProcSample(7, 1, "x", -1, 1, -1), 0));
    }
}
