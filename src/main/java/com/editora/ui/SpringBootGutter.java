package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.editor.EditorBuffer;
import com.editora.editor.PluginMarkup;
import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootStructure;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Spring beans and request mappings marked in a Java file's gutter, as IntelliJ marks them: a leaf on a bean's
 * declaration (a stereotype class, a {@code @Bean} method), whose click lists where the bean is wired and opens the
 * pick; a globe on a request mapping, whose click adds a request for it to the HTTP Client. Drawn in the plugin-mark
 * column ({@link EditorBuffer#setFrameworkMarks}).
 *
 * <p>From the Spring Boot server's bean index ({@link SpringBootCoordinator#index}), asked only while the server
 * already runs for the file (it is the file's companion): never started for the gutter. Asked again when the server
 * says the index changed ({@code spring/index/updated}). The marks are worked out once per answer, by file and line
 * ({@link SpringBootGutterMarks}); a tab coming to front only looks its file up. FX thread.
 */
final class SpringBootGutter {

    /** What the gutter needs from its window. */
    interface Ops {
        /** Whether the Spring Boot server serves {@code file} now (it is the file's companion). */
        boolean springServed(Path file);

        /** Opens {@code file} with the caret at a 1-based line and column. */
        void openAt(Path file, int line, int column);

        /** Lets the user pick one of a bean's {@code links}; {@code chosen} hears the pick. */
        void pick(String title, List<SpringBootGutterMarks.Link> links, Consumer<SpringBootGutterMarks.Link> chosen);
    }

    /** The mark owner Editora's Spring marks carry. */
    static final String OWNER = "spring-boot";

    private final CoordinatorHost host;
    private final SpringBootCoordinator spring;
    private final Ops ops;

    /** A project's last index: its beans, and its marks by file and line. */
    private record Project(
            List<SpringBootBeans.Bean> beans, Map<Path, Map<Integer, SpringBootGutterMarks.Marker>> byFile) {}

    /** Each Spring Boot project whose index was answered, by its folder ({@link SpringBootGutterMarks#key}). */
    private final Map<Path, Project> projects = new HashMap<>();

    /** Files and folders asked about and not answered yet: one question each at a time. */
    private final Set<Path> asking = new HashSet<>();

    SpringBootGutter(CoordinatorHost host, SpringBootCoordinator spring, Ops ops) {
        this.host = host;
        this.spring = spring;
        this.ops = ops;
        spring.addIndexListener(this::indexUpdated);
    }

    /** The gutter of the window {@code mc}: its Spring Boot coordinator, language servers and picker. */
    static SpringBootGutter forWindow(MainController mc) {
        SpringBootOpsHost window = new SpringBootOpsHost(mc);
        return new SpringBootGutter(mc.coordinatorHost, mc.springBoot, new Ops() {
            @Override
            public boolean springServed(Path file) {
                return mc.lspManager.hasCompanion(file);
            }

            @Override
            public void openAt(Path file, int line, int column) {
                window.openAt(file, line, column);
            }

            @Override
            public void pick(
                    String title, List<SpringBootGutterMarks.Link> links, Consumer<SpringBootGutterMarks.Link> chosen) {
                LspCoordinator.pickOne(
                        mc.coordinatorHost,
                        title,
                        tr("springBoot.gutter.pickPrompt"),
                        links,
                        SpringBootGutter::label,
                        SpringBootGutter::detail,
                        chosen);
            }
        });
    }

    /**
     * {@code buffer} came to front: its marks from the index already answered for its project, else the index is
     * asked for when the Spring Boot server serves the file.
     */
    void shown(@Nullable EditorBuffer buffer) {
        Path file = javaFile(buffer);
        if (buffer == null || file == null) {
            return;
        }
        Path root = projectOf(file);
        if (root != null) {
            apply(buffer, file, root);
        } else if (ops.springServed(file)) {
            ask(file);
        }
    }

    /**
     * The server's index of the project at {@code folder} changed: asked again when it is one the gutter knows, or
     * the file in front is served and of no project the gutter knows yet.
     */
    void indexUpdated(Path folder) {
        Path key = SpringBootGutterMarks.key(folder);
        if (projects.containsKey(key)) {
            ask(key);
        }
        EditorBuffer active = host.activeBuffer();
        Path file = javaFile(active);
        if (file != null && projectOf(file) == null && ops.springServed(file)) {
            ask(file);
        }
    }

    private void ask(Path from) {
        if (asking.add(from)) {
            spring.index(from, false, found -> {
                asking.remove(from);
                answered(found);
            });
        }
    }

    /** An index answered: its project's marks replace those drawn in each open file of it. */
    private void answered(SpringBootCoordinator.Index found) {
        Path project = found.project();
        if (project == null) {
            return;
        }
        Path root = SpringBootGutterMarks.key(project);
        Project was = projects.remove(root);
        if (found.problem() == null) {
            projects.put(root, new Project(found.beans(), SpringBootGutterMarks.byFile(found.beans())));
        } else if (was == null) {
            return; // nothing drawn for it, nothing to take away
        }
        host.forEachBuffer(b -> {
            Path file = javaFile(b);
            if (file != null && file.startsWith(root)) {
                apply(b, file, root);
            }
        });
    }

    /** The folder of the known project {@code file} is in (the deepest), or null. */
    private @Nullable Path projectOf(Path file) {
        Path best = null;
        for (Path root : projects.keySet()) {
            if (file.startsWith(root) && (best == null || root.getNameCount() > best.getNameCount())) {
                best = root;
            }
        }
        return best;
    }

    /** Draws {@code file}'s marks from the project at {@code root} (none when it is no longer known). */
    private void apply(EditorBuffer buffer, Path file, Path root) {
        Project project = projects.get(root);
        Map<Integer, SpringBootGutterMarks.Marker> markers =
                project == null ? null : project.byFile().get(file);
        if (project == null || markers == null) {
            buffer.setFrameworkMarks(Map.of(), null);
            return;
        }
        Map<Integer, PluginMarkup.Mark> marks = new HashMap<>();
        Map<String, SpringBootGutterMarks.Marker> byKey = new HashMap<>();
        for (SpringBootGutterMarks.Marker m : markers.values()) {
            String key = m.kind().name() + ":" + m.line();
            byKey.put(key, m);
            marks.put(m.line(), mark(m, key));
        }
        buffer.setFrameworkMarks(marks, (owner, key, line) -> {
            SpringBootGutterMarks.Marker m = byKey.get(key);
            if (m != null) {
                clicked(m, project, root);
            }
        });
    }

    /** {@code m}'s mark: a green leaf for a bean, a globe for a request mapping, each with what a click does. */
    static PluginMarkup.Mark mark(SpringBootGutterMarks.Marker m, String key) {
        SpringBootBeans.Endpoint e = m.endpoint();
        return e != null
                ? new PluginMarkup.Mark(
                        m.line(), "globe", "info", tr("springBoot.gutter.mapping", e.label()), OWNER, key)
                : new PluginMarkup.Mark(
                        m.line(),
                        "bean",
                        "success",
                        tr("springBoot.gutter.bean", m.bean().name(), m.bean().simpleType()),
                        OWNER,
                        key);
    }

    private void clicked(SpringBootGutterMarks.Marker m, Project project, Path root) {
        SpringBootBeans.Endpoint e = m.endpoint();
        if (e != null) {
            spring.createHttpRequest(new SpringBootStructure.Mapping(e.path(), e.methods()), root);
            return;
        }
        List<SpringBootGutterMarks.Link> links = SpringBootGutterMarks.links(m.bean(), project.beans());
        if (links.isEmpty()) {
            host.setStatus(tr("springBoot.gutter.noWires", m.bean().name()));
            return;
        }
        ops.pick(tr("springBoot.gutter.pick", m.bean().name()), links, link -> {
            Path file = link.file();
            if (file != null) {
                ops.openAt(file, link.line() + 1, 1);
            }
        });
    }

    /** A link's row: "Injected into OrderController.service", "Injects OrderRepository (repository)". */
    static String label(SpringBootGutterMarks.Link link) {
        return link.injects()
                ? tr("springBoot.gutter.injects", link.other().simpleType(), link.injection())
                : tr("springBoot.gutter.injectedInto", link.other().simpleType(), link.injection());
    }

    /** A link's detail: the file it opens and the 1-based line. */
    static String detail(SpringBootGutterMarks.Link link) {
        Path file = link.file();
        return file == null || file.getFileName() == null ? "" : file.getFileName() + ":" + (link.line() + 1);
    }

    /** {@code buffer}'s file when it is a local Java file the gutter may mark, else null. */
    private @Nullable Path javaFile(@Nullable EditorBuffer buffer) {
        if (buffer == null) {
            return null;
        }
        Path path = buffer.getPath();
        Path name = path == null ? null : path.getFileName();
        if (path == null || name == null || !name.toString().endsWith(".java") || !host.isLocalBuffer(buffer)) {
            return null;
        }
        return SpringBootGutterMarks.key(path);
    }
}
