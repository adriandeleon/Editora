package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

import com.editora.editor.ControlNames;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The card groups of the Project Map's canvas (Map gaps round 4, item 5): several working sets on one canvas, each
 * card in at most one group. A group is named — after the working set it was added from (⋯ → Working sets ▸ Add to
 * Map), or as the user names it — and has a colour from {@link #COLOURS}. Its cards are drawn inside a soft outline of
 * that colour, on the cards' connector canvas, with a chip naming the group at its top left: dragging the chip (or
 * Alt+arrows on it) moves the group, and its menu saves, tidies, closes or dissolves the group, or picks another
 * colour. A card opened from a grouped card joins that card's group ({@link #inherit}).
 *
 * <p>(Not a "card group" of {@link MapCards}: that is a file card with the declaration cards its Structure column
 * keeps.)
 */
final class MapCardSets {

    /** How many colours the groups take, in order; a new group takes the first no other group has. */
    static final int COLOURS = 6;

    /** The palette's colours' names, as a row or a pick list says them. */
    static final List<String> COLOUR_KEYS = List.of(
            "project.map.group.colour.0",
            "project.map.group.colour.1",
            "project.map.group.colour.2",
            "project.map.group.colour.3",
            "project.map.group.colour.4",
            "project.map.group.colour.5");

    /** The hues of the palette, in degrees: blue, green, amber, rose, violet, teal. */
    private static final double[] HUES = {212, 142, 38, 340, 270, 180};

    /** How far a group's outline stands off its cards, unzoomed. */
    static final double PAD = 10;

    /** How far Alt+arrows on a chip move its group, unzoomed. */
    static final double STEP = 24;

    /** What the groups need of the Map. */
    interface Host {
        /** The cards open now, any order; a group shows only those that are visible. */
        List<ProjectMapPreview> openCards();

        /** A card's box as drawn, {@code {x, y, w, h}} in the map area's pixels. */
        double[] drawnBounds(ProjectMapPreview card);

        /** The map's zoom: the outline's padding and the chip follow it. */
        double zoom();

        /** Where the chips stand: the cards' own pane. */
        Pane canvasHost();

        /** Moves {@code cards} by {@code dx}, {@code dy} (what is stuck on them with them), and redraws. */
        void move(List<ProjectMapPreview> cards, double dx, double dy);

        /** The group's menu, as its chip shows it: Save, Tidy, Close, Ungroup, Colour ▸. */
        List<MenuItem> groupMenu(String group);

        /** The groups changed (a card joined or left, a colour): the connectors are drawn again, the workspace told. */
        void changed();
    }

    private final Host host;
    private final Map<ProjectMapPreview, String> member = new IdentityHashMap<>();
    private final Map<String, Integer> colours = new LinkedHashMap<>();
    private final Map<String, Button> chips = new HashMap<>();
    private final ContextMenu chipMenu = new ContextMenu();
    private double dragX;
    private double dragY;
    private boolean dragged;

    MapCardSets(Host host) {
        this.host = host;
    }

    // --- membership ------------------------------------------------------------------------------------------------

    /** The group {@code card} is in, or null. */
    @Nullable
    String groupOf(ProjectMapPreview card) {
        return member.get(card);
    }

    /** {@code card} joins {@code group} (leaving any other); a new group takes the first free colour. */
    void join(ProjectMapPreview card, String group) {
        String name = group.strip();
        if (name.isEmpty()) {
            return;
        }
        member.put(card, name);
        colours.computeIfAbsent(name, ignored -> freeColour());
        raise(name); // a card joined: its group's chip comes over the cards, once (not on every paint)
        host.changed();
    }

    /** {@code card} leaves its group; a group left with no card goes, colour and chip. */
    void leave(ProjectMapPreview card) {
        String was = member.remove(card);
        if (was != null) {
            if (!member.containsValue(was)) {
                forget(was);
            }
            host.changed();
        }
    }

    /** A card opened from {@code from} joins {@code from}'s group, if it has one and {@code to} has none. */
    void inherit(@Nullable ProjectMapPreview from, ProjectMapPreview to) {
        String group = from == null ? null : member.get(from);
        if (group != null && !member.containsKey(to)) {
            join(to, group);
        }
    }

    /** {@code card} closed: it leaves its group. */
    void cardClosed(ProjectMapPreview card) {
        leave(card);
    }

    /** Ungroup: the group's cards stay where they are, the outline and chip go. */
    void ungroup(String group) {
        member.values().removeIf(group::equals);
        forget(group);
        host.changed();
    }

    /** Every group goes (a root change, Close All). */
    void clear() {
        member.clear();
        for (String group : List.copyOf(chips.keySet())) {
            forget(group);
        }
        colours.clear();
    }

    private void forget(String group) {
        colours.remove(group);
        Button chip = chips.remove(group);
        if (chip != null) {
            host.canvasHost().getChildren().remove(chip);
        }
    }

    /** The open cards of {@code group}, in the order the Map lists them. */
    List<ProjectMapPreview> members(String group) {
        List<ProjectMapPreview> out = new ArrayList<>();
        for (ProjectMapPreview card : host.openCards()) {
            if (group.equals(member.get(card))) {
                out.add(card);
            }
        }
        return out;
    }

    /**
     * The groups on the canvas, by name ignoring case: those with a card. A colour remembered for a group none of
     * whose cards came back (a file deleted or renamed meanwhile) is not a group to move a card into.
     */
    List<String> groups() {
        List<String> out = new ArrayList<>();
        for (String group : colours.keySet()) {
            if (member.containsValue(group)) {
                out.add(group);
            }
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Whether {@code group} is on the canvas (ignoring case). */
    @Nullable
    String find(String group) {
        for (String name : colours.keySet()) {
            if (name.equalsIgnoreCase(group.strip())) {
                return name;
            }
        }
        return null;
    }

    // --- colours ---------------------------------------------------------------------------------------------------

    /** {@code group}'s colour: an index into the palette. */
    int colourOf(String group) {
        return colours.getOrDefault(group, 0);
    }

    /** {@code group} takes the palette's colour {@code index}. */
    void setColour(String group, int index) {
        if (colours.containsKey(group)) {
            colours.put(group, Math.floorMod(index, COLOURS));
            Button chip = chips.get(group);
            if (chip != null) {
                styleChip(chip, group);
            }
            host.changed();
        }
    }

    /**
     * The groups' colours for the workspace: those of groups with a card, and of {@code waiting} (groups whose cards
     * are still being brought back). A colour remembered for a group none of whose cards came back is not kept, so it
     * does not stay in the workspace for ever.
     */
    Map<String, Integer> coloursToKeep(java.util.Collection<String> waiting) {
        Map<String, Integer> out = new LinkedHashMap<>();
        colours.forEach((group, index) -> {
            if (member.containsValue(group) || waiting.contains(group)) {
                out.put(group, index);
            }
        });
        return Map.copyOf(out);
    }

    /** Colours remembered for groups that are not on the canvas yet: used when their cards join them. */
    void rememberColours(Map<String, Integer> remembered) {
        remembered.forEach((group, index) -> {
            if (!group.isBlank()) {
                colours.put(group, Math.floorMod(index, COLOURS));
            }
        });
    }

    /** The palette's colour {@code index}, as the outline and chip draw it. Pure. */
    static Color colour(int index) {
        return Color.hsb(HUES[Math.floorMod(index, COLOURS)], 0.62, 0.82);
    }

    /** The first palette index no group on the canvas has, or the least used one when all are taken. */
    private int freeColour() {
        int[] used = new int[COLOURS];
        colours.values().forEach(index -> used[Math.floorMod(index, COLOURS)]++);
        int best = 0;
        for (int i = 1; i < COLOURS; i++) {
            if (used[i] < used[best]) {
                best = i;
            }
        }
        return best;
    }

    // --- drawing ---------------------------------------------------------------------------------------------------

    /**
     * The smallest box holding {@code boxes} ({@code {x, y, w, h}} each), grown by {@code pad} on every side, or null
     * for none. Pure.
     */
    static double @Nullable [] bounds(List<double[]> boxes, double pad) {
        if (boxes.isEmpty()) {
            return null;
        }
        double left = Double.MAX_VALUE;
        double top = Double.MAX_VALUE;
        double right = -Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;
        for (double[] box : boxes) {
            left = Math.min(left, box[0]);
            top = Math.min(top, box[1]);
            right = Math.max(right, box[0] + box[2]);
            bottom = Math.max(bottom, box[1] + box[3]);
        }
        return new double[] {left - pad, top - pad, right - left + 2 * pad, bottom - top + 2 * pad};
    }

    /** {@code group}'s outline as drawn, {@code {x, y, w, h}}, or null when none of its cards is in sight. */
    double @Nullable [] outline(String group) {
        List<double[]> boxes = new ArrayList<>();
        for (ProjectMapPreview card : members(group)) {
            if (card.isVisible() && card.getWidth() > 0) {
                boxes.add(host.drawnBounds(card));
            }
        }
        return bounds(boxes, PAD * host.zoom());
    }

    /**
     * Draws every group's outline on the connector canvas — a soft fill and a line of its colour, round-cornered —
     * and puts each group's chip at its top left. A group none of whose cards is in sight has neither.
     */
    void draw(GraphicsContext g) {
        double alpha = g.getGlobalAlpha();
        double radius = 14 * host.zoom();
        for (String group : List.copyOf(colours.keySet())) {
            double[] box = outline(group);
            Button chip = chips.get(group);
            if (box == null) {
                if (chip != null) {
                    chip.setVisible(false);
                }
                continue;
            }
            Color colour = colour(colourOf(group));
            g.setGlobalAlpha(0.07);
            g.setFill(colour);
            g.fillRoundRect(box[0], box[1], box[2], box[3], radius, radius);
            g.setGlobalAlpha(0.75);
            g.setStroke(colour);
            g.setLineWidth(1.5);
            g.strokeRoundRect(box[0], box[1], box[2], box[3], radius, radius);
            placeChip(group, box);
        }
        g.setGlobalAlpha(alpha);
    }

    private void placeChip(String group, double[] box) {
        Button chip = chips.computeIfAbsent(group, this::makeChip);
        chip.setVisible(true);
        chip.autosize();
        // Above the outline; at the map area's top edge, not above it, where it could be neither seen nor pressed.
        chip.relocate(box[0], Math.max(0, box[1] - chip.getHeight() - 2));
        // Not raised here: this runs on every connector paint, and raising it each time would put it over cards of
        // other groups and the trail's bar and editor, and reorder the cards' pane on every paint with two groups.
        // It is the pane's last child when made (makeChip), and is raised when a card joins or the group is moved.
    }

    /** {@code group}'s chip, if drawn, over everything else in the cards' pane; nothing when it is already. */
    private void raise(String group) {
        Button chip = chips.get(group);
        if (chip != null) {
            var children = host.canvasHost().getChildren();
            if (!children.isEmpty() && children.getLast() != chip) {
                chip.toFront();
            }
        }
    }

    // --- the chip --------------------------------------------------------------------------------------------------

    private Button makeChip(String group) {
        Button chip = new Button(group);
        chip.getStyleClass().add("project-map-group-chip");
        chip.setMnemonicParsing(false);
        chip.setManaged(false);
        chip.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        ControlNames.tip(chip, tr("project.map.group.chipTip", group));
        chip.setAccessibleHelp(tr("project.map.group.chipTip", group));
        styleChip(chip, group);
        // A press and a drag move the group (not an action: its menu, Enter or the context menu, is); a press
        // that does not drag opens the menu.
        chip.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                dragX = event.getScreenX();
                dragY = event.getScreenY();
                dragged = false;
            }
        });
        chip.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                double dx = event.getScreenX() - dragX;
                double dy = event.getScreenY() - dragY;
                dragX = event.getScreenX();
                dragY = event.getScreenY();
                dragged = true;
                raise(group);
                host.move(members(group), dx, dy);
                event.consume();
            }
        });
        chip.setOnAction(event -> {
            if (dragged) {
                dragged = false;
                return;
            }
            showMenu(chip, group);
        });
        chip.setOnContextMenuRequested(event -> {
            showMenu(chip, group);
            event.consume();
        });
        chip.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            double[] step = altStep(event);
            if (step != null) {
                raise(group);
                host.move(members(group), step[0] * STEP * host.zoom(), step[1] * STEP * host.zoom());
                event.consume();
            }
        });
        host.canvasHost().getChildren().add(chip);
        // The canvas paints inside a layout pass, after that pulse's CSS: without this the chip would have no skin
        // until the next pulse, so it would measure as nothing (drawn at the wrong height) and a press on it would
        // not give it the keyboard (ButtonBehavior, which requests focus, comes with the skin).
        chip.applyCss();
        return chip;
    }

    private void styleChip(Button chip, String group) {
        Color colour = colour(colourOf(group));
        chip.setStyle("-fx-background-color: " + web(colour) + "; -fx-text-fill: "
                + (colour.getBrightness() > 0.7 && colour.getHue() > 30 && colour.getHue() < 200 ? "#1b1f24" : "white")
                + ";");
    }

    private void showMenu(Button chip, String group) {
        chipMenu.getItems().setAll(host.groupMenu(group));
        chipMenu.show(chip, javafx.geometry.Side.BOTTOM, 0, 2);
    }

    /** The direction Alt with an arrow moves a group: {@code {dx, dy}} in steps, or null for any other key. Pure. */
    static double @Nullable [] altStep(KeyEvent event) {
        if (event.getEventType() != KeyEvent.KEY_PRESSED
                || !event.isAltDown()
                || event.isControlDown()
                || event.isShiftDown()
                || event.isMetaDown()) {
            return null;
        }
        KeyCode code = event.getCode();
        return switch (code) {
            case LEFT -> new double[] {-1, 0};
            case RIGHT -> new double[] {1, 0};
            case UP -> new double[] {0, -1};
            case DOWN -> new double[] {0, 1};
            default -> null;
        };
    }

    /** The chip of {@code group}, or null before it is drawn. For tests. */
    @Nullable
    Button chip(String group) {
        return chips.get(group);
    }

    /** The group whose chip has the keyboard, or null. */
    @Nullable
    String focusedChip() {
        for (Map.Entry<String, Button> entry : chips.entrySet()) {
            if (entry.getValue().isFocused()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static String web(Color colour) {
        return String.format(
                Locale.ROOT,
                "#%02x%02x%02x",
                (int) Math.round(colour.getRed() * 255),
                (int) Math.round(colour.getGreen() * 255),
                (int) Math.round(colour.getBlue() * 255));
    }
}
