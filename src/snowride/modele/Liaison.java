package snowride.modele;

/** Arc orienté du graphe : une piste ou une remontée. */
public abstract class Liaison {

    /** Identifiant unique de la liaison. */
    public final String id;
    /** Point de départ de l'arc. */
    public final Point depart;
    /** Point d'arrivée de l'arc. */
    public final Point arrivee;
    /** Longueur en mètres. */
    public final int longueur;
    private boolean ouverte;

    /**
     * Crée une liaison.
     *
     * @param id       identifiant unique
     * @param depart   point de départ
     * @param arrivee  point d'arrivée
     * @param longueur longueur en mètres, strictement positive
     * @param ouverte  état initial
     * @throws IllegalArgumentException si l'identifiant est vide ou la longueur négative ou nulle
     */
    protected Liaison(String id, Point depart, Point arrivee, int longueur, boolean ouverte) {
        if (id.isBlank() || longueur <= 0) {
            throw new IllegalArgumentException("Identifiant ou longueur invalide");
        }
        this.id = id;
        this.depart = depart;
        this.arrivee = arrivee;
        this.longueur = longueur;
        this.ouverte = ouverte;
    }

    /**
     * Indique si la liaison est ouverte.
     *
     * @return true si la liaison est ouverte
     */
    public boolean ouverte() {
        return ouverte;
    }

    // seul le domaine change l'état d'une liaison
    void setOuverte(boolean ouverte) {
        this.ouverte = ouverte;
    }

    /**
     * Dénivelé signé : altitude de départ moins altitude d'arrivée.
     *
     * @return dénivelé en mètres, positif pour une piste et négatif pour une remontée
     */
    public final long denivele() {
        return (long) depart.altitude() - arrivee.altitude();
    }

    /**
     * Temps de parcours de la liaison.
     *
     * @return durée en minutes
     */
    public abstract double duree();
}
