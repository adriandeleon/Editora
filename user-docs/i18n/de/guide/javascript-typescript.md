---
title: "JavaScript & TypeScript"
description: "Der TypeScript-Server, ESLint und Formatierung, Node.js- und Deno-Skripte ausführen, Tests mit Jest, Vitest, Deno und node:test sowie Node.js-, Deno- und Browser-Code debuggen."
source: 4a2036cf0015
---

JavaScript und TypeScript bekommen ihre Code-Intelligenz von `typescript-language-server`, laufen aus der Randspalte unter Node.js (oder Deno), führen Tests mit Jest, Vitest, Deno oder `node --test` aus und debuggen mit js-debug von VS Code, in Node.js oder in einem Browser. Was alle Sprachen gemeinsam haben, steht auf den Seiten [Sprachserver](/docs/lsp), [Ausführen](/docs/run-debug) und [Debuggen](/docs/debugging); diese Seite beschreibt, was für JavaScript und TypeScript besonders ist.

## Sprachserver

JavaScript- und TypeScript-Dateien verwenden **typescript-language-server**, der
den eigenen `tsserver` von TypeScript ausführt. **Installieren…** auf seiner Karte (oder *Installieren: TypeScript-/JavaScript-Sprachunterstützung
(Node.js)*, `install.jsSupport`) installiert
typescript-language-server **5.3.0** und TypeScript **5.9.3** per npm nach
`plugins/lsp/typescript` im Konfigurationsordner von Editora. Nichts wird
global installiert, daher bleibt Ihr eigenes `tsc`, wie es ist. Bleibt der Befehl des Servers
leer, führt Editora diese Kopie aus. Der Server läuft auf demselben Node.js wie
[Ausführen](#running).

**Warum TypeScript 5.9.** TypeScript 6 lässt die installierten `@types`-Pakete
wie `@types/node` weg, solange keine tsconfig sie aufführt. Node.js-Code
zeigt dann falsche Fehler wie *Cannot find name 'process'*, und reines
JavaScript bekommt keine Typen für die APIs von Node. TypeScript 7 ist ein neuer Compiler,
in Go geschrieben, und hat keinen `tsserver`, daher kann typescript-language-server nicht
darauf laufen. TypeScript 5.9 hat keines der beiden Probleme.

**Welches TypeScript läuft**, in dieser Reihenfolge:

1. Das eigene `node_modules/typescript` des Ordners, in einem
   [vertrauenswürdigen Ordner](/docs/trusted-folders).
2. Editoras eigenes TypeScript 5.9.3, wenn es installiert ist, auch für einen Server,
   den Sie selbst installiert haben, oder einen Befehl, den Sie festgelegt haben.
3. Das neben dem Server installierte TypeScript.

Die Zeile **TypeScript** der Karte zeigt das verwendete, etwa *Editoras eigenes,
…*. Solange eine JavaScript- oder TypeScript-Datei aktiv ist, nennt es auch der
LSP-Abschnitt der Statusleiste, zum Beispiel **LSP: TypeScript 5.9.3**.

Ist das einzige gefundene TypeScript 6 oder neuer, warnen die TypeScript-Zeile der Karte und
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
davor: *TypeScript 6.0.3: lässt @types-Pakete weg* oder *TypeScript
7.0.2 hat keinen tsserver*. Gibt es kein TypeScript mit einem `tsserver` (nur ein
TypeScript 7 oder gar keines), startet Editora den Server nicht. Die Statusleiste
sagt das, die Lösung zuerst: *TypeScript 5.9 installieren (Einstellungen → LSP): TypeScript
7.0.2 hat keinen tsserver*. Das Installationsbanner der Datei bietet **Installieren** an, das
Editoras eigenes TypeScript 5.9.3 und typescript-language-server 5.3.0 per npm in dessen eigenen
Ordner legt; Ihr eigenes TypeScript wird nicht geändert. **Jetzt nicht** im Banner
und der Schalter für Installationsangebote funktionieren wie bei einem fehlenden Server. Editora
versucht es nicht jedes Mal neu, wenn Sie einen anderen Tab öffnen.

**Das eigene TypeScript eines Ordners läuft erst, wenn Sie dem Ordner vertrauen.** Viele Projekte
haben ihr eigenes `node_modules/typescript`. Das ist Code aus dem Ordner, daher
verwendet Editora es nur in einem vertrauenswürdigen Ordner, und die Vertrauensabfrage fragt danach
(siehe [die Abfrage](#a-folders-own-typescript-and-the-trust-prompt)). Bis dahin
wird Editoras eigenes TypeScript verwendet, sonst das neben dem Server. Hat das
eigene TypeScript des Ordners eine andere Hauptversion als das laufende, sagt die
Statusleiste das einmal, wenn der Server bereit ist: *Dieser Ordner hat TypeScript
5.4.5, aber Editora führt hier 5.9.3 aus, bis dem Ordner vertraut wird*, da die Ergebnisse
vom eigenen `tsc` des Ordners abweichen können. Ist die eigene Kopie des Ordners die einzige,
wartet der Server, bis Sie *Projekt: Einstellungen dieses Projekts vertrauen*
(`lsp.trustProjectSettings`) ausführen. Ohne Projekt sagt die Statusleiste, dass nur
einem Projekt vertraut werden kann, und verweist auf **Installieren…**. Auf einem entfernten Host
wählt der Server sein TypeScript weiterhin selbst.

**Typdefinitionen werden nicht heruntergeladen.** Sich selbst überlassen, lädt der Server
`@types`-Pakete aus der npm-Registry für die Bibliotheken herunter, die Ihr JavaScript verwendet.
Editora schaltet das ab. Um es einzuschalten, verwenden Sie **Typdefinitionen
automatisch herunterladen** auf der Karte TypeScript / JavaScript unter **Einstellungen → LSP**. Hat
ein Ordner keine Node.js-Typen, schlägt die Statusleiste
`npm install --save-dev @types/node` vor, damit Hover und Vervollständigung die APIs von Node kennen.
Der Hinweis ersetzt die Bereitschaftszeile des Servers und bleibt in der Statusleiste.

**Was er hinzufügt:**

- **Importe organisieren** (`lsp.organizeImports`) sortiert die Importe und entfernt
  unbenutzte. In einer Zeile mit einem Problem bietet das Menü der Code-Aktionen außerdem
  **Fix all**, **Add all missing imports** und **Remove unused** an, und
  Schnellkorrekturen folgen der eigenen Einrückung der Datei.
- **Importe folgen verschobenen Dateien.** Wird eine `.ts`- oder `.js`-Datei im
  Projektbaum verschoben oder umbenannt, werden die Importe aktualisiert, die sie nennen, in offenen und geschlossenen Dateien,
  und gespeichert. Ein umbenannter Ordner tut dasselbe, außer ein Java-Server bedient
  ihn.
- **Details zur Vervollständigung**: Das Dokumentationsfeld neben einer Vervollständigung zeigt
  die Signatur, etwa die Parameter der Methode oder woher ein automatischer Import
  kommt.
- **Inlay-Hinweise** für Parameternamen, Rückgabetypen und Enum-Werte, wenn
  [Inlay-Hinweise](/docs/lsp-navigation#reading-the-code) an sind.
- **Code Lenses**: eine Verweisanzahl an jeder Funktion, wenn Code Lenses
  an sind.
- **Gepaarte JSX-Tags**: In JSX- und TSX-Dateien benennt das Umbenennen von `<div>` sein
  `</div>` beim Tippen mit um, und umgekehrt; Tippen in `<>` benennt auch das
  `</>` des Fragments. Der Server sagt, welche Tags zusammengehören, einen Moment nachdem der
  Cursor in einem Tag-Namen zur Ruhe kommt. **Gepaartes HTML/XML-Tag automatisch umbenennen**
  (Einstellungen → Editor → Bearbeiten) schaltet es aus, wie bei
  [HTML](/docs/html).

Ein `tsserver`, der abstürzt, startet den Server neu, innerhalb der
[Absturzgrenze](/docs/lsp#while-the-server-works), und die Statusleiste sagt, dass er
unerwartet gestoppt hat. JavaScript- und TypeScript-Dateien behalten ihren Server bis zu
**50.000 Zeilen**, auch wenn die Grenze **Language-Server deaktivieren ab** niedriger eingestellt ist.

**Ein Projekt, zu groß für den Speicher des Servers.** `tsserver` läuft in Node.js, das ihm
standardmäßig einen Heap von 4 GB gibt; ein sehr großes Programm (das Repository von VS Code
selbst, 12.000 Dateien in einer `tsconfig.json`) braucht mehr. Geht ihm der Speicher aus, wird
der Server nicht erneut gegen dieselbe Wand gestartet: Die Statusleiste meldet, dass TypeScript
auf *Projekt* nicht genug Speicher hatte (4 GB Heap), die Tabs des Projekts verlieren ihre
Diagnosen, und Editora bietet an, den Speicher zu verdoppeln und den Server neu zu starten, bis
zur Hälfte des Speichers Ihres Rechners. **Einstellungen → LSP → TypeScript → Speicher des
TypeScript-Servers (MB)** legt ihn selbst fest, für jedes Projekt (0 behält die Vorgabe von
Node). Bei einem großen Projekt (2.000 TypeScript- und JavaScript-Dateien oder mehr, ohne
`node_modules`, `dist` und `out`) zählt ein Server mit mehr als dem Standardspeicher zu den
[großen Servern, die sich abwechseln](/docs/lsp#workspace-roots-and-lifetime), im Verhältnis zu
seiner Größe: Mit 8 GB wartet er unter Umständen, bis zuerst ein Java-Server stoppt. Ein
kleineres Projekt füllt diesen Speicher nie, daher startet sein Server sofort.

**Arbeitsbereichswurzeln.** Ohne offenes Projekt ist die Serverwurzel einer Datei der
nächste Ordner mit einer `tsconfig.json` oder `jsconfig.json`, dann einer mit einem
`package.json`, dann das Git-Repository. Ein Monorepo bekommt trotzdem **einen Server**:
Die Wurzel weitet sich auf den äußersten Ordner darüber aus, der die Wurzel eines Workspaces ist, einen
mit einem `package.json`, das `"workspaces"` aufführt, einer `pnpm-workspace.yaml` oder einer
`tsconfig.json` mit `"references"`. Sie weitet sich nie auf Ihren Home-Ordner oder
darüber aus und nie über ein offenes Projekt hinaus. Skripte ohne eines davon über
sich teilen sich einen Server, wo immer sie liegen, statt jeweils einen eigenen zu starten.

![main.ts mit dem Cursor auf checkout und der Hover-Karte des TypeScript-Servers: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, importiert aus ./shelf.ts; die Statusleiste zeigt LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "Der Hover des TypeScript-Servers auf einer importierten Funktion.")

### Das eigene TypeScript eines Ordners und die Vertrauensabfrage

Bringt ein Ordner nichts zum Vertrauen mit außer seinem eigenen TypeScript, fragt die Vertrauensabfrage
nur danach: **Das eigene TypeScript des Ordners *name* ausführen?** Sie sagt, dass
die JavaScript- und TypeScript-Funktionen nach dem Vertrauen diese Kopie statt der von
Editora ausführen und dass ihr Code mit Ihren Rechten läuft. Jede Kopie steht in
einer Zeile, zum Beispiel *TypeScript 5.9.3 in node_modules/typescript, ausgeführt vom
TypeScript-/JavaScript-Server*. Hat der Ordner außerdem eine
`.editora/settings.json` mit Einstellungen, denen vertraut werden muss, ist die Abfrage die übliche
**Die Einstellungen des Ordners *name* verwenden?**, mit den TypeScript-Zeilen in ihrer
Liste.

Der Astro-Server lädt ebenfalls ein TypeScript. Seine Zeile (*… geladen vom Astro-Server*)
erscheint nur, wenn der Ordner eine `astro.config.*` hat oder eine `.astro`-Datei
offen ist. Das Vertrauen wird für den Ordner und die Ordner darin gespeichert;
widerrufen Sie es unter Einstellungen → Erweitert, unter Vertrauenswürdige Ordner.

### ESLint

Das eigene **ESLint** eines Projekts prüft JavaScript- und TypeScript-Dateien (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` und `.cts`), wenn das Projekt eine ESLint-Konfiguration
hat (`eslint.config.*`, eine `.eslintrc*`-Datei oder einen Schlüssel `eslintConfig`
in `package.json`) und ESLint in `node_modules` installiert ist. Es prüft eine
Datei, wenn ihr Tab angezeigt wird, 2 s nachdem Sie aufhören zu tippen, und beim Speichern. Seine
Probleme kommen zu denen des TypeScript-Servers in den Wellenlinien, im Problemzähler und
im Fenster Probleme hinzu, mit **eslint** als Quelle. ESLint läuft aus dem Ordner seiner
Konfiguration, auf dem Node.js des Projekts, und nur aus `node_modules` des Projekts:
Eine globale Kopie oder eine aus dem `PATH` wird nie verwendet.

- **Code-Aktionen** listet die Korrekturen und Vorschläge jedes Problems auf, etwa *Fix
  this no-var problem*, und *Alle automatisch behebbaren ESLint-Probleme beheben*. Sie erscheinen,
  während der TypeScript-Server läuft; die Glühbirne leuchtet nicht in einer Zeile
  mit nur ESLint-Problemen.
- **ESLint: Alle Probleme beheben** (`eslint.fixAll`) wendet jede automatische Korrektur
  auf die aktive Datei an. Die Statusleiste sagt, wie viele Probleme übrig sind. Eine Korrektur
  aus einer Prüfung, die älter als Ihre letzte Änderung ist, wird abgelehnt mit *Die Datei hat sich geändert,
  seit ESLint sie geprüft hat*; versuchen Sie es einen Moment später noch einmal.

ESLint lädt die Konfiguration und die Plug-ins des Projekts, die Code sind, daher
läuft es nur in einem [vertrauenswürdigen Ordner](/docs/trusted-folders). In einem
nicht vertrauenswürdigen sagt die erste JavaScript- oder TypeScript-Datei des Projekts das
einmal pro Fenster, mit **Ordner vertrauen** und **Nicht jetzt**. Ein Projekt mit einer
Konfiguration, aber ohne installiertes ESLint bleibt still; die Zeile **ESLint** in Doctor
sagt *ESLint-Konfiguration gefunden, aber ESLint ist nicht installiert*.

Die Probleme von ESLint werden nur angezeigt, solange **LSP aktivieren (Sprachserver)** an ist.
**ESLint: Alle Probleme beheben**, Korrekturen beim Speichern und Prettier oder Biome funktionieren auch, wenn es
aus ist. Um ESLint anzuhalten, schalten Sie **Mit ESLint prüfen** aus (siehe
[die Einstellungen](#eslint-and-formatting-settings)).

### JavaScript und TypeScript formatieren

**Dokument formatieren** (`lsp.formatDocument`) in einer JavaScript- oder TypeScript-Datei
verwendet die Einstellung **Formatierer**:

- **Automatisch** (der Standard): das **Prettier** des Projekts, wenn das Projekt es
  verwendet (eine Prettier-Konfigurationsdatei, ein Schlüssel `prettier` in `package.json` oder
  Prettier unter seinen Abhängigkeiten) und es installiert hat; sonst sein **Biome**,
  wenn es eine `biome.json` oder `biome.jsonc` hat und Biome installiert ist; sonst der
  TypeScript-Server.
- **Prettier** oder **Biome**: dieses Werkzeug, wenn es im Projekt installiert ist,
  egal, was die Konfiguration sagt.
- **TypeScript-Server**: immer der Server.

Prettier und Biome laufen aus `node_modules` des Projekts auf dem Node.js des Projekts
und nur in einem vertrauenswürdigen Ordner. Mit **Automatisch** überlässt ein nicht vertrauenswürdiger Ordner
oder ein fehlendes Werkzeug die Datei dem Server. Mit **Prettier** oder
**Biome** zeigt ein Werkzeug, das nicht laufen kann, in der Statusleiste den Grund und lässt den
Text, wie er ist. Das Ergebnis ist eine einzige rückgängig machbare Änderung, und die Statusleiste nennt das
Werkzeug, zum Beispiel *Mit Prettier formatiert*. Schlägt das Werkzeug fehl, zeigt die Statusleiste
seine erste Fehlerzeile, und der Text bleibt, wie er war.

Mit einer Auswahl gibt Dokument formatieren Prettier den Bereich der Auswahl. Biome
oder kein Werkzeug überlässt den Bereich dem Server.

### Aktionen beim Speichern

Drei Schalter räumen eine JavaScript- oder TypeScript-Datei auf, nachdem Sie sie gespeichert haben, in dieser
Reihenfolge: **Importe beim Speichern organisieren**, **ESLint-Korrekturen beim Speichern anwenden** und
**Beim Speichern formatieren**. Sie laufen nach einem ausdrücklichen Speichern, nie nach dem automatischen Speichern.
Ändern sie die Datei, speichert Editora sie erneut, und ein einziges Rückgängig nimmt alle
ihre Änderungen zurück. Ein Schritt wird übersprungen, wenn Sie in der Datei tippen, während er läuft.
Importe organisieren braucht den TypeScript-Server. Alle drei sind standardmäßig aus.

### Einstellungen für ESLint und Formatierung

Die Gruppe **ESLint und Formatierung** auf der Karte TypeScript / JavaScript unter
**Einstellungen → LSP** enthält:

| Einstellung | Werte | Standard |
|---|---|---|
| **Mit ESLint prüfen** | An · Aus | An |
| **Formatierer** | Automatisch · Prettier · Biome · TypeScript-Server | Automatisch |
| **Importe beim Speichern organisieren** | An · Aus | Aus |
| **ESLint-Korrekturen beim Speichern anwenden** | An · Aus | Aus |
| **Beim Speichern formatieren** | An · Aus | Aus |

Sie gelten sofort für jedes Fenster.

## Ausführen

<a id="running-nodejs-scripts"></a>Eine `.js`-, `.mjs`-, `.cjs`-, `.ts`-, `.mts`- oder `.cts`-Datei läuft unter Node.js, und
ebenso ein Skript, dessen Shebang `node` nennt. Eine Typdeklarationsdatei (`.d.ts`)
hat keinen Code, daher bekommt sie kein ▶. JSX- und TSX-Dateien brauchen einen Bundler, daher
startet Ausführen sie nicht.

**Welches Node.js läuft.** Ausführen, Ausführungskonfigurationen, Debuggen, npm-Skripte und der
TypeScript-Sprachserver verwenden alle dasselbe Node.js. Das erste hiervon gewinnt:

1. das Feld **Node.js** einer Ausführungskonfiguration;
2. die Version, die eine Datei `.nvmrc` oder `.node-version` nennt, wenn nvm diese
   Version installiert hat. Die Datei wird vom Ordner des Skripts aufwärts bis zur
   Projektwurzel gesucht, sodass die `.nvmrc` in der Wurzel eines Monorepos für jedes seiner Pakete zählt
   (ohne offenes Projekt endet die Suche am Paketordner). Die Versionen von nvm
   werden in `$NVM_DIR` (oder `$XDG_CONFIG_HOME/nvm`) gesucht, dann in
   `~/.nvm`. Eine Version wie
   `20` oder `20.11` wählt die neueste passende Installation; einem Alias wie `lts/*`
   wird nicht gefolgt;
3. das Feld **Node.js** auf der Karte **Node.js** unter **Einstellungen → Build-Werkzeuge**;
4. `node` in Ihrem `PATH` (dem `PATH` der Login-Shell, sodass die Vorgabe von nvm, fnm
   oder Volta zählt).

Verlangt eine `.nvmrc` eine Version, die nvm nicht hat, läuft der Lauf mit dem
nächsten Node.js der Liste weiter, und die Konsole Ausführen sagt das zuerst, zum Beispiel
*.nvmrc verlangt Node.js 18, das nvm nicht hat: stattdessen gilt Einstellung
Node.js*.

Auf einem entfernten Host, in WSL oder in einem Container wählen Ausführen, das ▶ einer Testdatei und Debuggen
in derselben Reihenfolge, mit den Antworten dieses Hosts. Die `.nvmrc` oder
`.node-version` wird auf dem Host gelesen, vom Ordner des Skripts aufwärts bis zum Projekt
(oder bis zum Paketordner, ohne Projekt). Die Version kommt vom nvm des Hosts
(`$NVM_DIR`, sonst `$XDG_CONFIG_HOME/nvm`, dann `~/.nvm` dort). Schritt 3 ist
das für diesen Host unter Einstellungen → Remote → Dieser Host festgelegte **Node.js**, und Schritt 4
das `node` des Hosts. Eine Version, die das nvm des Hosts nicht hat, oder ein Alias wie
`lts/*` fällt auf diese beiden zurück, und die Konsole Ausführen sagt das.

Die anderen npm-Sprachserver von Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
überspringen Schritt 2: Sie laufen auf der Einstellung **Node.js**, sonst auf `node` in Ihrem `PATH`, sodass
ein altes Node.js, das ein Projekt festlegt, sie nicht kaputt machen kann.

Der Tooltip des Laufzeit-Chips im Fenster Ausführen endet damit, woher dieses Node.js
gewählt wurde, etwa *Gewählt über: .nvmrc, über nvm*, auch auf einem Host.
[Doctor](/docs/doctor) hat eine Zeile **Node.js**, die das verwendete
Node.js nennt und warum es gewählt wurde, zum Beispiel *Einstellung Node.js* oder
*.nvmrc, über nvm*.

**Wo es läuft.** Ein Skript läuft in seinem Paketordner: dem nächsten Ordner darüber
mit einem `package.json`, nie einem in `node_modules` und nie Ihrem Home-Ordner.
Ohne `package.json` läuft es im eigenen Ordner des Skripts.

**Wie es läuft.** Editora fügt `--enable-source-maps` hinzu, sodass ein Stacktrace aus
kompiliertem Code die ursprüngliche Quelle nennt, und setzt `FORCE_COLOR=1`, sodass die Konsole
Ausführen die Farben des Programms zeigt (außer Sie setzen `NO_COLOR`). Ein `node`-Shebang
behält seine Flags, etwa `#!/usr/bin/env -S node --no-warnings`, läuft aber
unter dem oben gewählten Node.js. Ein Shebang, der `deno`, `bun`, `tsx`
oder `ts-node` nennt, läuft mit diesem Programm, wie geschrieben.

**TypeScript** läuft auf dem ersten Weg, der für die Datei funktioniert:

1. **Das tsx des Projekts.** Liegt `node_modules/tsx` im Ordner der Datei oder einem
   Ordner darüber (bis zur Projektwurzel), führt Node.js die Datei mit
   `--import tsx` aus. Es ist weiterhin das oben gewählte Node.js, mit seinen Flags.
2. **Die kompilierte Datei.** Hat die nächste `tsconfig.json` ein `outDir` und
   existiert die Datei, zu der sie kompiliert (`src/index.ts` → `dist/index.js`), läuft diese Datei,
   mit Source Maps. Die erste Zeile der Konsole sagt das: *Die kompilierte Datei dist/index.js wird
   ausgeführt (gebaut aus src/index.ts)*. Ist die kompilierte Datei
   älter als ihre Quelle, sagt die Zeile, dass Sie neu bauen sollen, um Ihre letzten
   Änderungen auszuführen.
3. **Reines Node.js** 22.18 oder neuer, das die Typen selbst entfernt. Auf einem
   älteren Node.js sagt Ausführen, dass die Datei 22.18 oder neuer (oder tsx) braucht, statt
   einen Syntaxfehler zu zeigen. Reines Node.js kann einen Import von `./greet.js`
   nicht auf `greet.ts` abbilden, und so schreibt ein Projekt mit `"module": "NodeNext"` seine
   Importe; schlägt dieser Import fehl, folgt dem Fehler ein Hinweis: Fügen Sie tsx zum
   Projekt hinzu (`npm install -D tsx`), oder bauen Sie es, damit Ausführen die kompilierte Datei verwendet.

Das ▶ einer TypeScript-Testdatei nimmt denselben Weg.

**Testdateien.** Das ▶ einer Testdatei führt ihre Tests aus, unter Jest, Vitest, Deno
oder `node --test`; siehe [Tests](#tests).

**Deno-Projekte.** Eine Datei, deren nächste Projektdatei darüber eine `deno.json`
oder `deno.jsonc` ist (vor jedem `package.json`), läuft unter Deno, als
`deno run --allow-all`, aus dem Ordner dieser `deno.json`. Jede Berechtigung
ist erlaubt, weil die Konsole Ausführen die Berechtigungsabfragen von Deno nicht beantworten kann. Ein
Shebang, der ein Programm nennt, oder ein in einer Ausführungskonfiguration festgelegtes Node.js hat weiterhin
Vorrang. Editora findet `deno` in Ihrem `PATH`, sonst in `$DENO_INSTALL/bin`, sonst in
`~/.deno/bin`; ohne es sagt Ausführen, dass die Datei zu einem Deno-Projekt gehört und Sie
Deno von deno.com installieren sollen.

Während das Programm läuft, nennt das Fenster Ausführen seine Laufzeit, etwa
**Node.js 24.18.1** (siehe
[Unter welcher Laufzeit ein Programm läuft](/docs/run-debug#which-runtime-a-program-runs-under)).

## Tests

Eine Testdatei ist eine Datei `*.test.*` oder `*.spec.*` oder ein beliebiges Skript in einem Ordner `test/`,
`tests/` oder `__tests__/`. Ihr ▶ und Datei ausführen führen ihre Tests mit dem
eigenen Runner des Pakets aus, und **Test an Cursorposition ausführen** (`test.runAtCaret`) führt nur
den Test oder `describe`-Block aus, in dem der Cursor steht. Der Test am Cursor wird
anhand der Aufrufe `describe`, `context`, `suite`, `it` und `test` darum herum gefunden (mit
`.only`, `.skip`, `.each` und Ähnlichem); ist ein Name auf dem Weg kein einfacher
String, etwa ein Template mit `${…}`, läuft die ganze Datei. Die Ergebnisse füllen
[Testergebnisse](/docs/test-runner), und **Fehlgeschlagene Tests erneut ausführen** und
**Diesen Test erneut ausführen** führen sie mit dem eigenen Filter des Runners erneut aus.

**Jest und Vitest.** Ein Paket verwendet Vitest, wenn es eine Datei `vitest.config.*`
hat oder `vitest` unter seinen Abhängigkeiten aufführt, sonst Jest, wenn es eine Datei
`jest.config.*`, eine Abhängigkeit `jest` oder `jest-cli` oder einen Schlüssel `"jest"` in
seinem `package.json` hat. Der Runner muss in `node_modules` installiert sein (im
Paket oder in einem Ordner darüber, wie in einem Workspace); vor `npm install` läuft die
Datei unter `node --test`. Editora führt das eigene Skript des Runners unter dem
Node.js aus, das [wie für Ausführen](#running) gewählt wird, aus dem Paketordner:
Jest mit `--runInBand`, Vitest mit `vitest run`, das einmal läuft, statt
zu beobachten. Ein Test am Cursor wird per Name übergeben (`-t`).

**Deno.** Eine Testdatei in einem [Deno-Projekt](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` und Ähnliche) läuft unter `deno test --allow-all`; ein
Test am Cursor läuft allein mit `--filter`. Ein Aufruf `Deno.test(…)` auf oberster Ebene oder ein Aufruf
`describe`, `it` oder `test` ist der Test am Cursor, da der Filter von Deno
nur Tests auf oberster Ebene trifft.

**node:test.** Ohne einen der beiden Runner läuft eine Testdatei unter `node --test`.
Die Konsole Ausführen zeigt den eigenen lesbaren Bericht von node, während Testergebnisse einen
TAP-Bericht desselben Laufs liest. Eine Testdatei, die nicht geladen werden kann, zum Beispiel wegen eines
fehlenden Moduls, ist eine fehlgeschlagene Zeile mit dem Namen der Datei, mit dem Fehler und seinem
Stack. Ein übersprungener oder als todo markierter Test erscheint unter seinem eigenen Namen als übersprungen, mit oder
ohne Grund. Fehlgeschlagene Tests erneut ausführen führt bei einer Datei, die nicht geladen werden konnte, die ganze
Datei erneut aus.

## Debuggen

**Debuggen** auf einer JavaScript- oder TypeScript-Datei (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts` oder einem Skript mit `node`-Shebang) führt sie unter vscode-js-debug aus,
genau so gestartet, wie Ausführen sie startet: dasselbe Node.js, dieselben Flags, dieselbe Umgebung und derselbe
Ordner, und bei TypeScript das tsx des Projekts oder die kompilierte Datei (siehe
[Node.js-Skripte](#running)). Dieses Node.js wird so gewählt, wie unter
[Welches Node.js läuft](#running) beschrieben: das eigene einer Konfiguration, dann die
`.nvmrc` oder `.node-version` eines Projekts, dann die Karte **Node.js** unter **Einstellungen → Build-Werkzeuge**,
dann `node` in Ihrem `PATH`. Die erste Zeile der Debug-Konsole ist der Befehl, der läuft. Ist das
eine kompilierte Datei, die älter als ihre Quelle ist, sagt eine rote Zeile das: Bauen Sie das Projekt
zuerst, um Ihre letzten Änderungen zu debuggen. Die Karte **JavaScript** unter **Einstellungen →
Debuggen** hat einen Link zur Node.js-Karte, und ihre Zeile **Erkannt** nennt die
Version von vscode-js-debug und das Node.js, auf dem es läuft, etwa *gefunden (1.117.0 ·
Node.js v24.18.1)*.

- **TypeScript**-Dateien ohne tsx oder kompilierte Datei werden auf reinem
  Node.js 22.18 oder neuer debuggt. Mit einem älteren Node.js sagt Debuggen das. In einem Projekt,
  das sein TypeScript kompiliert, hält ein Haltepunkt in einer `.ts`-Quelle dort an, wenn
  das kompilierte JavaScript läuft, über seine Source Maps.
- **JSX- und TSX**-Dateien kann Node.js nicht ausführen. Debuggen Sie stattdessen das kompilierte JavaScript;
  ein Haltepunkt in der `.jsx`- oder `.tsx`-Datei hält dort trotzdem an, über
  ihre Source Map.
- **Ausgabe und Eingabe.** Alle Ausgaben erreichen die Debug-Konsole in der Reihenfolge, in der das
  Programm sie geschrieben hat, mit ihren Farben, einschließlich `process.stdout.write` und
  `readline`-Eingabeaufforderungen. Ausgaben auf stderr werden nicht rot angezeigt, weil sie sich den
  Stream von stdout teilen, um diese Reihenfolge zu wahren. Das Programm kann Zeilen lesen, die Sie dort tippen
  (siehe
  [Programmeingabe in der Debug-Konsole](/docs/debugging#program-input-in-the-debug-console)).
- Die eigenen Module von Node.js werden übersprungen, sodass Hineinspringen nicht in sie hineingeht. Im
  Aufrufstapel werden die eigenen Frames von Node.js zu einer Zeile zusammengefaltet, etwa *… 7 Frames
  aus Laufzeit- oder Bibliothekscode (zum Anzeigen klicken)*; klicken Sie darauf, um sie zu sehen.
- Code, der über `eval` läuft, öffnet sich schreibgeschützt, wo er anhält, und nimmt
  Haltepunkte für die Sitzung an (siehe [Code ohne Datei](/docs/debugging-threads#code-without-a-file)).
  **Debuggen: Geladene Quellen…** listet die Skripte des Programms auf
  ([Geladene Quellen und Module](/docs/debugging-threads#loaded-sources-and-modules)).
- [Lambda-Haltepunkte](/docs/debugging-breakpoints#lambda-breakpoints) halten in Pfeilfunktionen und
  Funktionsausdrücken an, jedes Mal, wenn sie laufen.
- Jeder Haltepunkt wird gesetzt, bevor das Programm zu laufen beginnt, sodass einer in den
  ersten Zeilen des Programms oder in einer Funktion, die es sofort aufruft, auch beim
  ersten Lauf anhält.
- Eine Haltepunktbedingung, die kein gültiges JavaScript ist, markiert den Haltepunkt als
  abgelehnt, und die Konsole sagt einmal, warum.
- Kindprozesse und Worker-Threads zeigen alle ihre Threads. Die Statuszeile
  nennt die Datei, in der ein Thread angehalten hat, etwa *Angehalten in worker.js —
  parent.js*.
- **Test an Cursorposition debuggen** (`test.debugAtCaret`) führt den Test am Cursor
  unter dem Runner des Pakets aus (siehe [Tests](#tests)) und hält an seinen
  Haltepunkten: Jest in einem Prozess (`--runInBand`), Vitest mit seinen Workern,
  die beim Start angehängt werden, oder `node --test` mit einem Namensmuster.
- **Deno.** Debuggen auf einer Datei eines [Deno-Projekts](#running) führt sie unter
  `deno run` aus (`deno test` für einen Test oder Test an Cursorposition debuggen), mit
  `--inspect-wait`, und vscode-js-debug hängt sich an.
- [Ausführungskonfigurationen](/docs/run-debug#run-configurations) vom Typ **Node.js-Skript** und **npm-Skript**
  lassen sich debuggen, gestartet so, wie Ausführen sie startet.

**Electron-Apps.** In einem Paket, dessen Abhängigkeiten `electron` nennen, mit
in `node_modules` installiertem Electron, debuggt Debuggen auf der Hauptdatei der App (dem
`main` des Pakets) oder auf einer Datei, die `electron` lädt (ein Fenstermodul, ein
Preload-Skript), die ganze App, so wie es die Konfigurationen *Electron: Main* und
*Electron: Renderer* von VS Code zusammen tun: den Hauptprozess unter dem
Debugger und die Fenster der App angehängt, in einer zweiten Sitzung. Haltepunkte
halten in den Dateien des Hauptprozesses ebenso an wie in den Skripten der Seiten, und **Stoppen**
beendet beide Sitzungen und die App. Die Argumente, die **Datei: Mit Argumenten
ausführen…** festlegt, gehen an Electron. *Datei ausführen* auf denselben Dateien startet die App, so wie
`npm start` (`electron .`) es tut. Electron lädt sein Programm beim ersten
Start herunter, nicht bei `npm install`; bis dahin sagt Editora das, und
`npx install-electron` im Ordner der App (oder ein einmaliges `npm start`) holt es.

**An ein laufendes Programm anhängen.** Starten Sie Node.js mit `--inspect` (zum Beispiel
`node --inspect server.js`), und führen Sie dann **Debuggen: An laufendes Programm anhängen…**
(`debug.attach`) auf einer JavaScript- oder TypeScript-Datei aus. Es fragt nach dem
`host:port` des Inspektors, etwa `localhost:9229`. Nach dem Anhängen nennt die Konsole
die Adresse, etwa *Angehängt an 127.0.0.1:9229.* Ein Programm, das mit `--inspect-brk` gestartet wurde, wartet
vor seiner ersten Zeile; das Anhängen startet es nicht, drücken Sie also Fortsetzen. Die
Liste früherer Adressen gilt nur für eine JVM: In einer JavaScript- oder TypeScript-Datei
fragen Anhängen und **Debuggen: Erneut anhängen** beide nach der Adresse des Inspektors.
[An Prozess anhängen](/docs/debugging-sessions#attach-to-process) listet stattdessen die Node.js-Programme auf, die mit
`--inspect` gestartet wurden, sodass Sie die Adresse nicht brauchen.

vscode-js-debug selbst braucht Node.js 18 oder neuer, um zu laufen. Ein älteres Node.js,
das für ein Projekt gewählt ist, führt weiterhin das Programm aus, während vscode-js-debug auf dem
neuesten Node.js 18 oder neuer läuft, das nvm hat, sonst auf `node` in Ihrem `PATH`. Kann
vscode-js-debug nicht starten oder wird kein ausreichend neues Node.js gefunden, sagt Debuggen das,
statt kommentarlos anzuhalten. **Installieren…** auf der JavaScript-Karte
installiert nur vscode-js-debug v1.117.0, eine mit Editora getestete Version.

## Im Browser debuggen

**Debuggen: Im Browser debuggen…** (`debug.browser`, unter **Ausführen ▸ Starten und Anhängen**)
öffnet eine Webseite in Chrome, Edge oder einem anderen Chromium-Browser (Chromium, Brave,
Vivaldi) unter vscode-js-debug oder in Firefox unter vscode-firefox-debug, wie VS
Code es tut. Haltepunkte in den Skripten der
Seite halten sie an, mit ihren Variablen, dem Aufrufstapel, der Konsolenausgabe, dem schrittweisen Ausführen und
dem Auswerten wie bei einem Node.js-Programm, und über Source Maps hält auch ein Haltepunkt in
Ihrer TypeScript- oder Framework-Quelle an. Die Liste bietet die HTML-Datei im
Editor an (*Diese Seite: …*), die Seiten, die Sie früher debuggt haben, und **Andere
Seite…**, das nach einer URL fragt, etwa `localhost:5173` Ihres Entwicklungsservers.

**Debuggen: Starten / Fortsetzen** (`debug.start`) auf einer HTML-Datei stellt ihren Ordner so bereit, wie es die
[Live-Vorschau](/docs/html-live-preview) tut, und öffnet die Seite im
Browser. Eine HTML-Datei nimmt Haltepunkte in ihren Inline-Skripten an.

**Debuggen: An Browser anhängen…** (`debug.attachBrowser`, auch unter **Ausführen ▸ Starten
und Anhängen**) oder **Debuggen: An laufendes Programm anhängen…** auf einer HTML-Datei
hängt sich an ein Chrome oder Edge an, das mit `--remote-debugging-port=9222` gestartet wurde; es
fragt nach dem Port. Ist Firefox gewählt, hängt es sich an ein Firefox an, das mit
`-start-debugger-server 6000` gestartet wurde und dessen `about:config` Remote-Debugging erlaubt
(`devtools.debugger.remote-enabled` und `devtools.chrome.enabled` an,
`devtools.debugger.prompt-connection` aus). Eine Konfiguration `chrome`, `msedge` oder `firefox`
in [launch.json](/docs/debugging-sessions#launchjson-configurations)
startet oder hängt sich an wie in VS Code.

Der Browser läuft mit einem eigenen Profil von Editora, das zwischen Sitzungen erhalten bleibt, sodass
eine Seite, bei der Sie angemeldet sind, angemeldet bleibt und Ihr gewohntes Profil unberührt bleibt.
Stoppen schließt den Browser. **Webseiten debuggen in** auf der JavaScript-Karte unter
**Einstellungen → Debuggen** wählt den Browser; **Automatisch** nimmt den Browser der HTML-Vorschau,
wenn er ein Chromium-Browser ist, sonst den ersten installierten aus Chrome, Edge,
Chromium, Brave und Vivaldi, und Firefox, wenn er der einzige
ist. Wird der gewählte Browser nicht gefunden, wird ein anderer verwendet, und die Statusleiste
sagt das. Safari lässt sich auf diese Weise nicht debuggen.

**Firefox** braucht seinen Debugger, vscode-firefox-debug (den Adapter von *Debugger for Firefox*
aus VS Code), der auf Node.js läuft: Die Karte **Firefox** unter
**Einstellungen → Debuggen** findet ihn so, wie er dort festgelegt ist, sonst in Editoras eigener Installation,
sonst in der Erweiterung von VS Code, und ihr **Installieren…** lädt Version 2.15.0 herunter.
Firefox läuft ebenfalls mit einem eigenen Profil von Editora, das zwischen Sitzungen erhalten bleibt. Eine
`debugger;`-Anweisung hält in Firefox an wie in Chrome; seine Ausnahme-Haltepunkte
sind *Alle Ausnahmen*, *Nicht abgefangene Ausnahmen* und *Debugger
Statements*, das letzte standardmäßig an.

Der Browser hat 30 Sekunden zum Starten; das eigene `timeout` einer launch.json-Konfiguration
legt eine andere Grenze fest. Gibt der Debugger den Browser auf oder
beendet sich der Browser beim Starten, sagt die Statusleiste das, und die Debug-Konsole
zeigt den eigenen Fehler des Debuggers.
