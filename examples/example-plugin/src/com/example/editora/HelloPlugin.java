package com.example.editora;

import com.editora.plugin.ActiveEditor;
import com.editora.plugin.Decorations;
import com.editora.plugin.Decorations.Range;
import com.editora.plugin.Decorator;
import com.editora.plugin.DocumentInfo;
import com.editora.plugin.DocumentSnapshot;
import com.editora.plugin.Plugin;
import com.editora.plugin.PluginContext;
import com.editora.plugin.ToolWindowSide;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * A demo plugin that exercises the whole {@link PluginContext} surface: a palette command + keybinding,
 * a command that edits the active buffer, a dockable tool window, an editor right-click item, a
 * clickable status-bar segment, and a decorator that marks every TODO and FIXME (plugin API level 2). Pair it with the declarative {@code keymap}/{@code commands}/{@code snippets/}
 * in {@code plugin.json} + {@code snippets/} for the full picture.
 *
 * <p>Compile against Editora's exported API ({@code com.editora.plugin}) + JavaFX — see {@code build.sh}.
 * The plugin jar is loaded by a child {@code URLClassLoader} whose parent is the app loader, so it works
 * the same in dev and inside the packaged jlink image.
 */
public class HelloPlugin implements Plugin {

    @Override
    public void start(PluginContext ctx) {
        ctx.log("example-plugin starting in this window");

        // 1) A palette command + a keybinding bound from code.
        ctx.registerCommand("sayHello", "Example: Say Hello",
                () -> ctx.setStatus("Hello from the example plugin!"));
        // Ctrl+Alt+Shift+Y: free in every bundled keymap (C-c C-h is Copy then H in CUA, and taken in Emacs).
        ctx.bindKey("C-M-S-y", "sayHello");

        // 2) A command that edits the active buffer (also bound via plugin.json's keymap).
        ctx.registerCommand("insertStamp", "Example: Insert Marker", () -> {
            ActiveEditor ed = ctx.activeEditor();
            ed.insertAtCaret("<!-- inserted by example-plugin -->");
        });

        // 3) A dockable tool window (its content node is built fresh per window).
        Label body = new Label("This panel is contributed by the example plugin.\n"
                + "Plugin dir: " + ctx.pluginDir());
        body.setWrapText(true);
        StackPane pane = new StackPane(body);
        pane.setPadding(new Insets(12));
        Region content = pane;
        ctx.registerToolWindow("hello", "Example", ToolWindowSide.BOTTOM, content, null);

        // 4) An editor right-click item operating on the selection.
        ctx.addEditorMenuItem("Uppercase selection (example)", ed -> {
            String sel = ed.selectedText();
            if (sel != null && !sel.isEmpty()) {
                ed.replaceSelection(sel.toUpperCase());
            }
        });

        // 5) A clickable status-bar segment (runs the namespaced command on click).
        ctx.addStatusBarSegment("👋 Example", "sayHello");

        // 6) A decorator (plugin API level 2): every TODO and FIXME coloured, washed, flagged in the gutter and
        //    listed in the Problems window. Editora asks it off the FX thread, when a file is shown and after
        //    each pause in typing, and draws the answer; a click on a flag comes back to clicked().
        ctx.registerDecorator("todos", new Decorator() {
            @Override
            public Decorations decorate(DocumentSnapshot doc) {
                var out = Decorations.builder();
                for (int i = 0; i < doc.lineCount() && !doc.cancelled(); i++) {
                    String line = doc.line(i);
                    for (String word : new String[] {"TODO", "FIXME"}) {
                        int at = line.indexOf(word);
                        if (at < 0) {
                            continue;
                        }
                        boolean fixme = word.equals("FIXME");
                        Range r = Range.of(i, at, at + word.length());
                        out.token(new Decorations.TokenStyle(r, Decorations.TokenRole.KEYWORD, true, false));
                        out.highlight(
                                Range.of(i, at, line.length()),
                                fixme ? Decorations.Tint.WARNING : Decorations.Tint.INFO);
                        out.gutter(new Decorations.GutterMark(
                                i,
                                Decorations.GutterIcon.FLAG,
                                fixme ? Decorations.Tint.WARNING : Decorations.Tint.ACCENT,
                                word + " (click for its line number)",
                                word));
                        if (fixme) {
                            out.problem(r, Decorations.Severity.WARNING, "FIXME left in the code");
                        }
                    }
                }
                return out.build();
            }

            @Override
            public void clicked(DocumentInfo doc, String key, int line) {
                ctx.setStatus(key + " on line " + (line + 1) + " of " + doc.path().getFileName());
            }
        });
    }

    @Override
    public void stop() {
        // No resources to release in this demo.
    }
}
