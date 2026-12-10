package com.editora.update;

import java.util.Locale;

import com.editora.base.AppInfo;
import org.jspecify.annotations.Nullable;

/**
 * How to update an Editora installed as {@code kind} to {@code version}: the command its package manager takes, or
 * the release file to download and what to do with it. Editora never replaces files a package manager owns, and
 * runs nothing itself: the update panel shows these steps, and the command is the reader's to run. Pure.
 *
 * @param kind how this Editora was installed
 * @param command the command to run, or null when a download is the way
 * @param download the release file to download (its name), or null when the command is enough
 * @param downloadUrl where {@code download} is, or null
 * @param explanation the message key that says what to do ({@code update.steps.<kind>})
 */
public record UpdateSteps(
        InstallKind kind,
        @Nullable String command,
        @Nullable String download,
        @Nullable String downloadUrl,
        String explanation) {

    /** The steps for {@code kind}, to {@code version}, on {@code os} with a CPU of {@code arch} ({@code os.arch}). */
    public static UpdateSteps of(InstallKind kind, String version, String arch, com.editora.base.Os.Kind os) {
        String cpu = cpu(arch);
        String explanation = "update.steps." + kind.name().toLowerCase(Locale.ROOT);
        return switch (kind) {
            case HOMEBREW -> commandOnly(kind, "brew upgrade --cask editora", explanation);
            case APT_REPOSITORY ->
                commandOnly(kind, "sudo apt update && sudo apt install --only-upgrade editora", explanation);
            case MAC_APP -> file(kind, version, "Editora-" + version + "-macos-" + cpu + ".dmg", null, explanation);
            case WINDOWS_MSI -> file(kind, version, "Editora-" + version + "-windows-x64.msi", null, explanation);
            case DEB -> {
                String name = "Editora-" + version + "-linux-x64.deb";
                yield file(kind, version, name, "sudo apt install ./" + name, explanation);
            }
            case RPM -> {
                String name = "Editora-" + version + "-linux-x64.rpm";
                yield file(kind, version, name, "sudo dnf install ./" + name, explanation);
            }
            case APPIMAGE -> file(kind, version, "Editora-" + version + "-linux-x64.AppImage", null, explanation);
            case TARBALL_USER, TARBALL_SYSTEM -> {
                String name = "Editora-" + version + "-linux-" + cpu + ".tar.gz";
                String install = "tar xzf " + name + " && cd " + tarballFolder(arch) + " && "
                        + (kind == InstallKind.TARBALL_SYSTEM ? "sudo ./install.sh" : "./install.sh");
                yield file(kind, version, name, install, explanation);
            }
            case JAR ->
                os == com.editora.base.Os.Kind.MAC // no jar is built for macOS: the release page has the .dmg
                        ? new UpdateSteps(kind, null, null, null, explanation)
                        : file(
                                kind,
                                version,
                                "Editora-" + version + "-" + jarPlatform(cpu, os) + ".jar",
                                null,
                                explanation);
            case DEVELOPMENT, UNKNOWN -> new UpdateSteps(kind, null, null, null, explanation);
        };
    }

    private static UpdateSteps commandOnly(InstallKind kind, String command, String explanation) {
        return new UpdateSteps(kind, command, null, null, explanation);
    }

    private static UpdateSteps file(
            InstallKind kind, String version, String name, @Nullable String command, String explanation) {
        return new UpdateSteps(kind, command, name, assetUrl(version, name), explanation);
    }

    /** Where release {@code version}'s file {@code name} is downloaded from. */
    public static String assetUrl(String version, String name) {
        return "https://github.com/" + AppInfo.GITHUB_REPO + "/releases/download/v" + version + "/" + name;
    }

    /** The architecture in release file names: {@code x64} or {@code arm64}. */
    static String cpu(String arch) {
        String a = arch.toLowerCase(Locale.ROOT);
        return a.equals("aarch64") || a.equals("arm64") ? "arm64" : "x64";
    }

    /**
     * The tarball's top folder on a CPU of {@code arch}: {@code scripts/build-tarball.sh} names it
     * {@code editora-$(uname -m)}, so {@code editora-x86_64} or {@code editora-aarch64}, not the {@code x64} /
     * {@code arm64} of the archive's file name.
     */
    static String tarballFolder(String arch) {
        return "editora-" + (cpu(arch).equals("arm64") ? "aarch64" : "x86_64");
    }

    private static String jarPlatform(String cpu, com.editora.base.Os.Kind os) {
        return os == com.editora.base.Os.Kind.WINDOWS ? "windows-x64" : "linux-" + cpu;
    }
}
