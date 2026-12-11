package snowride.modele;

/** Piste de ski : un arc qui descend. */
public final class Piste extends Liaison {

    /** Niveau de difficulté. */
    public final Niveau niveau;
    /** Type de piste. */
    public final TypePiste type;
    /** État de la neige. */
    public final Neige neige;

    /**
     * Crée une piste.
     *
     * @param id       identifiant unique
     * @param depart   point de départ (le plus haut)
     * @param arrivee  point d'arrivée (le plus bas)
     * @param longueur longueur en mètres
     * @param ouverte  état initial
     * @param niveau   niveau de difficulté
     * @param type     type de piste
     * @param neige    état de la neige
     * @throws IllegalArgumentException si la piste ne descend pas
     */
    public Piste(String id, Point depart, Point arrivee, int longueur, boolean ouverte,
                 Niveau niveau, TypePiste type, Neige neige) {
        super(id, depart, arrivee, longueur, ouverte);
        if (denivele() <= 0) {
            throw new IllegalArgumentException("Une piste doit descendre : " + id);
        }
        this.niveau = niveau;
        this.type = type;
        this.neige = neige;
    }

    /**
     * Durée = longueur / (60 x vitesse x facteur de neige).
     * La vitesse dépend du niveau : 5, 7, 8 et 6 m/s du vert au noir (hypothèses).
     *
     * @return durée en minutes
     */
    @Override
    public double duree() {
        double vitesse;
        switch (niveau) {
            case VERT -> vitesse = 5;
            case BLEU -> vitesse = 7;
            case ROUGE -> vitesse = 8;
            default -> vitesse = 6;
        }
        return longueur / (60 * vitesse * neige.facteur);
    }
}
