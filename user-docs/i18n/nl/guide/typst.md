---
title: Typst
description: "Een live voorbeeld met 3 modi voor .typ-bestanden, een tinymist-taalserver, bewerken in Markdown-stijl, en exporteren naar PDF, PNG of SVG."
source: 0ba0bf5f600c
---

Losse `.typ`-bestanden ([Typst](https://typst.app)) krijgen dezelfde weergave met 3 modi
(Editor / Gesplitst / Voorbeeld) als Markdown, buiten de UI-thread weergegeven door de externe
**`typst`**-CLI als een stapel van **meerdere pagina's**, één afbeelding per pagina.

De laatste geslaagde weergave blijft op het scherm staan terwijl je bewerkt, zonder flikkeren, en een
compileerfout houdt de pagina's zichtbaar onder een kleine
banner. Zoomen verandert de grootte van de pagina's.

![Een Typst-bestand in de modus Gesplitst: links de bron en rechts de weergegeven pagina met een gecentreerde titel, een genummerde kop, broodtekst en een gezette formule](/screenshots/features/typst.png "Een Typst-document in de modus Gesplitst.")

## Bewerken

Typst-bestanden krijgen het bewerkingsgemak van Markdown:

- Enter zet een `-` / `+` / `N.`-lijst voort.
- Tekst selecteren laat een **opmaakbalk** verschijnen (vet `*`, nadruk `_`, raw `` ` ``,
  link, opsomming, kop), met overeenkomende acties in het rechtsklikmenu en het palet
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Voeg een tabel, afbeelding of inhoudsopgave in (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Meegeleverde fragmenten dekken figuren, tabellen en meer.

Bewerkingsacties staan gegroepeerd in één submenu **Typst** in het rechtsklikmenu van de
editor. Uitvoeren en Debuggen blijven op het hoogste niveau van het menu.

## Taalserver

Code-intelligentie komt van de taalserver **tinymist**. Editora kan
hem voor je installeren: klik op **Installeren** op de banner die verschijnt als je een
`.typ`-bestand opent zonder hem, gebruik **Installeren…** ernaast in **Instellingen → LSP**, of voer
**Installeren: Taalserver…** (`install.languageServer`) uit; zie
[Installeren met één klik](/docs/lsp#one-click-install). Om hem zelf te installeren, gebruik je
`brew install tinymist` of een binary uit
[de releases van tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) op
je `PATH`.

## Structuur en vouwen

Een `.typ`-bestand **vouwt samen en maakt een overzicht per sectie**. Koppen (`=`, `==`, …) sturen
beide, dus het venster Structuur leest als de eigen inhoudsopgave van het document en
een sectie vouwt samen als één geheel. Vouwen bij haakjes van `#align` / `#table` werkt er
nog steeds naast, en een lange ingesloten listing vouwt samen bij zijn ` ``` `-afbakening,
meestal precies het ding dat je het liefst uit de weg hebt.

Bindingen van `#let` en `#show` komen in het overzicht in documentvolgorde, elk genest
onder de sectie waarin ze staan (één boven de eerste kop blijft op het
hoogste niveau), dus een sjabloonbestand dat vooral uit bindingen bestaat, heeft toch een overzicht.

Drie vormen worden weggelaten:

- **`#set`**, dat het document configureert in plaats van iets te definiëren. Een
  reeks `#set page` / `#set text` zou bovenaan de meeste bestanden staan.
- **Een ingesprongen `#let`**, binnen een functiebody, die iets benoemt dat daarbuiten
  niets betekent.
- **Destructuring en `#show:`-vormen**, die niets benoemen waar je naartoe kunt springen.

De parser moet een sectiemarkering onderscheiden van elke andere `=` in een Typst-bestand
(een toewijzing in `#let x = 1`, een gelijkheid binnen wiskunde, een lijn van `=`-tekens)
en van alles wat binnen een raw-blok, een regelcommentaar of een van de
geneste blokcommentaren van Typst staat. Vouwen en het overzicht delen één
parser, dus de twee kunnen het nooit oneens zijn over waar een sectie begint.

## Exporteren

Exporteer het document met `typst.export`: **PDF** (één native bestand), **PNG**
of **SVG** (ook `typst.exportPng` / `typst.exportSvg`). Afdrukken verdeelt de
pagina's over vellen.

PNG en SVG schrijven één bestand per pagina. Een document van **één pagina** wordt geschreven onder
de naam die je kiest (`report.png`); een langer document wordt genummerde paginabestanden
(`report-1.png`, `report-2.png`, …). Als een van die paginabestanden al bestaat,
somt de export ze op en vraagt hij het voordat hij ze vervangt; annuleren vervangt
niets.

De PDF wordt door Typst zelf opgemaakt, dus het paginaformaat, de stand en de marges
komen uit het document (`#set page(…)`) in plaats van uit Editora's
[instellingen voor Exporteren en afdrukken](/docs/print-pdf#settings).

## Inschakelen

Het staat **standaard aan** en schakelt zichzelf in bij detectie, dus het blijft inactief totdat de
`typst`-CLI wordt gevonden. Installeer die met je pakketbeheerder
(`brew install typst`, `cargo install typst-cli`) of de knop **Installeren…** in de app
(`install.typstCli`). De schakelaar en het pad naar de tool staan onder **Instellingen →
Typst**, met een regel **Gedetecteerd** onder het pad, bijvoorbeeld *typst: gevonden
(/usr/local/bin/typst)* of *typst: niet gevonden* naast de knop Installeren….
