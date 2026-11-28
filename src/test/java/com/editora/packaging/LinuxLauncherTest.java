package com.editora.packaging;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Linux command bin/editora (packaging/linux/editora-launcher.sh): it caps glibc's malloc arenas at two before
 * the JVM starts, which cut a big project's resident memory by about a seventh and which jpackage's launcher cannot
 * do, and every Linux way of starting Editora goes through it.
 */
class LinuxLauncherTest {

    private static final Path LAUNCHER = Path.of("packaging/linux/editora-launcher.sh");

    @TempDir
    Path dir;

    /** Runs bin/editora, reached through a symlink as /usr/bin/editora is, with a stand-in bin/Editora beside it. */
    private List<String> run(String arenaMax, String... args) throws Exception {
        Path bin = Files.createDirectories(dir.resolve("opt/editora/bin"));
        Path editora = bin.resolve("editora");
        Files.copy(LAUNCHER, editora);
        Path app = Files.writeString(
                bin.resolve("Editora"),
                "#!/bin/sh\nprintf 'arenas=%s\\n' \"${MALLOC_ARENA_MAX-unset}\"\nfor a in \"$@\"; do printf 'arg=%s\\n' \"$a\"; done\n");
        for (Path p : List.of(editora, app)) {
            Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        Path link = Files.createDirectories(dir.resolve("usr/bin")).resolve("editora");
        Files.deleteIfExists(link);
        Files.createSymbolicLink(link, editora);
        List<String> command = new ArrayList<>(List.of(link.toString()));
        command.addAll(List.of(args));
        ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true);
        pb.environment().remove("MALLOC_ARENA_MAX");
        if (arenaMax != null) {
            pb.environment().put("MALLOC_ARENA_MAX", arenaMax);
        }
        Process p = pb.start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(30, TimeUnit.SECONDS));
        assertEquals(0, p.exitValue(), out);
        return out.lines().toList();
    }

    // Linux only: the script ships only in the Linux packages. On the macOS runner the variable did not reach the
    // stand-in, so a run there says nothing about the platform the script is for.
    @Test
    @EnabledOnOs(OS.LINUX)
    void itCapsTheArenasAndPassesEveryArgumentOn() throws Exception {
        assertEquals(List.of("arenas=2", "arg=a file.txt", "arg=--expert"), run(null, "a file.txt", "--expert"));
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    void aValueOfTheUsersOwnWins() throws Exception {
        assertEquals(List.of("arenas=8"), run("8"));
    }

    /** The .deb's menu entries start bin/editora where postinst and postrm put the app. */
    @Test
    void theMenuEntryStartsTheLauncherWhereThePackagesInstall() throws Exception {
        Matcher appDir =
                Pattern.compile("(?m)^app_dir=(\\S+)$").matcher(Files.readString(Path.of("packaging/linux/postrm")));
        assertTrue(appDir.find(), "postrm names the install directory");
        assertTrue(
                Files.readString(Path.of("packaging/linux/Editora.desktop"))
                        .contains("\nExec=" + appDir.group(1) + "/bin/editora %F\n"),
                "Exec starts " + appDir.group(1) + "/bin/editora");
    }

    /** The AppImage starts bin/Editora itself, so its AppRun sets the cap the same way. */
    @Test
    void theAppImageSetsTheCapToo() throws Exception {
        String script = Files.readString(Path.of("scripts/build-appimage.sh"));
        assertTrue(
                script.contains(": \"${MALLOC_ARENA_MAX:=2}\"\nexport MALLOC_ARENA_MAX\n"), "AppRun caps the arenas");
    }
}
