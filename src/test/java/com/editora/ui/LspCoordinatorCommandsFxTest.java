package com.editora.ui;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.stage.Popup;

import com.editora.config.ConfigManager;
import com.editora.dap.JavaSourceRootFix;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.CustomServers;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.RenamePreview;
import com.editora.search.SearchEverywhere;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.CallHierarchyIncomingCall;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionItemLabelDetails;
import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.ParameterInformation;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TypeHierarchyItem;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The LSP commands a user runs from the palette or a key, end to end against a scripted server: where each
 * one takes the caret, which window it raises, and — the half that had no test — what it says when the server
 * cannot do it, answers nothing, or answers for a document that has since changed.
 */
@Tag("fx")
// The server root, the build-folder and pom looks run off the FX thread (PERF-01, Pauta 6.2.0); here in place, so
// a sync or a publish has done its work when it returns, as the assertions read it.
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class LspCoordinatorCommandsFxTest {

    private static final String SOURCE = "class A {\n    void go() {}\n}\n";
    private static final String JDT_STRING = "jdt://contents/java.base/java.lang/String.class?=demo";

    @TempDir
    Path root;

    private LspCoordinatorFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        fx = new LspCoordinatorFixture(root);
    }

    @AfterEach
    void tearDown() throws Exception {
        fx.close();
    }

    private static Location location(String uri, int line, int ch) {
        return new Location(uri, new Range(new Position(line, ch), new Position(line, ch + 1)));
    }

    private Path file(String name, String content) throws Exception {
        Path f = root.resolve(name);
        Files.writeString(f, content);
        return f;
    }

    private Location at(Path file, int line, int ch) {
        return location(file.toUri().toString(), line, ch);
    }

    // --- implementation / type definition / declaration ----------------------------------------------

    @Test
    void theNavigationCommandsRefuseWhenTheServerDoesNotAdvertiseThem() throws Exception {
        fx.open("A.java", SOURCE);

        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(tr("status.lsp.implementationUnsupported"), fx.host.lastStatus());
        fx.run(() -> fx.coordinator.gotoTypeDefinition());
        assertEquals(tr("status.lsp.typeDefinitionUnsupported"), fx.host.lastStatus());
        fx.run(() -> fx.coordinator.gotoDeclaration());
        assertEquals(tr("status.lsp.declarationUnsupported"), fx.host.lastStatus());

        FakeLanguageServer server = fx.server();
        assertTrue(server.implementations.isEmpty() && server.typeDefinitions.isEmpty(), "nothing was asked");
        assertTrue(server.declarations.isEmpty());
        assertTrue(fx.ops.jumps.isEmpty());
    }

    @Test
    void theNavigationCommandsReportAnUnmanagedFile() throws Exception {
        EditorBuffer loose = FxTestSupport.callOnFx(EditorBuffer::new);
        FxTestSupport.runOnFx(() -> {
            fx.show(loose);
            fx.host.active = loose;
        });

        for (Runnable command : List.<Runnable>of(
                () -> fx.coordinator.gotoImplementation(),
                () -> fx.coordinator.peekDefinition(),
                () -> fx.coordinator.callHierarchy(),
                () -> fx.coordinator.gotoSymbolInWorkspace(),
                () -> fx.coordinator.showHover(),
                () -> fx.coordinator.organizeImports(),
                () -> fx.coordinator.copyQualifiedName(),
                () -> fx.coordinator.reloadProject(),
                () -> fx.coordinator.buildWorkspace(),
                () -> fx.coordinator.codeActions(),
                () -> fx.coordinator.rename())) {
            fx.host.statuses.clear();
            fx.run(command);
            assertEquals(List.of(tr("status.lsp.unavailable")), fx.host.statuses);
        }
        fx.run(() -> fx.coordinator.signatureHelp(true));
        assertEquals(tr("status.lsp.noSignatureHelp"), fx.host.lastStatus());
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.signatureHelp(false));
        assertTrue(fx.host.statuses.isEmpty(), "the automatic trigger stays silent");
    }

    @Test
    void aLoneImplementationIsOpenedAndSeveralFillTheReferencesWindow() throws Exception {
        fx.capabilities.setImplementationProvider(Either.forLeft(true));
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.caret(b, 1, 9);
        Path impl = file("Impl.java", "class Impl {\n  void go() {}\n}\n");
        Path other = file("Other.java", "class Other {}\n");

        fx.server().implementationResponse = List.of(at(impl, 1, 7));
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(List.of(new LspCoordinatorFixture.Jump(impl, 1, 7)), fx.ops.jumps);
        assertEquals(0, fx.ops.referencesWindowOpened);
        assertEquals(new Position(1, 9), fx.server().implementations.get(0).getPosition());

        // Several in files: the References window, titled as implementations.
        fx.server().implementationResponse = List.of(at(impl, 1, 7), at(other, 0, 6));
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(1, fx.ops.referencesWindowOpened);
        assertEquals(1, fx.ops.jumps.size(), "several implementations do not jump on their own");
        Label summary = FxTestSupport.field(fx.coordinator.referencesPanel(), "summary");
        String text = FxTestSupport.callOnFx(summary::getText);
        assertTrue(text.startsWith("2 implementations of "), text);
        assertTrue(text.endsWith(" in 2 files"), text);

        // A library one among them: every one is listed in a picker, the library class by its name (BN4).
        fx.server().implementationResponse = List.of(at(impl, 1, 7), location(JDT_STRING, 5, 0), at(other, 0, 6));
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(3, FxTestSupport.callOnFx(fx::pickerRows).size());
        assertEquals(1, fx.ops.referencesWindowOpened, "not the References window, which would drop it");
        FxTestSupport.runOnFx(() -> fx.choose(1)); // rows by class: Impl, Other, String
        fx.settle();
        assertEquals(new LspCoordinatorFixture.Jump(other, 0, 6), fx.ops.jumps.get(fx.ops.jumps.size() - 1));

        fx.server().failEverything = true; // an error is not "No implementations found" (B13)
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertTrue(
                fx.host
                        .lastError()
                        .startsWith(tr("status.lsp.navigationFailed", "").strip()),
                fx.host.lastError());
        fx.server().failEverything = false;

        fx.server().implementationResponse = List.of();
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(tr("status.lsp.noImplementations"), fx.host.lastStatus());
    }

    /** Every implementation lives inside a dependency: a picker names them all, and the chosen one opens as
     *  library source (re-review BN4: it opened the first with no word of the others). */
    @Test
    void implementationsOnlyInsideLibrariesAreListedAndTheChosenOneOpens() throws Exception {
        fx.capabilities.setImplementationProvider(Either.forLeft(true));
        fx.open("A.java", SOURCE);
        fx.server().rawResponse = "package java.lang;\nfinal class String {}\n";
        fx.server().implementationResponse =
                List.of(location(JDT_STRING, 1, 0), location("jdt://contents/x/Other.class", 0, 0));

        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(2, FxTestSupport.callOnFx(fx::pickerRows).size());
        assertEquals(
                "String", ImplementationTargets.implementationLabel(new LspManager.Target(null, 1, 0, JDT_STRING)));
        assertEquals(
                "java.lang  ·  " + tr("structure.line", 2),
                ImplementationTargets.implementationDetail(new LspManager.Target(null, 1, 0, JDT_STRING), null),
                "the line tells apart the classes one file holds (third review BN4)");
        assertEquals(
                "IdentityArrayList",
                ImplementationTargets.implementationLabel(new LspManager.Target(
                        null, 1, 0, "jdt://contents/java.desktop/sun.awt.util/IdentityArrayList.java?=x")));
        FxTestSupport.runOnFx(() -> fx.choose(1)); // rows by class: Other, then String
        fx.settle();

        assertEquals(0, fx.ops.referencesWindowOpened);
        assertEquals(1, fx.ops.readOnlyDocs.size());
        assertEquals("String.class", fx.ops.readOnlyDocs.get(0).title());
        assertEquals("java", fx.ops.readOnlyDocs.get(0).language());
        assertEquals("java/classFileContents", fx.server().rawRequests.get(0).method());
    }

    @Test
    void typeDefinitionAndDeclarationOpenTheFirstTarget() throws Exception {
        fx.capabilities.setTypeDefinitionProvider(Either.forLeft(true));
        fx.capabilities.setDeclarationProvider(Either.forLeft(true));
        fx.open("A.java", SOURCE);
        Path type = file("T.java", "class T {}\n");
        Path decl = file("D.java", "interface D {}\n");

        fx.server().typeDefinitionResponse = List.of(at(type, 0, 6), at(decl, 0, 0));
        fx.run(() -> fx.coordinator.gotoTypeDefinition());
        fx.server().declarationResponse = List.of(at(decl, 0, 10));
        fx.run(() -> fx.coordinator.gotoDeclaration());
        assertEquals(
                List.of(new LspCoordinatorFixture.Jump(type, 0, 6), new LspCoordinatorFixture.Jump(decl, 0, 10)),
                fx.ops.jumps);

        fx.server().typeDefinitionResponse = List.of();
        fx.run(() -> fx.coordinator.gotoTypeDefinition());
        assertEquals(tr("status.lsp.noTypeDefinition"), fx.host.lastStatus());
        fx.server().declarationResponse = List.of();
        fx.run(() -> fx.coordinator.gotoDeclaration());
        assertEquals(tr("status.lsp.noDeclaration"), fx.host.lastStatus());
        assertEquals(2, fx.ops.jumps.size());
    }

    @Test
    void aNavigationAnswerForAnEditedDocumentIsDropped() throws Exception {
        fx.capabilities.setImplementationProvider(Either.forLeft(true));
        EditorBuffer b = fx.open("A.java", SOURCE);
        Path impl = file("Impl.java", "class Impl {}\n");
        fx.server().implementationResponse = List.of(at(impl, 0, 6));

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.gotoImplementation();
            b.replaceWholeDocument("class A { /* typed while the server was thinking */ }\n");
        });
        fx.settle();

        assertTrue(fx.ops.jumps.isEmpty(), "a target computed for older text must not be opened");
    }

    // --- library sources (#665, #684) ----------------------------------------------------------------

    private EditorBuffer libraryBuffer(LspCoordinatorFixture.ReadOnlyDoc doc) {
        EditorBuffer library = new EditorBuffer();
        library.setContent(doc.content());
        fx.show(library);
        return library;
    }

    @Test
    void aLibraryClassFromGoToSymbolOpensOnItsDeclarationNotItsPackageLine() throws Exception {
        fx.open("A.java", SOURCE);
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().rawResponse = "package java.lang;\n\n/**\n * Strings.\n */\npublic final class String {\n}\n";

        fx.run(() -> fx.coordinator.openLibraryType(
                new LspManager.WorkspaceSymbolMatch("String", "java.lang", "class", null, 0, 0, JDT_STRING)));

        EditorBuffer library = fx.ops.readOnlyDocs.get(0).buffer();
        assertEquals(
                5,
                (int) FxTestSupport.callOnFx(() -> library.getFocusedArea().getCurrentParagraph()),
                "jdtls places it at line 0 (re-review BN7)");
    }

    @Test
    void theRightClickMenusOwnCommandsRunTheirActions() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        Consumer<String> run = FxTestSupport.field(FxTestSupport.field(b, "editorMenu"), "lspCommand");
        fx.run(() -> run.accept("lsp.peekDefinition")); // what it shows is peekDefinition's own tests' business
        fx.run(() -> run.accept("lsp.refactorThis"));
        fx.run(() -> run.accept("lsp.generate"));
        fx.host.statuses.clear();
        fx.run(() -> run.accept("lsp.unknown"));
        assertTrue(fx.host.statuses.isEmpty() && fx.host.errors.isEmpty(), "an id it does not know does nothing");
    }

    @Test
    void aNewDefaultJdkWhileJdtlsRunsIsPushedWithoutARestartHint() throws Exception {
        fx.open("A.java", SOURCE);
        fx.host.settings.setMavenJdkHome("/jdk/re-review");
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.applyOnTypeFormatting());
        assertTrue(fx.host.statuses.isEmpty(), "jdtls gets the new JDK at once: nothing to restart (review 2 B102)");
    }

    @Test
    void aPreviewRowSaysWhereAMovedFileGoesRelativeToTheProject() throws Exception {
        fx.ops.projectRoot = fx.root;
        Path from = fx.root.resolve("src/a/Strings.java");
        Path moved = fx.root.resolve("src/b/Strings.java");
        String row = fx.coordinator.previewLabel(new RenamePreview.FileChange(from, 1, moved));
        assertTrue(row.startsWith(Path.of("src/a/Strings.java").toString()), row);
        assertTrue(
                row.endsWith(
                        tr("lsp.rename.movesTo", Path.of("src/b/Strings.java").toString())),
                "BN8: " + row);
        String renamed =
                fx.coordinator.previewLabel(new RenamePreview.FileChange(from, 0, fx.root.resolve("src/a/Text.java")));
        assertTrue(renamed.endsWith(tr("lsp.rename.movesTo", "Text.java")), renamed);

        Path impl = fx.root.resolve("src/a/Impl.java");
        var target = new LspManager.Target(impl, 4, 0);
        assertEquals("Impl.java", ImplementationTargets.implementationLabel(target));
        assertEquals(Path.of("src/a/Impl.java") + ":5", ImplementationTargets.implementationDetail(target, fx.root));
        assertEquals(impl + ":5", ImplementationTargets.implementationDetail(target, null));
    }

    @Test
    void foldingTheSaveActionsLeavesAHistoryItCannotReadAlone() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent("class A {}\n");
            b.getArea().appendText("// typed\n");
            SaveActionUndo.foldIntoOneUndo(b, "something else entirely");
            assertEquals("class A {}\n// typed\n", b.getContent(), "steps that do not lead back are redone");
        });
    }

    @Test
    void aLibraryDefinitionOpensItsSourceReadOnlyAtTheLine() throws Exception {
        fx.open("A.java", SOURCE);
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().rawResponse =
                "package java.lang;\n\npublic final class String {\n    int length() { return 0; }\n}\n";
        fx.server().definitionResponse = List.of(location(JDT_STRING, 3, 8));

        fx.run(() -> fx.coordinator.gotoDefinition());

        assertEquals(1, fx.ops.readOnlyDocs.size());
        EditorBuffer library = fx.ops.readOnlyDocs.get(0).buffer();
        assertEquals(
                3, (int) FxTestSupport.callOnFx(() -> library.getFocusedArea().getCurrentParagraph()));
        assertEquals(
                8, (int) FxTestSupport.callOnFx(() -> library.getFocusedArea().getCaretColumn()));
        assertTrue(fx.host.statuses.contains(tr("status.lsp.libraryLoading")));
        assertEquals(
                JDT_STRING,
                ((TextDocumentIdentifier) fx.server().rawRequests.get(0).params()).getUri());

        // The same class again: its tab is re-selected, not fetched and opened a second time. A position
        // past the end of the source is clamped rather than thrown on.
        fx.server().definitionResponse = List.of(location(JDT_STRING, 400, 90));
        fx.run(() -> fx.coordinator.gotoDefinition());
        assertEquals(1, fx.ops.readOnlyDocs.size());
        assertEquals(1, fx.server().rawRequests.size());
        assertEquals(List.of(library), fx.ops.selected);
        assertEquals(
                5, (int) FxTestSupport.callOnFx(() -> library.getFocusedArea().getCurrentParagraph()));

        // The user closed that tab: fetch it again.
        fx.ops.tabsSelectable = false;
        fx.run(() -> fx.coordinator.gotoDefinition());
        assertEquals(2, fx.ops.readOnlyDocs.size());
    }

    @Test
    void anUnavailableLibrarySourceIsReported() throws Exception {
        fx.open("A.java", SOURCE);
        fx.server().rawResponse = null;
        fx.server().definitionResponse = List.of(location(JDT_STRING, 3, 8));

        fx.run(() -> fx.coordinator.gotoDefinition());

        assertEquals(tr("status.lsp.libraryUnavailable"), fx.host.lastStatus());
        assertTrue(fx.ops.readOnlyDocs.isEmpty());
    }

    @Test
    void definitionFromInsideALibrarySourceChainsOnTheAnchorsServer() throws Exception {
        EditorBuffer origin = fx.open("A.java", SOURCE);
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().rawResponse = "package java.lang;\npublic final class String {}\n";
        fx.server().definitionResponse = List.of(location(JDT_STRING, 1, 19));
        fx.run(() -> fx.coordinator.gotoDefinition());
        EditorBuffer library = fx.ops.readOnlyDocs.get(0).buffer();
        FxTestSupport.runOnFx(() -> fx.host.active = library);

        // …to a workspace file.
        Path target = file("B.java", "class B {}\n");
        fx.server().definitionResponse = List.of(at(target, 0, 6));
        fx.run(() -> fx.coordinator.gotoDefinition());
        assertEquals(List.of(new LspCoordinatorFixture.Jump(target, 0, 6)), fx.ops.jumps);
        assertEquals(
                JDT_STRING,
                FakeLanguageServer.last(fx.server().definitions)
                        .getTextDocument()
                        .getUri(),
                "the request names the library document, on the session of the file it was opened from");

        // …to another library class.
        String object = "jdt://contents/java.base/java.lang/Object.class?=demo";
        fx.server().rawResponse = "package java.lang;\npublic class Object {}\n";
        fx.server().definitionResponse = List.of(location(object, 1, 13));
        fx.run(() -> fx.coordinator.gotoDefinition());
        assertEquals(2, fx.ops.readOnlyDocs.size());
        assertEquals("Object.class", fx.ops.readOnlyDocs.get(1).title());

        // …to nothing.
        fx.server().definitionResponse = List.of();
        fx.run(() -> fx.coordinator.gotoDefinition());
        assertEquals(tr("status.lsp.noDefinition"), fx.host.lastStatus());

        // …and an answer that arrives after the user went back to the other tab is dropped.
        fx.server().definitionResponse = List.of(at(target, 0, 6));
        FxTestSupport.runOnFx(() -> {
            fx.coordinator.gotoDefinition();
            fx.host.active = origin;
        });
        fx.settle();
        assertEquals(1, fx.ops.jumps.size());
    }

    @Test
    void aStackFrameInsideALibraryOpensItsSource() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().rawResponse = "line0\nline1\nline2\n";

        fx.run(() -> fx.coordinator.openLibraryFrame(b.getPath(), JDT_STRING, -4));

        EditorBuffer library = fx.ops.readOnlyDocs.get(0).buffer();
        assertEquals(
                0,
                (int) FxTestSupport.callOnFx(() -> library.getFocusedArea().getCurrentParagraph()),
                "a negative line is the top of the file");
    }

    @Test
    void theAfterJumpHookRunsOnlyOnAJumpThatHappened() throws Exception {
        fx.open("A.java", SOURCE);
        Path target = file("B.java", "class B {}\n");
        int[] ran = {0};

        fx.server().definitionResponse = List.of();
        fx.run(() -> fx.coordinator.gotoDefinition(() -> ran[0]++));
        assertEquals(0, ran[0]);

        fx.server().definitionResponse = List.of(at(target, 0, 6));
        fx.run(() -> fx.coordinator.gotoDefinition(() -> ran[0]++));
        assertEquals(1, ran[0]);
        assertEquals(1, fx.ops.jumps.size());
    }

    // --- peek definition -------------------------------------------------------------------------------

    private static void awaitPeekRead() throws Exception {
        Field f = LspNavigation.class.getDeclaredField("PEEK_READ");
        f.setAccessible(true);
        ((ExecutorService) f.get(null)).submit(() -> {}).get(60, TimeUnit.SECONDS);
    }

    private String peekTitle() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Label title = (Label) fx.overlayCard().lookup(".palette-title");
            return title.getText();
        });
    }

    @Test
    void peekShowsAnOpenFilesUnsavedTextAndEnterJumps() throws Exception {
        fx.open("B.java", "class B {\n}\n");
        EditorBuffer target =
                fx.ops.open.get(root.resolve("B.java").toAbsolutePath().normalize());
        FxTestSupport.runOnFx(() -> target.setContent("class B {\n    int unsaved;\n}\n"));
        fx.open("A.java", SOURCE);
        fx.server().definitionResponse = List.of(at(root.resolve("B.java"), 1, 8));

        fx.run(() -> fx.coordinator.peekDefinition());

        assertEquals(tr("lsp.peek.title", "B.java", 2), peekTitle());
        String shown = FxTestSupport.callOnFx(() -> {
            StringBuilder all = new StringBuilder();
            for (Node text : fx.overlayCard().lookupAll(".text")) {
                all.append(((Text) text).getText());
            }
            return all.toString();
        });
        assertTrue(shown.contains("int unsaved;"), "an open buffer's text is what is peeked, not the file's");
        assertTrue(fx.ops.jumps.isEmpty(), "peeking does not move");

        FxTestSupport.runOnFx(() -> fx.overlayCard()
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
        assertEquals(List.of(new LspCoordinatorFixture.Jump(root.resolve("B.java"), 1, 8)), fx.ops.jumps);
    }

    @Test
    void peekReadsAClosedFileAndReportsOneItCannotRead() throws Exception {
        fx.open("A.java", SOURCE);
        Path closed = file("Closed.java", "class Closed {\n    void here() {}\n}\n");
        fx.server().definitionResponse = List.of(at(closed, 1, 9));

        FxTestSupport.runOnFx(() -> fx.coordinator.peekDefinition());
        fx.settle();
        awaitPeekRead();
        fx.settle();
        assertEquals(tr("lsp.peek.title", "Closed.java", 2), peekTitle());

        FxTestSupport.runOnFx(() -> fx.dismissOverlay());
        fx.server().definitionResponse = List.of(at(root.resolve("Missing.java"), 0, 0));
        FxTestSupport.runOnFx(() -> fx.coordinator.peekDefinition());
        fx.settle();
        awaitPeekRead();
        fx.settle();
        assertEquals(tr("status.lsp.peekUnreadable"), fx.host.lastStatus());
        assertFalse(fx.host.overlay.isShowing());
    }

    @Test
    void peekReportsNoDefinitionAndPeeksALibraryClassInPlace() throws Exception {
        fx.open("A.java", SOURCE);
        fx.server().definitionResponse = List.of();
        fx.run(() -> fx.coordinator.peekDefinition());
        assertEquals(tr("status.lsp.noDefinition"), fx.host.lastStatus());

        // A class file's source is asked of the server and peeked like any file; no tab opens.
        fx.server().rawResponse = "package java.lang;\n\npublic final class String {}\n";
        fx.server().definitionResponse = List.of(location(JDT_STRING, 2, 0));
        fx.run(() -> fx.coordinator.peekDefinition());
        assertTrue(fx.ops.readOnlyDocs.isEmpty(), "peeked, not opened");
        assertTrue(fx.host.overlay.isShowing(), "the peek window is up");
        assertEquals(
                JDT_STRING,
                ((TextDocumentIdentifier)
                                FakeLanguageServer.last(fx.server().rawRequests).params())
                        .getUri());

        fx.server().rawResponse = null; // the server has no source for it
        FxTestSupport.runOnFx(() -> fx.host.overlay.hide());
        fx.run(() -> fx.coordinator.peekDefinition());
        assertEquals(tr("status.lsp.libraryUnavailable"), fx.host.lastStatus());
    }

    // --- hierarchy (#682) ------------------------------------------------------------------------------

    private CallHierarchyItem callItem(String name, Path file, int line) {
        var item = new CallHierarchyItem();
        item.setName(name);
        item.setKind(SymbolKind.Method);
        item.setUri(file.toUri().toString());
        item.setRange(new Range(new Position(line, 0), new Position(line, 10)));
        item.setSelectionRange(new Range(new Position(line, 4), new Position(line, 6)));
        return item;
    }

    @Test
    void callHierarchyFillsTheHierarchyWindowAndExpandsThroughTheServer() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.callHierarchy());
        assertEquals(tr("status.lsp.noHierarchy"), fx.host.lastStatus(), "the server does not advertise it");

        fx.capabilities.setCallHierarchyProvider(Either.forLeft(true));
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.callHierarchy());
        assertEquals(List.of(tr("status.lsp.noHierarchy")), fx.host.statuses, "nothing callable at the caret");
        assertEquals(0, fx.ops.hierarchyWindowOpened);

        CallHierarchyItem go = callItem("go", b.getPath(), 1);
        Path callerFile = file("Caller.java", "class Caller {}\n");
        fx.server().callHierarchyResponse = List.of(go);
        fx.server().incomingCallsResponse =
                List.of(new CallHierarchyIncomingCall(callItem("main", callerFile, 3), List.of()));
        fx.run(() -> fx.coordinator.callHierarchy());

        assertEquals(1, fx.ops.hierarchyWindowOpened);
        TreeView<LspManager.HierarchyNode> tree = FxTestSupport.field(fx.coordinator.hierarchyPanel(), "tree");
        TreeItem<LspManager.HierarchyNode> anchor =
                FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().get(0));
        assertEquals("go", anchor.getValue().name());
        assertEquals("main", anchor.getChildren().get(0).getValue().name(), "the callers came from the server");
        assertEquals(List.of(go), fx.server().incomingCallRequests);

        FxTestSupport.runOnFx(() -> {
            tree.getSelectionModel().select(anchor.getChildren().get(0));
            tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        assertEquals(List.of(new LspCoordinatorFixture.Jump(callerFile, 3, 4)), fx.ops.jumps);
    }

    @Test
    void typeHierarchyAsksForSupertypes() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.typeHierarchy());
        assertEquals(tr("status.lsp.noHierarchy"), fx.host.lastStatus());

        fx.capabilities.setTypeHierarchyProvider(Either.forLeft(true));
        var range = new Range(new Position(0, 6), new Position(0, 7));
        var type =
                new TypeHierarchyItem("A", SymbolKind.Class, b.getPath().toUri().toString(), range, range);
        var base = new TypeHierarchyItem(
                "Base", SymbolKind.Class, b.getPath().toUri().toString(), range, range);
        fx.server().typeHierarchyResponse = List.of(type);
        fx.server().supertypesResponse = List.of(base);
        fx.run(() -> fx.coordinator.typeHierarchy());

        assertEquals(1, fx.ops.hierarchyWindowOpened);
        TreeView<LspManager.HierarchyNode> tree = FxTestSupport.field(fx.coordinator.hierarchyPanel(), "tree");
        assertEquals(
                "Base",
                FxTestSupport.callOnFx(() -> tree.getRoot()
                        .getChildren()
                        .get(0)
                        .getChildren()
                        .get(0)
                        .getValue()
                        .name()));
        assertEquals(List.of(type), fx.server().supertypeRequests);
        assertTrue(fx.server().incomingCallRequests.isEmpty(), "a type hierarchy asks no call-hierarchy question");
    }

    @Test
    void aHierarchyAnswerForAnEditedDocumentIsDropped() throws Exception {
        fx.capabilities.setCallHierarchyProvider(Either.forLeft(true));
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.server().callHierarchyResponse = List.of(callItem("go", b.getPath(), 1));

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.callHierarchy();
            b.replaceWholeDocument("class A {}\n");
        });
        fx.settle();

        assertEquals(0, fx.ops.hierarchyWindowOpened);
    }

    // --- go to symbol in workspace -------------------------------------------------------------------

    @Test
    void workspaceSymbolSearchSeedsFromTheSelectionAndOpensTheChoice() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.gotoSymbolInWorkspace());
        assertEquals(tr("status.lsp.workspaceSymbolsUnsupported"), fx.host.lastStatus());
        assertFalse(fx.host.overlay.isShowing());

        fx.capabilities.setWorkspaceSymbolProvider(true);
        Path target = file("B.java", "class B {}\n");
        fx.server().workspaceSymbolResponse =
                List.of(new WorkspaceSymbol("go", SymbolKind.Method, Either.forLeft(at(target, 2, 9))));
        FxTestSupport.runOnFx(() -> b.getFocusedArea().selectRange(1, 9, 1, 11)); // "go"
        fx.run(() -> fx.coordinator.gotoSymbolInWorkspace());

        assertEquals("go", FakeLanguageServer.last(fx.server().workspaceSymbols).getQuery());
        FxTestSupport.runOnFx(() -> fx.overlayCard()
                .lookup(".text-field")
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
        assertEquals(List.of(new LspCoordinatorFixture.Jump(target, 2, 9)), fx.ops.jumps);

        // A selection spanning lines is not a symbol name: the picker opens empty and asks nothing.
        int asked = fx.server().workspaceSymbols.size();
        FxTestSupport.runOnFx(() -> b.getFocusedArea().selectRange(0, 0, 1, 4));
        fx.run(() -> fx.coordinator.gotoSymbolInWorkspace());
        assertEquals(asked, fx.server().workspaceSymbols.size());
        assertTrue(fx.host.overlay.isShowing());
    }

    // --- hover -----------------------------------------------------------------------------------------

    private Popup hoverPopup() {
        return FxTestSupport.field(fx.coordinator.popups, "hoverPopup");
    }

    /**
     * The hover popup once it shows {@code text}, or what is there after 10 seconds: a hover's answer can take more
     * hops to reach the FX thread than {@code settle} drains on a slow runner (macOS CI read it before it came).
     */
    private Popup awaitHoverPopup(String text) throws Exception {
        fx.settle();
        OnFx.until(
                () -> {
                    Popup p = hoverPopup();
                    return p != null && popupText(p).contains(text);
                },
                "a hover card that says \"" + text + "\"");
        return hoverPopup();
    }

    @Test
    void hoverShowsAPopupThatEscapeAndCaretMovementDismiss() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.awaitHighlighted(b);
        fx.caret(b, 1, 9);
        fx.server().hoverResponse = new Hover(new MarkupContent("markdown", "`void go()` — runs it"));

        fx.run(() -> fx.coordinator.showHover());
        Popup first = hoverPopup();
        assertNotNull(first, "the documentation is shown");
        assertTrue(FxTestSupport.callOnFx(first::isShowing));
        assertEquals(new Position(1, 9), fx.server().hovers.get(0).getPosition());

        FxTestSupport.runOnFx(() -> b.getFocusedArea()
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));
        assertFalse(FxTestSupport.callOnFx(first::isShowing));
        assertNull(hoverPopup());

        fx.run(() -> fx.coordinator.showHover());
        Popup second = hoverPopup();
        fx.run(() -> fx.coordinator.showHover()); // another hover replaces the one on screen
        Popup third = hoverPopup();
        assertFalse(FxTestSupport.callOnFx(second::isShowing));
        assertTrue(FxTestSupport.callOnFx(third::isShowing));
        fx.caret(b, 0, 0);
        assertFalse(FxTestSupport.callOnFx(third::isShowing), "the popup belongs to the place the caret was");
    }

    /** A link in hover documentation was drawn as a link and did nothing; it goes to the window's opener. */
    @Test
    void aLinkInHoverDocumentationOpensThroughTheWindow() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.awaitHighlighted(b);
        fx.caret(b, 1, 9);
        fx.server().hoverResponse =
                new Hover(new MarkupContent("markdown", "See [the docs](https://example.com/docs) for more."));
        fx.run(() -> fx.coordinator.showHover());
        Popup popup = hoverPopup();
        assertNotNull(popup);
        FxTestSupport.runOnFx(() -> {
            Node link = popup.getScene().getRoot().lookup(".md-link");
            assertNotNull(link, "the link is rendered");
            link.getOnMouseClicked()
                    .handle(new MouseEvent(
                            MouseEvent.MOUSE_CLICKED,
                            0,
                            0,
                            0,
                            0,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            false,
                            false,
                            true,
                            null));
        });
        assertEquals(List.of("https://example.com/docs"), fx.host.urls);
    }

    @Test
    void hoverWithNothingToSaySaysSoAndAStaleAnswerShowsNothing() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.awaitHighlighted(b);
        fx.server().hoverResponse = new Hover(new MarkupContent("markdown", "  "));
        fx.run(() -> fx.coordinator.showHover());
        assertEquals(tr("status.lsp.noHover"), fx.host.lastStatus());
        assertNull(hoverPopup());

        fx.server().hoverResponse = new Hover(new MarkupContent("markdown", "doc"));
        FxTestSupport.runOnFx(() -> {
            fx.coordinator.showHover();
            b.getFocusedArea().moveTo(2, 0); // the caret left before the answer came
        });
        fx.settle();
        assertNull(hoverPopup(), "documentation for where the caret was is not shown where it is now");
    }

    // --- the jdtls project commands (#743, #746) -----------------------------------------------------

    @Test
    void organizeImportsSyncsTheTextAndReportsTheOutcome() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.ops.editable = false;
        fx.run(() -> fx.coordinator.organizeImports());
        assertEquals(tr("status.lsp.readOnly"), fx.host.lastStatus());
        assertTrue(fx.server().rawRequests.isEmpty(), "a read-only file is not sent for rewriting");

        fx.ops.editable = true;
        fx.server().rawResponse = null; // nothing to change
        fx.run(() -> fx.coordinator.organizeImports());
        assertEquals(tr("status.lsp.importsUnchanged"), fx.host.lastStatus());
        var params = (CodeActionParams) fx.server().rawRequests.get(0).params();
        assertEquals(new Range(new Position(0, 0), new Position(3, 0)), params.getRange(), "the whole file");

        fx.server().rawResponse = JsonParser.parseString(
                "{\"changes\":{\"" + b.getPath().toUri()
                        + "\":[{\"range\":{\"start\":{\"line\":0,\"character\":0},\"end\":{\"line\":0,\"character\":0}},"
                        + "\"newText\":\"import java.util.List;\\n\"}]}}");
        fx.run(() -> fx.coordinator.organizeImports());
        assertEquals(tr("status.lsp.importsOrganized"), fx.host.lastStatus());
        assertEquals("import java.util.List;\n" + SOURCE, FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void copyQualifiedNamePutsTheNameOnTheClipboard() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.caret(b, 1, 9);
        fx.server().executeCommandResponse = " ";
        fx.run(() -> fx.coordinator.copyQualifiedName());
        assertEquals(tr("status.lsp.noQualifiedName"), fx.host.lastStatus());

        fx.server().executeCommandResponse = "demo.A.go()";
        fx.run(() -> fx.coordinator.copyQualifiedName());
        assertEquals(tr("status.lsp.qualifiedNameCopied", "demo.A.go()"), fx.host.lastStatus());
        assertEquals(
                "demo.A.go()",
                FxTestSupport.callOnFx(() -> Clipboard.getSystemClipboard().getString()));
    }

    @Test
    void reloadProjectNotifiesTheServer() throws Exception {
        fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.reloadProject());
        assertEquals(tr("status.lsp.projectReloading"), fx.host.lastStatus());
        assertEquals(
                "java/projectConfigurationUpdate",
                fx.server().rawNotifications.get(0).method());
    }

    /**
     * A Java file in a folder with no build file: once the server is up, jdtls is asked for its source folders,
     * so a guessed one can be corrected. A Maven project is left to its build.
     */
    @Test
    void aPlainFoldersSourceRootIsCheckedWithTheServer() throws Exception {
        Files.createDirectories(fx.root.resolve("src/demo"));
        fx.open("src/demo/A.java", "package demo;\n\nclass A {}\n");
        assertTrue(
                fx.server().executedCommands.stream()
                        .anyMatch(c -> c.getCommand().equals("java.project.listSourcePaths")),
                "asked which folders are source folders");
    }

    /** While Problems shows the whole project, a Java save is followed by an incremental build (C7). */
    @Test
    void aSaveRechecksTheProjectWhileProblemsShowsAllOfIt() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.notifyDocumentSaved(b, SOURCE));
        // Whether a recheck follows is decided in the save itself: none is pending, and its timer is not running.
        fx.settle();
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    FxTestSupport.<Set<?>>field(fx.coordinator, "pendingProjectRecheck")
                            .isEmpty(),
                    "no recheck is pending");
            assertFalse(
                    FxTestSupport.<PauseTransition>field(fx.coordinator, "projectRecheck")
                                    .getStatus()
                            == Animation.Status.RUNNING,
                    "no recheck is timed");
        });
        assertFalse(
                fx.server().rawRequests.stream().anyMatch(r -> r.method().equals("java/buildWorkspace")),
                "only the open files are listed: nothing to recheck");

        FxTestSupport.runOnFx(() -> fx.coordinator.setProjectWideProblems(true));
        fx.run(() -> fx.coordinator.notifyDocumentSaved(b, SOURCE));
        Await.until(
                () -> fx.server().rawRequests.stream().anyMatch(r -> r.method().equals("java/buildWorkspace")),
                "the recheck's java/buildWorkspace");
        fx.settle();
        var build = fx.server().rawRequests.stream()
                .filter(r -> r.method().equals("java/buildWorkspace"))
                .findFirst()
                .orElseThrow();
        assertEquals(Boolean.FALSE, build.params(), "incremental, not a full build");
    }

    /**
     * With another Java file of the project open, a save rechecks too: a file calling a method just renamed elsewhere
     * showed no error until it was typed in.
     */
    @Test
    void aSaveRechecksWhileAnotherJavaFileIsOpen() throws Exception {
        Files.writeString(fx.root.resolve("pom.xml"), "<project/>");
        fx.open("B.java", "class B {}\n");
        EditorBuffer a = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.notifyDocumentSaved(a, SOURCE));
        Await.until(
                () -> fx.server().rawRequests.stream().anyMatch(r -> r.method().equals("java/buildWorkspace")),
                "the recheck's java/buildWorkspace");
        fx.settle();
        assertTrue(
                fx.server().rawRequests.stream().anyMatch(r -> r.method().equals("java/buildWorkspace")),
                "B.java is rechecked after A.java's save");
    }

    /**
     * Outside a Maven project the other open files are re-sent, not built: jdtls compiles a Gradle project into
     * Buildship's bin/, which then shows in `git status`.
     */
    @Test
    void aSaveOutsideMavenRechecksTheOpenFilesWithoutABuild() throws Exception {
        Files.writeString(fx.root.resolve("build.gradle"), "plugins { id 'java' }\n");
        EditorBuffer b = fx.open("B.java", "class B {}\n");
        EditorBuffer a = fx.open("A.java", SOURCE);
        String bUri = fx.root.resolve("B.java").toUri().toString();
        long before = fx.server().changed.stream()
                .filter(c -> c.getTextDocument().getUri().equals(bUri))
                .count();
        fx.run(() -> fx.coordinator.notifyDocumentSaved(a, SOURCE));
        Await.until(
                () -> fx.server().changed.stream()
                                .filter(c -> c.getTextDocument().getUri().equals(bUri))
                                .count()
                        > before,
                "B.java re-sent after A.java's save");
        fx.settle();
        var resent = fx.server().changed.stream()
                .filter(c -> c.getTextDocument().getUri().equals(bUri))
                .reduce((x, y) -> y)
                .orElseThrow();
        assertEquals(b.getContent(), resent.getContentChanges().get(0).getText(), "B.java's text, unchanged");
        assertTrue(
                fx.server().rawRequests.stream().noneMatch(r -> r.method().equals("java/buildWorkspace")),
                "no build: it would write bin/");
    }

    /**
     * Autosave "after delay" saves at every pause in typing; the recheck that re-sends every other open Java file (or
     * builds) waits for a longer lull after one, and a save the user makes rechecks as soon as before (L4).
     */
    @Test
    void anAutosavesRecheckWaitsForALongerLull() throws Exception {
        Files.writeString(fx.root.resolve("build.gradle"), "plugins { id 'java' }\n");
        fx.open("B.java", "class B {}\n");
        EditorBuffer a = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.notifyDocumentSaved(a, SOURCE, true));
        FxTestSupport.runOnFx(() -> {
            var recheck = FxTestSupport.<PauseTransition>field(fx.coordinator, "projectRecheck");
            assertEquals(Animation.Status.RUNNING, recheck.getStatus(), "a recheck still follows");
            assertEquals(
                    LspCoordinator.AUTOSAVE_RECHECK_DELAY_MILLIS,
                    recheck.getDuration().toMillis());
        });
        fx.run(() -> fx.coordinator.notifyDocumentSaved(a, SOURCE, false));
        FxTestSupport.runOnFx(() -> assertEquals(
                LspCoordinator.RECHECK_DELAY_MILLIS,
                FxTestSupport.<PauseTransition>field(fx.coordinator, "projectRecheck")
                        .getDuration()
                        .toMillis()));
    }

    @Test
    void aMavenProjectsSourceRootIsLeftToItsBuild() throws Exception {
        Files.writeString(fx.root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(fx.root.resolve("src/demo"));
        fx.open("src/demo/A.java", "package demo;\n\nclass A {}\n");
        assertTrue(fx.server().executedCommands.stream()
                .noneMatch(c -> c.getCommand().equals("java.project.listSourcePaths")));
    }

    @Test
    void buildWorkspaceSwitchesProblemsToTheProjectAndReportsTheResult() throws Exception {
        fx.open("A.java", SOURCE);
        assertFalse(fx.coordinator.isProjectWideProblems());
        fx.ops.loading.clear();

        fx.server().rawResponse = 1; // BuildWorkspaceStatus.SUCCEED
        fx.run(() -> fx.coordinator.buildWorkspace());
        assertTrue(fx.coordinator.isProjectWideProblems(), "or the results would be filtered straight out again");
        assertEquals(List.of(true, false), fx.ops.loading);
        assertTrue(fx.host.statuses.contains(tr("status.lsp.buildingWorkspace")));
        assertEquals(tr("status.lsp.buildWorkspaceDone"), fx.host.lastStatus());

        fx.server().rawResponse = 2; // WITH_ERROR: not "Project built"
        fx.run(() -> fx.coordinator.buildWorkspace());
        assertEquals(
                tr("status.lsp.buildWorkspaceNotImported"),
                fx.host.lastError(),
                "errors and not one problem: the project did not import (CN2)");
        var file = fx.root.resolve("A.java");
        FxTestSupport.runOnFx(() -> fx.coordinator.onDiagnostics(
                file, List.of(new LspDiagnostic(0, 0, 0, 5, LspDiagnostic.Severity.ERROR, "x", null, "jdtls"))));
        fx.run(() -> fx.coordinator.buildWorkspace());
        assertEquals(tr("status.lsp.buildWorkspaceErrors"), fx.host.lastError());

        fx.server().failEverything = true;
        fx.run(() -> fx.coordinator.buildWorkspace());
        assertEquals(tr("status.lsp.buildWorkspaceFailed"), fx.host.lastError());
        assertFalse(fx.ops.loading.get(fx.ops.loading.size() - 1), "the loading bar stops on failure too");
    }

    /**
     * Build Project on a file whose server reports its whole workspace on request (workspace/diagnostic): Problems
     * switches to the project and the server is asked, rather than "no language server".
     */
    @Test
    void buildWorkspaceOnAPullServerAsksItForTheWholeWorkspace() throws Exception {
        fx.close();
        var caps = LspTestHooks.caps();
        caps.setDiagnosticProvider(new org.eclipse.lsp4j.DiagnosticRegistrationOptions(true, true));
        fx = new LspCoordinatorFixture(root, caps);
        fx.manager.configure(true, Map.of("java", "jdtls", "css", "vscode-css-language-server --stdio"));
        FxTestSupport.runOnFx(() -> fx.coordinator.setServerAvailableForTest("css", true));
        fx.open("site.css", "a { color: red; }\n");
        assertFalse(fx.coordinator.isProjectWideProblems());

        fx.run(() -> fx.coordinator.buildWorkspace());

        assertTrue(fx.coordinator.isProjectWideProblems());
        String said = tr("status.lsp.workspaceDiagnostics", "\u0000");
        assertTrue(
                fx.host.lastStatus().startsWith(said.substring(0, said.indexOf('\u0000'))),
                "says the server checks the project: " + fx.host.lastStatus());
        com.editora.testkit.Await.until(
                () -> !fx.server().workspaceDiagnosticPulls.isEmpty(), "the server is asked for its workspace");
    }

    // --- server lifecycle as the user sees it ----------------------------------------------------------

    @Test
    void serverStatusDrivesTheEchoAreaAndTheLoadingBar() throws Exception {
        FxTestSupport.runOnFx(() -> {
            fx.coordinator.onServerStatus("Starting", "Init...");
            assertEquals(tr("status.lsp.server", "LSP", "Init..."), fx.host.lastStatus());
            assertTrue(fx.ops.loading.isEmpty(), "a plain status does not touch the loading bar");

            fx.coordinator.onServerStatus("Progress", "Indexing");
            fx.coordinator.onServerStatus("ProgressEnd", null);
            fx.coordinator.onServerStatus("ServiceReady", " ");
            fx.coordinator.onServerStatus("Error", "boom");
            // No file in front is on a server: whatever some server says, the bar shows nothing of it (M15).
            assertEquals(List.of(false, false, false, false), fx.ops.loading);
            assertEquals(tr("status.lsp.server", "LSP", "boom"), fx.host.lastStatus());

            int statuses = fx.host.statuses.size();
            fx.coordinator.onServerStatus(null, null);
            assertEquals(statuses, fx.host.statuses.size());
            assertEquals(4, fx.ops.loading.size());

            fx.ops.featureEnabled = false; // Simple mode: the server's chatter is not shown at all
            fx.coordinator.onServerStatus("Progress", "Indexing");
            assertEquals(statuses, fx.host.statuses.size());
            assertEquals(4, fx.ops.loading.size());
        });
    }

    /**
     * The loading bar is the front file's server's: another server's diagnostics or progress end no longer stop it
     * while this one still works (LSP/DAP review 2026-12-06, M15).
     */
    @Test
    void theLoadingBarFollowsTheFrontFilesServer() throws Exception {
        fx.open("A.java", SOURCE);
        Path file = root.resolve("A.java");
        fx.ops.loading.clear();

        LspTestHooks.progress(fx.manager, file, "import", true); // jdtls begins importing
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "Progress", "Importing"));
        assertTrue(fx.ops.loading.get(fx.ops.loading.size() - 1), "the front file's server works: the bar spins");

        fx.run(() -> fx.coordinator.onServerStatus("yaml", root, "ProgressEnd", null)); // another server
        fx.run(() -> fx.coordinator.onDiagnostics(root.resolve("x.yaml"), List.of()));
        assertTrue(fx.ops.loading.get(fx.ops.loading.size() - 1), "another server's end does not stop it");

        LspTestHooks.progress(fx.manager, file, "import", false);
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProgressEnd", null));
        assertFalse(fx.ops.loading.get(fx.ops.loading.size() - 1), "its own end does");
    }

    /**
     * The status bar's segment says the front file's server's state, stays (marked) when the server was given up on,
     * and its menu restarts that server or opens its log (U3).
     */
    @Test
    void theStatusSegmentSaysTheServersStateAndOffersItsMenu() throws Exception {
        fx.open("A.java", SOURCE);
        Path file = root.resolve("A.java");
        String last = fx.ops.statusBarSegments.get(fx.ops.statusBarSegments.size() - 1);
        assertTrue(last.endsWith("|null|false"), "ready: the name alone: " + last);

        LspTestHooks.progress(fx.manager, file, "Importing Maven project(s)");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "Progress", "Importing"));
        last = fx.ops.statusBarSegments.get(fx.ops.statusBarSegments.size() - 1);
        assertTrue(last.endsWith("|" + tr("statusbar.lsp.working") + "|false"), last);

        // index work says so: "working" read as stuck through the minutes a large repository's first index takes
        LspTestHooks.progress(fx.manager, file, "index", true); // titled "Indexing"
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "Progress", "Indexing"));
        last = fx.ops.statusBarSegments.get(fx.ops.statusBarSegments.size() - 1);
        assertTrue(last.endsWith("|" + tr("statusbar.lsp.indexing") + "|false"), last);

        fx.run(() -> fx.coordinator.onRequestError("java", root, "textDocument/hover", "NPE in hover", true, true));
        last = fx.ops.statusBarSegments.get(fx.ops.statusBarSegments.size() - 1);
        assertTrue(
                last.endsWith("|" + tr("statusbar.lsp.stopped") + "|true"),
                "given up on: still there, marked, instead of gone: " + last);

        fx.run(() -> fx.coordinator.showStatusMenu(null));
        var items = FxTestSupport.callOnFx(() -> fx.coordinator.statusMenuForTest.getItems().stream()
                .map(javafx.scene.control.MenuItem::getText)
                .filter(t -> t != null)
                .toList());
        assertEquals(
                List.of(
                        tr("lsp.menu.restart", tr("install.lang.java")),
                        tr("lsp.menu.log"),
                        tr("lsp.menu.problems"),
                        tr("lsp.menu.doctor"),
                        tr("lsp.menu.settings")),
                items);
    }

    /** A server that refused {@code initialize} shows as one that will not start, not a green row (M21). */
    @Test
    void aServerThatRefusesToStartIsTroubleForDoctorAndSettings() throws Exception {
        fx.open("A.java", SOURCE);
        var refusal = new com.editora.lsp.StartRefusal(com.editora.lsp.StartRefusal.Kind.SERVER_REFUSED, "bad flag");
        fx.run(() -> fx.coordinator.onStartRefused("java", root, refusal));
        var trouble = FxTestSupport.callOnFx(() -> fx.coordinator.serverTrouble("java"));
        assertNotNull(trouble);
        assertTrue(trouble.crashed(), "a server that will not start: Install… and Restart Server");
    }

    /**
     * A server that ran out of memory is said as that, stays stopped (opening its files again does not restart it into
     * the same heap), and the user is offered a larger heap once: accepted, the setting is raised, saved and applied in
     * every window, which restarts the TypeScript servers with it (docs/ade-lsp-memory-2026-12.md).
     */
    @Test
    void aServerOutOfMemoryIsNotRestartedAndIsOfferedALargerHeapOnce() throws Exception {
        fx.open("A.java", SOURCE);
        List<String> asked = new ArrayList<>();
        fx.coordinator.memoryOffer.asker = (question, raise) -> {
            asked.add(question);
            return java.util.concurrent.CompletableFuture.completedFuture(true);
        };
        int next = com.editora.lsp.TypeScriptServer.raisedMemory(0);

        fx.run(() -> fx.coordinator.onOutOfMemory("java", root));
        FxTestSupport.runOnFx(() -> {}); // the raise, posted once the answer came

        String said = fx.host.lastError();
        assertNotNull(said);
        String folder = root.getFileName().toString();
        String label = FxTestSupport.callOnFx(() -> fx.coordinator.serverLabel("java"));
        assertEquals(
                next > 0
                        ? tr("status.lsp.tsOutOfMemory", label, folder, 4.0)
                        : tr("status.lsp.tsOutOfMemoryAtMost", label, folder, 4.0),
                said);
        assertFalse(FxTestSupport.callOnFx(() -> fx.coordinator.startAllowed("java", root)), "not restarted");
        var trouble = FxTestSupport.callOnFx(() -> fx.coordinator.serverTrouble("java"));
        assertNotNull(trouble);
        assertEquals(said, trouble.detail(), "Doctor and Settings say why it is not running");
        if (next == 0) {
            assertEquals(List.of(), asked, "nothing to offer on a machine with too little memory");
            return;
        }
        assertEquals(1, asked.size());
        assertEquals(next, fx.host.settings.getTypescriptMaxMemory(), "raised to twice Node's default");
        assertEquals(1, fx.ops.settingsApplied, "applied in every window: the TypeScript servers restart with it");
        assertTrue(fx.host.saveRequests > 0, "saved");

        fx.run(() -> fx.coordinator.onOutOfMemory("java", root));
        FxTestSupport.runOnFx(() -> {});
        assertEquals(1, asked.size(), "offered once per root and window");
    }

    @Test
    void startupEndsWithAReadyLineOnceTheServerHasSettled() throws Exception {
        FxTestSupport.runOnFx(() -> {
            fx.coordinator.onServerStatus("Starting", "Init...");
            fx.coordinator.onServerStatus("ServiceReady", "ServiceReady");
            fx.coordinator.onServerStatus("Progress", "Publish Diagnostics");
            fx.coordinator.onServerStatus("ProgressEnd", null);
            assertEquals(tr("status.lsp.server", "LSP", "Publish Diagnostics"), fx.host.lastStatus());
        });
        OnFx.until(() -> tr("status.lsp.ready", "LSP").equals(fx.host.lastStatus()), "the ready status");
        FxTestSupport.runOnFx(() -> assertEquals(tr("status.lsp.ready", "LSP"), fx.host.lastStatus()));
    }

    @Test
    void restartingServersStartsAFreshSessionForTheActiveFile() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        assertEquals(1, fx.fakes.size());

        fx.run(() -> fx.coordinator.restartServers());

        assertEquals(tr("status.lsp.restarted"), fx.host.lastStatus());
        assertEquals(2, fx.fakes.size(), "the active file is opened on a new server");
        assertTrue(fx.manager.isManaged(b.getPath()));
        assertEquals(SOURCE, fx.server().opened.get(0).getTextDocument().getText());
    }

    /**
     * Bash review B17: every tab a server served before Restart Language Servers is opened on the new one at once,
     * shown or not. Deferred to its next showing, a background tab's problems left the Problems window.
     */
    @Test
    void restartingServersReopensBackgroundTabsTheyServed() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        EditorBuffer background = FxTestSupport.callOnFx(EditorBuffer::new);
        Path other = file("Background.java", "class Background {}\n");
        EditorBuffer neverShown = FxTestSupport.callOnFx(EditorBuffer::new);
        Path unseen = file("Unseen.java", "class Unseen {}\n");
        FxTestSupport.runOnFx(() -> {
            background.setPath(other);
            background.setContent("class Background {}\n");
            fx.show(background);
            fx.host.active = background;
            fx.coordinator.syncBuffer(background);
            fx.host.active = b;
            neverShown.setPath(unseen);
            neverShown.setContent("class Unseen {}\n");
            fx.show(neverShown);
            fx.coordinator.syncBufferWhenShown(neverShown);
        });
        assertTrue(fx.manager.isManaged(other));
        assertFalse(fx.manager.isManaged(unseen), "precondition: a tab never shown waits");

        fx.run(() -> fx.coordinator.restartServers());

        assertTrue(fx.manager.isManaged(b.getPath()));
        assertTrue(fx.manager.isManaged(other), "the background tab is open on the new server");
        assertFalse(fx.manager.isManaged(unseen), "a tab no server had yet still waits to be shown");
    }

    /**
     * XML review A4: a server that exits before it is ready at every start — lemminx's native build on too old a
     * glibc — says why when it is given up on, and Doctor and Install hear it as given up on, not as installed.
     */
    @Test
    void aServerThatKeepsDyingAtStartSaysWhy() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        String why = "lemminx: version `GLIBC_2.34' not found";
        String loop = tr("status.lsp.crashLoopReasonError", tr("install.lang.java"), why);
        for (int i = 0; i < 12 && !fx.host.statuses.contains(loop); i++) {
            FxTestSupport.runOnFx(() -> {
                if (fx.manager.isManaged(b.getPath())) {
                    LspTestHooks.simulateStartupDeath(fx.manager, b.getPath(), why);
                }
            });
            fx.settle();
        }

        assertTrue(fx.host.statuses.contains(loop), "the crash loop is reported with the server's own words");
        assertEquals(MessageLog.Severity.ERROR, StatusSeverity.of(loop), "an error, not lost info (Bash review A11)");
        assertEquals(why, FxTestSupport.callOnFx(() -> fx.coordinator.serverCrash("java")));
        LspCoordinator.ServerTrouble trouble = FxTestSupport.callOnFx(() -> fx.coordinator.serverTrouble("java"));
        assertTrue(trouble.crashed());
        assertEquals(why, trouble.detail());
        fx.run(() -> fx.coordinator.restartServers());
        assertNull(
                FxTestSupport.callOnFx(() -> fx.coordinator.serverCrash("java")), "a restart gives it a fresh chance");
    }

    @Test
    void aCrashedServerIsRestartedUntilItKeepsCrashing() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        EditorBuffer background = FxTestSupport.callOnFx(EditorBuffer::new);
        Path other = file("Background.java", "class Background {}\n");
        FxTestSupport.runOnFx(() -> {
            background.setPath(other);
            background.setContent("class Background {}\n");
            fx.show(background);
            fx.host.active = background;
            fx.coordinator.syncBuffer(background);
            fx.host.active = b;
        });
        fx.settle();
        assertTrue(fx.manager.isManaged(other));
        // The settings as applied before anything crashes: the baseline the "unrelated apply" check below compares
        // against. An apply re-probes the servers, and a CI runner has no jdtls, so the probe is
        // answered for the fixture's fake Java server first.
        LspTestHooks.cacheAvailability(fx.manager, "java", true);
        fx.run(() -> fx.coordinator.applySupport());
        fx.settle();

        int sessions = fx.fakes.size();
        FxTestSupport.runOnFx(() -> LspTestHooks.simulateServerDeath(fx.manager, b.getPath()));
        fx.settle();

        assertTrue(fx.host.statuses.contains(tr("status.lsp.crashed", tr("install.lang.java"))));
        assertEquals(sessions + 1, fx.fakes.size(), "the file on screen gets a fresh server at once");
        assertTrue(fx.manager.isManaged(b.getPath()));
        assertFalse(fx.manager.isManaged(other), "a background tab waits until it is shown");
        FxTestSupport.runOnFx(() -> {
            fx.host.active = background;
            fx.coordinator.onBufferShown(background);
        });
        assertTrue(fx.manager.isManaged(other));
        FxTestSupport.runOnFx(() -> fx.host.active = b);

        // Keep killing it: after the allowed restarts the editor stops re-forking and says so.
        String loop = tr("status.lsp.crashLoopError", tr("install.lang.java"));
        for (int i = 0; i < 12 && !fx.host.statuses.contains(loop); i++) {
            FxTestSupport.runOnFx(() -> {
                if (fx.manager.isManaged(b.getPath())) {
                    LspTestHooks.simulateServerDeath(fx.manager, b.getPath());
                }
            });
            fx.settle();
        }
        assertTrue(fx.host.statuses.contains(loop), "a crash loop is reported instead of restarted forever");
        // an error, so it raises the unread marker and is not lost under the next message…
        assertEquals(MessageLog.Severity.ERROR, StatusSeverity.of(loop));
        // …and Doctor hears the server is given up on though it said nothing
        LspCoordinator.ServerTrouble trouble = FxTestSupport.callOnFx(() -> fx.coordinator.serverTrouble("java"));
        assertTrue(trouble != null && trouble.crashed() && trouble.detail().isEmpty(), String.valueOf(trouble));
        assertNull(FxTestSupport.callOnFx(() -> fx.coordinator.serverCrash("java")), "Settings has no words to show");
        assertFalse(fx.manager.isManaged(b.getPath()));
        assertFalse(FxTestSupport.callOnFx(b::isLspActive), "the dead server's marks are dropped");
        // Showing or re-syncing a tab of that root does not fork it again…
        int afterLoop = fx.fakes.size();
        FxTestSupport.runOnFx(() -> fx.coordinator.syncBuffer(b));
        fx.settle();
        assertEquals(afterLoop, fx.fakes.size(), "a crash-looped server is not restarted by a tab");
        // …nor by a settings apply that changes nothing it could have lacked: a theme, a font…
        FxTestSupport.runOnFx(() -> fx.coordinator.applySupport());
        fx.settle();
        FxTestSupport.runOnFx(() -> fx.coordinator.syncBuffer(b));
        fx.settle();
        assertEquals(afterLoop, fx.fakes.size(), "an unrelated settings apply does not restart a crash loop");
        // …until the user asks for it.
        fx.run(() -> fx.coordinator.restartServers());
        assertTrue(fx.manager.isManaged(b.getPath()), "Restart Language Servers starts it again");
    }

    /** What {@link #aSyncBetweenAServersDeathAndItsReportDoesNotForkItAgain} sees in the death's own FX turn. */
    private record BeforeReport(boolean managed, int forks) {}

    /**
     * A session's death reaches the coordinator a hop later ({@code Platform.runLater}), and a sync can run in that gap:
     * here a detection answer, which on a loaded machine lands whenever its probe ends. It used to open the file on a
     * fresh server at once, so the crash report then found the file served again and left it alone: after the last
     * allowed restart the editor said it gave up while that server ran on (the flake in
     * {@link #aCrashedServerIsRestartedUntilItKeepsCrashing}). Now the file waits for the report, which alone decides.
     */
    @Test
    void aSyncBetweenAServersDeathAndItsReportDoesNotForkItAgain() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.settle();
        String loop = tr("status.lsp.crashLoopError", tr("install.lang.java"));
        for (int crash = 1; crash <= 3; crash++) {
            int forks = fx.fakes.size();
            String which = "crash " + crash + ": ";
            // Seen in the same FX turn as the death: its report is already queued behind this runnable, and the
            // FX thread runs it the moment the test thread is released, so a look from the test thread afterwards
            // could find the report's own restart (the flake on a slow macOS runner, run 50703024145).
            BeforeReport before = FxTestSupport.callOnFx(() -> {
                LspTestHooks.simulateServerDeath(fx.manager, b.getPath());
                fx.coordinator.serverDetected("java", true); // a probe's answer, queued before the crash report
                return new BeforeReport(fx.manager.isManaged(b.getPath()), fx.fakes.size());
            });
            FxTestSupport.drainFx(); // the report runs before the test thread looks, as on a slow runner
            assertFalse(before.managed(), which + "nothing forks it before the report");
            assertEquals(forks, before.forks(), which + "no fork before the report");
            fx.settle();
            if (crash < 3) {
                assertTrue(fx.manager.isManaged(b.getPath()), which + "the report restarts it");
                assertEquals(forks + 1, fx.fakes.size(), which + "restarted once");
            }
        }
        assertTrue(fx.host.statuses.contains(loop), "the third crash in a row is a crash loop");
        assertFalse(fx.manager.isManaged(b.getPath()), "given up on: no server runs for it");
        assertFalse(FxTestSupport.callOnFx(b::isLspActive), "and its marks are dropped");
    }

    /**
     * The window's first settings apply waits for the servers' own-copy look off the FX thread (PERF-01) and runs when
     * it lands. A server that crash-looped meanwhile stays given up on: that first apply changes nothing the server
     * could have lacked, so it must not clear the crash-loop block and restart it. Before the fix it did (it compared
     * against no apply at all, so everything looked changed), which is what made
     * {@link #aCrashedServerIsRestartedUntilItKeepsCrashing} fail on a loaded machine, where the look landed late.
     */
    @Test
    void theFirstApplyLandingLateDoesNotRestartACrashLoopedServer() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.settle();
        assertTrue(fx.manager.isManaged(b.getPath()));
        LspTestHooks.cacheAvailability(fx.manager, "java", true);
        List<Runnable> held = new CopyOnWriteArrayList<>();
        LspServerCommands.forgetOwnCopies(); // the look is due, as in a window whose look has not landed yet
        com.editora.perf.OffFx.runnerForTest((name, task) -> {
            if ("lsp-own-copies".equals(name)) {
                held.add(task); // lands after the crash loop below
            } else {
                Thread.ofVirtual().name(name).start(task);
            }
        });
        try {
            fx.run(() -> fx.coordinator.applySupport());
            assertEquals(1, held.size(), "the first apply waits for the own-copy look");

            String loop = tr("status.lsp.crashLoopError", tr("install.lang.java"));
            for (int i = 0; i < 12 && !fx.host.statuses.contains(loop); i++) {
                FxTestSupport.runOnFx(() -> {
                    if (fx.manager.isManaged(b.getPath())) {
                        LspTestHooks.simulateServerDeath(fx.manager, b.getPath());
                    }
                });
                fx.settle();
            }
            assertTrue(fx.host.statuses.contains(loop), "the server crash-looped");
            assertFalse(fx.manager.isManaged(b.getPath()));
            int forks = fx.fakes.size();

            com.editora.perf.OffFx.runnerForTest(null);
            held.forEach(Runnable::run); // the look lands: the first apply runs now
            for (int i = 0; i < 4; i++) {
                fx.settle(); // the apply, then the detection answers it asks for
            }
            assertFalse(fx.manager.isManaged(b.getPath()), "the late first apply does not restart a crash loop");
            assertEquals(forks, fx.fakes.size(), "nor fork it again");
            assertFalse(
                    FxTestSupport.callOnFx(
                            () -> fx.coordinator.startAllowed("java", fx.coordinator.lspRootFor(b, "java"))),
                    "it stays given up on");
        } finally {
            com.editora.perf.OffFx.runnerForTest(null);
        }
    }

    @Test
    void aCrashIsIgnoredWhileTheFeatureIsOff() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.ops.featureEnabled = false;
        fx.host.statuses.clear();
        int sessions = fx.fakes.size();

        FxTestSupport.runOnFx(() -> LspTestHooks.simulateServerDeath(fx.manager, b.getPath()));
        fx.settle();

        assertTrue(fx.host.statuses.isEmpty());
        assertEquals(sessions, fx.fakes.size(), "nothing is restarted for a feature that is off");
    }

    // --- watched files (#677) --------------------------------------------------------------------------

    private void watchedFlushElapsed() throws Exception {
        FxTestSupport.runOnFx(() -> {
            PauseTransition flush = FxTestSupport.field(fx.coordinator, "watchedFlush");
            flush.stop();
            if (flush.getOnFinished() != null) {
                flush.getOnFinished().handle(null);
            }
        });
    }

    @Test
    void externalFileChangesReachTheServerAsOneBatchWithTheLatestKind() throws Exception {
        fx.open("A.java", SOURCE);
        // in a folder the server root's own watcher does not watch (past its cap, or made after it looked)
        Path changed = root.resolve("unwatched/pom.xml");
        Path gone = root.resolve("unwatched/Old.java");

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.watchedFilesChanged(null);
            fx.coordinator.watchedFilesChanged(List.of());
            fx.coordinator.watchedFilesReloaded(null);
            fx.coordinator.watchedFilesReloaded(List.of());
        });
        watchedFlushElapsed();
        assertTrue(fx.server().watchedFiles.isEmpty(), "nothing changed, nothing sent");

        FxTestSupport.runOnFx(() -> {
            var changes = new ArrayList<ProjectPanel.FsChange>();
            changes.add(new ProjectPanel.FsChange(changed, ProjectPanel.FsKind.CREATED));
            changes.add(null);
            changes.add(new ProjectPanel.FsChange(null, ProjectPanel.FsKind.CHANGED));
            changes.add(new ProjectPanel.FsChange(gone, ProjectPanel.FsKind.CHANGED));
            fx.coordinator.watchedFilesChanged(changes);
            fx.coordinator.watchedFilesChanged(List.of(new ProjectPanel.FsChange(gone, ProjectPanel.FsKind.DELETED)));
            fx.coordinator.watchedFilesReloaded(List.of(changed));
        });
        watchedFlushElapsed();

        assertEquals(1, fx.server().watchedFiles.size(), "a burst is one notification");
        var events = fx.server().watchedFiles.get(0).getChanges();
        assertEquals(2, events.size());
        assertEquals(changed.toUri().toString(), events.get(0).getUri());
        // Created then modified inside one burst is still a creation: a server told only "changed" about a file
        // it never knew ignores it, and a new Python module stayed unresolved.
        assertEquals(FileChangeType.Created, events.get(0).getType(), "a create is not lost to a modify");
        assertEquals(FileChangeType.Deleted, events.get(1).getType());

        watchedFlushElapsed();
        assertEquals(1, fx.server().watchedFiles.size(), "an empty queue sends nothing");

        // A folder the root's watcher watches reports its own changes: the Project panel's are not sent twice (B16)
        FxTestSupport.runOnFx(() -> fx.coordinator.watchedFilesChanged(
                List.of(new ProjectPanel.FsChange(root.resolve("B.java"), ProjectPanel.FsKind.CHANGED))));
        watchedFlushElapsed();
        assertEquals(1, fx.server().watchedFiles.size());

        fx.ops.featureEnabled = false;
        FxTestSupport.runOnFx(() -> fx.coordinator.watchedFilesChanged(
                List.of(new ProjectPanel.FsChange(changed, ProjectPanel.FsKind.CHANGED))));
        watchedFlushElapsed();
        assertEquals(1, fx.server().watchedFiles.size());
    }

    // --- saving ----------------------------------------------------------------------------------------

    @Test
    void savingAManagedFileTellsTheServerAfterSyncingItsText() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        FxTestSupport.runOnFx(() -> {
            b.setContent("class A { int typedDuringSave; }\n");
            fx.coordinator.notifyDocumentSaved(b, SOURCE);
            fx.coordinator.notifyDocumentSaved(null, SOURCE);
        });

        assertEquals(1, fx.server().saved.size());
        var change = FakeLanguageServer.last(fx.server().changed);
        assertNotNull(change, "the open document is brought up to date before didSave");
        assertSame(fx.server(), fx.fakes.get(0));
    }

    // --- the per-server settings pickers ---------------------------------------------------------------

    @Test
    void theTogglePickerFlipsOneServerAndSavesTheSetting() throws Exception {
        assertTrue(fx.host.settings.isPythonLspEnabled());
        int python = LspServerCommands.serverIds().indexOf("python");

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.chooseServerToggle();
            assertEquals(LspServerCommands.serverIds(), fx.pickerRows());
            fx.choose(python);
        });

        assertFalse(fx.host.settings.isPythonLspEnabled());
        assertEquals(1, fx.host.saveRequests);
        assertEquals(1, fx.host.settingsSyncs);
        assertEquals(tr("status.settingToggled", tr("install.lang.python"), tr("common.off")), fx.host.lastStatus());

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.chooseServerToggle();
            fx.choose(python);
        });
        assertTrue(fx.host.settings.isPythonLspEnabled());
        assertEquals(tr("status.settingToggled", tr("install.lang.python"), tr("common.on")), fx.host.lastStatus());

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.chooseServerToggle();
            fx.dismissOverlay();
        });
        assertEquals(2, fx.host.saveRequests, "a dismissed picker changes nothing");
    }

    @Test
    void theCommandPickerPromptsWithTheGlobalValueAndStoresTheAnswerTrimmed() throws Exception {
        fx.host.settings.setRustLspCommand("rust-analyzer --old");
        int rust = LspServerCommands.serverIds().indexOf("rust");

        FxTestSupport.runOnFx(() -> {
            fx.coordinator.chooseServerCommand();
            fx.choose(rust);
        });
        LspCoordinatorFixture.Prompt prompt = fx.lastPrompt();
        assertEquals(tr("install.lang.rust"), prompt.title());
        assertEquals("rust-analyzer --old", prompt.initial());

        FxTestSupport.runOnFx(() -> prompt.onAccept().accept("  /opt/ra/rust-analyzer  "));
        assertEquals("/opt/ra/rust-analyzer", fx.host.settings.getRustLspCommand());
        assertEquals(1, fx.host.saveRequests);
        assertEquals(
                tr("status.settingChanged", tr("install.lang.rust"), "/opt/ra/rust-analyzer"),
                fx.host.statuses.get(fx.host.statuses.size() - 1 - warnings(fx.host.statuses)));
    }

    /** How many of {@code statuses} are a "command not found" warning (the last ones, when any). */
    private static int warnings(List<String> statuses) {
        int n = 0;
        for (int i = statuses.size() - 1; i >= 0 && statuses.get(i).contains("PATH"); i--) {
            n++;
        }
        return n;
    }

    /**
     * The server pickers named each server by its raw id, left out the user's own servers ({@code
     * language-servers.json}), and took any command without a look (LSP/DAP review 2026-12-06, U18).
     */
    @Test
    void theServerPickersNameEachServerListTheUsersOwnAndWarnOfACommandNotFound() throws Exception {
        CustomServers.install(List.of(new CustomServers.Server(
                "zls", "Zig Language Server", List.of("zls"), Set.of("zig"), List.of(), null, null, true)));
        try {
            FxTestSupport.runOnFx(() -> {
                assertEquals(
                        tr("install.lang.python") + "  —  " + tr("common.on"),
                        fx.coordinator.serverToggleLabel("python"));
                assertEquals("python", fx.coordinator.serverPickerDetail("python"));
                assertEquals("Zig Language Server", fx.coordinator.serverLabel("zls"));
                assertEquals(
                        tr("lsp.picker.ownServer", "zls", CustomServers.FILE_NAME),
                        fx.coordinator.serverPickerDetail("zls"));
                fx.coordinator.chooseServerToggle();
                List<String> rows = fx.pickerRows();
                assertEquals("zls", rows.get(rows.size() - 1), "the user's own server is listed, last");
                fx.choose(rows.size() - 1);
            });
            // Its switch and command live in language-servers.json: that file is opened, nothing else changes.
            assertEquals(List.of("lsp.editCustomServers"), fx.ops.commands);
            assertEquals(0, fx.host.saveRequests);
            assertEquals(
                    tr("status.lsp.ownServerFile", "Zig Language Server", CustomServers.FILE_NAME),
                    fx.host.lastStatus());
            FxTestSupport.runOnFx(() -> {
                fx.coordinator.chooseServerCommand();
                List<String> rows = fx.pickerRows();
                fx.choose(rows.size() - 1);
            });
            assertEquals(List.of("lsp.editCustomServers", "lsp.editCustomServers"), fx.ops.commands);
            assertTrue(fx.host.prompts.isEmpty(), "no prompt for a command it would not store");
        } finally {
            CustomServers.install(List.of());
        }

        // A command that names nothing here: stored (a remote host may have it), and said.
        String missing = Path.of(System.getProperty("java.io.tmpdir"), "no-such-dir-u18", "rust-analyzer")
                .toString();
        FxTestSupport.runOnFx(() -> fx.coordinator.setServerCommandFromPalette("rust", missing));
        assertEquals(missing, fx.host.settings.getRustLspCommand());
        String warning = tr("status.lsp.commandNotFound", tr("install.lang.rust"), missing);
        Await.until(() -> statusSaid(warning), "the warning", Duration.ofSeconds(30));

        // One that resolves is not warned about.
        Path tool = java.nio.file.Files.createTempFile("u18-server", ".sh");
        try {
            tool.toFile().setExecutable(true);
            int before = fx.host.statuses.size();
            FxTestSupport.runOnFx(() -> fx.coordinator.setServerCommandFromPalette("go", tool + " --stdio"));
            for (int i = 0; i < 20; i++) {
                FxTestSupport.drainFx();
            }
            assertFalse(
                    fx.host.statuses.subList(before, fx.host.statuses.size()).stream()
                            .anyMatch(m -> m.contains("PATH")),
                    "a command that is there: " + fx.host.statuses);
        } finally {
            java.nio.file.Files.deleteIfExists(tool);
        }
        assertFalse(LspServerCommands.resolves(List.of("no-such-program-u18")));
        assertFalse(LspServerCommands.resolves(List.of()));
    }

    private boolean statusSaid(String message) {
        try {
            FxTestSupport.drainFx();
            return FxTestSupport.callOnFx(() -> fx.host.statuses.contains(message));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private Map<String, Boolean> enabledStates(List<String> ids) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Map<String, Boolean> out = new LinkedHashMap<>();
            for (String id : ids) {
                out.put(id, fx.coordinator.serverEnabled(id));
            }
            return out;
        });
    }

    /** Every server id has its own pair of settings: none may fall through to another server's. */
    @Test
    void everyServerIdTogglesAndStoresItsOwnSetting() throws Exception {
        List<String> ids = LspServerCommands.serverIds();
        for (int i = 0; i < ids.size(); i++) {
            int index = i;
            String id = ids.get(i);
            Map<String, Boolean> before = enabledStates(ids);
            FxTestSupport.runOnFx(() -> {
                fx.coordinator.chooseServerToggle();
                fx.choose(index);
            });
            Map<String, Boolean> flipped = new LinkedHashMap<>(before);
            flipped.put(id, !before.get(id));
            assertEquals(flipped, enabledStates(ids), "toggling " + id + " changes that server and no other");
            FxTestSupport.runOnFx(() -> {
                fx.coordinator.chooseServerToggle();
                fx.choose(index);
            });
            assertEquals(before, enabledStates(ids), id + " toggles back");

            FxTestSupport.runOnFx(() -> {
                fx.coordinator.chooseServerCommand();
                fx.choose(index);
            });
            FxTestSupport.runOnFx(() -> fx.lastPrompt().onAccept().accept("cmd-for-" + id));
            assertEquals(List.of("cmd-for-" + id), FxTestSupport.callOnFx(() -> fx.coordinator.serverArgv(id)), id);
        }
        // Each command landed in its own setting: no id overwrote another's.
        for (String id : ids) {
            assertEquals(List.of("cmd-for-" + id), FxTestSupport.callOnFx(() -> fx.coordinator.serverArgv(id)), id);
        }
    }

    // --- problems at the caret ------------------------------------------------------

    private static final String PROBLEMS = "class A {\n    int a = x;\n    int b = y;\n    int c = 1;\n}\n";

    private static LspDiagnostic problem(int line, int from, int to, LspDiagnostic.Severity severity, String message) {
        return new LspDiagnostic(line, from, line, to, severity, message, null, "jdtls");
    }

    private int[] caretOf(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> new int[] {
            b.getFocusedArea().getCurrentParagraph(), b.getFocusedArea().getCaretColumn()
        });
    }

    @Test
    void nextAndPreviousProblemWalkTheErrorsWrappingAndSayEach() throws Exception {
        EditorBuffer b = fx.open("A.java", PROBLEMS);
        var x = problem(1, 12, 13, LspDiagnostic.Severity.ERROR, "x cannot be resolved");
        var y = problem(2, 12, 13, LspDiagnostic.Severity.ERROR, "y cannot be resolved");
        var unused = problem(3, 8, 9, LspDiagnostic.Severity.WARNING, "c is never used");
        publish(b.getPath(), List.of(unused, y, x));
        fx.caret(b, 0, 0);

        fx.run(() -> fx.coordinator.gotoProblem(true));
        assertEquals(List.of(1, 12), List.of(caretOf(b)[0], caretOf(b)[1]));
        assertEquals(
                tr("status.lsp.problem", 2, "x cannot be resolved"), fx.host.lastStatus()); // no Editora error (C13)
        fx.run(() -> fx.coordinator.gotoProblem(true));
        assertEquals(2, caretOf(b)[0]);
        fx.run(() -> fx.coordinator.gotoProblem(true));
        assertEquals(1, caretOf(b)[0], "errors only while there are any, wrapping past the warning");
        fx.run(() -> fx.coordinator.gotoProblem(false));
        assertEquals(2, caretOf(b)[0], "backwards wraps to the last");

        publish(b.getPath(), List.of(unused));
        fx.run(() -> fx.coordinator.gotoProblem(false));
        assertEquals(3, caretOf(b)[0], "with no errors the warnings are walked");
        assertEquals(tr("status.lsp.problem", 4, "c is never used"), fx.host.lastStatus());

        publish(b.getPath(), List.of());
        fx.run(() -> fx.coordinator.gotoProblem(true));
        assertEquals(tr("status.lsp.noProblems"), fx.host.lastStatus());
    }

    /**
     * The counter's arrows (and F2) select the problem they step to in an open Problems window, which follows
     * without taking the focus: the caret stays in the editor.
     */
    @Test
    void stepsThroughProblemsSelectTheRowInAnOpenProblemsWindowWithoutFocusingIt() throws Exception {
        EditorBuffer b = fx.open("A.java", PROBLEMS);
        var x = problem(1, 12, 13, LspDiagnostic.Severity.ERROR, "x cannot be resolved");
        var y = problem(2, 12, 13, LspDiagnostic.Severity.ERROR, "y cannot be resolved");
        publish(b.getPath(), List.of(y, x));
        ProblemsPanel panel = FxTestSupport.callOnFx(() -> fx.coordinator.problemsPanel());
        Scene window = FxTestSupport.callOnFx(() -> new Scene(new StackPane(panel), 300, 400)); // open
        @SuppressWarnings("unchecked")
        TreeView<Object> tree = (TreeView<Object>) FxTestSupport.<TreeView<?>>field(panel, "tree");
        Callable<String> selected = () -> FxTestSupport.callOnFx(() -> {
            var item = tree.getSelectionModel().getSelectedItem();
            return item == null ? null : String.valueOf(item.getValue());
        });
        fx.caret(b, 0, 0);

        fx.run(() -> fx.coordinator.gotoProblem(b, true, true)); // the counter's down arrow
        assertTrue(selected.call().contains("x cannot be resolved"), selected.call());
        fx.run(() -> fx.coordinator.gotoProblem(b, true, true));
        assertTrue(selected.call().contains("y cannot be resolved"), selected.call());
        fx.run(() -> fx.coordinator.gotoProblem(false)); // Previous Problem
        assertTrue(selected.call().contains("x cannot be resolved"), selected.call());
        assertEquals(List.of(1, 12), List.of(caretOf(b)[0], caretOf(b)[1]));
        assertFalse(
                FxTestSupport.callOnFx(() -> window.getFocusOwner() == tree || tree.isFocused()),
                "the Problems window followed without taking the focus");
    }

    @Test
    void showProblemAtCaretSaysTheLinesProblem() throws Exception {
        EditorBuffer b = fx.open("A.java", PROBLEMS);
        var hint = problem(1, 4, 7, LspDiagnostic.Severity.HINT, "could be final");
        var x = problem(1, 12, 13, LspDiagnostic.Severity.ERROR, "x cannot be resolved");
        publish(b.getPath(), List.of(hint, x));

        fx.caret(b, 1, 12);
        fx.run(() -> fx.coordinator.problemAtCaret());
        assertEquals(tr("status.lsp.problem", 2, "x cannot be resolved"), fx.host.lastStatus(), "the one at the caret");
        fx.caret(b, 1, 0);
        fx.host.errors.clear();
        fx.run(() -> fx.coordinator.problemAtCaret());
        assertEquals(tr("status.lsp.problem", 2, "x cannot be resolved"), fx.host.lastStatus(), "the line's worst");
        fx.caret(b, 3, 0);
        fx.run(() -> fx.coordinator.problemAtCaret());
        assertEquals(tr("status.lsp.noProblemHere"), fx.host.lastStatus());
    }

    /** All of the text in a popup, labels and rendered Markdown alike. */
    private static String popupText(Popup popup) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StringBuilder out = new StringBuilder();
            ArrayDeque<Node> todo = new ArrayDeque<>(popup.getContent());
            while (!todo.isEmpty()) {
                Node n = todo.pop();
                if (n instanceof Labeled l) {
                    out.append(l.getText()).append('\n');
                } else if (n instanceof Text t) {
                    out.append(t.getText()).append('\n');
                }
                if (n instanceof ScrollPane sp && sp.getContent() != null) {
                    todo.push(sp.getContent());
                }
                if (n instanceof Parent p) {
                    todo.addAll(p.getChildrenUnmodifiable());
                }
            }
            return out.toString();
        });
    }

    /**
     * lemminx's message lists what is allowed over several lines; the status line cut it at the first and
     * hover said there was no documentation, so no keyboard user read it.
     */
    @Test
    void theWholeProblemAtTheCaretLeadsTheHoverCard() throws Exception {
        // No wait for the first highlighting pass: Show Problem at Caret just after a file opens is the case (the
        // pass's restyle swings the scroll estimate and closed the card; HoverCardFxTest).
        EditorBuffer b = fx.open("A.java", PROBLEMS);
        String message = "Invalid element name:\n - from\n\nOne of the following is expected:\n - to";
        var x = new LspDiagnostic(1, 12, 1, 13, LspDiagnostic.Severity.ERROR, message, "cvc-complex-type.2.4.a", "xml");
        publish(b.getPath(), List.of(x));

        fx.caret(b, 1, 12);
        fx.run(() -> fx.coordinator.problemAtCaret());
        Popup shown = awaitHoverPopup("One of the following");
        assertNotNull(shown, "Show Problem at Caret shows the whole message, not only the cut status line");
        assertTrue(popupText(shown).contains("One of the following is expected:\n - to [cvc-complex-type.2.4.a]"));

        fx.server().hoverResponse = null; // lemminx has no documentation on an invalid element
        fx.run(() -> fx.coordinator.showHover());
        Popup hover = awaitHoverPopup(tr("lsp.problem.severity.error"));
        assertNotNull(hover, "a problem here is something to show");
        assertTrue(popupText(hover).contains(tr("lsp.problem.severity.error") + ": Invalid element name:"));

        fx.server().hoverResponse = new Hover(new MarkupContent("markdown", "The `to` element"));
        fx.run(() -> fx.coordinator.showHover());
        String both = popupText(awaitHoverPopup("The"));
        assertTrue(both.contains("The"), "and the documentation: " + both);
        assertTrue(both.indexOf("Invalid element name") < both.indexOf("The"), "the problem first: " + both);

        fx.caret(b, 3, 0);
        fx.server().hoverResponse = null;
        fx.run(() -> fx.coordinator.showHover());
        assertEquals(tr("status.lsp.noHover"), fx.host.lastStatus(), "away from it, nothing as before");
    }

    // --- Format Selection ----------------------------------------------------------

    @Test
    void aSelectionIsFormattedAloneWholeLines() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.server().formattingResponse = List.of(new TextEdit(new Range(new Position(1, 0), new Position(1, 4)), "  "));
        FxTestSupport.runOnFx(() -> b.getFocusedArea().selectRange(1, 6, 2, 0)); // ends at line 2's start

        fx.run(() -> fx.coordinator.formatDocument());

        assertTrue(fx.server().formattings.isEmpty(), "the whole file is not reformatted");
        var asked = FakeLanguageServer.last(fx.server().rangeFormattings).getRange();
        assertEquals(new Range(new Position(1, 0), new Position(1, "    void go() {}".length())), asked);
        assertEquals(tr("status.lsp.selectionFormatted"), fx.host.lastStatus());
        assertEquals("class A {\n  void go() {}\n}\n", FxTestSupport.callOnFx(b::getContent));
    }

    /**
     * Edits that overlap are skipped and the status says so, rather than "formatted" over a half-formatted file;
     * an insert listed before a replace at its start still applies with it (core editor review 2026-11-29, finding
     * 16).
     */
    @Test
    void formatAppliesAnInsertAtAReplacesStartAndSaysWhatItSkipped() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.server().formattingResponse = List.of(
                new TextEdit(new Range(new Position(1, 0), new Position(1, 0)), "// x\n"),
                new TextEdit(new Range(new Position(1, 0), new Position(1, 4)), "  "));
        fx.run(() -> fx.coordinator.formatDocument());
        assertEquals("class A {\n// x\n  void go() {}\n}\n", FxTestSupport.callOnFx(b::getContent));
        assertEquals(tr("status.lsp.formatted"), fx.host.lastStatus());

        EditorBuffer c = fx.open("B.java", SOURCE);
        fx.server().formattingResponse = List.of(
                new TextEdit(new Range(new Position(1, 0), new Position(1, 4)), "  "),
                new TextEdit(new Range(new Position(1, 2), new Position(1, 6)), "x"));
        fx.run(() -> fx.coordinator.formatDocument());
        assertEquals(tr("status.lsp.formattedSkipped", 1), fx.host.lastStatus());
        assertEquals("class A {\n  void go() {}\n}\n", FxTestSupport.callOnFx(c::getContent), "the first one applied");
    }

    // --- references that fail ------------------------------------------------------

    @Test
    void aFailedReferencesRequestIsReportedAsAFailure() throws Exception {
        fx.open("A.java", SOURCE);
        fx.server().failEverything = true;
        fx.run(() -> fx.coordinator.findReferences());
        assertTrue(
                fx.host
                        .lastError()
                        .startsWith(tr("status.lsp.referencesFailed", "").strip()),
                "not \"No references\": " + fx.host.lastError());
    }

    // --- inside library source ------------------------------------------------------

    @Test
    void hoverAndReferencesInsideLibrarySourceAskAboutItsUri() throws Exception {
        Path a = fx.open("A.java", SOURCE).getPath();
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().rawResponse =
                "package java.lang;\n\npublic final class String {\n    int length() { return 0; }\n}\n";
        fx.server().definitionResponse = List.of(location(JDT_STRING, 3, 8));
        fx.run(() -> fx.coordinator.gotoDefinition());
        EditorBuffer library = fx.ops.readOnlyDocs.get(0).buffer();
        FxTestSupport.runOnFx(() -> fx.host.active = library);

        fx.server().hoverResponse = new Hover(new MarkupContent("markdown", "int length()"));
        fx.run(() -> fx.coordinator.showHover());
        assertEquals(
                JDT_STRING,
                FakeLanguageServer.last(fx.server().hovers).getTextDocument().getUri());

        fx.server().referenceResponse = List.of(at(a, 1, 9), location(JDT_STRING, 9, 1), at(a, 0, 6));
        fx.run(() -> fx.coordinator.findReferences());
        assertEquals(
                JDT_STRING,
                FakeLanguageServer.last(fx.server().references)
                        .getTextDocument()
                        .getUri());
        assertFalse(
                FakeLanguageServer.last(fx.server().references).getContext().isIncludeDeclaration(),
                "the declaration is not a usage (B5)");

        fx.server().implementationResponse = List.of(at(a, 1, 9));
        fx.capabilities.setImplementationProvider(Either.forLeft(true));
        fx.run(() -> fx.coordinator.gotoImplementation());
        assertEquals(
                JDT_STRING,
                FakeLanguageServer.last(fx.server().implementations)
                        .getTextDocument()
                        .getUri());
        assertEquals(1, fx.ops.jumps.size(), "the project's implementation is opened");
    }

    // --- Search Everywhere's library classes ----------------------------------------

    @Test
    void theServersLibraryClassesBecomeSearchRowsAndOpenAsLibrarySource() throws Exception {
        Path a = fx.open("A.java", SOURCE).getPath();
        fx.ops.readOnlyOpener = this::libraryBuffer;
        fx.server().workspaceSymbolResponse = List.of(
                new WorkspaceSymbol(
                        "String", SymbolKind.Class, Either.forLeft(location(JDT_STRING, 2, 19)), "java.lang"),
                new WorkspaceSymbol("Strings", SymbolKind.Class, Either.forLeft(at(a, 0, 6)), "demo"),
                new WorkspaceSymbol("strip", SymbolKind.Method, Either.forLeft(location(JDT_STRING, 9, 4)), "String"),
                new WorkspaceSymbol("Unrelated", SymbolKind.Class, Either.forLeft(location(JDT_STRING, 1, 0)), ""));
        List<SearchEverywhere.Item> rows = new ArrayList<>();

        fx.run(() -> fx.coordinator.libraryTypeItems("Str", rows::addAll));

        assertEquals(
                List.of("String"),
                rows.stream().map(SearchEverywhere.Item::label).toList(),
                "library types only: not the project's class, a method, or a name that does not match");
        assertEquals("java.lang", rows.get(0).detail());

        fx.server().rawResponse = "package java.lang;\n\npublic final class String {}\n";
        fx.run(() -> fx.coordinator.openLibraryType(
                (LspManager.WorkspaceSymbolMatch) rows.get(0).payload()));
        assertEquals(1, fx.ops.readOnlyDocs.size());
        assertEquals("String.class", fx.ops.readOnlyDocs.get(0).title());

        List<SearchEverywhere.Item> none = new ArrayList<>(List.of(rows.get(0)));
        fx.run(() -> fx.coordinator.libraryTypeItems(" ", r -> {
            none.clear();
            none.addAll(r);
        }));
        assertTrue(none.isEmpty(), "a blank query asks nothing");
    }

    // --- Clean Java Workspace ------------------------------------------------------

    @Test
    void cleanJavaWorkspaceNeedsAJavaFileAndSaysWhatHappened() throws Exception {
        EditorBuffer loose = FxTestSupport.callOnFx(EditorBuffer::new);
        FxTestSupport.runOnFx(() -> {
            fx.show(loose);
            fx.host.active = loose;
        });
        fx.run(() -> fx.coordinator.cleanJavaWorkspace());
        assertEquals(tr("status.lsp.unavailable"), fx.host.lastStatus());

        fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.cleanJavaWorkspace());
        assertTrue(fx.host.statuses.contains(tr("status.lsp.javaWorkspaceCleaning")));
        assertEquals(
                tr("status.lsp.javaWorkspaceKept"),
                fx.host.lastStatus(),
                "a session with no workspace of Editora's own keeps it");
    }

    // --- a server whose requests fail ----------------------------------------------

    @Test
    void aFailingRequestIsSaidOnceAndAServerThatKeepsFailingIsGivenUp() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);

        fx.run(() -> fx.coordinator.onRequestError("java", root, "textDocument/hover", "NPE in hover", true, false));
        assertEquals(
                tr(
                        "status.lsp.requestError",
                        tr("install.lang.java"),
                        LspCoordinator.methodLabel("textDocument/hover")),
                fx.host.lastStatus());
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.onRequestError("java", root, "textDocument/hover", "NPE in hover", false, false));
        assertTrue(fx.host.statuses.isEmpty(), "an unannounced repeat stays quiet");
        assertNull(FxTestSupport.callOnFx(() -> fx.coordinator.serverFailure("java")));

        fx.run(() -> fx.coordinator.onRequestError("java", root, "textDocument/hover", "NPE in hover", true, true));
        assertEquals("NPE in hover", FxTestSupport.callOnFx(() -> fx.coordinator.serverFailure("java")));
        assertTrue(
                fx.host.statuses.contains(tr("status.lsp.requestErrors", tr("install.lang.java"))),
                String.valueOf(fx.host.statuses));
        assertFalse(FxTestSupport.callOnFx(b::isLspActive), "its tabs are no longer served");
        assertEquals("unknownMethod", LspCoordinator.methodLabel("unknownMethod"));
    }

    @Test
    void aServerErrorMessageIsSaidAsAnError() throws Exception {
        fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.onServerStatus(
                "java", root, com.editora.lsp.LspManager.MESSAGE_ERROR, "Failed to load workspace"));
        assertEquals(
                tr("status.lsp.server", tr("install.lang.java"), "Failed to load workspace"),
                fx.host.lastError(),
                "kept as an error, not flashed by as a progress line (M16)");
    }

    @Test
    void restartingTheServersUnderADebugSessionAsksFirst() throws Exception {
        fx.open("A.java", SOURCE);
        Path file = root.resolve("A.java");
        int sessions = fx.fakes.size();
        Runnable lease = FxTestSupport.callOnFx(() -> fx.manager.retain(file)); // a Java debug session runs in it
        var asked = new java.util.ArrayList<String>();
        Confirm.answerWith(q -> {
            asked.add(q.message());
            return false;
        });
        try {
            fx.run(() -> fx.coordinator.restartServers());
            assertEquals(List.of(tr("dialog.lsp.restartDuringDebug.message")), asked);
            assertEquals(tr("status.lsp.restartKept"), fx.host.lastStatus(), "kept: the debug session goes on (M1)");
            assertTrue(FxTestSupport.callOnFx(() -> fx.manager.isManaged(file)));
            assertEquals(sessions, fx.fakes.size(), "no new server was started");
        } finally {
            Confirm.answerWith(null);
            lease.run();
        }
        asked.clear();
        fx.run(() -> fx.coordinator.restartServers());
        assertTrue(asked.isEmpty(), "no debug session: no question");
        assertEquals(tr("status.lsp.restarted"), fx.host.lastStatus());
    }

    @Test
    void restartingOneServerRestartsThatServerAloneAndForgetsWhyItWasGivenUp() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        Path file = root.resolve("A.java");
        int sessions = fx.fakes.size();
        fx.run(() -> fx.coordinator.restartServer("python")); // not running here: java is left alone
        assertEquals(sessions, fx.fakes.size(), "another server's restart does not touch this one");

        fx.run(() -> fx.coordinator.onRequestError("java", root, "textDocument/hover", "NPE in hover", true, true));
        assertFalse(FxTestSupport.callOnFx(b::isLspActive), "precondition: given up on");

        fx.run(() -> fx.coordinator.restartServer("java"));
        fx.quiesce();

        assertEquals(tr("status.lsp.serverRestarted", tr("install.lang.java")), fx.host.lastStatus());
        assertNull(FxTestSupport.callOnFx(() -> fx.coordinator.serverFailure("java")), "why it was given up is gone");
        assertTrue(FxTestSupport.callOnFx(() -> fx.manager.isManaged(file)), "its file reopens on a fresh server");
        assertEquals(sessions + 1, fx.fakes.size(), "one new process");
        assertEquals(List.of("java"), FxTestSupport.callOnFx(() -> fx.manager.runningServerIds()));
    }

    @Test
    void aServerGivenUpOnOneProjectKeepsServingAnother() throws Exception {
        Files.createDirectories(root.resolve("a"));
        Files.createDirectories(root.resolve("b"));
        Files.writeString(root.resolve("a/pom.xml"), "<project/>");
        Files.writeString(root.resolve("b/pom.xml"), "<project/>");
        EditorBuffer a = fx.open("a/A.java", "class A {}\n");
        EditorBuffer b = fx.open("b/B.java", "class B {}\n");
        Path rootA = FxTestSupport.callOnFx(() -> fx.manager.sessionRoot(root.resolve("a/A.java")));
        Path rootB = FxTestSupport.callOnFx(() -> fx.manager.sessionRoot(root.resolve("b/B.java")));
        assertNotEquals(rootA, rootB, "precondition: one java server per project");

        fx.run(() -> fx.coordinator.onRequestError("java", rootA, "textDocument/hover", "NPE in hover", true, true));
        fx.quiesce();

        assertFalse(FxTestSupport.callOnFx(a::isLspActive), "the failing project's tabs are no longer served");
        assertTrue(
                FxTestSupport.callOnFx(() -> fx.manager.isManaged(root.resolve("b/B.java"))),
                "the healthy project's server was not stopped with it (LSP/DAP review H3)");
        assertTrue(FxTestSupport.callOnFx(b::isLspActive));
    }

    // --- project-level problems after an import ------------------------------------

    @Test
    void anImportIsBuiltOnceSoProjectProblemsArriveAndAreSaid() throws Exception {
        fx.open("A.java", SOURCE);
        fx.server().rawRequests.clear();
        fx.run(() -> fx.coordinator.buildAfterImport());
        assertTrue(fx.server().rawRequests.isEmpty(), "a folder without a build file is not built (Debug compiles it)");
        Files.writeString(root.resolve("build.gradle"), "plugins { id 'java' }\n");
        fx.run(() -> fx.coordinator.buildAfterImport());
        assertTrue(
                fx.server().rawRequests.isEmpty(), "nor a Gradle build unasked: it would write bin/ (re-review CN3)");
        Files.delete(root.resolve("build.gradle"));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        fx.run(() -> fx.coordinator.onServerStatus("java", "ProjectStatus", "OK"));
        fx.run(() -> fx.coordinator.buildAfterImport()); // what the import timer runs
        fx.run(() -> fx.coordinator.buildAfterImport());
        assertEquals(
                List.of("java/buildWorkspace"),
                fx.server().rawRequests.stream()
                        .map(FakeLanguageServer.Raw::method)
                        .toList(),
                "one quiet build per root, however many projects report");

        var jdk = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "Build path specifies execution environment JavaSE-1.8.",
                null,
                "jdtls");
        publish(root, List.of(jdk));
        assertEquals(
                tr("status.lsp.projectProblem", root.getFileName().toString(), jdk.message()),
                fx.host.lastStatus(),
                "a problem of the project, not a file, is said; a warning not as an error (third review CT8)");
        assertTrue(
                FxTestSupport.callOnFx(() -> fx.coordinator.problems()).containsKey(fx.ops.canonicalize(root)),
                "and listed although no tab shows the folder");
        fx.host.errors.clear();
        publish(root, List.of(jdk));
        assertTrue(fx.host.errors.isEmpty(), "once");
    }

    // --- Lombok on request (Java review gap) ---------------------------------------------------------

    @Test
    void aProjectMissingLombokIsOfferedItOnceAndItsServerRestartsWithIt() throws Exception {
        fx.open("A.java", SOURCE);
        Path config = Files.createDirectories(root.resolve("config"));
        fx.ops.configManager = new ConfigManager(config);
        List<Path> asked = new ArrayList<>();
        fx.coordinator.lombokAsker = r -> {
            asked.add(r);
            return CompletableFuture.completedFuture(asked.size() == 1);
        };
        List<Path> installedInto = new CopyOnWriteArrayList<>();
        fx.coordinator.lombokInstaller = dir -> {
            installedInto.add(dir);
            return dir.resolve("lombok-1.18.48.jar");
        };
        int sessions = fx.fakes.size();

        fx.run(() -> fx.coordinator.offerLombok(root));
        OnFx.until(
                () -> fx.host.statuses.contains(tr("status.lombok.installed", "lombok-1.18.48.jar")),
                "the Lombok installed status");
        fx.quiesce();
        assertEquals(List.of(root), asked);
        assertEquals(List.of(config.resolve("plugins/lsp/lombok")), installedInto, "into Editora's own folder");
        assertTrue(fx.fakes.size() > sessions, "the Java server restarted to pick it up");

        fx.run(() -> fx.coordinator.offerLombok(root));
        assertEquals(1, asked.size(), "once per root");
    }

    @Test
    void aDeclinedOrFailedLombokDownloadChangesNothingOrSaysWhy() throws Exception {
        fx.open("A.java", SOURCE);
        fx.ops.configManager = new ConfigManager(Files.createDirectories(root.resolve("c")));
        fx.coordinator.lombokAsker = r -> CompletableFuture.completedFuture(true);
        fx.coordinator.lombokInstaller = dir -> {
            throw new IOException("offline");
        };
        fx.run(() -> fx.coordinator.offerLombok(root.resolve("p")));
        OnFx.until(() -> !fx.host.errors.isEmpty(), "the Lombok failure said");
        fx.settle();
        assertEquals(tr("status.lombok.failed", "offline"), fx.host.lastError());
    }

    // --- Java actions on save -------------------------------------------------------------------------

    private static final String UNTIDY =
            "import java.util.List;\nimport java.util.Map;\n\nclass A {\n  List<String> l;\n}\n";

    @Test
    void organizeImportsAndFormatOnSaveTidyTheFileAndSaveItOnceMore() throws Exception {
        EditorBuffer b = fx.open("A.java", UNTIDY);
        fx.ops.saves = true;
        fx.ops.savedHook = saved -> fx.coordinator.afterUserSave(saved); // as the app's save does
        fx.host.settings.setJavaOrganizeImportsOnSave(true);
        fx.host.settings.setJavaFormatOnSave(true);
        String uri = b.getPath().toUri().toString();
        fx.server().rawHandler = raw -> "java/organizeImports".equals(raw.method())
                ? JsonParser.parseString("{\"changes\":{\"" + uri + "\":[{\"range\":{\"start\":"
                        + "{\"line\":1,\"character\":0},\"end\":{\"line\":2,\"character\":0}},\"newText\":\"\"}]}}")
                : null;
        fx.server().formattingResponse =
                List.of(new TextEdit(new Range(new Position(3, 0), new Position(3, 2)), "    "));

        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();

        assertEquals(
                "import java.util.List;\n\nclass A {\n    List<String> l;\n}\n", FxTestSupport.callOnFx(b::getContent));
        assertEquals(List.of(b), fx.ops.saved, "saved again with the changes");
        assertTrue(FakeLanguageServer.last(fx.server().rawRequests).method().equals("java/organizeImports"));

        assertEquals(1, fx.ops.saved.size(), "the save it made reaches the hook again: no new round");

        // One Undo gives back what the user saved, not "organized but not formatted".
        FxTestSupport.runOnFx(() -> b.getArea().getUndoManager().undo());
        assertEquals(UNTIDY, FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> b.getArea().getUndoManager().redo());
        assertEquals(
                "import java.util.List;\n\nclass A {\n    List<String> l;\n}\n", FxTestSupport.callOnFx(b::getContent));
    }

    /**
     * Typing while the actions on save wait for the server is the user's own: it is neither folded into the actions'
     * undo step nor saved unasked. The format was dropped, but the user's two steps were undone, redone as one and
     * written to disk (core editor review 2026-11-29, finding 3).
     */
    @Test
    void typingDuringTheActionsOnSaveIsNeitherFoldedNorSaved() throws Exception {
        EditorBuffer b = fx.open("A.java", UNTIDY);
        fx.ops.saves = true;
        fx.host.settings.setJavaFormatOnSave(true);
        fx.server().formattingResponse =
                List.of(new TextEdit(new Range(new Position(4, 0), new Position(4, 2)), "    "));
        fx.server().beforeFormattingReply = () -> {
            try {
                FxTestSupport.runOnFx(() -> {
                    var area = b.getArea();
                    area.getUndoManager().preventMerge();
                    area.appendText("// one");
                    area.getUndoManager().preventMerge();
                    area.appendText(" two");
                    area.getUndoManager().preventMerge();
                });
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        };

        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();
        fx.server().beforeFormattingReply = null;

        assertEquals(UNTIDY + "// one two", FxTestSupport.callOnFx(b::getContent), "the stale format is dropped");
        assertTrue(fx.ops.saved.isEmpty(), "what the user typed meanwhile is not saved for them");
        FxTestSupport.runOnFx(() -> b.getArea().getUndoManager().undo());
        assertEquals(UNTIDY + "// one", FxTestSupport.callOnFx(b::getContent), "their two steps are still two");
    }

    @Test
    void actionsOnSaveAreOffByDefaultAndAnUnchangedFileIsNotSavedAgain() throws Exception {
        EditorBuffer b = fx.open("A.java", UNTIDY);
        fx.ops.saves = true;
        fx.run(() -> fx.coordinator.afterUserSave(b));
        assertTrue(fx.server().rawRequests.isEmpty() && fx.server().formattings.isEmpty(), "off: nothing asked");

        fx.host.settings.setJavaFormatOnSave(true);
        fx.server().formattingResponse = List.of();
        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();
        assertEquals(1, fx.server().formattings.size(), "format only: no Organize Imports");
        assertTrue(fx.ops.saved.isEmpty(), "nothing changed: no second save");
    }

    /**
     * While an import question is open no on-save action runs: a format on save changed the file under the question
     * and its answer was dropped though the user typed nothing.
     */
    @Test
    void noActionOnSaveRunsWhileAnImportQuestionIsOpen() throws Exception {
        EditorBuffer b = fx.open("A.java", UNTIDY);
        fx.ops.saves = true;
        fx.host.settings.setJavaFormatOnSave(true);
        fx.host.settings.setJavaCleanupOnSave(true);
        fx.server().formattingResponse = List.of();
        var question = LspTestHooks.openQuestion(fx.manager, b.getPath());
        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();
        assertTrue(fx.server().formattings.isEmpty() && fx.server().rawRequests.isEmpty(), "nothing while it is open");

        question.complete(null);
        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();
        assertEquals(1, fx.server().formattings.size(), "answered: the next save formats");
    }

    // --- Java clean-ups ------------------------------------------------------------------------------

    private static final String OVERRIDES =
            "class A {\n    public String toString() {\n        return \"a\";\n    }\n}\n";

    private Object addOverride(EditorBuffer b) {
        return JsonParser.parseString("{\"changes\":{\"" + b.getPath().toUri() + "\":[{\"range\":{"
                + "\"start\":{\"line\":1,\"character\":0},\"end\":{\"line\":1,\"character\":0}},"
                + "\"newText\":\"    @Override\\n\"}]}}");
    }

    @Test
    void cleanUpOnSaveRunsTheChosenCleanUpsAndSavesAgain() throws Exception {
        EditorBuffer b = fx.open("A.java", OVERRIDES);
        fx.ops.saves = true;
        fx.host.settings.setJavaCleanupOnSave(true);
        // What applySupport hands the manager; applySupport itself may restart the server mid-test.
        fx.run(() -> fx.manager.setJavaCleanups(fx.host.settings.getJavaCleanups()));
        fx.server().rawHandler = raw -> "java/cleanup".equals(raw.method()) ? addOverride(b) : null;

        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();

        assertTrue(FxTestSupport.callOnFx(b::getContent).contains("    @Override\n    public String toString()"));
        assertEquals(List.of(b), fx.ops.saved);
        assertEquals(
                List.of("java/cleanup"),
                fx.server().rawRequests.stream()
                        .map(FakeLanguageServer.Raw::method)
                        .toList(),
                "clean-up only: no Organize Imports, no Format");
    }

    @Test
    void cleanUpFileSaysWhatItDid() throws Exception {
        EditorBuffer b = fx.open("A.java", OVERRIDES);
        fx.host.settings.setJavaCleanups(List.of());
        fx.run(() -> fx.coordinator.cleanUpFile());
        assertEquals(tr("status.lsp.cleanupNoneChosen"), fx.host.lastStatus());

        fx.host.settings.setJavaCleanups(List.of("addOverride"));
        fx.run(() -> fx.manager.setJavaCleanups(fx.host.settings.getJavaCleanups()));
        fx.server().rawHandler = raw -> null;
        fx.run(() -> fx.coordinator.cleanUpFile());
        fx.settle();
        assertEquals(tr("status.lsp.cleanupNothing"), fx.host.lastStatus());

        fx.server().rawHandler = raw -> "java/cleanup".equals(raw.method()) ? addOverride(b) : null;
        fx.run(() -> fx.coordinator.cleanUpFile());
        fx.settle();
        assertEquals(tr("status.lsp.cleanedUp"), fx.host.lastStatus());
        assertTrue(FxTestSupport.callOnFx(b::getContent).contains("@Override"));
    }

    // --- a Java server shared with another window (C12) ----------------------------------------------

    @Test
    void anotherWindowRestartingTheSharedJavaServerReopensThisWindowsFileQuietly() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        Path file = b.getPath();
        LspManager other = new LspManager((f, d) -> {}, (t, m) -> {});
        try {
            LspTestHooks.useFakeSessions(other);
            other.configure(true, Map.of("java", "jdtls"));
            LspTestHooks.shareServers(fx.manager, other);
            other.openDocument(file, LspTestHooks.sessionRoot(fx.manager, file), "java", SOURCE);
            FakeLanguageServer first = fx.server();
            assertEquals(1, first.opened.size(), "the other window's open of the same file is not a second open");

            fx.host.statuses.clear();
            fx.run(other::restartAll);
            fx.settle();

            assertTrue(fx.manager.isManaged(file), "reopened on the new server");
            assertTrue(fx.server() != first, "a new server");
            assertFalse(
                    fx.host.statuses.contains(tr("status.lsp.crashed", "Java")),
                    "no crash notice for another window's restart: " + fx.host.statuses);
        } finally {
            other.shutdownAll();
        }
    }

    // --- Smart Type completion ----------------------------------------------------------------------

    private static CompletionItem typed(String label, String type, int relevance) {
        var item = new CompletionItem(label);
        item.setKind(CompletionItemKind.Field);
        var details = new CompletionItemLabelDetails();
        details.setDescription(type);
        item.setLabelDetails(details);
        item.setSortText(String.valueOf(999_999_999L - relevance * 16L - 5));
        return item;
    }

    private void serverOffers(CompletionItem... items) {
        fx.server().completionFuture = CompletableFuture.completedFuture(Either.forLeft(List.of(items)));
    }

    /** Waits for the completion request to reach the server, which takes a worker hop. */
    private void awaitCompletions(int count) throws Exception {
        Await.until(() -> fx.server().completions.size() >= count, count + " completion requests at the server");
        fx.settle();
        assertEquals(count, fx.server().completions.size(), "the list was asked for");
    }

    /** Waits for the status a completion's render sets from the worker it filters on. */
    private void awaitStatus(String expected) throws Exception {
        OnFx.until(() -> expected.equals(fx.host.lastStatus()), "the status " + expected);
        assertEquals(expected, fx.host.lastStatus());
    }

    @Test
    void smartTypeCompletionFiltersToTheDeclaredType() throws Exception {
        fx.capabilities.setCompletionProvider(new CompletionOptions());
        EditorBuffer b = fx.open("A.java", "class A {\n    void f() {\n        String s = \n    }\n}\n");
        FxTestSupport.runOnFx(() -> fx.coordinator.wireBuffer(b)); // the completion source, as addBuffer does
        fx.caret(b, 2, 19);
        serverOffers(typed("name", "String", 82), typed("names", "List<String>", 52));
        int before = fx.server().completions.size();
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        assertEquals(tr("status.lsp.smartType", "String"), fx.host.lastStatus());
        awaitCompletions(before + 1);

        serverOffers(typed("names", "List<String>", 52));
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        awaitStatus(tr("status.lsp.smartTypeNone", "String"));
    }

    @Test
    void smartTypeCompletionAsksSignatureHelpForAnArgument() throws Exception {
        EditorBuffer b = fx.open("A.java", "class A {\n    void f() {\n        take(\n    }\n}\n");
        fx.caret(b, 2, 13);
        var signature = new SignatureInformation("take(int n) : void");
        signature.setParameters(List.of(new ParameterInformation("int n")));
        var help = new SignatureHelp(List.of(signature), 0, 0);
        fx.server().signatureHelpResponse = help;
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        assertEquals(tr("status.lsp.smartType", "int"), fx.host.lastStatus());

        fx.server().signatureHelpResponse = null;
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        assertEquals(tr("status.lsp.smartTypeUnknown"), fx.host.lastStatus(), "no signature: the whole list");
    }

    @Test
    void smartTypeCompletionWithNothingExpectedOpensTheWholeList() throws Exception {
        fx.capabilities.setCompletionProvider(new CompletionOptions());
        EditorBuffer b = fx.open("A.java", "class A {\n    void f() {\n        \n    }\n}\n");
        FxTestSupport.runOnFx(() -> fx.coordinator.wireBuffer(b)); // the completion source, as addBuffer does
        fx.caret(b, 2, 8);
        int before = fx.server().completions.size();
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        assertEquals(tr("status.lsp.smartTypeUnknown"), fx.host.lastStatus());
        awaitCompletions(before + 1);

        EditorBuffer plain = FxTestSupport.callOnFx(EditorBuffer::new);
        FxTestSupport.runOnFx(() -> {
            fx.show(plain);
            fx.host.active = plain;
        });
        fx.run(() -> fx.coordinator.smartTypeCompletion());
        assertEquals(tr("status.lsp.smartTypeJavaOnly"), fx.host.lastStatus());
    }

    // --- a failed import says why -----------------------------------------------

    private void awaitError(String expected) throws Exception {
        // a failure without a project diagnostic is said after up to six seconds: one naming its folder may come
        OnFx.until(() -> expected.equals(fx.host.lastError()), "the error " + expected);
        assertEquals(expected, fx.host.lastError());
    }

    @Test
    void aFailedImportSaysWhyAndIsNotThenCalledReady() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(
                fx.manager,
                b.getPath(),
                "Oct 25, 2026, 11:02:14 AM Could not find method thisIsNotAConfiguration() for arguments [x:y:1]\n\tat …");
        fx.run(() -> fx.coordinator.onServerStatus("java", "ProjectStatus", "WARNING"));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                "jdtls",
                "Could not find method thisIsNotAConfiguration() for arguments [x:y:1]"));
        assertFalse(fx.host.lastError().contains("(WARNING)"), "jdtls's raw word is not shown");

        fx.run(() -> fx.coordinator.onServerStatus("java", "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls")); // said, not counted as a second error (CP3)
    }

    /**
     * A pom.xml that does not parse when jdtls first imports it: m2e skips it with a ProjectStatus of OK, and a source
     * file is "a non-project file". The import failed; not "Loaded and ready".
     */
    @Test
    void aSourceFileOutsideTheProjectMeansTheImportFailed() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project><brokenTag></project>");
        Files.createDirectories(root.resolve("src/main/java/demo"));
        EditorBuffer b = fx.open("src/main/java/demo/A.java", "package demo;\n\nclass A {}\n");
        String why = "A.java is a non-project file, only syntax errors are reported";
        var warning = new LspDiagnostic(0, 0, 0, 1, LspDiagnostic.Severity.WARNING, why, null, "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls"));
        // the build file and its parse error, not the Java file jdtls names
        String said = fx.host.lastError();
        assertTrue(
                said.startsWith(tr("status.lsp.importProblemWhy", "jdtls", "").replaceFirst(":.*", "")), said);
        // its line and column through the catalog, not English glued on
        assertTrue(
                said.contains(
                        tr("status.lsp.pomUnreadableAt", "pom.xml", "", 1, 99).replaceFirst("99.*", "")),
                said);
    }

    /**
     * Regression: completion named a JavaFX method's parameters {@code arg0} because no
     * library sources were downloaded. A Maven project's first healthy import offers them once; Download Sources turns
     * the download on.
     */
    @Test
    void aMavenProjectsFirstImportOffersLibrarySourcesOnce() throws Exception {
        Files.writeString(
                root.resolve("pom.xml"),
                "<project><modelVersion>4.0.0</modelVersion><groupId>demo</groupId><artifactId>a</artifactId><version>1</version></project>");
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.ready", "jdtls"));
        fx.settle();
        assertEquals(
                tr("lsp.sourcesOffer.notice"),
                FxTestSupport.callOnFx(b::fileNoticeText),
                "statuses " + fx.host.statuses + " error " + fx.host.lastError());
        assertTrue(fx.host.settings.isJavaSourcesOffered(), "offered once");

        FxTestSupport.runOnFx(() -> b.fireFileNoticeForTest(false));
        assertTrue(fx.host.settings.isJavaDownloadSources(), "Download Sources turns the download on");
        assertNull(FxTestSupport.callOnFx(b::fileNoticeText));

        FxTestSupport.runOnFx(b::hideFileNotice);
        fx.host.settings.setJavaDownloadSources(false);
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        fx.settle();
        assertNull(FxTestSupport.callOnFx(b::fileNoticeText), "never offered twice");
    }

    /**
     * Regression: before the folder is trusted jdtls runs without its build, so every
     * file is "a non-project file". That is what the Trust Folder notice says, not an import failure: no error.
     */
    @Test
    void aNonProjectFileWhileTheBuildWaitsForTrustIsNoImportFailure() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project><modelVersion>4.0.0</modelVersion></project>");
        Files.createDirectories(root.resolve("src/main/java/demo"));
        EditorBuffer b = fx.open("src/main/java/demo/A.java", "package demo;\n\nclass A {}\n");
        LspTestHooks.startedUntrusted(fx.manager, b.getPath(), true);
        var warning = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "A.java is a non-project file, only syntax errors are reported",
                null,
                "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        // The ready line, and whatever the non-project look says after it. The looks the ready line starts (the build
        // folder, the pom-packaging modules) run in place here (OffFxInPlace), so they have all answered when fx.run
        // returns: an import error, if one were said, is there now. A bounded wait for one passed when it came late.
        String ready = tr("status.lsp.readyWithoutBuild", "jdtls"); // not "Loaded and ready": syntax only
        String notImported = tr("status.lsp.readyNotImported", "jdtls");
        OnFx.until(
                () -> ready.equals(fx.host.lastStatus()) || notImported.equals(fx.host.lastStatus()), "the ready line");
        fx.settle();
        String said = fx.host.lastError();
        String failed = tr("status.lsp.importProblemWhy", "jdtls", "").replaceFirst(":.*", "");
        assertTrue(said == null || !said.startsWith(failed), "no import failure before trust: " + said);
        assertEquals(ready, fx.host.lastStatus(), "running without the build, not \"did not import\" or \"ready\"");
    }

    /**
     * A window that joins after a failed import gets the project's diagnostic before the import's line, both replayed:
     * the failure is one error, not two.
     */
    @Test
    void aWindowJoiningAfterAFailedImportCountsOneError() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(
                fx.manager, b.getPath(), "Could not fetch model of type 'Map' using connection to Gradle");
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed with an exception.\nBuild file 'build.gradle' line: 3\n"
                        + "Could not find method thisIsNotAConfiguration() for arguments [x]",
                null,
                "jdtls");
        publish(root, List.of(cause)); // replayed first
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                "jdtls",
                "Could not find method thisIsNotAConfiguration() for arguments [x]"));
        assertEquals(1, fx.host.errors.size(), fx.host.errors.toString());
    }

    /**
     * A reactor whose module's pom.xml does not parse: jdtls imports the others and says nothing of it, so the module's
     * failure is said, naming its pom.
     */
    @Test
    void aModulePomThatDoesNotParseIsAFailedImport() throws Exception {
        Files.writeString(
                root.resolve("pom.xml"),
                "<project><modules><module>core</module><module>app</module></modules></project>");
        Files.createDirectories(root.resolve("core"));
        Files.writeString(root.resolve("core/pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("app/src/main/java"));
        Files.writeString(root.resolve("app/pom.xml"), "<project>\n<brokenTag>\n</project>\n");
        EditorBuffer app = fx.open("app/src/main/java/App.java", "class App {}\n");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        // the module that failed is named, not the whole project
        awaitStatus(tr("status.lsp.readyNotImported", tr("status.lsp.serverInFolder", "jdtls", "app")));
        String said = fx.host.lastError();
        assertTrue(
                said != null
                        && said.contains(tr("status.lsp.pomUnreadableAt", "app/pom.xml", "", 3, 99)
                                .replaceFirst("99.*", "")),
                said);
        assertEquals(
                tr("editor.problemCounter.notImported"),
                FxTestSupport.callOnFx(() -> FxTestSupport.field(app.problemCounter(), "note")));
    }

    /**
     * A loose file opened first makes jdtls put the project's files in an invisible project: "not on the classpath of
     * project project_…" is a failed import too.
     */
    @Test
    void anInvisibleProjectsFileMeansTheImportFailed() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("src/main/java/demo"));
        EditorBuffer b = fx.open("src/main/java/demo/A.java", "package demo;\n\nclass A {}\n");
        String why = "A.java is not on the classpath of project project_d15135a6, only syntax errors are reported";
        var warning = new LspDiagnostic(0, 0, 0, 1, LspDiagnostic.Severity.WARNING, why, null, "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", why.replaceFirst("[.\\s]+$", "")));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls"));
    }

    /**
     * jdtls logs an Error for every workspace build that finds a compile error; an import that succeeded after it
     * forgets it, so a later build problem is "the build has problems", not a failed import.
     */
    @Test
    void anErrorLoggedBeforeAGoodImportIsNoImportFailure() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(fx.manager, b.getPath(), "Some earlier error");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "OK"));
        LspTestHooks.logError(fx.manager, b.getPath(), "Error occured while building workspace. Details:");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyWithProblems", "jdtls"));
        assertEquals(null, fx.host.lastError());
    }

    /**
     * Two builds side by side under a project folder with no build file of its own: a failed Gradle import is that
     * build's, and the Maven build's files stay checked.
     */
    @Test
    void aFailedBuildBesideAnotherIsItsFoldersOwn() throws Exception {
        // the root has no build file of its own; its server imports a Gradle build in gb/, whose import fails
        Files.createDirectories(root.resolve("gb"));
        EditorBuffer beside = fx.open("A.java", SOURCE);
        LspTestHooks.logError(fx.manager, beside.getPath(), "Could not fetch model of type 'Map'");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed.\nCould not find method thisIsNotAConfiguration()",
                null,
                "jdtls");
        publish(root.resolve("gb"), List.of(cause));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                tr("status.lsp.serverInFolder", "jdtls", "gb"),
                "Could not find method thisIsNotAConfiguration()"));
        Set<String> failed = FxTestSupport.field(fx.coordinator, "importFailed");
        assertTrue(
                FxTestSupport.callOnFx(() -> failed.stream().anyMatch(k -> k.endsWith(File.separator + "gb"))),
                "gb's build failed");
        Object besideNote = FxTestSupport.callOnFx(() -> FxTestSupport.field(beside.problemCounter(), "note"));
        assertEquals(null, besideNote, "the file beside it is checked");
    }

    /**
     * A failed Gradle build in tools/ under a Maven root whose own pom parses is tools/'s: the root's files stay
     * checked.
     */
    @Test
    void aFailedBuildUnderARootWithItsOwnBuildIsItsFoldersOwn() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("tools"));
        EditorBuffer main = fx.open("A.java", SOURCE);
        LspTestHooks.logError(fx.manager, main.getPath(), "Could not fetch model of type 'Map'");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed.\nCould not find method nope()",
                null,
                "jdtls");
        publish(root.resolve("tools"), List.of(cause));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                tr("status.lsp.serverInFolder", "jdtls", "tools"),
                "Could not find method nope()"));
        Object note = FxTestSupport.callOnFx(() -> FxTestSupport.field(main.problemCounter(), "note"));
        assertEquals(null, note, "the root's files stay checked");
    }

    /**
     * An import that threw before jdtls said it was ready (a dependency without an artifactId) is a failed import, its
     * files not checked: it read "Loaded and ready".
     */
    @Test
    void anImportThatThrewBeforeReadyIsAFailedImport() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("src/main/java"));
        EditorBuffer b = fx.open("src/main/java/Main.java", "class Main {}\n");
        LspTestHooks.statusError(fx.manager, b.getPath(), "artifactId can neither be null, empty nor blank");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls"));
        assertEquals(
                tr("status.lsp.importProblemWhy", "jdtls", "artifactId can neither be null, empty nor blank"),
                fx.host.lastError());
        assertEquals(
                tr("editor.problemCounter.notImported"),
                FxTestSupport.callOnFx(() -> FxTestSupport.field(b.problemCounter(), "note")));
    }

    /**
     * A file of a source folder that jdtls says is not on its own project's classpath (a pom with a dependency without
     * a version keeps a project without source folders): a failed import, named by the pom's error (thirteenth CK2).
     */
    @Test
    void aSourceFileOffItsOwnProjectsClasspathIsAFailedImport() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("src/main/java"));
        EditorBuffer b = fx.open("src/main/java/Main.java", "class Main {}\n");
        var pom = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "Project build error: 'dependencies.dependency.version' for g:a:jar is missing.",
                null,
                "jdtls");
        var warning = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "Main.java is not on the classpath of project shelf-debug-demo, only syntax errors are reported",
                null,
                "jdtls");
        publish(root.resolve("pom.xml"), List.of(pom));
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                "jdtls",
                "Project build error: 'dependencies.dependency.version' for g:a:jar is missing"));
    }

    /**
     * A healthy project whose nested sample's file jdtls keeps off the classpath is "Loaded and ready", its files
     * checked: no pom says a model error (fourteenth check CJ1).
     */
    @Test
    void aHealthyProjectsFileOffItsClasspathIsNoFailedImport() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("samples/demo/src/main/java"));
        Files.writeString(root.resolve("samples/demo/pom.xml"), "<project/>");
        EditorBuffer b = fx.open("samples/demo/src/main/java/Sample.java", "class Sample {}\n");
        var warning = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "Sample.java is not on the classpath of project root, only syntax errors are reported",
                null,
                "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.ready", "jdtls"));
        assertEquals(null, fx.host.lastError());
    }

    /**
     * A pom whose parent Maven cannot resolve leaves its files with no diagnostics at all: the "Project build error" on
     * the pom makes it a failed import, its module named (fourteenth check CJ2, CJ5).
     */
    @Test
    void anUnresolvableParentIsAFailedImport() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project><modules><module>app</module></modules></project>");
        Files.createDirectories(root.resolve("app/src/main/java"));
        Files.writeString(root.resolve("app/pom.xml"), "<project/>");
        EditorBuffer app = fx.open("app/src/main/java/App.java", "class App {}\n");
        var parent = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "Project build error: Non-resolvable parent POM for demo:app:1.1",
                null,
                "jdtls");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        publish(root.resolve("app/pom.xml"), List.of(parent)); // after ready
        awaitError(tr(
                "status.lsp.importProblemWhy",
                tr("status.lsp.serverInFolder", "jdtls", "app"),
                "Project build error: Non-resolvable parent POM for demo:app:1.1"));
        assertEquals(
                tr("editor.problemCounter.notImported"),
                FxTestSupport.callOnFx(() -> FxTestSupport.field(app.problemCounter(), "note")));
    }

    /**
     * The fixed pom of an import whose model failed, saved, cleans the project's workspace: a plain restart reused the
     * project jdtls had stored without a Java nature, and the import still failed (fourteenth check CJ7).
     */
    @Test
    void aFixedModelErrorCleansTheWorkspace() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("src/main/java"));
        EditorBuffer b = fx.open("src/main/java/Main.java", "class Main {}\n");
        var model = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "Project build error: 'dependencies.dependency.version' for g:a:jar is missing.",
                null,
                "jdtls");
        publish(root.resolve("pom.xml"), List.of(model));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls"));
        EditorBuffer pom = FxTestSupport.callOnFx(() -> {
            EditorBuffer p = new EditorBuffer();
            p.setPath(root.resolve("pom.xml"));
            p.setContent("<project/>");
            return p;
        });
        FxTestSupport.runOnFx(() -> fx.host.active = b); // the server's file, as a pom tab reaches it
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.notifyDocumentSaved(pom, pom.getContent()));
        assertTrue(fx.host.statuses.contains(tr("status.lsp.javaWorkspaceCleaning")), fx.host.statuses.toString());
    }

    /**
     * A pom whose model failed, fixed outside Editora (a git pull), re-imports with a cleaned workspace as a save does:
     * jdtls's update in place ended at "Loaded and ready" with false errors (fourteenth check CJ8).
     */
    @Test
    void aModelErrorFixedOutsideEditoraCleansTheWorkspace() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Files.createDirectories(root.resolve("src/main/java"));
        EditorBuffer b = fx.open("src/main/java/Main.java", "class Main {}\n");
        var model = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "Project build error: 'dependencies.dependency.version' for g:a:jar is missing.",
                null,
                "jdtls");
        publish(root.resolve("pom.xml"), List.of(model));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyNotImported", "jdtls"));
        FxTestSupport.runOnFx(() -> fx.host.active = b);
        fx.host.statuses.clear();
        // The fix lands on disk; the server root's own watcher reports it (the panel's copy of the event is not sent
        // again for a file that watcher covers, Bash review B16).
        Files.writeString(root.resolve("pom.xml"), "<project><!-- fixed --></project>");
        fx.run(() -> fx.coordinator.watchedFilesReloaded(List.of(root.resolve("pom.xml"))));
        // the watcher coalesces, then the batch reaches the FX thread
        OnFx.until(
                () -> fx.host.statuses.contains(tr("status.lsp.javaWorkspaceCleaning")),
                "the workspace-cleaning status");
        assertTrue(fx.host.statuses.contains(tr("status.lsp.javaWorkspaceCleaning")), fx.host.statuses.toString());
    }

    /** A source file of a pom-packaging module is never compiled, and says so (fourteenth check CJ3). */
    @Test
    void aPomPackagingModulesSourceIsNotChecked() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project><packaging>pom</packaging></project>");
        Files.createDirectories(root.resolve("src/main/java"));
        EditorBuffer b = fx.open("src/main/java/Main.java", "class Main {}\n");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", tr("status.lsp.pomPackaging", "pom.xml")));
        assertEquals(
                tr("editor.problemCounter.notImported"),
                FxTestSupport.callOnFx(() -> FxTestSupport.field(b.problemCounter(), "note")));
    }

    /** A Gradle dependency it cannot fetch is a build with problems, its files checked (fourteenth check CJ4). */
    @Test
    void anUnresolvedGradleDependencyIsBuildProblems() throws Exception {
        Files.writeString(root.resolve("build.gradle"), "plugins { id 'java' }\n");
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(fx.manager, b.getPath(), "Unresolved dependency: com.example:does-not-exist:1.0");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyWithProblems", "jdtls"));
        assertEquals(null, fx.host.lastError());
    }

    /**
     * Beside another build under a root with no build file, a pom.xml that does not parse makes its files non-project
     * files: that build's import failed, named by its pom.
     */
    @Test
    void aBrokenPomBesideAnotherBuildIsAFailedImport() throws Exception {
        Files.createDirectories(root.resolve("shelf/src/main/java"));
        Files.writeString(root.resolve("shelf/pom.xml"), "<project>\n<brokenTag>\n</project>\n");
        Files.createDirectories(root.resolve("gradle2"));
        Files.writeString(root.resolve("gradle2/build.gradle"), "plugins { id 'java' }\n");
        asProject(); // opened as the project: the server's root has no build file of its own
        EditorBuffer b = fx.open("shelf/src/main/java/Main.java", "class Main {}\n");
        assertEquals(root, FxTestSupport.callOnFx(() -> fx.manager.javaSessionRoot(b.getPath())), "precondition");
        var warning = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "Main.java is a non-project file, only syntax errors are reported",
                null,
                "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        OnFx.until(() -> fx.host.lastError() != null, "the unreadable pom said");
        fx.settle();
        String said = fx.host.lastError();
        assertTrue(
                said != null
                        && said.contains(tr("status.lsp.pomUnreadableAt", "shelf/pom.xml", "", 3, 99)
                                .replaceFirst("99.*", "")),
                said);
        assertEquals(
                tr("editor.problemCounter.notImported"),
                FxTestSupport.callOnFx(() -> FxTestSupport.field(b.problemCounter(), "note")));
    }

    /**
     * jdtls logs a Java Model Exception for each request on a file outside the source folders: no import failure, so
     * a later pom break is "the build has problems".
     */
    @Test
    void aJavaModelExceptionIsNoImportFailure() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "OK"));
        LspTestHooks.logError(
                fx.manager,
                b.getPath(),
                "Java Model Exception: Java Model Status [scripts [in shelf-debug-demo] does not exist]");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyWithProblems", "jdtls"));
        assertEquals(null, fx.host.lastError());
    }

    /**
     * Inside the project the Project panel watches only expanded folders: a module's pom.xml changed in a collapsed
     * one still reaches jdtls, from a build-file watcher of the server root.
     */
    @Test
    void aModulesBuildFileChangeReachesTheServer() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path app = Files.createDirectories(root.resolve("app"));
        Files.writeString(app.resolve("pom.xml"), "<project/>");
        asProject(); // inside the project: the Project panel's watcher, not the server's, covers the tree
        fx.open("A.java", SOURCE);
        Path pom = app.resolve("pom.xml");
        String uri = pom.toUri().toString();
        // The server root's watcher registers its folders as it starts, on a thread of its own: once it watches app/,
        // a change there is queued for it. Rewriting each second until heard raced that start and a polling watcher.
        Await.until(() -> fx.manager.reportsChangesTo(pom), "the server root's watcher to watch app/");
        Files.writeString(pom, "<project><!-- changed --></project>");
        // A minute ahead: a polling watcher (no inotify left on a busy machine) compares times, which can be coarse.
        Files.setLastModifiedTime(pom, FileTime.fromMillis(System.currentTimeMillis() + 60_000));
        OnFx.until(
                () -> List.copyOf(fx.server().watchedFiles).stream()
                        .flatMap(p -> p.getChanges().stream())
                        .anyMatch(e -> e.getUri().equals(uri)),
                "app/pom.xml's change to be sent");
    }

    /**
     * Makes {@code root} this window's project, as already applied: a project learnt later re-detects the server
     * commands, which finds no jdtls on a machine without one, and no file would open on the fake server.
     */
    private void asProject() throws Exception {
        fx.ops.projectRoot = root;
        FxTestSupport.runOnFx(() -> {
            try {
                Field applied = LspCoordinator.class.getDeclaredField("appliedProjectRoot");
                applied.setAccessible(true);
                applied.set(fx.coordinator, root);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** A Java file in no source folder of the project is a non-project file by rights: ready (CO2). */
    @Test
    void aLooseFileOutsideTheSourceFoldersIsNoFailedImport() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        EditorBuffer b = fx.open("Scratch.java", "class Scratch {}\n");
        var warning = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.WARNING,
                "Scratch.java is a non-project file, only syntax errors are reported",
                null,
                "jdtls");
        publish(b.getPath(), List.of(warning));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.ready", "jdtls"));
        assertEquals(null, fx.host.lastError());
    }

    /**
     * A failed import is said in the project's own words when jdtls put an error on the project, belongs to that
     * project's folder only, and an OK import of that folder clears it.
     */
    @Test
    void aFailedImportIsTheFoldersOwnAndSaysTheProjectsReason() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(
                fx.manager, b.getPath(), "Could not fetch model of type 'Map' using connection to Gradle");
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed with an exception.\nBuild file 'build.gradle' line: 3\n"
                        + "Could not find method thisIsNotAConfiguration() for arguments [x]",
                null,
                "jdtls");
        publish(root, List.of(cause));
        Path other = Files.createDirectories(root.resolve("other-project"));
        Path otherFile = Files.writeString(other.resolve("B.java"), "class B {}");
        fx.run(() -> fx.manager.openDocument(otherFile, other, "java", "class B {}")); // a live server there
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                "jdtls",
                "Could not find method thisIsNotAConfiguration() for arguments [x]"));

        fx.run(() -> fx.coordinator.onServerStatus("java", other, "ServiceReady", "ServiceReady"));
        // another folder's import is not this one's failure, and with two folders each is named
        awaitStatus(tr("status.lsp.ready", tr("status.lsp.serverInFolder", "jdtls", "other-project")));
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr(
                "status.lsp.readyNotImported",
                tr("status.lsp.serverInFolder", "jdtls", root.getFileName().toString())));

        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "OK"));
        fx.run(() -> fx.coordinator.reloadProject());
        assertFalse(
                tr("status.lsp.projectReimporting").equals(fx.host.lastStatus()),
                "it imported since: the failure no longer stands, so Reload is a plain reload");
    }

    /**
     * One failed import is one error, in the project's own words: jdtls's WARNING comes a moment before the project's
     * error with the real cause, and the outer exception, the project's echo and the ready line each counted (ninth
     * review CP3).
     */
    @Test
    void aFailedImportIsOneErrorWithItsRealCause() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(
                fx.manager, b.getPath(), "Could not fetch model of type 'Map' using connection to Gradle");
        fx.host.errors.clear();
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed with an exception.\nBuild file 'build.gradle' line: 3\n"
                        + "Could not find method thisIsNotAConfiguration() for arguments [x]",
                null,
                "jdtls");
        publish(root, List.of(cause));
        awaitError(tr(
                "status.lsp.importProblemWhy",
                "jdtls",
                "Could not find method thisIsNotAConfiguration() for arguments [x]"));
        // the failure's own wait for a reason has ended: what it was going to say has been said
        OnFx.until(() -> fx.coordinator.reasonedSaysPendingForTest() == 0, "the failed import's wait for its reason");
        fx.settle();
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        assertEquals(1, fx.host.errors.size(), fx.host.errors.toString());
    }

    @Test
    void theProjectsReasonIsSaidWhenItsErrorArrivesAfterTheFailure() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(fx.manager, b.getPath(), "Could not fetch model of type 'Map'");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", "Could not fetch model of type 'Map'"));
        var cause = new LspDiagnostic(
                0,
                0,
                0,
                1,
                LspDiagnostic.Severity.ERROR,
                "The supplied phased action failed.\nCould not find method nope()",
                null,
                "jdtls");
        publish(root, List.of(cause));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", "Could not find method nope()"));
        int said = fx.host.errors.size();
        publish(root, List.of(cause)); // published again
        assertEquals(said, fx.host.errors.size(), "said once");
    }

    @Test
    void anImportWithBuildProblemsIsLoadedNotFailed() throws Exception {
        fx.open("A.java", SOURCE);
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING")); // a missing artifact
        fx.settle();
        assertFalse(
                fx.host.statuses.contains(tr("status.lsp.importProblem", "jdtls")),
                "said once, at ready: mid-import it came twice in two wordings (fourth review CF4)");
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.readyWithProblems", "jdtls")); // not "did not import"

        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "OK")); // the pom was fixed
        assertEquals(tr("status.lsp.ready", "jdtls"), fx.host.lastStatus(), "the fix ends on ready (CF4)");

        fx.run(() -> fx.coordinator.onServerStatus("java", root, "ProjectStatus", "WARNING")); // broken again
        awaitStatus(tr("status.lsp.importProblem", "jdtls"));
    }

    /**
     * Reload run from the build.gradle tab, which the fix and the failure message point the user to, and saving that
     * file, both import a project that failed again: the build file has no server of its own, so
     * its folder's failure was missed and an update went to a project that does not exist.
     */
    @Test
    void reloadOrSaveFromTheBuildFileImportsAFailedProjectAgain() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        Path sessionRoot = LspTestHooks.sessionRoot(fx.manager, b.getPath());
        Path buildFile = Files.writeString(root.resolve("build.gradle"), "plugins { id 'java' }\n");
        EditorBuffer build = FxTestSupport.callOnFx(EditorBuffer::new); // no server edits it
        FxTestSupport.runOnFx(() -> {
            build.setPath(buildFile);
            build.setContent("plugins { id 'java' }\n");
            fx.show(build);
        });
        LspTestHooks.logError(fx.manager, b.getPath(), "Could not fetch model of type 'Map'");
        fx.run(() -> fx.coordinator.onServerStatus("java", sessionRoot, "ProjectStatus", "WARNING"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", "Could not fetch model of type 'Map'"));
        FxTestSupport.runOnFx(() -> fx.host.active = build);
        int notified = fx.server().rawNotifications.size();

        fx.run(() -> fx.coordinator.reloadProject());

        assertEquals(tr("status.lsp.projectReimporting"), fx.host.lastStatus());
        assertTrue(
                fx.server().rawNotifications.stream()
                        .skip(notified)
                        .noneMatch(r -> r.method().equals("java/projectConfigurationUpdate")),
                "no update of a project that does not exist");

        LspTestHooks.logError(fx.manager, b.getPath(), "Could not fetch model again");
        Path again = LspTestHooks.sessionRoot(fx.manager, b.getPath());
        fx.run(() -> fx.coordinator.onServerStatus("java", again, "ProjectStatus", "WARNING"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", "Could not fetch model again"));
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.notifyDocumentSaved(build, build.getContent()));
        assertEquals(tr("status.lsp.projectReimporting"), fx.host.lastStatus(), "saving the fixed build file");
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.notifyDocumentSaved(build, build.getContent()));
        assertFalse(
                fx.host.statuses.contains(tr("status.lsp.projectReimporting")),
                "an import that did not fail is not started over on every save");
    }

    /** Doctor's Update stops the server in every window; when it is done this window's files reopen (CF1). */
    @Test
    void afterAnInstallThisWindowsFilesReopenOnTheNewServer() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        assertTrue(fx.manager.isManaged(b.getPath()));
        try {
            FxTestSupport.runOnFx(() -> LspManager.holdForInstall("java"));
            assertFalse(fx.manager.isManaged(b.getPath()));
            assertEquals(tr("status.lsp.heldForInstall", "jdtls"), fx.host.lastStatus());
        } finally {
            FxTestSupport.runOnFx(() -> LspManager.releaseAfterInstall("java"));
        }
        OnFx.until(() -> fx.manager.isManaged(b.getPath()), "the file managed again after the install");
        assertTrue(fx.manager.isManaged(b.getPath()), "reopened without a Restart Language Servers");
    }

    @Test
    void reloadAfterAFailedImportStartsTheServerOverAndCleanForgetsTheFailure() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        LspTestHooks.logError(
                fx.manager, b.getPath(), "Oct 25, 2026, 3:13:16\u202FPM Could not fetch model of type 'Map'.");
        fx.run(() -> fx.coordinator.onServerStatus("java", "ProjectStatus", "WARNING"));
        awaitError(tr("status.lsp.importProblemWhy", "jdtls", "Could not fetch model of type 'Map'")); // CT7
        int notified = fx.server().rawNotifications.size();

        fx.run(() -> fx.coordinator.reloadProject());

        assertEquals(tr("status.lsp.projectReimporting"), fx.host.lastStatus(), "third review CT1");
        assertTrue(
                fx.server().rawNotifications.stream()
                        .skip(notified)
                        .noneMatch(r -> r.method().equals("java/projectConfigurationUpdate")),
                "no update of a project that does not exist");

        LspTestHooks.logError(fx.manager, b.getPath(), "Could not fetch model again");
        fx.run(() -> fx.coordinator.onServerStatus("java", "ProjectStatus", "WARNING"));
        fx.run(() -> fx.coordinator.cleanJavaWorkspace());
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.onServerStatus("java", "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.ready", "jdtls")); // the fresh import says its own outcome (CT3)
    }

    @Test
    void aFilesPackageLineIsReadFromDiskWhileItsBufferIsStillEmpty() throws Exception {
        Path hello = Files.createDirectories(root.resolve("src/demo")).resolve("Hello.java");
        Files.writeString(hello, "/* licence */\npackage demo;\n\nclass Hello {}\n");
        assertEquals(
                "demo",
                JavaSourceRootFix.declaredPackage(LspCoordinator.packageSource("", hello)),
                "the server is chosen before the text loads (third review CT4)");
        assertEquals("typed", LspCoordinator.packageSource("typed", hello), "a loaded buffer is read as it is");
        assertEquals("", LspCoordinator.packageSource("", root.resolve("missing.java")));
    }

    @Test
    void aLooseJavaFileIsRootedWhereItsPackageSays() throws Exception {
        Files.createDirectories(root.resolve("src/demo"));
        EditorBuffer b = fx.open("src/demo/Hello.java", "package demo;\n\nclass Hello {}\n");
        assertEquals(
                root.resolve("src").toAbsolutePath().normalize(),
                LspTestHooks.sessionRoot(fx.manager, b.getPath())
                        .toAbsolutePath()
                        .normalize(),
                "not src/demo, where jdtls expected the default package (re-review C6)");
    }

    /** Reload Project Configuration on a project that imported ends on "Loaded and ready". */
    @Test
    void aReloadEndsOnReady() throws Exception {
        EditorBuffer b = fx.open("A.java", SOURCE);
        Path sessionRoot = LspTestHooks.sessionRoot(fx.manager, b.getPath());
        fx.run(() -> fx.coordinator.onServerStatus("java", sessionRoot, "ServiceReady", "ServiceReady"));
        awaitStatus(tr("status.lsp.ready", "jdtls"));
        fx.run(() -> fx.coordinator.reloadProject());
        fx.host.statuses.clear();
        fx.run(() -> fx.coordinator.onServerStatus("java", sessionRoot, "ProjectStatus", "OK"));
        assertTrue(fx.host.statuses.contains(tr("status.lsp.ready", "jdtls")), fx.host.statuses.toString());
    }

    /** Reload in one project keeps another project's failed import: it was cleared for the window (sixth CS1). */
    @Test
    void aReloadKeepsAnotherProjectsFailedImport() throws Exception {
        fx.open("A.java", SOURCE);
        Path other = Files.createDirectories(root.resolve("other-project"));
        Path otherFile = Files.writeString(other.resolve("B.java"), "class B {}");
        fx.run(() -> fx.manager.openDocument(otherFile, other, "java", "class B {}"));
        LspTestHooks.logError(fx.manager, otherFile, "Could not fetch model of type 'Map'");
        fx.run(() -> fx.coordinator.onServerStatus("java", other, "ProjectStatus", "WARNING"));
        Set<String> failed = FxTestSupport.field(fx.coordinator, "importFailed");
        assertTrue(FxTestSupport.callOnFx(() -> failed.stream().anyMatch(k -> k.endsWith("other-project"))));

        fx.run(() -> fx.coordinator.reloadProject()); // from A.java's project
        assertTrue(
                FxTestSupport.callOnFx(() -> failed.stream().anyMatch(k -> k.endsWith("other-project"))),
                "the other project's failure stands");
    }

    /** Clean in one project leaves another project's build error in Problems. */
    @Test
    void aCleanKeepsAnotherProjectsProblems() throws Exception {
        fx.open("A.java", SOURCE);
        Path other = Files.createDirectories(root.resolve("other-project"));
        Path otherFile = Files.writeString(other.resolve("B.java"), "class B {}");
        fx.run(() -> fx.manager.openDocument(otherFile, other, "java", "class B {}"));
        fx.run(() -> fx.coordinator.onServerStatus("java", other, "ServiceReady", "ServiceReady")); // known here
        var broken = new LspDiagnostic(
                0, 0, 0, 1, LspDiagnostic.Severity.ERROR, "The supplied phased action failed", null, "jdtls");
        publish(other, List.of(broken));
        assertTrue(FxTestSupport.callOnFx(
                () -> fx.coordinator.problems().keySet().stream().anyMatch(p -> p.endsWith("other-project"))));

        fx.run(() -> fx.coordinator.cleanJavaWorkspace()); // from A.java's project
        assertTrue(
                FxTestSupport.callOnFx(
                        () -> fx.coordinator.problems().keySet().stream().anyMatch(p -> p.endsWith("other-project"))),
                "the other project's build error stands");
    }

    /**
     * Publishes {@code diagnostics} for {@code file} as a server's reader thread hands them on: whether the path is a
     * folder is looked at there, off the FX thread (PERF-01, Pauta 6.2.0), then the FX thread takes them.
     */
    private void publish(Path file, List<LspDiagnostic> diagnostics) throws Exception {
        LspManager.isFolder(file);
        fx.run(() -> fx.coordinator.onDiagnostics(file, diagnostics));
    }
}
