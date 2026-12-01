#!/usr/bin/env bash
#
# fetch-jdtls-maven-plugins.sh — put the Maven plugins jdtls's own Maven resolves into ~/.m2 ahead of time.
#
# jdtls imports a Maven project with m2e, which embeds its own Maven. A pom that names no plugin versions (every
# probe project does) gets that Maven's default lifecycle plugins (maven-compiler-plugin, maven-resources-plugin,
# ...), and those are not the versions Editora's own build uses, so the CI Maven cache does not hold them. Without
# this step jdtls downloads them from Maven Central in the middle of a probe; when Central throttles the runner
# (HTTP 429, up to 75 s of retries per file) the import outlasts the probes' waits (nightly Full tests, 2026-11-29).
# Here they come through the Maven wrapper with its retries, before any probe starts.
#
# Requirements: an installed jdtls (scripts/install-jdtls.sh), unzip, and the repository's ./mvnw.
set -euo pipefail

CONFIG_DIR="${EDITORA_CONFIG_DIR:-$HOME/.editora}"
PLUGINS="$CONFIG_DIR/plugins/lsp/java/plugins"

runtime="$(compgen -G "$PLUGINS/org.eclipse.m2e.maven.runtime_*.jar" | head -1 || true)"
[[ -n "$runtime" ]] || { echo "error: no m2e Maven runtime under $PLUGINS (install jdtls first)" >&2; exit 1; }
core="$(unzip -Z1 "$runtime" | grep -E '^jars/maven-core-[0-9.]+\.jar$' | head -1 || true)"
[[ -n "$core" ]] || { echo "error: no maven-core jar inside $runtime" >&2; exit 1; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -p "$runtime" "$core" > "$TMP/maven-core.jar"
# The plugins a pom without a <build> section is built with: the jar packaging's default lifecycle bindings, and the
# clean and site lifecycles'. m2e reads every one's descriptor while it imports the project.
plugins="$(unzip -p "$TMP/maven-core.jar" META-INF/plexus/default-bindings.xml META-INF/plexus/components.xml \
  | grep -oE 'org\.apache\.maven\.plugins:maven-(clean|resources|compiler|surefire|jar|install|deploy|site)-plugin:[0-9][0-9.]*' \
  | sort -u)"
[[ $(wc -w <<< "$plugins") -eq 8 ]] || { echo "error: expected 8 default plugins in $core, found: $plugins" >&2; exit 1; }

echo "m2e's Maven: ${core#jars/}"
for plugin in $plugins; do
  echo "Fetching $plugin"
  # m2e loads the site plugin's descriptor only; its dependencies (Doxia and the rest) are never resolved.
  transitive=true
  [[ "$plugin" == *:maven-site-plugin:* ]] && transitive=false
  ./mvnw -B -ntp -q dependency:get -Dartifact="$plugin" -Dtransitive="$transitive"
done
