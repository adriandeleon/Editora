package com.editora.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.IndexRange;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.image.Image;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.csv.CsvParser;
import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.editor.markdown.MarkdownHtmlExport;
import com.editora.editor.markdown.PreviewImageLoader;
import com.editora.editor.structured.NotebookPreviewText;
import com.editora.i18n.Messages;
import com.editora.io.StagedExport;
import com.editora.markdown.CsvTableDocument;
import com.editora.markwhen.MarkwhenJson;
import com.editora.markwhen.MarkwhenParser;
import com.editora.office.OfficeExportService;
import com.editora.pdf.CodeHtml;
import com.editora.pdf.ImagePdfWriter;
import com.editora.pdf.PageImage;
import com.editora.pdf.PdfDocMeta;
import com.editora.pdf.PdfExportService;
import com.editora.pdf.PdfPageSpec;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.print.PrintService;
import com.editora.structured.StructuredParser;
import com.editora.structured.XmlParser;
import com.editora.typst.TypstRenderer;
import com.editora.vfs.Vfs;
import org.commonmark.node.Node;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Per-window document output: source/preview exports, clipboard copies, CSV/spreadsheet output,
 * Project Map output, and print preparation. Owns and shuts down the output services; renderer
 * coordinators remain owned by the window. Reads the active buffer and settings at invocation time.
 */
final class ExportCoordinator {
    private final CoordinatorHost host;
    private final MermaidCoordinator mermaid;
    private final DiagramCoordinator diagram;
    private final TypstCoordinator typst;
    private final Consumer<Path> openPath;
    /** Shows a Save dialog and returns its answer; a test of a whole window puts its own in place. */
    Function<FileChooser, File> chooseDestination;

    private final PdfExportService pdfService = new PdfExportService();
    private final OfficeExportService officeService = new OfficeExportService();
    private final PrintService printService = new PrintService();
    /** Where this window last exported to: the Save dialog starts there for a document that has no folder. */
    private java.io.@Nullable File lastExportDirectory;
    /** Asks before an export replaces {@code file}, when the Save dialog did not ask (tests replace it). */
    Predicate<File> confirmReplace = this::confirmReplace;

    /** A print preparation started by this window has not reached {@link #openPrintPreview} yet. */
    private boolean printPreparing;
    /** The Print Preview open for this window, or {@code null}. */
    private @Nullable PrintPreview openPreview;
    /** Creates the printer job behind a preview ({@code null}: no printer). Tests supply a fake — never a real job. */
    Supplier<PrintPreview.Job> printJobs = () -> {
        PrinterJob job = PrinterJob.createPrinterJob();
        return job == null ? null : PrintPreview.Job.of(job);
    };
    /** Where a print result goes; tests replace it so a failure does not open a modal alert. */
    Consumer<PrintService.Result> printReporter = r -> reportPrint(r);
    /** Shows the "no printer" dialog and returns the button chosen; tests answer without showing it. */
    Function<Alert, Optional<ButtonType>> noPrinterPrompt = Dialogs::showAndWait;
    /** The size and zoom this window's Print Preview had last time (this session only). */
    private final PrintPreview.Memory previewMemory = new PrintPreview.Memory();

    /** Staged exports whose result has not arrived; {@link #shutdown} removes their staging directories. */
    private final Set<StagedExport> pendingStages = new LinkedHashSet<>();
    /** The window is closing: a late export result is dropped, not committed or reported. */
    private boolean shutDown;
    /** PDF exports started through {@link #stagedPdf} that have not reported yet (running + queued). */
    private int pdfExportsPending;
    /** The status-bar entry of the running PDF exports, re-labelled as pages are written; null when idle. */
    private @Nullable AutoCloseable pdfExportTask;
    /** The file this window last exported successfully, for {@code file.openLastExport}; null before any. */
    private @Nullable Path lastExported;
    /**
     * Hands a file this window exported to the application the system opens it with (the window sets it to
     * the JavaFX {@code HostServices}; null: none). Only ever given {@link #lastExported}.
     */
    @Nullable
    Consumer<Path> systemOpener;
    /** Told the path of every export that has replaced its destination; the window reloads a viewer tab on it. */
    Consumer<Path> exported = path -> {};

    /**
     * The grid state of a CSV buffer whose grid is on screen — its visible rows in displayed order and its
     * header setting — or null when the buffer shows no grid. Set by the window ({@code CsvCoordinator}).
     */
    Function<EditorBuffer, CsvGridPanel.@Nullable Shown> csvShown = b -> null;
    /** What the active tab holds when it is not an editor buffer (an image, PDF or hex viewer), or null. */
    Supplier<Object> activeTabContent = () -> null;

    ExportCoordinator(
            CoordinatorHost host,
            MermaidCoordinator mermaid,
            DiagramCoordinator diagram,
            TypstCoordinator typst,
            Consumer<Path> openPath) {
        this(host, mermaid, diagram, typst, openPath, null);
    }

    /** Allows tests to exercise exports and cancellation without opening a native file dialog. */
    ExportCoordinator(
            CoordinatorHost host,
            MermaidCoordinator mermaid,
            DiagramCoordinator diagram,
            TypstCoordinator typst,
            Consumer<Path> openPath,
            java.util.function.@Nullable Function<FileChooser, File> chooseDestination) {
        this.chooseDestination =
                chooseDestination != null ? chooseDestination : chooser -> chooser.showSaveDialog(dialogOwner());
        this.host = host;
        this.mermaid = mermaid;
        this.diagram = diagram;
        this.typst = typst;
        this.openPath = openPath;
    }

    /**
     * Asked before an export or a print of {@code buffer} (the active one) writes or prints its text — for an
     * encrypted file's, unencrypted. The window sets it; true goes ahead.
     */
    volatile Predicate<EditorBuffer> plaintextOut = buffer -> true;

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("editor.exportPdf", this::exportActivePdf));
        registry.register(Command.of("editor.exportSelectionPdf", this::exportSelectionPdf));
        registry.register(Command.of("preview.exportPdf", this::exportPreviewPdf));
        registry.register(Command.of("preview.exportHtml", this::exportPreviewHtml));
        registry.register(Command.of("preview.copy", this::copyPreview));
        registry.register(Command.of("preview.copyHtml", this::copyPreviewHtml));
        registry.register(Command.of("preview.exportDocx", this::exportPreviewDocx));
        registry.register(Command.of("preview.exportOdt", this::exportPreviewOdt));
        registry.register(Command.of("editor.print", this::printActive));
        registry.register(Command.of("editor.printSelection", this::printSelection));
        registry.register(Command.of("preview.print", this::printPreview));
        registry.register(Command.of("markwhen.exportJson", this::exportMarkwhenJson));
        registry.register(Command.of("file.openLastExport", this::openLastExport));
        registry.register(Command.of("file.cancelPdfExport", this::cancelPdfExports));
    }

    /**
     * Stops the output services and removes the staging directory of every export still running or queued:
     * closing the window drops those exports, and their {@code .editora-export-<n>/} folders used to stay
     * beside the destination. A result that still arrives afterwards is ignored (see {@link #staged}).
     */
    void shutdown() {
        shutDown = true;
        pdfService.shutdown();
        officeService.shutdown();
        printService.shutdown();
        for (StagedExport stage : List.copyOf(pendingStages)) {
            closeOffFx(stage);
        }
        endPdfExportTask();
    }

    /**
     * Exports a CSV as a PDF through the table renderer of the Markdown → PDF pipeline (the grid's right-click
     * menu, {@code csv.exportPdf}, and Export Rendered Preview on a CSV). The table is built from the parsed
     * rows, not from Markdown text, so cells are never re-parsed as markup and the columns are the ones the
     * grid shows (see {@link CsvTableDocument}). While the grid is on screen the table is what the grid
     * shows — see {@link #csvRows}.
     */
    void csvExportPdf(String csvText, @Nullable String baseName) {
        CsvGridPanel.Shown shown = csvRows(csvText);
        Node table = CsvTableDocument.fromRows(shown.header(), shown.rows());
        if (table == null) {
            host.setStatus(tr("status.csv.empty"));
            return;
        }
        choosePdfDestination(baseName, host.activeBuffer(), f -> {
            host.setStatus(tr("status.pdf.exporting"));
            String pageSize = host.settings().getPdfPageSize();
            this.<PdfExportService.Result>staged(
                    f,
                    (out, report) -> pdfService.exportDocument(table, pdfPage(), pdfMeta(baseName), out, report),
                    PdfExportService.Result::ok,
                    message -> new PdfExportService.Result(false, message),
                    r -> {
                        reportPdf(r, f);
                        // After the report, so a failure keeps its own message and dialog.
                        if (r.ok() && r.unrendered() == 0 && shown.filtered()) {
                            host.setStatus(withRowCount(tr("status.pdf.exported", f.toString()), shown));
                        }
                    });
        });
    }

    /**
     * What a CSV print or export holds. While the active buffer's grid is on screen: the grid's visible rows
     * in their displayed order, under its header row when "first row is a header" is on — a filtered,
     * sorted grid used to go out as the whole file in file order. In source mode (no grid state to follow):
     * the whole of {@code csvText} in file order, its first record the header.
     */
    CsvGridPanel.Shown csvRows(String csvText) {
        EditorBuffer b = host.activeBuffer();
        CsvGridPanel.Shown shown = b == null ? null : csvShown.apply(b);
        if (shown != null) {
            return shown;
        }
        return CsvGridPanel.Shown.wholeFile(
                csvText == null || csvText.isBlank() ? List.of() : CsvParser.parse(csvText));
    }

    /** {@code message} followed by "(n of N rows — the grid is filtered)" when a filter left rows out. */
    private static String withRowCount(String message, CsvGridPanel.Shown shown) {
        return shown.filtered()
                ? message + " " + tr("status.csv.filteredRows", shown.rows().size(), shown.totalRows())
                : message;
    }

    /**
     * The page every text PDF (source text, Markdown, CSV table) is laid out on, from the settings: paper,
     * orientation, margin preset, code font size, and the page footer on or off. The image and tree PDFs
     * take only the paper size — {@code ImagePdfWriter} turns each page to fit its picture.
     */
    private PdfPageSpec pdfPage() {
        Settings s = host.settings();
        return new PdfPageSpec(
                s.getPdfPageSize(),
                "landscape".equals(s.getPdfOrientation()),
                PdfPageSpec.marginOf(s.getPdfMargins()),
                s.getPdfCodeFontSize(),
                s.isPdfPageFooter());
    }

    /** The document name (PDF title and footer) and the footer's localised page label. */
    private static PdfDocMeta pdfMeta(@Nullable String name) {
        return new PdfDocMeta(name, Messages.current(), (page, pages) -> tr("pdf.footer.page", page, pages));
    }

    /**
     * Runs an asynchronous export against a staging file beside {@code f} and moves the result over
     * {@code f} only when the export succeeded (see {@link com.editora.io.StagedExport}). The Save dialog has
     * usually just confirmed replacing {@code f}; written directly, a failure partway — a full disk, a tool
     * that exits with an error — left that file truncated, with neither the old export nor the new one.
     *
     * @param export  starts the export to the given path and reports to the given callback
     * @param ok      whether a result is a success
     * @param failure builds a failed result from a message (the staging or the final move failed)
     * @param report  receives the final result, as it did when the export wrote to {@code f} itself
     */
    <R> void staged(
            File f,
            BiConsumer<Path, Consumer<R>> export,
            Predicate<R> ok,
            Function<String, R> failure,
            Consumer<R> report) {
        // The staging folder is made, and the result moved into place, off the FX thread (PERF-01, Pauta 6.2.0).
        OffFx.then("ExportCoordinator.staged", () -> StagedExport.begin(f.toPath()), begun -> {
            StagedExport stage = begun.value();
            if (stage == null) {
                Throwable e = begun.failure();
                report.accept(failure.apply(e == null ? "" : e.getMessage() == null ? e.toString() : e.getMessage()));
                return;
            }
            if (shutDown) { // the window closed while the folder was made
                closeOffFx(stage);
                return;
            }
            pendingStages.add(stage);
            try {
                export.accept(stage.path(), result -> finishStaged(f, stage, result, ok, failure, report));
            } catch (RuntimeException e) {
                pendingStages.remove(stage);
                closeOffFx(stage);
                throw e;
            }
        });
    }

    /** What to say after a staged export's report, by its staging path (the commit lands after the result). */
    private final Map<Path, Runnable> afterReports = new HashMap<>();

    private <R> void finishStaged(
            File f, StagedExport stage, R result, Predicate<R> ok, Function<String, R> failure, Consumer<R> report) {
        pendingStages.remove(stage);
        Runnable after = afterReports.remove(stage.path());
        if (shutDown) { // the window closed meanwhile: nothing is replaced and nobody is left to tell
            closeOffFx(stage); // again — the writer may have still been at work when shutdown() cleaned up
            return;
        }
        if (!ok.test(result)) {
            // The staging folder goes before the failure is told, as when it was removed in place.
            OffFx.run("ExportCoordinator.closeStage", stage::close, e -> report.accept(result));
            return;
        }
        OffFx.run("ExportCoordinator.commit", stage::commit, e -> {
            if (e != null) {
                report.accept(failure.apply(e.getMessage() == null ? e.toString() : e.getMessage()));
                return;
            }
            report.accept(result);
            if (after != null) {
                after.run();
            }
            exported.accept(f.toPath()); // a viewer tab open on the replaced file shows the new one
        });
    }

    /** Drops a staging folder on a thread of its own. */
    private static void closeOffFx(StagedExport stage) {
        Thread.ofVirtual().name("export-stage-close").start(() -> {
            BlockingSites.enter("ExportCoordinator.closeStage");
            stage.close();
        });
    }

    /** {@link #staged} for the PDF service: reports through {@link #reportPdf}. */
    private void stagedPdf(File f, BiConsumer<Path, Consumer<PdfExportService.Result>> export) {
        beginPdfExport();
        try {
            this.<PdfExportService.Result>staged(
                    f,
                    export,
                    PdfExportService.Result::ok,
                    message -> new PdfExportService.Result(false, message),
                    r -> {
                        endPdfExport();
                        reportPdf(r, f);
                    });
        } catch (RuntimeException | Error e) {
            endPdfExport(); // never submitted: no result will come to count it off
            throw e;
        }
    }

    /**
     * Counts a PDF export in. The exports of a window run one at a time, so one that finds another still
     * unfinished says that it is queued (over the caller's "Exporting…"); the first puts the export in the
     * status bar's background-work indicator, which then follows the pages being written.
     */
    private void beginPdfExport() {
        if (pdfExportsPending++ > 0) {
            host.setStatus(tr("status.pdf.queued", pdfExportsPending - 1));
            return;
        }
        pdfService.onProgress(pages -> labelPdfExportTask(tr("status.pdf.exportingPage", pages)));
        labelPdfExportTask(tr("status.pdf.exporting"));
    }

    private void endPdfExport() {
        if (pdfExportsPending > 0 && --pdfExportsPending == 0) {
            endPdfExportTask();
        } else if (pdfExportsPending > 0) {
            labelPdfExportTask(tr("status.pdf.exporting")); // the next one starts: its page count is not this one's
        }
    }

    /** Shows {@code label} as this window's running PDF export (a task's label is fixed, so it is replaced). */
    private void labelPdfExportTask(String label) {
        if (shutDown || pdfExportsPending == 0) {
            return; // a progress report that arrived after the last result
        }
        endPdfExportTask();
        pdfExportTask = host.startBackgroundTask(label);
    }

    private void endPdfExportTask() {
        AutoCloseable task = pdfExportTask;
        pdfExportTask = null;
        if (task != null) {
            try {
                task.close();
            } catch (Exception ignored) {
                // a status-bar entry that will not close is not worth failing an export over
            }
        }
    }

    /**
     * Cancels this window's PDF exports — the one being written and any queued behind it ({@code
     * file.cancelPdfExport}). Each then reports "cancelled" through {@link #reportPdf}; its staging file is
     * dropped and the destination keeps what it had.
     */
    void cancelPdfExports() {
        if (pdfExportsPending == 0 || !pdfService.cancelAll()) {
            host.setStatus(tr("status.pdf.nothingToCancel"));
        }
    }

    /**
     * Opens the file this window exported last ({@code file.openLastExport}): a PDF or a text format in a
     * tab, an office document — which Editora cannot show — in the application the system opens it with.
     */
    void openLastExport() {
        Path file = lastExported;
        if (file == null) {
            host.setStatus(tr("status.export.none"));
            return;
        }
        // still there? looked at off the FX thread (PERF-01, Pauta 6.2.0)
        OffFx.then("export-look", () -> Files.isRegularFile(file), there -> {
            if (!there.or(false)) {
                host.setStatus(tr("status.export.gone", file.toString()));
                return;
            }
            openExported(file);
        });
    }

    private void openExported(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".docx") || name.endsWith(".odt") || name.endsWith(".xlsx") || name.endsWith(".ods")) {
            // Not host.openExternalUrl: that is the choke point for links found in documents, which refuses
            // a file: URL outside the project — so it refused every document this window had just written.
            if (systemOpener == null) {
                host.setStatus(tr("status.office.exported", file.toString())); // nothing to open it: say where it is
            } else {
                systemOpener.accept(file);
            }
        } else {
            openPath.accept(file);
        }
    }

    /** {@link #staged} for the office service: reports through {@link #reportOffice}. */
    private void stagedOffice(File f, BiConsumer<Path, Consumer<OfficeExportService.Result>> export) {
        this.<OfficeExportService.Result>staged(
                f,
                export,
                OfficeExportService.Result::ok,
                message -> new OfficeExportService.Result(false, message),
                r -> reportOffice(r, f));
    }

    /** Opens the print preview for a CSV through the same directly-built table (see {@link #csvExportPdf}). */
    void csvPrint(String csvText) {
        if (printBusy()) {
            return;
        }
        CsvGridPanel.Shown shown = csvRows(csvText);
        Node table = CsvTableDocument.fromRows(shown.header(), shown.rows());
        if (table == null) {
            host.setStatus(tr("status.csv.empty"));
            return;
        }
        PrintPreview.Job job = printJobs.get();
        EditorBuffer active = host.activeBuffer();
        if (job == null) {
            noPrinter(() -> csvExportPdf(csvText, active == null ? null : bufferBaseName(active)));
            return;
        }
        preparePrint(() -> printService.prepareDocument(
                table,
                null,
                active == null ? null : bufferBaseName(active),
                host.settings().isPdfPageFooter(),
                prepared -> openPrintPreview(job, prepared)));
        if (shown.filtered()) { // say that the preview about to open is not the whole file
            host.setStatus(withRowCount(tr("status.print.preparing"), shown));
        }
    }

    /**
     * Exports the complete Project Map layout—not merely the visible viewport—to a PDF. The map is rendered
     * only after a destination was chosen, on a landscape page when it is wider than tall.
     */
    void exportProjectMapPdf(ProjectMapOutput output) {
        exportProjectMapPdf(output, output.baseName());
    }

    /** As {@link #exportProjectMapPdf(ProjectMapOutput)}, suggesting {@code baseName} for the file. */
    void exportProjectMapPdf(ProjectMapOutput output, @Nullable String baseName) {
        overMapWindow(output, () -> {
            choosePdfDestination(baseName, null, file -> {
                String pageSize = host.settings().getPdfPageSize();
                boolean landscape = output.landscape();
                double[] printable = ImagePdfWriter.printableSize(pageSize, landscape);
                ProjectMapOutput.Rendered rendered = output.render(printable[0], printable[1]);
                if (rendered == null) {
                    host.setStatus(tr("status.projectMap.outputEmpty"));
                    return;
                }
                host.setStatus(tr("status.pdf.exporting"));
                String note = projectMapOutputNote(rendered.plan());
                this.<PdfExportService.Result>staged(
                        file,
                        (out, report) -> pdfService.exportFxPages(
                                rendered.pages(),
                                rendered.pointsPerPixel(),
                                pageSize,
                                landscape,
                                projectMapTexts(rendered),
                                out,
                                report),
                        PdfExportService.Result::ok,
                        message -> new PdfExportService.Result(false, message),
                        result -> {
                            reportPdf(result, file);
                            if (result.ok() && note != null) {
                                host.setStatus(note); // after "exported": how the map was fitted is the part to act on
                            }
                        });
            });
            return null;
        });
    }

    /**
     * Opens the normal Print Preview flow for the complete Project Map layout. The map is rendered for the
     * page layout in use, and again if the print dialog changes it.
     */
    void printProjectMap(ProjectMapOutput output) {
        if (printBusy()) {
            return;
        }
        PrintPreview.Job job = printJobs.get();
        if (job == null) {
            overMapWindow(output, () -> {
                noPrinter(() -> exportProjectMapPdf(output));
                return null;
            });
            return;
        }
        if (output.landscape()) {
            job.useLandscape();
        }
        PageLayout first = job.layout();
        ProjectMapOutput.Rendered preview = output.render(first.getPrintableWidth(), first.getPrintableHeight());
        if (preview == null) {
            job.cancel();
            host.setStatus(tr("status.projectMap.outputEmpty"));
            return;
        }
        String note = projectMapOutputNote(preview.plan());
        host.setStatus(note == null ? tr("status.print.preparing") : note);
        overMapWindow(output, () -> {
            openPrintPreview(job, new PrintService.Prepared(projectMapPaginator(output, first, preview), null));
            return null;
        });
    }

    /** The window this coordinator's dialogs are opened over while a Project Map output asks; else none. */
    private javafx.stage.@Nullable Window dialogOwnerOverride;

    /** Whose window a dialog belongs over: the Map window's during its Print/PDF, else this editor window. */
    Window dialogOwner() {
        Window override = dialogOwnerOverride;
        return override != null ? override : host.window();
    }

    /** Runs {@code work} with the output's window (the Map's) as the owner of the dialogs it opens. */
    private <T> @Nullable T overMapWindow(ProjectMapOutput output, Supplier<@Nullable T> work) {
        Window previous = dialogOwnerOverride;
        Window owner = output == null ? null : output.owner(); // tests hand in no map at all
        dialogOwnerOverride = owner != null && owner.isShowing() ? owner : previous;
        try {
            return work.get();
        } finally {
            dialogOwnerOverride = previous;
        }
    }

    /** Reuses the render made for {@code first}; any other layout (chosen in the print dialog) renders again. */
    private static PrintService.Paginator projectMapPaginator(
            ProjectMapOutput output, PageLayout first, ProjectMapOutput.Rendered preview) {
        return layout -> {
            ProjectMapOutput.Rendered rendered = layout.getPrintableWidth() == first.getPrintableWidth()
                            && layout.getPrintableHeight() == first.getPrintableHeight()
                    ? preview
                    : output.render(layout.getPrintableWidth(), layout.getPrintableHeight());
            if (rendered == null) {
                rendered = preview;
            }
            return PrintService.pagedImages(rendered.pages(), rendered.pointsPerPixel(), layout);
        };
    }

    /** The map's names per page, for the PDF's invisible text layer: a viewer's Find reaches them (position 16). */
    static List<List<ImagePdfWriter.TextBox>> projectMapTexts(ProjectMapOutput.Rendered rendered) {
        List<List<ImagePdfWriter.TextBox>> texts = new ArrayList<>();
        for (List<ProjectMapOutput.Label> page : rendered.labels()) {
            texts.add(page.stream()
                    .map(label -> new ImagePdfWriter.TextBox(
                            label.text(), label.x(), label.y(), label.width(), label.height()))
                    .toList());
        }
        return texts;
    }

    /** What the user should know about how the map met the page, or null when it simply fitted. Pure. */
    static @Nullable String projectMapOutputNote(ProjectMapOutputPlan.Plan plan) {
        if (plan.pageCapped()) { // the map needed more pages than one output makes
            return tr("status.projectMap.outputCapped", plan.pages().size());
        }
        if (plan.detailReduced()) {
            return tr("status.projectMap.outputCannotKeepDetail", plan.pages().size());
        }
        if (plan.tiled()) {
            return tr("status.projectMap.outputPages", plan.pages().size()); // pages, not the grid's cells
        }
        if (plan.scaledDown()) {
            return tr("status.projectMap.outputScaled", (int) Math.round(plan.paperScale() * 100));
        }
        return null;
    }

    /** Exports parsed CSV rows to a spreadsheet — {@code xlsx} true → Excel {@code .xlsx}, else ODF {@code .ods}. */
    void csvExportSpreadsheet(List<List<String>> rows, boolean hasHeader, String baseName, boolean xlsx) {
        if (rows == null || rows.isEmpty()) {
            host.setStatus(tr("status.csv.empty"));
            return;
        }
        String ext = xlsx ? "xlsx" : "ods";
        String filter = xlsx ? "Excel" : "OpenDocument Spreadsheet";
        chooseOfficeDestination(baseName, ext, filter, host.activeBuffer(), f -> {
            host.setStatus(tr("status.office.exporting"));
            stagedOffice(f, (out, cb) -> {
                if (xlsx) {
                    officeService.exportXlsx(rows, hasHeader, out, cb);
                } else {
                    officeService.exportOds(rows, hasHeader, out, cb);
                }
            });
        });
    }

    /**
     * {@code csv.exportExcel} / {@code csv.exportOds} and the grid's two menu items: the same rows as the PDF
     * and the print (see {@link #csvRows}), so the four outputs of one grid agree. The header row is bold
     * when there is one.
     */
    void csvExportSpreadsheet(String csvText, String baseName, boolean xlsx) {
        CsvGridPanel.Shown shown = csvRows(csvText);
        List<List<String>> rows = shown.withHeader();
        if (rows.isEmpty()) {
            host.setStatus(tr("status.csv.empty"));
            return;
        }
        String ext = xlsx ? "xlsx" : "ods";
        chooseOfficeDestination(baseName, ext, xlsx ? "Excel" : "OpenDocument Spreadsheet", host.activeBuffer(), f -> {
            host.setStatus(tr("status.office.exporting"));
            boolean hasHeader = shown.header() != null;
            this.<OfficeExportService.Result>staged(
                    f,
                    (out, cb) -> {
                        if (xlsx) {
                            officeService.exportXlsx(rows, hasHeader, out, cb);
                        } else {
                            officeService.exportOds(rows, hasHeader, out, cb);
                        }
                    },
                    OfficeExportService.Result::ok,
                    message -> new OfficeExportService.Result(false, message),
                    r -> {
                        reportOffice(r, f);
                        if (r.ok() && shown.filtered()) {
                            host.setStatus(withRowCount(tr("status.office.exported", f.toString()), shown));
                        }
                    });
        });
    }

    // --- the active tab: a text buffer, an image, or something with nothing to put on a page -------------

    /**
     * {@code editor.print}: prints the active buffer's text, or the picture of an image tab. A PDF or hex
     * viewer tab has neither — the command is disabled there, and says so when reached by its key chord
     * (it used to answer "No file open" with a file plainly open).
     */
    void printActive() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        if (host.activeBuffer() != null) {
            printCode();
        } else if (activeTabContent.get() instanceof ImageViewerPane image) {
            printImage(image);
        } else {
            host.setStatus(tr(activeTabContent.get() == null ? "status.noFileOpen" : "status.print.noText"));
        }
    }

    /** {@code editor.exportPdf}: the PDF twin of {@link #printActive}. */
    void exportActivePdf() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        if (host.activeBuffer() != null) {
            exportCodePdf();
        } else if (activeTabContent.get() instanceof ImageViewerPane image) {
            exportImagePdf(image);
        } else {
            host.setStatus(tr(activeTabContent.get() == null ? "status.noFileOpen" : "status.pdf.noText"));
        }
    }

    /** Opens the Print Preview for the picture of an image tab, on the image-page path the Project Map uses. */
    void printImage(ImageViewerPane pane) {
        if (printBusy()) {
            return;
        }
        Image image = pane.printableImage();
        if (image == null) {
            host.setStatus(tr("status.print.imageNotLoaded"));
            return;
        }
        PrintPreview.Job job = printJobs.get();
        if (job == null) {
            noPrinter(() -> exportImagePdf(pane));
            return;
        }
        List<PageImage> pages = pageImage(image);
        if (pages == null) {
            host.setStatus(tr("status.print.imageNotLoaded"));
            return;
        }
        preparePrint(() -> printService.preparePageImages(pages, prepared -> openPrintPreview(job, prepared)));
    }

    /** Exports the picture of an image tab to a PDF page of the configured size. */
    void exportImagePdf(ImageViewerPane pane) {
        Image image = pane.printableImage();
        if (image == null) {
            host.setStatus(tr("status.print.imageNotLoaded"));
            return;
        }
        Path path = pane.getPath();
        choosePdfDestination(
                path == null || path.getFileName() == null
                        ? null
                        : path.getFileName().toString(),
                null,
                f -> {
                    List<PageImage> pages = pageImage(image);
                    if (pages == null) {
                        host.setStatus(tr("status.print.imageNotLoaded"));
                        return;
                    }
                    host.setStatus(tr("status.pdf.exporting"));
                    String pageSize = host.settings().getPdfPageSize();
                    stagedPdf(f, (out, report) -> pdfService.exportPageImages(pages, pageSize, out, report));
                });
    }

    /**
     * An image tab's picture as the one-pixel-per-point page image the raster print and PDF paths take, or
     * null when it cannot be encoded as a PNG.
     */
    private static java.util.@Nullable List<PageImage> pageImage(Image image) {
        byte[] png = PreviewImageLoader.imageToPng(image);
        return png == null ? null : List.of(PageImage.of(png));
    }

    // --- the selection only -------------------------------------------------------------------------------

    /** The text a selection is cut from, and the selection widened to whole lines of it. */
    record SelectedLines(EditorBuffer buffer, String text, LineSelection lines) {}

    /**
     * The active buffer's selection as whole lines of its file, or null — with the reason in the status bar —
     * when there is no buffer or nothing is selected. The lines are numbered as in the file: a narrowed
     * buffer shows only part of it, so the selection is mapped into the whole text. A filtered log view shows
     * lines that are not adjacent in the file; there the visible text is used and numbered as shown.
     */
    @Nullable
    SelectedLines selectedLines() {
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            host.setStatus(tr(activeTabContent.get() == null ? "status.noFileOpen" : "status.print.noText"));
            return null;
        }
        CodeArea area = b.getFocusedArea() == null ? b.getArea() : b.getFocusedArea();
        IndexRange selection = area.getSelection();
        boolean partial = b.isLogFiltered();
        String text = partial ? area.getText() : b.getContent();
        int shift = partial ? 0 : b.narrowStart();
        LineSelection lines = LineSelection.of(text, selection.getStart() + shift, selection.getEnd() + shift);
        if (lines == null) {
            host.setStatus(tr("status.print.noSelection"));
            return null;
        }
        return new SelectedLines(b, text, lines);
    }

    /**
     * {@code editor.printSelection}: prints the selected lines of the active buffer — whole lines, with the
     * file's grammar and the line numbers they have in the file.
     */
    void printSelection() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        if (printBusy()) {
            return;
        }
        SelectedLines selected = selectedLines();
        if (selected == null) {
            return;
        }
        PrintPreview.Job job = printJobs.get();
        if (job == null) {
            host.setStatus(tr("status.print.noPrinter"));
            return;
        }
        Settings s = host.settings();
        String grammar = grammarKey(selected.buffer());
        LineSelection lines = selected.lines();
        preparePrint(() -> printService.prepareCodeLines(
                selected.text(),
                lines.start(),
                lines.end(),
                lines.firstLine(),
                grammar,
                s.isPdfSyntaxHighlighting(),
                s.isPdfLineNumbers(),
                s.getTabSize(),
                bufferBaseName(selected.buffer()),
                s.isPdfPageFooter(),
                prepared -> openPrintPreview(job, prepared)));
    }

    /** {@code editor.exportSelectionPdf}: the PDF twin of {@link #printSelection}. */
    void exportSelectionPdf() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        SelectedLines selected = selectedLines();
        if (selected == null) {
            return;
        }
        EditorBuffer b = selected.buffer();
        choosePdfDestination(bufferBaseName(b), b, f -> {
            Settings s = host.settings();
            host.setStatus(tr("status.pdf.exporting"));
            String grammar = grammarKey(b);
            LineSelection lines = selected.lines();
            stagedPdf(
                    f,
                    (out, report) -> pdfService.exportCodeLines(
                            selected.text(),
                            lines.start(),
                            lines.end(),
                            lines.firstLine(),
                            grammar,
                            s.isPdfSyntaxHighlighting(),
                            s.isPdfLineNumbers(),
                            s.getTabSize(),
                            pdfPage(),
                            pdfMeta(bufferBaseName(b)),
                            out,
                            report));
        });
    }

    /**
     * The editor's right-click items for printing and exporting — Print…, Export to PDF… and, while text is
     * selected, their selection-only twins — followed by {@code others} (the items already contributed
     * there) after a separator.
     */
    List<MenuItem> editorMenuItems(EditorBuffer buffer, List<MenuItem> others) {
        List<MenuItem> items = new ArrayList<>();
        items.add(MenuChords.tag(
                LazyContextMenu.item(tr("menu.print"), Icons.print(), this::printActive), "editor.print"));
        items.add(MenuChords.tag(
                LazyContextMenu.item(tr("menu.exportPdf"), Icons.saveAs(), this::exportActivePdf), "editor.exportPdf"));
        CodeArea area = buffer.getFocusedArea() == null ? buffer.getArea() : buffer.getFocusedArea();
        if (area.getSelection().getLength() > 0) {
            items.add(MenuChords.tag(
                    LazyContextMenu.item(tr("menu.printSelection"), Icons.print(), this::printSelection),
                    "editor.printSelection"));
            items.add(MenuChords.tag(
                    LazyContextMenu.item(tr("menu.exportSelectionPdf"), Icons.saveAs(), this::exportSelectionPdf),
                    "editor.exportSelectionPdf"));
        }
        if (others != null && !others.isEmpty()) {
            items.add(new SeparatorMenuItem());
            items.addAll(others);
        }
        return items;
    }

    /**
     * Exports the active buffer's source text to a syntax-highlighted, light-themed PDF (any text file).
     * Honors the Settings toggles (line numbers, syntax highlighting) + page size. Runs off the FX thread.
     */
    void exportCodePdf() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            host.setStatus(tr("status.noFileOpen"));
            return;
        }
        choosePdfDestination(bufferBaseName(b), b, f -> {
            Settings s = host.settings();
            host.setStatus(tr("status.pdf.exporting"));
            String content = b.getContent();
            String grammar = grammarKey(b);
            stagedPdf(
                    f,
                    (out, report) -> pdfService.exportCode(
                            content,
                            grammar,
                            s.isPdfSyntaxHighlighting(),
                            s.isPdfLineNumbers(),
                            s.getTabSize(),
                            pdfPage(),
                            pdfMeta(bufferBaseName(b)),
                            out,
                            report));
        });
    }

    /**
     * Exports the active buffer's rendered preview to PDF: a Mermaid {@code .mmd} diagram via mmdc's
     * native vector PDF, or a Markdown document via the native PDF writer; a CSV grid goes out as the table
     * {@code csv.exportPdf} writes. A buffer whose preview cannot be put on a page is told so here, before
     * the Save dialog — not by an error dialog after a destination was chosen.
     */
    void exportPreviewPdf() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.hasCsvPreview()) {
            csvExportPdf(b.getContent(), bufferBaseName(b));
            return;
        }
        if (b == null || !b.hasExportablePreview()) {
            host.setStatus(tr("status.pdf.noPreview"));
            return;
        }
        if (previewUnparsable(b)) {
            host.setStatus(tr("status.pdf.cannotExportUnparsed"));
            return;
        }
        choosePdfDestination(bufferBaseName(b), b, f -> {
            host.setStatus(tr("status.pdf.exporting"));
            String pageSize = host.settings().getPdfPageSize();
            if (b.isTypst()) { // Typst — native CLI render to a (multi-page) PDF; TypstRenderer stages it itself
                typst.exportToPath(
                        b.getContent(),
                        b.getPath(),
                        f.toPath(),
                        r -> reportPdf(new PdfExportService.Result(r.ok(), r.message()), f));
                return;
            }
            stagedPdf(f, (out, report) -> exportPreviewPdfTo(b, pageSize, out, report));
        });
    }

    /**
     * Whether {@code b}'s preview is a JSON/YAML/TOML or XML tree whose source does not parse, so that
     * {@link EditorBuffer#snapshotPreviewChunks} would have nothing to draw. Follows the order of the export
     * branches and of that method: only the snapshot previews are asked, and a workflow or a pom summary is
     * drawn whatever the parse says. Parses the text, so it is asked when a command runs — never to gate a menu.
     */
    static boolean previewUnparsable(EditorBuffer b) {
        if (b.isTypst()
                || b.isMarkdown()
                || b.hasNotebookPreview()
                || b.isDiagram()
                || b.isRenderedDiagram()
                || b.isSvg()) {
            return false; // rendered from the source by their own pipeline, not from a snapshot
        }
        if (b.hasGithubActionsPreview()) {
            return false;
        }
        String text = b.getArea().getText();
        if (b.isStructured()) {
            return !StructuredParser.parse(text, b.structuredFormat()).ok();
        }
        return !b.hasPomPreview() && b.isXml() && !XmlParser.parse(text).ok();
    }

    /** Renders {@code b}'s preview as a PDF at {@code out} (a staging path — see {@link #stagedPdf}). */
    private void exportPreviewPdfTo(
            EditorBuffer b, String pageSize, Path out, Consumer<PdfExportService.Result> report) {
        if (b.hasNotebookPreview()) { // its cells as Markdown, made off the FX thread, then as a Markdown file
            Path baseDir = b.getPath() == null ? null : b.getPath().getParent();
            String json = b.getContent();
            OffFx.then(
                    "notebook-markdown",
                    () -> NotebookPreviewText.of(json),
                    md -> pdfService.exportMarkdown(
                            md.or(""),
                            baseDir,
                            pdfPage(),
                            pdfMeta(bufferBaseName(b)),
                            mermaid.mmdcCommandOrNull(),
                            out,
                            report));
        } else if (b.isMarkdown()) {
            Path baseDir = b.getPath() == null ? null : b.getPath().getParent();
            pdfService.exportMarkdown(
                    b.getContent(),
                    baseDir,
                    pdfPage(),
                    pdfMeta(bufferBaseName(b)),
                    mermaid.mmdcCommandOrNull(),
                    out,
                    report);
        } else if (b.isDiagram()) { // Mermaid (.mmd) — CLI render to PDF
            mermaid.exportDiagram(
                    b.getContent(), out, r -> report.accept(new PdfExportService.Result(r.ok(), r.message())));
        } else if (b.isRenderedDiagram()) { // Graphviz DOT / PlantUML — CLI render to PDF
            diagram.exportToPath(
                    b.diagramKind(),
                    b.getContent(),
                    out,
                    r -> report.accept(new PdfExportService.Result(r.ok(), r.message())));
        } else if (b.isSvg()) { // rasterize the SVG source (on the export thread) and embed it as a PDF page
            pdfService.exportSvg(
                    b.getContent().getBytes(StandardCharsets.UTF_8), tr("status.pdf.noPreview"), pageSize, out, report);
        } else { // Markwhen timeline / JSON-YAML-TOML tree / XML tree — snapshot the rendered preview (light)
            b.snapshotPreviewChunks(Themes.lightUserAgentStylesheet(), this::snapshotProgress, snap -> {
                if (snap == null || snap.images().isEmpty()) {
                    report.accept(new PdfExportService.Result(false, tr("status.pdf.noPreview")));
                    return;
                }
                host.setStatus(tr("status.pdf.exporting"));
                pdfService.exportPageImages(PageImage.of(snap), pageSize, out, r -> {
                    if (r.ok() && snap.truncated()) { // after the plain "exported": the PDF is not the whole tree
                        afterReports.put(
                                out,
                                () -> host.setStatus(
                                        tr("status.pdf.exportedTruncated", snap.shownRows(), snap.totalRows())));
                    }
                    report.accept(r);
                });
            });
        }
    }

    /** Status while a tree preview is snapshotted chunk by chunk (it takes several pulses of the FX thread). */
    private void snapshotProgress(int done, int total) {
        if (total > 1) {
            host.setStatus(tr("status.preview.snapshotting", Math.round(100f * done / total)));
        }
    }

    /**
     * Copies the active buffer's rendered preview to the clipboard. Markdown lands as rich text (a
     * {@code text/html} flavor beside the plain text), so it pastes formatted into Word / Teams / Gmail;
     * a diagram copies its source. The palette twin of the preview's right-click Copy.
     */
    void copyPreview() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.hasPreview()) {
            host.setStatus(tr("status.preview.none"));
            return;
        }
        b.copyPreviewToClipboard();
        host.setStatus(tr(b.isMarkdown() ? "status.preview.copiedRich" : "status.preview.copied"));
    }

    /** Copies the active Markdown buffer's preview as HTML <em>markup</em> (for pasting into an HTML file). */
    void copyPreviewHtml() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.copyPreviewHtmlSource()) {
            host.setStatus(tr("status.html.notMarkdown"));
            return;
        }
        host.setStatus(tr("status.preview.copiedHtml"));
    }

    /** Exports the active Markdown buffer's rendered preview to a standalone HTML file. */
    void exportPreviewHtml() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.isMarkdown()) {
            host.setStatus(tr("status.html.notMarkdown"));
            return;
        }
        chooseHtmlDestination(bufferBaseName(b), b, f -> {
            String base = bufferBaseName(b);
            int dot = base.lastIndexOf('.');
            String title = dot > 0 ? base.substring(0, dot) : base;
            String markdown = b.getContent();
            boolean math = host.settings().isMathSupport();
            Path source = b.getPath();
            List<String> mmdc = mermaid == null ? null : mermaid.mmdcCommandOrNull();
            var options = new MarkdownHtmlExport.Options(
                    host.settings().isHtmlExportHighlightCode(),
                    host.settings().isHtmlExportEmbedImages(),
                    source != null && Vfs.isLocal(source) ? source.getParent() : null,
                    mmdc,
                    MarkdownHtmlExport.painter(CodeHtml::toClassHtml, () -> CodeHtml.classCss(".markdown-body")));
            Supplier<@Nullable Exception> write = () -> {
                try {
                    String html = MarkdownHtmlExport.toHtml(markdown, title, math, options);
                    StagedExport.writeString(f.toPath(), html);
                    return null;
                } catch (Exception ex) {
                    return ex;
                }
            };
            // Whether it reads image files or runs Mermaid is a look through the whole source: made off the FX
            // thread too (PERF-01, Pauta 6.2.0), then the export goes on.
            OffFx.then(
                    HTML_EXPORT_CHECK_SITE,
                    () -> MarkdownHtmlExport.readsFilesOrRunsTools(markdown, options),
                    slow -> exportHtml(f, write, Boolean.TRUE.equals(slow.value()) || !slow.ok()));
        });
    }

    /** The name the HTML export's look through the source is heard by, on its own thread. */
    static final String HTML_EXPORT_CHECK_SITE = "html-export-check";

    /** Writes the HTML export: with a progress chip when it reads files or runs tools, else quietly. */
    private void exportHtml(File f, Supplier<@Nullable Exception> write, boolean slow) {
        if (!slow) {
            // text only: nothing to wait for, but still built and written off the FX thread (PERF-01, Pauta 6.2.0)
            OffFx.then("html-export", write::get, done -> htmlExported(f, done.value(), true));
            return;
        }
        // Off the FX thread: embedding reads image files, and a Mermaid block runs the CLI.
        AutoCloseable task = host.startBackgroundTask(tr("dialog.htmlExport.title"));
        htmlExport = CompletableFuture.supplyAsync(
                        write,
                        runnable -> Thread.ofVirtual().name("html-export").start(runnable))
                .thenAcceptAsync(
                        failure -> {
                            try {
                                task.close();
                            } catch (Exception ignored) {
                                // the progress chip is cosmetic
                            }
                            htmlExported(f, failure, false);
                        },
                        Platform::runLater);
    }

    private void htmlExported(File f, @Nullable Exception failure, boolean modal) {
        if (failure == null) {
            lastExported = f.toPath();
            host.setStatus(tr("status.html.exported", f.toString()));
            openPath.accept(f.toPath()); // show the generated HTML in a tab
            return;
        }
        String msg = failureDetail(failure.getMessage());
        host.setStatus(tr("status.html.exportFailed", msg));
        Alert alert = failureAlert(tr("dialog.htmlExport.title"), tr("dialog.htmlExport.failed"), msg);
        if (modal) {
            Dialogs.showAndWait(alert);
        } else {
            Dialogs.show(alert);
        }
    }

    /** The HTML export under way or last finished (tests wait on it). */
    CompletableFuture<Void> htmlExport = CompletableFuture.completedFuture(null);

    /** A Save dialog defaulting to {@code <base-without-ext>.html}. */
    private void chooseHtmlDestination(String base, EditorBuffer source, Consumer<File> then) {
        chooseExportDestination(tr("dialog.htmlExport.title"), base, "document", "html", "HTML", source, then);
    }

    /**
     * The buffer's file name — from its on-disk path when saved, else its suggested display name, else a
     * default. Drives the syntax-highlighting grammar lookup and the default export file name (PDF, Mermaid).
     * ({@code EditorBuffer.getDisplayName()} is null for a saved file, so the path must be consulted.)
     */
    static String bufferBaseName(EditorBuffer b) {
        if (b.getPath() != null) {
            return b.getPath().getFileName().toString();
        }
        String dn = b.getDisplayName();
        return dn == null || dn.isBlank() ? "document" : dn;
    }

    /**
     * The key used to resolve a buffer's grammar for export/print — its <em>full path</em> (so
     * location-based types like {@code ~/.ssh/config} or {@code /etc/hosts} resolve, matching the live
     * editor), or its display base name for an unsaved buffer.
     */
    static String grammarKey(EditorBuffer b) {
        return b.getPath() != null ? b.getPath().toString() : bufferBaseName(b);
    }

    /** A Save dialog defaulting to {@code <base-without-ext>.pdf}. */
    private void choosePdfDestination(@Nullable String base, @Nullable EditorBuffer source, Consumer<File> then) {
        chooseExportDestination(tr("dialog.pdfExport.title"), base, "document", "pdf", "PDF", source, then);
    }

    /**
     * The one Save dialog of every export: named {@code <base-without-ext>.<ext>}, opening beside
     * {@code source} when that is a saved local file and otherwise where this window last exported to (kept
     * for the session only). Returns the chosen file with {@code .<ext>} added when the typed name lacks it —
     * the GTK dialog does not add one, and the export was then written under a name nothing opens — or null
     * when the dialog, or the question about replacing a file, was cancelled.
     *
     * @param title        the dialog title, or null for the platform's
     * @param fallbackBase the file name when {@code base} is null
     * @param source       the buffer being exported, or null when the export is not of a file
     */
    private void chooseExportDestination(
            @Nullable String title,
            @Nullable String base,
            String fallbackBase,
            String ext,
            String filterName,
            @Nullable EditorBuffer source,
            Consumer<File> then) {
        FileChooser chooser = new FileChooser();
        if (title != null) {
            chooser.setTitle(title);
        }
        int dot = base == null ? -1 : base.lastIndexOf('.');
        chooser.setInitialFileName((base == null ? fallbackBase : dot > 0 ? base.substring(0, dot) : base) + "." + ext);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(filterName, "*." + ext));
        File directory = lastExportDirectory;
        if (source != null
                && source.getPath() != null
                && source.getPath().getParent() != null
                && host.isLocalBuffer(source)) {
            directory = source.getPath().getParent().toFile();
        }
        // No look at the folder first (PERF-01, Pauta 6.2.0): a folder that has since been deleted makes the native
        // dialog throw, and ChooserStart then shows it again without a start folder.
        ChooserStart.set(chooser, directory == null ? null : directory.toPath());
        File chosen = ChooserStart.show(chooser, chooseDestination::apply);
        if (chosen == null) {
            return;
        }
        File target = withExtension(chosen, ext);
        if (target.getAbsoluteFile().getParentFile() != null) {
            lastExportDirectory = target.getAbsoluteFile().getParentFile();
        }
        if (target.equals(chosen)) {
            then.accept(target); // the Save dialog asked about replacing it already
            return;
        }
        // The Save dialog asked about replacing the name as typed. The name with the extension added is a
        // different file, which nobody has agreed to replace yet: whether it is there is looked at off the FX
        // thread (PERF-01, Pauta 6.2.0), then asked about, over the same window the dialog was.
        Window owner = dialogOwnerOverride;
        OffFx.then("ExportCoordinator.chooseExportDestination", target::exists, there -> {
            Window previous = dialogOwnerOverride;
            dialogOwnerOverride = owner;
            try {
                if (!Boolean.TRUE.equals(there.value()) || confirmReplace.test(target)) {
                    then.accept(target);
                }
            } finally {
                dialogOwnerOverride = previous;
            }
        });
    }

    /** {@code file}, with {@code .<ext>} appended unless its name already ends in it (in either case). */
    static File withExtension(File file, String ext) {
        String suffix = "." + ext;
        String name = file.getName();
        boolean has = name.length() > suffix.length()
                && name.regionMatches(true, name.length() - suffix.length(), suffix, 0, suffix.length());
        return has ? file : new File(file.getParentFile(), name + suffix);
    }

    /** Asks whether an export may replace {@code file}; the wording is Save As's. */
    private boolean confirmReplace(File file) {
        return Confirm.ask(dialogOwner(), FileWorkflowCoordinator.overwriteQuestion(file.getName()));
    }

    /** Exports the active Markwhen buffer's parsed timeline to a JSON file (preview menu + palette). */
    void exportMarkwhenJson() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.isMarkwhen()) {
            host.setStatus(tr("status.markwhen.notMarkwhen"));
            return;
        }
        chooseExportDestination(null, bufferBaseName(b), "timeline", "json", "JSON", b, f -> {
            String text = b.getContent();
            // parsed and written off the FX thread (PERF-01, Pauta 6.2.0)
            OffFx.run(
                    "markwhen-export",
                    () -> StagedExport.writeString(f.toPath(), MarkwhenJson.toJson(MarkwhenParser.parse(text))),
                    failure -> host.setStatus(
                            failure == null
                                    ? tr("status.markwhen.jsonExported", f.getName())
                                    : tr(
                                            "status.markwhen.exportFailed",
                                            failure.getMessage() == null ? failure.toString() : failure.getMessage())));
        });
    }

    /** Reports a PDF export result: status + (on failure) an error dialog. */
    private void reportPdf(PdfExportService.Result r, File f) {
        if (PdfExportService.cancelled(r)) {
            host.setStatus(tr("status.pdf.cancelled")); // asked for: no error dialog
            return;
        }
        if (r.ok()) {
            lastExported = f.toPath();
            // Characters no installed font could draw were written as "?", and a Mermaid block that failed to
            // render went out as its source: say so rather than a bare "Exported".
            if (r.unrendered() > 0) {
                host.setStatus(tr("status.pdf.exportedUnrendered", f.toString(), r.unrendered()));
            } else if (r.failedDiagrams() > 0) {
                host.setStatus(tr("status.pdf.exportedDiagramsFailed", f.toString(), r.failedDiagrams()));
            } else {
                host.setStatus(tr("status.pdf.exported", f.toString()));
            }
        } else {
            String msg = failureDetail(r.message());
            host.setStatus(tr("status.pdf.exportFailed", msg));
            Dialogs.showAndWait(failureAlert(tr("dialog.pdfExport.title"), tr("dialog.pdfExport.failed"), msg));
        }
    }

    /** What a failure dialog and the status bar say went wrong: the message, or a sentence when there is none. */
    static String failureDetail(@Nullable String message) {
        return message == null || message.isBlank() ? tr("dialog.export.noDetails") : message;
    }

    /** The error dialog of a failed export or print: what failed as the header, why as the content. */
    Alert failureAlert(String title, String header, String detail) {
        Alert err = Dialogs.styled(new Alert(Alert.AlertType.ERROR));
        err.initOwner(host.window());
        err.setTitle(title);
        err.setHeaderText(header);
        err.setContentText(detail);
        return err;
    }

    /** Exports the active Markdown preview to a MS Word {@code .docx} (Apache POI). */
    void exportPreviewDocx() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        exportPreviewOffice(true);
    }

    /** Exports the active Markdown preview to an OpenDocument Text {@code .odt} (hand-rolled). */
    void exportPreviewOdt() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        exportPreviewOffice(false);
    }

    private void exportPreviewOffice(boolean docx) {
        EditorBuffer b = host.activeBuffer();
        // Word/ODT render the Markdown document model — diagrams (.mmd) aren't supported, only Markdown.
        if (b == null || !b.isMarkdown()) {
            host.setStatus(tr("status.office.notMarkdown"));
            return;
        }
        String ext = docx ? "docx" : "odt";
        String filter = docx ? "Word" : "OpenDocument";
        chooseOfficeDestination(bufferBaseName(b), ext, filter, b, f -> {
            host.setStatus(tr("status.office.exporting"));
            Path baseDir = b.getPath() == null ? null : b.getPath().getParent();
            List<String> mmdc = mermaid.mmdcCommandOrNull(); // ```mermaid blocks → diagram images
            String markdown = b.getContent();
            stagedOffice(f, (out, cb) -> {
                if (docx) {
                    officeService.exportDocx(markdown, baseDir, mmdc, out, cb);
                } else {
                    officeService.exportOdt(markdown, baseDir, mmdc, out, cb);
                }
            });
        });
    }

    /** A Save dialog defaulting to {@code <base-without-ext>.<ext>}. */
    private void chooseOfficeDestination(
            String base, String ext, String filterName, @Nullable EditorBuffer source, Consumer<File> then) {
        chooseExportDestination(tr("dialog.officeExport.title"), base, "document", ext, filterName, source, then);
    }

    /** Reports an office export result: status + (on failure) an error dialog. */
    private void reportOffice(OfficeExportService.Result r, File f) {
        if (r.ok()) {
            lastExported = f.toPath();
            host.setStatus(tr("status.office.exported", f.toString()));
        } else {
            String msg = failureDetail(r.message());
            host.setStatus(tr("status.office.exportFailed", msg));
            Dialogs.showAndWait(failureAlert(tr("dialog.officeExport.title"), tr("dialog.officeExport.failed"), msg));
        }
    }

    /**
     * Prints the active buffer's source code via the native print dialog. Honors the (shared with PDF)
     * "include line numbers" + "syntax highlighting" settings; always light. Off the FX thread.
     */
    void printCode() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        if (printBusy()) {
            return;
        }
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            host.setStatus(tr("status.noFileOpen"));
            return;
        }
        if (b.getContent().isBlank()) {
            host.setStatus(tr("status.print.nothing")); // a blank sheet is not worth a preview or a job
            return;
        }
        PrintPreview.Job job = printJobs.get();
        if (job == null) {
            noPrinter(this::exportCodePdf);
            return;
        }
        Settings s = host.settings();
        preparePrint(() -> printService.prepareCode(
                b.getContent(),
                grammarKey(b),
                s.isPdfSyntaxHighlighting(),
                s.isPdfLineNumbers(),
                s.getTabSize(),
                bufferBaseName(b),
                s.isPdfPageFooter(),
                prepared -> openPrintPreview(job, prepared)));
    }

    /**
     * Whether this window is already printing — a preparation is in flight, or its Print Preview is open
     * (which is then brought forward). A print request that finds it busy is dropped: running the command
     * twice used to stack two modal previews, each with its own printer job.
     */
    private boolean printBusy() {
        if (openPreview != null) {
            openPreview.toFront();
            return true;
        }
        return printPreparing;
    }

    /**
     * Starts an off-thread preparation that ends in {@link #openPrintPreview}, which is where the in-flight
     * mark is cleared — on success, on a preparation error and on a failure to open alike.
     */
    private void preparePrint(Runnable start) {
        printPreparing = true;
        host.setStatus(tr("status.print.preparing"));
        try {
            start.run();
        } catch (RuntimeException | Error e) {
            printPreparing = false; // never submitted: nothing will call back to clear it
            throw e;
        }
    }

    /**
     * Prints the active buffer's rendered preview: a Mermaid {@code .mmd} diagram (via mmdc) or a
     * Markdown document (native nodes, block-aware pagination); a CSV grid prints as the table
     * {@code csv.print} does. A buffer whose preview cannot be put on a page is told so before a job is made.
     */
    void printPreview() {
        if (!plaintextOut.test(host.activeBuffer())) {
            return; // an encrypted file's text, written or printed unencrypted: asked once per tab
        }
        if (printBusy()) {
            return;
        }
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.hasCsvPreview()) {
            csvPrint(b.getContent());
            return;
        }
        if (b == null || !b.hasExportablePreview()) {
            host.setStatus(tr("status.print.noPreview"));
            return;
        }
        if (b.getContent().isBlank()) {
            host.setStatus(tr("status.print.nothing")); // a blank sheet is not worth a preview or a job
            return;
        }
        if (previewUnparsable(b)) {
            host.setStatus(tr("status.print.cannotPrintUnparsed"));
            return;
        }
        PrintPreview.Job job = printJobs.get();
        if (job == null) {
            noPrinter(this::exportPreviewPdf);
            return;
        }
        preparePrint(() -> preparePreviewPrint(b, job));
    }

    /** Starts the preparation for {@code b}'s kind of preview; every branch ends in {@link #openPrintPreview}. */
    private void preparePreviewPrint(EditorBuffer b, PrintPreview.Job job) {
        Consumer<PrintService.Prepared> open = prepared -> openPrintPreview(job, prepared);
        if (b.hasNotebookPreview()) { // its cells as Markdown, made off the FX thread, then as a Markdown file
            Path baseDir = b.getPath() == null ? null : b.getPath().getParent();
            String json = b.getContent();
            OffFx.then(
                    "notebook-markdown",
                    () -> NotebookPreviewText.of(json),
                    md -> printService.prepareMarkdown(
                            md.or(""),
                            baseDir,
                            bufferBaseName(b),
                            host.settings().isPdfPageFooter(),
                            open));
        } else if (b.isMarkdown()) {
            Path baseDir = b.getPath() == null ? null : b.getPath().getParent();
            printService.prepareMarkdown(
                    b.getContent(), baseDir, bufferBaseName(b), host.settings().isPdfPageFooter(), open);
        } else if (b.isDiagram()) { // Mermaid — CLI render
            // Light, like every other printed kind: the app theme must not reach white paper.
            printService.prepareMermaid(b.getContent(), mermaid.mmdcCommandOrNull(), false, open);
        } else if (b.isRenderedDiagram()) { // Graphviz DOT / PlantUML — CLI render to a temp PNG, then paginate
            printDiagramViaImage(b, job);
        } else if (b.isSvg()) { // rasterize the SVG source (on the prepare thread), paginate as image pages
            printService.prepareSvg(
                    b.getContent().getBytes(StandardCharsets.UTF_8), tr("status.print.noPreview"), open);
        } else if (b.isTypst()) { // Typst — CLI render to page PNGs, paginate as image pages
            typst.renderPages(b.getContent(), b.getPath(), pages -> {
                if (pages == null || pages.isEmpty()) {
                    openPrintPreview(job, new PrintService.Prepared(null, tr("status.print.noPreview")));
                    return;
                }
                // A page PNG is rendered at renderPpi: that many pixels per inch of paper, 72 points.
                double density = TypstRenderer.renderPpi() / 72.0;
                printService.preparePageImages(
                        pages.stream()
                                .filter(Objects::nonNull)
                                .map(png -> PageImage.of(png, density))
                                .toList(),
                        open);
            });
        } else { // Markwhen timeline / JSON-YAML-TOML tree / XML tree — snapshot the rendered preview (light)
            b.snapshotPreviewChunks(Themes.lightUserAgentStylesheet(), this::snapshotProgress, snap -> {
                if (snap == null || snap.images().isEmpty()) {
                    openPrintPreview(job, new PrintService.Prepared(null, tr("status.print.noPreview")));
                    return;
                }
                host.setStatus(tr("status.print.preparing"));
                printService.preparePageImages(PageImage.of(snap), prepared -> {
                    open.accept(prepared);
                    if (snap.truncated() && openPreview != null) { // the last page says so too
                        host.setStatus(tr("status.print.truncated", snap.shownRows(), snap.totalRows()));
                    }
                });
            });
        }
    }

    /** Prints a DOT/PlantUML diagram by rendering it to a temporary PNG via its CLI, then paginating the image
     *  (there's no native-vector print path for the diagram tools, unlike Markdown). */
    private void printDiagramViaImage(EditorBuffer b, PrintPreview.Job job) {
        // The temporary file is made, and the rendered image read back, off the FX thread (PERF-01, Pauta 6.2.0).
        String text = b.getContent();
        com.editora.diagram.@Nullable DiagramKind kind = b.diagramKind();
        OffFx.then("print-diagram-temp", () -> Files.createTempFile("editora-diagram", ".png"), made -> {
            Path tmp = made.value();
            if (tmp == null) {
                openPrintPreview(job, new PrintService.Prepared(null, made.why()));
                return;
            }
            printDiagramVia(tmp, kind, text, job);
        });
    }

    private void printDiagramVia(
            Path tmp, com.editora.diagram.@Nullable DiagramKind kind, String text, PrintPreview.Job job) {
        try {
            diagram.exportToPath(
                    kind,
                    text,
                    tmp,
                    false,
                    r -> // light: this is for paper
                    OffFx.then("print-diagram-read", () -> Optional.ofNullable(takeRenderedPng(tmp, r.ok())), read -> {
                        byte[] png = read.or(Optional.<byte[]>empty()).orElse(null);
                        if (png == null) {
                            String error = read.ok() ? r.message() : read.why();
                            openPrintPreview(job, new PrintService.Prepared(null, error));
                            return;
                        }
                        printService.prepareImages(List.of(png), prepared -> openPrintPreview(job, prepared));
                    }));
        } catch (RuntimeException | Error e) {
            Thread.ofVirtual().name("print-diagram-temp").start(() -> deleteQuietly(tmp)); // its callback will not run
            throw e;
        }
    }

    /**
     * The PNG a diagram render left at {@code tmp} — {@code null} when it did not render — deleting the
     * temp file on every path: a failed render and a failed read leave nothing behind either.
     */
    static byte @Nullable [] takeRenderedPng(Path tmp, boolean rendered) throws IOException {
        try {
            return rendered ? Files.readAllBytes(tmp) : null;
        } finally {
            deleteQuietly(tmp);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException e) {
            // a temp file the system will clear; nothing the user can act on
        }
    }

    /**
     * There is no printer to print to: says so in the status bar, as before, and in a dialog that offers the
     * way out — {@code exportPdf}, the Export to PDF command for what was being printed. (Ctrl+P used to
     * look like it did nothing: the status line was the only sign.)
     */
    private void noPrinter(Runnable exportPdf) {
        host.setStatus(tr("status.print.noPrinter"));
        Alert alert = noPrinterAlert();
        ButtonType export = alert.getButtonTypes().get(0);
        if (noPrinterPrompt.apply(alert).filter(export::equals).isPresent()) {
            exportPdf.run();
        }
    }

    /** The "No printer is available" dialog: Export to PDF… (its first button) or Cancel. */
    Alert noPrinterAlert() {
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.INFORMATION));
        alert.initOwner(dialogOwner());
        alert.setTitle(tr("dialog.print.title"));
        alert.setHeaderText(tr("dialog.print.noPrinter.header"));
        alert.setContentText(tr("dialog.print.noPrinter.content"));
        alert.getButtonTypes()
                .setAll(
                        new ButtonType(tr("dialog.print.noPrinter.exportPdf"), ButtonBar.ButtonData.OK_DONE),
                        Dialogs.cancel());
        return alert;
    }

    /**
     * Opens the Print Preview window for a prepared document, or reports a preparation failure. Every way
     * out clears the busy state: a preparation error, a failure to paginate or open (any {@code Throwable} —
     * the pagination runs the whole layout engine here, and an escaped error used to leave "Preparing print
     * preview…" in the status bar with no dialog), and the preview's result and cancel callbacks. A job that
     * does not reach an open preview is cancelled here; one that does is the preview's to end or cancel.
     */
    void openPrintPreview(PrintPreview.Job job, PrintService.Prepared prepared) {
        printPreparing = false;
        if (openPreview != null) { // a request that was already on its way when the first preview opened
            cancelQuietly(job);
            openPreview.toFront();
            return;
        }
        if (!prepared.ok()) {
            cancelQuietly(job);
            printReporter.accept(new PrintService.Result(false, prepared.error()));
            return;
        }
        try {
            PrintPreview preview = new PrintPreview(
                    dialogOwner(),
                    job,
                    prepared.paginator(),
                    result -> {
                        openPreview = null;
                        printReporter.accept(result);
                    },
                    () -> host.setStatus(tr("status.print.printing")),
                    () -> {
                        openPreview = null;
                        host.setStatus(tr("status.print.cancelled"));
                    },
                    previewMemory);
            openPreview = preview;
            preview.show();
        } catch (Throwable t) {
            openPreview = null;
            cancelQuietly(job); // the preview never took the job over
            printReporter.accept(
                    new PrintService.Result(false, t.getMessage() == null ? t.toString() : t.getMessage()));
        }
    }

    /** Cancels a printer job that will not be used; a job that cannot even do that is simply dropped. */
    private static void cancelQuietly(PrintPreview.Job job) {
        try {
            job.cancel();
        } catch (Throwable ignored) {
            // the reason the job is being dropped is what gets reported
        }
    }

    /** Reports a print result: status + (on failure) an error dialog. */
    private void reportPrint(PrintService.Result r) {
        if (r.ok()) {
            host.setStatus(tr("status.print.done"));
        } else {
            String msg = failureDetail(r.message());
            host.setStatus(tr("status.print.failed", msg));
            Dialogs.showAndWait(failureAlert(tr("dialog.print.title"), tr("dialog.print.failed"), msg));
        }
    }

    /** Writes {@code csv} text to a user-chosen {@code .csv} file (the Markdown-table → CSV file export). */
    void exportCsvTextToFile(String csv, String base) {
        chooseOfficeDestination(base, "csv", "CSV", host.activeBuffer(), f -> {
            // written off the FX thread (PERF-01, Pauta 6.2.0)
            OffFx.run(
                    "csv-export",
                    () -> StagedExport.writeString(f.toPath(), csv),
                    failure -> host.setStatus(
                            failure == null
                                    ? tr("status.csv.exported", f.getName())
                                    : tr("status.csv.exportFailed", String.valueOf(failure.getMessage()))));
        });
    }
}
