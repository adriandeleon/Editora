package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.editora.config.Settings;
import com.editora.install.InstallCatalog;
import com.editora.install.XmlServerInstall;
import com.editora.lsp.LspServerRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards that every binary-archive LSP server has a persist case in
 * {@link InstallCoordinator#applyServerCommand}. A missing case (the tinymist/{@code typst} bug) leaves the
 * command PATH-only, so detection never finds the just-installed binary → the install banner never clears.
 */
class InstallCoordinatorTest {

    @Test
    void everyBinaryArchiveServerPersistsItsInstalledCommand() {
        // The archive-installable servers (see InstallCatalog.serverInstall's ARCHIVE case) → their getter.
        Map<String, Function<Settings, String>> readers = Map.of(
                "clangd", Settings::getClangdLspCommand,
                "lua", Settings::getLuaLspCommand,
                "terraform", Settings::getTerraformLspCommand,
                "typst", Settings::getTypstLspCommand);
        readers.forEach((id, reader) -> {
            Settings s = new Settings();
            String cmd = "/opt/tools/" + id + "-bin arg";
            InstallCoordinator.applyServerCommand(s, id, cmd);
            assertEquals(cmd, reader.apply(s), id + ": installed command not persisted (missing case?)");
            // Each is a real binary archive (sanity: the recipe exists).
            assertEquals(true, InstallCatalog.archiveSpec(id).isPresent(), id + ": no archiveSpec");
        });
        // lemminx: Editora's own copy needs no setting — blank finds it, so Reset no longer disconnects it (XML A9);
        // nor does the Java lemminx it falls back to where the native one cannot run: blank keeps it, and
        // a stored jar list would outlive a bundle update. Another Java lemminx is the user's own.
        Settings xml = new Settings();
        xml.setXmlLspCommand("/old/path/lemminx-linux-x86_64");
        InstallCoordinator.applyServerCommand(xml, "xml", "/home/u/.editora/plugins/lsp/xml/lemminx");
        assertEquals("", xml.getXmlLspCommand());
        String java = "java -cp \"/home/u/.editora/plugins/lsp/maven/*\" org.eclipse.lemminx.XMLServerLauncher";
        InstallCoordinator.applyServerCommand(xml, "xml", java);
        assertEquals("", xml.getXmlLspCommand());
        String plain = "java -cp \"/home/u/.editora/plugins/lsp/maven/org.eclipse.lemminx-0.30.1.jar"
                + System.getProperty("path.separator")
                + "/home/u/.editora/plugins/lsp/maven/gson-2.10.1.jar\" org.eclipse.lemminx.XMLServerLauncher";
        InstallCoordinator.applyServerCommand(xml, "xml", plain);
        assertEquals("", xml.getXmlLspCommand());
        String users = "java -cp \"/opt/lemminx/*\" org.eclipse.lemminx.XMLServerLauncher";
        InstallCoordinator.applyServerCommand(xml, "xml", users);
        assertEquals(users, xml.getXmlLspCommand());
        // The pom server's own bundle needs no setting either: blank runs it, so Reset keeps it.
        Settings pom = new Settings();
        InstallCoordinator.applyServerCommand(pom, "maven-pom", java);
        assertEquals("", pom.getMavenPomLspCommand());
        String elsewhere = "java -cp \"/opt/lemminx-maven/*\" org.eclipse.lemminx.XMLServerLauncher";
        InstallCoordinator.applyServerCommand(pom, "maven-pom", elsewhere);
        assertEquals(elsewhere, pom.getMavenPomLspCommand());
        // JetBrains' Kotlin LSP is a pinned distribution, not an archive recipe: its launcher persists the same way.
        Settings s = new Settings();
        InstallCoordinator.applyServerCommand(s, "kotlin", "/cfg/plugins/lsp/kotlin/bin/intellij-server --stdio");
        assertEquals("/cfg/plugins/lsp/kotlin/bin/intellij-server --stdio", s.getKotlinLspCommand());
    }

    /**
     * Replacing the pom server's bundle stops XML too while XML runs the bundle's Java lemminx (the fallback where the
     * native build cannot run): it kept running deleted jars, or started from a half-swapped folder.
     */
    @Test
    void thePomBundleUpdateStopsXmlWhenXmlRunsOnTheBundle(@org.junit.jupiter.api.io.TempDir Path config)
            throws IOException {
        Path maven = Files.createDirectories(config.resolve(InstallCatalog.LEMMINX_MAVEN_DIR));
        for (String artifact : XmlServerInstall.PLAIN_LEMMINX_ARTIFACTS) {
            Files.writeString(
                    maven.resolve(artifact + "-"
                            + (artifact.equals("jsoup") ? InstallCatalog.JSOUP_VERSION : "1.0")
                            + ".jar"),
                    "");
        }
        Files.writeString(maven.resolve("lemminx-maven-0.12.0.jar"), "");
        String step = InstallCatalog.LEMMINX_MAVEN_STEP;

        assertEquals(List.of("maven-pom"), InstallCoordinator.serversReplacedBy(step, "", config));

        Path xml = Files.createDirectories(config.resolve("plugins/lsp/xml"));
        Files.writeString(xml.resolve("java-fallback.txt"), "GLIBC_2.34 not found");
        assertEquals(List.of("maven-pom", "xml"), InstallCoordinator.serversReplacedBy(step, "", config));
        assertEquals(
                List.of("maven-pom"),
                InstallCoordinator.serversReplacedBy(step, "/usr/bin/lemminx", config),
                "the user's own XML server runs nothing of the bundle");
        assertEquals(List.of("java"), InstallCoordinator.serversReplacedBy("jdtls", "", config));
    }

    /**
     * The installer's stored command is a command line, so the binary path must be quoted when the config dir
     * has a space in it ({@code C:\Users\Jane Doe\.editora}). Stored bare, the registry split it at the space
     * and the server that had just been installed was reported missing.
     */
    @Test
    void anInstalledBinaryUnderAPathWithASpaceIsStillOneArgumentToTheServerRegistry() {
        Path binary = Path.of("/Users/Jane Doe/.editora/plugins/lsp/terraform/terraform-ls");
        Settings s = new Settings();

        InstallCoordinator.applyServerCommand(s, "terraform", InstallCatalog.binaryCommand(binary, " serve"));

        assertEquals(
                List.of(binary.toString(), "serve"),
                LspServerRegistry.commandFor("terraform", Map.of("terraform", s.getTerraformLspCommand())));
    }
}
