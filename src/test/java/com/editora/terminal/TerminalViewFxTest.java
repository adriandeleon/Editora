package com.editora.terminal;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.testkit.Await;
import com.jediterm.core.util.TermSize;
import com.jediterm.terminal.CursorShape;
import com.jediterm.terminal.TerminalColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The view end to end over an in-memory connector: what the "shell" prints reaches the screen buffer with its
 * colours, keys reach the shell as the bytes a terminal sends, a layout change resizes the shell, and the
 * window's menu items join the view's own. No process, so it runs the same on every OS.
 */
@Tag("fx")
class TerminalViewFxTest {

    private Stage stage;
    private TerminalView view;
    private FakeConnector connector;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @AfterEach
    void tearDown() throws Exception {
        fx(() -> {
            if (view != null) view.close();
            if (stage != null) stage.close();
            return null;
        });
    }

    @Test
    void outputReachesTheScreenWithItsColours() throws Exception {
        open();
        connector.emit("hello \u001b[31mred\u001b[0m\r\n");

        await(() -> screen().startsWith("hello red"), "the output on the first row");
        TerminalColor red = fx(() -> {
            var buffer = view.getSession().getTextBuffer();
            buffer.lock();
            try {
                return buffer.getStyleAt(6, 0).getForeground();
            } finally {
                buffer.unlock();
            }
        });
        assertEquals(TerminalColor.index(1), red);
    }

    @Test
    void theShellStartsAtTheSizeTheViewLaidOut() throws Exception {
        open();
        TermSize opened = connector.openedAt;
        assertNotNull(opened);
        assertTrue(opened.getColumns() >= 20 && opened.getRows() >= 4, () -> "opened at " + opened);
    }

    @Test
    void typedKeysReachTheShellAsTerminalBytes() throws Exception {
        open();
        fx(() -> {
            Event.fireEvent(view, typed("l"));
            Event.fireEvent(view, typed("s"));
            Event.fireEvent(view, pressed(KeyCode.ENTER, false));
            Event.fireEvent(view, pressed(KeyCode.C, true));
            return null;
        });

        await(() -> connector.written().equals("ls\r\u0003"), "ls, Enter and Ctrl+C on the wire");
    }

    @Test
    void aSmallerViewResizesTheShell() throws Exception {
        open();
        int before = fx(() -> view.getSession().getTerminal().getSize().getColumns());
        fx(() -> {
            stage.setWidth(stage.getWidth() / 2);
            view.getScene().getRoot().layout();
            return null;
        });

        await(
                () -> connector.lastResize.get() != null
                        && connector.lastResize.get().getColumns() < before,
                "a resize to fewer than " + before + " columns");
    }

    @Test
    void aRunOfSizeChangesResizesTheShellOnceItSettles() throws Exception {
        // A splitter drag: every column change used to reflow the whole scrollback, under the lock painting needs.
        open();
        await(() -> connector.resizes.get() >= 0, "the start");
        awaitSizeSettled();
        int before = connector.resizes.get();
        fx(() -> {
            for (int size = 14; size <= 18; size++) {
                view.setFontSize(size);
                view.getScene().getRoot().layout();
            }
            return null;
        });
        await(() -> connector.resizes.get() > before, "the resize once the size held still");
        awaitSizeSettled(); // held still past RESIZE_SETTLE, and the shell told
        assertEquals(before + 1, connector.resizes.get(), "one resize for the whole run of changes");
    }

    @Test
    void paintingDoesNotWaitForTheEmulatorsLock() throws Exception {
        open();
        var buffer = fx(() -> view.getSession().getTextBuffer());
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofPlatform().start(() -> {
            buffer.lock(); // what a reflow of a long scrollback or a flood of output does
            try {
                held.countDown();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                buffer.unlock();
            }
        });
        held.await();
        try {
            long t0 = System.nanoTime();
            fx(() -> {
                view.requestLayout();
                view.layout(); // paints
                return null;
            });
            long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
            assertTrue(ms < 1_000, "the FX thread skipped the frame instead of waiting: " + ms + " ms");
        } finally {
            release.countDown();
            holder.join();
        }
    }

    @Test
    void theFindBarsSearchRunsOffTheFxThread() throws Exception {
        open();
        connector.emit("needle one\r\nhay\r\nneedle two\r\n");
        await(() -> screen().contains("needle two"), "the output");
        var buffer = fx(() -> view.getSession().getTextBuffer());
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofPlatform().start(() -> {
            buffer.lock();
            try {
                held.countDown();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                buffer.unlock();
            }
        });
        held.await();
        CompletableFuture<TerminalView.SearchResult> found = new CompletableFuture<>();
        try {
            long t0 = System.nanoTime();
            fx(() -> {
                view.searchAsync("needle", false, found::complete);
                return null;
            });
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0) < 1_000, "the FX thread did not scan");
            assertFalse(found.isDone());
        } finally {
            release.countDown();
            holder.join();
        }
        assertEquals(new TerminalView.SearchResult(2, 2), found.get(10, TimeUnit.SECONDS));
    }

    @Test
    void anEmojiTakesTheTwoColumnsTheShellCountsAndTheCursorStaysOnItsText() throws Exception {
        open();
        // What bash's line editor does after `echo 😀😀 end` and moving left three columns: its cursor is on the e.
        connector.emit("echo \uD83D\uDE00\uD83D\uDE00 end\u001b[3D");
        await(() -> screen().contains("end"), "the line");
        // The line and the cursor move can arrive in separate chunks: wait until the move has been applied too,
        // or the cursor is still read at the end of the line (column 13).
        String[] line = new String[1];
        int[] cursor = new int[1];
        await(
                () -> {
                    try {
                        fx(() -> {
                            var buffer = view.getSession().getTextBuffer();
                            buffer.lock();
                            try {
                                line[0] = buffer.getLine(0).getText();
                            } finally {
                                buffer.unlock();
                            }
                            cursor[0] = view.getDisplay().getCursorX();
                            return null;
                        });
                    } catch (Exception e) {
                        return false;
                    }
                    return ColumnMap.columnAt(line[0], cursor[0]) == 10;
                },
                "the cursor to move back three columns");
        String text = line[0];
        int slot = cursor[0];
        assertEquals(10, ColumnMap.columnAt(text, slot), "the cursor's column is the shell's");
        assertEquals('e', text.charAt(slot), "and it sits on the e");
        assertEquals(0, TerminalView.glyphAt(text, 6), "never half an emoji");
        assertEquals(0x1F600, TerminalView.glyphAt(text, 5));
    }

    @Test
    void colourQueriesAreAnsweredWithThePalette() throws Exception {
        // vim, neovim, delta and bat ask, to tell a light terminal from a dark one.
        open();
        fx(() -> {
            view.setPalette(TerminalPalettes.EDITORA_LIGHT);
            return null;
        });
        connector.emit("\u001b]11;?\u0007\u001b]10;?\u0007");
        await(
                () -> connector.written().contains("]11;rgb:")
                        && connector.written().contains("]10;rgb:"),
                "replies");
    }

    @Test
    void theFirstLineIntoHistoryDoesNotResizeTheShell() throws Exception {
        open();
        awaitSizeSettled();
        int before = connector.resizes.get();
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 80; i++) lines.append("line ").append(i).append("\r\n");
        connector.emit(lines.toString());
        await(() -> screen().contains("line 79"), "the output");
        fx(() -> {
            view.getScene().getRoot().layout();
            view.flushResize();
            return null;
        });
        awaitSizeSettled();
        assertEquals(before, connector.resizes.get(), "the scrollbar appearing kept the column count");
    }

    @Test
    void aTrackpadsSmallDeltasAddUpInsteadOfEachScrollingThreeLines() throws Exception {
        open();
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 200; i++) lines.append("line ").append(i).append("\r\n");
        connector.emit(lines.toString());
        await(() -> screen().contains("line 199"), "the output");
        int origin = fx(() -> {
            for (int i = 0; i < 10; i++) Event.fireEvent(view, scroll(1, 0.075));
            return view.scrollOrigin();
        });
        assertTrue(origin >= -1, "ten one-pixel events are less than a line or two: " + origin);
        int notch = fx(() -> {
            Event.fireEvent(view, scroll(40, 3));
            return view.scrollOrigin();
        });
        assertEquals(origin - 3, notch, "a wheel notch is still three lines");
    }

    @Test
    void draggingASelectionPastTheTopScrollsIntoHistory() throws Exception {
        open();
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 200; i++) lines.append("line ").append(i).append("\r\n");
        connector.emit(lines.toString());
        await(() -> screen().contains("line 199"), "the output");
        fx(() -> {
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_PRESSED, 20, 40));
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_DRAGGED, 20, -30));
            return null;
        });
        assertTrue(fx(view::isDragScrolling));
        await(() -> call(view::scrollOrigin) < -3, "the view scrolling up while the pointer is above it");
        fx(() -> {
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_RELEASED, 20, -30));
            return null;
        });
        assertFalse(fx(view::isDragScrolling));
        assertTrue(fx(() -> view.selectedText().contains("line")), "the selection reaches into history");
    }

    @Test
    void aProgramsDefaultCursorRequestGivesTheUsersShapeBack() throws Exception {
        open();
        connector.emit("\u001b[6 q");
        await(() -> call(() -> view.getDisplay().getCursorShape()) == CursorShape.STEADY_VERTICAL_BAR, "vim's bar");
        connector.emit("\u001b[0 q");
        await(() -> call(() -> view.getDisplay().getCursorShape()) == null, "back to the user's preference");
    }

    private static ScrollEvent scroll(double deltaY, double textDeltaY) {
        return new ScrollEvent(
                ScrollEvent.SCROLL,
                50,
                50,
                50,
                50,
                false,
                false,
                false,
                false,
                false,
                false,
                0,
                deltaY,
                0,
                deltaY,
                ScrollEvent.HorizontalTextScrollUnits.NONE,
                0,
                ScrollEvent.VerticalTextScrollUnits.LINES,
                textDeltaY,
                0,
                null);
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return mouse(type, x, y, false);
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y, boolean alt) {
        return new MouseEvent(
                type,
                x,
                y,
                x,
                y,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                alt,
                false,
                true,
                false,
                false,
                false,
                false,
                false,
                null);
    }

    @Test
    void anIdleTerminalStopsThePulseAndOutputStartsItAgain() throws Exception {
        open();
        connector.emit("hello\r\n");
        await(() -> screen().contains("hello"), "the output");
        await(() -> !call(view::isPainting), "the painter stopping once there is nothing to paint");
        connector.emit("more\r\n");
        await(() -> call(view::isPainting) || screen().contains("more"), "output wakes it");
        await(() -> !call(view::isPainting), "and it stops again");
    }

    @Test
    void shiftPageUpScrollsTheScrollbackAndAScreenReaderSeesTheScreen() throws Exception {
        open();
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 200; i++) lines.append("line ").append(i).append("\r\n");
        connector.emit(lines.toString());
        await(() -> screen().contains("line 199"), "the output");
        int origin = fx(() -> {
            Event.fireEvent(
                    view, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.PAGE_UP, true, false, false, false));
            return view.scrollOrigin();
        });
        assertTrue(origin < 0, "Shift+PageUp scrolled back: " + origin);
        awaitShellQueue(); // anything the key sent has reached the shell
        assertEquals("", connector.written(), "and sent nothing to the shell");
        assertEquals(
                0,
                (int) fx(() -> {
                    Event.fireEvent(
                            view, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.END, true, false, false, false));
                    return view.scrollOrigin();
                }),
                "Shift+End: back to the live screen");

        assertEquals(AccessibleRole.TEXT_AREA, fx(view::getAccessibleRole));
        assertTrue(
                fx(() -> String.valueOf(view.queryAccessibleAttribute(AccessibleAttribute.TEXT)))
                        .contains("line 199"),
                "its text is the screen");
    }

    @Test
    void cellEdgesFallOnWholePixelsSoAdjacentRunsAbut() {
        // An 8.43 px cell: a run ending at column 3 and one starting there used to meet at 25.29 px, each
        // anti-aliased, with a seam between backgrounds of one colour on GPU pipelines.
        for (int column = 0; column < 200; column++) {
            double edge = TerminalView.cellEdge(column, 8.43);
            assertEquals(Math.rint(edge), edge, "column " + column);
            assertTrue(TerminalView.cellEdge(column + 1, 8.43) - edge >= 8, "a cell keeps its width");
        }
    }

    @Test
    void aSelectionSurvivesTypingAndGoesWhenItsTextIsRewritten() throws Exception {
        open();
        connector.emit("one\r\ntwo\r\n");
        await(() -> screen().contains("two"), "the output");

        assertTrue(fx(() -> {
            view.selectAll();
            return view.hasSelection();
        }));
        // Typing a command under a selection of the output above it leaves the selection alone.
        assertTrue(fx(() -> {
            Event.fireEvent(view, typed("x"));
            return view.hasSelection();
        }));
        // A program redrawing the selected text in place is what drops it: copying it would copy something else.
        connector.emit("\u001b[1;1HONE");
        await(() -> screen().startsWith("ONE"), "the first row rewritten");
        await(() -> !call(view::hasSelection), "the selection dropped with its text");
    }

    @Test
    void aSelectionKeepsItsTextWhenTheTerminalGetsShorter() throws Exception {
        open();
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 60; i++) lines.append("line ").append(i).append("\r\n");
        connector.emit(lines.toString());
        await(() -> screen().contains("line 59"), "the output");
        List<String> rows =
                Arrays.stream(screen().split("\n")).map(String::strip).toList();
        int row = rows.indexOf("line 55");
        assertTrue(row >= 0, "line 55 on the screen");
        double height = fx(() -> view.lineHeightForTest());
        fx(() -> {
            MouseEvent press = new MouseEvent(
                    MouseEvent.MOUSE_PRESSED,
                    5,
                    (row + 0.5) * height,
                    5,
                    (row + 0.5) * height,
                    MouseButton.PRIMARY,
                    3,
                    false,
                    false,
                    false,
                    false,
                    true,
                    false,
                    false,
                    false,
                    false,
                    false,
                    null);
            Event.fireEvent(view, press);
            return null;
        });
        assertEquals("line 55", fx(view::selectedText).strip());
        int screenRows = fx(() -> view.getSession().getTextBuffer().getHeight());

        // A shorter window pushes rows into history. JediTerm moves the selection with them itself; moving it again
        // here selected a row above the one highlighted.
        fx(() -> {
            stage.setHeight(stage.getHeight() - 6 * height);
            view.getScene().getRoot().layout();
            view.flushResize();
            return null;
        });
        await(() -> call(() -> view.getSession().getTextBuffer().getHeight()) < screenRows, "the shell resized");
        assertEquals("line 55", fx(view::selectedText).strip(), "the same line selected after the resize");
    }

    @Test
    void anAltDragSelectsABlockAndCopiesItOneRowPerLine() throws Exception {
        open();
        connector.emit("abcdef\r\nghijkl\r\nmnopqr\r\n");
        await(() -> screen().contains("mnopqr"), "the output");
        double cell = fx(view::cellWidth);
        double row = fx(() -> view.lineHeightForTest());
        fx(() -> {
            // From the middle of column 1 on the first row to the boundary after column 3 on the third: columns 1–3.
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_PRESSED, cell * 1.5, row / 2, true));
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_DRAGGED, cell * 4.1, row * 2.5, true));
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_RELEASED, cell * 4.1, row * 2.5, true));
            return null;
        });
        assertEquals("bcd\nhij\nnop", fx(view::selectedText));
    }

    @Test
    void aDragHighlightsExactlyWhatItCopies() throws Exception {
        open();
        connector.emit("hello world\r\n");
        await(() -> screen().startsWith("hello world"), "the output");
        double cell = fx(view::cellWidth);
        double row = fx(() -> view.lineHeightForTest());
        fx(() -> {
            // Press in the "h", release past the middle of the "o": the whole word, no more and no less.
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_PRESSED, cell * 0.2, row / 2));
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_DRAGGED, cell * 4.7, row / 2));
            Event.fireEvent(view, mouse(MouseEvent.MOUSE_RELEASED, cell * 4.7, row / 2));
            return null;
        });
        assertEquals("hello", fx(view::selectedText));
    }

    @Test
    void shiftInsertPastesAndCtrlInsertCopies() throws Exception {
        open();
        connector.emit("copied\r\n");
        await(() -> screen().startsWith("copied"), "the output");
        fx(() -> {
            view.selectAll();
            Event.fireEvent(
                    view, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.INSERT, false, true, false, false));
            return null;
        });
        assertTrue(fx(() -> Clipboard.getSystemClipboard().getString()).startsWith("copied"));
        connector.clearWritten();
        fx(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("pasted");
            Clipboard.getSystemClipboard().setContent(content);
            Event.fireEvent(
                    view, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.INSERT, true, false, false, false));
            return null;
        });
        await(() -> connector.written().contains("pasted"), "the clipboard pasted");
        assertFalse(connector.written().contains("[2;2~"), "and no Shift+Insert key sent to the shell");
    }

    @Test
    void aProgramThatAsksForTheKittyKeyboardGetsItAndTheShellBeneathDoesNot() throws Exception {
        open();
        // Neovim's request on the alternate screen, then its query: the cursor must not move (JediTerm read
        // CSI > 1 u as SCORC), the query is answered, and Escape is a key of its own.
        connector.emit("\u001b[?1049h\u001b[>1u\u001b[?u");
        await(() -> connector.written().contains("\u001b[?1u"), "the query answered with the flags in force");
        connector.clearWritten();
        fx(() -> {
            Event.fireEvent(view, pressed(KeyCode.ESCAPE, false));
            return null;
        });
        await(() -> connector.written().equals("\u001b[27u"), "Escape as a kitty key");

        // Back on the main screen the shell never asked: legacy bytes.
        connector.emit("\u001b[?1049l");
        await(() -> !view.getDisplay().isAlternateScreen(), "the main screen");
        connector.clearWritten();
        fx(() -> {
            Event.fireEvent(view, pressed(KeyCode.ESCAPE, false));
            return null;
        });
        await(() -> connector.written().equals("\u001b"), "a plain ESC");
    }

    @Test
    void aProgramCanSetTheClipboardUnlessTheSettingSaysNo() throws Exception {
        open();
        // "from vim" in base64, as vim's OSC 52 integration sends a yank.
        connector.emit("\u001b]52;c;ZnJvbSB2aW0=\u0007");
        await(() -> "from vim".equals(call(() -> Clipboard.getSystemClipboard().getString())), "the clipboard set");
        fx(() -> {
            view.setClipboardWrites(false);
            return null;
        });
        connector.emit("\u001b]52;c;bm90IGFsbG93ZWQ=\u0007marker\r\n");
        await(() -> screen().contains("marker"), "the output after it");
        assertEquals("from vim", fx(() -> Clipboard.getSystemClipboard().getString()));
    }

    @Test
    void aProgramsNotificationsReachTheWindowAtMostOnceEveryTwoSeconds() throws Exception {
        open();
        List<String> heard = new CopyOnWriteArrayList<>();
        fx(() -> {
            view.setOnNotify((title, body, post) -> heard.add(title + "|" + body + "|" + post));
            return null;
        });
        connector.emit("\u001b]777;notify;make;done\u0007\u001b]9;again\u0007");
        await(() -> heard.size() == 2, "both notifications heard");
        assertEquals(List.of("make|done|true", "|again|false"), heard, "the second only marks the tab");
    }

    @Test
    void theWindowsItemsFollowTheViewsOwn() throws Exception {
        open();
        AtomicInteger asked = new AtomicInteger();
        MenuItem extra = new MenuItem("New Terminal");
        fx(() -> {
            view.setMenuExtras(() -> {
                asked.incrementAndGet();
                return List.of(extra);
            });
            Event.fireEvent(
                    view, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 10, 10, 10, 10, false, null));
            return null;
        });

        assertEquals(1, asked.get());
        assertNotNull(fx(extra::getParentPopup), "the extra item was added to the view's menu");
        assertTrue(
                fx(() -> extra.getParentPopup().getItems().stream()
                        .anyMatch(item -> item.getAccelerator() != null
                                && item.getAccelerator().getName().contains("C"))),
                "Copy shows its chord");
        fx(() -> {
            extra.getParentPopup().hide();
            Event.fireEvent(
                    view, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 10, 10, 10, 10, false, null));
            return null;
        });
        assertEquals(2, asked.get(), "asked again each time the menu opens");
        assertEquals(1, fx(() -> (int) extra.getParentPopup().getItems().stream()
                .filter(item -> item == extra)
                .count()));
    }

    @Test
    void theShellEndingIsReported() throws Exception {
        open();
        CountDownLatch ended = new CountDownLatch(1);
        fx(() -> {
            view.setOnSessionEnded(ended::countDown);
            return null;
        });
        connector.endOfOutput();

        assertTrue(ended.await(10, TimeUnit.SECONDS), "onSessionEnded after the connector closed");
    }

    @Test
    void aShellsCwdReportBecomesTheTerminalsDirectory() throws Exception {
        open();
        // Another machine's report (a remote prompt after `ssh`, a printed file) does not move a local tab.
        connector.emit("\u001b]7;file://elsewhere.example/etc\u0007");
        connector.emit("\u001b]7;file://localhost/srv/my%20app\u0007$ ");
        await(() -> "/srv/my app".equals(call(() -> view.getDisplay().getCwd())), "the reported directory");
        await(
                () -> "my app"
                        .equals(call(() -> view.getDisplay().tabTitleProperty().get())),
                "the tab named after it");
        assertFalse(screen().contains("]7;"), "the report is not drawn");
    }

    @Test
    void theLastCommandsOutputIsWhatCameBetweenItsMarks() throws Exception {
        open();
        connector.emit("\u001b]133;A\u0007$ ls\r\n\u001b]133;C\u0007one\r\ntwo  \r\n\u001b]133;D;0\u0007"
                + "\u001b]133;A\u0007$ ");
        await(() -> call(() -> view.lastCommandOutput()) != null, "the output marks");
        assertEquals("one\ntwo\n", fx(() -> view.lastCommandOutput()));
        assertTrue(fx(() -> view.hasPromptMarks()));
        assertFalse(screen().contains("133"), "the marks are not drawn");
    }

    /**
     * Attach Selection to Prompt (the ADE, gap G12): with nothing selected, the last command with its output, from the
     * command's mark; with marks and no command, nothing is taken twice; with a selection, the selection.
     */
    @Test
    void thePromptTextIsTheLastCommandWithItsOutputOrTheSelection() throws Exception {
        open();
        connector.emit("\u001b]133;A\u0007$ \u001b]133;B\u0007make\r\n\u001b]133;C\u0007cc -o app\r\n"
                + "error: no main\r\n\u001b]133;D;1\u0007\u001b]133;A\u0007$ ");
        await(() -> call(() -> view.lastCommandOutput()) != null, "the output marks");
        java.util.concurrent.CompletableFuture<String> taken = new java.util.concurrent.CompletableFuture<>();
        fx(() -> {
            view.promptText(taken::complete);
            return null;
        });
        assertEquals("$ make\ncc -o app\nerror: no main", taken.get(10, TimeUnit.SECONDS));

        fx(() -> {
            view.selectAll();
            return null;
        });
        await(() -> call(view::hasSelection), "a selection");
        java.util.concurrent.CompletableFuture<String> selected = new java.util.concurrent.CompletableFuture<>();
        fx(() -> {
            view.promptText(selected::complete);
            return null;
        });
        assertTrue(selected.get(10, TimeUnit.SECONDS).contains("error: no main"), "the selection");
    }

    /** {@code terminal_read}'s text (G12): the last rows down to the cursor, history included, at most as asked. */
    @Test
    void theTailIsTheLastRowsDownToTheCursor() throws Exception {
        open();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            out.append("row ").append(i).append("\r\n");
        }
        out.append("$ ");
        connector.emit(out.toString());
        await(() -> screen().contains("row 59"), "the output");
        String tail = java.util.concurrent.CompletableFuture.supplyAsync(() -> view.tailText(3))
                .get(10, TimeUnit.SECONDS); // off the FX thread, as the MCP server reads it
        assertEquals("row 58\nrow 59\n$", tail);
        String more = java.util.concurrent.CompletableFuture.supplyAsync(() -> view.tailText(50))
                .get(10, TimeUnit.SECONDS);
        assertTrue(
                more.startsWith("row 11\n"),
                () -> "history included: " + more.lines().findFirst().orElse(""));
    }

    @Test
    void promptJumpsScrollBackThroughHistoryAndReturn() throws Exception {
        open();
        StringBuilder out = new StringBuilder("\u001b]133;A\u0007$ first\r\n");
        for (int i = 0; i < 80; i++) {
            out.append("line ").append(i).append("\r\n");
        }
        out.append("\u001b]133;A\u0007$ ");
        connector.emit(out.toString());
        await(() -> screen().contains("line 79"), "the output");

        int history = fx(() -> view.getSession().getTextBuffer().getHistoryLinesCount());
        assertTrue(history > 0, "the first prompt scrolled off the screen");
        int firstRow = fx(() -> view.promptMarks().getFirst().row());
        assertTrue(firstRow < 0, () -> "its mark moved into history with it: " + firstRow);
        String firstLine = fx(() -> {
            var buffer = view.getSession().getTextBuffer();
            buffer.lock();
            try {
                return buffer.getLine(firstRow).getText();
            } finally {
                buffer.unlock();
            }
        });
        assertTrue(firstLine.startsWith("$ first"), () -> "the mark is still on its prompt: " + firstLine);

        assertTrue(fx(() -> view.previousPrompt()), "a prompt above");
        assertEquals(firstRow, fx(() -> view.scrollOrigin()), "scrolled to it");
        assertTrue(fx(() -> view.nextPrompt()), "and back down");
        assertFalse(fx(() -> view.nextPrompt()), "already at the live screen");
    }

    @Test
    void aScrolledBackViewStaysOnItsTextAsOutputArrives() throws Exception {
        // JediTerm's history listener fires on resizes and clears only, not as lines scroll off.
        open();
        StringBuilder out = new StringBuilder("\u001b]133;A\u0007$ first\r\n");
        for (int i = 0; i < 80; i++) {
            out.append("line ").append(i).append("\r\n");
        }
        connector.emit(out.toString());
        await(() -> screen().contains("line 79"), "the output");
        assertTrue(fx(() -> view.previousPrompt()), "scrolled back to the prompt");
        int before = fx(() -> view.scrollOrigin());

        StringBuilder more = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            more.append("more ").append(i).append("\r\n");
        }
        connector.emit(more.toString());
        await(() -> screen().contains("more 9"), "more output");

        assertEquals(before - 10, fx(() -> view.scrollOrigin()), "the view moved up with its text");
        assertEquals(before - 10, fx(() -> view.promptMarks().getFirst().row()), "and so did the mark");
    }

    @Test
    void searchFindsHitsInHistoryStartsAtTheLatestAndStepsUpThroughThem() throws Exception {
        open();
        StringBuilder out = new StringBuilder("needle zero\r\n");
        for (int i = 0; i < 60; i++) {
            out.append("line ").append(i).append(i == 30 ? " needle" : "").append("\r\n");
        }
        out.append("Needle last\r\n");
        connector.emit(out.toString());
        await(() -> screen().contains("Needle last"), "the output");

        TerminalView.SearchResult first = fx(() -> view.search("needle", false));
        assertEquals(new TerminalView.SearchResult(3, 3), first, "the latest of three, counted from the top");
        assertEquals(0, fx(() -> view.scrollOrigin()), "already in view: no scroll");

        TerminalView.SearchResult older = fx(() -> view.findNext(true));
        assertEquals(2, older.index());
        int row = fx(() -> view.searchMatches().get(1).row());
        assertTrue(row < 0, "the middle hit is in history");
        int origin = fx(() -> view.scrollOrigin());
        assertTrue(origin <= row && row < origin + 10, () -> "scrolled to it: origin " + origin + ", row " + row);

        assertEquals(1, fx(() -> view.findNext(true)).index());
        assertEquals(3, fx(() -> view.findNext(true)).index(), "wraps to the latest");
        assertEquals(1, fx(() -> view.findNext(false)).index(), "and down wraps to the oldest");
        assertEquals(1, fx(() -> view.search("Needle", true)).count(), "match case");
        assertEquals(new TerminalView.SearchResult(0, 0), fx(() -> view.search("absent", false)));
    }

    @Test
    void searchHitsMoveWithTheirTextAsOutputArrives() throws Exception {
        open();
        connector.emit("needle\r\n");
        await(() -> screen().contains("needle"), "the output");
        int before = fx(() -> {
            view.search("needle", false);
            return view.searchMatches().getFirst().row();
        });
        StringBuilder more = new StringBuilder();
        for (int i = 0; i < 70; i++) {
            more.append("more ").append(i).append("\r\n");
        }
        connector.emit(more.toString());
        await(() -> screen().contains("more 69"), "more output");

        int after = fx(() -> view.searchMatches().getFirst().row());
        String text = fx(() -> {
            var buffer = view.getSession().getTextBuffer();
            buffer.lock();
            try {
                return buffer.getLine(after).getText();
            } finally {
                buffer.unlock();
            }
        });
        assertTrue(after < before, "moved up into history");
        assertTrue(text.startsWith("needle"), () -> "still on its text: " + text);
        fx(() -> {
            view.clearSearch();
            return null;
        });
        assertTrue(fx(() -> view.searchMatches().isEmpty()));
    }

    @Test
    void overASlowLinkTypingIsShownBeforeTheEchoAndReplacedByIt() throws Exception {
        open();
        fx(() -> {
            view.setTypeAhead(true);
            return null;
        });
        connector.emit("$ ");
        await(() -> screen().startsWith("$ "), "the prompt");
        // Two keystrokes whose echo takes 150 ms: the manager measures the link as slow.
        for (String key : List.of("a", "b")) {
            type(key);
            echoTakes(150);
            connector.emit(key);
            String typed = "$ " + (key.equals("a") ? "a" : "ab");
            await(() -> screen().startsWith(typed), "the echo of " + key);
        }

        type("c");
        await(() -> "$ abc".equals(call(this::predictedText)), "c shown before its echo");
        assertFalse(screen().startsWith("$ abc"), "the shell has not echoed it yet");

        connector.emit("c");
        await(() -> screen().startsWith("$ abc"), "the echo of c");
        await(() -> call(this::predictedText) == null, "the prediction gives way to the echo");
    }

    @Test
    void overAFastLinkTypeAheadStaysOutOfSight() throws Exception {
        open();
        fx(() -> {
            view.setTypeAhead(true);
            return null;
        });
        connector.emit("$ ");
        await(() -> screen().startsWith("$ "), "the prompt");
        StringBuilder typed = new StringBuilder("$ ");
        for (String key : List.of("a", "b", "c", "d")) {
            type(key);
            connector.emit(key); // echoed at once, as a local shell does
            typed.append(key);
            String now = typed.toString();
            await(() -> screen().startsWith(now), "the echo of " + key);
            assertEquals(null, fx(this::predictedText), "nothing predicted after " + key);
        }
    }

    @Test
    void withTypeAheadOffNothingIsPredicted() throws Exception {
        open();
        connector.emit("$ ");
        await(() -> screen().startsWith("$ "), "the prompt");
        for (String key : List.of("a", "b", "c")) {
            type(key);
            echoTakes(150);
            assertEquals(null, fx(this::predictedText));
            connector.emit(key);
        }
    }

    /**
     * The link's round trip: the echo comes {@code millis} after the keystroke. The type-ahead manager (JediTerm's)
     * measures that latency on {@code System.nanoTime}, so the time itself is what the test feeds it: the one wait
     * here on a clock, for {@code millis} to have passed since the keystroke was sent.
     */
    private void echoTakes(long millis) throws Exception {
        awaitShellQueue(); // the keystroke has been sent
        long sent = System.nanoTime();
        Await.until(() -> System.nanoTime() - sent >= millis * 1_000_000, "the link's round trip");
    }

    /** Waits until everything posted to the session's emulator thread so far has run (a key sent, a resize asked). */
    private void awaitShellQueue() throws Exception {
        ScheduledExecutorService emulator =
                reflected(reflected(view.getSession(), "starter"), "mySingleThreadScheduledExecutor");
        emulator.submit(() -> {}).get(10, TimeUnit.SECONDS);
    }

    /**
     * Waits until the view's size has held still past {@link TerminalView#RESIZE_SETTLE} and the resize it asked for
     * has reached the shell (JediTerm sends it to the tty a moment later, on its emulator thread).
     */
    private void awaitSizeSettled() throws Exception {
        awaitPulses(2); // a layout pass sizes the view
        await(
                () -> Boolean.TRUE.equals(
                        call(() -> TerminalViewFxTest.<PauseTransition>reflected(view, "resizeDebounce")
                                        .getStatus()
                                == Animation.Status.STOPPED)),
                "the size held still");
        awaitShellQueue();
        ScheduledFuture<?> pending =
                reflected(reflected(view.getSession(), "starter"), "myScheduledTtyConnectorResizeFuture");
        if (pending != null) {
            try {
                pending.get(10, TimeUnit.SECONDS);
            } catch (CancellationException superseded) {
                // a later size replaced it, and the barrier above saw that one scheduled
            }
        }
    }

    private static void awaitPulses(int count) throws Exception {
        CountDownLatch pulses = new CountDownLatch(count);
        AnimationTimer counter = new AnimationTimer() {
            @Override
            public void handle(long now) {
                pulses.countDown();
            }
        };
        fx(() -> {
            counter.start();
            return null;
        });
        try {
            assertTrue(pulses.await(10, TimeUnit.SECONDS), "pulses ran");
        } finally {
            fx(() -> {
                counter.stop();
                return null;
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T reflected(Object target, String name) {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return (T) f.get(target);
            } catch (NoSuchFieldException next) {
                // up the hierarchy
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no field " + name);
    }

    private void type(String text) throws Exception {
        fx(() -> {
            view.getSession().sendString(text);
            return null;
        });
    }

    private String predictedText() {
        var buffer = view.getSession().getTextBuffer();
        buffer.lock();
        try {
            var p = view.getSession().typeAheadPrediction();
            return p == null ? null : p.text().stripTrailing();
        } finally {
            buffer.unlock();
        }
    }

    private static <T> T call(Callable<T> work) {
        try {
            return fx(work);
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- helpers

    private void open() throws Exception {
        connector = new FakeConnector();
        fx(() -> {
            view = new TerminalView(13);
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(view), 800, 400));
            stage.show();
            view.getScene().getRoot().layout();
            view.start((columns, rows) -> {
                connector.openedAt = new TermSize(columns, rows);
                return connector;
            });
            return null;
        });
    }

    /** The screen's text. Throws when it cannot be read, so a negative check cannot pass on a failure. */
    private String screen() {
        try {
            return fx(() -> {
                var buffer = view.getSession().getTextBuffer();
                buffer.lock();
                try {
                    return buffer.getScreenLines();
                } finally {
                    buffer.unlock();
                }
            });
        } catch (Exception e) {
            throw new IllegalStateException("the screen could not be read", e);
        }
    }

    private static KeyEvent typed(String character) {
        return new KeyEvent(KeyEvent.KEY_TYPED, character, "", KeyCode.UNDEFINED, false, false, false, false);
    }

    private static KeyEvent pressed(KeyCode code, boolean control) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, control, false, false);
    }

    private static <T> T fx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    private static void await(BooleanSupplier condition, String what) throws InterruptedException {
        Await.until(condition, what, Duration.ofSeconds(10));
    }
}
