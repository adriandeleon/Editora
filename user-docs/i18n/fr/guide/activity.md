---
title: Activité
description: "L’onglet Activité : ce qu’Editora exécute et ce que cela coûte (sa propre mémoire et son CPU, les programmes qu’il a lancés, le travail en arrière-plan et le temps des extensions), et comment les arrêter, les redémarrer ou les annuler."
source: f0abc598c7d3
---

**`View: Activity`** (**Affichage : Activité**, dans le menu Outils à côté de
Doctor, et dans la palette de commandes) ouvre un onglet qui montre ce
qu’Editora exécute en ce moment et ce que coûte chaque partie. Un clic sur
l’indicateur d’activité de la barre d’état l’ouvre aussi.

Utilisez-le quand Editora semble lent, que les ventilateurs s’emballent ou
qu’un serveur de langage paraît bloqué : il vous dit si le coût vient d’Editora
lui-même, d’un serveur de langage qui réindexe, d’un build, d’un programme du
terminal ou d’une extension. [Doctor](/docs/doctor) répond à une autre
question : vos outils sont-ils installés et configurés ?

L’onglet se met à jour toutes les 2 secondes tant que c’est l’onglet affiché.
Quand il est fermé, caché derrière un autre onglet, ou que sa fenêtre est
réduite, il ne mesure rien.

![L’onglet Activité : des cartes pour CPU, Mémoire, Heap, retard du thread de l’interface, ramasse-miettes, threads et tampons en haut, les trois premières au-dessus d’une courbe de leurs deux dernières minutes ; les boutons Arrêter, Redémarrer, Annuler la tâche et Copier le rapport ; la liste montre les programmes lancés par Editora, avec Editora lui-même et le bash d’un terminal, déplié jusqu’au sleep 600 qu’il exécute, chacun avec son icône, PID, CPU, mémoire et temps, avec une barre sous CPU et Mémoire ; la fenêtre d’outils Terminal en dessous exécute sleep 600](/screenshots/docs/activity.png "Activité avec un terminal ouvert : bash compte le sleep qu’il a lancé, et se déplie pour le montrer.")

## Les chiffres du haut

Chaque chiffre est une carte. **CPU**, **Mémoire** et **Retard du thread de
l’interface** tracent leurs deux dernières minutes à côté du nombre, si bien
qu’une hausse ou un pic se voit d’un coup d’œil ; **Heap** montre une barre de
son taux de remplissage.

- **CPU** : l’activité d’Editora, en pourcentage d’un cœur (200 % équivaut à
  deux cœurs).
- **Mémoire** : toute la mémoire que détient le processus Editora (le heap,
  plus le runtime Java, le pipeline graphique et les bibliothèques natives).
- **Heap** : la mémoire qu’utilise le code Java d’Editora, sur le maximum
  autorisé.
- **Retard du thread de l’interface** : le retard avec lequel l’interface
  répond, avec en dessous le pire retard des 10 dernières secondes. Quelques
  millisecondes, c’est normal ; un retard perceptible apparaît ici en
  centaines. **Copier le rapport** donne aussi le plus long depuis l’ouverture
  de l’onglet.
- **Ramasse-miettes** : le temps passé à libérer de la mémoire pendant la
  dernière minute. Des secondes ici signifient en général que le heap est
  presque plein.
- **Threads** et **Tampons** : le nombre de threads, et la mémoire hors du heap
  (l’index de recherche est lu depuis le disque de cette façon).

Une carte passe à l’orange quand son chiffre mérite un coup d’œil et au rouge
quand il pose problème : un retard du thread de l’interface de 100 ms (rouge à
une demi-seconde) dans les 10 dernières secondes, un heap plein à 85 % (rouge à
95 %), ou une seconde de ramasse-miettes dans la dernière minute (rouge à cinq).

## Votre attention cette semaine

Dès que vous avez utilisé l’ADE, une rangée de cartes sous les chiffres compte
la part de votre attention que ses sessions ont prise cette semaine, avec sous
chacune le chiffre de la semaine dernière :

- **Vous ont sollicité** : combien de fois une session s’est arrêtée pour vous
  demander quelque chose : une autorisation, une question ou un plan à approuver.
- **Vous ont attendu** : combien de temps les sessions ont attendu ces
  réponses, au total.
- **Tours arrêtés** et **Rembobinages** : les tours que vous avez arrêtés en
  cours d’exécution, et les fois où vous avez ramené une session à un prompt
  antérieur.
- **Non vérifiés** : les tours qui ont modifié du code sans lancer de
  vérification ensuite.
- **Semblaient bloqués** : les tours qui ont tourné en rond.

Moins, c’est mieux : le même travail en vous demandant moins. Les comptes sont
conservés sur cet ordinateur uniquement, un petit fichier par semaine dans le
dossier `attention` du dossier des paramètres d’Editora, et rien n’est envoyé.
Les fichiers de plus de 26 semaines sont supprimés.

## La liste

**Programmes lancés par Editora** liste Editora lui-même et chaque programme
qu’il exécute : serveurs de langage, adaptateurs de débogage, shells du
terminal, configurations d’exécution, builds, agents et surveillances de
fichiers. Chaque ligne indique le type de programme et son dossier de projet,
avec le CPU, la mémoire et la durée d’exécution. Une icône indique le type de
programme de chaque ligne, et une barre sous CPU et Mémoire montre quelles
lignes coûtent le plus. Une ligne compte les programmes
qu’il a lancés à son tour (jdtls, par exemple, est un script qui lance Java) ;
dépliez-la pour les voir.

**Non suivis par Editora** n’apparaît que lorsqu’Editora a un processus enfant
qu’il n’a pas lancé par son registre de processus. Ceux-là ne sont pas arrêtés
quand Editora se ferme. Si l’un d’eux reste listé, signalez-le avec **Copier le
rapport**.

**Sur d’autres machines** liste les programmes qui tournent via SSH, dans un
conteneur ou dans WSL. Ils n’ont pas de chiffres de CPU ni de mémoire.

**Travail en arrière-plan** liste ce que chaque fenêtre fait en arrière-plan
(une recherche, une installation, une liste de tâches Gradle), avec la durée
écoulée.

**Extensions** liste chaque extension en cours d’exécution avec le nombre de
ses appels qu’Editora a chronométrés, le plus lent, le temps total et les
éventuels échecs. Les extensions partagent la mémoire d’Editora, donc seul leur
temps peut être affiché, pas leur mémoire. Le chronométrage commence la première
fois que vous ouvrez l’onglet.

## Agir sur une ligne

Sélectionnez une ligne, puis utilisez les boutons au-dessus de la liste, son
menu contextuel ou la palette de commandes :

| Action | Commande | S’applique à |
| --- | --- | --- |
| **Arrêter** | `activity.stopSelected` | Un programme lancé par Editora, avec les programmes qu’il a lancés. Les terminaux, exécutions, builds et agents demandent d’abord confirmation, car les arrêter peut faire perdre du travail. |
| **Redémarrer** | `activity.restartSelected` | Un serveur de langage. |
| **Annuler la tâche** | `activity.cancelSelected` | Un travail en arrière-plan qui peut être annulé. |
| **Copier la ligne de commande** | `activity.copyCommandLine` | N’importe quel processus. |
| **Copier le rapport** | `activity.copyReport` | Tout l’onglet, sous forme de texte pour un rapport de bogue. |

![La question Arrêter au-dessus de l’onglet Activité, avec bash sélectionné : Arrêter « bash » et les programmes qu’il a lancés ? Tout ce qu’il n’a pas enregistré est perdu. Annuler et un bouton Arrêter rouge](/screenshots/docs/activity-stop.png "Arrêter sur un terminal demande d’abord ; Annuler le laisse tourner.")
