package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.base.PathDisplay;
import com.editora.config.Project;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The first-run screen's recent projects (ADE vs Claude Code Desktop, G18; docs/ade-ui-design.md, the Empty artboard):
 * while the ADE has no session at all, its empty state lists the IDE's recent projects, up to {@link #MAX}, most
 * recent first, each with its folder and branch, to start a session in, then Other folder…. Each row is a button the
 * keyboard reaches with Tab; the digits 1–9 press the numbered rows, typed with no modifier (WELC-08), and each row's
 * accessible text says its project, folder and branch. The order is the Welcome page's (WelcomeText): projects by
 * their most recently opened files, then the rest, a project whose folder is gone left out. The folders and branches
 * are read off the FX thread. FX thread.
 */
final class AdeRecentProjects {

    /** Most projects listed: with Other folder… and New project…, the nine digits. */
    static final int MAX = 7;

    /** Reads a project's branch ("" for none, or not a Git folder; tests answer at once). Any thread; blocking. */
    static volatile Function<Path, String> readBranch = AdeRecentProjects::branchOf;

    /** Whether a project's folder is there (tests answer at once). Any thread; blocking. */
    static volatile Predicate<Path> folderThere = Files::isDirectory;

    /** One project of the list: its name, folder and branch ("" when none). */
    record Row(String name, Path root, String branch) {}

    private AdeRecentProjects() {}

    /**
     * The projects to list, most recent first: ordered by {@code recentFiles} (a project's newest file first), then the
     * rest in the IDE's order; a project with no folder, or whose folder {@code there} says is gone, is left out; at
     * most {@link #MAX}. Pure but for {@code there}.
     */
    static List<Project> recent(List<Project> projects, List<Path> recentFiles, Predicate<Path> there) {
        List<Project> known = projects.stream()
                .filter(p -> !p.root().isBlank() && !p.id().isEmpty())
                .toList();
        List<Project> out = new ArrayList<>();
        for (Project p : WelcomeText.recentProjects(
                known,
                recentFiles,
                file -> RecentProject.containing(file, known).orElse(null))) {
            Path root = p.rootPath();
            if (root != null && there.test(root)) {
                out.add(p);
                if (out.size() == MAX) {
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Works out the rows off the FX thread: {@link #recent} with the folders checked, then each one's branch; {@code
     * then} gets them on the FX thread.
     */
    static void load(List<Project> projects, List<Path> recentFiles, Consumer<List<Row>> then) {
        Predicate<Path> there = folderThere;
        Function<Path, String> branch = readBranch;
        java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> {
                            List<Row> rows = new ArrayList<>();
                            for (Project p : recent(projects, recentFiles, there)) {
                                Path root = java.util.Objects.requireNonNull(p.rootPath());
                                String b;
                                try {
                                    b = branch.apply(root);
                                } catch (RuntimeException e) {
                                    b = "";
                                }
                                rows.add(new Row(p.name(), root, b == null ? "" : b));
                            }
                            return rows;
                        },
                        com.editora.process.BlockingTasks.named("ade-recent-projects"))
                .exceptionally(failure -> List.of())
                .thenAccept(rows -> Platform.runLater(() -> then.accept(rows == null ? List.of() : rows)));
    }

    /** {@code root}'s branch checked out; "" when it is in no Git repository, or HEAD is detached. Blocking. */
    static String branchOf(Path root) {
        if (!AdeWorktrees.inGitRepo(root)) {
            return ""; // no git process for a folder with no repository
        }
        com.editora.process.ProcessRunner.Result head =
                AdeWorktrees.SYSTEM.run(root, false, "symbolic-ref", "--short", "-q", "HEAD");
        return head.ok() ? head.out().strip() : "";
    }

    /**
     * The section: its heading, a button per row (numbered 1–{@link #MAX}), then Other folder… and New project…
     * (numbered after them). {@code pick} gets a row's folder, {@code other} runs for Other folder…, {@code newProject}
     * for New project…. The digits press the rows while the keyboard is in the section.
     */
    static VBox section(List<Row> rows, Consumer<Path> pick, Runnable other, Runnable newProject) {
        Label heading = new Label(tr("ade.recent.title"));
        heading.getStyleClass().add("ade-recent-title");
        VBox list = UiZoom.spacing(new VBox(), 2);
        list.getStyleClass().add("ade-recent-list");
        List<Button> numbered = new ArrayList<>();
        String home = System.getProperty("user.home", "");
        for (Row row : rows) {
            Button b = row(numbered.size() + 1, row, home);
            b.setOnAction(e -> pick.accept(row.root()));
            numbered.add(b);
            list.getChildren().add(b);
        }
        Button folder = new Button();
        folder.getStyleClass().addAll("flat", "ade-recent-row", "ade-recent-other");
        folder.setGraphic(line(numbered.size() + 1, tr("ade.recent.other"), null));
        folder.setAccessibleText(tr("ade.recent.otherAccessible"));
        folder.setMaxWidth(Double.MAX_VALUE);
        folder.setAlignment(Pos.CENTER_LEFT);
        folder.setOnAction(e -> other.run());
        numbered.add(folder);
        list.getChildren().add(folder);
        Button made = new Button();
        made.getStyleClass().addAll("flat", "ade-recent-row", "ade-recent-other");
        made.setGraphic(line(numbered.size() + 1, tr("ade.recent.newProject"), null));
        made.setAccessibleText(tr("ade.recent.newProjectAccessible"));
        made.setMaxWidth(Double.MAX_VALUE);
        made.setAlignment(Pos.CENTER_LEFT);
        made.setOnAction(e -> newProject.run());
        numbered.add(made);
        list.getChildren().add(made);
        VBox section = UiZoom.spacing(new VBox(heading, list), 6);
        section.getStyleClass().add("ade-recent");
        UiZoom.maxWidth(section, 560);
        section.setMinWidth(0);
        section.setAlignment(Pos.TOP_LEFT);
        // WELC-08: a digit typed with no modifier presses its row; Enter, Space and chords are left alone.
        section.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            Button hit = digit(e, numbered);
            if (hit != null) {
                e.consume();
                hit.fire();
            }
        });
        return section;
    }

    /** The row {@code e}'s digit numbers, when it is one typed with no modifier; null otherwise. */
    static @Nullable Button digit(KeyEvent e, List<Button> numbered) {
        if (e.isControlDown() || e.isAltDown() || e.isMetaDown() || e.isShortcutDown()) {
            return null;
        }
        String c = e.getCharacter();
        if (c == null || c.length() != 1 || c.charAt(0) < '1' || c.charAt(0) > '9') {
            return null;
        }
        int at = c.charAt(0) - '1';
        return at < numbered.size() ? numbered.get(at) : null;
    }

    /** A project's button: its digit, its name, and under it its folder (home as {@code ~}) and branch. */
    private static Button row(int n, Row row, String home) {
        String where = PathDisplay.collapseHome(row.root().toString(), home);
        String detail = row.branch().isEmpty() ? where : tr("ade.recent.detail", where, row.branch());
        Button b = new Button();
        b.getStyleClass().addAll("flat", "ade-recent-row");
        b.setGraphic(line(n, row.name(), detail));
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setMnemonicParsing(false);
        b.setAccessibleText(
                row.branch().isEmpty()
                        ? tr("ade.recent.accessible", row.name(), where)
                        : tr("ade.recent.accessibleBranch", row.name(), where, row.branch()));
        b.setUserData(row.root());
        return b;
    }

    /** A row's content: {@code n} in its own column, then {@code name} over {@code detail} (none: the name alone). */
    private static Node line(int n, String name, @Nullable String detail) {
        Label digit = new Label(Integer.toString(n));
        digit.getStyleClass().add("ade-recent-digit");
        digit.setMinWidth(Region.USE_PREF_SIZE);
        Label title = new Label(name);
        title.getStyleClass().add("ade-recent-name");
        title.setMnemonicParsing(false);
        VBox text = new VBox(title);
        if (detail != null) {
            Label sub = new Label(detail);
            sub.getStyleClass().add("ade-recent-detail");
            sub.setMnemonicParsing(false);
            text.getChildren().add(sub);
        }
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox box = UiZoom.spacing(new HBox(digit, text), 10);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }
}
