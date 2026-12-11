package snowride.modele;

/**
 * Type de remontée mécanique.
 * Le débit (skieurs/h) et la vitesse (m/s) typiques servent seulement à simuler
 * le remplacement d'une installation. Ce sont des ordres de grandeur.
 */
public enum TypeRemontee {
    /** Tapis roulant. */
    TAPIS(1200, 1),
    /** Téléski. */
    TELESKI(900, 3),
    /** Télésiège débrayable. */
    TELESIEGE(2400, 5),
    /** Télécabine. */
    TELECABINE(2800, 6),
    /** Téléphérique. */
    TELEPHERIQUE(1000, 10);

    /** Débit typique en skieurs par heure. */
    public final int debitTypique;
    /** Vitesse typique en mètres par seconde. */
    public final double vitesseTypique;

    TypeRemontee(int debitTypique, double vitesseTypique) {
        this.debitTypique = debitTypique;
        this.vitesseTypique = vitesseTypique;
    }
}
