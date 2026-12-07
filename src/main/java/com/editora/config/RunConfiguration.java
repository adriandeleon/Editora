package com.editora.config;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A saved launch configuration: a {@code name}, the {@code mainClass} (fully-qualified) + its {@code
 * projectName} (multi-module), program {@code args}, JVM {@code vmArgs}, an optional {@code workingDir}
 * (blank ⇒ the project root), and {@code env} — environment variables as quote-aware {@code KEY=VALUE} pairs
 * (see {@code run/EnvVars}). {@code jdkHome} optionally overrides the default JDK for this
 * configuration; blank inherits it. A shell configuration's {@code interpreter} and {@code interpreterOptions}
 * override what the script's shebang asks for (see {@code run/ShellCommand}); blank keeps the shebang.
 *
 * <p>{@code type} says <em>what</em> is launched — {@code java} (the {@code mainClass}, resolved through
 * jdtls) or a script type handled by {@code run/ScriptRunCommand}, whose {@code target} is the script path,
 * make target, or NPM script name. Absent from an older entry it defaults to {@code java}, so every
 * configuration saved before types existed keeps working.
 *
 * <p>A configuration does <b>not</b> say whether to run or debug — that is the caller's choice, as in
 * IntelliJ and VS Code. One entry backs the toolbar's Run and Debug buttons and both synthetic commands
 * ({@link #commandIdFor} / {@link #debugCommandIdFor}). It used to carry a {@code kind} of
 * {@code "run"}/{@code "debug"} that only decided what the <em>Run</em> button did with it, which made the
 * Run button a duplicate of Debug and left no way to plain-run such an entry at all; a stored
 * {@code "kind"} is now ignored on load (see {@code JsonIgnoreProperties}) and dropped on the next write.
 *
 * <p>{@code runInTerminal} runs the program in a Terminal tab (a real terminal: programs that draw on the screen
 * or read single keys) instead of the Run console. The before-launch step still runs in the console.
 *
 * <p>{@code beforeLaunch} is an optional command line run first — a build, a codegen step — in the same
 * working directory; a non-zero exit aborts the launch, so a stale binary is never run by accident. Both the
 * run and the debug path honour it.
 *
 * <p>{@code deployment} names a {@link Deployment} of the project ("Run on"): blank runs here, as before. Named,
 * the project is first copied to that host's folder and the program — and its before-launch step — runs there,
 * in the copy.
 *
 * <p>{@code noLiveData} turns a Spring Boot configuration's live data off: the app is started without the JMX options
 * the Spring Boot server reads it by. False, the default, is live data on, so every configuration saved before the
 * choice existed keeps it.
 *
 * <p>Persisted per window in {@code WorkspaceState.runConfigurations}. Jackson
 * round-trips this record; the compact constructor defaults every field so an older/partial entry loads.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RunConfiguration(
        String name,
        String type,
        String target,
        String mainClass,
        String projectName,
        String args,
        String vmArgs,
        String workingDir,
        String env,
        String beforeLaunch,
        String jdkHome,
        String interpreter,
        String interpreterOptions,
        boolean runInTerminal,
        String deployment,
        boolean noLiveData) {

    /** Prefix of the synthetic per-configuration run commands, so stale ones can be found and dropped. */
    public static final String COMMAND_PREFIX = "run.config.";

    /**
     * Prefix of the synthetic per-configuration <em>debug</em> commands.
     *
     * <p>Under {@code debug.} on purpose: {@code Chrome}'s feature rules gate that whole prefix, so these
     * disappear from the palette when debugging is off or Simple UI mode is on, with no rule of their own.
     */
    public static final String DEBUG_COMMAND_PREFIX = "debug.config.";

    public RunConfiguration {
        name = name == null ? "" : name;
        // Defaults to java so every configuration saved before types existed keeps working untouched.
        type = type == null || type.isBlank() ? "java" : type;
        target = target == null ? "" : target;
        mainClass = mainClass == null ? "" : mainClass;
        projectName = projectName == null ? "" : projectName;
        args = args == null ? "" : args;
        vmArgs = vmArgs == null ? "" : vmArgs;
        workingDir = workingDir == null ? "" : workingDir;
        env = env == null ? "" : env;
        beforeLaunch = beforeLaunch == null ? "" : beforeLaunch;
        jdkHome = jdkHome == null ? "" : jdkHome;
        interpreter = interpreter == null ? "" : interpreter;
        interpreterOptions = interpreterOptions == null ? "" : interpreterOptions;
        deployment = deployment == null ? "" : deployment.strip();
    }

    /** A configuration with live data on — every shape saved before the choice existed. */
    public RunConfiguration(
            String name,
            String type,
            String target,
            String mainClass,
            String projectName,
            String args,
            String vmArgs,
            String workingDir,
            String env,
            String beforeLaunch,
            String jdkHome,
            String interpreter,
            String interpreterOptions,
            boolean runInTerminal,
            String deployment) {
        this(
                name,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                runInTerminal,
                deployment,
                false);
    }

    /** A configuration that runs on this machine — every shape saved before deployments existed. */
    public RunConfiguration(
            String name,
            String type,
            String target,
            String mainClass,
            String projectName,
            String args,
            String vmArgs,
            String workingDir,
            String env,
            String beforeLaunch,
            String jdkHome,
            String interpreter,
            String interpreterOptions,
            boolean runInTerminal) {
        this(
                name,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                runInTerminal,
                "");
    }

    /** A configuration that runs in the Run console — every shape saved before Run in Terminal existed. */
    public RunConfiguration(
            String name,
            String type,
            String target,
            String mainClass,
            String projectName,
            String args,
            String vmArgs,
            String workingDir,
            String env,
            String beforeLaunch,
            String jdkHome,
            String interpreter,
            String interpreterOptions) {
        this(
                name,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                false);
    }

    /** A configuration with no interpreter override — every shape saved before shell interpreters existed. */
    public RunConfiguration(
            String name,
            String type,
            String target,
            String mainClass,
            String projectName,
            String args,
            String vmArgs,
            String workingDir,
            String env,
            String beforeLaunch,
            String jdkHome) {
        this(name, type, target, mainClass, projectName, args, vmArgs, workingDir, env, beforeLaunch, jdkHome, "", "");
    }

    /**
     * Convenience constructor for a plain Java main-class configuration with no environment variables,
     * before-launch step, or JDK override.
     *
     * <p>Six arguments, deliberately: the pre-{@code kind} shapes took seven and eight, so an unconverted
     * call site fails to compile rather than quietly re-binding {@code "run"} to {@code mainClass} and
     * shifting every argument after it by one. Positional {@code String} constructors give no other warning.
     */
    public RunConfiguration(
            String name, String mainClass, String projectName, String args, String vmArgs, String workingDir) {
        this(name, "java", "", mainClass, projectName, args, vmArgs, workingDir, "", "");
    }

    /** Back-compatible full constructor for callers and persisted shapes predating the JDK override. */
    public RunConfiguration(
            String name,
            String type,
            String target,
            String mainClass,
            String projectName,
            String args,
            String vmArgs,
            String workingDir,
            String env,
            String beforeLaunch) {
        this(name, type, target, mainClass, projectName, args, vmArgs, workingDir, env, beforeLaunch, "");
    }

    /** This configuration under another name, every other field kept. */
    public RunConfiguration withName(String newName) {
        return new RunConfiguration(
                newName,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                runInTerminal,
                deployment,
                noLiveData);
    }

    /** This configuration, run on the deployment named {@code name} (blank: on this machine). */
    public RunConfiguration withDeployment(String name) {
        return new RunConfiguration(
                this.name,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                runInTerminal,
                name,
                noLiveData);
    }

    /** This configuration with a Spring Boot app's live data on or off. */
    public RunConfiguration withLiveData(boolean on) {
        return new RunConfiguration(
                name,
                type,
                target,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch,
                jdkHome,
                interpreter,
                interpreterOptions,
                runInTerminal,
                deployment,
                !on);
    }

    /** Whether a Spring Boot app is started with the JMX options its live data is read by (see {@code noLiveData}). */
    @JsonIgnore
    public boolean liveData() {
        return !noLiveData;
    }

    /** Whether this configuration runs on a deployment rather than on this machine. */
    @JsonIgnore
    public boolean isDeployed() {
        return !deployment.isEmpty();
    }

    /** The id of the synthetic command that runs this configuration ({@code run.config.<slug>}). */
    public static String commandIdFor(String name) {
        return COMMAND_PREFIX + slug(name);
    }

    /**
     * The id of the synthetic command that debugs this configuration ({@code debug.config.<slug>}).
     *
     * <p>Its own command rather than a flag on the run one, because a command id is what a keybinding binds
     * to: without it there is no way to bind a key — or find a palette entry — that debugs a <em>named</em>
     * configuration, which is the one thing the old {@code kind} field genuinely provided.
     */
    public static String debugCommandIdFor(String name) {
        return DEBUG_COMMAND_PREFIX + slug(name);
    }

    /**
     * A command-id-safe slug of a configuration name.
     *
     * <p>Its own rather than shared with {@code MacroService.slug}, whose empty-name fallback is the literal
     * {@code "macro"} — reusing it would give a configuration named only of punctuation the id
     * {@code run.config.macro}. Same shape as {@code ExternalTool.commandIdFor}, which carries its own for the
     * same reason.
     */
    public static String slug(String name) {
        String s = (name == null ? "" : name)
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return s.isEmpty() ? "unnamed" : s;
    }

    /**
     * Whether this launches a Java main class (the jdtls path) rather than a script or make target: a Java
     * configuration, or a Spring Boot one ({@link #isSpringBoot}), which launches the same way.
     */
    @JsonIgnore
    public boolean isJava() {
        return "java".equals(type) || isSpringBoot();
    }

    /**
     * Whether this runs a Spring Boot app: a Java main class whose {@link #target} holds its active profiles
     * (comma-separated), started with the options the Spring Boot server's live data needs.
     */
    @JsonIgnore
    public boolean isSpringBoot() {
        return "spring-boot".equals(type);
    }

    /**
     * Whether this is a Java configuration with no main class filled in — not launchable, and above all not
     * a question worth asking jdtls.
     *
     * <p>jdtls turns the main class into an Eclipse {@code SearchPattern}, and {@code createPattern("")}
     * returns null, so an empty one comes back as an internal NPE from deep inside its search engine
     * ({@code Cannot invoke "SearchPattern.findIndexMatches(…)" because "pattern" is null}) rather than
     * anything a user could act on. Run Configurations → <b>Add</b> creates exactly this shape —
     * a Java configuration whose fields are all blank — so it is one click away, not a corner case.
     *
     * <p>The script types already refuse a missing target with a clear message ({@code
     * ScriptRunCommand.needsTarget}); this is the Java half of the same check.
     */
    @JsonIgnore
    public boolean missingMainClass() {
        return isJava() && mainClass.isBlank();
    }

    /**
     * Whether {@link #mainClass} is a <em>file name</em> rather than a fully-qualified class name — the
     * mistake the Edit Configurations form invites, since the file in front of you is called
     * {@code App.java} but jdtls wants {@code com.example.App}.
     *
     * <p>Worth its own check because the failure is otherwise deeply misleading: jdtls happily looks up a
     * type literally named {@code App.java}, finds nothing, and returns an <b>empty classpath with no
     * error</b> — which the launch then reports as "make sure the Java project has finished importing",
     * sending the user to debug their perfectly healthy language server.
     */
    @JsonIgnore
    public boolean mainClassLooksLikeAFile() {
        return isJava() && (mainClass.endsWith(".java") || mainClass.endsWith(".class"));
    }
}
