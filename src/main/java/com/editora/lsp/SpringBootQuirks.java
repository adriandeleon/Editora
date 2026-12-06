package com.editora.lsp;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.ExecuteCommandCapabilities;

/**
 * The Spring Boot server's quirk: it installs its command handlers (the project's structure, the .properties ⇄ YAML
 * conversions) only for a client that declares {@code workspace/executeCommand}; without it each one fails as
 * unsupported. Static: it lists them in its {@code executeCommandProvider}. It keeps no state, so one serves all.
 */
final class SpringBootQuirks implements ServerQuirks {

    /** The one instance. */
    static final SpringBootQuirks INSTANCE = new SpringBootQuirks();

    private SpringBootQuirks() {}

    @Override
    public void adjustClientCapabilities(ClientCapabilities capabilities) {
        capabilities.getWorkspace().setExecuteCommand(new ExecuteCommandCapabilities(false));
    }
}
