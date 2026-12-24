# Architecture decision records

Short records of the non-obvious choices in Editora — the ones where the "why" isn't visible in
the code and a future contributor (or your future self) would otherwise re-litigate them.

Format is lightweight: **Status / Context / Decision / Consequences**. A record is a snapshot of
the reasoning at the time; if a decision is later reversed, add a new record that supersedes it
rather than rewriting history.

| # | Decision | Status |
| --- | --- | --- |
| [0001](0001-richtextfx-fork.md) | Fork RichTextFX for multiple cursors, vendor it in `m2-repo/` | Accepted |
| [0002](0002-native-cli-git.md) | Native-CLI git (shell out), not JGit | Accepted |
| [0003](0003-toml-settings-json-session.md) | TOML for settings, JSON for session + stores | Superseded by 0011 |
| [0004](0004-textmate-grammars.md) | TextMate grammars via tm4e, not a hand-written highlighter | Accepted |
| [0005](0005-in-scene-overlays.md) | In-scene overlays (`OverlayHost`), not `javafx.stage.Popup` | Accepted |
| [0006](0006-headless-awt-guard.md) | Force `java.awt.headless=true` before anything else | Accepted |
| [0007](0007-multi-window-shared-config.md) | One window per project + a `SharedConfig`/`ConfigManager` split | Accepted |
| [0008](0008-feature-coordinators.md) | Decompose `MainController` into feature coordinators | Accepted (ongoing) |
| [0009](0009-plugins-no-modulelayer.md) | Plugins via a child `URLClassLoader`, no `ModuleLayer` | Accepted |
| [0010](0010-builtin-headless-test-platform.md) | JavaFX 26 built-in Headless test platform, drop self-built Monocle | Accepted |
| [0011](0011-json-settings.md) | JSON for global and project settings | Accepted |
| [0012](0012-settings-sync-git-transport.md) | Settings sync: Git carries the data, Editora merges it | Accepted |
| [0013](0013-remote-execution-over-ssh-exec.md) | Remote development: tools run on the host over SSH exec channels | Accepted (terminal clause superseded by 0014) |
| [0014](0014-integrated-terminal.md) | Integrated terminal: Termina's emulator, a PTY only for terminal channels | Accepted (in progress) |
| [0015](0015-ai-keys-in-the-os-keychain.md) | AI API keys in the operating system's keychain (JNA), an encrypted file as fallback | Accepted |
| [0016](0016-deployments.md) | Deployments: a local project copied to a host and run there, chosen per run configuration | Accepted |
| [0017](0017-encrypted-files.md) | Encrypted files: the gpg CLI, encryption as a property of the file, sensitive buffers | Accepted |
| [0018](0018-jvm-debug-adapter.md) | Editora's own in-process JDI debug adapter for JVM languages java-debug cannot map (Groovy first) | Accepted |
| [0019](0019-vim-mode.md) | Vim mode: a native engine in front of the keymap, Neovim as the cached test oracle | Accepted |
| [0020](0020-live-collaboration.md) | Live collaboration: a host that orders every edit, operational transformation, no server of ours | Accepted |
| [0021](0021-claude-code-cli-agent.md) | The Claude Code CLI as an AI Agent client: drive the program, let it run the loop | Accepted |
| [0022](0022-maven-cache-with-a-fallback.md) | CI's Maven cache: `actions/cache` with a fallback key, saved only on master | Accepted |
| [0023](0023-ade-window-profile.md) | The ADE: a second window profile over shared sessions and per-folder services (supersedes "no second shell" in [agent-harness-plan.md](../agent-harness-plan.md), narrowly) | Accepted (in progress on `feat/ade`) |
| [0024](0024-maven-central-mirror-fallback.md) | CI falls back to Google's mirror of Maven Central when Central refuses a download | Accepted |
| [0025](0025-native-tray-icon.md) | The ADE's tray icon: each OS's own tray through FFM, AWT kept headless | Accepted |

## Writing a new one

Copy the format of an existing record, take the next number, and add a row above. Keep it to the
reasoning — the *what* belongs in the code and the other [docs](../README.md); the ADR captures
the *why* and the alternatives considered.
