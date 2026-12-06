package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import com.editora.install.InstallCatalog;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot server's banner in a real window: a Spring Boot project's {@code application.properties} offers
 * to install it (what it adds, its size, where from), a missing command of the user's own leads to Settings instead,
 * and the same file in a project without Spring Boot is not offered it.
 */
@Tag("fx")
class SpringBootBannerFxTest {

    @TempDir
    Path work;

    private static final String BOOT_POM = "<project><parent><groupId>org.springframework.boot</groupId>"
            + "<artifactId>spring-boot-starter-parent</artifactId></parent></project>\n";

    private static @Nullable String bannerTitle(MainController c) throws Exception {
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

    private static @Nullable String waitForBanner(MainController c, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        String now = bannerTitle(c);
        while (!expected.equals(now) && System.nanoTime() < deadline) {
            FxTestSupport.drainFx();
            now = bannerTitle(c);
        }
        return now;
    }

    private static List<String> buttons(MainController c) throws Exception {
        return FxTestSupport.callOnFx(
                () -> c.stage.getScene().getRoot().lookup(".lsp-install-bar").lookupAll(".button").stream()
                        .filter(n -> n instanceof Button)
                        .map(n -> ((Button) n).getText())
                        .toList());
    }

    /** {@code application.properties} in a project at {@code work/<name>} whose pom is {@code pom}. */
    private Path properties(String name, String pom) throws Exception {
        Path project = Files.createDirectories(work.resolve(name));
        Files.writeString(project.resolve("pom.xml"), pom);
        return Files.writeString(
                Files.createDirectories(project.resolve("src/main/resources")).resolve("application.properties"),
                "server.port=8080\n");
    }

    @Test
    void aSpringBootProjectsPropertiesOffersTheServerWithWhatItBringsAndDownloads() throws Exception {
        FxTestSupport.bootToolkit();
        Path props = properties("shop", BOOT_POM);
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getTrustStore().trust(work.resolve("shop"));
        })) {
            MainController c = fx.controller;
            FxTestSupport.runOnFx(() -> c.openAndNavigate(props, 1));
            String expected = tr(
                    "install.banner.springBootServer",
                    InstallCatalog.SPRING_BOOT_LS_VERSION,
                    InstallCatalog.SPRING_BOOT_LS_DOWNLOAD_MB);
            assertEquals(expected, waitForBanner(c, expected));
            assertTrue(buttons(c).contains(tr("install.banner.install")));
        }
    }

    @Test
    void aMissingCustomCommandLeadsToSettingsNotToInstall() throws Exception {
        FxTestSupport.bootToolkit();
        Path props = properties("shop", BOOT_POM);
        String command = work.resolve("opt/jdk/bin/java") + " -jar /opt/spring/server.jar";
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getSettings().setSpringBootLspCommand(command);
            shared.getTrustStore().trust(work.resolve("shop"));
        })) {
            MainController c = fx.controller;
            FxTestSupport.runOnFx(() -> c.openAndNavigate(props, 1));
            String expected = tr("install.banner.commandMissing", command);
            assertEquals(expected, waitForBanner(c, expected));
            assertFalse(buttons(c).contains(tr("install.banner.install")), "no Install that would overwrite it");
        }
    }

    @Test
    void theSameFileWithoutSpringBootIsNotOfferedIt() throws Exception {
        FxTestSupport.bootToolkit();
        Path props = properties("plain", "<project><artifactId>quarkus-bom</artifactId></project>\n");
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {
            shared.getSettings().setLspSupport(true);
            shared.getTrustStore().trust(work.resolve("plain"));
        })) {
            MainController c = fx.controller;
            FxTestSupport.runOnFx(() -> c.openAndNavigate(props, 1));
            String offer = tr(
                    "install.banner.springBootServer",
                    InstallCatalog.SPRING_BOOT_LS_VERSION,
                    InstallCatalog.SPRING_BOOT_LS_DOWNLOAD_MB);
            // Wait until the project has been looked at (and found not to be Spring Boot), then check nothing came.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (FxTestSupport.callOnFx(() -> c.lspCoordinator.springBootProjectKnownForTest(c.activeBuffer()))
                            == null
                    && System.nanoTime() < deadline) {
                FxTestSupport.drainFx();
            }
            assertEquals(
                    Boolean.FALSE,
                    FxTestSupport.callOnFx(() -> c.lspCoordinator.springBootProjectKnownForTest(c.activeBuffer())));
            for (int i = 0; i < 6; i++) {
                FxTestSupport.drainFx();
            }
            assertNotEquals(offer, bannerTitle(c));
        }
    }
}
