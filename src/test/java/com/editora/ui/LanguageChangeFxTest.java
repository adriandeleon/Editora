package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.shape.SVGPath;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A buffer's language can change after it is opened: picked in the status bar, or by a shebang typed into an
 * untitled or extension-less file. Everything that hangs off the language has to follow — the status bar's
 * language segment and the Run glyph used to keep showing the old answer until the tab was reopened.
 */
@Tag("fx")
class LanguageChangeFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @AfterEach
    void close() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private String statusLanguage() throws Exception {
        Label label = FxTestSupport.field(FxTestSupport.field(fx.controller, "statusBar"), "language");
        return FxTestSupport.callOnFx(label::getText);
    }

    private EditorBuffer active() throws Exception {
        return FxTestSupport.callOnFx(() -> fx.controller.activeBuffer());
    }

    /** Waits until the active buffer's language is {@code language}. */
    private void awaitLanguage(String language) throws Exception {
        OnFx.until(
                () -> language.equals(fx.controller.activeBuffer().getLanguage()),
                "the active buffer's language to be " + language);
    }

    @Test
    void aShebangTypedIntoANewBufferUpdatesTheStatusBar() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("cfg"), shared -> {});
        FxTestSupport.runOnFx(() -> {
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            registry.run("file.new");
        });
        FxTestSupport.drainFx();
        assertEquals(FxTestSupport.callOnFx(() -> fx.controller.activeBuffer().getLanguage()), "plaintext");
        String plain = statusLanguage();

        FxTestSupport.runOnFx(() -> fx.controller.activeBuffer().getArea().replaceText("#!/bin/bash\necho hi\n"));
        awaitLanguage("shell");
        FxTestSupport.drainFx();

        assertEquals("Shell", statusLanguage(), "was still \"" + plain + "\" after the shebang made it shell");
    }

    /** Picking Shell for an extension-less script gives it the Run glyph now, not on its next edit. */
    @Test
    void pickingShellMakesAScriptRunnableAtOnce() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("cfg"), shared -> {});
        Path script = dir.resolve("deploy");
        Files.writeString(script, "echo hi\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(script, 1));
        OnFx.until(
                () -> fx.controller.activeBuffer() != null
                        && !fx.controller.activeBuffer().isLoading(),
                "the script to load");
        EditorBuffer b = active();
        FxTestSupport.runOnFx(() -> b.setRunEnabled(true));
        assertFalse(FxTestSupport.callOnFx(b::isRunnable), "plain text is not runnable");

        // The pick starts the Run scan at once; its text is read off the FX thread (PERF-01), so the scan in flight
        // is landed here, as a Run command does by waiting for it (EditorBuffer.whenRunScanned).
        FxTestSupport.runOnFx(() -> {
            b.setLanguageOverride("shell");
            b.settleRunScanForTest();
        });

        // The text is scanned off the FX thread (PERF-01): the glyph shows when the scan lands, not at the next edit.
        OnFx.until(b::isRunnable, "picked as Shell: the Run glyph shows once the scan lands");
    }
    /** An extension-less file that names its language in a vim or emacs modeline opens as that language. */
    @Test
    void aModelineInAnExtensionlessFileSetsTheLanguage() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("cfg"), shared -> {});
        Path script = dir.resolve("setup-env");
        Files.writeString(script, "# vim: ft=sh\nexport PATH=\"$HOME/bin:$PATH\"\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(script, 1));
        awaitLanguage("shell");
        FxTestSupport.drainFx();
        assertEquals("Shell", statusLanguage());
    }
    /**
     * EDIT-2: saving {@code languages.json} (or a plugin's languages coming or going) reads the languages again in
     * every window; a language picked by hand and one a shebang chose used to drop back to plain text.
     */
    @Test
    void reloadingLanguagesKeepsAPickedOrShebangLanguage() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("cfg"), shared -> {});
        Path script = dir.resolve("deploy");
        Files.writeString(script, "#!/bin/bash\necho hi\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(script, 1));
        awaitLanguage("shell");
        EditorBuffer shebang = active();
        Path notes = dir.resolve("notes.txt");
        Files.writeString(notes, "# Title\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(notes, 1));
        OnFx.until(
                () -> fx.controller.activeBuffer() != shebang
                        && !fx.controller.activeBuffer().isLoading(),
                "the notes to load");
        EditorBuffer picked = active();
        FxTestSupport.runOnFx(() -> picked.setLanguageOverride("markdown"));

        FxTestSupport.runOnFx(() -> fx.controller.userLanguagesChanged());
        FxTestSupport.drainFx();

        assertEquals("shell", FxTestSupport.callOnFx(shebang::getLanguage), "the shebang's language");
        assertEquals("markdown", FxTestSupport.callOnFx(picked::getLanguage), "the language picked by hand");
    }

    /** The SVG path data of the first glyph under {@code node}, or "" — what tells two file-type icons apart. */
    private static String glyph(Node node) {
        if (node instanceof SVGPath svg) {
            return svg.getContent();
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                String g = glyph(child);
                if (!g.isEmpty()) {
                    return g;
                }
            }
        }
        return "";
    }

    /** The glyph of the active tab's file-type icon. */
    private String activeTabIcon() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Tab tab = (Tab) FxTestSupport.call(
                    fx.controller, "tabFor", new Class<?>[] {EditorBuffer.class}, fx.controller.activeBuffer());
            Node icon = tab.getGraphic().lookup(".tab-file-icon");
            return glyph(icon);
        });
    }

    /**
     * An extension-less script's tab shows the shell icon once its shebang makes it shell — the icon followed the
     * file name only, so every such script had the generic page.
     */
    @Test
    void theTabIconFollowsTheResolvedLanguage() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("cfg"), shared -> {});
        String shellGlyph = FxTestSupport.callOnFx(() -> glyph(FileIcons.forFileName("x.sh")));
        String genericGlyph = FxTestSupport.callOnFx(() -> glyph(FileIcons.forFileName("notes")));
        Path script = dir.resolve("deploy");
        Files.writeString(script, "#!/bin/bash\necho hi\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(script, 1));
        awaitLanguage("shell");
        FxTestSupport.drainFx();
        assertEquals(shellGlyph, activeTabIcon(), "a shebang script's tab has the shell icon");

        // …and a language picked later updates it.
        FxTestSupport.runOnFx(() -> fx.controller.activeBuffer().setLanguageOverride("plaintext"));
        FxTestSupport.drainFx();
        assertEquals(genericGlyph, activeTabIcon(), "back to plain text: the generic page");
    }
}
