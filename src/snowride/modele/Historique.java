package snowride.modele;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Historique des ouvertures et fermetures d'un domaine, dans l'ordre chronologique (F19). */
public class Historique {

    private final List<Evenement> evenements = new ArrayList<>();

    /** Cree un historique vide. */
    public Historique() {
    }

    /**
     * Ajoute un evenement a la fin de l'historique.
     *
     * @param e evenement a ajouter
     */
    public void ajouter(Evenement e) {
        evenements.add(e);
    }

    /**
     * Tous les evenements.
     *
     * @return liste non modifiable, du plus ancien au plus recent
     */
    public List<Evenement> evenements() {
        return Collections.unmodifiableList(evenements);
    }

    /**
     * Evenements d'une seule liaison.
     *
     * @param idLiaison identifiant de la piste ou de la remontee
     * @return liste du plus ancien au plus recent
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

    /**
     * Retablit l'etat du domaine enregistre dans l'historique : pour chaque liaison ou infrastructure,
     * le dernier evenement donne son etat actuel. Ainsi une fermeture survit a l'arret du programme.
     *
     * @param d domaine charge depuis les fichiers CSV
     * @return nombre d'elements dont l'etat a ete retabli
     */
    public int appliquer(DomaineSkiable d) {
        Map<String, Boolean> dernier = new LinkedHashMap<>();
        for (Evenement e : evenements) {
            dernier.put(e.liaison(), e.ouverture());
        }
        for (Map.Entry<String, Boolean> e : dernier.entrySet()) {
            if (d.estInfrastructure(e.getKey())) {
                d.changerEtatInfrastructure(e.getKey(), e.getValue());
            } else {
                d.changerEtat(e.getKey(), e.getValue());
            }
        }
        return dernier.size();
    }
}
