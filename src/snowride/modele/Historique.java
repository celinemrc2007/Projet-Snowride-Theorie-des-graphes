package snowride.modele;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Historique des ouvertures et fermetures d'un domaine, dans l'ordre chronologique (F19). */
public class Historique {

    private final List<Evenement> evenements = new ArrayList<>();

    /** Crée un historique vide. */
    public Historique() {
    }

    /**
     * Ajoute un événement à la fin de l'historique.
     *
     * @param e événement à ajouter
     */
    public void ajouter(Evenement e) {
        evenements.add(e);
    }

    /**
     * Tous les événements.
     *
     * @return liste non modifiable, du plus ancien au plus récent
     */
    public List<Evenement> evenements() {
        return Collections.unmodifiableList(evenements);
    }

    /**
     * Événements d'une seule liaison.
     *
     * @param idLiaison identifiant de la piste ou de la remontée
     * @return liste du plus ancien au plus récent
     */
    public List<Evenement> evenements(String idLiaison) {
        List<Evenement> resultat = new ArrayList<>();
        for (Evenement e : evenements) {
            if (e.liaison().equals(idLiaison)) {
                resultat.add(e);
            }
        }
        return resultat;
    }
}
