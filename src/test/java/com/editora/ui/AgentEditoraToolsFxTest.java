package com.editora.ui;

import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.config.Settings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tools a window gives the AI Agent's sessions: Editora's own, while the MCP server and the setting are on. */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AgentEditoraToolsFxTest {

    private FxWindowFixture fx;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setMcpSupport(false));
        fx.dispose();
    }

    private List<AcpJson.McpServer> tools() throws Exception {
        return FxTestSupport.callOnFx(() -> new AgentOpsHost(fx.controller).editoraTools());
    }

    @Test
    void editorasToolsGoToTheAgentWhileTheServerAndTheSettingAreOn() throws Exception {
        Settings s = fx.shared.getSettings();
        FxTestSupport.runOnFx(() -> s.setMcpSupport(false));
        assertEquals(List.of(), tools(), "MCP off: no tools to relay to");

        FxTestSupport.runOnFx(() -> s.setMcpSupport(true));
        List<AcpJson.McpServer> on = tools();
        assertEquals(1, on.size());
        assertEquals("editora", on.get(0).name());
        assertTrue(on.get(0).args().contains("mcp"), on.get(0).toString());

        FxTestSupport.runOnFx(() -> s.setAgentEditoraTools(false));
        assertEquals(List.of(), tools(), "turned off in Settings");
        FxTestSupport.runOnFx(() -> s.setAgentEditoraTools(true));
    }
}
