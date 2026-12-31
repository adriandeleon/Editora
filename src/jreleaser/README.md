# JReleaser templates

JReleaser reads a packager's templates from `distributions/<distribution>/<packager>/` here before its own
(`jreleaser.yml` names the distributions).

- `editora/brew/cask.rb.tpl`: the Homebrew cask, JReleaser's stock one with two changes.
  - No `auto_updates true`. The stock template always writes it, and it tells `brew upgrade` to skip the
    cask; Editora only says when a newer version exists, so Homebrew does the updating.
  - `depends_on arch: :arm64`. The cask takes one DMG, the Apple Silicon one; Intel Macs use the
    `macos-x64` DMG from the release.
- `editora-windows/winget/*.yaml.tpl`: the three winget manifests, JReleaser's stock ones (1.26.0) with two
  changes that winget-pkgs' moderators asked for (microsoft/winget-pkgs#516019).
  - Schema `1.28.0`, in each `$schema` line and `ManifestVersion`. JReleaser writes `1.9.0`, which they no
    longer accept, and has no setting for it.
  - `PrivacyUrl`, the [privacy policy](https://editora-project.dev/privacy/), in the locale manifest: winget
    policy 1.5.1 asks for one, and JReleaser has no setting for it either.
