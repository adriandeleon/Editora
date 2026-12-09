---
title: "Go"
description: "gopls, l’exécution des programmes et des tests Go, et le débogage de Go avec Delve : goroutines, tests et core dumps."
source: 56b0e4955184
---

Go tire son intelligence du code de `gopls`, s’exécute et se teste avec la commande `go`,
et se débogue avec Delve.

## Serveur de langage

Le serveur de langage de Go est `gopls`. Editora le trouve dans le PATH ou l’installe
pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

## Exécution

**Exécuter le fichier** (`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) exécute un fichier Go qui a
`package main` et une `func main()`. Editora enregistre le fichier, et les autres fichiers Go
modifiés du module, puis construit le programme avec `go build` dans son dossier
de cache et l’exécute dans le dossier du fichier :

- Un fichier d’un module (un `go.mod` dans son dossier ou au-dessus) construit son
  **paquet**, comme le fait `go run .`.
- Un fichier hors de tout module est construit seul, comme le fait `go run file.go`.

La commande de build et la sortie du programme s’affichent en continu dans la fenêtre **Exécuter**.
**Fichier : Exécuter avec des arguments…** (`file.runWithArgs`) demande les arguments
du programme ; ils sont gardés pour ce fichier et utilisés par chaque Exécuter le fichier ultérieur.
**Relancer la dernière** le reconstruit et l’exécute à nouveau. Les builds Go ne vous demandent pas
d’[approuver le dossier](/docs/trusted-folders). Un fichier sur un
[hôte distant](/docs/remote) ne s’exécute pas.

## Tests

Dans un fichier `_test.go`, **Lancer le test au curseur** (`test.runAtCaret`) construit le
binaire de test du paquet (`go test -c`) et exécute la fonction de test où se trouve le curseur
(`-test.run ^Name$ -test.v`), ou tous les tests du paquet quand le curseur
est hors d’une fonction de test. Une fonction `Benchmark…` s’exécute seule comme benchmark
(`-test.run ^$ -test.bench ^Name$`). Sa sortie va dans la fenêtre Exécuter.
**Relancer la dernière** exécute à nouveau le même test. Exécuter le fichier sur un fichier `_test.go` exécute
les tests du paquet.

**Lancer les tests** (`test.run`) dans un module Go exécute `go test -json ./...` et remplit
la fenêtre [Résultats des tests](/docs/test-runner), où les tests échoués
peuvent être relancés. Le débogage d’un test est décrit sous [Débogage](#debugging).

## Débogage

Go se débogue avec [Delve](https://github.com/go-delve/delve), le débogueur
qu’utilise l’extension Go de VS Code. Déboguez un fichier Go avec **Débogage : Démarrer / Continuer**
(`debug.start` : `C-c C-d d` dans le clavier Emacs, F5 dans les claviers VS Code, CUA et
Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA), ou avec
**Déboguer le fichier** dans le menu contextuel de l’éditeur :

- Un fichier d’un module (un `go.mod` dans son dossier ou au-dessus) débogue son
  **paquet**, comme `go run .` l’exécute.
- Un fichier hors de tout module est débogué seul, comme `go run file.go` l’exécute.
- Dans un fichier `_test.go`, Déboguer et **Déboguer le test au curseur**
  (`test.debugAtCaret`) exécutent seule la fonction de test où se trouve le curseur
  (une fonction `Benchmark…` s’exécute seule comme benchmark), et tous les tests du
  paquet quand le curseur est hors d’une fonction de test.

**Redémarrer** exécute à nouveau le même programme ou le même test, où que soit alors le curseur.
Les arguments définis par **Fichier : Exécuter avec des arguments…** (`file.runWithArgs`)
sont passés au programme, ou au binaire de test.

Delve construit lui-même le programme, sans optimisations, avec le `go` qu’exécute
l’[outil de build Go](/docs/build-tools). Il construit à partir des fichiers sur le disque :
Déboguer et Redémarrer enregistrent donc d’abord les fichiers Go modifiés du paquet. Son build va dans
le dossier temporaire, si bien qu’aucun fichier `__debug_bin` ne reste dans votre paquet. La
sortie du programme arrive dans la console de débogage.

- **Les points d’arrêt** acceptent conditions, nombres de passages et messages de journal. Une ligne qui
  ne contient qu’un commentaire n’en accepte aucun.
- **Le pas à pas**, **Variables**, **les Espions**, les valeurs au survol et les valeurs en ligne
  fonctionnent. Une struct, une slice ou une map se déplie en ses champs ou éléments.
- **Les goroutines sont des threads.** La liste des threads de la pile d’appels et la
  [vue Threads](/docs/debugging-threads#threads-view) nomment chacune, comme
  `[Go 6] main.restock.func1`. Delve liste au plus 1024 goroutines. Voir
  [Goroutines](#goroutines) pour savoir lesquelles sont listées.
- **Un panic** arrête le programme là où il s’est produit. Delve le fait de lui-même :
  Go n’a donc pas de [points d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints) à choisir.

![restock.go en pause à la ligne 16, restocked++, dans une goroutine que lance restock, avec des valeurs en ligne sur les lignes au-dessus, et la fenêtre Débogage en dessous : la vue Threads listant les goroutines du programme, comme [Go 1] sync.runtime_SemacquireWaitGroup, celles de runtime.gopark et la main.restock.func1 suspendue, Variables avec w, mu, restocked et wg, et la sortie du programme dans la console](/screenshots/docs/debug-go-goroutines.png "Un programme Go arrêté dans une goroutine : chaque goroutine est un thread dans la vue Threads.")

[Attacher à un processus](/docs/debugging-sessions#attach-to-process) attache Delve à un programme Go qui est
déjà en cours d’exécution, sous Linux et macOS. Arrêter laisse ce programme tourner.
[S’attacher à un Delve distant](/docs/debugging-sessions#attach-to-a-remote-go-program) débogue un programme Go
sous le serveur sans interface de Delve (`dlv debug --headless --listen=:2345`) sur une autre machine ou dans un
conteneur, tout comme une configuration launch.json `go` avec `"mode": "remote"`.
[Ouvrir un core dump](/docs/debugging-sessions#opening-a-core-dump) ouvre dans Delve le core qu’un programme Go planté
a laissé.

### Goroutines

La vue Threads liste les goroutines de votre programme. Celles propres au runtime, comme
les workers du ramasse-miettes, le finaliseur et le scavenger, sont omises.
Une goroutine lancée sous des étiquettes pprof (`pprof.Do`) les montre dans son nom :
`[Go 20 job:resize-0] main.worker`.

Un clic droit dans la vue Threads propose :

- **Masquer les goroutines du runtime** (`debug.toggleRuntimeGoroutines`) : décochez-le pour
  lister à nouveau les goroutines du runtime.
- **Filtrer les goroutines…** (`debug.filterGoroutines`) : ne lister que les goroutines
  que garde le propre filtre de Delve, comme `-with label job=*`,
  `-without go runtime.*` ou `-with user`. Vide liste toutes les goroutines.

Les deux s’appliquent aussitôt au programme en cours et sont gardés. Un filtre peut omettre
la goroutine sur laquelle le programme s’est arrêté.

**Goroutines Go** dans **Paramètres → Débogage** contient les mêmes choix :
**Masquer les goroutines du runtime** (activé), **Étiquettes pprof dans les noms** (`*` pour toutes les
étiquettes, ou les clés à afficher, comme `job, region` ; vide n’en affiche aucune, à partir de la
session suivante) et **Filtre de goroutines**.

## Installer Delve

Delve n’est pas fourni. Editora trouve `dlv` tel que défini sur la carte **Go (Delve)** de
**Paramètres → Débogage**, sinon dans le PATH, sinon là où `go install` le met
(`$GOBIN`, `$GOPATH/bin` ou `~/go/bin`), si bien qu’un Delve installé pendant qu’Editora tourne
est trouvé aussi. Le bouton **Installer…** de la carte exécute
`go install github.com/go-delve/delve/cmd/dlv@latest`, qui demande Go. Sans
Delve, Déboguer indique *Delve (dlv) est introuvable* et comment l’obtenir. L’interrupteur de la carte,
**Activer le débogage Go (Delve)**, est activé par défaut, et
[Doctor](/docs/doctor) vérifie la présence de Delve.
