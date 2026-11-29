import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import javafx.css.CssParser;
import javafx.css.Stylesheet;

/**
 * Precompiles Editora's JavaFX stylesheets to the binary {@code .bss} form, beside each {@code .css}.
 *
 * <p>Run by the Maven build at {@code process-classes} (see the {@code exec-maven-plugin} execution
 * {@code css-to-bss} in {@code pom.xml}) against {@code target/classes/com/editora/styles}, so every
 * artifact built from the compiled classes — {@code javafx:run}, the test classpath, the jlink image
 * behind the installers, the fat jar — carries the binary form. JavaFX's {@code StyleManager} looks for
 * {@code name.bss} before parsing {@code name.css}, whatever a stylesheet was named by (a user-agent
 * stylesheet, a scene stylesheet, a node stylesheet), and falls back to the text when the binary is
 * missing or unreadable; a relative {@code url()} inside the sheet resolves against the {@code .bss}'s
 * own location, which is the {@code .css}'s. Nothing in the application names a {@code .bss} itself.
 *
 * <p>Usage: {@code java -cp <javafx.base:javafx.graphics> scripts/css2bss.java <styles-dir>}. Every
 * {@code .css} under the directory is converted, except {@code markdown-export.css}, which is HTML CSS
 * for exported pages, not a JavaFX stylesheet. A {@code .bss} newer than its {@code .css} is kept.
 * Parse errors are printed and fail the run: the text form would drop the same rules silently at
 * runtime, and a stylesheet that does not compile should not ship either way.
 */
public final class css2bss {

    /** Stylesheets under the styles directory that are not JavaFX CSS. */
    private static final List<String> NOT_JAVAFX = List.of("markdown-export.css");

    private css2bss() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("usage: css2bss <styles-dir>");
            System.exit(2);
        }
        Path root = Path.of(args[0]);
        if (!Files.isDirectory(root)) {
            System.err.println("css2bss: not a directory: " + root);
            System.exit(2);
        }
        List<Path> sources;
        try (Stream<Path> walk = Files.walk(root)) {
            sources = walk.filter(p -> p.getFileName().toString().endsWith(".css"))
                    .filter(p -> !NOT_JAVAFX.contains(p.getFileName().toString()))
                    .sorted()
                    .toList();
        }
        int converted = 0;
        List<String> failures = new ArrayList<>();
        for (Path css : sources) {
            Path bss = Path.of(css.toString().substring(0, css.toString().length() - 4) + ".bss");
            if (Files.exists(bss)
                    && Files.getLastModifiedTime(bss).compareTo(Files.getLastModifiedTime(css)) >= 0) {
                continue; // up to date
            }
            CssParser.errorsProperty().clear();
            Stylesheet.convertToBinary(css.toFile(), bss.toFile());
            if (Files.exists(bss)) {
                canonicalizeSourceUrl(bss, css.toUri().toURL().toExternalForm(), canonicalUrl(root, css));
            }
            if (!CssParser.errorsProperty().isEmpty()) {
                for (CssParser.ParseError e : CssParser.errorsProperty()) {
                    failures.add(root.relativize(css) + ": " + e.getMessage());
                }
                Files.deleteIfExists(bss); // never ship a binary of a sheet that did not parse cleanly
            }
            converted++;
        }
        if (!failures.isEmpty()) {
            System.err.println("css2bss: stylesheet errors:");
            failures.forEach(f -> System.err.println("  " + f));
            System.exit(1);
        }
        System.out.println("css2bss: " + converted + " stylesheet(s) compiled, " + (sources.size() - converted)
                + " up to date, under " + root);
    }

    /**
     * Where {@code css} is in the application, as a {@code file:} URL with no build-machine folder in it:
     * {@code file:/com/editora/styles/atlantafx-themes/army-dark.css}. The styles directory is always
     * {@code <classes>/com/editora/styles}.
     */
    static String canonicalUrl(Path root, Path css) {
        return "file:/com/editora/styles/" + root.relativize(css).toString().replace('\\', '/');
    }

    /**
     * Replaces the stylesheet's own URL in {@code bss}'s string table with {@code canonical}. JavaFX stores it beside
     * every {@code url()} value as the base to resolve it against; written as the build folder
     * ({@code file:/home/runner/work/...}), it made the binary differ with the checkout's location, so no one could
     * rebuild a release and compare, and it shipped a path that exists only on the build machine (where it never
     * resolved anything either: the sheets' {@code url()}s are {@code data:} URLs and class-path resources).
     *
     * <p>The layout is {@code Stylesheet.convertToBinary}'s: a version short, then {@code StringStore.writeBinary}
     * (a count short, the index of the null entry or -1, each non-null string as modified UTF-8), then the body.
     */
    static void canonicalizeSourceUrl(Path bss, String sourceUrl, String canonical) throws IOException {
        byte[] bytes = Files.readAllBytes(bss);
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        var out = new ByteArrayOutputStream(bytes.length);
        var data = new DataOutputStream(out);
        data.writeShort(in.readShort()); // version
        int count = in.readShort();
        int nullIndex = in.readShort();
        data.writeShort(count);
        data.writeShort(nullIndex);
        boolean replaced = false;
        for (int i = 0; i < count; i++) {
            if (i == nullIndex) {
                continue;
            }
            String s = in.readUTF();
            if (s.equals(sourceUrl)) {
                s = canonical;
                replaced = true;
            }
            data.writeUTF(s);
        }
        if (!replaced) {
            return; // a sheet without url(): its source URL is not stored, nothing to do
        }
        in.transferTo(data);
        data.flush();
        Files.write(bss, out.toByteArray());
    }
}
