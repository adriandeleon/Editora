package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.agent.AcpClient;
import com.editora.agent.FakeAcpAgent;
import com.editora.agent.InProcessAcpTransport;
import com.editora.config.ReviewThread;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.review.AiReview;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One AI review run ({@link AdeAiReview}) against the fake ACP agent in-process, with the window's services faked: how
 * a run ends when Git fails, there is no change or no repository, the agent cannot start or opens no session, its answer
 * has no findings block, or the store refuses; and the mode and model the reviewer is put in when all goes well.
 */
@Tag("fx")
class AdeAiReviewRunFxTest {

    private static final String PATCH = """
            diff --git a/a.txt b/a.txt
            --- a/a.txt
            +++ b/a.txt
            @@ -1 +1,2 @@
             one
            +%s
            """;

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** The window's services, as a test sets them: what Git reads, the repository, and what the store does. */
    private static final class Fake implements AdeAiReview.Services {
        GitChanges.Result changes;

        @Nullable
        Path root;

        @Nullable
        String storeProblem;

        final List<AiReview.Finding> stored = new ArrayList<>();
        String storedBy = "";

        Fake(GitChanges.Result changes, @Nullable Path root) {
            this.changes = changes;
            this.root = root;
        }

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            done.accept(changes);
        }

        @Override
        public void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
            done.accept(root, List.of());
        }

        @Override
        public void addFindings(
                Path folder, List<AiReview.Finding> findings, String agent, Consumer<AdeAiReview.Stored> done) {
            String problem = storeProblem;
            if (problem != null) {
                done.accept(AdeAiReview.Stored.failed(problem));
                return;
            }
            stored.addAll(findings);
            storedBy = agent;
            done.accept(new AdeAiReview.Stored(findings.size(), 0, 0, null));
        }
    }

    /** The fake agent in {@code scenario}, started in-process; {@code model} is the model asked for. */
    private static AdeAiReview.Agent agent(String scenario, @Nullable String model) {
        return new AdeAiReview.Agent() {
            @Override
            public String name() {
                return "Fake Agent";
            }

            @Override
            public @Nullable String model() {
                return model;
            }

            @Override
            public CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host host) {
                return CompletableFuture.supplyAsync(() -> {
                    AcpClient c = new AcpClient(
                            new InProcessAcpTransport("fake", FakeAcpAgent.server(scenario)), folder, host);
                    if (!c.start()) {
                        throw new IllegalStateException("the fake did not start");
                    }
                    return c;
                });
            }
        };
    }

    private Fake services(String addedLine) throws Exception {
        Path folder = Files.createDirectories(dir.resolve("tree"));
        Files.writeString(folder.resolve("a.txt"), "one\n" + addedLine + "\n");
        return new Fake(new GitChanges.Result(GitChanges.parse(PATCH.formatted(addedLine)), false, "", "HEAD"), folder);
    }

    private AdeAiReview.Target target() {
        return new AdeAiReview.Target(
                dir.resolve("tree"), GitService.ChangesBase.HEAD, "the uncommitted changes", "Uncommitted", false);
    }

    /** Runs one review to its end: how it ended and what it said. */
    private String[] review(AdeAiReview reviews, AdeAiReview.Agent agent, Fake services) throws Exception {
        CompletableFuture<String[]> ended = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> assertTrue(reviews.start(
                "chat", agent, target(), services, (how, said) -> ended.complete(new String[] {how.name(), said}))));
        String[] out = ended.get(30, TimeUnit.SECONDS);
        FxTestSupport.runOnFx(() -> assertNull(reviews.run("chat"), "the run is over"));
        return out;
    }

    @Test
    void aReviewInAnAgentThatAsksFirstStoresItsFindingsByTheAgentsName() throws Exception {
        Fake services = services("two");
        String[] end = review(new AdeAiReview(), agent("ok", "m2"), services);
        assertEquals("DONE", end[0], end[1]);
        assertEquals(tr("ade.aiReview.added", 1), end[1]);
        assertEquals(1, services.stored.size());
        AiReview.Finding f = services.stored.get(0);
        assertEquals("a.txt", f.path());
        assertEquals(2, f.startLine(), "on the added line");
        assertEquals("REVIEWED in mode ask", f.body(), "no read-only mode offered: its own mode, which asks first");
        assertEquals("Fake Agent", services.storedBy);
    }

    @Test
    void anAgentWithAPlanModeReviewsInIt() throws Exception {
        Fake services = services("two");
        String[] end = review(new AdeAiReview(), agent("plan", null), services);
        assertEquals("DONE", end[0], end[1]);
        assertEquals("REVIEWED in mode plan", services.stored.get(0).body());
    }

    @Test
    void anAnswerWithoutAFindingsBlockFailsAndStoresNothing() throws Exception {
        Fake services = services("#noblock");
        String[] end = review(new AdeAiReview(), agent("ok", null), services);
        assertEquals("FAILED", end[0]);
        assertEquals(tr("ade.aiReview.noBlock", "Fake Agent"), end[1]);
        assertTrue(services.stored.isEmpty());
    }

    @Test
    void anAgentThatOpensNoSessionFailsSayingSo() throws Exception {
        String[] end = review(new AdeAiReview(), agent("nosession", null), services("two"));
        assertEquals("FAILED", end[0]);
        assertEquals(tr("ade.aiReview.failed", tr("status.agent.noSession")), end[1]);
    }

    @Test
    void anAgentThatCannotStartFailsWithItsReason() throws Exception {
        AdeAiReview.Agent broken = new AdeAiReview.Agent() {
            @Override
            public String name() {
                return "Broken";
            }

            @Override
            public @Nullable String model() {
                return null;
            }

            @Override
            public CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host host) {
                return CompletableFuture.failedFuture(new java.io.IOException("no such program"));
            }
        };
        String[] end = review(new AdeAiReview(), broken, services("two"));
        assertEquals("FAILED", end[0]);
        assertEquals(tr("ade.aiReview.failed", "no such program"), end[1]);
    }

    @Test
    void gitFailingNoChangeNoRepositoryAndAStoreThatRefusesEachEndTheRunSayingWhy() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        Fake git = services("two");
        git.changes = new GitChanges.Result(List.of(), false, "not a git repository", "HEAD");
        assertEquals("FAILED", review(reviews, agent("ok", null), git)[0]);

        Fake none = services("two");
        none.changes = new GitChanges.Result(List.of(), false, "", "HEAD");
        String[] nothing = review(reviews, agent("ok", null), none);
        assertEquals("NOTHING", nothing[0]);
        assertEquals(tr("ade.aiReview.nothing", "Uncommitted"), nothing[1]);

        Fake outside = services("two");
        outside.root = null;
        String[] noRepo = review(reviews, agent("ok", null), outside);
        assertEquals("FAILED", noRepo[0]);
        assertEquals(tr("ade.review.comment.noRepo"), noRepo[1]);

        Fake refusing = services("two");
        refusing.storeProblem = "the disk is full";
        String[] refused = review(reviews, agent("ok", null), refusing);
        assertEquals("FAILED", refused[0]);
        assertEquals("the disk is full", refused[1]);
    }

    @Test
    void oneRunAtATimePerChatAndStopEndsIt() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        Fake services = services("#hangreview");
        List<String> ends = new ArrayList<>();
        int[] changes = {0};
        Runnable listener = () -> changes[0]++;
        FxTestSupport.runOnFx(() -> {
            reviews.listen(listener);
            assertTrue(reviews.start(
                    "chat", agent("ok", null), target(), services, (how, said) -> ends.add(how + ":" + said)));
            assertFalse(
                    reviews.start("chat", agent("ok", null), target(), services, (how, said) -> ends.add("second")),
                    "one review at a time for a chat");
        });
        com.editora.testkit.Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> {
                            AdeAiReview.Run run = reviews.run("chat");
                            return run != null && run.status().equals(tr("ade.aiReview.doing", "Read a.txt"));
                        });
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the reviewer is reading");
        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.stop("chat", (how, said) -> ends.add(how + ":" + said)));
            assertFalse(reviews.stop("chat", (how, said) -> ends.add("again")), "nothing left to stop");
            assertEquals(List.of("STOPPED:" + tr("ade.aiReview.stopped")), ends);
            assertTrue(changes[0] >= 3, "the listener heard it start, read and stop: " + changes[0]);
            reviews.stopAll(); // nothing runs: nothing happens
        });
        assertTrue(services.stored.isEmpty());
    }

    /** Services that hold each answer until the test hands it over, so a stop can come in between, every run. */
    private static final class Held implements AdeAiReview.Services {
        final Fake real;

        @Nullable
        Runnable changes;

        @Nullable
        Runnable threads;

        Held(Fake real) {
            this.real = real;
        }

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            changes = () -> real.changes(folder, base, done);
        }

        @Override
        public void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
            threads = () -> real.reviewThreads(folder, done);
        }

        @Override
        public void addFindings(
                Path folder, List<AiReview.Finding> findings, String agent, Consumer<AdeAiReview.Stored> done) {
            real.addFindings(folder, findings, agent, done);
        }
    }

    @Test
    void aStopBeforeGitOrTheRepositoryAnswersEndsTheRunOnceAndTheLateAnswerIsDropped() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        Held held = new Held(services("two"));
        List<String> ends = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.start("chat", agent("ok", null), target(), held, (how, said) -> ends.add(how.name())));
            assertTrue(reviews.stop("chat", (how, said) -> ends.add(how.name())));
            java.util.Objects.requireNonNull(held.changes).run(); // Git answers after the stop
            assertNull(held.threads, "a stopped run asks nothing more");
        });

        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.start("chat", agent("ok", null), target(), held, (how, said) -> ends.add(how.name())));
            java.util.Objects.requireNonNull(held.changes).run();
            assertTrue(reviews.stop("chat", (how, said) -> ends.add(how.name())));
            java.util.Objects.requireNonNull(held.threads).run(); // the repository answers after the stop
        });
        assertEquals(List.of("STOPPED", "STOPPED"), ends, "each run heard its stop alone");
        assertTrue(held.real.stored.isEmpty());
    }

    @Test
    void aStopWhileTheReviewerStartsDisposesItOnceStartedAndNothingMoreIsHeard() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        CompletableFuture<AcpClient> starting = new CompletableFuture<>();
        AcpClient.Host[] host = new AcpClient.Host[1];
        AdeAiReview.Agent slow = new AdeAiReview.Agent() {
            @Override
            public String name() {
                return "Slow";
            }

            @Override
            public @Nullable String model() {
                return null;
            }

            @Override
            public CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host h) {
                host[0] = h;
                return starting;
            }
        };
        Fake services = services("two");
        List<String> ends = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.start("chat", slow, target(), services, (how, said) -> ends.add(how.name())));
            assertTrue(reviews.stop("chat", (how, said) -> ends.add(how.name())));
        });
        AcpClient client = new AcpClient(
                new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir.resolve("tree"), host[0]);
        assertTrue(client.start());
        starting.complete(client); // started after the stop: disposed at once, never asked
        FxTestSupport.runOnFx(() -> {}); // the end, had there been one, is queued before this
        FxTestSupport.runOnFx(() -> {});
        assertEquals(List.of("STOPPED"), ends);
        assertTrue(services.stored.isEmpty());
    }

    private static AdeAiReview.Agent failing(java.util.function.Supplier<CompletableFuture<AcpClient>> spawn) {
        return new AdeAiReview.Agent() {
            @Override
            public String name() {
                return "Failing";
            }

            @Override
            public @Nullable String model() {
                return null;
            }

            @Override
            public CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host host) {
                return spawn.get();
            }
        };
    }

    @Test
    void whyAReviewerFailedIsItsInnermostMessageItsClassOrATimeout() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        String[] thrown = review(
                reviews,
                failing(() -> {
                    throw new IllegalStateException();
                }),
                services("two"));
        assertEquals("FAILED", thrown[0]);
        assertEquals(tr("ade.aiReview.failed", "IllegalStateException"), thrown[1], "no message: the class");

        String[] wrapped = review(
                reviews,
                failing(() -> CompletableFuture.failedFuture(
                        new java.util.concurrent.ExecutionException(new java.io.IOException("the pipe broke")))),
                services("two"));
        assertEquals(tr("ade.aiReview.failed", "the pipe broke"), wrapped[1]);

        String[] blank = review(
                reviews, failing(() -> CompletableFuture.failedFuture(new java.io.IOException("  "))), services("two"));
        assertEquals(tr("ade.aiReview.failed", "IOException"), blank[1]);

        String[] late = review(
                reviews,
                failing(() -> CompletableFuture.failedFuture(new java.util.concurrent.TimeoutException())),
                services("two"));
        assertEquals(tr("ade.aiReview.timedOut", AdeAiReview.TIMEOUT.toMinutes()), late[1]);
    }

    @Test
    void stopAllEndsEveryChatsReview() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        Held a = new Held(services("two"));
        Held b = new Held(services("two"));
        List<String> ends = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.start("a", agent("ok", null), target(), a, (how, said) -> ends.add("a:" + how)));
            assertTrue(reviews.start("b", agent("ok", null), target(), b, (how, said) -> ends.add("b:" + how)));
            reviews.stopAll();
            assertNull(reviews.run("a"));
            assertNull(reviews.run("b"));
        });
        assertTrue(ends.isEmpty(), "the window is closing: nobody is told: " + ends);
    }

    @Test
    void aStoppedReviewerHearsNothingMoreAndReadsOnlyFilesInItsFolder() throws Exception {
        AdeAiReview reviews = new AdeAiReview();
        Held held = new Held(services("two"));
        AdeAiReview.Run[] run = new AdeAiReview.Run[1];
        FxTestSupport.runOnFx(() -> {
            assertTrue(reviews.start("chat", agent("ok", null), target(), held, (how, said) -> {}));
            run[0] = reviews.run("chat");
        });
        Path folder = dir.resolve("tree");
        List<String> doing = new ArrayList<>();
        AdeAiReview.Reviewer reviewer = new AdeAiReview.Reviewer(run[0], folder, doing::add);
        reviewer.onUpdate(new com.editora.agent.AcpJson.Update(
                "s", com.editora.agent.AcpJson.UpdateKind.TOOL_CALL, "Read " + "x".repeat(100), List.of()));
        assertEquals(1, doing.size());
        assertEquals(tr("ade.aiReview.doing", "Read " + "x".repeat(74) + "…"), doing.get(0), "cut to 80");
        reviewer.onUsage("s", new com.editora.agent.AcpJson.Usage(1, 2, null, "USD"));
        reviewer.onUsage("s", new com.editora.agent.AcpJson.Usage(1, 2, 0.25, "USD"));
        reviewer.onExit(0);
        assertEquals("one", reviewer.readTextFile(folder.resolve("a.txt").toString(), 1, 1));
        assertThrows(
                java.io.IOException.class,
                () -> reviewer.readTextFile(folder.toString(), null, null),
                "a folder is no file");
        assertEquals(
                "no",
                reviewer.requestPermission(new com.editora.agent.AcpJson.PermissionRequest(
                                "Write",
                                List.of(new com.editora.agent.AcpJson.PermissionOption("no", "No", "reject_once")),
                                null))
                        .get(),
                "no tool call: nothing heard, still refused");
        assertEquals("", run[0].answer());

        FxTestSupport.runOnFx(() -> assertTrue(reviews.stop("chat", (how, said) -> {})));
        reviewer.onUpdate(new com.editora.agent.AcpJson.Update(
                "s", com.editora.agent.AcpJson.UpdateKind.AGENT_MESSAGE, "late", List.of()));
        assertEquals("", run[0].answer(), "nothing heard after the stop");
    }
}
