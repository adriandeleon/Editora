package com.editora.claudecli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.base.Os;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * A stand-in for the {@code claude} program that replays a recorded session (a fixture of this package: the lines the
 * real CLI wrote, {@code "dir":"out"}, and the lines it read, {@code "dir":"in"}, in order). Each {@code in} line waits
 * for a line from standard input; each {@code out} line is written with {@code ${CWD}} put back as the folder it runs
 * in, the answer to a control request of the agent's carries the id the agent used, and a user message's uuid (in its
 * echo, the assistant lines and the result) is the one the agent sent it under. Every line it reads is
 * appended to {@link #RECEIVED} in that folder, and its arguments to {@link #ARGV}, for the tests to check.
 *
 * <p>The agent asks how full the context is ({@code get_context_usage}) when a chat starts and after each turn. A
 * fixture that did not record that request does not wait for it: the fake leaves it unanswered, as a CLI too old to
 * know it would, and appends it to {@link #CONTEXT_ASKED} instead of {@link #RECEIVED}.
 *
 * <p>{@code auth} as the first argument after the fixture answers {@code claude auth status} with the second
 * argument's {@code loggedIn} instead.
 */
public final class FakeClaudeCli {

    static final String RECEIVED = "fake-claude-received.jsonl";
    static final String ARGV = "fake-claude-argv.txt";
    static final String CONTEXT_ASKED = "fake-claude-context-asked.jsonl";

    private FakeClaudeCli() {}

    /** The command that runs the fake with {@code fixture} (a file name of this package), then {@code args}. */
    static List<String> command(String fixture, String... args) {
        List<String> argv = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", Os.isWindows() ? "java.exe" : "java")
                        .toString(),
                "-cp",
                System.getProperty("java.class.path"),
                FakeClaudeCli.class.getName(),
                fixturePath(fixture).toString()));
        argv.addAll(List.of(args));
        return argv;
    }

    static Path fixturePath(String fixture) {
        URL url = FakeClaudeCli.class.getResource(fixture);
        if (url == null) {
            throw new IllegalArgumentException("No fixture " + fixture);
        }
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public static void main(String[] args) throws IOException {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Path cwd = Path.of("").toAbsolutePath();
        Files.writeString(
                cwd.resolve(ARGV),
                String.join("\n", args) + "\n",
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        if (args.length >= 3 && args[1].equals("auth")) {
            out.println("{\"loggedIn\":" + args[2] + ",\"authMethod\":\"oauth_token\"}");
            return;
        }
        ObjectMapper m = new ObjectMapper();
        List<String> fixture = Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8);
        Map<String, String> ids = new HashMap<>(); // recorded request id -> the agent's
        Map<String, String> uuids = new HashMap<>(); // recorded user message uuid -> the agent's
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String raw : fixture) {
            if (raw.isBlank()) {
                continue;
            }
            JsonNode rec = m.readTree(raw);
            JsonNode line = rec.path("line");
            if (rec.path("dir").asText().equals("in")) {
                String got = in.readLine();
                while (got != null && !isContextAsk(line) && !got.isBlank() && isContextAsk(m.readTree(got))) {
                    Files.writeString(
                            cwd.resolve(CONTEXT_ASKED),
                            got + "\n",
                            StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE,
                            StandardOpenOption.APPEND);
                    got = in.readLine(); // not in this fixture: unanswered, the next line is the one it waits for
                }
                if (got == null) {
                    return; // the agent closed our input: the session is over
                }
                Files.writeString(
                        cwd.resolve(RECEIVED),
                        got + "\n",
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
                JsonNode received = m.readTree(got);
                if (line.path("type").asText().equals("control_request")) {
                    ids.put(
                            line.path("request_id").asText(),
                            received.path("request_id").asText());
                } else if (line.path("type").asText().equals("user")
                        && line.hasNonNull("uuid")
                        && received.hasNonNull("uuid")) {
                    uuids.put(line.get("uuid").asText(), received.get("uuid").asText());
                }
                continue;
            }
            JsonNode write = line;
            if (line.path("type").asText().equals("control_response")) {
                String recorded = line.path("response").path("request_id").asText();
                String actual = ids.get(recorded);
                if (actual != null) {
                    ObjectNode copy = line.deepCopy();
                    ((ObjectNode) copy.path("response")).put("request_id", actual);
                    write = copy;
                }
            }
            String text = write.toString().replace("${CWD}", jsonEscaped(cwd.toString()));
            for (Map.Entry<String, String> u : uuids.entrySet()) {
                text = text.replace(u.getKey(), u.getValue()); // the echo and the result name the agent's uuids
            }
            out.println(text);
        }
        String more;
        while ((more = in.readLine()) != null) {
            // the session stays open until the agent closes it, as the real CLI does between turns
            if (!more.isBlank() && isContextAsk(m.readTree(more))) {
                Files.writeString(
                        cwd.resolve(CONTEXT_ASKED),
                        more + "\n",
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            }
        }
    }

    /** Whether {@code line} is the agent's {@code get_context_usage} control request. */
    private static boolean isContextAsk(JsonNode line) {
        return line.path("type").asText().equals("control_request")
                && line.path("request").path("subtype").asText().equals("get_context_usage");
    }

    private static String jsonEscaped(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
