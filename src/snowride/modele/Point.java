package snowride.modele;

/**
 * Sommet du graphe : un lieu du domaine (sommet, gare, croisement, infrastructure...).
 *
 * @param id       identifiant unique dans le domaine
 * @param nom      nom affiché
 * @param altitude altitude en mètres
 * @param type     nature du point
 */
public record Point(String id, String nom, int altitude, TypePoint type) {

    /**
     * Vérifie que l'identifiant et le nom ne sont pas vides.
     *
     * @throws IllegalArgumentException si l'identifiant ou le nom est vide
     */
    public Point {
        if (id.isBlank() || nom.isBlank()) {
            throw new IllegalArgumentException("Point sans identifiant ou nom");
        }
    }
}
