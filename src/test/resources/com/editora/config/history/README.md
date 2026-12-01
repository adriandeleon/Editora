# Config-history fixtures

One folder per release: `config/` is the config folder that release wrote, and `choices.json` is what was
changed from that release's defaults (the generator's inputs). `ConfigHistoryMigrationTest` loads each with
today's code and checks every choice is kept; `ConfigHistoryFixtureGuardTest` fails when the release `pom.xml`
follows has no folder here. See [testing](../../../../../../../docs/testing.md#config-history-every-releases-settings-still-load).

Do not edit these files by hand: regenerate them (from the repository root, with JDK 25):

```
nice java scripts/ConfigHistoryFixtures.java <version>
```

## How each was made

Every fixture so far was **generated** by `scripts/ConfigHistoryFixtures.java` on 2026-11-29: the tag was
checked out into a throwaway worktree, compiled, and `scripts/confighistory/WriteFixture.java` changed the
settings through that build's own setters and saved them through its own `ConfigManager`, then read the folder
back with the same build to make sure the release itself kept every choice. None is hand-written.

| Release | Tag commit | Settings schema | Session schema | Settings changed | Key bindings stored as |
|---------|------------|-----------------|----------------|------------------|------------------------|
| 0.20.0  | 9cfc5d282  | 117             | 13             | 36               | by chord (`keybindings`) |
| 0.21.0  | afe8fb0ba  | 117             | 14             | 36               | by chord               |
| 0.22.0  | a91094557  | 126             | 17             | 40               | by chord               |
| 0.23.0  | a6edb5f05  | 140             | 22             | 41               | by chord               |
| 0.24.0  | be16c6972  | 142             | 24             | 41               | by chord               |
| 0.25.0  | a31b8eb90  | 147             | 24             | 41               | by chord               |
| 0.26.0  | 75362cccd  | 155             | 27             | 41               | by chord               |
| 0.27.0  | 1dab6d8fd  | 158             | 29             | 41               | by chord               |
| 0.28.0  | e2f4dae39  | 177             | 36             | 42               | by command (`keyBindings`) |
| 0.29.0  | 3d9d769ef  | 186             | 37             | 42               | by command             |

Each also holds a session (window, Map view, open files), bookmarks, breakpoints, a note, an abbreviation, a
trusted folder, recent files and Find history. A setting a release did not have is not in its `choices.json`.

If a tag ever cannot be built, hand-write its folder from the schema at that tag (`git show
v<version>:src/main/java/com/editora/config/Settings.java` and the stores), keep the `choices.json` shape, and
say so in this table.

## Choices the fixtures avoid on purpose

A few migrations reset a stored value because it cannot be told apart from an old default that was written
into every file. The fixtures do not pick those values, because they are documented decisions rather than
losses this test should report: `projectMapFlow` `RIGHT_TO_LEFT` in a session older than v26
(`resetRightToLeftMapFlow`), `extendedWindow` `false` older than v179 (`extendedWindowOn`),
`mcpEditsNeedApproval` `false` older than v191 (`mcpEditApprovalForExistingInstalls`), and a
`largeFileThreshold` of exactly 10,000 older than v178 (`raiseLargeFileThreshold`).
