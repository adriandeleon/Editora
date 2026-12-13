package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Behind {@code -Deditora.test.shots=<dir>}: the ADE transcript in Editora Light and Dark, mid-turn (the live plan
 * in the end-of-transcript box, tool rows, a permission card, working), at the end of the turn (the recap), and with
 * a plan waiting for approval (the plan actions), as 2x PNGs for {@code docs/ade-transcript.md}.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTranscriptShotsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void writesTheTranscriptInLightAndDark() throws Exception {
        String shots = System.getProperty("editora.test.shots");
        Assumptions.assumeTrue(shots != null, "set -Deditora.test.shots=<dir> to write the ADE transcript's shots");
        Path out = Path.of(shots);
        try {
            for (String theme : List.of("Editora Light", "Editora Dark")) {
                String suffix = Themes.isDark(theme) ? "dark" : "light";
                FxTestSupport.runOnFx(() -> Themes.applyAppTheme(theme));
                TranscriptModel model = new TranscriptModel();
                FxTestSupport.runOnFx(() -> working(model));
                Stage stage = FxTestSupport.callOnFx(() -> window(model));
                try {
                    FxTestSupport.writeShot(stage.getScene(), out.resolve("ade-transcript-working-" + suffix + ".png"));
                    FxTestSupport.runOnFx(() -> finished(model));
                    FxTestSupport.writeShot(stage.getScene(), out.resolve("ade-transcript-done-" + suffix + ".png"));
                } finally {
                    FxTestSupport.runOnFx(stage::close);
                }
                TranscriptModel planning = new TranscriptModel();
                FxTestSupport.runOnFx(() -> planning(planning));
                Stage planStage = FxTestSupport.callOnFx(() -> window(planning));
                try {
                    FxTestSupport.writeShot(
                            planStage.getScene(), out.resolve("ade-transcript-plan-" + suffix + ".png"));
                } finally {
                    FxTestSupport.runOnFx(planStage::close);
                }
            }
        } finally {
            FxTestSupport.runOnFx(() -> Themes.applyAppTheme(Themes.DEFAULT));
        }
    }

    private static Stage window(TranscriptModel model) {
        AdeTranscript transcript = new AdeTranscript(model, location -> {});
        transcript.setPermissionClock(() -> 0);
        Scene scene = new Scene(new StackPane(transcript), 760, 720);
        scene.setFill(Themes.backgroundFor(Themes.isDark(themeOf()) ? "Editora Dark" : "Editora Light"));
        scene.getStylesheets()
                .addAll(
                        AdeTranscript.class
                                .getResource("/com/editora/styles/ui-font.css")
                                .toExternalForm(),
                        AdeTranscript.class
                                .getResource("/com/editora/styles/app.css")
                                .toExternalForm(),
                        AdeTranscript.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        transcript.attach();
        return stage;
    }

    private static String themeOf() {
        String ua = javafx.application.Application.getUserAgentStylesheet();
        return ua != null && ua.contains("dark") ? "Editora Dark" : "Editora Light";
    }

    private static AcpJson.ToolCall call(String id, String title, String kind, String status) {
        return new AcpJson.ToolCall(id, title, kind, status, List.of(), "", null);
    }

    /** A turn at work: a prompt, a thought, the plan, reads, a reply, and an edit waiting on permission. */
    private static void working(TranscriptModel model) {
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.UserPrompt(
                "The FindBar test fails on CI but passes locally. Can you find out why and fix it?",
                "FindBarFxTest.java",
                false));
        model.add(new TranscriptEvent.Plan(List.of(
                new AcpJson.PlanEntry("Read the failing test and the CI log", "completed"),
                new AcpJson.PlanEntry("Find what differs on the runner", "completed"),
                new AcpJson.PlanEntry("Fix the wait in FindBarFxTest", "in_progress"),
                new AcpJson.PlanEntry("Run the test ten times", "pending"))));
        model.add(new TranscriptEvent.Thought("The log shows the assertion runs before the highlight pass ends."));
        model.add(new TranscriptEvent.ToolCall(call("t1", "Read FindBarFxTest.java", "read", "completed")));
        model.add(new TranscriptEvent.ToolCall(call("t2", "Search \"awaitHighlights\"", "search", "completed")));
        model.add(new TranscriptEvent.ToolCall(call("t3", "Read FindBar.java", "read", "completed")));
        model.add(new TranscriptEvent.AgentText("""
                The test asserts right after `find()` returns, but the highlight pass runs **one pulse later**. \
                On a slow runner that pulse has not come yet.

                The fix is to wait for the pass, not for a fixed time:

                ```java
                FxTestSupport.awaitFxCondition(bar::highlightsSettled, "the highlights");
                ```
                """));
        DiffPreview diff = DiffPreview.of(
                "src/test/java/com/editora/ui/FindBarFxTest.java",
                "        bar.find(\"needle\");\n        assertEquals(3, bar.matchCount());\n",
                "        bar.find(\"needle\");\n"
                        + "        FxTestSupport.awaitFxCondition(bar::highlightsSettled, \"the highlights\");\n"
                        + "        assertEquals(3, bar.matchCount());\n");
        AcpJson.ToolCall edit = new AcpJson.ToolCall(
                "t4", "Edit FindBarFxTest.java", "edit", "pending", List.of(), "", null, List.of(diff), null);
        model.add(new TranscriptEvent.ToolCall(edit));
        model.askPermission(
                new AcpJson.PermissionRequest(
                        "Edit FindBarFxTest.java",
                        List.of(
                                new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
                                new AcpJson.PermissionOption("always", "Always for this session", "allow_always"),
                                new AcpJson.PermissionOption("reject", "Deny", "reject_once")),
                        null),
                answer -> {});
    }

    /** A turn in plan mode whose plan waits: Claude Code's ExitPlanMode request, with the plan as its text. */
    private static void planning(TranscriptModel model) {
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.UserPrompt(
                "Plan how to make the FindBar test stable on CI. Do not change anything yet.", null, false));
        model.add(new TranscriptEvent.ToolCall(call("p1", "Read FindBarFxTest.java", "read", "completed")));
        model.add(new TranscriptEvent.ToolCall(call("p2", "Read FindBar.java", "read", "completed")));
        model.add(new TranscriptEvent.Plan(List.of(
                new AcpJson.PlanEntry("Wait for the highlight pass in FindBarFxTest", "pending"),
                new AcpJson.PlanEntry("Add highlightsSettled() to FindBar", "pending"),
                new AcpJson.PlanEntry("Run the test ten times", "pending"))));
        model.add(new TranscriptEvent.AgentText(
                "The test asserts one pulse too early. Here is the plan; nothing changes until you approve it."));
        String plan = "1. Wait for the highlight pass in FindBarFxTest\n2. Add highlightsSettled() to FindBar\n"
                + "3. Run the test ten times";
        model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, plan), answer -> {});
    }

    /** The same turn answered and finished: the edit done, the tests run, the summary. */
    private static void finished(TranscriptModel model) {
        model.cancelPermissions();
        model.add(new TranscriptEvent.ToolCall(call("t4", null, null, "completed")));
        model.add(new TranscriptEvent.ToolCall(call("t5", "Run FindBarFxTest ×10", "execute", "completed")));
        model.add(new TranscriptEvent.Plan(List.of(
                new AcpJson.PlanEntry("Read the failing test and the CI log", "completed"),
                new AcpJson.PlanEntry("Find what differs on the runner", "completed"),
                new AcpJson.PlanEntry("Fix the wait in FindBarFxTest", "completed"),
                new AcpJson.PlanEntry("Run the test ten times", "completed"))));
        model.add(
                new TranscriptEvent.AgentText("Fixed. The test now waits for the highlight pass and passed ten runs."));
        TranscriptEvent.TurnActions noop = new TranscriptEvent.TurnActions(() -> {}, () -> {}, () -> {}, () -> {});
        long id = model.turnSummary(1, noop);
        model.turnFiles(
                id,
                List.of(new TranscriptEvent.FileChange(
                        Path.of("src/test/java/com/editora/ui/FindBarFxTest.java"), false, 1, 0)));
        model.add(new TranscriptEvent.Busy(false));
    }
}
