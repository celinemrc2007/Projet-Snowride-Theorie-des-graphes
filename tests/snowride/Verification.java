package snowride;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import snowride.fichiers.ChargeurCsv;
import snowride.fichiers.JournalCsv;
import snowride.modele.*;
import snowride.algorithmes.*;

/**
 * Banc de verification (sans JUnit, pour rester sans dependance externe).
 * Lancement : java -cp out snowride.Verification
 */
public class Verification {

    private static final Path MINI = Path.of("data/exemples/mini");
    private static final Path CAPACITE = Path.of("data/exemples/capacite");
    private static final Path STATION = Path.of("data/exemples/station");
    private static final Path ISOLE = Path.of("data/tests/isole");
    private static final Path INVALIDE = Path.of("data/tests/invalide");
    private static final Path COMPTES = Path.of("data/comptes.csv");
    private static final Path COMPTES_DOUBLON = Path.of("data/tests/comptes_doublon.csv");

    private static int nbTests = 0;

    public static void main(String[] args) throws IOException {
        testerLiaisons();
        testerItineraires();
        testerFermetures();
        testerChargement();
        testerFlotMaximal();
        testerSollicitation();
        testerScenarios();
        testerCriticiteDebit();
        testerComptes();
        testerMulticritere();
        testerHistorique();
        testerStation();
        testerGlisseDuree();
        testerInfrastructuresEtReprise();
        System.out.println(nbTests + " verifications reussies.");
    }

    private static void verifier(boolean condition, String nom) {
        nbTests++;
        if (!condition) {
            throw new AssertionError("Echec : " + nom);
        }
        System.out.printf("  OK %2d  %s%n", nbTests, nom);
    }

    private static boolean egal(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    private static Criteres duree(Niveau max) {
        return new Criteres(max, Set.of(), Set.of(), Critere.DUREE);
    }

    private static List<String> ids(List<? extends Liaison> liaisons) {
        List<String> resultat = new ArrayList<>();
        for (Liaison a : liaisons) {
            resultat.add(a.id);
        }
        return resultat;
    }

    // ---------- Tests unitaires des classes du modele ----------

    private static void testerLiaisons() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(MINI);
        Liaison sr = d.liaison("SR");
        Liaison bs = d.liaison("BS");
        // SR : rouge, 2400 m, neige damee (8 m/s) -> 2400 / (60 * 8) = 5 min
        verifier(egal(sr.duree(), 5), "Piste.duree() : SR = 5 min");
        // BS : telepherique 1800 m a 5 m/s + 2 min d'attente -> 2 + 6 = 8 min
        verifier(egal(bs.duree(), 8), "Remontee.duree() : BS = 8 min");
        verifier(sr.denivele() == 750, "Liaison.denivele() : SR descend de 750 m");
        verifier(bs.denivele() == -1350, "Liaison.denivele() : BS monte de 1350 m");

        // la neige ralentit : meme piste en poudreuse (facteur 0,8) -> 5 / 0,8 = 6,25 min
        Piste poudreuse = new Piste("SR2", sr.depart, sr.arrivee, 2400, true,
                Niveau.ROUGE, TypePiste.NORMALE, Neige.POUDREUSE);
        verifier(egal(poudreuse.duree(), 6.25), "Piste.duree() tient compte de la neige");

        boolean refuse = false;
        try {
            new Piste("MONTE", sr.arrivee, sr.depart, 2400, true, Niveau.ROUGE, TypePiste.NORMALE, Neige.DAMEE);
        } catch (IllegalArgumentException e) {
            refuse = true;
        }
        verifier(refuse, "une piste qui monte est refusee par le constructeur");
    }

    // ---------- Rendu 3 : P1 a P3 ----------

    private static void testerItineraires() throws IOException {
        Moteur m = new Moteur(ChargeurCsv.charger(MINI));

        Itineraire rapide = m.itineraire("S", "B", duree(Niveau.NOIR)).orElseThrow();
        verifier(ids(rapide.arcs()).equals(List.of("SR", "RB_R")), "P1 choisit la bonne piste parmi les arcs paralleles");
        verifier(egal(rapide.duree(), 8), "P1 duree minimale S -> B = 8 min");

        verifier(egal(m.itineraire("S", "B", duree(Niveau.BLEU)).orElseThrow().duree(), 11), "P2 niveau bleu = 11 min");
        verifier(egal(m.glisse("B", 2, true, duree(Niveau.NOIR)).orElseThrow().duree(), 16), "P3 deux descentes avec retour = 16 min");
    }

    // ---------- Rendu 3 : P4 et P5 ----------

    private static void testerFermetures() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(MINI);
        Moteur m = new Moteur(d);

        verifier(m.impact("BS").inaccessibles().size() == 4, "P4 fermer BS rend 4 points inaccessibles");
        // GC est critique car C n'est atteignable que par GC
        verifier(m.critiques().keySet().equals(Set.of("BS", "SG", "SR", "GC", "CB")), "P5 liaisons critiques");
        verifier(m.itineraire("B", "S", duree(Niveau.NOIR)).isPresent(), "une simulation ne modifie pas le domaine");

        d.changerEtat("RB_R", false);
        verifier(egal(m.itineraire("S", "B", duree(Niveau.NOIR)).orElseThrow().duree(), 11), "P1 recalcul apres fermeture de RB_R");
    }

    // ---------- Rendu 3 : P6 ----------

    private static void testerChargement() throws IOException {
        Moteur m = new Moteur(ChargeurCsv.charger(ISOLE));
        Set<Point> isoles = m.horsAccesStructurel();
        verifier(isoles.size() == 1 && isoles.iterator().next().id().equals("X"), "P6 point isole signale");

        boolean rejete = false;
        try {
            ChargeurCsv.charger(INVALIDE);
        } catch (IOException e) {
            rejete = e.getMessage().contains("doit descendre");
        }
        verifier(rejete, "P6 une piste qui monte est rejetee");
    }

    // ---------- Evolution : capacite ----------

    private static Capacite capacite(Path dossier, DomaineSkiable d) throws IOException {
        return new Capacite(d, ChargeurCsv.chargerDemande(dossier, d));
    }

    private static void testerFlotMaximal() throws IOException {
        DomaineSkiable mini = ChargeurCsv.charger(MINI);
        Capacite cm = capacite(MINI, mini);
        Flot f = cm.flotMaximal(mini.point("B"), mini.point("S"), Scenario.ACTUEL);
        verifier(egal(f.valeur(), 1000) && ids(f.coupe()).equals(List.of("BS")), "flot B -> S limite par BS (mini)");
        verifier(Double.isInfinite(cm.flotMaximal(mini.point("S"), mini.point("B"), Scenario.ACTUEL).valeur()),
                "une descente n'a pas de limite de capacite");

        DomaineSkiable d = ChargeurCsv.charger(CAPACITE);
        Flot g = capacite(CAPACITE, d).flotMaximal(d.point("B"), d.point("S"), Scenario.ACTUEL);
        // BS (1000) + chemin BC, CG, GS limite par GS (900)
        verifier(egal(g.valeur(), 1900) && ids(g.coupe()).equals(List.of("BS", "GS")), "coupe minimale B -> S = {BS, GS}");
    }

    private static void testerSollicitation() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(CAPACITE);
        Bilan actuel = capacite(CAPACITE, d).analyser(Scenario.ACTUEL);

        List<String> goulots = new ArrayList<>();
        for (Indicateur i : actuel.goulots()) {
            goulots.add(i.remontee().id);
        }
        verifier(goulots.equals(List.of("BS")), "BS est le seul goulot");
        verifier(actuel.tauxMax() > 1, "BS est sature");
    }

    private static void testerScenarios() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(CAPACITE);
        Capacite c = capacite(CAPACITE, d);
        Bilan actuel = c.analyser(Scenario.ACTUEL);

        Bilan telecabine = c.analyser(c.remplacer("BS", TypeRemontee.TELECABINE));
        verifier(telecabine.goulots().isEmpty() && telecabine.tempsMoyen() < actuel.tempsMoyen(), "remplacer BS supprime le goulot");
        verifier(c.analyser(c.doubler("BS")).tauxMax() < actuel.tauxMax(), "doubler BS reduit la saturation");
        verifier(c.remontee("BS").debit == 1000, "un scenario ne modifie pas le domaine");

        boolean refuse = false;
        try {
            c.doubler("SR");
        } catch (IllegalArgumentException e) {
            refuse = true;
        }
        verifier(refuse, "on ne peut pas doubler une piste");

        d.changerEtat("BC", false);
        verifier(c.flotMaximal(d.point("B"), d.point("S"), Scenario.ACTUEL).valeur() < 1400,
                "sans BC, la demande B -> S ne peut plus etre satisfaite");
    }

    private static void testerCriticiteDebit() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(CAPACITE);
        Capacite c = capacite(CAPACITE, d);
        Map<Remontee, Double> pertes = c.criticiteDebit(Scenario.ACTUEL);

        // Sans BS, B -> S tombe a 900 skieurs/h (BC, CG, GS) pour 1400 demandes : perte de 500
        verifier(ids(new ArrayList<>(pertes.keySet())).equals(List.of("BS", "CG", "BC", "GS")), "criticite de debit : ordre");
        verifier(egal(pertes.get(c.remontee("BS")), 500) && egal(pertes.get(c.remontee("GS")), 400), "criticite de debit : valeurs");
        boolean toutOuvert = true;
        for (Liaison a : d.liaisons()) {
            toutOuvert &= a.ouverte();
        }
        verifier(toutOuvert, "la criticite ne ferme rien pour de vrai");
    }

    // ---------- Sessions gestionnaire ----------

    private static void testerComptes() throws IOException {
        List<Compte> comptes = ChargeurCsv.chargerComptes(COMPTES);
        verifier(comptes.size() == 2, "deux comptes gestionnaires charges");
        verifier(comptes.get(0).correspond("chef.pistes", "neige2026"), "bon mot de passe accepte");
        verifier(!comptes.get(0).correspond("chef.pistes", "faux"), "mauvais mot de passe refuse");

        boolean rejete = false;
        try {
            ChargeurCsv.chargerComptes(COMPTES_DOUBLON);
        } catch (IOException e) {
            rejete = e.getMessage().contains("Compte en double");
        }
        verifier(rejete, "un identifiant en double est rejete");
    }

    // ---------- Extension F15 : recherche multicritere ----------

    private static void testerMulticritere() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(MINI);
        Multicritere mc = new Multicritere(d);
        Criteres tout = duree(Niveau.NOIR);

        // S -> R -> B par la rouge (8 min, rouge) et S -> G -> C -> B (11 min, bleu) ;
        // S -> R -> B par la verte (11 min, rouge) est battu par le second
        List<Compromis> front = mc.compromis("S", "B", tout);
        verifier(front.size() == 2, "F15 deux compromis entre S et B");
        verifier(ids(front.get(0).itineraire().arcs()).equals(List.of("SR", "RB_R"))
                && front.get(0).difficulte() == Niveau.ROUGE, "F15 le plus rapide est la rouge");
        verifier(ids(front.get(1).itineraire().arcs()).equals(List.of("SG", "GC", "CB"))
                && front.get(1).difficulte() == Niveau.BLEU && egal(front.get(1).duree(), 11), "F15 le plus facile est bleu en 11 min");

        // le premier compromis est aussi la reponse de Dijkstra sur la duree
        Moteur m = new Moteur(d);
        verifier(egal(front.get(0).duree(), m.itineraire("S", "B", tout).orElseThrow().duree()),
                "F15 le compromis le plus rapide egale Dijkstra");

        verifier(mc.compromis("S", "B", duree(Niveau.VERT)).isEmpty(), "F15 aucun compromis en vert depuis S");

        d.changerEtat("RB_R", false);
        verifier(mc.compromis("S", "B", tout).size() == 1, "F15 apres fermeture de RB_R il reste un seul compromis");
    }

    // ---------- Extension F19 : historique des ouvertures et fermetures ----------

    private static void testerHistorique() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(MINI);
        Path dossier = Files.createTempDirectory("snowride");
        Files.copy(MINI.resolve("points.csv"), dossier.resolve("points.csv"));
        Files.copy(MINI.resolve("liaisons.csv"), dossier.resolve("liaisons.csv"));

        verifier(JournalCsv.lire(dossier, d).evenements().isEmpty(), "F19 sans fichier, l'historique est vide");

        LocalDateTime t = LocalDateTime.of(2026, 12, 1, 9, 30);
        JournalCsv.ajouter(dossier, new Evenement(t, "chef.pistes", "BS", false));
        JournalCsv.ajouter(dossier, new Evenement(t.plusHours(2), "resp.remontees", "BS", true));
        JournalCsv.ajouter(dossier, new Evenement(t.plusHours(3), "chef.pistes", "SR", false));

        Historique h = JournalCsv.lire(dossier, d);
        verifier(h.evenements().size() == 3 && h.evenements().get(0).date().equals(t),
                "F19 les evenements sont relus dans l'ordre");
        verifier(h.evenements("BS").size() == 2 && h.evenements("BS").get(1).gestionnaire().equals("resp.remontees"),
                "F19 filtre par liaison avec le bon gestionnaire");

        Files.writeString(dossier.resolve(JournalCsv.FICHIER), "date;gestionnaire;liaison;action\n"
                + "2026-12-01T09:30;chef.pistes;ZZ;FERMETURE\n");
        boolean rejete = false;
        try {
            JournalCsv.lire(dossier, d);
        } catch (IOException e) {
            rejete = e.getMessage().contains(JournalCsv.FICHIER + ":2");
        }
        verifier(rejete, "F19 une liaison inconnue est rejetee avec sa ligne");

        for (String f : List.of("points.csv", "liaisons.csv", JournalCsv.FICHIER)) {
            Files.deleteIfExists(dossier.resolve(f));
        }
        Files.delete(dossier);
    }

    // ---------- Domaine plus grand : station (14 points, 30 liaisons) ----------

    private static void testerStation() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(STATION);
        Moteur m = new Moteur(d);
        verifier(d.points().size() == 14 && d.liaisons().size() == 30, "station : 14 points et 30 liaisons charges");
        verifier(m.horsAccesStructurel().isEmpty(), "station : aucun point isole");

        // seul acces au glacier : TC_VIL (6) + TS_COL (1 + 1600/300) + TPH_GL (3 + 1900/600) = 18,5 min
        Itineraire glacier = m.itineraire("BV", "GL", duree(Niveau.NOIR)).orElseThrow();
        verifier(ids(glacier.arcs()).equals(List.of("TC_VIL", "TS_COL", "TPH_GL")), "station : BV -> GL par la telecabine");
        verifier(egal(glacier.duree(), 18.5), "station : BV -> GL = 18,5 min");

        // TE_CO est fermee dans le fichier : elle ne doit jamais etre utilisee
        Itineraire teteVersCol = m.itineraire("TE", "CO", duree(Niveau.NOIR)).orElseThrow();
        verifier(!ids(teteVersCol.arcs()).contains("TE_CO"), "station : une piste fermee n'est pas proposee");

        verifier(m.critiques().keySet().equals(Set.of("TS_COL", "TPH_GL", "TS_TET", "TK_CRE", "TK_AIG",
                "AN_CR", "CR_PA", "TE_PA", "SP_RE")), "station : 9 liaisons critiques");
        // deux entrees : fermer la telecabine du village ne coupe aucun point
        verifier(m.impact("TC_VIL").inaccessibles().isEmpty(), "station : fermer TC_VIL ne rend aucun point inaccessible");

        Capacite c = capacite(STATION, d);
        Flot f = c.flotMaximal(d.point("BV"), d.point("GL"), Scenario.ACTUEL);
        verifier(egal(f.valeur(), 1000) && ids(f.coupe()).equals(List.of("TPH_GL")), "station : flot BV -> GL limite par TPH_GL");
        verifier(c.analyser(Scenario.ACTUEL).goulots().get(0).remontee().id.equals("TS_COL"), "station : TS_COL est le pire goulot");
    }

    // ---------- P3 avec budget de temps : le plus de pistes en une duree donnee ----------

    private static void testerGlisseDuree() throws IOException {
        Moteur m = new Moteur(ChargeurCsv.charger(MINI));
        Criteres tout = duree(Niveau.NOIR);
        // en 16 min depuis B avec retour : BS (8) + SR (5) + RB_R (3) = 16 min, 2 400 + 1 440 m de piste
        Itineraire boucle = m.glisseDuree("B", 16, true, tout).orElseThrow();
        verifier(boucle.longueurPistes() == 3840 && boucle.duree() <= 16 + 1e-9
                && boucle.arrivee().id().equals("B"), "glisse en 16 min avec retour : 3 840 m de piste");
        verifier(m.glisseDuree("B", 15, true, tout).isEmpty(), "glisse en 15 min avec retour : impossible");
        // sans retour, en 12 min : BS (8) puis SG (4) jusqu'a G
        Itineraire aller = m.glisseDuree("B", 12, false, tout).orElseThrow();
        verifier(aller.longueurPistes() == 1680 && aller.arrivee().id().equals("G"), "glisse en 12 min sans retour : SG");
        boolean refuse = false;
        try {
            m.glisseDuree("B", 0, true, tout);
        } catch (IllegalArgumentException e) {
            refuse = true;
        }
        verifier(refuse, "glisse : une duree nulle est refusee");
    }

    // ---------- Infrastructures et reprise de l'etat apres redemarrage ----------

    private static void testerInfrastructuresEtReprise() throws IOException {
        DomaineSkiable d = ChargeurCsv.charger(MINI);
        Point restaurant = d.point("R");
        d.changerEtatInfrastructure("R", false);
        verifier(!d.infrastructureOuverte(restaurant) && new Moteur(d).itineraire("S", "B", duree(Niveau.NOIR)).isPresent(),
                "fermer le restaurant ne coupe pas les pistes qui y passent");
        boolean refuse = false;
        try {
            d.changerEtatInfrastructure("B", false);
        } catch (IllegalArgumentException e) {
            refuse = true;
        }
        verifier(refuse, "on ne peut fermer comme infrastructure qu'un point INFRASTRUCTURE");

        Path dossier = Files.createTempDirectory("snowride");
        Files.copy(MINI.resolve("points.csv"), dossier.resolve("points.csv"));
        Files.copy(MINI.resolve("liaisons.csv"), dossier.resolve("liaisons.csv"));
        LocalDateTime t = LocalDateTime.of(2026, 12, 1, 9, 30);
        JournalCsv.ajouter(dossier, new Evenement(t, "chef.pistes", "RB_R", false));
        JournalCsv.ajouter(dossier, new Evenement(t.plusHours(1), "chef.pistes", "R", false));
        JournalCsv.ajouter(dossier, new Evenement(t.plusHours(2), "chef.pistes", "BS", false));
        JournalCsv.ajouter(dossier, new Evenement(t.plusHours(3), "chef.pistes", "BS", true));

        DomaineSkiable relu = ChargeurCsv.charger(dossier);
        int retablis = JournalCsv.lire(dossier, relu).appliquer(relu);
        verifier(retablis == 3 && !relu.liaison("RB_R").ouverte() && relu.liaison("BS").ouverte()
                && !relu.infrastructureOuverte(relu.point("R")), "apres redemarrage, l'etat est retabli depuis l'historique");
        verifier(egal(new Moteur(relu).itineraire("S", "B", duree(Niveau.NOIR)).orElseThrow().duree(), 11),
                "apres redemarrage, P1 tient compte de la fermeture de RB_R");

        for (String f : List.of("points.csv", "liaisons.csv", JournalCsv.FICHIER)) {
            Files.deleteIfExists(dossier.resolve(f));
        }
        Files.delete(dossier);
    }
}
