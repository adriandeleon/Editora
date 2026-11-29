# Published plugins, as released

The archives of [adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins) as they are
in its signed `index.json` (index commit 0ede80d, downloaded and checked against each entry's `sha256` on
2026-11-28). `gpg-tools` is left out: it is retired (built in).

`PublishedPluginsLinkTest` loads each one and checks that every reference its classes make into Editora
still resolves. They are binaries built against older Editoras on purpose: they are what users have
installed, so they must keep working while `PluginApi.VERSION` stays the same. Replace them only by the
archives a registry release published, never by a rebuild.
