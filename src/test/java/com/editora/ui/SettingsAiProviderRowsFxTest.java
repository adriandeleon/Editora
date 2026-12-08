package com.editora.ui;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings → AI Actions shows the rows and the hint of the selected provider only (review AI-13). With the Claude Code
 * CLI selected it used to show the endpoint and API key rows (disabled, but in dark they look editable), the LM
 * Studio hint and the keychain note right under the provider, with the CLI's own hint far below.
 */
@Tag("fx")
class SettingsAiProviderRowsFxTest {

    private SettingsRig rig;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        rig = SettingsRig.create();
    }

    @AfterEach
    void tearDown() throws Exception {
        rig.close();
    }

    /** Whether {@code node} takes space on the page: it and every parent up to {@code page} shown and managed. */
    private static boolean shown(Node node, Node page) {
        for (Node n = node; n != null && n != page; n = n.getParent()) {
            if (!n.isVisible() || !n.isManaged()) {
                return false;
            }
        }
        return true;
    }

    @Test
    void theClaudeCliShowsItsOwnHintAndNoEndpointOrKey() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setAiProvider("claude_cli");
            rig.show();
            Region page = rig.page("AI");
            ComboBox<String> providers = rig.control("aiProviderCombo");
            TextField endpoint = rig.control("aiEndpointField");
            TextField key = rig.control("aiApiKeyField");
            TextField completion = rig.control("aiCompletionModelField");
            TextField model = rig.control("aiModelField");
            Label cliHint = rig.control("aiClaudeCliNote");
            Label localHint = rig.control("aiLocalServerNote");
            Label codexHint = rig.control("aiCodexNote");
            assertEquals(tr("settings.ai.claudeCliHint"), cliHint.getText());
            assertEquals(tr("settings.ai.providerNote"), localHint.getText());
            assertEquals(tr("settings.ai.codexHint"), codexHint.getText());

            assertTrue(shown(cliHint, page), "the CLI's hint");
            assertFalse(shown(localHint, page), "no LM Studio hint");
            assertFalse(shown(codexHint, page));
            assertFalse(shown(endpoint, page), "no endpoint");
            assertFalse(shown(key, page), "no API key");
            assertFalse(shown(completion, page), "no completion model");
            assertTrue(shown(model, page), "the CLI takes a model");
            assertEquals(
                    0,
                    ((Region) endpoint.getParent().getParent()).getPadding().getTop(),
                    "the hidden row leaves no gap");
            // the hint sits right under the provider, above the model
            Node body = providers.getParent().getParent().getParent();
            int cli = body.getParent() == null ? -1 : indexIn(body, cliHint);
            int modelRow = indexIn(body, model);
            assertTrue(cli >= 0 && cli < modelRow, "hint at " + cli + ", model at " + modelRow);

            providers.setValue("lmstudio");
            assertTrue(shown(endpoint, page));
            assertTrue(shown(key, page));
            assertTrue(shown(localHint, page));
            assertFalse(shown(cliHint, page));

            providers.setValue("codex");
            assertTrue(shown(codexHint, page));
            assertFalse(shown(endpoint, page));
        });
    }

    /** The index of the child of {@code body} that holds {@code node}. */
    private static int indexIn(Node body, Node node) {
        Node n = node;
        while (n.getParent() != null && n.getParent() != body) {
            n = n.getParent();
        }
        return n.getParent() == body
                ? ((javafx.scene.Parent) body).getChildrenUnmodifiable().indexOf(n)
                : -1;
    }
}
