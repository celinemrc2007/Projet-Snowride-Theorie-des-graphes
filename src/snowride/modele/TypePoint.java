package snowride.modele;

/** Nature d'un point du domaine. */
public enum TypePoint {
    /** Sommet d'une montagne. */
    SOMMET,
    /** Gare de départ ou d'arrivée d'une remontée. */
    GARE,
    /** Croisement de pistes. */
    CROISEMENT,
    /** Bas de station : entrée du domaine. */
    BAS_STATION,
    /** Parking : entrée du domaine. */
    PARKING,
    /** Restaurant, salle hors-sac, sanitaires, poste de secours... */
    INFRASTRUCTURE
}
