package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's first run (ADE review 2026-12-10, U1 and U11): whether AI and the AI Agent are on, the "Turn on AI" card
 * that turns both on in place (adl's decision 1: the ADE has no Settings to send the user to), and the agents found on
 * this computer for the empty state. A fresh config has AI off, and a chat started then could not run: New session's
 * Start waits until AI is on, and a prompt sent while it is off says so with Turn on AI beside it. FX thread.
 */
final class AdeFirstRun {

    /** Where the agents' commands are looked for, off the FX thread. */
    static final String FIND_SITE = "AdeFirstRun.agents";

    private final Supplier<Settings> settings;
    private final Runnable turnOn;
    private final BooleanSupplier turnOnTools;
    private final ReadOnlyBooleanWrapper on = new ReadOnlyBooleanWrapper(this, "on");

    /**
     * Test seam: whether an agent's command is on this computer; null (the real one) looks on the PATH for the command
     * the settings give it, off the FX thread.
     */
    @Nullable
    Function<AcpAgentRegistry.AgentDef, Boolean> installed;

    /** The agents found, by display name; null until looked for. */
    private @Nullable List<String> found;

    private boolean finding;

    /** The line the last empty state shows the agents found in: filled when the search lands. */
    private @Nullable AgentsLine agentsShown;

    /** Opens a link in the user's browser (the guide's page on agents); null: the install hint has no link. */
    private @Nullable Consumer<String> openUrl;

    /** Opens Doctor in an IDE window on a folder (null: no project), the setup line's Open Doctor; null: no link. */
    private @Nullable Consumer<@Nullable Path> openDoctor;

    /** Editora's config folder, where its own server copies are: what the setup check's server rows look in. */
    private @Nullable Path configDir;

    /**
     * Sets what the setup line's Open Doctor does ({@code open}: Doctor in an IDE window on the folder, through the
     * Open-in-IDE path) and where Editora's config folder is (T7 of docs/ade-ide-tools.md).
     */
    void setDoctor(Consumer<@Nullable Path> open, @Nullable Path configDir) {
        this.openDoctor = open;
        this.configDir = configDir;
    }

    /**
     * A setup line ({@link AdeSetupCheck.Line}) for New session or the start screen: the first problem a session in
     * the folder would have, with its fix and Open Doctor, which runs {@code beforeOpen} first ({@code inDialog}: the
     * dialog closes, as it is modal over the IDE's windows too, and its tooltip says so).
     */
    AdeSetupCheck.Line setupLine(boolean inDialog, Runnable beforeOpen) {
        return new AdeSetupCheck.Line(
                settings,
                () -> configDir,
                openDoctor,
                beforeOpen,
                tr(inDialog ? "ade.setup.openDoctor.tipDialog" : "ade.setup.openDoctor.tip"));
    }

    /** Where the guide says how to set up an agent. */
    static String agentGuideUrl() {
        return com.editora.base.AppInfo.docsUrl() + "/ai#ai-agent";
    }

    /** Sets what the install hint's guide link does (C30). */
    void setOpenUrl(@Nullable Consumer<String> openUrl) {
        this.openUrl = openUrl;
    }

    /**
     * The empty state's line of agents found on this computer, and, when none is, how to install one: a line and a
     * link to the guide's page (ADE UI/UX review 2026-12-11, C30). {@link #noneFound} says whether none was, so New
     * session is not the main button while there is no agent to run.
     */
    static final class AgentsLine extends VBox {
        private final Label line = new Label();
        private final VBox install = new VBox();
        private final ReadOnlyBooleanWrapper none = new ReadOnlyBooleanWrapper(this, "noneFound");

        AgentsLine(@Nullable Consumer<String> openUrl) {
            line.getStyleClass().addAll("ade-placeholder", "ade-agents-found");
            line.setWrapText(true);
            line.setTextAlignment(TextAlignment.CENTER);
            Label how = new Label(tr("ade.agents.install"));
            how.getStyleClass().addAll("ade-placeholder", "ade-agents-install");
            how.setWrapText(true);
            how.setTextAlignment(TextAlignment.CENTER);
            install.getChildren().add(how);
            if (openUrl != null) {
                javafx.scene.control.Hyperlink guide = new javafx.scene.control.Hyperlink(tr("ade.agents.guide"));
                guide.getStyleClass().add("ade-agents-guide");
                guide.setOnAction(e -> openUrl.accept(agentGuideUrl()));
                install.getChildren().add(guide);
            }
            install.setAlignment(Pos.CENTER);
            UiZoom.spacing(install, 2);
            install.setVisible(false);
            install.setManaged(false);
            UiZoom.spacing(this, 4);
            setAlignment(Pos.CENTER);
            getChildren().addAll(line, install);
        }

        /** Shows {@code names}, the agents found: with none, how to install one. */
        void show(List<String> names) {
            line.setText(agentsText(names));
            boolean empty = names.isEmpty();
            install.setVisible(empty);
            install.setManaged(empty);
            none.set(empty);
        }

        /** Whether the search found no agent (false until it lands). */
        ReadOnlyBooleanProperty noneFoundProperty() {
            return none.getReadOnlyProperty();
        }

        boolean noneFound() {
            return none.get();
        }

        /** The line naming the agents found (tests). */
        Label line() {
            return line;
        }

        /** The install hint, shown while none was found (tests). */
        VBox installHint() {
            return install;
        }
    }

    /**
     * {@code settings} are the shared settings; {@code turnOn} writes AI and the AI Agent on as the IDE's switches do,
     * saves them and has every window apply them; {@code turnOnTools} turns Editora's tools (the MCP server) on after
     * the IDE's security notice, and answers whether they are on.
     */
    AdeFirstRun(Supplier<Settings> settings, Runnable turnOn, BooleanSupplier turnOnTools) {
        this.settings = settings;
        this.turnOn = turnOn;
        this.turnOnTools = turnOnTools;
        refresh();
    }

    /** Whether AI and the AI Agent are both on, so a chat can run. */
    static boolean on(Settings s) {
        return s.isAiEnabled() && s.isAgentSupport();
    }

    /** Whether a chat can run now. */
    boolean isOn() {
        return on.get();
    }

    /** {@link #isOn} as a property: New session's Start waits on it. */
    ReadOnlyBooleanProperty onProperty() {
        return on.getReadOnlyProperty();
    }

    /** The settings may have changed (here, or in an IDE window's Settings): reads them again. */
    void refresh() {
        on.set(on(settings.get()));
    }

    /** Turn on AI: AI and the AI Agent on, saved, and applied in every window. */
    void turnOn() {
        if (!on(settings.get())) {
            turnOn.run();
        }
        refresh();
    }

    /**
     * The "AI is off" card, or null while AI is on: what turning it on sends where (the agent is a program of its own
     * that sends your prompts and the files it reads to its provider), a line offering Editora's tools (the MCP
     * server, off by default: unticked, and left out when they are on already), and Turn on AI. With the line ticked,
     * Turn on AI asks the IDE's security notice before the tools go on; No leaves them off and AI on. {@code then}
     * runs after the switch, with AI on, told whether the tools went on with it (adl's answer to observation 3 of
     * the 2026-12-11 re-check). Without {@code offerTools} (the New session dialog's card: a notice asked from there
     * would open over the ADE window, behind the modal dialog) the line is left out.
     */
    @Nullable
    Region card(boolean offerTools, Consumer<Boolean> then) {
        if (isOn()) {
            return null;
        }
        Label heading = new Label(tr("ade.ai.off.title"));
        heading.getStyleClass().add("ade-ai-card-title");
        Label body = new Label(tr("ade.ai.off.body"));
        body.getStyleClass().add("ade-placeholder");
        body.setWrapText(true);
        body.setTextAlignment(TextAlignment.CENTER);
        CheckBox tools = new CheckBox(tr("ade.ai.tools"));
        tools.getStyleClass().add("ade-ai-tools");
        tools.setAccessibleHelp(tr("ade.ai.tools.help"));
        tools.setWrapText(true);
        tools.setSelected(false); // the server is off by default, and goes on only through its security notice
        boolean offered = offerTools && !settings.get().isMcpSupport();
        tools.setVisible(offered);
        tools.setManaged(offered);
        Button button = new Button(tr("ade.ai.turnOn"));
        button.getStyleClass().addAll("accent", "ade-ai-turn-on");
        button.setOnAction(e -> {
            turnOn();
            if (isOn()) {
                then.accept(tools.isSelected() && turnOnTools.getAsBoolean());
            }
        });
        VBox card = UiZoom.spacing(new VBox(heading, body, tools, button), 8);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("ade-ai-card");
        UiZoom.padding(card, 12);
        UiZoom.maxWidth(card, 520);
        card.setMinWidth(0);
        return card;
    }

    /**
     * The empty state's line of agents found on this computer ("Agents found here: Claude Code, Codex CLI"), filled
     * once they are looked for, off the FX thread, the first time it is asked for.
     */
    AgentsLine agentsLine() {
        AgentsLine line = new AgentsLine(openUrl);
        agentsShown = line;
        List<String> known = found;
        if (known != null) {
            line.show(known);
        } else if (!finding) {
            finding = true;
            List<AcpAgentRegistry.AgentDef> agents = new ArrayList<>(AcpAgentRegistry.all());
            Map<String, String> overrides = AgentCoordinator.commandOverrides(settings.get());
            Function<AcpAgentRegistry.AgentDef, Boolean> seam = installed;
            Function<AcpAgentRegistry.AgentDef, Boolean> probe = seam != null ? seam : a -> onPath(a, overrides);
            OffFx.then(FIND_SITE, () -> find(agents, probe), answer -> {
                finding = false;
                List<String> names = answer.value();
                found = names == null ? List.of() : names;
                AgentsLine shown = agentsShown;
                if (shown != null) {
                    shown.show(found);
                }
            });
        }
        return line;
    }

    /** The agents found (tests); null until looked for. */
    @Nullable
    List<String> found() {
        return found;
    }

    /** The names of {@code agents} whose command {@code installed} finds; Editora's own agent needs none, so it is
     *  left out (it needs an API key, which this line cannot say). Off the FX thread. */
    static List<String> find(
            List<AcpAgentRegistry.AgentDef> agents, Function<AcpAgentRegistry.AgentDef, Boolean> installed) {
        List<String> out = new ArrayList<>();
        for (AcpAgentRegistry.AgentDef a : agents) {
            if (!a.inProcess() && installed.apply(a)) {
                out.add(a.displayName());
            }
        }
        return out;
    }

    /** The line for {@code names}: the agents found, or that none was. Pure. */
    static String agentsText(List<String> names) {
        return names.isEmpty() ? tr("ade.agents.noneFound") : tr("ade.agents.found", String.join(", ", names));
    }

    /** Whether {@code agent}'s command ({@code overrides}' when set) is on this computer. Off the FX thread only. */
    private static boolean onPath(AcpAgentRegistry.AgentDef agent, Map<String, String> overrides) {
        List<String> command = AcpAgentRegistry.launchCommand(agent.id(), overrides, AgentCoordinator::agentAvailable);
        if (command.isEmpty()) {
            return false;
        }
        if (agent.claudeCli()) {
            Path claude = AgentCoordinator.locateClaude(command);
            return claude != null;
        }
        return AgentCoordinator.agentAvailable(command);
    }
}
