package com.editora.ui;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.control.Button;

import com.editora.agent.PermissionScopes;
import com.editora.config.Settings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Settings → AI Agent lists the "Always allow" rules and takes them back. */
@Tag("fx")
class AgentRulesEditorFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theRulesAreListedWithWhatTheyCoverAndCanBeRemoved() throws Exception {
        Settings settings = new Settings();
        settings.addAgentAllowRule("/p/app", "shell:mvn test");
        settings.addAgentAllowRule("/p/app", PermissionScopes.EDIT_RULE);
        settings.addAgentAllowRule("/p/lib", "shell:git status");
        AtomicInteger applied = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            AgentRulesEditor editor = new AgentRulesEditor(() -> settings, applied::incrementAndGet);
            assertEquals(tr("settings.agent.rules.title"), editor.list().getAccessibleText());
            assertEquals(
                    List.of(
                            tr("settings.agent.rules.row", tr("agent.scope.rule.prefix", "mvn test"), "/p/app"),
                            tr("settings.agent.rules.row", tr("agent.scope.rule.edits"), "/p/app"),
                            tr("settings.agent.rules.row", tr("agent.scope.rule.prefix", "git status"), "/p/lib")),
                    editor.list().getItems().stream()
                            .map(AgentRulesEditor.Row::text)
                            .toList());
            Button remove = (Button) editor.lookup(".button");
            assertTrue(remove.isDisabled(), "nothing selected");
            assertEquals(tr("settings.agent.rules.remove"), remove.getAccessibleText());

            editor.list().getSelectionModel().select(0);
            assertFalse(remove.isDisabled());
            remove.fire();
            assertFalse(settings.agentAlwaysAllows("/p/app", "shell:mvn test"));
            assertTrue(settings.agentAlwaysAllows("/p/app", PermissionScopes.EDIT_RULE));
            assertEquals(1, applied.get(), "saved");
            assertEquals(2, editor.list().getItems().size());

            editor.list().getSelectionModel().select(1);
            editor.list().getContextMenu().getItems().stream()
                    .filter(item -> tr("settings.agent.rules.remove").equals(item.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire(); // the right-click menu's Remove
            assertFalse(settings.getAgentAllowRules().containsKey("/p/lib"), "a project left with none is dropped");
            assertEquals(1, editor.list().getItems().size());

            settings.addAgentAllowRule("/p/new", "shell:npm test");
            editor.sync();
            assertEquals(2, editor.list().getItems().size(), "shows a rule kept since it was built");
        });
    }
}
