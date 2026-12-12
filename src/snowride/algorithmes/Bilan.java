package snowride.algorithmes;

import java.util.*;

/**
 * Ensemble des indicateurs calcules pour un scenario.
 *
 * @param scenario   scenario analyse
 * @param remontees  indicateurs de chaque remontee ouverte
 * @param flots      flot maximal de chaque demande
 * @param tempsMoyen temps moyen passe par skieur sur son trajet, en minutes
 * @param nonServie  demande (skieurs/h) qui n'a aucun chemin possible
 */
public record Bilan(Scenario scenario, List<Indicateur> remontees, Map<Demande, Flot> flots,
                    double tempsMoyen, double nonServie) {

    /** Copie les collections pour les rendre non modifiables. */
    public Bilan {
        remontees = List.copyOf(remontees);
        flots = Collections.unmodifiableMap(new LinkedHashMap<>(flots));
    }

    /**
     * Taux de sollicitation le plus eleve.
     *
     * @return le taux maximal (1 = 100 %)
     */
    public double tauxMax() {
        double max = 0;
        for (Indicateur i : remontees) {
            max = Math.max(max, i.taux());
        }
        return max;
    }

    /**
     * Remontees a surveiller : tendues, saturees ou goulots structurels.
     *
     * @return liste triee de la plus chargee a la moins chargee
     */
    public List<Indicateur> goulots() {
        List<Indicateur> resultat = new ArrayList<>();
        for (Indicateur i : remontees) {
            if (i.etat() != Sollicitation.FLUIDE || i.goulotStructurel()) {
                resultat.add(i);
            }
        }
        resultat.sort(Comparator.comparingDouble(Indicateur::taux).reversed());
        return resultat;
    }
}
