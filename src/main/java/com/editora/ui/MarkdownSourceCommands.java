package com.editora.ui;

import java.lang.ref.WeakReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.command.Command;
import com.editora.editor.EditorBuffer;
import com.editora.editor.markdown.MarkdownCompletions;
import com.editora.editor.markdown.MarkdownFormatting;
import com.editora.editor.markdown.MarkdownFormatting.Outcome;
import com.editora.editor.markdown.WikiLinkTargets;
import com.editora.markdown.MarkdownLintOptions;
import com.editora.markdown.WikiTargets;

import static com.editora.i18n.Messages.tr;

/**
 * The Markdown commands that work on a document's structure rather than on the text at the caret: going to
 * a heading anywhere in the project, Format Document / Selection, heading numbers. One call from the
 * window's command registrar, like {@link MarkdownSettingCommands}.
 */
final class MarkdownSourceCommands {

    private MarkdownSourceCommands() {}

    static void register(WindowCommandRegistrar.Host host) {
        host.registry()
                .register(Command.of(
                        "project.gotoMarkdownHeading",
                        () -> host.indexCoordinator().headingPicker.show()));
        // The formatter follows the project's lint configuration. The lookup depends on the shared settings
        // and the file's folder, not on the window, so the last window to register serves every buffer — held
        // weakly, so a closed window is not kept alive by it.
        WeakReference<WindowCommandRegistrar.Host> window = new WeakReference<>(host);
        MarkdownFormatting.setOptionsSource(buffer -> {
            WindowCommandRegistrar.Host h = window.get();
            return h == null ? MarkdownLintOptions.DEFAULT : h.previews().lint().options(buffer);
        });
        host.registry()
                .register(Command.of(
                        "tool.backlinks",
                        () -> host.indexCoordinator().backlinks.toggle()));
        host.registry()
                .register(Command.of(
                        "markdown.showBacklinks",
                        () -> host.indexCoordinator().backlinks.show()));
        // One resolver for every surface: the preview and the exports ask the editor package's seam, which is
        // answered here by the same WikiLinks the source editor, completion, the link tools and lint use.
        WikiLinkTargets.setResolver(
                (folder, target) -> folder == null ? null : WikiLinks.resolve(folder.resolve("-"), target));
        host.indexCoordinator().linkGraph.addListener(WikiLinkTargets::changed);
        // Completion after "[[" lists the notes of the project that holds the document being edited.
        MarkdownCompletions.setWikiSource(
                document -> WikiLinks.enabled ? WikiLinks.targets(document) : WikiTargets.EMPTY);
        edit(host, "markdown.formatDocument", MarkdownFormatting::formatDocument, "status.markdown.formatted");
        edit(host, "markdown.formatSelection", MarkdownFormatting::formatSelection, "status.markdown.formatted");
        edit(host, "markdown.numberHeadings", MarkdownFormatting::numberHeadings, "status.markdown.headingsNumbered");
        edit(
                host,
                "markdown.removeHeadingNumbers",
                MarkdownFormatting::removeHeadingNumbers,
                "status.markdown.headingNumbersRemoved");
    }

    /** A whole-document edit: Markdown and editable (said by {@code withMarkdown}), not preview-only, undoable. */
    private static void edit(
            WindowCommandRegistrar.Host host,
            String id,
            BiConsumer<EditorBuffer, Consumer<Outcome>> action,
            String doneKey) {
        host.registry()
                .register(Command.of(
                        id,
                        () -> host.previews().withMarkdown(buffer -> {
                            if (buffer.isPreviewOnly()) {
                                host.setStatus(tr("status.previewCannotEdit"));
                                return;
                            }
                            if (!NoUndoGuard.allow(buffer, tr("command." + id))) {
                                return;
                            }
                            action.accept(
                                    buffer,
                                    outcome -> { // worked out off the FX thread
                                        if (outcome != Outcome.REFUSED) {
                                            host.setStatus(tr(
                                                    outcome == Outcome.CHANGED
                                                            ? doneKey
                                                            : "status.markdown.formatNothing"));
                                        }
                                    });
                        })));
    }
}
