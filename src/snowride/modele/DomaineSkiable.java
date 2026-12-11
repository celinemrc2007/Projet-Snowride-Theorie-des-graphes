package snowride.modele;

import java.util.*;

/**
 * Le domaine skiable est un multigraphe orienté.
 * Chaque liaison est stockée une seule fois ; les deux index (sortants et entrants)
 * pointent vers les mêmes objets.
 */
public class DomaineSkiable {

    private final Map<String, Point> points = new LinkedHashMap<>();
    private final Map<String, Liaison> liaisons = new LinkedHashMap<>();
    private final Map<Point, List<Liaison>> sortants = new HashMap<>();
    private final Map<Point, List<Liaison>> entrants = new HashMap<>();
    private final Set<Point> infrastructuresFermees = new HashSet<>();

    /** Crée un domaine vide. */
    public DomaineSkiable() {
    }

    /**
     * Ajoute un point au domaine.
     *
     * @param p point à ajouter
     * @throws IllegalArgumentException si un point a déjà cet identifiant
     */
    public void ajouter(Point p) {
        if (points.containsKey(p.id())) {
            throw new IllegalArgumentException("Point en double : " + p.id());
        }
        points.put(p.id(), p);
        sortants.put(p, new ArrayList<>());
        entrants.put(p, new ArrayList<>());
    }

    /**
     * Ajoute une liaison entre deux points déjà présents.
     *
     * @param a liaison à ajouter
     * @throws IllegalArgumentException si une extrémité est inconnue ou si l'identifiant existe déjà
     */
    public void ajouter(Liaison a) {
        if (point(a.depart.id()) != a.depart || point(a.arrivee.id()) != a.arrivee) {
            throw new IllegalArgumentException("Extrémités hors domaine : " + a.id);
        }
        if (liaisons.containsKey(a.id)) {
            throw new IllegalArgumentException("Arc en double : " + a.id);
        }
        liaisons.put(a.id, a);
        sortants.get(a.depart).add(a);
        entrants.get(a.arrivee).add(a);
    }

    /**
     * Cherche un point par son identifiant.
     *
     * @param id identifiant du point
     * @return le point
     * @throws IllegalArgumentException si le point n'existe pas
     */
    public Point point(String id) {
        Point p = points.get(id);
        if (p == null) {
            throw new IllegalArgumentException("Point inconnu : " + id);
        }
        return p;
    }

    /**
     * Cherche une liaison par son identifiant.
     *
     * @param id identifiant de la liaison
     * @return la liaison
     * @throws IllegalArgumentException si la liaison n'existe pas
     */
    public Liaison liaison(String id) {
        Liaison a = liaisons.get(id);
        if (a == null) {
            throw new IllegalArgumentException("Arc inconnu : " + id);
        }
        return a;
    }

    /**
     * Ouvre ou ferme une liaison. Les index ne changent pas : les algorithmes ignorent les liaisons fermées.
     *
     * @param id      identifiant de la liaison
     * @param ouverte nouvel état
     * @throws IllegalArgumentException si la liaison n'existe pas
     */
    public void changerEtat(String id, boolean ouverte) {
        liaison(id).setOuverte(ouverte);
    }

    /**
     * Indique si un identifiant désigne une infrastructure (restaurant, salle hors-sac, sanitaires...).
     *
     * @param id identifiant d'un point ou d'une liaison
     * @return true si c'est un point de type INFRASTRUCTURE
     */
    public boolean estInfrastructure(String id) {
        Point p = points.get(id);
        return p != null && p.type() == TypePoint.INFRASTRUCTURE;
    }

    /**
     * Ouvre ou ferme une infrastructure. Le graphe ne change pas : on peut toujours passer par ce point,
     * mais le service (restaurant, sanitaires...) n'est plus disponible.
     *
     * @param id     identifiant de l'infrastructure
     * @param ouvert nouvel état
     * @throws IllegalArgumentException si le point n'existe pas ou n'est pas une infrastructure
     */
    public void changerEtatInfrastructure(String id, boolean ouvert) {
        Point p = point(id);
        if (p.type() != TypePoint.INFRASTRUCTURE) {
            throw new IllegalArgumentException(id + " n'est pas une infrastructure");
        }
        if (ouvert) {
            infrastructuresFermees.remove(p);
        } else {
            infrastructuresFermees.add(p);
        }
    }

    /**
     * État d'une infrastructure.
     *
     * @param p point de type INFRASTRUCTURE
     * @return true si elle est ouverte
     */
    public boolean infrastructureOuverte(Point p) {
        return !infrastructuresFermees.contains(p);
    }

    /**
     * Toutes les infrastructures du domaine, dans l'ordre du fichier.
     *
     * @return liste des points de type INFRASTRUCTURE
     */
    public List<Point> infrastructures() {
        List<Point> resultat = new ArrayList<>();
        for (Point p : points.values()) {
            if (p.type() == TypePoint.INFRASTRUCTURE) {
                resultat.add(p);
            }
        }
        return resultat;
    }

    /**
     * Tous les points, dans l'ordre du fichier.
     *
     * @return vue non modifiable des points
     */
    public Collection<Point> points() {
        return Collections.unmodifiableCollection(points.values());
    }

    /**
     * Toutes les liaisons, dans l'ordre du fichier.
     *
     * @return vue non modifiable des liaisons
     */
    public Collection<Liaison> liaisons() {
        return Collections.unmodifiableCollection(liaisons.values());
    }

    /**
     * Liaisons qui partent d'un point, ou qui y arrivent.
     *
     * @param p       point considéré
     * @param inverse false pour les arcs sortants, true pour les arcs entrants
     * @return liste non modifiable des liaisons
     */
    public List<Liaison> arcs(Point p, boolean inverse) {
        if (inverse) {
            return Collections.unmodifiableList(entrants.get(p));
        }
        return Collections.unmodifiableList(sortants.get(p));
    }

    /**
     * Les entrées du domaine : bas de station et parkings.
     *
     * @return liste des points d'entrée
     */
    public List<Point> entrees() {
        List<Point> resultat = new ArrayList<>();
        for (Point p : points.values()) {
            if (p.type() == TypePoint.BAS_STATION || p.type() == TypePoint.PARKING) {
                resultat.add(p);
            }
        }
        return resultat;
    }
}
