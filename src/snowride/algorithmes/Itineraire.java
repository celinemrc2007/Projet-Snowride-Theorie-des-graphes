package snowride.algorithmes;

import java.util.List;
import snowride.modele.*;

/**
 * Suite ordonnee de liaisons entre un depart et une arrivee.
 *
 * @param depart  point de depart
 * @param arrivee point d'arrivee
 * @param arcs    liaisons empruntees, dans l'ordre
 */
public record Itineraire(Point depart, Point arrivee, List<Liaison> arcs) {

    /** Copie la liste pour la rendre non modifiable. */
    public Itineraire {
        arcs = List.copyOf(arcs);
    }

    /**
     * Duree totale.
     *
     * @return somme des durees des liaisons, en minutes
     */
    public double duree() {
        double total = 0;
        for (Liaison a : arcs) {
            total += a.duree();
        }
        return total;
    }

    /**
     * Longueur totale.
     *
     * @return somme des longueurs, en metres
     */
    public long longueur() {
        long total = 0;
        for (Liaison a : arcs) {
            total += a.longueur;
        }
        return total;
    }

    /**
     * Longueur skiee : somme des longueurs des seules pistes (les remontees ne comptent pas).
     *
     * @return longueur de piste parcourue, en metres
     */
    public long longueurPistes() {
        long total = 0;
        for (Liaison a : arcs) {
            if (a instanceof Piste) {
                total += a.longueur;
            }
        }
        return total;
    }

    /**
     * Denivele net (descentes moins montees).
     *
     * @return somme des deniveles signes, en metres
     */
    public long denivele() {
        long total = 0;
        for (Liaison a : arcs) {
            total += a.denivele();
        }
        return total;
    }
}
