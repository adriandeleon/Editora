package com.editora.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;

import org.jspecify.annotations.Nullable;

/**
 * The Activity tab's small pictures: a figure card, the sparkline and the meter inside one, and the usage bar
 * behind a CPU or Memory cell. Everything is coloured from app.css ({@code .activity-*}), so every theme reads; the
 * warning and problem levels use the state tokens.
 */
final class ActivityGraphics {

    private ActivityGraphics() {}

    /** How a figure stands: fine, worth a look (amber), or a problem (red). */
    enum Level {
        OK,
        WARN,
        PROBLEM
    }

    /** The UI thread's worst delay in ten seconds: 100 ms is a stutter you feel, half a second a freeze. */
    static Level uiDelayLevel(long worstNanos) {
        if (worstNanos >= 500_000_000L) {
            return Level.PROBLEM;
        }
        return worstNanos >= 100_000_000L ? Level.WARN : Level.OK;
    }

    /** The heap against its limit: past 85 % the collector works hard, past 95 % an out-of-memory error is near. */
    static Level heapLevel(long used, long max) {
        if (used < 0 || max <= 0) {
            return Level.OK;
        }
        double share = (double) used / max;
        if (share >= 0.95) {
            return Level.PROBLEM;
        }
        return share >= 0.85 ? Level.WARN : Level.OK;
    }

    /** Collection time in the last minute: a second is noticeable, five seconds is the heap running out. */
    static Level gcLevel(long millisLastMinute) {
        if (millisLastMinute >= 5000) {
            return Level.PROBLEM;
        }
        return millisLastMinute >= 1000 ? Level.WARN : Level.OK;
    }

    /** {@code value} as a share of {@code scale}, between 0 and 1; 0 when either is unknown. */
    static double share(double value, double scale) {
        if (value <= 0 || scale <= 0 || Double.isNaN(value)) {
            return 0;
        }
        return Math.min(1, value / scale);
    }

    /**
     * One figure: a small label, the value large with a sparkline beside it or a meter under it, and a muted line at
     * the bottom. A screen reader reads the whole card as one sentence, the figure's text in the report.
     */
    static final class Card extends VBox {

        private final Label value = new Label();
        private final Label sub = new Label();

        Card(String title, @Nullable Node picture) {
            getStyleClass().add("activity-card");
            Label label = new Label(title);
            label.getStyleClass().add("activity-card-label");
            value.getStyleClass().add("activity-card-value");
            sub.getStyleClass().add("activity-card-sub");
            value.setMinWidth(Region.USE_PREF_SIZE);
            getChildren().add(label);
            if (picture instanceof Sparkline) {
                // Beside the value, so the card stays short and the table keeps its room.
                HBox line = new HBox(value, picture);
                line.getStyleClass().add("activity-card-line");
                line.setAlignment(Pos.BOTTOM_LEFT);
                HBox.setHgrow(picture, Priority.ALWAYS);
                getChildren().add(line);
            } else {
                getChildren().add(value);
                if (picture != null) {
                    getChildren().add(picture);
                }
            }
            // The muted line sits at the bottom of every card, so the cards of one row line up.
            Region spacer = new Region();
            VBox.setVgrow(spacer, Priority.ALWAYS);
            getChildren().addAll(spacer, sub);
            setAccessibleRole(AccessibleRole.TEXT);
            setFocusTraversable(false);
            setMinWidth(Region.USE_PREF_SIZE);
        }

        /** Shows {@code value} over {@code sub}; {@code spoken} is what a screen reader reads for the card. */
        void show(String value, String sub, String spoken, Level level) {
            this.value.setText(value);
            this.sub.setText(sub);
            setAccessibleText(spoken);
            // A style class, not a pseudo-class: the colour guard reads "warn" and "problem" in the selector.
            getStyleClass().removeAll("activity-card-warn", "activity-card-problem");
            if (level == Level.WARN) {
                getStyleClass().add("activity-card-warn");
            } else if (level == Level.PROBLEM) {
                getStyleClass().add("activity-card-problem");
            }
        }

        String valueForTest() {
            return value.getText();
        }
    }

    /**
     * The last two minutes of one figure as a line over a faint area, the newest value at the right edge of a box the
     * width of the whole two minutes. A {@linkplain #setValues rate} (CPU, delay) is drawn from
     * zero up to the larger of its peak and a floor, so a quiet line stays low rather than filling the box with
     * noise; a {@linkplain #setRange level} (memory) is drawn over its own range, at least {@code floor} wide, so a
     * slow climb shows.
     */
    static final class Sparkline extends Region {

        private final Path area = new Path();
        private final Path line = new Path();
        private double[] values = new double[0];
        private double floor = 1;
        private boolean ranged;

        Sparkline() {
            getStyleClass().add("activity-spark");
            area.getStyleClass().add("activity-spark-area");
            line.getStyleClass().add("activity-spark-line");
            area.setManaged(false);
            line.setManaged(false);
            getChildren().addAll(area, line);
            setMouseTransparent(true);
        }

        /** A rate, drawn from zero; the top is at least {@code floor}. */
        void setValues(double[] values, double floor) {
            this.values = values;
            this.floor = floor;
            this.ranged = false;
            requestLayout();
        }

        /** A level, drawn over its own range, which is at least {@code floor} tall. */
        void setRange(double[] values, double floor) {
            this.values = values;
            this.floor = floor;
            this.ranged = true;
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            Insets in = getInsets();
            double w = getWidth() - in.getLeft() - in.getRight();
            double h = getHeight() - in.getTop() - in.getBottom();
            area.getElements().clear();
            line.getElements().clear();
            if (w <= 0 || h <= 0) {
                return;
            }
            double bottom = in.getTop() + h;
            if (values.length < 2) {
                return;
            }
            double[] range = range(values, floor, ranged);
            double step = w / (ActivityHistory.SIZE - 1);
            double x0 = in.getLeft() + w - (values.length - 1) * step;
            for (int i = 0; i < values.length; i++) {
                double x = x0 + i * step;
                double y = bottom - share(values[i] - range[0], range[1] - range[0]) * (h - 1.5) - 0.75;
                line.getElements().add(i == 0 ? new MoveTo(x, y) : new LineTo(x, y));
                area.getElements().add(i == 0 ? new MoveTo(x, y) : new LineTo(x, y));
            }
            area.getElements().add(new LineTo(x0 + (values.length - 1) * step, bottom));
            area.getElements().add(new LineTo(x0, bottom));
            area.getElements().add(new ClosePath());
        }
    }

    /**
     * The values a sparkline spans, {@code {low, high}}: a rate from zero to the larger of its peak and
     * {@code floor}; a level from a little under its lowest value, at least {@code floor} tall, so a flat line sits
     * mid-box and a climb runs up it.
     */
    static double[] range(double[] values, double floor, boolean ranged) {
        double lo = Double.MAX_VALUE;
        double hi = 0;
        for (double v : values) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        if (!ranged || values.length == 0) {
            return new double[] {0, Math.max(floor, hi)};
        }
        double span = Math.max(floor, hi - lo);
        double low = Math.max(0, hi - span * 1.25);
        return new double[] {low, low + span * 1.5};
    }

    /** A rounded bar filled to a share: the heap against its limit. */
    static final class Meter extends Region {

        private final Region fill = new Region();
        private double share;

        Meter() {
            getStyleClass().add("activity-meter");
            fill.getStyleClass().add("activity-meter-fill");
            fill.setManaged(false);
            getChildren().add(fill);
            setMouseTransparent(true);
        }

        void setShare(double share) {
            this.share = Math.max(0, Math.min(1, share));
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            double w = getWidth();
            double h = getHeight();
            fill.resizeRelocate(0, 0, Math.max(share > 0 ? h : 0, share * w), h);
        }
    }

    /**
     * A table cell's number over a thin bar the cell's width, filled to its share of the column's scale: the
     * busiest rows stand out at a glance, the way a system monitor shades its columns.
     */
    static final class UsageBar extends Region {

        private final Region track = new Region();
        private final Region fill = new Region();
        private final Label text = new Label();
        private double share;

        UsageBar() {
            getStyleClass().add("activity-usage");
            track.getStyleClass().add("activity-usage-track");
            fill.getStyleClass().add("activity-usage-fill");
            text.getStyleClass().add("activity-usage-text");
            track.setManaged(false);
            fill.setManaged(false);
            text.setManaged(false);
            getChildren().addAll(track, fill, text);
            setMouseTransparent(true);
        }

        void set(String value, double share) {
            text.setText(value);
            this.share = Math.max(0, Math.min(1, share));
            requestLayout();
        }

        @Override
        protected double computePrefWidth(double height) {
            return text.prefWidth(-1) + snappedLeftInset() + snappedRightInset();
        }

        @Override
        protected double computeMinWidth(double height) {
            return 0;
        }

        @Override
        protected double computePrefHeight(double width) {
            return text.prefHeight(-1) + snappedTopInset() + snappedBottomInset();
        }

        @Override
        protected void layoutChildren() {
            double w = getWidth();
            double h = getHeight();
            double tw = Math.min(w, text.prefWidth(-1));
            double th = text.prefHeight(-1);
            // The number centred as in every other column, so the row reads on one line; the bar under it.
            double bar = Math.max(3, Math.round(h * 0.1));
            double barY = Math.max((h + th) / 2, h - bar - Math.max(1, Math.round(h * 0.1)));
            text.resizeRelocate(w - tw - snappedRightInset(), (h - th) / 2, tw, th);
            track.resizeRelocate(0, barY, w, bar);
            fill.resizeRelocate(0, barY, share > 0 ? Math.max(bar, share * w) : 0, bar);
        }

        String textForTest() {
            return text.getText();
        }
    }
}
