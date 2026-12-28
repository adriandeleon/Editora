package com.editora.harness;

import java.util.List;

import com.editora.mcp.AppCalls;
import com.editora.mcp.DebugCalls;
import com.editora.mcp.McpBridge;

/**
 * The Editora Agent's {@code apply_changes} (docs/ade-apply-changes.md): what runs from the project runs its edits. It
 * asks before an app is restarted, once per app when the user allows it for the chat; Plan mode leaves it out. The call
 * itself is {@link AppCalls}, which the MCP catalog shares.
 */
final class AppTools {

    private AppTools() {}

    static List<Tool> all() {
        return List.of(applyChanges());
    }

    static Tool applyChanges() {
        return ReadTools.tool(
                "apply_changes",
                "execute",
                AppCalls.DESCRIPTION + " The user is asked before an app is restarted.",
                List.of(
                        Tool.Param.string("app", false, AppCalls.APP),
                        Tool.Param.bool("force", AppCalls.FORCE),
                        Tool.Param.integer("timeout", false, AppCalls.TIMEOUT)),
                a -> {
                    String app = a.path("app").asText("").strip();
                    return app.isEmpty() ? "Apply changes" : "Apply changes to " + RunTools.shorten(app, 80);
                },
                (a, ctx) -> {
                    McpBridge b = DebugTools.bridge(ctx);
                    String saved = ctx.saveEdits();
                    try {
                        String said = AppCalls.<Tool.Failure>apply(
                                b,
                                a.path("app").asText(""),
                                a.path("force").asBoolean(false),
                                a.path("timeout").asInt(0),
                                DebugTools.caller(ctx),
                                app -> ctx.allowAction(question(app), "restart=" + app.name(), "execute"));
                        return saved.isEmpty() ? said : saved + "\n" + said;
                    } catch (DebugCalls.Refused e) {
                        throw new Tool.Failure(e.why());
                    } catch (IllegalStateException e) {
                        throw new Tool.Failure(String.valueOf(e.getMessage()));
                    }
                });
    }

    /** What the user is asked: the app, and why. Pure. */
    static String question(McpBridge.RunningApp app) {
        return "Restart " + app.name() + (app.changed() == 0 ? "" : ": " + AppCalls.changed(app));
    }
}
