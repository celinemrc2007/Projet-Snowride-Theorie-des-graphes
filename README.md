# SnowRide

Projet de théorie des graphes ING2 : Aya ELAICH, Maria ELAIDI, Julie ISHAK, Céline MARCO.

Le domaine skiable est un graphe orienté : les points sont les sommets, les pistes et les remontées sont les arcs.

## Organisation

```
src/snowride/
    Main.java        point d'entrée de l'application
    modele/          le graphe : DomaineSkiable, Point, Liaison, Piste, Remontee, enums ; Compte, Historique
    fichiers/        ChargeurCsv (domaine, comptes) et JournalCsv (historique)
    algorithmes/     Moteur (itinéraires, fermetures), Capacite (débit), Multicritere (compromis)
    vue/             VueConsole : affichage
    controleur/      Console : sessions usager / gestionnaire, lecture des commandes
tests/snowride/
    Verification.java    banc de tests
data/
    comptes.csv          comptes des gestionnaires
    exemples/mini        mini-domaine du rendu 2
    exemples/capacite    mini-domaine + 2 remontées, avec une demande, pour l'étude de capacité
    tests/               données volontairement fausses, utilisées par les tests
```

## Compiler et lancer

Java 17 minimum, aucune bibliothèque externe. Depuis ce dossier :

```
mkdir out
javac -encoding UTF-8 --release 17 -d out src/snowride/*.java src/snowride/*/*.java tests/snowride/*.java
java -cp out snowride.Main
```

Sans argument, le domaine `data/exemples/capacite` est chargé. Pour un autre domaine : `java -cp out snowride.Main data/exemples/mini`

Pour lancer les tests : `java -cp out snowride.Verification`

Pour générer la javadoc : `javadoc -encoding UTF-8 -d doc -sourcepath src -subpackages snowride`

## Avec IntelliJ

Le projet est déjà configuré (`.idea` et `SnowRide_Code_Java.iml`).

1. File > Open : ouvrir le dossier SnowRide_Code_Java (pas le dossier src).
2. Si IntelliJ le demande, choisir un JDK 17 ou plus.
3. En haut à droite, choisir la configuration `SnowRide` (application) ou `Tests`, puis ▶.

## Sessions

Au lancement, on choisit une borne usager (sans compte) ou un poste gestionnaire
(identifiant et mot de passe de `data/comptes.csv`, 3 essais). Les sessions partagent le même domaine :
une fermeture faite par un gestionnaire est prise en compte tout de suite dans les recherches des usagers.
`deconnexion` revient au menu, `quitter` arrête le programme.

Comptes d'exemple : `chef.pistes` / `neige2026` et `resp.remontees` / `telesiege26`.

## Commandes

Taper `aide` dans le programme pour voir la liste. Les niveaux et types acceptent les minuscules.

Usager (et gestionnaire) :

- `ouvertes` : pistes et remontées ouvertes avec leurs caractéristiques
- `rapide S B` : trajet le plus rapide (P1)
- `trajet S B BLEU DUREE` : trajet avec un niveau maximal (P2)
- `glisse B 2 NOIR oui` : 2 descentes avec retour au départ (P3)
- `compromis C S` : tous les compromis entre durée, difficulté et nombre de remontées (extension F15) ; on peut ajouter un niveau maximal et des types exclus, comme pour `trajet`

Gestionnaire uniquement :

- `liste`, `fermer RB_R`, `ouvrir RB_R` : état des liaisons ; une fermeture affiche ses conséquences
- `historique`, `historique BS` : ouvertures et fermetures passées, avec date, heure et gestionnaire (extension F19)
- `impact BS`, `critiques` : effet d'une fermeture simulée, liaisons critiques (P4, P5)
- `domaines`, `domaine mini` : lister ou changer le domaine courant
- `capacites` : charge, taux de sollicitation et goulots des remontées
- `flot B S` : débit maximal de B vers S et coupe minimale
- `critiquesdebit` : skieurs/h perdus si on ferme chaque remontée
- `scenario doubler BS`, `scenario augmenter BS 1.5`, `scenario remplacer BS TELECABINE`
- `strategies` : compare les stratégies pour chaque goulot

## Fichiers CSV

UTF-8, séparateur `;`, en-tête obligatoire, pas de guillemets. Les champs qui ne concernent pas la liaison restent vides.

- `points.csv` : `id;nom;altitude;type`
- `liaisons.csv` : `id;depart;arrivee;longueur;ouverte;nature;type;niveau;neige;vitesse;attente;debit`
- `demande.csv` (facultatif) : `origine;destination;skieurs_h`
- `comptes.csv` : `identifiant;mot_de_passe`
- `historique.csv` (créé tout seul dans le dossier du domaine) : `date;gestionnaire;liaison;action`, avec une date ISO (`2026-12-01T09:30:00`) et une action `OUVERTURE` ou `FERMETURE`

Unités : mètres, minutes, m/s et skieurs/h.

## Capacité des remontées (évolution des besoins)

- Flot maximal par l'algorithme d'Edmonds-Karp. Les pistes ont une capacité illimitée, les remontées ont leur débit. La coupe minimale donne les remontées qui limitent le débit.
- Répartition de la demande sur les trajets les plus rapides, recalculée plusieurs fois (méthode des moyennes successives). Le temps d'une remontée augmente avec sa charge : fonction BPR jusqu'à 100 %, puis file d'attente sur une heure de pointe.
- Taux de sollicitation = charge / capacité : fluide sous 80 %, tendue de 80 à 100 %, saturée au-delà.

## Extensions

### F15 : recherche multicritère

Il n'y a souvent pas un seul meilleur trajet : le plus rapide peut passer par une noire, le plus facile peut demander plus de remontées.
`compromis` renvoie tous les trajets qu'aucun autre ne bat à la fois sur la durée, la difficulté (piste la plus dure du trajet) et le nombre de remontées.

Exemple sur le domaine capacite, de C vers S : `CB -> BS` en 12 min avec une bleue et 1 remontée, ou `CG -> GS` en 13,1 min sans aucune piste mais 2 remontées.

Algorithme de Martins (1984), une extension de Dijkstra : chaque point garde plusieurs étiquettes (durée, difficulté, remontées) au lieu d'une seule distance ; on les traite dans l'ordre (durée, puis difficulté, puis remontées) et on supprime celles qui sont dominées.
Un point garde au plus 5 × (R + 1) étiquettes (5 valeurs de difficulté, R remontées dans le domaine), d'où un temps en O(L · m · (L + log(L · m))) avec L = 5(R + 1).

### F19 : historique des ouvertures et fermetures

Chaque `fermer` ou `ouvrir` d'un gestionnaire est noté avec la date, l'heure et l'identifiant du gestionnaire, et ajouté à la fin de `historique.csv`.
L'historique est relu au chargement du domaine : il survit à l'arrêt du programme. Il sert de journal ; il ne modifie pas l'état d'ouverture chargé depuis `liaisons.csv`.
Pour repartir de zéro, il suffit de supprimer `historique.csv`.

## Limites

- Les mots de passe sont en clair : la sécurité n'est pas l'objet du projet.
- L'état des infrastructures (salle hors-sac fermée...) et la sauvegarde de l'état ne sont pas encore gérés.
- Les vitesses des pistes, les facteurs de neige, les débits typiques et la demande sont des hypothèses.
- `flot` et `critiquesdebit` traitent chaque demande séparément, sans partage de capacité entre demandes.
- Les itinéraires P1 et P2 n'utilisent pas encore l'attente due à la saturation.
- Le parcours de glisse optimise la durée pour un nombre fixé de descentes ; les objectifs de longueur ou de durée restent à faire.

## Références

- E. W. Dijkstra, *A note on two problems in connexion with graphs*, 1959.
- Cormen et al., *Introduction to Algorithms*, 4e édition, 2022 (parcours en largeur, flot maximal).
- E. Q. V. Martins, *On a multicriteria shortest path problem*, European Journal of Operational Research 16(2), 1984 (recherche multicritère).
- J. Edmonds et R. M. Karp, *Journal of the ACM*, 1972 (flot maximal).
- Y. Sheffi, *Urban Transportation Networks*, 1985 (affectation et fonction BPR).
