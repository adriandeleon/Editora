package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import com.editora.lsp.CustomServers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A language server Editora cannot install (Dart's, PowerShell's, one of the user's own in {@code
 * language-servers.json}) that is switched on but not found: its file says so, naming the program looked for, with a
 * button to where its command is set and no Install. Nothing was shown before (LSP/DAP review 2026-12-06, U15).
 * "Not now" holds for every file of that server until the window closes, as the Install banner's does.
 */
@Tag("fx")
class UninstallableServerBannerFxTest {

    @TempDir
    Path work;

    /** The install banner's title, or null while it is not shown. */
    private static String bannerTitle(MainController c) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Node bar = c.stage.getScene().getRoot().lookup(".lsp-install-bar");
            if (bar == null || !bar.isVisible() || bar.getScene() == null) {
                return null;
            }
            for (Node n : bar.lookupAll(".label")) {
                if (n instanceof Label l
                        && l.getText() != null
                        && !l.getText().isBlank()
                        && !(l.getParent() instanceof Button)) {
                    return l.getText();
                }
            }
            return null;
        });
    }

    private static String waitForBanner(MainController c, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        String now = bannerTitle(c);
        while (!expected.equals(now) && System.nanoTime() < deadline) {
            FxTestSupport.drainFx();
            now = bannerTitle(c);
        }
        return now;
    }

    private static List<String> buttons(MainController c) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<String> out = new ArrayList<>();
            Node bar = c.stage.getScene().getRoot().lookup(".lsp-install-bar");
            if (bar != null) {
                for (Node n : bar.lookupAll(".button")) {
                    if (n instanceof Button b) {
                        out.add(b.getText());
                    }
                }
            }
            return out;
        });
    }

    private static Button button(MainController c, String text) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            for (Node n :
                    c.stage.getScene().getRoot().lookup(".lsp-install-bar").lookupAll(".button")) {
                if (n instanceof Button b && text.equals(b.getText())) {
                    return b;
                }
            }
            throw new AssertionError("no button " + text);
        });
    }

    private static void awaitMissing(MainController c, String serverId) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!FxTestSupport.callOnFx(() -> c.lspCoordinator.isServerMissing(serverId))
                && System.nanoTime() < deadline) {
            FxTestSupport.drainFx();
        }
        assertTrue(FxTestSupport.callOnFx(() -> c.lspCoordinator.isServerMissing(serverId)), "detection answered");
        for (int i = 0; i < 6; i++) {
            FxTestSupport.drainFx();
        }
    }

    @Test
    void aDartServerThatIsNotFoundSaysSoAndNotNowHoldsForTheWindow() throws Exception {
        FxTestSupport.bootToolkit();
        Path dir = Files.createDirectories(work.resolve("src"));
        Path first = Files.writeString(dir.resolve("main.dart"), "void main() {}\n");
        Path second = Files.writeString(dir.resolve("other.dart"), "void other() {}\n");
        String command = work.resolve("no-sdk/bin/dart").toString();
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getSettings().setDartLspCommand(command + " language-server --protocol=lsp");
        })) {
            MainController c = fx.controller;
            FxTestSupport.runOnFx(() -> c.openAndNavigate(first, 1));
            awaitMissing(c, "dart");
            String expected = tr("install.banner.serverNotFound", tr("install.lang.dart"), command);
            assertEquals(expected, waitForBanner(c, expected));
            assertTrue(buttons(c).contains(tr("install.banner.openSettings")), "a way to set the command");
            assertFalse(buttons(c).contains(tr("install.banner.install")), "Editora cannot install it");

            Button notNow = button(c, tr("install.banner.dismiss"));
            FxTestSupport.runOnFx(notNow::fire);
            assertNull(bannerTitle(c));
            FxTestSupport.runOnFx(() -> c.openAndNavigate(second, 1));
            for (int i = 0; i < 6; i++) {
                FxTestSupport.drainFx();
            }
            assertNull(bannerTitle(c), "Not now holds for every Dart file of the window");
        }
    }

    @Test
    void aServerOfTheUsersOwnThatIsNotFoundLeadsToItsFile() throws Exception {
        FxTestSupport.bootToolkit();
        // Markdown has no server of Editora's: one of the user's own serves it here.
        Path notes =
                Files.writeString(Files.createDirectories(work.resolve("src")).resolve("notes.md"), "# Notes\n");
        String command = work.resolve("no-marksman/marksman").toString();
        CustomServers.install(List.of(new CustomServers.Server(
                "marksman", "Marksman", List.of(command, "server"), Set.of("markdown"), List.of(), null, null, true)));
        try (FxWindowFixture fx = FxWindowFixture.create(
                Files.createDirectories(work.resolve("cfg")),
                shared -> shared.getSettings().setLspSupport(true))) {
            MainController c = fx.controller;
            FxTestSupport.runOnFx(() -> c.openAndNavigate(notes, 1));
            awaitMissing(c, "marksman");
            String expected = tr("install.banner.serverNotFound", "Marksman", command);
            assertEquals(expected, waitForBanner(c, expected));
            assertTrue(
                    buttons(c).contains(tr("install.banner.openFile", CustomServers.FILE_NAME)),
                    "its command is set in language-servers.json: " + buttons(c));
        } finally {
            CustomServers.install(List.of());
        }
    }
}
