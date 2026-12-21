package com.editora.tray;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;

/**
 * The tray icon's pictures, drawn with Java2D in software (AWT is headless, which Java2D on a {@link BufferedImage}
 * does not mind): the app icon at the size a tray asks for, with a dot while an agent works and the waiting count on
 * an amber badge while a session waits on you. macOS's menu bar wants a template image instead, black on clear, which
 * {@link #template} cuts from the same icon. Pixels are ARGB, not premultiplied, row by row from the top.
 */
public final class TrayImages {

    /** The app icon's sizes in the resources ({@code com/editora/icons/icon-N.png}), smallest first. */
    static final int[] ICON_SIZES = {16, 32, 48, 128, 256};

    /** The waiting badge: amber, as the ADE's waiting pill. */
    static final Color WAITING = new Color(0xF5, 0xA6, 0x23);

    /** The working dot: the ADE's working blue. */
    static final Color WORKING = new Color(0x58, 0xA6, 0xFF);

    /** The ring around a badge or dot, so it stands off the icon: the icon's own dark. */
    static final Color RING = new Color(0x1B, 0x1D, 0x27);

    /** The smallest size a count is written at; below it the badge is a dot, since a digit would be a smudge. */
    static final int COUNT_MIN_SIZE = 20;

    private static final Map<Integer, BufferedImage> SCALED = new ConcurrentHashMap<>();

    private TrayImages() {}

    /** The icon for {@code state} with {@code waiting} sessions waiting, {@code size} pixels square, as ARGB pixels. */
    public static int[] argb(TrayView.State state, int waiting, int size) {
        BufferedImage image = draw(state, waiting, size);
        return image.getRGB(0, 0, size, size, null, 0, size);
    }

    /**
     * The macOS menu bar's template image, {@code size} pixels square: the icon's dark square in black with its
     * {@code {E}} cut out, a working dot cut in at the corner. macOS colors a template to match the bar.
     */
    public static int[] template(TrayView.State state, int size) {
        int[] icon = argb(TrayView.State.IDLE, 0, size);
        int[] out = new int[icon.length];
        for (int i = 0; i < icon.length; i++) {
            out[i] = templatePixel(icon[i]);
        }
        if (state == TrayView.State.WORKING) {
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, size, size, out, 0, size);
            Graphics2D g = image.createGraphics();
            try {
                smooth(g);
                double d = size * 0.42;
                double x = size - d;
                Ellipse2D.Double ring = new Ellipse2D.Double(x - 1.5, x - 1.5, d + 3, d + 3);
                g.setComposite(AlphaComposite.Clear);
                g.fill(ring);
                g.setComposite(AlphaComposite.SrcOver);
                g.setColor(Color.BLACK);
                g.fill(new Ellipse2D.Double(x, x, d, d));
            } finally {
                g.dispose();
            }
            out = image.getRGB(0, 0, size, size, null, 0, size);
        }
        return out;
    }

    /**
     * One pixel of the icon as a template's: black, as opaque as the icon is dark there, so the light glyph becomes a
     * hole. Pure.
     */
    static int templatePixel(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        double luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        double keep = Math.clamp((0.45 - luminance) / 0.25, 0.0, 1.0);
        int alpha = (int) Math.round(a * keep);
        return alpha << 24;
    }

    /** {@code argb} as a PNG file's bytes ({@code size} pixels square), for macOS's {@code NSImage}. */
    public static byte[] png(int[] argb, int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, size, size, argb, 0, size);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * What the badge says for {@code waiting} sessions: the count up to 9, then {@code 9+}; empty at none. Pure.
     */
    static String badge(int waiting) {
        if (waiting <= 0) {
            return "";
        }
        return waiting > 9 ? "9+" : Integer.toString(waiting);
    }

    private static BufferedImage draw(TrayView.State state, int waiting, int size) {
        BufferedImage base = icon(size);
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            smooth(g);
            g.drawImage(base, 0, 0, null);
            if (state == TrayView.State.WORKING) {
                double d = size * 0.40;
                dot(g, size - d - 0.5, size - d - 0.5, d, WORKING);
            } else if (state == TrayView.State.WAITING) {
                String text = size >= COUNT_MIN_SIZE ? badge(waiting) : "";
                double d = text.isEmpty() ? size * 0.46 : size * 0.58;
                double w = text.length() > 1 ? d * 1.3 : d;
                double x = size - w - 0.5;
                double y = size - d - 0.5;
                g.setColor(RING);
                g.fill(new RoundRectangle2D.Double(x - 1, y - 1, w + 2, d + 2, d + 2, d + 2));
                g.setColor(WAITING);
                g.fill(new RoundRectangle2D.Double(x, y, w, d, d, d));
                if (!text.isEmpty()) {
                    g.setColor(RING);
                    Font font = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(d * 0.82));
                    g.setFont(font);
                    FontMetrics fm = g.getFontMetrics();
                    float tx = (float) (x + (w - fm.stringWidth(text)) / 2.0);
                    float ty = (float) (y + (d - fm.getHeight()) / 2.0 + fm.getAscent());
                    g.drawString(text, tx, ty);
                }
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void dot(Graphics2D g, double x, double y, double d, Color fill) {
        g.setColor(RING);
        g.fill(new Ellipse2D.Double(x - 1, y - 1, d + 2, d + 2));
        g.setColor(fill);
        g.fill(new Ellipse2D.Double(x, y, d, d));
    }

    private static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /** The app icon at {@code size}: the resource of that size, else the next larger one scaled down. Kept. */
    static BufferedImage icon(int size) {
        return SCALED.computeIfAbsent(size, TrayImages::scaled);
    }

    private static BufferedImage scaled(int size) {
        int from = source(size);
        BufferedImage src = read(from);
        // Halve while more than twice the size: one bicubic step from far larger blurs less than it aliases.
        while (src.getWidth() / 2 >= size) {
            src = resize(src, src.getWidth() / 2);
        }
        return src.getWidth() == size ? src : resize(src, size);
    }

    /** The resource size to scale {@code size} from: the smallest at least as large, else the largest. Pure. */
    static int source(int size) {
        for (int s : ICON_SIZES) {
            if (s >= size) {
                return s;
            }
        }
        return ICON_SIZES[ICON_SIZES.length - 1];
    }

    private static BufferedImage resize(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            smooth(g);
            g.drawImage(src, 0, 0, size, size, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static BufferedImage read(int size) {
        String name = "/com/editora/icons/icon-" + size + ".png";
        try (@Nullable InputStream in = TrayImages.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing " + name);
            }
            BufferedImage read = ImageIO.read(in);
            BufferedImage argb = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = argb.createGraphics();
            try {
                g.drawImage(read, 0, 0, null);
            } finally {
                g.dispose();
            }
            return argb;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
