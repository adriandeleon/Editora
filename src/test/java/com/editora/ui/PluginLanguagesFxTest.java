package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.plugin.PluginDescriptor;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A plugin's language follows the plugin at once, with no restart: ticking the plugin in Settings → Plugins (after the
 * consent, which lists the language) gives an open file of its extension the plugin's language and grammar, and
 * unticking it makes the file plain text again. The plugin is the example under examples/gemtext-plugin.
 */
@Tag("fx")
class PluginLanguagesFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @AfterEach
    void close() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        UserLanguageFiles.installPlugins(List.of()); // the registries are the process's: leave them as found
    }

    private static void copy(Path from, Path to) throws Exception {
        try (var files = Files.walk(from)) {
            for (Path f : files.toList()) {
                Path target = to.resolve(from.relativize(f).toString());
                if (Files.isDirectory(f)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(f, target);
                }
            }
        }
    }

    private void awaitLanguage(String language) throws Exception {
        OnFx.until(
                () -> fx.controller.activeBuffer() != null
                        && language.equals(fx.controller.activeBuffer().getLanguage()),
                "the active buffer's language to be " + language);
    }

    @Test
    void enablingThePluginHighlightsItsFilesAndDisablingItRevertsThem() throws Exception {
        Path config = dir.resolve("cfg");
        copy(Path.of("examples/gemtext-plugin"), config.resolve("plugins/gemtext"));
        fx = FxWindowFixture.create(config, shared -> shared.getSettings().setPluginSupport(true));
        Path page = dir.resolve("page.gmi");
        Files.writeString(page, "# A heading\n\n=> gemini://example.org A link\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(page, 1));
        awaitLanguage("plaintext"); // not enabled yet: nothing of it is installed

        List<PluginCoordinator.Question> asked = new ArrayList<>();
        PluginDescriptor gemtext = FxTestSupport.callOnFx(() -> {
            fx.controller.pluginCoordinator.setConfirmForTest(q -> asked.add(q));
            PluginDescriptor d = PluginCoordinator.descriptorFor(
                    fx.windowManager.pluginManager().descriptors(), "gemtext");
            assertTrue(fx.controller.pluginCoordinator.enableFromSettings(d));
            return d;
        });
        String disclosure = asked.getFirst().capabilities();
        assertTrue(disclosure.contains(tr("plugins.cap.languages")), disclosure);
        assertTrue(disclosure.contains("Gemtext (gemtext): .gmi, .gemini"), disclosure);
        assertTrue(disclosure.contains(tr("plugins.cap.grammar", "grammars/gemtext.tmLanguage.json")), disclosure);

        awaitLanguage("gemtext");
        OnFx.until(
                () -> {
                    CodeArea area = FxTestSupport.field(fx.controller.activeBuffer(), "area");
                    return fx.controller.activeBuffer().hasHighlighting()
                            && !area.getStyleOfChar(1).isEmpty();
                },
                "the heading to be highlighted by the plugin's grammar");
        assertEquals(
                tr("settings.lsp.pluginLanguage", "Gemtext", "Gemtext"),
                FxTestSupport.callOnFx(SettingsLspPage::userLanguagesText));

        FxTestSupport.runOnFx(() -> fx.controller.pluginCoordinator.disableFromSettings(gemtext));
        awaitLanguage("plaintext");
        assertEquals(tr("settings.lsp.none"), FxTestSupport.callOnFx(SettingsLspPage::userLanguagesText));
    }
}
