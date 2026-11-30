package ci;

import static lib.Assert.assertContains;
import static lib.Assert.assertEquals;
import static lib.Assert.assertNotContains;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lib.TempDir;
import lib.Test;

class MutationFloorsTest implements AutoCloseable {

    private final TempDir dir = new TempDir();
    private final Path report = dir.resolve("mutations.xml");

    MutationFloorsTest() throws IOException {
        Files.writeString(report, """
                <?xml version="1.0" encoding="UTF-8"?>
                <mutations partial="true">
                %s%s%s%s%s
                </mutations>
                """.formatted(
                mutation("a.b.X", "KILLED"),
                mutation("a.b.X", "SURVIVED"),
                mutation("a.b.Y", "TIMED_OUT"),
                mutation("a.b.Y", "NO_COVERAGE"),
                mutation("a.c.Z", "SURVIVED")));
    }

    private static String mutation(String type, String status) {
        return "<mutation detected='x' status='" + status + "'><mutatedClass>" + type + "</mutatedClass></mutation>\n";
    }

    @Override
    public void close() {
        dir.close();
    }

    @Test
    void strengthIsCaughtOverCoveredPerPackage() {
        var scores = MutationFloors.scores(report);
        assertEquals(new MutationFloors.Score(4, 3, 2), scores.get("a.b"));
        assertEquals(new MutationFloors.Score(1, 1, 0), scores.get("a.c"));
        assertEquals(2.0 / 3, scores.get("a.b").strength());
    }

    @Test
    void aPackageBelowItsFloorFails() {
        var scores = MutationFloors.scores(report);
        var out = new ByteArrayOutputStream();
        int code = MutationFloors.check(scores, Map.of("a.b", 0.70), new PrintStream(out, true, StandardCharsets.UTF_8));
        assertEquals(1, code);
        assertContains(out.toString(StandardCharsets.UTF_8), "::error title=Mutation floor::a.b");
    }

    @Test
    void floorsMetOrMissingPass() {
        var scores = MutationFloors.scores(report);
        var out = new ByteArrayOutputStream();
        int code = MutationFloors.check(scores, Map.of("a.b", 0.66), new PrintStream(out, true, StandardCharsets.UTF_8));
        assertEquals(0, code);
        assertNotContains(out.toString(StandardCharsets.UTF_8), "::error");
    }

    @Test
    void measuredFloorsSitThreePointsBelow() {
        var floors = MutationFloors.measure(MutationFloors.scores(report));
        assertEquals(0.63, floors.get("a.b"));
        assertEquals(0.0, floors.get("a.c"));
    }

    @Test
    void floorsFileSkipsCommentsAndRejectsJunk() {
        assertEquals(Map.of("a.b", 0.5), MutationFloors.floors(List.of("# x", "", "a.b 0.50")));
        lib.Assert.assertThrows(IllegalArgumentException.class, () -> MutationFloors.floors(List.of("a.b")));
    }
}
