package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.text.SearchMatcher;
import com.editora.text.SearchMatches;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end (headless-FX) coverage of the find bar's replace paths, against a real {@link EditorBuffer}.
 *
 * <p>These exist because the replace logic is not reachable from a pure test — and because the
 * capture-group defect they pin was silent: {@code Matcher.quoteReplacement} made {@code $1} land in the
 * buffer verbatim while the identical query in Find-in-Files substituted correctly.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FindReplaceBarFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A find bar wired to a real buffer, both parented in a scene so focus/layout calls are safe. */
    private static final class Harness {
        EditorBuffer buffer;
        FindReplaceBar bar;
        final List<String> statuses = new ArrayList<>();

        String content() {
            return buffer.getContent();
        }

        String lastStatus() {
            return statuses.isEmpty() ? "" : statuses.get(statuses.size() - 1);
        }

        void query(String find, String replace) {
            FindReplaceBar b = bar;
            FxTestSupport.<TextField>field(b, "findField").setText(find);
            FxTestSupport.<TextField>field(b, "replaceField").setText(replace);
        }

        void toggle(String name, boolean on) {
            FxTestSupport.<CheckBox>field(bar, name).setSelected(on);
        }

        boolean toggled(String name) {
            return FxTestSupport.<CheckBox>field(bar, name).isSelected();
        }

        CodeArea area() {
            return buffer.getFocusedArea();
        }
    }

    private Harness harness(String text) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Harness h = new Harness();
            h.buffer = new EditorBuffer();
            h.buffer.setContent(text);
            h.bar = new FindReplaceBar(() -> h.buffer, h.statuses::add);
            h.bar.searchOn(Runnable::run, Runnable::run, SearchMatcher.DEFAULT_PAGE); // in place
            VBox root = new VBox(h.bar, h.buffer.getNode());
            new Scene(root, 800, 600);
            return h;
        });
    }

    /**
     * Each window's bar searches on its own thread: one thread served every window, so a long Replace All in one held
     * up Find in the others (core editor review 2026-11-29).
     */
    @Test
    void aLongSearchInOneWindowDoesNotHoldUpAnother() throws Exception {
        Harness one = harness("a");
        Harness two = harness("b");
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch ran = new java.util.concurrent.CountDownLatch(1);
        one.bar.searchPool().execute(() -> {
            try {
                release.await(30, java.util.concurrent.TimeUnit.SECONDS); // a long Replace All
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            two.bar.searchPool().execute(ran::countDown);
            assertTrue(ran.await(10, java.util.concurrent.TimeUnit.SECONDS), "the other window's search ran meanwhile");
        } finally {
            release.countDown();
        }
    }

    /** Startup R3: a window's bar starts hidden, so its controls are built when it is first shown, not with it. */
    @Test
    void theControlsAreBuiltOnTheFirstShow() throws Exception {
        Harness h = harness("one two one");
        FxTestSupport.runOnFx(() -> {
            assertTrue(h.bar.getChildren().isEmpty(), "nothing is built for a bar that was never shown");
            h.bar.show(false);
            assertFalse(h.bar.getChildren().isEmpty(), "the first show builds the controls");
            int built = h.bar.lookupAll(".find-bar-icon").size();
            h.bar.hideBar();
            h.bar.show(false);
            assertEquals(built, h.bar.lookupAll(".find-bar-icon").size(), "a second show builds nothing again");
        });
    }

    /** AI: Regex from Description: the bar's AI button shows while AI is available, and showWith fills the query. */
    @Test
    void theAiRegexButtonAndShowWith() throws Exception {
        Harness h = harness("2026-12 and 2025-01");
        int[] ran = {0};
        FxTestSupport.runOnFx(() -> {
            h.bar.setAiRegexAction(() -> ran[0]++);
            h.bar.ensureBuilt();
            javafx.scene.control.Button ai = (javafx.scene.control.Button) h.bar.lookup(".find-bar-ai");
            assertFalse(ai.isVisible(), "hidden while AI is not available");
            h.bar.setAiAvailable(true);
            assertTrue(ai.isVisible());
            ai.fire();
            assertEquals(1, ran[0]);

            h.bar.showWith("\\d{4}-\\d{2}", true);
            assertTrue(h.toggled("regex"));
            assertEquals(
                    "\\d{4}-\\d{2}",
                    FxTestSupport.<TextField>field(h.bar, "findField").getText());
        });
    }

    @Test
    void navigationAndCloseActionsAreNamedIconButtons() throws Exception {
        Harness h = harness("one two");
        FxTestSupport.runOnFx(() -> {
            h.bar.ensureBuilt(); // its controls are built on its first show
            // The bar nests its controls in wrapping groups, so look through the whole subtree.
            List<Button> iconButtons = h.bar.lookupAll(".find-bar-icon").stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .toList();

            assertEquals(4, iconButtons.size(), "Previous, Next, Close and the (hidden) AI regex button");
            for (Button button : iconButtons) {
                assertTrue(button.getText() == null || button.getText().isEmpty());
                assertNotNull(button.getGraphic());
                assertNotNull(ControlNames.tipText(button));
                assertFalse(button.getAccessibleText().isBlank());
                assertEquals(button.getAccessibleText(), ControlNames.tipText(button));
            }
        });
    }

    /** Enter steps forward from the field; Shift+Enter steps back, with no button and no command needed. */
    @Test
    void shiftEnterInTheFindFieldStepsToThePreviousMatch() throws Exception {
        Harness h = harness("ab ab ab");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false); // caret at 0: the bar anchors on the first match
            h.query("ab", ""); // selects the first one
            TextField field = FxTestSupport.field(h.bar, "findField");
            h.bar.findNext();
            h.bar.findNext();
            int forward = h.area().getSelection().getStart();
            assertEquals(6, forward, "the third match is the selected one");
            Event.fireEvent(
                    field, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, true, false, false, false));
            int back = h.area().getSelection().getStart();
            assertEquals(3, back, "Shift+Enter steps back to the second match");
            assertEquals("ab", h.area().getSelectedText());
        });
    }

    // --- capture groups (the reported defect) ---

    @Test
    void replaceAllExpandsCaptureGroupsInRegexMode() throws Exception {
        Harness h = harness("foo_bar");
        FxTestSupport.runOnFx(() -> {
            h.query("(\\w+)_(\\w+)", "$2-$1");
            h.toggle("regex", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("bar-foo", h.content());
    }

    @Test
    void replaceCurrentExpandsCaptureGroupsInRegexMode() throws Exception {
        Harness h = harness("foo_bar");
        FxTestSupport.runOnFx(() -> {
            h.query("(\\w+)_(\\w+)", "$2-$1");
            h.toggle("regex", true);
            h.area().selectRange(0, 7); // the whole match, as navigating to it would leave things
            h.bar.replaceCurrentMatch();
        });
        assertEquals("bar-foo", h.content());
    }

    /** {@code \n} and {@code \t} in a regex replacement are a newline and a tab (core editor review, finding 11). */
    @Test
    void aRegexReplacementWritesNewlinesAndTabs() throws Exception {
        Harness h = harness("a, b, c");
        FxTestSupport.runOnFx(() -> {
            h.query(", ", ",\\n\\t");
            h.toggle("regex", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("a,\n\tb,\n\tc", h.content());

        Harness one = harness("a, b");
        FxTestSupport.runOnFx(() -> {
            one.query(", ", "\\\\n\\n");
            one.toggle("regex", true);
            one.area().selectRange(1, 3);
            one.bar.replaceCurrentMatch();
        });
        assertEquals("a\\n\nb", one.content(), "an escaped backslash stays one");
    }

    @Test
    void replaceCurrentEvaluatesLookbehindAgainstTheWholeDocument() throws Exception {
        Harness h = harness("prefix foo");
        FxTestSupport.runOnFx(() -> {
            h.query("(?<=prefix )foo", "bar");
            h.toggle("regex", true);
            h.area().selectRange(7, 10);
            h.bar.replaceCurrentMatch();
        });
        assertEquals("prefix bar", h.content());
    }

    @Test
    void replaceCurrentDoesNotReplaceAnArbitrarySelection() throws Exception {
        Harness h = harness("foo bar");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "changed");
            h.area().selectRange(4, 7);
            h.bar.replaceCurrentMatch();
        });
        assertEquals("foo bar", h.content());
    }

    @Test
    void replacementCommandsRespectReadOnlyBuffers() throws Exception {
        Harness h = harness("foo foo");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "bar");
            h.buffer.setViewMode(true);
            h.area().selectRange(0, 3);
            h.bar.replaceCurrentMatch();
            h.bar.replaceAllMatches();
        });
        assertEquals("foo foo", h.content());
    }

    @Test
    void wholeWordDoesNotShiftUserGroupNumbers() throws Exception {
        // whole-word wraps the query as \b(?:…)\b — a *non*-capturing group, so $1 is still the user's
        Harness h = harness("say foo_bar now");
        FxTestSupport.runOnFx(() -> {
            h.query("(\\w+)_(\\w+)", "$2-$1");
            h.toggle("regex", true);
            h.toggle("wholeWord", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("say bar-foo now", h.content());
    }

    @Test
    void dollarStaysLiteralInLiteralMode() throws Exception {
        Harness h = harness("foo_bar");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "$1");
            h.toggle("regex", false);
            h.bar.replaceAllMatches();
        });
        assertEquals("$1_bar", h.content());
    }

    @Test
    void invalidGroupReferenceLeavesTheBufferUntouched() throws Exception {
        Harness h = harness("foo_bar");
        FxTestSupport.runOnFx(() -> {
            h.query("(\\w+)_(\\w+)", "$9"); // only two groups exist
            h.toggle("regex", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("foo_bar", h.content(), "a bad group reference must not half-rewrite the buffer");
        assertFalse(h.lastStatus().isBlank(), "the failure must be reported");
    }

    @Test
    @org.junit.jupiter.api.Timeout(10)
    void catastrophicRegexInReplaceAllAbortsInsteadOfHanging() throws Exception {
        // (.*a){30} over 30 'a's catastrophically backtracks (~9 s unbounded on this JDK — the same case
        // SearchMatcherTest pins for the search path). The incremental search is already time-budgeted; this
        // pins that Replace All shares the same guard rather than freezing the FX thread — the buffer is left
        // untouched and a timeout status is reported. The @Timeout turns a regression (an unbounded walk) into
        // a failing test instead of a hung run.
        String content = "a".repeat(30);
        Harness h = harness(content);
        FxTestSupport.runOnFx(() -> {
            h.query("(.*a){30}", "X");
            h.toggle("regex", true);
            h.bar.replaceAllMatches();
        });
        assertEquals(content, h.content(), "a pathological pattern must not modify the buffer");
        assertEquals(Messages.tr("find.replaceTimeout"), h.lastStatus());
    }

    // --- preserve case ---

    @Test
    void preserveCaseFollowsEachMatchesCasing() throws Exception {
        Harness h = harness("FOO foo Foo");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "bar");
            h.toggle("preserveCase", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("BAR bar Bar", h.content());
    }

    @Test
    void preserveCaseOffReplacesVerbatim() throws Exception {
        Harness h = harness("FOO foo Foo");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "bar");
            h.toggle("preserveCase", false);
            h.bar.replaceAllMatches();
        });
        assertEquals("bar bar bar", h.content());
    }

    @Test
    void preserveCaseAppliesToTheExpandedGroupText() throws Exception {
        // recasing must run on the *expanded* replacement, not the raw "$1" template
        Harness h = harness("FOO_BAR");
        FxTestSupport.runOnFx(() -> {
            h.query("(\\w+)_(\\w+)", "$2-$1");
            h.toggle("regex", true);
            h.toggle("preserveCase", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("BAR-FOO", h.content());
    }

    // --- find in selection ---

    @Test
    void multiLineSelectionIsCapturedAsTheScopeOnShow() throws Exception {
        Harness h = harness("foo\nfoo\nfoo\nfoo");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(4, 11); // lines 2-3
            h.bar.show(false);
        });
        assertTrue(h.toggled("inSelection"), "a multi-line selection should switch the scope toggle on");
    }

    @Test
    void singleLineSelectionSeedsTheQueryAndDoesNotScope() throws Exception {
        Harness h = harness("alpha beta");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(0, 5);
            h.bar.show(false);
        });
        assertFalse(h.toggled("inSelection"), "a single-line selection is a query seed, not a scope");
        assertEquals("alpha", FxTestSupport.<TextField>field(h.bar, "findField").getText());
    }

    @Test
    void replaceAllOnlyTouchesMatchesInsideTheScope() throws Exception {
        Harness h = harness("foo\nfoo\nfoo\nfoo");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(4, 11); // exactly lines 2 and 3
            h.bar.show(false);
            h.query("foo", "bar");
            h.bar.replaceAllMatches();
        });
        assertEquals("foo\nbar\nbar\nfoo", h.content());
    }

    @Test
    void clearingTheScopeRestoresWholeDocumentReplace() throws Exception {
        Harness h = harness("foo\nfoo\nfoo\nfoo");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(4, 11);
            h.bar.show(false);
            h.toggle("inSelection", false);
            h.query("foo", "bar");
            h.bar.replaceAllMatches();
        });
        assertEquals("bar\nbar\nbar\nbar", h.content());
    }

    @Test
    void scopeFollowsAnEditAboveIt() throws Exception {
        // the scope is offset-based, so an insertion above it must shift it rather than strand it
        Harness h = harness("foo\nfoo\nfoo\nfoo");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(4, 11); // lines 2-3
            h.bar.show(false);
            h.area().insertText(0, "xx\n"); // push everything down one line
            h.query("foo", "bar");
            h.bar.replaceAllMatches();
        });
        assertEquals("xx\nfoo\nbar\nbar\nfoo", h.content());
    }

    @Test
    void turningOnTheScopeWithNothingSelectedRevertsAndReports() throws Exception {
        Harness h = harness("foo foo");
        FxTestSupport.runOnFx(() -> {
            h.area().moveTo(0);
            h.toggle("inSelection", true);
        });
        assertFalse(h.toggled("inSelection"), "with no selection there is no scope to define");
        assertFalse(h.lastStatus().isBlank(), "the user should be told why nothing happened");
    }

    // --- line anchors ---

    @Test
    void regexLineAnchorsCountEveryLineInTheFindBar() throws Exception {
        Harness h = harness("import a;\nimport b;\nclass C {}\n");
        List<int[]> matches = FxTestSupport.callOnFx(() -> {
            h.bar.show(false);
            h.query("^import", "");
            h.toggle("regex", true); // an option change searches at once
            return h.bar.currentMatches();
        });
        assertEquals(2, matches.size());
        assertEquals(0, matches.get(0)[0]);
        assertEquals(10, matches.get(1)[0]);
    }

    @Test
    void replaceAllHonoursLineAnchors() throws Exception {
        Harness h = harness("import a;\nimport b;\nclass C {}\n");
        FxTestSupport.runOnFx(() -> {
            h.query("^import (\\w+);$", "use $1");
            h.toggle("regex", true);
            h.bar.replaceAllMatches();
        });
        assertEquals("use a\nuse b\nclass C {}\n", h.content());
    }

    // --- the ranged replace ---

    @Test
    void replaceAllPreservesTextOutsideTheMatchSpan() throws Exception {
        Harness h = harness("header\n\nfoo mid foo\n\nfooter-text");
        FxTestSupport.runOnFx(() -> {
            h.query("foo", "bar");
            h.bar.replaceAllMatches();
        });
        assertEquals("header\n\nbar mid bar\n\nbarter-text", h.content());
    }

    @Test
    void replaceAllWithNoMatchesReportsZeroAndChangesNothing() throws Exception {
        Harness h = harness("alpha");
        FxTestSupport.runOnFx(() -> {
            h.query("zzz", "bar");
            h.bar.replaceAllMatches();
        });
        assertEquals("alpha", h.content());
    }

    // --- Replace acts on the selected match, not on the first one after the open-time caret ---

    @Test
    void replaceCurrentReplacesTheSelectedMatchNotTheFirstOne() throws Exception {
        Harness h = harness("foo a\nfoo b\nfoo c\nfoo d\n");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false); // caret at 0: the bar anchors on the first match
            h.query("foo", "X"); // selects the first foo
            h.bar.findNext();
            h.bar.findNext();
            assertEquals(12, h.area().getSelection().getStart(), "the third foo is the selected match");
            h.bar.replaceCurrentMatch();
        });
        assertEquals("foo a\nfoo b\nX c\nfoo d\n", h.content());
        FxTestSupport.runOnFx(() -> {
            assertEquals(16, h.area().getSelection().getStart(), "and the match after it is selected next");
            assertEquals(19, h.area().getSelection().getEnd());
        });
    }

    @Test
    void repeatedReplaceWalksTheMatchesInOrderWithEachOnesOwnGroups() throws Exception {
        Harness h = harness("user_id = 1\norder_id = 2\nitem_id = 3\ncart_id = 4\n");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.toggle("regex", true);
            h.query("(\\w+)_id", "$1Id");
            h.bar.findNext(); // order_id
            h.bar.findNext(); // item_id
            assertEquals("item_id", h.area().getSelectedText());
            h.bar.replaceCurrentMatch();
        });
        assertEquals("user_id = 1\norder_id = 2\nitemId = 3\ncart_id = 4\n", h.content());
        FxTestSupport.runOnFx(() -> {
            assertEquals("cart_id", h.area().getSelectedText());
            h.bar.replaceCurrentMatch(); // wraps to user_id
            h.bar.replaceCurrentMatch(); // then order_id
            h.bar.replaceCurrentMatch();
        });
        assertEquals("userId = 1\norderId = 2\nitemId = 3\ncartId = 4\n", h.content());
    }

    /**
     * Find Next right after typing the query searches it at once; the typed query's debounce, still running, then
     * searched it again 150 ms later and selected the first match after the open-time caret, so the match Find
     * Next (or a Replace) had reached was lost (a CI flake of the test above when a turn took that long).
     */
    @Test
    void theTypedQuerysLateSearchDoesNotUndoAFindNextMadeBeforeIt() throws Exception {
        Harness h = harness("user_id = 1\norder_id = 2\nitem_id = 3\ncart_id = 4\n");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.toggle("regex", true);
            h.query("(\\w+)_id", "$1Id"); // starts the 150 ms query debounce
            h.bar.findNext();
            h.bar.findNext();
            assertEquals("item_id", h.area().getSelectedText());
        });
        PulseChecks.untilOnFx(() -> !h.bar.busy(), "the bar's searches never finished");
        assertEquals("item_id", FxTestSupport.callOnFx(() -> h.area().getSelectedText()));
    }

    @Test
    void preserveCaseUsesTheSelectedMatchesOwnCasing() throws Exception {
        Harness h = harness("FOO one\nfoo two\nFoo three\n");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.query("foo", "bar");
            h.toggle("preserveCase", true);
            h.bar.findNext();
            h.bar.replaceCurrentMatch();
            h.bar.replaceCurrentMatch();
            h.bar.replaceCurrentMatch();
        });
        assertEquals("BAR one\nbar two\nBar three\n", h.content());
    }

    // --- zero-width matches ---

    private static String selection(Harness h) {
        return h.area().getSelection().getStart() + "-"
                + h.area().getSelection().getEnd();
    }

    @Test
    void findNextStepsThroughZeroWidthMatches() throws Exception {
        Harness h = harness("a\n\nb\n\nc\n\nd");
        List<String> seen = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.toggle("regex", true);
            h.query("^$", "");
            FxTestSupport.invoke(h.bar, "recompute"); // what the query debounce does
            seen.add(selection(h));
            for (int i = 0; i < 3; i++) {
                h.bar.findNext();
                seen.add(selection(h));
            }
        });
        assertEquals(List.of("2-2", "5-5", "8-8", "2-2"), seen, "each blank line in turn, then wrap");
    }

    @Test
    void replaceActsOnAZeroWidthMatchAndMovesOn() throws Exception {
        Harness h = harness("a\nb\nc");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.toggle("regex", true);
            h.query("$", ";");
            h.bar.findNext();
            h.bar.replaceCurrentMatch();
            h.bar.replaceCurrentMatch();
            h.bar.replaceCurrentMatch();
        });
        assertEquals("a;\nb;\nc;", h.content());
    }

    // --- a regex the engine cannot finish ---

    @Test
    void aRegexThatOverflowsTheStackIsReportedNotThrown() throws Exception {
        String comment = "/*" + "x".repeat(400_000) + "*/";
        Harness h = harness("foo foo\n" + comment);
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.query("foo", "");
            h.bar.findNext(); // a previous query's count that must not survive
            h.toggle("regex", true);
            h.query("/\\*(.|\\n)*?\\*/", "");
            FxTestSupport.invoke(h.bar, "recompute"); // what the query debounce does
            assertEquals(Messages.tr("find.tooComplex"), h.lastStatus());
            assertTrue(h.bar.currentMatches().isEmpty());
            h.statuses.clear();
            h.bar.replaceAllMatches();
            assertEquals(Messages.tr("find.tooComplex"), h.lastStatus());
        });
        assertEquals("foo foo\n" + comment, h.content());
    }

    // --- closing the bar ---

    private static List<int[]> overlayMatches(EditorBuffer buffer) {
        Object overlay = FxTestSupport.field(buffer, "searchOverlay");
        return overlay == null
                ? List.of()
                : FxTestSupport.<SearchMatches>field(overlay, "matches").toList();
    }

    @Test
    void closingAScopedBarDoesNotSearchAgain() throws Exception {
        Harness h = harness("foo\nfoo\nfoo\nfoo\nfoo\nfoo");
        FxTestSupport.runOnFx(() -> {
            h.area().selectRange(4, 11); // lines 2-3 → "Sel" switches on
            h.bar.show(false);
            h.query("foo", "");
            h.bar.findNext();
            h.area().moveTo(21);
            h.bar.hideBar();
            assertTrue(overlayMatches(h.buffer).isEmpty(), "no highlights once the bar is closed");
            assertEquals("21-21", selection(h), "and the caret stays where it was");
            assertTrue(h.bar.currentMatches().isEmpty());
        });
    }

    @Test
    void aQueryTypedJustBeforeClosingIsNotSearchedAfterwards() throws Exception {
        Harness h = harness("foo foo");
        FxTestSupport.runOnFx(() -> {
            h.bar.show(false);
            h.query("foo", ""); // starts the 150 ms query debounce
            h.bar.hideBar();
            String caret = selection(h);
            assertEquals(
                    Animation.Status.STOPPED,
                    FxTestSupport.<PauseTransition>field(h.bar, "debounce").getStatus());
            // …and even a search that does get asked for is refused while the bar is hidden.
            FxTestSupport.invoke(h.bar, "recompute");
            assertTrue(overlayMatches(h.buffer).isEmpty());
            assertEquals(caret, selection(h));
        });
    }

    // --- switching tabs under an open bar ---

    @Test
    void switchingBuffersRetargetsTheBar() throws Exception {
        EditorBuffer[] active = new EditorBuffer[1];
        List<String> statuses = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            EditorBuffer a = new EditorBuffer();
            a.setContent("foo foo foo foo foo foo");
            EditorBuffer b = new EditorBuffer();
            b.setContent("0123456789 nothing to see here");
            active[0] = a;
            FindReplaceBar bar = new FindReplaceBar(() -> active[0], statuses::add);
            bar.searchOn(Runnable::run, Runnable::run, SearchMatcher.DEFAULT_PAGE); // in place
            new Scene(new VBox(bar, a.getNode(), b.getNode()), 800, 600);
            bar.show(false);
            FxTestSupport.<TextField>field(bar, "findField").setText("foo");
            bar.findNext();
            bar.findNext();
            assertEquals(6, overlayMatches(a).size());

            active[0] = b; // the user clicks the other tab
            bar.onActiveBufferChanged();
            assertTrue(overlayMatches(a).isEmpty(), "the tab that was left keeps no highlights");
            assertTrue(bar.currentMatches().isEmpty(), "the new tab has no match");
            assertEquals("", FxTestSupport.<Label>field(bar, "countLabel").getText());

            b.getFocusedArea().moveTo(0);
            bar.findNext();
            assertEquals(0, b.getFocusedArea().getSelection().getLength(), "nothing is selected in it");
            assertTrue(overlayMatches(b).isEmpty());

            // Without the notification the next action still notices the switch.
            active[0] = a;
            a.getFocusedArea().moveTo(0);
            bar.findNext();
            assertEquals("foo", a.getFocusedArea().getSelectedText());
            active[0] = b;
            assertTrue(bar.currentMatches().isEmpty(), "matches are never another buffer's offsets");
            bar.hideBar();
            assertTrue(overlayMatches(a).isEmpty());
        });
    }

    // --- folded text ---

    @Test
    void findRevealsAMatchHiddenInAFold() throws Exception {
        Harness h = harness("class A {\n    void first() {\n        int needle = 1;\n    }\n}\n");
        FxTestSupport.runOnFx(() -> {
            h.area().foldParagraphs(1, 3);
            assertTrue(h.area().isFolded(2));
            h.bar.show(false);
            h.query("needle", "");
            h.bar.findNext();
            assertFalse(h.area().isFolded(2), "the line holding the match is shown");
            assertEquals("needle", h.area().getSelectedText());
        });
    }
}
