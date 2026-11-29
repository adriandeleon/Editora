package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** vim-surround's commands, against the examples of its README (tpope/vim-surround), and Vim mode's window commands. */
class VimSurroundTest {

    @Test
    void theReadmeWalkthrough() {
        assertEquals("|'Hello world!'", vim("\"Hello wo|rld!\"", "cs\"'"));
        assertEquals("|<q>Hello world!</q>", vim("'Hello wo|rld!'", "cs'<q>"));
        assertEquals("|\"Hello world!\"", vim("<q>Hello wo|rld!</q>", "cst\""));
        assertEquals("|Hello world!", vim("\"Hello wo|rld!\"", "ds\""));
        assertEquals("|[Hello] world!", vim("Hel|lo world!", "ysiw]"));
        assertEquals("|{ Hello } world!", vim("[Hel|lo] world!", "cs]{"));
        assertEquals("|({ Hello } world!)", vim("{ Hel|lo } world!", "yssb"));
        assertEquals("|Hello world!", vim("({ Hel|lo } world!)", "ds{ds)"));
        assertEquals("|<em>Hello</em> world!", vim("Hel|lo world!", "ysiw<em>"));
    }

    @Test
    void visualSAndRepeat() {
        assertEquals("|\"ab\" cd", vim("|ab cd", "vlS\""));
        assertEquals(
                "  <div>\n  a\n  </div>",
                VimEngineTest.run("  |a", "VS<div>").host().buffer.toString());
        assertEquals("(a) |(b)", vim("|a b", "ysiw)W."), ". surrounds again");
    }

    @Test
    void aSurroundingThatIsNotThereChangesNothing() {
        assertEquals("|abc", vim("|abc", "ds("));
        assertEquals("|abc", vim("|abc", "cs\"'"));
    }

    @Test
    void offVisualSIsVimsOwnAgain() {
        assertEquals("|x", vim("|abc", ":set nosurround<CR>VSx<Esc>"), "S changes the line");
        assertEquals("|\"abc\"", vim("|abc", "veS\""), "on: S surrounds");
    }

    @Test
    void windowCommandsGoToTheHost() {
        VimEngineTest.Run r = VimEngineTest.run("|a", "<C-w>v<C-w><C-w><C-w>q<C-w>o");
        assertEquals(List.of("v", "w", "q", "o"), r.host().windows);
    }

    @Test
    void registersAndMarksArePickedFrom() {
        FakeVimHost host = new FakeVimHost("|one\ntwo");
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        host.buffer.onEdit(e -> engine.edited(e.position(), e.line(), e.col(), e.removed(), e.inserted()));
        VimEngineTest.type(engine, host, "\"ayyjlma:reg<CR>");
        String[] a = host.picks.getLast().stream()
                .filter(r -> r[0].equals("\"a"))
                .findFirst()
                .orElseThrow();
        assertEquals("one⏎", a[1], "a register's line break shows");
        VimEngineTest.type(engine, host, "gg:marks<CR>");
        List<String[]> marks = host.picks.getLast();
        int row = 0;
        while (!marks.get(row)[0].equals("a")) {
            row++;
        }
        assertEquals("2:2  two", marks.get(row)[1]);
        host.pickRow = row;
        VimEngineTest.type(engine, host, ":marks<CR>");
        assertEquals("one\nt|wo", host.marked(), "picking a mark jumps to it");
    }
}
