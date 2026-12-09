package com.editora.ui;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

import org.jspecify.annotations.Nullable;

/**
 * Holds a label whose text changes all the time, the caret position, so that a change that keeps its width lays
 * out the label and nothing above it.
 *
 * <p>Two things made the status bar's Ln/Col segment lay out the whole window on every keystroke. JavaFX's
 * {@code Label} re-sets its skin's children on every {@code setText}, and a children change calls {@code
 * requestLayout()}, which dirties every ancestor up to the scene root whether or not the label's size changed. And
 * the size did change, nearly every time: Inter's digits are proportional ({@code 1} is 5.3 px at 13 px, {@code 4}
 * is 8.4), so "Col 41" and "Col 44" are different widths, and every segment to its right moved as you typed.
 *
 * <p>So the label is an unmanaged child here, which makes it a layout root: its own {@code requestLayout()} lays
 * out only itself. This box is what the status bar lays out, and it is as wide as the label's text with every digit
 * replaced by the font's widest one: it changes width only when the text gets or loses a character, and only then
 * asks its parent for a layout. The label fills the box; its text is left-aligned, so the spare width trails it.
 */
final class SteadyLabelBox extends Region {

    private final Label label;
    /** Measures the text and its digit template, off the scene; built on the first measure, not with the window. */
    private @Nullable Text measure;

    private @Nullable Font widestDigitFont;
    private char widestDigit = '0';
    /**
     * The template width ({@link #templateWidth}) the box was last laid out with, recorded by {@link
     * #layoutChildren}; -1 before the first layout. A text whose template width differs asks the parent for a layout.
     */
    private double laidOutTemplateWidth = -1;

    SteadyLabelBox(Label label) {
        this.label = label;
        label.setManaged(false);
        getChildren().add(label);
        // This may run before the skin's own text listener (the box is built before the label has a skin), so it
        // reads nothing the skin computes: the template is measured here, from the text and the font.
        label.textProperty().addListener((InvalidationListener) o -> textChanged());
        // Rare, and they can change the label's height as well: lay out the normal way.
        InvalidationListener relayout = o -> requestLayout();
        label.fontProperty().addListener(relayout);
        label.insetsProperty().addListener(relayout);
        label.skinProperty().addListener(relayout);
    }

    /** The text changed. The label lays itself out; the box asks its parent only when its width moves. */
    private void textChanged() {
        if (laidOutTemplateWidth < 0 || templateWidth() != laidOutTemplateWidth) {
            requestLayout();
        }
    }

    /**
     * The label's insets plus its text with every digit made the widest one, rounded up with a pixel to spare: the
     * label's own preferred width is its insets plus its text, and rounding must never leave it a fraction short
     * (it would ellipsize).
     */
    private double templateWidth() {
        String text = label.getText();
        double textWidth = text == null || text.isEmpty()
                ? 0
                : textWidth(digitTemplate(text, widestDigit(label.getFont())), label.getFont());
        return Math.ceil(label.snappedLeftInset() + textWidth + label.snappedRightInset()) + 1;
    }

    /** {@code text} with every ASCII digit replaced by {@code widest}. Pure. */
    static String digitTemplate(String text, char widest) {
        char[] chars = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9' && c != widest) {
                if (chars == null) {
                    chars = text.toCharArray();
                }
                chars[i] = widest;
            }
        }
        return chars == null ? text : new String(chars);
    }

    private char widestDigit(Font font) {
        if (!font.equals(widestDigitFont)) {
            double best = -1;
            for (char c = '0'; c <= '9'; c++) {
                double w = textWidth(String.valueOf(c), font);
                if (w > best) {
                    best = w;
                    widestDigit = c;
                }
            }
            widestDigitFont = font;
        }
        return widestDigit;
    }

    private double textWidth(String s, Font font) {
        Text measure = this.measure;
        if (measure == null) {
            measure = new Text();
            this.measure = measure;
        }
        measure.setFont(font);
        measure.setText(s);
        return measure.getLayoutBounds().getWidth();
    }

    @Override
    protected double computePrefWidth(double height) {
        // Never narrower than the label asks: a graphic or a label padding the template does not count.
        return Math.max(templateWidth(), snapSizeX(label.prefWidth(-1)));
    }

    @Override
    protected double computeMinWidth(double height) {
        return computePrefWidth(height);
    }

    /** Like the label it holds (a {@code Control}'s maximum is its preferred size), so the bar places it the same. */
    @Override
    protected double computeMaxWidth(double height) {
        return computePrefWidth(height);
    }

    @Override
    protected double computePrefHeight(double width) {
        return label.prefHeight(-1);
    }

    @Override
    protected double computeMinHeight(double width) {
        return label.minHeight(-1);
    }

    @Override
    protected double computeMaxHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    public double getBaselineOffset() {
        return label.getLayoutY() + label.getBaselineOffset();
    }

    @Override
    protected void layoutChildren() {
        // Recorded here, when the box is placed, not as a side effect of a size query: any caller may ask for the
        // preferred width, and only the width the parent laid the box out with tells whether a new text needs another.
        // Runs whenever textChanged asked for a layout: that dirtied this box, so its parent's pass lays it out.
        laidOutTemplateWidth = templateWidth();
        Insets in = getInsets();
        label.resizeRelocate(
                in.getLeft(),
                in.getTop(),
                getWidth() - in.getLeft() - in.getRight(),
                getHeight() - in.getTop() - in.getBottom());
    }
}
