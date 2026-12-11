package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.editora.process.ProcessLabel;
import org.jspecify.annotations.Nullable;

/**
 * What the Run pane's Running section says about a process it found (docs/ade-side-panes.md): a short name from its
 * command line ("Spring Boot · DemoApplication", "mvn spring-boot:run", "node server.js"), and which of the chat's
 * shell commands started it, with the file that command sent its output to. Pure.
 */
final class AdeAppLabels {

    private AdeAppLabels() {}

    /** {@code java} options that take the next argument as their value. */
    private static final Set<String> JAVA_VALUE_OPTIONS = Set.of(
            "-cp",
            "-classpath",
            "--class-path",
            "-p",
            "--module-path",
            "--upgrade-module-path",
            "--add-modules",
            "--add-opens",
            "--add-exports",
            "--add-reads",
            "--patch-module",
            "--limit-modules",
            "--enable-native-access");

    private static final Pattern PYTHON = Pattern.compile("python(?:w)?(?:\\d+(?:\\.\\d+)*)?");

    /** The name of the program a process runs, its command line {@code argv}. */
    static String label(List<String> argv) {
        if (argv.isEmpty()) {
            return "?";
        }
        String program = program(argv.getFirst());
        List<String> args = argv.subList(1, argv.size());
        if (args.contains("spring-boot:run")) {
            return "mvn spring-boot:run";
        }
        if (args.stream().anyMatch(a -> a.equals("bootRun") || a.endsWith(":bootRun"))) {
            return "gradle bootRun";
        }
        if (program.equals("java") || program.equals("javaw")) {
            return java(args);
        }
        if (program.equals("node") || program.equals("nodejs")) {
            String script = firstWord(args, Set.of("-r", "--require", "--import", "--loader", "-e", "--eval"));
            return script == null ? "node" : "node " + fileName(script);
        }
        if (PYTHON.matcher(program).matches()) {
            return python(args);
        }
        if (program.equals("mvn") || program.equals("mvnw")) {
            String goal = firstWord(args, Set.of());
            return goal == null ? "mvn" : "mvn " + goal;
        }
        if (program.equals("gradle") || program.equals("gradlew")) {
            String task = firstWord(args, Set.of());
            return task == null ? "gradle" : "gradle " + task;
        }
        return ProcessLabel.commandName(argv);
    }

    /**
     * {@link #label} of a process whose ancestors' command lines are {@code parents}: a JVM that {@code mvn
     * spring-boot:run} or {@code gradle bootRun} forked is named a Spring Boot app.
     */
    static String label(List<String> argv, List<List<String>> parents) {
        String own = label(argv);
        if (own.startsWith("java ")) {
            for (List<String> parent : parents) {
                String theirs = label(parent);
                if (theirs.equals("mvn spring-boot:run") || theirs.equals("gradle bootRun")) {
                    return "Spring Boot · " + own.substring(5);
                }
            }
        }
        return own;
    }

    private static String java(List<String> args) {
        String classpath = "";
        @Nullable String main = null;
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a.equals("-jar") && i + 1 < args.size()) {
                return "java -jar " + fileName(args.get(i + 1));
            }
            if ((a.equals("-m") || a.equals("--module")) && i + 1 < args.size()) {
                String module = args.get(i + 1);
                main = module.substring(module.indexOf('/') + 1);
                break;
            }
            if (JAVA_VALUE_OPTIONS.contains(a)) {
                if (i + 1 < args.size() && !a.startsWith("--add") && !a.equals("--enable-native-access")) {
                    classpath = args.get(i + 1);
                }
                i++;
                continue;
            }
            if (a.startsWith("-") || a.startsWith("@")) {
                continue;
            }
            main = a;
            int at = i;
            if (main.equals("org.codehaus.plexus.classworlds.launcher.Launcher")) {
                String goal = firstWord(args.subList(at + 1, args.size()), Set.of());
                return goal == null ? "mvn" : goal.equals("spring-boot:run") ? "mvn spring-boot:run" : "mvn " + goal;
            }
            if (main.contains("GradleWrapperMain") || main.startsWith("org.gradle.launcher")) {
                String task = firstWord(args.subList(at + 1, args.size()), Set.of());
                return task == null ? "gradle" : "gradle " + task;
            }
            break;
        }
        if (main == null || main.isEmpty()) {
            return "java";
        }
        if (main.endsWith(".java")) {
            return "java " + fileName(main); // a source file the launcher runs
        }
        if (main.startsWith("org.springframework.boot.loader")) {
            return "Spring Boot";
        }
        String simple = main.substring(main.lastIndexOf('.') + 1);
        boolean spring = classpath.contains("spring-boot") || main.startsWith("org.springframework.boot");
        return spring ? "Spring Boot · " + simple : "java " + simple;
    }

    private static String python(List<String> args) {
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a.equals("-m") && i + 1 < args.size()) {
                return "python -m " + args.get(i + 1);
            }
            if (a.equals("-c")) {
                return "python -c";
            }
            if (!a.startsWith("-")) {
                return "python " + fileName(a);
            }
        }
        return "python";
    }

    /** The first argument that is no option, skipping the value of each of {@code valued}; null for none. */
    private static @Nullable String firstWord(List<String> args, Set<String> valued) {
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (valued.contains(a)) {
                i++;
            } else if (!a.isEmpty() && !a.startsWith("-")) {
                return a;
            }
        }
        return null;
    }

    /** A program's name: its file name, lower-cased, without {@code .exe}, {@code .cmd}, {@code .bat} or {@code .sh}. */
    static String program(String path) {
        String name = fileName(path).toLowerCase(Locale.ROOT);
        for (String ext : List.of(".exe", ".cmd", ".bat", ".sh")) {
            if (name.endsWith(ext)) {
                return name.substring(0, name.length() - ext.length());
            }
        }
        return name;
    }

    static String fileName(String path) {
        String p = path;
        while (p.length() > 1 && (p.endsWith("/") || p.endsWith("\\"))) {
            p = p.substring(0, p.length() - 1);
        }
        int slash = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        return slash < 0 ? p : p.substring(slash + 1);
    }

    // --- the chat's shell commands ---------------------------------------------------------------------------------

    /** One simple command of a shell line: its words (the program first) and its redirections. */
    record Simple(List<String> words, List<Redirect> redirects) {}

    /** A redirection: its operator ({@code >}, {@code 2>>}, {@code &>}) and its file. */
    record Redirect(String op, String target) {}

    /** The command of the chat that started a process, and the file it sent its output to (null for none). */
    record Match(String command, @Nullable String log) {}

    /** A token of a shell line: a word, or an operator ({@code |}, {@code &&}, {@code 2>}). */
    private record Token(boolean op, String text) {}

    /** Programs that start nothing that keeps running: a line's {@code cd} or {@code echo} matches no process. */
    private static final Set<String> NOT_STARTERS = Set.of(
            "cd", "pushd", "popd", "export", "unset", "set", "source", ".", "echo", "printf", "sleep", "true", "false",
            "wait", "kill", "pkill", "killall", "curl", "wget", "cat", "tail", "head", "less", "ls", "grep", "rg",
            "test", "[", "lsof", "ps", "git", "rm", "mkdir", "cp", "mv", "chmod", "touch", "jobs", "disown", "read",
            "if", "then", "else", "fi", "for", "while", "until", "do", "done", "tee");

    /** Words that run the command after them: {@code nohup ./mvnw spring-boot:run}. */
    private static final Set<String> WRAPPERS = Set.of("nohup", "setsid", "exec", "env", "time", "command", "nice");

    /**
     * The command among {@code commands} (oldest first) that started the process whose command line, and its
     * ancestors' after it, are {@code chain}: the newest whose simple command's words all appear in the chain ({@code
     * ./mvnw spring-boot:run} matches the JVM that {@code mvn} forked). Null for none.
     */
    static @Nullable Match match(List<String> commands, List<List<String>> chain) {
        for (int i = commands.size() - 1; i >= 0; i--) {
            String command = commands.get(i);
            for (List<Simple> pipeline : pipelines(command)) {
                for (Simple simple : pipeline) {
                    if (matches(simple, chain)) {
                        return new Match(command, logOf(pipeline));
                    }
                }
            }
        }
        return null;
    }

    /** Whether {@code simple} could have started the first process of {@code chain}. */
    static boolean matches(Simple simple, List<List<String>> chain) {
        List<String> words = new ArrayList<>(simple.words());
        while (!words.isEmpty()) {
            String w = words.getFirst();
            boolean assignment = w.indexOf('=') > 0 && Character.isJavaIdentifierStart(w.charAt(0));
            if (assignment
                    || WRAPPERS.contains(w)
                    || (words.size() < simple.words().size() && w.startsWith("-"))) {
                words.removeFirst(); // a VAR=value, a wrapper, or a wrapper's option
            } else {
                break;
            }
        }
        if (words.isEmpty()) {
            return false;
        }
        String program = program(words.getFirst());
        if (NOT_STARTERS.contains(program)) {
            return false;
        }
        List<String> goals = words.subList(1, words.size()).stream()
                .filter(w -> !w.isEmpty() && !w.startsWith("-"))
                .toList();
        if (goals.isEmpty()) {
            return chain.stream()
                    .anyMatch(
                            argv -> !argv.isEmpty() && program(argv.getFirst()).equals(program));
        }
        for (String goal : goals) {
            boolean seen = chain.stream().anyMatch(argv -> argv.stream().anyMatch(a -> sameArg(a, goal)));
            if (!seen) {
                return false;
            }
        }
        return true;
    }

    /** Whether argument {@code arg} of a process is word {@code goal} of a command, or the file that word names. */
    static boolean sameArg(String arg, String goal) {
        if (arg.equals(goal)) {
            return true;
        }
        String a = arg.replace('\\', '/');
        String g = goal.replace('\\', '/');
        if (g.startsWith("./")) {
            g = g.substring(2);
        }
        if (g.isEmpty()) {
            return false;
        }
        if (a.equals(g) || a.endsWith("/" + g)) {
            return true; // node server.js ran as node /home/me/app/server.js
        }
        return g.contains("/") && fileName(g).length() > 3 && fileName(a).equals(fileName(g));
    }

    /**
     * The file a pipeline sends its output to: {@code tee}'s file, else the last command's standard output
     * ({@code >}, {@code >>}, {@code 1>}, {@code &>}); never {@code /dev/null}. Null for none.
     */
    static @Nullable String logOf(List<Simple> pipeline) {
        for (Simple simple : pipeline) {
            List<String> w = simple.words();
            if (!w.isEmpty() && program(w.getFirst()).equals("tee")) {
                for (String a : w.subList(1, w.size())) {
                    if (!a.startsWith("-") && !a.equals("/dev/null")) {
                        return a;
                    }
                }
            }
        }
        if (pipeline.isEmpty()) {
            return null;
        }
        for (Redirect r : pipeline.getLast().redirects()) {
            boolean stdout = r.op().equals(">")
                    || r.op().equals(">>")
                    || r.op().equals("1>")
                    || r.op().equals("1>>")
                    || r.op().startsWith("&>");
            if (stdout && !r.target().isEmpty() && !r.target().equals("/dev/null")) {
                return r.target();
            }
        }
        return null;
    }

    /** A shell line's pipelines (split at {@code ;}, {@code &&}, {@code ||}, {@code &} and new lines), each its commands. */
    static List<List<Simple>> pipelines(String line) {
        List<List<Simple>> out = new ArrayList<>();
        List<Simple> pipeline = new ArrayList<>();
        List<String> words = new ArrayList<>();
        List<Redirect> redirects = new ArrayList<>();
        @Nullable String pending = null;
        for (Token t : lex(line)) {
            if (!t.op()) {
                if (pending != null) {
                    redirects.add(new Redirect(pending, t.text()));
                    pending = null;
                } else {
                    words.add(t.text());
                }
                continue;
            }
            switch (t.text()) {
                case ";", "&&", "||", "&", "|" -> {
                    if (!words.isEmpty() || !redirects.isEmpty()) {
                        pipeline.add(new Simple(List.copyOf(words), List.copyOf(redirects)));
                    }
                    words.clear();
                    redirects.clear();
                    pending = null;
                    if (!t.text().equals("|") && !pipeline.isEmpty()) {
                        out.add(List.copyOf(pipeline));
                        pipeline.clear();
                    }
                }
                default -> {
                    if (t.text().contains(">&") || t.text().contains("<&")) {
                        pending = null; // 2>&1: a copy of a stream, no file
                    } else {
                        pending = t.text();
                    }
                }
            }
        }
        if (!words.isEmpty() || !redirects.isEmpty()) {
            pipeline.add(new Simple(List.copyOf(words), List.copyOf(redirects)));
        }
        if (!pipeline.isEmpty()) {
            out.add(List.copyOf(pipeline));
        }
        return out;
    }

    /** Splits a shell line into words and operators: quotes and backslashes as a POSIX shell reads them, no expansion. */
    private static List<Token> lex(String s) {
        List<Token> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean inWord = false;
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\'') {
                int end = s.indexOf('\'', i + 1);
                end = end < 0 ? n : end;
                word.append(s, i + 1, end);
                inWord = true;
                i = end + 1;
            } else if (c == '"') {
                i++;
                while (i < n && s.charAt(i) != '"') {
                    char d = s.charAt(i);
                    if (d == '\\' && i + 1 < n && "\"\\$`".indexOf(s.charAt(i + 1)) >= 0) {
                        word.append(s.charAt(i + 1));
                        i += 2;
                    } else {
                        word.append(d);
                        i++;
                    }
                }
                i++;
                inWord = true;
            } else if (c == '\\' && i + 1 < n) {
                if (s.charAt(i + 1) != '\n') {
                    word.append(s.charAt(i + 1));
                    inWord = true;
                }
                i += 2;
            } else if (c == '#' && !inWord) {
                while (i < n && s.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == ' ' || c == '\t' || c == '\r') {
                inWord = flush(word, inWord, out);
                i++;
            } else if (c == '\n' || c == ';') {
                inWord = flush(word, inWord, out);
                out.add(new Token(true, ";"));
                i++;
            } else if (c == '&' || c == '|') {
                inWord = flush(word, inWord, out);
                char next = i + 1 < n ? s.charAt(i + 1) : 0;
                if (next == c) {
                    out.add(new Token(true, "" + c + c));
                    i += 2;
                } else if (c == '&' && next == '>') {
                    boolean append = i + 2 < n && s.charAt(i + 2) == '>';
                    out.add(new Token(true, append ? "&>>" : "&>"));
                    i += append ? 3 : 2;
                } else {
                    out.add(new Token(true, String.valueOf(c)));
                    i += c == '|' && next == '&' ? 2 : 1;
                }
            } else if (c == '>' || c == '<') {
                StringBuilder op = new StringBuilder();
                if (inWord && !word.isEmpty() && word.chars().allMatch(Character::isDigit)) {
                    op.append(word); // 2> : the stream's number is the operator's
                    word.setLength(0);
                    inWord = false;
                } else {
                    inWord = flush(word, inWord, out);
                }
                op.append(c);
                i++;
                if (i < n && s.charAt(i) == c) {
                    op.append(c);
                    i++;
                }
                if (i < n && s.charAt(i) == '&') {
                    op.append('&');
                    i++;
                    while (i < n && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '-')) {
                        op.append(s.charAt(i));
                        i++;
                    }
                }
                out.add(new Token(true, op.toString()));
            } else {
                word.append(c);
                inWord = true;
                i++;
            }
        }
        flush(word, inWord, out);
        return out;
    }

    private static boolean flush(StringBuilder word, boolean inWord, List<Token> out) {
        if (inWord) {
            out.add(new Token(false, word.toString()));
            word.setLength(0);
        }
        return false;
    }
}
