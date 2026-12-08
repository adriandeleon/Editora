package com.editora.ui;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One chat shown in two panels (the IDE's and, later, the ADE window's): both show the same reply, a panel opened
 * part-way through catches up, and a permission request answered in either is answered in both.
 */
@Tag("fx")
class AgentTwoViewsFxTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentPanel secondView(AgentCoordinator coordinator) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AgentPanel second = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            coordinator.transcript().attach(new AgentPanelView(second, coordinator.transcript()));
            return second;
        });
    }

    private static AcpJson.Update reply(String text) {
        return new AcpJson.Update("s", AcpJson.UpdateKind.AGENT_MESSAGE, text, List.of());
    }

    @Test
    void aPanelOpenedPartWayCatchesUpAndThenFollows() throws Exception {
        AgentCoordinator coordinator = new AgentCoordinator(new Host(), new AgentPermissionFxTest.Ops());
        try {
            AgentPanel first = FxTestSupport.callOnFx(coordinator::panel);
            coordinator.onUpdate(reply("The build fails "));
            // The coordinator applies what the agent sent at most once a frame: wait for it, not for one FX task.
            FxTestSupport.awaitFxCondition(
                    () -> "The build fails ".equals(first.lastAnswer()), "the first chunk to be shown");

            AgentPanel second = secondView(coordinator);
            coordinator.onUpdate(reply("because a test is flaky."));
            FxTestSupport.awaitFxCondition(
                    () -> "The build fails because a test is flaky.".equals(second.lastAnswer()),
                    "the second chunk to be shown in the panel opened part-way");
            FxTestSupport.runOnFx(() -> {
                first.setBusy(false); // ends the reply's stream, so its text is final
                second.setBusy(false);
            });

            assertEquals("The build fails because a test is flaky.", FxTestSupport.callOnFx(first::lastAnswer));
            assertEquals(FxTestSupport.callOnFx(first::lastAnswer), FxTestSupport.callOnFx(second::lastAnswer));
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void aRequestAnsweredInOnePanelIsAnsweredInTheOther() throws Exception {
        AgentCoordinator coordinator = new AgentCoordinator(new Host(), new AgentPermissionFxTest.Ops());
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1_000_000_000L);
        coordinator.permissionClock = clock::get;
        try {
            AgentPanel first = FxTestSupport.callOnFx(coordinator::panel);
            AgentPanel second = secondView(coordinator);
            FxTestSupport.runOnFx(() -> second.setPermissionClock(clock::get));

            CompletableFuture<String> answer = coordinator.requestPermission("Edit Main.java", OPTIONS);
            FxTestSupport.awaitFxCondition(first::permissionPending, "the request to be asked");
            assertTrue(FxTestSupport.callOnFx(second::permissionPending));

            AgentPermissionCard firstCard =
                    FxTestSupport.callOnFx(() -> first.pendingPermissions().getFirst());
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertTrue(FxTestSupport.callOnFx(() -> second.answerPermission("reject_once")));

            assertEquals("reject", answer.get(10, TimeUnit.SECONDS));
            assertFalse(FxTestSupport.callOnFx(first::permissionPending), "the other panel's card is settled too");
            assertEquals("reject_once", FxTestSupport.callOnFx(firstCard::answeredKind));
        } finally {
            coordinator.shutdown();
        }
    }

    private static final class Host extends CoordinatorHostStub {
        final com.editora.config.Settings settings = new com.editora.config.Settings();

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }
    }
}
