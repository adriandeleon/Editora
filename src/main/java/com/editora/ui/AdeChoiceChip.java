package com.editora.ui;

import java.util.function.BiConsumer;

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
 * One of the composer's two chips (docs/ade-sessions.md, "Mode and model"): the chat's mode or model, a menu of the
 * agent's choices with the one in force ticked. A mode that skips approval prompts (Auto, bypass) is amber and marked
 * ⚠, in the chip and in its menu, so it does not rest on colour (ACC-05). Disabled, the chip's reason is its tooltip:
 * on this holder, as a disabled control takes no mouse events of its own. FX thread.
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
        button.setText(shown.risky() ? "⚠ " + shown.name() : shown.name());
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
