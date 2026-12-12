package snowride.algorithmes;

import java.util.*;
import snowride.modele.*;

/**
 * Evolution des besoins : capacite des remontees et goulots d'etranglement.
 *
 * Deux indicateurs complementaires :
 *  - le flot maximal (Edmonds-Karp) donne ce que le domaine peut transporter au mieux,
 *    et sa coupe minimale donne les remontees qui limitent ce debit (goulot structurel) ;
 *  - l'affectation de la demande donne la charge reelle de chaque remontee quand les skieurs
 *    prennent le trajet le plus rapide, en tenant compte des files d'attente (goulot d'usage).
 *
 * Aucune methode ne modifie le domaine.
 */
public class Capacite {

    /** A partir de 80 % de sa capacite, une remontee est signalee comme tendue. */
    public static final double SEUIL_TENDU = 0.8;

    // Fonction de congestion BPR (Bureau of Public Roads) : t = t0 * (1 + ALPHA * taux^BETA)
    private static final double ALPHA = 0.15;
    private static final double BETA = 4;
    // Au-dela de 100 %, la file grossit pendant la periode de pointe (en minutes)
    private static final double PERIODE_POINTE = 60;
    // Nombre d'iterations de la methode des moyennes successives
    private static final int NB_ITERATIONS = 200;
    private static final double EPSILON = 1e-9;

    private final DomaineSkiable domaine;
    private final Moteur moteur;
    private final List<Demande> demandes;

    /**
     * Prepare l'analyse de capacite d'un domaine.
     *
     * @param domaine  domaine skiable
     * @param demandes flux de skieurs en periode de pointe (peut etre vide)
     */
    public Capacite(DomaineSkiable domaine, List<Demande> demandes) {
        this.domaine = domaine;
        this.moteur = new Moteur(domaine);
        this.demandes = List.copyOf(demandes);
    }

    /**
     * Demandes utilisees pour l'analyse.
     *
     * @return liste non modifiable des demandes
     */
    public List<Demande> demandes() {
        return demandes;
    }

    // =====================================================================
    // Scenarios d'amelioration
    // =====================================================================

    /**
     * Cherche une remontee par son identifiant.
     *
     * @param id identifiant
     * @return la remontee
     * @throws IllegalArgumentException si la liaison n'existe pas ou si c'est une piste
     */
    public Remontee remontee(String id) {
        Liaison a = domaine.liaison(id);
        if (!(a instanceof Remontee r)) {
            throw new IllegalArgumentException("Ce n'est pas une remontee : " + id);
        }
        return r;
    }

    /**
     * Strategie 1 : augmenter la capacite d'une remontee.
     *
     * @param id      identifiant de la remontee
     * @param facteur coefficient applique au debit (1.5 = +50 %)
     * @return le scenario correspondant
     * @throws IllegalArgumentException si le facteur est invalide ou si ce n'est pas une remontee
     */
    public Scenario augmenter(String id, double facteur) {
        if (!Double.isFinite(facteur) || facteur <= 0) {
            throw new IllegalArgumentException("Facteur invalide");
        }
        Remontee r = remontee(id);
        Scenario.Modification m = new Scenario.Modification(r.type, r.debit * facteur, r.vitesse);
        return new Scenario("Augmenter " + id + " x" + facteur, Map.of(id, m));
    }

    /**
     * Strategie 2 : remplacer une remontee par un equipement d'un autre type.
     * Le debit et la vitesse deviennent ceux du nouveau type.
     *
     * @param id          identifiant de la remontee
     * @param nouveauType type de la nouvelle installation
     * @return le scenario correspondant
     * @throws IllegalArgumentException si ce n'est pas une remontee
     */
    public Scenario remplacer(String id, TypeRemontee nouveauType) {
        remontee(id); // verifie que c'est bien une remontee
        Scenario.Modification m = new Scenario.Modification(nouveauType, nouveauType.debitTypique, nouveauType.vitesseTypique);
        return new Scenario("Remplacer " + id + " par " + nouveauType, Map.of(id, m));
    }

    /**
     * Strategie 3 : doubler une remontee par une seconde installation identique.
     * Dans le reseau, cela revient a doubler sa capacite.
     *
     * @param id identifiant de la remontee
     * @return le scenario correspondant
     * @throws IllegalArgumentException si ce n'est pas une remontee
     */
    public Scenario doubler(String id) {
        Remontee r = remontee(id);
        Scenario.Modification m = new Scenario.Modification(r.type, 2.0 * r.debit, r.vitesse);
        return new Scenario("Doubler " + id, Map.of(id, m));
    }

    // Capacite et temps d'une remontee dans un scenario

    private double capacite(Remontee r, Scenario s) {
        Scenario.Modification m = s.modifications().get(r.id);
        if (m == null) {
            return r.debit;
        }
        return m.debit();
    }

    private TypeRemontee type(Remontee r, Scenario s) {
        Scenario.Modification m = s.modifications().get(r.id);
        if (m == null) {
            return r.type;
        }
        return m.type();
    }

    // temps sans file d'attente supplementaire
    private double tempsLibre(Liaison a, Scenario s) {
        if (!(a instanceof Remontee r)) {
            return a.duree();
        }
        Scenario.Modification m = s.modifications().get(r.id);
        if (m == null) {
            return r.duree();
        }
        return r.attente + r.longueur / m.vitesse() / 60;
    }

    // temps quand la liaison transporte "charge" skieurs/h
    private double temps(Liaison a, Scenario s, double charge) {
        if (!(a instanceof Remontee r)) {
            return a.duree(); // une piste n'a pas de limite de capacite
        }
        double taux = charge / capacite(r, s);
        double t = tempsLibre(a, s) * (1 + ALPHA * Math.pow(Math.min(taux, 1), BETA));
        if (taux > 1) {
            // le surplus attend : en moyenne la moitie de ce qui s'accumule sur la periode
            t += PERIODE_POINTE * (taux - 1) / 2;
        }
        return t;
    }

    // =====================================================================
    // Flot maximal (Edmonds-Karp) et coupe minimale
    // =====================================================================

    // Arc du graphe residuel. Chaque liaison donne un arc aller et un arc retour.
    private static class Arc {
        final int destination;
        final Liaison liaison; // null pour un arc retour
        double residu;         // capacite encore disponible
        int inverse;           // position de l'arc oppose dans la liste de "destination"

        Arc(int destination, double residu, Liaison liaison) {
            this.destination = destination;
            this.residu = residu;
            this.liaison = liaison;
        }
    }

    /**
     * Debit maximal de skieurs entre deux points (Edmonds-Karp) et coupe minimale.
     * Complexite : O(n x m2) pour n points et m liaisons.
     *
     * @param source point de depart des skieurs
     * @param puits  point d'arrivee
     * @param s      scenario a appliquer
     * @return la valeur du flot et les remontees de la coupe minimale
     * @throws IllegalArgumentException si la source et le puits sont identiques
     */
    public Flot flotMaximal(Point source, Point puits, Scenario s) {
        return flotMaximal(source, puits, s, null);
    }

    // liaisonFermee : liaison a ignorer (pour simuler sa fermeture), ou null
    private Flot flotMaximal(Point source, Point puits, Scenario s, Liaison liaisonFermee) {
        if (source.equals(puits)) {
            throw new IllegalArgumentException("Source et puits identiques");
        }

        // 1. On numerote les points
        List<Point> liste = new ArrayList<>(domaine.points());
        Map<Point, Integer> numero = new HashMap<>();
        for (int i = 0; i < liste.size(); i++) {
            numero.put(liste.get(i), i);
        }

        // 2. On construit le graphe residuel
        List<List<Arc>> graphe = new ArrayList<>();
        for (int i = 0; i < liste.size(); i++) {
            graphe.add(new ArrayList<>());
        }
        for (Liaison a : domaine.liaisons()) {
            if (!a.ouverte() || a == liaisonFermee) {
                continue;
            }
            double cap = Double.POSITIVE_INFINITY; // une piste ne limite pas le flux
            if (a instanceof Remontee r) {
                cap = capacite(r, s);
            }
            ajouterArc(graphe, numero.get(a.depart), numero.get(a.arrivee), cap, a);
        }

        int s0 = numero.get(source);
        int t = numero.get(puits);
        double total = 0;

        // 3. Tant qu'il existe un chemin augmentant (trouve par BFS), on y fait passer le maximum
        Arc[] arcVers = cheminAugmentant(graphe, s0, t);
        while (arcVers != null) {
            double goulot = Double.POSITIVE_INFINITY;
            for (int v = t; v != s0; v = origine(graphe, arcVers[v])) {
                goulot = Math.min(goulot, arcVers[v].residu);
            }
            if (Double.isInfinite(goulot)) {
                // on peut descendre jusqu'au puits sans remontee : pas de limite
                return new Flot(Double.POSITIVE_INFINITY, List.of());
            }
            for (int v = t; v != s0; v = origine(graphe, arcVers[v])) {
                Arc a = arcVers[v];
                a.residu -= goulot;
                graphe.get(a.destination).get(a.inverse).residu += goulot;
            }
            total += goulot;
            arcVers = cheminAugmentant(graphe, s0, t);
        }

        // 4. Coupe minimale : remontees qui sortent de la zone encore atteignable depuis la source
        boolean[] atteint = atteignables(graphe, s0);
        List<Remontee> coupe = new ArrayList<>();
        for (int u = 0; u < graphe.size(); u++) {
            if (!atteint[u]) {
                continue;
            }
            for (Arc a : graphe.get(u)) {
                if (a.liaison instanceof Remontee r && !atteint[a.destination]) {
                    coupe.add(r);
                }
            }
        }
        coupe.sort(Comparator.comparing(r -> r.id));
        return new Flot(total, coupe);
    }

    private static void ajouterArc(List<List<Arc>> graphe, int u, int v, double capacite, Liaison liaison) {
        Arc aller = new Arc(v, capacite, liaison);
        Arc retour = new Arc(u, 0, null);
        aller.inverse = graphe.get(v).size();
        retour.inverse = graphe.get(u).size();
        graphe.get(u).add(aller);
        graphe.get(v).add(retour);
    }

    // point de depart d'un arc : c'est la destination de son arc oppose
    private static int origine(List<List<Arc>> graphe, Arc a) {
        return graphe.get(a.destination).get(a.inverse).destination;
    }

    // BFS dans le graphe residuel ; renvoie l'arc utilise pour atteindre chaque point, ou null
    private static Arc[] cheminAugmentant(List<List<Arc>> graphe, int source, int puits) {
        Arc[] arcVers = new Arc[graphe.size()];
        boolean[] vu = new boolean[graphe.size()];
        Deque<Integer> file = new ArrayDeque<>();
        file.add(source);
        vu[source] = true;
        while (!file.isEmpty()) {
            int u = file.poll();
            if (u == puits) {
                return arcVers;
            }
            for (Arc a : graphe.get(u)) {
                if (a.residu > EPSILON && !vu[a.destination]) {
                    vu[a.destination] = true;
                    arcVers[a.destination] = a;
                    file.add(a.destination);
                }
            }
        }
        return null;
    }

    private static boolean[] atteignables(List<List<Arc>> graphe, int source) {
        boolean[] atteint = new boolean[graphe.size()];
        Deque<Integer> file = new ArrayDeque<>();
        file.add(source);
        atteint[source] = true;
        while (!file.isEmpty()) {
            int u = file.poll();
            for (Arc a : graphe.get(u)) {
                if (a.residu > EPSILON && !atteint[a.destination]) {
                    atteint[a.destination] = true;
                    file.add(a.destination);
                }
            }
        }
        return atteint;
    }

    // =====================================================================
    // Affectation de la demande (methode des moyennes successives)
    // =====================================================================

    /**
     * Charge de chaque liaison quand chaque demande prend le trajet le plus rapide.
     * Comme les temps dependent des charges, on repete le calcul et on fait la moyenne
     * entre l'ancienne repartition et la nouvelle (pas de 1/n) jusqu'a stabilisation.
     */
    private Map<Liaison, Double> affecterDemande(Scenario s) {
        Map<Liaison, Double> charge = new HashMap<>();
        for (int n = 1; n <= NB_ITERATIONS; n++) {
            Map<Liaison, Double> nouvelle = new HashMap<>();
            for (Demande d : demandes) {
                Optional<Itineraire> chemin = cheminLePlusRapide(d, s, charge);
                if (chemin.isPresent()) {
                    for (Liaison a : chemin.get().arcs()) {
                        nouvelle.merge(a, d.debit(), Double::sum);
                    }
                }
            }
            Set<Liaison> concernees = new HashSet<>(charge.keySet());
            concernees.addAll(nouvelle.keySet());
            for (Liaison a : concernees) {
                double ancienne = charge.getOrDefault(a, 0.0);
                double cible = nouvelle.getOrDefault(a, 0.0);
                charge.put(a, ancienne + (cible - ancienne) / n);
            }
        }
        return charge;
    }

    private Optional<Itineraire> cheminLePlusRapide(Demande d, Scenario s, Map<Liaison, Double> charge) {
        Criteres sansFiltre = new Criteres(Niveau.NOIR, Set.of(), Set.of(), Critere.DUREE);
        return moteur.dijkstra(d.origine(), e -> e.point().equals(d.destination()), sansFiltre, -1,
                a -> temps(a, s, charge.getOrDefault(a, 0.0)));
    }

    /**
     * Calcule tous les indicateurs d'un scenario : charge, taux et temps de chaque remontee,
     * flot maximal de chaque demande, temps moyen par skieur.
     *
     * @param s scenario a analyser
     * @return le bilan du scenario
     */
    public Bilan analyser(Scenario s) {
        Map<Liaison, Double> charge = affecterDemande(s);

        // demande qui n'a aucun chemin possible
        double nonServie = 0;
        double servie = 0;
        for (Demande d : demandes) {
            if (cheminLePlusRapide(d, s, charge).isEmpty()) {
                nonServie += d.debit();
            } else {
                servie += d.debit();
            }
        }

        // flot maximal de chaque demande ; on retient les coupes des demandes deja proches de la limite
        Map<Demande, Flot> flots = new LinkedHashMap<>();
        Set<Remontee> goulotsStructurels = new HashSet<>();
        for (Demande d : demandes) {
            Flot f = flotMaximal(d.origine(), d.destination(), s);
            flots.put(d, f);
            if (d.debit() >= SEUIL_TENDU * f.valeur()) {
                goulotsStructurels.addAll(f.coupe());
            }
        }

        // indicateurs par remontee et temps total passe par les skieurs
        List<Indicateur> indicateurs = new ArrayList<>();
        double tempsTotal = 0;
        for (Liaison a : domaine.liaisons()) {
            if (!a.ouverte()) {
                continue;
            }
            double x = charge.getOrDefault(a, 0.0);
            tempsTotal += x * temps(a, s, x);
            if (a instanceof Remontee r) {
                indicateurs.add(new Indicateur(r, type(r, s), capacite(r, s), x, temps(a, s, x),
                        goulotsStructurels.contains(r)));
            }
        }
        double tempsMoyen = (servie > 0) ? tempsTotal / servie : 0;
        return new Bilan(s, indicateurs, flots, tempsMoyen, nonServie);
    }

    // =====================================================================
    // Criticite de debit (extension de P5)
    // =====================================================================

    // demande transportable : pour chaque demande, min(demande, flot maximal)
    private double demandeTransportable(Scenario s, Liaison liaisonFermee) {
        double total = 0;
        for (Demande d : demandes) {
            double flot = flotMaximal(d.origine(), d.destination(), s, liaisonFermee).valeur();
            total += Math.min(d.debit(), flot);
        }
        return total;
    }

    /**
     * Criticite de debit (extension de P5) : pour chaque remontee ouverte, nombre de skieurs/h
     * qui ne pourraient plus etre transportes si on la fermait. Chaque demande est evaluee separement.
     *
     * @param s scenario a appliquer
     * @return perte de chaque remontee qui en provoque une, de la plus forte a la plus faible
     */
    public Map<Remontee, Double> criticiteDebit(Scenario s) {
        double avant = demandeTransportable(s, null);
        List<Map.Entry<Remontee, Double>> pertes = new ArrayList<>();
        for (Liaison a : domaine.liaisons()) {
            if (a.ouverte() && a instanceof Remontee r) {
                double perte = avant - demandeTransportable(s, r);
                if (perte > EPSILON) {
                    pertes.add(Map.entry(r, perte));
                }
            }
        }
        pertes.sort(Map.Entry.<Remontee, Double>comparingByValue().reversed());

        Map<Remontee, Double> resultat = new LinkedHashMap<>();
        for (Map.Entry<Remontee, Double> e : pertes) {
            resultat.put(e.getKey(), e.getValue());
        }
        return resultat;
    }

    // =====================================================================
    // Comparaison des strategies
    // =====================================================================

    /**
     * Pour chaque goulot, teste les trois strategies et classe les scenarios par temps moyen.
     *
     * @return bilans des scenarios, du meilleur au moins bon
     */
    public List<Bilan> strategies() {
        Bilan actuel = analyser(Scenario.ACTUEL);
        List<Bilan> resultats = new ArrayList<>();
        for (Indicateur i : actuel.goulots()) {
            Remontee r = i.remontee();
            resultats.add(analyser(augmenter(r.id, 1.5)));
            for (TypeRemontee t : List.of(TypeRemontee.TELESIEGE, TypeRemontee.TELECABINE, TypeRemontee.TELEPHERIQUE)) {
                // on ne remplace que par un type different et plus performant
                if (t != r.type && t.debitTypique > r.debit) {
                    resultats.add(analyser(remplacer(r.id, t)));
                }
            }
            resultats.add(analyser(doubler(r.id)));
        }
        resultats.sort(Comparator.comparingDouble(Bilan::tempsMoyen).thenComparingDouble(Bilan::tauxMax));
        return resultats;
    }
}
