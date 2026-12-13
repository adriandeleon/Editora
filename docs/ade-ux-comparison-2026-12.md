# Editora ADE — UX comparison with Claude Code Desktop, Codex, VS Code Copilot and JetBrains Air

As of 2026-12-08. Copy of the Claude Doc [Editora ADE — UX comparison](https://claude.ai/artifact/F1mXjmkgipj6PpVEAYBzkd), which compares four agent UIs with the [ADE plan](https://claude.ai/artifact/NagiBATgnntP9xw1ri1jRr). The Claude Doc is the living copy; this file is the snapshot for the `feat/ade` branch.

## Summary

The ADE plan holds up against all four products. No decision needs reversing. Sixteen smaller ideas are worth adding to M3–M6, most of them on code Editora already has.

- **The shape is right, with one warning.** VS Code added a separate Agents window over sessions shared with the editor (1.127, July 2026), which is the ADE's shape. JetBrains went the other way: it withdrew its standalone Air app in November 2026 and moved the agent workspace into the IDE. The ADE should keep its two safeguards: sessions shared with the IDE, and every file, line and hunk one click from the IDE's own views.
- **Biggest gaps:**
  - Attention triage: a needs-you group at the top, and a key for the next waiting session.
  - Diff scopes and Mark as reviewed in the Diff pane.
  - Ways back from a worktree: merge, cherry-pick, push, PR.
  - Moving a live session between the folder and a worktree.
  - Worktree cleanup with a snapshot before removal.
  - PR and failing-check banners that draft a fix instead of sending it.
- **Where Editora leads:** hunk-level Keep and Undo with Local History underneath, any ACP agent in one UI, the Editora Agent already speaking OpenRouter, and real IDE links rather than "open in external editor".
- **What to skip:** cloud runs, phone control, schedules, remote targets in v1, and an editable Files pane.

"OpenRouter in VS Code's Copilot view" is read as Copilot Chat in VS Code using OpenRouter as a bring-your-own-key model provider. JetBrains Air is confirmed from jetbrains.com: today it means Air in IDEs, Air Teams and related products, not the retired standalone app. Each product section ends with what it does better than our plan.

## Claude Code Desktop (Code tab)

Claude Code Desktop is closest to our plan, and it has gone further since the 2026-12-06 comparison: a configurable session rail, a plan box that turns into a recap, nested sessions that report back, and PR automation on the Changes card. Sources: the [desktop docs](https://code.claude.com/docs/en/desktop) (undated, read 2026-12-08) and the [Claude Desktop changelog](https://claude.com/docs/cowork/claude-desktop-changelog) (entries to v18.57950.0, 2026-12-08).

| Dimension | What it does |
| --- | --- |
| Session model | Many parallel sessions, each with its own folder and history. An environment picker under the prompt chooses Local, SSH, WSL or Cloud. A Worktree toggle there is off by default in the docs, with settings for location, branch prefix and `.worktreeinclude`. Sessions can Continue in cloud (as a summary) or turn on Remote Control for phone and web. Nested sessions appear under their parent and report back to it (v2.42304.0, 2026-10-15). Side chats (Cmd+;) read the main thread without writing to it. |
| Layout and panes | Sidebar filtered or grouped by status, project or environment, with sections, pins, unread toggle and archive. Panes: chat, diff, browser, terminal, files, plan, tasks and subagents. Panes drag, resize, pop out, and Terminal, Browser and side chat minimize to a live corner view. Split view shows two sessions, and the unfocused one is dimmed. A session rail holds cards for Environment, Context, Connectors, Outputs, Changes, Servers and Background tasks. Right-click chooses which cards show. |
| Transcript | Three views, cycled with Ctrl+O: Normal (tool calls collapsed to summaries), Thinking, and Verbose. Find searches the whole transcript. Permission requests, questions and suggested tasks show inline. Chapters and a table of contents exist in the app's tool surface but are not in the public docs (unverified). |
| Permissions | Five modes (Cmd+Shift+M): Manual, Accept edits, Plan, Auto (a classifier checks each action) and Bypass. The mode is remembered per folder, except Plan. Approval cards offer Allow once, Allow for this session, Always allow and Deny. Approvals can be answered from the OS notification (v5.11492.0, 2026-11-12). |
| Plan and tasks | A live plan box at the end of the transcript shows the plan while Claude works. When the turn ends it becomes a recap with next-step buttons. The Plan pane takes inline comments while a plan waits for approval (v1.40609.0, 2026-08-27). A Background tasks pane lists subagents, shells and workflows. |
| Diff review | Click the +N −M counts on the Changes card to open the diff, file by file. Hover a line and press + to comment. Enter adds each comment and Cmd+Enter sends them all. The `/code-review` card has Walk through in changes, Fix this one and Apply fixes. Rewind to here restores both files and conversation. No per-hunk Keep or Undo is described. |
| Attention | OS notification when a session finishes and you are not looking at it. A Needs-input marker in the sidebar survives restarts. Status dots beyond that marker are unverified. |
| PR and CI | The PR and its CI checks show on the Changes card. Its menu has Auto-fix (fixes failing checks and answers review comments) and Merge when ready, which uses GitHub auto-merge. It also reads GitLab MR and Gerrit change status (v4.23118.0, 2026-11-05). Auto-archive after merge warns about uncommitted worktree changes. |
| Keyboard | Cmd+/ lists every key. Cmd+N new session, Ctrl+Tab and Cmd+Shift+\[ \] switch sessions, Esc stops. Cmd+Shift+D diff, Cmd+Shift+B browser, Ctrl+\` terminal, Cmd+\\ closes a pane, Cmd+Shift+M/I/E open the mode, model and effort menus. Keys can be rebound since v18.35363.2 (2026-12-04). |
| Editor link | No IDE. Right-clicking any path offers Attach as context, Open in VS Code, Cursor or Zed, Show in Finder, and Copy path. The Files pane is a small editor with auto-save. |

**Better than our plan:** the configurable session rail; the plan box that becomes the recap, so tasks and wrap-up are one widget; Rewind to here; batch diff comments sent with one key; the code-review card that walks findings in the diff; minimized live panes; nested sessions and suggested-task cards (Start / Options / Start all / Do it here); auto-archive on merge.

## OpenAI Codex (ChatGPT desktop app, IDE extension, cloud)

Codex has the strongest worktree lifecycle and review pane of the four, and the best attention tools: an Activity view and a "next chat needing attention" key. The [Codex app](https://openai.com/index/introducing-the-codex-app/) launched on 2026-02-02 and became a Codex view inside the ChatGPT desktop app on 2026-07-09 ([What's new](https://learn.chatgpt.com/docs/whats-new.md)). It runs on macOS and Windows, with Linux in preview. The developers.openai.com/codex pages now redirect to learn.chatgpt.com, which is cited below (read 2026-12-08).

| Dimension | What it does |
| --- | --- |
| Session model | Many chats, grouped by project. The composer picks Local, Worktree or Cloud ([modes](https://learn.chatgpt.com/docs/environments/modes.md)). **Hand off** in the chat header moves a chat and its changes between Local and its worktree. Codex keeps the 15 newest worktrees, never deletes those of pinned or running chats, and snapshots a worktree before deleting it, with restore on reopen ([worktrees](https://learn.chatgpt.com/docs/environments/git-worktrees.md)). `/fork` copies a chat and `/side` opens a side chat. Subagents run in parallel threads and inherit the parent's permission mode. Cloud tasks keep running while the computer sleeps. Best-of-N attempts shipped in 2025; whether the current cloud UI still offers them is unverified. |
| Layout and panes | Sidebar of projects with pinned chats, Recents and per-project archive. Tabs and panes: review (⌃⇧G), file tree, file search, bottom panel, terminal drawer per chat scoped to its worktree, a browser you can comment on, and a summary pane for plans, sources and artifacts ([commands](https://learn.chatgpt.com/docs/reference/commands.md)). ⌘⇧B cycles workspace layouts. |
| Transcript | Subagent activity shows inline, and each subagent thread can be opened. A goal progress row above the composer has pause, resume, edit and clear ([long-running work](https://learn.chatgpt.com/docs/long-running-work.md)). A setting decides whether a mid-run message steers the run or waits. How tool calls fold is not documented (unverified). |
| Permissions | Three modes under the composer: Ask for approval, **Approve for me** (an AI reviewer decides, fails closed, `/approve` allows one retry) and Full access ([permission modes](https://learn.chatgpt.com/docs/permission-modes.md), [auto-review](https://learn.chatgpt.com/docs/sandboxing/auto-review.md)). An OS sandbox keeps network off by default and `.git`, `.codex` and `.aws` read-only. ⏎ approves and Esc declines an open request. |
| Plan and tasks | `/plan` toggles plan mode. `/goal` sets a lasting goal that doubles as the completion test. Codex can schedule its own later work. A checklist widget is not documented (unverified). |
| Diff review | Review pane scopes: Unstaged, Staged, Commit, Branch and **Last turn**. Stage or Revert for everything, per file and per hunk. + on a line adds a comment, sent with the next message. `/review` runs inline or in a detached chat. A file name opens in your editor, and ⌘-click opens the line ([code review](https://learn.chatgpt.com/docs/code-review.md)). |
| Attention | **Activity view** (⌘⌥U) lists unread, running and waiting chats with filters. **Next chat needing attention** is ⌘⌥A. Turn-complete alerts can be never, background only or always, with separate toggles for permissions and questions. A floating status figure shows Running, Needs input, Ready or Blocked ([notifications](https://learn.chatgpt.com/docs/notifications.md)). |
| PR and CI | A Code Review plugin shows a PR's summary, threads, checks and stacked PRs. A Changes tab has Mark as viewed. **Fix** on a failing check attaches the CI output to an unsent draft message. Submit review offers Comment, Approve or Request changes ([code review, app](https://learn.chatgpt.com/docs/code-review.md?surface=app)). `@codex review` on GitHub reads review rules from AGENTS.md ([GitHub](https://learn.chatgpt.com/docs/third-party/github.md)). GitLab MR review is a preview. |
| Keyboard | ⌘K or ⌘⇧P command menu, rebindable keys. ⌘1–9 jumps to a chat, ⌃Tab cycles. ⌘⇧A archive, ⌘⇧U mark unread, ⌘⌥P pin. ⌃⇧M model picker. ↑ recalls the last prompt. `codex://` deep links open a new chat with a prompt and path. |
| Editor link | The IDE extension (VS Code, Cursor, Windsurf; JetBrains through AI Chat) reads open files and the selection and shows a focused diff ([IDE](https://learn.chatgpt.com/docs/codex/ide.md)). `/ide-context` shares IDE context with the app; how it syncs is unverified. |

**Better than our plan:** Hand off between project folder and worktree; the worktree cap with snapshot-before-delete; the Last turn scope with hunk-level stage and revert; CI Fix as a draft rather than a sent message; the Activity view and next-needing-attention key; separate notification toggles for turn end, permissions and questions; an AI approval reviewer as a mode.

## VS Code Copilot: Chat view, Agents window and OpenRouter

VS Code is the nearest precedent for the ADE: since 1.127 (2026-07-01) it has a separate **Agents window** beside the editor window, and sessions run in an Agent Host that outlives either window ([Agents window](https://code.visualstudio.com/docs/agents/run/agents-window), [v1.127](https://code.visualstudio.com/updates/v1_127)). The current release is 1.149 (2026-12-02).

"OpenRouter in VS Code's Copilot view" is read here as Copilot Chat using OpenRouter as a bring-your-own-key model provider. OpenRouter is a built-in BYOK provider ([GitHub changelog, 2026-04-22](https://blog.github.com/changelog/2026-04-22-bring-your-own-language-model-key-in-vs-code-now-available/), [VS Code blog, 2026-06-18](https://code.visualstudio.com/blogs/2026/06/18/byok-vscode)). The other common meaning is an agent extension such as Kilo Code, Cline or Roo Code pointed at OpenRouter ([OpenRouter IDE extensions](https://openrouter.ai/apps/category/coding/ide-extension)). That one is not covered here.

| Dimension | What it does |
| --- | --- |
| Session model | VS Code separates the **harness** (Copilot, Claude, Codex, and the deprecated Local) from the **model** ([harnesses](https://code.visualstudio.com/docs/agents/run/agent-harnesses)). Copilot sessions run in the Agent Host and keep going after the editor window closes. A new session picks isolation (Branch or New Worktree with a base branch) and environment: This Computer, Dev Container, SSH, Dev Tunnel or Cloud. Open in Editor and Open in Agents Window move a session between the two windows. Nested sessions group children under a parent. `/btw` opens a side chat. Only Local sessions can hand off to another harness. |
| Layout and panes | The Agents window has a sidebar of sessions across all workspaces, grouped by workspace, with Pinned and Chats groups. Several sessions sit side by side in a grid or as tabs, and the terminal, tasks and browser follow the active one. A secondary sidebar holds Files, Changes, Search, Browser and Canvases, plus a per-session Terminal. 1.149 adds keyboard tiling (Ctrl+K arrows swap, Ctrl+K = equalizes, Ctrl+K Ctrl+M maximizes). An experimental **Inbox** groups sessions as needs attention, Working, Ready to merge, On hold and Done ([v1.146](https://code.visualstudio.com/updates/v1_146)). |
| Transcript | Tool calls fold into groups (`chat.agent.thinking.collapsedTools`). Failed calls open by themselves, and so do long-running terminal commands. Live progress can be compact, verbose or grouped, and 1.149 shows working time and output tokens. Password prompts from sudo, ssh or git become chat questions, and the answer is kept from the model ([v1.148](https://code.visualstudio.com/updates/v1_148)). |
| Permissions | A picker per harness: Copilot has Manual, Assisted and Allow all. Claude and Codex keep their own modes. The approval card has **Allow Once** and **Skip**, with a scope dropdown: Once, In this Session, Always Allow. Scopes are an exact command or a suggested prefix, a host, or a file or folder, where read does not imply edit ([approvals](https://code.visualstudio.com/docs/agents/run/approvals)). Terminal commands run sandboxed on macOS and Linux and only ask to leave the sandbox. Risky commands such as rm, curl and chmod always ask by default. |
| Plan and tasks | `/plan` ends in a Review Plan card: Implement Plan, Approve Plan Only, Implement with Autopilot, Reject, and Open Full Plan ([planning](https://code.visualstudio.com/docs/agents/run/planning)). A todo list has shown at the top of chat since 1.103; where it sits now is unverified. |
| Diff review | Keep and Undo per change, per file and for all files, with Up and Down navigation ([review edits](https://code.visualstudio.com/docs/agents/run/review-code-edits)). The Agents window Changes view switches between Branch, Uncommitted, Session and Last Turn. It has Mark as Reviewed, a Commit button with a generated message, an Add Feedback gutter glyph, a base-branch choice and a Separate Test Files group (1.149). Checkpoints restore the files and drop later turns. |
| Attention | Notify on confirmation and on response, each off, unfocused-only or always. An app-icon badge counts sessions that need you. A status control in the title bar. Inbox auto-advance moves focus to the next waiting session after you answer one. A keep-awake setting holds off sleep while agents work. |
| PR and CI | Create PR (optionally as draft), then merge manually, auto-merge, or the experimental **Agent merge**, which handles review comments, failed checks and conflicts. Banners above the composer show PR state (Address Comments) and failing checks ("2 of 5 checks failed", Fix Checks, Reveal Checks). New Session from Pull Request. Line comments can be posted to the PR from the diff. |
| Keyboard | Ctrl+Alt+I opens chat, Ctrl+N starts a new session, Ctrl+Alt+B toggles Changes. Alt+Enter sends in the background and keeps focus in the composer. Ctrl+K chords tile sessions. |
| Editor link | The editor and the Agents window are two windows of one app over the same sessions, which is the ADE's own shape. Edits show as pending review in the editor with an overlay. |
| Models and OpenRouter | **Chat: Manage Language Models** opens a Language Models editor. Add Models → provider → name and key. It lists capability, context size, billing and visibility, with `@provider:` filters ([language models](https://code.visualstudio.com/docs/copilot/customization/language-models)). The picker has a Pinned section, hidden models, a reasoning submenu, and Auto. Only tool-calling models are offered for agents. BYOK models get no inline completion or embeddings, and on the Copilot harness they need an experimental setting ([model providers](https://code.visualstudio.com/docs/agents/customization/model-providers)). Usage is billed by the provider. |

**Better than our plan:** the Inbox grouping by lifecycle with auto-advance; the Changes scope switch with Mark as Reviewed and Commit in the ADE itself; PR and failing-check banners above the composer; the scope dropdown on approval cards with prefix rules; a plan card with distinct actions; secret prompts routed past the model; keyboard tiling of sessions; send in background; one model manager for every provider with capability filters.

## JetBrains Air

JetBrains Air is now a family of agent products inside JetBrains IDEs, web, CLI and mobile. The standalone Air app was the closest thing to our ADE, and JetBrains withdrew it in November 2026.

- **2026-03-09:** Air launched as a standalone macOS "agentic development environment" in public preview, built on parts of Fleet. It ran Codex, Claude Agent, Gemini CLI, Junie and ACP agents ([SD Times](https://sdtimes.com/ai/jetbrains-previews-air-an-agentic-development-environment/), [Techzine](https://www.techzine.eu/news/devops/139409/jetbrains-air-agentic-development-environment-in-preview/)).
- **2026-09-22:** Air relaunched as a set of products: Air in IDEs, Air Teams (cloud) and Air Governance ([InfoWorld](https://www.infoworld.com/article/4225681/jetbrains-unveils-jetbrains-air-for-agentic-software-development.html)). Air in IDEs ships bundled from IDE 2026.3, in early access ([Air in IDEs](https://www.jetbrains.com/air/ides/)).
- **November 2026:** the standalone app is "no longer available for download" ([JetBrains Air on X](https://x.com/getsome_air/status/2118699932534108267), seen only as a search snippet). The docs tell app users to move to Air in IDEs ([quick start](https://www.jetbrains.com/help/air/quick-start-with-air.html)).

Air runs Junie, Codex and Claude Code everywhere, and any ACP agent in the IDEs ([About Air](https://www.jetbrains.com/help/air/about-air.html), 2026-11-24). The table describes Air in IDEs as of 2026-12-08. JetBrains' blog returned 403, so the blog posts were checked only through press coverage.

| Dimension | What it does |
| --- | --- |
| Session model | Above the prompt: Local, New Local Worktree or Cloud ([start a session](https://www.jetbrains.com/help/air/air-in-ides-start-a-session.html)). Worktrees live under `~/.air/worktrees` with a per-project limit and auto-delete after N idle days. The session header shows the source project, base branch and worktree branch, and clicking the branch opens the worktree as a project. Cloud tasks commit and push after every turn, suspend after 75 minutes idle and archive after 24 hours ([cloud tasks](https://www.jetbrains.com/help/air/tasks.html)). Moving a session from local to cloud is promised, but the steps are not documented. |
| Layout and panes | No separate window. A session is an editor tab (Agent Session View) or a single tool window. An **Agent Sessions** tool window holds the session tree and Review in progress. Files open in a split, and editor tabs can be saved and restored per session ([settings](https://www.jetbrains.com/help/air/air-in-ides-settings.html)). The Air Teams web editor has a task list and Chat, Editor and Tools toggles (Files, Search, Changes, Comments, History, Terminal) ([Air Teams editor](https://www.jetbrains.com/help/air/air-teams-editor.html)). |
| Transcript | Each turn's steps fold under a "Worked for \<duration>" header. Thinking is hidden by default. ACP agents get a structured chat, while CLI agents such as Claude Code run in a terminal tab. Agent questions show as a form with numbered choices, a recommended option, Other and a note. A **prompt queue** has Send now, Edit, Merge with above, Pause after this and reorder ([interact](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html)). A cost banner after long idle compares continuing with starting fresh ([changelog 2026-12-06](https://www.jetbrains.com/help/air/changelog-2026-12-06.html)). |
| Permissions | The modes come from each agent (for example Read-only, Workspace access, Auto review, Full access), plus Plan and Goal toggles. The inline card lists the agent's options, with ↑ ↓ Enter and Esc, and since 2026-12-06 a preview of the file change. **Presets** save agent, model, effort and mode under a name ([key concepts](https://www.jetbrains.com/help/air/air-in-ides-key-concepts.html)). Admins can set policy per org, team or person. |
| Plan and tasks | Plan mode answers in the chat. You accept by switching mode and asking it to implement. No to-do pane is documented. The session tree can show sub-agents. |
| Diff review | A **Review Code** button in the session header opens IntelliJ's own diff, for local changes or a commit ([review](https://www.jetbrains.com/help/air/air-in-ides-review-changes.html)). **Code notes** collect from the gutter, then Finish & Attach Comments attaches them to the next prompt as one attachment per file, with Unattached, Attached and Pending states. Worktree results go back by **Cherry-pick** or **Push to remote**. Generate Commit Message runs in a hidden low-effort session that follows AGENTS.md. **Resolve with Agent** starts a session scoped to the conflicting files. Per-hunk accept or reject is not documented. |
| Attention | The session tree shows In Progress, Input Required, Unread and Draft, grouped by date, status, unread or project. Header counters show waiting, working and recently done. Sounds play only when you are not viewing that session. A setting keeps the machine awake. Phone push has four types: approval needed, input required, finished, failed ([mobile notifications](https://www.jetbrains.com/help/air/air-on-mobile-notifications.html)). |
| PR and CI | Create PR from a task branch, one per repository. A **Fix failed CI** automation classifies the failure as bug, flaky test or environment, and it refuses to disable tests or loosen assertions ([fix failed CI](https://www.jetbrains.com/help/air/fix-failed-ci-automatically.html)). CI status inside a task is not documented. |
| Keyboard | Double Ctrl opens a global prompt anywhere, which can target an existing session. ⌘F2 stops the agent, ⌘⏎ sends now. `@file:`, `@folder:` and `@commit:` mentions, and `$skill`. |
| Editor link | The tightest of the four. An IDE MCP server (`jetbrains_air_ide`) gives agents search, inspections, refactoring, build, run and debug through one `execute_tool` router ([extend capabilities](https://www.jetbrains.com/help/air/air-in-ides-extend-agent-capabilities.html)). A session on a project not open in its own window loses code search, inspections and debugging ([changelog 2026-11-15](https://www.jetbrains.com/help/air/changelog-2026-11-15.html)). That is the same gap our M2 closes. |

**Better than our plan:** code notes that attach to the next prompt; Cherry-pick or Push as the two ways back from a worktree; Resolve with Agent; the editable prompt queue; presets; sounds only for sessions out of view; a Fix-CI agent that will not weaken tests. **Warning for our plan:** JetBrains built a separate agent app and withdrew it within eight months for an in-IDE workspace that reuses the IDE's diff and inspections.

## Comparison: features × products × ADE plan

The ADE plan already matches the field on the basics: sessions sidebar, worktree per session, inline approvals, a diff pane with line comments, OS notifications. It is behind on attention triage, diff scopes, returning work from a worktree, and CI. It is ahead on links into a real IDE, on hunk-level Keep and Undo, and on running any ACP agent. "—" means the docs describe nothing; "IDE has it" means Editora's IDE agent panel has it today but the ADE plan does not name it.

| Feature | Claude Code Desktop | Codex | VS Code Copilot | JetBrains Air | Editora ADE plan |
| --- | --- | --- | --- | --- | --- |
| Agent window vs editor | Separate app, no IDE | ChatGPT app view plus IDE extension | Agents window beside the editor window, same app | In the IDE; standalone app withdrawn Nov 2026 | Separate window, same JVM as the IDE |
| Run targets | Local, SSH, WSL, Cloud | Local, Worktree, Cloud | Local, Dev Container, SSH, Tunnel, Cloud | Local, Worktree, Cloud | Local folder or worktree |
| Worktree default | Toggle, off | Picked per chat | Branch or New Worktree dropdown | Picked per session | On for Git projects |
| Move chat folder ↔ worktree | Continue in cloud only | **Hand off** both ways | — | — | Not named; IDE has Move Chat to Worktree |
| Worktree cleanup | Auto-archive on merge; deleted after \~30 days | Keep 15, snapshot before delete | — | Per-project cap, delete after N idle days | Offer removal on archive if nothing unmerged |
| Sidebar | By project, env or status; sections, pins, unread | Projects, pins, Recents | By workspace, Pinned; **Inbox** by lifecycle | Tree by status, project or unread; counters | By project; pin, archive, unread, status dots |
| Attention triage | Needs-input marker | **Activity view**, next-needing-you key | Inbox auto-advance, app badge | Header counters, sounds when out of view | Waiting count, dock badge, IDE status bar |
| Several sessions on screen | Split view (2) | One, plus tabs | Grid or tabs, keyboard tiling | Editor tabs | Split view (2) |
| Tool-call display | Normal, Thinking, Verbose (Ctrl+O) | — | Grouped; failures open | Folded under "Worked for" | One line with diff stats; IDE has Show Every Step |
| Approval card | Once, Session, Always, Deny | ⏎ or Esc; AI reviewer mode | Allow Once, Skip, scope dropdown, prefix rules | Agent's own options; file-change preview | Once, Always for session, Deny |
| Plan display | Plan box that becomes the recap; Plan pane comments | `/plan`, `/goal` progress row | Review Plan card with four actions | Plan in chat | Pinned task list, Plan pane, wrap-up card |
| Diff scopes | Session changes | Unstaged, Staged, Commit, Branch, Last turn | Branch, Uncommitted, Session, Last Turn | Local changes or a commit | Worktree vs base; IDE has a four-scope switch |
| Hunk actions | Accept per change in Manual mode | Stage or revert per hunk | Keep or Undo per change | — | Keep or Undo per hunk |
| Line comments to agent | + then Cmd+Enter sends all | + on line, sent with next message | Add Feedback glyph | Code notes, attached per file | Review comments in the Diff pane |
| Rewind | Rewind to here | — | Checkpoints | — | Not named; IDE has Revert Turn and Local History |
| Return work from worktree | PR, Merge when ready | Create branch, commit, PR | Commit button, Create PR, Agent merge | **Cherry-pick** or Push | PR pane (M6); IDE has Merge into branch |
| CI failures | Auto-fix | **Fix** drafts a message | Banner with Fix Checks | Fix-CI automation | Checks in M6; Auto-fix later |
| Side chat | Cmd+; | `/side` | `/btw` | — | — |
| Child sessions | Nested, report back | Subagent threads | Nested sessions | Sub-agents in tree | Side sessions, later |
| Prompt queue | — | Steer or queue setting | — | Editable queue | Not named; IDE queues prompts sent mid-turn |
| Model choice | Claude models, effort | OpenAI models | Any provider, **OpenRouter** BYOK, Auto | Presets of agent, model, effort, mode | Agent + model picker; Editora Agent already speaks OpenRouter |
| Session details | Configurable rail of cards | Summary pane | Secondary sidebar | Session header | — |
| Open in editor | External editors by path | External editor, ⌘-click line | Same app | Same IDE | IDE at file, line, hunk or symbol |
| Phone, cloud, schedules | All three | All three | Cloud | All three | Skipped (non-goal) |

## What to adopt

Sixteen items to adopt now, each placed in the milestone that already builds the part it touches. Most reuse code Editora has. Cost: S is under a day, M is one to three days.

### Adopt now

| Rank | Item | Taken from | Milestone | Cost |
| --- | --- | --- | --- | --- |
| 1 | **Needs-you group at the top of the sidebar**, then Working, Ready to merge, Done. "Ready to merge" = done with unmerged commits. | VS Code Inbox, Codex Activity view | M3 | S |
| 2 | **Next session needing you** key, and after you answer one, focus moves to the next waiting session | Codex ⌘⌥A, VS Code auto-advance | M5 | S |
| 3 | **Scope switch on the Diff pane:** Last turn, Since review, Uncommitted, Branch. Reuse `ReviewScopeBar`. Add Mark as reviewed per file. | Codex, VS Code | M4 | S |
| 4 | **Ways back from a worktree** on the session header: Merge into base, Cherry-pick, Push, Open PR. Reuse the IDE's Merge into \<branch>. | Air, Codex, VS Code | M4 (local), M6 (PR) | M |
| 5 | **Session header strip:** project, base branch → worktree branch, +N −M, Review button, PR state. Clicking the branch opens the worktree in the IDE. | Air header, Claude Code rail | M3 | S |
| 6 | **Approval card scope menu:** Once, This session, Always; for commands, a suggested prefix ("commands starting with `mvn`"). File-change preview on edit requests. ↑ ↓ Enter Esc on the card. | VS Code, Air | M3 | M |
| 7 | **Send all review comments with one key** from the Diff pane, attached per file. The IDE has Send Review Comments to Agent; expose it there. | Claude Code, Air code notes | M4 | S |
| 8 | **One end-of-transcript box:** the live plan while the agent works, the recap with at most two buttons when the turn ends. This replaces a pinned task list plus a separate wrap-up card. | Claude Code | M3 (box), M5 (recap buttons) | M |
| 9 | **Plan card actions** when a plan waits: Implement, Approve only, Reject, Open plan. Comments on the Plan pane go back to the agent. | VS Code, Claude Code | M4 | S |
| 10 | **Hand off** a live session between the project folder and a worktree, both ways. Reuse Move Chat to Worktree (#2110) and add the reverse. | Codex | M5 | M |
| 11 | **Worktree lifecycle:** a cap per project (default 15), never removing pinned or running sessions; snapshot (a ref) before removal, restore on reopen. | Codex, Air | M5 | M |
| 12 | **Rewind to here** on a user message: Revert Turn plus Local History, files only. | Claude Code, VS Code checkpoints | M4 | S |
| 13 | **Notification toggles** for turn end, approval and question, each off, when not viewing, or always. Sound only for sessions out of view. | Codex, VS Code, Air | M5 | S |
| 14 | **Keep the machine awake** while any session works | VS Code, Air | M5 | S |
| 15 | **PR and checks banner** above the composer. **Fix checks** drafts a message with the failing output and does not send it. | VS Code, Codex | M6 | M |
| 16 | **Keyboard:** Ctrl+1…9 jumps to a session, Alt+Enter sends and keeps focus in the composer, Ctrl+/ lists every key, Show Every Step toggles verbosity | Codex, VS Code, Claude Code | M3 | S |

### Adopt later

- **Side chat** that reads the session but never writes to it (Claude Code Cmd+;, Codex `/side`, VS Code `/btw`). It needs a forked, read-only harness context.
- **Child sessions that report back** (all four). The plan already lists side sessions as later.
- **Auto-fix and agent merge** for CI and review comments (Claude Code, VS Code, Air). Any Fix-CI agent must refuse to disable tests or loosen assertions, as Air's does.
- **More than two sessions on screen** with keyboard tiling (VS Code 1.149), once split view has had use.
- **AI approval reviewer** as a permission mode (Codex Approve for me, Claude Code Auto). It needs a classifier and a fail-closed rule.
- **Editable prompt queue:** reorder, merge, send now (Air). The IDE already queues prompts sent mid-turn.
- **Presets** of agent, model, effort and mode under one name (Air).
- **Model manager** that lists OpenRouter's catalog with capability and price filters (VS Code Language Models editor). The Editora Agent already calls OpenRouter.
- **Resolve with Agent** scoped to conflicting files (Air).
- **Password prompts routed to the user**, never to the model (VS Code 1.148).
- **Configurable session rail** of cards (Claude Code), if the header strip proves too small.

### Skip

- **Cloud runs, phone remote control, scheduled automations.** They need hosted infrastructure; the plan lists them as non-goals.
- **SSH, WSL and container targets for ADE sessions in v1.** They need project services on the remote side. Revisit after M2 proves windowless local services.
- **An editable Files pane** (Claude Code). Real editing opens the IDE; that is the point of linking the two.
- **Best-of-N attempts** (Codex). The current UI could not be verified, and several sessions on worktrees already give the same result by hand.
- **Floating status figure, Caps Lock LED** (Codex, Air). Novelty; the badge and status bar count cover it.
- **A single `execute_tool` MCP router** (Air). Not a UX choice, and Editora's MCP tools already work.

## Proposed changes to the ADE plan

No decision needs reversing. Two need a sharper rule, and one new decision is proposed. Applied on 2026-12-08 to the [ADE plan doc](https://claude.ai/artifact/NagiBATgnntP9xw1ri1jRr) and [ade-plan.md](ade-plan.md) (PR #2186).

**Decisions**

1. **Decision 1 (reopen "no second shell").** Keep yes, and add the JetBrains lesson to the rationale. JetBrains withdrew its standalone Air app for an in-IDE workspace, while VS Code added a separate Agents window over shared sessions. The ADE takes VS Code's shape, so the plan should keep the two things that made VS Code's work: sessions shared with the IDE, and the IDE's own diff and inspections one click away. Add an M3 exit check: two weeks of dogfooding, then compare with the IDE's agent layout before M4 starts.
2. **Decision 3 (worktree by default).** Keep the default, but make it a visible choice in the composer (Project folder or New worktree, plus base branch), remembered per project. No other product forces worktrees, and Claude Code turns them off by default. Hand off (adopt item 10) makes the first choice cheap to change.
3. **Decision 5 (edits with no IDE window).** Keep "straight to disk with Local History". Air shows the risk on the other side: its sessions on projects with no window lose code search, inspections and debugging. M2's exit should also require diagnostics after an edit with no IDE window open, which it already lists.
4. **Decision 7 (shared catalog).** Keep. VS Code's Open in Editor and Open in Agents Window over one session list confirm it.
5. **New decision: lifecycle groups in the sidebar.** Keep the status enum (IDLE, WORKING, NEEDS\_YOU, DONE, FAILED) and derive "Ready to merge" from DONE plus unmerged commits. Recommended: group the sidebar by these when sorted by status, grouped by project otherwise.

**Design and milestones**

- **ADE window design:** replace "the agent's plan shows as a pinned task list" plus the wrap-up card with one end-of-transcript box (adopt item 8). Add the session header strip (item 5) and the scope menu on approval cards (item 6).
- **Sessions data:** SessionRecord gains `worktreeSnapshot` (the ref saved when a worktree is removed, item 11) and `reviewedFiles` for Mark as reviewed (item 3).
- **M3** adds items 1, 5, 6, 8 (box only) and 16.
- **M4** adds items 3, 4 (local ways back), 7, 9 and 12.
- **M5** adds items 2, 8 (recap buttons), 10, 11, 13 and 14.
- **M6** adds items 4 (PR) and 15, and auto-archive when a session's PR merges.
- **"What we take from Claude Code Desktop":** rename it "What we take from other agent UIs" and link this comparison.

## Sources and limits

All pages were read on 2026-12-08 through web fetches; no product was installed and driven. Dates are the page's own date where it has one. Docs pages without a date are marked "undated".

**Could not be verified:** Claude Code's chapters and table of contents, and sidebar status dots beyond the needs-input marker. How Codex folds tool calls, its approval card's buttons, its checklist widget, its current Best-of-N UI and how `/ide-context` syncs. Where VS Code's todo list sits now. JetBrains Air's per-hunk accept or reject, local-to-cloud handoff steps, the Goal toggle, CI status in tasks, and the X post announcing the app's withdrawal (search snippet only). JetBrains' blog returned 403, so its two launch posts were checked through press coverage.

| Product | Source | Date |
| --- | --- | --- |
| Claude Code Desktop | [Desktop docs](https://code.claude.com/docs/en/desktop) | undated |
| Claude Code Desktop | [Claude Desktop changelog](https://claude.com/docs/cowork/claude-desktop-changelog) | 2026-06-05 to 2026-12-08 |
| Claude Code Desktop | [Permission modes](https://code.claude.com/docs/en/permission-modes) | undated |
| Claude Code Desktop | [Redesign for parallel agents](https://claude.com/blog/claude-code-desktop-redesign) | 2026-04-14 |
| Claude Code Desktop | [Preview, review and merge](https://claude.com/blog/preview-review-and-merge-with-claude-code) | 2026-02-20 |
| Codex | [Introducing the Codex app](https://openai.com/index/introducing-the-codex-app/) | 2026-02-02 |
| Codex | [Codex for (almost) everything](https://openai.com/index/codex-for-almost-everything/) | 2026-04-16 |
| Codex | [What's new](https://learn.chatgpt.com/docs/whats-new.md) | to 2026-11-17 |
| Codex | [Environment modes](https://learn.chatgpt.com/docs/environments/modes.md), [Worktrees](https://learn.chatgpt.com/docs/environments/git-worktrees.md) | undated |
| Codex | [Code review](https://learn.chatgpt.com/docs/code-review.md), [Code review in the app](https://learn.chatgpt.com/docs/code-review.md?surface=app) | undated |
| Codex | [Permission modes](https://learn.chatgpt.com/docs/permission-modes.md), [Auto-review](https://learn.chatgpt.com/docs/sandboxing/auto-review.md) | undated |
| Codex | [Notifications](https://learn.chatgpt.com/docs/notifications.md), [Commands](https://learn.chatgpt.com/docs/reference/commands.md) | undated |
| Codex | [Long-running work](https://learn.chatgpt.com/docs/long-running-work.md), [Subagents](https://learn.chatgpt.com/docs/agent-configuration/subagents.md) | undated |
| Codex | [IDE extension](https://learn.chatgpt.com/docs/codex/ide.md), [GitHub review](https://learn.chatgpt.com/docs/third-party/github.md) | undated |
| VS Code | [Release 1.149](https://code.visualstudio.com/updates/v1_149) | 2026-12-02 |
| VS Code | [Release 1.148](https://code.visualstudio.com/updates/v1_148), [1.146](https://code.visualstudio.com/updates/v1_146) | 2026-11-25, 2026-11-11 |
| VS Code | [Release 1.127](https://code.visualstudio.com/updates/v1_127), [1.109](https://code.visualstudio.com/updates/v1_109) | 2026-07-01, 2026-02-04 |
| VS Code | [Agents window](https://code.visualstudio.com/docs/agents/run/agents-window), [Manage sessions](https://code.visualstudio.com/docs/agents/run/sessions/manage-sessions) | 2026-12-02 |
| VS Code | [Agent harnesses](https://code.visualstudio.com/docs/agents/run/agent-harnesses), [Approvals](https://code.visualstudio.com/docs/agents/run/approvals) | 2026-12-02 |
| VS Code | [Review code edits](https://code.visualstudio.com/docs/agents/run/review-code-edits), [Planning](https://code.visualstudio.com/docs/agents/run/planning) | 2026-12-02 |
| VS Code | [Language models](https://code.visualstudio.com/docs/copilot/customization/language-models), [Model providers](https://code.visualstudio.com/docs/agents/customization/model-providers) | 2026-12-02 |
| VS Code | [AI settings reference](https://code.visualstudio.com/docs/agents/reference/ai-settings) | undated |
| VS Code + OpenRouter | [BYOK in VS Code (GitHub changelog)](https://blog.github.com/changelog/2026-04-22-bring-your-own-language-model-key-in-vs-code-now-available/) | 2026-04-22 |
| VS Code + OpenRouter | [Use your own key in VS Code (blog)](https://code.visualstudio.com/blogs/2026/06/18/byok-vscode) | 2026-06-18 |
| VS Code + OpenRouter | [OpenRouter with GitHub Copilot](https://openrouter.ai/works-with-openrouter/github-copilot), [OpenRouter IDE extensions](https://openrouter.ai/apps/category/coding/ide-extension) | undated |
| JetBrains Air | [JetBrains Air](https://www.jetbrains.com/air/), [Air in IDEs](https://www.jetbrains.com/air/ides/) | undated |
| JetBrains Air | [About Air](https://www.jetbrains.com/help/air/about-air.html) | 2026-11-24 |
| JetBrains Air | [Start a session](https://www.jetbrains.com/help/air/air-in-ides-start-a-session.html), [Interact with the agent](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html) | undated |
| JetBrains Air | [Review and commit](https://www.jetbrains.com/help/air/air-in-ides-review-changes.html), [Manage sessions](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html) | undated |
| JetBrains Air | [Settings](https://www.jetbrains.com/help/air/air-in-ides-settings.html), [Extend capabilities](https://www.jetbrains.com/help/air/air-in-ides-extend-agent-capabilities.html) | undated |
| JetBrains Air | [Cloud tasks](https://www.jetbrains.com/help/air/tasks.html), [Fix failed CI](https://www.jetbrains.com/help/air/fix-failed-ci-automatically.html) | undated |
| JetBrains Air | [Changelog 2026-12-06](https://www.jetbrains.com/help/air/changelog-2026-12-06.html), [2026-11-15](https://www.jetbrains.com/help/air/changelog-2026-11-15.html) | as named |
| JetBrains Air | [Quick start (app retired note)](https://www.jetbrains.com/help/air/quick-start-with-air.html) | undated |
| JetBrains Air | [SD Times](https://sdtimes.com/ai/jetbrains-previews-air-an-agentic-development-environment/), [Techzine](https://www.techzine.eu/news/devops/139409/jetbrains-air-agentic-development-environment-in-preview/) | 2026-03-09, 2026-03-10 |
| JetBrains Air | [InfoWorld](https://www.infoworld.com/article/4225681/jetbrains-unveils-jetbrains-air-for-agentic-software-development.html) | 2026-09-23 |
| JetBrains Air | [JetBrains Air on X (app withdrawn)](https://x.com/getsome_air/status/2118699932534108267) | Nov 2026, snippet only |
| Editora | `docs/harness-ui-comparison-2026-12-06.md`, the earlier comparison of the IDE agent layout | 2026-12-06 |
