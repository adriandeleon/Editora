// ACP handshake probe (docs/ade-acp-v2.md, step V0): which protocol version an ACP agent answers, and what it offers
// in `initialize` and `session/new`. It sends no prompt, so no model runs and nothing is billed. Each version gets a
// fresh process: first `initialize` asking for 2 (v2 shape: `capabilities`, `info`), then asking for 1 (v1 shape:
// `clientCapabilities` with fs and terminal). When the v2 request is answered with version 1, the probe repeats a v1
// `initialize` on the same connection, to see whether the agent accepts a second one (decision D3). Then
// `session/new` in a scratch folder with no MCP servers. Every line each side sends is printed.
//
// JDK only, no dependencies:
//   java scripts/probes/AcpProbe.java [--cwd DIR] [--timeout SECONDS] -- codex-acp
//   java scripts/probes/AcpProbe.java -- opencode acp
//
// Side effect: an agent that keeps a session history may list an empty session for DIR (default: a new temp folder).

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

public class AcpProbe {

    static final Pattern ID = Pattern.compile("^\\{.*?\"id\"\\s*:\\s*(\\d+)");
    static final Pattern VERSION = Pattern.compile("\"protocolVersion\"\\s*:\\s*(\\d+)");

    public static void main(String[] args) throws Exception {
        Path cwd = null;
        long timeout = 20;
        int i = 0;
        for (; i < args.length && !args[i].equals("--"); i++) {
            switch (args[i]) {
                case "--cwd" -> cwd = Path.of(args[++i]).toAbsolutePath();
                case "--timeout" -> timeout = Long.parseLong(args[++i]);
                default -> usage();
            }
        }
        if (i >= args.length - 1) {
            usage();
        }
        List<String> command = List.of(Arrays.copyOfRange(args, i + 1, args.length));
        if (cwd == null) {
            cwd = Files.createTempDirectory("acp-probe");
        }
        for (int version : new int[] {2, 1}) {
            System.out.println("==== " + String.join(" ", command) + " — initialize asking for " + version);
            probe(command, cwd, version, timeout);
        }
    }

    static void usage() {
        System.err.println("usage: java AcpProbe.java [--cwd DIR] [--timeout SECONDS] -- <agent command...>");
        System.exit(2);
    }

    static void probe(List<String> command, Path cwd, int version, long timeout) throws Exception {
        Process p = new ProcessBuilder(command).directory(cwd.toFile()).start();
        BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        Thread out = Thread.ofVirtual().start(() -> pump(p.getInputStream(), lines));
        Thread err = Thread.ofVirtual().start(() -> drain(p.getErrorStream()));
        Writer w = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
        try {
            String init = version >= 2 ? initV2() : initV1();
            String answer = call(w, lines, 1, "initialize", init, timeout);
            if (answer == null) {
                return;
            }
            Matcher v = VERSION.matcher(answer);
            boolean error = answer.contains("\"error\"");
            if (version >= 2 && !error && v.find() && v.group(1).equals("1")) {
                System.out.println("-- answered 1 to a v2 request: repeating a v1 initialize on the same connection");
                answer = call(w, lines, 2, "initialize", initV1(), timeout);
                if (answer == null || answer.contains("\"error\"")) {
                    return;
                }
            } else if (error) {
                return;
            }
            Matcher agreed = VERSION.matcher(answer);
            boolean v2 = agreed.find() && agreed.group(1).equals("2");
            System.out.println("-- agreed on version " + (v2 ? 2 : 1));
            String mcp = v2 ? "" : "\"mcpServers\":[],"; // v2 makes mcpServers optional on session/new
            call(w, lines, 3, "session/new", "{" + mcp + "\"cwd\":" + quote(cwd.toString()) + "}", timeout);
        } finally {
            try {
                w.close(); // v2 stdio: the client ends the connection by closing the agent's stdin
            } catch (IOException ignored) {
            }
            if (!p.waitFor(3, TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
            }
            out.join(2000);
            err.interrupt();
        }
    }

    /** Sends a request and prints every line until its answer; agent requests in between get -32601. */
    static String call(Writer w, BlockingQueue<String> lines, int id, String method, String params, long timeout)
            throws Exception {
        String line = "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + params + "}";
        System.out.println(">> " + line);
        w.write(line + "\n");
        w.flush();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeout);
        while (true) {
            String got = lines.poll(Math.max(1, end - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (got == null) {
                System.out.println("-- no answer to " + method + " in " + timeout + " s");
                return null;
            }
            if (got.equals("\u0000EOF")) {
                System.out.println("-- the agent closed its output");
                return null;
            }
            System.out.println("<< " + got);
            Matcher m = ID.matcher(got);
            boolean request = got.contains("\"method\"");
            if (request && m.find()) {
                String reply = "{\"jsonrpc\":\"2.0\",\"id\":" + m.group(1)
                        + ",\"error\":{\"code\":-32601,\"message\":\"probe: not supported\"}}";
                System.out.println(">> " + reply);
                w.write(reply + "\n");
                w.flush();
            } else if (!request && m.find() && m.group(1).equals(String.valueOf(id))) {
                return got;
            }
        }
    }

    static String initV2() {
        return "{\"protocolVersion\":2,\"info\":{\"name\":\"editora-acp-probe\",\"version\":\"0\"},"
                + "\"capabilities\":{\"elicitation\":{\"form\":{},\"url\":{}}}}";
    }

    static String initV1() {
        return "{\"protocolVersion\":1,\"clientInfo\":{\"name\":\"editora-acp-probe\",\"version\":\"0\"},"
                + "\"clientCapabilities\":{\"fs\":{\"readTextFile\":true,\"writeTextFile\":true},\"terminal\":true}}";
    }

    static void pump(InputStream in, BlockingQueue<String> lines) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                lines.add(l);
            }
        } catch (IOException ignored) {
        }
        lines.add("\u0000EOF");
    }

    static void drain(InputStream in) {
        try {
            in.transferTo(OutputStream.nullOutputStream());
        } catch (IOException ignored) {
        }
    }

    static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
