package com.editora.update;

import com.editora.base.Os;
import com.editora.update.InstallKind.Facts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How Editora was installed, told from where it runs and what owns it. */
class InstallKindTest {

    private static Facts facts(Os.Kind os, String appPath) {
        return new Facts(os, appPath, null, null, false, "/home/ana", false, false, false, false);
    }

    @Test
    void eachInstall() {
        assertEquals(
                InstallKind.MAC_APP,
                InstallKind.of(facts(Os.Kind.MAC, "/Applications/Editora.app/Contents/MacOS/Editora")));
        assertEquals(
                InstallKind.HOMEBREW,
                InstallKind.of(new Facts(
                        Os.Kind.MAC,
                        "/Applications/Editora.app/Contents/MacOS/Editora",
                        null,
                        null,
                        false,
                        "/Users/ana",
                        true,
                        false,
                        false,
                        false)));
        assertEquals(
                InstallKind.WINDOWS_MSI,
                InstallKind.of(facts(Os.Kind.WINDOWS, "C:\\Program Files\\Editora\\Editora.exe")));

        String opt = "/opt/editora/bin/Editora";
        assertEquals(InstallKind.TARBALL_SYSTEM, InstallKind.of(facts(Os.Kind.LINUX, opt)), "no package owns it");
        assertEquals(
                InstallKind.DEB,
                InstallKind.of(
                        new Facts(Os.Kind.LINUX, opt, null, null, false, "/home/ana", false, true, false, false)));
        assertEquals(
                InstallKind.APT_REPOSITORY,
                InstallKind.of(
                        new Facts(Os.Kind.LINUX, opt, null, null, false, "/home/ana", false, true, false, true)));
        assertEquals(
                InstallKind.RPM,
                InstallKind.of(
                        new Facts(Os.Kind.LINUX, opt, null, null, false, "/home/ana", false, false, true, false)));
        assertEquals(
                InstallKind.TARBALL_USER, InstallKind.of(facts(Os.Kind.LINUX, "/home/ana/.local/editora/bin/Editora")));
        assertEquals(InstallKind.UNKNOWN, InstallKind.of(facts(Os.Kind.LINUX, "/srv/apps/editora/bin/Editora")));
    }

    @Test
    void anAppImageAJarAndADevelopmentBuild() {
        assertEquals(
                InstallKind.APPIMAGE,
                InstallKind.of(new Facts(
                        Os.Kind.LINUX,
                        "/tmp/.mount_EditoXYZ/bin/Editora",
                        "/home/ana/Apps/Editora-0.30.2-linux-x64.AppImage",
                        null,
                        false,
                        "/home/ana",
                        false,
                        false,
                        false,
                        false)),
                "the AppImage's runtime names it, whatever the mount says");
        assertEquals(
                InstallKind.JAR,
                InstallKind.of(new Facts(
                        Os.Kind.LINUX,
                        null,
                        null,
                        "/home/ana/Editora-0.30.2-linux-x64.jar --dev",
                        false,
                        "/home/ana",
                        false,
                        false,
                        false,
                        false)));
        assertEquals(
                InstallKind.DEVELOPMENT,
                InstallKind.of(new Facts(
                        Os.Kind.LINUX,
                        null,
                        null,
                        "com.editora.Launcher",
                        true,
                        "/home/ana",
                        false,
                        false,
                        false,
                        false)));
        assertEquals(
                InstallKind.UNKNOWN,
                InstallKind.of(new Facts(
                        Os.Kind.LINUX,
                        null,
                        null,
                        "com.editora.Launcher",
                        false,
                        "/home/ana",
                        false,
                        false,
                        false,
                        false)));
    }
}
