# 0022 — CI's Maven cache: actions/cache with a fallback key, saved only on master

**Status:** Accepted

## Context

Pauta's REL-25 (6.2.0) asks every `actions/setup-java` step to cache Maven's repository with `cache: maven`.
Editora did, in every workflow. setup-java's cache restores one exact key (the hash of the poms it is given) and
has no fallback, and every run saves under its own ref's scope.

On 2026-12-09/10 four CI runs failed because Maven Central answered HTTP 429 while Maven resolved plugins
(maven-enforcer-plugin, maven-clean-plugin, `.meta/prefixes.txt`). Each failed job had logged "maven cache is
not found":

- **Any pom change was a cold start for every job.** The key hashed every `pom.xml`, the sample projects'
  included, and master's poms changed several times a day (releases, Dependabot, the samples). Until a run on
  the new poms saved a cache, each of the ten CI jobs of every run fetched the whole repository from Central at
  the same time.
- **Pull requests against another branch never found one.** A pull request can read caches saved on its own
  ref, its base branch and master. Nothing runs on a push to `feat/ade`, and its poms differ from master's, so
  every run of every ADE pull request started empty.
- **The pull requests' own caches pushed master's out.** Each pull request saved ~110 MB per OS, readable by
  that pull request alone. The repository held 10.75 GB of caches against GitHub's 10 GB, and GitHub evicts
  the least recently used, master's among them.

## Decision

- **`.github/actions/maven-cache`, a composite action over `actions/cache`,** replaces `cache: maven` in every
  job that sets up a JDK (setup-java and setup-graalvm). REL-25 is a deviation: the repository is cached, by
  another action.
- **A miss falls back to the newest cache of the same kind, then to the newest `suite` cache** (`restore-keys`).
  A pom change costs the artifacts it adds, not the whole repository.
- **Kinds, not one key.** A cache is saved once per key, by the first job to finish; jobs that download
  different things (the Format job needs only Spotless) would otherwise save a cache the others lack. `format`,
  `suite`, `dist` and `mutation` each hold what their jobs fetch.
- **Only master saves.** Every other ref, pull requests and tags included, only restores. The caches stay few,
  and each is one every branch can read.
- **The key hashes `pom.xml` and `.mvn/`**, the main build's inputs, not the sample projects' poms.

Rejected:

- **More retries.** `.mvn/maven.config` already gives Maven Resolver five retries with a growing wait; the
  failed jobs used them all. Retrying harder only makes a throttled run slower.
- **A prefetch job that the others wait for.** It adds a job's start-up to every run's critical path, and
  `dependency:go-offline` misses what Surefire and Spotless resolve at run time.
- **Keeping `cache: maven` beside a second cache.** Two restores of the same directory, and setup-java's still
  saves a copy per pull request.

## Consequences

- A saved cache keeps what the one it was restored from held, so it grows a little with each dependency bump.
  Changing `v1` in the action's keys starts afresh (one cold run on master).
- A pull request that changes the poms downloads its new artifacts on each run, as nothing saves them before it
  merges.
- `ReleaseSupplyChainTest` holds every JDK job to the action, the no-Maven jobs to `save: 'false'`, and the action
  to its fallback and its master-only save.
- A kind exists on a system only if a job on master builds it there. Windows and macOS `dist` had none until
  December 2026: Terminal image ran only on pull requests and probe branches, and the release builds run on tags,
  so both restored `suite` and fetched the -Pdist plugins from Central, which answered 429 on 2026-12-14 (PR
  #2443). Terminal image now also runs every day on master, and `ReleaseSupplyChainTest` checks that every
  system and kind a job restores is saved by a scheduled or master-push job.
- If Pauta's REL-25 comes to accept a cache with a fallback key, the deviation entry in `pauta.json` goes.
- What a run still fetches can be refused by a throttled Central: the test workflows fall back to a mirror of it
  ([0024](0024-maven-central-mirror-fallback.md)).
