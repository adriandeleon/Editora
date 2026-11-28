package com.editora.dap;

import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The stderr tail of a stdio debug adapter. Until this test, its lines were covered only when some real adapter
 * in another test happened to write to stderr in time, so {@code com.editora.dap}'s coverage moved from run to run
 * and fell under its floor on a pull request that did not touch the package.
 */
class AdapterStderrTest {

    @Test
    void blankLinesAreDroppedAndLongOnesCut() {
        AdapterStderr tail = new AdapterStderr();
        tail.add(null);
        tail.add("   ");
        tail.add("x".repeat(AdapterStderr.MAX_LINE_CHARS + 10));
        assertEquals("x".repeat(AdapterStderr.MAX_LINE_CHARS) + "…", tail.text());
    }

    /** The bytes of {@code text}, as an Erlang VM writes a binary in a term: {@code 104,105}. */
    private static String bytes(String text) {
        StringBuilder out = new StringBuilder();
        for (byte b : text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            out.append(out.isEmpty() ? "" : ",").append(b & 0xff);
        }
        return out.toString();
    }

    @Test
    void anErlangBootFailureKeepsItsReasonReadable() {
        // ElixirLS's debug adapter dying while it boots (CI, ElixirLS 0.31.1): five characters a letter, the 500
        // kept said only "exited in: GenServer.call(ElixirLS.DebugAdapter.Output, {:send_event, %GenDAP.Events.Ou…",
        // never what was being written. As text, what was written is in the line.
        String reason = "** (EXIT from #PID<0.95.0>) exited in: GenServer.call(ElixirLS.DebugAdapter.Output,"
                + " {:send_event, %GenDAP.Events.OutputEvent{body: %{output: \"Waiting for lock\\n\", category:"
                + " \"stderr\"}, event: \"output\", type: \"event\", seq: nil}}, :infinity)\n    ** (EXIT) no process";
        AdapterStderr tail = new AdapterStderr();
        tail.add("Runtime terminating during boot ({badarg,[{io,put_chars,[standard_error,[<<" + bytes(reason)
                + ">>]],[{file,\"io.erl\"}]}]})");
        String kept = tail.text();
        assertTrue(kept.contains("output: \\\"Waiting for lock\\\\n\\\", category: \\\"stderr\\\""), kept);
        assertTrue(kept.startsWith("Runtime terminating during boot ({badarg,[{io,put_chars,[standard_error,[<<\"**"));
    }

    @Test
    void aBinaryTheVmCutOffIsTextUpToTheCut() {
        // CI's line ended inside the binary: the VM cuts the reason it dies of at about a thousand characters
        String reason = "** (EXIT from #PID<0.95.0>) exited in: GenServer.call(ElixirLS.DebugAdapter.Output, é";
        String line = "Runtime terminating during boot ({badarg,[{io,put_chars,[standard_error,[<<" + bytes(reason);
        assertEquals(
                "Runtime terminating during boot ({badarg,[{io,put_chars,[standard_error,[<<\"** (EXIT from"
                        + " #PID<0.95.0>) exited in: GenServer.call(ElixirLS.DebugAdapter.Output, …",
                AdapterStderr.erlangText(line.substring(0, line.length() - 2)), // "195,1": é cut, and its last value
                "the last value may be cut, and the character it began is left out");
        assertEquals("<<\"hi…", AdapterStderr.erlangText("<<104,105,"));
    }

    @Test
    void bytesThatAreNotTextStayBytes() {
        assertEquals("<<255,0>> and <<1,2>>", AdapterStderr.erlangText("<<255,0>> and <<1,2>>"));
        assertEquals("<<\"hi\">> <<300,1>>", AdapterStderr.erlangText("<<104,105>> <<300,1>>"));
        assertEquals("no binaries", AdapterStderr.erlangText("no binaries"));
    }

    @Test
    void onlyTheLastLinesAreKeptOldestFirst() {
        AdapterStderr tail = new AdapterStderr();
        for (int i = 1; i <= AdapterStderr.MAX_LINES + 5; i++) {
            tail.add("line " + i);
        }
        String[] kept = tail.text().split("\n");
        assertEquals(AdapterStderr.MAX_LINES, kept.length);
        assertEquals("line 6", kept[0]);
        assertEquals("line " + (AdapterStderr.MAX_LINES + 5), kept[kept.length - 1]);
    }

    @Test
    void theSuffixIsEmptyWhenTheAdapterSaidNothing() {
        assertEquals("", AdapterStderr.suffix(null));
        assertEquals("", AdapterStderr.suffix(new AdapterStderr()));
        AdapterStderr tail = new AdapterStderr();
        tail.add("boom");
        assertEquals("\nboom", AdapterStderr.suffix(tail));
    }

    @Test
    void drainReadsAProcesssStandardError() throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-version").start(); // the version goes to stderr
        AdapterStderr tail = AdapterStderr.drain(process);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "java -version exits");
        Await.holdsWithin(() -> !tail.text().isEmpty(), Duration.ofSeconds(30));
        assertTrue(tail.text().contains("version"), tail.text());
    }
}
