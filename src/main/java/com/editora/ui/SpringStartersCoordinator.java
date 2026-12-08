package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.build.SpringBoot;
import com.editora.build.SpringBootVersion;
import com.editora.build.SpringInitializr;
import com.editora.build.SpringStarters;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * <b>Spring Boot: Add Starters…</b> (Spring Boot plan, M5): adds Spring Initializr's starters to the build of the
 * Spring Boot project the active file is in, like IntelliJ's <i>Edit Starters</i> and VS Code's <i>Add Starters</i>.
 *
 * <p>It finds the project's {@code pom.xml}, {@code build.gradle} or {@code build.gradle.kts} and opens it, reads
 * its Spring Boot version, and asks the Initializr in Settings (start.spring.io unless another is set) what each
 * starter is for that version ({@code /dependencies}). The starters are listed as in New Spring Boot Project, those
 * the build has already ticked; the ones picked are written into the build's text as Initializr writes them, with
 * the BOMs and repositories they need ({@link SpringStarters}), and the change opens as a diff. Accepted, it goes
 * into the build file's buffer, as an undoable edit to save.
 */
final class SpringStartersCoordinator {

    /** Window hooks beyond {@link CoordinatorHost}. */
    interface Ops {
        KeymapManager keymap();

        /** Opens {@code file} (or selects its tab). */
        void openPath(Path file);

        /** Runs {@code action} once {@code file}'s text is in its buffer; never when it has no text tab. */
        void whenLoaded(Path file, Runnable action);

        /**
         * Shows the change of {@code file} from {@code before} to {@code after}, made for the reason {@code why}, as
         * a diff to accept or reject in a tab; {@code decided} hears the answer.
         */
        void reviewEdit(
                Path file, String before, String after, String why, CompletableFuture<ProposalPane.Decision> decided);
    }

    /** Who the review names as the proposer. */
    static final String PROPOSER = "Spring Initializr";

    private final CoordinatorHost host;
    private final Ops ops;
    private final SpringInitializrCoordinator initializr;
    private final Executor background;

    SpringStartersCoordinator(
            CoordinatorHost host, Ops ops, SpringInitializrCoordinator initializr, Executor background) {
        this.host = host;
        this.ops = ops;
        this.initializr = initializr;
        this.background = background;
    }

    SpringStartersCoordinator(CoordinatorHost host, Ops ops, SpringInitializrCoordinator initializr) {
        this(
                host,
                ops,
                initializr,
                task -> Thread.ofVirtual().name("spring-starters").start(task));
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("springBoot.addStarters", this::addStarters));
    }

    /** Adds starters to the build of the project the active file (else the window's project) is in. */
    void addStarters() {
        EditorBuffer active = host.activeBuffer();
        Path from = active == null ? null : active.getPath();
        Path start = from != null ? from : host.projectRoot();
        if (start == null) {
            host.setStatus(tr("springBoot.starters.noBuild"));
            return;
        }
        background.execute(() -> {
            Path build = buildOf(start);
            Platform.runLater(() -> {
                if (build == null) {
                    host.setStatus(tr("springBoot.starters.noBuild"));
                    return;
                }
                ops.openPath(build);
                ops.whenLoaded(build, () -> startersFor(build));
            });
        });
    }

    /** How many folders above a file {@link #buildOf} looks through. */
    private static final int MAX_LEVELS = 12;

    /**
     * The build file of the Spring Boot project {@code file} is in: the nearest {@code pom.xml}, {@code build.gradle}
     * or {@code build.gradle.kts} at or above it, when it or a build above it (a reactor's parent pom, a root Gradle
     * build) uses Spring Boot; null when none does. Reads files: off the FX thread.
     */
    static @Nullable Path buildOf(Path file) {
        Path dir = Files.isDirectory(file) ? file : file.getParent();
        Path nearest = null;
        for (int level = 0; dir != null && level < MAX_LEVELS; level++, dir = dir.getParent()) {
            for (String name : List.of("pom.xml", "build.gradle", "build.gradle.kts")) {
                Path candidate = dir.resolve(name);
                if (!Files.isRegularFile(candidate)) {
                    continue;
                }
                if (nearest == null) {
                    nearest = candidate;
                }
                try {
                    if (SpringBoot.usesSpringBoot(Files.readString(candidate))) {
                        return nearest;
                    }
                } catch (IOException | RuntimeException unreadable) {
                    // the next one up may say
                }
            }
            if (Files.isDirectory(dir.resolve(".git"))) {
                break; // not above the repository
            }
        }
        return null;
    }

    private @Nullable EditorBuffer bufferOf(Path file) {
        EditorBuffer[] found = {null};
        host.forEachBuffer(b -> {
            if (found[0] == null && file.equals(b.getPath())) {
                found[0] = b;
            }
        });
        return found[0];
    }

    /**
     * With {@code build}'s text in its buffer: its Spring Boot version (read from the build or what it inherits it
     * from; asked when nothing says), then what Initializr says, then the picker.
     */
    private void startersFor(Path build) {
        EditorBuffer buffer = bufferOf(build);
        SpringStarters.Kind kind = SpringStarters.Kind.of(build);
        if (buffer == null || kind == null) {
            return;
        }
        String text = buffer.text();
        background.execute(() -> {
            SpringBootVersion.Found found = SpringBootVersion.of(build, text);
            Platform.runLater(() -> {
                if (found != null) {
                    startersFor(build, kind, found.version(), found.from());
                    return;
                }
                // Never Initializr's default: a newer major's starters may not exist in this build's Boot BOM.
                host.promptText(
                        tr("dialog.springStarters.askVersion.title"),
                        tr("dialog.springStarters.askVersion.label", build.getFileName()),
                        "",
                        typed -> {
                            String v = typed == null ? "" : typed.strip();
                            if (!BOOT_VERSION.matcher(v).matches()) {
                                host.setError(tr("springBoot.starters.badVersion", v));
                                return;
                            }
                            startersFor(build, kind, v, null);
                        });
            });
        });
    }

    /** What a Spring Boot version typed in looks like: {@code 3.5.3}, {@code 4.0.0-M2}. */
    static final Pattern BOOT_VERSION = Pattern.compile("\\d+\\.\\d+(\\.\\d+)?([.\\-][\\w.\\-]+)?");

    /**
     * Initializr's starters for Boot {@code boot}, then the picker. {@code from} is the file the version was read
     * from; null when the user typed it.
     */
    private void startersFor(Path build, SpringStarters.Kind kind, String boot, @Nullable Path from) {
        String url = host.settings().getSpringInitializrUrl();
        String where = SpringInitializrCoordinator.hostOf(url);
        initializr.withMetadata(url, metadata -> {
            host.setStatus(tr("springBoot.starters.loading", where));
            background.execute(() -> {
                SpringStarters.Dependencies deps = null;
                String problem = null;
                String range = null;
                try {
                    SpringInitializrCoordinator.Response r = initializr.fetch(
                            SpringInitializr.dependencies(url, boot),
                            SpringInitializr.METADATA_ACCEPT,
                            SpringInitializr.MAX_METADATA_BYTES);
                    String body = new String(r.body(), StandardCharsets.UTF_8);
                    if (r.status() / 100 != 2) {
                        String message = SpringInitializr.errorMessage(body);
                        problem = message != null ? message : "HTTP " + r.status();
                        range = r.status() == 400 ? unsupportedRange(message) : null;
                    } else {
                        deps = SpringStarters.parse(body);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    problem = String.valueOf(e.getMessage());
                } catch (IOException | RuntimeException e) {
                    problem = SpringInitializrCoordinator.reason(e);
                }
                SpringStarters.Dependencies answer = deps;
                String why = problem;
                String served = range;
                Platform.runLater(() -> {
                    if (served != null) {
                        host.setStatus(null);
                        unsupported(where, boot, served);
                        return;
                    }
                    if (answer == null) {
                        host.setError(tr("springBoot.starters.failed", where, why));
                        return;
                    }
                    host.setStatus(null);
                    show(build, kind, metadata, answer, from, where);
                });
            });
        });
    }

    private static final Pattern RANGE =
            Pattern.compile("(?i)invalid spring boot version.*compatibility range is\\s*(\\S.*?)\\s*$");

    /**
     * The Boot versions Initializr serves, from its answer to a version it does not ({@code Invalid Spring Boot
     * version '3.5.3', Spring Boot compatibility range is >=4.0.0} → {@code >=4.0.0}); null for another error.
     */
    static @Nullable String unsupportedRange(@Nullable String message) {
        if (message == null) {
            return null;
        }
        Matcher m = RANGE.matcher(message.strip());
        return m.find() ? m.group(1) : null;
    }

    /** {@code >=4.0.0} as "4.0.0 or later"; another range as Initializr writes it. */
    static String rangeText(String range) {
        String r = range.strip();
        return r.startsWith(">=")
                ? tr("springBoot.starters.orLater", r.substring(2).strip())
                : r;
    }

    /** What the unsupported-version card said, for a test. */
    @Nullable
    String notice;

    /** Says, in a card, that {@code where} has no starters for Boot {@code boot}, only for {@code range}. */
    private void unsupported(String where, String boot, String range) {
        String message = tr("dialog.springStarters.unsupported", where, boot, rangeText(range));
        notice = message;
        Label text = new Label(message);
        text.setWrapText(true);
        VBox body = new VBox(text);
        UiZoom.prefWidth(body, 520);
        OverlayInput.show(
                host.overlayHost(),
                tr("dialog.springStarters.unsupported.title"),
                body,
                null,
                tr("dialog.ok"),
                null,
                () -> {},
                null,
                false);
    }

    // --- The picker ----------------------------------------------------------------------------------

    /** The picker's state, for a test. */
    @Nullable
    Picker picker;

    /** The picker's fields, kept so a test can fill them. */
    static final class Picker {
        final Path build;
        final TextField search = new TextField();
        final ListView<SpringInitializr.Starter> starters = new ListView<>();
        final Set<String> chosen = new LinkedHashSet<>();
        final Set<String> present = new LinkedHashSet<>();
        final Label chosenLabel = new Label();
        final BooleanProperty valid = new SimpleBooleanProperty(false);

        @Nullable
        Runnable accept;

        Picker(Path build, KeymapManager keymap) {
            this.build = build;
            TextInputKeymap.install(search, keymap);
        }
    }

    private void show(
            Path build,
            SpringStarters.Kind kind,
            SpringInitializr.Metadata metadata,
            SpringStarters.Dependencies deps,
            @Nullable Path versionFrom,
            String where) {
        EditorBuffer buffer = bufferOf(build);
        if (buffer == null) {
            return;
        }
        String text = buffer.text();
        Picker p = new Picker(build, ops.keymap());
        picker = p;
        List<SpringInitializr.Starter> offered = new ArrayList<>();
        for (SpringInitializr.Starter s : metadata.starters()) {
            SpringStarters.Coordinates c = deps.starters().get(s.id());
            if (c != null) { // what Initializr has for this Boot version
                offered.add(s);
                if (SpringStarters.present(kind, text, c)) {
                    p.present.add(s.id());
                }
            }
        }
        Runnable changed = () -> {
            List<String> names = new ArrayList<>();
            for (SpringInitializr.Starter s : offered) {
                if (p.chosen.contains(s.id())) {
                    names.add(s.name());
                }
            }
            p.chosenLabel.setText(
                    names.isEmpty()
                            ? tr("dialog.springInitializr.noStarters")
                            : tr("dialog.springInitializr.chosen", String.join(", ", names)));
            p.valid.set(!names.isEmpty());
        };
        Runnable filter = () -> {
            String q =
                    p.search.getText() == null ? "" : p.search.getText().strip().toLowerCase(Locale.ROOT);
            List<SpringInitializr.Starter> shown = new ArrayList<>();
            for (SpringInitializr.Starter s : offered) {
                String key =
                        (s.name() + " " + s.id() + " " + s.group() + " " + s.description()).toLowerCase(Locale.ROOT);
                if (q.isEmpty() || key.contains(q)) {
                    shown.add(s);
                }
            }
            p.starters.getItems().setAll(shown);
        };
        p.search.setPromptText(tr("dialog.springInitializr.search"));
        p.search.textProperty().addListener((o, a, b) -> filter.run());
        p.starters.setPrefHeight(UiZoom.px(300));
        p.starters.setCellFactory(v -> new SpringInitializrCoordinator.StarterCell(p.chosen, p.present, changed));
        p.starters.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            SpringInitializr.Starter s = p.starters.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.SPACE && s != null) {
                if (!p.present.contains(s.id()) && !p.chosen.remove(s.id())) {
                    p.chosen.add(s.id());
                }
                p.starters.refresh();
                changed.run();
                e.consume();
            }
        });
        filter.run();
        changed.run();
        p.chosenLabel.setWrapText(true);
        p.chosenLabel.getStyleClass().add("settings-hint");
        Label version = new Label(
                versionFrom == null
                        ? tr("dialog.springStarters.versionAsked", deps.bootVersion(), where)
                        : versionFrom.equals(build)
                                ? tr("dialog.springStarters.version", deps.bootVersion(), where)
                                : tr(
                                        "dialog.springStarters.versionFrom",
                                        deps.bootVersion(),
                                        where,
                                        relative(build, versionFrom)));
        version.getStyleClass().add("settings-hint");
        version.setWrapText(true);
        VBox body = UiZoom.spacing(new VBox(p.search, p.starters, p.chosenLabel, version), 8);
        UiZoom.prefWidth(body, 560);
        p.accept = () -> review(p, kind, deps, offered, where);
        OverlayInput.show(
                host.overlayHost(),
                tr("dialog.springStarters.title", build.getFileName()),
                body,
                p.search,
                tr("dialog.springStarters.review"),
                p.valid,
                p.accept,
                null,
                false);
    }

    /** {@code file} as a path from {@code build}'s folder ({@code ../pom.xml}), or its name when unrelated. */
    static String relative(Path build, Path file) {
        Path dir = build.getParent();
        try {
            return dir == null
                    ? String.valueOf(file.getFileName())
                    : dir.relativize(file).toString();
        } catch (IllegalArgumentException other) {
            return String.valueOf(file.getFileName());
        }
    }

    // --- The change ----------------------------------------------------------------------------------

    private void review(
            Picker p,
            SpringStarters.Kind kind,
            SpringStarters.Dependencies deps,
            List<SpringInitializr.Starter> offered,
            String where) {
        EditorBuffer buffer = bufferOf(p.build);
        if (buffer == null) {
            host.setStatus(tr("springBoot.starters.closed", p.build.getFileName()));
            return;
        }
        List<SpringStarters.Coordinates> chosen = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (SpringInitializr.Starter s : offered) {
            SpringStarters.Coordinates c = deps.starters().get(s.id());
            if (p.chosen.contains(s.id()) && c != null) {
                chosen.add(c);
                names.add(s.name());
            }
        }
        String before = buffer.text();
        String after = SpringStarters.add(kind, before, chosen, deps);
        if (after.equals(before)) {
            host.setStatus(tr("springBoot.starters.nothing"));
            return;
        }
        CompletableFuture<ProposalPane.Decision> decided = new CompletableFuture<>();
        ops.reviewEdit(
                p.build,
                before,
                after,
                tr("springBoot.starters.why", String.join(", ", names), deps.bootVersion(), where),
                decided);
        decided.whenComplete((d, err) -> Platform.runLater(() -> {
            if (d == null || !d.accepted()) {
                return;
            }
            EditorBuffer now = bufferOf(p.build);
            if (now == null || !now.text().equals(before)) {
                host.setError(tr("springBoot.starters.changed", p.build.getFileName()));
                return;
            }
            now.replaceWholeDocument(d.edited() != null ? d.edited() : after);
            host.setStatus(tr("springBoot.starters.added", p.build.getFileName()));
        }));
    }
}
