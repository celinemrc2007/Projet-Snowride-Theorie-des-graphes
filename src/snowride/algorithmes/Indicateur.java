package snowride.algorithmes;

import snowride.modele.Remontee;
import snowride.modele.TypeRemontee;

/**
 * Indicateurs d'une remontee dans un scenario.
 *
 * @param remontee         remontee concernee
 * @param type             type d'installation dans le scenario
 * @param capacite         capacite en skieurs/h dans le scenario
 * @param charge           nombre de skieurs/h qui l'empruntent
 * @param temps            duree avec la file d'attente, en minutes
 * @param goulotStructurel true si elle fait partie de la coupe minimale d'une demande
 *                         qui utilise deja au moins 80 % du debit maximal possible
 */
public record Indicateur(Remontee remontee, TypeRemontee type, double capacite,
                         double charge, double temps, boolean goulotStructurel) {

    /**
     * Taux de sollicitation.
     *
     * @return charge divisee par capacite (1 = 100 %)
     */
    public double taux() {
        return charge / capacite;
    }

    /**
     * Classe la remontee selon son taux.
     *
     * @return fluide, tendue ou saturee
     */
    public Sollicitation etat() {
        if (taux() > 1) {
            return Sollicitation.SATUREE;
        }
        if (taux() >= Capacite.SEUIL_TENDU) {
            return Sollicitation.TENDUE;
        }
        return Sollicitation.FLUIDE;
    }
}
