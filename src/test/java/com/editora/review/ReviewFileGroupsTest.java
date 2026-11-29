package com.editora.review;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.review.ReviewFileGroups.Group.CONFIG;
import static com.editora.review.ReviewFileGroups.Group.DOCS;
import static com.editora.review.ReviewFileGroups.Group.GENERATED;
import static com.editora.review.ReviewFileGroups.Group.SOURCE;
import static com.editora.review.ReviewFileGroups.Group.TESTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ReviewFileGroups}: what kind of file a path is, the review order, and the walkthrough prompt. */
class ReviewFileGroupsTest {

    @Test
    void eachPathHasItsKind() {
        assertEquals(SOURCE, ReviewFileGroups.classify("src/main/java/com/x/Foo.java"));
        assertEquals(TESTS, ReviewFileGroups.classify("src/test/java/com/x/FooTest.java"));
        assertEquals(TESTS, ReviewFileGroups.classify("web/app.spec.ts"));
        assertEquals(TESTS, ReviewFileGroups.classify("pkg/thing_test.go"));
        assertEquals(TESTS, ReviewFileGroups.classify("tests/test_parse.py"));
        assertEquals(CONFIG, ReviewFileGroups.classify("pom.xml"));
        assertEquals(CONFIG, ReviewFileGroups.classify(".github/workflows/ci.yml"));
        assertEquals(CONFIG, ReviewFileGroups.classify("src/main/resources/app.properties"));
        assertEquals(DOCS, ReviewFileGroups.classify("README.md"));
        assertEquals(DOCS, ReviewFileGroups.classify("docs\\guide\\intro.txt"), "a Windows path too");
        assertEquals(GENERATED, ReviewFileGroups.classify("package-lock.json"));
        assertEquals(GENERATED, ReviewFileGroups.classify("web/dist/app.min.js"));
        assertEquals(GENERATED, ReviewFileGroups.classify("go.sum"));
        assertEquals(SOURCE, ReviewFileGroups.classify("src/Contest.java"), "a name with 'test' inside is source");
    }

    @Test
    void theOrderIsByKindThenAsTheyCame() {
        List<String> paths = List.of("yarn.lock", "b/BTest.java", "README.md", "a/A.java", "pom.xml", "c/C.java");
        assertEquals(List.of(3, 5, 1, 4, 2, 0), ReviewFileGroups.order(paths));
    }

    @Test
    void whatAFileUsesComesBeforeItWithinItsKind() {
        List<String> paths = List.of("src/App.java", "README.md", "src/Service.java", "src/Store.java");
        List<String> texts =
                List.of("class App { Service s; }", "App and Service", "class Service { Store st; }", "class Store {}");
        // Store is used by Service, Service by App; the README stays in its own group, after the source.
        assertEquals(List.of(3, 2, 0, 1), ReviewFileGroups.order(paths, texts));
    }

    @Test
    void unrelatedFilesAndCyclesKeepTheirOrder() {
        List<String> paths = List.of("src/Alpha.java", "src/Beta.java", "src/Gamma.java");
        assertEquals(
                List.of(0, 1, 2),
                ReviewFileGroups.order(paths, List.of("class Alpha {}", "class Beta {}", "class Gamma {}")));
        assertEquals(
                List.of(1, 0, 2),
                ReviewFileGroups.order(paths, List.of("Beta", "Alpha", "class Gamma {}")),
                "Alpha and Beta use each other: one is read before the other, and Gamma stays where it was");
        assertEquals(
                List.of(0, 1),
                ReviewFileGroups.order(List.of("working.txt", "new.txt"), List.of("new working", "brand new")),
                "plain text that names another file is prose, not a dependency");
    }

    @Test
    void aNameCountsOnlyAsAWholeWordOfThreeOrMoreCharacters() {
        assertTrue(ReviewFileGroups.mentions("new Store()", "Store"));
        assertTrue(!ReviewFileGroups.mentions("new StoreFactory()", "Store"));
        assertTrue(!ReviewFileGroups.mentions("my_Store", "Store"));
        List<String> paths = List.of("src/Main.go", "src/io.go");
        assertEquals(List.of(0, 1), ReviewFileGroups.order(paths, List.of("io.Read()", "package io")), "too short");
    }

    @Test
    void aBigReviewKeepsThePlainOrder() {
        List<String> paths = new java.util.ArrayList<>();
        List<String> texts = new java.util.ArrayList<>();
        for (int i = ReviewFileGroups.DEPENDENCY_MAX_FILES; i >= 0; i--) {
            paths.add("src/F" + i + ".java");
            texts.add("F" + (i - 1));
        }
        assertEquals(ReviewFileGroups.order(paths), ReviewFileGroups.order(paths, texts));
    }

    @Test
    void theWalkthroughAsksForASummaryRiskAndOrderAndSaysWhatWasLeftOut() {
        String p = ReviewFileGroups.walkthroughPrompt(List.of("--- a\n+++ b\n@@ -1 +1 @@\n-x\n+y\n"), 2);
        assertTrue(p.startsWith("Walk me through this change set"), p);
        assertTrue(p.contains("```diff\n--- a\n"), p);
        assertTrue(p.contains("Do not change any file."), p);
        assertTrue(p.contains("2 more file(s) left out"), p);
    }
}
