package com.editora.process;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pure parsers behind the Run pane's scan of listening processes, on fixtures of each OS's output. */
class ListeningParsersTest {

    /** A {@code /proc/net/tcp}: a LISTEN row of uid 1000 on 8080, one of uid 0 on 22, an established one, a broken one. */
    static final List<String> PROC_TCP = List.of(
            "  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode",
            "   0: 00000000:1F90 00000000:0000 0A 00000000:00000000 00:00000000 00000000  1000        0 424242 1 0",
            "   1: 00000000:0016 00000000:0000 0A 00000000:00000000 00:00000000 00000000     0        0 1111 1 0",
            "   2: 0100007F:1F90 0100007F:D431 01 00000000:00000000 00:00000000 00000000  1000        0 5555 1 0",
            "   3: garbage");

    /** A {@code /proc/net/tcp6}: a LISTEN row of uid 1000 on 8081 ({@code ::}). */
    static final List<String> PROC_TCP6 = List.of(
            "  sl  local_address                         remote_address                        st tx_queue rx_queue tr"
                    + " tm->when retrnsmt   uid  timeout inode",
            "   0: 00000000000000000000000000000000:1F91 00000000000000000000000000000000:0000 0A 00000000:00000000"
                    + " 00:00000000 00000000  1000        0 777 1 0");

    @Test
    void procNetTcpListsTheUsersListeningSocketsByInode() {
        assertEquals(Map.of(424242L, 8080), ListeningParsers.procNetTcp(PROC_TCP, 1000));
        assertEquals(Map.of(424242L, 8080, 1111L, 22), ListeningParsers.procNetTcp(PROC_TCP, -1), "any user");
        assertEquals(Map.of(777L, 8081), ListeningParsers.procNetTcp(PROC_TCP6, 1000));
        assertTrue(ListeningParsers.procNetTcp(PROC_TCP, 4242).isEmpty(), "another user's sockets are not ours");
        assertTrue(ListeningParsers.procNetTcp(List.of(), 1000).isEmpty());
    }

    @Test
    void anFdLinkIsASocketOnlyAsSocketBracketInode() {
        assertEquals(424242, ListeningParsers.socketInode("socket:[424242]"));
        assertEquals(-1, ListeningParsers.socketInode("/dev/null"));
        assertEquals(-1, ListeningParsers.socketInode("pipe:[12]"));
        assertEquals(-1, ListeningParsers.socketInode("socket:[x]"));
    }

    @Test
    void procCmdlineIsNulSeparated() {
        byte[] raw = "java\0-jar\0app.jar\0".getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of("java", "-jar", "app.jar"), ListeningParsers.procCmdline(raw));
        assertEquals(List.of(), ListeningParsers.procCmdline(new byte[0]), "a zombie has none");
    }

    @Test
    void lsofListeningGroupsPortsByProcess() {
        String out = String.join(
                "\n",
                "p2716091",
                "cjava",
                "f45",
                "n*:8080",
                "f46",
                "n[::1]:8081",
                "p99",
                "cnode",
                "n127.0.0.1:3000",
                "n127.0.0.1:3000",
                "nnonsense");
        assertEquals(Map.of(2716091L, Set.of(8080, 8081), 99L, Set.of(3000)), ListeningParsers.lsofListening(out));
        assertTrue(ListeningParsers.lsofListening("").isEmpty());
    }

    @Test
    void lsofCwdReadsEachProcessFolder() {
        String out = "p2716091\nfcwd\nn/Users/me/app\np99\nfcwd\nn/tmp\n";
        assertEquals(Map.of(2716091L, Path.of("/Users/me/app"), 99L, Path.of("/tmp")), ListeningParsers.lsofCwd(out));
    }

    @Test
    void netstatListeningReadsListeningRowsInAnyLanguage() {
        String english = String.join(
                "\r\n",
                "",
                "Active Connections",
                "",
                "  Proto  Local Address          Foreign Address        State           PID",
                "  TCP    0.0.0.0:8080           0.0.0.0:0              LISTENING       4242",
                "  TCP    [::]:8081              [::]:0                 LISTENING       4242",
                "  TCP    127.0.0.1:52000        127.0.0.1:8080         ESTABLISHED     7",
                "  UDP    0.0.0.0:5353           *:*                                    9");
        assertEquals(Map.of(4242L, Set.of(8080, 8081)), ListeningParsers.netstatListening(english));
        String german = "  TCP    0.0.0.0:3000           0.0.0.0:0              ABHÖREN         77";
        assertEquals(Map.of(77L, Set.of(3000)), ListeningParsers.netstatListening(german), "not by the state's word");
    }

    @Test
    void tabbedCommandLinesArePidThenLine() {
        assertEquals(
                Map.of(4242L, "\"C:\\jdk\\bin\\java.exe\" -jar C:\\app\\target\\app.jar"),
                ListeningParsers.tabbedCommandLines(
                        "4242\t\"C:\\jdk\\bin\\java.exe\" -jar C:\\app\\target\\app.jar\r\n7\t\r\nbad line\n"));
    }

    @Test
    void portOfReadsTheLastColon() {
        assertEquals(8080, ListeningParsers.portOf("*:8080"));
        assertEquals(8080, ListeningParsers.portOf("[::1]:8080"));
        assertEquals(8080, ListeningParsers.portOf("127.0.0.1:8080->127.0.0.1:5000"));
        assertEquals(-1, ListeningParsers.portOf("nocolon"));
        assertEquals(-1, ListeningParsers.portOf("x:"));
        assertEquals(-1, ListeningParsers.portOf("x:99999"));
        assertEquals(-1, ListeningParsers.portOf(null));
    }

    @Test
    void aFolderIsMatchedByPathAndOnWindowsByCommandLine() {
        Path folder = Path.of("/home/me/app");
        assertTrue(ListeningScan.inside(Path.of("/home/me/app"), folder, folder));
        assertTrue(ListeningScan.inside(Path.of("/home/me/app/backend"), folder, folder));
        assertFalse(ListeningScan.inside(Path.of("/home/me/app2"), folder, folder), "a sibling sharing a prefix");
        assertTrue(ListeningScan.inside(Path.of("/real/app"), folder, Path.of("/real/app")), "by the real path too");

        Path win = Path.of("C:\\Users\\me\\app");
        assertTrue(ListeningScan.namesFolder("java -jar C:\\Users\\me\\app\\target\\x.jar", win));
        assertTrue(ListeningScan.namesFolder("\"c:/users/me/APP\"", win), "case-blind, either slash");
        assertFalse(ListeningScan.namesFolder("java -jar C:\\Users\\me\\app2\\x.jar", win));
        assertFalse(ListeningScan.namesFolder("node server.js", win));
        assertFalse(ListeningScan.namesFolder("anything", Path.of("/")), "the root names nothing");
    }

    @Test
    void anOwnerFromAnotherDomainOrUserIsNotMe() {
        assertTrue(NetstatListeningScan.sameUser("DESKTOP-1\\adl", "adl"));
        assertTrue(NetstatListeningScan.sameUser("ADL", "adl"));
        assertFalse(NetstatListeningScan.sameUser("DESKTOP-1\\other", "adl"));
        assertFalse(NetstatListeningScan.sameUser("adl", ""));
    }
}
