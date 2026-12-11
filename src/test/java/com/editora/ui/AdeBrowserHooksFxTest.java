package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.browser.BrowserTab;
import com.editora.browser.ChatBrowsers;
import com.editora.browser.FakeBrowserEngine;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The ADE's browser follows its chats (docs/ade-browser.md, "One tab per chat"): a chat archived, deleted or released
 * while idle closes its tab, the other chats keep theirs, and the ADE window's close ends the browser. Opening the ADE
 * makes no browser. The browser is a fake engine.
 */
@Tag("fx")
class AdeBrowserHooksFxTest {

    private static final long DELAY = 1_000;

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AtomicLong now = new AtomicLong(1_000_000);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            if (fx != null) {
                FxTestSupport.runOnFx(() -> {
                    AdeController ade = fx.windowManager.ade();
                    if (ade != null) {
                        ade.saveForQuit();
                        ade.stage().close();
                    }
                });
                fx.dispose();
            }
        } finally {
            Confirm.answerWith(null);
            FakeBrowserEngine.uninstall();
        }
    }

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.windowManager.ade() != null
                        && fx.windowManager.ade().isBuilt()
                        && fx.windowManager.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions = FxTestSupport.callOnFx(
                () -> (AdeSessions) fx.windowManager.ade().content());
        FxTestSupport.runOnFx(() -> sessions.idleForTest(now::get, DELAY, 6));
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat is done in the catalog");
        return id;
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    @Test
    void openingTheAdeMakesNoBrowser() throws Exception {
        assertNull(ChatBrowsers.ifMade(), "no other test left one");
        AdeSessions sessions = openAde();
        startDone(sessions, "hello #echo");
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().close());
        assertNull(ChatBrowsers.ifMade(), "a chat and the window's close made none");
    }

    @Test
    void anArchivedDeletedOrReleasedChatClosesItsTabAndTheWindowsCloseEndsTheBrowser() throws Exception {
        FakeBrowserEngine engine = FakeBrowserEngine.install();
        AdeSessions sessions = openAde();
        String archived = startDone(sessions, "archived #echo");
        String deleted = startDone(sessions, "deleted #echo");
        String released = startDone(sessions, "released #echo");
        String kept = startDone(sessions, "kept #echo"); // shown: never released
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        BrowserTab archivedTab = browsers.tab(archived);
        BrowserTab deletedTab = browsers.tab(deleted);
        BrowserTab releasedTab = browsers.tab(released);
        BrowserTab keptTab = browsers.tab(kept);
        Confirm.answerWith(q -> true);

        FxTestSupport.runOnFx(() -> sessions.archive(recordOf(sessions, archived), true));
        Await.until(archivedTab::closed, "the archived chat's tab closed");

        FxTestSupport.runOnFx(() -> sessions.delete(recordOf(sessions, deleted)));
        Await.until(deletedTab::closed, "the deleted chat's tab closed");

        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
        });
        Await.until(releasedTab::closed, "the released chat's tab closed");
        assertFalse(keptTab.closed(), "the shown chat keeps its tab");
        assertEquals(0, engine.closes.get(), "the browser runs on for the others");

        FxTestSupport.runOnFx(() -> fx.windowManager.ade().close());
        Await.until(() -> engine.closes.get() == 1, "the window's close ends the browser");
        Await.until(keptTab::closed, "and every tab with it");
    }
}
