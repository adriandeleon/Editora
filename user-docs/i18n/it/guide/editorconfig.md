---
title: EditorConfig
description: "Editora rispetta il file .editorconfig di un progetto per indentazione, fine riga, set di caratteri e correzioni al salvataggio."
source: ec6f2e534037
---

Editora legge il file [`.editorconfig`](https://editorconfig.org) di un progetto, così i tuoi
file seguono le convenzioni del progetto senza ritocchi file per file. È **attivo per
impostazione predefinita**; attivalo o disattivalo in **Impostazioni → Editor → Indentazione** o con *Vista:
Attiva/disattiva supporto EditorConfig*.

## Come avviene la risoluzione

Quando apri un file, Editora trova il `.editorconfig` più vicino risalendo
l'albero delle cartelle finché non incontra un file con `root = true`. Le cartelle più vicine vincono,
quindi una configurazione annidata prevale su quella di una cartella superiore.

Un file su un [host remoto](/docs/remote) segue i file `.editorconfig` che stanno sopra
di esso su quell'host. Ogni cartella costa uno o due viaggi di andata e ritorno, quindi ciò che è stato letto lì viene
conservato per un minuto: una configurazione modificata sull'host da qualcos'altro raggiunge i
file aperti entro il minuto, e una che salvi in Editora li raggiunge subito.

## Chiavi supportate

| Chiave | Effetto |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | Indentazione di Tab e Enter, e indentazione dei [nuovi file da modelli](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, mantenuti al salvataggio |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, mantenuti in lettura e al salvataggio |
| `max_line_length` | Imposta il primo righello; `off` li nasconde tutti |
| `trim_trailing_whitespace` | Rimuove gli spazi finali al salvataggio |
| `insert_final_newline` | Garantisce un a capo finale al salvataggio |

Le correzioni al salvataggio (rimozione degli spazi, a capo finale) e il mantenimento della codifica si applicano quando
il file viene scritto, così ciò che è sul disco corrisponde alla configurazione.

Quando una regola `charset` fa sì che un salvataggio scriva il file in una codifica diversa, oppure
aggiunge o rimuove il suo byte-order mark, il messaggio di salvataggio nella barra di stato lo
dice: nomina la vecchia codifica, quella nuova e la regola `charset` che ha causato
la modifica. Dice anche quando `insert_final_newline = false` ha lasciato fuori le interruzioni di riga
finali.

Una codifica che scegli tu con *Buffer: Riapri con codifica…* o *Buffer:
Salva con codifica…* prevale su `charset`: Editora legge e scrive quel file nella
codifica che hai scelto, e la ricorda per il file. Vedi
[Codifiche dei file](/docs/workspace#file-encodings).

### Righelli e max_line_length

Un `max_line_length` sostituisce solo il **primo**
[righello](/docs/editing#whitespace-and-the-column-ruler), quindi gli altri restano dove
li hai messi (se non ci sono righelli impostati, ne aggiunge uno), e `max_line_length = off`
li nasconde tutti per i file coperti dalla regola.

![Un file notes.txt in una cartella il cui .editorconfig imposta max_line_length = 40 e end_of_line = crlf per i file di testo: il righello sta alla colonna 40 e la barra di stato mostra EditorConfig e CRLF](/screenshots/docs/editorconfig.png "Un max_line_length di 40 sposta il primo righello alla colonna 40; la barra di stato mostra che il file segue un .editorconfig e i suoi fine riga CRLF.")

## File con fine riga misti

Un file che usa più di un tipo di fine riga (per esempio un file CRLF con qualche riga
solo LF) appare nella barra di stato come **Misti**, con il fine riga
prevalente tra parentesi: "Misti (LF)". Questo vale con o senza un
`.editorconfig`.

- **Salvarlo senza modificarlo riscrive il file byte per byte.** Nulla
  viene normalizzato.
- **Salvare una modifica** scrive il fine riga prevalente su ogni riga. La barra di stato
  lo dice, e i byte che il file aveva prima vengono prima copiati in
  `line-ending-originals/` nella [cartella di configurazione](/docs/configuration), che
  conserva gli ultimi 30.
- Se il file contiene anche **dati binari**, riscriverne le interruzioni di riga
  altererebbe quei dati, quindi il salvataggio chiede prima (**Riscrivi e salva**).

## Script di shell

Bash non può eseguire uno script con fine riga Windows (CRLF), e un
byte-order mark (BOM) UTF-8 all'inizio di uno script nasconde la sua riga `#!` e diventa
parte del primo comando. Per questo gli script di shell hanno due regole speciali:

- **Uno script di shell mantiene LF e nessun BOM.** In un buffer di shell, una regola
  `end_of_line = crlf` (o `cr`) e una regola `charset = utf-8-bom` non vengono
  applicate, né all'apertura né al salvataggio. Ogni altra regola si applica comunque. Anche i nuovi file di shell
  creati da [modelli e File: Nuovo file di tipo…](/docs/snippets-templates) vengono
  scritti con LF.
- **Un avviso propone di correggere uno script che li ha.** Quando uno script di shell si apre
  con fine riga CRLF o un BOM, una barra sopra l'editor lo dice, con
  **Converti in LF** (o **Rimuovi BOM**) e **Lascia così**. L'azione converte
  il buffer in LF senza BOM, e il salvataggio successivo lo scrive. L'avviso viene
  deciso di nuovo ogni volta che il file viene caricato, quindi scompare una volta che il file è
  corretto.

Gli altri file con fine riga CRLF non sono interessati. Per convertire un file qualsiasi a
mano, usa **Buffer: Converti fine riga (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Senza un .editorconfig

L'unità di indentazione normalmente viene dedotta file per file. Puoi forzarla con una preferenza globale
**Stile di indentazione** (Rileva dal file / Spazi / Tabulazioni) in **Impostazioni → Editor →
Indentazione**, o
con il comando *Editor: imposta stile di indentazione…*. Quando è presente un `.editorconfig`, il suo
`indent_style` ha la precedenza sulla preferenza globale.

Il comando *EditorConfig: apri file attivo* (`editorConfig.openActive`, anche il
segmento EditorConfig della barra di stato) apre il `.editorconfig` che governa il file
corrente.
