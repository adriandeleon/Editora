# 0024 — CI falls back to a mirror of Maven Central when Central refuses a download

**Status:** Accepted (2026-12-20). Adds to [0022](0022-maven-cache-with-a-fallback.md).

## Context

0022 made CI's Maven cache fall back to the newest cache of its kind, so a run fetches little from Maven Central.
What it still fetches is what a pull request or a merge adds: the new versions of a Dependabot bump. On 2026-12-20
three runs failed on those downloads (Jackson 2.23.1 and POI 6.0.1 on their pull requests, Surefire 3.7.0 on
master). Each time one shard of seven failed: Central answered HTTP 429 to that runner's very first request
(`.meta/prefixes.txt`, then the new poms), while the same run's other runners downloaded the same files. The
runner's IP address, shared with other GitHub users, had used up its allowance; nothing in our run had. The five
retries `.mvn/maven.config` gives Maven Resolver waited 5, 10, 15, 20 and 25 s and ran out after 75 s.

0022 rejected the two obvious fixes, and these failures bear that out:

- **More retries** only make a throttled run slower, and nobody knows how long an address stays throttled.
- **A prefetch job that the others wait for** adds a job's start-up to every run, and its runner can be the
  throttled one.

## Decision

- **The test workflows ask Google's mirror of Central for what Central refuses.**
  `.github/actions/maven-central-fallback` copies its `settings.xml` over the `~/.m2/settings.xml` setup-java
  writes. Every Maven job of `ci.yml` and `full-tests.yml` uses it, right after its cache step. The settings
  declare `central` and then `central-google-mirror`, for dependencies and plugins alike. Resolver tries a
  project's repositories in order and moves on to the next when a download fails, so a run whose Central works
  never asks the mirror.
- **The mirror's downloads must match their checksums** (`checksumPolicy` `fail`).
- **The release workflow does not use it.** A release resolves from Central alone.
- **`ReleaseSupplyChainTest` checks it:** every Maven job of the two test workflows uses the action after
  setup-java, `release.yml` does not, and the settings list Central before the mirror.

Checked before it went in, with an empty local repository and a small project: against the real Central all 282
files came from Central; against a stand-in Central that answered 429 to everything, Resolver asked it first for
each file, took all 282 from the mirror, and the build passed.

Rejected:

- **The mirror in `pom.xml` or `.mvn/`.** It would apply to every developer's build and to the release, and it
  would change the cache key.
- **`MAVEN_ARGS` with `-s`.** setup-java sets `MAVEN_ARGS` itself (`-ntp`), and a value written to the
  environment after it would have to repeat that.
- **The mirror first.** Central stays the source; the mirror only covers a refusal.

## Consequences

- The mirror is trusted as Central is: its checksums come from the mirror itself, so they catch a broken download,
  not a dishonest mirror. This is limited to test runs, which hold a read-only token.
- The local repository records which repository each file came from, and a build counts a file only if it lists
  that repository. A release build that restores a cache master saved therefore fetches a file the mirror supplied
  from Central again.
- Each artifact of the in-project-fork repository that is not in the cache is asked of the mirror too (a 404)
  before the fork answers.
- A throttled request still waits through its 75 s of retries before the mirror is asked, so a throttled shard is
  slower but passes.
