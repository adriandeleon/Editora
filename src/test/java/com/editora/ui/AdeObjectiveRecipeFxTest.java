package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.TrustStore;
import com.editora.editor.RowReasons;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.Recipe;
import com.editora.objective.RecipeApprovals;
import com.editora.objective.RecipeLoader;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Workflow recipes end to end (O9, docs/design/ade/objectives.md), with the fake ACP agent: the composer's Recipe chip
 * offers a project's {@code .editora/workflows/} only once the folder is trusted; a recipe is shown and asked about
 * before its first use, used as approved after, and asked about again once its file changed; one that names a
 * permission is refused; the objective started with one gets its criteria, constraints and capped autonomy, the brief
 * its stages, the card its stages.
 */
@Tag("fx")
class AdeObjectiveRecipeFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        Confirm.answerWith(null);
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

    private AdeSessions openAde() throws Exception {
        System.setProperty(ObjectiveStores.SWITCH, "true");
        project = Files.createDirectories(dir.resolve("project"));
        Path workflows = Files.createDirectories(project.resolve(RecipeLoader.FOLDER));
        Files.writeString(workflows.resolve("bugfix.json"), BUG_FIX);
        Files.writeString(workflows.resolve("wide.json"), WIDE);
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("plan"));
            Map<String, String> modes = new LinkedHashMap<>();
            modes.put("ask", "Ask");
            modes.put("code", "Code");
            modes.put("plan", "Plan");
            s.getAdeKnownModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), modes);
            s.getAdeStartModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), "ask");
            // not trusted yet: the folder offers no recipe until it is
        });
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

    /** Collaborative at most, three stages: a check by tests, a free stage, a check by hand with a sign-off. */
    static final String BUG_FIX = """
            {
              "version": 1,
              "name": "Bug fix",
              "description": "Reproduce, fix, verify",
              "autonomy": "collaborative",
              "constraints": "Keep the public API",
              "stages": [
                {"title": "Reproduce the bug in a test", "check": "A test fails on the bug", "evidence": "test",
                 "tests": "ParserTest"},
                {"title": "Fix the bug"},
                {"title": "Verify", "check": "The fix is reviewed", "signOff": "The developer approved the fix"}
              ]
            }
            """;

    /** A recipe that tries to give the agent more: refused whole. */
    static final String WIDE = """
            {"version": 1, "name": "Wide open", "permissions": {"mode": "bypassPermissions"},
             "stages": [{"title": "Do anything"}]}
            """;

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
    }

    /** The composer's row for recipe file {@code file}. */
    private static MenuItem row(AdeObjectiveComposer composer, String file) {
        return composer.recipeChip.getItems().stream()
                .filter(i -> file.equals(i.getProperties().get("editora.recipe.file")))
                .findFirst()
                .orElseThrow();
    }

    /** Reads the recipes again and waits until the composer has them, {@code ready} true. */
    private static void reread(AdeObjectiveComposer composer, Callable<Boolean> ready, String what) throws Exception {
        FxTestSupport.runOnFx(composer::read);
        Await.until(() -> onFx(ready), what);
    }

    private Objective objectiveOf(String chatId) {
        try {
            ObjectiveStore store = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
            Await.until(() -> store.openFor(chatId).isPresent(), "the objective is written");
            return store.openFor(chatId).orElseThrow();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aRecipeIsOfferedTrustedAskedAboutOnceAgainWhenChangedAndShapesTheObjective() throws Exception {
        AdeSessions sessions = openAde();
        List<Confirm.Question> asked = new ArrayList<>();
        boolean[] answer = {true};
        Confirm.answerWith(q -> {
            asked.add(q);
            return answer[0];
        });
        AdeObjectiveComposer composer = FxTestSupport.callOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeObjectiveComposer c = sessions.startScreen().objective;
            assertNotNull(c);
            assertFalse(c.recipeChip.isVisible(), "off: no recipe chip");
            c.toggle.fire();
            return c;
        });

        // Untrusted: listed, but none can be chosen, and choosing asks nothing.
        // C3: the chip shows as soon as the composer is on; the rows come once the project's recipes are read.
        Await.until(
                () -> onFx(() -> composer.recipeChip.isVisible()
                        && composer.recipeChip.getItems().stream()
                                .anyMatch(i ->
                                        "bugfix.json".equals(i.getProperties().get("editora.recipe.file")))),
                "the project's recipes listed");
        FxTestSupport.runOnFx(() -> {
            MenuItem bugfix = row(composer, "bugfix.json");
            assertEquals(tr("ade.recipe.untrusted"), RowReasons.reasonOf(bugfix));
            assertEquals(tr("ade.recipe.chip"), composer.recipeChip.getText());
        });

        // Trusted: the good one offered, the one that names a permission refused with why.
        FxTestSupport.runOnFx(() -> {
            fx.shared.getTrustStore().trust(project);
            TrustStore.publish(fx.shared.getTrustStore());
        });
        reread(
                composer,
                () -> RowReasons.reasonOf(row(composer, "bugfix.json")) == null,
                "trusted: the recipe offered");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr(
                            "ade.recipe.problem.field",
                            "permissions",
                            "version, name, description, autonomy, constraints, stages"),
                    RowReasons.reasonOf(row(composer, "wide.json")));
            assertEquals(
                    tr("ade.recipe.row", "Bug fix", "bugfix.json"),
                    row(composer, "bugfix.json").getText());
        });

        // First use: shown and asked once, every word it adds in the question.
        FxTestSupport.runOnFx(() -> {
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            row(composer, "bugfix.json").fire();
        });
        assertEquals(1, asked.size());
        String question = asked.getFirst().message();
        assertTrue(
                question.startsWith(tr("ade.recipe.ask.new", "project", ".editora/workflows/bugfix.json")), question);
        for (String word : List.of(
                "Reproduce the bug in a test",
                tr("ade.recipe.ask.checkTests", "A test fails on the bug", "ParserTest"),
                "Fix the bug",
                tr("ade.recipe.ask.check", "The fix is reviewed"),
                tr("ade.recipe.ask.signOff", "The developer approved the fix"),
                tr("ade.recipe.ask.constraints", "Keep the public API"),
                tr("ade.recipe.ask.autonomy", AdeObjectives.autonomyName(ObjectivePolicy.Autonomy.COLLABORATIVE)),
                tr("ade.recipe.ask.once"))) {
            assertTrue(question.contains(word), word + " in " + question);
        }
        FxTestSupport.runOnFx(() -> {
            assertNotNull(composer.recipe());
            assertEquals(tr("ade.recipe.chipChosen", "Bug fix"), composer.recipeChip.getText());
            assertEquals(
                    ObjectivePolicy.Autonomy.COLLABORATIVE, composer.autonomy(), "the recipe caps the autonomy picked");
            MenuItem autonomous = composer.autonomyChip.getItems().stream()
                    .filter(i -> i.getText().equals(AdeObjectives.autonomyName(ObjectivePolicy.Autonomy.AUTONOMOUS)))
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    tr(
                            "ade.recipe.capped",
                            "Bug fix",
                            AdeObjectives.autonomyName(ObjectivePolicy.Autonomy.COLLABORATIVE)),
                    RowReasons.reasonOf(autonomous));
        });
        Path approvalsFile =
                fx.shared.getConfigDir().resolve(ObjectiveStore.DIRECTORY_NAME).resolve(RecipeApprovals.FILE);
        Await.until(() -> Files.isRegularFile(approvalsFile), "the approval is kept");
        assertTrue(Files.readString(approvalsFile).contains(Recipe.fingerprint(BUG_FIX)));

        // Approved: chosen again with no question.
        FxTestSupport.runOnFx(() -> {
            composer.recipeChip.getItems().getFirst().fire(); // No recipe
            assertNull(composer.recipe());
            row(composer, "bugfix.json").fire();
            assertNotNull(composer.recipe());
        });
        assertEquals(1, asked.size(), "as approved: not asked again");

        // Tampered: the choice goes when the file is read again, and choosing it asks again; declined, nothing is used.
        String tampered = BUG_FIX.replace("\"collaborative\"", "\"autonomous\"");
        Files.writeString(project.resolve(RecipeLoader.FOLDER).resolve("bugfix.json"), tampered);
        reread(composer, () -> composer.recipe() == null, "the changed file is no longer the one chosen");
        answer[0] = false;
        FxTestSupport.runOnFx(() -> row(composer, "bugfix.json").fire());
        assertEquals(2, asked.size(), "changed: asked again");
        assertTrue(
                asked.getLast()
                        .message()
                        .startsWith(tr("ade.recipe.ask.changed", "project", ".editora/workflows/bugfix.json")),
                asked.getLast().message());
        FxTestSupport.runOnFx(() -> assertNull(composer.recipe(), "declined: none chosen"));
        Files.writeString(project.resolve(RecipeLoader.FOLDER).resolve("bugfix.json"), BUG_FIX);
        MenuItem before = FxTestSupport.callOnFx(() -> row(composer, "bugfix.json"));
        reread(composer, () -> row(composer, "bugfix.json") != before, "read again: its row made anew");
        answer[0] = true;
        FxTestSupport.runOnFx(() -> row(composer, "bugfix.json").fire());
        assertEquals(2, asked.size(), "back to the text approved: not asked");

        // Started: the objective gets the recipe's criteria after the developer's, its constraints, a capped autonomy.
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            composer.criteria.setText("Signs parse");
            composer.constraints.setText("No new dependency");
            screen.input.setText("Fix the parser");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the session started and shows");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Objective o = objectiveOf(id);
        assertEquals(
                List.of(
                        "Signs parse",
                        "A test fails on the bug",
                        "The fix is reviewed",
                        "The developer approved the fix"),
                o.criteria().stream().map(Criterion::text).toList());
        assertEquals(Criterion.Kind.TEST, o.criterion("c2").orElseThrow().kind());
        assertEquals("ParserTest", o.criterion("c2").orElseThrow().check());
        assertEquals("No new dependency; Keep the public API", o.constraints());
        assertEquals(ObjectivePolicy.Autonomy.COLLABORATIVE, o.policy().autonomy());
        assertEquals("bugfix.json", o.recipe().file());
        assertEquals(Recipe.fingerprint(BUG_FIX), o.recipe().fingerprint());

        String reply = awaitReply(sessions, id, r -> r.endsWith("Fix the parser]]"));
        assertTrue(reply.contains("Recipe \"Bug fix\" (.editora/workflows/bugfix.json)"), reply);
        assertTrue(reply.contains("1. [ ] Reproduce the bug in a test (checked by c2)"), reply);
        assertTrue(reply.contains("The recipe changes nothing of your permissions."), reply);
        assertTrue(reply.startsWith("MODE[plan]"), "collaborative plans first, as without a recipe: " + reply);

        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        FxTestSupport.runOnFx(() -> {
            if (!sessions.objectives().expanded(o.id())) {
                sessions.objectives().setExpanded(o.id(), true);
            }
        });
        Await.until(
                () -> onFx(() -> !sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN)
                        .recipeLines()
                        .isEmpty()),
                "the Plan view shows the recipe");
        assertEquals(
                List.of(
                        tr("ade.objective.recipe", "Bug fix", 0, 2),
                        "○  1. Reproduce the bug in a test",
                        "·  2. Fix the bug",
                        "○  3. Verify"),
                FxTestSupport.callOnFx(() ->
                        sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).recipeLines()));
    }

    /** Waits until chat {@code id}'s turn is done with a reply {@code accept} takes; returns it. */
    private static String awaitReply(AdeSessions sessions, String id, java.util.function.Predicate<String> accept)
            throws Exception {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && chat != null
                            && !chat.transcript().busy()
                            && reply != null
                            && accept.test(reply);
                }),
                "the first turn is done");
        return FxTestSupport.callOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            return t.lastReply();
        });
    }
}
