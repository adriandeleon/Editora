package com.editora.update;

import com.editora.Os;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The command or the release file for each install, named as the release names its files. */
class UpdateStepsTest {

    private static final String RELEASE = "https://github.com/adriandeleon/Editora/releases/download/v0.31.0/";

    @Test
    void aPackageManagerIsGivenItsCommand() {
        UpdateSteps brew = UpdateSteps.of(InstallKind.HOMEBREW, "0.31.0", "aarch64", Os.Kind.MAC);
        assertEquals("brew upgrade --cask editora", brew.command());
        assertNull(brew.download(), "Homebrew fetches it");
        assertEquals("update.steps.homebrew", brew.explanation());
        assertEquals(
                "sudo apt update && sudo apt upgrade",
                UpdateSteps.of(InstallKind.APT_REPOSITORY, "0.31.0", "amd64", Os.Kind.LINUX)
                        .command());
    }

    @Test
    void aDownloadNamesTheFileForThisMachine() {
        UpdateSteps dmg = UpdateSteps.of(InstallKind.MAC_APP, "0.31.0", "aarch64", Os.Kind.MAC);
        assertEquals("Editora-0.31.0-macos-arm64.dmg", dmg.download());
        assertEquals(RELEASE + "Editora-0.31.0-macos-arm64.dmg", dmg.downloadUrl());
        assertNull(dmg.command());
        assertEquals(
                "Editora-0.31.0-macos-x64.dmg",
                UpdateSteps.of(InstallKind.MAC_APP, "0.31.0", "x86_64", Os.Kind.MAC)
                        .download());
        assertEquals(
                "Editora-0.31.0-windows-x64.msi",
                UpdateSteps.of(InstallKind.WINDOWS_MSI, "0.31.0", "amd64", Os.Kind.WINDOWS)
                        .download());

        UpdateSteps deb = UpdateSteps.of(InstallKind.DEB, "0.31.0", "amd64", Os.Kind.LINUX);
        assertEquals("Editora-0.31.0-linux-x64.deb", deb.download());
        assertEquals("sudo apt install ./Editora-0.31.0-linux-x64.deb", deb.command());
        assertEquals(
                "sudo dnf install ./Editora-0.31.0-linux-x64.rpm",
                UpdateSteps.of(InstallKind.RPM, "0.31.0", "amd64", Os.Kind.LINUX)
                        .command());
        assertEquals(
                "Editora-0.31.0-linux-x64.AppImage",
                UpdateSteps.of(InstallKind.APPIMAGE, "0.31.0", "amd64", Os.Kind.LINUX)
                        .download());

        UpdateSteps tarball = UpdateSteps.of(InstallKind.TARBALL_USER, "0.31.0", "aarch64", Os.Kind.LINUX);
        assertEquals("Editora-0.31.0-linux-arm64.tar.gz", tarball.download());
        assertEquals(
                "tar xzf Editora-0.31.0-linux-arm64.tar.gz && cd editora-arm64 && ./install.sh", tarball.command());
        assertEquals(
                "tar xzf Editora-0.31.0-linux-x64.tar.gz && cd editora-x64 && sudo ./install.sh",
                UpdateSteps.of(InstallKind.TARBALL_SYSTEM, "0.31.0", "amd64", Os.Kind.LINUX)
                        .command());

        assertEquals(
                "Editora-0.31.0-windows-x64.jar",
                UpdateSteps.of(InstallKind.JAR, "0.31.0", "amd64", Os.Kind.WINDOWS)
                        .download());
        assertEquals(
                "Editora-0.31.0-linux-arm64.jar",
                UpdateSteps.of(InstallKind.JAR, "0.31.0", "aarch64", Os.Kind.LINUX)
                        .download());
        assertNull(
                UpdateSteps.of(InstallKind.JAR, "0.31.0", "aarch64", Os.Kind.MAC)
                        .download(),
                "no jar for macOS");
    }

    @Test
    void whatCannotBeToldPointsAtTheReleasePage() {
        for (InstallKind kind : new InstallKind[] {InstallKind.DEVELOPMENT, InstallKind.UNKNOWN}) {
            UpdateSteps steps = UpdateSteps.of(kind, "0.31.0", "amd64", Os.Kind.LINUX);
            assertNull(steps.command());
            assertNull(steps.download());
        }
    }
}
