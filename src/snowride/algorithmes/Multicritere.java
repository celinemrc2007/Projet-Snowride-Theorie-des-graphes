package snowride.algorithmes;

import java.util.*;
import snowride.modele.*;

/**
 * F15 : recherche multicritere par l'algorithme de Martins (1984), une extension de Dijkstra.
 *
 * <p>On minimise trois criteres a la fois : la duree, la difficulte (niveau de la piste la plus
 * difficile du trajet) et le nombre de remontees. Il n'y a en general pas un seul meilleur trajet :
 * on renvoie tous les compromis, c'est-a-dire les trajets qu'aucun autre ne bat sur les trois
 * criteres en meme temps (front de Pareto).</p>
 *
 * <p>Chaque point garde plusieurs etiquettes au lieu d'une seule distance. On traite les etiquettes
 * dans l'ordre lexicographique (duree, difficulte, remontees) et on jette celles qui sont dominees.</p>
 */
public class Multicritere {

    // Une etiquette = un chemin partiel qui arrive en un point, avec ses trois couts.
    // niveau vaut -1 tant que le chemin ne contient aucune piste.
    private static final class Etiquette {
        final Point point;
        final double duree;
        final int niveau;
        final int remontees;
        final Etiquette precedente;
        final Liaison arc;
        boolean supprimee;

        Etiquette(Point point, double duree, int niveau, int remontees, Etiquette precedente, Liaison arc) {
            this.point = point;
            this.duree = duree;
            this.niveau = niveau;
            this.remontees = remontees;
            this.precedente = precedente;
            this.arc = arc;
        }

        // a domine b si a est au moins aussi bon sur les trois criteres (egalite comprise)
        boolean domine(Etiquette b) {
            return duree <= b.duree + 1e-9 && niveau <= b.niveau && remontees <= b.remontees;
        }
    }

    private static final Comparator<Etiquette> ORDRE = Comparator
            .comparingDouble((Etiquette e) -> e.duree)
            .thenComparingInt(e -> e.niveau)
            .thenComparingInt(e -> e.remontees);

    private final DomaineSkiable domaine;

    /**
     * Cree la recherche sur l'etat courant du domaine.
     *
     * @param domaine domaine skiable
     */
    public Multicritere(DomaineSkiable domaine) {
        this.domaine = domaine;
    }

    /**
     * Calcule tous les compromis entre deux points, tries du plus rapide au plus lent.
     * Seules les liaisons ouvertes et acceptees par les criteres sont utilisees.
     *
     * @param depart  identifiant du point de depart
     * @param arrivee identifiant du point d'arrivee
     * @param c       filtres du skieur (niveau maximal, types exclus) ; le critere est ignore
     * @return les compromis, ou une liste vide si aucun trajet n'existe
     * @throws IllegalArgumentException si un point est inconnu
     */
    public List<Compromis> compromis(String depart, String arrivee, Criteres c) {
        Point origine = domaine.point(depart);
        Point destination = domaine.point(arrivee);

        Map<Point, List<Etiquette>> etiquettes = new HashMap<>();
        PriorityQueue<Etiquette> file = new PriorityQueue<>(ORDRE);
        Etiquette initiale = new Etiquette(origine, 0, -1, 0, null, null);
        etiquettes.computeIfAbsent(origine, p -> new ArrayList<>()).add(initiale);
        file.add(initiale);

        List<Compromis> resultat = new ArrayList<>();
        while (!file.isEmpty()) {
            Etiquette e = file.poll();
            if (e.supprimee) {
                continue; // dominee entre-temps par une meilleure etiquette
            }
            if (e.point.equals(destination)) {
                resultat.add(compromis(origine, e));
                continue; // repartir de l'arrivee ne peut rien ameliorer
            }
            for (Liaison a : domaine.arcs(e.point, false)) {
                if (c.accepte(a)) {
                    prolonger(e, a, etiquettes, file);
                }
            }
        }
        return resultat;
    }

    // cree l'etiquette e + a et la garde seulement si aucune etiquette du point d'arrivee ne la domine
    private static void prolonger(Etiquette e, Liaison a, Map<Point, List<Etiquette>> etiquettes,
                                  PriorityQueue<Etiquette> file) {
        int niveau = e.niveau;
        int remontees = e.remontees;
        if (a instanceof Piste p) {
            niveau = Math.max(niveau, p.niveau.ordinal());
        } else {
            remontees++;
        }
        Etiquette nouvelle = new Etiquette(a.arrivee, e.duree + a.duree(), niveau, remontees, e, a);

        List<Etiquette> liste = etiquettes.computeIfAbsent(a.arrivee, p -> new ArrayList<>());
        for (Etiquette existante : liste) {
            if (existante.domine(nouvelle)) {
                return;
            }
        }
        Iterator<Etiquette> it = liste.iterator();
        while (it.hasNext()) {
            Etiquette existante = it.next();
            if (nouvelle.domine(existante)) {
                existante.supprimee = true;
                it.remove();
            }
        }
        liste.add(nouvelle);
        file.add(nouvelle);
    }

    private static Compromis compromis(Point origine, Etiquette fin) {
        LinkedList<Liaison> arcs = new LinkedList<>();
        for (Etiquette e = fin; e.arc != null; e = e.precedente) {
            arcs.addFirst(e.arc);
        }
        Niveau difficulte = fin.niveau < 0 ? null : Niveau.values()[fin.niveau];
        return new Compromis(new Itineraire(origine, fin.point, arcs), difficulte, fin.remontees);
    }
}
