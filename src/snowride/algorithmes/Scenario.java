package snowride.algorithmes;

import java.util.Map;
import snowride.modele.TypeRemontee;

/**
 * Modification hypothetique de certaines remontees (augmentation, remplacement, doublement).
 * Un scenario ne modifie jamais le domaine : on recalcule seulement les indicateurs.
 *
 * @param libelle       description affichee
 * @param modifications nouvelles caracteristiques, indexees par identifiant de remontee
 */
public record Scenario(String libelle, Map<String, Modification> modifications) {

    /**
     * Nouvelles caracteristiques supposees d'une remontee.
     *
     * @param type    type d'installation apres modification
     * @param debit   capacite en skieurs/h
     * @param vitesse vitesse en m/s
     */
    public record Modification(TypeRemontee type, double debit, double vitesse) {
    }

    /** Le domaine tel qu'il est, sans modification. */
    public static final Scenario ACTUEL = new Scenario("Situation actuelle", Map.of());

    /** Copie la table pour que le scenario ne puisse plus etre modifie. */
    public Scenario {
        modifications = Map.copyOf(modifications);
    }
}
