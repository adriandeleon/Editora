package com.editora.collab;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What arrives before a session: frames on the stream, invitation links and tokens, and the handshake. */
class HandshakeAndInviteTest {

    // ---- frames ---------------------------------------------------------------------------------------------

    @Test
    void framesRoundTripAndAnEndBetweenFramesIsClean() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Frames.write(out, "one");
        Frames.write(out, "");
        Frames.write(out, "drei 😀");
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertEquals("one", Frames.read(in, 100));
        assertEquals("", Frames.read(in, 100), "an empty frame is a heartbeat");
        assertEquals("drei 😀", Frames.read(in, 100));
        assertNull(Frames.read(in, 100), "the stream ended between frames");
    }

    @Test
    void aFrameLongerThanTheLimitIsRefusedBeforeItIsRead() {
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[] {0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff});
        assertThrows(IOException.class, () -> Frames.read(in, 1024));
        ByteArrayInputStream cut = new ByteArrayInputStream(new byte[] {0, 0, 0, 10, 'a', 'b'});
        assertThrows(EOFException.class, () -> Frames.read(cut, 1024), "the stream ended inside a frame");
        assertThrows(EOFException.class, () -> Frames.read(new ByteArrayInputStream(new byte[] {0, 0}), 1024));
    }

    // ---- invitations ----------------------------------------------------------------------------------------

    private static final String FP = "ab".repeat(32);
    private static final String TOKEN = "AbCdEfGhIjKlMnOpQrStUv";

    @Test
    void anInvitationRoundTripsThroughItsLink() {
        Invite i = new Invite("192.168.1.20", 41_234, FP, TOKEN, "Hana Ölçer & co");
        assertEquals(i, Invite.parse("  " + i.toLink() + "\n"));
        Invite v6 = new Invite("[fe80::1]", 8080, FP, TOKEN, "Hana");
        assertEquals(v6, Invite.parse(v6.toLink()));
    }

    @Test
    void aMalformedLinkIsRefused() {
        String good = new Invite("host.example", 4000, FP, TOKEN, "Hana").toLink();
        List<String> bad = List.of(
                "",
                "https://example.com",
                good.replace("editora://", "editor://"),
                good.replace("&t=" + TOKEN, ""),
                good.replace("p=4000", "p=99999"),
                good.replace("p=4000", "p=x"),
                good.replace(FP, FP.toUpperCase()),
                good.replace(FP, FP.substring(2)),
                good.replace(TOKEN, "short"),
                good.replace("h=host.example", "h=evil.example%2Fpath"),
                good.replace("h=host.example", "h=a b"),
                good + "&t=" + TOKEN,
                good + "&" + "x".repeat(5_000));
        for (String link : bad) {
            assertThrows(IllegalArgumentException.class, () -> Invite.parse(link), link);
        }
    }

    @Test
    void aTokenIsGoodOnceAndOnlyUntilItExpires() {
        AtomicLong now = new AtomicLong(1_000);
        InviteBook book = new InviteBook(now::get);
        String a = book.issue();
        String b = book.issue();
        assertNotEquals(a, b);
        assertTrue(book.redeem(a));
        assertFalse(book.redeem(a), "spent");
        assertFalse(book.redeem("AAAAAAAAAAAAAAAAAAAAAA"), "never issued");
        now.addAndGet(InviteBook.LIFETIME.toMillis() + 1);
        assertFalse(book.redeem(b), "expired");
        String c = book.issue();
        book.revokeAll();
        assertFalse(book.redeem(c), "revoked when sharing stops");
        assertTrue(new Invite("h", 1, FP, book.issue(), "n").token().length() >= 22, "128 bits, as a link carries it");
    }

    // ---- the handshake --------------------------------------------------------------------------------------

    @Test
    void everyHandshakeMessageRoundTrips() throws Exception {
        List<Handshake> all = List.of(
                new Handshake.Hello(1, "Ana", "ssh-ed25519 AAAA", TOKEN, null),
                new Handshake.Hello(1, "Ana", "ssh-ed25519 AAAA", null, "c2VjcmV0"),
                new Handshake.Challenge("bm9uY2U=", "Hana"),
                new Handshake.Proof("ssh-ed25519", "c2ln"),
                new Handshake.Welcome("Ana (2)", Handshake.VIEWER, "notes.txt", false, "c2VjcmV0", true),
                new Handshake.Welcome("Ana", Handshake.EDITOR, "editora", true, "c2VjcmV0", false),
                new Handshake.Refused(Handshake.REFUSED_TOKEN));
        for (Handshake m : all) {
            assertEquals(m, Handshake.decode(Handshake.encode(m)), m.toString());
        }
    }

    @Test
    void aMalformedHandshakeIsRefused() {
        List<String> bad = List.of(
                "",
                "{}",
                "{\"t\":\"hello\",\"v\":1,\"name\":\"Ana\",\"key\":\"k\"}", // neither token nor resume
                "{\"t\":\"hello\",\"v\":1,\"name\":\"Ana\",\"key\":\"k\",\"token\":\"t\",\"resume\":\"r\"}", // both
                "{\"t\":\"hello\",\"v\":\"1\",\"name\":\"Ana\",\"key\":\"k\",\"token\":\"t\"}",
                "{\"t\":\"hello\",\"v\":1,\"name\":\" \",\"key\":\"k\",\"token\":\"t\"}",
                "{\"t\":\"hello\",\"v\":1,\"name\":\"Ana\",\"key\":\"" + "k".repeat(9_000) + "\",\"token\":\"t\"}",
                "{\"t\":\"challenge\",\"nonce\":\"not base64!\",\"host\":\"h\"}",
                "{\"t\":\"proof\",\"alg\":\"ssh-ed25519\"}",
                "{\"t\":\"welcome\",\"peer\":\"p\",\"role\":\"owner\",\"d\":\"d\",\"resume\":\"cg==\",\"resumed\":false}",
                "{\"t\":\"welcome\",\"peer\":\"p\",\"role\":\"editor\",\"d\":\"d\",\"resume\":\"cg==\"}",
                "{\"t\":\"welcome\",\"peer\":\"p\",\"role\":\"editor\",\"d\":\"d\",\"resume\":\"cg==\",\"resumed\":false}", // no project flag
                "{\"t\":\"nope\"}");
        for (String json : bad) {
            assertThrows(CollabCodec.MalformedMessageException.class, () -> Handshake.decode(json), json);
        }
    }

    @Test
    void theProofDataBindsEveryPartUnambiguously() {
        byte[] nonce = {1, 2, 3};
        byte[] base = Handshake.proofData(nonce, FP, "Ana", "key");
        assertArrayEquals(base, Handshake.proofData(nonce, FP, "Ana", "key"));
        assertFalse(java.util.Arrays.equals(base, Handshake.proofData(new byte[] {1, 2, 4}, FP, "Ana", "key")));
        assertFalse(java.util.Arrays.equals(base, Handshake.proofData(nonce, "cd".repeat(32), "Ana", "key")));
        assertFalse(java.util.Arrays.equals(base, Handshake.proofData(nonce, FP, "Ann", "key")));
        // Moving a character from the name to the key does not give the same bytes.
        assertFalse(java.util.Arrays.equals(
                Handshake.proofData(nonce, FP, "Anak", "ey"), Handshake.proofData(nonce, FP, "Ana", "key")));
    }
}
