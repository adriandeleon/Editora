package com.editora.collab;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The wire format: every message round-trips, and anything malformed from another machine is refused whole. */
class CollabCodecTest {

    private static final TextOp OP =
            TextOp.builder().retain(3).insert("a\"b\n😀").delete(2).retain(1).build();
    private static final Selection SEL = new Selection(List.of(new Selection.Range(4, 4), new Selection.Range(9, 2)));

    @Test
    void everyMessageRoundTrips() throws Exception {
        List<CollabMessage> all = List.of(
                new CollabMessage.Submit("src/A.java", 7, 3, OP, SEL),
                new CollabMessage.Submit("src/A.java", 7, 4, OP, null),
                new CollabMessage.Ack("d", 8),
                new CollabMessage.Edit("d", 9, "ana", OP, SEL),
                new CollabMessage.Edit("d", 9, "ana", OP, null),
                new CollabMessage.Presence("d", 9, "ben", SEL),
                new CollabMessage.Snapshot("d", 0, ""),
                new CollabMessage.Snapshot("d", 12, "whole\ntext 😀"),
                new CollabMessage.Resync("d"),
                new CollabMessage.Gone("d", "ana"),
                new CollabMessage.Rejoin("d", 12),
                new CollabMessage.Resumed("d", 15),
                new CollabMessage.Ended("d"));
        for (CollabMessage m : all) {
            assertEquals(m, CollabCodec.decode(CollabCodec.encode(m)), m.toString());
        }
    }

    @Test
    void theOperationIsTheOtJsShape() {
        String json = CollabCodec.encode(new CollabMessage.Submit("d", 1, 1, OP, null));
        assertEquals("{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[3,\"a\\\"b\\n😀\",-2,1]}", json);
    }

    @Test
    void malformedMessagesAreRefused() {
        List<String> bad = List.of(
                "",
                "not json",
                "[]",
                "{}",
                "{\"t\":\"submit\"}",
                "{\"t\":\"nope\",\"d\":\"d\"}",
                "{\"t\":\"ack\",\"d\":\"\",\"r\":1}",
                "{\"t\":\"ack\",\"d\":\"d\",\"r\":-1}",
                "{\"t\":\"ack\",\"d\":\"d\",\"r\":1.5}",
                "{\"t\":\"ack\",\"d\":\"d\",\"r\":\"1\"}",
                "{\"t\":\"ack\",\"d\":\"d\",\"r\":99999999999}",
                "{\"t\":\"ack\",\"d\":\"" + "x".repeat(CollabMessage.MAX_ID + 1) + "\",\"r\":1}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":{}}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[0]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[\"\"]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[1.5]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[[1]]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[-2147483648]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[2147483647,2147483647]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[\"\\ud83d\"]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[1],\"sel\":[]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[1],\"sel\":[[1]]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[1],\"sel\":[[-1,0]]}",
                "{\"t\":\"presence\",\"d\":\"d\",\"r\":1,\"p\":\"x\"}",
                "{\"t\":\"edit\",\"d\":\"d\",\"r\":1,\"op\":[1]}",
                "{\"t\":\"snapshot\",\"d\":\"d\",\"r\":1}",
                "{\"t\":\"gone\",\"d\":\"d\"}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":0,\"op\":[1]}",
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1.5,\"op\":[1]}",
                "{\"t\":\"rejoin\",\"d\":\"d\"}",
                // COLLAB-1: the editor keeps lines with \n only; a carriage return would change the length.
                "{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[\"x\\r\\ny\",1]}",
                "{\"t\":\"edit\",\"d\":\"d\",\"r\":1,\"p\":\"x\",\"op\":[\"\\r\"]}",
                "{\"t\":\"snapshot\",\"d\":\"d\",\"r\":1,\"text\":\"a\\r\\nb\"}");
        for (String json : bad) {
            assertThrows(CollabCodec.MalformedMessageException.class, () -> CollabCodec.decode(json), json);
        }
    }

    @Test
    void tooManyPartsAreRefused() {
        StringBuilder json = new StringBuilder("{\"t\":\"submit\",\"d\":\"d\",\"r\":1,\"s\":1,\"op\":[");
        for (int i = 0; i <= CollabCodec.MAX_PARTS; i++) {
            json.append(i == 0 ? "" : ",").append(i % 2 == 0 ? "1" : "\"x\"");
        }
        json.append("]}");
        assertThrows(CollabCodec.MalformedMessageException.class, () -> CollabCodec.decode(json.toString()));
    }
}
