package com.editora.ui;

import java.util.List;

import javafx.scene.control.ListView;

import com.editora.diff.DiffEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A review tab lists what a file uses before the file, and hides the generated files behind one toggle; viewed marks
 * stay on the right file while they are hidden.
 */
@Tag("fx")
class ReviewOrderGeneratedFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static PatchReviewPane.Entry entry(String path, String right) {
        String left = "old\n";
        var model = DiffEngine.compute(left, right, DiffEngine.DiffOptions.DEFAULT);
        return new PatchReviewPane.Entry(
                path,
                "M",
                1,
                1,
                new DiffViewerPane(
                        path, "L", "R", "a/" + path, "b/" + path, left, right, model, "Monospaced", 13, true, path));
    }

    private static List<String> listed(PatchReviewPane review) throws Exception {
        return FxTestSupport.callOnFx(
                () -> FxTestSupport.<ListView<PatchReviewPane.Entry>>field(review, "files").getItems().stream()
                        .map(PatchReviewPane.Entry::label)
                        .toList());
    }

    @Test
    void usedFilesComeFirstAndGeneratedFilesWaitBehindTheToggle() throws Exception {
        PatchReviewPane review = FxTestSupport.callOnFx(() -> new PatchReviewPane(
                "Review",
                List.of(
                        entry("src/App.java", "class App { Store s; }\n"),
                        entry("package-lock.json", "{}\n"),
                        entry("src/Store.java", "class Store {}\n"))));
        assertEquals(
                List.of("src/Store.java", "src/App.java", "package-lock.json"),
                review.entries().stream().map(PatchReviewPane.Entry::label).toList());
        assertEquals(List.of("src/Store.java", "src/App.java"), listed(review), "the lock file is hidden");
        assertFalse(FxTestSupport.callOnFx(review::generatedShown));

        FxTestSupport.runOnFx(() -> review.markViewed(1, true)); // App
        FxTestSupport.runOnFx(() -> review.setGeneratedShown(true));
        assertEquals(List.of("src/Store.java", "src/App.java", "package-lock.json"), listed(review));
        assertTrue(FxTestSupport.callOnFx(() -> review.isViewed(1)));
        assertFalse(FxTestSupport.callOnFx(() -> review.isViewed(2)));
        assertEquals(3, review.panes().size(), "the walkthrough still has every file");
    }

    @Test
    void aReviewOfOnlyGeneratedFilesShowsThemAll() throws Exception {
        PatchReviewPane review = FxTestSupport.callOnFx(() ->
                new PatchReviewPane("Review", List.of(entry("package-lock.json", "{}\n"), entry("yarn.lock", "x\n"))));
        assertEquals(2, listed(review).size());
        assertTrue(FxTestSupport.callOnFx(review::generatedShown));
    }
}
