package com.editora.editor.structured;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.i18n.Messages;
import com.editora.maven.PomSummary;
import org.jspecify.annotations.Nullable;

/**
 * Renders a {@link PomSummary} as the pom.xml preview: a header (artifact name, coordinates, packaging,
 * parent, url/scm) followed by one section per concern — modules, dependencies, managed dependencies,
 * plugins, managed plugins, reporting plugins, repositories, properties, and each profile's own set. Every
 * row puts the artifact name and its version in aligned columns, which is the whole point of the view: the
 * XML tree can show the same facts, but only spread over four nested rows per dependency.
 *
 * <p>A version that the file writes indirectly is shown <em>resolved</em>, with the indirection kept beside
 * it as a muted tag ({@code ${junit.version}}, {@code managed}, {@code from junit-bom 5.11.0 (import)}) — so
 * the number is readable at a glance without hiding where it came from. A version no readable file supplies
 * says so ("inherited" under a {@code <parent>}, "unresolved" for a dangling {@code ${…}}) rather than
 * showing an empty cell.
 *
 * <p>Every section shares <b>one</b> {@link GridPane}, with section titles as full-width rows, because a
 * {@code GridPane} sizes its columns to its own contents: a grid per section made each one align only with
 * itself, so the version column visibly jumped left and right down the page. The name column never shrinks
 * below its widest {@code groupId:artifactId} and tags wrap only between tags: a narrow
 * split scrolls sideways instead of breaking "junit-jupiter-api" in two.
 *
 * <p>Interactive: a name or version cell takes the editor to the element's line, section
 * titles collapse their rows (Properties starts collapsed past {@link #PROPERTIES_COLLAPSED_PAST} entries),
 * and a filter field at the top narrows the rows. {@link #content} renders the same sections without those
 * controls for the PDF/print export.
 *
 * <p>A parent pom can manage hundreds of dependencies, and the grid that aligns them is not virtualized: the
 * interactive preview builds a row's nodes only when the row is shown, and shows at most {@link #MAX_ROWS} rows at
 * once (PERF-08, Pauta 6.2.0). Past that a line says how many are shown of how many match, and the filter, which
 * reads every row's text, finds the others. The export builds every row.
 *
 * <p>Self-scrolling; hosts as the Split/Preview side like {@link StructuredTree}. Kept in {@code editor}
 * (no {@code ui} dependency), mirroring {@link DockerfilePreview}.
 */
public final class PomPreview {

    /** Floor for the version column, so a short version can't leave its row's tags crowding it. */
    private static final double MIN_VERSION_COLUMN_WIDTH = 110;

    /** The interactive preview shows at most this many rows at once (PERF-08); the filter reaches the others. */
    public static final int MAX_ROWS = 500;

    /** A Properties section longer than this starts collapsed: on a real pom it filled the first screen. */
    public static final int PROPERTIES_COLLAPSED_PAST = 12;

    /** Indent applied to a profile's rows, so they read as belonging to the profile heading above them. */
    private static final Insets PROFILE_INDENT = new Insets(0, 0, 0, 14);

    private PomPreview() {}

    /** The interactive preview without navigation (rows collapse and filter, but go nowhere). */
    public static Node build(PomSummary summary) {
        return build(summary, null);
    }

    /** The interactive preview: {@code onNavigate} receives the 1-based line of the element clicked. */
    public static Node build(PomSummary summary, @Nullable IntConsumer onNavigate) {
        Renderer r = new Renderer(onNavigate, true);
        VBox body = r.render(summary, -1);
        ScrollPane sp = new ScrollPane(body);
        // Fit to the viewport width, but no narrower than the grid's own minimum: the name column's widest
        // entry sets that, so a cramped split scrolls sideways rather than squeezing the columns together.
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.getStyleClass().add("pom-preview-scroll");
        return sp;
    }

    /** The static rendering (export): every section expanded, no filter, no navigation. */
    public static VBox content(PomSummary s, double width) {
        return new Renderer(null, false).render(s, width);
    }

    /** Builds a row's nodes into the grid at the grid row it is given, and answers them. */
    private interface RowMaker {
        List<Node> make(int gridRow);
    }

    /**
     * One row of a section: the text the filter matches against, its place in the grid and in the document, and its
     * nodes once built ({@code null} until the row is first shown, and again once it is dropped).
     */
    private static final class Row {
        final RowMaker maker;
        final String searchText;
        final int gridRow;
        final int order;

        @Nullable
        List<Node> nodes;

        Row(RowMaker maker, String searchText, int gridRow, int order) {
            this.maker = maker;
            this.searchText = searchText;
            this.gridRow = gridRow;
            this.order = order;
        }
    }

    /** A section: its title node and rows; collapsed hides the rows (unless a filter is active). */
    private static final class Section {
        final Node title;
        final Label titleLabel;
        final List<Row> rows = new ArrayList<>();
        final List<Node> extras = new ArrayList<>(); // full-width lines that belong to the section (goal lists)
        final @Nullable Section parent; // the profile heading a profile's sub-section sits under, else null
        boolean collapsed;

        Section(Node title, Label titleLabel, @Nullable Section parent) {
            this.title = title;
            this.titleLabel = titleLabel;
            this.parent = parent;
        }
    }

    private static final class Renderer {
        private final @Nullable IntConsumer onNavigate;
        private final boolean interactive;
        private final List<Section> sections = new ArrayList<>();
        private @Nullable Section current; // the section rows go into: set by addSection before any row
        private @Nullable Section profileSection; // set while a profile's sub-sections are added
        private String filter = "";
        /** The next free row of the grid: rows are reserved in document order, built when shown. */
        private int nextGridRow;
        /** How many rows the sections hold, all of them. */
        private int rowCount;

        private final GridPane g = grid();
        private final Label capped = styledLabel("", "pom-capped");

        Renderer(@Nullable IntConsumer onNavigate, boolean interactive) {
            this.onNavigate = onNavigate;
            this.interactive = interactive;
            show(capped, false);
        }

        /** How many rows are shown at once: {@link #MAX_ROWS} on screen, every one in the export. */
        private int cap() {
            return interactive ? MAX_ROWS : Integer.MAX_VALUE;
        }

        VBox render(PomSummary s, double width) {
            VBox root = new VBox();
            root.getStyleClass().add("pom-preview");
            if (width > 0) {
                root.setPrefWidth(width);
            }

            if (!s.ok()) {
                root.getChildren().add(errorLabel(s));
                return root;
            }

            if (interactive) {
                root.getChildren().add(filterField());
            }
            root.getChildren().add(header(s));
            root.getChildren().add(capped);

            addModules(g, s, false);
            addDependencies(g, Messages.tr("pom.dependencies", s.dependencies().size()), s.dependencies(), s, false);
            addDependencies(
                    g,
                    Messages.tr(
                            "pom.managedDependencies", s.managedDependencies().size()),
                    s.managedDependencies(),
                    s,
                    false);
            addPlugins(g, Messages.tr("pom.plugins", s.plugins().size()), s.plugins(), s, false);
            addPlugins(g, Messages.tr("pom.managedPlugins", s.managedPlugins().size()), s.managedPlugins(), s, false);
            addPlugins(
                    g,
                    Messages.tr("pom.reportingPlugins", s.reportingPlugins().size()),
                    s.reportingPlugins(),
                    s,
                    false);
            addRepositories(g, s.repositories());
            addProperties(
                    g, s.properties(), false, interactive && s.properties().size() > PROPERTIES_COLLAPSED_PAST);

            for (PomSummary.Profile profile : s.profiles()) {
                addProfile(g, profile, s);
            }
            if (nextGridRow > 0) {
                root.getChildren().add(g);
            }
            if (s.isEmpty()) {
                root.getChildren().add(styledLabel(Messages.tr("pom.nothingDeclared"), "pom-empty"));
            }
            applyVisibility();
            return root;
        }

        // --- header ----------------------------------------------------------------------------------

        private Node errorLabel(PomSummary s) {
            String text = s.errorLine() > 0
                    ? Messages.tr("pom.invalidAt", s.errorLine(), s.errorColumn(), s.error())
                    : Messages.tr("pom.invalid", s.error());
            Label l = styledLabel(text, "pom-error");
            if (s.errorLine() > 0) {
                link(l, s.errorLine());
            }
            return l;
        }

        private Node filterField() {
            TextField field = new TextField();
            field.setPromptText(Messages.tr("pom.filterPrompt"));
            field.getStyleClass().add("pom-filter");
            field.textProperty().addListener((obs, was, now) -> {
                filter = now == null ? "" : now.strip().toLowerCase(Locale.ROOT);
                applyVisibility();
            });
            return field;
        }

        private Node header(PomSummary s) {
            VBox box = new VBox();
            box.getStyleClass().add("pom-header");

            String artifactId = s.coordinates().artifactId();
            box.getChildren()
                    .add(styledLabel(artifactId.isEmpty() ? Messages.tr("pom.untitled") : artifactId, "pom-title"));
            box.getChildren().add(styledLabel(coordinateLine(s), "pom-coords"));

            // <name> is usually a prettier spelling of the artifactId ("Editora" for "editora") — only worth a
            // line of its own when it actually says something the title doesn't.
            if (!s.name().isEmpty() && !s.name().equalsIgnoreCase(artifactId)) {
                box.getChildren().add(styledLabel(s.name(), "pom-name-line"));
            }
            if (!s.description().isEmpty()) {
                box.getChildren().add(styledLabel(s.description(), "pom-desc"));
            }
            if (s.parent() != null) {
                String parentLine = Messages.tr("pom.parent", gav(s.parent()));
                if (!s.inheritedFrom().isEmpty()) {
                    parentLine += " · " + Messages.tr("pom.parentRead", String.join(" → ", s.inheritedFrom()));
                }
                box.getChildren().add(styledLabel(parentLine, "pom-parent"));
            }
            if (!s.url().isEmpty()) {
                box.getChildren().add(styledLabel(Messages.tr("pom.url", s.url()), "pom-parent"));
            }
            if (!s.scmUrl().isEmpty()) {
                box.getChildren().add(styledLabel(Messages.tr("pom.scm", s.scmUrl()), "pom-parent"));
            }
            return box;
        }

        private static String coordinateLine(PomSummary s) {
            String gav = gav(s.coordinates());
            return s.packaging().isEmpty() ? gav : gav + " · " + s.packaging();
        }

        private static String gav(PomSummary.Coordinates c) {
            StringBuilder sb = new StringBuilder();
            if (!c.groupId().isEmpty()) {
                sb.append(c.groupId()).append(':');
            }
            sb.append(c.artifactId().isEmpty() ? Messages.tr("pom.untitled") : c.artifactId());
            if (!c.version().isEmpty()) {
                sb.append(':').append(c.version());
            }
            return sb.toString();
        }

        // --- sections --------------------------------------------------------------------------------

        private void addModules(GridPane g, PomSummary s, boolean indented) {
            List<String> modules = s.modules();
            if (modules.isEmpty()) {
                return;
            }
            addSection(g, Messages.tr("pom.modules", modules.size()), indented, false);
            for (int i = 0; i < modules.size(); i++) {
                int line = i < s.moduleLines().size() ? s.moduleLines().get(i) : 0;
                String module = modules.get(i);
                addRow(g, () -> link(mono(module, "pom-name"), line), null, null, indented, module);
            }
        }

        private void addProperties(
                GridPane g, List<PomSummary.Property> properties, boolean indented, boolean collapsed) {
            if (properties.isEmpty()) {
                return;
            }
            addSection(g, Messages.tr("pom.properties", properties.size()), indented, collapsed);
            for (PomSummary.Property p : properties) {
                addRow(
                        row -> {
                            Node name = indent(link(mono(p.name(), "pom-name"), p.line()), indented);
                            g.add(name, 0, row);
                            Label value = mono(p.value(), "pom-value");
                            // A property value can be far longer than any version (a path, a timestamp format), so
                            // let it run into the tag column instead of widening the version column for every
                            // dependency below it.
                            GridPane.setColumnSpan(value, 2);
                            g.add(value, 1, row);
                            return List.of(name, value);
                        },
                        1,
                        p.name() + " " + p.value());
            }
        }

        private void addDependencies(
                GridPane g, String title, List<PomSummary.Dependency> deps, PomSummary s, boolean indented) {
            if (deps.isEmpty()) {
                return;
            }
            addSection(g, title, indented, false);
            for (PomSummary.Dependency d : deps) {
                List<String> tags = dependencyTags(d, s);
                addRow(
                        g,
                        () -> link(artifactName(d.groupId(), d.artifactId()), d.line()),
                        () -> link(
                                versionCell(d.version(), d.effectiveVersion(), d.managed(), d.managedBy(), s),
                                d.line()),
                        () -> tagFlow(tags),
                        indented,
                        d.groupId() + ":" + d.artifactId() + " " + d.effectiveVersion() + " " + d.version() + " "
                                + String.join(" ", tags));
            }
        }

        private void addPlugins(
                GridPane g, String title, List<PomSummary.Plugin> plugins, PomSummary s, boolean indented) {
            if (plugins.isEmpty()) {
                return;
            }
            addSection(g, title, indented, false);
            for (PomSummary.Plugin p : plugins) {
                List<String> tags = new ArrayList<>();
                appendTag(tags, versionSource(p.version(), p.effectiveVersion(), p.managed(), p.managedBy()));
                String goals = p.goals().isEmpty() ? "" : String.join(", ", p.goals());
                RowMaker cells = cells(
                        g,
                        () -> link(artifactName(p.groupId(), p.artifactId()), p.line()),
                        () -> link(
                                versionCell(p.version(), p.effectiveVersion(), p.managed(), p.managedBy(), s),
                                p.line()),
                        () -> tagFlow(tags),
                        indented);
                String searchText = p.groupId() + ":" + p.artifactId() + " " + p.effectiveVersion() + " " + p.version()
                        + " " + String.join(" ", tags) + " " + goals;
                if (goals.isEmpty()) {
                    addRow(cells, 1, searchText);
                } else {
                    // The goal list is a line of its own under the plugin, shown and hidden with its row.
                    addRow(
                            row -> {
                                List<Node> nodes = new ArrayList<>(cells.make(row));
                                Label line = styledLabel(Messages.tr("pom.goals", goals), "pom-goals");
                                GridPane.setColumnSpan(line, 3);
                                g.add(indent(line, indented), 0, row + 1);
                                nodes.add(line);
                                return nodes;
                            },
                            2,
                            searchText);
                }
            }
        }

        private void addRepositories(GridPane g, List<PomSummary.Repository> repositories) {
            if (repositories.isEmpty()) {
                return;
            }
            addSection(g, Messages.tr("pom.repositories", repositories.size()), false, false);
            for (PomSummary.Repository r : repositories) {
                List<String> tags = new ArrayList<>();
                appendTag(tags, r.plugin() ? Messages.tr("pom.pluginRepository") : "");
                appendTag(tags, r.central() ? "" : Messages.tr("pom.notCentral"));
                addRow(
                        g,
                        () -> link(mono(r.id().isEmpty() ? Messages.tr("pom.untitled") : r.id(), "pom-name"), r.line()),
                        () -> {
                            Label url = mono(r.url(), "pom-value");
                            url.setWrapText(false);
                            return url;
                        },
                        () -> tagFlow(tags),
                        false,
                        r.id() + " " + r.url() + " " + String.join(" ", tags));
            }
        }

        private void addProfile(GridPane g, PomSummary.Profile profile, PomSummary s) {
            String id = profile.id().isEmpty() ? Messages.tr("pom.untitled") : profile.id();
            String title =
                    profile.activeByDefault() ? Messages.tr("pom.profileActive", id) : Messages.tr("pom.profile", id);
            // A profile heading is a section of its own: its rows (properties/dependencies/plugins are
            // sub-sections) collapse under it, and it is hidden when no row of it matches the filter.
            profileSection = null;
            Section heading = addSection(g, title, false, false);
            heading.titleLabel.getStyleClass().setAll("pom-profile-title");
            link(heading.titleLabel, profile.line());
            profileSection = heading;
            if (profile.activation().conditional()) {
                Node when = addFullWidth(
                        g,
                        styledLabel(
                                Messages.tr(
                                        "pom.activatesWhen",
                                        profile.activation().describe()),
                                "pom-activation"),
                        true);
                heading.extras.add(when);
            }
            addProperties(g, profile.properties(), true, false);
            addDependencies(
                    g, Messages.tr("pom.dependencies", profile.dependencies().size()), profile.dependencies(), s, true);
            addPlugins(g, Messages.tr("pom.plugins", profile.plugins().size()), profile.plugins(), s, true);
            if (profile.properties().isEmpty()
                    && profile.dependencies().isEmpty()
                    && profile.plugins().isEmpty()) {
                Node none = addFullWidth(g, styledLabel(Messages.tr("pom.nothingDeclared"), "pom-empty"), true);
                heading.extras.add(none);
            }
            current = heading; // sub-sections ended: anything more belongs to the profile again
            profileSection = null;
        }

        // --- cells -----------------------------------------------------------------------------------

        /** {@code groupId:} muted, {@code artifactId} in the foreground — the part being looked for reads
         *  first. Two labels in an HBox, neither wrapping: a name is never broken inside a word. */
        private static Node artifactName(String groupId, String artifactId) {
            HBox box = new HBox();
            box.getStyleClass().add("pom-name");
            box.setAlignment(Pos.CENTER_LEFT);
            box.setMinWidth(Region.USE_PREF_SIZE);
            if (!groupId.isEmpty()) {
                box.getChildren().add(mono(groupId + ":", "pom-group"));
            }
            box.getChildren().add(mono(artifactId, "pom-artifact"));
            return box;
        }

        private static Node versionCell(
                String written, String effective, boolean managed, String managedBy, PomSummary s) {
            String shown = !effective.isEmpty() ? effective : written;
            if (shown.isEmpty() || PomSummary.containsPlaceholder(shown)) {
                if (!managedBy.isEmpty()) {
                    return styledLabel("—", "pom-version-unknown"); // the tag says which BOM it probably comes from
                }
                boolean dangling = PomSummary.containsPlaceholder(written);
                String key = !dangling && s.parent() != null ? "pom.inherited" : "pom.unresolved";
                return styledLabel(Messages.tr(key), "pom-version-unknown");
            }
            return mono(shown, managed ? "pom-version-managed" : "pom-version");
        }

        /** Where an indirect version came from — the property reference as written, {@code managed}, or the
         *  file that manages it. */
        private static String versionSource(String written, String effective, boolean managed, String managedBy) {
            if (managed) {
                return managedBy.isEmpty() ? Messages.tr("pom.managed") : Messages.tr("pom.from", managedBy);
            }
            if (!managedBy.isEmpty()) {
                return Messages.tr("pom.probablyFrom", managedBy);
            }
            return !written.isEmpty() && !written.equals(effective) ? written : "";
        }

        private static List<String> dependencyTags(PomSummary.Dependency d, PomSummary s) {
            List<String> tags = new ArrayList<>();
            appendTag(tags, versionSource(d.version(), d.effectiveVersion(), d.managed(), d.managedBy()));
            // Scope is only worth the ink when it is not the default; type/classifier/optional always are.
            appendTag(tags, !d.scope().isEmpty() && !"compile".equals(d.scope()) ? d.scope() : "");
            appendTag(tags, !d.type().isEmpty() && !"jar".equals(d.type()) ? d.type() : "");
            appendTag(tags, d.classifier());
            appendTag(tags, d.optional() ? Messages.tr("pom.optional") : "");
            return tags;
        }

        private static void appendTag(List<String> tags, String tag) {
            if (!tag.isEmpty()) {
                tags.add(tag);
            }
        }

        /** The tags as one label each, separated by " · " labels, in a pane that wraps only between them. */
        private static @Nullable Node tagFlow(List<String> tags) {
            if (tags.isEmpty()) {
                return null;
            }
            FlowPane flow = new FlowPane(4, 0) {
                @Override
                protected double computeMinWidth(double height) {
                    // Never narrower than the widest tag: a FlowPane's own minimum is its wrap length, so a
                    // cramped column clipped "from junit-bom 5.11.0 (import)" to "from junit-" instead of
                    // letting the preview scroll sideways.
                    double widest = 0;
                    for (Node child : getManagedChildren()) {
                        widest = Math.max(widest, child.prefWidth(-1));
                    }
                    return snappedLeftInset() + widest + snappedRightInset();
                }
            };
            flow.getStyleClass().add("pom-tags");
            flow.setAlignment(Pos.CENTER_LEFT);
            // A FlowPane's preferred width is its wrap length (400 by default), which widened the grid past a
            // narrow split and wrapped the tags at 400 whatever the column got; ask for nothing and take the
            // column's slack instead, wrapping only when the tags really do not fit on one line.
            flow.setPrefWrapLength(1);
            for (int i = 0; i < tags.size(); i++) {
                if (i > 0) {
                    flow.getChildren().add(tagLabel("·"));
                }
                flow.getChildren().add(tagLabel(tags.get(i)));
            }
            return flow;
        }

        private static Label tagLabel(String text) {
            Label l = new Label(text);
            l.getStyleClass().add("pom-tag");
            l.setMinWidth(Region.USE_PREF_SIZE);
            return l;
        }

        /** Makes {@code node} take the editor to {@code line} (1-based) on click; a no-op without a target. */
        private <T extends Node> T link(T node, int line) {
            if (onNavigate == null || line <= 0) {
                return node;
            }
            node.getStyleClass().add("pom-link");
            node.setCursor(Cursor.HAND);
            node.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY) {
                    onNavigate.accept(line);
                    e.consume();
                }
            });
            if (node instanceof Control c) {
                ControlNames.tip(c, Messages.tr("pom.gotoLine", line));
            }
            return node;
        }

        // --- layout helpers --------------------------------------------------------------------------

        private static GridPane grid() {
            GridPane g = new GridPane();
            g.getStyleClass().add("pom-grid");
            ColumnConstraints name = new ColumnConstraints();
            name.setHalignment(HPos.LEFT);
            name.setMinWidth(Region.USE_PREF_SIZE); // never narrower than the widest groupId:artifactId
            ColumnConstraints version = new ColumnConstraints();
            version.setMinWidth(MIN_VERSION_COLUMN_WIDTH);
            version.setHalignment(HPos.LEFT);
            // The slack goes to the trailing tag column, so name and version stay together at the left rather
            // than being pushed apart across the whole width of a wide preview.
            ColumnConstraints tags = new ColumnConstraints();
            tags.setHgrow(Priority.ALWAYS);
            tags.setHalignment(HPos.LEFT);
            g.getColumnConstraints().addAll(name, version, tags);
            return g;
        }

        /** A row of name, version and tags, which holds one grid row. */
        private void addRow(
                GridPane g,
                Supplier<Node> name,
                java.util.function.@Nullable Supplier<@Nullable Node> version,
                java.util.function.@Nullable Supplier<@Nullable Node> tags,
                boolean indented,
                String searchText) {
            addRow(cells(g, name, version, tags, indented), 1, searchText);
        }

        /** Builds a row's name, version and tag cells into the grid row it is given. */
        private static RowMaker cells(
                GridPane g,
                Supplier<Node> name,
                java.util.function.@Nullable Supplier<@Nullable Node> version,
                java.util.function.@Nullable Supplier<@Nullable Node> tags,
                boolean indented) {
            return row -> {
                List<Node> nodes = new ArrayList<>(3);
                Node n = name.get();
                g.add(indent(n, indented), 0, row);
                nodes.add(n);
                Node v = version == null ? null : version.get();
                if (v != null) {
                    g.add(v, 1, row);
                    nodes.add(v);
                }
                Node t = tags == null ? null : tags.get();
                if (t != null) {
                    g.add(t, 2, row);
                    nodes.add(t);
                }
                return nodes;
            };
        }

        /** Adds a row to the current section, reserving {@code gridRows} rows of the grid for it; built when shown. */
        private void addRow(RowMaker maker, int gridRows, String searchText) {
            Row r = new Row(maker, searchText.toLowerCase(Locale.ROOT), nextGridRow, rowCount++);
            nextGridRow += gridRows;
            current().rows.add(r);
        }

        private Section current() {
            Section s = current;
            if (s == null) {
                throw new IllegalStateException("a row added before any section");
            }
            return s;
        }

        private Section addSection(GridPane g, String title, boolean indented, boolean collapsed) {
            Label label = styledLabel(title, "pom-section");
            Node node = addFullWidth(g, label, indented);
            Section s = new Section(node, label, profileSection);
            s.collapsed = collapsed;
            if (interactive) {
                label.setCursor(Cursor.HAND);
                label.setOnMouseClicked(e -> {
                    s.collapsed = !s.collapsed;
                    applyVisibility();
                    e.consume();
                });
            }
            sections.add(s);
            current = s;
            return s;
        }

        /** Adds a node spanning all three columns — section titles, profile titles, a plugin's goal list. */
        private Node addFullWidth(GridPane g, Node node, boolean indented) {
            GridPane.setColumnSpan(node, 3);
            g.add(indent(node, indented), 0, nextGridRow++);
            return node;
        }

        /** Applies the collapse state and the filter to every section (an active filter overrides collapsing). */
        private void applyVisibility() {
            boolean filtering = !filter.isEmpty();
            Set<Section> withMatches = new HashSet<>();
            int shown = 0;
            int wanted = 0;
            for (Section s : sections) {
                // A collapsed profile heading hides its sub-sections too; a filter overrides every collapse.
                boolean open = filtering || !s.collapsed && (s.parent == null || !s.parent.collapsed);
                for (Row r : s.rows) {
                    boolean visible = !filtering || r.searchText.contains(filter);
                    if (visible) {
                        withMatches.add(s);
                        if (s.parent != null) {
                            withMatches.add(s.parent);
                        }
                    }
                    boolean on = visible && open;
                    if (on) {
                        wanted++;
                        on = shown < cap();
                    }
                    if (on) {
                        shown++;
                    }
                    place(r, on);
                }
            }
            String cappedText = wanted > shown ? Messages.tr("pom.capped", shown, wanted) : "";
            capped.setText(cappedText);
            show(capped, !cappedText.isEmpty());
            for (Section s : sections) {
                boolean open = filtering || !s.collapsed && (s.parent == null || !s.parent.collapsed);
                boolean headingShown = s.parent == null || filtering || !s.parent.collapsed;
                show(s.title, headingShown && (!filtering || withMatches.contains(s)));
                for (Node extra : s.extras) {
                    show(extra, !filtering && open);
                }
                if (interactive) {
                    String text = s.titleLabel.getText();
                    String bare = text.startsWith("▸ ") || text.startsWith("▾ ") ? text.substring(2) : text;
                    s.titleLabel.setText((s.collapsed && !filtering ? "▸ " : "▾ ") + bare);
                }
            }
        }

        /**
         * Shows or hides a row, building it when it is first shown. The first {@link #MAX_ROWS} rows of the document
         * keep their nodes when hidden (a section folds and opens again at once); a row past them that the filter
         * hides again is dropped, so the grid never holds many more nodes than it shows.
         */
        private void place(Row r, boolean on) {
            List<Node> nodes = r.nodes;
            if (nodes == null && (on || r.order < cap())) {
                nodes = r.maker.make(r.gridRow);
                r.nodes = nodes;
            }
            if (nodes == null) {
                return;
            }
            if (!on && r.order >= cap()) {
                g.getChildren().removeAll(nodes);
                r.nodes = null;
                return;
            }
            for (Node n : nodes) {
                show(n, on);
            }
        }

        private static void show(Node n, boolean shown) {
            n.setVisible(shown);
            n.setManaged(shown);
        }

        private static Node indent(Node node, boolean indented) {
            if (indented) {
                GridPane.setMargin(node, PROFILE_INDENT);
            }
            return node;
        }

        private static Label mono(String text, String styleClass) {
            Label l = new Label(text);
            l.getStyleClass().addAll("pom-mono", styleClass);
            l.setMinWidth(Region.USE_PREF_SIZE);
            return l;
        }

        private static Label styledLabel(String text, String styleClass) {
            Label l = new Label(text);
            l.getStyleClass().add(styleClass);
            l.setWrapText(true);
            return l;
        }
    }
}
