---
title: "C#"
description: "csharp-ls, les tests C# au curseur, et le débogage de C# avec netcoredbg."
source: 766d1287bc0e
---

C# tire son intelligence du code de `csharp-ls`, exécute ses tests avec `dotnet test`, et
se débogue avec netcoredbg.

![Program.cs dans l’éditeur avec ses instructions de niveau supérieur, et la fenêtre d’outils Structure listant la classe Shelf avec ses membres WriteLine, ParseQuantity et Run](/screenshots/docs/lang-csharp.png "Un programme C# et son plan dans la fenêtre d’outils Structure.")

## Serveur de langage

Le serveur de langage de C# est `csharp-ls`. Editora le trouve dans le PATH ou l’installe
pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

## Exécution

Exécuter le fichier n’exécute pas les fichiers C#. Déboguez un programme C# comme décrit sous
[Débogage](#debugging), ou exécutez-le avec `dotnet run` dans le
[terminal](/docs/terminal).

## Tests

**Lancer le test au curseur** (`test.runAtCaret`) dans un projet de test (un projet qui utilise
`Microsoft.NET.Test.Sdk`, xUnit, NUnit ou MSTest, le `.csproj` le plus proche au-dessus du
fichier) exécute la méthode de test où se trouve le curseur, ou tous les tests de sa classe quand
le curseur est dans la classe mais dans aucun test. Il exécute `dotnet test` avec un
`--filter` sur le nom complet du test, dans le dossier du projet, après la même
question d’approbation que pour un build de débogage (voir ci-dessous). Sa sortie va dans la fenêtre
**Exécuter**. Le débogage d’un test est décrit sous [Débogage](#debugging).

## Débogage

C# se débogue avec [netcoredbg](https://github.com/Samsung/netcoredbg), le
débogueur .NET open source. **Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans le clavier
Emacs, F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou
**Déboguer le fichier** dans le menu contextuel de l’éditeur construit le programme avec
`dotnet build` dans la console de débogage, après qu’Editora a enregistré les fichiers C#
modifiés du projet, puis le débogue :

- **Dans un projet**, le `.csproj` le plus proche dans le dossier du fichier ou au-dessus (parmi
  plusieurs, celui qui porte le nom du dossier) est construit. MSBuild exécute les
  étapes de build propres au projet : le premier build vous demande donc
  d’[approuver le dossier](/docs/trusted-folders).
- **Un fichier `.cs` isolé** est construit et débogué comme une application .NET 10 basée sur un fichier.
  Le build qu’en fait le SDK lit les `Directory.Build.props` et
  `Directory.Build.targets` des dossiers au-dessus, qui sont aussi du code : il
  demande donc d’abord la même approbation.

Refuser la question d’approbation ne construit et n’exécute rien. Le programme tourne sur `dotnet` dans le dossier du projet, avec les arguments définis par
**Fichier : Exécuter avec des arguments…** ; sa sortie arrive dans la console de débogage. Une
exception que votre code ne gère pas l’arrête, comme dans Visual Studio : le
[point d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** est activé
par défaut, et **C#: all exceptions** s’arrête à chaque levée.

netcoredbg ne journalise pas lui-même les [logpoints](/docs/debugging-breakpoints#logpoints) : Editora les journalise donc ;
le programme fait une courte pause à chaque passage pendant que le message est écrit dans la
console de débogage.

**Déboguer le test au curseur** (`test.debugAtCaret`) dans un projet de test (un projet qui utilise
`Microsoft.NET.Test.Sdk`, xUnit, NUnit ou MSTest) exécute le test où se trouve le curseur,
ou tous les tests de sa classe quand le curseur est dans la classe mais dans aucun test,
sous `dotnet test` dans la console de débogage. L’hôte de test attend un débogueur,
netcoredbg s’y attache, et le test s’exécute sous le débogueur : ses
points d’arrêt s’arrêtent donc avec les valeurs du test. Un test est une méthode marquée `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` ou `[DataTestMethod]`, y compris
dans une classe de test imbriquée. Le projet est construit comme ci-dessus, après la même question
d’approbation. **Arrêter** termine l’exécution de `dotnet test`, tout comme fermer
l’onglet de la session ou la fenêtre, ou un attachement qui échoue ; **Redémarrer** exécute à nouveau le même
test.

S’attacher à un programme .NET en cours d’exécution n’est pas proposé ; une configuration
[launch.json](/docs/debugging-sessions#launchjson-configurations) `coreclr` peut s’attacher
par identifiant de processus.

## Installer netcoredbg

netcoredbg n’est pas fourni. Editora le trouve tel que défini sur la carte **C# (netcoredbg)**
de **Paramètres → Débogage**, sinon dans sa propre installation, sinon dans l’extension C#
libre pour les éditeurs compatibles VS Code (`muhammad-sammy.csharp`), sinon dans le
PATH. L’extension C# de Microsoft fournit un débogueur sous licence réservée aux
outils de Microsoft : Editora ne l’utilise donc pas. Le bouton **Installer…** de la carte télécharge
netcoredbg 3.2.0-1092 et vérifie sa somme de contrôle SHA-256 ; Samsung n’en construit aucune version pour
les Mac Intel. Le SDK .NET n’est pas installé par Editora ; il est cherché dans le PATH
et dans `~/.dotnet`, où le script d’installation de Microsoft le met.
