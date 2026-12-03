package com.editora.run;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClojureLauncherTest {

    /** Debian's /usr/bin/clojure1.12, as the clojure package installs it. */
    private static final String DEBIAN = """
            #!/bin/sh

            set -e

            classpath="${CLASSPATH:+:$CLASSPATH}"

            while true ; do
            	case "$1" in
            		-cp | -classpath)
            			classpath=":$2"
            			shift 2 ;;
            		--)
            			shift
            			break ;;
            		*)
            			break ;;
            	esac
            done

            classpath="/usr/share/java/clojure-1.12.jar$classpath"

            if [ "x$1" = "x" -a "x`which rlwrap`" != "x" ] ; then
                exec rlwrap -r -c -C clojure \\
                     -f /etc/rlwrap/clojure1.12 \\
                     java -cp "$classpath" clojure.main "$@"
            else
                exec java -cp "$classpath" clojure.main "$@"
            fi
            """;

    /** The head of the Clojure CLI's own posix launcher. */
    private static final String CLI = """
            #!/usr/bin/env bash
            # Version = 1.12.3.1577
            set -e
            function usage() {
              echo " -Sdeps EDN      Deps data to use as the last deps file to be merged"
              echo " -Sdescribe      Print environment and command parsing info as data"
            }
            tools_cp="$install_dir/libexec/clojure-tools-1.12.3.1577.jar"
            exec "$JAVA_CMD" -classpath "$tools_cp" clojure.main -m clojure.tools.deps.script.make-classpath2
            """;

    @Test
    void debiansLauncherIsPlainAndTheCliIsNot() {
        assertTrue(ClojureLauncher.isPlain(DEBIAN));
        assertFalse(ClojureLauncher.isPlain(CLI));
        assertFalse(ClojureLauncher.isPlain("\u007fELF…clojure.main"), "a native launcher is taken for the CLI");
        assertFalse(ClojureLauncher.isPlain("#!/bin/sh\nexec java -jar app.jar\n"), "not a Clojure launcher");
        assertFalse(ClojureLauncher.isPlain(null));
    }

    @Test
    void theJarIsTheOneTheLauncherNamesElseTheDistributions() {
        assertEquals(
                "/usr/share/java/clojure-1.12.jar",
                ClojureLauncher.jarIn(
                        DEBIAN, Set.of("/usr/share/java/clojure-1.12.jar", "/usr/share/java/clojure.jar")::contains));
        assertEquals(
                "/usr/share/java/clojure.jar",
                ClojureLauncher.jarIn(DEBIAN, Set.of("/usr/share/java/clojure.jar")::contains),
                "the named one is gone");
        assertNull(ClojureLauncher.jarIn(DEBIAN, p -> false));
        assertEquals(
                "C:\\tools\\clojure\\clojure-1.12.jar",
                ClojureLauncher.jarIn(
                        "#!/bin/sh\nclasspath=\"C:\\tools\\clojure\\clojure-1.12.jar$classpath\"\nexec java clojure.main\n",
                        "C:\\tools\\clojure\\clojure-1.12.jar"::equals),
                "a drive and backslashes, as a Windows path names it");
    }

    @Test
    void inspectReadsTheLauncherThroughItsLink(@TempDir Path dir) throws Exception {
        Path jar = Files.writeString(dir.resolve("clojure-1.12.jar"), "");
        Path real = Files.writeString(
                dir.resolve("clojure1.12"), DEBIAN.replace("/usr/share/java/clojure-1.12.jar", jar.toString()));
        assertEquals(
                new ClojureLauncher.Plain(real.toString(), jar.toString()), ClojureLauncher.inspect(real.toString()));
        Path link;
        try {
            link = Files.createSymbolicLink(dir.resolve("clojure"), real); // /usr/bin/clojure → /etc/alternatives
        } catch (java.io.IOException | UnsupportedOperationException noLinksHere) {
            link = null; // Windows without the privilege
        }
        if (link != null) {
            assertEquals(
                    new ClojureLauncher.Plain(link.toString(), jar.toString()),
                    ClojureLauncher.inspect(link.toString()));
        }

        Path cli = Files.writeString(dir.resolve("clj-cli"), CLI);
        assertNull(ClojureLauncher.inspect(cli.toString()));
        assertNull(ClojureLauncher.inspect(dir.resolve("missing").toString()));
        assertNull(ClojureLauncher.inspect(null));
    }
}
