package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.editora.agent.AcpJson;
import com.editora.git.GitService;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AdeAiReview}'s pure parts: the mode a review runs in, what it says when done, and its reviewer's refusals. */
class AdeAiReviewTest {

    private static AcpJson.ModeInfo mode(String id, String name) {
        return new AcpJson.ModeInfo(id, name, "");
    }

    @Test
    void aReadOnlyModeIsPickedFirstThenAPlanMode() {
        assertEquals(
                "read-only",
                AdeAiReview.readOnlyMode(
                        List.of(mode("auto", "Auto"), mode("plan", "Plan"), mode("read-only", "Read Only"))));
        assertEquals("ro", AdeAiReview.readOnlyMode(List.of(mode("ro", "Read only"))), "by its name");
        assertEquals("plan", AdeAiReview.readOnlyMode(List.of(mode("default", "Default"), mode("plan", "Plan"))));
        assertNull(AdeAiReview.readOnlyMode(
                List.of(mode("ask", "Ask"), mode("code", "Code"), mode("explain", "Explain"))));
        assertNull(AdeAiReview.readOnlyMode(List.of()));
    }

    @Test
    void withoutAReadOnlyModeAReviewRunsOnlyInAModeThatAsksFirst() {
        List<AcpJson.ModeInfo> modes = List.of(
                mode("ask", "Ask"),
                mode("bypassPermissions", "Bypass"),
                mode("acceptEdits", "Accept edits"),
                mode("x", "Full auto"));
        assertTrue(AdeAiReview.safeWithoutReadOnly(List.of(), null), "no modes at all: Editora's refusals hold");
        assertTrue(AdeAiReview.safeWithoutReadOnly(modes, "ask"));
        assertFalse(AdeAiReview.safeWithoutReadOnly(modes, "bypassPermissions"));
        assertFalse(AdeAiReview.safeWithoutReadOnly(modes, "acceptEdits"));
        assertFalse(AdeAiReview.safeWithoutReadOnly(modes, "x"), "by its name");
        assertFalse(AdeAiReview.safeWithoutReadOnly(modes, null), "modes, none current: not known to ask");
        assertFalse(AdeAiReview.safeWithoutReadOnly(modes, "gone"), "a current mode not offered");
    }

    @Test
    void whatTheEchoAreaSaysCountsWhatWasAddedLeftOutAndTheCost() {
        assertEquals(tr("ade.aiReview.clean"), AdeAiReview.said(new AdeAiReview.Stored(0, 0, 0, null), null));
        String all = AdeAiReview.said(new AdeAiReview.Stored(2, 1, 3, null), 0.0412);
        assertEquals(
                tr("ade.aiReview.added", 2) + " " + tr("ade.aiReview.duplicates", 1) + " "
                        + tr("ade.aiReview.unplaced", 3) + " " + tr("ade.aiReview.cost", "0.04"),
                all);
        assertEquals(tr("ade.aiReview.added", 1), AdeAiReview.said(new AdeAiReview.Stored(1, 0, 0, null), 0.0));
    }

    @Test
    void aFoldersPrefixIsItsPathInTheRepository() {
        Path root = Path.of("/repo").toAbsolutePath();
        assertEquals("", AdeAiReview.folderPrefix(root, root));
        assertEquals("app/web", AdeAiReview.folderPrefix(root, root.resolve("app/web")));
        assertEquals("", AdeAiReview.folderPrefix(root, Path.of("/elsewhere").toAbsolutePath()));
    }

    @Test
    void theReviewerHearsTheAnswerAndToolsAndRefusesWritesAndPermissions() throws Exception {
        AdeAiReview.Run run = new AdeAiReview.Run(
                "chat",
                new AdeAiReview.Target(Path.of("/f"), GitService.ChangesBase.HEAD, "s", "l", false),
                "starting");
        List<String> doing = new ArrayList<>();
        AdeAiReview.Reviewer reviewer = new AdeAiReview.Reviewer(run, Path.of("/f"), doing::add);
        reviewer.onUpdate(new AcpJson.Update("s", AcpJson.UpdateKind.AGENT_MESSAGE, "Hello ", List.of()));
        reviewer.onUpdate(new AcpJson.Update("s", AcpJson.UpdateKind.AGENT_MESSAGE, "world", List.of()));
        reviewer.onUpdate(new AcpJson.Update("s", AcpJson.UpdateKind.TOOL_CALL, "Read   src/A.java", List.of()));
        reviewer.onUpdate(new AcpJson.Update("s", AcpJson.UpdateKind.TOOL_CALL, " ", List.of()));
        assertEquals("Hello world", run.answer());
        assertEquals(List.of(tr("ade.aiReview.doing", "Read src/A.java")), doing);

        assertThrows(java.io.IOException.class, () -> reviewer.writeTextFile("/f/a.txt", "x"));
        assertThrows(java.io.IOException.class, () -> reviewer.readTextFile("/elsewhere/a.txt", null, null));
        assertThrows(java.io.IOException.class, () -> reviewer.readTextFile("/f/secret.txt.gpg", null, null));

        List<AcpJson.PermissionOption> options = List.of(
                new AcpJson.PermissionOption("yes", "Yes", "allow_once"),
                new AcpJson.PermissionOption("no", "No", "reject_once"));
        CompletableFuture<String> answer = reviewer.requestPermission("Write a.txt", options);
        assertEquals("no", answer.get());
        assertNull(
                reviewer.requestPermission("Run", List.of(new AcpJson.PermissionOption("y", "Yes", "allow_once")))
                        .get(),
                "nothing to reject with: cancelled");
    }

    @Test
    void aPlanTheReviewerAsksToHaveApprovedIsHeardAsItsAnswer() throws Exception {
        AdeAiReview.Run run = new AdeAiReview.Run(
                "chat",
                new AdeAiReview.Target(Path.of("/f"), GitService.ChangesBase.HEAD, "s", "l", false),
                "starting");
        AdeAiReview.Reviewer reviewer = new AdeAiReview.Reviewer(run, Path.of("/f"), t -> {});
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "c1", "Ready to code?", "switch_mode", "pending", List.of(), "```editora-review\n[]\n```", null);
        String chosen = reviewer.requestPermission(new AcpJson.PermissionRequest(
                        "Ready to code?",
                        List.of(
                                new AcpJson.PermissionOption("go", "Yes", "allow_once"),
                                new AcpJson.PermissionOption("plan", "No, keep planning", "reject_once")),
                        call))
                .get();
        assertEquals("plan", chosen);
        assertTrue(com.editora.review.AiReview.parse(run.answer()).found());
    }
}
