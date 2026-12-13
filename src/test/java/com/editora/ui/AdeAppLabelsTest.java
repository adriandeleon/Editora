package com.editora.ui;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Running section's names for a command line, and how it ties a process to the shell command that started it. */
class AdeAppLabelsTest {

    private static String label(String... argv) {
        return AdeAppLabels.label(List.of(argv));
    }

    @Test
    void aCommandLineGetsAShortName() {
        assertEquals("?", AdeAppLabels.label(List.of()));
        assertEquals("mvn spring-boot:run", label("/bin/sh", "./mvnw", "spring-boot:run"));
        assertEquals("gradle bootRun", label("java", "-cp", "gradle-wrapper.jar", "x", ":api:bootRun"));
        assertEquals("java -jar app.jar", label("/usr/bin/java", "-Xmx1g", "-jar", "target/app.jar", "--port=1"));
        assertEquals(
                "Spring Boot · DemoApplication",
                label("java", "-cp", "target/classes:/m2/spring-boot-3.4.jar", "com.example.DemoApplication"));
        assertEquals("Spring Boot", label("java", "org.springframework.boot.loader.launch.JarLauncher"));
        assertEquals("java Main", label("java", "-cp", "out", "com.example.Main"));
        assertEquals("java Listen.java", label("java", "/tmp/x/Listen.java"), "a source file the launcher runs");
        assertEquals("java Main", label("java", "--module-path", "mods", "-m", "app/com.example.Main"));
        assertEquals("java", label("javaw.exe", "-version"));
        assertEquals("java Main", label("java", "@argfile", "--add-opens", "a=b", "com.example.Main"));
        assertEquals(
                "mvn spring-boot:run",
                label(
                        "java",
                        "-classpath",
                        "boot/plexus-classworlds.jar",
                        "org.codehaus.plexus.classworlds.launcher.Launcher",
                        "-q",
                        "spring-boot:run"));
        assertEquals(
                "mvn compile",
                label("java", "-cp", "p.jar", "org.codehaus.plexus.classworlds.launcher.Launcher", "compile"));
        assertEquals("mvn", label("java", "-cp", "p.jar", "org.codehaus.plexus.classworlds.launcher.Launcher"));
        assertEquals(
                "gradle run",
                label("java", "-cp", "w.jar", "org.gradle.wrapper.GradleWrapperMain", "--offline", "run"));
        assertEquals("gradle", label("java", "-cp", "w.jar", "org.gradle.launcher.daemon.bootstrap.GradleDaemon"));
        assertEquals("node server.js", label("/usr/bin/node", "--inspect", "-r", "dotenv/config", "/app/server.js"));
        assertEquals("node", label("node"));
        assertEquals("python -m http.server", label("python3.12", "-m", "http.server", "8000"));
        assertEquals("python app.py", label("/venv/bin/python", "-u", "app.py"));
        assertEquals("python -c", label("python", "-c", "print(1)"));
        assertEquals("python", label("python3"));
        assertEquals("mvn jetty:run", label("mvn.cmd", "-o", "jetty:run"));
        assertEquals("mvn", label("mvnw"));
        assertEquals("gradle run", label("gradlew", "run"));
        assertEquals("gradle", label("gradle"));
        assertEquals("ruby bin/rails", label("/usr/bin/ruby", "bin/rails", "server"));
        assertEquals("server", label("/home/me/app/server"));
    }

    @Test
    void aJvmForkedBySpringBootRunIsASpringBootApp() {
        List<List<String>> parents = List.of(List.of(
                "java", "-cp", "p.jar", "org.codehaus.plexus.classworlds.launcher.Launcher", "spring-boot:run"));
        assertEquals(
                "Spring Boot · DemoApplication",
                AdeAppLabels.label(List.of("java", "@/tmp/cp.argfile", "com.example.DemoApplication"), parents));
        assertEquals("node server.js", AdeAppLabels.label(List.of("node", "server.js"), parents), "only a JVM");
        assertEquals("java Main", AdeAppLabels.label(List.of("java", "Main"), List.of(List.of("bash"))));
    }

    @Test
    void aShellLineSplitsIntoPipelinesWithTheirRedirections() {
        List<List<AdeAppLabels.Simple>> p = AdeAppLabels.pipelines(
                "cd api && nohup ./mvnw spring-boot:run > /tmp/app.log 2>&1 & echo 'started; ok' # note");
        assertEquals(3, p.size(), p::toString);
        assertEquals(List.of("cd", "api"), p.get(0).getFirst().words());
        AdeAppLabels.Simple run = p.get(1).getFirst();
        assertEquals(List.of("nohup", "./mvnw", "spring-boot:run"), run.words());
        assertEquals(List.of(new AdeAppLabels.Redirect(">", "/tmp/app.log")), run.redirects(), "2>&1 names no file");
        assertEquals(List.of("echo", "started; ok"), p.get(2).getFirst().words(), "quotes kept whole");
        assertEquals("/tmp/app.log", AdeAppLabels.logOf(p.get(1)));

        assertEquals(
                "out.log",
                AdeAppLabels.logOf(AdeAppLabels.pipelines("npm run dev 2>&1 | tee -a out.log")
                        .getFirst()));
        assertEquals(
                "a b.log",
                AdeAppLabels.logOf(
                        AdeAppLabels.pipelines("node s.js &> \"a b.log\"").getFirst()));
        assertEquals(
                "x.log",
                AdeAppLabels.logOf(AdeAppLabels.pipelines("node s.js 1>>x.log").getFirst()));
        assertNull(AdeAppLabels.logOf(
                AdeAppLabels.pipelines("node s.js > /dev/null").getFirst()));
        assertNull(
                AdeAppLabels.logOf(
                        AdeAppLabels.pipelines("node s.js 2> err.log").getFirst()),
                "stderr only");
        assertNull(AdeAppLabels.logOf(AdeAppLabels.pipelines("node s.js | tee").getFirst()));
        assertNull(AdeAppLabels.logOf(List.of()));
        assertEquals(
                List.of("a", "b"),
                AdeAppLabels.pipelines("a\\\n b || c; d |& e")
                        .getFirst()
                        .getFirst()
                        .words(),
                "a line continued");
        assertEquals(
                List.of("x", "y\"z", "$HOME"),
                AdeAppLabels.pipelines("x \"y\\\"z\" '$HOME'")
                        .getFirst()
                        .getFirst()
                        .words());
        assertEquals(
                List.of("cat"),
                AdeAppLabels.pipelines("cat < in.txt >&2").getFirst().getFirst().words());
        assertTrue(AdeAppLabels.pipelines("# only a comment").isEmpty());
    }

    @Test
    void aProcessMatchesTheNewestCommandWhoseWordsItsChainHas() {
        List<List<String>> spring = List.of(
                List.of("java", "-cp", "target/classes", "com.example.DemoApplication"),
                List.of(
                        "java",
                        "-cp",
                        "p.jar",
                        "org.codehaus.plexus.classworlds.launcher.Launcher",
                        "spring-boot:run"));
        AdeAppLabels.Match m = AdeAppLabels.match(
                List.of("ls -la", "./mvnw spring-boot:run > /tmp/app.log 2>&1 &", "curl localhost:8080"), spring);
        assertNotNull(m);
        assertEquals("./mvnw spring-boot:run > /tmp/app.log 2>&1 &", m.command());
        assertEquals("/tmp/app.log", m.log());

        List<List<String>> node = List.of(List.of("/usr/bin/node", "/home/me/app/server.js"));
        assertNotNull(AdeAppLabels.match(List.of("PORT=3000 node server.js"), node), "env assignment skipped");
        assertNull(AdeAppLabels.match(List.of("node other.js"), node));
        assertNull(AdeAppLabels.match(List.of("cat server.js"), node), "cat starts nothing");
        assertNull(AdeAppLabels.match(List.of("FOO=1"), node), "only an assignment");
        assertNull(AdeAppLabels.match(List.of(), node));

        List<List<String>> http = List.of(List.of("python3", "-m", "http.server", "8000"));
        assertNotNull(AdeAppLabels.match(List.of("cd site && python3 -m http.server 8000"), http));
        assertNull(AdeAppLabels.match(List.of("python3 -m http.server 9000"), http), "another port");

        List<List<String>> jar = List.of(List.of("java", "-jar", "/home/me/app/target/app.jar"));
        assertNotNull(AdeAppLabels.match(List.of("java -jar ./target/app.jar --server.port=8081"), jar));
        assertNotNull(AdeAppLabels.match(List.of("java -jar ../x/target/app.jar"), jar), "by the file's name");

        List<List<String>> server = List.of(List.of("/home/me/app/bin/server"));
        assertNotNull(AdeAppLabels.match(List.of("setsid -f ./bin/server"), server), "a program with no arguments");
        assertNull(AdeAppLabels.match(List.of("./bin/other"), server));
        assertFalse(AdeAppLabels.matches(new AdeAppLabels.Simple(List.of(), List.of()), server));
    }

    @Test
    void anArgumentIsTheWordOrTheFileItNames() {
        assertTrue(AdeAppLabels.sameArg("spring-boot:run", "spring-boot:run"));
        assertTrue(AdeAppLabels.sameArg("/a/server.js", "./server.js"));
        assertTrue(AdeAppLabels.sameArg("C:\\a\\server.js", "server.js"));
        assertFalse(AdeAppLabels.sameArg("/a/server.js", "./"));
        assertFalse(AdeAppLabels.sameArg("/a/run", "x/a.b"), "another file");
        assertEquals("app.jar", AdeAppLabels.fileName("/x/app.jar/"));
        assertEquals("java", AdeAppLabels.program("C:\\jdk\\bin\\JAVA.EXE"));
        assertEquals("mvnw", AdeAppLabels.program("./mvnw.cmd"));
        assertEquals("run", AdeAppLabels.program("run.sh"));
    }
}
