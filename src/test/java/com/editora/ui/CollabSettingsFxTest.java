package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.collab.Invite;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.testkit.ServerPorts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings → Collaboration as a shared session uses it: the name the others see, the port and address it listens
 * on, the address its invitations give; and the settings round-trip with their bounds.
 */
@Tag("fx")
class CollabSettingsFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        Files.writeString(root.resolve("README.md"), "# readme\n");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    @Test
    void aSharedSessionListensAndInvitesWhereTheSettingsSay() throws Exception {
        int port = ServerPorts.free();
        FxTestSupport.runOnFx(() -> {
            Settings s = fx.controller.config.getSettings();
            s.setCollabName("  Hana  ");
            s.setCollabPort(port);
            s.setCollabBindAddress("127.0.0.1");
            s.setCollabInviteAddress("100.64.0.7"); // a Tailscale address, say
        });
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        assertNotNull(h, "sharing");
        assertEquals(port, (int) FxTestSupport.callOnFx(() -> h.session().port()));
        assertTrue(FxTestSupport.callOnFx(() -> h.session().boundAddress()).isLoopbackAddress());
        assertEquals("Hana", FxTestSupport.callOnFx(h::hostName), "the name the others see, trimmed");
        Invite invite = FxTestSupport.callOnFx(() -> h.invite(fx.controller.collab.inviteAddress()));
        assertEquals("100.64.0.7", invite.host());
        assertEquals(port, invite.port());
        assertEquals("Hana", invite.hostName());
    }

    @Test
    void theSettingsKeepToTheirBounds() {
        Settings s = new Settings();
        assertEquals("", s.getCollabName());
        assertEquals(0, s.getCollabPort());
        assertEquals(3_000, s.getCollabFlagMillis());
        assertEquals(2_500, s.getCollabWashMillis());
        s.setCollabPort(70_000);
        assertEquals(0, s.getCollabPort(), "out of range: any free port");
        s.setCollabFlagMillis(-5);
        assertEquals(0, s.getCollabFlagMillis());
        s.setCollabWashMillis(99_999);
        assertEquals(30_000, s.getCollabWashMillis());
        s.setCollabBindAddress(null);
        assertEquals("", s.getCollabBindAddress());
    }
}
