package snowride.algorithmes;

import java.util.Set;
import snowride.modele.*;

/**
 * Preferences du skieur pour une recherche.
 *
 * @param max              niveau de piste maximal accepte
 * @param pistesExclues    types de pistes a eviter
 * @param remonteesExclues types de remontees a eviter
 * @param critere          ce qu'il faut minimiser
 */
public record Criteres(Niveau max, Set<TypePiste> pistesExclues,
                       Set<TypeRemontee> remonteesExclues, Critere critere) {

    /** Copie les ensembles pour les rendre non modifiables. */
    public Criteres {
        pistesExclues = Set.copyOf(pistesExclues);
        remonteesExclues = Set.copyOf(remonteesExclues);
    }

    /** Une liaison est utilisable si elle est ouverte et respecte les preferences. */
    boolean accepte(Liaison a) {
        if (!a.ouverte()) {
            return false;
        }
        if (a instanceof Piste p) {
            return p.niveau.compareTo(max) <= 0 && !pistesExclues.contains(p.type);
        }
        Remontee r = (Remontee) a;
        return !remonteesExclues.contains(r.type);
    }

    /** Poids d'une liaison selon le critere choisi. */
    double poids(Liaison a) {
        switch (critere) {
            case DUREE:
                return a.duree();
            case LONGUEUR:
                return a.longueur;
            default:
                return (a instanceof Remontee) ? 1 : 0;
        }
    }
}
