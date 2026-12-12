package snowride.controleur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import snowride.fichiers.ChargeurCsv;
import snowride.fichiers.JournalCsv;
import snowride.modele.*;
import snowride.algorithmes.*;
import snowride.vue.VueConsole;

/**
 * Controleur de l'application en mode console.
 *
 * <p>Il simule plusieurs sessions sur le meme domaine : une borne usager (sans compte)
 * ou un poste gestionnaire (avec identifiant et mot de passe). Toutes les sessions
 * partagent le meme domaine, donc une fermeture faite par un gestionnaire est prise
 * en compte immediatement dans les recherches des usagers.</p>
 *
 * <p>Le controleur lit les commandes, appelle le modele et confie l'affichage a la vue.</p>
 */
public class Console {

    /** Type de session ouverte. Le gestionnaire peut faire tout ce que fait l'usager. */
    private enum Profil {
        USAGER, GESTIONNAIRE
    }

    private static final Path FICHIER_COMPTES = Path.of("data/comptes.csv");
    private static final Path DOSSIER_EXEMPLES = Path.of("data/exemples");
    private static final int ESSAIS_MAX = 3;

    // commandes disponibles pour tous ; les autres sont reservees aux gestionnaires
    private static final Set<String> COMMANDES_USAGER = Set.of(
            "aide", "ouvertes", "rapide", "trajet", "glisse", "glisseduree", "compromis", "infrastructures", "deconnexion", "quitter");

    private final VueConsole vue = new VueConsole();
    private final Scanner scanner = new Scanner(System.in);

    private Path dossierCourant;
    private DomaineSkiable domaine;
    private Moteur moteur;
    private Capacite capacite;
    private Multicritere multicritere;
    private Historique historique;
    private List<Compte> comptes = List.of();

    private Profil profil;
    private String gestionnaireConnecte;
    private boolean quitter;

    /** Cree le controleur ; le domaine est charge par {@link #lancer(String)}. */
    public Console() {
    }

    /**
     * Charge le domaine puis enchaine les sessions jusqu'a ce que l'utilisateur quitte.
     *
     * @param dossier dossier contenant les fichiers CSV du domaine
     */
    public void lancer(String dossier) {
        if (!chargerDomaine(Path.of(dossier))) {
            return;
        }
        chargerComptes();
        while (!quitter && choisirSession()) {
            boucleCommandes();
        }
        vue.message("Au revoir.");
    }

    // ---------------------------------------------------------------------
    // Domaine et comptes
    // ---------------------------------------------------------------------

    // renvoie false si le chargement echoue ; l'ancien domaine est alors conserve
    private boolean chargerDomaine(Path dossier) {
        if (!Files.isDirectory(dossier)) {
            vue.message("Dossier introuvable : " + dossier + ". Tapez domaines pour voir la liste.");
            return false;
        }
        try {
            DomaineSkiable nouveau = ChargeurCsv.charger(dossier);
            List<Demande> demandes = ChargeurCsv.chargerDemande(dossier, nouveau);
            domaine = nouveau;
            moteur = new Moteur(domaine);
            capacite = new Capacite(domaine, demandes);
            multicritere = new Multicritere(domaine);
            dossierCourant = dossier;
        } catch (IOException e) {
            vue.message("Chargement impossible : " + e.getMessage());
            return false;
        }
        vue.resumeDomaine(dossierCourant.toString(), domaine);
        chargerHistorique();
        Set<Point> isoles = moteur.horsAccesStructurel();
        if (!isoles.isEmpty()) {
            vue.message("Attention, points jamais accessibles depuis une entree : " + vue.ids(isoles));
        }
        return true;
    }

    // un historique illisible n'empeche pas d'utiliser le domaine : on repart d'un historique vide
    private void chargerHistorique() {
        try {
            historique = JournalCsv.lire(dossierCourant, domaine);
        } catch (IOException e) {
            historique = new Historique();
            vue.message("Historique ignore : " + e.getMessage());
            return;
        }
        // l'etat laisse par les gestionnaires survit a l'arret du programme
        int retablis = historique.appliquer(domaine);
        if (retablis > 0) {
            vue.message("Etat retabli depuis l'historique pour " + retablis + " element(s).");
        }
    }

    private void chargerComptes() {
        try {
            comptes = ChargeurCsv.chargerComptes(FICHIER_COMPTES);
        } catch (IOException e) {
            vue.message("Comptes gestionnaires indisponibles : " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------------
    // Sessions
    // ---------------------------------------------------------------------

    // renvoie false si l'utilisateur veut quitter
    private boolean choisirSession() {
        while (true) {
            vue.menuSession();
            String choix = lireLigne();
            if (choix == null || choix.equals("3")) {
                return false;
            }
            if (choix.equals("1")) {
                profil = Profil.USAGER;
                gestionnaireConnecte = null;
                vue.message("Session borne usager ouverte. Tapez aide pour voir les commandes.");
                return true;
            }
            if (choix.equals("2")) {
                if (authentifier()) {
                    profil = Profil.GESTIONNAIRE;
                    vue.message("Session gestionnaire ouverte (" + gestionnaireConnecte + "). Tapez aide.");
                    return true;
                }
                continue;
            }
            vue.message("Choix invalide : tapez 1, 2 ou 3.");
        }
    }

    // trois essais au maximum, puis retour au menu (cas d'erreur 10 du rendu 1)
    private boolean authentifier() {
        if (comptes.isEmpty()) {
            vue.message("Aucun compte gestionnaire n'est disponible.");
            return false;
        }
        for (int essai = 1; essai <= ESSAIS_MAX; essai++) {
            vue.invite("Identifiant : ");
            String id = lireLigne();
            vue.invite("Mot de passe : ");
            String mdp = lireLigne();
            if (id == null || mdp == null) {
                return false;
            }
            for (Compte c : comptes) {
                if (c.correspond(id, mdp)) {
                    gestionnaireConnecte = id;
                    return true;
                }
            }
            vue.message("Identifiant ou mot de passe incorrect (" + essai + "/" + ESSAIS_MAX + ").");
        }
        vue.message("Trop d'essais : retour au menu.");
        return false;
    }

    private void boucleCommandes() {
        while (true) {
            vue.invite(profil == Profil.GESTIONNAIRE ? "gestionnaire> " : "borne> ");
            String ligne = lireLigne();
            if (ligne == null) {
                quitter = true;
                return;
            }
            if (ligne.isEmpty()) {
                continue;
            }
            String[] mots = ligne.split("\\s+");
            if (mots[0].equals("quitter")) {
                quitter = true;
                return;
            }
            if (mots[0].equals("deconnexion")) {
                vue.message("Session fermee.");
                return;
            }
            if (profil == Profil.USAGER && !COMMANDES_USAGER.contains(mots[0])) {
                vue.message("Commande inconnue ou reservee aux gestionnaires. Tapez aide.");
                continue;
            }
            try {
                executer(mots);
            } catch (IllegalArgumentException e) {
                vue.message("Erreur : " + e.getMessage());
            }
        }
    }

    // null quand l'entree est terminee
    private String lireLigne() {
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine().strip();
    }

    // ---------------------------------------------------------------------
    // Commandes
    // ---------------------------------------------------------------------

    private void executer(String[] mots) {
        switch (mots[0]) {
            case "aide" -> vue.aide(profil == Profil.GESTIONNAIRE);
            case "ouvertes" -> {
                verifierTaille(mots, 1, 1);
                vue.liaisonsOuvertes(domaine.liaisons());
                vue.infrastructures(domaine);
            }
            case "infrastructures" -> {
                verifierTaille(mots, 1, 1);
                vue.infrastructures(domaine);
            }
            case "glisseduree" -> {
                verifierTaille(mots, 5, 7);
                if (!mots[4].equals("oui") && !mots[4].equals("non")) {
                    throw new IllegalArgumentException("Retour : oui ou non");
                }
                double duree = reel(mots[2], "Duree maximale");
                vue.glisseDuree(moteur.glisseDuree(mots[1], duree, mots[4].equals("oui"), lireCriteres(mots, Critere.DUREE)), duree);
            }
            case "rapide" -> {
                verifierTaille(mots, 3, 3);
                verifierDepartArrivee(mots[1], mots[2]);
                Criteres c = new Criteres(Niveau.NOIR, Set.of(), Set.of(), Critere.DUREE);
                vue.trajet(moteur.itineraire(mots[1], mots[2], c));
            }
            case "trajet" -> {
                verifierTaille(mots, 5, 7);
                verifierDepartArrivee(mots[1], mots[2]);
                vue.trajet(moteur.itineraire(mots[1], mots[2], lireCriteres(mots, valeur(Critere.class, mots[4], "Critere"))));
            }
            case "glisse" -> {
                verifierTaille(mots, 5, 7);
                if (!mots[4].equals("oui") && !mots[4].equals("non")) {
                    throw new IllegalArgumentException("Retour : oui ou non");
                }
                boolean retour = mots[4].equals("oui");
                vue.trajet(moteur.glisse(mots[1], entier(mots[2], "Nombre de descentes"), retour, lireCriteres(mots, Critere.DUREE)));
            }
            case "compromis" -> {
                verifierTaille(mots, 3, 6);
                verifierDepartArrivee(mots[1], mots[2]);
                Niveau max = mots.length > 3 ? valeur(Niveau.class, mots[3], "Niveau") : Niveau.NOIR;
                Set<TypePiste> pistes = mots.length > 4 ? exclusions(TypePiste.class, mots[4]) : Set.of();
                Set<TypeRemontee> remontees = mots.length > 5 ? exclusions(TypeRemontee.class, mots[5]) : Set.of();
                Criteres c = new Criteres(max, pistes, remontees, Critere.DUREE);
                vue.compromis(multicritere.compromis(mots[1], mots[2], c));
            }
            case "historique" -> {
                verifierTaille(mots, 1, 2);
                if (mots.length == 2) {
                    if (!domaine.estInfrastructure(mots[1])) {
                        domaine.liaison(mots[1]); // element inconnu : message d'erreur
                    }
                    vue.historique(historique.evenements(mots[1]));
                } else {
                    vue.historique(historique.evenements());
                }
            }
            case "liste" -> {
                verifierTaille(mots, 1, 1);
                vue.toutesLesLiaisons(domaine.liaisons());
            }
            case "fermer", "ouvrir" -> {
                verifierTaille(mots, 2, 2);
                changerEtat(mots[1], mots[0].equals("ouvrir"));
            }
            case "impact" -> {
                verifierTaille(mots, 2, 2);
                vue.impact(moteur.impact(mots[1]));
            }
            case "critiques" -> {
                verifierTaille(mots, 1, 1);
                for (Map.Entry<String, Impact> e : moteur.critiques().entrySet()) {
                    vue.message(e.getKey());
                    vue.impact(e.getValue());
                }
            }
            case "domaines" -> {
                verifierTaille(mots, 1, 1);
                vue.message("Domaines disponibles : " + domainesDisponibles());
            }
            case "domaine" -> {
                verifierTaille(mots, 2, 2);
                Path dossier = DOSSIER_EXEMPLES.resolve(mots[1]);
                if (!Files.isDirectory(dossier)) {
                    dossier = Path.of(mots[1]);
                }
                chargerDomaine(dossier);
            }
            case "capacites" -> {
                verifierTaille(mots, 1, 1);
                vue.bilan(capacite.analyser(Scenario.ACTUEL));
            }
            case "flot" -> {
                verifierTaille(mots, 3, 3);
                Point source = domaine.point(mots[1]);
                Point puits = domaine.point(mots[2]);
                vue.flot(source, puits, capacite.flotMaximal(source, puits, Scenario.ACTUEL));
            }
            case "critiquesdebit" -> {
                verifierTaille(mots, 1, 1);
                vue.criticiteDebit(capacite.criticiteDebit(Scenario.ACTUEL));
            }
            case "scenario" -> {
                Scenario s = lireScenario(mots);
                vue.bilan(capacite.analyser(Scenario.ACTUEL));
                vue.bilan(capacite.analyser(s));
            }
            case "strategies" -> {
                verifierTaille(mots, 1, 1);
                vue.strategies(capacite.analyser(Scenario.ACTUEL), capacite.strategies());
            }
            default -> vue.message("Commande inconnue. Tapez aide.");
        }
    }

    // fermer un element deja ferme n'est pas une erreur (cas d'erreur 9 du rendu 1)
    private void changerEtat(String id, boolean ouvrir) {
        if (domaine.estInfrastructure(id)) {
            Point p = domaine.point(id);
            if (domaine.infrastructureOuverte(p) == ouvrir) {
                vue.message(id + " est deja " + (ouvrir ? "ouverte" : "fermee") + " : etat inchange.");
                return;
            }
            domaine.changerEtatInfrastructure(id, ouvrir);
            vue.message(p.nom() + " (" + id + ") " + (ouvrir ? "ouverte" : "fermee") + " par " + gestionnaireConnecte + ".");
            enregistrer(JournalCsv.maintenant(gestionnaireConnecte, id, ouvrir));
            return;
        }
        Liaison a = domaine.liaison(id);
        if (a.ouverte() == ouvrir) {
            vue.message(id + " est deja " + (ouvrir ? "ouverte" : "fermee") + " : etat inchange.");
            return;
        }
        domaine.changerEtat(id, ouvrir);
        vue.message(id + " " + (ouvrir ? "ouverte" : "fermee") + " par " + gestionnaireConnecte
                + ". L'etat est a jour pour toutes les sessions.");
        enregistrer(JournalCsv.maintenant(gestionnaireConnecte, id, ouvrir));
        if (!ouvrir) {
            vue.message("Consequences de cette fermeture :");
            vue.impact(moteur.impactEtatActuel());
        }
    }

    // F19 : l'action est gardee en memoire et ajoutee a historique.csv
    private void enregistrer(Evenement e) {
        historique.ajouter(e);
        try {
            JournalCsv.ajouter(dossierCourant, e);
        } catch (IOException ex) {
            vue.message("Attention, historique non enregistre sur le disque : " + ex.getMessage());
        }
    }

    // depart = arrivee : on le signale et on propose un parcours de glisse (cas d'erreur 6)
    private void verifierDepartArrivee(String depart, String arrivee) {
        domaine.point(depart);
        domaine.point(arrivee);
        if (depart.equals(arrivee)) {
            throw new IllegalArgumentException("Depart identique a l'arrivee. Pour une boucle, utilisez : glisse "
                    + depart + " K NIVEAU oui");
        }
    }

    private List<String> domainesDisponibles() {
        List<String> noms = new ArrayList<>();
        try (Stream<Path> dossiers = Files.list(DOSSIER_EXEMPLES)) {
            dossiers.filter(d -> Files.exists(d.resolve("points.csv")))
                    .forEach(d -> noms.add(d.getFileName().toString()));
        } catch (IOException e) {
            vue.message("Impossible de lister " + DOSSIER_EXEMPLES);
        }
        Collections.sort(noms);
        return noms;
    }

    private Scenario lireScenario(String[] mots) {
        verifierTaille(mots, 3, 4);
        switch (mots[1]) {
            case "augmenter":
                verifierTaille(mots, 4, 4);
                return capacite.augmenter(mots[2], reel(mots[3], "Facteur"));
            case "remplacer":
                verifierTaille(mots, 4, 4);
                return capacite.remplacer(mots[2], valeur(TypeRemontee.class, mots[3], "Type de remontee"));
            case "doubler":
                verifierTaille(mots, 3, 3);
                return capacite.doubler(mots[2]);
            default:
                throw new IllegalArgumentException("Scenario : augmenter, remplacer ou doubler");
        }
    }

    // mots[3] = niveau maximal, mots[5] et mots[6] = types exclus (facultatifs)
    private static Criteres lireCriteres(String[] mots, Critere objectif) {
        Niveau max = valeur(Niveau.class, mots[3], "Niveau");
        Set<TypePiste> pistes = mots.length > 5 ? exclusions(TypePiste.class, mots[5]) : Set.of();
        Set<TypeRemontee> remontees = mots.length > 6 ? exclusions(TypeRemontee.class, mots[6]) : Set.of();
        return new Criteres(max, pistes, remontees, objectif);
    }

    // "-" veut dire aucune exclusion ; sinon valeurs separees par des virgules
    private static <E extends Enum<E>> Set<E> exclusions(Class<E> type, String texte) {
        Set<E> resultat = EnumSet.noneOf(type);
        if (!texte.equals("-")) {
            for (String valeur : texte.split(",", -1)) {
                resultat.add(valeur(type, valeur, "Type exclu"));
            }
        }
        return resultat;
    }

    // lit une valeur d'enumeration sans tenir compte des majuscules, avec un message clair
    private static <E extends Enum<E>> E valeur(Class<E> type, String texte, String nom) {
        for (E e : type.getEnumConstants()) {
            if (e.name().equalsIgnoreCase(texte)) {
                return e;
            }
        }
        throw new IllegalArgumentException(nom + " inconnu : " + texte
                + " (valeurs possibles : " + Arrays.toString(type.getEnumConstants()) + ")");
    }

    private static int entier(String texte, String nom) {
        try {
            return Integer.parseInt(texte);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(nom + " : nombre entier attendu, pas " + texte);
        }
    }

    private static double reel(String texte, String nom) {
        try {
            return Double.parseDouble(texte.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(nom + " : nombre attendu, pas " + texte);
        }
    }

    private static void verifierTaille(String[] mots, int min, int max) {
        if (mots.length < min || mots.length > max) {
            throw new IllegalArgumentException("Nombre d'arguments invalide");
        }
    }
}
