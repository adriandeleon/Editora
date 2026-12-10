package com.editora.activity;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MemoryReadersTest {

    @Test
    void readsVmRssFromProcStatus() {
        String status = "Name:\tjava\nVmPeak:\t 9999 kB\nVmRSS:\t  123456 kB\nThreads:\t42\n";
        assertEquals(123456L * 1024, MemoryReaders.vmRss(status));
    }

    @Test
    void aZombieHasNoVmRss() {
        assertEquals(-1, MemoryReaders.vmRss("Name:\tdefunct\nState:\tZ (zombie)\n"));
    }

    @Test
    void readsPsOutputInKib() {
        Map<Long, Long> rss = MemoryReaders.psRss("  412  10240\n 9001     8\nbogus line\n");
        assertEquals(Map.of(412L, 10240L * 1024, 9001L, 8L * 1024), rss);
    }

    @Test
    void readsTasklistWhateverTheThousandsSeparator() {
        String out = "\"java.exe\",\"4242\",\"Console\",\"1\",\"812,345 K\"\r\n"
                + "\"cmd.exe\",\"77\",\"Console\",\"1\",\"3.120 K\"\r\n"
                + "\"System Idle Process\",\"0\",\"Services\",\"0\",\"8 K\"\r\n";
        Map<Long, Long> rss = MemoryReaders.tasklistRss(out);
        assertEquals(812345L * 1024, rss.get(4242L));
        assertEquals(3120L * 1024, rss.get(77L));
    }
}
