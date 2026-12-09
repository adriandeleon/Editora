package com.editora.activity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActivityTextTest {

    @Test
    void sizes() {
        assertEquals("—", ActivityText.bytes(-1));
        assertEquals("512 KB", ActivityText.bytes(512 * 1024));
        assertEquals("12.5 MB", ActivityText.bytes(12 * 1024 * 1024 + 512 * 1024));
        assertEquals("312 MB", ActivityText.bytes(312L * 1024 * 1024));
        assertEquals("1.50 GB", ActivityText.bytes(1536L * 1024 * 1024));
    }

    @Test
    void cpuAndTimes() {
        assertEquals("—", ActivityText.percent(-1));
        assertEquals("0.4 %", ActivityText.percent(0.42));
        assertEquals("230 %", ActivityText.percent(230.2));
        assertEquals("850 ms", ActivityText.millis(850));
        assertEquals("3.2 s", ActivityText.millis(3200));
        assertEquals("45 s", ActivityText.elapsed(45_000));
        assertEquals("12 min", ActivityText.elapsed(12 * 60_000));
        assertEquals("3 h 05 min", ActivityText.elapsed((3 * 60 + 5) * 60_000L));
        assertEquals("2 d 4 h", ActivityText.elapsed((52 * 60) * 60_000L));
    }
}
