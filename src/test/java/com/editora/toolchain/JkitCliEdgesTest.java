package com.editora.toolchain;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The edges of jkit's {@code --json} documents that {@link JkitCliTest} and {@link JkitCommandsJsonTest} do not
 * reach: fields left out or null, a document that is not one, an error that is no object, and the program Settings
 * names. Nothing here runs jkit.
 */
class JkitCliEdgesTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path dir;

    private static JsonNode json(String text) throws Exception {
        return JSON.readTree(text);
    }

    // --- outcomes ----------------------------------------------------------------------------------------------

    @Test
    void anOutcomeIsOkOnlyWithADocumentAndNoError() {
        assertFalse(new JkitCli.Outcome(null, null, 0, "").ok(), "no document: not ok");
        assertFalse(new JkitCli.Outcome(JSON.createObjectNode(), "boom", 1, "").ok(), "an error: not ok");
        assertTrue(new JkitCli.Outcome(JSON.createObjectNode(), null, 0, "").ok());
    }

    @Test
    void aTimedOutCommandSaysItTookTooLong() {
        JkitCli.Outcome o = JkitCli.outcome(new ProcessRunner.Result(-1, "", "command timed out"));
        assertNull(o.doc());
        assertEquals("jkit took too long and was stopped", o.error());
    }

    @Test
    void outputThatIsNoSchemaDocumentFallsBackToStderr() {
        // A JSON value, but no object.
        assertEquals(
                "jkit failed (exit 4)",
                JkitCli.outcome(new ProcessRunner.Result(4, "[1,2]", "")).error());
        // An object without schemaVersion: not jkit's --json document.
        assertEquals(
                "bad thing",
                JkitCli.outcome(new ProcessRunner.Result(2, "{\"x\":1}", "warning\nbad thing\n\n"))
                        .error());
        // Not JSON at all.
        assertEquals(
                "jkit failed (exit 5)",
                JkitCli.outcome(new ProcessRunner.Result(5, "this is not json {", "  "))
                        .error());
        // picocli's other wording of an unknown --json.
        assertTrue(JkitCli.outcome(new ProcessRunner.Result(2, "", "Unknown option: --json"))
                .error()
                .contains("too old"));
    }

    @Test
    void anUnknownCommandIsReadAsAJkitTooOldForIt() throws Exception {
        JkitCli.Outcome o = JkitCli.outcome(new ProcessRunner.Result(
                2, "{\"schemaVersion\":1,\"error\":{\"message\":\"Unmatched arguments from index 0: 'config'\"}}", ""));
        assertEquals(JkitCli.TOO_OLD, o.error());
        assertTrue(o.doc().has("error"), "the document is kept");
    }

    @Test
    void anErrorThatIsNoObjectIsNoErrorAndTheExitCodeDecides() {
        JkitCli.Outcome failed =
                JkitCli.outcome(new ProcessRunner.Result(3, "{\"schemaVersion\":1,\"error\":\"plain text\"}", ""));
        assertEquals("jkit failed (exit 3)", failed.error());
        JkitCli.Outcome ok = JkitCli.outcome(new ProcessRunner.Result(0, "{\"schemaVersion\":1,\"error\":null}", ""));
        assertTrue(ok.ok());
        JkitCli.Outcome noMessage =
                JkitCli.outcome(new ProcessRunner.Result(1, "{\"schemaVersion\":1,\"error\":{}}", ""));
        assertEquals("jkit failed", noMessage.error(), "an error object with no message still says it failed");
    }

    // --- installs, search, upgrade ---------------------------------------------------------------------------

    @Test
    void anInstallMissingAPartIsNoInstall() throws Exception {
        assertNull(JkitCli.parseInstall(null));
        assertNull(JkitCli.parseInstall(json("\"jdk\"")));
        assertNull(JkitCli.parseInstall(json("{\"tool\":\"jdk\",\"version\":\"21\",\"home\":\"\"}")), "no home");
        assertNull(JkitCli.parseInstall(json("{\"tool\":\"jdk\",\"home\":\"/j\"}")), "no version");
        assertNull(JkitCli.parseInstall(json("{\"version\":\"21\",\"home\":\"/j\"}")), "no tool");

        ToolInstall nullVendor = JkitCli.parseInstall(
                json("{\"tool\":\"jdk\",\"version\":\"21.0.9\",\"home\":\"/j\",\"vendor\":null,\"fx\":true}"));
        assertNull(nullVendor.vendor());
        assertTrue(nullVendor.fx());
        assertEquals("21.0.9", nullVendor.id(), "no id: the version stands for it");
        assertEquals(ToolInstall.JKIT, nullVendor.source());
    }

    @Test
    void aListWithoutADocumentIsEmpty() {
        assertEquals(List.of(), JkitCli.parseList(null));
    }

    @Test
    void searchSkipsBuildsWithoutAVersionAndReadsMissingFieldsAsDefaults() throws Exception {
        assertEquals(List.of(), JkitCli.parseSearch(null));
        List<JkitCli.Available> found = JkitCli.parseSearch(json("""
                {"schemaVersion":1,"tool":"maven","available":[
                  {"tool":"maven","major":3},
                  {"version":"3.9.11","major":3,"vendor":null},
                  {"version":"4.0.0-rc-4","vendor":"apache","fx":true,"preRelease":true,"maintained":false}]}"""));
        assertEquals(2, found.size(), "the build without a version is skipped");
        JkitCli.Available first = found.get(0);
        assertEquals("maven", first.tool(), "the document's tool when the build names none");
        assertNull(first.vendor());
        assertTrue(first.maintained(), "maintained unless it says otherwise");
        assertEquals(List.of("install", "maven@3.9.11"), first.installArgs());
        JkitCli.Available second = found.get(1);
        assertEquals(0, second.major());
        assertTrue(second.preRelease());
        assertFalse(second.maintained());
        assertEquals(List.of("install", "maven@4.0.0-rc-4", "apache", "--fx"), second.installArgs());
    }

    @Test
    void anUpgradeLineReadsAbsentAndNullFieldsAsNone() throws Exception {
        assertEquals(List.of(), JkitCli.parseUpgrade(null));
        List<JkitCli.UpgradeLine> lines = JkitCli.parseUpgrade(json("""
                {"schemaVersion":1,"lines":[
                  {"tool":"jdk","major":25,"from":"25.0.1","status":"up-to-date"},
                  {"tool":"jdk","major":21,"vendor":"zulu","fx":true,"from":"21.0.5","to":"21.0.9",
                   "status":"failed","error":"network is down"}]}"""));
        JkitCli.UpgradeLine none = lines.get(0);
        assertNull(none.vendor());
        assertNull(none.to());
        assertNull(none.error());
        assertFalse(none.available());
        JkitCli.UpgradeLine textError = lines.get(1);
        assertEquals("zulu", textError.vendor());
        assertTrue(textError.fx());
        assertEquals("network is down", textError.error(), "an error given as text, not an object");
    }

    // --- status ----------------------------------------------------------------------------------------------

    @Test
    void aStatusWithoutADocumentOrProjectHasNothing() throws Exception {
        JkitCli.Status none = JkitCli.parseStatus(null);
        assertNull(none.projectDir());
        assertEquals(List.of(), none.tools());
        assertEquals("", none.fileNames());

        JkitCli.Status noProject = JkitCli.parseStatus(json("""
                {"schemaVersion":1,"project":"none","projectSkipped":"not trusted","tools":[
                  {"tool":""},
                  {"tool":"jdk","pin":"21","global":"temurin","wanted":{}}]}"""));
        assertNull(noProject.projectDir(), "a project that is no object is none");
        assertEquals("not trusted", noProject.projectSkipped());
        assertNull(noProject.projectError());
        assertEquals(1, noProject.tools().size(), "a tool without a name is skipped");
        JkitCli.StatusTool jdk = noProject.of("jdk");
        assertNull(jdk.pin(), "a pin that is no object is none");
        assertNull(jdk.pinInstalled());
        assertNull(jdk.global(), "a global that is no object is none");
        assertEquals("none", jdk.wantedSource());
        assertNull(jdk.wantedHome());
        assertNull(noProject.of("maven"));
    }

    @Test
    void aProjectWithoutAFolderStillListsItsFiles() throws Exception {
        JkitCli.Status s = JkitCli.parseStatus(json("""
                {"schemaVersion":1,"project":{"files":["/","/p/jkit.toml"],"warnings":["old file"]},"tools":[]}"""));
        assertNull(s.projectDir());
        assertEquals(List.of("old file"), s.warnings());
        assertEquals("/, jkit.toml", s.fileNames(), "a root path has no file name: it is named whole");
    }

    // --- doctor, config, prune, sync, self-update, env -------------------------------------------------------

    @Test
    void theOtherDocumentsWithoutADocumentAreEmpty() {
        assertEquals(List.of(), JkitCli.parseDoctor(null));
        assertEquals(List.of(), JkitCli.parseConfig(null));
        assertEquals(List.of(), JkitCli.parseSync(null));
        assertEquals(Map.of(), JkitCli.parseEnv(null));
        assertNull(JkitCli.parseSelfUpdate(null));
        JkitCli.Prune prune = JkitCli.parsePrune(null);
        assertTrue(prune.isEmpty());
        assertEquals(0, prune.bytes());
    }

    @Test
    void aConfigSettingWithoutAKeyIsSkipped() throws Exception {
        List<JkitCli.ConfigSetting> settings = JkitCli.parseConfig(json("""
                {"schemaVersion":1,"settings":[{"value":"x"},{"key":"mirror","envVariable":null}]}"""));
        assertEquals(1, settings.size());
        JkitCli.ConfigSetting mirror = settings.getFirst();
        assertEquals("mirror", mirror.key());
        assertEquals("", mirror.value());
        assertEquals("default", mirror.source());
        assertNull(mirror.envVariable());
        assertNull(mirror.defaultValue());
    }

    @Test
    void aPruneSkipsBuildsWithoutAnInstallAndIsNotEmptyWithOnlyLeftoversOrCache() throws Exception {
        JkitCli.Prune leftovers = JkitCli.parsePrune(json("""
                {"schemaVersion":1,"builds":[{"bytes":10},{"install":{"tool":"jdk"}}],"leftovers":["/tmp/x"]}"""));
        assertEquals(List.of(), leftovers.builds());
        assertFalse(leftovers.isEmpty(), "a leftover is something to prune");
        JkitCli.Prune cache = JkitCli.parsePrune(json("{\"schemaVersion\":1,\"cache\":[\"a.tar.gz\"],\"bytes\":7}"));
        assertFalse(cache.isEmpty(), "a cached download is something to prune");
        assertEquals(7, cache.bytes());
    }

    @Test
    void aSelfUpdateWithoutAStatusIsNone() throws Exception {
        assertNull(JkitCli.parseSelfUpdate(json("{\"schemaVersion\":1,\"current\":\"0.4.0\"}")));
        JkitCli.SelfUpdate up = JkitCli.parseSelfUpdate(json("{\"schemaVersion\":1,\"status\":\"up-to-date\"}"));
        assertEquals("", up.current());
        assertNull(up.latest());
        assertNull(up.installedWith());
    }

    @Test
    void anEnvironmentWithoutAPathAddsNoPath() throws Exception {
        Map<String, String> env = JkitCli.parseEnv(json("{\"schemaVersion\":1,\"variables\":{\"JAVA_HOME\":\"/j\"}}"));
        assertEquals(Map.of("JAVA_HOME", "/j"), env);
        assertEquals(Map.of(), JkitCli.parseEnv(json("{\"schemaVersion\":1,\"path\":null}")));
    }

    // --- the program Settings names -------------------------------------------------------------------------

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "the executable bit is POSIX's")
    void theProgramSettingsNamesIsUsedWhenItCanRunAndNoneWhenItCannot() throws Exception {
        Path jkit = Files.writeString(dir.resolve("jkit"), "#!/bin/sh\n");
        try {
            JkitCli.useProgram("  " + jkit + "  ");
            assertNull(JkitCli.locate(), "not executable: none");
            assertTrue(jkit.toFile().setExecutable(true));
            assertEquals(jkit.toString(), JkitCli.locate());

            JkitCli.useProgram("~/" + "no-such-jkit-" + System.nanoTime());
            assertNull(JkitCli.locate(), "~ is the home folder, where there is no such program");
        } finally {
            JkitCli.useProgram(null);
        }
    }

    @Test
    void fieldsLeftOutAreReadAsNone() throws Exception {
        ToolInstall noVendor =
                JkitCli.parseInstall(json("{\"tool\":\"maven\",\"version\":\"3.9.11\",\"home\":\"/m\"}"));
        assertNull(noVendor.vendor(), "no vendor field: none");
        assertFalse(noVendor.fx());

        JkitCli.Available build = JkitCli.parseSearch(json("{\"available\":[{\"version\":\"25\"}]}"))
                .getFirst();
        assertNull(build.vendor());
        assertEquals("jdk", build.tool(), "neither the build nor the document names a tool: a JDK");

        JkitCli.UpgradeLine line = JkitCli.parseUpgrade(
                        json("{\"lines\":[{\"tool\":\"jdk\",\"error\":null,\"to\":null}]}"))
                .getFirst();
        assertNull(line.error(), "an explicit null error is none");
        assertNull(line.to());

        JkitCli.Status s = JkitCli.parseStatus(
                json("{\"tools\":[{\"tool\":\"jdk\",\"global\":{\"target\":\"/j\"},\"wanted\":{\"source\":\"global\"}},"
                        + "{\"tool\":\"maven\"}]}"));
        assertNull(s.projectDir(), "no project field: none");
        assertEquals(List.of(), s.files());
        assertEquals("/j", s.of("jdk").global());
        assertEquals("global", s.of("jdk").wantedSource());
        assertNull(s.of("maven").global(), "no global field: none");
    }

    @Test
    void aPinWithNoObjectIsNone() throws Exception {
        assertNull(JkitCli.parsePin("jdk", null));
        assertNull(JkitCli.parsePin("jdk", json("\"21\"")));
        JkitCli.PinSpec pin = JkitCli.parsePin("jdk", json("{\"vendor\":null}"));
        assertNull(pin.version());
        assertNull(pin.vendor());
        assertEquals("latest", pin.label());
    }
}
