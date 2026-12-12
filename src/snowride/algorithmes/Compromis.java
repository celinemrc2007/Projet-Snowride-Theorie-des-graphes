package snowride.algorithmes;

import snowride.modele.Niveau;

/**
 * Un itineraire non domine de la recherche multicritere (F15) : aucun autre trajet
 * n'est a la fois plus rapide, plus facile et avec moins de remontees.
 *
 * @param itineraire  le trajet
 * @param difficulte  niveau de la piste la plus difficile, ou null s'il n'y a aucune piste
 * @param remontees   nombre de remontees empruntees
 */
public record Compromis(Itineraire itineraire, Niveau difficulte, int remontees) {

    /**
     * Duree du trajet.
     *
     * @return duree totale en minutes
     */
    public double duree() {
        return itineraire.duree();
    }
}
