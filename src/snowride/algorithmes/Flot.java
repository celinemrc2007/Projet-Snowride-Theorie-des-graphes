package snowride.algorithmes;

import java.util.List;
import snowride.modele.Remontee;

/**
 * Resultat d'un calcul de flot maximal.
 *
 * @param valeur debit maximal en skieurs/h, infini si on rejoint le puits uniquement par des pistes
 * @param coupe  remontees de la coupe minimale : celles qui limitent ce debit
 */
public record Flot(double valeur, List<Remontee> coupe) {

    /** Copie la liste pour la rendre non modifiable. */
    public Flot {
        coupe = List.copyOf(coupe);
    }
}
