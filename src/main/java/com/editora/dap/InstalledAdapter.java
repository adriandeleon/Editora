package com.editora.dap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * Where a debug adapter Editora can install is found, as CodeLLDB's is: a configured path (the file itself, or a folder
 * holding it), else Editora's own install ({@code <config>/plugins/dap/<folder>}, then {@code ~/.editora} and
 * {@code ~/.editora-dev}), else a VS Code extension that ships it (the newest), else — for a program — the PATH, which
 * {@link DapManager#locateExternal} looks at.
 *
 * @param folder the folder under {@code plugins/dap} Editora's installer unpacks it into
 * @param file the file's name ({@code netcoredbg}; {@code phpDebug.js}); a program gets {@code .exe} on Windows
 * @param program whether it is a program (rather than a script something else runs)
 * @param inFolder where the file sits in an install or a configured folder, first match wins
 * @param extensionPrefixes the VS Code extension folders that ship it ({@code xdebug.php-debug-})
 * @param inExtension where it sits in such an extension
 */
public record InstalledAdapter(
        String folder,
        String file,
        boolean program,
        List<String> inFolder,
        List<String> extensionPrefixes,
        List<String> inExtension) {

    public InstalledAdapter {
        inFolder = List.copyOf(inFolder);
        extensionPrefixes = List.copyOf(extensionPrefixes);
        inExtension = List.copyOf(inExtension);
    }

    /**
     * netcoredbg (Samsung, MIT): its release archive holds {@code netcoredbg/netcoredbg}; the free C# extension for
     * VS Code-compatible editors ({@code muhammad-sammy.csharp}) ships it in {@code .debugger/netcoredbg}.
     */
    public static final InstalledAdapter NETCOREDBG = new InstalledAdapter(
            "csharp",
            "netcoredbg",
            true,
            List.of("netcoredbg/netcoredbg", "netcoredbg"),
            List.of("muhammad-sammy.csharp-"),
            List.of(".debugger/netcoredbg/netcoredbg", ".debugger/netcoredbg"));

    /**
     * vscode-php-debug (Xdebug's adapter, MIT): {@code out/phpDebug.js} in its {@code .vsix}'s {@code extension} folder,
     * run on Node.js; VS Code's extension is {@code xdebug.php-debug}.
     */
    public static final InstalledAdapter PHP_DEBUG = new InstalledAdapter(
            "php",
            "phpDebug.js",
            false,
            List.of("extension/out/phpDebug.js", "out/phpDebug.js", "phpDebug.js"),
            List.of("xdebug.php-debug-"),
            List.of("out/phpDebug.js"));

    /**
     * vscode-bash-debug (rogalmic, MIT): {@code out/bashDebug.js} in its {@code .vsix}'s {@code extension} folder, run on
     * Node.js, with the {@code bashdb} it ships beside it ({@code bashdb_dir}); VS Code's extension is {@code
     * rogalmic.bash-debug}.
     */
    public static final InstalledAdapter BASH_DEBUG = new InstalledAdapter(
            "bash",
            "bashDebug.js",
            false,
            List.of("extension/out/bashDebug.js", "out/bashDebug.js", "bashDebug.js"),
            List.of("rogalmic.bash-debug-"),
            List.of("out/bashDebug.js"));

    /**
     * local-lua-debugger (tomblind, MIT): {@code extension/debugAdapter.js} in its {@code .vsix}'s {@code extension}
     * folder, run on Node.js, with the {@code debugger/lldebugger.lua} the script loads beside it; VS Code's extension
     * is {@code tomblind.local-lua-debugger-vscode}.
     */
    public static final InstalledAdapter LUA_DEBUG = new InstalledAdapter(
            "lua",
            "debugAdapter.js",
            false,
            List.of("extension/extension/debugAdapter.js", "extension/debugAdapter.js", "debugAdapter.js"),
            List.of("tomblind.local-lua-debugger-vscode-"),
            List.of("extension/debugAdapter.js"));

    /**
     * vscode-firefox-debug (firefox-devtools, MIT): {@code dist/adapter.bundle.js} in its {@code .vsix}'s {@code
     * extension} folder, run on Node.js; VS Code's extension is {@code firefox-devtools.vscode-firefox-debug}.
     */
    public static final InstalledAdapter FIREFOX_DEBUG = new InstalledAdapter(
            "firefox",
            "adapter.bundle.js",
            false,
            List.of("extension/dist/adapter.bundle.js", "dist/adapter.bundle.js", "adapter.bundle.js"),
            List.of("firefox-devtools.vscode-firefox-debug-"),
            List.of("dist/adapter.bundle.js"));

    /**
     * PowerShell Editor Services (Microsoft, MIT): {@code PowerShellEditorServices/Start-EditorServices.ps1} in its
     * release zip, run on {@code pwsh}; VS Code's extension is {@code ms-vscode.powershell}, with it in {@code modules}.
     */
    public static final InstalledAdapter POWERSHELL = new InstalledAdapter(
            "powershell",
            PowerShellLaunch.START_SCRIPT,
            false,
            List.of("PowerShellEditorServices/" + PowerShellLaunch.START_SCRIPT, PowerShellLaunch.START_SCRIPT),
            List.of("ms-vscode.powershell-"),
            List.of("modules/PowerShellEditorServices/" + PowerShellLaunch.START_SCRIPT));

    /**
     * ElixirLS (elixir-lsp, Apache-2.0): its release zip's {@code debug_adapter.sh} ({@code .bat} on Windows), a script
     * that runs ElixirLS's debug adapter on the installed Elixir; the language server's {@code language_server.sh} sits
     * beside it. VS Code's extension is {@code jakebecker.elixir-ls}, with the release in {@code elixir-ls-release}.
     */
    public static final InstalledAdapter ELIXIR_LS = new InstalledAdapter(
            "elixir",
            ElixirLaunch.adapterFile(),
            false,
            List.of(ElixirLaunch.adapterFile()),
            List.of("jakebecker.elixir-ls-"),
            List.of("elixir-ls-release/" + ElixirLaunch.adapterFile()));

    /** Where the installer puts it, by this launch's config folder first. Pure construction. */
    List<Path> roots(Path home) {
        List<Path> roots = new ArrayList<>();
        Path configDir = DebugAdapterLocator.editoraConfigDir();
        if (configDir != null) {
            roots.add(configDir.resolve("plugins").resolve("dap").resolve(folder));
        }
        roots.add(home.resolve(".editora").resolve("plugins").resolve("dap").resolve(folder));
        roots.add(home.resolve(".editora-dev").resolve("plugins").resolve("dap").resolve(folder));
        return roots;
    }

    /**
     * The adapter's file: {@code configured} when not blank (the file, or a folder holding it), else Editora's install,
     * else a VS Code extension's. Empty when none — the caller may still look on the PATH. Blocking: it lists folders.
     */
    public Optional<Path> locate(@Nullable String configured, Path home) {
        boolean windows = Os.isWindows();
        if (configured != null && !configured.isBlank()) {
            Path p;
            try {
                p = Path.of(configured.strip());
            } catch (InvalidPathException e) {
                return Optional.empty();
            }
            if (Files.isRegularFile(p)) {
                return Optional.of(p);
            }
            return Files.isDirectory(p) ? in(p, inFolder, windows) : Optional.empty();
        }
        for (Path root : roots(home)) {
            Optional<Path> found = in(root, inFolder, windows);
            if (found.isPresent()) {
                return found;
            }
        }
        List<String> extensions = new ArrayList<>();
        for (Path dir : List.of(
                home.resolve(".vscode").resolve("extensions"),
                home.resolve(".vscode-server").resolve("extensions"),
                home.resolve(".vscode-oss").resolve("extensions"),
                home.resolve(".cursor").resolve("extensions"))) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(d -> extensionPrefixes.stream()
                                .anyMatch(x -> d.getFileName().toString().startsWith(x)))
                        .filter(d -> in(d, inExtension, windows).isPresent())
                        .forEach(d -> extensions.add(d.toString()));
            } catch (IOException | RuntimeException ignored) {
                // unreadable — skip
            }
        }
        String newest = DebugAdapterLocator.newestByPathVersion(extensions);
        return newest == null ? Optional.empty() : in(Path.of(newest), inExtension, windows);
    }

    /** The file at the first of {@code relative} under {@code dir} that is there (a program gets {@code .exe} on Windows). */
    private Optional<Path> in(Path dir, List<String> relative, boolean windows) {
        for (String rel : relative) {
            Path p = dir.resolve(rel + (program && windows ? ".exe" : ""));
            if (Files.isRegularFile(p)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }
}
