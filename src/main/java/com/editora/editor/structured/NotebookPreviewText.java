package com.editora.editor.structured;

import com.editora.structured.Notebook;
import com.editora.structured.NotebookMarkdown;

import static com.editora.i18n.Messages.tr;

/**
 * The Markdown a notebook's preview, print and PDF export render ({@link NotebookMarkdown}), with the texts naming
 * what is not drawn; a notebook that cannot be read is a document saying why. Off the FX thread: a notebook with
 * images runs to megabytes.
 */
public final class NotebookPreviewText {

    private NotebookPreviewText() {}

    public static String of(String json) {
        if (json.length() > Notebook.MAX_CHARS) {
            return "*" + tr("preview.notebook.tooLarge") + "*";
        }
        Notebook nb;
        try {
            nb = Notebook.parse(json);
        } catch (IllegalArgumentException e) {
            StringBuilder md = new StringBuilder("*" + tr("preview.notebook.unreadable") + "*\n\n");
            String reason = e.getMessage() == null ? "" : e.getMessage();
            NotebookMarkdown.fence(md, "", reason);
            return md.toString();
        }
        if (nb.cells().isEmpty()) {
            return "*" + tr("preview.notebook.empty") + "*";
        }
        return NotebookMarkdown.of(
                nb,
                new NotebookMarkdown.Placeholders(
                        tr("preview.notebook.htmlOutput"),
                        tr("preview.notebook.widgetOutput"),
                        tr("preview.notebook.otherOutput")));
    }
}
