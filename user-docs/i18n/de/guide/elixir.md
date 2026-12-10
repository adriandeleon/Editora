---
title: Elixir
description: "ElixirLS für Code-Intelligenz und Debuggen, Mix-Projekte, Phoenix-Apps und ExUnit-Tests ausführen."
source: ebb2422c9752
---

Elixir bekommt Code-Intelligenz und Debuggen von ElixirLS, Server und
Debugger in einem, und läuft mit Mix.

![lib/shelf.ex im Editor, ein defmodule mit seinem moduledoc, und das Fenster Struktur mit den Funktionen des Moduls Shelf: main, checkout, parse_quantity und die privaten parse_or und format](/screenshots/docs/lang-elixir.png "Ein Elixir-Modul und seine Gliederung im Fenster Struktur.")

## Sprachserver

Der Sprachserver von Elixir ist ElixirLS (siehe
[Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled)); er wird
mit dem Debugger installiert, wie unter [ElixirLS
installieren](#installing-elixirls) beschrieben.

Die Templates von Phoenix, EEx (`.html.eex`, `.leex`) und HEEx (`.heex`), sind
[HTML-Templates](/docs/html), deren Elixir als Elixir eingefärbt wird, ebenso das
Elixir in den Sigils `~H` und `~L` einer Elixir-Datei.

## Ausführen

*Datei ausführen* (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt in einem Mix-Projekt (dem
nächstgelegenen Ordner mit einer `mix.exs`) im Ordner des Projekts aus:

- eine Testdatei (`…_test.exs`): `mix test` darauf;
- ein anderes Skript (`.exs`): `mix run script.exs`, mit geladenem Projekt.
  Die eigenen Konfigurationsdateien von Mix, etwa `mix.exs` und `config/*.exs`, bekommen kein
  ▶;
- ein Modul (`.ex`): das Projekt, `mix run` (mit `--no-halt`, wenn seine
  Anwendung einen Supervision Tree startet, der läuft, bis Sie ihn stoppen);
- ein Modul einer **Phoenix**-App (`:phoenix` unter den Abhängigkeiten in
  `mix.exs`): ihren Webserver, `mix phx.server`, auf dem Port, den die eigene
  Konfiguration der App setzt (4000, sofern sie nichts anderes sagt).

Mix kompiliert das Projekt und seine Abhängigkeiten, was deren Code ausführt, daher
bittet Editora Sie zuerst, [dem Ordner zu vertrauen](/docs/trusted-folders).
Eine Datei außerhalb eines Mix-Projekts läuft mit `elixir file`.

## Tests

**Test an Cursorposition ausführen** (`test.runAtCaret`) in einer Testdatei führt nur den Test oder
das `describe` an der Cursorposition aus (`mix test file:line`), und seine Ergebnisse füllen
[Testergebnisse](/docs/test-runner) Test für Test. Das Debuggen eines Tests ist
unter [Debuggen](#debugging) beschrieben.

## Debuggen

Elixir wird mit ElixirLS debuggt (dem Debugger der ElixirLS-Erweiterung von VS Code),
das eine Mix-Aufgabe mit den Modulen Ihres Projekts unter dem Debugger von Erlang
ausführt. **Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in der
Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** in einem
Mix-Projekt (einem Ordner mit einer `mix.exs`):

- führt auf einer Testdatei (`…_test.exs`) `mix test` darauf aus. **Test an Cursorposition debuggen**
  (`test.debugAtCaret`) führt nur den Test oder das `describe` an der Cursorposition aus
  (`mix test file:line`);
- führt ein anderes Skript (`.exs`) mit geladenem Projekt aus,
  `mix run script.exs`;
- führt auf einem Modul (`.ex`) das Projekt aus, `mix run` (mit `--no-halt`, wenn seine
  Anwendung einen Supervision Tree startet, der läuft, bis Sie ihn stoppen);
- führt auf einem Modul einer **Phoenix**-App deren Webserver aus, `mix phx.server`: Öffnen Sie
  eine Seite im Browser, und ein Haltepunkt in einem Controller, einer LiveView oder einem Plug
  hält an, während diese Anfrage wartet. Der Server läuft, bis Sie **Stoppen** drücken.

Haltepunkte halten in den Modulen und Tests Ihres Projekts an, mit deren Variablen.
ElixirLS führt nur Mix-Aufgaben aus, daher wird ein Skript außerhalb eines Mix-Projekts nicht debuggt:
Editora sagt das, und *Datei ausführen* führt es mit `elixir` aus. Debuggen stellt dieselbe
Vertrauensfrage wie Datei ausführen. Der erste Debug-Lauf eines Projekts kompiliert es und
zuerst seine Abhängigkeiten, was eine Minute oder länger dauern kann; die Ausgabe des Compilers
erscheint währenddessen in der Debug-Konsole. Wird Debuggen gedrückt, während der Sprachserver von Elixir
noch startet, wartet Debuggen zuerst auf ihn (die Statusleiste sagt das): Beide starten
aus derselben ElixirLS-Installation, und der Debugger von ElixirLS scheitert, wenn er
daneben startet. Auf einem ausgelasteten Rechner stoppt der Debugger von ElixirLS manchmal, während er
startet, bevor Ihr Programm läuft (eine Race Condition in ElixirLS selbst): Editora startet ihn
einmal erneut, und die Debug-Konsole sagt das.

## ElixirLS installieren

Editora findet ElixirLS so, wie es auf der Karte **Elixir (ElixirLS)** unter **Einstellungen →
Debuggen** gesetzt ist (sein `debug_adapter.sh` oder der entpackte Release-Ordner), sonst in
seiner eigenen Installation, sonst in der ElixirLS-Erweiterung von VS Code. **Installieren…** auf der Karte
lädt ElixirLS 0.31.1 herunter, das auch der
[Sprachserver](/docs/lsp) von Elixir ist. ElixirLS braucht Elixir und Erlang in Ihrem `PATH`;
sein erster Start kompiliert es, was ein bis zwei Minuten dauert. Debian und Ubuntu
teilen Erlang in Pakete auf: Der Debugger braucht `erlang-debugger`, und der erste
Start braucht `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).
