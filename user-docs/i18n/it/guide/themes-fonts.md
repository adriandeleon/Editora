---
title: Temi e caratteri
description: "Temi di colore dell'editor, caratteri monospaziati inclusi e zoom del testo."
source: 3556a63ceb37
---

Le impostazioni dell'aspetto si trovano in **Impostazioni → Aspetto**, che include un'anteprima
dal vivo che si ricolora mentre cambi le cose.

## Temi

**Editora Light** ed **Editora Dark** sono la coppia propria dell'app, ricavata dalla
tavolozza della sua icona: un accento verde acqua, uno sfondo blu inchiostro e un pervinca riservato
alle scorciatoie. Sono i temi con cui parte un'installazione nuova.

In totale sono inclusi trenta temi:

- **Editora** (chiaro e scuro), il predefinito
- **High Contrast Light** e **High Contrast Dark**, con sfondi e testo neri o
  bianchi, accenti e colori della sintassi che si leggono con un rapporto di 7:1 o migliore
- **Primer** (in stile GitHub), **Nord** e **Cupertino**, ciascuno in versione chiara e scura
- **Dracula**
- Un insieme di diciannove temi della comunità in dodici famiglie: Army, Autumn, Blacky,
  Blue, Browny, Fall, Navy, News, Spring, Summer, Winter e Yacht (sette
  delle quali in versione chiara e scura)

**Sistema**, il primo nel selettore del tema dell'app, non è un tema a sé: è
Editora Light quando il sistema è impostato sul chiaro ed Editora Dark quando è
impostato sullo scuro, e cambia non appena cambia il sistema, senza riavvio.

Mentre la modalità a contrasto elevato di Windows è attiva, Editora passa da solo a High Contrast
Light o High Contrast Dark, a seconda di quale corrisponde allo schema di Windows,
e torna al tuo tema quando la modalità termina.

L'interfaccia dell'app è tematizzata da AtlantaFX; la superficie dell'editor, il margine, i token della sintassi
e l'albero del progetto sono tematizzati separatamente. Il selettore **Tema dell'editor** inizia con
**Automatico**, che segue il tema dell'app. Un tema che scegli lì resta quando
cambia il tema dell'app; scegli di nuovo **Automatico** per tornare a seguirlo.
Anche il tema dell'editor può essere impostato su **Sistema** per conto suo, per seguire l'impostazione
chiara o scura del sistema qualunque sia il tema dell'app.

Entrambi i selettori raggruppano i temi sotto le intestazioni **Chiari** e **Scuri**, con i
membri di una famiglia uno accanto all'altro. I tuoi temi sono elencati per ultimi, sotto
**I tuoi temi**. Le intestazioni sono solo titoli: il mouse e i tasti freccia
le saltano.

![Il selettore Imposta tema dell'app sopra l'editor: un campo filtro sopra un elenco che inizia con Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula e i temi Army e Autumn](/screenshots/docs/theme-picker.png "Imposta tema dell'app elenca ogni tema; digita per filtrare.")

Anche il [terminale](/docs/terminal#colors-and-font) segue il tema dell'editor,
a meno che tu non gli dia uno schema di colori proprio in **Impostazioni → Terminale →
Tema**.

### Cosa significano i colori

I colori hanno un significato fisso in tutta l'interfaccia, e seguono il
tema invece di essere valori fissi adatti a un solo sfondo:

| Colore | Significato |
| --- | --- |
| Ambra | Non ancora salvato — una scheda non salvata, un buffer di sola lettura o ristretto, un'istantanea |
| Rosso | Guasto |
| Verde | Verificato |
| Oliva / viola | Non tracciato / rinominato in Git |
| Pervinca | Una scorciatoia, e solo ed esclusivamente una scorciatoia |

I riquadri dei tasti (nella palette dei comandi, nella Pagina di benvenuto, nei menu e nella pagina
Scorciatoie e nei campi delle scorciatoie della finestra Impostazioni) prendono i colori dal
tema dell'app, qualunque sia il tema dell'editor, così restano leggibili con ogni tema
incluso.

L'anteprima Markdown può avere un tema indipendente dall'app, con un proprio
interruttore chiaro/scuro (un pulsante sole/luna sul controllo dello zoom dell'anteprima), così puoi
leggere una pagina chiara in stile GitHub dentro un editor scuro.

**Temi utente**: metti il CSS di un tuo tema in una cartella `themes/` (tema dell'app + dell'editor) o
`editor-themes/` (solo editor) nella tua [cartella di configurazione](/docs/configuration),
e si aggiunge al selettore con il nome del suo file. La riga **I tuoi temi** nella
pagina Aspetto ha i link **Apri cartella dei temi** e **Ricarica temi**;
*Tema: Ricarica temi utente* (`theme.reloadUserThemes`) esegue lo stesso ricaricamento dalla
palette, senza riavvio.

## Caratteri

Con l'app vengono fornite cinque famiglie monospaziate, quindi non serve installare nulla nel sistema:

- **JetBrains Mono** (predefinito)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Sono elencate per prime nel selettore dei caratteri, contrassegnate con "(inclusa)", prima delle
famiglie monospaziate del sistema. Vengono elencati solo i caratteri monospaziati. Un peso o uno stile
che un carattere installa come famiglia a sé (come "IBM Plex Mono Light") viene
escluso quando la famiglia stessa è elencata, e lo stesso vale per i caratteri matematici e di simboli.

L'**interfaccia stessa** usa **Inter** su ogni piattaforma, così Editora ha
lo stesso aspetto ovunque lo esegui invece di ereditare il carattere predefinito dell'interfaccia di
ciascun sistema. Anche l'anteprima Markdown e il testo dei PDF usano Inter.

## Zoom del testo

Ingrandisci il testo dell'editor indipendentemente dalla dimensione del carattere configurata:

| Azione | Tasto predefinito |
| --- | --- |
| Ingrandisci | `C-=` |
| Riduci | `C--` |
| Reimposta | `C-0` |

I comandi sono **Vista: Ingrandisci testo**, **Vista: Riduci testo** e **Vista:
Reimposta zoom testo** (`view.textZoomIn`, `view.textZoomOut`, `view.textZoomReset`),
in **Visualizza → Zoom** nella barra dei menu. Anche Ctrl+rotellina fa lo zoom, e la barra di stato
ha i pulsanti `−` / `+`. Quando il buffer attivo è un'anteprima Markdown, gli stessi
gesti fanno lo zoom dell'anteprima invece del testo dell'editor, e con un'immagine o un
PDF nella scheda attiva fanno lo zoom di quello, come i suoi pulsanti `−`, `+` e `1:1`. Il
livello di zoom viene salvato come `fontZoom`. Non ha un campo nelle Impostazioni,
ma mentre il testo è ingrandito la pagina Aspetto lo indica sotto **Dimensione carattere**
("Lo zoom del testo è 160%, quindi l'editor e l'anteprima mostrano 29 px.") con un
link **Ripristina zoom**, e l'anteprima dal vivo usa la dimensione ingrandita.

## Zoom dell'interfaccia

Lo **zoom dell'interfaccia** ridimensiona insieme menu, barra degli strumenti, schede, finestre strumenti, finestre di dialogo
e barra di stato, dall'80% al 200% a passi del 10%. Il testo dell'editor
mantiene il proprio [zoom del testo](#text-zoom), così i due si possono impostare separatamente.

| Azione | Comando |
| --- | --- |
| Ingrandisci | `view.uiZoomIn` (**Vista: Ingrandisci interfaccia**) |
| Riduci | `view.uiZoomOut` (**Vista: Riduci interfaccia**) |
| Reimposta al 100% | `view.uiZoomReset` (**Vista: Reimposta zoom interfaccia**) |

Si trovano in **Visualizza → Zoom**, accanto ai comandi dello zoom del testo, e non hanno
un tasto predefinito. **Zoom dell'interfaccia** nella pagina Aspetto delle Impostazioni imposta lo
stesso valore. Una modifica si applica subito a tutte le finestre aperte e viene mantenuta tra
un avvio e l'altro.

Le pagine stampate ed esportate non ne sono influenzate. La barra e le dimensioni della finestra
[Anteprima di stampa](/docs/print-pdf) seguono lo zoom dell'interfaccia,
mentre la sua pagina al 100% è disegnata grande quanto il testo che la circonda e viene stampata
esattamente come prima.
