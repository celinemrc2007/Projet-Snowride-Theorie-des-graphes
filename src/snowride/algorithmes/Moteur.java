package snowride.algorithmes;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import snowride.modele.*;

/** Algorithmes du rendu 3 : Dijkstra (P1 a P3) et parcours en largeur (P4 a P6). */
public class Moteur {

    // Un etat du graphe d'etats : le point ou l'on est et le nombre de descentes deja faites.
    // Pour un itineraire simple, le compteur reste a 0.
    record Etat(Point point, int descentes) {
    }

    private record EntreeFile(Etat etat, double cout) {
    }

    private record Precedent(Etat etat, Liaison arc) {
    }

    private final DomaineSkiable domaine;

    /**
     * Cree un moteur qui travaille sur l'etat courant du domaine.
     *
     * @param domaine domaine skiable
     */
    public Moteur(DomaineSkiable domaine) {
        this.domaine = domaine;
    }

    // ---------- P1 et P2 : meilleur itineraire ----------

    /**
     * P1 et P2 : meilleur itineraire selon les criteres, sur les seules liaisons ouvertes (Dijkstra).
     *
     * @param depart  identifiant du point de depart
     * @param arrivee identifiant du point d'arrivee
     * @param c       preferences du skieur
     * @return l'itineraire, ou vide s'il n'existe aucun chemin admissible
     * @throws IllegalArgumentException si un point est inconnu
     */
    public Optional<Itineraire> itineraire(String depart, String arrivee, Criteres c) {
        Point origine = domaine.point(depart);
        Point destination = domaine.point(arrivee);
        return dijkstra(origine, e -> e.point().equals(destination), c, -1, c::poids);
    }

    // ---------- P3 : parcours de glisse ----------

    /**
     * P3 : parcours le plus rapide avec exactement k descentes (Dijkstra sur le graphe d'etats).
     *
     * @param depart identifiant du point de depart
     * @param k      nombre de descentes, de 1 a 100
     * @param retour true pour finir au point de depart
     * @param c      preferences du skieur (le critere est toujours la duree)
     * @return le parcours, ou vide s'il n'en existe aucun
     * @throws IllegalArgumentException si k est hors limites ou si le point est inconnu
     */
    public Optional<Itineraire> glisse(String depart, int k, boolean retour, Criteres c) {
        if (k < 1 || k > 100) {
            throw new IllegalArgumentException("Nombre de descentes : 1 a 100");
        }
        Point origine = domaine.point(depart);
        Predicate<Etat> fini = e -> e.descentes() == k && (!retour || e.point().equals(origine));
        return dijkstra(origine, fini, c, k, Liaison::duree);
    }

    /**
     * P3 avec un budget de temps : le parcours qui fait skier le plus de metres de piste sans depasser
     * une duree donnee. On peut reprendre plusieurs fois la meme piste, comme un vrai skieur.
     * <p>
     * Programmation dynamique sur le temps (proche d'un sac a dos) : le temps est compte en dixiemes
     * de minute, et meilleur[t][v] est la plus grande longueur de piste skiee en arrivant en v au
     * temps t. Durees arrondies au dixieme superieur : le parcours trouve ne depasse jamais le budget.
     * Complexite O(T - m) en temps et O(T - n) en memoire, avec T = 10 x duree maximale.
     *
     * @param depart    identifiant du point de depart
     * @param dureeMax  duree maximale du parcours en minutes, de 1 a 480
     * @param retour    true pour finir au point de depart
     * @param c         preferences du skieur (niveau, types exclus)
     * @return le parcours, ou vide si aucune descente ne tient dans le budget
     * @throws IllegalArgumentException si la duree est hors limites ou si le point est inconnu
     */
    public Optional<Itineraire> glisseDuree(String depart, double dureeMax, boolean retour, Criteres c) {
        if (!(dureeMax >= 1 && dureeMax <= 480)) {
            throw new IllegalArgumentException("Duree maximale : 1 a 480 minutes");
        }
        Point origine = domaine.point(depart);
        List<Point> sommets = new ArrayList<>(domaine.points());
        Map<Point, Integer> indice = new HashMap<>();
        for (int i = 0; i < sommets.size(); i++) {
            indice.put(sommets.get(i), i);
        }
        List<Liaison> arcs = new ArrayList<>();
        for (Liaison a : domaine.liaisons()) {
            if (c.accepte(a)) {
                arcs.add(a);
            }
        }
        int budget = (int) Math.round(dureeMax * 10);
        int n = sommets.size();
        double[][] meilleur = new double[budget + 1][n];
        Liaison[][] arcPrecedent = new Liaison[budget + 1][n];
        for (double[] ligne : meilleur) {
            Arrays.fill(ligne, Double.NEGATIVE_INFINITY);
        }
        meilleur[0][indice.get(origine)] = 0;
        for (int t = 1; t <= budget; t++) {
            for (Liaison a : arcs) {
                int d = Math.max(1, (int) Math.ceil(a.duree() * 10 - 1e-9));
                if (d > t) {
                    continue;
                }
                double avant = meilleur[t - d][indice.get(a.depart)];
                if (avant == Double.NEGATIVE_INFINITY) {
                    continue;
                }
                double gain = avant + ((a instanceof Piste) ? a.longueur : 0);
                int v = indice.get(a.arrivee);
                if (gain > meilleur[t][v]) {
                    meilleur[t][v] = gain;
                    arcPrecedent[t][v] = a;
                }
            }
        }
        // meilleure fin : plus de metres skies, puis moins de temps
        int finT = -1;
        int finV = -1;
        for (int t = 0; t <= budget; t++) {
            for (int v = 0; v < n; v++) {
                if (retour && v != indice.get(origine)) {
                    continue;
                }
                if (meilleur[t][v] > 0 && (finT < 0 || meilleur[t][v] > meilleur[finT][finV])) {
                    finT = t;
                    finV = v;
                }
            }
        }
        if (finT < 0) {
            return Optional.empty();
        }
        LinkedList<Liaison> chemin = new LinkedList<>();
        int t = finT;
        int v = finV;
        while (t > 0) {
            Liaison a = arcPrecedent[t][v];
            chemin.addFirst(a);
            t -= Math.max(1, (int) Math.ceil(a.duree() * 10 - 1e-9));
            v = indice.get(a.depart);
        }
        return Optional.of(new Itineraire(origine, sommets.get(finV), chemin));
    }

    /**
     * Dijkstra sur le graphe d'etats.
     * k vaut -1 pour un itineraire simple ; sinon on compte les descentes sans depasser k.
     */
    Optional<Itineraire> dijkstra(Point origine, Predicate<Etat> estArrivee, Criteres c,
                                  int k, ToDoubleFunction<Liaison> poids) {
        Etat source = new Etat(origine, 0);
        Map<Etat, Double> distance = new HashMap<>();
        Map<Etat, Precedent> precedent = new HashMap<>();
        PriorityQueue<EntreeFile> file = new PriorityQueue<>(Comparator.comparingDouble(EntreeFile::cout));

        distance.put(source, 0.0);
        file.add(new EntreeFile(source, 0));

        while (!file.isEmpty()) {
            EntreeFile courant = file.poll();
            Etat u = courant.etat();
            if (courant.cout() > distance.get(u)) {
                continue; // entree perimee : on a deja trouve mieux
            }
            if (estArrivee.test(u)) {
                return Optional.of(reconstruire(origine, source, u, precedent));
            }
            for (Liaison a : domaine.arcs(u.point(), false)) {
                if (!c.accepte(a)) {
                    continue;
                }
                int descentes = u.descentes();
                if (k >= 0 && a instanceof Piste) {
                    descentes++;
                }
                if (k >= 0 && descentes > k) {
                    continue;
                }
                Etat v = new Etat(a.arrivee, descentes);
                double nouveauCout = courant.cout() + poids.applyAsDouble(a);
                if (nouveauCout < distance.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    distance.put(v, nouveauCout);
                    precedent.put(v, new Precedent(u, a));
                    file.add(new EntreeFile(v, nouveauCout));
                }
            }
        }
        return Optional.empty();
    }

    // on remonte les arcs precedents depuis l'arrivee ; cela distingue les arcs paralleles
    private Itineraire reconstruire(Point origine, Etat source, Etat arrivee, Map<Etat, Precedent> precedent) {
        LinkedList<Liaison> chemin = new LinkedList<>();
        Etat e = arrivee;
        while (!e.equals(source)) {
            Precedent p = precedent.get(e);
            chemin.addFirst(p.arc());
            e = p.etat();
        }
        return new Itineraire(origine, arrivee.point(), chemin);
    }

    // ---------- P4 a P6 : accessibilite ----------

    /**
     * Parcours en largeur depuis les entrees.
     * inverse = true suit les arcs a l'envers : on obtient les points qui permettent de revenir.
     */
    private Set<Point> parcoursLargeur(boolean inverse, Liaison ignoree, boolean ouvertesSeulement) {
        Set<Point> vus = new LinkedHashSet<>(domaine.entrees());
        Deque<Point> file = new ArrayDeque<>(vus);
        while (!file.isEmpty()) {
            Point p = file.poll();
            for (Liaison a : domaine.arcs(p, inverse)) {
                if (a == ignoree || (ouvertesSeulement && !a.ouverte())) {
                    continue;
                }
                Point voisin = inverse ? a.depart : a.arrivee;
                if (vus.add(voisin)) {
                    file.add(voisin);
                }
            }
        }
        return vus;
    }

    private static Set<Point> difference(Set<Point> a, Set<Point> b) {
        Set<Point> resultat = new LinkedHashSet<>(a);
        resultat.removeAll(b);
        return Collections.unmodifiableSet(resultat);
    }

    /**
     * P4 : simule la fermeture d'une liaison sans modifier le domaine (deux BFS avant et apres).
     *
     * @param id identifiant de la liaison a fermer
     * @return points qui deviendraient inaccessibles ou sans retour
     * @throws IllegalArgumentException si la liaison est inconnue
     */
    public Impact impact(String id) {
        Liaison a = domaine.liaison(id);
        return impact(a, parcoursLargeur(false, null, true), parcoursLargeur(true, null, true));
    }

    private Impact impact(Liaison fermee, Set<Point> accessiblesAvant, Set<Point> retourAvant) {
        Set<Point> accessiblesApres = parcoursLargeur(false, fermee, true);
        Set<Point> retourApres = parcoursLargeur(true, fermee, true);

        Set<Point> sansRetour = new LinkedHashSet<>(difference(retourAvant, retourApres));
        sansRetour.retainAll(accessiblesApres); // on garde ceux qu'on atteint encore
        return new Impact(difference(accessiblesAvant, accessiblesApres), Collections.unmodifiableSet(sansRetour));
    }

    /**
     * P4 apres de vraies fermetures : points perdus par rapport au domaine entierement ouvert.
     *
     * @return points devenus inaccessibles et points sans retour
     */
    public Impact impactEtatActuel() {
        Set<Point> accessiblesSiToutOuvert = parcoursLargeur(false, null, false);
        Set<Point> retourSiToutOuvert = parcoursLargeur(true, null, false);
        Set<Point> accessibles = parcoursLargeur(false, null, true);
        Set<Point> retour = parcoursLargeur(true, null, true);

        Set<Point> sansRetour = new LinkedHashSet<>(difference(retourSiToutOuvert, retour));
        sansRetour.retainAll(accessibles);
        return new Impact(difference(accessiblesSiToutOuvert, accessibles), Collections.unmodifiableSet(sansRetour));
    }

    /**
     * P5 : une liaison est critique si sa fermeture coupe l'acces ou le retour d'au moins un point.
     *
     * @return impact de chaque liaison critique, indexe par identifiant
     */
    public Map<String, Impact> critiques() {
        Set<Point> accessibles = parcoursLargeur(false, null, true);
        Set<Point> retour = parcoursLargeur(true, null, true);
        Map<String, Impact> resultat = new LinkedHashMap<>();
        for (Liaison a : domaine.liaisons()) {
            if (!a.ouverte()) {
                continue;
            }
            Impact i = impact(a, accessibles, retour);
            if (!i.inaccessibles().isEmpty() || !i.sansRetour().isEmpty()) {
                resultat.put(a.id, i);
            }
        }
        return Collections.unmodifiableMap(resultat);
    }

    /**
     * P6 : points jamais atteignables depuis une entree, meme avec toutes les liaisons ouvertes.
     *
     * @return points isoles
     */
    public Set<Point> horsAccesStructurel() {
        return difference(new LinkedHashSet<>(domaine.points()), parcoursLargeur(false, null, false));
    }
}
