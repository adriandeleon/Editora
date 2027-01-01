package com.editora.config.migration;

import java.util.Map;
import java.util.Set;

import com.editora.config.AbbrevStore;
import com.editora.config.AdeWindowState;
import com.editora.config.AgentSessionHistory;
import com.editora.config.BookmarkStore;
import com.editora.config.BreakpointStore;
import com.editora.config.CollabKeyStore;
import com.editora.config.ConnectionStore;
import com.editora.config.HistoryStore;
import com.editora.config.HttpResponseHistory;
import com.editora.config.NoteStore;
import com.editora.config.PluginStore;
import com.editora.config.ProjectManager;
import com.editora.config.RecentFiles;
import com.editora.config.ReviewStore;
import com.editora.config.SearchHistory;
import com.editora.config.Settings;
import com.editora.config.TrustStore;
import com.editora.config.WorkspaceState;
import com.editora.macro.MacroStore;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * The versioned config files and their migration registries. Each entry knows its <b>current</b> schema
 * version (from the owning POJO's {@code SCHEMA_VERSION}), the version to <b>assume when the file has no
 * {@code schemaVersion} marker</b> (the pre-versioning baseline = 1; a bare JSON array is detected as v0
 * by {@link ConfigMigrations#versionOf}), and the ordered <b>step migrations</b> keyed by the version they
 * upgrade <em>from</em> ({@code v → v+1}).
 *
 * <p>To evolve a file's format in a future release: bump that POJO's {@code SCHEMA_VERSION} and add a
 * {@code v → v+1} entry to its {@code steps} map here. Everything else (read path, stamping, downgrade
 * backup) is automatic.
 */
public enum ConfigSchema {
    // v1 → v2 added the Personal Notes flags; v2 → v3 added markdownPreviewTheme; v3 → v4 added
    // showToolStripe; v4 → v5 added the Mermaid flags; v5 → v6 added the PDF-export options; v6 → v7
    // added the LSP flags (lspSupport/javaLspCommand); v7 → v8 added the TypeScript server; v8 → v9 added
    // Python; v9 → v10 added the XML/JSON/Bash servers; v10 → v11 added the YAML/Go/Rust/PHP/Ruby
    // servers; v11 → v12 added the C/C++/HTML/CSS/Kotlin/Lua/Dockerfile/SQL/Terraform/TOML servers;
    // v12 → v13 added the C# server; v13 → v14 added markdownFormatBar; v14 → v15 added
    // debugSupport + javaDebugPluginPath; v15 → v16 added pythonDebug/jsDebug enable+command;
    // v16 → v17 added multiCaret; v17 → v18 added authorName (file templates); v18 → v19 added
    // httpClientSupport + ijhttpCommand — all additive, so identity.
    SETTINGS(
            Settings.SCHEMA_VERSION,
            1,
            Map.<Integer, Migration>ofEntries(
                    Map.entry(1, (Migration) ConfigMigrations::identity),
                    Map.entry(2, (Migration) ConfigMigrations::identity),
                    Map.entry(3, (Migration) ConfigMigrations::identity),
                    Map.entry(4, (Migration) ConfigMigrations::identity),
                    Map.entry(5, (Migration) ConfigMigrations::identity),
                    Map.entry(6, (Migration) ConfigMigrations::identity),
                    Map.entry(7, (Migration) ConfigMigrations::identity),
                    Map.entry(8, (Migration) ConfigMigrations::identity),
                    Map.entry(9, (Migration) ConfigMigrations::identity),
                    Map.entry(10, (Migration) ConfigMigrations::identity),
                    Map.entry(11, (Migration) ConfigMigrations::identity),
                    Map.entry(12, (Migration) ConfigMigrations::identity),
                    Map.entry(13, (Migration) ConfigMigrations::identity),
                    Map.entry(14, (Migration) ConfigMigrations::identity),
                    Map.entry(15, (Migration) ConfigMigrations::identity),
                    Map.entry(16, (Migration) ConfigMigrations::identity),
                    Map.entry(17, (Migration) ConfigMigrations::identity),
                    Map.entry(18, (Migration) ConfigMigrations::identity),
                    Map.entry(19, (Migration) ConfigMigrations::identity), // v19→20: + simpleMode (additive)
                    Map.entry(20, (Migration) ConfigMigrations::identity), // v20→21: + gitBlameInline (additive)
                    Map.entry(21, (Migration) ConfigMigrations::identity), // v21→22: + pluginSupport (additive)
                    Map.entry(22, (Migration) ConfigMigrations::identity), // v22→23: + pluginRegistryUrl (additive)
                    Map.entry(23, (Migration) ConfigMigrations::identity), // v23→24: + pluginRequireSignature
                    Map.entry(24, (Migration) ConfigMigrations::identity), // v24→25: + htmlPreviewSupport/Browser
                    Map.entry(25, (Migration) ConfigMigrations::identity), // v25→26: + fillColumn (additive)
                    Map.entry(26, (Migration) ConfigMigrations::identity), // v26→27: + localHistory + limits
                    Map.entry(27, (Migration) ConfigMigrations::identity), // v27→28: + mcpSupport (additive)
                    Map.entry(28, (Migration) ConfigMigrations::identity), // v28→29: + completionDoc (additive)
                    Map.entry(29, (Migration) ConfigMigrations::identity), // v29→30: + editorConfigSupport
                    Map.entry(30, (Migration) ConfigMigrations::identity), // v30→31: + indentStyle (additive)
                    Map.entry(31, (Migration) ConfigMigrations::identity), // v31→32: + semanticHighlight
                    Map.entry(32, (Migration) ConfigMigrations::identity), // v32→33: + todoHighlight/todoPatterns
                    Map.entry(33, (Migration) ConfigMigrations::identity), // v33→34: + markdownLint
                    Map.entry(34, (Migration) ConfigMigrations::identity), // v34→35: + mathSupport
                    Map.entry(35, (Migration) ConfigMigrations::identity), // v35→36: + externalTools (additive)
                    Map.entry(36, (Migration) ConfigMigrations::identity), // v36→37: + ripgrepSearch/Command
                    Map.entry(37, (Migration) ConfigMigrations::identity), // v37→38: + logViewer (additive)
                    Map.entry(38, (Migration) ConfigMigrations::identity), // v38→39: + projectShowHidden
                    Map.entry(39, (Migration) ConfigMigrations::identity), // v39→40: + markdownLintDisabledRules
                    Map.entry(40, (Migration) ConfigMigrations::identity), // v40→41: + personalDictionary (additive)
                    Map.entry(41, (Migration) ConfigMigrations::identity), // v41→42: + technicalDictionary (additive)
                    Map.entry(42, (Migration) ConfigMigrations::identity), // v42→43: + searchRespectGitignore
                    Map.entry(43, (Migration) ConfigMigrations::identity), // v43→44: + largeFileThreshold (additive)
                    Map.entry(44, (Migration) ConfigMigrations::identity), // v44→45: + lspInstallPrompts (additive)
                    Map.entry(45, (Migration) ConfigMigrations::identity), // v45→46: + wordWrap (additive)
                    Map.entry(46, (Migration) ConfigMigrations::identity), // v46→47: + adminSave (additive)
                    Map.entry(47, (Migration) ConfigMigrations::identity), // v47→48: + csvPreview (additive)
                    Map.entry(48, (Migration) ConfigMigrations::identity), // v48→49: + csvRainbow (additive)
                    Map.entry(49, (Migration) ConfigMigrations::growTodoDefaultKeywords), // v49→50: grow TODO keywords
                    Map.entry(50, (Migration) ConfigMigrations::identity), // v50→51: + autoRenameTag (additive)
                    Map.entry(51, (Migration)
                            ConfigMigrations::identity), // v51→52: + agentSupport/agentCommand (additive)
                    Map.entry(52, (Migration) ConfigMigrations::identity), // v52→53: + autoCloseTags (additive)
                    Map.entry(53, (Migration)
                            ConfigMigrations::identity), // v53→54: + aiSupport/aiModel/aiApiKey (additive)
                    Map.entry(54, (Migration)
                            ConfigMigrations::identity), // v54→55: + aiInlineCompletion/aiCompletionModel (additive)
                    Map.entry(55, (Migration) ConfigMigrations::identity), // v55→56: + todoGroupBy (additive)
                    Map.entry(56, (Migration) ConfigMigrations::identity), // v56→57: + aiProvider/aiEndpoint (additive)
                    Map.entry(57, (Migration) ConfigMigrations::identity), // v57→58: + TODO part colors (additive)
                    Map.entry(58, (Migration) ConfigMigrations::identity), // v58→59: + agentIncludeContext (additive)
                    Map.entry(59, (Migration)
                            ConfigMigrations::identity), // v59→60: + agentClient/<id>AgentCommand (additive)
                    Map.entry(60, (Migration) ConfigMigrations::identity), // v60→61: + aiEnabled (additive)
                    Map.entry(61, (Migration)
                            ConfigMigrations::identity), // v61→62: + mavenSupport/mavenCommand (additive)
                    Map.entry(62, (Migration)
                            ConfigMigrations::identity), // v62→63: + diagramSupport/dotPath/plantumlPath (additive)
                    Map.entry(63, (Migration) ConfigMigrations::identity), // v63→64: + structuredPreview (additive)
                    Map.entry(64, (Migration) ConfigMigrations::identity), // v64→65: + svgPreview (additive)
                    Map.entry(65, (Migration) ConfigMigrations::identity), // v65→66: + crontabPreview (additive)
                    Map.entry(
                            66, (Migration) ConfigMigrations::identity), // v66→67: + typstSupport/typstPath (additive)
                    Map.entry(67, (Migration) ConfigMigrations::identity), // v67→68: + fstabPreview (additive)
                    Map.entry(68, (Migration) ConfigMigrations::identity), // v68→69: + npmSupport/npmCommand (additive)
                    Map.entry(69, (Migration)
                            ConfigMigrations::identity), // v69→70: + cargoSupport/cargoCommand (additive)
                    Map.entry(70, (Migration) ConfigMigrations::identity), // v70→71: + goSupport/goCommand (additive)
                    Map.entry(71, (Migration)
                            ConfigMigrations::identity), // v71→72: + gradleSupport/gradleCommand (additive)
                    Map.entry(72, (Migration)
                            ConfigMigrations::identity), // v72→73: + typstLspCommand/typstLspEnabled (additive)
                    Map.entry(73, (Migration) ConfigMigrations::identity), // v73→74: + systemd/ssh/dockerfile previews
                    Map.entry(74, (Migration) ConfigMigrations::identity), // v74→75: + githubActionsPreview (additive)
                    Map.entry(
                            75, (Migration) ConfigMigrations::identity), // v75→76: + copyLineWhenNoSelection (additive)
                    Map.entry(76, (Migration)
                            ConfigMigrations::identity), // v76→77: + updateCheck/lastUpdateCheck/dismissed
                    // v77→78: split the shared aiApiKey onto per-provider fields (aiApiKey = Anthropic,
                    // aiApiKeyOpenai = OpenAI-compatible) so switching provider can't leak the other's key.
                    Map.entry(77, (Migration) ConfigMigrations::splitAiApiKeyByProvider),
                    // v78→79: + mavenPomLspEnabled/mavenPomLspCommand (Maven-aware pom.xml server; additive)
                    Map.entry(78, (Migration) ConfigMigrations::identity),
                    Map.entry(79, (Migration) ConfigMigrations::identity), // v79→80: + toolbarLayout (additive)
                    // v80→81: split keybindings into per-platform maps (keybindings=Ctrl, keybindingsMac=Cmd) so a
                    // synced config no longer double-binds a rebound command across macOS/Windows (#439).
                    Map.entry(80, (Migration) ConfigMigrations::splitKeybindingsByPlatform),
                    Map.entry(81, (Migration) ConfigMigrations::identity), // v81→82: + githubSupport/ghPath (additive)
                    Map.entry(82, (Migration) ConfigMigrations::identity), // v82→83: + autoFill (additive)
                    Map.entry(83, (Migration)
                            ConfigMigrations::identity), // v83→84: + abbreviations/abbrevMode (additive)
                    Map.entry(84, (Migration) ConfigMigrations::identity), // v84→85: + inlayHints (additive)
                    Map.entry(85, (Migration)
                            ConfigMigrations::identity), // v85→86: + copyWithSyntaxHighlighting (additive)
                    Map.entry(86, (Migration) ConfigMigrations::identity), // v86→87: + lspOnTypeFormatting (additive)
                    Map.entry(87, (Migration) ConfigMigrations::identity), // v87→88: + showMenuBar (additive)
                    // v88→89: Projects went from opt-in to on. NOT identity — the default change alone reaches
                    // only a fresh config dir, since every existing settings file stores the old false.
                    Map.entry(88, (Migration) ConfigMigrations::enableProjectSupport),
                    Map.entry(89, (Migration) ConfigMigrations::identity), // v89→90: + bracketColors (additive)
                    Map.entry(90, (Migration) ConfigMigrations::identity), // v90→91: + lspPasteImports (additive)
                    Map.entry(91, (Migration) ConfigMigrations::identity), // v91→92: + lspSmartSemicolon (additive)
                    Map.entry(92, (Migration) ConfigMigrations::identity), // v92→93: + gitPath (additive)
                    Map.entry(93, (Migration) ConfigMigrations::identity), // v93→94: + mavenArchetypeCatalogUrl
                    Map.entry(94, (Migration) ConfigMigrations::identity), // v94→95: + inlayHintMode (additive)
                    Map.entry(95, (Migration) ConfigMigrations::identity), // v95→96: + pomPreview (additive)
                    Map.entry(96, (Migration) ConfigMigrations::identity), // v96→97: + stickyScroll (additive)
                    Map.entry(97, (Migration) ConfigMigrations::identity), // v97→98: + symbolIndex (additive)
                    // v98→99: + paletteUsesSearchEverywhere (additive)
                    Map.entry(98, (Migration) ConfigMigrations::identity),
                    // v99→100: + extendedWindow (additive; default off reproduces the decorated window)
                    Map.entry(99, (Migration) ConfigMigrations::identity),
                    // v100→101: Recent moved from the fixed tail into the customizable cluster — put it back
                    // into a layout the user had already rearranged, which is used verbatim.
                    Map.entry(100, (Migration) ConfigMigrations::restoreRecentToToolbarLayout),
                    Map.entry(101, (Migration) ConfigMigrations::identity), // v101→102: + Astro LSP
                    Map.entry(102, (Migration) ConfigMigrations::identity), // v102→103: + Maven JDK
                    Map.entry(103, (Migration)
                            ConfigMigrations::identity), // v103→104: Codex + LM Studio providers; preserve choices
                    // v104→105: authorName/pluginRegistryUrl persist their raw (blank = follow the default)
                    // value; drop the accidental authorNameRaw key and the never-read ijhttpCommand.
                    Map.entry(104, (Migration) ConfigMigrations::retireUnusedSettingsKeys),
                    // v105→106: key-binding overrides belong to a keymap. keybindings/keybindingsMac stay where
                    // they are and now mean "the active keymap's" — which is the keymap every existing user's
                    // overrides were in force under — and the maps for the other keymaps start empty.
                    Map.entry(105, (Migration) ConfigMigrations::identity),
                    // v106→107: mavenArchetypeCatalogUrl persists its raw value too; a file that froze either
                    // built-in URL goes back to blank ("follow the default").
                    Map.entry(106, (Migration) ConfigMigrations::blankFrozenDefaultUrls),
                    // v107→108: + debugProgramConsole (additive; no earlier file could have chosen it, so
                    // every user gets the default — the debugged Java program can be typed to).
                    Map.entry(107, (Migration) ConfigMigrations::identity),
                    // v108→109: + codeLens (additive, off by default).
                    Map.entry(108, (Migration) ConfigMigrations::identity),
                    // v109→110: + gitPullMode (additive; absent means "ff-only", which is what pull did
                    // before the setting existed — nobody's pull starts rebasing or merging on upgrade).
                    Map.entry(109, (Migration) ConfigMigrations::identity),
                    // v110→111: + gitAutoFetch / gitAutoFetchMinutes (additive; absent means off — nobody's
                    // editor starts talking to a remote on upgrade — with the 10-minute default interval).
                    Map.entry(110, (Migration) ConfigMigrations::identity),
                    // v111→112: + crashRecovery (additive; nobody could have turned it off before it existed,
                    // so every user gets the default — unsaved text is kept for recovery).
                    Map.entry(111, (Migration) ConfigMigrations::identity),
                    // v112→113: + spellDisabledLanguages (additive). The master switch (spellCheck) is left as
                    // the user set it; a file without the new key gets the default list, which turns checking
                    // off for data and configuration formats only — nobody had a per-language choice to keep.
                    Map.entry(112, (Migration) ConfigMigrations::identity),
                    // v113→114: + snippetTabExpansion (additive; absent means on — Tab expanded a trigger
                    // for everyone before the switch existed, and goes on doing so).
                    Map.entry(113, (Migration) ConfigMigrations::identity),
                    // v114→115: + the sync* keys of settings sync (additive; absent means off — nobody's
                    // editor starts pushing data to a repository on upgrade).
                    Map.entry(114, (Migration) ConfigMigrations::identity),
                    // v115→116: the default pdfPageSize now follows the region (Letter or A4). A file that
                    // has no pdfPageSize key was exporting Letter, so it is given "letter"; a stored value is
                    // left as it is. Also + pdfPageFooter (additive; absent means on, so printed pages and
                    // PDFs keep the footer they had).
                    Map.entry(115, (Migration) ConfigMigrations::keepLegacyPdfPageSize),
                    // v116→117: + pdfOrientation, pdfMargins, pdfCodeFontSize (additive; absent means
                    // portrait, each writer's own margin and 9 pt — the page every PDF had before the
                    // settings existed).
                    Map.entry(116, (Migration) ConfigMigrations::identity),
                    // v117→118: + wordWrapProse (word wrap is now per kind of file: on for Markdown and plain
                    // text, off for code), markdownRemoteImages, markdownAssetsFolder, markdownTocMinLevel/
                    // MaxLevel (additive). wordWrap keeps its stored value and now means "in code": a user
                    // who had switched wrapping on still has it on everywhere, and one who never touched it
                    // gets the new default — wrapped prose, unwrapped code. Absent means remote images load,
                    // images go to "assets" and the table of contents lists levels 1–6, as before.
                    Map.entry(117, (Migration) ConfigMigrations::identity),
                    // v118→119: + the Markdown feature-gap settings (default view mode, preview font/width, scroll
                    // sync, hide front matter, smart typography, table-of-contents options, pasted-image name and
                    // alt prompt, lint fix-on-save / opt-in rules / severities, link updates on rename), typewriter
                    // mode, status-bar word count and the two HTML-export switches. All additive; absent = default.
                    Map.entry(118, (Migration) ConfigMigrations::identity),
                    // v119→120: + remoteExecution (additive; absent means off — nobody's editor starts
                    // running commands on a server it only ever edited files on).
                    Map.entry(119, (Migration) ConfigMigrations::identity),
                    // v120→121: + markdownWikiLinks, markdownTrashUnusedPastedImages (additive), and the
                    // boolean markdownRemoteImages becomes markdownRemoteImagePolicy ("always" / "ask" /
                    // "never"): a stored false is carried over as "never", so nobody who switched remote
                    // images off starts fetching them; a stored true (or no key) is the default, "always".
                    Map.entry(120, (Migration) ConfigMigrations::remoteImagesToPolicy),
                    // v121→122: remoteExecution is on by default. Before, it was a switch with nothing behind
                    // it (never in a release), so a stored false is the old default, not a choice: it is
                    // turned on once. Each host is still asked before anything runs on it.
                    Map.entry(121, (Migration) ConfigMigrations::remoteExecutionOn),
                    // v122→123: + rulers / languageRulers / showIndentGuides (additive). A missing rulers list
                    // is the old single ruler at 80; indent guides are new and on.
                    Map.entry(122, (Migration) ConfigMigrations::identity),
                    // v123→124: + httpScriptsEnabled / httpNodePath / httpScriptTimeoutSeconds (additive: handlers
                    // on, node on the PATH, 10 s).
                    Map.entry(123, (Migration) ConfigMigrations::identity),
                    // v124→125: + bash-language-server settings (bashShellcheckPath/Arguments, bashShfmt*,
                    // bashBackgroundAnalysisMaxFiles, bashIncludeAllWorkspaceSymbols, bashExplainshellEndpoint),
                    // additive: every default is the server's own default, so nothing changes until set.
                    Map.entry(124, (Migration) ConfigMigrations::identity),
                    // v125→126: + containerEngine / containerBindings (additive: docker, no folder bound to a
                    // container by hand; a dev container is still found by its label).
                    Map.entry(125, (Migration) ConfigMigrations::identity),
                    // v126→127: the OpenAI-compatible provider gets its own endpoint/model/inline model (it shared
                    // the Anthropic ones, so a provider switch sent one provider's key to the other's server).
                    Map.entry(126, (Migration) ConfigMigrations::splitOpenaiEndpoint),
                    // v127→128: + httpInlineResults (additive: absent is the default, on — a request line shows
                    // its last result after a run; nobody had a choice to keep).
                    Map.entry(127, (Migration) ConfigMigrations::identity),
                    // v128→129: + debugHotCodeReplace ("auto": saved Java code reaches a running debug
                    // session on save) and debugStepFilters / debugShowStatics / debugExceptionTypes (step
                    // filters on and statics shown — what java-debug is now told; every exception, as before).
                    // Additive: no earlier file could have chosen otherwise.
                    Map.entry(128, (Migration) ConfigMigrations::identity),
                    // v129→130: + the integrated terminal's settings (terminalShell, terminalScrollback,
                    // terminalFontSize, terminalCursor, terminalBell, terminalConfirmClose, terminalIdeCommands).
                    // Additive: there was no terminal to have chosen otherwise.
                    Map.entry(129, (Migration) ConfigMigrations::identity),
                    // v130→131: + terminalUseExternal (additive: absent is the default, off — Open in Terminal now
                    // opens the Terminal tool window; the system terminal is the opt-in).
                    Map.entry(130, (Migration) ConfigMigrations::identity),
                    // v131→132: + terminalShellIntegration (additive: absent is the default, on).
                    Map.entry(131, (Migration) ConfigMigrations::identity),
                    // v132→133: + terminalTypeAhead (on) and debugProgramInTerminal (off); additive, absent is the
                    // default.
                    Map.entry(132, (Migration) ConfigMigrations::identity),
                    // v133→134: + aiModelCodex (Codex's model, which shared the Anthropic field: the shared value is
                    // copied so Codex keeps its model) and aiApiKeysInKeychain (additive; absent = keys in this file).
                    Map.entry(133, (Migration) ConfigMigrations::splitCodexModel),
                    // v134→135: + terminalMacOptionIsMeta (off: Option composes, as in Terminal.app) and
                    // terminalConfirmMultilinePaste (on), both additive; the scrollback maximum drops from 100,000
                    // to 50,000 lines (about 94 MB a tab at the old cap), so a larger value is clamped to it.
                    Map.entry(134, (Migration) ConfigMigrations::clampTerminalScrollback),
                    // v135→136: + encryptionGpgPath, encryptionIncludeSelf (on), encryptionDefaultKey,
                    // encryptionPassphrasePrompt ("agent"), encryptionLanguageServers (off) and
                    // encryptionRecentRecipients ([]) — encrypted files
                    // became a core feature. Additive: absent is the default. (The retired GnuPG plugin's own
                    // settings are carried over at startup by RetiredPlugins, not here: they live in its folder.)
                    Map.entry(135, (Migration) ConfigMigrations::identity),
                    // v136→137: + nodePath (one Node.js for Run, Debug, npm and the TypeScript server; blank =
                    // automatic, as before) and typescriptTypeAcquisition (off; it used to be the server's default,
                    // on). Additive: absent is the default.
                    Map.entry(136, (Migration) ConfigMigrations::identity),
                    // v137→138: + groovyLspCommand ("" = not installed) and groovyLspEnabled (on); additive, absent
                    // is the default.
                    Map.entry(137, (Migration) ConfigMigrations::identity),
                    // v138→139: + clojureLspCommand ("" = clojure-lsp on PATH) and clojureLspEnabled (on), and the
                    // Clojure CLI, Leiningen and Babashka build tools' {clojureCli,leiningen,babashka}Support (on) +
                    // …Command (""); additive, absent is the default.
                    Map.entry(138, (Migration) ConfigMigrations::identity),
                    // v139→140: + scalaLspCommand ("" = not installed), scalaLspEnabled (on), and the sbt, Mill and
                    // Scala CLI build tools' sbtSupport/millSupport/scalaCliSupport (on) with their command overrides
                    // (""); additive, absent is the default.
                    Map.entry(139, (Migration) ConfigMigrations::identity),
                    // v140→141: + buildBeforeRun (on): a Maven/Gradle project is compiled by its build tool before
                    // a main class runs or is debugged. Additive: absent is the default, a stored choice is kept.
                    Map.entry(140, (Migration) ConfigMigrations::identity),
                    // v141→142: + mavenPomCentralIndex (off): lemminx-maven may use the Maven Central index for
                    // pom.xml completion. Additive: absent is the default (local repository only, as before).
                    Map.entry(141, (Migration) ConfigMigrations::identity),
                    // v142→143: + latestReleaseVersion/latestReleaseUrl/lastUpdateCheckOkEpoch, the last update
                    // check's answer kept for the About panel. Additive bookkeeping: absent means "not checked yet".
                    Map.entry(142, (Migration) ConfigMigrations::identity),
                    // v143→144: + javaOrganizeImportsOnSave/javaFormatOnSave/javaCleanupOnSave and javaCleanups,
                    // Java actions on save. Additive: absent means off, and the default clean-up list.
                    Map.entry(143, (Migration) ConfigMigrations::identity),
                    // v144→145: + javaExcludedTypes, the types jdtls never offers or imports. Additive: absent is
                    // the default list.
                    Map.entry(144, (Migration) ConfigMigrations::identity),
                    // v145→146: + syncKeybindings (on): settings sync carries the key-binding overrides. Additive:
                    // absent is on, like the other sync categories, and does nothing until sync is connected.
                    Map.entry(145, (Migration) ConfigMigrations::identity),
                    // v146→147: + lspLightbulb and problemCounter (both on), the gutter lightbulb and the editor's
                    // problem counts. Additive: absent is on.
                    Map.entry(146, (Migration) ConfigMigrations::identity),
                    // v147→148: + terminalTheme ("" = the editor theme's colours, as before; else a terminal colour
                    // scheme's name). Additive: absent is the default.
                    Map.entry(147, (Migration) ConfigMigrations::identity),
                    // v148→149: + the XML server's settings: xmlSchemaDownloads ("trusted"), xmlNoGrammar ("ignore"),
                    // xmlCatalogs ([]), xmlFileAssociations ({}), xmlFormatWrap (off), xmlFormatSplitAttributes
                    // ("preserve"), xmlFormatEmptyElements ("ignore"), xmlFormatSpaceBeforeEmptyCloseTag (on) and
                    // xmlSymbolLimit (5000). Additive: absent is the default. Until now lemminx got no settings at all.
                    Map.entry(148, (Migration) ConfigMigrations::identity),
                    // v149→150: + terminalCopyOnSelect (off), terminalClipboardWrites (on: OSC 52) and
                    // terminalNotifications (on: OSC 9 / 777). Additive: absent is the default.
                    Map.entry(149, (Migration) ConfigMigrations::identity),
                    // v150→151: + xmlFormatPreserveSpace (vscode-xml's list), the elements whose text the XML
                    // server's Format Document keeps as written. Additive: absent is the default list.
                    Map.entry(150, (Migration) ConfigMigrations::identity),
                    // v151→152: an XML command that is the path an install from before the pin wrote (Editora's
                    // own plugins/lsp/xml/lemminx-<platform>) is blanked: blank runs that same copy, and the stale
                    // path no longer counts as a modified setting.
                    Map.entry(151, (Migration) ConfigMigrations::blankPrePinXmlCommand),
                    // v152→153: + bashShellcheckEnabled and bashShfmtEnabled (both on: off sends the Bash server
                    // an empty path, its way to stop linting or formatting) and bashSourceErrorDiagnostics (on: a
                    // hint on source lines it cannot follow). Additive: absent is the default.
                    Map.entry(152, (Migration) ConfigMigrations::identity),
                    // v153→154: + javaDownloadSources (off), jdtls downloading every dependency's sources at
                    // import. Additive: absent is the default.
                    Map.entry(153, (Migration) ConfigMigrations::identity),
                    // v154→155: + the HTML server's settings: htmlFormatWrapLineLength (120), htmlFormatWrapAttributes
                    // ("auto"), htmlFormatContentUnformatted ("pre,code,textarea"), htmlAttributeQuotes
                    // ("doublequotes"), htmlValidateScripts and htmlValidateStyles (on) — VS Code's defaults, which the
                    // server was never sent; htmlMarkupChecks (on), Editora's own unclosed-tag
                    // and missing-link checks (D5). Additive: absent is the default.
                    Map.entry(154, (Migration) ConfigMigrations::identity),
                    // v155→156: + eslintEnabled (on), eslintFixOnSave, jsFormatter ("auto"), jsFormatOnSave and
                    // jsOrganizeImportsOnSave (off) — ESLint, Prettier/Biome and actions on save for JS/TS (JS/TS
                    // review). Additive: absent is the default.
                    Map.entry(155, (Migration) ConfigMigrations::identity),
                    // v156→157: + pythonFormatOnSave (off) — format Python with Ruff/Black after an explicit save
                    // . Additive: absent is the default.
                    Map.entry(156, (Migration) ConfigMigrations::identity),
                    // v157→158: + debugShowToString (on) — Java objects show their toString() in Variables; off
                    // shows Type@id. Additive: absent is the default.
                    Map.entry(157, (Migration) ConfigMigrations::identity),
                    // v158→159: + debugSuspendAllThreads (off) — a Java stop suspends every thread, Continue resumes
                    // them all. Additive: absent is the default.
                    Map.entry(158, (Migration) ConfigMigrations::identity),
                    // v159→160: JSON Lines became a language of its own ("jsonl", .jsonl/.ndjson files, which were
                    // plain text before). A saved spellDisabledLanguages that leaves JSON unchecked gets "jsonl"
                    // too, as the new default list does; a list that checks JSON is left alone.
                    Map.entry(159, (Migration) ConfigMigrations::spellSkipJsonLinesLikeJson),
                    // v160→161: + goDebugEnabled (on) and goDebugPath ("") — Go debugging on Delve. Additive:
                    // absent is the default.
                    Map.entry(160, (Migration) ConfigMigrations::identity),
                    // v161→162: + rustDebugEnabled (on) and rustDebugPath ("") — Rust debugging on CodeLLDB.
                    // Additive: absent is the default.
                    Map.entry(161, (Migration) ConfigMigrations::identity),
                    // v162→163: + cppDebugEnabled (on) — C and C++ debugging on CodeLLDB. Additive: absent is the
                    // default.
                    Map.entry(162, (Migration) ConfigMigrations::identity),
                    // v163→164: + cppDebugger ("codelldb") and gdbPath ("") — GDB's DAP mode as C and C++'s other
                    // debugger. Additive: absent is the default.
                    Map.entry(163, (Migration) ConfigMigrations::identity),
                    // v164→165: + csharpDebugEnabled/Path, rubyDebugEnabled/Path, phpDebugEnabled/Path (on, "") — C#
                    // on netcoredbg, Ruby on rdbg, PHP on Xdebug. Additive: absent is the default.
                    Map.entry(164, (Migration) ConfigMigrations::identity),
                    // v165→166: + debugHistoryStops (200) — Debug History's stops kept per session. Additive: absent
                    // is the default.
                    Map.entry(165, (Migration) ConfigMigrations::identity),
                    // v166→167: + debugPythonSubprocesses (on) — a Python program's subprocesses are debugged, each
                    // in a session of its own. Additive: absent is the default.
                    Map.entry(166, (Migration) ConfigMigrations::identity),
                    // v167→168: + debugBrowser (the browser web pages are debugged in; "" chooses one). Additive.
                    Map.entry(167, (Migration) ConfigMigrations::identity),
                    // v168→169: + debugStepTiming (on) — the time a step or Continue ran, after the line it stopped
                    // on. Additive.
                    Map.entry(168, (Migration) ConfigMigrations::identity),
                    // v169→170: + uiZoom (100) — the UI zoom, in percent: the whole interface, as against the
                    // editor's text zoom (fontZoom). Additive.
                    Map.entry(169, (Migration) ConfigMigrations::identity),
                    // v170→171: the user's key bindings, kept by chord and apart for macOS and for Windows and
                    // Linux since v81, become one set by command for every system (keyBindings, with
                    // keyBindingsMacOnly for the chords only a Mac can type). Nothing is lost.
                    Map.entry(170, (Migration) ConfigMigrations::keyBindingsByCommand),
                    // v171→172: + debugTypeRenderers ([]) — how the debugger shows a value of a type (its value and
                    // children as expressions). Additive.
                    Map.entry(171, (Migration) ConfigMigrations::identity),
                    // v172→173: + debugStepFilterList ([]) — Don't step into: code Step Into goes over. Additive.
                    Map.entry(172, (Migration) ConfigMigrations::identity),
                    // v173→174: + debugEvaluationTimeLimit (10) — the debugger stops an evaluation that runs the
                    // program past it. Additive: absent is the default.
                    Map.entry(173, (Migration) ConfigMigrations::identity),
                    // v174→175: + debugGoHideRuntimeGoroutines (on), debugGoPprofLabels ("*"),
                    // debugGoGoroutineFilter ("") — which goroutines Delve lists and how it names them. Additive.
                    Map.entry(174, (Migration) ConfigMigrations::identity),
                    // v175→176: + debugPythonTemplates ("auto") — breakpoints in Django and Jinja templates. Additive.
                    Map.entry(175, (Migration) ConfigMigrations::identity),
                    // v176→177: + bashDebugEnabled (on), bashDebugPath ("") — Bash debugging on vscode-bash-debug.
                    // Additive: absent is the default.
                    Map.entry(176, (Migration) ConfigMigrations::identity),
                    // v177→178: a stored largeFileThreshold of 10,000 (the old default, written into every file)
                    // becomes the new default, 50,000. Any other value was a choice and is kept. Safe to repeat.
                    Map.entry(177, (Migration) ConfigMigrations::raiseLargeFileThreshold),
                    // v178→179: the extended window (menu bar in the title bar) became the default (Pauta WIN-03);
                    // a stored off, the old default, is turned on, as projectSupport was at v88→89.
                    Map.entry(178, (Migration) ConfigMigrations::extendedWindowOn),
                    // v179→180: aiApiKey, aiApiKeyOpenai and aiApiKeyLmstudio are read but never written (SET-13):
                    // the launch moves them to the system keychain or the encrypted keys/secrets.enc. Identity: a
                    // file that still has them is read as before, and the vault takes them.
                    Map.entry(179, (Migration) ConfigMigrations::identity),
                    // v180→181: + dartLspEnabled (on), dartLspCommand ("") — the Dart analysis server; +
                    // dartDebugEnabled (on), dartDebugPath, flutterDebugPath, flutterDevice ("") — Dart and Flutter
                    // debugging and Run File (a blank device is this computer's desktop). Additive.
                    Map.entry(180, (Migration) ConfigMigrations::identity),
                    // v181→182: + luaDebugEnabled (on), luaDebugPath ("") — Lua debugging on local-lua-debugger.
                    // Additive: absent is the default.
                    Map.entry(181, (Migration) ConfigMigrations::identity),
                    // v182→183: + firefoxDebugEnabled (on), firefoxDebugPath ("") — Firefox debugging on
                    // vscode-firefox-debug. Additive: absent is the default.
                    Map.entry(182, (Migration) ConfigMigrations::identity),
                    // v183→184: + elixirLspEnabled (on), elixirLspCommand ("") — ElixirLS as Elixir's language
                    // server; + elixirDebugEnabled (on), elixirDebugPath ("") — Elixir debugging on ElixirLS's debug
                    // adapter. Additive: absent is the default.
                    Map.entry(183, (Migration) ConfigMigrations::identity),
                    // v184→185: + jkitPath ("" — the jkit program Editora drives, found on PATH). Additive.
                    Map.entry(184, (Migration) ConfigMigrations::identity),
                    // v185→186: + powershellLspEnabled (on), powershellLspCommand ("") — PowerShell Editor Services as
                    // PowerShell's language server; + powershellDebugEnabled (on), powershellDebugPath ("") —
                    // PowerShell
                    // debugging on it. Additive: absent is the default.
                    Map.entry(185, (Migration) ConfigMigrations::identity),
                    // v186→187: + reviewsInProject (off) — review threads in the repository's .editora/reviews.json
                    // instead of the config folder. Additive: absent is the default.
                    Map.entry(186, (Migration) ConfigMigrations::identity),
                    // v187→188: + mcpEditsNeedApproval (off) — an MCP agent's edit_buffer shown as a proposal to
                    // accept or reject. Additive: absent is the default.
                    Map.entry(187, (Migration) ConfigMigrations::identity),
                    // v188→189: + claudeIdeTrial (off) — Claude Code's IDE connection, experimental. Additive.
                    Map.entry(188, (Migration) ConfigMigrations::identity),
                    // v189→190: + keymapChosen (off: the Welcome page offers the five keymaps on first run). An
                    // existing install has used its keymap all along, so a file without the key gets it on. Safe
                    // to repeat: a stored value is kept. + javaSourcesOffered (off: a Java project's first healthy
                    // import offers library sources once, existing installs too). Additive.
                    Map.entry(189, (Migration) ConfigMigrations::keymapChosenForExistingInstalls),
                    // v190→191: mcpEditsNeedApproval on for existing installs too (HN dry run: an agent's edits applied
                    // unasked by default). + mcpCommandsNeedApproval (on) and mcpAllowedCommands (empty): each command
                    // an agent runs is asked about first. Safe to repeat.
                    Map.entry(190, (Migration) ConfigMigrations::mcpEditApprovalForExistingInstalls),
                    // v191→192: + updateCheckAsked (off: a fresh install's Welcome page asks before anything goes to
                    // GitHub). An existing install has checked all along, so a file without the key gets it on. Safe
                    // to repeat: a stored value is kept.
                    Map.entry(191, (Migration) ConfigMigrations::updateCheckAskedForExistingInstalls),
                    // v192→193: + agentEditoraTools (on) — the AI Agent panel's agent gets Editora's MCP tools while
                    // the MCP server is on. Additive: absent is the default.
                    Map.entry(192, (Migration) ConfigMigrations::identity),
                    // v193→194: + vimMode (off) — Vim's modal editing over the active keymap; + vimCtrlKeys (empty)
                    // — who gets each Control chord Vim knows, where the user changed it. A hand-written
                    // "keymap": "vim" (an unknown keymap until now) becomes Vim mode over VS Code. Safe to repeat.
                    Map.entry(193, (Migration) ConfigMigrations::vimKeymapToVimMode),
                    // v194→195: + lspInlineCompletion (on) — a language server's ghost-text suggestions, where one
                    // offers them. Additive: absent is the default.
                    Map.entry(194, (Migration) ConfigMigrations::identity),
                    // v195→196: + gitlabSupport (off: an alpha) and glabPath (blank) — the GitLab integration
                    // through glab. Additive: absent is the default.
                    Map.entry(195, (Migration) ConfigMigrations::identity),
                    // v196→197: + lspFormatOnSave (off) and lspFormatOnSaveOff (empty) — format on save with the
                    // language server for every language without a setting of its own. Additive: absent is the default.
                    Map.entry(196, (Migration) ConfigMigrations::identity),
                    // v197→198: + emmet (on) — Tab expands an Emmet abbreviation in HTML. Additive: absent is the
                    // default.
                    Map.entry(197, (Migration) ConfigMigrations::identity),
                    // v198→199: + coverage (on) — code coverage from the project's reports in the gutter and the
                    // status bar. Additive: absent is the default.
                    Map.entry(198, (Migration) ConfigMigrations::identity),
                    // v199→200: + notebookPreview (on) — a Jupyter notebook's cells and outputs in the 3-mode
                    // preview. Additive: absent is the default.
                    Map.entry(199, (Migration) ConfigMigrations::identity),
                    // v200→201: + collabName, collabKey, collabPort, collabBindAddress, collabInviteAddress,
                    // collabFlagMillis, collabWashMillis — live collaboration's settings. Additive: absent is the
                    // default (the author name, the first key, any port, every interface, the automatic address, 3 s
                    // and 2.5 s).
                    Map.entry(200, (Migration) ConfigMigrations::identity),
                    // v201→202: + agentProvider, agentEndpoint, agentModel, agentCostCapUsd — the Editora Agent's
                    // own settings (its key lives in the vault). Additive: absent is the default (DeepSeek, its
                    // endpoint and default model, a $0.50 cap per chat).
                    Map.entry(201, (Migration) ConfigMigrations::identity),
                    // v202→203: + springBootLspCommand ("" = not installed) and springBootLspEnabled (on) — the
                    // Spring Boot language server for application.properties/.yml. Additive: absent is the default.
                    Map.entry(202, (Migration) ConfigMigrations::identity),
                    // v203→204: + pluginDecorationsOff ([]) — the plugins whose decorations (plugin API level 2) the
                    // user switched off in Settings → Plugins. Additive: absent = every plugin's decorations shown.
                    Map.entry(203, (Migration) ConfigMigrations::identity),
                    // v204→205: + agentNotify (on) — a desktop notification when another window's AI Agent needs
                    // you or finishes. Additive: absent is the default.
                    Map.entry(204, (Migration) ConfigMigrations::identity),
                    // v205→206: + claudeCliAgentCommand ("" = find claude) — the program of the Claude Code CLI agent,
                    // a new AI Agent client. Additive: absent is the default.
                    Map.entry(205, (Migration) ConfigMigrations::identity),
                    // v206→207: + aiModelClaudeCli ("" = the CLI's default) — AI Actions' model when their provider
                    // is the Claude Code CLI (aiProvider "claude_cli"). Additive: absent is the default.
                    Map.entry(206, (Migration) ConfigMigrations::identity),
                    // v207→208: + springInitializrUrl ("" = start.spring.io) — the Spring Initializr New Spring Boot
                    // Project uses, such as a company's own. Additive: absent is the default.
                    Map.entry(207, (Migration) ConfigMigrations::identity),
                    // v208→209: + startWith ("ide") — which window a launch opens: the IDE, the ADE or both
                    // (docs/ade-launch.md). Additive: absent is the default, the IDE, as every launch was before.
                    Map.entry(208, (Migration) ConfigMigrations::identity),
                    // v209→210: + agentAllowRules ({}) — the AI agent's requests answered "Always allow in this
                    // project", by project folder (docs/subsystems/ai.md). Additive: absent is none kept.
                    Map.entry(209, (Migration) ConfigMigrations::identity),
                    // v210→211: + typescriptMaxMemory (0 = Node's default) — tsserver's heap limit in MiB, raised for
                    // a project too large for Node's 4 GB (docs/ade-lsp-memory-2026-12.md). Additive: absent is the
                    // default, as every start was before.
                    Map.entry(210, (Migration) ConfigMigrations::identity),
                    // v211→212: + adeSidebarSort ("project"), adeAutoAdvance (true), adeNotifyNeedsYou /
                    // adeNotifyDone / adeNotifyFailed ("notViewing") — the ADE sidebar's grouping, auto-advance and
                    // notifications (docs/ade-sessions.md). Additive: absent is the default.
                    Map.entry(211, (Migration) ConfigMigrations::identity),
                    // v212→213: + adeStartModes / adeStartModels ({}) — the mode and model a new ADE session starts
                    // in, per agent — and adeKnownModes / adeKnownModels ({}) — what each agent last offered, for the
                    // New session dialog (docs/ade-sessions.md, "Mode and model"). Additive: absent is the agent's
                    // own default, as every session started before.
                    Map.entry(212, (Migration) ConfigMigrations::identity),
                    // v213→214: + agentPreferEditoraTools (on) — with Editora's tools offered, the Claude Code CLI
                    // agent is asked to prefer them where they fit (docs/subsystems/ai.md). Additive: absent is the
                    // default, on.
                    Map.entry(213, (Migration) ConfigMigrations::identity),
                    // v214→215: + adeBrowserProgram ("" = the first Chrome, Edge, Chromium, Brave or Vivaldi found) —
                    // the program of the ADE's browser (docs/ade-browser.md). Additive: absent is the default.
                    Map.entry(214, (Migration) ConfigMigrations::identity),
                    // v215→216: + adeKeepAwake (on) — the ADE keeps the computer awake while a session works, as it
                    // always did; off lets it sleep (ADE UI/UX review 2026-12-11, W4). Additive: absent is the default.
                    Map.entry(215, (Migration) ConfigMigrations::identity),
                    // v216→217: + adeAutofixPerHour (3), adeAutofixStopAfter (3), adeAutofixConflicts (on),
                    // adeAutofixComments ("writeAccess"), adeAutofixIgnoredChecks (""), adeAutofixNewPrs (off),
                    // adeNotifyAutofix ("notViewing"), adeNotifyAutofixStarted ("off") — Auto-fix's settings
                    // (docs/ade-autofix.md, AF4). Additive: absent is the default, which is what Auto-fix did before.
                    Map.entry(216, (Migration) ConfigMigrations::identity),
                    // v217→218: + adeEnterDuringTurn ("queue") — what Enter does in a Claude Code session of the ADE
                    // while a turn runs: queue the prompt, or send it into the turn (G4). Additive: absent is the
                    // default.
                    Map.entry(217, (Migration) ConfigMigrations::identity),
                    // v218→219: + adeBranchPrefix ("agent/") and adeArchiveOnMerge (on) — the branch prefix of a new
                    // ADE session's worktree, and whether a session is archived when its pull request merges, as it
                    // always was (ADE vs Claude Code Desktop, G14). Additive: absent is the default.
                    Map.entry(218, (Migration) ConfigMigrations::identity),
                    // v219→220: + adeAlwaysExpandWork (off) — a finished turn's work folds to its one line in the ADE
                    // transcript; on, every turn's work shows open (ADE redesign P2, D1). Additive: absent is the
                    // default.
                    Map.entry(219, (Migration) ConfigMigrations::identity),
                    // v220→221: + adeReduceMotion (off) — the ADE's pulse, flashes and fades; off, they follow the
                    // system's reduced-motion setting (ADE redesign P11). Additive: absent is the default.
                    Map.entry(220, (Migration) ConfigMigrations::identity),
                    // v221→222: + adeDensity ("comfortable") and adeReadingWidth ("normal") — the ADE window's
                    // spacing and its transcript's reading column (ADE redesign P12). Additive: absent is the default,
                    // which is how the window looked before.
                    Map.entry(221, (Migration) ConfigMigrations::identity),
                    // v222→223: + adeTrayIcon (on), adeCloseToTray (off) and adeStartInTray (on) — the ADE's icon in
                    // the system tray, whether closing its window hides it there, and whether a start at login comes up
                    // behind it (docs/ade-tray.md). Additive: absent is the default.
                    Map.entry(222, (Migration) ConfigMigrations::identity),
                    // v223→224: + syncMacros (off) — settings sync carries the named keyboard macros. Additive: absent
                    // is
                    // off, so a computer that already syncs does not start sending recorded text by itself.
                    Map.entry(223, (Migration) ConfigMigrations::identity),
                    // v224→225: + savedUndoHistory (off) — undo works again when a saved file is reopened. Additive:
                    // absent is off, so nobody starts keeping deleted text on disk unasked.
                    Map.entry(224, (Migration) ConfigMigrations::identity)),
            // Keys that first appear in a settings file of the given version. Each one sits just after a
            // step that is not safe to repeat (v49→50 TODO keywords, v77→78 AI key split, v80→81 keybinding
            // split, v88→89 Projects on, v100→101 Recent in the toolbar), so a current-shape file without
            // a schemaVersion resumes after those steps instead of replaying all of them from v1.
            Map.of(
                    "autoRenameTag", 51,
                    "aiApiKeyOpenai", 78,
                    "keybindingsMac", 81,
                    "bracketColors", 90,
                    "astroLspEnabled", 102,
                    "mavenJdkHome", 103,
                    "aiApiKeyLmstudio", 104,
                    "aiEndpointOpenai", 127,
                    "keyBindings", 171)),
    // v1 → v2 added the editor-group layout + OpenFile.group. Both default to the old single-group
    // behaviour, so the step is identity.
    // v1→v2 editor-group layout, v2→v3 RunConfiguration type/target, v3→v4 selectedRunConfig — all additive
    // with defaults reproducing the previous behaviour, so every step is identity.
    WORKSPACE(
            WorkspaceState.SCHEMA_VERSION,
            1,
            Map.ofEntries(
                    Map.entry(1, ConfigMigrations::identity),
                    Map.entry(2, ConfigMigrations::identity),
                    Map.entry(3, ConfigMigrations::identity),
                    Map.entry(4, ConfigMigrations::identity), // v4→5: + manualFoldRegions (additive)
                    Map.entry(5, ConfigMigrations::identity), // v5→6: + toolWindowSizes (additive)
                    // v6→7: RunConfiguration lost `kind` ("run"/"debug"). A removal, but still identity: the
                    // field is unknown on load and dropped on the next write, and a v6 reader copes with a
                    // v7 file for the same reason (a missing `kind` defaulted to "run" there anyway).
                    Map.entry(6, ConfigMigrations::identity),
                    // v7→8: a side can now hold two tool windows, so the open set became a per-side list.
                    Map.entry(7, ConfigMigrations::seedOpenToolWindows),
                    // v8→9: + floatingToolWindows / floatingToolWindowBounds (additive)
                    Map.entry(8, ConfigMigrations::identity),
                    // v9→10: + toolWindowPresentationModes (additive; missing means docked)
                    Map.entry(9, ConfigMigrations::identity),
                    // v10→v11: + projectMapFlow (additive; right-to-left is the default canvas layout)
                    Map.entry(10, ConfigMigrations::identity),
                    Map.entry(11, ConfigMigrations::identity), // v11→12: + RunConfiguration.jdkHome
                    // v12→13: + projectViewMode / projectMapKeepZoom / projectMapFocusNewColumn (additive;
                    // missing means Tree with both options on, which is what every window did before). A
                    // stored projectMapFlow is left as it is: only a file without one gets the new default.
                    Map.entry(12, ConfigMigrations::identity),
                    Map.entry(13, ConfigMigrations::identity), // v13→14: + collapsedBranchSections (additive)
                    // v14→15: + markdownPreviewLayouts (additive; missing means 100% zoom, divider in the middle)
                    Map.entry(14, ConfigMigrations::identity),
                    // v15→16: + fileEncodings (additive; missing means every file's encoding is detected)
                    Map.entry(15, ConfigMigrations::identity),
                    // v16→17: + RunConfiguration.interpreter / interpreterOptions (additive; blank means the
                    // script's shebang decides)
                    Map.entry(16, ConfigMigrations::identity),
                    // v17→18: + pythonInterpreter (additive; blank means the interpreter is detected)
                    Map.entry(17, ConfigMigrations::identity),
                    // v18→19: + debugExceptionFilters (additive; absent means each adapter's defaults)
                    Map.entry(18, ConfigMigrations::identity),
                    // v19→20: + debugBreakpointsMuted (additive; absent means not muted)
                    Map.entry(19, ConfigMigrations::identity),
                    // v20→21: + a run configuration's runInTerminal (additive; absent means the Run console)
                    Map.entry(20, ConfigMigrations::identity),
                    // v21→22: + deployments and a run configuration's deployment (additive; absent means every
                    // configuration runs on this machine)
                    Map.entry(21, ConfigMigrations::identity),
                    // v22→23: + buildCustomHistory (additive; absent means an empty "Run custom…" prompt)
                    Map.entry(22, ConfigMigrations::identity),
                    // v23→24: + projectMapWindowBounds (additive; absent means a large window centred on the
                    // editor). projectViewMode keeps its values: "MAP" now reopens the Map's own window.
                    Map.entry(23, ConfigMigrations::identity),
                    // v24→25: + projectMapHideUnmatched (additive; absent means off, so rows keep fading)
                    Map.entry(24, ConfigMigrations::identity),
                    // v25→26: a stored right-to-left projectMapFlow (the old default) becomes left-to-right
                    Map.entry(25, ConfigMigrations::resetRightToLeftMapFlow),
                    // v26→27: + projectMapWindowMaximized, projectMapSingleClickOpens, projectMapCompactChains,
                    // projectMapFollowActiveFile (additive; absent means a normal window, single-click opens,
                    // compacted folder chains, no following of the active file)
                    Map.entry(26, ConfigMigrations::identity),
                    // v27→28: + projectMapState, projectMapCompactRows, projectMapHideIgnored, projectMapOverviewSeen
                    // (additive; absent means a Map that starts afresh, normal rows, ignored entries dimmed, and
                    // the Overview card not yet shown)
                    Map.entry(27, ConfigMigrations::identity),
                    // v28→29: + projectMapWorkingSets, projectMapShowRecentChanges, projectMapState's card `pinned`
                    // (additive; absent means no named views, no recent-changes tint, unpinned cards)
                    Map.entry(28, ConfigMigrations::identity),
                    // v29→30: + debugAttachTargets (additive; absent means no earlier attach)
                    Map.entry(29, ConfigMigrations::identity),
                    // v30→31: + a projectMapState card's caretLine, caretColumn, topLine and answers (additive;
                    // absent means a card at its top with no answers)
                    Map.entry(30, ConfigMigrations::identity),
                    // v31→32: + runCompounds (additive; absent means none)
                    Map.entry(31, ConfigMigrations::identity),
                    // v32→33: + debugPausedWatches, debugEvaluateHistory (additive; absent means every watch is
                    // evaluated and an empty evaluate history)
                    Map.entry(32, ConfigMigrations::identity),
                    // v33→34: + projectMapShowDependencies (additive; absent means off)
                    Map.entry(33, ConfigMigrations::identity),
                    // v34→35: + projectMapIgnoreDebugger (additive; absent means the Map follows the debugger)
                    Map.entry(34, ConfigMigrations::identity),
                    // v35→36: + debugBrowserUrls (additive; absent means no page debugged before)
                    Map.entry(35, ConfigMigrations::identity),
                    // v36→37: + logViews (additive; absent means every file opens as its name decides, unfiltered)
                    Map.entry(36, ConfigMigrations::identity),
                    // v37→38: + toolWindowPixelSizes (additive; absent means each window reopens at its
                    // remembered fraction, as before)
                    Map.entry(37, ConfigMigrations::identity),
                    // v38→39: + debugExceptionConditions (additive; absent means no exception filter conditions)
                    Map.entry(38, ConfigMigrations::identity),
                    // v39→40: + projectMapNoPushAside (additive; absent means the Map's cards push aside)
                    Map.entry(39, ConfigMigrations::identity),
                    // v40→41: + projectMapNoCallerCards (additive; absent means a stop opens its callers' cards too)
                    Map.entry(40, ConfigMigrations::identity),
                    // v41→42: + projectMapCardLimit (additive; absent or 0 means the default of eight cards)
                    Map.entry(41, ConfigMigrations::identity),
                    // v42→43: + card groups (a card's group, the groups' colours, a working set's colour; additive)
                    Map.entry(42, ConfigMigrations::identity),
                    // v43→44: + agentLayout (additive; absent means the agent layout is off)
                    Map.entry(43, ConfigMigrations::identity),
                    // v44→45: + a run configuration's noLiveData and springBootRunConfigMade (additive; absent
                    // means live data on, and no Spring Boot configuration made yet)
                    Map.entry(44, ConfigMigrations::identity))),
    // v1 → v2: Bookmark gained `mnemonic` (additive; absent ⇒ none). The bump is what makes an older build
    // set the file aside rather than rewrite it without the field.
    BOOKMARKS(BookmarkStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::identity)),
    // v1 → v2: Breakpoint gained `hitCondition` (additive; absent ⇒ every hit).
    // v2 → v3: Breakpoint gained `temporary` (additive; absent ⇒ stays after a hit).
    // v3 → v4: + memberBreakpoints, the method breakpoints and field watchpoints per project (additive; absent ⇒
    // none).
    // v4 → v5: + pins, the values pinned to lines per project and file (additive; absent ⇒ none).
    // v5 → v6: Breakpoint gained `lambdas` and `lambdasOnly`, the lambdas of its line it stops in (additive; absent ⇒
    // it stops on the line only).
    BREAKPOINTS(
            BreakpointStore.SCHEMA_VERSION,
            1,
            Map.ofEntries(
                    Map.entry(1, ConfigMigrations::identity),
                    Map.entry(2, ConfigMigrations::identity),
                    Map.entry(3, ConfigMigrations::identity),
                    Map.entry(4, ConfigMigrations::identity),
                    Map.entry(5, ConfigMigrations::identity),
                    // v6 → v7: + Breakpoint.recording (Debug History records the stop and the program goes on).
                    // Additive: absent is a breakpoint that stops.
                    Map.entry(6, ConfigMigrations::identity),
                    // v7 → v8: + Breakpoint.id and Breakpoint.triggeredBy (a breakpoint that waits for another to be
                    // hit). Additive: absent is a breakpoint no other waits for, that waits for none.
                    Map.entry(7, ConfigMigrations::identity),
                    // v8 → v9: + Breakpoint.group and MemberBreakpoint.group (breakpoints turned on and off as one).
                    // Additive: absent is a breakpoint in no group.
                    Map.entry(8, ConfigMigrations::identity),
                    // v9 → v10: + Breakpoint.filters (a thread, a caller, a marked object where its hits count).
                    // Additive: absent is a breakpoint with no filters.
                    Map.entry(9, ConfigMigrations::identity),
                    // v10 → v11: + exceptionBreakpoints, the exception breakpoints per project. Additive: absent is
                    // none.
                    Map.entry(10, ConfigMigrations::identity),
                    // v11 → v12: + Breakpoint.columns, the inline positions of its line it stops at. Additive:
                    // absent is a breakpoint with none.
                    Map.entry(11, ConfigMigrations::identity))),
    // v1 → v2 added openProjectIds (the multi-window open-set), seeded from the old activeProjectId.
    PROJECTS(ProjectManager.Index.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::seedOpenProjectIds)),
    /** Legacy {@code recent-files.json} was a bare JSON array (v0); v1 wraps it in an object. */
    RECENT(RecentFiles.SCHEMA_VERSION, 1, Map.of(0, ConfigMigrations::wrapRecentFilesArray)),
    // v1 → v2: TextAnchor gained a `length` component — additive (missing ⇒ 0, handled by the relocator).
    NOTES(NoteStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::identity)),
    /** Local code-review threads, per repository. */
    // v1 → v2: + viewed, the files marked viewed in review tabs (additive; absent is none viewed).
    // v2 → v3: + prDrafts, pull request line comments drafted and not sent (additive; absent is none).
    REVIEWS(ReviewStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::identity, 2, ConfigMigrations::identity)),
    // v1 → v2: + exec, what the user allowed and configured for running commands on each host (additive;
    // absent means nothing is allowed anywhere, which is what every connection meant before).
    CONNECTIONS(ConnectionStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::identity)),
    // v1 → v2: + consent, the fingerprint of what each enabled plugin was allowed to do; v1's enabled ids
    // carry "*" (adopt what is installed at the next launch), so nobody's plugins switch off on the upgrade.
    PLUGINS(PluginStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::pluginConsentAdopt)),
    // v1 → v2 added the per-revision label (additive; absent rows default to "").
    // v2 → v3 added charset/bom/lineEnding on pre-delete revisions (additive; absent ⇒ unknown, restore as before).
    // v3 → v4 added acknowledgedLimits, the retention limits the user last agreed to (additive; absent ⇒ the
    // first session adopts the configured limits, as every session did before).
    HISTORY(
            HistoryStore.SCHEMA_VERSION,
            1,
            Map.of(1, ConfigMigrations::identity, 2, ConfigMigrations::identity, 3, ConfigMigrations::identity)),
    SEARCH_HISTORY(SearchHistory.SCHEMA_VERSION, 1, Map.of()),
    // v1 → v2 backfilled agentId ("claude") on every session predating multi-agent support.
    AGENT_SESSIONS(AgentSessionHistory.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::addDefaultAgentIdToSessions)),
    // v1 → v2: every macro gets a stored `id` (the id its key binding already uses), the auto-saved
    // "unnamed macro" entry is identified by `lastId` instead of by its translated name, and Enter/Tab
    // recorded as text become key steps.
    MACROS(MacroStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::macrosGainIds)),
    ABBREVIATIONS(AbbrevStore.SCHEMA_VERSION, 1, Map.of()),
    /** Trusted workspace roots. Failing open to defaults (= nothing trusted) is the safe direction here. */
    // v1 → v2: + worktreeSetups, the worktree setup files approved per project (additive; absent ⇒ none approved, so
    // each is asked about before it runs).
    TRUST(TrustStore.SCHEMA_VERSION, 1, Map.of(1, ConfigMigrations::identity)),
    /** Live collaboration: guest SSH keys let in. Failing open to defaults (= none known, none remembered) is safe. */
    COLLAB_KEYS(CollabKeyStore.SCHEMA_VERSION, 1, Map.of()),
    /** The ADE window's size, place and layout ({@code ade-state.json}, docs/ade-launch.md). Defaults are safe. */
    // v1 → v2: + statusBarVisible (additive; absent ⇒ shown, as the status bar always was).
    // v2 → v3: + split, splitDivider, splitChats, splitFocus (additive; absent ⇒ one chat, as before the split view).
    // v3 → v4: + collapsedGroups, allProjectsOpen (additive; absent ⇒ every heading open but All projects).
    // v4 → v5: + hideDoneSessions (additive; absent ⇒ done sessions listed, G11).
    // v5 → v6: + sessionPanes, each session's side pane (additive; absent ⇒ the kept chat gets the window's pane, P7).
    // v6 → v7: + railOrder, railHidden, railVisible, panesLeft (additive; absent ⇒ the default rail on the right).
    ADE_STATE(
            AdeWindowState.SCHEMA_VERSION,
            1,
            Map.of(
                    1, ConfigMigrations::identity,
                    2, ConfigMigrations::identity,
                    3, ConfigMigrations::identity,
                    4, ConfigMigrations::identity,
                    5, ConfigMigrations::identity,
                    6, ConfigMigrations::identity)),
    /** One file per {@code .http} file: its chosen environment and last responses (HTTP Client). */
    // v1 → v2: each response gained protocol, charset and `sent` (how the request went out, for Copy as cURL),
    // and the file gained clearedAt — all additive (absent ⇒ unknown / never cleared).
    // v2 → v3: + landedAt, urlTemplate, fingerprint per response (additive).
    // v3 → v4: + tests, what each response's @assert checks and handlers found (additive; absent ⇒ none ran).
    // v4 → v5: + environment, the one each response was sent in (additive; absent ⇒ unknown).
    HTTP_HISTORY(
            HttpResponseHistory.SCHEMA_VERSION,
            1,
            Map.of(
                    1,
                    ConfigMigrations::identity,
                    2,
                    ConfigMigrations::identity,
                    3,
                    ConfigMigrations::identity,
                    4,
                    ConfigMigrations::identity));

    private final int currentVersion;
    private final int assumedLegacyVersion;
    private final Map<Integer, Migration> steps;
    /** Top-level key → the first schema version whose files contain it (see {@link #versionWithoutMarker}). */
    private final Map<String, Integer> versionEvidence;

    ConfigSchema(int currentVersion, int assumedLegacyVersion, Map<Integer, Migration> steps) {
        this(currentVersion, assumedLegacyVersion, steps, Map.of());
    }

    ConfigSchema(
            int currentVersion,
            int assumedLegacyVersion,
            Map<Integer, Migration> steps,
            Map<String, Integer> versionEvidence) {
        this.currentVersion = currentVersion;
        this.assumedLegacyVersion = assumedLegacyVersion;
        this.steps = steps;
        this.versionEvidence = versionEvidence;
    }

    public int currentVersion() {
        return currentVersion;
    }

    public int assumedLegacyVersion() {
        return assumedLegacyVersion;
    }

    /**
     * The version to assume for {@code tree} when it carries no {@code schemaVersion}: the newest version one
     * of its keys proves it has reached, else {@link #assumedLegacyVersion()}.
     *
     * <p>A file loses its marker through a hand edit, not through age, so it is usually in the current shape.
     * Replaying every migration from the baseline over such a file undid the user's choices: it turned
     * Projects back on, re-added removed TODO keywords and toolbar items, and on macOS replaced the Cmd
     * key-binding overrides. A key can only be in the file if a build that knew it wrote the file, so it is
     * safe evidence that the steps before it have already run. Never more than the current version.
     */
    public int versionWithoutMarker(JsonNode tree) {
        int version = assumedLegacyVersion;
        if (tree != null && tree.isObject()) {
            for (Map.Entry<String, Integer> evidence : versionEvidence.entrySet()) {
                if (tree.has(evidence.getKey())) {
                    version = Math.max(version, evidence.getValue());
                }
            }
        }
        return Math.min(version, currentVersion);
    }

    /**
     * Whether a file of this kind that is not valid UTF-8 gets a {@code .corrupt.bak} copy of its original
     * bytes when it is loaded with replacements. Not the Local History index: a backup beside it stops
     * revision bodies from being collected for as long as it exists, and the index that was read still lists
     * every revision (only a path can hold a replaced character).
     */
    public boolean keepsCopyOfUndecodableFile() {
        return this != HISTORY;
    }

    /**
     * Top-level keys the app rewrites by itself, without the user changing anything: update-check bookkeeping
     * in the preferences, the open-window set in the projects index. A file that differs from the defaults
     * only in these still counts as untouched (see {@link ConfigMigrations#restoreSetAsideCopy}).
     */
    public Set<String> selfMaintainedKeys() {
        return switch (this) {
            case SETTINGS ->
                Set.of(
                        "lastUpdateCheckEpoch",
                        "dismissedUpdateVersion",
                        "latestReleaseVersion",
                        "latestReleaseUrl",
                        "lastUpdateCheckOkEpoch",
                        // First-run state, not preferences: v189→190 turns keymapChosen on for every older file, so
                        // an older build's defaults would otherwise never read as defaults again (StoreIntegrityTest)
                        "keymapChosen",
                        "javaSourcesOffered",
                        "updateCheckAsked");
            case PROJECTS -> Set.of("activeProjectId", "openProjectIds");
            default -> Set.of();
        };
    }

    /** The step that upgrades {@code fromVersion → fromVersion+1}, or {@code null} if none is registered. */
    public @Nullable Migration step(int fromVersion) {
        return steps.get(fromVersion);
    }
}
