package com.editora.activity;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledOnOs(OS.MAC)
class MacMemoryTest {

    @Test
    void readsResidentMemoryWithoutStartingPs() {
        // Starting ps every sample counted as Editora starting a program (CommandSweepFxTest on macOS).
        MemoryReader reader = MacMemory.reader(pids -> {
            throw new AssertionError("fell back to ps");
        });
        long self = ProcessHandle.current().pid();
        Map<Long, Long> rss = reader.residentBytes(List.of(self));
        assertTrue(rss.getOrDefault(self, 0L) > 10L * 1024 * 1024, "this JVM holds more than 10 MB: " + rss);
    }
}
