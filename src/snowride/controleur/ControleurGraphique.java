package snowride.controleur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import snowride.algorithmes.*;
import snowride.fichiers.ChargeurCsv;
import snowride.fichiers.JournalCsv;
import snowride.modele.*;

/**
 * Controleur de l'interface graphique. Il joue le meme role que {@link Console} :
 * il garde le domaine courant, verifie les droits et appelle les algorithmes.
 * La fenetre ne fait qu'afficher ce que le controleur renvoie.
 */
public class ControleurGraphique {

    /** Dossier qui contient les domaines d'exemple. */
    public static final Path DOSSIER_EXEMPLES = Path.of("data/exemples");

    private static final Path FICHIER_COMPTES = Path.of("data/comptes.csv");

    /** Nombre d'essais de connexion avant blocage temporaire (cas d'erreur 10 du rendu 1). */
    public static final int ESSAIS_MAX = 3;

    private Path dossierCourant;
    private DomaineSkiable domaine;
    private Moteur moteur;
    private Capacite capacite;
    private Multicritere multicritere;
    private Historique historique = new Historique();
    private final List<Compte> comptes = new ArrayList<>();
    private String gestionnaire;
    private int essaisRates;

    /**
     * Cree le controleur et lit les comptes gestionnaires.
     *
     * @throws IOException si le fichier des comptes est illisible
     */
    public ControleurGraphique() throws IOException {
        comptes.addAll(ChargeurCsv.chargerComptes(FICHIER_COMPTES));
    }

    // ---------------------------------------------------------------------
    // Domaine
    // ---------------------------------------------------------------------

    /**
     * Charge un domaine. En cas d'erreur, l'ancien domaine est conserve.
     *
     * @param dossier dossier contenant points.csv et liaisons.csv
     * @return avertissement eventuel (points isoles, historique ignore), ou chaine vide
     * @throws IOException si le domaine est invalide
     */
    public String charger(Path dossier) throws IOException {
        DomaineSkiable nouveau = ChargeurCsv.charger(dossier);
        List<Demande> demandes = ChargeurCsv.chargerDemande(dossier, nouveau);
        domaine = nouveau;
        moteur = new Moteur(domaine);
        capacite = new Capacite(domaine, demandes);
        multicritere = new Multicritere(domaine);
        dossierCourant = dossier;

        StringBuilder avertissement = new StringBuilder();
        try {
            historique = JournalCsv.lire(dossierCourant, domaine);
            int retablis = historique.appliquer(domaine);
            if (retablis > 0) {
                avertissement.append("Etat retabli depuis l'historique pour ").append(retablis).append(" element(s).\n");
            }
        } catch (IOException e) {
            historique = new Historique();
            avertissement.append("Historique ignore : ").append(e.getMessage()).append('\n');
        }
        Set<Point> isoles = moteur.horsAccesStructurel();
        if (!isoles.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (Point p : isoles) {
                ids.add(p.id());
            }
            Collections.sort(ids);
            avertissement.append("Attention, points jamais accessibles depuis une entree : ").append(ids);
        }
        return avertissement.toString();
    }

    /**
     * Liste des domaines d'exemple disponibles.
     *
     * @return noms des sous-dossiers de data/exemples qui contiennent un points.csv
     */
    public List<String> domainesDisponibles() {
        List<String> noms = new ArrayList<>();
        try (Stream<Path> dossiers = Files.list(DOSSIER_EXEMPLES)) {
            dossiers.filter(d -> Files.exists(d.resolve("points.csv")))
                    .forEach(d -> noms.add(d.getFileName().toString()));
        } catch (IOException e) {
            return noms;
        }
        Collections.sort(noms);
        return noms;
    }

    /** @return le domaine courant */
    public DomaineSkiable domaine() {
        return domaine;
    }

    /** @return le dossier du domaine courant */
    public Path dossier() {
        return dossierCourant;
    }

    /** @return true si le domaine courant a une demande de pointe (demande.csv) */
    public boolean aUneDemande() {
        return !capacite.demandes().isEmpty();
    }

    // ---------------------------------------------------------------------
    // Fonctions usager
    // ---------------------------------------------------------------------

    /**
     * Itineraire optimal (P1 et P2).
     *
     * @param depart  identifiant du depart
     * @param arrivee identifiant de l'arrivee
     * @param c       criteres de l'usager
     * @return l'itineraire, ou vide si aucun trajet n'est admissible
     */
    public Optional<Itineraire> itineraire(String depart, String arrivee, Criteres c) {
        verifierDepartArrivee(depart, arrivee);
        return moteur.itineraire(depart, arrivee, c);
    }

    /**
     * Parcours de glisse (P3).
     *
     * @param depart point de depart
     * @param k      nombre de descentes (1 a 100)
     * @param retour true pour revenir au point de depart
     * @param c      criteres de l'usager
     * @return le parcours, ou vide si aucun n'est possible
     */
    public Optional<Itineraire> glisse(String depart, int k, boolean retour, Criteres c) {
        return moteur.glisse(depart, k, retour, c);
    }

    /**
     * Parcours de glisse avec un budget de temps : le plus de metres de piste possible (P3).
     *
     * @param depart   point de depart
     * @param dureeMax duree maximale en minutes (1 a 480)
     * @param retour   true pour revenir au point de depart
     * @param c        criteres de l'usager
     * @return le parcours, ou vide si aucun n'est possible
     */
    public Optional<Itineraire> glisseDuree(String depart, double dureeMax, boolean retour, Criteres c) {
        return moteur.glisseDuree(depart, dureeMax, retour, c);
    }

    /**
     * Ouvre ou ferme une infrastructure (restaurant, salle hors-sac, sanitaires) et l'enregistre (F19).
     *
     * @param id     identifiant de l'infrastructure
     * @param ouvrir true pour ouvrir
     * @throws IOException si l'historique ne peut pas etre ecrit sur le disque
     */
    public void changerEtatInfrastructure(String id, boolean ouvrir) throws IOException {
        exigerGestionnaire();
        Point p = domaine.point(id);
        if (!domaine.estInfrastructure(id)) {
            throw new IllegalArgumentException(id + " n'est pas une infrastructure");
        }
        if (domaine.infrastructureOuverte(p) == ouvrir) {
            throw new IllegalArgumentException(id + " est deja " + (ouvrir ? "ouverte" : "fermee") + " : etat inchange.");
        }
        domaine.changerEtatInfrastructure(id, ouvrir);
        Evenement e = JournalCsv.maintenant(gestionnaire, id, ouvrir);
        historique.ajouter(e);
        JournalCsv.ajouter(dossierCourant, e);
    }

    /**
     * Compromis duree / difficulte / remontees (extension F15).
     *
     * @param depart  depart
     * @param arrivee arrivee
     * @param c       criteres (le critere d'optimisation est ignore)
     * @return liste des compromis
     */
    public List<Compromis> compromis(String depart, String arrivee, Criteres c) {
        verifierDepartArrivee(depart, arrivee);
        return multicritere.compromis(depart, arrivee, c);
    }

    // depart = arrivee : on oriente vers la glisse (cas d'erreur 6 du rendu 1)
    private void verifierDepartArrivee(String depart, String arrivee) {
        domaine.point(depart);
        domaine.point(arrivee);
        if (depart.equals(arrivee)) {
            throw new IllegalArgumentException("Depart identique a l'arrivee : utilisez l'onglet Glisse avec retour.");
        }
    }

    // ---------------------------------------------------------------------
    // Session gestionnaire
    // ---------------------------------------------------------------------

    /**
     * Tente une connexion gestionnaire.
     *
     * @param identifiant identifiant saisi
     * @param motDePasse  mot de passe saisi
     * @return true si la connexion reussit
     */
    public boolean connecter(String identifiant, String motDePasse) {
        for (Compte c : comptes) {
            if (c.correspond(identifiant, motDePasse)) {
                gestionnaire = identifiant;
                essaisRates = 0;
                return true;
            }
        }
        essaisRates++;
        return false;
    }


    /**
     * Cree un nouveau compte gestionnaire, l'enregistre dans data/comptes.csv et ouvre la session.
     *
     * @param identifiant nouvel identifiant
     * @param motDePasse  nouveau mot de passe
     * @throws IOException si l'enregistrement sur le disque echoue
     */
    public void creerCompte(String identifiant, String motDePasse) throws IOException {
        Compte nouveau = ChargeurCsv.ajouterCompte(FICHIER_COMPTES, comptes, identifiant, motDePasse);
        comptes.add(nouveau);
        gestionnaire = nouveau.identifiant();
        essaisRates = 0;
    }

    /** @return nombre d'echecs de connexion consecutifs */
    public int essaisRates() {
        return essaisRates;
    }

    /** Remet le compteur d'essais a zero (apres le delai de blocage). */
    public void debloquer() {
        essaisRates = 0;
    }

    /** Ferme la session gestionnaire. */
    public void deconnecter() {
        gestionnaire = null;
    }

    /** @return identifiant du gestionnaire connecte, ou null pour la borne usager */
    public String gestionnaire() {
        return gestionnaire;
    }

    private void exigerGestionnaire() {
        if (gestionnaire == null) {
            throw new IllegalStateException("Fonction reservee aux gestionnaires : connectez-vous.");
        }
    }

    /**
     * Ouvre ou ferme une liaison (F4), puis l'enregistre dans l'historique (F19).
     *
     * @param id     identifiant de la liaison
     * @param ouvrir true pour ouvrir, false pour fermer
     * @return consequences de la fermeture, ou null pour une ouverture
     * @throws IOException si l'historique ne peut pas etre ecrit sur le disque
     */
    public Impact changerEtat(String id, boolean ouvrir) throws IOException {
        exigerGestionnaire();
        Liaison a = domaine.liaison(id);
        if (a.ouverte() == ouvrir) {
            throw new IllegalArgumentException(id + " est deja " + (ouvrir ? "ouverte" : "fermee") + " : etat inchange.");
        }
        domaine.changerEtat(id, ouvrir);
        Evenement e = JournalCsv.maintenant(gestionnaire, id, ouvrir);
        historique.ajouter(e);
        JournalCsv.ajouter(dossierCourant, e);
        return ouvrir ? null : moteur.impactEtatActuel();
    }

    /**
     * Simule la fermeture d'une liaison sans modifier le domaine (P4).
     *
     * @param id liaison a simuler
     * @return consequences
     */
    public Impact impact(String id) {
        exigerGestionnaire();
        return moteur.impact(id);
    }

    /** @return liaisons critiques et leurs consequences (P5) */
    public Map<String, Impact> critiques() {
        exigerGestionnaire();
        return moteur.critiques();
    }

    /** @return tous les evenements de l'historique (F19) */
    public List<Evenement> historique() {
        exigerGestionnaire();
        return historique.evenements();
    }

    // ---------------------------------------------------------------------
    // Capacite (evolution des besoins)
    // ---------------------------------------------------------------------

    /**
     * Indicateurs de charge pour un scenario.
     *
     * @param s scenario (Scenario.ACTUEL pour la situation reelle)
     * @return bilan
     */
    public Bilan bilan(Scenario s) {
        exigerGestionnaire();
        return capacite.analyser(s);
    }

    /** @return bilans des strategies proposees automatiquement */
    public List<Bilan> strategies() {
        exigerGestionnaire();
        return capacite.strategies();
    }

    /**
     * Debit maximal entre deux points.
     *
     * @param source depart
     * @param puits  arrivee
     * @return flot et coupe minimale
     */
    public Flot flot(String source, String puits) {
        exigerGestionnaire();
        return capacite.flotMaximal(domaine.point(source), domaine.point(puits), Scenario.ACTUEL);
    }

    /** @return debit perdu si l'on ferme chaque remontee */
    public Map<Remontee, Double> criticiteDebit() {
        exigerGestionnaire();
        return capacite.criticiteDebit(Scenario.ACTUEL);
    }

    /**
     * Construit un scenario d'amelioration.
     *
     * @param action     augmenter, remplacer ou doubler
     * @param remontee   identifiant de la remontee
     * @param facteur    facteur multiplicatif (pour augmenter)
     * @param nouveauType type d'installation (pour remplacer)
     * @return le scenario
     */
    public Scenario scenario(String action, String remontee, double facteur, TypeRemontee nouveauType) {
        exigerGestionnaire();
        switch (action) {
            case "augmenter":
                return capacite.augmenter(remontee, facteur);
            case "remplacer":
                return capacite.remplacer(remontee, nouveauType);
            case "doubler":
                return capacite.doubler(remontee);
            default:
                throw new IllegalArgumentException("Scenario : augmenter, remplacer ou doubler");
        }
    }
}
