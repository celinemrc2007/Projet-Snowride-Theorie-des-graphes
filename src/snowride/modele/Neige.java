package snowride.modele;

/** État de la neige sur une piste. Le facteur réduit la vitesse du skieur (hypothèse de prototype). */
public enum Neige {
    /** Neige damée : vitesse normale. */
    DAMEE(1.0),
    /** Poudreuse : vitesse réduite de 20 %. */
    POUDREUSE(0.8),
    /** Bosses : vitesse réduite de 30 %. */
    BOSSES(0.7),
    /** Neige verglacée : vitesse réduite de 25 %. */
    VERGLACEE(0.75);

    /** Coefficient appliqué à la vitesse sur la piste. */
    public final double facteur;

    Neige(double facteur) {
        this.facteur = facteur;
    }
}
