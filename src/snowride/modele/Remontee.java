package snowride.modele;

/** Remontée mécanique : un arc qui monte, avec une capacité limitée. */
public final class Remontee extends Liaison {

    /** Type d'installation. */
    public final TypeRemontee type;
    /** Vitesse en mètres par seconde. */
    public final double vitesse;
    /** Attente moyenne en minutes, hors saturation. */
    public final double attente;
    /** Capacité : nombre maximal de skieurs transportés par heure. */
    public final int debit;

    /**
     * Crée une remontée.
     *
     * @param id       identifiant unique
     * @param depart   point de départ (le plus bas)
     * @param arrivee  point d'arrivée (le plus haut)
     * @param longueur longueur en mètres
     * @param ouverte  état initial
     * @param type     type d'installation
     * @param vitesse  vitesse en m/s, strictement positive
     * @param attente  attente moyenne en minutes, positive ou nulle
     * @param debit    capacité en skieurs/h, strictement positive
     * @throws IllegalArgumentException si la remontée ne monte pas ou si une valeur est invalide
     */
    public Remontee(String id, Point depart, Point arrivee, int longueur, boolean ouverte,
                    TypeRemontee type, double vitesse, double attente, int debit) {
        super(id, depart, arrivee, longueur, ouverte);
        boolean valide = denivele() < 0
                && Double.isFinite(vitesse) && vitesse > 0
                && Double.isFinite(attente) && attente >= 0
                && debit > 0;
        if (!valide) {
            throw new IllegalArgumentException("Remontée invalide : " + id);
        }
        this.type = type;
        this.vitesse = vitesse;
        this.attente = attente;
        this.debit = debit;
    }

    /**
     * Durée = attente moyenne + longueur / (60 x vitesse).
     *
     * @return durée en minutes
     */
    @Override
    public double duree() {
        return attente + longueur / vitesse / 60;
    }
}
