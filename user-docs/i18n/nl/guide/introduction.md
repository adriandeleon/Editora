---
title: Inleiding
description: "Wat Editora is en hoe de documentatie is opgebouwd."
source: 58cd23009fde
---

**Editora** is een snelle, toetsenbordgestuurde teksteditor voor programmeurs die op elk platform draait.
Elke actie is een geregistreerde opdracht, bereikbaar via het sneltoetsenschema van je keuze
(Emacs, CUA, Sublime Text, VS Code of IntelliJ IDEA) of via een opdrachtpalet met fuzzy zoeken.
Het is gratis en open source onder de MIT-licentie.

Het draait op macOS, Windows en Linux, brengt in de native
installatieprogramma's een eigen Java-runtime mee en houdt alles lokaal: geen accounts, geen telemetrie, geen
analyseverzoeken.

Editora wordt geschreven met Claude Code, binnen vangrails die de build afdwingt (null-controles
als buildfout, architectuurregels als tests, een regressietest voor elke fix): de
[README](https://github.com/adriandeleon/Editora#how-its-built) vertelt hoe, met de cijfers.

![Het Editora-venster: de menubalk en werkbalk, twee Java-tabbladen met ChordFormat.java in de editor, rechts het paneel Structuur met de velden en methoden van de klasse, onderaan de balk met toolvensters, en de statusbalk met de branch, cursorpositie, taal, inspringing en codering](/screenshots/docs/main-window.png "Het hoofdvenster: de editor in het midden, toolvensters aan de zijkanten en onderaan, de statusbalk daaronder.")

## Begin hier

- **[Aan de slag](/docs/getting-started)**: installeer Editora en leer de
  handvol toetsen waardoor het snel aanvoelt.
- **[Configuratie](/docs/configuration)**: de configuratiemap, `settings.json`,
  en hoe voorkeuren en sessiestatus worden opgeslagen.
- **[Sneltoetsenschema's en sneltoetsen](/docs/keymaps)**: wissel van sneltoetsenschema of wijs alles opnieuw toe.

## Per onderwerp

Deze volgen de groepen in de zijbalk.

Aan de slag:

- **[Aan de slag](/docs/getting-started)**, **[Sneltoetsenschema's
en sneltoetsen](/docs/keymaps)** en **[Configuratie](/docs/configuration)**,
  hierboven genoemd onder *Begin hier*.

Bewerken:

- **[Bewerken](/docs/editing)**: meerdere cursors, automatisch inspringen, haakjes,
  commentaar en de kleine tekstbewerkingen.
- **[Fragmenten en sjablonen](/docs/snippets-templates)**: standaardtekst uitvouwen en
  nieuwe bestanden opzetten.
- **[Markdown, Mermaid en voorbeeld](/docs/markdown)**: het live voorbeeld, de
  opmaakbalk, Mermaid en export naar PDF.
- **[EditorConfig](/docs/editorconfig)**: respecteer de `.editorconfig` van een project.
- **[Toetsenbordmacro's](/docs/macros)**: bewerkingen opnemen en opnieuw afspelen.
- **[Geschiedenis ongedaan maken](/docs/undo-history)**: spring terug naar elk recent controlepunt,
  en haal niet-opgeslagen bewerkingen terug na een crash.
- **[Diagrammen als code](/docs/diagrams)**: voorbeeld en export van DOT en PlantUML.
- **[Slimme bestandsvoorbeelden](/docs/previews)**: bomen voor JSON/YAML/TOML/XML, OpenAPI-documentatie
  en gedecodeerde configuratiebestanden.

Code-intelligentie:

- **[Kleuring, aanvullen en spelling](/docs/languages)**: grammatica's, ondersteunde
  talen en automatisch aanvullen.
- **[Taalservers (LSP)](/docs/lsp)**: definities, verwijzingen, diagnostiek
  en aanvullen.

Navigatie:

- **[Navigatie en zoeken](/docs/navigation)**: sprongkiezers, zoeken en
  zoeken in het hele project.
- **[Codenavigatie](/docs/code-navigation)**: ga naar symbool, definitie bekijken,
  vastgezette scroll en verwante bestanden.

Uitvoeren en debuggen:

- **[Programma's uitvoeren](/docs/run-debug)**: voer bestanden, de main-klasse van een project
  en opgeslagen uitvoerconfiguraties uit, lokaal, op een externe host of in een container.
- **[Debugging](/docs/debugging)**: breakpoints, stappen, waarden, watches en
  threads in elke taal met een debugadapter, van Java, Python en
  JavaScript tot Go, Rust, C en C++, C#, Ruby, PHP, Dart, Lua, Elixir, Bash
  en PowerShell.
- **[Buildtools](/docs/build-tools)**: Maven, npm, Cargo, Go en Gradle.
- **[HTTP-client](/docs/http-client)**: verstuur verzoeken vanuit `.http`-bestanden.
- **[Deployments](/docs/deployments)**: houd een project hier en voer het uit of debug het
  op een SSH-host.

Talen:

- Wat eigen is aan één taal (de taalserver, hoe die draait, hoe die
  debugt, de testframeworks) staat op een eigen pagina, zoals [Java](/docs/java),
  [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) en
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: tags bewerken, links, markupcontroles, de HTML-taalserver
  en een live voorbeeld in je browser.
- **[CSS & JSON](/docs/html-css-json)**: de taalservers voor CSS en JSON.
- **[Typst](/docs/typst)**: een live voorbeeld en export voor `.typ`-bestanden.

Versiebeheer:

- **[Git](/docs/git)**: de ingebouwde Git-integratie.
- **[Diff en samenvoegen](/docs/diff-merge)**: de diffviewer en de merge-oplosser.
- **[GitHub](/docs/github)**: pull requests, reviews en CI-logs via de
  `gh`-CLI.

Werkruimte:

- **[Projecten, vensters en bestanden](/docs/workspace)**: werkruimten, tabbladen, editorgroepen,
  focusmodi en Lokale geschiedenis.
- **[Projectkaart](/docs/project-map)**: het project als kolommen met mappen,
  bestanden en symbolen, met codekaarten die je naast elkaar kunt openen.
- **[Bladwijzers en notities](/docs/bookmarks-notes)**: regels markeren en code van aantekeningen voorzien.
- **[Externe bestanden (SFTP)](/docs/remote)**: bewerk via SSH, en voer Git, builds,
  taalservers en debuggers uit op de host.
- **[TODO-markering](/docs/todo)**: TODO/FIXME-patronen markeren en opsommen.

Tools:

- **[Terminal](/docs/terminal)**: shells in een toolvenster, in het thema van de editor.
- **[Logviewer voor servers](/docs/log-viewer)**: markering per ernst, volgen en filteren voor `.log`-bestanden.
- **[CSV & TSV](/docs/csv)**: regenboogkolommen en een bewerkbaar raster voor gegevensbestanden.
- **[Afdrukken en PDF-export](/docs/print-pdf)**: druk een bestand, een
  selectie, een voorbeeld of een tabel af of exporteer het, met een afdrukvoorbeeld en pagina-instellingen.
- **[Versleutelde bestanden](/docs/encrypted-files)**: open en bewaar met GnuPG versleutelde
  bestanden als hun tekst, en onderteken en verifieer.

Aanpassen:

- **[Thema's en lettertypen](/docs/themes-fonts)**: weergave en zoom.
- **[Instellingensynchronisatie](/docs/settings-sync)**: dezelfde fragmenten, afkortingen,
  sjablonen, woordenlijst en sneltoetsen op elke computer.
- **[Externe tools](/docs/external-tools)**: voer je eigen CLI-opdrachten uit.

Integraties:

- **[AI-ondersteuning](/docs/ai)**: AI-acties en een ingebouwde codeeragent.
- **[ADE](/docs/ade)** (alfa): een venster om agentsessies naast elkaar te draaien,
  elk in een eigen worktree.
- **[MCP-server](/docs/mcp)**: laat een LLM-agent de editor observeren en besturen.
- **[Plug-ins](/docs/plugins)**: extensies installeren en schrijven.

Help:

- **[Veelgestelde vragen](/docs/faq)**, **[Probleemoplossing](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (het gezondheidsrapport van de tools die Editora gebruikt) en
  **[Opdrachtregel](/docs/cli)**.

Over:

- **[Pauta-conformiteit](/docs/pauta)**: de editie van Pauta, de richtlijnen
  die de familie van apps van Editora volgt, hoe volledig Editora eraan voldoet, en elke regel
  waaraan het niet letterlijk voldoet.

## Deze handleiding in Editora

**Help ▸ Documentatie** (`help.documentation`) opent deze handleiding in je
browser vanuit de kopie die in Editora wordt meegeleverd: dezelfde pagina's als de website,
met hun afbeeldingen, zoekfunctie en de pagina van elke opdracht, voor de versie die je
gebruikt, en zonder netwerkverbinding. De pagina van een opdracht vanuit het
Opdrachtpalet (de helptoets die de voettekst noemt, op de geselecteerde opdracht), de
links *Help voor* in Instellingen en Pauta-conformiteit openen haar ook. Links naar pagina's die
er niet in staan, zoals het nieuws, gaan naar de website. **Help ▸ Online
documentatie** (`help.onlineDocumentation`) opent in plaats daarvan de kopie van de website voor je
versie. Een build zonder kopie, zoals een build uit de broncode
zonder de website ernaast, opent voor beide de website.

## Naslag

- **[Opdrachten](/commands)**: elke opdracht, gegroepeerd per onderwerp.
- **[Sneltoetsen](/keybindings)**: het standaard Emacs-sneltoetsenschema en de vier andere.

Editora wordt in het openbaar gebouwd. De broncode, issues en changelog staan op
[GitHub](https://github.com/adriandeleon/Editora).
