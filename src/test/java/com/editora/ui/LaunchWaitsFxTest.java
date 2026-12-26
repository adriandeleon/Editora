package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("fx")
class LaunchWaitsFxTest {

    @BeforeAll
    static void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Ctrl+X K pressed while the window was being built: opened and closed before anything queued could run. */
    @Test
    void aTabClosedInTheSameTurnItOpenedInStillEndsTheWait() throws Exception {
        List<Boolean> answers = new ArrayList<>();
        AtomicBoolean open = new AtomicBoolean();
        FxTestSupport.runOnFx(() -> {
            LaunchWaits waits = new LaunchWaits();
            waits.add(List.of(open::get), answers::add);
            open.set(true);
            waits.changed();
            open.set(false);
            waits.changed();
        });
        FxTestSupport.drainFx();
        assertEquals(List.of(true), answers);
    }

    @Test
    void allFilesHaveToOpenAndClose() throws Exception {
        List<Boolean> answers = new ArrayList<>();
        AtomicBoolean first = new AtomicBoolean(true);
        AtomicBoolean second = new AtomicBoolean();
        LaunchWaits waits = FxTestSupport.callOnFx(LaunchWaits::new);
        FxTestSupport.runOnFx(() -> waits.add(List.of(first::get, second::get), answers::add));
        FxTestSupport.runOnFx(() -> {
            first.set(false);
            waits.changed();
        });
        FxTestSupport.drainFx();
        assertEquals(List.of(), answers, "the second has not even opened");
        FxTestSupport.runOnFx(() -> {
            second.set(true);
            waits.changed();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            second.set(false);
            waits.changed();
        });
        FxTestSupport.drainFx();
        assertEquals(List.of(true), answers);
    }
}
