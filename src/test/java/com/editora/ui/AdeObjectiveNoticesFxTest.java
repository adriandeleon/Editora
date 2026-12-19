package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import javafx.stage.Window;

import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveSpec;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Which window tells of an objective (O7): only the one whose agent runs it, though every ADE window lists it, so two
 * windows never post the same notification; and what a window told is not told again when the store says it again.
 */
@Tag("fx")
class AdeObjectiveNoticesFxTest {

    @TempDir
    Path dir;

    private ObjectiveStores stores;
    /** The run's record: each window asks of the objective what it says, so it says what the run does, as a real one. */
    private volatile SessionRecord record;

    private final List<String> told = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() {
        record = SessionRecord.create("claude", dir.toString(), "Speed up the parser", 1);
        stores = ObjectiveStores.of(new SharedConfig(dir.resolve("config"), false));
    }

    /** A window's objectives, its agent running chat {@code record} or not. */
    private AdeObjectives window(String name, boolean runsIt) throws Exception {
        AdeObjectives.Host host = new AdeObjectives.Host() {
            @Override
            public Optional<SessionRecord> record(String id) {
                return id.equals(record.id()) ? Optional.of(record) : Optional.empty();
            }

            @Override
            public @Nullable String shownId() {
                return null;
            }

            @Override
            public AdeWindow.Echo echo() {
                return new AdeWindow.Echo() {
                    @Override
                    public void say(@Nullable String text) {}

                    @Override
                    public void sayWithAction(String text, String action, Runnable run) {}
                };
            }

            @Override
            public @Nullable Window window() {
                return null;
            }

            @Override
            public void changed() {}

            @Override
            public UnaryOperator<String> redact() {
                return UnaryOperator.identity();
            }

            @Override
            public @Nullable KeymapManager keymap() {
                return null;
            }

            @Override
            public boolean runsHere(String id) {
                return runsIt && id.equals(record.id());
            }

            @Override
            public void notify(String id, boolean needsYou, String title, String body, Runnable clicked) {
                told.add(name + ": " + (needsYou ? "needs you" : "done") + " | " + title + " | " + body);
            }
        };
        AdeObjectives objectives = FxTestSupport.callOnFx(() -> AdeObjectives.of(stores, host));
        FxTestSupport.runOnFx(() -> {
            objectives.open();
            objectives.listed();
        });
        return objectives;
    }

    private final List<AdeObjectives> windows = new CopyOnWriteArrayList<>();

    @AfterEach
    void tearDown() throws Exception {
        for (AdeObjectives o : windows) {
            FxTestSupport.runOnFx(o::dispose);
        }
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void apply(String id, ObjectiveCommand c, long at) throws Exception {
        stores.run(s -> s.apply(id, c, at)).get(10, TimeUnit.SECONDS);
    }

    /** Has the windows hear what the store said and the store take what they asked of it in return. */
    private void settle() throws Exception {
        for (int i = 0; i < 3; i++) {
            FxTestSupport.drainFx();
            stores.run(s -> {}).get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void onlyTheWindowRunningTheObjectiveTellsAndEachThingOnce() throws Exception {
        AdeObjectives here = window("here", true);
        AdeObjectives other = window("other", false);
        windows.add(here);
        windows.add(other);
        stores.run(s -> s.create(
                        null,
                        dir.toString(),
                        ObjectiveSpec.of("Retry payments", List.of("Tests pass")),
                        record.id(),
                        10))
                .get(10, TimeUnit.SECONDS);
        Await.until(
                () -> onFx(() -> here.openFor(record.id()) != null && other.openFor(record.id()) != null),
                "both windows list the objective");
        String id = FxTestSupport.callOnFx(() -> here.openFor(record.id()).id());

        // Both before the windows hear either. With a record left idle they then had it stopped, and it paused: it was
        // never ready for review (a flake, when the windows were slow to hear the first).
        record = record.withStatus(SessionRecord.Status.WORKING);
        stores.run(s -> {
                    s.apply(id, new ObjectiveCommand.RunWorking(), 11);
                    s.apply(
                            id,
                            new ObjectiveCommand.RequestDecision(
                                    new Decision.Ask(record.id(), "Keep the cache?", "", List.of(), -1, "")),
                            12);
                })
                .get(10, TimeUnit.SECONDS);
        String decision = "here: needs you | " + tr("ade.objective.notify.title", "Retry payments") + " | "
                + tr("ade.objective.notify.decision", "Keep the cache?");
        Await.until(() -> told.contains(decision), "the decision is told");

        apply(id, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.ANSWERED, "Keep it"), 13);
        settle(); // the windows reconcile with the run's record before its end is heard
        record = record.withStatus(SessionRecord.Status.DONE);
        apply(id, new ObjectiveCommand.RunDone(), 14);
        String review = "here: done | " + tr("ade.objective.notify.title", "Retry payments") + " | "
                + tr("ade.objective.notify.review");
        Await.until(() -> told.contains(review), "ready for review is told");
        Await.until(
                () -> onFx(() -> {
                    Objective o = other.openFor(record.id());
                    return o != null && o.state() == ObjectiveState.REVIEW_READY;
                }),
                "the other window heard it too");
        apply(id, new ObjectiveCommand.SetCriterion("c1", com.editora.objective.Criterion.Status.MET), 15);
        Await.until(() -> onFx(() -> here.openFor(record.id()).metCount() == 1), "a later change heard");
        assertEquals(List.of(decision, review), told, "once each, and only by the window that runs it");
    }
}
