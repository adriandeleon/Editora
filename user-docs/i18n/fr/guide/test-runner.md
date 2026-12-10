---
title: Lanceur de tests
description: "Lancer et déboguer des tests depuis la gouttière ou la fenêtre Résultats des tests, avec des résultats en direct, la relance des échecs, et Java, Python, JavaScript, Go, Rust et d’autres frameworks."
source: 4c66ff6da0f9
---

Fait partie de [Outils de build](/docs/build-tools).

Lancer la tâche **test** d’un outil de build, depuis l’arborescence des tâches, la palette
(`test.run`) ou une icône de la gouttière, est intercepté et affiché dans une fenêtre d’outils dédiée, **Résultats
des tests** (`M-g e` dans le jeu de raccourcis Emacs), au lieu de seulement du texte brut dans la console. Le même
processus unique s’exécute toujours, et sa sortie brute s’affiche toujours dans la console Sortie.

La fenêtre affiche un en-tête d’état avec les nombres de tests réussis / échoués / ignorés, une barre de progression
et le temps écoulé, au-dessus d’une arborescence de suites et de tests. Sélectionner un test affiche son
message d’échec, sa trace de pile et sa sortie capturée dans le panneau de détail, avec des
**cadres de pile cliquables**. Un double-clic ou `Enter` sur un test mène à sa
source. Un clic droit sur une ligne de test propose **Aller au test**, **Relancer ce test**
et **Déboguer ce test** ; sur une ligne de classe, **Aller à la classe de test**, **Relancer cette
classe** et **Déboguer cette classe**. L’entrée de débogage apparaît là où le débogueur
Java est disponible. Les mêmes lignes s’exécutent depuis le clavier sur le test sélectionné :
`test.goToSelected`, `test.rerunSelected` et `test.debugSelected`. Les
boutons de filtre sont `test.togglePassed`, `test.toggleFailed` et
`test.toggleSkipped`, `test.toggleFollow` garde le résultat le plus récent en vue, et
`test.findInOutput` cherche dans la sortie du test sélectionné. La sortie, le message d’échec et la trace de pile d’un test sont
conservés jusqu’à 200 000 caractères ; au-delà, le début et la fin sont affichés, avec
une ligne entre les deux qui indique combien a été omis.

Les résultats sont analysés selon l’outil : Maven et Gradle lisent les rapports XML JUnit au fur et à mesure qu’ils
sont écrits (un `<reportsDirectory>` Surefire ou Failsafe propre au pom, ou
à son parent, est lu aussi), Go utilise `go test -json`, npm lit TAP quand le
reporter en émet, et Cargo analyse la sortie de libtest. Pour `node --test`, Résultats des tests lit aussi
la sortie par défaut propre à node:test, si bien que `"test": "node --test"` remplit l’arborescence sans
option de reporter. Dans une sortie TAP, un bloc `describe` est un groupe, pas un test en échec,
et un échec affiche son erreur et sa pile.

Un fichier de test que *Exécuter le fichier* ou *Lancer le test au curseur* exécute sous son propre lanceur
remplit aussi Résultats des tests, tandis que la console Exécuter affiche le rapport habituel du lanceur :

| Lanceur | Comment Résultats des tests le lit |
| --- | --- |
| Jest | `--json --outputFile`, à la fin de l’exécution |
| Vitest | son reporter `json` à côté de celui par défaut, à la fin de l’exécution |
| Deno | `deno test --junit-path`, à la fin de l’exécution |
| RSpec | `--format json --out` à côté du format de console que nomme votre `.rspec` (sinon `progress`), à la fin de l’exécution |
| Minitest, `bin/rails test` | la console détaillée (`-v`), test par test |
| PHPUnit | `--log-junit`, à la fin de l’exécution |
| ExUnit | `mix test --trace`, test par test |
| `dart test`, `flutter test` | `--file-reporter json:`, à la fin de l’exécution |
| GoogleTest | `--gtest_output=xml:`, à la fin de l’exécution |
| Catch2 | son reporter XML à côté de celui de la console (Catch2 2 : le reporter XML seul), à la fin de l’exécution |
| doctest | son reporter XML, à la fin de l’exécution (la console en dit peu) |

Une ligne ouvre son test là où il a échoué, sinon là où il est déclaré. **Relancer les tests
échoués** et **Relancer ce test** restreignent l’exécution du fichier avec le filtre propre au
lanceur : `-t` pour Jest et Vitest, `--filter` pour Deno et PHPUnit, `--example`
pour RSpec, `-n` pour Minitest, `--only test:` pour ExUnit, `--name` pour Dart,
`--gtest_filter` pour GoogleTest, une spécification de test pour Catch2 et `--test-case` pour
doctest. Un programme de test C ou C++ est recompilé avant elles
([C & C++](/docs/c-cpp#tests)).
*Exécuter le fichier* sur un fichier de test Dart lance `dart test` (`flutter test` dans un
paquet Flutter). Les tests sbt, Mill et Scala CLI ne sont pas encore
lus : leur sortie reste dans la console Sortie. Quand aucun format structuré n’est disponible, la
fenêtre le signale et renvoie à la console Sortie.

Pour une exécution JVM sans filtre, Editora parcourt d’avance les sources de test du projet et
**pré-remplit en grisé toute la liste attendue**, faisant passer chaque entrée au vert ou au
rouge à mesure que les résultats arrivent, si bien qu’une longue exécution se lit comme une barre de progression plutôt que comme des classes
qui apparaissent déjà terminées. Les tests paramétrés et dynamiques sont exclus de ce
pré-remplissage, puisque leurs identifiants de cas sont générés à l’exécution.

![La fenêtre d’outils Résultats des tests après une exécution Maven : 9 tests sur 9 réussis avec une barre entièrement verte et 2,0 s, un champ de filtre, l’arborescence des méthodes de ShelfTest, chacune cochée avec sa durée, et le résumé de l’exécution à droite : 9 réussis, 0 échoué, 0 ignoré](/screenshots/docs/test-results.png "Résultats des tests après une exécution de tests Maven : les nombres dans l’en-tête, chaque test dans l’arborescence.")

Un test que Surefire a relancé (`rerunFailingTestsCount`) affiche ses nouvelles tentatives : un
test qui a réussi lors d’une nouvelle tentative est marqué **instable ×n**, un test qui a échoué à chaque tentative
**réessayé ×n**, et le panneau de détail contient la trace de chaque tentative. Un filtre qui
ne correspond à rien, comme un `-Dtest=` tapé à la main dans *Exécuter personnalisé…*, affiche
*Aucun test ne correspond au filtre — rien n’a été exécuté* plutôt qu’un build en échec.

Les classes et méthodes de test JUnit reçoivent aussi une **icône d’exécution dans la gouttière** (avec une
info-bulle qui nomme ce qu’elle exécute), et le menu contextuel d’un fichier de test propose **Lancer
les tests** pour toute la classe. `test.runAtCaret` et `test.runClassAtCaret` font la
même chose depuis le clavier (`test.debugClassAtCaret` débogue la classe), et `test.rerun`, `test.rerunFailed` et `test.stop`
pilotent l’exécution. Ces icônes JUnit de la gouttière nécessitent un projet Maven ou Gradle
détecté. Les fichiers de test Kotlin et Groovy les reçoivent aussi : un test JUnit en Kotlin peut
avoir un nom entre accents graves (``fun `adds a book`()``), les méthodes de fonctionnalité d’une spécification Spock
(`def "adds a book"()`) sont des tests, et une spec Kotest (`StringSpec`,
`FunSpec`, `DescribeSpec` et les autres styles de spec) s’exécute comme une classe entière (voir
[Tests Kotlin](/docs/kotlin#tests) et [Tests Groovy](/docs/groovy#tests)).
Les fichiers de test Python reçoivent les leurs, une par test (voir
[Tests Python](#python-tests)). Un fichier de test JavaScript ou TypeScript a un seul ▶ pour
tout le fichier, qui l’exécute sous Jest, Vitest, Deno ou `node --test` (voir
[Tests JavaScript et TypeScript](/docs/javascript-typescript#tests)) ; ses
résultats peuvent être relancés un test à la fois ou seulement pour les échecs.

**Lancer le test au curseur** (`test.runAtCaret`) lance aussi un seul test dans les autres fichiers
de test qu’Editora débogue au curseur, sans le débogueur : il exécute le fichier comme le fait
*Exécuter le fichier*, restreint au test où se trouve le curseur (tout le fichier quand le
curseur n’est dans aucun). C’est un test Go (`-test.run`), un `#[test]` Rust (son chemin,
exactement), un `test` ou un `group` Dart (`dart test --plain-name`), un test
`node:test` (`--test-name-pattern`, dans Résultats des tests), un test Deno, un test Jest ou Vitest,
un exemple RSpec (`rspec file:line`), un test Minitest (`bin/rails test file:line`
dans une application Rails, sinon `-n`), un test PHPUnit (`--filter`), un test
ExUnit (`mix test file:line`) et un test C# (`dotnet test --filter`). Sa sortie
va là où va celle d’*Exécuter le fichier* : la console Exécuter, et Résultats des tests pour chacun
de ces lanceurs sauf Go, Rust et C#.

Les tests des **classes imbriquées** ont leurs propres icônes : une méthode dans une classe JUnit
`@Nested`, ou dans une classe de test imbriquée statique, reçoit un ▶, tout comme
la classe imbriquée elle-même. Exécuter et Déboguer désignent la classe imbriquée par
`Outer$Inner`, si bien que seuls les tests de cette classe s’exécutent. Une classe dont tous les tests se trouvent dans
des classes imbriquées est marquée de la même façon.

**Déboguer le test au curseur** (`test.debugAtCaret`) et le menu contextuel des résultats de tests
lancent la méthode ou la classe JUnit sélectionnée par Maven ou Gradle avec sa JVM
suspendue, puis y attachent automatiquement le débogueur Java d’Editora. Cela nécessite le
même adaptateur de débogage Java que le débogage Java ordinaire. Avec Maven, Editora choisit un
port de bouclage libre avant le lancement, le passe dans `-Dmaven.surefire.debug`,
et s’attache dès que la JVM forkée écoute dessus, car Surefire 3 n’imprime
la bannière JDWP « Listening for transport » qu’une fois le test exécuté. Pendant
l’attente, l’en-tête de Résultats des tests affiche *Débogage : en attente de l’ouverture du
port N par la JVM de test…*, et **Débogage : Arrêter** (`debug.stop`) met fin à l’exécution Maven avant qu’une session n’existe. Après
60 s sans écoute, l’état le signale et renvoie à la fenêtre Sortie. Un
fork supplémentaire de la même exécution (plusieurs forks, des relances) est attaché une fois le
premier terminé ; les forks sont débogués un par un. La JVM de test imprime une
ligne « Debugger failed to attach: handshake failed » dans la console Sortie : c’est
la vérification de port d’Editora, pas une erreur. Gradle garde sa propre bannière. Dans un fichier de test JavaScript ou TypeScript,
Déboguer le test au curseur débogue le test au curseur sous son lanceur (voir
[Déboguer JavaScript et TypeScript](/docs/javascript-typescript#debugging)). Dans un fichier de test Go, il débogue la
fonction de test au curseur sous Delve, et dans une fonction Rust `#[test]`, ce
seul test sous CodeLLDB (voir [Déboguer Go](/docs/go#debugging) et
[Déboguer Rust](/docs/rust#debugging)).

## Testcontainers

Les tests JUnit qui utilisent [Testcontainers](https://testcontainers.com) n’ont besoin de rien
de la part d’Editora au-delà de ce dont a besoin n’importe quel test Maven ou Gradle : l’outil de build les exécute,
Testcontainers démarre leurs conteneurs, et Résultats des tests, le ▶ de la gouttière et
Lancer et Déboguer le test au curseur fonctionnent comme pour n’importe quel autre test. Ce dont ils ont besoin,
c’est d’un moteur de conteneurs que Testcontainers peut joindre : Docker, ou Podman avec son socket
d’API activé (`systemctl --user enable --now podman.socket` sous Linux).

La JVM de test reçoit l’environnement d’Editora, avec le `PATH` de votre shell de connexion ajouté,
mais pas les autres variables que définissent les fichiers de démarrage de votre shell. Lancé depuis un
terminal, Editora transmet `DOCKER_HOST` et les autres variables `TESTCONTAINERS_`.
Lancé depuis le bureau, il ne les a pas, si bien qu’un socket Podman défini uniquement
dans `DOCKER_HOST` n’est pas trouvé. Mettez plutôt le socket dans `~/.testcontainers.properties`,
que Testcontainers lit quelle que soit la façon dont la JVM a été lancée :

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Mettez votre propre identifiant d’utilisateur à la place de `1000` (`id -u`). Docker Desktop, et le
socket propre de Docker sous Linux, ne demandent aucun paramètre.

La première exécution télécharge chaque image, ce qui peut prendre un moment. Testcontainers journalise le
téléchargement et le démarrage du conteneur via SLF4J, si bien qu’un `slf4j-simple` de portée test
les affiche dans la console Sortie, pendant que Résultats des tests attend le premier
résultat. Marquez la classe `@Testcontainers(disabledWithoutDocker = true)` pour
qu’elle soit ignorée, plutôt qu’en échec, sur une machine où aucun moteur ne tourne.

![Résultats des tests après une exécution Maven de ShelfTest, dont les tests utilisent PostgreSQL dans un conteneur : 1 test sur 7 en échec, 5 réussis, 1 échoué et 1 ignoré. Le test en échec est sélectionné, et le panneau de détail affiche son assertion, 0.00 attendu mais 0 obtenu. L’éditeur au-dessus montre la classe @Testcontainers et son champ PostgreSQLContainer.](/screenshots/docs/test-results-testcontainers.png "Une classe de test Testcontainers dans Résultats des tests : le conteneur démarre une fois, puis le résultat de chaque test s’affiche.")

`samples/tests/testcontainers/` dans l’arborescence des sources est un projet Maven dont les tests
s’exécutent ainsi contre PostgreSQL.

## Tests Python

Les tests Python n’ont besoin d’aucun outil de build. Un fichier de test (`test_*.py` ou `*_test.py`) reçoit
un ▶ sur chaque test que pytest collecterait : chaque fonction `test`, chaque classe nommée
`Test…` ou dérivée de `unittest.TestCase`, et chacune de ses méthodes `test`.
La première ligne reçoit un ▶ de plus, **Lancer les tests de ce fichier**. Exécuter le fichier
(`file.run`) sur un fichier de test exécute ses tests au lieu du fichier. Le menu
contextuel propose **Lancer ce test** ou **Lancer les tests**, et **Lancer le test au curseur**
(`test.runAtCaret`) et **Lancer la classe de test au curseur** (`test.runClassAtCaret`)
fonctionnent depuis le clavier. **Lancer les tests** (`test.run`) lance tous les tests du
projet quand un fichier Python est au premier plan, ou quand aucun outil de build n’est trouvé et que la
racine du projet a un `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` ou `conftest.py`.

Les tests s’exécutent avec le même Python qu’Exécuter (voir
[Scripts Python](/docs/python#running)), avec la racine du projet et son
dossier `src/` dans `PYTHONPATH` :

- **Avec pytest** installé pour ce Python, Editora lance `python -m pytest`
  depuis la racine du projet (le dossier du fichier quand il n’y a pas de projet) et lit
  son rapport XML JUnit dans Résultats des tests. Les emplacements d’échec comme
  `tests/test_cart.py:14` sont cliquables.
- **Sans pytest**, les tests écrits avec `unittest.TestCase` s’exécutent avec le
  `python -m unittest` propre à Python, depuis le dossier du fichier de test (une exécution de tout le projet
  depuis le dossier `tests` du projet, sinon sa racine), et la ligne d’état le
  signale. Leurs résultats remplissent Résultats des tests au fur et à mesure de leur impression.
- **Sinon**, la ligne d’état nomme le Python et indique comment y installer pytest,
  par exemple `.venv/bin/python -m pip install pytest`.

La sortie de la commande s’affiche dans la console **Exécuter**, qui commence par la
ligne de commande ; Arrêter, là ou dans Résultats des tests, arrête les tests. **Relancer les tests
échoués** (`test.rerunFailed`) ne lance que les tests qui ont échoué, et
**Relancer ce test**, **Aller au test** et **Relancer les tests** (`test.rerun`) fonctionnent comme
pour JUnit ; **Relancer la dernière** dans la fenêtre Exécuter répète aussi l’exécution des tests.
**Déboguer ce test** et Déboguer le test au curseur sont décrits sous
[Débogage](/docs/debugging). Avec le lanceur de tests désactivé, les tests Python
s’exécutent toujours, dans la console Exécuter seulement.

Activez ou désactivez toute la fonctionnalité sous **Paramètres → Outils de build**
(`view.toggleTestRunner`). Elle est désactivée en [mode interface simple](/docs/workspace).

## Couverture de code

Editora affiche la couverture que mesurent vos propres outils : il lit les rapports qu’ils
écrivent, et **Exécuter les tests avec couverture** peut leur en faire écrire un. Chaque fichier que couvre un rapport
reçoit une fine bande dans la gouttière, avant les barres de modification Git :

- **vert** : les tests ont exécuté la ligne ;
- **ambre** : la ligne a été exécutée, mais certaines de ses branches ne l’ont jamais été ;
- **rouge** : les tests n’ont jamais exécuté la ligne.

Survolez une bande pour voir ce qu’elle signifie. La barre d’état affiche la part de
lignes couvertes du fichier, comme **Couverture 82 %**. Son info-bulle donne les nombres, et
un clic dessus mène à la ligne rouge ou ambre suivante
(**Couverture : Aller à la ligne non couverte suivante**, `coverage.nextUncoveredLine`,
en revenant au début à la fin).

Editora cherche les rapports dans le dossier du projet, et dans chaque dossier juste
en dessous (un module Maven, un sous-projet Gradle, un paquet d’un monorepo), là où
les outils courants les écrivent par défaut :

| Format | Écrit par | Cherché dans |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart et Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| XML Cobertura | coverage.py (`coverage xml`, `pytest --cov-report=xml`), le reporter cobertura de Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| XML JaCoCo | Maven et Gradle avec JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Profil de couverture Go | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Plusieurs rapports sont combinés : une ligne compte comme exécutée si un rapport quelconque dit qu’elle
l’a été. Les chemins relatifs d’un rapport appartiennent au dossier pour lequel il a été écrit (le
module ou le paquet dont le `coverage/` ou le `target/` le contient) : un chemin LCOV est un fichier de ce
dossier, et un chemin JaCoCo, Cobertura ou Go ne correspond qu’aux fichiers sous ce
dossier. Ainsi, les `src/index.ts` de deux paquets gardent chacun leur couverture. Un profil Go
nomme les fichiers par chemin d’import, et Editora fait correspondre ces chemins aux fichiers à l’aide du
module de `go.mod`.

Les rapports sont recherchés à nouveau quand une exécution de tests se termine, quand la fenêtre revient
au premier plan, quand vous changez d’onglet (au plus toutes les quelques secondes), et avec
**Couverture : Recharger** (`coverage.reload`), qui indique aussi ce qu’il a trouvé. Un
rapport qui n’a pas changé n’est pas relu. Un projet sur un autre ordinateur (par
SSH) est examiné une fois à son ouverture ; ensuite, seulement quand une exécution de tests se termine et
avec **Couverture : Recharger**, car chaque recherche là-bas coûte un aller-retour par emplacement. Une recherche
lit au plus 256 Mo de rapports, chacun d’au plus 128 Mo. Les bandes suivent les lignes que vous
insérez ou supprimez, et restent sur ces lignes quand vous enregistrez. Une ligne que vous avez tapée après
le rapport n’a pas de bande. Une fois que vous enregistrez un fichier plus récent que le rapport, ses
bandes s’estompent jusqu’à la prochaine exécution des tests.

### Exécuter les tests avec couverture

**Exécuter les tests avec couverture** (`test.runWithCoverage`, dans **Exécuter → Build**) lance les
tests du projet par son outil de build en mesurant la couverture, sans rien
changer au projet. Leurs résultats remplissent Résultats des tests comme d’habitude, et la gouttière
affiche la couverture à la fin de l’exécution, même quand Résultats des tests est désactivé ou occupé par
une autre exécution.

| Outil de build | Comment | Rapport |
|---|---|---|
| Maven | JaCoCo nommé en entier autour de `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 ou plus récent) | JaCoCo appliqué par un script d’initialisation qu’Editora écrit dans son dossier de configuration, pour chaque projet doté du plugin Java | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, que Jest accepte | `coverage/lcov.info` |

- **Maven avec des tests en échec** écrit quand même le rapport : l’exécution continue jusqu’à
  `jacoco:report` après un test en échec. Résultats des tests affiche les échecs, lus
  dans les rapports de Surefire, même si Maven lui-même se termine par BUILD SUCCESS.
- **Vitest** n’écrit du LCOV que lorsque sa configuration le demande :
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Les autres outils** ne peuvent pas le faire sans modifier le projet, et la commande le signale.
  Pour Cargo, `cargo llvm-cov --lcov --output-path lcov.info` écrit un rapport
  qu’Editora lit.
- **Python :** lancez pytest avec pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle sur un hôte distant** n’est pas proposé, puisque le script d’initialisation se trouve sur cette
  machine.
- **Couverture désactivée :** la commande vous demande d’abord de l’activer.

Désactivez la couverture sous **Paramètres → Outils de build → Afficher la couverture de code**, ou avec
**Couverture : Activer/désactiver la couverture** (`coverage.toggle`). La couverture nécessite un
projet ouvert, et un rapport enregistré ailleurs n’est pas trouvé.
