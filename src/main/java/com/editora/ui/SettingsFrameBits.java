package com.editora.ui;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

import com.editora.base.AppInfo;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Small pieces of the Settings window's frame: where each page's "?" help link goes, and the sidebar's badges
 * (how many rows of a page differ from the default, and the Beta pill).
 */
final class SettingsFrameBits {

    private SettingsFrameBits() {}

    /**
     * The docs page for each Settings page (by its category name), with the section's anchor when the setting is one
     * part of a longer page; a page without one links the docs home.
     */
    private static final Map<String, String> DOCS = Map.ofEntries(
            Map.entry("APPEARANCE", "themes-fonts"),
            Map.entry("INTERFACE", "workspace-layout#window-chrome"),
            Map.entry("TOOLBAR", "workspace-layout#the-toolbar"),
            Map.entry("WORKSPACE", "workspace"),
            Map.entry("TOOL_WINDOWS", "workspace-layout#tool-window-layout"),
            Map.entry("EDITOR", "editing"),
            Map.entry("COMPLETION", "languages#autocomplete"),
            Map.entry("SNIPPETS", "snippets-templates"),
            Map.entry("TEMPLATES", "snippets-templates"),
            Map.entry("TODO", "todo"),
            Map.entry("SPELL_CHECK", "languages#spell-checking"),
            Map.entry("SEARCH", "navigation"),
            Map.entry("ABBREVIATIONS", "snippets-templates"),
            Map.entry("AI_GENERAL", "ai"),
            Map.entry("AGENT", "ai"),
            Map.entry("AI", "ai"),
            Map.entry("LSP", "lsp"),
            Map.entry("DEBUG", "debugging"),
            Map.entry("MARKDOWN", "markdown"),
            Map.entry("MERMAID", "markdown#mermaid-diagrams"),
            Map.entry("DIAGRAMS", "diagrams"),
            Map.entry("TYPST", "typst"),
            Map.entry("BUILD_TOOLS", "build-tools"),
            Map.entry("WEB", "http-client"),
            Map.entry("EXTERNAL_TOOLS", "external-tools"),
            Map.entry("GIT", "git"),
            Map.entry("GITHUB", "github"),
            Map.entry("GITLAB", "gitlab"),
            Map.entry("KEYMAPS", "keymaps"),
            Map.entry("MACROS", "macros"),
            Map.entry("REMOTE", "remote"),
            Map.entry("COLLABORATION", "live-collaboration"),
            Map.entry("PLUGINS", "plugins"),
            Map.entry("SYNC", "settings-sync"),
            Map.entry("MCP", "mcp"),
            Map.entry("ADVANCED", "configuration"));

    /**
     * The help page for the Settings page {@code category} (an enum constant name): this build's versioned docs
     * ({@link AppInfo#docsUrl()}, as the Help menu and the palette's per-command help use), so the page matches the
     * version that is running.
     */
    static String helpUrl(String category) {
        String page = DOCS.get(category);
        return AppInfo.docsUrl() + (page == null ? "" : "/" + page);
    }

    /** Every docs page (and anchor) a Settings page links, for the test that holds them to the user guide. */
    static Collection<String> docsPages() {
        return DOCS.values();
    }

    /** How far along a page's feature is. A stable page shows no pill; an alpha or beta one shows its pill. */
    enum Stage {
        STABLE(null),
        /** Early: may change or break between releases, extension points included. */
        ALPHA("settings.alpha"),
        BETA("settings.beta");

        private final @Nullable String pillKey;

        Stage(@Nullable String pillKey) {
            this.pillKey = pillKey;
        }

        /** The pill's message key, or null for a stable page. */
        @Nullable
        String pillKey() {
            return pillKey;
        }
    }

    /** The "Alpha" or "Beta" pill for a page's stage; null for a stable page. */
    static @Nullable Label stagePill(Stage stage) {
        String key = stage.pillKey();
        if (key == null) {
            return null;
        }
        Label pill = new Label(tr(key));
        pill.getStyleClass()
                .addAll("settings-stage-pill", "settings-" + stage.name().toLowerCase(Locale.ROOT) + "-pill");
        return pill;
    }

    /** The sidebar's badges for a page: its modified-row count (none at 0) and its stage pill; null for neither. */
    static @Nullable Node sidebarBadges(Stage stage, int modified) {
        Label pill = stagePill(stage);
        if (pill == null && modified <= 0) {
            return null;
        }
        HBox box = UiZoom.spacing(new HBox(), 4);
        box.setAlignment(Pos.CENTER_LEFT);
        if (modified > 0) {
            Label count = new Label(Integer.toString(modified));
            count.getStyleClass().add("settings-modified-count");
            count.setAccessibleText(tr("settings.page.modifiedCount", modified));
            box.getChildren().add(count);
        }
        if (pill != null) {
            box.getChildren().add(pill);
        }
        return box;
    }
}
