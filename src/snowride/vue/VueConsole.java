package snowride.vue;

import java.io.PrintStream;
import java.time.format.DateTimeFormatter;
import java.util.*;
import snowride.modele.*;
import snowride.algorithmes.*;

/**
 * Affichage en console. La vue lit les resultats mais ne modifie jamais le domaine :
 * on pourrait la remplacer par une interface graphique sans toucher aux classes metier.
 */
public class VueConsole {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    // flux ou le texte est ecrit : la console, ou un tampon pour l'interface graphique
    private final PrintStream out;

    /** Vue qui ecrit dans la console. */
    public VueConsole() {
        this(System.out);
    }

    /**
     * Vue qui ecrit dans un flux donne (utilise par l'interface graphique pour reutiliser les memes affichages).
     *
     * @param out flux de sortie
     */
    public VueConsole(PrintStream out) {
        this.out = out;
    }

    /**
     * Affiche une ligne de texte.
     *
     * @param s texte a afficher
     */
    public void message(String s) {
        out.println(s);
    }

    /**
     * Affiche un texte sans retour a la ligne, avant une saisie.
     *
     * @param texte texte de l'invite
     */
    public void invite(String texte) {
        out.print(texte);
        out.flush();
    }

    /** Affiche le menu de choix de la session. */
    public void menuSession() {
        message("");
        message("=== SnowRide ===");
        message("1. Borne usager");
        message("2. Poste gestionnaire");
        message("3. Quitter");
        invite("Votre choix : ");
    }

    /**
     * Resume le domaine charge.
     *
     * @param nom dossier du domaine
     * @param d   domaine charge
     */
    public void resumeDomaine(String nom, DomaineSkiable d) {
        int pistes = 0;
        int remontees = 0;
        for (Liaison a : d.liaisons()) {
            if (a instanceof Piste) {
                pistes++;
            } else {
                remontees++;
            }
        }
        message("Domaine charge : " + nom + " (" + d.points().size() + " points, "
                + pistes + " pistes, " + remontees + " remontees)");
    }

    /**
     * Affiche les commandes disponibles.
     *
     * @param gestionnaire true pour afficher aussi les commandes reservees aux gestionnaires
     */
    public void aide(boolean gestionnaire) {
        message("Commandes :");
        message("  ouvertes                     pistes et remontees ouvertes");
        message("  rapide DEP ARR               trajet le plus rapide");
        message("  trajet DEP ARR NIVEAU CRITERE [TYPES_PISTES] [TYPES_REMONTEES]");
        message("                               CRITERE : DUREE, LONGUEUR ou NB_REMONTEES");
        message("  glisse DEP K NIVEAU oui/non [TYPES_PISTES] [TYPES_REMONTEES]");
        message("                               K descentes, le plus vite possible");
        message("  glisseduree DEP MINUTES NIVEAU oui/non [TYPES_PISTES] [TYPES_REMONTEES]");
        message("                               le plus de pistes possible en MINUTES au maximum");
        message("  infrastructures              restaurants, salles hors-sac, sanitaires... et leur etat");
        message("  compromis DEP ARR [NIVEAU] [TYPES_PISTES] [TYPES_REMONTEES]");
        message("                               compromis duree / difficulte / remontees");
        if (gestionnaire) {
            message("  liste                        toutes les liaisons et leur etat");
            message("  fermer ID | ouvrir ID        changer l'etat d'une piste, remontee ou infrastructure");
            message("  historique [ARC]             ouvertures et fermetures passees");
            message("  impact ARC | critiques       simuler une fermeture, liaisons critiques");
            message("  domaines | domaine NOM       lister ou changer le domaine courant");
            message("  capacites | flot DEP ARR | critiquesdebit | strategies");
            message("  scenario augmenter ARC FACTEUR | scenario remplacer ARC TYPE | scenario doubler ARC");
        }
        message("  deconnexion | quitter");
    }

    /**
     * Affiche les pistes et remontees ouvertes avec leurs caracteristiques.
     *
     * @param liaisons toutes les liaisons du domaine
     */
    public void liaisonsOuvertes(Collection<Liaison> liaisons) {
        message("Pistes ouvertes :");
        for (Liaison a : liaisons) {
            if (a.ouverte() && a instanceof Piste p) {
                out.printf(Locale.FRANCE, "  %-6s %s -> %s  %-5s %-9s %5d m  neige %s%n",
                        p.id, p.depart.id(), p.arrivee.id(), p.niveau, p.type, p.longueur, p.neige);
            }
        }
        message("Remontees ouvertes :");
        for (Liaison a : liaisons) {
            if (a.ouverte() && a instanceof Remontee r) {
                out.printf(Locale.FRANCE, "  %-6s %s -> %s  %-12s %5d m  %d skieurs/h%n",
                        r.id, r.depart.id(), r.arrivee.id(), r.type, r.longueur, r.debit);
            }
        }
    }

    /**
     * Affiche les infrastructures du domaine et leur etat.
     *
     * @param d domaine skiable
     */
    public void infrastructures(DomaineSkiable d) {
        if (d.infrastructures().isEmpty()) {
            message("Aucune infrastructure dans ce domaine.");
            return;
        }
        message("Infrastructures :");
        for (Point p : d.infrastructures()) {
            out.printf(Locale.FRANCE, "  %-6s %-28s %5d m  %s%n", p.id(), p.nom(), p.altitude(),
                    d.infrastructureOuverte(p) ? "ouverte" : "fermee");
        }
    }

    /**
     * Affiche un parcours de glisse a budget de temps, avec la longueur de piste skiee.
     *
     * @param resultat parcours trouve, ou vide
     * @param dureeMax budget en minutes
     */
    public void glisseDuree(Optional<Itineraire> resultat, double dureeMax) {
        trajet(resultat);
        resultat.ifPresent(i -> out.printf(Locale.FRANCE, "%d m de piste skies en %.1f min (budget %.0f min)%n",
                i.longueurPistes(), i.duree(), dureeMax));
    }

    /**
     * Affiche toutes les liaisons et leur etat.
     *
     * @param liaisons toutes les liaisons du domaine
     */
    public void toutesLesLiaisons(Collection<Liaison> liaisons) {
        for (Liaison a : liaisons) {
            String nature = (a instanceof Piste) ? "piste" : "remontee";
            message(a.id + " (" + nature + ", " + a.depart.id() + " -> " + a.arrivee.id() + ") : "
                    + (a.ouverte() ? "ouverte" : "fermee"));
        }
    }

    /**
     * Affiche un itineraire etape par etape, avec duree, longueur et denivele.
     *
     * @param resultat itineraire trouve, ou vide
     */
    public void trajet(Optional<Itineraire> resultat) {
        if (resultat.isEmpty()) {
            message("Aucun trajet admissible.");
            return;
        }
        Itineraire i = resultat.get();
        message(i.depart().id() + " -> " + i.arrivee().id());
        for (Liaison a : i.arcs()) {
            message(a.id + " : " + a.depart.id() + " -> " + a.arrivee.id());
        }
        out.printf(Locale.FRANCE, "%.2f min | %d m | denivele net %d m%n", i.duree(), i.longueur(), i.denivele());
    }

    /**
     * Affiche les compromis de la recherche multicritere, du plus rapide au plus lent.
     *
     * @param liste compromis trouves
     */
    public void compromis(List<Compromis> liste) {
        if (liste.isEmpty()) {
            message("Aucun trajet admissible.");
            return;
        }
        message(liste.size() + " compromis (aucun n'est battu par un autre sur les trois criteres) :");
        int numero = 1;
        for (Compromis c : liste) {
            List<String> arcs = new ArrayList<>();
            for (Liaison a : c.itineraire().arcs()) {
                arcs.add(a.id);
            }
            String difficulte = c.difficulte() == null ? "aucune piste" : c.difficulte().toString();
            out.printf(Locale.FRANCE, "%d. %.1f min | difficulte %s | %d remontee(s) : %s%n",
                    numero++, c.duree(), difficulte, c.remontees(), String.join(" -> ", arcs));
        }
    }

    /**
     * Affiche des ouvertures et fermetures, de la plus ancienne a la plus recente.
     *
     * @param evenements evenements a afficher
     */
    public void historique(List<Evenement> evenements) {
        if (evenements.isEmpty()) {
            message("Aucune ouverture ni fermeture enregistree.");
            return;
        }
        for (Evenement e : evenements) {
            message(e.date().format(FORMAT_DATE) + "  " + (e.ouverture() ? "ouverture" : "fermeture")
                    + " de " + e.liaison() + " par " + e.gestionnaire());
        }
    }

    /**
     * Affiche les consequences d'une fermeture.
     *
     * @param i impact calcule
     */
    public void impact(Impact i) {
        message("Devenus inaccessibles : " + ids(i.inaccessibles()));
        message("Encore accessibles mais retour perdu : " + ids(i.sansRetour()));
    }

    /**
     * Identifiants tries d'un ensemble de points.
     *
     * @param points points a lister
     * @return texte de la forme [A, B, C]
     */
    public String ids(Collection<Point> points) {
        List<String> liste = new ArrayList<>();
        for (Point p : points) {
            liste.add(p.id());
        }
        Collections.sort(liste);
        return liste.toString();
    }

    // ---------- Capacite ----------

    private static String debit(double valeur) {
        if (Double.isInfinite(valeur)) {
            return "illimite";
        }
        return String.format(Locale.FRANCE, "%.0f", valeur);
    }

    private static List<String> idsRemontees(List<Remontee> remontees) {
        List<String> liste = new ArrayList<>();
        for (Remontee r : remontees) {
            liste.add(r.id);
        }
        return liste;
    }

    /**
     * Affiche un flot maximal et sa coupe minimale.
     *
     * @param source point de depart
     * @param puits  point d'arrivee
     * @param f      resultat du calcul
     */
    public void flot(Point source, Point puits, Flot f) {
        String texte = source.id() + " -> " + puits.id() + " : debit maximal " + debit(f.valeur()) + " skieurs/h";
        if (!f.coupe().isEmpty()) {
            texte += " | coupe minimale " + idsRemontees(f.coupe());
        }
        message(texte);
    }

    /**
     * Affiche le tableau des indicateurs de capacite d'un scenario.
     *
     * @param b bilan a afficher
     */
    public void bilan(Bilan b) {
        message("== " + b.scenario().libelle());
        out.printf(Locale.FRANCE, "%-8s %-13s %9s %9s %7s %9s  %-8s %s%n",
                "Remontee", "Type", "Capacite", "Charge", "Taux", "Temps", "Etat", "Goulot structurel");
        for (Indicateur i : b.remontees()) {
            out.printf(Locale.FRANCE, "%-8s %-13s %9.0f %9.0f %6.0f%% %6.1f min  %-8s %s%n",
                    i.remontee().id, i.type(), i.capacite(), i.charge(), 100 * i.taux(), i.temps(),
                    i.etat(), i.goulotStructurel() ? "oui" : "");
        }
        for (Map.Entry<Demande, Flot> e : b.flots().entrySet()) {
            Demande d = e.getKey();
            Flot f = e.getValue();
            String ligne = String.format(Locale.FRANCE, "Demande %s -> %s : %.0f skieurs/h, debit maximal %s",
                    d.origine().id(), d.destination().id(), d.debit(), debit(f.valeur()));
            if (!f.coupe().isEmpty()) {
                ligne += ", coupe " + idsRemontees(f.coupe());
            }
            if (f.valeur() < d.debit()) {
                ligne += " (insuffisant)";
            }
            message(ligne);
        }
        String fin = String.format(Locale.FRANCE, "Temps moyen par skieur : %.1f min | taux max : %.0f%% | goulots : %s",
                b.tempsMoyen(), 100 * b.tauxMax(), idsGoulots(b, false));
        if (b.nonServie() > 0) {
            fin += String.format(Locale.FRANCE, " | non servie : %.0f skieurs/h", b.nonServie());
        }
        message(fin);
    }

    private static List<String> idsGoulots(Bilan b, boolean avecTaux) {
        List<String> liste = new ArrayList<>();
        for (Indicateur i : b.goulots()) {
            liste.add(avecTaux ? i.remontee().id + " " + Math.round(100 * i.taux()) + "%" : i.remontee().id);
        }
        return liste;
    }

    /**
     * Compare la situation actuelle aux scenarios testes.
     *
     * @param actuel    bilan de la situation actuelle
     * @param scenarios bilans des strategies, deja tries
     */
    public void strategies(Bilan actuel, List<Bilan> scenarios) {
        out.printf(Locale.FRANCE, "%-34s %10s %9s  %s%n", "Scenario", "Temps moy.", "Taux max", "Goulots restants");
        List<Bilan> tous = new ArrayList<>();
        tous.add(actuel);
        tous.addAll(scenarios);
        for (Bilan b : tous) {
            out.printf(Locale.FRANCE, "%-34s %6.1f min %8.0f%%  %s%n",
                    b.scenario().libelle(), b.tempsMoyen(), 100 * b.tauxMax(), idsGoulots(b, true));
        }
    }

    /**
     * Affiche la perte de debit causee par la fermeture de chaque remontee.
     *
     * @param pertes perte en skieurs/h par remontee
     */
    public void criticiteDebit(Map<Remontee, Double> pertes) {
        if (pertes.isEmpty()) {
            message("Aucune fermeture de remontee ne reduit la demande transportable.");
            return;
        }
        for (Map.Entry<Remontee, Double> e : pertes.entrySet()) {
            out.printf(Locale.FRANCE, "%s : %.0f skieurs/h ne pourraient plus etre transportes%n",
                    e.getKey().id, e.getValue());
        }
    }
}
