package com.editora.run;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression: where {@code clojure} is Debian's {@code clojure} package ({@code /usr/bin/clojure} →
 * {@code clojure1.12}, a plain {@code java -cp clojure.jar clojure.main} launcher), Run File and Debug ran
 * {@code clojure -M -m my-app.core}, which that launcher hands to {@code clojure.main} as a file named {@code -M}:
 * "Execution error (FileNotFoundException) … -M (No such file or directory)". The file now runs on {@code java}
 * with the launcher's Clojure jar and {@code clojure.main}. Uses only what was there before the fix, so the
 * fail-before check runs it on the old code.
 */
class ClojurePlainLauncherRunTest {

    @Test
    void aDepsEdnNamespaceRunsOnJavaAndClojureMainUnderDebiansLauncher(@TempDir Path dir) throws Exception {
        Path jar = Files.writeString(dir.resolve("clojure-1.12.jar"), "");
        Path launcher = Files.writeString(dir.resolve("clojure1.12"), """
                #!/bin/sh

                set -e

                classpath="${CLASSPATH:+:$CLASSPATH}"

                classpath="%s$classpath"

                exec java -cp "$classpath" clojure.main "$@"
                """.formatted(jar));
        Path project = Files.createDirectories(dir.resolve("p"));
        Files.writeString(project.resolve("deps.edn"), "{:paths [\"src\"]}\n");
        Path core = Files.createDirectories(project.resolve("src/my_app")).resolve("core.clj");
        Files.writeString(core, "(ns my-app.core)\n(defn -main [& args])\n");

        JvmScriptRun.Launch run = JvmScriptRun.launch(
                "clojure",
                "clojure",
                launcher.toString(),
                core,
                core.toString(),
                List.of("x"),
                "",
                false,
                Map.of(),
                Map.of());

        assertEquals(
                List.of(
                        "java",
                        "-Dclojure.main.report=stderr",
                        "-cp",
                        jar + File.pathSeparator + "src",
                        "clojure.main",
                        "-m",
                        "my-app.core",
                        "x"),
                run.argv(),
                "not `clojure -M -m`, which a plain launcher cannot run");
        assertEquals(project, run.directory());
    }
}
