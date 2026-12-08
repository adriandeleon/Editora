package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.build.SpringBoot;
import com.editora.config.PathKeys;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootUpgrade;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.process.ExecTargets;
import com.editora.text.LspTextEdit;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Spring Boot server's part in the open files, for {@link LspCoordinator}: which folders are in a Spring Boot
 * project, the server opened beside jdtls on a project's Java files and beside lemminx on its {@code pom.xml} (as a
 * companion; alone on a pom no XML server serves), and the patch upgrade the server offers on the pom (Spring Boot plan, the Boot upgrade lens): drawn as a
 * lens on the pom's Spring Boot version. Clicked, the server rewrites the pom and the edit is shown as a diff to accept
 * or reject, with a link to the release notes; it is never applied unseen. FX thread.
 */
final class LspSpringBoot {

    /** What it needs of {@link LspCoordinator}, resolved when called. */
    interface Host {
        /** Whether the Spring Boot server is switched on and installed. */
        boolean serverUsable();

        /** Whether {@code folder} is trusted: the server builds the project's Maven model. */
        boolean folderTrusted(Path folder);

        /** The root jdtls would serve {@code buffer} under: the Spring Boot server's for the same project. */
        @Nullable
        Path javaRoot(EditorBuffer buffer);

        @Nullable
        Path lspPath(EditorBuffer buffer);

        /** {@code buffer}'s folder was found to be in a Spring Boot project, or not: it syncs again. */
        void projectSettled(EditorBuffer buffer);

        /** {@code file}'s lenses changed: drawn again. */
        void redrawLenses(Path file);

        /** Whether the Spring Boot server may be started on {@code root}: false once its crashes were given up on. */
        boolean startAllowed(Path root);

        /** The id of the server that owns {@code buffer}, or null. */
        @Nullable
        String serverIdForBuffer(EditorBuffer buffer);
    }

    /** How long the server has to answer for the pom's inlay hints. */
    static final Duration HINTS_TIMEOUT = Duration.ofSeconds(30);

    /** How long the upgrade may take: the server reads the project with OpenRewrite first. */
    static final Duration UPGRADE_TIMEOUT = Duration.ofMinutes(2);

    /** Who the review says proposes the change. */
    static final String PROPOSER = "Spring Boot";

    private final CoordinatorHost host;
    private final LspManager lspManager;
    private final LspCoordinator.Ops ops;
    private final Host lsp;
    private final CodeLensLayers lenses;
    private final Executor background;

    LspSpringBoot(
            CoordinatorHost host,
            LspManager lspManager,
            LspCoordinator.Ops ops,
            Host lsp,
            CodeLensLayers lenses,
            Executor background) {
        this.host = host;
        this.lspManager = lspManager;
        this.ops = ops;
        this.lsp = lsp;
        this.lenses = lenses;
        this.background = background;
    }

    /** Whether each folder holding a Spring Boot configuration file is in a Spring Boot project, once known. */
    private final Map<Path, Boolean> folders = new ConcurrentHashMap<>();

    /** The folders whose answer for {@link #folders} is being looked for. */
    private final Set<Path> lookups = ConcurrentHashMap.newKeySet();

    /**
     * Whether {@code file} is in a Spring Boot project, or null while that is being looked for. Reading its build
     * files happens off the FX thread (PERF-01, Pauta 6.2.0); the buffer syncs again, and the install banner is
     * looked at again, when the answer lands. Asked once per folder.
     */
    @Nullable
    Boolean project(EditorBuffer buffer, Path file) {
        Path folder = file.toAbsolutePath().normalize().getParent();
        if (folder == null) {
            return false;
        }
        Boolean known = folders.get(folder);
        if (known != null || !lookups.add(folder)) {
            return known;
        }
        background.execute(() -> {
            boolean boot = SpringBoot.inSpringBootProject(file);
            Platform.runLater(() -> {
                folders.put(folder, boot);
                lookups.remove(folder);
                if (!buffer.isDisposed() && file.equals(lsp.lspPath(buffer))) {
                    lsp.projectSettled(buffer);
                }
            });
        });
        return null;
    }

    /**
     * A build file was saved: what was found of the folders under its folder is forgotten, and the open files in a
     * folder found not to be in a Spring Boot project sync again, so Spring Boot added to a build is taken up without a
     * restart (Spring Boot review L3: the answers were kept for the whole run).
     */
    void buildSaved(Path buildFile) {
        Path dir = buildFile.toAbsolutePath().normalize().getParent();
        if (dir == null || folders.isEmpty()) {
            return;
        }
        List<Path> notBoot = new ArrayList<>();
        folders.forEach((folder, boot) -> {
            if (PathKeys.isAtOrUnder(folder, dir)) {
                if (!boot) {
                    notBoot.add(folder);
                }
                folders.remove(folder);
            }
        });
        if (notBoot.isEmpty()) {
            return;
        }
        host.forEachBuffer(b -> {
            Path p = b.isDisposed() ? null : lsp.lspPath(b);
            Path folder = p == null ? null : p.toAbsolutePath().normalize().getParent();
            if (folder != null && notBoot.contains(folder)) {
                lsp.projectSettled(b); // syncs again: asks project() anew
            }
        });
    }

    /** What is known of {@code file}'s folder being in a Spring Boot project, or null while not yet. */
    @Nullable
    Boolean knownProject(Path file) {
        Path folder = file.toAbsolutePath().normalize().getParent();
        return folder == null ? null : folders.get(folder);
    }

    /**
     * Whether {@code buffer} is a Spring Boot configuration file of a Spring Boot project, as far as it is known
     * now: false while that is still being looked for. The install banner's question.
     */
    boolean isConfig(EditorBuffer buffer) {
        Path p = lsp.lspPath(buffer);
        if (p == null
                || p.getFileName() == null
                || !SpringBootServer.isConfigFile(p.getFileName().toString())) {
            return false;
        }
        return Boolean.TRUE.equals(project(buffer, p));
    }

    /**
     * Opens the Spring Boot server beside {@code path}'s own server when it serves the file too: a Java file of a
     * Spring Boot project beside jdtls, its {@code pom.xml} beside lemminx (for the upgrade offer); closes it when no
     * longer. A pom the server was just opened on is asked for the offer.
     */
    void syncCompanion(EditorBuffer buffer, Path path, String serverId) {
        if (SpringBootServer.SERVER_ID.equals(serverId) && isPom(path)) {
            if (askedAlone.add(path)) {
                askOffer(buffer, path); // a pom it serves alone (no XML server): asked once it is open
            }
            return;
        }
        askedAlone.remove(path);
        String route = LspServerRegistry.JAVA_SERVER_ID.equals(serverId)
                ? SpringBootServer.JAVA_LANGUAGE_ID
                : isPom(path) && !SpringBootServer.SERVER_ID.equals(serverId) ? SpringBootServer.POM_LANGUAGE_ID : null;
        if (route == null) {
            return; // a properties file, a plain XML file, …: never one
        }
        Path folder = path.toAbsolutePath().getParent();
        Path root = lsp.javaRoot(buffer);
        boolean wanted = folder != null
                && root != null
                && lsp.startAllowed(root) // given up after crashes: another tab must not fork it again
                && lsp.serverUsable()
                && ExecTargets.runsHere(path)
                && Boolean.TRUE.equals(project(buffer, path))
                && lsp.folderTrusted(folder);
        if (wanted && !lspManager.hasCompanion(path)) {
            // The Java file's own root: Spring Boot's markers are jdtls's, so the project's configuration files are
            // served by the same Spring Boot server.
            lspManager.openCompanion(path, root, route, buffer.text());
            if (SpringBootServer.POM_LANGUAGE_ID.equals(route) && lspManager.hasCompanion(path)) {
                askOffer(buffer, path);
            }
        } else if (!wanted && lspManager.hasCompanion(path)) {
            lspManager.closeCompanion(path);
            showOffer(path, null);
        }
    }

    /** The poms open on the Spring Boot server alone that were asked for its offer when they opened. */
    private final Set<Path> askedAlone = new java.util.HashSet<>();

    /**
     * Whether {@code file} is a pom the Spring Boot server should serve alone: no XML server will ({@code
     * xmlUsable} false: switched off, or found missing), so without it there would be no upgrade lens. Null while
     * its project is being looked at. As for a companion: only in a trusted folder of a Spring Boot project, here.
     */
    @Nullable
    Boolean servesPomAlone(EditorBuffer buffer, Path file, boolean xmlUsable) {
        if (xmlUsable || !isPom(file) || !lsp.serverUsable() || !ExecTargets.runsHere(file)) {
            return false;
        }
        Boolean boot = project(buffer, file);
        Path folder = file.toAbsolutePath().getParent();
        return boot == null ? null : boot && folder != null && lsp.folderTrusted(folder);
    }

    /**
     * The routing language id {@code buffer} opens under on {@code serverId}: the Spring Boot ids on the Spring Boot
     * server (a pom it serves alone included), the Maven pseudo id on the pom server, else the buffer's language.
     */
    static String routeLanguageId(EditorBuffer buffer, String serverId) {
        if (SpringBootServer.SERVER_ID.equals(serverId)) {
            Path p = buffer.getPath();
            String route = SpringBootServer.routeLanguageId(
                    p == null || p.getFileName() == null
                            ? null
                            : p.getFileName().toString());
            if (route != null || (p != null && isPom(p))) {
                return route != null ? route : SpringBootServer.POM_LANGUAGE_ID;
            }
        }
        return LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId)
                ? LspServerRegistry.MAVEN_POM_LANGUAGE_ID
                : buffer.getLanguage();
    }

    /** Whether the Spring Boot server serves {@code pom}: beside its own server, or alone. */
    private boolean springServes(Path pom) {
        return lspManager.hasCompanion(pom) || SpringBootServer.SERVER_ID.equals(lspManager.managedServerId(pom));
    }

    /**
     * The Spring Boot server on {@code root} crashed and is to be restarted: the files it served as a companion (Java
     * files and poms, which keep their own server) open on a fresh one. Without this they waited for their next sync.
     */
    void companionCrashed(Path root) {
        Path crashed = root.toAbsolutePath().normalize();
        host.forEachBuffer(b -> {
            Path p = lsp.lspPath(b);
            Path r = lsp.javaRoot(b);
            String serverId = lsp.serverIdForBuffer(b);
            if (p != null
                    && r != null
                    && serverId != null
                    && crashed.equals(r.toAbsolutePath().normalize())
                    && lspManager.isManaged(p)
                    && !lspManager.hasCompanion(p)) {
                syncCompanion(b, p, serverId);
            }
        });
    }

    private static boolean isPom(Path path) {
        Path name = path.getFileName();
        return name != null && "pom.xml".equals(name.toString());
    }

    /**
     * The servers in {@code origins} said their inlay hints changed (the Spring Boot server does once it has read a
     * project, and after its pom changed): each open pom one of them serves as a companion is asked again.
     */
    void inlayHintsRefreshed(@Nullable Set<Object> origins) {
        if (origins == null || origins.isEmpty()) {
            return;
        }
        host.forEachBuffer(b -> {
            Path p = lsp.lspPath(b);
            if (p != null
                    && isPom(p)
                    && springServes(p)
                    && origins.stream().anyMatch(o -> lspManager.companionServedBy(p, o))) {
                askOffer(b, p);
            }
        });
    }

    /**
     * {@code buffer} was edited and the typing paused: a pom the Spring Boot server serves is asked for its offer
     * again, which follows the pom's text (gone once it names the latest patch).
     */
    void edited(EditorBuffer buffer, Path path) {
        if (isPom(path) && springServes(path)) {
            askOffer(buffer, path);
        }
    }

    /** Asks the Spring Boot server whether it offers {@code pom}'s project an upgrade, and draws what it says. */
    void askOffer(EditorBuffer buffer, Path pom) {
        lspManager.companionRequest(
                pom,
                "textDocument/inlayHint",
                SpringBootUpgrade.inlayHintParams(LspManager.documentUri(pom)),
                HINTS_TIMEOUT,
                (answer, error) -> {
                    if (buffer.isDisposed() || !pom.equals(lsp.lspPath(buffer))) {
                        return; // closed, or saved under another name, meanwhile
                    }
                    showOffer(pom, error == null ? SpringBootUpgrade.parse(answer) : null);
                });
    }

    /** Draws {@code offer} on {@code pom} as its lens, or takes it away (null). */
    private void showOffer(Path pom, SpringBootUpgrade.@Nullable Offer offer) {
        lenses.setOffers(
                pom,
                offer == null
                        ? List.of()
                        : List.of(new EditorBuffer.CodeLens(
                                offer.line(),
                                tr("springBoot.upgrade.lens", offer.version()),
                                new SpringBootUpgrade.Lens(offer))));
        lsp.redrawLenses(pom);
    }

    /** The offer's lens on {@code buffer} was clicked: the server is asked for the upgrade, shown for review. */
    void open(EditorBuffer buffer, SpringBootUpgrade.Lens lens) {
        SpringBootUpgrade.Offer offer = lens.offer();
        Path pom = lsp.lspPath(buffer);
        if (pom == null) {
            return;
        }
        String from = SpringBootUpgrade.writtenVersion(buffer.text(), offer.line());
        host.setStatus(tr("springBoot.upgrade.preparing", offer.version()));
        boolean[] reviewed = {false};
        lspManager.companionCommand(
                pom,
                SpringBootUpgrade.COMMAND,
                offer.arguments(),
                UPGRADE_TIMEOUT,
                (planned, apply, refuse) -> {
                    reviewed[0] = true;
                    review(pom, from, offer, planned, apply, refuse);
                },
                (result, error) -> {
                    if (error != null) {
                        host.setStatus(tr("springBoot.upgrade.failed", LspManager.failureReason(error)));
                    } else if (!reviewed[0]) {
                        host.setStatus(tr("springBoot.upgrade.nothing")); // the server had no change to make
                    }
                });
    }

    /**
     * The server's upgrade edit when it is one edit of {@code pom} and nothing else; null for any other shape, or an
     * edit of another file (Spring Boot review L1: shown and applied as the pom's).
     */
    static WorkspaceEditMapper.@Nullable FileEdit pomEdit(WorkspaceEditMapper.Mapped planned, Path pom) {
        if (planned.edits().size() != 1
                || !planned.renames().isEmpty()
                || !planned.creates().isEmpty()
                || !planned.deletes().isEmpty()) {
            return null;
        }
        WorkspaceEditMapper.FileEdit edit = planned.edits().get(0);
        return PathKeys.sameNormalized(edit.file(), pom) ? edit : null;
    }

    /**
     * Shows the server's edit of the pom as a diff to accept or reject. Accepted, it is applied as the server sent it
     * (or as the user changed it in the review); an edit that reaches other files than the pom is turned down.
     */
    private void review(
            Path pom,
            @Nullable String from,
            SpringBootUpgrade.Offer offer,
            WorkspaceEditMapper.Mapped planned,
            Consumer<WorkspaceEditMapper.Mapped> apply,
            Runnable refuse) {
        WorkspaceEditMapper.FileEdit edit = pomEdit(planned, pom);
        EditorBuffer open = edit == null ? null : openBuffer(edit.file());
        String before = edit == null ? null : edit.expectedText() != null ? edit.expectedText() : text(open);
        if (edit == null || before == null) {
            host.setStatus(tr("springBoot.upgrade.notPom"));
            refuse.run();
            return;
        }
        String after = SpringBootUpgrade.apply(before, edit.edits());
        if (after.equals(before)) {
            host.setStatus(tr("springBoot.upgrade.nothing"));
            refuse.run();
            return;
        }
        host.setStatus(null);
        CompletableFuture<ProposalPane.Decision> decided = new CompletableFuture<>();
        String why = from == null
                ? tr("springBoot.upgrade.why", offer.version())
                : tr("springBoot.upgrade.whyFrom", from, offer.version());
        ops.reviewEdit(
                PROPOSER,
                edit.file(),
                before,
                after,
                why,
                new LspCoordinator.Link(tr("springBoot.upgrade.notes"), offer.releaseNotes()),
                decided);
        decided.whenComplete((d, err) -> Platform.runLater(() -> {
            if (d == null || !d.accepted()) {
                refuse.run();
                return;
            }
            apply.accept(d.edited() == null ? planned : wholeText(edit, before, d.edited()));
            showOffer(pom, null); // done: the server offers again, or not, once the pom is saved
        }));
    }

    /** {@code edit} as a replacement of the whole of {@code before} by {@code text}: the user's changed review. */
    static WorkspaceEditMapper.Mapped wholeText(WorkspaceEditMapper.FileEdit edit, String before, String text) {
        String[] lines = before.split("\n", -1);
        LspTextEdit all = new LspTextEdit(0, 0, lines.length - 1, lines[lines.length - 1].length(), text);
        return new WorkspaceEditMapper.Mapped(
                List.of(new WorkspaceEditMapper.FileEdit(
                        edit.file(), List.of(all), edit.version(), edit.expectedText(), edit.diskPreimageAt())),
                List.of());
    }

    private @Nullable EditorBuffer openBuffer(Path file) {
        EditorBuffer[] found = {null};
        Path key = CodeLensLayers.key(file);
        host.forEachBuffer(b -> {
            Path p = lsp.lspPath(b);
            if (found[0] == null && p != null && CodeLensLayers.key(p).equals(key)) {
                found[0] = b;
            }
        });
        return found[0];
    }

    private static @Nullable String text(@Nullable EditorBuffer buffer) {
        return buffer == null ? null : buffer.text();
    }
}
