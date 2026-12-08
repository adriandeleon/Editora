package com.editora.test;

import java.nio.file.Path;
import java.util.List;

import com.editora.build.BuildTool;
import org.jspecify.annotations.Nullable;

/**
 * Run Tests with Coverage: the task a build tool runs its tests with coverage by, writing a report where the
 * coverage marks look for one ({@code CoverageFiles.CONVENTIONAL}), with nothing to change in the project:
 *
 * <ul>
 *   <li>Maven: JaCoCo named in full around {@code test} ({@code prepare-agent test report}): {@code
 *       target/site/jacoco/jacoco.xml}. A failing test does not stop the build before {@code report}
 *       ({@code -Dmaven.test.failure.ignore=true}): the run with failures is the one coverage is most wanted for, and
 *       Test Results still shows them, read from Surefire's reports.
 *   <li>Gradle: JaCoCo applied by an init script ({@link #GRADLE_INIT_SCRIPT}) to every project with the Java plugin,
 *       its XML report made after each {@code test}: {@code build/reports/jacoco/test/jacocoTestReport.xml}.
 *   <li>Go: {@code go test ./... -coverprofile=coverage.out}.
 *   <li>npm: {@code npm run test -- --coverage}, which Jest takes and answers with {@code coverage/lcov.info}.
 * </ul>
 *
 * The others have no way that needs no project changes. Pure.
 */
public final class CoverageRuns {

    private CoverageRuns() {}

    /** The JaCoCo Maven plugin, named in full so no project has to declare it (the version Editora's own build uses). */
    public static final String JACOCO = "org.jacoco:jacoco-maven-plugin:0.8.16";

    /** Lets Maven go on to {@code jacoco:report} after a failing test: its failures are in Test Results anyway. */
    public static final String MAVEN_KEEP_GOING = "-Dmaven.test.failure.ignore=true";

    /** The name of the Gradle init script {@link #GRADLE_INIT_SCRIPT} is written to. */
    public static final String GRADLE_INIT_NAME = "editora-coverage.init.gradle";

    /**
     * Applies JaCoCo to every project that has the Java plugin and makes its XML report after each test task. Gradle
     * 7 or newer ({@code xml.required}).
     */
    public static final String GRADLE_INIT_SCRIPT = """
            // Written by Editora for Run Tests with Coverage: JaCoCo for every project with the Java plugin, and its
            // XML report (build/reports/jacoco/test/jacocoTestReport.xml) made after each test task.
            allprojects {
                pluginManager.withPlugin('java') {
                    apply plugin: 'jacoco'
                    tasks.withType(Test).configureEach { finalizedBy 'jacocoTestReport' }
                    tasks.matching { it.name == 'jacocoTestReport' }.configureEach {
                        reports { xml.required = true }
                    }
                }
            }
            """;

    /**
     * The task {@code tool} runs its tests with coverage by, or null when it has no way without project changes.
     * {@code gradleInitScript} is where {@link #GRADLE_INIT_SCRIPT} was written (null: not written, and Gradle cannot).
     */
    public static @Nullable List<String> taskArgs(BuildTool tool, @Nullable Path gradleInitScript) {
        return switch (tool) {
            case MAVEN -> List.of(MAVEN_KEEP_GOING, JACOCO + ":prepare-agent", "test", JACOCO + ":report");
            case GRADLE ->
                gradleInitScript == null ? null : List.of("--init-script", gradleInitScript.toString(), "test");
            case GO -> List.of("test", "./...", "-coverprofile=coverage.out");
            case NPM -> List.of("run", "test", "--", "--coverage");
            default -> null;
        };
    }
}
