package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import javafx.geometry.Side;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One of the composer's choice chips (docs/ade-sessions.md, "Mode and model"): the chat's mode, model or effort, a
 * menu of the agent's choices with the one in force ticked. Drawn as a pill on the card's bar with a small caret, no
 * dropdown-button chrome (P4, docs/ade-ui-design.md, "Composer"). A mode that skips approval prompts (Auto, bypass) is amber and marked
 * ⚠, in the chip and in its menu, so it does not rest on colour (ACC-05). Disabled, the chip's reason is its tooltip:
 * on this holder, as a disabled control takes no mouse events of its own. Its tooltip names the chords of the chip's
 * commands, read from the keymap in use (TBAR-03), and its menu opens upward, over the composer at the window's foot
 * (ADE UI/UX review 2026-12-11, C19 and C20). FX thread.
 */
final class AdeChoiceChip extends StackPane {

    final MenuButton button = new MenuButton();
    private final AdeAgentChoices.Kind kind;
    private final BiConsumer<AdeAgentChoices.Kind, String> onPick;
    /** The disabled chip's reason, on the holder; made the first time the chip is disabled. */
    private @Nullable Tooltip reason;

    private AdeAgentChoices.@Nullable State state;

    AdeChoiceChip(AdeAgentChoices.Kind kind, BiConsumer<AdeAgentChoices.Kind, String> onPick) {
        this.kind = kind;
        this.onPick = onPick;
        button.getStyleClass()
                .addAll(
                        "ade-composer-chip",
                        switch (kind) {
                            case MODE -> "ade-composer-mode";
                            case MODEL -> "ade-composer-model";
                            case EFFORT -> "ade-composer-effort";
                        });
        button.setMinWidth(0);
        button.setMaxWidth(UiZoom.px(200));
        button.setPopupSide(Side.TOP); // the composer sits at the window's foot: the menu opens over it, not off it
        // A keymap switch names the chords again (CommandTips.refresh, from the window's settingsApplied).
        CommandTips.follow(button, () -> {
            AdeAgentChoices.State shown = state;
            if (shown != null) {
                show(shown);
            }
        });
        getChildren().add(button);
        setVisible(false);
        setManaged(false);
    }

    /** Shows {@code shown}; null hides the chip (no chat shown). */
    void show(AdeAgentChoices.@Nullable State shown) {
        this.state = shown;
        setVisible(shown != null);
        setManaged(shown != null);
        if (shown == null) {
            return;
        }
        boolean mode = kind == AdeAgentChoices.Kind.MODE;
        button.setText(chipText(kind, shown));
        button.getStyleClass().remove("ade-composer-chip-warn");
        if (shown.risky()) {
            button.getStyleClass().add("ade-composer-chip-warn");
        }
        ToggleGroup group = new ToggleGroup();
        button.getItems().clear();
        String current = shown.current() == null ? "" : shown.current();
        for (AdeAgentChoices.Option o : shown.options()) {
            boolean risky = mode && AdeAgentChoices.risky(o.id());
            RadioMenuItem item = new RadioMenuItem(itemText(o, risky));
            item.setToggleGroup(group);
            item.setSelected(o.id().equals(current));
            item.setOnAction(e -> onPick.accept(kind, o.id()));
            button.getItems().add(item);
        }
        String tip;
        if (!shown.enabled()) {
            tip = String.valueOf(shown.why());
        } else {
            tip = tr(key("tip"), shown.name());
            if (shown.risky()) {
                tip += " " + tr("ade.choice.mode.risky", shown.name());
            }
            if (shown.later()) {
                tip += " " + tr("ade.choice.later");
            }
            List<String> keys = chordLines(kind, id -> {
                com.editora.command.KeymapManager keymap = com.editora.command.TextInputKeymap.sharedKeymap();
                return keymap == null ? null : keymap.displayChord(id);
            });
            if (!keys.isEmpty()) {
                tip += "\n" + String.join("\n", keys);
            }
        }
        button.setDisable(!shown.enabled());
        ControlNames.tip(button, tip);
        button.setAccessibleText(tr(key("accessible"), shown.name()));
        button.setAccessibleHelp(tip);
        Tooltip held = reason;
        if (shown.enabled()) {
            if (held != null) {
                Tooltip.uninstall(this, held);
            }
        } else {
            if (held == null) {
                held = ControlNames.tooltip();
                reason = held;
            }
            held.setText(tip);
            Tooltip.install(this, held);
        }
    }

    /**
     * What the chip says: the choice's name, marked ⚠ for a risky mode; the effort chip says what it is ("Effort:
     * High"), as a bare level would not on the composer's bar (P4). Pure but for the catalog.
     */
    static String chipText(AdeAgentChoices.Kind kind, AdeAgentChoices.State shown) {
        if (kind == AdeAgentChoices.Kind.EFFORT) {
            return tr("ade.choice.effort.chip", shown.name());
        }
        return shown.risky() ? "⚠ " + shown.name() : shown.name();
    }

    /** The commands a chip of {@code kind} stands for: Choose Mode and Next Mode, Choose Model; none for effort. */
    static List<String> commandsOf(AdeAgentChoices.Kind kind) {
        return switch (kind) {
            case MODE -> List.of(AdeSessions.SELECT_MODE, AdeSessions.CYCLE_MODE);
            case MODEL -> List.of(AdeSessions.SELECT_MODEL);
            case EFFORT -> List.of();
        };
    }

    /**
     * The tooltip's lines for {@code kind}'s commands that have a chord in {@code chords} (a display chord, or null
     * when unbound): each command's ADE title and its chord, "Choose Mode… (Ctrl+Alt+.)". Pure but for the catalog.
     */
    static List<String> chordLines(
            AdeAgentChoices.Kind kind, java.util.function.Function<String, @Nullable String> chords) {
        List<String> lines = new ArrayList<>();
        for (String id : commandsOf(kind)) {
            String chord = chords.apply(id);
            if (chord != null && !chord.isBlank()) {
                String own = AdeChrome.ownTitle(id);
                lines.add(CommandTips.withChord(own != null ? own : CommandTips.title(id), chord));
            }
        }
        return lines;
    }

    /** The chip's message key {@code ade.choice.<kind>.<suffix>}. */
    private String key(String suffix) {
        return "ade.choice." + kind.name().toLowerCase(java.util.Locale.ROOT) + "." + suffix;
    }

    /**
     * A menu row: the choice's name, ⚠ for a risky mode, and what the agent says of it after a dash, so the menu says
     * what the picker says (ADE review 2026-12-10, U13). Pure.
     */
    static String itemText(AdeAgentChoices.Option o, boolean risky) {
        String name = risky ? tr("ade.choice.riskyItem", o.name()) : o.name();
        String about = o.description().strip();
        return about.isEmpty() || about.equalsIgnoreCase(o.name()) ? name : tr("ade.choice.item", name, about);
    }

    /** The menu's rows as shown (tests). */
    java.util.List<String> itemTexts() {
        return button.getItems().stream()
                .map(javafx.scene.control.MenuItem::getText)
                .toList();
    }

    /** What the chip shows, or null while hidden (tests). */
    AdeAgentChoices.@Nullable State state() {
        return state;
    }
}
