package com.editora.editor.lsp;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.util.Duration;

import com.editora.editor.PopupSheets;
import com.editora.editor.UiZoom;
import com.editora.editor.completion.CaretPopupPlacement;
import com.editora.text.ColorChoice;
import com.editora.text.ColorSwatch;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The colour picker a colour swatch opens (or {@code lsp.pickColor} at the caret): the literal's colour as hue,
 * saturation, brightness and opacity sliders and a hex field, and the ways the language server would write the picked
 * colour ({@code textDocument/colorPresentation}: {@code rgb()}, {@code hsl()}, hex …). Choosing one writes it; the
 * caller applies its edits as one undo step.
 *
 * <p>Unlike the completion and code-action lists this popup takes the keyboard: Tab moves between the hex field, the
 * sliders and the list, the arrows move a slider or the list's selection, Enter writes the selected form and Escape
 * closes without writing. The server is asked again {@link #ASK_DELAY} after the colour stops changing; an answer for
 * a colour since changed is dropped, and Enter before the answer writes the answer once it lands. It reuses the
 * completion popup's surface classes, so it follows the theme with no new colours.
 */
public final class ColorPickerPopup {

    /** How a picked colour is turned into the forms to write: the server, or the fallback without one. */
    public interface Presenter {
        void present(ColorSwatch picked, Consumer<List<ColorChoice>> answer);
    }

    /** How long the colour has to stay still before the server is asked how to write it. */
    static final Duration ASK_DELAY = Duration.millis(120);

    private static final double SWATCH_PX = 28;

    private final Popup popup = new Popup();
    private final Region was = new Region();
    private final Region now = new Region();
    private final TextField hex = new TextField();
    private final Slider hue = slider(360);
    private final Slider saturation = slider(100);
    private final Slider brightness = slider(100);
    private final Slider opacity = slider(100);
    private final ListView<ColorChoice> list = new ListView<>();
    private final Label note = new Label();
    private final PauseTransition ask = new PauseTransition(ASK_DELAY);

    private ColorSwatch literal = new ColorSwatch(0, 0, 0, 0, 0, 1);
    private String literalText = "";
    private Presenter presenter = (picked, answer) -> answer.accept(List.of());
    private Consumer<ColorChoice> onApply = c -> {};
    private Color color = Color.BLACK;
    /** Bumped on every colour change: an answer asked for an older colour is dropped. */
    private long generation;
    /** The generation the list answers; the list is current when it equals {@link #generation}. */
    private long answered = -1;
    /** Enter came before the answer: write the preferred form when it lands. */
    private boolean applyWhenAnswered;
    /** Set while the controls are being set from {@link #color}, so they do not feed back into it. */
    private boolean syncing;

    public ColorPickerPopup() {
        was.getStyleClass().add("color-picker-was");
        now.getStyleClass().add("color-picker-now");
        for (Region r : List.of(was, now)) {
            UiZoom.follow(r, () -> r.setPrefSize(UiZoom.px(SWATCH_PX), UiZoom.px(SWATCH_PX)));
        }
        hex.setPrefColumnCount(10);
        hex.setAccessibleText(tr("colorPicker.hex"));
        hex.textProperty().addListener((obs, old, text) -> {
            if (!syncing) {
                Color parsed = parseHex(text);
                if (parsed != null) {
                    setColor(parsed, From.HEX);
                }
            }
        });
        HBox head = new HBox(was, now, hex);
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 8);
        HBox.setHgrow(hex, Priority.ALWAYS);

        GridPane sliders = new GridPane();
        UiZoom.follow(sliders, () -> {
            sliders.setHgap(UiZoom.px(8));
            sliders.setVgap(UiZoom.px(4));
        });
        addSlider(sliders, 0, "colorPicker.hue", hue);
        addSlider(sliders, 1, "colorPicker.saturation", saturation);
        addSlider(sliders, 2, "colorPicker.brightness", brightness);
        addSlider(sliders, 3, "colorPicker.opacity", opacity);
        for (Slider s : List.of(hue, saturation, brightness, opacity)) {
            s.valueProperty().addListener((obs, old, v) -> {
                if (!syncing) {
                    setColor(
                            Color.hsb(
                                    hue.getValue() % 360,
                                    saturation.getValue() / 100,
                                    brightness.getValue() / 100,
                                    opacity.getValue() / 100),
                            From.SLIDERS);
                }
            });
        }

        Label writeAs = new Label(tr("colorPicker.writeAs"));
        writeAs.setLabelFor(list);
        list.getStyleClass().addAll("completion-list", "color-picker-list");
        list.setAccessibleText(tr("colorPicker.writeAs"));
        UiZoom.follow(list, () -> {
            list.setFixedCellSize(UiZoom.px(24));
            list.setPrefHeight(UiZoom.px(24 * 8 + 4)); // the CSS server offers eight forms
        });
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(@Nullable ColorChoice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.label());
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && CodeActionPopup.onRow(e.getTarget())) {
                apply();
            }
        });
        note.getStyleClass().add("completion-detail");
        note.setWrapText(true);
        note.managedProperty().bind(note.textProperty().isNotEmpty()); // no gap while there is nothing to say
        note.visibleProperty().bind(note.managedProperty());
        Label hint = new Label(tr("colorPicker.hint"));
        hint.getStyleClass().add("completion-detail");

        VBox box = new VBox(head, sliders, writeAs, list, note, hint);
        box.getStyleClass().addAll("completion-popup", "color-picker-popup");
        UiZoom.spacing(box, 6);
        UiZoom.follow(box, () -> box.setPrefWidth(UiZoom.px(320)));
        box.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if ((e.getCode() == KeyCode.UP || e.getCode() == KeyCode.DOWN) && hex.isFocused()) {
                e.consume(); // the hex field has no use for them: they move the list, as in a combo box
                int n = list.getItems().size();
                if (n > 0) {
                    int i = list.getSelectionModel().getSelectedIndex();
                    list.getSelectionModel().select(Math.floorMod(i + (e.getCode() == KeyCode.UP ? -1 : 1), n));
                    list.scrollTo(list.getSelectionModel().getSelectedIndex());
                }
            } else if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                apply();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                hide();
            }
        });
        popup.getContent().add(box);
        popup.setAutoFix(true);
        popup.setAutoHide(true); // a click elsewhere closes it without writing, as Escape does
        ask.setOnFinished(e -> askServer());
    }

    private static Slider slider(double max) {
        Slider s = new Slider(0, max, 0);
        s.setBlockIncrement(max / 100);
        s.setFocusTraversable(true);
        return s;
    }

    private static void addSlider(GridPane grid, int row, String key, Slider slider) {
        Label label = new Label(tr(key));
        label.setLabelFor(slider);
        slider.setAccessibleText(tr(key));
        GridPane.setHgrow(slider, Priority.ALWAYS);
        grid.addRow(row, label, slider);
    }

    /**
     * Opens the picker for {@code literal} (its text {@code literalText}, used to preselect the form it is written in)
     * under {@code anchorScreen} — the literal's bounds on screen — in {@code owner}'s window. {@code onApply} gets
     * the chosen form; the popup closes first.
     */
    public void show(
            Node owner,
            Bounds anchorScreen,
            ColorSwatch literal,
            String literalText,
            Presenter presenter,
            Consumer<ColorChoice> onApply) {
        this.literal = literal;
        this.literalText = literalText;
        this.presenter = presenter;
        this.onApply = onApply;
        Color start =
                new Color(clamp(literal.red()), clamp(literal.green()), clamp(literal.blue()), clamp(literal.alpha()));
        was.setStyle("-fx-background-color: -color-fg-muted, " + css(start) + "; -fx-background-insets: 0, 1;");
        list.getItems().clear();
        answered = -1;
        applyWhenAnswered = false;
        setColor(start, From.ELSEWHERE);
        ask.stop();
        askServer(); // the forms of the colour as it is, at once
        if (owner.getScene() != null) {
            PopupSheets.followOwnerTheme(
                    (javafx.scene.Parent) popup.getContent().getFirst(),
                    owner.getScene().getWindow());
        }
        popup.show(owner, anchorScreen.getMinX(), anchorScreen.getMaxY());
        double top = CaretPopupPlacement.top(anchorScreen, popup.getHeight());
        if (top < anchorScreen.getMinY()) {
            popup.setAnchorY(top);
        }
        hex.requestFocus();
        hex.selectAll();
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void hide() {
        ask.stop();
        applyWhenAnswered = false;
        popup.hide();
    }

    /** The colour picked so far. */
    public Color color() {
        return color;
    }

    /** The forms the list offers now. */
    public List<ColorChoice> choices() {
        return List.copyOf(list.getItems());
    }

    /** The form Enter writes, or null when the list is empty. */
    public @Nullable ColorChoice selected() {
        return list.getSelectionModel().getSelectedItem();
    }

    /** Selects the {@code index}th form (as the arrows or a click do). */
    public void select(int index) {
        list.getSelectionModel().select(index);
    }

    /** Picks {@code c}, as the sliders and the hex field do. */
    public void setColor(Color c) {
        setColor(c, From.ELSEWHERE);
    }

    /** Which control the colour came from: that one is not set back (a grey's hue slider would snap to 0). */
    private enum From {
        HEX,
        SLIDERS,
        ELSEWHERE
    }

    /**
     * Writes the selected form and closes, as Enter does. Before the server answered for the colour picked last it
     * waits for that answer; with no form to write it says so and stays open.
     */
    public void apply() {
        if (answered != generation) {
            applyWhenAnswered = true;
            return;
        }
        ColorChoice chosen = selected();
        if (chosen == null) {
            note.setText(tr("colorPicker.noForms"));
            return;
        }
        hide();
        onApply.accept(chosen);
    }

    private void setColor(Color c, From from) {
        color = c;
        syncing = true;
        try {
            if (from != From.HEX) {
                hex.setText(toHex(c));
            }
            if (from != From.SLIDERS) {
                hue.setValue(c.getHue());
                saturation.setValue(c.getSaturation() * 100);
                brightness.setValue(c.getBrightness() * 100);
                opacity.setValue(c.getOpacity() * 100);
            }
        } finally {
            syncing = false;
        }
        now.setStyle("-fx-background-color: -color-fg-muted, " + css(c) + "; -fx-background-insets: 0, 1;");
        generation++;
        if (popup.isShowing()) {
            ask.playFromStart();
        }
    }

    private void askServer() {
        long asked = generation;
        ColorSwatch picked = literal.withColor(color.getRed(), color.getGreen(), color.getBlue(), color.getOpacity());
        presenter.present(picked, forms -> {
            if (asked != generation) {
                return; // the colour changed since; its own answer is on the way
            }
            int keep = list.getSelectionModel().getSelectedIndex();
            list.getItems().setAll(forms);
            answered = asked;
            note.setText(forms.isEmpty() ? tr("colorPicker.noForms") : "");
            if (!forms.isEmpty()) {
                list.getSelectionModel()
                        .select(keep >= 0 && keep < forms.size() ? keep : preferred(forms, literalText));
            }
            if (applyWhenAnswered) {
                applyWhenAnswered = false;
                apply();
            }
        });
    }

    /**
     * The form to preselect: the first one written the way the literal is ({@code #…}, {@code rgb(…)}, {@code hsl(…)},
     * a name …), else the server's first. Pure.
     */
    static int preferred(List<ColorChoice> forms, String literalText) {
        String kind = kind(literalText);
        for (int i = 0; i < forms.size(); i++) {
            if (kind(forms.get(i).label()).equals(kind)) {
                return i;
            }
        }
        return 0;
    }

    /** How a colour is written: {@code #} for hex, the function's name ({@code rgb}, {@code hsla} …), else text. */
    static String kind(String text) {
        String t = text.strip().toLowerCase(Locale.ROOT);
        if (t.startsWith("#")) {
            return "#";
        }
        int paren = t.indexOf('(');
        if (paren <= 0) {
            return "name";
        }
        String fn = t.substring(0, paren).strip();
        return fn.equals("rgba") || fn.equals("hsla") ? fn.substring(0, 3) : fn; // rgba() and rgb() are one form
    }

    /** {@code #rrggbb}, or {@code #rrggbbaa} when not opaque. Pure. */
    static String toHex(Color c) {
        int r = channel(c.getRed());
        int g = channel(c.getGreen());
        int b = channel(c.getBlue());
        int a = channel(c.getOpacity());
        return a == 255
                ? String.format(Locale.ROOT, "#%02x%02x%02x", r, g, b)
                : String.format(Locale.ROOT, "#%02x%02x%02x%02x", r, g, b, a);
    }

    /** {@code #rgb}, {@code #rgba}, {@code #rrggbb} or {@code #rrggbbaa} (the {@code #} optional), else null. Pure. */
    static @Nullable Color parseHex(String text) {
        String t = text.strip();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        if (!t.matches("[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) {
            return null;
        }
        if (t.length() <= 4) {
            StringBuilder wide = new StringBuilder(8);
            for (char ch : t.toCharArray()) {
                wide.append(ch).append(ch);
            }
            t = wide.toString();
        }
        int r = Integer.parseInt(t.substring(0, 2), 16);
        int g = Integer.parseInt(t.substring(2, 4), 16);
        int b = Integer.parseInt(t.substring(4, 6), 16);
        int a = t.length() == 8 ? Integer.parseInt(t.substring(6, 8), 16) : 255;
        return Color.rgb(r, g, b, a / 255.0);
    }

    private static int channel(double v) {
        return (int) Math.round(clamp(v) * 255);
    }

    private static double clamp(double v) {
        return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
    }

    private static String css(Color c) {
        String h = toHex(c);
        return h.length() == 7 ? h + "ff" : h;
    }
}
