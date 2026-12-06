package com.editora.plugin;

/**
 * The plugin API's level: what a plugin built against {@link Plugin}, {@link PluginContext}, {@link ActiveEditor},
 * {@link ToolWindowSide} and, from level 2, the decoration types ({@link Decorator}, {@link DecoratorHandle},
 * {@link DocumentInfo}, {@link DocumentSnapshot}, {@link Decorations}) may rely on. A plugin names the level it was built for as {@code "apiVersion"} in its
 * {@code plugin.json} (1 when it names none); Editora loads it when the level is this one or older, and lists it
 * with a problem, loading nothing, when it is newer.
 *
 * <p>The level goes up by one when the API gains something, so a plugin can say it needs that. Nothing is removed
 * or changed incompatibly within these types: when that is unavoidable, the old form stays, deprecated, for at
 * least one minor release, and the release notes say so. These types are also published on their own as the
 * {@code plugin-api} jar of each release, to compile a plugin against (docs/plugins.md).
 */
public final class PluginApi {

    /**
     * This Editora's plugin API level. 1: commands, keys, tool windows, menus, status segments and the active
     * editor. 2: decorators ({@link PluginContext#registerDecorator}).
     */
    public static final int VERSION = 2;

    private PluginApi() {}

    /** Whether a plugin built for API level {@code wanted} runs here. */
    public static boolean supports(int wanted) {
        return wanted <= VERSION;
    }
}
