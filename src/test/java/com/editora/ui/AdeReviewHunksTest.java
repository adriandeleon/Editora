package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.Plan;
import com.editora.objective.PlanMatcher;
import com.editora.objective.PlanStep;
import com.editora.objective.ReviewGroup;
import com.editora.objective.TurnRecord;
import com.editora.objective.WorkspaceRevision;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An objective's changes hunk by hunk (C7), read from a real repository's trees: whose each is, and what it hangs with. */
class AdeReviewHunksTest {

    private static final String CLIENT =
            "class Client {\n    void pay() {\n        send();\n    }\n\n    void one() {}\n\n"
                    + "    void two() {}\n\n    void three() {}\n\n    void log() {\n        print();\n    }\n}\n";

    @TempDir
    Path dir;

    private Objective o;
    private int clock = 1_000;

    @BeforeEach
    void repository() throws Exception {
        git("init", "-q");
        git("config", "core.autocrlf", "false");
        Files.createDirectories(dir.resolve("app"));
        write("Client.java", CLIENT);
        write("icon.bin", "a\0b");
        o = ObjectiveTransitions.create("o-1", dir.toString(), "Retry payments", List.of("tests pass"), "lead", 1)
                .objective();
        apply(new ObjectiveCommand.UpdatePlan(
                Plan.Source.TOOL,
                List.of(
                        step("Add the policy", "Retry policy"),
                        step("Use the policy", "Retry policy"),
                        step("Log each payment", "Logging"))));
        apply(new ObjectiveCommand.SetBase(new WorkspaceRevision("abc", tree())));
    }

    private static PlanMatcher.Input step(String text, String intent) {
        return new PlanMatcher.Input("", text, PlanStep.Status.PENDING, "", List.of(), "", "", intent, "");
    }

    private void apply(ObjectiveCommand c) {
        o = assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, ++clock))
                .objective();
    }

    /** A turn of {@code run} on {@code step} that writes {@code files}, as name and text in turn. */
    private void turn(String run, int n, String step, String... files) throws Exception {
        String before = tree();
        long began = ++clock;
        List<String> names = new ArrayList<>();
        for (int i = 0; i < files.length; i += 2) {
            names.add(files[i]);
            write(files[i], files[i + 1]);
        }
        String after = tree();
        apply(new ObjectiveCommand.RecordTurn(
                new TurnRecord(run, n, ++clock, names, List.of(step), began, before, after)));
    }

    /** The objective works in a folder under the repository's top: its names are relative to it. */
    private void write(String name, String text) throws IOException {
        Files.writeString(dir.resolve("app").resolve(name), text);
    }

    private String tree() throws Exception {
        git("add", "-A");
        return git("write-tree").strip();
    }

    private AdeReviewHunks.Changes read() {
        return AdeReviewHunks.read(
                AdeWorktrees.SYSTEM, dir.resolve("app"), o, o.review().files(), (folder, file) -> {
                    try {
                        Path at = folder.resolve(file);
                        return Files.exists(at) ? Files.readString(at, StandardCharsets.UTF_8) : null;
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
    }

    private ReviewGroup group(ReviewGroup.By by, String key) {
        return ReviewGroup.of(o, by).stream()
                .filter(g -> g.key().equals(key))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> places(List<AdeReviewHunks.Item> items) {
        return items.stream().map(i -> i.file() + ":" + i.line()).toList();
    }

    @Test
    void aGroupHasTheHunksItsTurnsMadeNotTheWholeFile() throws Exception {
        String logged = CLIENT.replace("        print();\n", "        print();\n        flush();\n");
        turn("lead", 1, "s3", "Client.java", logged);
        turn("lead", 2, "s2", "Client.java", logged.replace("        send();\n", "        again(this::send);\n"));
        AdeReviewHunks.Changes changes = read();
        ReviewGroup use = group(ReviewGroup.By.STEP, "step:s2");
        ReviewGroup log = group(ReviewGroup.By.STEP, "step:s3");
        assertEquals(List.of("Client.java:3"), places(changes.of(use)));
        assertEquals(List.of("Client.java:14"), places(changes.of(log)));
        assertEquals(List.of(), changes.together(use, ReviewGroup.of(o, ReviewGroup.By.STEP)), "no line of both's");
    }

    @Test
    void aHunkTwoGroupsMadeIsWholeInBothAndEachSaysTheOther() throws Exception {
        String one = CLIENT.replace("        send();\n", "        sendTwice();\n");
        turn("lead", 1, "s1", "Client.java", one);
        turn("lead", 2, "s3", "Client.java", one.replace("sendTwice", "sendLogged"));
        AdeReviewHunks.Changes changes = read();
        List<ReviewGroup> all = ReviewGroup.of(o, ReviewGroup.By.INTENT);
        ReviewGroup policy = group(ReviewGroup.By.INTENT, "intent:retry policy");
        ReviewGroup logging = group(ReviewGroup.By.INTENT, "intent:logging");
        assertEquals(List.of("Client.java:3"), places(changes.of(policy)));
        assertEquals(List.of("Client.java:3"), places(changes.of(logging)));
        assertEquals(List.of(logging), changes.together(policy, all));
        assertEquals(List.of(policy), changes.together(logging, all));
        assertEquals(
                List.of(logging),
                AdeReviewHunks.Changes.alsoIn(policy, changes.of(policy).getFirst(), all));
    }

    @Test
    void hunksThatShareANewNameHangTogetherAcrossFilesAndGroups() throws Exception {
        turn("lead", 1, "s1", "Policy.java", "class Policy {\n    static void retryPayment() {}\n}\n");
        turn("lead", 2, "s2", "Client.java", CLIENT.replace("        send();\n", "        Policy.retryPayment();\n"));
        turn("lead", 3, "s3", "notes.md", "Payments are logged.\n");
        AdeReviewHunks.Changes changes = read();
        List<ReviewGroup> all = ReviewGroup.of(o, ReviewGroup.By.STEP);
        AdeReviewHunks.Item use =
                changes.of(group(ReviewGroup.By.STEP, "step:s2")).getFirst();
        assertEquals(
                List.of("Policy.java:1"), places(List.copyOf(changes.linked(use).keySet())));
        assertEquals(
                java.util.Set.of("retryPayment"),
                changes.linked(use).values().iterator().next());
        assertEquals(
                List.of("step:s1"),
                changes.together(group(ReviewGroup.By.STEP, "step:s2"), all).stream()
                        .map(ReviewGroup::key)
                        .toList());
        assertEquals(
                List.of(), changes.together(group(ReviewGroup.By.STEP, "step:s3"), all), "words are no names of code");
        ReviewGroup policy = group(ReviewGroup.By.INTENT, "intent:retry policy");
        assertEquals(
                List.of(),
                changes.together(policy, ReviewGroup.of(o, ReviewGroup.By.INTENT)),
                "both in one group: nothing outside it hangs with it");
    }

    /**
     * Before: a file outside the folder was told by {@link Path#isAbsolute}, which on Windows says no for a rooted
     * name with no drive; it went to {@code git ls-tree}, which refused it, and every file of the review read as
     * unknown (Windows CI, {@link #whatCannotBeToldIsSaidAndNeverHidden}).
     */
    @Test
    void aRootedNameIsOutsideTheFolderOnEverySystem() {
        assertTrue(AdeReviewHunks.outside("/else/Where.java"));
        assertTrue(AdeReviewHunks.outside("\\else\\Where.java"));
        assertTrue(AdeReviewHunks.outside(dir.toAbsolutePath().resolve("x.txt").toString()));
        assertFalse(AdeReviewHunks.outside("src/Client.java"));
    }

    @Test
    void whatCannotBeToldIsSaidAndNeverHidden() throws Exception {
        turn("lead", 1, "s1", "icon.bin", "c\0d", "Client.java", CLIENT.replace("send", "post"));
        apply(new ObjectiveCommand.RecordTurn(
                new TurnRecord("lead", 2, ++clock, List.of("Client.java", "/else/Where.java"), List.of("s3"))));
        AdeReviewHunks.Changes changes = read();
        assertEquals(
                AdeReviewHunks.State.BINARY, changes.files().get("icon.bin").state());
        assertEquals(
                AdeReviewHunks.State.UNKNOWN,
                changes.files().get("/else/Where.java").state());
        AdeReviewHunks.Item hunk = changes.files().get("Client.java").items().getFirst();
        assertTrue(hunk.made().turns().isEmpty(), "turn 2's trees were not kept: nobody is named");
        for (String step : List.of("step:s1", "step:s3")) {
            assertEquals(
                    List.of("Client.java:3"),
                    places(changes.of(group(ReviewGroup.By.STEP, step), "Client.java")),
                    "in each group that has the file");
        }
        Files.delete(dir.resolve("app/Client.java"));
        assertTrue(read().files().get("Client.java").gone());
    }

    /** The activity names a group in the plan's words and an agent by its name, whatever signs an intent has. */
    @Test
    void aReviewsEventNamesItsGroup() {
        apply(new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, List.of(step("Cap it", "Retries = 3: at most"))));
        assertEquals(
                tr("ade.objective.event.review.accepted", "Retries = 3: at most"),
                said("intent:retries = 3: at most=accepted"));
        assertEquals(
                tr("ade.objective.event.review.revision", tr("ade.objective.plan.lead")), said("agent:lead=revision"));
        assertEquals(
                tr("ade.objective.event.review.accepted", tr("ade.objective.review.restIntent")),
                said("intent:-=accepted"));
        assertEquals(tr("ade.objective.event.review.accepted", "s1"), said("step:s1=accepted"));
    }

    /** The keyboard stays on its group as the rows are built again, whatever signs an intent has. */
    @Test
    void whatHasTheKeyboardIsInItsGroupAlsoWithABarInTheIntent() {
        List<String> keys = List.of("intent:a", "intent:a|b", "step:s1");
        assertEquals("intent:a|b", AdeObjectiveReview.groupOf("revise|intent:a|b", keys));
        assertEquals("intent:a|b", AdeObjectiveReview.groupOf("file|intent:a|b|src/A.java", keys));
        assertEquals("intent:a", AdeObjectiveReview.groupOf("file|intent:a|src/A.java", keys));
        assertEquals("", AdeObjectiveReview.groupOf("accept|step:s2", keys));
    }

    private String said(String detail) {
        return AdeObjectiveCard.eventText(new ObjectiveEvent(1, 1, ObjectiveEvent.Kind.REVIEW, null, null, detail), o);
    }

    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
