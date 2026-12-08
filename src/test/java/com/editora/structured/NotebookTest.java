package com.editora.structured;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import com.editora.structured.Notebook.Cell;
import com.editora.structured.Notebook.Kind;
import com.editora.structured.Notebook.OutputKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A notebook read into cells and outputs, and made one Markdown document for the preview. */
public class NotebookTest {

    public static final String PNG =
            Base64.getEncoder().encodeToString(new byte[] {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3});

    public static final String NOTEBOOK = """
            {
             "nbformat": 4, "nbformat_minor": 5,
             "metadata": {"kernelspec": {"language": "python", "name": "python3"},
                          "language_info": {"name": "Python"}},
             "cells": [
              {"cell_type": "markdown", "metadata": {},
               "source": ["# Sales\\n", "A chart: ![chart](attachment:chart.png)"],
               "attachments": {"chart.png": {"image/png": "%s"}}},
              {"cell_type": "code", "execution_count": 3, "metadata": {}, "outputs": [
                {"output_type": "stream", "name": "stdout", "text": ["loaded 12 rows\\n"]},
                {"output_type": "stream", "name": "stderr", "text": "a warning\\n"},
                {"output_type": "execute_result", "execution_count": 3, "metadata": {},
                 "data": {"text/plain": ["   region  total\\n", "0  north    120"],
                          "text/html": "<table><tr><td>north</td></tr></table>"}},
                {"output_type": "display_data", "metadata": {}, "data": {"image/png": "%s\\n", "text/plain": "<Figure>"}}
               ],
               "source": "df = load()\\nprint(f'loaded {len(df)} rows')\\ndf.head()"},
              {"cell_type": "code", "execution_count": null, "metadata": {}, "outputs": [], "source": "x = '```'"},
              {"cell_type": "code", "execution_count": 5, "metadata": {}, "outputs": [
                {"output_type": "error", "ename": "ValueError", "evalue": "bad",
                 "traceback": ["\\u001b[0;31mValueError\\u001b[0m Traceback", "\\u001b[1;32m----> 1\\u001b[0m raise ValueError('bad')"]},
                {"output_type": "display_data", "metadata": {}, "data": {"text/html": "<div id='plot'><script>alert(1)</script></div>"}},
                {"output_type": "display_data", "metadata": {}, "data": {"application/vnd.jupyter.widget-view+json": {"model_id": "a"}}},
                {"output_type": "display_data", "metadata": {}, "data": {"image/svg+xml": ["<svg xmlns='http://www.w3.org/2000/svg'/>"]}}
               ], "source": "raise ValueError('bad')"},
              {"cell_type": "raw", "metadata": {}, "source": "raw text"}
             ]
            }
            """.formatted(PNG, PNG);

    @Test
    void cellsAndOutputsAreRead() {
        Notebook nb = Notebook.parse(NOTEBOOK);
        assertEquals("python", nb.language(), "language_info, lower case");
        assertEquals(
                List.of(Kind.MARKDOWN, Kind.CODE, Kind.CODE, Kind.CODE, Kind.RAW),
                nb.cells().stream().map(Cell::kind).toList());
        Cell md = nb.cells().get(0);
        assertEquals("# Sales\nA chart: ![chart](attachment:chart.png)", md.source(), "a list of lines joined");
        assertEquals(Map.of("chart.png", Map.of("image/png", PNG)), md.attachments());

        Cell code = nb.cells().get(1);
        assertEquals(3, code.executionCount());
        assertEquals(
                List.of(OutputKind.STREAM, OutputKind.STREAM, OutputKind.DATA, OutputKind.DATA),
                code.outputs().stream().map(Notebook.Output::kind).toList());
        assertEquals("stderr", code.outputs().get(1).name());
        assertEquals(
                "   region  total\n0  north    120",
                code.outputs().get(2).data().get("text/plain"));
        assertNull(nb.cells().get(2).executionCount(), "never run");

        String traceback = nb.cells().get(3).outputs().get(0).text();
        assertFalse(traceback.contains("\u001b"), "colour codes taken out: " + traceback);
        assertTrue(traceback.contains("----> 1 raise ValueError('bad')"), traceback);
    }

    @Test
    void whatIsNoNotebook() {
        assertThrows(IllegalArgumentException.class, () -> Notebook.parse("{ not json"));
        assertThrows(IllegalArgumentException.class, () -> Notebook.parse("{\"a\": 1}"));
        assertThrows(IllegalArgumentException.class, () -> Notebook.parse("[]"));
        IllegalArgumentException old = assertThrows(
                IllegalArgumentException.class, () -> Notebook.parse("{\"nbformat\": 3, \"worksheets\": []}"));
        assertTrue(old.getMessage().contains("nbformat 3"));
        assertEquals(
                List.of(), Notebook.parse("{\"nbformat\": 4, \"cells\": []}").cells());
    }

    private static final NotebookMarkdown.Placeholders SHOWN_AS =
            new NotebookMarkdown.Placeholders("HTML as text:", "A widget", "Not shown");

    @Test
    void theNotebookAsMarkdown() {
        String md = NotebookMarkdown.of(Notebook.parse(NOTEBOOK), SHOWN_AS);
        assertTrue(md.startsWith("# Sales\nA chart: ![chart](data:image/png;base64," + PNG + ")"), md);
        assertTrue(
                md.contains("*In [3]:*\n\n```python\ndf = load()\nprint(f'loaded {len(df)} rows')\ndf.head()\n```"),
                md);
        assertTrue(md.contains("```\nloaded 12 rows\n```"), md);
        assertTrue(md.contains("```stderr\na warning\n```"), md);
        assertTrue(md.contains("```\n   region  total\n0  north    120\n```"), "a value's text before its HTML: " + md);
        assertTrue(
                md.contains("*Out [3]:*\n\n```\n   region  total"),
                "the cell's value is marked as an output, not read as one more cell (EDIT-7): " + md);
        assertFalse(md.contains("*Out [3]:*\n\n```\nloaded"), "printed text is not the value: " + md);
        assertEquals(1, md.split("Out \\[", -1).length - 1, "a display() is not the value: " + md);
        assertTrue(md.contains("![](data:image/png;base64," + PNG + ")"), "the base64's line break dropped: " + md);
        assertTrue(md.contains("*In [ ]:*\n\n````python\nx = '```'\n````"), "a longer fence round backticks: " + md);
        assertTrue(md.contains("*HTML as text:*"), md);
        assertFalse(md.contains("<script>"), "HTML output is never passed on as HTML: " + md);
        assertTrue(md.contains("*A widget*"), md);
        String svg = Base64.getEncoder().encodeToString("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes());
        assertTrue(md.contains("![](data:image/svg+xml;base64," + svg + ")"), md);
        assertTrue(md.contains("```\nraw text\n```"), md);
    }
}
