package com.editora.ui;

import java.util.Objects;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.SVGPath;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

/**
 * Toolbar icons, returned wrapped in a {@link Group} and scaled down. The Group's layout bounds reflect
 * the scaled size, so buttons sized to their graphic also shrink.
 *
 * <p>Two families, mid-migration to the UI Kit:
 *
 * <ul>
 *   <li>{@link #line} — the kit's 16-unit outline glyphs, <b>stroked</b> and coloured through the
 *       {@code icon-line} style class. The chrome the kit actually draws (toolbar, tool stripe, tabs)
 *       uses these.
 *   <li>{@link #of} — the older Material Design 24dp single-path glyphs, <b>filled</b> and coloured
 *       through {@code toolbar-icon}. Still used everywhere the kit specifies no glyph (file-type icons,
 *       context menus, build-tool and browser brand marks).
 * </ul>
 *
 * <p>The two are not interchangeable: one is coloured by {@code -fx-fill} and the other by
 * {@code -fx-stroke}, so a glyph moving between families needs its CSS moved too (see app.css).
 *
 * <p>Each call returns a fresh node — a JavaFX node can only have one parent.
 */
final class Icons {

    /** Scale applied to every toolbar/stripe icon. */
    private static final double ICON_SCALE = 0.8;

    private Icons() {}

    /**
     * An icon-only button that still has a name: {@code name} becomes both its tooltip and its accessible
     * text, so a screen reader announces "Refresh" rather than "button". Every icon button should be
     * built through this (or {@link #toolbarButton}) — a hand-rolled one gets the tooltip and forgets the
     * accessible name, which is how seven copies of the same helper drifted.
     *
     * @param action run on activation; {@code null} when the caller wires its own handler
     */
    static Button button(Node icon, String name, @Nullable Runnable action, String... styleClasses) {
        Button b = new Button();
        b.setGraphic(icon);
        b.getStyleClass().addAll(styleClasses);
        name(b, name);
        if (action != null) {
            b.setOnAction(e -> action.run());
        }
        return b;
    }

    /** {@link #button} for a panel toolbar: reached by its command or the mouse, not by Tab. */
    static Button toolbarButton(Node icon, String name, Runnable action, String... styleClasses) {
        Button b = button(icon, name, action, styleClasses);
        b.setFocusTraversable(false);
        return b;
    }

    /** Sets a control's tooltip and accessible name together (use again when a toggle's meaning flips). */
    static void name(Control control, String name) {
        ControlNames.name(control, name);
    }

    /** Scale for a kit line glyph: its 16-unit box rendered at the same visual size as a 24dp Material one. */
    private static final double LINE_SCALE = ICON_SCALE * 24.0 / 16.0;

    /**
     * A UI Kit line glyph (16-unit box, stroked not filled) — see {@code .icon-line} in app.css.
     *
     * <p>Deliberately <em>not</em> tagged {@code toolbar-icon}: that class is Editora's fill-based
     * coloring convention ({@code -fx-fill} in ~49 rules), and an outline glyph must be stroked with the
     * color and filled with nothing. Wearing both classes would let any {@code X .toolbar-icon} rule
     * (higher specificity than a bare {@code .icon-line}) paint the outline solid. The contexts a line
     * glyph actually appears in carry their own {@code -fx-stroke} rules instead.
     */
    static Node line(String content) {
        SVGPath svg = new SVGPath();
        svg.setContent(content);
        svg.getStyleClass().add("icon-line");
        UiZoom.scale(svg, LINE_SCALE);
        return new Group(svg);
    }

    static Node of(@Nullable String content) {
        return of(content, new String[0]);
    }

    /** As {@link #of(String)}, but also adds {@code extraClasses} to the inner path (e.g. a semantic color). */
    static Node of(@Nullable String content, String... extraClasses) {
        SVGPath svg = new SVGPath();
        svg.setContent(content);
        svg.getStyleClass().add("toolbar-icon");
        if (extraClasses != null) {
            svg.getStyleClass().addAll(extraClasses);
        }
        UiZoom.scale(svg, ICON_SCALE);
        return new Group(svg);
    }

    /**
     * New File. Drawn to the same 11-unit height as {@link #save()} and the Material glyphs beside it —
     * it and {@link #fileSheet()} used to span 13 of the 16-unit box, which rendered them visibly taller
     * than every other icon on the bar.
     */
    static Node newFile() {
        return line("M4.5 2.5h4.6l2.9 2.9v8.1h-7.5zM9.1 2.5v2.9h2.9M8.25 8.2v3.2M6.65 9.8h3.2");
    }

    /** A folder-with-plus glyph for the "New Folder" action. */
    static Node newFolder() {
        return line("M1.5 3.5h4.2l1.5 2h7.3v7H1.5zM8 7.7v3M6.5 9.2h3");
    }

    /** A robot glyph (MDI "robot") for the AI Agent chat tool window. */
    static Node agent() {
        return of("M12,2A2,2 0 0,1 14,4C14,4.74 13.6,5.39 13,5.73V7H14A7,7 0 0,1 21,14H22A1,1 0 0,1 23,15V18A1,1 0 "
                + "0,1 22,19H21V20A2,2 0 0,1 19,22H5A2,2 0 0,1 3,20V19H2A1,1 0 0,1 1,18V15A1,1 0 0,1 2,14H3A7,7 0 "
                + "0,1 10,7H11V5.73C10.4,5.39 10,4.74 10,4A2,2 0 0,1 12,2M7.5,13A2.5,2.5 0 0,0 5,15.5A2.5,2.5 0 0,0 "
                + "7.5,18A2.5,2.5 0 0,0 10,15.5A2.5,2.5 0 0,0 7.5,13M16.5,13A2.5,2.5 0 0,0 14,15.5A2.5,2.5 0 0,0 "
                + "16.5,18A2.5,2.5 0 0,0 19,15.5A2.5,2.5 0 0,0 16.5,13Z");
    }

    /**
     * Simple-UI mode: a window frame whose side rail and bottom bar are drawn as short dashes, i.e. chrome
     * being stripped back to the document. The previous glyph was a bare rounded square — accurate in that
     * Simple mode is "less", but it named nothing and read as an empty checkbox.
     */
    static Node simpleMode() {
        return line("M1.8 2.6h12.4a1 1 0 0 1 1 1v8.8a1 1 0 0 1 -1 1h-12.4a1 1 0 0 1 -1 -1v-8.8a1 1 0 0 1 1 -1z"
                + "M1.0 5.6h14M4.4 5.6v7.8M2.6 8.2h0.6M2.6 10.2h0.6");
    }

    /** A cloud glyph marking a remote (SFTP) file/tab. */
    static Node remote() {
        return of("M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 "
                + "3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z");
    }

    /** Material "lock": an encrypted file (tab, status bar, the locked placeholder). */
    static Node lock() {
        return of(
                "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0"
                        + "-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1"
                        + "-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
                "encryption-lock");
    }

    /** Source-control branch glyph for the Git tool window stripe. */
    static Node git() {
        return line("M5.4 8.0a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0M8 1.5v4M8 10.5v4");
    }

    /** A person (head and shoulders) — the account the GitHub tool window is signed in with. */
    static Node account() {
        return line("M5.6 5.2a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0 -4.8 0M3.2 13.6c0-2.6 2.1-4.2 4.8-4.2s4.8 1.6 4.8 4.2");
    }

    /** The GitHub "octocat" mark (Simple Icons, CC0) — the GitHub tool window stripe. */
    static Node github() {
        return of("M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 "
                + "0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 3.633 "
                + "17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 2.809 "
                + "1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 "
                + "0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23.96-.267 "
                + "1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23.645 1.653.24 "
                + "2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92.42.36.81 1.096.81 "
                + "2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 24 17.592 24 "
                + "12.297c0-6.627-5.373-12-12-12");
    }

    /** The GitLab "tanuki" mark (Simple Icons, CC0) — the GitLab tool window stripe. */
    static Node gitlab() {
        return of("m23.6004 9.5927-.0337-.0862L20.3.9814a.851.851 0 0 0-.3362-.405.8748.8748 0 0 0-.9997.0539"
                + ".8748.8748 0 0 0-.29.4399l-2.2055 6.748H7.5375l-2.2057-6.748a.8573.8573 0 0 0-.29-.4412"
                + ".8748.8748 0 0 0-.9997-.0537.8585.8585 0 0 0-.3362.4049L.4332 9.5015l-.0325.0862a6.0657 6.0657 0 0 0 "
                + "2.0119 7.0105l.0113.0087.03.0213 4.976 3.7264 2.462 1.8633 1.4995 1.1321a1.0085 1.0085 0 0 0 "
                + "1.2197 0l1.4995-1.1321 2.4619-1.8633 5.006-3.7489.0125-.01a6.0682 6.0682 0 0 0 2.0094-7.003z");
    }

    /** Material "sort": three lines, the shortest last. The ADE sidebar's grouping toggle (M6 check S4). */
    static Node sort() {
        return of("M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z");
    }

    /** Circular-arrow "refresh" (Material). */
    static Node refresh() {
        return of("M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 "
                + "6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 "
                + "3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z");
    }

    /** Medical bag with a cross (Material "medical_services") — the Doctor tool-health screen. */
    static Node doctor() {
        return of("M20 6h-4V4c0-1.1-.9-2-2-2h-4c-1.1 0-2 .9-2 2v2H4c-1.1 0-2 .9-2 2v11c0 1.1.9 2 2 2h16c1.1 0 "
                + "2-.9 2-2V8c0-1.1-.9-2-2-2zm-10-2h4v2h-4V4zm6 11h-3v3h-2v-3H8v-2h3v-3h2v3h3v2z");
    }

    /** Up-arrow "push" (Material arrow_upward). */
    static Node gitPush() {
        return of("M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z");
    }

    /** Stacked sheets with a plus — "stage all" (Material library_add). */
    static Node stageAll() {
        return of("M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 "
                + "2-.9 2-2V4c0-1.1-.9-2-2-2zm-1 9h-4v4h-2v-4H9V9h4V5h2v4h4v2z");
    }

    /** A 4-point "sparkle" star (AI-generated content indicator) — the Commit panel's Generate Commit
     *  Message with AI button. Thin, near-center waist (unlike a rotated square) so it reads as a spiky
     *  sparkle rather than a diamond at toolbar size. */
    static Node aiGenerate() {
        return of("M12,2 L13,11 L22,12 L13,13 L12,22 L11,13 L2,12 L11,11 Z");
    }

    /** Clock-with-arrow "history" glyph for the Git Log tool window. */
    static Node gitLog() {
        return line(
                "M2.7 4.0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0M2.7 12.0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0M9.7 8.0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0M4.5 5.8v4.4M6.3 4H9a2.5 2.5 0 0 1 2.5 2.5");
    }

    /** Clock-face "schedule" glyph (Material) for the Local File History tool window — distinct from the
     *  clock-with-back-arrow {@link #gitLog()}. */
    static Node history() {
        return of("M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 "
                + "2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25 "
                + "3.15.75-1.23-4.5-2.67z");
    }

    /** Person-with-lines "annotate/blame" glyph (Material "person") for inline blame. */
    static Node blame() {
        return of("M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 "
                + "4v2h16v-2c0-2.66-5.33-4-8-4z");
    }

    /** Puzzle-piece "extension/plugin" glyph (Material "extension"). */
    static Node plugin() {
        return of(
                "M20.5 11H19V7c0-1.1-.9-2-2-2h-4V3.5C13 2.12 11.88 1 10.5 1S8 2.12 8 3.5V5H4c-1.1 0-1.99.9-1.99 "
                        + "2v3.8H3.5c1.49 0 2.7 1.21 2.7 2.7s-1.21 2.7-2.7 2.7H2V19c0 1.1.9 2 2 2h3.8v-1.5c0-1.49 1.21-2.7 "
                        + "2.7-2.7 1.49 0 2.7 1.21 2.7 2.7V21H17c1.1 0 2-.9 2-2v-4h1.5c1.38 0 2.5-1.12 2.5-2.5S21.88 11 20.5 11z");
    }

    /** Inbox/archive "stash" glyph (Material "inbox"). */
    static Node stash() {
        return of("M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 "
                + "12h-4c0 1.66-1.35 3-3 3s-3-1.34-3-3H5V5h14v10z");
    }

    /** Open (a file): the universal open-folder, drawn as a line glyph so it sits in the same family as the
     *  icons beside it — it was the one solid, filled shape in a row of outlines. The angled front panel is
     *  what tells it apart from the closed folder that means "project" ({@link #project()}). */
    static Node open() {
        return line("M2 12.5V3.5h4.2l1.5 2h5.8v2M2 12.5l2.2-5h10.3l-2.2 5z");
    }

    static Node save() {
        return line("M2.5 2.5h9l2 2v9h-11zM5 2.5v3.5h5V2.5M5 13.5V9.5h6v4");
    }

    /** Save As: the same tray-and-down-arrow this has always shown, as a line glyph. */
    static Node saveAs() {
        return line("M3.5 10.6v2.4h9v-2.4M8 3v6.3M5.8 7.1l2.2 2.2 2.2-2.2");
    }

    /** Print: a printer — the sheet going in at the top, the body, the printed page coming out below. */
    static Node print() {
        return line("M4.5 5.5v-3h7v3M4.5 11.5h-2v-6h11v6h-2M4.5 9.5h7v4h-7z");
    }

    static Node undo() {
        return line("M6 3.2L3.2 6 6 8.8M3.2 6h6.3a3.7 3.7 0 0 1 0 7.4H7");
    }

    static Node redo() {
        return line("M10 3.2L12.8 6 10 8.8M12.8 6H6.5a3.7 3.7 0 0 0 0 7.4H9");
    }

    /** Fork from here (H10): one line that becomes two, a Y. */
    static Node fork() {
        return line("M4.5 2.5v3a3 3 0 0 0 3 3h1a3 3 0 0 0 3-3v-3M8 8.5v5");
    }

    static Node cut() {
        return line(
                "M2.5000000000000004 11.6a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0M9.7 11.6a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0M5.8 10.2L12.6 2.4M10.2 10.2L3.4 2.4");
    }

    static Node copy() {
        return line(
                "M7.0 5.5h5.0a1.5 1.5 0 0 1 1.5 1.5v5.0a1.5 1.5 0 0 1 -1.5 1.5h-5.0a1.5 1.5 0 0 1 -1.5 -1.5v-5.0a1.5 1.5 0 0 1 1.5 -1.5zM3 10.5V3.6A1.1 1.1 0 0 1 4.1 2.5H11");
    }

    /** Material "select_all". */
    static Node selectAll() {
        return of("M3 5h2V3c-1.1 0-2 .9-2 2zm0 8h2v-2H3v2zm4 8h2v-2H7v2zM3 9h2V7H3v2zm10-6h-2v2h2V3zm6 "
                + "0v2h2c0-1.1-.9-2-2-2zM5 21v-2H3c0 1.1.9 2 2 2zm-2-4h2v-2H3v2zM9 3H7v2h2V3zm2 18h2v-2h-"
                + "2v2zm8-8h2v-2h-2v2zm0 8c1.1 0 2-.9 2-2h-2v2zm0-12h2V7h-2v2zm0 8h2v-2h-2v2zm-4 4h2v-2h-"
                + "2v2zm0-16h2V3h-2v2zM7 17h10V7H7v10zm2-8h6v6H9V9z");
    }

    static Node paste() {
        return line(
                "M5.0 3.0h6.0a1.5 1.5 0 0 1 1.5 1.5v8.0a1.5 1.5 0 0 1 -1.5 1.5h-6.0a1.5 1.5 0 0 1 -1.5 -1.5v-8.0a1.5 1.5 0 0 1 1.5 -1.5zM7.0 1.6h2.0a1.0 1.0 0 0 1 1.0 1.0v0.7999999999999998a1.0 1.0 0 0 1 -1.0 1.0h-2.0a1.0 1.0 0 0 1 -1.0 -1.0v-0.7999999999999998a1.0 1.0 0 0 1 1.0 -1.0z");
    }

    static Node find() {
        return line("M2.5999999999999996 7.0a4.4 4.4 0 1 0 8.8 0a4.4 4.4 0 1 0 -8.8 0M10.4 10.4L14 14");
    }

    /** A funnel: the Run and Output consoles' Filter toggle. */
    static Node filter() {
        return line("M2.0 3.0h12.0l-4.6 5.4v4.6l-2.8 1.4v-6.0z");
    }

    static Node findInFiles() {
        return line(
                "M4.6 6.6a4.0 4.0 0 1 0 8.0 0a4.0 4.0 0 1 0 -8.0 0M11.7 9.7L14.5 12.5M1.5 4.5h3M1.5 7.5h2M1.5 10.5h3.5");
    }

    static Node tools() {
        return of("M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 "
                + "10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z");
    }

    /** {@link com.editora.perf.BlockingSites} name of the application mark's read and decode, done off FX. */
    static final String EDITORA_ICON_SITE = "Icons.editora";

    /** The application mark, read and decoded once and kept (PERF-01, Pauta 6.2.0); null until then. */
    private static volatile @org.jspecify.annotations.Nullable Image editoraImage;

    private static String editoraUrl() {
        return Objects.requireNonNull(
                        Icons.class.getResource("/com/editora/icons/icon-32.png"), "Editora application icon")
                .toExternalForm();
    }

    /**
     * Reads and decodes the application mark and keeps it: called off the FX thread (by {@code bundled-warm} after
     * the first window), so a diff viewer built later never reads the jar on the FX thread.
     */
    static void warmEditora() {
        if (editoraImage == null) {
            BlockingSites.enter(EDITORA_ICON_SITE);
            Image image = new Image(editoraUrl());
            if (!image.isError()) {
                editoraImage = image;
            }
        }
    }

    /** TEST SEAM — forgets the kept mark, so the next ask is cold. */
    static void forgetEditoraForTest() {
        editoraImage = null;
    }

    /**
     * Editora's application mark, for actions that enter or return to the full application UI. The kept image when
     * it is known; asked before the warm-up has read it, the image loads in the background (JavaFX's loader thread)
     * and is kept once it has, so the FX thread never reads or decodes it.
     */
    static Node editora() {
        Image image = editoraImage;
        if (image == null) {
            Image loading = new Image(editoraUrl(), true); // background loading: the read and decode are not on FX
            loading.progressProperty().addListener((o, was, now) -> {
                if (now.doubleValue() >= 1 && !loading.isError() && editoraImage == null) {
                    editoraImage = loading;
                }
            });
            image = loading;
        }
        ImageView view = new ImageView(image);
        view.setFitWidth(ICON_SCALE * 24.0);
        view.setFitHeight(ICON_SCALE * 24.0);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    /** Problems / diagnostics: a warning triangle with an exclamation mark. */
    static Node problems() {
        return of("M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z");
    }

    /** Run: a play triangle for running a compact source file. */
    static Node run() {
        return line("M5.2 3.4v9.2l7.4-4.6z");
    }

    /** Filled square — stop a running build/task in the build-tool tree toolbar. */
    static Node stopSquare() {
        return line(
                "M5.2 4.0h5.6a1.2 1.2 0 0 1 1.2 1.2v5.6a1.2 1.2 0 0 1 -1.2 1.2h-5.6a1.2 1.2 0 0 1 -1.2 -1.2v-5.6a1.2 1.2 0 0 1 1.2 -1.2z");
    }

    /** Test Results: Material Design "test-tube" (beaker) — the test-runner tool window. */
    static Node testResults() {
        return of("M7 2v2h1v14a4 4 0 0 0 4 4 4 4 0 0 0 4-4V4h1V2H7zm5 14c-.6 0-1-.4-1-1s.4-1 1-1 "
                + "1 .4 1 1-.4 1-1 1zm1-4c-.6 0-1-.4-1-1s.4-1 1-1 1 .4 1 1-.4 1-1 1zm1-5h-4V4h4v3z");
    }

    /** Test passed: Material "check_circle", tinted green via {@code .test-icon-pass}. */
    static Node testPassed() {
        return of(
                "M12 2a10 10 0 0 0-10 10 10 10 0 0 0 10 10 10 10 0 0 0 10-10A10 10 0 0 0 12 2m-2 15-5-5 1.41-1.41"
                        + "L10 14.17l7.59-7.59L19 8l-9 9z",
                "test-icon-pass");
    }

    /** Test failed/errored: Material "cancel" (x-circle), tinted red via {@code .test-icon-fail}. */
    static Node testFailed() {
        return of(
                "M12 2C6.47 2 2 6.47 2 12s4.47 10 10 10 10-4.47 10-10S17.53 2 12 2m3.59 5L12 10.59 8.41 7 7 8.41"
                        + "L10.59 12 7 15.59 8.41 17 12 13.41 15.59 17 17 15.59 13.41 12 17 8.41z",
                "test-icon-fail");
    }

    /** Test skipped/ignored: Material "remove_circle", tinted amber via {@code .test-icon-skip}. */
    static Node testSkipped() {
        return of("M17 13H7v-2h10m-5-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2z", "test-icon-skip");
    }

    /** Test running/pending: Material "circle-outline" — a hollow ring. */
    static Node testRunning() {
        return of("M12 20a8 8 0 0 1-8-8 8 8 0 0 1 8-8 8 8 0 0 1 8 8 8 8 0 0 1-8 8m0-18A10 10 0 0 0 2 12a10 10 "
                + "0 0 0 10 10 10 10 0 0 0 10-10A10 10 0 0 0 12 2z");
    }

    /** TODO: Material "checklist" — a checklist for the TODO/highlight tool window. */
    static Node todo() {
        return of("M22 7l-1.41-1.41L13 13.17l-2.59-2.58L9 12l4 4 9-9zM3 5h11v2H3V5zm0 6h7v2H3v-2zm0 6h7v2H3v-2z");
    }

    /** Table / grid: Material "table_chart" — for the CSV grid preview tool window. */
    static Node table() {
        return of("M10 10.02h5V21h-5zM17 21h3c1.1 0 2-.9 2-2v-9h-5v11zm3-18H5c-1.1 0-2 .9-2 "
                + "2v3h19V5c0-1.1-.9-2-2-2zM3 19c0 1.1.9 2 2 2h3V10H3v9z");
    }

    /**
     * Debug: a bug.
     *
     * <p>It was a circle with eight rays — a sun, which is what it read as everywhere it appeared: the
     * toolbar's run cluster, the Run menu, the test panel, all beside a CSS class named
     * {@code .run-config-bug}. The editor's own right-click Debug item already showed a bug
     * ({@code MenuIcons.debug}), so the app disagreed with itself about what debugging looks like.
     *
     * <p>Head band rather than a wing seam: at the ~19px this is actually drawn at, a vertical seam fills
     * the body in and the glyph reads as a dark blob, while the band leaves it open. Judged by rendering
     * both at real size, not at the magnification that flatters either.
     */
    static Node debug() {
        return line("M5.2 8.4 C5.2 6.2 6.5 4.8 8 4.8 C9.5 4.8 10.8 6.2 10.8 8.4"
                + " L10.8 10.2 C10.8 12.1 9.5 13.3 8 13.3 C6.5 13.3 5.2 12.1 5.2 10.2 Z"
                + "M6.5 5.2 L5.3 3.4M9.5 5.2 L10.7 3.4"
                + "M5.3 7.8 L3.1 6.6M5.2 9.9 L2.9 9.9M5.3 11.8 L3.1 13.1"
                + "M10.7 7.8 L12.9 6.6M10.8 9.9 L13.1 9.9M10.7 11.8 L12.9 13.1"
                + "M6.0 7.0 L10.0 7.0");
    }

    /** Debug "stop" — a filled square (Material "stop"). */
    static Node debugStop() {
        return of("M6 6h12v12H6z");
    }

    /** Debug "pause" — two bars (Material "pause"). */
    static Node debugPause() {
        return of("M6 19h4V5H6v14zm8-14v14h4V5h-4z");
    }

    /** Debug "run to cursor" — an arrow into a bar (Material "keyboard_tab"). */
    static Node debugRunToCursor() {
        return of("M11.59 7.41 15.17 11H1v2h14.17l-3.58 3.59L13 18l6-6-6-6-1.41 1.41zM20 6v12h2V6h-2z");
    }

    /** Debug "step over" — a forward arc arrow (Material "redo"). */
    static Node debugStepOver() {
        return of("M18.4 10.6C16.55 8.99 14.15 8 11.5 8c-4.65 0-8.58 3.03-9.96 7.22L3.9 16c1.05-3.19 "
                + "4.05-5.5 7.6-5.5 1.95 0 3.73.72 5.12 1.88L13 16h9V7l-3.6 3.6z");
    }

    /** Debug "step into" — a downward arrow (Material "arrow_downward"). */
    static Node debugStepInto() {
        return of("M20 12l-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z");
    }

    /** Debug "step back" — a backward arc arrow (Material "undo"), Step Over's mirror. */
    static Node debugStepBack() {
        return of("M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 "
                + "2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z");
    }

    /** Debug "reverse continue" — a play triangle pointing back, against a bar (Material "skip_previous"). */
    static Node debugReverseContinue() {
        return of("M6 6h2v12H6zm3.5 6 8.5 6V6z");
    }

    /** Debug "record execution" — a filled circle (Material "fiber_manual_record"). */
    static Node debugRecord() {
        return of("M12 6a6 6 0 1 0 0 12 6 6 0 0 0 0-12z");
    }

    /** Debug "step out" — an upward arrow (Material "arrow_upward"). */
    static Node debugStepOut() {
        return of("M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z");
    }

    /**
     * A keyboard — the surface that answers "what can this do". Shared with Calcula, whose icon set draws
     * the palette the same way.
     *
     * <p>Third try. It was a lightning bolt, which says "fast" or "power" but not "type a command here";
     * then a {@code >_} terminal prompt, which is legible but names the wrong thing — the palette is not a
     * shell, and on a bar that already carries a run ▶ and a debug bug, another console mark is one too
     * many. The keys are drawn as 0.25-unit segments and read as dots only under the round line cap
     * {@code .icon-line} sets; with a butt cap they would square off into dashes.
     */
    static Node palette() {
        return line("M 1.75 4.25 H 14.25 V 11.75 H 1.75 Z M 4.25 6.75 H 4.5 M 7 6.75 H 7.25"
                + " M 9.75 6.75 H 10 M 12 6.75 H 12.25 M 5 9.25 H 11");
    }

    static Node closeTab() {
        return line("M4.2 4.2l7.6 7.6M11.8 4.2l-7.6 7.6");
    }

    /**
     * The close-variant glyphs below keep the {@link #closeTab()} X (scaled to ~0.82 to leave margin) as the
     * shared anchor and add one distinguishing mark, so the six tab close-menu items read as a family yet
     * stay distinct at menu size: one square = "other(s)", three squares = "all", a check = "unmodified
     * (saved)", and a left/right triangle = direction.
     */
    private static final String CLOSE_X = "M17.74 7.42 16.58 6.26 12 10.84 7.42 6.26 6.26 7.42 10.84 12 "
            + "6.26 16.58 7.42 17.74 12 13.16 16.58 17.74 17.74 16.58 13.16 12z";

    /** Close other tabs: the X plus one small square (the tab kept) at the top-right. */
    static Node closeOtherTabs() {
        return of(CLOSE_X + " M18.5 2h4v4h-4z");
    }

    /** Close all tabs: the X plus three small squares (all tabs) along the bottom. */
    static Node closeAllTabs() {
        return of(CLOSE_X + " M6 20h3v3H6z M10.5 20h3v3h-3z M15 20h3v3h-3z");
    }

    /** Close unmodified tabs: the X plus a small check (the saved/clean tabs) at the bottom-right. */
    static Node closeUnmodifiedTabs() {
        return of(CLOSE_X + " M17.91 21.32 16.49 19.9 16.01 20.38 17.91 22.28 21.99 18.2 21.51 17.72z");
    }

    /** Close tabs to the left: the X plus a left-pointing triangle. */
    static Node closeTabsLeft() {
        return of(CLOSE_X + " M5 8 5 16 1 12z");
    }

    /** Close tabs to the right: the X plus a right-pointing triangle. */
    static Node closeTabsRight() {
        return of(CLOSE_X + " M19 8 19 16 23 12z");
    }

    /** Material "folder" — reveal a file/folder in the OS file manager. */
    static Node revealInFiles() {
        return of("M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z");
    }

    /** Material "terminal" — open a terminal at a folder. */
    static Node terminal() {
        return line(
                "M3.3 2.5h9.4a1.8 1.8 0 0 1 1.8 1.8v7.4a1.8 1.8 0 0 1 -1.8 1.8h-9.4a1.8 1.8 0 0 1 -1.8 -1.8v-7.4a1.8 1.8 0 0 1 1.8 -1.8zM4.3 6l2.4 2-2.4 2M8.6 10.5h3.2");
    }

    /**
     * A cog. Deliberately a toothed outline rather than the circle-plus-eight-rays this used to be — that
     * shape is the universal "brightness/sun" glyph, so it read as a theme toggle sitting on a toolbar
     * that also has one. The teeth are a 32-point polygon (8 teeth, outer r 6.6 / root r 4.8 in the kit's
     * 16-unit box) so it stays square-shouldered at icon size instead of blurring back into a star.
     */
    static Node settings() {
        return line("M6.16 3.57L6.63 1.54L9.37 1.54L9.84 3.57L11.59 2.46L13.54 4.41L12.43 6.16L14.46 6.63L14.46 "
                + "9.37L12.43 9.84L13.54 11.59L11.59 13.54L9.84 12.43L9.37 14.46L6.63 14.46L6.16 12.43L4.41 "
                + "13.54L2.46 11.59L3.57 9.84L1.54 9.37L1.54 6.63L3.57 6.16L2.46 4.41L4.41 2.46Z"
                + "M5.5 8a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0");
    }

    static Node trash() {
        return of("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z");
    }

    static Node recent() {
        return line("M2.0 8.0a6.0 6.0 0 1 0 12.0 0a6.0 6.0 0 1 0 -12.0 0M8 4.6V8l2.4 1.5");
    }

    static Node quit() {
        return line("M8 1.8V7M4.6 3.9a5.6 5.6 0 1 0 6.8 0");
    }

    static Node project() {
        return line("M1.5 3.5h4.2l1.5 2h7.3v7H1.5z");
    }

    /**
     * Open Folder — the project one, sitting beside the project combo.
     *
     * <p>Deliberately the same closed folder as {@link #project()}: they mean the same thing on two
     * surfaces (this opens a project, that is the project tree), so matching is coherent rather than
     * confusing. It is {@link #open()} — a different action — that carries the distinct open-folder shape.
     */
    static Node openFolder() {
        return line("M1.5 3.5h4.2l1.5 2h7.3v7H1.5z");
    }

    static Node bookmark() {
        return line("M4.5 2h7v12L8 10.6 4.5 14z");
    }

    static Node notes() {
        return line("M3 2.5h10v8l-3 3H3zM10 13.5v-3h3");
    }

    /** A speech balloon — a review comment; the Review Comments tool window. */
    static Node review() {
        return line("M2.5 3h11v7.5H7l-3 2.5v-2.5H2.5zM5 6h6M5 8h4");
    }

    /** A pair of curly braces — a block; the Structure panel's narrow-to-fold-region toggle. */
    static Node foldRegion() {
        return line("M5.5 2.5c-1.6 0-2 .9-2 2.4v1.6c0 1-.5 1.5-1.5 1.5 1 0 1.5.5 1.5 1.5v1.6c0 1.5.4 2.4 2 2.4"
                + "M10.5 2.5c1.6 0 2 .9 2 2.4v1.6c0 1 .5 1.5 1.5 1.5-1 0-1.5.5-1.5 1.5v1.6c0 1.5-.4 2.4-2 2.4");
    }

    static Node structure() {
        return line("M3 4h10M5.5 8h7.5M8 12h5");
    }

    /** A filled "Z" glyph (top + bottom bars joined by a diagonal), for the Zen-mode exit button. */
    static Node zen() {
        return of("M4 4 H20 V7 L8 17 H20 V20 H4 V17 L16 7 H4 Z");
    }

    /** A filled stencil "E" glyph (left spine + three prongs), for the Expert-mode exit button. */
    static Node expert() {
        return of("M4 4 H20 V7 H7 V10.5 H17 V13.5 H7 V17 H20 V20 H4 Z");
    }

    /** A Material "open in new window" glyph (a frame with an out-arrow), for the detach / pop-out button. */
    static Node detach() {
        return of("M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7z"
                + "M14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z");
    }

    /** Material "input" (an arrow into a frame) — put a floating tool window back in the dock. */
    static Node dock() {
        return of("M21 3.01H3c-1.1 0-2 .9-2 2V9h2V4.99h18v14.03H3V15H1v4.01c0 1.1.9 1.98 2 1.98h18c1.1 0 2-.88 "
                + "2-1.98v-14c0-1.11-.9-2-2-2zM11 16l4-4-4-4v3H1v2h10v3z");
    }

    /** Material "fullscreen" (four outward corners) — the tool window header's Maximize button. */
    static Node maximize() {
        return of("M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z");
    }

    /** Material "fullscreen_exit" (four inward corners) — the same button once the window is maximized. */
    static Node restoreSize() {
        return of("M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z");
    }

    static Node closeSmall() {
        // Same outline as closeTab() — used by the tool window header.
        return of("M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 "
                + "19 17.59 13.41 12z");
    }

    /**
     * New From Template: a page that already has content on it.
     *
     * <p>Its own glyph because it used to borrow {@link #fileSheet()}, whose path is {@link #newFile()}'s
     * minus the little plus — so the two adjacent "new file" buttons on the toolbar differed by one cross.
     */
    static Node template() {
        return line("M4.5 2.5h4.6l2.9 2.9v8.1h-7.5zM9.1 2.5v2.9h2.9M6.3 8.4h4M6.3 10.6h4");
    }

    /** A plain page. Same 11-unit height as the other toolbar glyphs — see {@link #newFile()}. */
    static Node fileSheet() {
        return line("M4.5 2.5h4.6l2.9 2.9v8.1h-7.5zM9.1 2.5v2.9h2.9");
    }

    /** Diff/compare glyph (Material "compare_arrows") — diff viewer tab + the vs-HEAD command. */
    static Node diff() {
        return of("M9.01 14H2v2h7.01v3L13 15l-3.99-4v3zm5.98-1v-3H22V8h-7.01V5L11 9l3.99 4z");
    }

    /** Merge glyph (Material "merge_type") — the conflict-resolution (merge) viewer tab. */
    static Node merge() {
        return of("M17 20.41L18.41 19 15 15.59 13.59 17 17 20.41zM7.5 8H11v5.59L5.59 19 7 20.41l6-6V8h"
                + "3.5L12 3.5 7.5 8z");
    }

    /** Chevron pointing left (Material "chevron_left") — diff "apply change" arrow toward a left pane. */
    static Node chevronLeft() {
        return of("M15.41 7.41 14 6l-6 6 6 6 1.41-1.41L10.83 12z");
    }

    /** Chevron pointing right (Material "chevron_right") — diff "apply change" arrow toward a right pane. */
    static Node chevronRight() {
        return of("M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z");
    }

    /** Up chevron — previous match in the Find bar, following the usual editor convention. */
    static Node findPrevious() {
        return line("M3.5 10.5 8 6l4.5 4.5");
    }

    /** Down chevron — next match in the Find bar, following the usual editor convention. */
    static Node findNext() {
        return line("M3.5 5.5 8 10l4.5-4.5");
    }

    /** Double chevron left (Material "keyboard_double_arrow_left") — diff "apply whole hunk" toward left. */
    static Node doubleChevronLeft() {
        return of("M17.59 18 19 16.59 14.42 12 19 7.41 17.59 6l-6 6 6 6zm-6 0 1.41-1.41L8.42 "
                + "12 13 7.41 11.59 6l-6 6 6 6z");
    }

    /** Double chevron right (Material "keyboard_double_arrow_right") — diff "apply whole hunk" toward right. */
    static Node doubleChevronRight() {
        return of(
                "M6.41 6 5 7.41 9.58 12 5 16.59 6.41 18l6-6-6-6zm6 0L11 7.41 15.58 12 11 " + "16.59 12.41 18l6-6-6-6z");
    }

    static Node outline() {
        return of("M4 10.5c-.83 0-1.5.67-1.5 1.5s.67 1.5 1.5 1.5 1.5-.67 1.5-1.5-.67-1.5-1.5-1.5zm0-"
                + "6c-.83 0-1.5.67-1.5 1.5S3.17 7.5 4 7.5 5.5 6.83 5.5 6 4.83 4.5 4 4.5zm0 12c-.83 0-"
                + "1.5.68-1.5 1.5s.68 1.5 1.5 1.5 1.5-.68 1.5-1.5-.67-1.5-1.5-1.5zM7 19h14v-2H7v2zm0-"
                + "6h14v-2H7v2zm0-8v2h14V5H7z");
    }

    static Node warning() {
        return line("M8 2.2L14.6 13.4H1.4zM8 6.8v3M8 11.6v.2");
    }

    static Node splitVertical() {
        return line(
                "M3.5 3.0h9.0a1.5 1.5 0 0 1 1.5 1.5v7.0a1.5 1.5 0 0 1 -1.5 1.5h-9.0a1.5 1.5 0 0 1 -1.5 -1.5v-7.0a1.5 1.5 0 0 1 1.5 -1.5zM8 3v10");
    }

    static Node splitHorizontal() {
        return line(
                "M3.5 3.0h9.0a1.5 1.5 0 0 1 1.5 1.5v7.0a1.5 1.5 0 0 1 -1.5 1.5h-9.0a1.5 1.5 0 0 1 -1.5 -1.5v-7.0a1.5 1.5 0 0 1 1.5 -1.5zM2 8h12");
    }

    static Node pin() {
        return line("M9.5 2l4.5 4.5-2.6.6-2.5 2.5.3 3.4-2.7-2.7L3 14M6.5 7.3L4 4.8l3-.5z");
    }

    static Node about() {
        return line("M1.7000000000000002 8.0a6.3 6.3 0 1 0 12.6 0a6.3 6.3 0 1 0 -12.6 0M8 7.4V11M8 5.1v.2");
    }

    /** Markdown view: Preview only (Material "visibility" — eye). */
    static Node previewOnly() {
        return of("M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-"
                + "11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 "
                + "1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z");
    }

    /** A globe (outline, equator, two parallels and a meridian) — the HTML Live Preview "open in browser" control. */
    static Node htmlPreview() {
        return line("M1.8 8a6.2 6.2 0 1 0 12.4 0a6.2 6.2 0 1 0 -12.4 0M1.8 8h12.4M2.9 4.8h10.2M2.9 11.2h10.2"
                + "M8 1.8a2.9 6.2 0 1 0 0 12.4a2.9 6.2 0 1 0 0 -12.4");
    }

    /** A compass (Material "explore") — Safari. */
    static Node browserSafari() {
        return of(
                "M12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1c.61 0 1.1-.49 1.1-1.1s-.49-1.1-1.1-1.1zM12 2C6.48 2 2 6.4"
                        + "8 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19z");
    }

    /** The Google Chrome logo (Simple Icons, CC0). */
    static Node browserChrome() {
        return of(
                "M12 0C8.21 0 4.831 1.757 2.632 4.501l3.953 6.848A5.454 5.454 0 0 1 12 6.545h10.691A12 12 0 0 0 12 0zM1.9"
                        + "31 5.47A11.943 11.943 0 0 0 0 12c0 6.012 4.42 10.991 10.189 11.864l3.953-6.847a5.45 5.45 0 0 1-6.865-2.2"
                        + "9zm13.342 2.166a5.446 5.446 0 0 1 1.45 7.09l.002.001h-.002l-5.344 9.257c.206.01.413.016.621.016 6.627 0 "
                        + "12-5.373 12-12 0-1.54-.29-3.011-.818-4.364zM12 16.364a4.364 4.364 0 1 1 0-8.728 4.364 4.364 0 0 1 0 8.72"
                        + "8Z");
    }

    /** The Firefox logo (Simple Icons, CC0). */
    static Node browserFirefox() {
        return of(
                "M8.824 7.287c.008 0 .004 0 0 0zm-2.8-1.4c.006 0 .003 0 0 0zm16.754 2.161c-.505-1.215-1.53-2.528-2.333-2."
                        + "943.654 1.283 1.033 2.57 1.177 3.53l.002.02c-1.314-3.278-3.544-4.6-5.366-7.477-.091-.147-.184-.292-.273-"
                        + ".446a3.545 3.545 0 01-.13-.24 2.118 2.118 0 01-.172-.46.03.03 0 00-.027-.03.038.038 0 00-.021 0l-.006.00"
                        + "1a.037.037 0 00-.01.005L15.624 0c-2.585 1.515-3.657 4.168-3.932 5.856a6.197 6.197 0 00-2.305.587.297.297"
                        + " 0 00-.147.37c.057.162.24.24.396.17a5.622 5.622 0 012.008-.523l.067-.005a5.847 5.847 0 011.957.222l.095."
                        + "03a5.816 5.816 0 01.616.228c.08.036.16.073.238.112l.107.055a5.835 5.835 0 01.368.211 5.953 5.953 0 012.0"
                        + "34 2.104c-.62-.437-1.733-.868-2.803-.681 4.183 2.09 3.06 9.292-2.737 9.02a5.164 5.164 0 01-1.513-.292 4."
                        + "42 4.42 0 01-.538-.232c-1.42-.735-2.593-2.121-2.74-3.806 0 0 .537-2 3.845-2 .357 0 1.38-.998 1.398-1.287"
                        + "-.005-.095-2.029-.9-2.817-1.677-.422-.416-.622-.616-.8-.767a3.47 3.47 0 00-.301-.227 5.388 5.388 0 01-.0"
                        + "32-2.842c-1.195.544-2.124 1.403-2.8 2.163h-.006c-.46-.584-.428-2.51-.402-2.913-.006-.025-.343.176-.389.2"
                        + "06-.406.29-.787.616-1.136.974-.397.403-.76.839-1.085 1.303a9.816 9.816 0 00-1.562 3.52c-.003.013-.11.487"
                        + "-.19 1.073-.013.09-.026.181-.037.272a7.8 7.8 0 00-.069.667l-.002.034-.023.387-.001.06C.386 18.795 5.593 "
                        + "24 12.016 24c5.752 0 10.527-4.176 11.463-9.661.02-.149.035-.298.052-.448.232-1.994-.025-4.09-.753-5.844z");
    }

    /** The Microsoft Edge logo (Simple Icons, CC0). */
    static Node browserEdge() {
        return of(
                "M21.86 17.86q.14 0 .25.12.1.13.1.25t-.11.33l-.32.46-.43.53-.44.5q-.21.25-.38.42l-.22.23q-.58.53-1.34 1.0"
                        + "4-.76.51-1.6.91-.86.4-1.74.64t-1.67.24q-.9 0-1.69-.28-.8-.28-1.48-.78-.68-.5-1.22-1.17-.53-.66-.92-1.44-"
                        + ".38-.77-.58-1.6-.2-.83-.2-1.67 0-1 .32-1.96.33-.97.87-1.8.14.95.55 1.77.41.82 1.02 1.5.6.68 1.38 1.21.78"
                        + ".54 1.64.9.86.36 1.77.56.92.2 1.8.2 1.12 0 2.18-.24 1.06-.23 2.06-.72l.2-.1.2-.05zm-15.5-1.27q0 1.1.27 2"
                        + ".15.27 1.06.78 2.03.51.96 1.24 1.77.74.82 1.66 1.4-1.47-.2-2.8-.74-1.33-.55-2.48-1.37-1.15-.83-2.08-1.9-"
                        + ".92-1.07-1.58-2.33T.36 14.94Q0 13.54 0 12.06q0-.81.32-1.49.31-.68.83-1.23.53-.55 1.2-.96.66-.4 1.35-.66."
                        + "74-.27 1.5-.39.78-.12 1.55-.12.7 0 1.42.1.72.12 1.4.35.68.23 1.32.57.63.35 1.16.83-.35 0-.7.07-.33.07-.6"
                        + "5.23v-.02q-.63.28-1.2.74-.57.46-1.05 1.04-.48.58-.87 1.26-.38.67-.65 1.39-.27.71-.42 1.44-.15.72-.15 1.3"
                        + "8zM11.96.06q1.7 0 3.33.39 1.63.38 3.07 1.15 1.43.77 2.62 1.93 1.18 1.16 1.98 2.7.49.94.76 1.96.28 1 .28 "
                        + "2.08 0 .89-.23 1.7-.24.8-.69 1.48-.45.68-1.1 1.22-.64.53-1.45.88-.54.24-1.11.36-.58.13-1.16.13-.42 0-.97"
                        + "-.03-.54-.03-1.1-.12-.55-.1-1.05-.28-.5-.19-.84-.5-.12-.09-.23-.24-.1-.16-.1-.33 0-.15.16-.35.16-.2.35-."
                        + "5.2-.28.36-.68.16-.4.16-.95 0-1.06-.4-1.96-.4-.91-1.06-1.64-.66-.74-1.52-1.28-.86-.55-1.79-.89-.84-.3-1."
                        + "72-.44-.87-.14-1.76-.14-1.55 0-3.06.45T.94 7.55q.71-1.74 1.81-3.13 1.1-1.38 2.52-2.35Q6.68 1.1 8.37.58q1"
                        + ".7-.52 3.58-.52Z");
    }

    /**
     * The Maven feather (Material Design Icons "feather", Apache-2.0).
     *
     * <p>Deliberately <em>not</em> the official Simple Icons "Apache Maven" mark, which this used to be:
     * that logo is a two-feather illustration whose quills are hairline strokes, and at the stripe's ~19px
     * it collapses into an unreadable blob rather than reading as a feather at all. A single bold feather
     * keeps the Maven/Apache identity legible at icon size and sits at the same visual weight as the npm,
     * Cargo, Go and Gradle glyphs beside it.
     */
    static Node maven() {
        return of("M22,2C22,2 14.36,1.63 8.34,9.88C3.72,16.21 2,22 2,22L3.94,21C5.38,18.5 6.13,17.47 7.54,16C10.07,"
                + "16.74 12.71,16.65 15,14C13,13.44 11.4,13.57 9.04,13.81C11.69,12 13.5,11.6 16,12L17,10C15.2,9.66 14,"
                + "9.63 12.22,10.04C14.19,8.65 15.56,7.87 18,8L19.21,6.07C17.65,5.96 16.71,6.13 14.92,6.57C16.53,5.11 "
                + "18,4.45 20.14,4.32C20.14,4.32 21.19,2.43 22,2Z");
    }

    /**
     * A leaf (Material Design Icons' {@code leaf}, Apache-2.0), for the Spring Boot tool window: a generic sign of
     * growth, not Spring's own mark.
     */
    static Node springBoot() {
        return of("M17,8C8,10 5.9,16.17 3.82,21.34L5.71,22L6.66,19.7C7.14,19.87 7.64,20 8,20C19,20 22,3 22,3C21,5 "
                + "14,5.25 9,6.25C4,7.25 2,11.5 2,13.5C2,15.5 3.75,17.25 3.75,17.25C7,8 17,8 17,8Z");
    }

    /** The npm logo (Simple Icons, CC0). */
    static Node npm() {
        return of("M1.763 0C.786 0 0 .786 0 1.763v20.474C0 23.214.786 24 1.763 24h20.474c.977 0 1.763-.786 1.763-1"
                + ".763V1.763C24 .786 23.214 0 22.237 0zM5.13 5.323l13.837.019-.009 13.836h-3.464l.01-10.382h-3.456L1"
                + "2.04 19.17H5.113z");
    }

    /** A shipping box/package glyph (Material "inventory_2") for the Cargo (Rust) build tool. */
    static Node cargo() {
        return of("M20 2H4c-1.1 0-2 .9-2 2v3.01c0 .72.43 1.34 1 1.69V20c0 1.1.9 2 2 2h14c1.1 0 2-.9 "
                + "2-2V8.7c.57-.35 1-.97 1-1.69V4c0-1.1-.9-2-2-2zm-5 12H9v-2h6v2zm5-7H4V4l16-.02V7z");
    }

    /** A running-figure glyph (Material "directions_run") for the Go build tool ("go"/speed). */
    static Node go() {
        return of("M13.49 5.48c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm-3.6 13.9l1-4.4 2.1 2v6h2v-7.5l"
                + "-2.1-2 .6-3c1.3 1.5 3.3 2.5 5.5 2.5v-2c-1.9 0-3.5-1-4.3-2.4l-1-1.6c-.4-.6-1-1-1.7-1-.3 "
                + "0-.5.1-.8.1l-5.2 2.2v4.7h2v-3.4l1.8-.7-1.6 8.1-4.9-1-.4 2 7 1.4z");
    }

    /** A stacked-layers glyph (Material "layers") for the Gradle build tool (assemble/build). */
    static Node gradle() {
        return of("M11.99 18.54l-7.37-5.73L3 14.07l9 7 9-7-1.63-1.27-7.38 5.74zM12 16l7.36-5.73L21 9l-9-7-9 "
                + "7 1.63 1.27L12 16z");
    }

    /** Material "category" (outlined shapes) for the sbt build tool. */
    static Node sbt() {
        return of(
                "M12 2l-5.5 9h11L12 2zm0 3.84L13.93 9h-3.87L12 5.84zM17.5 13c-2.49 0-4.5 2.01-4.5 4.5s2.01 4.5 4.5 4.5 "
                        + "4.5-2.01 4.5-4.5-2.01-4.5-4.5-4.5zm0 7a2.5 2.5 0 0 1 0-5 2.5 2.5 0 0 1 0 5zM3 21.5h8v-8H3v8zm2-6h4v4H5v-4z");
    }

    /** Material "donut_large" (a millstone) for the Mill build tool. */
    static Node mill() {
        return of("M11 5.08V2c-5 .5-9 4.81-9 10s4 9.5 9 10v-3.08c-3-.48-6-3.4-6-6.92s3-6.44 6-6.92zM18.97 11H22c-.47-5"
                + "-4-8.53-9-9v3.08C16 5.51 18.54 8 18.97 11zM13 18.92V22c5-.47 8.53-4 9-9h-3.03c-.43 3-2.97 5.49-5.97 "
                + "5.92z");
    }

    /** The Scala mark (Simple Icons, CC0, as the file icon uses) for the Scala CLI build tool. */
    static Node scalaCli() {
        return of("M4.589 24c4.537 0 13.81-1.516 14.821-3v-5.729c-.957 1.408-10.284 2.912-14.821 2.912V24zM4.589 1"
                + "6.365c4.537 0 13.81-1.516 14.821-3V7.636c-.957 1.408-10.284 2.912-14.821 2.912v5.817zM4.589 8"
                + ".729c4.537 0 13.81-1.516 14.821-3V0C18.453 1.408 9.126 2.912 4.589 2.912v5.817z");
    }

    /** A braces glyph (Material "data_object") for the Clojure CLI build tool (deps.edn: data, not code). */
    static Node clojureCli() {
        return of("M4 7v2c0 .55-.45 1-1 1H2v4h1c.55 0 1 .45 1 1v2c0 1.65 1.35 3 3 3h3v-2H7c-.55 0-1-.45-1-1v-2c0"
                + "-1.3-.84-2.42-2-2.83v-.34C5.16 11.42 6 10.3 6 9V7c0-.55.45-1 1-1h3V4H7C5.35 4 4 5.35 4 7zm17 3c-.55"
                + " 0-1-.45-1-1V7c0-1.65-1.35-3-3-3h-3v2h3c.55 0 1 .45 1 1v2c0 1.3.84 2.42 2 2.83v.34c-1.16.41-2 1.52"
                + "-2 2.83v2c0 .55-.45 1-1 1h-3v2h3c1.65 0 3-1.35 3-3v-2c0-.55.45-1 1-1h1v-4h-1z");
    }

    /** A leaf glyph (Material "eco") for the Leiningen build tool. */
    static Node leiningen() {
        return of("M6.05 8.05c-2.73 2.73-2.73 7.15-.02 9.88 1.47-3.4 4.09-6.24 7.36-7.93-2.77 2.34-4.71 5.61-5.39"
                + " 9.32 2.6 1.23 5.8.78 7.95-1.37C19.43 14.47 20 4 20 4S9.53 4.57 6.05 8.05z");
    }

    /** A lightning-bolt glyph (Material "bolt") for the Babashka build tool (fast-starting scripts). */
    static Node babashka() {
        return of("M11 21h-1l1-7H7.5c-.58 0-.57-.32-.38-.66.19-.34.05-.08.07-.12C8.48 10.94 10.42 7.54 13 3h1l-1"
                + " 7h3.5c.49 0 .56.33.47.51l-.07.15C12.96 17.55 11 21 11 21z");
    }

    /** Material "edit" (pencil) — rename / edit-note context-menu items. */
    static Node edit() {
        return of("M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-"
                + "2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z");
    }

    /** Material "arrow_upward" — "Move Up" context-menu item. */
    static Node arrowUp() {
        return of("M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z");
    }

    /** Material "arrow_downward" — "Move Down" context-menu item. */
    static Node arrowDown() {
        return of("M20 12l-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z");
    }

    /**
     * UI Kit line "plus" — New Branch, on the Git menu and in the branch dropdown.
     *
     * <p>The dropdown used to spell this as a fullwidth {@code ＋} at the head of the label, which a real
     * icon column makes redundant. Mapping the command to a plus rather than to the generic git node keeps
     * that distinction and gives it to the menu too, where New Branch was drawn identically to Switch
     * Branch.
     */
    static Node plus() {
        return line("M8 3.4v9.2M3.4 8h9.2");
    }

    /**
     * UI Kit line "IDE window": a window with code brackets in it — the ADE's Show IDE window, the way back to the
     * editor (docs/ade-ui-design.md, "Visual system").
     */
    static Node ideWindow() {
        return line("M2.5 3.5h11v9h-11zM2.5 6h11M6.6 7.9L5 9.4l1.6 1.5M9.4 7.9L11 9.4l-1.6 1.5");
    }

    /** Material "check" / done — "Resolve" note context-menu item. */
    static Node check() {
        return line("M3 8.6l3.2 3.2L13 4.6");
    }

    /** UI Kit line "minus" — zoom out on the Project Map's zoom bar (the pair of {@link #plus()}). */
    static Node minus() {
        return line("M3.4 8h9.2");
    }

    /** Four inward-facing corners — "fit everything in view" on the Project Map's zoom bar. */
    static Node fitView() {
        return line("M2.5 6V2.5H6M10 2.5h3.5V6M13.5 10v3.5H10M6 13.5H2.5V10");
    }

    /** A crosshair — "centre the selection" on the Project Map's zoom bar. */
    static Node centerView() {
        return line("M8 1.8v3M8 11.2v3M1.8 8h3M11.2 8h3M6 8a2 2 0 1 0 4 0a2 2 0 1 0-4 0");
    }

    /** A target: a ring with ticks round a dot — "Reveal active file" beside the Project Map's breadcrumb. */
    static Node locateFile() {
        return line("M8 1.4v2.4M8 12.2v2.4M1.4 8h2.4M12.2 8h2.4M3.8 8a4.2 4.2 0 1 0 8.4 0a4.2 4.2 0 1 0-8.4 0"
                + "M7 8a1 1 0 1 0 2 0a1 1 0 1 0-2 0");
    }

    /** A counter-clockwise arrow — "reset the view" on the Project Map's zoom bar. */
    static Node resetView() {
        return line("M3.2 8a4.8 4.8 0 1 0 1.5-3.5M3.2 2.6v2.5h2.5");
    }

    /** Three dots — an overflow ("more options") menu button. */
    static Node more() {
        return line("M2.7 8a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0M7.2 8a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0"
                + "M11.7 8a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0");
    }

    /** Soft wrap: two lines, the second bending back under the first — the response view's Wrap toggle. */
    static Node wrap() {
        return line("M2 4h12M2 8h9a2 2 0 0 1 0 4H8M9.5 10.5L8 12l1.5 1.5M2 12h3");
    }

    /** A frame with an arrow out of its corner — open the response in an editor tab. */
    static Node openInTab() {
        return line("M9 2h5v5M14 2L8 8M12 9.5V13a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1h3.5");
    }

    /** Material "remove" (minus) — "Unstage" git context-menu item. */
    static Node remove() {
        return of("M19 13H5v-2h14v2z");
    }

    // ---- The Project Map's options (⋯) menu --------------------------------------------------------------

    /** A magnifier holding a plus: Zoom In, of the text or of the whole interface. */
    static Node zoomIn() {
        return line("M2.5 7a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0-9 0M10.2 10.2l3.6 3.6M5.2 7h3.6M7 5.2v3.6");
    }

    /** A magnifier holding a minus: Zoom Out. */
    static Node zoomOut() {
        return line("M2.5 7a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0-9 0M10.2 10.2l3.6 3.6M5.2 7h3.6");
    }

    /** A magnifier holding an equals sign — the Map's "Keep current zoom" when a column opens. */
    static Node keepZoom() {
        return line("M2.5 7a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0-9 0M10.2 10.2l3.6 3.6M5.2 6h3.6M5.2 8h3.6");
    }

    /** Two columns with an arrow from the first into the second — the Map's "Focus new column". */
    static Node focusNewColumn() {
        return line("M2 3h3.5v10H2zM10.5 3H14v10h-3.5zM6.5 8h2.8M7.9 6.6L9.3 8 7.9 9.4");
    }

    /** A pointer — the Map's "Single-click opens files". */
    static Node pointer() {
        return line("M4 2.2v10.3l2.7-2.5 1.8 4 1.7-.8-1.8-3.9h3.8z");
    }

    /** A folder with two chevrons inside — the Map's "Compact folder chains" (a/b/c drawn as one column). */
    static Node compactChains() {
        return line("M1.5 3.5h4.2l1.5 2h7.3v7H1.5zM5.2 7.6l1.4 1.4-1.4 1.4M8.4 7.6l1.4 1.4-1.4 1.4");
    }

    /** Close-set lines with arrows pressing in from above and below — the Map's "Compact rows". */
    static Node compactRows() {
        return line("M2.5 6h11M2.5 8h11M2.5 10h11M8 1.6v2.4M6.8 2.8 8 4l1.2-1.2M8 14.4V12M6.8 13.2 8 12l1.2 1.2");
    }

    /** An open eye — the Activity tab's file watcher. */
    static Node watch() {
        return line(
                "M1.5 8s2.4-4.3 6.5-4.3S14.5 8 14.5 8s-2.4 4.3-6.5 4.3S1.5 8 1.5 8zM6 8a2 2 0 1 0 4 0a2 2 0 1 0-4 0");
    }

    /** A chip with pins on four sides — a process in the Activity tab that is no other kind. */
    static Node process() {
        return line("M4.5 4.5h7v7h-7zM6.5 2v2.5M9.5 2v2.5M6.5 11.5V14M9.5 11.5V14M2 6.5h2.5M2 9.5h2.5M11.5 6.5H14"
                + "M11.5 9.5H14");
    }

    /** A struck-through eye — the Map's "Hide ignored and generated". */
    static Node hidden() {
        return line("M1.5 8s2.4-4.3 6.5-4.3S14.5 8 14.5 8s-2.4 4.3-6.5 4.3S1.5 8 1.5 8z"
                + "M6 8a2 2 0 1 0 4 0a2 2 0 1 0-4 0M2.5 2.5l11 11");
    }

    /** {@link #notes()} struck through — the Map's "Hide all open Personal Notes". */
    static Node notesHidden() {
        return line("M3 2.5h10v8l-3 3H3zM10 13.5v-3h3M14.2 1.8L1.8 14.2");
    }

    /** A page with a tick — the Map's "Always select opened file". */
    static Node fileSelected() {
        return line("M4.5 2.5h4.6l2.9 2.9v8.1h-7.5zM9.1 2.5v2.9h2.9M6.2 9.6l1.4 1.4 2.6-2.6");
    }

    /** One stem branching in two — the Map's Flow (which way the columns grow). */
    static Node flow() {
        return line("M1.8 8h4.2M6 8c2.2 0 1.8-4 4-4h3.5M6 8c2.2 0 1.8 4 4 4h3.5M12 2.5 13.5 4 12 5.5M12 10.5l1.5 1.5"
                + "-1.5 1.5");
    }

    /** Three bars rising from a baseline — the Map's Code Metrics card. */
    static Node metrics() {
        return line("M2 13.5h12M3.5 13.5v-4h2.5v4M7 13.5V6h2.5v7.5M10.5 13.5V3h2.5v10.5");
    }

    /** A box with boxes on its four sides joined to it — the Map's Symbol Graph card. */
    static Node symbolGraph() {
        return line(
                "M6 6.5h4v3H6zM1 7h2.5v2H1zM12.5 7H15v2h-2.5zM7 1h2v2H7zM7 13h2v2H7zM3.5 8H6M10 8h2.5M8 3v3.5M8 9.5V13");
    }

    /** A page with a folded corner and lines of text — the Map's Documentation card. */
    static Node documentation() {
        return line("M3.5 1.5h6l3 3v10h-9zM9.5 1.5v3h3M5.5 7.5h5M5.5 9.5h5M5.5 11.5h3");
    }

    /** One box joined to two on its right — the Map's Dependencies card. */
    static Node dependencies() {
        return line("M1.5 6.5h4v3h-4zM10.5 2.5h4v3h-4zM10.5 10.5h4v3h-4zM5.5 8c2.5 0 2.5-4 5-4M5.5 8c2.5 0 2.5 4 5 4");
    }

    /** Four panes of a dashboard — the Map's Project overview card. */
    static Node overview() {
        return line("M2.5 2.5h4.5v6H2.5zM9 2.5h4.5v3.5H9zM9 8h4.5v5.5H9zM2.5 10.5h4.5v3H2.5z");
    }

    /** Two cards, one laid over the other — the Map's Open cards. */
    static Node cards() {
        return line("M2.5 5.5h8v8h-8zM5.5 5.5v-3h8v8h-3");
    }

    /** Two cards side by side, clear of each other — the Map's Tidy Cards. */
    static Node tidyCards() {
        return line("M2 3.5h5v9h-5zM9 3.5h5v9h-5");
    }

    /** A card with arrows pushing out from it — the Map's Push cards aside. */
    static Node pushAside() {
        return line("M5.5 5.5h5v5h-5zM8 1.5v2.5M6.5 3l1.5 1.5 1.5-1.5M8 14.5v-2.5M6.5 13l1.5-1.5 1.5 1.5");
    }

    /** A card with an arrow from a card below it — the Map's Show Callers as Cards (the debugger's frame chain). */
    static Node callerCards() {
        return line("M2.5 2h7v5h-7zM6.5 14h7v-5h-7zM10 9V5.5M8.5 7l1.5-1.5 1.5 1.5");
    }

    /** Four cards in a grid — the Map's Gather Cards. */
    static Node gatherCards() {
        return line("M2.5 2.5h4.5v4.5h-4.5zM9 2.5h4.5v4.5h-4.5zM2.5 9h4.5v4.5h-4.5zM9 9h4.5v4.5h-4.5z");
    }

    /** Chevrons closing in on a line — the Map's Collapse All (every column folds back). */
    static Node collapseAll() {
        return line("M2.5 5l3 3-3 3M13.5 5l-3 3 3 3M8 2.5v11");
    }

    /** Three stacked layers — the Map's Working sets (saved views of it). */
    static Node layers() {
        return line("M8 2l6 3-6 3-6-3zM2 8l6 3 6-3M2 11l6 3 6-3");
    }

    /** A winding route between two stops — the Map's Trails (guided tours). */
    static Node trail() {
        return line("M2.5 12.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0M10.5 3.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0"
                + "M5.5 12.5h4a2 2 0 0 0 0-4h-3a2 2 0 0 1 0-4h4");
    }

    /** A page with a down arrow — export a document (the Map's PDF…). */
    static Node exportDocument() {
        return line("M4.5 2.5h4.6l2.9 2.9v8.1h-7.5zM9.1 2.5v2.9h2.9M8.25 6.8v4.6M6.5 9.7l1.75 1.75L10 9.7");
    }

    /** A paper clip: attach files (the ADE composer's Attach files…, its clip alone on a short bar). */
    static Node attach() {
        return line("M10.6 4.6v6.1a2.6 2.6 0 0 1-5.2 0V3.9a1.7 1.7 0 0 1 3.4 0v6.6a.8.8 0 0 1-1.6 0V5.2");
    }

    /** A picture: frame, hills and sun — export an image (the Map's Export ▸ PNG / SVG). */
    static Node image() {
        return line("M2.5 3h11v10h-11zM2.5 11l3.5-3.5 2.5 2.5 2-2 3 3M10 5.8a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0");
    }

    // ---- The ADE's row menus (sessions list, panes) ------------------------------------------------------

    /** {@link #pin()} struck through — Unpin a chat. */
    static Node unpin() {
        return line("M9.5 2l4.5 4.5-2.6.6-2.5 2.5.3 3.4-2.7-2.7L3 14M6.5 7.3L4 4.8l3-.5zM1.8 1.8l12.4 12.4");
    }

    /** A box with its lid and an arrow down into it — Archive a chat. */
    static Node archive() {
        return line("M2 3h12v3H2zM3 6v7.5h10V6M8 7.6v4.2M6.3 10.1L8 11.8l1.7-1.7");
    }

    /** {@link #archive()} with the arrow coming out — Unarchive a chat. */
    static Node unarchive() {
        return line("M2 3h12v3H2zM3 6v7.5h10V6M8 11.8V7.6M6.3 9.3L8 7.6l1.7 1.7");
    }

    /** A closed envelope — Mark as Unread. */
    static Node markUnread() {
        return line("M2 3.5h12v9H2zM2 3.5l6 4.5 6-4.5");
    }

    /** An open envelope — Mark as Read. */
    static Node markRead() {
        return line("M2 6.5L8 2.5l6 4v7H2zM2 6.5l6 4 6-4");
    }

    /**
     * A tick in a circle — Mark as Done. Not the bare {@link #check()}: in a menu that is where a ticked check item
     * draws its tick, so a row with it would read as already on.
     */
    static Node markDone() {
        return line("M2 8a6 6 0 1 0 12 0a6 6 0 1 0-12 0M5.3 8.2l1.9 1.9 3.6-3.8");
    }

    /** A struck-through circle — Mark as Not Done (the pair of {@link #markDone()}). */
    static Node markNotDone() {
        return line("M2 8a6 6 0 1 0 12 0a6 6 0 1 0-12 0M3.8 3.8l8.4 8.4");
    }

    /** A line forking off a trunk — a side session, started from a chat. */
    static Node sideSession() {
        return line("M4.5 2v12M4.5 5.5c0 2.5 2 3.5 4.5 3.5h4M11 7l2 2-2 2");
    }

    /** A chevron pointing down — Expand a folded heading, Show side sessions. */
    static Node expand() {
        return line("M4 6l4 4 4-4");
    }

    /** A chevron pointing up — Collapse a heading, Hide side sessions. */
    static Node collapse() {
        return line("M4 10l4-4 4 4");
    }

    /** A paper plane — send (the ADE diff's Send comments to the agent). */
    static Node send() {
        return line("M14 2L2 7l5 2 2 5zM7 9l7-7");
    }
}
