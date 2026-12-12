package snowride.algorithmes;

import snowride.modele.Point;

/**
 * Flux de skieurs qui veulent aller d'un point a un autre en periode de pointe.
 *
 * @param origine     point de depart
 * @param destination point d'arrivee
 * @param debit       nombre de skieurs par heure
 */
public record Demande(Point origine, Point destination, double debit) {

    /**
     * Verifie que les points sont differents et que le debit est positif.
     *
     * @throws IllegalArgumentException si la demande est invalide
     */
    public Demande {
        if (origine.equals(destination) || !Double.isFinite(debit) || debit <= 0) {
            throw new IllegalArgumentException("Demande invalide : " + origine.id() + " -> " + destination.id());
        }
    }
}

