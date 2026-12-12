package snowride.modele;

import java.time.LocalDateTime;

/**
 * Une ouverture ou une fermeture faite par un gestionnaire (F19).
 *
 * @param date         date et heure de l'action
 * @param gestionnaire identifiant du gestionnaire connecté
 * @param liaison      identifiant de la piste ou de la remontée
 * @param ouverture    true pour une ouverture, false pour une fermeture
 */
public record Evenement(LocalDateTime date, String gestionnaire, String liaison, boolean ouverture) {

    /**
     * Vérifie que les champs sont renseignés.
     *
     * @throws IllegalArgumentException si un champ est vide
     */
    public Evenement {
        if (date == null || gestionnaire.isBlank() || liaison.isBlank()) {
            throw new IllegalArgumentException("Événement incomplet");
        }
    }
}
