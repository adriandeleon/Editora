package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpBridge;
import com.editora.mcp.McpChats;
import com.editora.objective.GroupReview;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.ReviewGroup;
import com.editora.objective.TurnRecord;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Semantic review end to end (O8, docs/design/ade/objectives.md), with the fake agent writing files on disk as its own
 * shell would, in a real Git repository: each turn kept with the files its checkpoints say it changed and the plan steps
 * it worked on; the card's groups by step; Accept is review metadata only, no file, index or status touched; a file
 * changed by hand after makes the group to be reviewed again; Request Revision records the note and sends it to the
 * agent, whose revision makes the group revised; a file opens the Diff pane; by criterion, the rest.
 */
@Tag("fx")
class AdeObjectiveReviewFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void switchOn() {
        System.setProperty(ObjectiveStores.SWITCH, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Retry.java"), "v0\n");
        Files.writeString(project.resolve("README.md"), "readme\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    private AdeSessions openAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> T fxGet(Callable<T> get) {
        try {
            return FxTestSupport.callOnFx(get);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && !chat.transcript().busy()
                            && reply != null
                            && reply.endsWith(prompt.replace("\n", "⏎") + "]]");
                }),
                "the turn of '" + prompt + "' is done");
    }

    private static void turn(AdeSessions sessions, String id, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(prompt);
            sessions.composer().submit();
        });
        awaitTurn(sessions, id, prompt);
    }

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective find(String objectiveId) {
        return store().find(objectiveId).orElseThrow();
    }

    private static AdeObjectiveReview review(AdeSessions sessions) {
        return java.util.Objects.requireNonNull(
                sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES).review());
    }

    private static List<String> turns(Objective o) {
        List<String> out = new ArrayList<>();
        for (TurnRecord t : o.review().turns()) {
            out.add(t.turn() + " " + t.files() + " " + t.steps());
        }
        return out;
    }

    @Test
    void groupsByStepAcceptAppliesNothingAChangeAsksAgainAndARevisionGoesToTheAgent() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        String oid =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(oid, true));
        assertTrue(!fxGet(() -> review(sessions).isVisible()), "nothing changed yet: no review");

        String first =
                "go #steps[Add a retry=in_progress|Write the docs] #disk[src/Retry.java=v1|src/RetryTest.java=t1]";
        turn(sessions, id, first);
        Await.until(() -> find(oid).review().turns().size() == 1, "the turn kept for review");
        int n1 = find(oid).review().turns().getFirst().turn();
        assertEquals(
                List.of(n1 + " [src/Retry.java, src/RetryTest.java] [s1]"),
                turns(find(oid)),
                "the files its checkpoints saw, though written past Editora; the step in progress");

        String second = "on #steps[Add a retry=completed|Write the docs=in_progress] #disk[README.md=docs]";
        turn(sessions, id, second);
        Await.until(() -> find(oid).review().turns().size() == 2, "the second turn kept");
        assertEquals(n1 + 1 + " [README.md] [s1, s2]", turns(find(oid)).get(1), "s1 finished in it, s2 worked on");
        Await.until(
                () -> onFx(() -> review(sessions).keys().equals(List.of("step:s1", "step:s2"))),
                "the card's groups by step");
        assertEquals(
                List.of("README.md", "src/Retry.java", "src/RetryTest.java"),
                fxGet(() -> review(sessions).fileLinks("step:s1").stream()
                        .map(l -> l.getText())
                        .toList()),
                "every file of every turn on s1");
        assertEquals(
                tr("ade.objective.review.status.TO_REVIEW"),
                fxGet(() -> review(sessions).statusText("step:s2")));
        assertEquals(
                tr("ade.objective.review.summary", 2, 0, 0),
                fxGet(() -> review(sessions).summaryText()));
        double sceneHeight = fxGet(() -> fx.ade().stage().getScene().getHeight());
        AdeObjectiveSection changes = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES));
        Await.until(() -> onFx(() -> changes.bodyHeight() > 0), "the Changes view laid out");
        assertTrue(
                fxGet(changes::bodyHeight) <= sceneHeight * AdeObjectiveSection.BODY_SHARE + 1,
                "the Changes view scrolls past its share of the window: it never pushes it past the screen");
        assertEquals(sceneHeight, fxGet(() -> fx.ade().stage().getScene().getHeight()), "the window kept its height");

        // Accept: review metadata, nothing applied.
        String status = git(project, "status", "--porcelain");
        byte[] index = Files.readAllBytes(project.resolve(".git/index"));
        String readme = Files.readString(project.resolve("README.md"));
        FxTestSupport.runOnFx(() -> {
            review(sessions).acceptButton("step:s2").requestFocus();
            review(sessions).acceptButton("step:s2").fire();
        });
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.ACCEPTED")
                        .equals(review(sessions).statusText("step:s2"))),
                "s2 accepted");
        GroupReview accepted = find(oid).review().mark("step:s2").orElseThrow();
        assertEquals(GroupReview.Status.ACCEPTED, accepted.status());
        assertEquals(
                List.of("README.md"),
                List.copyOf(accepted.fingerprints().keySet()),
                "the group's files fingerprinted: s2 is the second turn's alone");
        assertArrayEquals(index, Files.readAllBytes(project.resolve(".git/index")), "the index untouched");
        assertEquals(status, git(project, "status", "--porcelain"), "the status untouched");
        assertEquals(readme, Files.readString(project.resolve("README.md")), "the file untouched");
        assertTrue(fxGet(() -> review(sessions).acceptButton("step:s2").isDisabled()), "accepted: Accept grayed");
        assertSame(
                fxGet(() -> review(sessions).reviseButton("step:s2")),
                fxGet(() -> fx.ade().stage().getScene().getFocusOwner()),
                "rebuilt: the keyboard stays on the group, on Request Revision");

        // Changed by hand: to review again, seen when the Changes view comes on screen again (C1).
        Files.writeString(project.resolve("README.md"), "docs, edited by hand\n", StandardCharsets.UTF_8);
        FxTestSupport.runOnFx(() -> {
            Objective o = sessions.objectiveCard().shown();
            sessions.objectives().showView(o, AdeObjectiveWorkspace.View.OVERVIEW); // the side pane closed
            sessions.objectives().showView(o, AdeObjectiveWorkspace.View.CHANGES);
        });
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.CHANGED")
                        .equals(review(sessions).statusText("step:s2"))),
                "s2 changed since accepted");

        // Request Revision: recorded, then sent to the agent as its next prompt; its revision makes s1 revised.
        FxTestSupport.runOnFx(() -> review(sessions).reviseButton("step:s1").fire());
        TextField note = fxGet(() -> review(sessions).noteField());
        assertNotNull(note, "the note's field opens");
        Await.until(() -> onFx(() -> note.isFocused()), "the keyboard in the note");
        String said = "Use a backoff #steps[Add a retry=completed|Write the docs=in_progress] #disk[src/Retry.java=v2]";
        Objective before = find(oid);
        ReviewGroup s1 = ReviewGroup.of(before, ReviewGroup.By.STEP).getFirst();
        FxTestSupport.runOnFx(() -> {
            note.setText(said);
            note.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        awaitTurn(sessions, id, AdeObjectives.revisionPrompt(before, s1, said));
        GroupReview asked = find(oid).review().mark("step:s1").orElseThrow();
        assertEquals(GroupReview.Status.REVISION, asked.status());
        assertEquals(said, asked.note());
        Await.until(() -> find(oid).review().turns().size() == 3, "the revision's turn kept");
        assertEquals(
                n1 + 2 + " [src/Retry.java] [s2]",
                turns(find(oid)).get(2),
                "s1 done before it and after: the turn worked on s2, in progress through it");
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.REVISED")
                        .equals(review(sessions).statusText("step:s1"))),
                "s1 revised: to review again");

        // A file opens its change in the Diff pane.
        FxTestSupport.runOnFx(
                () -> review(sessions).fileLinks("step:s1").getFirst().fire());
        Await.until(() -> onFx(() -> "diff".equals(sessions.sidePanes().shown())), "the Diff pane on the file");

        // By criterion: the agent's list names no criterion, so all is in the rest.
        FxTestSupport.runOnFx(
                () -> review(sessions).byButton(ReviewGroup.By.CRITERION).fire());
        assertEquals(List.of("criterion:-"), fxGet(() -> review(sessions).keys()));
        assertSame(
                Boolean.TRUE,
                fxGet(() -> review(sessions).byButton(ReviewGroup.By.CRITERION).isSelected()));
    }

    private static McpChats.PlanStepAsk step(
            String id, String text, String status, String criterion, String intent, String why) {
        return new McpChats.PlanStepAsk(id, text, status, "", List.of(), criterion, "", intent, why);
    }

    /** The objective of chat {@code id}, made through the palette with one criterion. */
    private String makeObjective(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask =
                    (draft, making) -> Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    private static boolean folded(AdeSessions sessions, String key) {
        AdeReviewHunkList list = review(sessions).hunks(key);
        return list == null || list.boxes().isEmpty();
    }

    /** The project's IDE window shows {@code file} with the caret on {@code line} (1-based). */
    private void awaitInIde(Path file, int line) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    MainController c = fx.windowManager.ideControllerOn(project);
                    var buffer = c == null ? null : c.activeBuffer();
                    return buffer != null
                            && file.equals(buffer.getPath())
                            && buffer.getArea().getCurrentParagraph() == line - 1;
                }),
                file + " at line " + line + " in the project's IDE window");
    }

    /**
     * A file opened in the IDE from the ADE (a chat's link, a hunk) with no IDE window on its project yet opened the
     * window without the file, or the file in the window used last.
     */
    @Test
    void aFileOpenedFromTheAdeIsInItsProjectsWindowAlsoWhenThatOpensWithIt() throws Exception {
        start();
        Files.writeString(project.resolve("src/Retry.java"), "one\ntwo\nthree\n");
        openAde();
        FxTestSupport.runOnFx(() -> {
            fx.shared.projects().createOrGet("project", project);
            fx.windowManager.openInIde(project.resolve("src/Retry.java"), 3);
        });
        awaitInIde(project.resolve("src/Retry.java"), 3);
    }

    /**
     * C7: grouped by the intent its agent gave the steps, with its reason; each group's changes unfold hunk by hunk,
     * only those its turns made; what two groups share is said, and told to the agent with a revision; a hunk opens in
     * the IDE and asks the language server; a change by hand is shown as nobody's; by agent.
     */
    @Test
    void byIntentAGroupUnfoldsTheHunksItsTurnsMadeAndSaysWhatItHangsTogetherWith() throws Exception {
        start();
        String v0 = "class Retry {\n    void pay() {}\n\n    void a() {}\n\n    void b() {}\n\n    void c() {}\n\n"
                + "    void log() {}\n}\n";
        Files.writeString(project.resolve("src/Retry.java"), v0);
        git(project, "commit", "-q", "-am", "retry");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(id));
        McpChats.ObjectiveView view = tools.setPlan(List.of(
                        step("", "Back off", "in_progress", "c1", "Retry policy", "One slow answer is no failure"),
                        step("", "Log it", "pending", "", "Logging", "")))
                .value();
        assertEquals("Retry policy", view.plan().getFirst().intent(), "given back by objective_get");
        assertEquals("One slow answer is no failure", view.plan().getFirst().why());

        // `|` parts the fake agent's files, `=` a file from its text: the text has neither.
        String v1 = v0.replace("void pay() {}", "void payTwice() {}");
        turn(sessions, id, "go #steps[x] #disk[src/Retry.java=" + v1 + "]");
        Await.until(() -> find(oid).review().turns().size() == 1, "the first turn kept");
        assertTrue(find(oid).review().turns().getFirst().hasTrees(), "with the files before and after it");
        tools.setPlan(List.of(
                step("s1", "Back off", "completed", "c1", "", ""), step("s2", "Log it", "in_progress", "", "", "")));
        String v2 = v1.replace("void log() {}", "void log() { payTwice(); }");
        turn(sessions, id, "on #steps[x] #disk[src/Retry.java=" + v2 + "]");
        Await.until(() -> find(oid).review().turns().size() == 2, "the second turn kept");

        FxTestSupport.runOnFx(() ->
                sessions.objectives().showView(sessions.objectiveCard().shown(), AdeObjectiveWorkspace.View.CHANGES));
        Await.until(
                () -> onFx(() -> review(sessions).keys().equals(List.of("intent:retry policy", "intent:logging"))),
                "by intent of itself: its agent gave them");
        String policy = "intent:retry policy";
        assertTrue(fxGet(() -> review(sessions).byButton(ReviewGroup.By.INTENT).isSelected()));
        assertEquals(
                List.of(tr("ade.objective.review.why", "One slow answer is no failure")),
                fxGet(() -> review(sessions).whys(policy)));

        // Unfolded: the turn's own hunk, not the file's other one.
        FxTestSupport.runOnFx(() -> {
            review(sessions).unfoldButton(policy).requestFocus();
            review(sessions).unfoldButton(policy).fire();
        });
        Await.until(() -> onFx(() -> !folded(sessions, policy)), "the changes read");
        assertSame(
                fxGet(() -> review(sessions).unfoldButton(policy)),
                fxGet(() -> fx.ade().stage().getScene().getFocusOwner()),
                "filled again as they came: the keyboard stays on the button");
        AdeReviewHunkList.HunkBox box =
                fxGet(() -> review(sessions).hunks(policy).boxes().getFirst());
        assertEquals(1, fxGet(() -> review(sessions).hunks(policy).boxes().size()));
        assertEquals(2, box.item.line());
        int n1 = find(oid).review().turns().getFirst().turn();
        assertEquals(
                tr("ade.objective.review.hunk.by", tr("ade.objective.plan.lead"), String.valueOf(n1)),
                box.said.getFirst());
        assertEquals(
                tr("ade.objective.review.together", "Logging"),
                fxGet(() -> review(sessions).togetherText(policy)),
                "the other group's change uses the name this one adds");
        assertEquals("Retry.java:10 (payTwice)", box.links.getFirst().getText());
        FxTestSupport.runOnFx(() -> {
            box.applyCss();
            box.layout();
            javafx.scene.layout.Region added = (javafx.scene.layout.Region) box.lookup(".agent-diff-line.added");
            assertNotNull(added.getBackground(), "a changed line in the diff's own colours");
            Label count = (Label) box.lookup(".agent-diff-added");
            assertEquals("+1", count.getText());
            assertTrue(count.getWidth() >= Math.floor(count.prefWidth(-1)), "the count is whole: " + count.getWidth());
        });

        // Inspect, with a server that says what it is given.
        Path file = project.resolve("src/Retry.java").toAbsolutePath();
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().languageFiles = folder -> new AdeHunkInspector.Files() {
                @Override
                public AdeDiagnosticsCheck.Asked ask(Path f) {
                    return new AdeDiagnosticsCheck.Asked(() -> true, () -> true);
                }

                @Override
                public List<McpBridge.Diagnostic> problems(Path f) {
                    return List.of(new McpBridge.Diagnostic(2, 5, "WARNING", "never thrown", "java"));
                }

                @Override
                public List<McpBridge.Symbol> symbols(Path f) {
                    return List.of(new McpBridge.Symbol("payTwice()", "", "method", 2, 2, List.of()));
                }

                @Override
                public List<McpBridge.Location> references(Path f, int line, int column) {
                    return List.of(new McpBridge.Location(file.toString(), 10, 18));
                }

                @Override
                public void close() {}
            };
            box.inspect.requestFocus();
            box.inspect.fire();
        });
        String reference = tr("ade.objective.review.inspect.references", "payTwice", 1);
        Await.until(
                () -> onFx(() ->
                        review(sessions).hunks(policy).boxes().getFirst().said.contains(reference)),
                "the language server's answer");
        AdeReviewHunkList.HunkBox asked =
                fxGet(() -> review(sessions).hunks(policy).boxes().getFirst());
        assertTrue(asked.said.contains(tr("ade.objective.review.inspect.warning", 2, "never thrown")), "" + asked.said);
        assertEquals("src/Retry.java:10", asked.links.getLast().getText());

        // A revision says where, and what it hangs together with; a note being typed outlives the rows.
        TextField first = fxGet(() -> {
            review(sessions).reviseButton(policy).fire();
            TextField typing = review(sessions).noteField();
            typing.setText("Thrice #echo");
            typing.positionCaret(3);
            typing.applyCss(); // the next frame: a skin made only now would put the caret first
            assertEquals(3, typing.getCaretPosition(), "typed before the first frame");
            return typing;
        });
        Await.until(() -> onFx(() -> first.isFocused()), "the keyboard in the note");
        Files.writeString(project.resolve("src/Retry.java"), v2.replace("void b() {}", "void byHand() {}"));
        FxTestSupport.runOnFx(() -> review(sessions).refresh());
        Await.until(
                () -> onFx(() -> review(sessions).hunks(policy).boxes().size() == 2), "the change by hand shows too");
        TextField note = fxGet(() -> review(sessions).noteField());
        assertEquals("Thrice #echo", fxGet(note::getText), "what was typed stays");
        assertEquals(3, fxGet(note::getCaretPosition));
        assertSame(note, fxGet(() -> fx.ade().stage().getScene().getFocusOwner()));
        assertEquals(
                tr("ade.objective.review.hunk.outside"),
                fxGet(() -> review(sessions).hunks(policy).boxes().get(1).said.getFirst()),
                "nobody's");
        FxTestSupport.runOnFx(() ->
                note.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().lastReply().contains("Thrice")), "the revision sent");
        String told = fxGet(() -> sessions.chat(id).transcript().lastReply());
        assertTrue(told.contains("the changes for \"Retry policy\""), told);
        assertTrue(told.contains("src/Retry.java (changes at lines 2, 6)"), told);
        assertTrue(told.contains("hang together with the changes for \"Logging\""), told);
        Await.until(() -> onFx(() -> review(sessions).noteField() == null), "the note closed");

        FxTestSupport.runOnFx(
                () -> review(sessions).byButton(ReviewGroup.By.AGENT).fire());
        assertEquals(List.of("agent:" + id), fxGet(() -> review(sessions).keys()));

        // Open in Editor, with no IDE window on the project yet: the window opens, and the file at its line in it.
        // Last: that window takes the focus from this one.
        FxTestSupport.runOnFx(box.open::fire);
        awaitInIde(project.resolve("src/Retry.java"), 2);
    }

    private static String git(Path dir, String... args) throws Exception {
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
