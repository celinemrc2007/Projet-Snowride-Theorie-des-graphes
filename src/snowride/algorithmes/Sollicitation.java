package snowride.algorithmes;

/** Etat d'une remontee selon son taux de sollicitation (charge / capacite). */
public enum Sollicitation {
    /** Moins de 80 % de la capacite. */
    FLUIDE,
    /** Entre 80 et 100 % de la capacite. */
    TENDUE,
    /** Plus de 100 % : une file d'attente se forme. */
    SATUREE
}
