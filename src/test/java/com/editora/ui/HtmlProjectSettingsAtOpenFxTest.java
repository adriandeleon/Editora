package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;

import com.editora.config.Project;
import com.editora.config.ProjectSettings;
import com.editora.lsp.FormattingIndent;
import com.editora.lsp.HtmlServerSettings;
import com.editora.lsp.LspManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HTML review 3 A201: a real window learns its project after {@code init} configured its servers. Opening a page then
 * hands the HTML servers the project's {@code html} object, and says the keys it ignores — before, both waited for
 * some Settings change, so the project's pages were formatted with the user's settings.
 */
@Tag("fx")
class HtmlProjectSettingsAtOpenFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aProjectsHtmlSettingsApplyWhenItsWindowOpensAPage(@TempDir Path dir) throws Exception {
        Path site = Files.createDirectories(dir.resolve("site"));
        Files.createDirectories(site.resolve(".editora"));
        Files.writeString(
                site.resolve(".editora/settings.json"),
                "{\"html.format.wrapLineLength\": 30, \"html\": {\"format.wrapAtributes\": \"force\"}}");
        Path page = Files.writeString(site.resolve("wrap.html"), "<div class=\"one\" id=\"two\"><p>x</p></div>\n");
        FxWindowFixture fixture = FxWindowFixture.create(Files.createDirectories(dir.resolve("config")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getSettings().setProjectSupport(true);
        });
        try (WindowRig w = new WindowRig(fixture)) {
            FxTestSupport.runOnFx(() ->
                    w.controller.setWindowContext(w.fx.windowManager, new Project("site", "site", site.toString())));
            w.async.awaitFx();

            w.open(page);

            String said = tr("status.html.projectKeysIgnored", "format.wrapAtributes");
            try {
                w.await("the ignored key said at open", () -> messages(w).contains(said));
            } catch (AssertionError e) {
                throw new AssertionError(e.getMessage() + "; " + FxTestSupport.callOnFx(() -> state(w)), e);
            }
            LspCoordinator coordinator = w.field("lspCoordinator");
            LspManager manager = FxTestSupport.field(coordinator, "lspManager");
            Function<Path, HtmlServerSettings> settings = FxTestSupport.field(manager, "htmlSettings");
            FxTestSupport.runOnFx(() -> assertEquals(
                    30,
                    settings.apply(site)
                            .formattingOptions(new FormattingIndent(4, true))
                            .getNumber("wrapLineLength")
                            .intValue(),
                    "the project's wrap column for its own root"));
        }
    }

    /**
     * The flake's cause (CI 2026-11-27): the project file is read off the FX thread, and a page opened before that
     * read landed handed the HTML servers the user's settings alone. The read's landing told nobody the {@code html}
     * object had arrived, so the project's settings never applied and its ignored key was never said. Here the read
     * is held until the page is open.
     */
    @Test
    void aProjectsHtmlSettingsApplyWhenItsFileIsReadAfterThePageOpened(@TempDir Path dir) throws Exception {
        Path site = Files.createDirectories(dir.resolve("site"));
        Files.createDirectories(site.resolve(".editora"));
        Files.writeString(
                site.resolve(".editora/settings.json"),
                "{\"html.format.wrapLineLength\": 30, \"html\": {\"format.wrapAtributes\": \"force\"}}");
        Path page = Files.writeString(site.resolve("wrap.html"), "<div class=\"one\" id=\"two\"><p>x</p></div>\n");
        FxWindowFixture fixture = FxWindowFixture.create(Files.createDirectories(dir.resolve("config")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getSettings().setProjectSupport(true);
        });
        try (WindowRig w = new WindowRig(fixture)) {
            LspCoordinator coordinator = w.field("lspCoordinator");
            ConcurrentLinkedQueue<Runnable> held = new ConcurrentLinkedQueue<>();
            FxTestSupport.runOnFx(() -> coordinator.projectScope().reads = held::add);
            FxTestSupport.runOnFx(() ->
                    w.controller.setWindowContext(w.fx.windowManager, new Project("site", "site", site.toString())));
            w.async.awaitFx();
            w.open(page);
            w.async.awaitFx();
            String said = tr("status.html.projectKeysIgnored", "format.wrapAtributes");
            assertEquals(false, messages(w).contains(said), "nothing of the project's is known before its read");

            for (Runnable read; (read = held.poll()) != null; ) {
                read.run(); // lands on the FX thread, as a real read does
            }

            try {
                w.await(
                        "the ignored key said when the read landed",
                        () -> messages(w).contains(said));
            } catch (AssertionError e) {
                throw new AssertionError(e.getMessage() + "; " + FxTestSupport.callOnFx(() -> state(w)), e);
            }
            LspManager manager = FxTestSupport.field(coordinator, "lspManager");
            Function<Path, HtmlServerSettings> settings = FxTestSupport.field(manager, "htmlSettings");
            FxTestSupport.runOnFx(() -> assertEquals(
                    30,
                    settings.apply(site)
                            .formattingOptions(new FormattingIndent(4, true))
                            .getNumber("wrapLineLength")
                            .intValue(),
                    "the project's wrap column once its file is read"));
        }
    }

    /**
     * What decides whether the ignored key is said, for a failure's message: the project the window and its servers
     * have, the project file as read, whether the language servers' commands are known yet, and what was said. FX
     * thread.
     */
    private static String state(WindowRig w) {
        LspCoordinator lsp = w.field("lspCoordinator");
        ProjectScope scope = lsp.projectScope();
        return "lsp=" + w.controller.lspEnabled()
                + ", window root=" + w.controller.windowProjectRoot()
                + ", servers' root=" + FxTestSupport.field(lsp, "appliedProjectRoot")
                + ", read root=" + FxTestSupport.field(scope, "cachedRoot")
                + ", reading=" + FxTestSupport.field(scope, "readingRoot")
                + ", project html as read="
                + ((ProjectSettings) FxTestSupport.field(scope, "cache")).getHtml()
                + ", said=" + FxTestSupport.field(FxTestSupport.field(lsp, "html"), "reportedIgnored")
                + ", looking at commands=" + FxTestSupport.field(lsp, "lookingAtLaunchCommands")
                + ", active=" + (w.active() == null ? null : w.active().getPath())
                + ", messages=" + messages(w);
    }

    private static List<String> messages(WindowRig w) {
        StatusBar bar = FxTestSupport.field(w.controller, "statusBar");
        MessageLog log = FxTestSupport.field(bar, "messageLog");
        return log.entries().stream().map(MessageLog.Entry::text).toList();
    }
}
