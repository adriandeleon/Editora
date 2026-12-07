# 0021 — The Claude Code CLI as an AI Agent client: drive the program, let it run the loop

**Status:** Accepted

## Context

People with a Claude plan (Pro, Max, a Team or Enterprise seat) wanted the AI Agent panel to use it, the way Claude
Code does in a terminal. Two things were already there: the `claude` row of `AcpAgentRegistry`, which needs Zed's
separately installed `claude-code-acp` adapter, and the Editora Agent (`harness`), which runs its own tool loop
against an OpenAI-compatible HTTP API. A plan's sign-in belongs to Claude Code: calling Anthropic's API with it, or
reading Claude Code's OAuth token from `~/.claude` or the keychain, is not something Editora may do.

## Decision

- **Editora starts the official `claude` program and speaks its stream-json** (`claude -p --input-format stream-json
  --output-format stream-json --verbose --include-partial-messages`), one long-lived process per chat. The CLI signs
  in by itself; Editora reads none of its credentials and starts it without any `ANTHROPIC_*` variable, so the
  plan, not an API key in the environment, pays (`ClaudeCli.scrub`).
- **The CLI owns the tool loop.** `claude -p` always runs its own agent loop; a "model calls only" mode would mean
  turning every tool off and parsing text. Its built-in tools stay, and Editora's tools join them as an MCP server
  (`--mcp-config`, the same `editora mcp` relay every ACP agent gets).
- **It is an ACP agent that runs in the editor** (`claudecli.ClaudeCodeAgent` over `InProcessAcpTransport`), so the
  panel, sessions, Chats list, permission card, change sets and agent layout are the ones every agent uses; the
  registry row is `claude-cli`, beside the adapter's `claude`, which is unchanged.
- **Editora answers the CLI's questions** (`--permission-prompt-tool stdio`, which the Agent SDK uses and `--help`
  does not list): `can_use_tool` becomes `session/request_permission`; "Allow for this chat" sends the CLI's own
  suggested rules with the destination rewritten to `session`, so nothing is written into the user's or the
  project's Claude settings.
- **A Local History copy before every file change**, through a PreToolUse hook registered at `initialize`
  (`hook_callback` for `Edit|MultiEdit|Write|NotebookEdit`). The hook runs where no permission is asked (Edit mode,
  the user's own allow rules), which a permission-time copy would miss. The copy goes through the coordinator's
  `recordBeforeWrite` and `AgentChangeSets.beforeAgentWrite`; a failed copy, an open buffer with unsaved text, the
  configuration folder, VCS metadata and a project's `.editora` folder refuse the change (the hook's `deny`).

## Consequences

- The CLI's file tools write the disk, not a buffer: no undoable buffer edit and no stale-write refusal, which the
  ACP `fs/write_text_file` path has. The Local History copy and the change set make each change reviewable and
  revertible; a command the CLI runs (Bash) can still change files without a copy.
- A resumed chat (`--resume`) is shown again from Editora's own copy of what the panel showed (`ClaudeTranscript`,
  owner-only, in the configuration folder), not from Claude Code's transcript files: those are the CLI's private,
  undocumented format, beside its sign-in. A chat started outside Editora is resumed with an empty transcript.
- The stream-json schema is the CLI's, not a published protocol. `ClaudeStream` reads only what the agent needs,
  ignores everything else, and is tested against sessions recorded from a real `claude -p`
  (`scripts/claude-cli-fixtures` records and sanitizes them); a new CLI version is checked with
  `ClaudeCodeAgentProbeTest`.
